package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.SturgeonSift.*;

class SturgeonSiftTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 HERE=new Vec3(7.5,10.25,7.25);
    private final SturgeonSift sift=new SturgeonSift();
    private final Map<BlockPos,BlockState> changes=new HashMap<>();
    private Block sediment=Blocks.GRAVEL;
    private int missing=Integer.MAX_VALUE,reads;
    private final LevelReader river=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "getMinY"->-64;
                case "getHeight"->384;
                case "hasChunk"->(int)args[1]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getZ()>>4,"read beyond loaded river");
                    reads++;
                    Block b=p.getY()<10?sediment:p.getY()>=14?Blocks.AIR:Blocks.WATER;
                    yield changes.getOrDefault(p,b.defaultBlockState());
                }
                default->{
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    private static AABB body(Vec3 p,float scale) {
        double r=SturgeonRules.WIDTH*.5*scale;
        return new AABB(p.add(-r,0,-r),p.add(r,SturgeonRules.HEIGHT*scale,r));
    }
    private boolean start() {return sift.begin(river,body(HERE,1),Vec3.ZERO,0,1,0,.5F);}

    @Test void plainWildlifeRiverAtNightNeedsNoRunOrPlanet() {
        assertTrue(VanillaHabitats.accepts("sturgeon","river"));
        assertTrue(VanillaHabitats.accepts("sturgeon","frozen_river"));
        assertFalse(VanillaHabitats.accepts("sturgeon","warm_ocean"));
        assertTrue(SturgeonRules.night(18000));
        assertFalse(SturgeonRules.night(6000));
        assertEquals(Sturgeon.State.FORAGE,Sturgeon.stateFor(false,true,false,
                SturgeonRules.Stage.IDLE,false,false,true,SturgeonRules.night(18000)));
        assertTrue(start());
    }

    /** Integrate the vanilla fish's eye buoyancy, travel, drag and sink over four blocks of water.
     *  Keep a real swept collision check on every commanded step. */
    private List<Step> pass(float scale) {
        var strip=new ArrayList<Step>();
        var box=body(HERE,scale);
        var floor=new AABB(0,9,0,16,10,16);
        Vec3 velocity=Vec3.ZERO;
        assertTrue(sift.begin(river,box,velocity,0,scale,0,.5F));
        for(int t=0;t<LENGTH;t++) {
            Step s=sift.step(river,box,velocity,scale,t);
            assertNotNull(s,"step "+t);
            strip.add(s);
            assertEquals(t==FIRST||t==SECOND,s.sip()!=null);
            if(s.sip()!=null) {
                assertEquals(sediment,s.bed().getBlock());
                assertTrue(s.sip().y>10&&s.sip().y<10.18);
                assertEquals(.628*scale,s.sip().subtract(box.getBottomCenter()).horizontalDistance(),1e-5);
                assertTrue(s.velocity().horizontalDistance()<.014);
                assertEquals(10,BlockPos.containing(s.sip()).getY());
            }
            Vec3 step=s.velocity().add(0,.005,0);
            assertFalse(box.collidedAlongVector(step,List.of(floor)));
            box=box.move(step);
            velocity=step.scale(.9).add(0,-.005,0);
        }
        assertNull(sift.step(river,box,velocity,scale,LENGTH));
        assertFalse(sift.active());
        assertTrue(box.minY>10.16,"rises away from bed");
        double glide=box.getBottomCenter().z-HERE.z;
        assertTrue(glide>.9&&glide<1.15);
        return strip;
    }

    @Test void twoSlowTouchesOnOppositeSidesOfAGravelStrip() {
        var steps=pass(1);
        assertTrue(steps.get(FIRST).yaw()>6&&steps.get(SECOND).yaw()<-6);
        assertTrue(steps.get(FIRST).sip().x<HERE.x&&steps.get(SECOND).sip().x>HERE.x);
        assertTrue(steps.get(SECOND).sip().z>steps.get(FIRST).sip().z+.3);
    }

    @Test void smallFishCanReadSand() {
        sediment=Blocks.SAND;
        pass(SturgeonRules.NORMAL_MIN);
    }

    @Test void aLargeOldFishCanReadRedSand() {
        sediment=Blocks.RED_SAND;
        pass(SturgeonRules.OLD_MAX);
    }

    @Test void touchingTheBottomIsRequiredEvenWhenThePoseWouldAlreadyBeForage() {
        assertFalse(sift.begin(river,body(HERE.add(0,.4,0),1),Vec3.ZERO,0,1,0,.5F));
        assertEquals(0,reads);
        sediment=Blocks.STONE;
        assertFalse(sift.begin(river,body(HERE,1),Vec3.ZERO,0,1,40,.5F));
        sediment=Blocks.GRAVEL;
        changes.put(new BlockPos(7,9,8),Blocks.AIR.defaultBlockState());
        assertFalse(sift.begin(river,body(HERE,1),Vec3.ZERO,0,1,80,.5F));
    }

    @Test void theSnoutMayNotPassThroughRockIceOrFlowingWater() {
        var p=new BlockPos(7,10,8);
        int t=0;
        for(var block:List.of(Blocks.STONE.defaultBlockState(),Blocks.ICE.defaultBlockState(),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,4),Blocks.AIR.defaultBlockState())) {
            changes.put(p,block);
            assertFalse(sift.begin(river,body(HERE,1),Vec3.ZERO,0,1,t,.5F));
            t+=40;
        }
    }

    @Test void oldFishNeedClearanceAboveTheTailEvenOutsideTheHitbox() {
        var ice=new BlockPos(7,11,5);
        changes.put(ice,Blocks.ICE.defaultBlockState());
        assertFalse(body(HERE,2).intersects(new AABB(ice)));
        assertFalse(sift.begin(river,body(HERE,2),Vec3.ZERO,0,2,0,.5F));
        assertTrue(sift.begin(river,body(HERE,1),Vec3.ZERO,0,1,40,.5F));
    }

    @Test void newObstacleOrChangedBedCancelsEvenOnATouchTick() {
        for(var pos:List.of(new BlockPos(7,10,8),new BlockPos(7,9,8))) {
            SturgeonSift probe=new SturgeonSift();
            assertTrue(probe.begin(river,body(HERE,1),Vec3.ZERO,0,1,0,.5F));
            changes.put(pos,Blocks.STONE.defaultBlockState());
            assertNull(probe.step(river,body(new Vec3(7.5,10.05,7.65),1),Vec3.ZERO,1,FIRST));
            assertFalse(probe.active());
            changes.clear();
        }
    }

    @Test void aChunkEdgeIsClosedBeforeAnyBlockReads() {
        Vec3 near=new Vec3(7.5,10.1,15.1);
        missing=1;
        assertFalse(sift.begin(river,body(near,1),Vec3.ZERO,0,1,0,.5F));
        assertEquals(0,reads);
        missing=Integer.MAX_VALUE;
        assertTrue(sift.begin(river,body(near,1),Vec3.ZERO,0,1,40,.5F));
        missing=1;
        assertNull(sift.step(river,body(near.add(0,0,.32),1),Vec3.ZERO,1,40+FIRST));
        assertFalse(sift.active());
    }

    @Test void afterAPreyOrBreachInterruptThereIsNoDelayedSecondDraw() {
        assertTrue(start());
        assertNotNull(sift.step(river,body(HERE,1),Vec3.ZERO,1,1));
        sift.stop();
        int before=reads;
        for(int t=2;t<420;t++) {
            assertFalse(sift.due(t));
            assertNull(sift.step(river,body(HERE,1),Vec3.ZERO,1,t));
        }
        assertEquals(before,reads);
        assertTrue(sift.due(420));
    }

    @Test void anExternalPushOrSuddenDisplacementInterruptsBeforeTheNextCue() {
        assertTrue(start());
        assertNull(sift.step(river,body(HERE,1),new Vec3(.22,0,0),1,1));
        assertFalse(sift.active());
        assertTrue(sift.begin(river,body(HERE,1),Vec3.ZERO,0,1,420,.5F));
        int before=reads;
        assertNull(sift.step(river,body(HERE.add(12,0,0),1),Vec3.ZERO,1,420+FIRST));
        assertEquals(before,reads);
        assertFalse(sift.active());
    }

    @Test void aSatedAlarmedHurtOrFastFishDoesNotProbe() {
        assertTrue(unhurried(false,0,.1F,0));
        assertFalse(unhurried(false,0,.35F,0));
        assertFalse(unhurried(true,0,0,0));
        assertFalse(unhurried(false,1,0,0));
        assertFalse(unhurried(false,0,0,1));
        assertFalse(sift.begin(river,body(HERE,1),new Vec3(.14,0,0),0,1,0,.5F));
        assertEquals(0,reads);
    }

    @Test void retriesAreStaggeredAndDoNotSpendReadsBetweenChecks() {
        sediment=Blocks.STONE;
        assertFalse(start());
        int before=reads;
        for(int t=1;t<40;t++) assertFalse(sift.begin(river,body(HERE,1),Vec3.ZERO,0,1,t,.5F));
        assertEquals(before,reads);
        assertTrue(sift.due(40));
        assertFalse(sift.begin(river,body(HERE,1),Vec3.ZERO,0,1,40,1));
        assertFalse(sift.due(89));
        assertTrue(sift.due(90));
    }
}
