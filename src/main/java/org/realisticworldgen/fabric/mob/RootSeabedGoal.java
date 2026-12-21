package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;
import java.util.function.Predicate;

/** Dive to a patch of soft sediment and kick up silt while feeding.
 * The next search starts at the previous patch. Rooting leaves water and sediment intact. */
public final class RootSeabedGoal extends Goal {
    /** How often it may look for a bed, how far it looks, and how close it has to be to be working one. */
    public static final int LOOK_EVERY=120,RANGE=14,REACH=3;
    /** How long one dig takes to plough and how many it ploughs before it goes up for air. A walrus works the
     *  bottom for a minute at a time and this is deliberately slow: it is the animal's WORK and not a block change. */
    public static final int ROOT_TICKS=64,IN_A_ROW=3;
    /** How far from the last dig the next is looked for, so the animal follows the same stretch of seabed. */
    public static final int TRAIL=4;

    private final PathfinderMob mob;
    private final double speed;
    private final java.util.function.BooleanSupplier hungry;
    private final Predicate<BlockState> floor;
    private final java.util.function.BiConsumer<BlockPos,Integer> rooted;
    private final java.util.function.Consumer<Float> working;
    private final SoundEvent snuffle;

    private BlockPos at,last;
    private int look,timer,made,walking;
    /** How long it will swim at a patch it cannot get to before it gives the dive up. */
    public static final int WALK_LIMIT=300;
    /** What the animal will not root beside: a hot vent, a fire. A floor with one of these within two blocks is never
     *  chosen -- measured, walruses rooting a bed with a magma vent in it lay on the vent and died of it. */
    private Predicate<BlockState> hazard;
    public RootSeabedGoal avoiding(Predicate<BlockState> hazard) {this.hazard=hazard;return this;}
    private boolean hazardous(net.minecraft.world.level.LevelReader level,BlockPos floor) {
        if(hazard==null) return false;
        var near=new BlockPos.MutableBlockPos();
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) for(int dy=-1;dy<=1;dy++)
            if(hazard.test(level.getBlockState(near.set(floor.getX()+dx,floor.getY()+dy,floor.getZ()+dz)))) return true;
        return false;
    }

    /** @param floor   what the animal will push its face into: sand, gravel, clay -- the caller's own list, because a
     *                 walrus and a grey whale disagree about mud.
     *  @param rooted  called with each finished dig and how many it has made this dive, so the animal can eat,
     *                 leave a shell, or remember the lane.
     *  @param working 0 to 1 through the current dig, for the model: R334 asks every named behaviour for its own
     *                 animation and this is the one R363 spends a clause on. */
    public RootSeabedGoal(PathfinderMob mob,double speed,java.util.function.BooleanSupplier hungry,
            Predicate<BlockState> floor,
            java.util.function.BiConsumer<BlockPos,Integer> rooted,java.util.function.Consumer<Float> working,
            SoundEvent snuffle) {
        this.mob=mob;this.speed=speed;this.hungry=hungry;this.floor=floor;
        this.rooted=rooted;this.working=working;this.snuffle=snuffle;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(LandStock.stocked(mob)) return false; // AB-2b: a stocked animal writes no block
        if(mob.level().isClientSide()||!mob.isInWater()) return false;
        if(--look>0) return false;
        look=LOOK_EVERY;
        if(!hungry.getAsBoolean()) return false;
        at=find();
        return at!=null;
    }
    @Override public boolean canContinueToUse() {return at!=null&&made<IN_A_ROW&&walking<WALK_LIMIT&&mob.isInWater();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {timer=0;made=0;walking=0;}
    @Override public void stop() {at=null;timer=0;working.accept(0F);mob.getNavigation().stop();}

    @Override public void tick() {
        if(at==null||!(mob.level() instanceof ServerLevel level)) return;
        mob.getLookControl().setLookAt(at.getX()+.5,at.getY(),at.getZ()+.5);
        if(!mob.blockPosition().closerThan(at,REACH)) {
            walking++;
            working.accept(0F);
            if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(at.getX()+.5,at.getY()+1,at.getZ()+.5,speed);
            return;
        }
        mob.getNavigation().stop();
        working.accept(timer/(float)ROOT_TICKS);
        // The silt goes up the WHOLE time it is rooting. A cloud that appeared at the end would say "a block changed"
        // instead of "an animal is ploughing that patch", which is the difference R363 is actually asking for.
        if(timer%5==0) {
            var state=level.getBlockState(at);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,state),
                    at.getX()+.5,at.getY()+1.1,at.getZ()+.5,7,.45,.25,.45,.01);
            if(snuffle!=null&&timer%20==0)
                level.playSound(null,at,snuffle,SoundSource.NEUTRAL,.5F,.7F+mob.getRandom().nextFloat()*.2F);
        }
        if(++timer<ROOT_TICKS) return;
        timer=0;made++;walking=0;
        if(floor.test(level.getBlockState(at))&&openWater(level.getBlockState(at.above()))&&!hazardous(level,at)) {
            rooted.accept(at,made);
            last=at;
        }
        at=find();
        if(at==null) made=IN_A_ROW;
    }

    private static boolean openWater(BlockState state) {
        return state.is(Blocks.WATER)&&state.getFluidState().isSource();
    }

    private BlockPos find() {
        var level=mob.level();
        boolean onTrail=last!=null&&last.closerThan(mob.blockPosition(),RANGE);
        var from=onTrail?last:mob.blockPosition();
        int range=onTrail?TRAIL:RANGE;
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=1;r<=range;r++) for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
            for(int dy=-RANGE;dy<=1;dy++) {
                cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                if(!floor.test(level.getBlockState(cursor))) continue;
                if(openWater(level.getBlockState(cursor.above()))&&!hazardous(level,cursor)) return cursor.immutable();
            }
        }
        if(last!=null) {last=null;return null;}
        return null;
    }
    /** How far through one dig it is, 0 to 1, for anything that wants to watch rather than be told. */
    public float phase() {return at==null?0:timer/(float)ROOT_TICKS;}
    /** Whether it is down on the bottom working, which the model draws as the head down and the whiskers going. */
    public boolean rooting() {return at!=null&&mob.blockPosition().closerThan(at,REACH);}
}
