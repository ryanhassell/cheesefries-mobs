package org.realisticworldgen.fabric.mob;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.TermiteLife;
import org.realisticworldgen.planet.TermiteMounds;

import static org.junit.jupiter.api.Assertions.*;

class MoundFaceTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    // Plain blocks let the test exercise the search before mod registration.
    private static boolean visible(boolean opening, boolean scar, int repair, boolean missing) {
        var mound=new TermiteMounds.Mound(-.5,15.5,105,1.2,.85,0,0,1.6,.1,7,0,0,1,.7,42,23,false);
        var grid=new TermiteLife.Grid() {
            public BlockState get(int x,int y,int z) {
                assertTrue(x>=-6&&x<=4&&z>=10&&z<=20);
                if(y>106||opening&&x==0&&y==106&&z==15)return Blocks.AIR.defaultBlockState();
                if(!missing&&x==-1&&y==106&&z==15)return (scar?Blocks.CLAY:Blocks.STONE).defaultBlockState();
                return Blocks.DIRT.defaultBlockState();
            }
            public void set(int x,int y,int z,BlockState state,int flags) {fail("Survey must be read only");}
        };
        return OpenMoundGoal.exposedWall(grid,mound,s->s.is(Blocks.STONE),s->s.is(Blocks.CLAY),s->repair);
    }

    @Test void rejectsBuriedWallsAndEmptySites() {
        assertFalse(visible(false,false,0,false));
        assertFalse(visible(true,false,0,true));
        assertTrue(visible(true,false,0,false));
    }

    @Test void respectsScarRecoveryAndExposure() {
        assertFalse(visible(true,true,1,false));
        assertTrue(visible(true,true,2,false));
        assertFalse(visible(false,true,3,false));
    }
}
