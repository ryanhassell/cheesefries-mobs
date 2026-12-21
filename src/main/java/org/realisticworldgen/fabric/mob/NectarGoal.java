package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.FlowerBedBlock;
import net.minecraft.world.level.block.TallFlowerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** R401, R369, R307. WHAT A SUGAR GLIDER ACTUALLY EATS, and the one job it does for the wood in return.
 *
 *  A sugar glider is not a fruit bat and it is not a mouse. It lives on SAP and on NECTAR, and the name is literal: it
 *  gouges a wound in a wattle and comes back to it for weeks, and it works blossom for nectar and eats the insects it
 *  finds in it. R401 asks for both, and for the consequence:
 *
 *  <ul>
 *  <li><b>Sap wells (R307, a seam).</b> It does not cut its own -- the woodpecker does, and R307 is on another branch.
 *      So a well is asked for through {@link CanopyLife#sapWellNear} and, when there is one, it beats blossom: a
 *      running well is a meal standing still. Drinking calls {@link CanopyLife#tookADrink} so the well runs down.</li>
 *  <li><b>Blossom, and R369's pollen.</b> Blossom is the fallback and the common case. Feeding at one picks pollen UP;
 *      feeding at a DIFFERENT one puts it down, and that is a pollination: anything growable within
 *      {@link #POLLINATES} blocks of the receiving blossom gets one growth, the way a bee's does. That is the whole of
 *      R401's "the pollen it carries between trees is R369's pollen" made into a thing that happens rather than a
 *      thing that is said, and it is what a player gets for keeping a colony in a blossoming wood.</li>
 *  </ul>
 *
 *  The search runs on a cooldown. One delivery can grow at most one nearby plant. */
public final class NectarGoal extends Goal {
    /** How far it looks for blossom or a well, how often, and how close it has to be to feed. */
    public static final int RANGE=14,THINK_EVERY=60,AT=2;
    /** How long one feed lasts, in ticks: long enough that a player can see what it is doing. */
    public static final int FEED_FOR=70;
    /** How far the pollen reaches from the blossom it is delivered to. */
    public static final int POLLINATES=2;
    /** What a feed at blossom and a drink at a well are worth. A well is worth much more, which is why it is preferred. */
    public static final float WORTH_BLOSSOM=.22F,WORTH_SAP=.55F;

    /** What the goal needs of the animal. */
    public interface Nectars {
        /** Where the pollen it is carrying came from, or null when it is carrying none. */
        @Nullable BlockPos pollenFrom();
        void carryPollen(@Nullable BlockPos from);
        /** Count one delivery, for the census and for the animal's own report. */
        void pollinated();
        void fed(float worth);
    }

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final Nectars nectars;
    private final double speed;
    /** Awake, hungry and not frightened: the animal's, because only it knows what time it is. */
    private final BooleanSupplier feeding;
    private BlockPos at;
    private boolean well;
    private int think,spent,sipping;

    public NectarGoal(PathfinderMob mob,MobBehaviour.Busy busy,Nectars nectars,double speed,BooleanSupplier feeding) {
        this.mob=mob;this.busy=busy;this.nectars=nectars;this.speed=speed;this.feeding=feeding;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isAlive()||!feeding.getAsBoolean()||mob.isPassenger()) return false;
        if(--think>0) return false;
        think=THINK_EVERY;
        // R307 SEAM. A running well first: it is the better meal and the animal knows it.
        var found=CanopyLife.sapWellNear(mob.level(),mob.blockPosition(),RANGE);
        well=found!=null;
        if(found==null) found=blossomNear();
        at=found;
        return at!=null;
    }
    @Override public boolean canContinueToUse() {
        return at!=null&&spent<FEED_FOR*3&&sipping<FEED_FOR&&mob.isAlive()&&!mob.isPassenger()
                &&feeding.getAsBoolean()&&mob.level().isLoaded(at)
                &&(well||Trees.blossom(mob.level().getBlockState(at)));
    }
    @Override public void start() {spent=sipping=0;}
    @Override public void stop() {
        if(at==null) return;
        at=null;spent=sipping=0;well=false;
        busy.setDoing(MobBehaviour.Doing.IDLE);
        mob.getNavigation().stop();
    }
    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        spent++;
        if(!mob.blockPosition().closerThan(at,AT)) {
            // Travel counts against the trip timeout. Only uninterrupted time at the source earns a meal.
            sipping=0;
            busy.setDoing(MobBehaviour.Doing.IDLE);
            if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,speed);
            return;
        }
        if(!well&&!canSip(at)) {stop();return;}
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(at.getX()+.5,at.getY()+.5,at.getZ()+.5);
        busy.setDoing(MobBehaviour.Doing.BROWSE);
        sipping++;
        busy.setDoingPhase(sipping/(float)FEED_FOR);
        if(sipping!=FEED_FOR) return;
        // THE MOMENT THE MEAL LANDS. Everything dear happens here, once, and nowhere else in the goal.
        if(well) {
            nectars.fed(WORTH_SAP);
            CanopyLife.tookADrink(mob.level(),at);   // R307 SEAM: the well runs down.
            return;
        }
        nectars.fed(WORTH_BLOSSOM);
        var carried=nectars.pollenFrom();
        if(carried!=null&&!samePlant(carried,at,mob.level().getBlockState(at))) {
            nectars.pollinated();
            if(mob.level() instanceof ServerLevel server) deliver(server,at);
        }
        nectars.carryPollen(at);
    }

    /** R369. The pollen goes onto this blossom, and whatever is growing within reach of it takes a step. */
    private void deliver(ServerLevel level,BlockPos blossom) {
        level.sendParticles(ParticleTypes.FALLING_NECTAR,blossom.getX()+.5,blossom.getY()+.85,blossom.getZ()+.5,
                3,.10,.04,.10,0);
        if(!NaturalSite.griefing(level)) return;
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-POLLINATES;dx<=POLLINATES;dx++) for(int dy=-POLLINATES;dy<=POLLINATES;dy++)
            for(int dz=-POLLINATES;dz<=POLLINATES;dz++) {
                cursor.set(blossom.getX()+dx,blossom.getY()+dy,blossom.getZ()+dz);
                if(!level.isLoaded(cursor)) continue;
                var state=level.getBlockState(cursor);
                if(!(state.getBlock() instanceof BonemealableBlock growable)||dropsFlower(state)) continue;
                if(!growable.isValidBonemealTarget(level,cursor,state,BonemealSource.MOB)) continue;
                if(!growable.isBonemealSuccess(level,level.getRandom(),cursor,state,BonemealSource.MOB)) continue;
                growable.performBonemeal(level,level.getRandom(),cursor.immutable(),state,BonemealSource.MOB);
                return;
            }
    }

    // These vanilla bonemeal targets would pop an item instead of growing.
    static boolean dropsFlower(BlockState state) {
        return state.getBlock() instanceof TallFlowerBlock
                ||state.getBlock() instanceof FlowerBedBlock&&state.getValue(FlowerBedBlock.AMOUNT)>=4;
    }

    // A rose bush is one plant even when the glider reaches its other half on the return visit.
    static boolean samePlant(BlockPos source,BlockPos at,BlockState state) {
        if(source.equals(at)) return true;
        if(!state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return false;
        return source.equals(state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.UPPER
                ?at.below():at.above());
    }

    private boolean canSip(BlockPos flower) {
        var level=mob.level();
        var from=mob.blockPosition();
        if(from.equals(flower)) return true;
        if(!level.hasChunksAt(BlockPos.min(from,flower),BlockPos.max(from,flower))) return false;
        var hit=level.clip(new ClipContext(mob.getEyePosition(),Vec3.atCenterOf(flower),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mob));
        return hit.getType()==HitResult.Type.MISS||flower.equals(hit.getBlockPos());
    }

    /** A glider can feed in a flower at its feet. With pollen, turn to a different blossom in reach
     *  before revisiting the source. Keep a lone flower as food without extending the search. */
    private @Nullable BlockPos blossomNear() {
        var level=mob.level();
        var from=mob.blockPosition();
        var source=nectars.pollenFrom();
        BlockPos repeat=null,distant=null;
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=0;r<=RANGE;r++) {
            int band=r==0?0:3;
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                if(!level.isLoaded(cursor.set(from.getX()+dx,from.getY(),from.getZ()+dz))) continue;
                for(int dy=band;dy>=-band;dy--) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    var state=level.getBlockState(cursor);
                    if(!Trees.blossom(state)) continue;
                    if(r>=AT) return cursor.immutable();
                    if(!from.closerThan(cursor,AT)) {
                        if(distant==null) distant=cursor.immutable();
                        continue;
                    }
                    if(!canSip(cursor)) continue;
                    if(source==null||!samePlant(source,cursor,state)) return cursor.immutable();
                    repeat=cursor.immutable();
                }
            }
            if(r==AT-1&&(repeat!=null||distant!=null)) return repeat!=null?repeat:distant;
        }
        return null;
    }
}
