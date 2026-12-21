package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TroutRoeDriftTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 START=new Vec3(14.5,62.48,7.5);
    private static final Vec3 WEST=new Vec3(-.11,0,0);
    private static final BlockPos BED=BlockPos.containing(START).east(2).below();
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private int missing=99,reads;
    private final LevelReader water=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk" -> (int)args[0]!=missing;
                case "getMinY" -> -64;
                case "getHeight" -> 384;
                case "getBlockState" -> {
                    var pos=(BlockPos)args[0];
                    assertNotEquals(missing,pos.getX()>>4,"unloaded column");
                    reads++;
                    yield blocks.getOrDefault(pos,pos.getY()<62?Blocks.GRAVEL.defaultBlockState():Blocks.WATER.defaultBlockState());
                }
                default -> {
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    private static AABB body(Vec3 feet) {
        return AABB.ofSize(feet.add(0,BrookTrout.HEIGHT*.5,0),BrookTrout.WIDTH,BrookTrout.HEIGHT,BrookTrout.WIDTH);
    }

    // A sentinel stands in for the optional Worldgen block in vanilla bootstrap.
    private TroutRoeDrift find(Vec3 feet,Vec3 flow) {
        return TroutRoeDrift.find(water,body(feet),flow,100,s->s.is(Blocks.CLAY));
    }

    private TroutRoeDrift drift() {
        blocks.put(BED,Blocks.CLAY.defaultBlockState());
        return assertDrift(find(START,WEST));
    }

    private static TroutRoeDrift assertDrift(TroutRoeDrift drift) {
        assertNotNull(drift);
        return drift;
    }

    @Test void onlyInMovingWaterBelowANearbyMound() {
        assertNull(find(START,null));
        assertNull(find(START,Vec3.ZERO));
        assertNull(find(START,WEST.scale(.05)));
        assertEquals(0,reads);
        assertNull(find(START,WEST));
        assertTrue(reads<=12);
        blocks.put(BED,Blocks.CLAY.defaultBlockState());
        assertNull(find(START,WEST.reverse()));
        assertNull(find(START.add(-2,0,0),WEST));
        assertNull(find(START.add(0,2,0),WEST));
        assertNotNull(find(START,WEST));
        assertNull(TroutRoeDrift.find(water,body(START),WEST,100,TroutRoeDrift::fresh));
        for(var state:List.of(Blocks.GRAVEL.defaultBlockState(),Blocks.FROGSPAWN.defaultBlockState(),
                Blocks.TURTLE_EGG.defaultBlockState(),Blocks.OAK_FENCE.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED,true))) assertFalse(TroutRoeDrift.fresh(state));
    }

    @Test void divePauseAndSlipBackInBothSlowAndFastWater() {
        for(var up:Direction.Plane.HORIZONTAL) for(double speed:new double[]{.025,.22}) {
            blocks.clear();
            var bed=BlockPos.containing(START).relative(up,2).below();
            blocks.put(bed,Blocks.CLAY.defaultBlockState());
            var flow=new Vec3(-up.getStepX()*speed,0,-up.getStepZ()*speed);
            var drift=assertDrift(find(START,flow));
            var feet=START;
            float yaw=up.toYRot()+180;
            for(int t=0;t<TroutRoeDrift.END;t++) {
                var movement=drift.move(water,body(feet),100+t,true);
                assertNotNull(movement);
                assertTrue(movement.length()<=.240001);
                if(t==24) assertEquals(0,movement.length(),1e-5);
                float turn=drift.turn(yaw,100+t);
                assertTrue(Math.abs(Mth.wrapDegrees(turn-yaw))<=24.001);
                yaw=turn;
                assertEquals(t<9,drift.darting(100+t));
                feet=feet.add(movement);
                assertTrue(feet.y>62&&feet.y<62.54);
                assertTrue(feet.subtract(Vec3.atCenterOf(bed)).horizontalDistance()>=1);
                if(t>=8&&t<14) {
                    assertEquals(.9,feet.subtract(START).horizontalDistance(),1e-5);
                    assertEquals(62.13,feet.y,1e-5);
                    assertEquals(0,Mth.wrapDegrees(yaw-up.toYRot()),.01);
                }
            }
            assertEquals(0,feet.distanceTo(START),1e-5);
            assertNull(drift.move(water,body(feet),125,true));
            assertSame(Blocks.CLAY.defaultBlockState(),blocks.get(bed));
        }
    }

    @Test void sideMoundsTurnTheTroutBackIntoTheCurrentEvenUnderASmallPush() {
        for(int side:new int[]{-1,1}) {
            blocks.clear();
            blocks.put(BED.offset(0,0,side),Blocks.CLAY.defaultBlockState());
            var drift=assertDrift(find(START,WEST));
            var feet=START;
            float yaw=-90;
            for(int t=0;t<TroutRoeDrift.END;t++) {
                if(t==4) feet=feet.add(-.08,0,-side*.03);
                var move=drift.move(water,body(feet),100+t,true);
                assertNotNull(move);
                feet=feet.add(move);
                yaw=drift.turn(yaw,100+t);
                if(t==8) assertEquals(side,feet.z-START.z,1e-5);
                if(t>=13) assertEquals(-90,yaw,.01);
            }
            assertEquals(0,feet.distanceTo(START),1e-5);
        }
    }

    @Test void noFinAboveAShallowSurfaceAndNoDryGapAcrossTwoLayers() {
        blocks.put(BED,Blocks.CLAY.defaultBlockState());
        for(int i=0;i<=2;i++) blocks.put(BED.west(i).above(2),Blocks.AIR.defaultBlockState());
        assertNull(find(START.add(0,.15,0),WEST));
        assertNotNull(find(START,WEST));
        blocks.clear();
        blocks.put(BED,Blocks.CLAY.defaultBlockState());
        var higher=START.add(0,.65,0);
        assertNotNull(find(higher,WEST));
        blocks.put(BED.west().above(),Blocks.ICE.defaultBlockState());
        assertNull(find(higher,WEST));
    }

    @Test void cannotCrossAnObstacleOrAnUnloadedColumn() {
        var plan=drift();
        for(var obstruction:List.of(Blocks.AIR.defaultBlockState(),Blocks.STONE.defaultBlockState(),
                Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true),
                Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL,5))) {
            blocks.put(BED.west().above(),obstruction);
            assertNull(find(START,WEST));
            assertNull(plan.move(water,body(START.add(.19,-.07,0)),102,true));
        }
        blocks.remove(BED.west().above());
        missing=1;
        assertNull(find(START,WEST));
        assertNull(plan.move(water,body(START),100,true));
        missing=-1;
        assertNull(find(new Vec3(.5,62.48,7.5),WEST.reverse()));
    }

    @Test void interruptInsteadOfFinishingAScriptedReturn() {
        var plan=drift();
        var at=body(plan.intercept());
        reads=0;
        assertNull(plan.move(water,at,110,false));
        assertNull(plan.move(water,at,99,true));
        assertNull(plan.move(water,at.move(.6,0,0),110,true));
        assertEquals(0,reads);
        blocks.put(BED,Blocks.GRAVEL.defaultBlockState());
        assertNull(plan.move(water,at,110,true));
        blocks.put(BED,plan.eggs());
        blocks.put(BED.above(),Blocks.ICE.defaultBlockState());
        assertNull(plan.move(water,at,110,true));
    }
}
