package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CrayfishRakeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void exactlyTwoStrokesAndThreeToSixSecondsBetweenStarts() {
        var rake=new CrayfishRake();
        assertFalse(rake.ready(59));
        assertTrue(rake.ready(60));
        for(int jitter:new int[]{0,60}) {
            rake.begin(60,jitter);
            for(int tick=1;tick<=40;tick++) {
                assertTrue(rake.active());
                assertEquals(tick==10?1:tick==30?-1:0,rake.stroke(true));
            }
            assertFalse(rake.active());
            assertEquals(0,rake.stroke(true));
            assertFalse(rake.ready(119+jitter));
            assertTrue(rake.ready(120+jitter));
        }
    }

    @Test void interruptedBeforeEitherPickNeverResumesOrSpamsOnReentry() {
        for(int tick=1;tick<=40;tick++) {
            var rake=new CrayfishRake();
            rake.begin(60,12);
            for(int i=1;i<tick;i++) rake.stroke(true);
            assertEquals(0,rake.stroke(false));
            assertFalse(rake.active());
            for(int i=0;i<40;i++) assertEquals(0,rake.stroke(true));
            assertFalse(rake.ready(131));
            assertTrue(rake.ready(132));
        }
    }

    private int reads;
    private Block floor=Blocks.GRAVEL,wet=Blocks.WATER;
    private final LevelReader river=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]==0;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertEquals(0,p.getX()>>4,"unloaded column");
                    reads++;
                    yield (p.getY()==7?floor:wet).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    // Supply the soft blocks in this fixture without registering the mod's items or planet gravel tag.
    private net.minecraft.world.level.block.state.BlockState sediment(Vec3 p) {
        return CrayfishRake.bed(river,p,s->s.is(Blocks.GRAVEL)||s.is(Blocks.CLAY)||s.is(Blocks.SAND)
                ||s.is(Blocks.DIRT)||s.is(Blocks.MUD));
    }

    @Test void picksStraddleTheBodyAcrossTheFullTurn() {
        var feet=new Vec3(-10,6,15);
        for(int yaw=-180;yaw<=180;yaw+=15) {
            var a=CrayfishRake.contact(feet,yaw,1);
            var b=CrayfishRake.contact(feet,yaw,-1);
            assertEquals(.16,a.distanceTo(b),.0001);
            var forward=Vec3.directionFromRotation(0,yaw);
            assertEquals(.33,a.subtract(feet).dot(forward),.0001);
            assertEquals(.33,b.subtract(feet).dot(forward),.0001);
            assertEquals(6.04,a.y,.0001);
        }
    }

    @Test void oneClawOverChunkEdgeSkipsAllReadsWhileOtherStillWorks() {
        Vec3 feet=new Vec3(15.96,8,3);
        assertNull(sediment(CrayfishRake.contact(feet,0,1)));
        assertEquals(0,reads);
        var bed=sediment(CrayfishRake.contact(feet,0,-1));
        assertTrue(bed.is(Blocks.GRAVEL));
        assertEquals(2,reads);
    }

    @Test void samplesOnlyTheWetBedAtFootHeightIncludingSunkenMud() {
        Vec3 point=new Vec3(.5,8.04,.5);
        for(Block block:new Block[]{Blocks.CLAY,Blocks.SAND,Blocks.GRAVEL,Blocks.DIRT,Blocks.MUD}) {
            floor=block;
            var contact=block==Blocks.MUD?point.add(0,-.125,0):point;
            assertTrue(sediment(contact).is(block));
            assertNull(sediment(contact.add(0,.2,0)));
        }
        floor=Blocks.STONE;
        assertNull(sediment(point));
        floor=Blocks.WATER;
        assertNull(sediment(point));
        floor=Blocks.GRAVEL;
        for(Block block:new Block[]{Blocks.AIR,Blocks.STONE,Blocks.LAVA}) {
            wet=block;
            assertNull(sediment(point));
        }
    }
}
