package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.MacawSites.*;

class MacawBankTests {
    private static final BlockPos HOME=new BlockPos(10,115,-2);
    private static final Cut BANK=new Cut(79,78);
    private static final Landing RED=new Landing(HOME.north().atY(79),Direction.SOUTH,true);

    @Test void familiarClayStillWinsEvenAtTheFarEdgeOfTheSearch() {
        var clay=new Landing(HOME.east(40).north().atY(79),Direction.SOUTH);
        var found=find(HOME,p->p.equals(HOME)||p.equals(HOME.east(40))?BANK:null,(p,clayOnly)->{
            if(p.equals(HOME.atY(79))) {
                assertFalse(clayOnly);
                return RED;
            }
            assertTrue(clayOnly);
            return clay;
        });
        assertEquals(clay,found);
        assertFalse(found.laterite());
    }

    @Test void theFirstLateriteBankIsKeptInASinglePass() {
        var scanned=new ArrayList<BlockPos>();
        var found=find(HOME,p->{
            assertTrue(p.distSqr(HOME)<=1600);
            return p.equals(HOME.east(3))||p.equals(HOME.east(5))?BANK:null;
        },(p,clayOnly)->{
            scanned.add(p);
            if(p.equals(HOME.east(3).atY(79)))return RED;
            assertTrue(clayOnly);
            return null;
        });
        assertEquals(RED,found);
        assertEquals(List.of(HOME.east(3).atY(79),HOME.east(5).atY(79)),scanned);
    }

    @Test void noDryMarginMeansNoLandingAndNoProbeBelowTheWaterline() {
        var heights=new ArrayList<Integer>();
        assertNull(find(HOME,p->p.equals(HOME)?new Cut(80,78):p.equals(HOME.north())?new Cut(70,30):null,
                (p,clayOnly)->{heights.add(p.getY());return null;}));
        assertEquals(List.of(80,79,70,69,68,67,66,65,64,63),heights);
        assertNull(find(HOME,p->null,(p,clayOnly)->fail("read outside river margin")));
    }
}
