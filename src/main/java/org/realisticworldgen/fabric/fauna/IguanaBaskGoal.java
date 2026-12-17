package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BaskGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Predicate;

/** BIG FAUNA BF-B10 (1.11, 2.5). THE MARINE IGUANA'S BASK: it lies flat on dark stone by the sea, and a colony lies in a HEAP, bodies
 *  touching, but never two on one block.
 *
 *  <p>{@link BaskGoal} (the shared basking goal) lays its animals on a lattice {@link BaskGoal#SPACING} (.6) apart along a log, so more than
 *  one animal shares a block; a heap that touches but never shares needs a claim of ONE animal a cell, which is what this goal takes
 *  ({@link #CLAIM}, BF kind 76, {@link #CAPACITY} 1) through {@link LooseSpots#pickClaimed}. It borrows the shared goal's pure sun rules
 *  ({@link BaskGoal#sunUp}, {@link BaskGoal#sunYaw}) so the iguana faces the sun as the lizard does.
 *
 *  <p>{@link #find} prefers a free cell that TOUCHES a cell another iguana holds ({@link #touches}), by {@link #HEAP_PULL} score units
 *  over a lonely one, so the first iguana on a rock starts a heap and the rest add to it; where the rock has no touching cell left it takes
 *  the next best free one, and never an occupied one.
 *
 *  <p>The destination is a point jittered inside its cell ({@link Spots#jitter}) and reached by a {@link Spots.Approach}; the claim is
 *  refreshed while it lies there and released when it leaves. Cheap: one scan of at most {@link #SCAN_K} cells, at most every
 *  {@link #SEARCH_EVERY} ticks (a countdown, so it does not depend on which tick the selector asks). */
public final class IguanaBaskGoal extends Goal {
    /** BF claim kind of an iguana's lying place (BfClaimKindsTests lists it). */
    public static final byte CLAIM=76;
    /** One iguana to a cell: the heap touches but never shares a block. */
    public static final int CAPACITY=1;
    /** Score units a cell touching a held one gains over a lonely one ({@link LooseSpots#NEAR_TEMP} is 2.5). */
    public static final double HEAP_PULL=2.5;
    /** Cells a scan collects. */
    public static final int SCAN_K=64;
    /** Ticks between two looks for a rock, and the longest the walk to it may take. */
    public static final int SEARCH_EVERY=40,WALK_LIMIT=500;
    /** How long it idles after a bask before it looks again, ticks. */
    public static final int REST_MIN=100,REST_MAX=400;

    /** What the animal does with the goal's state: it draws the flat, splayed pose while {@link #bask} is on. */
    public interface Basker {void bask(boolean on);}

    // ---------------------------------------------------------------- the rock

    /** The dark stone of 1.11: basalt, smooth basalt, blackstone, tuff, obsidian and stone. */
    public static boolean baskRock(BlockState state) {
        return state.is(Blocks.BASALT)||state.is(Blocks.SMOOTH_BASALT)||state.is(Blocks.BLACKSTONE)||state.is(Blocks.TUFF)
                ||state.is(Blocks.OBSIDIAN)||state.is(Blocks.STONE);
    }

    // ---------------------------------------------------------------- the pure finder (the tests read this)

    /** Whether {@code cell} touches {@code held}: a neighbour on the same level or one level apart, never the same cell. */
    public static boolean touches(BlockPos cell,BlockPos held) {
        if(cell.getX()==held.getX()&&cell.getZ()==held.getZ()&&cell.getY()==held.getY()) return false;
        return Math.abs(cell.getX()-held.getX())<=1&&Math.abs(cell.getZ()-held.getZ())<=1&&Math.abs(cell.getY()-held.getY())<=1;
    }
    /** A lying place for an iguana at {@code from}: the cells {@code isRock} accepts in reach (up to {@link #SCAN_K} found from a random
     *  start), one picked by softmax over the distance and the heap's pull, and claimed. Null when none is free. */
    public static BlockPos find(Spots.Env env,Predicate<BlockPos> isRock,Spots.Claims claims,UUID who,BlockPos from,int reach,
                                RandomSource random,long now) {
        return find(env,isRock,claims,who,from,reach,random,now,HEAP_PULL);
    }
    /** {@link #find(Spots.Env,Predicate,Spots.Claims,UUID,BlockPos,int,RandomSource,long)} with the heap's pull given (a test compares it). */
    static BlockPos find(Spots.Env env,Predicate<BlockPos> isRock,Spots.Claims claims,UUID who,BlockPos from,int reach,
                         RandomSource random,long now,double pull) {
        var cells=Spots.scan(env,from,reach,2,random,isRock,SCAN_K);
        var held=new ArrayList<BlockPos>();
        if(claims!=null) for(var cell:claims.cells(CLAIM,now)) if(claims.holders(cell,CLAIM,who,now)>0) held.add(cell);
        return LooseSpots.pickClaimed(random,cells,claims,CLAIM,CAPACITY,who,c->{
            double score=-Math.sqrt(c.distSqr(from));
            for(var other:held) if(touches(c,other)) {score+=pull;break;}
            return score;
        },LooseSpots.NEAR_TEMP,now);
    }

