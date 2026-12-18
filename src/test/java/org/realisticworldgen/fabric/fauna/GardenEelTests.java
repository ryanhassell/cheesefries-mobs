package org.realisticworldgen.fabric.fauna;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GardenEelTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void distinctSandCellsOrSkipThePatch() {
        var row=MoreFaunaRows.ROWS.stream().filter(s->"spotted_garden_eel".equals(s.id)).findFirst().orElseThrow();
        assertTrue(MoreFaunaRows.problems(java.util.List.of(row)).isEmpty());
        var p=BlockPos.ZERO;
        assertTrue(row.cells(List.of(p,p,p,p),4).isEmpty());
        var cluster=List.of(p,p.east(),p.west(),p.north());
        assertEquals(cluster,row.cells(List.of(p,p.east(),p.west(),p.north(),p,p.east()),6));
        assertEquals(List.of(p),row.cells(List.of(p),1));
    }

    @Test void theWaveOutpacesTheReturn() {
        int height=40;
        for(int i=1;i<=10;i++)assertEquals(40-4*i,height=GardenEel.step(height,true));
        assertEquals(0,GardenEel.step(height,true));
        for(int i=1;i<=40;i++)assertEquals(i,height=GardenEel.step(height,false));
        assertEquals(40,GardenEel.step(height,false));
        assertEquals(0,GardenEel.delay(0));
        assertEquals(10,GardenEel.delay(2));
        assertEquals(20,GardenEel.delay(4));
    }
}
