package org.realisticworldgen.fabric.mob;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.SalmonRunHotspots;
import org.realisticworldgen.fabric.mob.SalmonStation.Motion;

import static org.junit.jupiter.api.Assertions.*;

class OtterPoolTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Object river=new Object();
    private static final BlockPos FROM=new BlockPos(14,60,8);
    private static final BlockPos FISH=FROM.east(4);
    private static final long NOW=8000;

    @AfterEach void clear() {SalmonRunHotspots.clear(river);}

    private void leaps(BlockPos lip,long time,int count) {
        for(int i=0;i<count;i++)
            SalmonRunHotspots.record(river,time-i,lip,SalmonRunHotspots.Kind.STEP);
    }

    private String hunt(Object level,long now,double near,Motion activity,boolean visible) {
        var pool=new OtterPool<String>(level,now,FROM);
        pool.consider("cod",near,FROM.south(3),Motion.NONE);
        pool.consider("salmon",16,FISH,activity);
        return pool.pick(f->visible);
    }

    @Test void restingFishCanBeatASlightlyNearerFishButNotOneAtTheOttersNose() {
        assertEquals("salmon",hunt(river,NOW,11,Motion.HOLD,true));
        assertEquals("cod",hunt(river,NOW,10,Motion.HOLD,true));
        assertEquals("cod",hunt(river,NOW,11,Motion.PUSH,true));
        leaps(FISH,NOW,3);
        assertEquals("salmon",hunt(river,NOW,13,Motion.PUSH,true));
        assertEquals("cod",hunt(river,NOW,12,Motion.PUSH,true));
        assertEquals("salmon",hunt(river,NOW,7,Motion.HOLD,true));
        assertEquals("cod",hunt(river,NOW,1,Motion.HOLD,true));
    }

    @Test void actualRecentClusterMustBeLocalToTheFishTimeAndRiver() {
        leaps(FISH.east(4),NOW,2);
        assertEquals("cod",hunt(river,NOW,13,Motion.PUSH,true));
        leaps(FISH.east(4),NOW-2,1);
        assertEquals("salmon",hunt(river,NOW,13,Motion.PUSH,true));
        assertEquals("cod",hunt(new Object(),NOW,13,Motion.PUSH,true));
        assertEquals("cod",hunt(river,NOW-1,13,Motion.PUSH,true));
        assertEquals("cod",hunt(river,NOW+SalmonRunHotspots.WINDOW,13,Motion.PUSH,true));
        clear();
        leaps(FISH.east(5),NOW,3);
        assertEquals("cod",hunt(river,NOW,13,Motion.PUSH,true));
    }

    @Test void aVanillaFishAndAStoppedRunHaveNoBonusEvenAtAHotspot() {
        leaps(FISH,NOW,3);
        assertEquals(Motion.NONE,OtterPool.motion(new Object()));
        SalmonStation holding=()->Motion.HOLD;
        SalmonStation stopped=()->Motion.NONE;
        assertEquals("salmon",hunt(river,NOW,9,OtterPool.motion(holding),true));
        assertEquals("cod",hunt(river,NOW,9,OtterPool.motion(stopped),true));
        assertEquals("cod",hunt(river,NOW,15,Motion.NONE,true));
    }

    @Test void noRangeExpansionAndNoLosQueryForOrdinaryNearestOrAnEmptySurvey() {
        var pool=new OtterPool<String>(river,NOW,FROM);
        double limit=ChaseFishGoal.RANGE*ChaseFishGoal.RANGE;
        pool.consider("distant",limit,FROM.east(ChaseFishGoal.RANGE),Motion.HOLD);
        assertNull(pool.pick(f->fail("no target")));
        pool.consider("first",5,FISH,Motion.NONE);
        pool.consider("tie",5,FISH,Motion.NONE);
        assertEquals("first",pool.pick(f->fail("nearest already chosen")));
    }

    @Test void aBankOrAnUnloadedChunkVetoesOnlyTheOptionalDiversion() {
        assertEquals("cod",hunt(river,NOW,12,Motion.HOLD,false));
        var sight=new AtomicInteger();
        var level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                    case "hasChunk"->(int)args[0]!=1;
                    case "getMinY"->-64;
                    case "getHeight"->384;
                    default->{
                        if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                        throw new AssertionError(m);
                    }
                });
        for(var start:new BlockPos[]{FROM,FISH}) {
            var end=start.equals(FROM)?FISH:FROM;
            var pool=new OtterPool<String>(river,NOW,start);
            pool.consider("salmon",16,end,Motion.HOLD);
            pool.consider("cod",12,start.south(3),Motion.NONE);
            assertEquals("cod",pool.pick(f->OtterPool.loaded(level,start,end)&&sight.incrementAndGet()>0));
        }
        assertEquals(0,sight.get());
        assertTrue(OtterPool.loaded(level,FROM,FROM.west(2)));
    }

    @Test void aShoalSharesOneLeapSnapshotAndOneFinalSightDecision() {
        var pool=new OtterPool<String>(river,NOW,FROM);
        pool.consider("cod",13,FROM.south(3),Motion.NONE);
        pool.consider("first",24,FISH.above(2),Motion.PUSH);
        leaps(FISH,NOW,3);
        pool.consider("second",16,FISH,Motion.PUSH);
        assertEquals("cod",pool.pick(f->fail("no resampling within a search")));
        var next=new OtterPool<String>(river,NOW+20,FROM);
        next.consider("cod",13,FROM.south(3),Motion.NONE);
        for(int i=0;i<32;i++) next.consider("runner"+i,16,FISH,Motion.PUSH);
        var rays=new AtomicInteger();
        assertEquals("runner0",next.pick(f->rays.incrementAndGet()==1));
        assertEquals(1,rays.get());
    }
}
