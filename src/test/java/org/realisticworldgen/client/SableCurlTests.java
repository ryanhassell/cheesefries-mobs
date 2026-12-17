package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SableCurlTests {
    @Test void pawsFoldInAndNoseMeetsTheTail() {
        var root=SableModel.createBodyLayer().bakeRoot();
        var rig=new SableModel(root);
        var s=new SableRenderState();
        var body=root.getChild("body");
        for(int tick=0;tick<=120;tick++) {
            s.ageInTicks=tick;
            s.individual=tick*.032F;
            s.curl=Math.min(1,tick/30F);
            rig.setupAnim(s);
            var nose=new Vector3f();
            var tip=new Vector3f();
            float[] bottom={-100};
            root.visit(new PoseStack(),(matrix,path,index,cube)->{
                var pose=matrix.pose();
                if(path.endsWith("/snout"))pose.transformPosition(0,0,-2F/16,nose);
                if(path.endsWith("/tip"))pose.transformPosition(0,0,3F/16,tip);
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    var p=pose.transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    bottom[0]=Math.max(bottom[0],p.y*16-24);
                }
            });
            assertTrue(Math.abs(bottom[0])<.43F,"distance from floor "+bottom[0]+" at "+tick);
            if(s.curl==1) {
                assertTrue(Math.abs(bottom[0])<.1F);
                assertTrue(nose.distance(tip)*16<1.8F);
                for(int i=0;i<4;i++) {
                    var leg=body.getChild("leg"+i);
                    assertTrue(leg.z*leg.xRot<0,"paws point toward belly");
                }
            }
        }
    }
}
