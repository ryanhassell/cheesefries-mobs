package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GardenSnailRaspTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void onlyFullMossAndUncarvedProduce() {
        for(var block:new Block[]{Blocks.MOSS_BLOCK,Blocks.PALE_MOSS_BLOCK,Blocks.MELON,Blocks.PUMPKIN})
            assertTrue(GardenSnail.Rasp.edible(block.defaultBlockState()));
        for(var block:new Block[]{Blocks.CARVED_PUMPKIN,Blocks.JACK_O_LANTERN,Blocks.MOSS_CARPET,
                Blocks.MOSSY_COBBLESTONE,Blocks.PUMPKIN_STEM,Blocks.FARMLAND,Blocks.WATER,Blocks.AIR})
            assertFalse(GardenSnail.Rasp.edible(block.defaultBlockState()));
    }

    @Test void aSecondStrokeNeedsTheSameSpotAndSurface() {
        var feet=new Vec3(15.5,64,.5);
        var pumpkin=Blocks.PUMPKIN.defaultBlockState();
        var rasp=new GardenSnail.Rasp(feet,pumpkin);
        assertTrue(rasp.stillHere(new Vec3(15.5,64,.5),pumpkin));
        assertFalse(rasp.stillHere(feet.add(.1,0,0),pumpkin));
        assertFalse(rasp.stillHere(feet.add(0,1,0),pumpkin));
        assertFalse(rasp.stillHere(feet,Blocks.MELON.defaultBlockState()));
        assertFalse(rasp.stillHere(feet,Blocks.AIR.defaultBlockState()));
    }
}
