package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TapirRestPoseTests {
    @Test void foldsAndRisesWithFeetDownAndNoseClear() {
        var m=new TapirRenderer.Model(TapirRenderer.Model.layer().bakeRoot());
        var s=new TapirRenderer.State();
        var stack=new PoseStack();
        var point=new Vector3f();
        s.grounded=true;
        for(int i=0;i<=240;i++) {
            s.ageInTicks=i;
            s.rest=Math.min(1,Math.min(i,240-i)/40F);
            s.xRot=i%2==0?24:-24;
            s.yRot=i%2==0?-38:38;
            m.setupAnim(s);
            float[] gap={2,2,2,2,2,2};
            float[] ends={-2,2};
            m.root().visit(stack,(pose,path,index,cube)->{
                int part=switch(path) {
                    case "/body/near" -> 0;
                    case "/body/far" -> 1;
                    case "/body/haunch" -> 2;
                    case "/body/hind" -> 3;
                    case "/body/neck/head/bridge/lip" -> 4;
                    default -> 5;
                };
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    gap[part]=Math.min(gap[part],1.5F-point.y);
                    if(part<2)ends[0]=Math.max(ends[0],point.z);
                    if(part==2||part==3)ends[1]=Math.min(ends[1],point.z);
                }
            });
            for(int j=0;j<4;j++)assertEquals(0,gap[j],.0002,"foot "+j+" at "+i);
            assertTrue(ends[0]<ends[1],"folded legs intersect at "+i);
            assertTrue(gap[4]>.012F&&gap[5]>.005F,"nose or belly at "+i);
            if(s.rest==1) {
                assertTrue(m.body.y>18&&gap[5]<.04F);
                assertTrue(m.near.xRot>1.2F&&m.hind.xRot< -1.2F);
            }
            if(s.rest==0)assertEquals(13.6F,m.body.y,.002);
        }
    }

    @Test void staleRestWeightCannotOverrideOtherPosesOrLeakToNextAnimal() {
        var model=new TapirRenderer.Model(TapirRenderer.Model.layer().bakeRoot());
        for(int i=0;i<6;i++) {
            var s=new TapirRenderer.State();
            s.grounded=true;
            s.rest=1;
            model.setupAnim(s);
            switch(i) {
                case 0 -> s.walkAnimationSpeed=.6F;
                case 1 -> s.grounded=false;
                case 2 -> s.wet=.2F;
                case 3 -> s.ford=.3F;
                case 4 -> s.browse=.4F;
                case 5 -> s.rest=0;
            }
            model.setupAnim(s);
            var normal=new TapirRenderer.Model(TapirRenderer.Model.layer().bakeRoot());
            s.rest=0;
            normal.setupAnim(s);
            assertEquals(normal.near.yScale,model.near.yScale);
            assertEquals(normal.near.xRot,model.near.xRot);
            assertEquals(normal.hind.z,model.hind.z);
            assertEquals(normal.neck.xRot,model.neck.xRot);
            assertEquals(normal.body.y,model.body.y);
        }
    }
}
