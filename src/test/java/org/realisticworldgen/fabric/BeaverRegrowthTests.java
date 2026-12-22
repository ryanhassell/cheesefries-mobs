package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BeaverRegrowthTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void mangroveFellingsReturnPlantedPropagules() {
        for(var wood:new Block[]{Blocks.MANGROVE_LOG,Blocks.MANGROVE_WOOD}) {
            var species=BeaverForestry.species(wood.defaultBlockState());
            assertSame(Blocks.MANGROVE_PROPAGULE,BeaverForestry.sapling(species));
            var young=BeaverForestry.regrowth(species);
            assertEquals(4,young.getValue(MangrovePropaguleBlock.AGE));
            assertFalse(young.getValue(MangrovePropaguleBlock.HANGING));
            assertTrue(young.getFluidState().isEmpty());
            assertTrue(young.canSurvive(bank(Blocks.CLAY),BlockPos.ZERO));
            assertFalse(young.canSurvive(bank(Blocks.STONE),BlockPos.ZERO));
        }
    }

    // Supply the vanilla support tag locally without rebinding the shared registry.
    private static LevelReader bank(Block floor) {
        var ground=new BlockState(floor,new Property<?>[0],new Comparable<?>[0]) {
            @Override public boolean is(TagKey<Block> tag) {
                return tag==BlockTags.SUPPORTS_MANGROVE_PROPAGULE&&floor==Blocks.CLAY;
            }
        };
        return (LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,method,args)->{
                    if(!method.getName().equals("getBlockState"))throw new AssertionError(method);
                    assertEquals(BlockPos.ZERO.below(),args[0]);
                    return ground;
                });
    }

    @Test void onlyVanillaMangroveGetsTheException() {
        assertSame(Blocks.OAK_SAPLING.defaultBlockState(),BeaverForestry.regrowth(Identifier.withDefaultNamespace("oak_log")));
        assertSame(Blocks.SPRUCE_SAPLING.defaultBlockState(),BeaverForestry.regrowth(Identifier.withDefaultNamespace("spruce_wood")));
        assertNull(BeaverForestry.regrowth(Identifier.fromNamespaceAndPath("example","mangrove_log")));
        assertNull(BeaverForestry.regrowth(Identifier.withDefaultNamespace("stripped_mangrove_log")));
        assertNull(BeaverForestry.regrowth(Identifier.withDefaultNamespace("crimson_stem")));
    }
}
