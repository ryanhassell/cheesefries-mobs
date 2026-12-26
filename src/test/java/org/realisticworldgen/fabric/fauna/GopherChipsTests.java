package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GopherChipsTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos opening=new BlockPos(-16,64,15);
    private final Block[] layers=new Block[10];
    private boolean loaded=true,sky=true;
    private int reads,bottom=-64;
    private final LevelReader column=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "hasChunkAt" -> {assertTrue(opening.equals(args[0])||opening.below().equals(args[0]));yield loaded;}
                case "canSeeSky" -> {assertTrue(loaded);assertEquals(opening,args[0]);yield sky;}
                case "getMinY" -> bottom;
                case "getBlockState" -> {
                    var p=(BlockPos)args[0];
                    int depth=opening.getY()-p.getY();
                    assertEquals(opening.below(depth),p);
                    assertTrue(loaded&&sky&&p.getY()>=bottom&&depth>=2&&depth<=8);
                    reads++;
                    yield layers[depth].defaultBlockState();
                }
                default -> throw new AssertionError(method);
            });

    @Test void liveOreUnderTheOpeningRockChangesBetweenVisits() {
        layers[2]=Blocks.CALCITE;
        layers[3]=Blocks.DEEPSLATE_COPPER_ORE;
        layers[4]=Blocks.COAL_ORE;
        assertSame(Blocks.CALCITE,BurrowSpoil.sample(column,opening.below(),net.minecraft.core.Direction.UP)
                .chips().getState().getBlock());
        assertSame(GopherChips.GREEN,GopherChips.read(column,opening,true));
        layers[3]=Blocks.AIR;
        assertNull(GopherChips.read(column,opening,true));
        layers[3]=Blocks.SANDSTONE;
        assertSame(GopherChips.DARK,GopherChips.read(column,opening,true));
    }

    @Test void eighthBlockCountsEvenAcrossMixedCoverButNinthNeverDoes() {
        for(int d=2;d<8;d++)layers[d]=d%2==0?Blocks.DIRT:Blocks.CLAY;
        layers[8]=Blocks.IRON_ORE;
        layers[9]=Blocks.GOLD_ORE;
        assertSame(GopherChips.RUST,GopherChips.read(column,opening,true));
        assertEquals(7,reads);
        layers[8]=Blocks.CALCITE;
        assertNull(GopherChips.read(column,opening,true));
        assertEquals(14,reads);
    }

    @Test void aBrushableFindOrAnInterruptionStopsTheColumn() {
        layers[3]=Blocks.COAL_ORE;
        for(var barrier:List.of(Blocks.SUSPICIOUS_GRAVEL,Blocks.WATER,Blocks.LAVA,Blocks.CHEST,
                Blocks.AIR,Blocks.GLASS,Blocks.OAK_PLANKS,Blocks.FARMLAND)) {
            layers[2]=barrier;
            reads=0;
            assertNull(GopherChips.read(column,opening,true));
            assertEquals(1,reads);
        }
    }

    @Test void noReadingWhenDisallowedUnloadedRoofedOrAtTheFloor() {
        layers[2]=Blocks.GOLD_ORE;
        assertNull(GopherChips.read(column,opening,false));
        loaded=false;
        assertNull(GopherChips.read(column,opening,true));
        loaded=true;
        sky=false;
        assertNull(GopherChips.read(column,opening,true));
        sky=true;
        bottom=opening.getY()-1;
        assertNull(GopherChips.read(column,opening,true));
        assertEquals(0,reads);
    }

    @Test void theFourChipFamiliesCoverVanillaAndHostStoneWithoutTreatingAmberAsCoal() {
        assertSame(GopherChips.RUST,GopherChips.family("realistic_worldgen:granite_iron_ore"));
        assertSame(GopherChips.RUST,GopherChips.family("minecraft:redstone_ore"));
        assertSame(GopherChips.GREEN,GopherChips.family("realistic_worldgen:granite_emerald_ore"));
        assertSame(GopherChips.GREEN,GopherChips.family("minecraft:copper_ore"));
        assertSame(GopherChips.DARK,GopherChips.family("realistic_worldgen:sandstone_coal_ore"));
        for(String id:List.of("minecraft:gold_ore","minecraft:deepslate_lapis_ore","minecraft:diamond_ore"))
            assertSame(GopherChips.BRIGHT,GopherChips.family(id));
        for(String id:List.of("realistic_worldgen:amber_seam","minecraft:blackstone","minecraft:raw_gold_block",
                "other:coal_ore"))assertNull(GopherChips.family(id));
    }

    @Test void absentWorldgenTagsPreserveTheOriginalWildlifeClues() {
        assertSame(GopherChips.DARK,GopherChips.of(Blocks.COAL_ORE.defaultBlockState()));
        assertSame(GopherChips.GREEN,GopherChips.of(Blocks.COPPER_ORE.defaultBlockState()));
        assertSame(GopherChips.DARK,GopherChips.family("realistic_worldgen:greisen_tin_ore"));
        assertNull(GopherChips.of(Blocks.DIRT.defaultBlockState()));
        assertNull(GopherChips.of(Blocks.OAK_PLANKS.defaultBlockState()));
        assertNull(GopherChips.of(Blocks.RAW_COPPER_BLOCK.defaultBlockState()));
        assertEquals("Black chips in gopher spoil. Check for shallow coal.",GopherChips.DARK.clue().getString());
    }

    @Test void aSpyglassMustPointAtTheAnimalWithinTwentyFourBlocks() {
        Vec3 look=new Vec3(0,0,1);
        assertTrue(GopherChips.aimed(Vec3.ZERO,look,look.scale(24)));
        assertTrue(GopherChips.aimed(Vec3.ZERO,look,new Vec3(.18,0,6)));
        for(Vec3 miss:List.of(look.scale(-10),look.scale(24.01),new Vec3(.6,0,20),new Vec3(.4,0,5)))
            assertFalse(GopherChips.aimed(Vec3.ZERO,look,miss));
    }
}
