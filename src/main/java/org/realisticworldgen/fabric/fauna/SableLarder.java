package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.wood.Hollows;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import org.realisticworldgen.fabric.wood.TreeHollowBlock.Held;
import org.realisticworldgen.planet.Year;

/** An upright sable points out food. Picking it up is the player's choice. */
record SableLarder(BlockPos pos,BlockState state,Vec3 mouth) {
    private static final int RANGE=5;
    private static final double NOSE_Y=.72;

    static Held food(float phase) {
        if(Sable.berryWindow(phase)) return Held.BERRIES;
        return Year.winter(phase)>Sable.WINTER_WINTER?Held.CONES:null;
    }

    static boolean ready(Sable sable) {
        return !sable.level().isClientSide()&&sable.isAlive()&&!sable.isBaby()&&!sable.isNoAi()&&sable.onGround()
                &&!sable.isInWater()&&!sable.isOnFire()&&!sable.isInLava()&&!sable.isInPowderSnow
                &&!sable.isPassenger()&&!sable.isVehicle()&&!sable.isLeashed()
                &&!sable.climbingNow()&&!sable.curledNow()&&!sable.alarmed()&&sable.hurtTime==0&&sable.getTarget()==null
                &&!sable.isInLove();
    }

    private static boolean calm(Sable sable) {
        long now=sable.level().getGameTime();
        return ready(sable)&&now>=sable.followUntil&&now-sable.lastFeed>=Sable.FEED_GAP;
    }

    /** One low band on the stand's existing 400–1200 countdown. No search between stands. */
    static SableLarder find(Sable sable,float phase) {
        if(!calm(sable)) return null;
        var wanted=food(phase);
        if(wanted==null) return null;
        var level=sable.level();
        var from=sable.blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        SableLarder best=null;
        double nearest=RANGE*RANGE;
        for(int dx=-RANGE;dx<=RANGE;dx++) for(int dz=-RANGE;dz<=RANGE;dz++) {
            if(dx*dx+dz*dz>RANGE*RANGE||!level.hasChunkAt(cursor.setWithOffset(from,dx,0,dz))) continue;
            for(int dy=0;dy<=2;dy++) {
                var state=level.getBlockState(cursor.setWithOffset(from,dx,dy,dz));
                if(!(state.getBlock() instanceof TreeHollowBlock)||state.getValue(TreeHollowBlock.HELD)!=wanted) continue;
                var mouth=TreeHollowBlock.mouth(cursor,state);
                double distance=mouth.distanceToSqr(sable.position());
                if(distance>=nearest) continue;
                var candidate=new SableLarder(cursor.immutable(),state,mouth);
                if(candidate.visible(sable)) {best=candidate;nearest=distance;}
            }
        }
        return best;
    }

    /** A friend supplies the scent. Check only the ground band and the next step up. */
    static SableLarder findBerries(Sable sable) {
        var level=sable.level();
        var from=sable.blockPosition();
        for(var cursor:BlockPos.withinManhattan(from,RANGE)) {
            int step=cursor.getY()-from.getY();
            if(step<0||step>1||!level.hasChunkAt(cursor)) continue;
            var state=level.getBlockState(cursor);
            if(!state.is(Blocks.SWEET_BERRY_BUSH)||state.getValue(SweetBerryBushBlock.AGE)!=3) continue;
            var fruit=Vec3.atCenterOf(cursor);
            double d=fruit.distanceToSqr(sable.position());
            if(fruit.subtract(sable.position()).horizontalDistanceSqr()<1||d>=RANGE*RANGE) continue;
            var candidate=new SableLarder(cursor.immutable(),state,fruit);
            if(candidate.visible(sable)) return candidate;
        }
        return null;
    }

    private boolean visible(Sable sable) {
        var level=sable.level();
        var eye=sable.position().add(0,NOSE_Y,0);
        if(!level.hasChunksAt(sable.blockPosition(),pos)) return false;
        if(state.is(Blocks.SWEET_BERRY_BUSH))
            return level.clip(new ClipContext(eye,mouth,ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.ANY,sable)).getType()==HitResult.Type.MISS;
        var side=state.getValue(TreeHollowBlock.FACING);
        var facing=Vec3.atLowerCornerOf(side.getUnitVec3i());
        if(eye.subtract(mouth).dot(facing)<.55||!Hollows.room(level,pos.relative(side))) return false;
        return level.clip(new ClipContext(eye,mouth.add(facing.scale(.04)),ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,sable)).getType()==HitResult.Type.MISS;
    }

    boolean point(Sable sable,int tick) {
        var level=sable.level();
        boolean bush=state.is(Blocks.SWEET_BERRY_BUSH);
        if(!(bush?ready(sable):calm(sable))||!level.hasChunkAt(pos)||level.getBlockState(pos)!=state
                ||mouth.distanceToSqr(sable.position())>=RANGE*RANGE||tick%5==0&&!visible(sable)) return false;
        float yaw=(float)Math.toDegrees(Math.atan2(sable.getX()-mouth.x,mouth.z-sable.getZ()));
        sable.setYRot(Mth.approachDegrees(sable.getYRot(),yaw,14));
        sable.yBodyRot=sable.getYRot();
        sable.getLookControl().setLookAt(mouth.x,mouth.y-NOSE_Y+sable.getEyeHeight(),mouth.z,24,20);
        return true;
    }
}
