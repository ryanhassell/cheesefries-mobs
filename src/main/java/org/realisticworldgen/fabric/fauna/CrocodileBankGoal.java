package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BaskGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Predicate;

/** BIG FAUNA BF-B8 (1.9). THE CROCODILE'S BANK: it comes out of the water by day onto a sand, gravel or mud bank or bar, one animal to a cell and a
 *  body apart from the next, lies there, opens its jaws after a minute, and SLIDES BACK INTO THE WATER when a person comes within
 *  {@link #SLIDE_WITHIN} blocks (or when it is hurt). The sun is {@link BaskGoal#sunUp} (day, no rain), as the lizard's and the turtle's.
 *
 *  <p>The claim ({@link #CLAIM}, BF kind 74, listed in {@code BfClaimKindsTests}) takes ONE crocodile a cell, and the finder prefers a cell
 *  {@link #APART} or more from every cell another holds, so a heap of three on one bar lies in a loose row and never on one block. The
 *  destination is jittered inside its cell and reached by a {@link Spots.Approach}. Cheap: one scan of at most {@link #SCAN_K} cells, at most
 *  every two search periods; the disturbance is looked for every fifth tick. */
public final class CrocodileBankGoal extends Goal {
    /** BF claim kind of a crocodile's lying place. */
    public static final byte CLAIM=74;
    /** One crocodile to a cell, and the cells (Chebyshev) two bodies keep apart. */
    public static final int CAPACITY=1,APART=2;
    /** A cell collects up to this many candidates; how far it looks for a bank; how many ticks lying before the jaws open. */
    public static final int SCAN_K=64,REACH=14,GAPE_AFTER=1200;
    /** How long it lies (ticks): 2 to 5 minutes. */
    public static final int STAY_MIN=2400,STAY_MAX=6000;
    /** A person this close sends it into the water. */
    public static final double SLIDE_WITHIN=6;
    /** Day hours a crocodile hauls out (the lizard's own window). */
    public static final int SUN_FROM=500,SUN_TO=11500;

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** Whether a block is a bank to lie on: sand (all colours), gravel, mud or clay. */
    public static boolean bankBlock(BlockState state) {
        return state.is(BlockTags.SAND)||state.is(Blocks.GRAVEL)||state.is(Blocks.MUD)||state.is(Blocks.CLAY)||state.is(Blocks.SUSPICIOUS_GRAVEL);
    }
    /** Whether two cells are closer than {@link #APART} in both horizontal axes (and within two levels): a body (1.45) does not fit. */
    public static boolean tooNear(BlockPos a,BlockPos b) {
        return Math.abs(a.getX()-b.getX())<APART&&Math.abs(a.getZ()-b.getZ())<APART&&Math.abs(a.getY()-b.getY())<=2;
    }
    /** A lying place for a crocodile at {@code from}: the bank cells {@code bank} accepts in reach, those spaced {@link #APART} from every cell
     *  another crocodile holds first, one picked by softmax over the distance, and claimed. Null when none is free. */
    public static BlockPos find(Spots.Env env,Predicate<BlockPos> bank,Spots.Claims claims,UUID who,BlockPos from,int reach,RandomSource random,
                                long now) {
        var cells=Spots.scan(env,from.above(),reach,2,random,bank,SCAN_K);
        var held=new ArrayList<BlockPos>();
        if(claims!=null) for(var cell:claims.cells(CLAIM,now)) if(claims.holders(cell,CLAIM,who,now)>0) held.add(cell);
        var spaced=new ArrayList<BlockPos>();
        for(var cell:cells) {
            boolean crowded=false;
            for(var other:held) if(tooNear(cell,other)) {crowded=true;break;}
            if(!crowded) spaced.add(cell);
        }
        // A crowded bar gives nothing rather than a shared cell: the loose row never becomes a pile.
        return LooseSpots.pickClaimed(random,spaced,claims,CLAIM,CAPACITY,who,c->-Math.sqrt(c.distSqr(from)),LooseSpots.NEAR_TEMP,now);
    }

    /** What the goal needs of its animal. */
    public interface Basker {
        /** It is out of the water on its bank (lying) / the jaws are open / it has been frightened off. */
        void bank(boolean lying,boolean gaping);
        /** Whether something is already running that it must not bask through (an ambush, a meal). */
        boolean busy();
        /** The disturbance sent it back to the water. */
        void slide();
    }

    // ---------------------------------------------------------------- the goal

    private final PathfinderMob mob;
    private final Basker body;
    private final double speed;
    private BlockPos spot;
    private Spots.Approach approach;
    private int resting,search,stay,lying,look;
    private long cooldownUntil;

