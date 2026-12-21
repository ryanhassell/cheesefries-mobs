package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HedgehogLitterTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void onlyThickLeafLitterMakesBedding() {
        for(int count=1;count<=4;count++) {
            var state=Blocks.LEAF_LITTER.defaultBlockState().setValue(BlockStateProperties.SEGMENT_AMOUNT,count);
            assertEquals(count>=3,Hedgehog.bedding(state));
        }
        assertFalse(Hedgehog.bedding(Blocks.PINK_PETALS.defaultBlockState()));
        assertFalse(Hedgehog.bedding(Blocks.OAK_LEAVES.defaultBlockState()));
        assertFalse(Hedgehog.bedding(Blocks.AIR.defaultBlockState()));
    }

    @Test void twoSmoothSweepsWithARestInBetween() {
        int dips=0;
        float last=0;
        for(int t=1;t<=48;t++) {
            float amount=Hedgehog.sweep(t);
            assertTrue(amount>=0&&amount<=1);
            assertTrue(Math.abs(amount-last)<.101F);
            if(amount==1)dips++;
            if(t==12||t==36)assertEquals(1F,amount);
            if(t==24||t==48)assertEquals(0F,amount);
            last=amount;
        }
        assertEquals(2,dips);
    }
}
