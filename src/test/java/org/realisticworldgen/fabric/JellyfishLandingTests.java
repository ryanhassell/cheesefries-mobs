package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.UpsideDownJellyfish.*;

class JellyfishLandingTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 feet=new Vec3(14.5,10.68,4.5),east=new Vec3(1,0,0);
    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private final BlockPos sand=new BlockPos(15,9,4);
    private int missing=Integer.MIN_VALUE,reads;

    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunksAt","hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"unloaded read");
                    reads++;
                    yield blocks.getOrDefault(p,p.getY()<10?Blocks.STONE:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private JellyfishLanding find(Vec3 at) {
        return JellyfishLanding.choose(sea,at,Vec3.ZERO,east,point->false);
    }

    @Test void threePulsesAndTheOrdinaryCoastReachTheBedInEveryRhythm() {
        blocks.put(sand,Blocks.SAND);
        for(int beat=10;beat<=14;beat++)for(int phase=0;phase<beat;phase++) {
            int looks=0,pulses=0,clock=phase;
            var at=feet;
            var v=new Vec3(.018,.003,0);
            JellyfishLanding landing=null;
            for(int remaining=DRIFT_MIN-1;remaining>=0;remaining--,clock++) {
                if(JellyfishLanding.due(remaining,beat)) {
                    int before=reads;
                    landing=JellyfishLanding.choose(sea,at,v,east,p->false);
                    assertNotNull(landing);
                    assertEquals(sand,landing.bed());
                    assertTrue(reads-before<=40);
                    looks++;
                }
                if(landing==null)continue;
                assertTrue(landing.clear(sea,at,v));
                var push=Vec3.ZERO;
                if(clock%beat==0) {
                    push=landing.push(at,v,remaining,beat);
                    assertTrue(push.horizontalDistance()<=THRUST+.000001);
                    assertTrue(push.y>=0&&push.y<LIFT);
                    pulses++;
                }
                v=v.add(push).add(0,-SINK*.5,0).scale(DRAG);
                at=at.add(v);
                assertTrue(at.y>10&&at.y<11.45);
            }
            assertEquals(1,looks);
            assertEquals(3,pulses);
            // Sink without any further steering. Measure the first touch.
            for(int i=0;i<100&&at.y>10;i++) {
                v=v.add(0,-SINK,0).scale(REST_DRAG);
                at=at.add(v);
            }
            assertTrue(at.y<=10);
            assertTrue(at.subtract(landing.centre()).horizontalDistance()<.04,"phase "+phase+" beat "+beat);
        }
    }

    @Test void noSoftFloorOrOnlyOccupiedSitesLeavesTheOriginalDriftAlone() {
        assertNull(find(feet));
        blocks.put(sand,Blocks.MUD);
        assertEquals(sand,find(feet).bed());
        assertNull(JellyfishLanding.choose(sea,feet,Vec3.ZERO,east,p->true));
        var other=new BlockPos(14,9,5);
        blocks.put(other,Blocks.CLAY);
        var spot=JellyfishLanding.choose(sea,feet,Vec3.ZERO,east,p->p.x>15);
        assertEquals(other,spot.bed());
        assertNull(find(feet.add(0,1,0)),"too far down");
        assertNull(JellyfishLanding.choose(sea,feet,Vec3.ZERO,east.reverse(),p->p.z>5),
                "never steer back into the disturbance");
    }

    @Test void waterMustCoverTheArmsAndTheWholeDescent() {
        blocks.put(sand,Blocks.SAND);
        var landing=find(feet);
        assertNotNull(landing);
        for(var obstacle:new Block[]{Blocks.ICE,Blocks.AIR,Blocks.STONE}) {
            blocks.put(sand.above(2),obstacle);
            assertNull(find(feet));
            assertFalse(landing.clear(sea,feet,Vec3.ZERO));
            blocks.remove(sand.above(2));
        }
        assertFalse(landing.clear(sea,feet,east.scale(.2)),"external shove");
        blocks.put(sand.above(),Blocks.SEAGRASS);
        assertTrue(landing.clear(sea,feet,Vec3.ZERO));
        blocks.put(sand,Blocks.STONE);
        assertFalse(landing.clear(sea,feet,Vec3.ZERO));
    }

    @Test void liftingFromRecessedMudStillNeedsClearWaterAhead() {
        var box=new AABB(14.25,9.875,4.25,14.75,10.125,4.75);
        assertFalse(JellyfishLanding.ahead(sea,box,1,0),"no exemption for a solid rock");
        blocks.put(sand.west(),Blocks.MUD);
        assertTrue(JellyfishLanding.ahead(sea,box,1,0));
        assertFalse(JellyfishLanding.ahead(sea,box,0,0));
        blocks.put(sand.above(),Blocks.STONE);
        assertFalse(JellyfishLanding.ahead(sea,box,1,0));
        blocks.clear();
        missing=1;
        int before=reads;
        assertFalse(JellyfishLanding.ahead(sea,box,1,0));
        assertEquals(before,reads);
    }

    @Test void unloadedBedAndUnloadedMarginStopTheApproach() {
        var border=feet.add(1,0,0);
        var edge=sand.east();
        blocks.put(edge,Blocks.RED_SAND);
        var spot=find(border);
        assertNotNull(spot);
        missing=1;
        assertFalse(spot.clear(sea,border,Vec3.ZERO));
        assertNull(find(border));
        blocks.put(sand,Blocks.SAND);
        var local=find(border);
        assertNotNull(local);
        assertFalse(local.clear(sea,border.add(.2,0,0),Vec3.ZERO),"bell reaches across boundary");
        assertTrue(local.clear(sea,border,Vec3.ZERO));
    }
}
