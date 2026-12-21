package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.GorillaShoot;

import static org.junit.jupiter.api.Assertions.*;

class GorillaShootPoseTests {
    private static Vector3f point(float x,float y,float z,ModelPart... chain) {
        var stack=new PoseStack();
        for(var part:chain)part.translateAndRotate(stack);
        return stack.last().pose().transformPosition(new Vector3f(x,y,z).div(16)).mul(16);
    }

    @Test void handFindsShootThenMouthWithThreeSupportsAndNoBuriedKnuckles() {
        var root=GorillaRenderer.Model.layer().bakeRoot();
        var m=new GorillaRenderer.Model(root,false);
        var s=new GorillaRenderer.State();
        var stack=new PoseStack();
        Vector3f last=null;
        for(int i=0;i<=200;i++) {
            float t=i*.25F;
            s.ageInTicks=71+t;
            s.reach=GorillaShoot.reach(t);
            s.cup=GorillaShoot.cup(t);
            m.setupAnim(s);
            float[] supports={0,0,0};
            root.visit(stack,(pose,path,index,cube)->{
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                    assertTrue(p.y<=24.002F,path);
                    if(path.endsWith("/hand_l"))supports[0]=Math.max(supports[0],p.y);
                    if(path.endsWith("/leg_r"))supports[1]=Math.max(supports[1],p.y);
                    if(path.endsWith("/leg_l"))supports[2]=Math.max(supports[2],p.y);
                }
            });
            for(float sole:supports)assertEquals(24,sole,.002);
            var finger=point(0,6.8F,-1,m.body,m.chest,m.limbs[0],m.hands[0]);
            if(last!=null)assertTrue(last.distance(finger)<.6F);
            last=finger;
            if(t==13) {
                assertEquals(5.56,finger.x,.02);
                assertEquals(17.59,finger.y,.02);
                assertEquals(-14.82,finger.z,.02);
            }
            if(t>=25&&t<=36) {
                var inside=point(-2.18F,6.8F,-1,m.body,m.chest,m.limbs[0],m.hands[0]);
                var cheek=point(3.5F,2.2F,-6.8F,m.body,m.chest,m.head);
                assertTrue(inside.x>3.5F&&inside.distance(cheek)<1.6F,"hand "+inside+" cheek "+cheek);
            }
        }
    }

    @Test void aBluffOrRiderSuppressesResidualReach() {
        var s=new GorillaRenderer.State();
        for(boolean young:new boolean[]{false,true}) {
            var m=new GorillaRenderer.Model((young?GorillaRenderer.Model.infant():GorillaRenderer.Model.layer()).bakeRoot(),young);
            s.isBaby=s.riding=young;
            s.rise=young?0:1;
            s.reach=s.cup=0;
            m.setupAnim(s);
            float pitch=m.limbs[0].xRot,roll=m.limbs[0].zRot;
            s.reach=.8F;s.cup=.2F;
            m.setupAnim(s);
            assertEquals(pitch,m.limbs[0].xRot,.0001F);
            assertEquals(roll,m.limbs[0].zRot,.0001F);
        }
    }
}
