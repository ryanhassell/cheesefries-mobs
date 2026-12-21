package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LionPurrTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void aReloadedPrideKeepsSeparateTurnsAtTheOriginalRate() {
        for(long start:new long[]{0,24000L,(long)Integer.MAX_VALUE+31}) {
            int[] counts=new int[5];
            for(long now=start;now<start+720;now++) {
                int calls=0;
                for(int i=0;i<5;i++) {
                    if(!Lion.purrDue(now,new UUID(0,36L*i)))continue;
                    counts[i]++;
                    calls++;
                }
                assertTrue(calls<=1);
            }
            assertArrayEquals(new int[]{4,4,4,4,4},counts);
        }
    }

    @Test void overlappingTurnsAreSkippedWithoutCatchUp() {
        var first=new UUID(0,0);
        var same=new UUID(0,180);
        var near=new UUID(0,20);
        var clear=new UUID(0,21);
        long last=-1;
        int calls=0;
        for(int tick=0;tick<360;tick++) {
            for(var id:new UUID[]{first,same,near,clear}) {
                if(!Lion.purrDue(tick,id)||Lion.purrPlaying(tick,last))continue;
                assertTrue(tick%180==0||tick%180==21);
                last=tick;
                calls++;
            }
        }
        assertEquals(4,calls);
        assertFalse(Lion.purrPlaying(0,90000));
        assertFalse(Lion.purrPlaying(0,-1));
    }
}
