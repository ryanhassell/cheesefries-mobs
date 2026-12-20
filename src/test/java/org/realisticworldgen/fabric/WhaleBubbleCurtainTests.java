package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.BlowGoal;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.WhaleBubbleCurtain.*;
import static org.realisticworldgen.fabric.mob.BlowGoal.Breath.DOWN;

class WhaleBubbleCurtainTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final AtomicInteger reads=new AtomicInteger();
    private boolean loaded=true;
    private BlockPos blocked;
    private final LevelReader ocean=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunksAt"->loaded;
                case "getBlockState"->{
                    assertTrue(loaded,"unloaded block read");
                    reads.incrementAndGet();
                    var p=(BlockPos)args[0];
                    yield (p.equals(blocked)?Blocks.ICE:p.getY()>20?Blocks.AIR:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });
    private final Vec3 forward=new Vec3(0,0,1);
    private final Ball ball=ball(0,17,10);

    private Ball ball(double x,double y,double z) {
        return new Ball(81,new Vec3(x,y,z),2.65,20+8D/9,78,1);
    }
    private float tryIt(WhaleBubbleCurtain arc,int tick,Ball target) {
        return arc.step(ocean,tick,Vec3.ZERO,forward,target,DOWN,false);
    }

    @Test void aMovingApproachShowsJustOneCurtainAndRespectsItsCooldown() {
        var arc=new WhaleBubbleCurtain();
        for(int i=0;i<=LENGTH;i++) {
            var feet=forward.scale(i*.126);
            assertEquals(i/(float)LENGTH,arc.step(ocean,i,feet,forward,ball,DOWN,false),.001);
        }
        assertEquals(-1,tryIt(arc,LENGTH+1,ball));
        int work=reads.get();
        for(int t=LENGTH+2;t<REST;t++) assertEquals(-1,tryIt(arc,t,ball));
        assertEquals(work,reads.get(),"cooldown does no scans");
        assertEquals(0,tryIt(arc,REST,ball));
    }

    @Test void onlyPackedShallowFishAheadAndAboveTheAdultQualify() {
        for(var bad:new Ball[]{null,ball(0,17,6.99),ball(0,17,11.01),ball(3.1,17,8),ball(0,17,-9),
                ball(0,14,8),ball(0,19,8),new Ball(81,ball.centre(),2,Double.NaN,50,1),
                new Ball(81,ball.centre(),2,ball.surface(),19,1),
                new Ball(81,ball.centre(),2,ball.surface(),50,.74)}) {
            assertEquals(-1,tryIt(new WhaleBubbleCurtain(),0,bad));
        }
        assertEquals(0,reads.get());
        assertEquals(0,tryIt(new WhaleBubbleCurtain(),0,ball(0,17,7)));
        assertEquals(0,tryIt(new WhaleBubbleCurtain(),0,ball(0,17,11)));
    }

    @Test void risingBreathingDivingOrDueForAirCancelsWithoutAReplay() {
        for(var phase:BlowGoal.Breath.values()) {
            var arc=new WhaleBubbleCurtain();
            assertEquals(0,tryIt(arc,100,ball));
            int before=reads.get();
            assertEquals(-1,arc.step(ocean,101,Vec3.ZERO,forward,ball,phase,phase==DOWN));
            assertEquals(-1,tryIt(arc,102,ball));
            assertEquals(before,reads.get());
        }
    }

    @Test void aMovingWhaleDoesNotDragTheReleaseAwayFromAnObstruction() {
        var arc=new WhaleBubbleCurtain();
        assertEquals(0,tryIt(arc,0,ball));
        blocked=new BlockPos(0,12,3);
        assertEquals(-1,arc.step(ocean,4,forward.scale(.6),forward,ball,DOWN,false));
    }

    @Test void iceObstructionChangedQuarryAndUnloadedChunksCancel() {
        for(int k=0;k<5;k++) {
            var arc=new WhaleBubbleCurtain();
            assertEquals(0,tryIt(arc,0,ball));
            int before=reads.get();
            var next=ball;
            switch(k) {
                case 0->loaded=false;
                case 1->blocked=new BlockPos(0,21,3);
                case 2->blocked=new BlockPos(-3,10,3);
                case 3->next=new Ball(82,ball.centre(),2,ball.surface(),32,1);
                case 4->next=null;
            }
            assertEquals(-1,tryIt(arc,k==0?1:4,next));
            if(!loaded||k>=3) assertEquals(before,reads.get());
            loaded=true;
            blocked=null;
            assertEquals(-1,tryIt(arc,5,ball));
        }
    }
}
