package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.MobBehaviour;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.Bison.Work.*;

class BisonGrazeTests {
    private static final BlockPos BANK=new BlockPos(-16,70,15);
    private static final Vec3 FEET=Vec3.atBottomCenterOf(BANK);
    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var p=(BlockPos)args[0];
                var block=blocks.getOrDefault(p,p.getY()<BANK.getY()?Blocks.DIRT:Blocks.AIR);
                return switch(method.getName()) {
                    case "hasChunkAt" -> block!=null;
                    case "getBlockState" -> {
                        assertNotNull(block,"read outside loaded terrain");
                        yield block.defaultBlockState();
                    }
                    default -> throw new AssertionError(method);
                };
            });

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void onlyLoadedAccessibleFoodAtHoofHeightOrJustBelow() {
        for(var dir:Direction.Plane.HORIZONTAL) {
            blocks.clear();
            var bite=BANK.relative(dir,2);
            for(var plant:new Block[]{Blocks.SHORT_GRASS,Blocks.TALL_GRASS,Blocks.FERN,Blocks.MOSS_CARPET}) {
                blocks.put(bite,plant);
                assertTrue(Bison.canCrop(level,FEET,bite));
            }
            for(var bad:new Block[]{Blocks.STONE,Blocks.WATER,Blocks.LAVA,Blocks.AIR,Blocks.GRASS_BLOCK,null}) {
                blocks.put(bite,bad);
                assertFalse(Bison.canCrop(level,FEET,bite));
            }
            blocks.put(bite,Blocks.AIR);
            blocks.put(bite.below(),Blocks.GRASS_BLOCK);
            assertTrue(Bison.canCrop(level,FEET,bite.below()));
            assertFalse(Bison.canCrop(level,FEET.relative(dir,-.20),bite.below()));
            assertFalse(Bison.canCrop(level,FEET.add(0,1,0),bite.below()));
            blocks.put(bite,Blocks.FERN);
            blocks.put(bite.above(),Blocks.OAK_LOG);
            assertFalse(Bison.canCrop(level,FEET,bite));
            blocks.remove(bite.above());
            blocks.put(bite.below(),Blocks.AIR);
            assertFalse(Bison.canCrop(level,FEET,bite));
            blocks.put(bite.below(),Blocks.DIRT);
            for(var obstacle:new Block[]{Blocks.OAK_LOG,Blocks.WATER,null}) {
                blocks.put(BANK.relative(dir),obstacle);
                assertFalse(Bison.canCrop(level,FEET,bite));
            }
        }
    }

    @Test void aBrowseSignalAloneCannotOverrideADrinkOrAnUrgentAction() {
        var signal=MobBehaviour.Doing.BROWSE;
        assertEquals(IDLE,Bison.workFor(false,false,false,signal,0));
        assertEquals(WALK,Bison.workFor(false,false,false,signal,.04));
        assertEquals(GALLOP,Bison.workFor(false,false,false,signal,.2));
        assertEquals(WALLOW,Bison.workFor(true,true,true,signal,0));
        assertEquals(RING,Bison.workFor(false,true,true,signal,0));
        assertEquals(BELLOW,Bison.workFor(false,false,true,signal,0));
        assertEquals(GRAZE,Bison.workFor(false,false,false,MobBehaviour.Doing.GRAZE,0));
    }
}
