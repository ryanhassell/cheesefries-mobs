package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.DecoratorCrab.*;

class DecoratorFrondTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos site=new BlockPos(-16,41,6);
    private final Map<BlockPos,BlockState> bed=new HashMap<>();
    private final DecoratorFrond frond=new DecoratorFrond();
    private boolean loaded=true,allowEdit;
    private int reads,writes;
    private final LevelAccessor sea=(LevelAccessor)Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),
            new Class<?>[]{LevelAccessor.class},(proxy,method,args)->switch(method.getName()) {
                case "hasChunkAt" -> InvocationHandler.invokeDefault(proxy,method,args);
                case "hasChunk" -> loaded&&(int)args[0]==-1;
                case "getBlockState" -> {
                    var pos=(BlockPos)args[0];
                    assertTrue(loaded);
                    assertTrue(Math.abs(site.getX()-pos.getX())<=2);
                    assertTrue(Math.abs(site.getZ()-pos.getZ())<=1);
                    assertTrue(Math.abs(site.getY()-pos.getY())<=1);
                    reads++;
                    yield bed.getOrDefault(pos,(pos.getY()<site.getY()?Blocks.SAND:Blocks.WATER).defaultBlockState());
                }
                case "setBlock" -> {
                    assertTrue(loaded&&allowEdit,"unexpected habitat edit");
                    assertEquals(site,args[0]);
                    assertSame(Blocks.WATER.defaultBlockState(),args[1]);
                    writes++;
                    yield true;
                }
                default -> throw new AssertionError(method);
            });

    private void plant(Block base,Block top) {
        bed.put(site.below(),Blocks.SAND.defaultBlockState());
        bed.put(site,base.defaultBlockState());
        bed.put(site.above(),top==Blocks.TALL_SEAGRASS
                ?top.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.UPPER)
                :top.defaultBlockState());
    }

    private boolean check(int tick,int worn,boolean griefing) {
        return frond.ready(sea,site,bed.get(site),worn,griefing,tick==1,tick);
    }

    @Test void snipAtContactChangesTheWornSprigAndLeavesTheStand() {
        for(boolean griefing:new boolean[]{false,true}) {
            int worn=BARE;
            for(var top:new Block[]{Blocks.KELP,Blocks.TALL_SEAGRASS,Blocks.KELP_PLANT}) {
                int expected=top==Blocks.TALL_SEAGRASS?GRASS:KELP;
                plant(expected==GRASS?Blocks.TALL_SEAGRASS:Blocks.KELP_PLANT,top);
                var before=Map.copyOf(bed);
                for(int tick=1;tick<=22;tick++)assertTrue(check(tick,worn,griefing));
                worn=frond.take(sea,site,bed.get(site),griefing,22);
                assertEquals(expected,worn);
                assertEquals(BARE,frond.take(sea,site,bed.get(site),griefing,22));
                assertFalse(check(1,worn,griefing));
                assertEquals(before,bed);
                assertEquals(0,writes);
            }
        }
    }

    @Test void theNewSprigMatchesTheSameStandUntilItsUpperBladeGoes() {
        for(var top:new Block[]{Blocks.KELP,Blocks.TALL_SEAGRASS}) {
            plant(top==Blocks.KELP?Blocks.KELP_PLANT:Blocks.TALL_SEAGRASS,top);
            var cursor=site.mutable();
            assertTrue(frond.ready(sea,cursor,bed.get(site),BARE,false,true,1));
            cursor.move(1,0,0); // The scanner reuses its position.
            for(int tick=2;tick<=22;tick++)assertTrue(check(tick,BARE,false));
            int worn=frond.take(sea,site,bed.get(site),false,22);
            var sway=new DecoratorSway();
            var feet=Vec3.atBottomCenterOf(site.east());
            for(int tick=75;tick<82;tick++)assertEquals(0,sway.step(sea,tick,feet,worn,true));
            assertEquals(DecoratorSway.START,sway.step(sea,82,feet,worn,true));
            bed.remove(site.above());
            assertEquals(DecoratorSway.STOP,sway.step(sea,83,feet,worn,true));
        }
        assertEquals(0,writes);
    }

    @Test void unsupportedBrokenAndInvertedPlantsAreIgnored() {
        plant(Blocks.KELP_PLANT,Blocks.WATER);
        assertFalse(check(1,BARE,true));
        plant(Blocks.KELP_PLANT,Blocks.KELP);
        bed.put(site.below(),Blocks.KELP_PLANT.defaultBlockState());
        assertFalse(check(1,BARE,true));
        plant(Blocks.TALL_SEAGRASS,Blocks.TALL_SEAGRASS);
        bed.put(site.above(),bed.get(site));
        assertFalse(check(1,BARE,true));
        plant(Blocks.TALL_SEAGRASS,Blocks.TALL_SEAGRASS);
        bed.put(site,bed.get(site.above()));
        assertFalse(check(1,BARE,true));
        plant(Blocks.BRAIN_CORAL,Blocks.WATER);
        assertFalse(check(1,BARE,true));
    }

    @Test void removedBladeSwappedDonorAndSkippedTickInterruptBeforeContact() {
        plant(Blocks.TALL_SEAGRASS,Blocks.TALL_SEAGRASS);
        assertTrue(check(1,BARE,true));
        bed.remove(site.above());
        assertFalse(check(2,BARE,true));
        plant(Blocks.KELP_PLANT,Blocks.KELP);
        assertTrue(check(1,BARE,true));
        assertFalse(check(3,BARE,true));
        assertTrue(check(1,BARE,true));
        bed.put(site,Blocks.SEAGRASS.defaultBlockState());
        assertFalse(check(2,BARE,true));
        assertEquals(BARE,frond.take(sea,site,bed.get(site),true,2));
        assertEquals(0,writes);
    }

    @Test void missingTargetAndUnloadedLandingNeverReadOrWriteTheColumn() {
        plant(Blocks.KELP_PLANT,Blocks.KELP);
        assertFalse(frond.ready(sea,site.west(),bed.get(site),BARE,true,true,1));
        assertEquals(0,reads);
        assertTrue(check(1,BARE,false));
        int count=reads;
        loaded=false;
        assertFalse(check(2,BARE,false));
        assertEquals(BARE,frond.take(sea,site,bed.get(site),false,1));
        assertEquals(count,reads);
        assertEquals(0,writes);
    }

    @Test void ordinarySingleSprigsAndTipsStillRequirePermissionIncludingAtContact() {
        for(var plant:new Block[]{Blocks.SEAGRASS,Blocks.KELP}) {
            bed.put(site,plant.defaultBlockState());
            if(plant==Blocks.KELP)bed.put(site.below(),Blocks.KELP_PLANT.defaultBlockState());
            assertFalse(check(1,BARE,false));
            assertTrue(check(1,BARE,true));
            assertEquals(BARE,frond.take(sea,site,bed.get(site),false,1));
            assertTrue(check(1,BARE,true));
            allowEdit=true;
            assertEquals(plant==Blocks.KELP?KELP:GRASS,frond.take(sea,site,bed.get(site),true,1));
            allowEdit=false;
        }
        assertEquals(2,writes);
    }
}
