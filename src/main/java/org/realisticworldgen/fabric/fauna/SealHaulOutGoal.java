package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** BIG FAUNA BF-B4 (1.5, 2.5). THE GREY SEAL'S HAUL-OUT: it leaves the water and lies on a rock, a bar or a floe, a body apart from the
 *  next seal, so a colony is a LOOSE LINE along the shore and never a pile on one block.
 *
 *  <p>{@link org.realisticworldgen.fabric.mob.HaulOutGoal} lets three animals hold one cell (a walrus heap is meant to be a heap). A seal
 *  is not: its claim ({@link #CLAIM}, BF kind 67) takes ONE animal a cell, and {@link #find} prefers a cell {@link #APART} or more away
 *  from every cell a seal already holds, with a small pull toward a cell two to four blocks from one (a colony, not a loner). Only on a
 *  beach so crowded that no spaced cell is left does it take a free cell closer than that, and even then never an occupied one.
 *
 *  <p>The destination is jittered inside its cell and reached by a {@link Spots.Approach}; the claim is refreshed while it lies there and
 *  released when it leaves. Cheap: one scan of at most {@link #SCAN_K} cells, at most every two search periods
 *  ({@link MobBehaviour#SEARCH_EVERY}). */
public final class SealHaulOutGoal extends Goal {
    /** BF claim kind of a seal's lying place (BfClaimKindsTests lists it). */
    public static final byte CLAIM=67;
    /** One seal to a cell. */
    public static final int CAPACITY=1;
    /** The least spacing, in cells (Chebyshev), the finder asks of two seals' cells: a body (.9) and a gap. */
    public static final int APART=2;
    /** A cell within this many cells of a held cell, but not nearer than {@link #APART}, is pulled toward: the colony's line. */
    public static final int COLONY=4;
    /** Score units a colony cell gains over a lonely one (the finders' unit is blocks; {@link LooseSpots#NEAR_TEMP} is 2.5). */
    public static final double COLONY_PULL=1.5;
    /** Cells a scan collects: a dozen seals at two cells apiece need a few dozen to choose from, so a colony with its near cells taken still sees
     *  spaced ones farther along the shore (nearest first, so the softmax still keeps them close). */
    public static final int SCAN_K=96;

    private final PathfinderMob mob;
    private final double speed;
    private final int reach,stayMin,stayMax;
    private final BooleanSupplier wants;
    private BlockPos spot;
    private Spots.Approach approach;
    private int resting,search,stay;

    public SealHaulOutGoal(PathfinderMob mob,double speed,int reach,int stayMin,int stayMax,BooleanSupplier wants) {
        this.mob=mob;this.speed=speed;this.reach=reach;this.stayMin=stayMin;this.stayMax=Math.max(stayMin,stayMax);this.wants=wants;
        setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP));
    }

    // ---------------------------------------------------------------- the pure finder (the tests read this)

    /** Whether two cells are closer than {@link #APART} in both horizontal axes (and within two levels): a seal's body does not fit. */
    public static boolean tooNear(BlockPos a,BlockPos b) {
        return Math.abs(a.getX()-b.getX())<APART&&Math.abs(a.getZ()-b.getZ())<APART&&Math.abs(a.getY()-b.getY())<=2;
    }
    /** Whether a cell is in the colony's reach of a held cell: not too near, but within {@link #COLONY}. */
    public static boolean colonyNear(BlockPos cell,BlockPos held) {
        if(tooNear(cell,held)) return false;
        return Math.abs(cell.getX()-held.getX())<=COLONY&&Math.abs(cell.getZ()-held.getZ())<=COLONY&&Math.abs(cell.getY()-held.getY())<=2;
    }
    /** A lying place for a seal in the water at {@code from}: the shore cells {@code isHaulOut} accepts in reach (up to
     *  {@link #SCAN_K} found from a random start), those spaced {@link #APART} from every cell another seal holds first, one picked
     *  by softmax over the distance and the colony's pull, and claimed. Null when none is free. */
    public static BlockPos find(Spots.Env env,Predicate<BlockPos> isHaulOut,Spots.Claims claims,UUID who,BlockPos from,int reach,
                                RandomSource random,long now) {
        return find(env,isHaulOut,claims,who,from,reach,random,now,COLONY_PULL);
    }
    /** {@link #find(Spots.Env,Predicate,Spots.Claims,UUID,BlockPos,int,RandomSource,long)} with the colony's pull given (a test compares it). */
    static BlockPos find(Spots.Env env,Predicate<BlockPos> isHaulOut,Spots.Claims claims,UUID who,BlockPos from,int reach,
                         RandomSource random,long now,double pull) {
        var at=from.above();
        Predicate<BlockPos> shore=c->c.getY()>=from.getY()&&c.getY()<=from.getY()+2&&isHaulOut.test(c);
        var cells=Spots.scan(env,at,reach,1,random,shore,SCAN_K);
        var held=new ArrayList<BlockPos>();
        if(claims!=null) for(var cell:claims.cells(CLAIM,now)) if(claims.holders(cell,CLAIM,who,now)>0) held.add(cell);
        var spaced=new ArrayList<BlockPos>();
        for(var cell:cells) {
            boolean crowded=false;
            for(var other:held) if(tooNear(cell,other)) {crowded=true;break;}
            if(!crowded) spaced.add(cell);
        }
        var pool=spaced.isEmpty()?cells:spaced;
        return LooseSpots.pickClaimed(random,pool,claims,CLAIM,CAPACITY,who,c->{
            double score=-Math.sqrt(c.distSqr(from));
            for(var other:held) if(colonyNear(c,other)) {score+=pull;break;}
            return score;
        },LooseSpots.NEAR_TEMP,now);
    }
    /** A haul-out cell: free air over a solid top with water beside it (the waterline), as R366 defines it. */
    private boolean haulOut(BlockPos pos) {
        var level=mob.level();
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.below()).isSolidRender()) return false;
        if(!level.getFluidState(pos).isEmpty()) return false;
        for(var side:Direction.Plane.HORIZONTAL) if(!level.getFluidState(pos.relative(side)).isEmpty()) return true;
        return false;
    }

    // ---------------------------------------------------------------- the goal

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isInWater()||mob.getTarget()!=null||!wants.getAsBoolean()) return false;
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY*2;
        var level=mob.level();
        spot=find(new Spots.LevelEnv(level),this::haulOut,Spots.Claims.of(level),mob.getUUID(),mob.blockPosition(),reach,mob.getRandom(),
                level.getGameTime());
        return spot!=null;
    }
    @Override public boolean canContinueToUse() {
        return spot!=null&&resting>=0&&(resting>0||approach!=null&&approach.state()==Spots.State.MOVING);
    }
    @Override public void start() {
        resting=0;
        stay=stayMin+mob.getRandom().nextInt(stayMax-stayMin+1);
        approach=Spots.approach(mob,Spots.jitter(new Spots.LevelEnv(mob.level()),spot,mob.getRandom(),LooseSpots.POINT_R),speed);
    }
    @Override public void tick() {
        if(spot==null) return;
        if(mob.tickCount%20==0) Spots.Claims.of(mob.level()).refresh(spot,CLAIM,mob.getUUID(),mob.level().getGameTime());
        if(resting==0) {
            var state=approach.tick();
            if(state==Spots.State.MOVING) return;
            if(state==Spots.State.GAVE_UP) {resting=-1;return;}
            mob.getNavigation().stop();
            resting=stay;
            return;
        }
        if(resting>0) resting--;
    }
    @Override public void stop() {
        if(spot!=null) Spots.Claims.of(mob.level()).release(spot,CLAIM,mob.getUUID());
        spot=null;approach=null;resting=0;mob.getNavigation().stop();
    }
    /** Whether it is out of the water and settled (the model draws it lying rather than swimming). */
    public boolean hauledOut() {return resting>0;}
    /** The ticks it has left to lie. */
    public int restLeft() {return Math.max(0,resting);}
    /** The cell it holds, or null. */
    public BlockPos spot() {return spot;}
    /** The point it was sent to, or null. */
    public Vec3 point() {return approach==null?null:approach.target();}
}
