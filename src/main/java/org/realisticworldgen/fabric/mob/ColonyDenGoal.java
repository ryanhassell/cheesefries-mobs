package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;
import java.util.function.BooleanSupplier;

/** R401. THE COLONY, AND THE HOLE THEY ALL SLEEP IN.
 *
 *  "Several share one hollow and pile up to keep warm, so finding one usually means finding a colony." That sentence is
 *  two behaviours and this goal is both of them.
 *
 *  <h2>The den</h2>
 *  The right den is R303's tree hollow, and R303 is not on this branch, so the den is asked for through
 *  {@link CanopyLife#hollowNear} -- one seam, one method -- and until that branch lands the answer is always null. The
 *  FALLBACK is honest about being one and is a real place rather than a pretend hollow: a fork high in a tree, with
 *  bark on one side and leaves over it, which is where a glider builds a leaf nest when there is no hollow going. A
 *  player watching a colony with R303 absent sees them pile into the crown of a tree instead of into a hole in it. When
 *  R303 lands they move into the hole and {@link CanopyLife#denned} tells it they are there, so the woodpecker can be
 *  refused its own hollow -- which is R401's "competes with the woodpecker for them", from this side of it.
 *
 *  <h2>The pile</h2>
 *  The colony is not a list and is not a leader-and-followers: gliders in a den are simply gliders that chose the same
 *  den, and the pile is what you get when several small animals all want the same block. So the second glider to
 *  arrive ADOPTS the den of the first it can see, which is one bounded entity query on a long cooldown, and they
 *  converge. That is also why finding one usually finds the colony: they all walk home to the same tree.
 *
 *  <h2>Nocturnal</h2>
 *  {@code sleepy} is the animal's, because only the animal knows what time it is and whether it has been disturbed.
 *  A glider that is sleepy and at its den is ASLEEP -- curled with the tail over its face -- not merely stationary. */
public final class ColonyDenGoal extends Goal {
    /** How far it looks for a hollow and for a neighbour's den, how often, and how close counts as home. */
    public static final int RANGE=24,THINK_EVERY=100,HOME=2;
    /** How far up a tree the fallback leaf nest is looked for. */
    public static final int NEST_UP=24;
    /** How many gliders may be counted in one den: past this, one more is a crowd and not a colony. */
    public static final int COLONY_MOST=8;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final MobBehaviour.Keeps keeps;
    private final double speed;
    private final BooleanSupplier sleepy;
    private int think,told;
    /** BIRDS-NESTS 2.7 (BN-6): this glider's own point in the shared den, the den it was worked out for, and the walk to it. */
    private Vec3 slotFor;
    private BlockPos slotDen;
    private Spots.Approach approach;

