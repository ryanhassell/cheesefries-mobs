package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.BirdRoutine;

import static org.junit.jupiter.api.Assertions.*;

class RobinShakePoseTests {
    private final RobinModel model=new RobinModel(RobinModel.createBodyLayer().bakeRoot());

    /** Wing span, wing clearance, feet and crown, in model pixels from the perch. */
    private float[] measure(RobinRenderState s) {
        model.setupAnim(s);
        float[] a={100,-100,100,100,100,0};
        model.root().visit(new PoseStack(),(pose,path,index,cube)->{
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f()).mul(16);
                float y=(24-p.y)*s.ageScale;
                if(path.contains("/wing_")) {
                    a[0]=Math.min(a[0],p.x*s.ageScale);
                    a[1]=Math.max(a[1],p.x*s.ageScale);
                    a[2]=Math.min(a[2],y);
                } else if(path.contains("/foot_right"))a[3]=Math.min(a[3],y);
                else if(path.contains("/foot_left"))a[4]=Math.min(a[4],y);
                else if(path.endsWith("/head"))a[5]=Math.max(a[5],y);
            }
        });
        return a;
    }

    @Test void adultShakesWithBothFeetOnThePerchAndClearsTheGround() {
        var bird=new RobinRenderState();
        bird.ageScale=1;
        var shoulder=model.root().getChild("body").getChild("wing_right");
        for(int actor=0;actor<4;actor++) {
            bird.individual=actor*.29F;
            float turn=0,back=0,min=100,max=0;
            for(int i=0;i<=BirdRoutine.Act.SHAKE.base*4;i++) {
                bird.shakeTicks=i*.25F;
                bird.ageInTicks=bird.shakeTicks+actor*47;
                var a=measure(bird);
                float span=a[1]-a[0],angle=shoulder.zRot;
                min=Math.min(min,span);
                max=Math.max(max,span);
                assertTrue(a[2]>.05F,"wing hits perch at "+bird.shakeTicks+" height "+a[2]);
                if(bird.shakeTicks>=5&&bird.shakeTicks<=BirdRoutine.Act.SHAKE.base-8) {
                    assertEquals(0,a[3],.001F);
                    assertEquals(0,a[4],.001F);
                } else {
                    // Idle sway returns as the bird relaxes. Never add to its existing toe travel.
                    bird.shakeTicks=-1;
                    var idle=measure(bird);
                    float drift=Math.max(Math.abs(idle[3]),Math.abs(idle[4]));
                    assertTrue(Math.max(Math.abs(a[3]),Math.abs(a[4]))<=drift+.002F);
                }
                assertTrue(a[5]>6&&a[5]<12);
                turn=Math.max(turn,angle);
                back=Math.min(back,angle);
                if(i==0||i==BirdRoutine.Act.SHAKE.base*4)assertEquals(0,angle,.0001);
            }
            assertTrue(turn>.2F&&back<-.2F);
            assertTrue(max-min>3,"wing spreads");
        }
    }

    @Test void staleShakeCannotChangeChicksOrBusyAdults() {
        for(int mode=0;mode<12;mode++) {
            var bird=new RobinRenderState();
            bird.ageScale=1;
            switch(mode) {
                case 0->{bird.isBaby=true;bird.chick=1;bird.ageScale=.5F;}
                case 1->{bird.isBaby=true;bird.chick=1;bird.beg=1;bird.ageScale=.5F;}
                case 2->bird.carrying=true;
                case 3->bird.crouch=.7F;
                case 4->bird.sing=1;
                case 5->bird.peck=.4F;
                case 6->bird.fly=.2F;
                case 7->bird.launch=.25F;
                case 8->bird.berryTicks=9;
                case 9->bird.pulling=.2F;
                case 10->bird.walkAnimationSpeed=.23F;
                case 11->bird.preen=.4F;
            }
            for(int i=0;i<BirdRoutine.Act.SHAKE.base;i++) {
                bird.ageInTicks=50+i;
                bird.shakeTicks=-1;
                var rest=measure(bird);
                bird.shakeTicks=i;
                assertArrayEquals(rest,measure(bird));
                if(mode<2)assertTrue(rest[5]>3&&rest[5]<7,"half-sized chick");
            }
        }
    }
}
