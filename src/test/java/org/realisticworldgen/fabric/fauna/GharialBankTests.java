package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.GharialBankGoal.*;

class GharialBankTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void onlyAnExposedSandyOrGravelBankIsSuitable() {
        assertTrue(bank(Blocks.SAND.defaultBlockState()));
        assertTrue(bank(Blocks.RED_SAND.defaultBlockState()));
        assertTrue(bank(Blocks.GRAVEL.defaultBlockState()));
        assertFalse(bank(Blocks.STONE.defaultBlockState()));
        assertFalse(bank(Blocks.SANDSTONE.defaultBlockState()));
        assertFalse(bank(Blocks.WATER.defaultBlockState()));
    }

    @Test void aQuietObserverCanGetCloserButCannotTouchTheSnout() {
        assertFalse(disturbs(25,false,false));
        assertTrue(disturbs(24.99,false,false));
        assertTrue(disturbs(9,true,true));
        assertFalse(disturbs(9,true,false));
        assertFalse(disturbs(4,true,false));
        assertTrue(disturbs(3.99,true,false));
    }

    @Test void interruptedGapeClosesQuicklyAndCannotBleedIntoTheFishStrike() {
        float lift=0;
        for(int i=1;i<=20;i++) {
            lift=ease(lift,true,0);
            assertEquals(i/20F,lift,.0001F);
            assertEquals(0F,ease(lift,true,i));
        }
        for(int i=0;i<5;i++)lift=ease(lift,false,0);
        assertEquals(0F,lift,.0001F);
    }

    @Test void theSnoutMustFitEvenAcrossNegativeChunkEdges() {
        Vec3 at=new Vec3(-15.5,64,14.5);
        assertFalse(clear(at,0,p->p.getZ()<16));
        assertFalse(clear(at,90,p->p.getX()>=-16));
        assertFalse(clear(at,0,p->p.getX()>=-16));
        assertTrue(clear(at,0,p->p.getY()==64));
        assertTrue(clear(at,45,p->p.getX()>-20&&p.getZ()<20));
    }
}
