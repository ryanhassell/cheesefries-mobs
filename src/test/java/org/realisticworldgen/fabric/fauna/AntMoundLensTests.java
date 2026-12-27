package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.AntMoundBlock.Reading.*;

class AntMoundLensTests {
    @Test void onlyTheGeneratedColumnCountsIncludingAtNegativeCoordinates() {
        var p=new BlockPos(-887,166,-2886);
        assertEquals(GRAINS,at(852,p,2));
        assertNull(at(852,p.east(),2));
        assertNull(at(852,p.north(),2));
        assertNull(at(847,p,2));
    }

    @Test void theRoofOnlyDistinguishesPresenceAndNeverGradesOrCompares() {
        var plain=new BlockPos(1148,101,-330);
        assertEquals(PLAIN,at(847,plain,0));
        var roof=new BlockPos(-887,166,-2886);
        for(int n=1;n<=3;n++)assertEquals(GRAINS,at(852,roof,n));
    }
}
