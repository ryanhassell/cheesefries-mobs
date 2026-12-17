package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** VU-F2. RESTING AT ITS OWN SPOT OF HOME. An animal that sleeps the day through in the place it spawned (a woodrat in its tube,
 *  a bat's cousin in its crack) walks back to a spot beside its home, stops, and stays stopped until it wants to be up.
 *
 *  Not a block entity ({@link HomeGoal} is the beaver's house): the home is a position the animal remembers. Each animal's spot
 *  is the home plus an offset of its OWN (an angle and a radius from {@code individual}), so a den of them lies in a loose ring
 *  rather than on one block (R-pathfinding: never all on one block).
 *
 *  <h2>Cheap</h2>
 *  A countdown between looks ({@link #LOOK_EVERY} ticks), no search, no scan: the home is one field, the spot arithmetic. Lying
 *  still costs one decrement a tick. */
public final class HomeRestGoal extends Goal {
    public static final int LOOK_EVERY=20,GIVE_UP=600;
    private final PathfinderMob mob;
    private final Supplier<BlockPos> home;
    private final BooleanSupplier willing;
    private final java.util.function.DoubleSupplier individual;
    private final double speed;
    private int look,walking;
    private Vec3 spot;

    public HomeRestGoal(PathfinderMob mob,Supplier<BlockPos> home,BooleanSupplier willing,java.util.function.DoubleSupplier individual,
                        double speed) {
        this.mob=mob;this.home=home;this.willing=willing;this.individual=individual;this.speed=speed;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.JUMP));
    }

    /** The spot an individual rests at: the home's middle plus a ring of .8 to 2.4 blocks at an angle of its own. Pure. */
    public static Vec3 spotOf(BlockPos home,double individual) {
        double angle=individual*Math.PI*2*3,r=.8+1.6*((individual*13)%1);
        return new Vec3(home.getX()+.5+Math.cos(angle)*r,home.getY(),home.getZ()+.5+Math.sin(angle)*r);
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()) return false;
        if(--look>0) return false;
        look=LOOK_EVERY;
        return home.get()!=null&&willing.getAsBoolean();
    }
    @Override public boolean canContinueToUse() {return home.get()!=null&&willing.getAsBoolean();}
    @Override public void start() {
        walking=0;
        spot=spotOf(home.get(),individual.getAsDouble());
        mob.getNavigation().moveTo(spot.x,spot.y,spot.z,speed);
    }
    @Override public void stop() {mob.getNavigation().stop();spot=null;}
    @Override public void tick() {
        if(spot==null) return;
        walking++;
        double dx=mob.getX()-spot.x,dz=mob.getZ()-spot.z;
        if(dx*dx+dz*dz<1.0||walking>GIVE_UP) {mob.getNavigation().stop();return;}
        if(mob.getNavigation().isDone()&&walking%40==0) mob.getNavigation().moveTo(spot.x,spot.y,spot.z,speed);
    }
}
