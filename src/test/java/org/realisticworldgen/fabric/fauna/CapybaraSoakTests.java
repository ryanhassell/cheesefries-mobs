package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;

class CapybaraSoakTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void reserveWaterBeforeArrivalAndShareTheBathLimit() {
        var pool=new BlockPos(3,66,4);
        var claims=new Spots.Claims();
        var first=new UUID(0,1);
        assertTrue(Capybara.reserve(claims,pool,first,1));
        for(int i=2;i<=12;i++) assertFalse(Capybara.reserve(claims,pool,new UUID(0,i),1));
        assertEquals(1,claims.holders(pool.below(),SnowMonkey.CLAIM_BATH,null,1));
        var next=new UUID(0,2);
        assertTrue(Capybara.reserve(claims,pool.east(3),next,1));
        claims.release(pool.below(),SnowMonkey.CLAIM_BATH,first);
        assertTrue(Capybara.reserve(claims,pool,next,2));
        assertFalse(claims.refresh(pool.below(),SnowMonkey.CLAIM_BATH,first,2));
    }

    @Test void aPairNeedsRoomAndSimilarWaterLevels() {
        assertTrue(Capybara.inReach(4,0));
        assertTrue(Capybara.inReach(25,.55));
        assertFalse(Capybara.inReach(3.99,0));
        assertFalse(Capybara.inReach(25.01,0));
        assertFalse(Capybara.inReach(9,-.56));
    }

    @Test void leaveTimeForBothCallsWithoutExtendingTheSoak() {
        for(int duration:new int[]{76,1200,2400}) {
            assertFalse(Capybara.settled(9,duration));
            assertTrue(Capybara.settled(12,duration));
            assertTrue(Capybara.settled(duration-Capybara.GREET_TICKS,duration));
            assertFalse(Capybara.settled(duration-Capybara.GREET_TICKS+1,duration));
        }
        assertTrue(Capybara.CALL<Capybara.ANSWER&&Capybara.ANSWER<Capybara.GREET_TICKS);
    }
}
