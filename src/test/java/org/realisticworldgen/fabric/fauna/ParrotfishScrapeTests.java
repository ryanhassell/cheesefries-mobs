package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParrotfishScrapeTests {
    @BeforeAll static void init() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void twoForwardPassesStayOnTheReefAndReturnToTheSameCell() {
        assertEquals(30,Parrotfish.GRAZE);
        assertEquals(12000,Parrotfish.SAND_INTERVAL);
        for(int i=0;i<16;i++)for(double h:new double[]{0,.13,.34,.51}) {
            float yaw=i*22.5F;
            var facing=PelagicFish.forward(yaw);
            var at=new Vec3(15.5,h,15.5);
            var anchor=new Vec3(15.5,.13,15.5);
            int strokes=0;
            for(int age=1;age<=Parrotfish.GRAZE;age++) {
                var step=ParrotfishScrape.stroke(anchor.subtract(at),yaw,age);
                assertTrue(step.length()<.075);
                at=at.add(step);
                assertTrue(at.x-.405>15&&at.x+.405<16&&at.z-.405>15&&at.z+.405<16);
                assertTrue(at.y>0);
                if(age>=8)assertTrue(at.y+.51<8D/9);
                if(age==11||age==21||age==30)assertEquals(0,at.subtract(anchor).horizontalDistance(),1e-6);
                if(age==15||age==25) {
                    assertEquals(.075,at.subtract(anchor).dot(facing),1e-5);
                    assertEquals(.19,at.y,1e-6);
                    strokes++;
                }
            }
            assertEquals(2,strokes);
        }
    }

    @Test void settleFromTheEdgeBeforeWorkingTheBeak() {
        var delta=new Vec3(.35,.13,0);
        for(int i=1;i<=8;i++) {
            var step=ParrotfishScrape.stroke(delta,90,i);
            assertEquals(0,ParrotfishScrape.press(i));
            assertFalse(ParrotfishShelter.shoved(step));
            delta=delta.subtract(step);
        }
        assertEquals(0,delta.horizontalDistance(),1e-6);
        assertEquals(-.092,delta.y,1e-6);
        for(int i:new int[]{ParrotfishShelter.UP,ParrotfishShelter.DOWN,ParrotfishShelter.REST,0,28,29,30})
            assertEquals(0,ParrotfishScrape.press(i));
    }
}
