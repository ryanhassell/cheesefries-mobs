package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HerringBankTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void actualSwimmerKickBanksOutOfTheLaneForBothIndividualPhases() {
        var sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                    case "hasChunksAt"->true;
                    case "getBlockState"->Blocks.WATER.defaultBlockState();
                    default->throw new AssertionError(method);
                });
        var eye=new Vec3(8,42,8);
        for(int i=0;i<16;i++) for(int side:new int[]{1,-1}) for(float fish:new float[]{.1F,.9F}) {
            var front=Vec3.directionFromRotation(0,i*22.5F);
            var right=new Vec3(-front.z,0,front.x);
            var pos=eye.add(front.scale(3)).add(right.scale(side*.8));
            var box=new AABB(pos,pos).inflate(Herring.WIDTH/2,Herring.HEIGHT/2,Herring.WIDTH/2);
            var kick=Herring.split(sea,box,eye,front.scale(.12),Vec3.ZERO,fish);
            assertNotNull(kick);
            float start=PelagicFish.bearing(front);
            float delta=Mth.wrapDegrees(PelagicFish.bearing(kick)-start);
            var bank=new HerringBank();
            bank.tick(start,true);
            for(int tick=1;tick<=3;tick++) {
                bank.tick(start+delta*tick/3,true);
                assertTrue(bank.at(1)*side>0);
                assertEquals(1,bank.strength());
            }
            assertEquals(side,bank.at(1),1e-5);
        }
    }

    @Test void seamNoiseCannotTriggerAndAOneTickKickPersistsThenSettles() {
        var bank=new HerringBank();
        for(float heading:new float[]{179,-179,178,172}) {
            bank.tick(heading,true);
            assertEquals(0,bank.strength());
        }
        bank.tick(179,true);
        assertEquals(1,bank.strength());
        bank.tick(-179,true);
        assertTrue(bank.at(1)>.5F);
        bank.tick(179,true);
        assertTrue(bank.at(1)>.5F);
        for(int i=0;i<14;i++) bank.tick(179,true);
        assertEquals(0,bank.at(1),1e-6);
        bank.tick(169,true);
        assertTrue(bank.at(1)<0);
    }

    @Test void suddenReversalPassesThroughLevelAndDoesNotForgetTheNewSide() {
        var bank=new HerringBank();
        for(int yaw=0;yaw<=30;yaw+=10) bank.tick(yaw,true);
        assertEquals(1,bank.at(1));
        float last=bank.at(1);
        for(int i=0;i<5;i++) {
            bank.tick(-30,true);
            assertEquals(last,bank.at(0),1e-6);
            float next=bank.at(1);
            assertTrue(Math.abs(next-last)<=.40001F);
            if(i==2) assertEquals(0,bank.at(.5F),1e-6);
            last=next;
        }
        assertTrue(last<-.5F);
    }

    @Test void interruptedSwimmingClearsBothFramesAndReentryNeedsANewTurn() {
        var bank=new HerringBank();
        for(boolean invalid:new boolean[]{false,true}) {
            bank.tick(25,true);
            bank.tick(60,true);
            assertTrue(bank.at(1)>0);
            bank.tick(invalid?Float.NaN:65,invalid);
            assertEquals(0,bank.at(0));
            assertEquals(0,bank.at(1));
            assertEquals(0,bank.strength());
            bank.tick(-140,true);
            assertEquals(0,bank.at(1));
        }
    }
}