    // ---------------------------------------------------------------- the goal

    private final PathfinderMob mob;
    private final Basker basker;
    private final double speed;
    private final int reach;
    private final BooleanSupplier wants;
    private final IntSupplier length;
    private BlockPos spot;
    private Vec3 point;
    private Spots.Approach approach;
    private int search,walking,resting;
    private boolean lying;
    private long coolUntil;

    public IguanaBaskGoal(PathfinderMob mob,Basker basker,double speed,int reach,BooleanSupplier wants,IntSupplier length) {
        this.mob=mob;this.basker=basker;this.speed=speed;this.reach=reach;this.wants=wants;this.length=length;
        setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP));
    }

    /** A cell it can lie on: free air over dark stone, a free block over that, and the sky open over it (it lies in the sun). */
    private boolean rock(BlockPos pos) {
        var level=mob.level();
        if(!level.getBlockState(pos).isAir()||!level.getFluidState(pos).isEmpty()) return false;
        if(!baskRock(level.getBlockState(pos.below()))) return false;
        return level.canSeeSky(pos);
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isAlive()||mob.getTarget()!=null||!wants.getAsBoolean()) return false;
        var level=mob.level();
        if(level.getGameTime()<coolUntil||--search>0) return false;
        search=SEARCH_EVERY;
        spot=find(new Spots.LevelEnv(level),this::rock,Spots.Claims.of(level),mob.getUUID(),mob.blockPosition(),reach,mob.getRandom(),
                level.getGameTime());
        return spot!=null;
    }
    @Override public boolean canContinueToUse() {
        if(spot==null||!mob.isAlive()||mob.getTarget()!=null||mob.hurtTime>0||!wants.getAsBoolean()) return false;
        return lying?resting>0:walking<WALK_LIMIT&&approach!=null;
    }
    @Override public void start() {
        lying=false;walking=0;resting=0;
        point=Spots.jitter(new Spots.LevelEnv(mob.level()),spot,mob.getRandom(),LooseSpots.POINT_R);
        approach=Spots.approach(mob,point,speed);
    }
    @Override public void tick() {
        if(spot==null) return;
        var level=mob.level();
        if(mob.tickCount%20==0) Spots.Claims.of(level).refresh(spot,CLAIM,mob.getUUID(),level.getGameTime());
        if(!lying) {
            walking++;
            if(approach==null) return;
            var state=approach.tick();
            if(state==Spots.State.MOVING) return;
            if(state==Spots.State.GAVE_UP) {walking=WALK_LIMIT;return;}
            lying=true;
            resting=Math.max(1,length.getAsInt());
            mob.getNavigation().stop();
        }
        mob.getNavigation().stop();
        mob.setDeltaMovement(Vec3.ZERO);
        if(point!=null&&mob.position().distanceToSqr(point)>.01) mob.setPos(point.x,mob.getY(),point.z);
        float yaw=BaskGoal.sunYaw(level.getDefaultClockTime());
        mob.setYRot(yaw);mob.setYBodyRot(yaw);mob.setYHeadRot(yaw);
        basker.bask(true);
        resting--;
    }
    @Override public void stop() {
        var level=mob.level();
        if(spot!=null) Spots.Claims.of(level).release(spot,CLAIM,mob.getUUID());
        basker.bask(false);
        spot=null;point=null;approach=null;lying=false;resting=0;
        coolUntil=level.getGameTime()+REST_MIN+mob.getRandom().nextInt(REST_MAX-REST_MIN+1);
        mob.getNavigation().stop();
    }

    /** Whether it is out and lying (the model draws it flat). */
    public boolean lying() {return lying;}
    /** The cell it holds, or null. */
    public BlockPos spot() {return spot;}
    /** Ticks it has left to lie. */
    public int restLeft() {return Math.max(0,resting);}
}
