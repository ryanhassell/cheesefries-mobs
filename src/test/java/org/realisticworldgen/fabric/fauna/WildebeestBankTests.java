package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.MobBehaviour;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.realisticworldgen.fabric.fauna.Wildebeest.Work.*;

class WildebeestBankTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void sameBrowseCallbackButOnlyTheActiveGoalAndItsResourceCount() {
        var water=Blocks.WATER.defaultBlockState();
        assertEquals(DRINK,Wildebeest.atTarget(true,false,water));
        assertEquals(IDLE,Wildebeest.atTarget(false,true,water));
        assertEquals(IDLE,Wildebeest.atTarget(false,false,water));
        for(Block plant:new Block[]{Blocks.SHORT_GRASS,Blocks.TALL_GRASS,Blocks.GRASS_BLOCK,Blocks.FERN}) {
            assertEquals(GRAZE,Wildebeest.atTarget(false,true,plant.defaultBlockState()));
            assertEquals(IDLE,Wildebeest.atTarget(true,false,plant.defaultBlockState()));
        }
        for(Block other:new Block[]{Blocks.LAVA,Blocks.AIR,Blocks.ICE,Blocks.STONE}) {
            assertEquals(IDLE,Wildebeest.atTarget(false,true,other.defaultBlockState()));
            assertEquals(IDLE,Wildebeest.atTarget(true,false,other.defaultBlockState()));
        }
    }

    @Test void crossingAndFlightOwnTheBodyBeforeAnyArrival() {
        var browse=MobBehaviour.Doing.BROWSE;
        assertEquals(PLUNGE,Wildebeest.workFor(true,true,true,true,browse,.2));
        assertEquals(SWIM,Wildebeest.workFor(false,true,true,true,browse,.2));
        assertEquals(MILL,Wildebeest.workFor(false,false,true,true,browse,.2));
        assertEquals(BOLT,Wildebeest.workFor(false,false,false,true,browse,.2));
        assertEquals(WALK,Wildebeest.workFor(false,false,false,false,browse,.04));
        assertEquals(IDLE,Wildebeest.workFor(false,false,false,false,browse,0));
    }
}
