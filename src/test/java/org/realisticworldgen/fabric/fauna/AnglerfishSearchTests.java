package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AnglerfishSearchTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 post=new Vec3(15.75,20,8.5);
    private final AnglerfishGoals.Lure lure=new AnglerfishGoals.Lure();
    private final AnglerfishSearch search=new AnglerfishSearch();
    private int missing=-1,reads;
    private BlockPos wall;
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
                    yield (p.equals(wall)?Blocks.STONE:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    AnglerfishSearchTests() {
        lure.post=post;
        lure.scans=1;
    }

    private byte tick(int t) {return search.step(sea,t,0,post,35,17,lure,true);}
    private void begin() {
        for(int i=1;i<100;i++)assertEquals(0,tick(i));
        assertEquals(0,reads);
        assertEquals(AnglerfishSearch.START,tick(100));
    }

    @Test void aQuietPostGetsOneCuePerSweepWithoutTouchingTheHunt() {
        begin();
        for(int t=101;t<379;t++)assertEquals(0,tick(t));
        assertEquals(AnglerfishSearch.START,tick(379));
        assertEquals(1,lure.scans);
        assertEquals(0,lure.lastPrey);
        assertNull(lure.tempted);
        assertFalse(lure.tell.winding());
        assertFalse(lure.lunging);
        assertEquals(-1,lure.gulpedAt);
        assertSame(post,lure.post);
    }

    @Test void slowHoverIsEnoughButShallowsBedAndDisplacedOrIneligibleFishNeverStart() {
        for(int run=0;run<5;run++) {
            var sweep=new AnglerfishSearch();
            lure.post=run==4?post.add(1,0,0):post;
            Vec3 pos=post,velocity=Vec3.ZERO;
            int cues=0;
            for(int i=1;i<=190;i++) {
                velocity=Hover.steer(pos,velocity,Hover.bobbed(post,i,0),Hover.GAIN,AnglerfishRules.DRIFT_SPEED);
                pos=pos.add(velocity);
                byte cue=sweep.step(sea,i,3,pos,run==1?34:40,run==2?18:15,lure,run!=3);
                if(cue==AnglerfishSearch.START)cues++;
            }
            assertEquals(run==0?1:0,cues);
        }
    }

    @Test void actualEmptyLureScansKeepTheirCadenceAndTriggerAnIdleSweep() {
        lure.scans=0;
        lure.nextScan=10;
        var goal=new AnglerfishGoals.LureGoal(null,lure) {
            int time,queries;
            @Override protected long now() {return time;}
            @Override protected Vec3 bulb() {return post.add(0,.255,.32);}
            @Override protected java.util.List<LivingEntity> inBox(AABB box) {
                queries++;
                return java.util.List.of();
            }
        };
        for(int t=1;t<=140;t++) {
            goal.time=t;
            goal.tick();
            assertEquals(t==109?AnglerfishSearch.START:0,tick(t));
        }
        assertEquals(7,goal.queries);
        assertEquals(7,lure.scans);
        assertEquals(150,lure.nextScan);
        assertTrue(lure.nudged.isEmpty());
        assertEquals(-1,lure.gulpedAt);
    }

    @Test void theFirstPreySightingStopsTheSweepBeforeTheTell() {
        begin();
        lure.lastPrey=101;
        assertEquals(AnglerfishSearch.STOP,tick(101));
        lure.tell.begin();
        assertEquals(0,tick(102));
        assertTrue(lure.tell.winding());
        assertEquals(0,lure.tell.ticks());
        lure.untempt();
        lure.ate(103,6000);
        for(int t=103;t<=500;t++)assertEquals(0,tick(t));
    }

    @Test void startleTakesOverWithoutRelightingOrMovingThePost() {
        begin();
        var back=post.add(0,0,2);
        lure.startle(101,80,back);
        assertEquals(AnglerfishSearch.STOP,tick(101));
        assertEquals(0,tick(102));
        assertEquals(181,lure.darkUntil);
        assertSame(back,lure.post);
    }

    @Test void blockedBulbAndSkippedTicksReleaseTheCue() {
        begin();
        wall=BlockPos.containing(post).east();
        assertEquals(AnglerfishSearch.STOP,tick(101));
        wall=null;
        for(int t=102;t<379;t++)assertEquals(0,tick(t));
        assertEquals(AnglerfishSearch.START,tick(379));
        assertEquals(AnglerfishSearch.STOP,tick(381));
    }

    @Test void aSolidBlockUnderTheJawPreventsTheCue() {
        wall=BlockPos.containing(post).below();
        for(int t=1;t<=200;t++)assertEquals(0,tick(t));
        assertTrue(reads>0);
    }

    @Test void unloadedBorderCostsNoBlockReads() {
        missing=1;
        for(int t=1;t<400;t++)assertEquals(0,tick(t));
        assertEquals(0,reads);
    }
}
