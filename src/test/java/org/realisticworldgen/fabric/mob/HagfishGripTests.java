package org.realisticworldgen.fabric.mob;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HagfishGripTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    private final Map<BlockPos,Block> edits=new HashMap<>();
    private int reads;
    private boolean east=true;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->east||((BlockPos)args[0]).getX()<16;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertTrue(east||p.getX()<16,"read unloaded neighbor");
                    reads++;
                    yield edits.getOrDefault(p,p.getY()<22?Blocks.MUD:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private static AABB body(Vec3 pos) {
        return new AABB(pos,pos.add(0,.2,0)).inflate(.15,0,.15);
    }

    @Test void approachFromTheSpreadThenHoldOneFullBiteAsFoodDrifts() {
        for(int i=0;i<16;i++) {
            float yaw=i*22.5F;
            var food=new Vec3(8.5,22,8.5);
            var at=food.add(Vec3.directionFromRotation(0,yaw).scale(3)).add(0,.5,0);
            int held=0;
            for(int n=0;n<110&&held<GatherGoal.BITE;n++) {
                reads=0;
                var grip=HagfishGrip.step(sea,body(at),yaw,food);
                assertNotNull(grip);
                assertTrue(reads<=8);
                assertTrue(grip.motion().length()<=.075001);
                assertTrue(Math.abs(Mth.wrapDegrees(grip.yaw()-yaw))<=30.01);
                yaw=grip.yaw();
                if(grip.touching()) {
                    var lip=at.add(Vec3.directionFromRotation(0,yaw).scale(.25));
                    assertTrue(lip.distanceTo(food)<=.12501);
                    held++;
                } else assertEquals(0,held);
                // Two movement ticks per goal update, with .9 water drag between them.
                at=at.add(grip.motion().scale(1.9));
                food=food.add(.002,.003,0);
            }
            assertEquals(GatherGoal.BITE,held);
        }
    }

    @Test void stationOrSameBlockAloneCannotCountAsContact() {
        var at=new Vec3(5.16,22,4.5);
        assertFalse(HagfishGrip.step(sea,body(at),-90,at.add(3,0,0)).touching());
        assertFalse(HagfishGrip.step(sea,body(at),-90,at.add(.7,0,0)).touching());
        assertFalse(HagfishGrip.step(sea,body(at),90,at.add(.25,0,0)).touching());
        assertFalse(HagfishGrip.step(sea,body(at),-90,at.add(.25,.3,0)).touching());
        assertTrue(HagfishGrip.step(sea,body(at),-90,at.add(.25,0,0)).touching());
        assertNull(HagfishGrip.step(sea,body(at),-90,at.add(7,0,0)));
    }

    @Test void aFloatingDropDoesNotPullTheFishOutOfTheTopWaterCell() {
        edits.put(new BlockPos(5,23,4),Blocks.AIR);
        var food=new Vec3(5.55,22.88,4.5);
        var at=new Vec3(5.3,22.4,4.5);
        for(int n=0;n<80;n++) {
            var grip=HagfishGrip.step(sea,body(at),-90,food);
            assertNotNull(grip,"surface step "+n);
            if(n>=10)assertTrue(grip.touching());
            at=at.add(grip.motion().scale(1.9)).add(0,-.005,0);
            assertTrue(at.y+.2<23);
        }
    }

    @Test void blockedOrUnloadedLipAndSecondStepAreRefused() {
        var at=new Vec3(15.8,22,4.5);
        for(var block:new Block[]{Blocks.AIR,Blocks.STONE,Blocks.MUD,Blocks.LAVA}) {
            edits.put(new BlockPos(16,22,4),block);
            assertNull(HagfishGrip.step(sea,body(at),-90,at.add(.25,0,0)));
            assertNull(HagfishGrip.step(sea,body(at),-90,at.add(2,0,0)));
        }
        edits.clear();
        assertNotNull(HagfishGrip.step(sea,body(at),-90,at.add(2,0,0)));
        east=false;
        assertNull(HagfishGrip.step(sea,body(at),-90,at.add(.25,0,0)));
        assertNull(HagfishGrip.step(sea,body(at),-90,at.add(2,0,0)));
        assertNull(HagfishGrip.step(sea,body(at).inflate(.2),-90,at));
    }
}
