package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.CliffGrazer;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;

/** A presentation of the existing meal. Only the forage goal can claim or release a tuft. */
final class BighornGraze {
    private BighornGraze() {}

    static boolean canReach(Bighorn sheep,BlockPos tuft) {
        if(!sheep.isAlive()||!sheep.onGround()||sheep.isNoAi()||sheep.isPassenger()||sheep.isVehicle()
                ||sheep.isInWater()||sheep.isOnFire()||sheep.hurtTime>0||sheep.isInLove()
                ||sheep.alarmed()||sheep.clashing()||sheep.licking()||sheep.mind().fear()>=.3F
                ||sheep.working()!=CliffGrazer.Work.STAND||!sheep.getNavigation().isDone())return false;
        var level=sheep.level();
        var claims=Spots.Claims.of(level);
        long now=level.getGameTime();
        if(!claims.held(tuft,MobBehaviour.SPOT_FORAGE,now)
                ||claims.holders(tuft,MobBehaviour.SPOT_FORAGE,sheep.getUUID(),now)!=0)return false;

        return reachable(level,tuft,sheep.getX(),sheep.getY(),sheep.getZ(),sheep.yBodyRot,
                sheep.getAgeScale()*sheep.getScale());
    }

    // The lowered muzzle lies about 13.5 model pixels ahead of the hooves.
    static boolean reachable(LevelReader level,BlockPos tuft,double x,double y,double z,float bodyYaw,float scale) {
        if(Math.abs(y-tuft.getY())>.05)return false;
        float yaw=bodyYaw*Mth.DEG_TO_RAD;
        double reach=.84*scale;
        double dx=-Mth.sin(yaw)*reach,dz=Mth.cos(yaw)*reach;
        if(!tuft.equals(BlockPos.containing(x+dx,y+.1,z+dz))
                ||!level.hasChunkAt(tuft)||!grass(level.getBlockState(tuft)))return false;
        var below=tuft.below();
        var ground=level.getBlockState(below);
        if(!ground.isCollisionShapeFullBlock(level,below)||ground.is(Blocks.MAGMA_BLOCK))return false;
        var mid=BlockPos.containing(x+dx*.5,y+.1,z+dz*.5);
        return clear(level,mid)&&clear(level,mid.above())&&clear(level,tuft.above());
    }

    static boolean grass(BlockState state) {
        return state.is(Blocks.SHORT_DRY_GRASS)||state.is(Blocks.TALL_DRY_GRASS)
                ||state.is(Blocks.SHORT_GRASS)||state.is(Blocks.TALL_GRASS);
    }
    private static boolean clear(LevelReader level,BlockPos pos) {
        if(!level.hasChunkAt(pos))return false;
        var state=level.getBlockState(pos);
        return state.isAir()||grass(state);
    }
}
