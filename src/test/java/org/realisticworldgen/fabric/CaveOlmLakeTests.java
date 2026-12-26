package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.CaveRivers;
import org.realisticworldgen.planet.RiverCaveFeatures;
import org.realisticworldgen.planet.RiverCaveHabitats;

import static org.junit.jupiter.api.Assertions.*;

class CaveOlmLakeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void lakeExcavationAddsStillWaterOutsideTheOldChannel() {
        var zone=RiverCaveHabitats.Zone.LARGE_LAKE_WATER;
        assertTrue(CaveOlm.stillChamber(zone,RiverCaveFeatures.Block.WATER,CaveRivers.Block.KEEP));
        assertTrue(CaveOlm.stillChamber(zone,RiverCaveFeatures.Block.WATER,CaveRivers.Block.WALL));
        assertFalse(CaveOlm.stillChamber(zone,RiverCaveFeatures.Block.WATER,CaveRivers.Block.WATER));
        assertFalse(CaveOlm.stillChamber(zone,RiverCaveFeatures.Block.WATER,CaveRivers.Block.FALLING));
        for(var dryOrFalling:RiverCaveFeatures.Block.values())
            if(dryOrFalling!=RiverCaveFeatures.Block.WATER)
                assertFalse(CaveOlm.stillChamber(zone,dryOrFalling,CaveRivers.Block.KEEP),dryOrFalling.name());
    }

    @Test void undercutNeedsFloorWaterAndSealedLipTogether() {
        var floor=RiverCaveFeatures.Block.FLOOR;
        var water=RiverCaveFeatures.Block.WATER;
        var shell=RiverCaveFeatures.Block.SHELL;
        assertTrue(CaveOlm.shelteredBed(floor,water,shell));
        for(var other:RiverCaveFeatures.Block.values()) {
            if(other!=floor)assertFalse(CaveOlm.shelteredBed(other,water,shell));
            if(other!=water)assertFalse(CaveOlm.shelteredBed(floor,other,shell));
            if(other!=shell)assertFalse(CaveOlm.shelteredBed(floor,water,other));
        }
    }

    @Test void theLivePocketMustRemainFloodedOverCarbonate() {
        var feet=new BlockPos(12827,54,-3610);
        var column=new java.util.HashMap<Integer,net.minecraft.world.level.block.state.BlockState>();
        column.put(53,Blocks.CALCITE.defaultBlockState());
        column.put(60,Blocks.STONE.defaultBlockState());
        var level=(LevelAccessor)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{LevelAccessor.class},
                (proxy,method,args)->{
                    assertEquals("getBlockState",method.getName());
                    var p=(BlockPos)args[0];
                    assertEquals(feet.getX(),p.getX());
                    assertEquals(feet.getZ(),p.getZ());
                    assertTrue(p.getY()>=53&&p.getY()<=60);
                    return column.getOrDefault(p.getY(),Blocks.WATER.defaultBlockState());
                });
        assertTrue(CaveOlm.sealedPocket(level,feet,59));
        assertFalse(CaveOlm.sealedPocket(level,feet,57));
        assertFalse(CaveOlm.sealedPocket(level,feet,66));
        for(int y=54;y<=59;y++) {
            column.put(y,Blocks.AIR.defaultBlockState());
            assertFalse(CaveOlm.sealedPocket(level,feet,59));
            column.put(y,Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,1));
            assertFalse(CaveOlm.sealedPocket(level,feet,59));
            column.remove(y);
        }
        for(int y:new int[]{53,60}) {
            var old=column.put(y,Blocks.CLAY.defaultBlockState());
            assertFalse(CaveOlm.sealedPocket(level,feet,59));
            column.put(y,old);
        }
    }

    @Test void runningChannelsAndOtherCaveFeaturesNeverUseTheLakeFallback() {
        for(var zone:RiverCaveHabitats.Zone.values())
            if(zone!=RiverCaveHabitats.Zone.LARGE_LAKE_WATER)
                assertFalse(CaveOlm.stillChamber(zone,RiverCaveFeatures.Block.WATER,CaveRivers.Block.KEEP),zone.name());
    }
}
