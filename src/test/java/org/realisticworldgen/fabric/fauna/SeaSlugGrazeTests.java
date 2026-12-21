package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SeaSlugGrazeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 HERE=new Vec3(8.5,10,8.5);
    private int missing=Integer.MAX_VALUE,reads;
    private BlockPos changed;
    private BlockState obstacle;
    private BlockState bed=Blocks.TUBE_CORAL_BLOCK.defaultBlockState();
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    reads++;
                    assertNotEquals(missing,p.getX()>>4);
                    if(p.equals(changed)) yield obstacle;
                    yield p.getY()<10?bed:Blocks.WATER.defaultBlockState();
                }
                default->{
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    @Test void bothHabitatTablesAndTheCrawlerAcceptTheReefBed() {
        assertTrue(VanillaHabitats.accepts("sea_slug","warm_ocean"));
        assertFalse(VanillaHabitats.accepts("sea_slug","river"));
        var row=FaunaTwoRows.ROWS.stream().filter(r->r.id.equals("sea_slug")).findFirst().orElseThrow();
        assertEquals(SmallFaunaStock.Spot.BED,row.spot);
        var terrain=new Crawler.Terrain() {
            public boolean solid(int x,int y,int z) {
                var at=new BlockPos(x,y,z);
                return !sea.getBlockState(at).getCollisionShape(sea,at).isEmpty();
            }
            public boolean liquid(int x,int y,int z) {
                return !sea.getBlockState(new BlockPos(x,y,z)).getFluidState().isEmpty();
            }
        };
        for(var block:List.of(Blocks.TUBE_CORAL_BLOCK,Blocks.BRAIN_CORAL_BLOCK,Blocks.BUBBLE_CORAL_BLOCK,
                Blocks.FIRE_CORAL_BLOCK,Blocks.HORN_CORAL_BLOCK,Blocks.WET_SPONGE)) {
            bed=block.defaultBlockState();
            assertTrue(Crawler.canSit(terrain,8,10,8));
            assertEquals(Crawler.Verdict.OK,Crawler.look(terrain,8.9,8.5,10,-90,10,1).verdict());
            assertTrue(SeaSlugGraze.suitable(sea,HERE));
        }
    }

    @Test void evenOneReefBlockAtTheSpawnPointLastsUntilTheFirstEligibleLook() {
        bed=Blocks.SAND.defaultBlockState();
        changed=new BlockPos(8,9,8);
        obstacle=Blocks.BRAIN_CORAL_BLOCK.defaultBlockState();
        for(int offset=0;offset<Crawler.CHECK_EVERY;offset++) for(int yaw=0;yaw<360;yaw+=45) {
            var g=new SeaSlugGraze();
            var move=Vec3.directionFromRotation(0,yaw).scale(Crawler.SEA_SLUG);
            for(int age=1;age<2*Crawler.CHECK_EVERY&&!g.active();age++) {
                boolean look=(age+offset)%Crawler.CHECK_EVERY==0;
                g.update(sea,age,look,true,HERE.add(move.scale(age)));
            }
            assertTrue(g.active());
        }
        assertFalse(SeaSlugGraze.suitable(sea,HERE.add(.33,0,0)));
    }

    @Test void ordinaryRockDeadCoralAndUnsupportedOrFloatingFeetNeverTrigger() {
        for(var block:List.of(Blocks.STONE,Blocks.SAND,Blocks.SPONGE,Blocks.DEAD_BRAIN_CORAL_BLOCK,
                Blocks.FIRE_CORAL,Blocks.KELP_PLANT,Blocks.WATER,Blocks.AIR)) {
            bed=block.defaultBlockState();
            assertFalse(SeaSlugGraze.suitable(sea,HERE));
        }
        bed=Blocks.WET_SPONGE.defaultBlockState();
        assertFalse(SeaSlugGraze.suitable(sea,HERE.add(0,.1,0)));
    }

    @Test void firstLookAfterSettlingThenTwoStrokesAndAnIdleCooldown() {
        var g=new SeaSlugGraze();
        for(int age=1;age<50;age++) g.update(sea,age,age==10,true,HERE);
        assertEquals(0,reads);
        assertTrue(SeaSlug.GRAZE_TICKS<Crawler.CHECK_EVERY);
        for(int t=0;t<SeaSlugGraze.BETWEEN_STARTS;t++) {
            g.update(sea,50+t,t%Crawler.CHECK_EVERY==0,true,HERE);
            assertEquals(t<SeaSlug.GRAZE_TICKS,g.active());
        }
        assertEquals(SeaSlug.GRAZE_TICKS*2,reads);
        g.update(sea,50+SeaSlugGraze.BETWEEN_STARTS,true,true,HERE);
        assertTrue(g.active());
    }

    @Test void withdrawalBlockedCrawlAndDisplacementBreakThePause() {
        for(int interruption=0;interruption<3;interruption++) {
            var g=new SeaSlugGraze();
            g.update(sea,40,true,false,HERE);
            assertFalse(g.active());
            g.update(sea,80,true,true,HERE);
            assertTrue(g.active());
            if(interruption==0) g.cancel();
            else g.update(sea,81,false,interruption==2,interruption==2?HERE.add(.01,0,0):HERE);
            assertFalse(g.active());
            g.update(sea,120,true,true,HERE);
            assertFalse(g.active());
        }
    }

    @Test void movingWaterObstaclesOrAChangedReefCornerStopContact() {
        var edge=new Vec3(8.93,10,8.94);
        for(var state:List.of(Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,1),
                Blocks.AIR.defaultBlockState(),Blocks.KELP.defaultBlockState(),Blocks.STONE.defaultBlockState())) {
            var g=new SeaSlugGraze();
            changed=null;
            g.update(sea,40,true,true,edge);
            assertTrue(g.active());
            changed=new BlockPos(9,10,9);
            obstacle=state;
            g.update(sea,41,false,true,edge);
            assertFalse(g.active());
        }
        changed=new BlockPos(9,9,9);
        obstacle=Blocks.DEAD_TUBE_CORAL_BLOCK.defaultBlockState();
        assertFalse(SeaSlugGraze.suitable(sea,edge));
    }

    @Test void missingChunkAtEitherSeamIsNeverRead() {
        for(double x:new double[]{15.9,-15.9}) {
            var feet=new Vec3(x,10,.5);
            var g=new SeaSlugGraze();
            missing=Integer.MAX_VALUE;
            g.update(sea,40,true,true,feet);
            assertTrue(g.active());
            missing=x>0?1:-2;
            g.update(sea,41,false,true,feet);
            assertFalse(g.active());
            assertFalse(SeaSlugGraze.suitable(sea,feet));
        }
    }
}
