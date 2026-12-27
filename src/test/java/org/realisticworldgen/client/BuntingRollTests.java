package org.realisticworldgen.client;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.BirdFlock.Mode;
import org.realisticworldgen.fabric.fauna.BuntingFlock;
import org.realisticworldgen.fabric.fauna.BuntingPlan;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.FlockDraw.*;

class BuntingRollTests {
    private static final BuntingFlock.Roll START=new BuntingFlock.Roll(137,new Vec3(15000000.25,71,-40000.5));

    private static void frame(FlockRenderState s,float age,double dx,double dz) {
        s.ageInTicks=START.tick()+age;
        s.x=START.from().x+dx;
        s.z=START.from().z+dz;
        BuntingFlockModel.roll(s,START);
    }

    @Test void motionAndANewRollAreBothRequired() {
        var s=new FlockRenderState();
        frame(s,9,.4,0);
        assertEquals(9,s.rollAge);
        BuntingFlockModel.roll(s,null);
        assertEquals(0,s.rollAge);
        for(var mode:Mode.values()) {
            s.mode=mode;
            frame(s,9,.4,0);
            assertEquals(mode==Mode.FEED?9:0,s.rollAge);
        }
        s.mode=Mode.FEED;
        frame(s,9,0,0);
        assertEquals(0,s.rollAge);
        frame(s,2,3,0);
        assertEquals(0,s.rollAge);
        frame(s,32,2,0);
        assertEquals(0,s.rollAge);
    }

    @Test void theRearBoundsForwardWhileTheFrontRemainsOnItsOwnPatch() {
        var s=new FlockRenderState();
        var model=new BuntingFlockModel(BuntingFlockModel.createBodyLayer().bakeRoot());
        s.count=20;
        s.seed=847;
        var start=new float[SIZE];
        var out=new float[SIZE];
        var scratch=new float[SIZE];
        for(int side=3;side<=5;side++)for(int k=0;k<8;k++) {
            double dx=Math.cos(k*Math.PI/4),dz=Math.sin(k*Math.PI/4);
            s.patchSide=side;
            int rear=0,front=0;
            frame(s,8,dx*8*BuntingPlan.ROLL_SPEED,dz*8*BuntingPlan.ROLL_SPEED);
            model.setupAnim(s);
            for(int i=0;i<s.count;i++) {
                place(Mode.FEED,s.seed,i,START.tick(),0,1,0,0,side,s.face,start);
                double before=start[X]*dx+start[Z]*dz;
                frame(s,8,dx*8*BuntingPlan.ROLL_SPEED,dz*8*BuntingPlan.ROLL_SPEED);
                BuntingFlockModel.leapfrog(s,i,out,scratch);
                if(before<0) {
                    rear++;
                    assertTrue(out[Y]>.6&&out[FLY]>.3&&out[FLY]<1);
                    assertTrue(out[X]*dx+out[Z]*dz+s.rollDistance>before);
                } else {
                    front++;
                    assertEquals(0,out[Y]);
                    assertEquals(start[X],out[X]+s.rollX*s.rollDistance,1e-5);
                    assertEquals(start[Z],out[Z]+s.rollZ*s.rollDistance,1e-5);
                }
                var tail=facingInWorld(model.root().getChild("m"+i).yRot,bodyRot(s.bodyRot));
                assertEquals(dx,-tail[0],1e-5);
                assertEquals(dz,-tail[1],1e-5);
                frame(s,15,dx*15*BuntingPlan.ROLL_SPEED,dz*15*BuntingPlan.ROLL_SPEED);
                BuntingFlockModel.leapfrog(s,i,out,scratch);
                if(before<0)assertTrue(out[X]*dx+out[Z]*dz>0,"did not cross to front");
            }
            assertTrue(rear>0&&front>0);
        }
    }
}