    public ColonyDenGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps keeps,double speed,
            BooleanSupplier sleepy) {
        this.mob=mob;this.busy=busy;this.keeps=keeps;this.speed=speed;this.sleepy=sleepy;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isAlive()||!sleepy.getAsBoolean()||mob.isPassenger()) return false;
        if(keeps.kept()!=null) return reachable(keeps.kept());
        if(--think>0) return false;
        think=THINK_EVERY;
        var den=findDen();
        if(!reachable(den)) return false;
        keeps.keep(den);
        return true;
    }
    private boolean reachable(BlockPos den) {
        // Leave room for the return glide, but never read a remote den after transport.
        return den!=null&&mob.blockPosition().closerThan(den,2*RANGE)&&mob.level().isLoaded(den);
    }
    @Override public boolean canContinueToUse() {
        var den=keeps.kept();
        return mob.isAlive()&&!mob.isPassenger()&&sleepy.getAsBoolean()&&reachable(den)
                &&(slotDen==null||slotDen.equals(den));
    }
    @Override public void stop() {
        if(slotDen==null) return;
        var den=slotDen;
        slotDen=null;slotFor=null;approach=null;
        busy.setDoing(MobBehaviour.Doing.IDLE);
        mob.getNavigation().stop();
        // Leaving tells R303 the hollow has one fewer in it, so an empty hollow goes back to the woodpecker.
        if(told>0) {CanopyLife.denned(mob.level(),den,Math.max(0,told-1));told=0;}
    }
    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        var den=keeps.kept();
        // BIRDS-NESTS 2.7 (BN-6): the den is shared (a colony chooses the same tree) but each glider lies at its OWN slot of it,
        // a golden-angle point round the den cell by its rank among the colony, not on one block.
        if(slotFor==null||!den.equals(slotDen)) {
            slotDen=den;
            var kin=new java.util.ArrayList<Spots.Kin>();
            for(var other:neighbours(den)) kin.add(new Spots.Kin(other.getUUID(),other.position()));
            slotFor=denSlot(new Spots.LevelEnv(mob.level()),mob.getUUID(),den,kin,mob.getRandom());
            approach=Spots.approach(mob,slotFor,speed);
        }
        if(!mob.blockPosition().closerThan(den,HOME)||approach.state()==Spots.State.MOVING&&!Spots.arrived(mob,slotFor,.6)) {
            busy.setDoing(MobBehaviour.Doing.IDLE);
            approach.tick();
            if(approach.state()==Spots.State.MOVING) return;
            if(!mob.blockPosition().closerThan(den,HOME)) {slotFor=null;return;}   // gave up short of the den: try a fresh slot
        }
        mob.getNavigation().stop();
        busy.setDoing(MobBehaviour.Doing.SLEEP);
        // The pile is counted rather than arranged: how many of them are in this den right now is what R303 wants to
        // know and what the model uses to curl tighter when it is crowded.
        if(told==0||mob.tickCount%THINK_EVERY==0) {
            int count=Math.min(COLONY_MOST,neighbours(den).size()+1);
            if(count!=told) {told=count;CanopyLife.denned(mob.level(),den,count);}
        }
    }

    /** The point a glider lies at in a den: the {@link Spots#slot} of its rank among the colony round the den cell's centre,
     *  if that point is open air, else a jittered point of the cell itself. Pure over the environment, so it is tested. */
    public static Vec3 denSlot(Spots.Env env,java.util.UUID self,BlockPos den,java.util.List<Spots.Kin> kin,net.minecraft.util.RandomSource random) {
        var centre=new Vec3(den.getX()+.5,env.topY(den),den.getZ()+.5);
        var slot=Spots.slot(self,centre,kin,.7);
        if(env.openAt(slot.x,slot.y,slot.z)) return slot;
        return Spots.jitter(env,den,random,.3);
    }

    /** How many of its own kind are already in this den. Bounded, and only run on the cooldown. */
    private List<? extends PathfinderMob> neighbours(BlockPos den) {
        var box=new AABB(den).inflate(HOME+1);
        return mob.level().getEntitiesOfClass(mob.getClass(),box,other->other!=mob&&other.isAlive());
    }

    /** R303 first, then a fork with leaves over it, then nothing. Adopting a neighbour's den comes BEFORE either: a
     *  colony is several animals choosing the same place, and the cheapest way to choose the same place is to choose
     *  the one somebody already chose. */
    private BlockPos findDen() {
        var mine=adopted();
        if(mine!=null) return mine;
        // R303 SEAM. The real answer when the hollows branch lands.
        var hollow=CanopyLife.hollowNear(mob.level(),mob.blockPosition(),RANGE);
        if(hollow!=null) return hollow;
        return leafNest();
    }
    /** The den of a glider nearby that already has one. */
    private BlockPos adopted() {
        var box=mob.getBoundingBox().inflate(RANGE,8,RANGE);
        for(var other:mob.level().getEntitiesOfClass(mob.getClass(),box,o->o!=mob&&o.isAlive())) {
            if(other instanceof MobBehaviour.Keeps k&&reachable(k.kept())) return k.kept();
        }
        return null;
    }
    /** A FORK IN A CROWN: bark beside it, leaves over it, air in it. Searched up the nearest trunk rather than over
     *  the wood, because it is a place on a tree and a tree is a column. */
    private BlockPos leafNest() {
        var level=mob.level();
        var trunk=Trees.trunkSpot(mob,ClimbTrunkGoal.RANGE,3);
        if(trunk==null) return null;
        var top=Trees.topOfTrunk(level,trunk,NEST_UP);
        // Every fork in the top six blocks (bark beside it, leaves over it, air in it), one at random: the old search took the
        // first of four directions at the top, so every glider of a wood chose the same cell of the same tree.
        var forks=new java.util.ArrayList<BlockPos>();
        var cursor=new BlockPos.MutableBlockPos();
        for(int y=top.getY();y>top.getY()-6&&y>trunk.getY();y--) {
            for(var way:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                cursor.set(trunk.getX()+way.getStepX(),y,trunk.getZ()+way.getStepZ());
                if(!level.getBlockState(cursor).isAir()) continue;
                if(!Trees.canopy(level.getBlockState(cursor.above()))) continue;
                forks.add(cursor.immutable());
            }
        }
        return forks.isEmpty()?null:forks.get(mob.getRandom().nextInt(forks.size()));
    }
}
