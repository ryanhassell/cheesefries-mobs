package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.SeaSlug;
import static org.junit.jupiter.api.Assertions.*;

class SeaSlugGrazePoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static float lipGap(ModelPart body) {
        var pose=new PoseStack();
        body.translateAndRotate(pose);
        body.getChild("head").translateAndRotate(pose);
        var lip=pose.last().pose().transformPosition(0,1/16F,-1/16F,new Vector3f());
        return 1.501F-lip.y;
    }

    @Test void twoSeparateRaspsReachTheBedWithoutBuryingTheFace() {
        var root=SeaSlugModel.createBodyLayer().bakeRoot();
        var model=new SeaSlugModel(root);
        var body=root.getChild("body");
        var head=body.getChild("head");
        var s=new SeaSlugRenderState();
        for(int kind=0;kind<SeaSlug.KINDS;kind++) {
            SeaSlugRenderer.fill(s,kind,0,kind*.23F,.3F,0,0);
            int contacts=0;
            boolean touching=false;
            for(float t=4;t<=32;t+=.5F) {
                s.ageInTicks=100+t;
                s.graze=t;
                model.setupAnim(s);
                float gap=lipGap(body);
                if(gap<.004F&&!touching) contacts++;
                touching=gap<.004F;
                if(t==11||t==25) {
                    assertTrue(touching);
                    assertTrue(head.yRot*(t==11?1:-1)>.1F);
                    assertTrue(head.getChild("horn_l").zRot<-.26F);
                }
                if(t==4||t==18||t==32) assertTrue(gap>.018F);
                root.visit(new PoseStack(),(pose,path,index,cube)->{
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        assertTrue(p.y<=1.501F,()->path+" below the bed");
                        assertTrue(Math.hypot(p.x,p.z)<=.25,()->path+" outside the checked footprint");
                    }
                });
            }
            assertEquals(2,contacts);
            assertEquals(kind,s.variant);
        }
    }

    private static float bottom(ModelPart root) {
        float[] low={0};
        root.visit(new PoseStack(),(pose,path,index,cube)->{
            for(var face:cube.polygons) for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                low[0]=Math.max(low[0],p.y);
            }
        });
        return low[0];
    }

    @Test void easingInAndOutDoesNotDigDeeperThanTheNormalCrawl() {
        var root=SeaSlugModel.createBodyLayer().bakeRoot();
        var body=root.getChild("body");
        var model=new SeaSlugModel(root);
        var s=new SeaSlugRenderState();
        for(int i=0;i<16;i++) {
            SeaSlugRenderer.fill(s,i%4,0,i/16F,i/11F,i%2==0?0:.003F,0);
            for(int start:new int[]{0,SeaSlug.GRAZE_TICKS-4}) {
                float last=0;
                for(float t=start;t<=start+4;t+=.25F) {
                    s.ageInTicks=23*i+t;
                    s.graze=0;
                    model.setupAnim(s);
                    float normal=Math.max(1.501F,bottom(root));
                    s.graze=t;
                    model.setupAnim(s);
                    float diff=bottom(root)-normal;
                    assertTrue(diff<.0001F,"deeper by "+diff+" at "+t+" phase "+i);
                    float gap=lipGap(body);
                    if(t>start) assertTrue(Math.abs(gap-last)<.006F);
                    last=gap;
                }
            }
        }
    }

    @Test void withdrawalAndReusedRenderStatesDoNotCarryTheRasp() {
        var root=SeaSlugModel.createBodyLayer().bakeRoot();
        var body=root.getChild("body");
        var head=body.getChild("head");
        var model=new SeaSlugModel(root);
        var s=new SeaSlugRenderState();
        SeaSlugRenderer.fill(s,0,0,.4F,.3F,0,0);
        s.graze=11;
        model.setupAnim(s);
        assertTrue(head.xRot>.2F);
        s.withdraw=1;
        model.setupAnim(s);
        assertTrue(head.xRot<=0);
        assertTrue(head.getChild("horn_l").yScale<.2F);
        assertTrue(body.getChild("gill").yScale<.1F);
        SeaSlugRenderer.fill(s,1,0,.4F,.3F,.003F,0);
        model.setupAnim(s);
        assertEquals(0,s.graze);
        assertEquals(1,s.glide);
        assertEquals(-1,head.y);
        assertEquals(1,head.getChild("horn_l").yScale);
    }
}
