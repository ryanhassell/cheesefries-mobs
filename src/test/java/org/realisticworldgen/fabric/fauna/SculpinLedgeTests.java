package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SculpinLedgeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos mouth=new BlockPos(15,62,5);
    private final Vec3 feet=Vec3.atBottomCenterOf(mouth).add(0,SculpinRules.HOVER,0);
    private final HashMap<BlockPos,BlockState> map=new HashMap<>();
    private int missing=99,reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var pos=(BlockPos)args[0];
                    assertNotEquals(missing,pos.getX()>>4);
                    reads++;
                    yield map.getOrDefault(pos,Blocks.AIR.defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private void put(BlockPos pos,Block block) {map.put(pos,block.defaultBlockState());}

    private void shelf(Direction in) {
        map.clear();
        put(mouth.below(),Blocks.GRAVEL);
        put(mouth,Blocks.WATER);
        var seat=mouth.relative(in);
        put(seat.below(),Blocks.STONE);
        put(seat,Blocks.WATER);
        put(seat.above(),Blocks.COBBLESTONE);
        put(seat.relative(in),Blocks.STONE);
    }

    private SculpinLedge find() {return SculpinLedge.find(sea,feet,mouth.getY());}

    @Test void openWaterUnderAllFourBanks() {
        for(var in:Direction.Plane.HORIZONTAL) {
            shelf(in);
            for(var top:List.of(Blocks.AIR,Blocks.WATER)) {
                put(mouth.above(),top);
                reads=0;
                var s=find();
                assertNotNull(s);
                assertTrue(reads<=11);
                assertEquals(mouth.relative(in),s.seat());
                assertEquals(in.getOpposite(),s.out());
                assertTrue(s.intact(sea));
            }
        }
    }

    @Test void theRoofIsEssentialAndGravelOnlyCountsAtTheBack() {
        shelf(Direction.EAST);
        var seat=mouth.east();
        for(var roof:List.of(Blocks.AIR,Blocks.WATER,Blocks.GRAVEL,Blocks.OAK_LOG,Blocks.STONE_SLAB)) {
            put(seat.above(),roof);
            assertNull(find());
        }
        put(seat.above(),Blocks.STONE);
        put(seat.east(),Blocks.WATER);
        assertNull(find());
        put(seat.east(),Blocks.GRAVEL);
        assertNotNull(find());
    }

    @Test void dryBlockedAndSteppedRoutesKeepTheOrdinaryHop() {
        for(var cell:List.of(mouth,mouth.east())) {
            for(var block:List.of(Blocks.AIR,Blocks.STONE,Blocks.OAK_FENCE,Blocks.LAVA,Blocks.BUBBLE_COLUMN)) {
                shelf(Direction.EAST);
                put(cell,block);
                assertNull(find());
            }
            shelf(Direction.EAST);
            put(cell.below(),Blocks.STONE_SLAB);
            assertNull(find());
            put(cell.below(),Blocks.WATER);
            assertNull(find());
            shelf(Direction.EAST);
            map.put(cell,Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL,5));
            assertNull(find());
        }
    }

    @Test void narrowTunnelAndOffsetStartDoNotForceASlide() {
        shelf(Direction.EAST);
        put(mouth.above(),Blocks.STONE);
        assertNull(find());
        put(mouth.above(),Blocks.AIR);
        for(var start:List.of(feet.add(.32,0,0),feet.add(0,.18,0),feet.add(0,0,-.32)))
            assertNull(SculpinLedge.find(sea,start,62));
        assertNull(SculpinLedge.find(sea,feet,61.5));
    }

    @Test void removalDuringTheHopCancelsThePocket() {
        for(var cell:List.of(mouth,mouth.east(),mouth.east().above(),mouth.east(2),mouth.east().below())) {
            shelf(Direction.EAST);
            var s=find();
            assertNotNull(s);
            put(cell,Blocks.AIR);
            assertFalse(s.intact(sea));
        }
    }

    @Test void noNeighborLoadDuringSelectionOrFallback() {
        shelf(Direction.EAST);
        var s=find();
        missing=1;
        assertNull(find());
        assertFalse(s.intact(sea));
        assertFalse(SculpinRules.cover(sea,mouth));
        assertTrue(Double.isNaN(SculpinRules.towardCover(sea,mouth)));
        assertFalse(SculpinRules.canHop(sea,feet.x,feet.y,feet.z,62,0,1));
        missing=0;
        reads=0;
        assertNull(find());
        assertFalse(s.intact(sea));
        assertEquals(0,reads);
    }

    @Test void brakingOverAChunkSeamIgnoresUnloadedCornersAndKeepsLoadedSteps() {
        shelf(Direction.EAST);
        missing=1;
        assertEquals(62,SculpinRules.bedUnder(sea,15.96,62.1,5.5));
        missing=99;
        put(mouth.east(),Blocks.STONE);
        assertEquals(63,SculpinRules.bedUnder(sea,15.96,62.1,5.5));
        reads=0;
        assertEquals(62,SculpinRules.bedUnder(sea,15.5,62.1,5.5));
        assertEquals(2,reads);
    }

    @Test void fearDamageAndNightYieldImmediately() {
        assertTrue(SculpinLedge.calm(SculpinRules.day(6000),0,.79F));
        assertFalse(SculpinLedge.calm(SculpinRules.day(18000),0,0));
        assertFalse(SculpinLedge.calm(true,0,.8F));
        assertFalse(SculpinLedge.calm(true,1,0));
    }

    @Test void yawEasesAroundTheShortWay() {
        for(var in:Direction.Plane.HORIZONTAL) {
            shelf(in);
            var s=find();
            float yaw=in.toYRot();
            for(int t=0;t<24;t++) {
                float next=s.faceOpening(yaw);
                assertTrue(Math.abs(Mth.wrapDegrees(next-yaw))<=8.001);
                yaw=next;
            }
            assertEquals(0F,Mth.wrapDegrees(yaw-s.out().toYRot()),.001F);
        }
    }

    @Test void theSweptHitboxStaysInTheTwoFullWaterCells() {
        int ticks=SculpinRules.HOP_TICKS;
        for(var in:Direction.Plane.HORIZONTAL) {
            shelf(in);
            var s=find();
            for(double x:new double[]{-.25,.25}) for(double z:new double[]{-.25,.25}) {
                var p=feet.add(x,0,z);
                assertEquals(s,SculpinLedge.find(sea,p,62));
                var delta=Vec3.atBottomCenterOf(s.seat()).subtract(p);
                assertTrue(delta.horizontalDistance()>=SculpinRules.HOP_MIN&&delta.horizontalDistance()<=SculpinRules.HOP_MAX);
                for(int t=1;t<=ticks;t++) {
                    assertTrue(s.onCourse(p,t));
                    double y=62+SculpinRules.HOVER+SculpinRules.arc(t,SculpinRules.HOP_LIFT);
                    p=p.add(delta.x/ticks,SculpinRules.vertical(y,p.y),delta.z/ticks);
                    assertTrue(p.y>=62&&p.y+SculpinRules.HEIGHT<63);
                    for(double dx:new double[]{-.18,.18}) for(double dz:new double[]{-.18,.18})
                        assertTrue(sea.getBlockState(BlockPos.containing(p.x+dx,p.y,p.z+dz)).is(Blocks.WATER));
                }
                assertTrue(s.onCourse(p,0));
                assertFalse(s.onCourse(p.add(.35,0,0),0));
            }
        }
    }
}
