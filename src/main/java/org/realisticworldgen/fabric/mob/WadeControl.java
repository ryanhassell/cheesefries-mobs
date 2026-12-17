package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

import java.util.function.IntToDoubleFunction;

/** BIG FAUNA BF-G1 (2.8). WADING, AND SINKING. A big land animal in water does one of two things in this mod, and vanilla's
 *  {@code FloatGoal} (always float) does neither:
 *  <ul>
 *  <li>{@link Mode#WADE}, a browser's: while the water over the bed is under the animal's wading depth it stands and walks on
 *      the bed, head dipping in, and only above it does it float and swim with its head up.</li>
 *  <li>{@link Mode#SINK}, a river-pool dweller's: in water deep enough to hide it, it sinks and walks the bed, and
 *      rises only when it {@code wantsAir} (the {@code BreathGoal}).</li>
 *  </ul>
 *  The wading depth is {@link #WADE_FRACTION} of the body's height, so a 2.2-tall body stands in water up to 1.65 blocks deep
 *  and floats in 3. {@link #decide} is the pure rule (with a hysteresis so a body at the boundary does not flip every
 *  refresh); {@link #columnDepth} is the pure depth of a water column; {@link #tick} is the one call an animal's goal or
 *  {@code customServerAiStep} makes each tick, which reads the column at most every {@link #REFRESH} ticks, and only while the
 *  animal is in water. It uses the jump control (vanilla's own float) to rise and a small downward nudge to sink; an animal
 *  that uses it must not also carry a {@code FloatGoal}, and sets its path malus for water to 0 where it should wade. */
public final class WadeControl {
    /** How an animal behaves in water. */
    public enum Mode {WADE,SINK}
    /** What the control asks of the body this tick. */
    public enum Buoyancy {
        /** Not in water, or shallow enough to stand on the bed: no force. */
        STAND,
        /** Swim with the head up. */
        FLOAT,
        /** Sink to the bed. */
        SINK,
        /** Rise for air. */
        RISE
    }

    /** The share of the body's height a wading animal stands in (the withers are about this far up its hitbox). */
    public static final double WADE_FRACTION=.75;
    /** A sinking animal sinks in water at least this share of its height deep (enough to hide a crouch). */
    public static final double SINK_FRACTION=.5;
    /** The hysteresis on the wading depth, in blocks: a floating body goes back to standing only this far under the line, a
     *  standing one floats only this far over it. */
    public static final double HYSTERESIS=.15;
    /** Ticks between two reads of the water column. */
    public static final int REFRESH=5;
    /** The scan of a column, up and down, in blocks. */
    public static final int SCAN=12;
    /** The downward nudge of a sinking body, blocks per tick. */
    public static final double SINK_PUSH=.03;

    private final Mode mode;
    private final double height;
    private double depth;
    private int refresh;
    private Buoyancy last=Buoyancy.STAND;

    /** A control for a body of this height (the hitbox's). */
    public WadeControl(Mode mode,double bodyHeight) {
        if(mode==null||bodyHeight<=0) throw new IllegalArgumentException("bad wade control");
        this.mode=mode;this.height=bodyHeight;
    }
    public Mode mode() {return mode;}
    public double wadingDepth() {return wadingDepth(height);}
    public double depth() {return depth;}
    public Buoyancy last() {return last;}

    /** The water depth a wading body of this height stands in. */
    public static double wadingDepth(double bodyHeight) {return bodyHeight*WADE_FRACTION;}

    // ---------------------------------------------------------------- the pure rules

    /** The rule. {@code depth} is the water over the bed under the body, in blocks; {@code previous} what the last decision
     *  was (the hysteresis). */
    public static Buoyancy decide(Mode mode,double bodyHeight,double depth,boolean wantsAir,Buoyancy previous) {
        if(depth<=0) return Buoyancy.STAND;
        if(mode==Mode.SINK) {
            if(wantsAir) return Buoyancy.RISE;
            double line=bodyHeight*SINK_FRACTION;
            boolean was=previous==Buoyancy.SINK;
            return depth>=(was?line-HYSTERESIS:line)?Buoyancy.SINK:Buoyancy.STAND;
        }
        double line=wadingDepth(bodyHeight);
        boolean was=previous==Buoyancy.FLOAT;
        return depth>(was?line-HYSTERESIS:line+HYSTERESIS)?Buoyancy.FLOAT:Buoyancy.STAND;
    }
    /** {@link #decide} with no history. */
    public static Buoyancy decide(Mode mode,double bodyHeight,double depth,boolean wantsAir) {
        return decide(mode,bodyHeight,depth,wantsAir,Buoyancy.STAND);
    }

    /** The depth of the water column through block row {@code startY}: {@code heightAt(y)} is the fluid height of the water
     *  at row y (0 for none, 1 for a full block, a fraction for a surface block). The column is the unbroken run of water
     *  rows containing {@code startY}, scanned at most {@code scan} rows each way; 0 when {@code startY} holds no water. */
    public static double columnDepth(int startY,IntToDoubleFunction heightAt,int scan) {
        if(heightAt.applyAsDouble(startY)<=0) return 0;
        int bottom=startY;
        while(startY-bottom<scan&&heightAt.applyAsDouble(bottom-1)>0) bottom--;
        double sum=0;
        for(int y=bottom;y<=startY+scan;y++) {
            double h=heightAt.applyAsDouble(y);
            if(h<=0) break;
            sum+=h;
        }
        return sum;
    }
    /** The depth of the water column at a block of a level. */
    public static double columnDepth(BlockGetter level,BlockPos at) {
        return columnDepth(at.getY(),y->{
            var pos=new BlockPos(at.getX(),y,at.getZ());
            var fluid=level.getFluidState(pos);
            return fluid.is(FluidTags.WATER)?fluid.getHeight(level,pos):0;
        },SCAN);
    }

    // ---------------------------------------------------------------- the animal

    /** One tick. Reads the column every {@link #REFRESH} ticks and only while the animal is in water, decides, and applies:
     *  FLOAT and RISE press the jump control (vanilla's float), SINK nudges the body down. Returns the decision. */
    public Buoyancy tick(Mob mob,boolean wantsAir) {
        if(!mob.isInWater()) {
            depth=0;refresh=0;
            return last=Buoyancy.STAND;
        }
        if(refresh--<=0) {
            depth=columnDepth(mob.level(),mob.blockPosition());
            refresh=REFRESH;
        }
        last=decide(mode,height,depth,wantsAir,last);
        switch(last) {
            case FLOAT,RISE->mob.getJumpControl().jump();
            case SINK->{
                Vec3 v=mob.getDeltaMovement();
                if(v.y>-SINK_PUSH) mob.setDeltaMovement(v.x,-SINK_PUSH,v.z);
            }
            case STAND->{}
        }
        return last;
    }
}
