package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.BaitBallGoal;

import static org.junit.jupiter.api.Assertions.*;

class OrcaLessonTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 eye=new Vec3(14.5,20.5,9.5),ball=eye.add(0,1,6);
    private final Vec3 left=ball.add(4,0,0);
    private BlockPos wall;
    private Block block;
    private int missing=-1,reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    reads++;
                    yield (p.equals(wall)?block:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private float aim(Vec3 adult) {return OrcaLesson.phase(sea,eye,0,adult,ball,1.5);}

    @Test void knownMotherMustBePassingAtThisSameBall() {
        var cow=new UUID(1,2);
        for(var work:Orca.Work.values())
            assertEquals(work==Orca.Work.PASS,OrcaLesson.paired(cow,cow,true,true,work));
        assertFalse(OrcaLesson.paired(null,cow,true,true,Orca.Work.PASS));
        assertFalse(OrcaLesson.paired(cow,new UUID(1,3),true,true,Orca.Work.PASS));
        assertFalse(OrcaLesson.paired(cow,cow,false,true,Orca.Work.PASS));
        assertFalse(OrcaLesson.paired(cow,cow,true,false,Orca.Work.PASS));
    }

    @Test void movingPassCrossesTheCalfsViewThenReturnsToNeutral() {
        float value=0;
        for(int t=0;t<BaitBallGoal.PASS;t++) {
            float phase=aim(ball.add(4-.16*t,0,0));
            byte hundredths=(byte)Math.round(phase*100);
            float next=OrcaLesson.ease(value,Orca.Work.BALL,hundredths/100F,true);
            assertTrue(Math.abs(next-value)<=.1601);
            value=next;
            if(t==7)assertTrue(value>.7);
            if(t==25)assertEquals(0,value,.001);
            if(t==47)assertTrue(value<-.8);
        }
        for(int i=0;i<7;i++)value=OrcaLesson.ease(value,Orca.Work.BALL,0,true);
        assertEquals(0,value);
        assertEquals(aim(left),OrcaLesson.phase(sea,eye,90,eye.add(-6,1,4),eye.add(-6,1,0),1.5),.001);
    }

    @Test void outsideTheRingTooCloseOrBehindNeedsNoReads() {
        assertEquals(0,aim(eye.add(1,0,2)));
        assertEquals(0,aim(left.add(0,6,0)));
        assertEquals(0,aim(ball.add(7,0,0)));
        assertEquals(0,OrcaLesson.phase(sea,eye,180,left,ball,1.5));
        assertEquals(0,OrcaLesson.phase(sea,ball,0,left,ball,1.5));
        assertEquals(0,OrcaLesson.phase(sea,eye.add(0,0,-6),0,left,ball,1.5));
        assertEquals(0,reads);
    }

    @Test void interveningWallDryCellAndMissingChunkInterruptTheSightLine() {
        assertTrue(aim(left)>0);
        wall=BlockPos.containing(eye.lerp(left,.55));
        for(var obstacle:new Block[]{Blocks.STONE,Blocks.AIR,Blocks.ICE,Blocks.OAK_SLAB}) {
            block=obstacle;
            assertEquals(0,aim(left));
        }
        block=Blocks.SEAGRASS;
        assertTrue(aim(left)>0);
        missing=1;
        assertEquals(0,aim(left));
        missing=0;
        reads=0;
        assertEquals(0,aim(left));
        assertEquals(0,reads);
    }

    @Test void noOtherWorkPhaseCanRestartAReleasedLook() {
        for(var work:Orca.Work.values()) {
            assertEquals(0,OrcaLesson.ease(0,work,.45F,false));
            if(work==Orca.Work.BALL)continue;
            float look=1;
            for(int i=0;i<7;i++)look=OrcaLesson.ease(look,work,.45F,true);
            assertEquals(0,look);
        }
    }
}
