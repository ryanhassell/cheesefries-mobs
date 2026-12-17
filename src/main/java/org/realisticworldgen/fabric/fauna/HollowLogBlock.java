package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.IdentityHashMap;
import java.util.Map;

/** SF-24. Bark, sapwood and a ten-texel passage all the way through the log. */
public final class HollowLogBlock extends RotatedPillarBlock {
    private static final VoxelShape X=ring(Block.box(0,3,3,16,13,13));
    private static final VoxelShape Y=ring(Block.box(3,0,3,13,16,13));
    private static final VoxelShape Z=ring(Block.box(3,3,0,13,13,16));
    private static final Map<Block,HollowLogBlock> BY_LOG=new IdentityHashMap<>();

    private HollowLogBlock(Properties props) {super(props);}
    private static VoxelShape ring(VoxelShape inside) {
        return Shapes.join(Shapes.block(),inside,BooleanOp.ONLY_FIRST);
    }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return switch(state.getValue(AXIS)) {case X->X;case Y->Y;case Z->Z;};
    }

    static HollowLogBlock forLog(Block block) {return BY_LOG.get(block);}

    static void register() {
        register("oak",Blocks.OAK_LOG);
        register("spruce",Blocks.SPRUCE_LOG);
        register("birch",Blocks.BIRCH_LOG);
        register("jungle",Blocks.JUNGLE_LOG);
        register("poplar",Blocks.POPLAR_LOG);
    }

    private static void register(String wood,Block log) {
        var id=Identifier.fromNamespaceAndPath("realistic_worldgen","hollow_"+wood+"_log");
        var hollow=new HollowLogBlock(BlockBehaviour.Properties.ofFullCopy(log)
                .setId(ResourceKey.create(Registries.BLOCK,id)).noOcclusion());
        Registry.register(BuiltInRegistries.BLOCK,id,hollow);
        var item=new BlockItem(hollow,new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id))
                .useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM,id,item);
        item.registerBlocks(Item.BY_BLOCK,item);
        BY_LOG.put(log,hollow);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(
                net.minecraft.world.item.CreativeModeTabs.NATURAL_BLOCKS).register(entries->entries.accept(item));
    }
}
