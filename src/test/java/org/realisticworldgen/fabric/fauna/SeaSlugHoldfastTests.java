package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SeaSlugHoldfastTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 FEET=new Vec3(15.87,10,.5);
    private static final BlockPos STEM=new BlockPos(16,10,0);
    private final Map<BlockPos,BlockState> cells=new HashMap<>();
    private int missing=Integer.MAX_VALUE,reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    reads++;
                    yield cells.getOrDefault(p,(p.getY()<10?Blocks.GRAVEL:Blocks.WATER).defaultBlockState());
                }
                default->{
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });
    private void plant(BlockPos at) {
        cells.clear();
        cells.put(at,Blocks.KELP_PLANT.defaultBlockState());
        cells.put(at.above(),Blocks.KELP.defaultBlockState());
    }

    @Test void aPassingSlugCanInspectWhatTheCrawlerCannotClimb() {
        assertTrue(VanillaHabitats.accepts("sea_slug","ocean"));
        assertTrue(VanillaHabitats.accepts("sea_slug","lukewarm_ocean"));
        var row=FaunaTwoRows.ROWS.stream().filter(r->r.id.equals("sea_slug")).findFirst().orElseThrow();
        assertEquals(SmallFaunaStock.Spot.BED,row.spot);
        plant(STEM);
        var terrain=new Crawler.Terrain() {
            public boolean solid(int x,int y,int z) {
                var p=new BlockPos(x,y,z);
                var state=sea.getBlockState(p);
                return !state.getCollisionShape(sea,p).isEmpty()||SeaSlug.climbablePlant(state);
            }
            public boolean liquid(int x,int y,int z) {
                return !sea.getBlockState(new BlockPos(x,y,z)).getFluidState().isEmpty();
            }
        };
        assertEquals(Crawler.Verdict.EDGE,Crawler.look(terrain,FEET.x,FEET.z,10,-90,10,1).verdict());
        assertFalse(SeaSlugGraze.suitable(sea,FEET));
        for(int phase=0;phase<Crawler.CHECK_EVERY;phase++) {
            var h=new SeaSlugHoldfast();
            for(int age=1;age<=Crawler.CHECK_EVERY;age++) {
                boolean look=(age+phase)%Crawler.CHECK_EVERY==0;
                var feet=FEET.add(0,0,age*Crawler.SEA_SLUG);
                if(look) assertEquals(Crawler.Verdict.OK,Crawler.look(terrain,feet.x,feet.z,10,0,10,1).verdict());
                h.update(sea,age,look,true,feet,0);
                if(h.active()) break;
            }
            assertTrue(h.active());
        }
    }

    @Test void bothSidesOfFourHeadingsAndTimeZeroAreUnambiguous() {
        var center=new Vec3(5.5,10,5.5);
        for(int yaw=0;yaw<360;yaw+=90) for(int sign:new int[]{-1,1}) {
            var forward=Vec3.directionFromRotation(0,yaw);
            var side=new Vec3(forward.z,0,-forward.x).scale(sign);
            var stem=BlockPos.containing(center.add(side));
            plant(stem);
            cells.put(stem.above(),Blocks.KELP_PLANT.defaultBlockState());
            var h=new SeaSlugHoldfast();
            h.update(sea,1,true,true,center.add(side.scale(.35)),yaw);
            assertEquals(sign,h.stamp(0));
            assertEquals(sign,SeaSlugHoldfast.turn(h.stamp(0),12,0));
            assertEquals(0,SeaSlugHoldfast.turn(h.stamp(400),399,.5F));
            assertEquals(0,SeaSlugHoldfast.turn(h.stamp(400),428,0));
            assertEquals(sign*.5F,SeaSlugHoldfast.turn(h.stamp(400),423,0));
        }
    }

    @Test void waterSupportAndTheActualStemMustRemainInPlace() {
        for(int i=0;i<7;i++) {
            plant(STEM);
            var h=new SeaSlugHoldfast();
            h.update(sea,40,true,true,FEET,0);
            assertTrue(h.active());
            switch(i) {
                case 0->cells.put(STEM,Blocks.KELP.defaultBlockState());
                case 1->cells.put(STEM.above(),Blocks.WATER.defaultBlockState());
                case 2->cells.put(STEM.below(),Blocks.KELP_PLANT.defaultBlockState());
                case 3->cells.put(STEM.below(),Blocks.WATER.defaultBlockState());
                case 4->cells.put(STEM.west().below(),Blocks.AIR.defaultBlockState());
                case 5->cells.put(STEM.west(),Blocks.STONE.defaultBlockState());
                case 6->cells.put(STEM.west(),Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,1));
            }
            h.update(sea,41,false,true,FEET,0);
            assertFalse(h.active());
            h.update(sea,400,true,true,FEET,0);
            assertFalse(h.active());
        }
    }

    @Test void displacementWithdrawalAndEitherMissingChunkCancelAndRetainCooldown() {
        for(int i=0;i<5;i++) {
            missing=Integer.MAX_VALUE;
            plant(STEM);
            var h=new SeaSlugHoldfast();
            h.update(sea,40,true,true,FEET,0);
            assertTrue(h.active());
            reads=0;
            if(i<2) missing=i;
            if(i==2) h.cancel();
            else h.update(sea,41,false,i!=3,i==4?FEET.add(.01,0,0):FEET,0);
            assertEquals(0,h.stamp(100));
            h.update(sea,80,true,true,FEET,0);
            assertEquals(0,reads);
            assertFalse(h.active());
            h.update(sea,400,true,true,FEET,0);
            assertEquals(i>=2,h.active());
        }
    }

    @Test void frontRearCornersAndDistantStemsDoNotDistractAndIdleTicksReadNothing() {
        plant(STEM);
        var h=new SeaSlugHoldfast();
        for(int i=1;i<40;i++) h.update(sea,i,false,true,FEET,0);
        h.update(sea,40,true,false,FEET,0);
        h.update(sea,80,true,true,FEET.add(0,.1,0),0);
        h.update(sea,120,true,true,FEET.add(0,0,.46),0);
        h.update(sea,160,true,true,FEET.add(-.36,0,0),0);
        assertEquals(0,reads);
        for(int yaw:new int[]{90,-90,45}) h.update(sea,200,true,true,FEET,yaw);
        assertFalse(h.active());
        cells.clear();
        reads=0;
        h.update(sea,240,true,true,FEET,0);
        assertFalse(h.active());
        assertEquals(1,reads);
    }

    @Test void oneShortPauseThenNoFurtherReadsBeforeCooldown() {
        plant(STEM);
        var h=new SeaSlugHoldfast();
        assertTrue(SeaSlugHoldfast.TICKS<Crawler.CHECK_EVERY);
        for(int t=0;t<SeaSlugHoldfast.BETWEEN_STARTS;t++) {
            h.update(sea,40+t,t%Crawler.CHECK_EVERY==0,true,FEET,0);
            assertEquals(t<SeaSlugHoldfast.TICKS,h.active());
        }
        assertEquals(5*SeaSlugHoldfast.TICKS,reads);
        h.update(sea,40+SeaSlugHoldfast.BETWEEN_STARTS,true,true,FEET,0);
        assertTrue(h.active());
    }
}
