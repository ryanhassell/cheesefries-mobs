package org.realisticworldgen.fabric;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Spots;

/** An idle adult can taste an exposed salt crust where it stands. Never steer a herd to salt. */
final class ReindeerSaltGoal extends Goal {
    static final int DURATION=76,COOLDOWN=2400;
    static final double REACH=1.10,OFFSET=.27;
    private final Reindeer deer;
    private int next,age;
    private BlockPos face;
    private Spots.Claims book;

    ReindeerSaltGoal(Reindeer deer) {
        this.deer=deer;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
        next=40+Math.floorMod(deer.getId()*37,120);
    }

    private boolean idle() {
        return deer.isAlive()&&!deer.isBaby()&&!deer.isNoAi()&&deer.getScale()==1
                &&!deer.alarmed()&&!deer.runningNow()&&deer.hurtTime==0&&deer.getTarget()==null
                &&!deer.isInLove()&&!deer.isPassenger()&&!deer.isVehicle()&&deer.getLeashData()==null
                &&deer.onGround()&&!deer.isInWater()&&!deer.isInLava()&&!deer.isOnFire()&&!deer.isInPowderSnow
                &&deer.getNavigation().isDone()&&deer.getDeltaMovement().horizontalDistanceSqr()<=.0001;
    }

    // Centre the low edge of the muzzle, including its small sideways sweep, over a single tile.
    static BlockPos point(Vec3 feet,float yaw) {
        double a=Math.toRadians(yaw);
        double x=feet.x-REACH*Math.sin(a),z=feet.z+REACH*Math.cos(a);
        var p=BlockPos.containing(x,feet.y,z);
        return feet.y-p.getY()<=.01&&Math.abs(x-p.getX()-.5)<=OFFSET&&Math.abs(z-p.getZ()-.5)<=OFFSET?p:null;
    }

    private static boolean crust(BlockState s) {
        return s.is(WorldgenContent.SALT_PILE)&&s.getValue(SnowLayerBlock.LAYERS)==1&&s.getFluidState().isEmpty();
    }

    private static boolean contact(ServerLevel level,BlockPos p) {
        if(p==null)return false;
        var chunk=level.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4);
        if(chunk==null)return false;
        if(!crust(chunk.getBlockState(p)))return false;
        var floor=chunk.getBlockState(p.below());
        if(!floor.getFluidState().isEmpty()||floor.is(Blocks.MAGMA_BLOCK)||floor.is(Blocks.CACTUS)
                ||!floor.isFaceSturdy(level,p.below(),Direction.UP))return false;
        // Clear the head and antlers, including their descent. No cross-border chunk loads.
        for(var q:BlockPos.betweenClosed(p.offset(-1,0,-1),p.offset(1,0,1))) {
            var c=level.getChunkSource().getChunkNow(q.getX()>>4,q.getZ()>>4);
            if(c==null||!c.getBlockState(q.above()).isAir()||!c.getBlockState(q.above(2)).isAir())return false;
            // Adjacent one-layer crusts are flush underfoot, as on the edge of a salt flat.
            var surface=c.getBlockState(q);
            if(!surface.isAir()&&!crust(surface))return false;
        }
        return true;
    }

    @Override public boolean canUse() {
        if(deer.tickCount<next||!(deer.level() instanceof ServerLevel level))return false;
        next=deer.tickCount+120;
        if(!idle())return false;
        var p=point(deer.position(),deer.yBodyRot);
        if(!contact(level,p))return false;
        var claims=Spots.Claims.of(level);
        if(!claims.claim(p,LooseSpots.LICK,deer.getUUID(),1,level.getGameTime()))return false;
        book=claims;
        face=p;
        return true;
    }

    @Override public void start() {
        age=0;
        next=deer.tickCount+COOLDOWN;
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {return face!=null&&age<DURATION&&idle();}
    @Override public void tick() {
        if(!canContinueToUse()||!face.equals(point(deer.position(),deer.yBodyRot))
                ||age%5==0&&(!(deer.level() instanceof ServerLevel level)||!contact(level,face)
                ||!book.refresh(face,LooseSpots.LICK,deer.getUUID(),deer.level().getGameTime()))) {
            stop();
            return;
        }
        age++;
    }

    @Override public void stop() {
        if(face!=null)book.release(face,LooseSpots.LICK,deer.getUUID());
        face=null;
        book=null;
    }

    boolean tasting() {
        // Disabling AI can suspend the selector without a final stop.
        if(face!=null&&!idle())stop();
        return face!=null&&age>0;
    }
}
