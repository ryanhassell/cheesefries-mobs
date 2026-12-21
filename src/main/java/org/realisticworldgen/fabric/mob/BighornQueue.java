package org.realisticworldgen.fabric.mob;

import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A waiting sheep holds a dry place outside the working faces, never a second lick. */
record BighornQueue(BlockPos feet,BlockPos face) {
    static final byte WAIT=72;

    static BighornQueue reserve(LevelReader level,MineralLicks.Site shelf,BlockPos from,
            Spots.Claims claims,UUID who,long now,Predicate<BlockPos> exposed) {
        BighornQueue best=null;
        double distance=Double.POSITIVE_INFINITY;
        for(var face:shelf.faces()) {
            if(!exposed.test(face))continue;
            var top=shelf.pile()?face:face.above();
            for(int dx=-2;dx<=2;dx+=2)for(int dz=-2;dz<=2;dz+=2) {
                if(dx==0&&dz==0)continue;
                var feet=top.offset(dx,0,dz);
                double score=feet.distSqr(from);
                if(score>=distance||shelf.faces().contains(feet.below())||!claims.free(feet,WAIT,who,1,now))continue;
                var place=new BighornQueue(feet,face);
                if(!place.safe(level))continue;
                best=place;
                distance=score;
            }
        }
        return best!=null&&claims.claim(best.feet,WAIT,who,1,now)?best:null;
    }

    private static boolean firm(LevelReader level,BlockPos p) {
        if(!MineralLicks.ready(level,p)||!level.getBlockState(p).isAir()||!level.getBlockState(p.above()).isAir())return false;
        var floor=level.getBlockState(p.below());
        return floor.getFluidState().isEmpty()&&floor.isFaceSturdy(level,p.below(),Direction.UP)
                &&!floor.is(Blocks.MAGMA_BLOCK)&&!floor.is(Blocks.CACTUS)
                &&!floor.is(Blocks.CAMPFIRE)&&!floor.is(Blocks.SOUL_CAMPFIRE);
    }

    boolean safe(LevelReader level) {
        int x=(face.getX()-feet.getX())/2,z=(face.getZ()-feet.getZ())/2;
        return firm(level,feet)&&firm(level,feet.offset(x,0,z))
                &&(x==0||z==0||firm(level,feet.offset(x,0,0))&&firm(level,feet.offset(0,0,z)));
    }

    Vec3 target() {return Vec3.atBottomCenterOf(feet);}
    void release(Spots.Claims claims,UUID who) {claims.release(feet,WAIT,who);}
}
