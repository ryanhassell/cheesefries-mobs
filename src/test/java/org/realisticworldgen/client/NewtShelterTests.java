package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Newt;

import static org.junit.jupiter.api.Assertions.*;

class NewtShelterTests {
    @Test void aShelteringEftCurlsItsTailAndKeepsItsFeetOnTheFloor() {
        var root=NewtModel.createBodyLayer().bakeRoot();
        var model=new NewtModel(root);
        var tail=root.getChild("body").getChild("tail_1");
        var s=new NewtRenderState();
        s.eft=true;
        var v=new Vector3f();
        for(int n=0;n<120;n++)for(int step=1;step<=10;step++) {
            s.ageInTicks=n;
            s.individual=n%2==0?.25F:.75F;
            s.tuck=step*.1F;
            model.setupAnim(s);
            float[] bottom={0,0};
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                for(var face:cube.polygons)for(var point:face.vertices()) {
                    pose.pose().transformPosition(point.worldX(),point.worldY(),point.worldZ(),v);
                    int part=path.startsWith("/body/leg")?0:1;
                    bottom[part]=Math.max(bottom[part],v.y*16);
                }
            });
            assertEquals(24,bottom[0],.02);
            assertTrue(bottom[1]<=24.02);
            if(step==10) {
                assertEquals(n%2==0?.72F:-.72F,tail.yRot,.001);
                assertTrue(Math.abs(tail.getChild("tail_2").yRot)>1);
            }
        }
    }

    @Test void oldShelterDataCannotOverrideActivity() {
        var root=NewtModel.createBodyLayer().bakeRoot();
        var model=new NewtModel(root);
        var s=new NewtRenderState();
        var body=root.getChild("body");
        for(int mode=0;mode<4;mode++) {
            NewtRenderer.fill(s,.57F,mode==0?.18F:0,0,mode==1?.25F:0,.05F,mode!=2,.75F);
            assertEquals(0,s.tuck);
            if(mode==3)s.biteTicks=Newt.SNAP_TICK;
            model.setupAnim(s);
            float tail=body.getChild("tail_1").yRot,head=body.getChild("head").xRot;
            s.tuck=1;
            model.setupAnim(s);
            assertEquals(tail,body.getChild("tail_1").yRot);
            assertEquals(head,body.getChild("head").xRot);
        }
    }
}