    public CrocodileBankGoal(PathfinderMob mob,Basker body,double speed) {
        this.mob=mob;this.body=body;this.speed=speed;
        setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP));
    }

    static BlockPos findBank(LevelReader level,Predicate<BlockPos> water,Spots.Claims claims,UUID who,BlockPos from,
                             RandomSource random,long now) {
        var columns=new Spots.LoadedColumns(level,from.getX(),from.getZ());
        return find(new Spots.LevelEnv(level),pos->bankCell(level,columns,water,pos),claims,who,from,REACH,random,now);
    }

    private static boolean bankCell(LevelReader level,Spots.LoadedColumns columns,Predicate<BlockPos> water,BlockPos pos) {
        if(!level.getBlockState(pos).isAir()||!level.getFluidState(pos).isEmpty()) return false;
        if(!bankBlock(level.getBlockState(pos.below()))) return false;
        // Water within two cells of it, at the bank's own level or one under: a bank, not a dune.
        // Spots.scan checks only the bank itself. The water can be across a chunk boundary.
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) {
            if(!columns.loaded(pos.getX()+dx,pos.getZ()+dz)) continue;
            for(int dy=-1;dy<=0;dy++)
                if(water.test(pos.offset(dx,dy,dz))) return level.canSeeSky(pos);
        }
        return false;
    }
    private boolean sun() {
        var level=mob.level();
        return BaskGoal.sunUp(level.getDefaultClockTime(),level.isRainingAt(mob.blockPosition()),SUN_FROM,SUN_TO);
    }
    private boolean disturbed() {
        return mob.hurtTime>0||mob.level().getNearestPlayer(mob,SLIDE_WITHIN)!=null;
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isAlive()||mob.getTarget()!=null||body.busy()) return false;
        long now=mob.level().getGameTime();
        if(now<cooldownUntil||!sun()||disturbed()) return false;
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY*2;
        if(mob.getRandom().nextInt(3)!=0) return false;
        var level=mob.level();
        spot=findBank(level,p->level.getFluidState(p).is(FluidTags.WATER),Spots.Claims.of(level),mob.getUUID(),
                mob.blockPosition(),mob.getRandom(),now);
        return spot!=null;
    }
    @Override public boolean canContinueToUse() {
        return spot!=null&&resting>=0&&sun()&&!body.busy()&&(resting>0||approach!=null&&approach.state()==Spots.State.MOVING);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        resting=0;lying=0;look=0;
        stay=STAY_MIN+mob.getRandom().nextInt(STAY_MAX-STAY_MIN+1);
        var target=Spots.jitter(new Spots.LevelEnv(mob.level()),spot,mob.getRandom(),LooseSpots.POINT_R);
        // A far-side offset can send an adult already touching the bank back into pathfinding.
        if(!mob.isBaby()&&mob.isInWater()&&!Spots.arrived(mob,target,Spots.NEAR)) {
            var centre=Vec3.atBottomCenterOf(spot);
            if(Spots.arrived(mob,centre,Spots.NEAR)) target=centre;
        }
        approach=Spots.approach(mob,target,speed);
    }
    @Override public void tick() {
        if(spot==null||resting<0) return;
        if(resting==0&&!mob.level().hasChunkAt(spot)) {resting=-1;return;}
        if(mob.tickCount%20==0) Spots.Claims.of(mob.level()).refresh(spot,CLAIM,mob.getUUID(),mob.level().getGameTime());
        if(resting==0) {
            var state=approach.tick();
            if(state==Spots.State.MOVING) return;
            if(state==Spots.State.GAVE_UP||!mob.onGround()||mob.isInWater()||!sunnyFooting()) {resting=-1;return;}
            mob.getNavigation().stop();
            resting=stay;
            return;
        }
        // Lying: still, the jaws opening after a minute; a person within 6 (looked for every fifth tick) sends it into the water.
        mob.getNavigation().stop();
        lying++;
        body.bank(true,lying>=GAPE_AFTER);
        if(++look>=5) {
            look=0;
            if(disturbed()) {resting=-1;body.slide();return;}
        }
        // Shade or flooding frees the claim for the normal return to water, without a fright.
        if(lying%20==0&&!sunnyFooting()) {resting=-1;return;}
        resting--;
    }
    @Override public void stop() {
        if(spot!=null) Spots.Claims.of(mob.level()).release(spot,CLAIM,mob.getUUID());
        body.bank(false,false);
        spot=null;approach=null;resting=0;lying=0;
        mob.getNavigation().stop();
        cooldownUntil=mob.level().getGameTime()+600+mob.getRandom().nextInt(1200);
    }
    private boolean sunnyFooting() {
        var level=mob.level();
        return level.hasChunkAt(spot)&&level.getBlockState(spot).isAir()
                &&bankBlock(level.getBlockState(spot.below()))&&level.canSeeSky(spot);
    }
    boolean haulingOut(double surface) {
        if(approach==null||approach.state()!=Spots.State.MOVING||resting!=0) return false;
        var to=approach.target();
        return !mob.isBaby()&&Spots.arrived(mob,to,Spots.NEAR)&&to.y>=surface&&to.y-surface<=.5&&mob.getY()>=surface-.6
                &&mob.hurtTime==0&&mob.getTarget()==null&&!body.busy()&&sunnyFooting();
    }
    public boolean lying() {return resting>0;}
    public int lyingTicks() {return lying;}
    public BlockPos spot() {return spot;}
    public Vec3 point() {return approach==null?null:approach.target();}
}
