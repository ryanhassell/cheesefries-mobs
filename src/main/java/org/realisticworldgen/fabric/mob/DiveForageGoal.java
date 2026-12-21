package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;

/** R296 and every animal that feeds on the bottom and eats at the top: A DIVE FOR FOOD. A sea otter going down for an
 *  urchin, an eider for mussels, a walrus for clams, a grebe, a cormorant, a diving duck.
 *
 *  Three stages, each a piece of steering and nothing else: DOWN to a floor worth working, WORK the floor there for a
 *  while, UP to the surface with what it found. Where the floor is and what it offers are found ONCE, when the dive is
 *  decided -- a handful of columns within reach, each walked down to the first solid block -- and the animal's own
 *  {@link Forager#prey} says what that floor gives it (an urchin on the rock, a clam in the sand, a crab under a stone),
 *  so the goal knows nothing about any animal's diet. What happens to the prey when it is taken, and what the animal does
 *  with it once it is up, belong to the animal; this goal only brings it up.
 *
 *  It steers by the move control's wanted position, not a path: in open water that is the cheap and right thing
 *  ({@link SwimControl}), and it is what pitches the animal nose down on the way down and nose up on the way back.
 *
 *  Cheap: a dive is decided at most once every {@link MobBehaviour#SEARCH_EVERY} ticks, the search is at most
 *  {@code tries} columns of at most {@code deepest} blocks, and nothing is searched while a dive is running. */
public class DiveForageGoal<P> extends Goal {
    public enum Stage {NONE,DOWN,WORK,UP}

    /** The animal's half. */
    public interface Forager<P> {
        /** Whether it wants to go down at all. */
        boolean hungry();
        /** What this floor offers -- the solid block {@code floor}, with the water over it -- or null for nothing. */
        P prey(ServerLevel level,BlockPos floor);
        /** It has worked the floor long enough: take the prey. */
        void take(ServerLevel level,BlockPos floor,P prey);
        /** Where the dive has got to, for the animal's synced state. */
        void stage(Stage stage);
        /** The top of the water over the animal, world y. */
        double surface();
    }

    private final PathfinderMob mob;
    private final Forager<P> forager;
    private final double speed,look;
    private final int tries,deepest,work;
    private BlockPos floor;
    private BlockState selectedFloor;
    private P prey;
    private Stage stage=Stage.NONE;
    private int timer,wait;

    /** @param look how far out, in blocks, it looks for a floor; {@code tries} how many columns; {@code deepest} how deep.
     *  @param work how many ticks it works the floor. */
    public DiveForageGoal(PathfinderMob mob,Forager<P> forager,double speed,double look,int tries,int deepest,int work) {
        this.mob=mob;this.forager=forager;this.speed=speed;this.look=look;this.tries=tries;this.deepest=deepest;this.work=work;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    @Override public boolean canUse() {
        if(!mob.isInWater()||mob.isPassenger()||!forager.hungry()) return false;
        if(wait>0) {wait--;return false;}
        wait=MobBehaviour.SEARCH_EVERY;
        if(mob.getY()<forager.surface()-1.5) return false;
        return seek();
    }
    /** A floor worth working: a few tries at columns within reach, each walked down from the animal to the first solid
     *  block, and the first whose floor offers something wins. */
    private boolean seek() {
        var level=MobBehaviour.serverLevel(mob);
        var cursor=new BlockPos.MutableBlockPos();
        for(int k=0;k<tries;k++) {
            double angle=mob.getRandom().nextDouble()*Math.PI*2,reach=1+mob.getRandom().nextDouble()*look;
            int x=Mth.floor(mob.getX()+Math.cos(angle)*reach),z=Mth.floor(mob.getZ()+Math.sin(angle)*reach);
            if(!level.isLoaded(cursor.set(x,mob.getBlockY(),z))) continue;
            for(int y=Mth.floor(mob.getY());y>mob.getY()-deepest;y--) {
                cursor.set(x,y,z);
                var state=level.getBlockState(cursor);
                if(state.isAir()||state.getFluidState().is(FluidTags.WATER)&&state.getCollisionShape(level,cursor).isEmpty()) continue;
                if(!state.isFaceSturdy(level,cursor,Direction.UP)
                        &&!level.getBlockState(cursor.below()).isFaceSturdy(level,cursor.below(),Direction.UP)) break;
                // Some species reserve the site in prey(). Check the water before making a claim.
                if(!level.getFluidState(cursor.above()).is(FluidTags.WATER)) break;
                P found=forager.prey(level,cursor.immutable());
                if(found!=null) {
                    floor=cursor.immutable();selectedFloor=state;prey=found;return true;
                }
                break;
            }
        }
        return false;
    }
    @Override public boolean canContinueToUse() {return stage!=Stage.NONE&&mob.isInWater()&&!mob.isPassenger();}
    @Override public void start() {to(Stage.DOWN);}
    /** A diver that lost its food can swim back up normally without collecting the old find. */
    protected final void surfaceEmpty() {
        if(stage==Stage.DOWN||stage==Stage.WORK) to(Stage.UP);
    }
    private void to(Stage next) {stage=next;timer=0;forager.stage(next);}
    @Override public boolean requiresUpdateEveryTick() {return true;}

    static Stage descent(double distanceSqr,int elapsed) {
        if(distanceSqr<1.3) return Stage.WORK;
        return elapsed>260?Stage.UP:Stage.DOWN;
    }

    static boolean canFinish(double distanceSqr,boolean waterAbove,BlockState selected,BlockState current) {
        return distanceSqr<1.3&&waterAbove&&selected==current;
    }

    @Override public void tick() {
        timer++;
        switch(stage) {
            case DOWN->{
                double x=floor.getX()+.5,y=floor.getY()+1.15,z=floor.getZ()+.5;
                mob.getMoveControl().setWantedPosition(x,y,z,speed);
                var next=descent(mob.distanceToSqr(x,y,z),timer);
                if(next!=Stage.DOWN) to(next);
            }
            case WORK->{
                // Held at the rock, nose to it, working: the move control is told to stay where the rock is.
                mob.getMoveControl().setWantedPosition(floor.getX()+.5,floor.getY()+1.15,floor.getZ()+.5,.4);
                mob.getLookControl().setLookAt(floor.getX()+.5,floor.getY()+.5,floor.getZ()+.5);
                if(timer>=work) {
                    var level=MobBehaviour.serverLevel(mob);
                    if(mob.isInWater()&&!mob.isPassenger()&&level.isLoaded(floor)
                            &&canFinish(mob.distanceToSqr(floor.getX()+.5,floor.getY()+1.15,floor.getZ()+.5),
                            level.getFluidState(floor.above()).is(FluidTags.WATER),selectedFloor,level.getBlockState(floor)))
                        forager.take(level,floor,prey);
                    to(Stage.UP);
                }
            }
            case UP->{
                double top=forager.surface();
                mob.getMoveControl().setWantedPosition(mob.getX(),top-.2,mob.getZ(),speed);
                if(mob.getY()>=top-.9||timer>260) to(Stage.NONE);
            }
            case NONE->{}
        }
    }
    @Override public void stop() {
        if(stage!=Stage.NONE) to(Stage.NONE);
        floor=null;selectedFloor=null;prey=null;
    }
    public Stage stage() {return stage;}
}
