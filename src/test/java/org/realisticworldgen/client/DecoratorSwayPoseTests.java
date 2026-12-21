package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.DecoratorCrab;
import static org.junit.jupiter.api.Assertions.*;

class DecoratorSwayPoseTests {
    private final DecoratorCrabRenderer.Model m=new DecoratorCrabRenderer.Model(DecoratorCrabRenderer.Model.layer().bakeRoot());
    private final DecoratorCrabRenderer.State s=new DecoratorCrabRenderer.State();
    private float[] pose(float lean) {
        s.lean=lean;
        m.setupAnim(s);
        return new float[]{m.shell.x,m.shell.y,m.shell.zRot,m.upper_r.zRot,m.mid_l.zRot,m.rear_r.zRot,
                m.face.zRot,m.claw_r.zRot,m.claw_l.zRot,m.pincer_r.xRot};
    }

    @Test void grassAndKelpHaveDifferentCadences() {
        assertEquals(0,DecoratorCrab.lean(DecoratorCrab.BARE,9,0));
        assertEquals(1,DecoratorCrab.lean(DecoratorCrab.KELP,9,0),.001);
        assertEquals(0,DecoratorCrab.lean(DecoratorCrab.GRASS,9,0),.001);
        assertEquals(-1,DecoratorCrab.lean(DecoratorCrab.GRASS,13.5F,0),.001);
        for(int t=1;t<36;t++) {
            float initial=DecoratorCrab.lean(DecoratorCrab.GRASS,t,0);
            for(int r=1;r<=5;r++)assertEquals(initial*(1-r/5F),DecoratorCrab.lean(DecoratorCrab.GRASS,t+r,r),.001);
        }
    }

    @Test void neverOverridesSnippingTuckingOrWalking() {
        assertArrayEquals(pose(0),pose(1));
        s.cover=DecoratorCrab.GRASS;
        for(int i=1;i<=148;i++) {
            s.step=i*.5F;
            assertArrayEquals(pose(0),pose(1));
        }
        s.step=0;
        s.walkAnimationSpeed=.75F;
        assertArrayEquals(pose(0),pose(1),0);
    }

    private Vector3f point(float x,float y,float z,ModelPart... chain) {
        var ps=new PoseStack();
        for(var part:chain)part.translateAndRotate(ps);
        return ps.last().pose().transformPosition(x/16,y/16,z/16,new Vector3f()).mul(16);
    }

    private Vector3f[] tips() {
        return new Vector3f[]{point(0,5.5F,0,m.shell,m.upper_r,m.toe_r),point(0,5.5F,0,m.shell,m.upper_l,m.toe_l),
                point(0,5.5F,0,m.shell,m.mid_r,m.foot_r),point(0,5.5F,0,m.shell,m.mid_l,m.foot_l),
                point(0,5.5F,0,m.shell,m.back_r,m.rear_r),point(0,5.5F,0,m.shell,m.back_l,m.rear_l)};
    }

    @Test void checkTheSixFeetAndTheWornSprig() {
        s.cover=DecoratorCrab.KELP;
        pose(0);
        var rest=tips();
        float x=point(-.24F,-3.264F,1.184F,m.shell).x;
        for(int i=-10;i<=10;i++) {
            pose(i/10F);
            var moved=tips();
            for(int j=0;j<6;j++) {
                assertEquals(rest[j].y,moved[j].y,.14,"vertical drift "+j);
                assertTrue(rest[j].distance(moved[j])<.45,()->"foot travel at "+m.shell.zRot);
            }
            if(Math.abs(i)==10)assertTrue(Math.abs(point(-.24F,-3.264F,1.184F,m.shell).x-x)>.9);
        }
    }

    @Test void sweepClearsTheBedAndTheSides() {
        for(int plant:new int[]{DecoratorCrab.GRASS,DecoratorCrab.KELP})for(int i=0;i<=72;i++) {
            s.cover=plant;
            s.ageInTicks=i*.5F;
            pose(DecoratorCrab.lean(plant,s.ageInTicks,0));
            float[] bottom={0};
            m.shell.visit(new PoseStack(),(matrix,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    assertTrue(.45*Math.hypot(p.x,p.z)<.32,path);
                    bottom[0]=Math.max(bottom[0],p.y*16);
                }
            });
            assertEquals(24,bottom[0],.01);
        }
    }
}
