package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WoodratGlintTests {
    private static final BlockPos START=new BlockPos(3708,105,2873);

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void crystalFaceAcrossCalciteAndSulfurInEveryDirection() {
        for(var dir:Direction.Plane.HORIZONTAL) {
            var end=START.relative(dir,4);
            for(var block:new Block[]{Blocks.DIAMOND_ORE,Blocks.DEEPSLATE_DIAMOND_ORE,
                    Blocks.AMETHYST_BLOCK,Blocks.BUDDING_AMETHYST}) {
                assertEquals(end,WoodratGlintGoal.visible(START,dir,4,p->{
                    if(p.equals(end))return block.defaultBlockState();
                    if(p.getY()==105)return Blocks.AIR.defaultBlockState();
                    int step=START.below().distManhattan(p);
                    return (step==1||step==2?Blocks.SULFUR:Blocks.CALCITE).defaultBlockState();
                }));
            }
        }
    }

    @Test void neverReadsPastAWallUnloadedColumnOrMissingFooting() {
        for(var block:new Block[]{Blocks.CALCITE,Blocks.GLASS,Blocks.WATER,
                Blocks.DIAMOND_BLOCK,Blocks.GOLD_ORE,null}) {
            assertNull(WoodratGlintGoal.visible(START,Direction.SOUTH,4,p->{
                if(p.equals(START.south()))return block==null?null:block.defaultBlockState();
                assertTrue(p.equals(START)||p.equals(START.below()),"read beyond first obstacle");
                return (p.equals(START)?Blocks.AIR:Blocks.STONE).defaultBlockState();
            }));
        }
        for(var bad:new Block[]{Blocks.AIR,Blocks.LAVA,Blocks.MAGMA_BLOCK,
                Blocks.POTENT_SULFUR,Blocks.STONE_SLAB}) {
            assertNull(WoodratGlintGoal.visible(START,Direction.SOUTH,4,p->{
                assertTrue(p.getZ()<=START.getZ()+1);
                if(p.getY()==105)return Blocks.AIR.defaultBlockState();
                return (p.equals(START.below())?Blocks.CALCITE:bad).defaultBlockState();
            }));
        }
    }

    @Test void firstFaceOnlyAndNeverPastFour() {
        var east=Direction.EAST;
        assertEquals(START.east(),WoodratGlintGoal.visible(START,east,4,p->{
            assertTrue(p.getX()<=START.getX()+1);
            return (p.equals(START)?Blocks.AIR:p.equals(START.below())?Blocks.STONE:Blocks.DIAMOND_ORE).defaultBlockState();
        }));
        assertNull(WoodratGlintGoal.visible(START,east,10,p->{
            assertTrue(p.getX()<=START.getX()+4);
            return (p.getY()==105?Blocks.AIR:Blocks.STONE).defaultBlockState();
        }));
    }
}
