package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OctopusVisitorTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final Vec3 START=new Vec3(15.5,22.02,3.5),DIVER=START.add(-3,0,0);

    @Test void oneVisibleObserverMustStayForSixtyElapsedTicks() {
        var first=new OctopusVisitor();
        var next=new OctopusVisitor();
        for(int t=0;t<=55;t+=5)first.observe(t,DIVER,0,true);
        assertFalse(first.ready(4));
        next.observe(60,DIVER,0,true);
        assertFalse(next.ready(4));
        assertFalse(first.seen(60));
        first.observe(60,DIVER,0,true);
        assertTrue(first.ready(4));
        assertFalse(first.ready(4.01));
        first.observe(65,DIVER,0,false);
        assertFalse(first.quiet());
        first.observe(70,DIVER,0,true);
        assertFalse(first.ready(4));
        first.observe(140,DIVER,0,true);
        assertFalse(first.ready(4));
    }

    @Test void aMovingSecondDiverHasAnIndependentSpeedHistory() {
        var patient=new OctopusVisitor();
        var swimmer=new OctopusVisitor();
        for(int t=0;t<=60;t+=5) {
            patient.observe(t,DIVER,0,true);
            double speed=swimmer.observe(t,DIVER.add(0,0,t*.2),.2,true);
            assertTrue(Octopus.frightens(3,speed,false,false,false));
            assertFalse(swimmer.quiet());
        }
        assertTrue(patient.ready(3));
        patient.observe(65,DIVER.add(.3,0,0),0,true);
        assertFalse(patient.quiet());
    }

    private boolean eastLoaded=true,wall,dry,drop;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "hasChunkAt" -> eastLoaded||((BlockPos)args[0]).getX()<16;
                case "hasChunksAt" -> eastLoaded||((BlockPos)args[1]).getX()<16;
                case "getBlockState" -> {
                    var p=(BlockPos)args[0];
                    boolean east=p.getX()>=16;
                    assertTrue(eastLoaded||!east,"read beyond loaded water");
                    if(p.getY()<22)yield (east&&drop?Blocks.WATER:Blocks.STONE).defaultBlockState();
                    yield (east&&wall?Blocks.STONE:east&&dry?Blocks.AIR:Blocks.WATER).defaultBlockState();
                }
                default -> throw new AssertionError(method);
            });

    private Vec3 step(Vec3 feet,int age) {
        var box=new AABB(feet.x-.4,feet.y,feet.z-.4,feet.x+.4,feet.y+.5,feet.z+.4);
        return OctopusVisitor.retreat(sea,feet,box,DIVER,age);
    }

    @Test void theArmExtendsBeforeTheBodyBacksAwayOneLength() {
        Vec3 feet=START;
        double last=0;
        for(int t=0;t<=60;t++) {
            Vec3 move=step(feet,t);
            if(t<=30||t==60)assertEquals(Vec3.ZERO,move);
            assertTrue(move.x>=0&&move.x<=.04&&Math.abs(move.x-last)<.006);
            assertEquals(0,move.y);
            assertEquals(0,move.z);
            last=move.x;
            feet=feet.add(move);
        }
        assertEquals(.8,feet.x-START.x,.002);
    }

    @Test void stopsBeforeCollisionDryAirDropOrUnloadedWater() {
        Vec3 edge=START.add(.08,0,0);
        assertEquals(.04,step(edge,45).x,1e-6);
        wall=true;
        assertEquals(Vec3.ZERO,step(edge,45));
        wall=false;dry=true;
        assertEquals(Vec3.ZERO,step(edge,45));
        dry=false;drop=true;
        assertEquals(Vec3.ZERO,step(START.add(.49,0,0),45));
        drop=false;eastLoaded=false;
        assertEquals(Vec3.ZERO,step(edge,45));
    }
}
