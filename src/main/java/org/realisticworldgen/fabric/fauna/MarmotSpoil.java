package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;

import java.util.function.Function;

/** Loose grains at a colony exit. Never consult the geological plan or look below the surface. */
record MarmotSpoil(BlockPos at,boolean gilded) {
    private static final Identifier LIP=Identifier.parse("minecraft:coarse_dirt");
    private static final Identifier GRAVEL=Identifier.parse("minecraft:gravel");
    private static final Identifier LEAN=Identifier.parse("realistic_worldgen:gilded_gravel_lean");

    static MarmotSpoil find(Level level,BlockPos mouth) {
        return find(mouth,pos->{
            if(!level.isInWorldBounds(pos)||!level.isInWorldBounds(pos.above())) return null;
            var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
            if(chunk==null||!chunk.getBlockState(pos.above()).isAir()) return null;
            return BuiltInRegistries.BLOCK.getKey(chunk.getBlockState(pos).getBlock());
        });
    }

    /** The mouth itself is coarse dirt. Only the four open, touching faces can shed grit into it.
     *  Match the actual lean host by ID so ordinary gravel remains ordinary without Worldgen. */
    static MarmotSpoil find(BlockPos mouth,Function<BlockPos,Identifier> exposed) {
        if(!LIP.equals(exposed.apply(mouth))) return null;
        BlockPos plain=null;
        for(var direction:Direction.Plane.HORIZONTAL) {
            var pos=mouth.relative(direction);
            var block=exposed.apply(pos);
            if(LEAN.equals(block)) return new MarmotSpoil(pos,true);
            if(plain==null&&GRAVEL.equals(block)) plain=pos;
        }
        return plain==null?null:new MarmotSpoil(plain,false);
    }
}
