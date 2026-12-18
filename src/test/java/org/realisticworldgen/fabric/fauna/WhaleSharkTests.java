package org.realisticworldgen.fabric.fauna;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WhaleSharkTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void shallowColdAndOpenOceanAreExcluded() {
        var row=MoreFaunaRows.ROWS.stream().filter(s->"whale_shark".equals(s.id)).findFirst().orElseThrow();
        assertTrue(MoreFaunaRows.problems(java.util.List.of(row)).isEmpty());
        assertEquals(1,row.most);
        assertTrue(row.countRadius()>=row.radiusMax);
        var calls=new AtomicInteger();
        WhaleSharkHabitat.Reef empty=(x,z)->{calls.incrementAndGet();return false;};
        assertFalse(WhaleSharkHabitat.nearReef(19.99,.3,0,0,empty));
        assertFalse(WhaleSharkHabitat.nearReef(60.1,.3,0,0,empty));
        assertFalse(WhaleSharkHabitat.nearReef(20,.249,0,0,empty));
        assertEquals(0,calls.get());
        assertFalse(WhaleSharkHabitat.nearReef(30,.25,0,0,empty));
        assertEquals(16,calls.get());
        assertTrue(WhaleSharkHabitat.nearReef(20,.25,4,8,(x,z)->x==28&&z==8));
        assertTrue(WhaleSharkHabitat.nearReef(60,.25,0,0,(x,z)->x==34&&z==-34));
    }

    @Test void filterFeedingNeedsRoomAndTwilight() {
        for(int hour:new int[]{0,999,10800,12999,23000,23999}) {
            assertTrue(WhaleShark.canFeed(hour,true,20,false,false));
            assertFalse(WhaleShark.canFeed(hour,true,3.99,true,false));
            assertFalse(WhaleShark.canFeed(hour,true,8.99,false,false));
            assertFalse(WhaleShark.canFeed(hour,false,20,true,false));
            assertFalse(WhaleShark.canFeed(hour,true,20,false,true));
        }
        for(int hour:new int[]{1000,6000,10799,13000,22999})
            assertFalse(WhaleShark.canFeed(hour,true,20,false,false));
    }

    @Test void mouthStaysBySurfaceWhenTailDrops() {
        for(boolean pup:new boolean[]{false,true}) {
            double half=pup?.34:.75, reach=pup?1.5:3.5;
            for(int t=0;t<=WhaleShark.MEAL;t++) {
                double depth=.12+half+WhaleShark.dip(t,pup)-reach*Math.sin(Math.toRadians(WhaleShark.pitch(t)));
                assertTrue(depth>=.05&&depth<=.88,()->"Mouth depth "+depth);
            }
            assertEquals(0,WhaleShark.dip(0,pup));
            assertEquals(0,WhaleShark.dip(WhaleShark.MEAL,pup));
        }
    }
}
