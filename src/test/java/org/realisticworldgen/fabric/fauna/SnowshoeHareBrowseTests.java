package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.WaryGoal;
import org.realisticworldgen.planet.season.SeasonCoat.Coat;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SnowshoeHareBrowseTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void aWinterHareCanReachTwigsWithoutReplacingThePlant() {
        for(var block:List.of(Blocks.BIRCH_SAPLING,Blocks.SPRUCE_SAPLING,Blocks.SWEET_BERRY_BUSH,Blocks.DEAD_BUSH)) {
            var state=block.defaultBlockState();
            if(block!=Blocks.DEAD_BUSH) assertFalse(state.canBeReplaced());
            assertTrue(SnowshoeHare.standingFood(state));
            assertEquals(3,SnowshoeHare.worth(true,false,state));
            assertTrue(SnowshoeHare.upright(Coat.WINTER,state));
            assertTrue(SnowshoeHare.upright(Coat.MOULT,state));
            assertFalse(SnowshoeHare.upright(Coat.SUMMER,state));
            assertEquals(0,SnowshoeHare.worth(false,true,state));
        }
        for(var block:List.of(Blocks.SPRUCE_LOG,Blocks.WITHER_ROSE,Blocks.WATER,Blocks.MAGMA_BLOCK))
            assertFalse(SnowshoeHare.standingFood(block.defaultBlockState()));
    }

    @Test void uprightOnlyAtTheBiteAndNeverOverAnAlarm() {
        var eating=MobBehaviour.Doing.GRAZE;
        var fern=Blocks.FERN.defaultBlockState();
        assertEquals(SnowshoeHare.State.GRAZE,SnowshoeHare.stateFor(null,0,eating,0,SnowshoeHare.upright(Coat.MOULT,fern),false));
        assertEquals(SnowshoeHare.State.BROWSE,SnowshoeHare.stateFor(null,0,eating,0,true,false));
        assertEquals(SnowshoeHare.State.FREEZE,SnowshoeHare.stateFor(WaryGoal.Stage.FREEZE,0,eating,0,true,false));
        assertEquals(SnowshoeHare.State.THUMP,SnowshoeHare.stateFor(null,1,eating,0,true,false));
        assertEquals(SnowshoeHare.State.IDLE,SnowshoeHare.stateFor(null,0,MobBehaviour.Doing.IDLE,0,true,false));
    }
}
