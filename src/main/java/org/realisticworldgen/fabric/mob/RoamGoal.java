package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** A WALK ACROSS THE ANIMAL'S RANGE. Vanilla's stroll takes a big animal ten blocks and stops; a bear, a moose, a
 *  walrus on a beach, goes somewhere -- a long, purposeful walk to another part of the ground it knows, at an unhurried
 *  pace -- and then gets on with something else. This picks a place {@code shortest} to {@code longest} blocks off, kept
 *  inside {@code range} of the animal's home when it has one (so a bear's walks stay on its own ground), and walks
 *  there, giving up if the way is not getting shorter. At most once every {@code rest} ticks. */
public final class RoamGoal extends Goal {
    private final PathfinderMob mob;
    private final double speed;
    private final int shortest,longest,rest;
    private final java.util.function.DoubleSupplier range;
    private final Supplier<BlockPos> home;
    private final BooleanSupplier willing;
    private Vec3 target;
    private int timer,stalled;
    private double best;
    private long last=Long.MIN_VALUE/2;
    /** A countdown between looks, never {@code tickCount % n}: the goal selector only asks canUse on every other
     *  tick, on a parity fixed by the entity id, so a modulo of an even number never came round for half the animals
     *  in a world -- measured: every odd-numbered bear never lay down. */
    private int look;

    public RoamGoal(PathfinderMob mob,double speed,int shortest,int longest,double range,Supplier<BlockPos> home,
                    int rest,BooleanSupplier willing) {
        this(mob,speed,shortest,longest,(java.util.function.DoubleSupplier)()->range,home,rest,willing);
    }
    /** As above with a range that can change (BD-7: a bear's summer range is smaller round a den it owns). */
    public RoamGoal(PathfinderMob mob,double speed,int shortest,int longest,java.util.function.DoubleSupplier range,Supplier<BlockPos> home,
                    int rest,BooleanSupplier willing) {
        this.mob=mob;this.speed=speed;this.shortest=shortest;this.longest=longest;this.range=range;this.home=home;
        this.rest=rest;this.willing=willing;
        setFlags(EnumSet.of(Goal.Flag.MOVE));
    }
    @Override public boolean canUse() {
        if(mob.level().isClientSide()) return false;
        if(mob.tickCount-last<rest||--look>0) return false;
        look=5;
        if(!willing.getAsBoolean()) return false;
        var centre=home.get();
        for(int tries=0;tries<6;tries++) {
            var at=LandRandomPos.getPos(mob,longest,7);
            if(at==null) continue;
            double d=at.distanceTo(mob.position());
            if(d<shortest) continue;
            if(centre!=null&&at.distanceTo(Vec3.atBottomCenterOf(centre))>range.getAsDouble()) continue;
            target=at;
            return true;
        }
        last=mob.tickCount-rest/2;
        return false;
    }
    @Override public boolean canContinueToUse() {
        return target!=null&&timer<longest*30&&stalled<60&&mob.position().distanceTo(target)>2&&willing.getAsBoolean();
    }
    @Override public void start() {
        timer=0;stalled=0;best=Double.MAX_VALUE;
        mob.getNavigation().moveTo(target.x,target.y,target.z,speed);
    }
    @Override public void stop() {last=mob.tickCount+mob.getRandom().nextInt(Math.max(1,rest));target=null;mob.getNavigation().stop();}
    @Override public void tick() {
        timer++;
        double d=mob.position().distanceTo(target);
        if(d<best-.3) {best=d;stalled=0;} else stalled++;
        if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(target.x,target.y,target.z,speed);
    }
}
