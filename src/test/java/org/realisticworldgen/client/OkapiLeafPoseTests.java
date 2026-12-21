package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OkapiLeafPoseTests {
    private static Vector3f point(float z,ModelPart... chain) {
        var stack=new PoseStack();
        for(var part:chain)part.translateAndRotate(stack);
        return stack.last().pose().transformPosition(new Vector3f(0,0,z/16)).mul(16);
    }

    @Test void onlyTheTipReachesTheLeafInOneContinuousPluck() {
        var m=new OkapiRenderer.Model(OkapiRenderer.Model.layer().bakeRoot());
        var s=new OkapiRenderer.State();
        s.grounded=true;
        s.yRot=23;
        int touches=0;
        boolean touching=false;
        Vector3f last=null;
        for(int i=0;i<=256;i++) {
            float t=i*.25F;
            s.ageInTicks=t+87;
            s.strip=t;
            s.reach=Math.clamp(Math.min(t,63-t)*.057F,0F,1F);
            m.setupAnim(s);
            float[] heights={-100,-100,-100};
            m.body.visit(new PoseStack(),(pose,path,index,cube)->{
                int group=path.endsWith("/curl")?2:path.endsWith("/tongue")?1:0;
                for(var side:cube.polygons)for(var v:side.vertices()) {
                    var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                    heights[group]=Math.max(heights[group],24-p.y);
                    assertTrue(p.y<=24.002F,path);
                }
            });
            if(!m.tongue.visible) {
                assertTrue(t<=18||t>=40);
                continue;
            }
            assertTrue(heights[0]<32,"head clearance at "+t);
            assertTrue(heights[1]<32);
            assertTrue(heights[2]<32.4F);
            if(heights[2]>=32&&!touching)touches++;
            touching=heights[2]>=32;
            var tip=point(-3.465F,m.body,m.neck,m.head,m.muzzle,m.tongue,m.curl);
            if(last!=null)assertTrue(last.distance(tip)<.65F,"step at "+t);
            last=tip;
            if(t==29) {
                assertEquals(0,tip.x,.01);
                assertEquals(23.45,-tip.z,.1);
                assertEquals(32,24-tip.y,.25);
                assertTrue(touching);
            }
        }
        assertEquals(1,touches);
    }

    @Test void scentFreezeAndInterruptedFramesHideBothSections() {
        var m=new OkapiRenderer.Model(OkapiRenderer.Model.layer().bakeRoot());
        var s=new OkapiRenderer.State();
        s.reach=1;
        s.strip=29;
        m.setupAnim(s);
        assertTrue(m.tongue.visible);
        s.strip=-1;
        m.setupAnim(s);
        assertFalse(m.tongue.visible);
        s.strip=29;
        s.still=1;
        m.setupAnim(s);
        assertFalse(m.tongue.visible);
    }
}
