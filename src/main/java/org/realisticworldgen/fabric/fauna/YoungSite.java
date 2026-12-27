package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.WildlifeGround;

/** Young added inside finalizeSpawn miss the spawner's own clearance check. */
record YoungSite(LevelReader level,ChunkPos generating,EntityType<?> type,EntityDimensions size,boolean swimming) {
    static boolean place(LevelReader level,EntitySpawnReason reason,Mob parent,Mob child,boolean swimming) {
        var chunk=reason==EntitySpawnReason.CHUNK_GENERATION?parent.chunkPosition():null;
        var site=new YoungSite(level,chunk,child.getType(),child.getDimensions(child.getPose()),swimming);
        if(site.fits(child.position()))return true;
        // Only adjoining cells at the parent's height. Never search beyond a bank or wall.
        for(var side:Direction.Plane.HORIZONTAL) {
            var next=parent.position().relative(side,1);
            if(site.fits(next)) {
                child.snapTo(next.x,next.y,next.z,child.getYRot(),child.getXRot());
                return true;
            }
        }
        return false;
    }

    boolean fits(Vec3 feet) {
        // Even a kitten can overlap four cells. Generation neighbours may be visible but unfinished.
        for(var p:BlockPos.betweenClosed(size.makeBoundingBox(feet).deflate(1.0E-7))) {
            if(generating!=null&&!generating.contains(p))return false;
            if(!level.hasChunkAt(p)||!level.getWorldBorder().isWithinBounds(p))return false;
            var state=level.getBlockState(p);
            var fluid=state.getFluidState();
            if(swimming ? !fluid.is(FluidTags.WATER) : !fluid.isEmpty())return false;
            if(type.isBlockDangerous(state)||!state.getCollisionShape(level,p).isEmpty())return false;
            if(!swimming) {
                if(WildlifeGround.freezingPowder(state))return false;
                var floor=level.getBlockState(p.below());
                if(!floor.getFluidState().isEmpty()||type.isBlockDangerous(floor)
                        ||!floor.isFaceSturdy(level,p.below(),Direction.UP))return false;
            }
        }
        return true;
    }
}
