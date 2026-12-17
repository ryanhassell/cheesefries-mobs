package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.IntPredicate;

/** OTTER-SWIM 2.2. COMING UP FOR AIR: a diver's breathing, for any amphibious animal that keeps a {@link DiveRhythm}.
 *
 *  It runs at priority 0 and holds MOVE and LOOK only while it is actually rising or breathing: while the animal is down
 *  and well, the goal lets go and everything else has it (the {@link BlowGoal} lesson: a goal that sits at priority 0
 *  holding the flags the whole dive starves the animal's other goals). The dive is timed by the animal itself
 *  ({@link Diver#underSince}), because while it is down this goal is not running.
 *
 *  <ul><li>RISE: straight up to the air over it, or, roofed (ice, a log, an overhang), to the nearest open water surface
 *  within {@link #REACH} blocks;</li>
 *  <li>BREATHE: held at the top with the head out ({@link Diver#holdSurface}), for the rhythm's breath and until the
 *  tank is full, with the animal's own call on one breath in three.</li></ul>
 *  A carried prey stays in the mouth: the mouth is not the nose. {@code Safety.Surface} (driven by {@code Mind.drowning})
 *  is untouched and stays the emergency layer if anything here goes wrong. */
public final class BreathGoal extends Goal {
    /** How far to the side an open surface is looked for when the water is roofed, and how many blocks up a column is
     *  walked. */
    public static final int REACH=8,UP=40;
    /** The longest a rise is allowed to take before the goal gives up (the emergency layer has it from there), ticks. */
    public static final int RISE_MOST=300;
    /** How high above the water the rise aims, so the pitch stays up until the eyes are out. */
    public static final double AIM_ABOVE=.6;

    /** What a diver has to be: it times its own dives and takes a hold-at-the-top flag. */
    public interface Diver {
        /** The animal's tick count when its eyes went under, or -1 when they are out of the water. */
        int underSince();
        /** The budget rolled for this dive. */
        int diveBudget();
        /** Whether it is hunting (a chase running, no catch yet): its budget may run on. */
        boolean hunting();
        /** Hold at the top of the water with the eyes out (true) or let go (false). */
        void holdSurface(boolean hold);
    }

    private final PathfinderMob mob;
    private final Diver diver;
    private final double speed;
    private boolean rising,breathing;
    private int timer,breath,surfacings;
    private Vec3 air;

    public BreathGoal(PathfinderMob mob,Diver diver,double speed) {
        this.mob=mob;this.diver=diver;this.speed=speed;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isInWater()||!mob.isUnderWater()) return false;
        int since=diver.underSince();
        if(since<0) return false;
        int budget=DiveRhythm.extend(diver.diveBudget(),diver.hunting());
        return DiveRhythm.mustRise(mob.tickCount-since,budget,mob.getAirSupply(),mob.getMaxAirSupply());
    }
    @Override public boolean canContinueToUse() {
        if(!mob.isInWater()) return false;
        return rising?timer<RISE_MOST:!DiveRhythm.breathDone(timer,breath,mob.getAirSupply(),mob.getMaxAirSupply());
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void start() {
        rising=true;breathing=false;timer=0;
        mob.getNavigation().stop();
        air=airPoint();
    }
    @Override public void stop() {
        diver.holdSurface(false);
        rising=false;breathing=false;air=null;timer=0;
    }
    /** Whether it is in the middle of coming up or breathing, for the model and the smokes. */
    public boolean active() {return rising||breathing;}

    @Override public void tick() {
        timer++;
        if(rising) {
            if(!mob.isUnderWater()) {
                // The eyes are out: now the breath, held at the top.
                rising=false;breathing=true;timer=0;
                breath=DiveRhythm.breath(mob.getRandom());
                diver.holdSurface(true);
                // The otter's own call, on one surfacing in three.
                if(++surfacings%3==0) mob.playAmbientSound();
                return;
            }
            if(timer%20==0) air=airPoint();
            if(air!=null) SwimControl.steer(mob,air.x,air.y,air.z,speed);
            else SwimControl.steer(mob,mob.getX(),mob.getY()+2,mob.getZ(),speed);
            return;
        }
        // Held at the top. If the hold slips and the eyes go under again, it is a rise again.
        if(mob.isUnderWater()&&timer>5) {rising=true;breathing=false;timer=0;air=airPoint();return;}
        diver.holdSurface(true);
        mob.getNavigation().stop();
    }

    // ------------------------------------------------------------------ where the air is

    /** PURE. Whether the water column over {@code y} is open to the air: it ends within {@code up} blocks in a block
     *  that {@code clear} says a head goes up into. */
    public static boolean openAbove(SwimControl.Column column,int y,int up,IntPredicate clear) {
        double top=SwimControl.surfaceAbove(column,y,up);
        if(Double.isNaN(top)) return false;
        int at=(int)Math.floor(top-1e-6);
        return clear.test(at+1);
    }

    /** The point to aim for: just over the surface straight above if that is open, else the nearest open surface in
     *  reach. Null when there is none (the emergency layer takes over). */
    private Vec3 airPoint() {
        var level=mob.level();
        var pos=mob.blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        IntPredicate clear=y->level.getBlockState(cursor.set(pos.getX(),y,pos.getZ())).getCollisionShape(level,cursor).isEmpty();
        if(openAbove(columnOf(pos.getX(),pos.getZ()),pos.getY(),UP,clear)) {
            double top=SwimControl.surfaceAbove(mob,UP);
            if(!Double.isNaN(top)) return new Vec3(mob.getX(),top+AIM_ABOVE,mob.getZ());
        }
        var found=Safety.air(mob,REACH);
        return found==null?null:new Vec3(found.x,found.y+AIM_ABOVE,found.z);
    }
    private SwimControl.Column columnOf(int x,int z) {
        var level=mob.level();
        var cursor=new BlockPos.MutableBlockPos();
        return new SwimControl.Column() {
            @Override public boolean water(int y) {
                return level.getFluidState(cursor.set(x,y,z)).is(net.minecraft.tags.FluidTags.WATER);
            }
            @Override public double height(int y) {
                cursor.set(x,y,z);
                return level.getFluidState(cursor).getHeight(level,cursor);
            }
        };
    }
}
