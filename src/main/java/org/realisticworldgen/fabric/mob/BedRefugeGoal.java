package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import java.util.EnumSet;
import java.util.function.Predicate;

/** CRAYFISH 2.1.1. Out of its active hours an animal of the stream bed goes to a REFUGE and stays until they come
 *  round: a crayfish under a stone, in a crevice, under sunk wood.
 *
 *  A refuge ({@link #isRefuge}) is a water cell on the bed with at least two of its four sides, or the block over it, in a
 *  block tag the animal names. It is found by expanding rings to {@code look} blocks (dy -2 to +1), at a state change and
 *  at most every {@code every} ticks, remembered ({@link MobBehaviour.Keeps}) and saved. The animal walks there and BACKS
 *  IN for the last 1.5 blocks -- the body turned to face away from it, the gait reversed -- then sits hidden.
 *
 *  With none in reach it DIGS into a soft bed instead ({@link MobBehaviour.Burrower}): a shallow sink, so claws and
 *  antennae still show -- the bank burrow of a real crayfish. */
public class BedRefugeGoal extends Goal {
    /** What it is doing about hiding, for the model. */
    public enum Hiding {NONE,BACK,HIDE,DIG}
    /** What the animal gives the goal. */
    public interface Hider extends MobBehaviour.Keeps,MobBehaviour.Burrower {
        /** Its active hours: the goal runs while this is false. */
        boolean upAndAbout();
        void setHiding(Hiding hiding);
        /** The blocks that make a refuge. */
        Predicate<BlockState> refuge();
        /** ABUNDANCE 2.1 A. Whether it is running for cover NOW (a hunter has started on it): the goal then looks again
         *  every {@link #URGENT_EVERY} ticks instead of every {@code every}. Default: never. */
        default boolean urgent() {return false;}
    }

    /** How near the target counts as backing in, and how near as arrived. */
    public static final double BACK_FROM=1.5,ARRIVED=.3;
    /** How deep the bank burrow goes (a shallow sink: claws and antennae show) and how many ticks it takes. */
    public static final float DIG_DEPTH=.6F;
    public static final int DIG_TICKS=14;
    /** How often, in ticks, an URGENT hider looks for cover again (a flip preempts its run; it must not wait the long throttle). */
    public static final int URGENT_EVERY=10;
    /** The search throttle, pure: whether a search is due {@code tick} ticks in when the last one was at
     *  {@code lastSearch}. An urgent hider is throttled by {@link #URGENT_EVERY}, an ordinary one by {@code every}. */
    public static boolean searchDue(boolean urgent,int tick,int lastSearch,int every) {
        return tick-lastSearch>=(urgent?Math.min(URGENT_EVERY,every):every);
    }
    /** Backing-in speed in blocks a tick. */
    static final double BACK_SPEED=.045;

    // ---------------------------------------------------------------- the predicate and the search, pure over a level

