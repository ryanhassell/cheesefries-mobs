package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class SquirrelForagingTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void protectedFoodAndHungryAdultsEatBeforeConsideringACache() {
        assertTrue(Squirrel.mealFirst(false,0,true));
        assertTrue(Squirrel.mealFirst(false,400,false));
        assertFalse(Squirrel.mealFirst(false,400,true),"fed adult can still store a crop");
        assertFalse(Squirrel.mealFirst(true,0,true),"juvenile priorities stay unchanged");
    }

    @Test void onlyUnstockedForagersCanAlterWoodlandWithTheRuleOn() {
        assertTrue(Squirrel.mayChangeWoodland(false,true));
        assertFalse(Squirrel.mayChangeWoodland(true,true));
        assertFalse(Squirrel.mayChangeWoodland(true,false));
        assertFalse(Squirrel.mayChangeWoodland(false,false));
    }

    @Test void besideTreeGetsFirstLookEvenWhenWideSearchMisses() {
        var here=new BlockPos(-16,74,31);
        var trunk=here.offset(1,0,0);
        var random=RandomSource.create(847L);
        for(int i=0;i<20;i++) {
            var probe=here.offset(random.nextInt(29)-14,0,random.nextInt(29)-14);
            assertNotEquals(trunk,probe,"control seed has no hit in the old wide search");
        }
        assertEquals(trunk,Squirrel.besideTrunk(here,cell->cell.equals(trunk)?trunk:null));
        var higher=here.offset(-1,1,-1);
        assertEquals(higher,Squirrel.besideTrunk(here,cell->cell.equals(higher)?higher:null));
    }

    @Test void searchSkipsInvalidTreesAndFitsOneVerticalProbe() {
        var seen=new HashSet<BlockPos>();
        assertNull(Squirrel.besideTrunk(BlockPos.ZERO,cell->{
            assertTrue(seen.add(cell.immutable()),"duplicate probe");
            assertTrue(cell.getY()==0||cell.getY()==1);
            assertEquals(1,Math.max(Math.abs(cell.getX()),Math.abs(cell.getZ())));
            return null;
        }));
        assertEquals(16,seen.size());
    }
}
