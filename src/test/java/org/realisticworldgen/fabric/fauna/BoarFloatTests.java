package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BoarFloatTests {
    private static final BlockPos SOIL=new BlockPos(-16,64,15);

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static LevelReader column(boolean loaded,int depth,Block... layers) {
        return (LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,method,args)->switch(method.getName()) {
                    case "hasChunkAt" -> {assertEquals(SOIL,args[0]);yield loaded;}
                    case "getMinY" -> SOIL.getY()-depth;
                    case "getBlockState" -> {
                        var pos=(BlockPos)args[0];
                        int d=SOIL.getY()-pos.getY();
                        assertTrue(loaded&&d>=1&&d<=Math.min(6,depth)&&d<=layers.length,"unavailable read "+pos);
                        assertEquals(SOIL.below(d),pos);
                        yield layers[d-1].defaultBlockState();
                    }
                    default -> throw new AssertionError(method);
                });
    }

    @Test void firstOreOnlyAndNeverPastTheSixthBlock() {
        var roots=new ItemStack(Holder.direct(Items.HANGING_ROOTS));
        var g=Blocks.GRAVEL;
        var iron=column(true,10,g,g,g,Blocks.CLAY,g,Blocks.DEEPSLATE_IRON_ORE);
        assertEquals("realistic_worldgen:ore_float_iron",BoarFloat.sample(iron,SOIL,roots).toString());
        var copper=column(true,6,Blocks.COPPER_ORE,Blocks.GOLD_ORE);
        assertEquals("realistic_worldgen:ore_float_copper",BoarFloat.sample(copper,SOIL,roots).toString());
        assertNull(BoarFloat.sample(column(true,10,g,g,g,g,g,g,Blocks.IRON_ORE),SOIL,roots));
        assertNull(BoarFloat.sample(column(true,2,g,g,Blocks.IRON_ORE),SOIL,roots));
        assertNull(BoarFloat.sample(column(false,6),SOIL,roots));
    }

    @Test void removalOrAnInterruptedColumnErasesTheClue() {
        var roots=new ItemStack(Holder.direct(Items.HANGING_ROOTS));
        for(var obstruction:List.of(Blocks.AIR,Blocks.WATER,Blocks.LAVA,Blocks.CHEST,Blocks.BRICKS,
                Blocks.IRON_BLOCK,Blocks.RAW_IRON_BLOCK,Blocks.OAK_PLANKS)) {
            var level=column(true,6,obstruction,Blocks.IRON_ORE);
            assertNull(BoarFloat.sample(level,SOIL,roots),obstruction.toString());
        }
        assertNull(BoarFloat.sample(column(true,2,Blocks.CLAY,Blocks.GRAVEL),SOIL,roots));
    }

    @Test void onlyAnExistingRootsRollIsEligible() {
        assertNull(BoarFloat.sample(null,SOIL,ItemStack.EMPTY));
        assertNull(BoarFloat.sample(null,SOIL,new ItemStack(Holder.direct(Items.BROWN_MUSHROOM))));
    }

    @Test void rejectEmptyOrMultipleLootFromCustomTables() {
        var flint=new ItemStack(Holder.direct(Items.FLINT));
        assertTrue(BoarFloat.singlePiece(List.of(flint)));
        assertFalse(BoarFloat.singlePiece(List.of()));
        assertFalse(BoarFloat.singlePiece(List.of(ItemStack.EMPTY)));
        assertFalse(BoarFloat.singlePiece(List.of(flint,flint)));
        assertFalse(BoarFloat.singlePiece(List.of(new ItemStack(Holder.direct(Items.RAW_GOLD),2))));
    }
}