    /** Open water over a solid bed. Waterlogged obstacles cannot be entered. */
    public static boolean bedCell(LevelReader level,BlockPos pos) {
        if(!level.hasChunkAt(pos)) return false;
        var state=level.getBlockState(pos);
        return state.getFluidState().is(Fluids.WATER)&&state.getCollisionShape(level,pos).isEmpty()
                &&level.getBlockState(pos.below()).isSolid();
    }
    /** Whether {@code pos} is a refuge: a bed cell with two or more of its four sides, or the block above, in the tag. */
    public static boolean isRefuge(LevelReader level,BlockPos pos,Predicate<BlockState> inTag) {
        if(!bedCell(level,pos)) return false;
        if(inTag.test(level.getBlockState(pos.above()))) return true;
        int sides=0;
        for(Direction d:Direction.Plane.HORIZONTAL) if(inTag.test(level.getBlockState(pos.relative(d)))) sides++;
        return sides>=2;
    }
    /** The nearest refuge in expanding rings round {@code from}, or null. */
    public static BlockPos find(LevelReader level,BlockPos from,int look,Predicate<BlockState> inTag) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=0;r<=look;r++) {
            BlockPos best=null;double closest=Double.MAX_VALUE;
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                for(int dy=-2;dy<=1;dy++) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    if(!isRefuge(level,cursor,inTag)) continue;
                    double d=cursor.distSqr(from);
                    if(d<closest) {closest=d;best=cursor.immutable();}
                }
            }
            if(best!=null) return best;
        }
        return null;
    }

    /** BIRDS-NESTS 2.7 (BN-6). A refuge chosen LOOSELY: up to eight in reach by a ring scan from a random start, one by softmax over
     *  the distance, claimed (two crayfish to a stone). {@link #find} is the nearest-first search (kept for its tests and any caller
     *  that wants only the nearest): used to send animals, it put every crayfish of a stream under the same stone. */
    public static BlockPos findLoose(LevelReader level,Spots.Claims claims,java.util.UUID who,BlockPos from,int look,
                                     Predicate<BlockState> inTag,net.minecraft.util.RandomSource random,long now) {
        return LooseSpots.nearby(new Spots.LevelEnv(level),claims,LooseSpots.HIDE,LooseSpots.HIDE_CAPACITY,who,from,look,2,random,
                c->c.getY()>=from.getY()-2&&c.getY()<=from.getY()+1&&isRefuge(level,c,inTag),now);
    }

    // ---------------------------------------------------------------- the goal

    private enum Mode {GO,BACK,HIDE,DIG}
    private final PathfinderMob mob;
    private final Hider hider;
    private final double speed;
    private final int look,every;
    private BlockPos target;
    /** Where in the refuge cell it backs in to (a point inside the cell, not its centre) and the cell it holds a claim on. */
    private net.minecraft.world.phys.Vec3 hideAt;
    /** The walk to the refuge: a path to its block, then a steer to the exact point it backs in at. */
    private Spots.Approach walk;
    private Mode mode;
    private int lastSearch=-1_000_000,depth,pathAt;

    public <M extends PathfinderMob & Hider> BedRefugeGoal(M mob,double speed,int look,int every) {
        this.mob=mob;this.hider=mob;this.speed=speed;this.look=look;this.every=every;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    @Override public boolean canUse() {
        if(hider.upAndAbout()||!mob.isInWater()) return false;
        if(!searchDue(hider.urgent(),mob.tickCount,lastSearch,every)) return false;
        lastSearch=mob.tickCount;
        var level=mob.level();
        var kept=hider.kept();
        var claims=Spots.Claims.of(level);
        long now=level.getGameTime();
        BlockPos found=kept!=null&&kept.closerThan(mob.blockPosition(),look+4)&&isRefuge(level,kept,hider.refuge())
                &&claims.claim(kept,LooseSpots.HIDE,mob.getUUID(),LooseSpots.HIDE_CAPACITY,now)?kept
                :findLoose(level,claims,mob.getUUID(),mob.blockPosition(),look,hider.refuge(),mob.getRandom(),now);
        if(found!=null) {
            target=found;mode=Mode.GO;
            hideAt=LooseSpots.point(found,found.getY(),mob.getRandom(),LooseSpots.POINT_R);
            return true;
        }
        // None in reach: dig into the bed where it stands.
        var here=mob.blockPosition();
        if(bedCell(level,here)&&hider.canBurrowInto(level.getBlockState(here.below()))) {target=here;mode=Mode.DIG;hideAt=null;return true;}
        return false;
    }
    private boolean hasBed() {
        return target!=null&&bedCell(mob.level(),target);
    }
    @Override public boolean canContinueToUse() {
        if(hider.upAndAbout()||!hasBed()) return false;
        if(mode==Mode.GO&&walk!=null&&walk.state()!=Spots.State.MOVING&&flatDistance()>BACK_FROM) return false;
        return true;
    }
    @Override public boolean isInterruptable() {return mode!=Mode.BACK;}
    @Override public void start() {
        depth=0;pathAt=0;
        walk=mode==Mode.GO?Spots.approach(mob,hideAt,speed):null;
    }
    private double flatDistance() {return Math.hypot((hideAt!=null?hideAt.x:target.getX()+.5)-mob.getX(),(hideAt!=null?hideAt.z:target.getZ()+.5)-mob.getZ());}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void tick() {
        if(!hasBed()) {stop();return;}
        switch(mode) {
            case GO -> {
                if(flatDistance()<=BACK_FROM) {mode=Mode.BACK;mob.getNavigation().stop();}
                else if(walk!=null) walk.tick();
            }
            case BACK -> {
                hider.setHiding(Hiding.BACK);
                double dx=(hideAt!=null?hideAt.x:target.getX()+.5)-mob.getX(),dz=(hideAt!=null?hideAt.z:target.getZ()+.5)-mob.getZ(),d=Math.hypot(dx,dz);
                if(d<=ARRIVED) {mode=Mode.HIDE;hider.keep(target);}
                else {
                    // Facing AWAY from the refuge, going into it tail first.
                    float away=net.minecraft.util.Mth.wrapDegrees((float)(Math.atan2(dz,dx)*(180/Math.PI))-90+180);
                    mob.setYRot(away);mob.yBodyRot=away;mob.yHeadRot=away;
                    var v=mob.getDeltaMovement();
                    mob.setDeltaMovement(dx/d*BACK_SPEED,v.y,dz/d*BACK_SPEED);
                }
            }
            case HIDE -> {
                if(mob.tickCount%20==0) Spots.Claims.of(mob.level()).refresh(target,LooseSpots.HIDE,mob.getUUID(),mob.level().getGameTime());
                hider.setHiding(Hiding.HIDE);
                var v=mob.getDeltaMovement();
                mob.setDeltaMovement(v.x*.2,v.y,v.z*.2);
            }
            case DIG -> {
                mob.getNavigation().stop();
                depth=Math.min(DIG_TICKS,depth+1);
                hider.setHiding(depth>0?Hiding.DIG:Hiding.NONE);
                hider.setBurrowing(DIG_DEPTH*depth/DIG_TICKS);
                var v=mob.getDeltaMovement();
                mob.setDeltaMovement(v.x*.2,v.y,v.z*.2);
            }
        }
    }
    @Override public void stop() {
        if(target==null) return;
        hider.setHiding(Hiding.NONE);
        hider.setBurrowing(0);
        mob.getNavigation().stop();
        if(mode==Mode.GO) lastSearch=mob.tickCount;
        Spots.Claims.of(mob.level()).release(target,LooseSpots.HIDE,mob.getUUID());
        target=null;hideAt=null;walk=null;depth=0;
    }
}
