package org.realisticworldgen.client;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class MuskOxDangerPoseTests {
    private static class Rig {
        final net.minecraft.client.model.geom.ModelPart root;
        final MuskOxModel model;
        final MuskOxRenderState state=new MuskOxRenderState();
        Rig(boolean calf) {
            root=(calf?MuskOxModel.createCalfLayer():MuskOxModel.createBodyLayer()).bakeRoot();
            model=new MuskOxModel(root,calf);
            state.isBaby=calf;
        }
        List<Vector3f> corners() {
            model.setupAnim(state);
            var points=new ArrayList<Vector3f>();
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices())
                    points.add(pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f()));
            });
            return points;
        }
        float difference(List<Vector3f> from) {
            var to=corners();
            float max=0;
            for(int i=0;i<to.size();i++)max=Math.max(max,to.get(i).distance(from.get(i)));
            return max;
        }
    }

    @Test void chargeAndSpeedDoNotResetTheStrideAfterLongTravel() {
        for(boolean calf:new boolean[]{false,true}) {
            var r=new Rig(calf);
            var s=r.state;
            s.ageInTicks=80;
            s.walkAnimationPos=calf?600:200;
            s.walkAnimationSpeed=.56999F;
            var slow=r.corners();
            s.walkAnimationSpeed=.57001F;
            assertTrue(r.difference(slow)<.001F);
            s.walkAnimationSpeed=.32F;
            s.charge=.49999F;
            var before=r.corners();
            s.charge=.50001F;
            assertTrue(r.difference(before)<.001F);
        }
    }

    @Test void realReleaseKeepsFirstBoundaryContinuousAndHandsOverToDefense() {
        for(boolean calf:new boolean[]{false,true})for(boolean salt:new boolean[]{false,true}){
            if(calf&&salt)continue;
            var r=new Rig(calf);
            var s=r.state;
            s.ageInTicks=42;
            s.browse=salt?0:1;
            s.lick=salt?1:0;
            var start=r.corners();
            s.releasing=true;
            s.browse*=.99975F;
            s.lick*=.99975F;
            s.ring=.000045F;
            assertTrue(r.difference(start)<.002F);
            s.ring=.18F;
            s.lick=s.browse=0;
            var end=r.corners();
            assertTrue(r.difference(start)>.02F);
            s.releasing=false;
            assertEquals(0,r.difference(end),1e-6F);
        }
    }

    @Test void stationaryChargePlantsEvenAtMidSwing() {
        for(boolean calf:new boolean[]{false,true}){
            var root=(calf?MuskOxModel.createCalfLayer():MuskOxModel.createBodyLayer()).bakeRoot();
            var model=new MuskOxModel(root,calf);
            var s=new MuskOxRenderState();
            s.isBaby=calf;
            s.charge=1;
            for(int i=0;i<40;i++){
                s.walkAnimationPos=(calf?1.725F:1.035F)+.19F*i;
                s.ageInTicks=13+i;
                model.setupAnim(s);
                int[] count={0};
                root.visit(new PoseStack(),(p,path,index,cube)->{
                    if(!path.endsWith("/hoof"))return;
                    var v=new Vector3f();
                    float bottom=0;
                    for(var f:cube.polygons)for(var x:f.vertices())
                        bottom=Math.max(bottom,16*p.pose().transformPosition(x.worldX(),x.worldY(),x.worldZ(),v).y);
                    assertEquals(24,bottom,.01F);
                    count[0]++;
                });
                assertEquals(4,count[0]);
            }
        }
    }
}
