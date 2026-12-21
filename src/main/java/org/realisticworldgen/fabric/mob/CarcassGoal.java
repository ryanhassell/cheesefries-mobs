package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.item.ItemEntity;
import org.realisticworldgen.fabric.WhaleFallBlocks;

import java.util.function.Predicate;

/** MORE FAUNA MF-B14 (hagfish.md 5). THE HAGFISH'S WAY TO SOMETHING DEAD: {@link GatherGoal} (a whale fall first, dropped food
 *  second, one scan every {@link MobBehaviour#SEARCH_EVERY} ticks and none while it is at food) with the three MF-G0g hooks changed:
 *
 *  <ul>
 *  <li>{@link #aim}: the crowd SPREADS. It claims a cell through {@link LooseSpots#inArea} (kind {@link LooseSpots#CARCASS}, at most
 *      {@link LooseSpots#CARCASS_CAPACITY} to a cell) within {@link #BAIT_RADIUS} of dropped food or {@link #FALL_RADIUS} of a fall's
 *      centre, a water cell with the bait, or the fall's flesh or bone, within 1 to 2 below it; the claim is refreshed while it feeds and
 *      released when it leaves. With no free cell it stands at the body, as the base goal does.</li>
 *  <li>{@link #feedsAt}: FLESH within 2 feeds it; a fall of bone alone does not, so it leaves a bone field.</li>
 *  <li>{@link #wants}: a food item lying in water.</li>
 *  </ul>
 *  {@link #fed} hands the mouthful to the animal ({@link Feeder}): it heals, counts the meal, and at a fall may step the flesh on. */
public final class CarcassGoal extends GatherGoal {
    /** How far it smells a body (the base goal's is 16). */
    public static final int REACH=20;
    /** How far from dropped food, and from a fall's centre, it may take its cell. */
    public static final double BAIT_RADIUS=3,FALL_RADIUS=7;

    /** What the animal gives the goal. */
    public interface Feeder {
        /** Whether it will go to a body now (false when sated). */
        boolean hungry();
        /** One mouthful. {@code fall} is the fall's centre when it fed at a whale fall, null when it fed on a dropped item. */
        void ate(ServerLevel level,BlockPos fall);
    }

    private final PathfinderMob mob;
    private final Feeder feeder;
    private BlockPos claimed,fallBody;
    private boolean closing,missed;

    public CarcassGoal(PathfinderMob mob,Feeder feeder,double speed) {
        super(mob,speed,REACH);
        this.mob=mob;this.feeder=feeder;
    }

    @Override public boolean canUse() {return feeder.hungry()&&super.canUse();}
    @Override public boolean canContinueToUse() {return !missed&&feeder.hungry()&&super.canContinueToUse();}

    // ---------------------------------------------------------------- the hooks

    /** Pure: whether a dropped stack is something it comes to: alive, food, lying in water. */
    public static boolean dropWanted(boolean alive,boolean food,boolean inWater) {return alive&&food&&inWater;}
    @Override protected boolean wants(ItemEntity item) {
        return dropWanted(item.isAlive(),item.getItem().has(DataComponents.FOOD),item.isInWater());
    }

    /** Whether the block is a fall's flesh or bone (the finder of the fall's centre counts both). */
    static boolean fallBlock(ServerLevel level,BlockPos pos) {
        var state=level.getBlockState(pos);
        return state.is(WhaleFallBlocks.WHALE_FALL)||state.is(WhaleFallBlocks.WHALE_BONE);
    }
    /** Whether this block is flesh. */
    static boolean flesh(ServerLevel level,BlockPos pos) {return level.getBlockState(pos).is(WhaleFallBlocks.WHALE_FALL);}

    @Override protected boolean feedsAt(ServerLevel level,BlockPos body) {
        fallBody=body;
        return fleshWithin(level,body);
    }
    /** Flesh within 2 columns and 3 rows of {@code body} (bone does not count). */
    static boolean fleshWithin(ServerLevel level,BlockPos body) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) for(int dy=-3;dy<=3;dy++)
            if(flesh(level,cursor.set(body.getX()+dx,body.getY()+dy,body.getZ()+dz))) return true;
        return false;
    }

    /** The cell it takes round a body: a claimed water cell within the radius, or the body itself when none is free. */
    @Override protected BlockPos aim(BlockPos body) {
        release();
        if(mob==null||!(mob.level() instanceof ServerLevel level)) return body;
        boolean fall=!followingDrop()&&WhaleFallBlocks.isFall(level,body);
        var centre=body;
        if(fall) {
            var cursor=new BlockPos.MutableBlockPos();
            find:
            for(int dy=-3;dy<=3;dy++) for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++)
                if(fallBlock(level,cursor.set(body.getX()+dx,body.getY()+dy,body.getZ()+dz))) {centre=cursor.immutable().above();break find;}
        }
        final boolean atFall=fall;
        Predicate<BlockPos> valid=cell->level.hasChunkAt(cell)&&level.getFluidState(cell).is(FluidTags.WATER)
                &&(!atFall||fallBlock(level,cell.below())||fallBlock(level,cell.below(2)));
        var claims=Spots.Claims.of(level);
        var cell=LooseSpots.inArea(claims,LooseSpots.CARCASS,LooseSpots.CARCASS_CAPACITY,mob.getUUID(),centre,
                fall?FALL_RADIUS:BAIT_RADIUS,mob.getRandom(),valid,level.getGameTime());
        if(cell==null) return body;
        claimed=cell;
        return cell;
    }

    @Override protected boolean positioned(ItemEntity food) {
        if(food==null)return super.positioned(null);
        if(!wants(food)||food.getItem().isEmpty()||!mob.isInWater()||mob.isNoAi()
                ||mob.isPassenger()||mob.isVehicle()||mob.getTarget()!=null) {
            missed=true;
            return false;
        }
        // Keep the crowd's different approaches, then follow the actual food,
        // including drift within one block. A fish already beside it can turn now.
        if(!closing&&mob.distanceToSqr(food)>AT*AT&&!super.positioned(food))return false;
        closing=true;
        mob.getNavigation().stop();
        var grip=HagfishGrip.step(mob.level(),mob.getBoundingBox(),mob.getYRot(),food.position());
        if(grip==null) {
            mob.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            missed=true;
            return false;
        }
        mob.setYRot(grip.yaw());
        mob.setYBodyRot(grip.yaw());
        mob.setYHeadRot(grip.yaw());
        mob.setDeltaMovement(grip.motion());
        if(grip.touching()&&!food.hasPickUpDelay())return true;
        resetBite();
        return false;
    }

    private void release() {
        if(claimed!=null&&mob!=null) Spots.Claims.of(mob.level()).release(claimed,LooseSpots.CARCASS,mob.getUUID());
        claimed=null;
    }

    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        super.tick();
        if(claimed!=null&&mob.tickCount%20==0) Spots.Claims.of(mob.level()).refresh(claimed,LooseSpots.CARCASS,mob.getUUID(),mob.level().getGameTime());
    }
    /** One mouthful: the animal's. */
    @Override protected void fed() {
        var at=fallBody;
        fallBody=null;
        if(mob.level() instanceof ServerLevel level) feeder.ate(level,at);
    }
    @Override public void stop() {
        release();
        closing=missed=false;
        fallBody=null;
        super.stop();
    }
    /** The claimed cell, for a test. */
    BlockPos claimed() {return claimed;}
}
