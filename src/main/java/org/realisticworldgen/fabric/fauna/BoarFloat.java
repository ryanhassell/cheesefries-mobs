package org.realisticworldgen.fabric.fauna;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.realisticworldgen.planet.HostOres;

/** PT-5. Rooting can uncover a fragment of the first shallow ore in this column. */
final class BoarFloat {
    private BoarFloat() {}

    static Identifier sample(LevelReader level,BlockPos soil,ItemStack find) {
        if(!find.is(Items.HANGING_ROOTS)||!level.hasChunkAt(soil))return null;
        int bottom=level.getMinY();
        for(int depth=1;depth<=6;depth++) {
            var pos=soil.below(depth);
            if(pos.getY()<bottom)break;
            var state=level.getBlockState(pos);
            if(state.isAir()||state.hasBlockEntity()||!state.getFluidState().isEmpty())break;
            var key=BuiltInRegistries.BLOCK.getKey(state.getBlock());
            var ore=HostOres.oreOf(key==null?null:key.toString());
            if(ore!=null)return Identifier.fromNamespaceAndPath("realistic_worldgen","ore_float_"+ore.id());
            if(!state.is(BlockTags.DIRT)&&!state.is(BlockTags.BASE_STONE_OVERWORLD)
                    &&!state.is(Blocks.GRAVEL)&&!state.is(Blocks.CLAY)&&!state.is(Blocks.CALCITE))break;
        }
        return null;
    }

    static ItemStack sift(ServerLevel level,BlockPos soil,ItemStack roots) {
        var id=sample(level,soil,roots);
        if(id==null)return roots;
        // Float has no block item. Use its one-piece loot, only where Worldgen registered that float.
        var block=BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
        if(block==null)return roots;
        var stone=block.defaultBlockState();
        var drops=Block.getDrops(stone,level,soil,null,null,ItemStack.EMPTY);
        if(!singlePiece(drops))return roots;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,stone),
                soil.getX()+.5,soil.getY()+1.1,soil.getZ()+.5,5,.14,.06,.14,.045);
        // DigForageGoal owns the sole drop. Nothing is placed, mined or harvested here.
        return drops.getFirst();
    }

    static boolean singlePiece(List<ItemStack> drops) {
        return drops.size()==1&&!drops.getFirst().isEmpty()&&drops.getFirst().getCount()==1;
    }
}
