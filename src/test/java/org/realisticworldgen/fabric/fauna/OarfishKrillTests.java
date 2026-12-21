package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OarfishKrillTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final OarfishKrill follow=new OarfishKrill();
    private final Vec3 origin=new Vec3(14.3,20,8.5);
    private final Vec3 cloud=origin.add(0,4.5,1.3);
    private int missing=-1,reads;
    private BlockPos wall;
    private BlockState obstacle;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    reads++;
                    yield p.equals(wall)?obstacle:Blocks.WATER.defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    @Test void bothSpeciesShareColdDeepWater() {
        for(String id:new String[]{"oarfish","krill_swarm"}) {
            assertTrue(VanillaHabitats.accepts(id,"deep_cold_ocean"));
            assertTrue(VanillaHabitats.accepts(id,"deep_frozen_ocean"));
            assertFalse(VanillaHabitats.accepts(id,"river"));
        }
    }

    @Test void firstAlarmTickDropsTheTargetAndScatteredKrillCannotBeChosen() {
        assertFalse(follow.upright(30,99,true));
        assertTrue(follow.upright(32,100,true));
        follow.begin(32,14);
        assertNotNull(follow.step(sea,32,origin,Vec3.ZERO,0,cloud));
        assertFalse(follow.upright(33,95,false));
        assertEquals(-1,follow.target());
        assertFalse(follow.search(64,0));
        follow.begin(224,14);
        assertFalse(follow.upright(225,100,false));
        assertEquals(-1,follow.target());
        assertTrue(OarfishKrill.calm(30,0));
        assertFalse(OarfishKrill.calm(30,.01F));
        assertFalse(OarfishKrill.calm(0,0));
    }

    @Test void onlyNearbyLayersAboveTheMouth() {
        assertTrue(Double.isFinite(OarfishKrill.distance(origin,cloud)));
        assertFalse(Double.isFinite(OarfishKrill.distance(origin,origin.add(0,3.3,0))));
        assertFalse(Double.isFinite(OarfishKrill.distance(origin,origin.add(0,5.31,0))));
        assertFalse(Double.isFinite(OarfishKrill.distance(origin,origin.add(2.61,4.5,0))));
        assertTrue(OarfishKrill.distance(origin,cloud)<OarfishKrill.distance(origin,cloud.add(0,.4,0)));
    }

    @Test void risesToDriftingKrillAtTheHeightOfTheUprightSnout() {
        for(float initial:new float[]{0,90,-90,180}) {
            var track=new OarfishKrill();
            track.begin(0,4);
            var pos=origin;
            var velocity=Vec3.ZERO;
            float yaw=initial;
            int ticks=0;
            for(;ticks<82;ticks++) {
                var swarm=cloud.add(.012*ticks,.01*ticks,0);
                var move=track.step(sea,ticks,pos,velocity,yaw,swarm);
                if(move==null) {
                    assertTrue(pos.add(0,3,0).distanceTo(swarm)<.62,"missed with heading "+initial);
                    break;
                }
                // PelagicFish.swim and travelInWater in a clear water column.
                yaw=Mth.approachDegrees(yaw,move.heading(),7);
                var desired=PelagicFish.forward(yaw).scale(move.speed()).add(0,move.rise(),0);
                velocity=velocity.lerp(desired,.32);
                assertTrue(velocity.length()<.11);
                pos=pos.add(velocity);
                velocity=velocity.scale(.96);
            }
            assertTrue(ticks>20&&ticks<80);
            assertTrue(pos.y>origin.y+1.4);
            assertEquals(-1,track.target());
        }
    }

    @Test void staggeredSearchAndCooldownSurviveRepeatedInterrupts() {
        int searches=0;
        for(int i=0;i<320;i++)if(follow.search(i,7))searches++;
        assertEquals(10,searches);
        follow.begin(25,7);
        assertFalse(follow.search(57,7));
        follow.stop(26);
        for(int i=27;i<206;i++) {
            follow.stop(i);
            assertFalse(follow.search(i,7));
        }
        assertTrue(follow.search(217,7));
        assertNull(follow.step(sea,217,origin,Vec3.ZERO,0,cloud));
        assertEquals(0,reads);
    }

    @Test void gapKnockbackAndLostSwarmDropTheTarget() {
        follow.begin(0,2);
        assertNotNull(follow.step(sea,0,origin,Vec3.ZERO,0,cloud));
        assertNull(follow.step(sea,2,origin,Vec3.ZERO,0,cloud));
        follow.begin(200,2);
        assertNull(follow.step(sea,200,origin,new Vec3(0,.15,0),0,cloud));
        follow.begin(400,2);
        assertNull(follow.step(sea,400,origin,Vec3.ZERO,0,cloud.add(0,0,3)));
        assertEquals(-1,follow.target());
    }

    @Test void blockedTailOrInterruptedWaterLineEndsTheRise() {
        for(var state:new BlockState[]{Blocks.STONE.defaultBlockState(),Blocks.AIR.defaultBlockState(),
                Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true),
                Blocks.BUBBLE_COLUMN.defaultBlockState()}) {
            obstacle=state;
            wall=BlockPos.containing(origin).below(2);
            follow.begin(0,2);
            assertNull(follow.step(sea,0,origin,Vec3.ZERO,0,cloud));
            wall=BlockPos.containing(cloud);
            follow.begin(0,2);
            assertNull(follow.step(sea,0,origin,Vec3.ZERO,0,cloud));
        }
    }

    @Test void missingSwarmOrTailChunkNeverRead() {
        missing=1;
        follow.begin(0,2);
        assertNull(follow.step(sea,0,origin.add(.4,0,0),Vec3.ZERO,0,cloud));
        assertEquals(0,reads);
        follow.begin(0,2);
        assertNull(follow.step(sea,0,origin,Vec3.ZERO,0,origin.add(2.5,4,0)));
        assertEquals(-1,follow.target());
    }

    @Test void unreachableMovingLayerTimesOut() {
        follow.begin(0,2);
        for(int i=0;i<80;i++)assertNotNull(follow.step(sea,i,origin,Vec3.ZERO,0,cloud));
        assertNull(follow.step(sea,80,origin,Vec3.ZERO,0,cloud));
        assertEquals(-1,follow.target());
    }
}
