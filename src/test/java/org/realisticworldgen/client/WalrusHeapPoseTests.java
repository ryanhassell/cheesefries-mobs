package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WalrusHeapPoseTests {
    private static Vector3f pad(ModelPart root) {
        var out=new Vector3f();
        root.visit(new PoseStack(),(pose,path,i,cube)->{
            if(path.endsWith("/pad")) pose.pose().transformPosition(-3.5F/16,2.5F/16,-5F/16,out);
        });
        return out;
    }

    @Test void packedFlagDoesNotOverrideTheInterpolatedPoseOrLeakBetweenPasses() {
        var root=WalrusModel.createBodyLayer().bakeRoot();
        var model=new WalrusModel(root);
        for(boolean baby:new boolean[]{false,true})for(float own:new float[]{.25F,.75F}) {
            var s=new WalrusRenderState();
            s.isBaby=baby;
            s.ageScale=baby?.5F:1;
            s.individual=own;
            s.hauled=1;
            s.ageInTicks=80;
            model.setupAnim(s);
            var rest=pad(root);
            s.heaped=true;
            model.setupAnim(s);
            var packed=pad(root);
            assertTrue(rest.distance(packed)>.12F*s.ageScale);
            s.heapLean=0;
            model.setupAnim(s);
            assertEquals(rest,pad(root));
            s.heapLean=.25F;
            model.setupAnim(s);
            var quarter=pad(root);
            assertTrue(rest.distance(quarter)<.35F*rest.distance(packed));
            s.heaped=false;
            s.heapLean=1;
            model.setupAnim(s);
            assertEquals(packed,pad(root));
            s.heapLean=.25F;
            model.setupAnim(s);
            assertEquals(quarter,pad(root));
        }
    }

    @Test void settlingKeepsContactAndLeavesSwimmingAlone() {
        var root=WalrusModel.createBodyLayer().bakeRoot();
        var model=new WalrusModel(root);
        var s=new WalrusRenderState();
        for(boolean baby:new boolean[]{false,true}) {
            s.isBaby=baby;
            s.ageScale=baby?.5F:1;
            s.hauled=0;
            s.heapLean=0;
            model.setupAnim(s);
            var swimming=pad(root);
            s.heapLean=1;
            model.setupAnim(s);
            assertEquals(swimming,pad(root));
            s.hauled=1;
            for(int i=0;i<=24;i++) {
                s.heapLean=i/24F;
                model.setupAnim(s);
                float[] low={-100};
                root.visit(new PoseStack(),(p,path,index,cube)->{
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var point=p.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        low[0]=Math.max(low[0],point.y*16);
                    }
                });
                assertEquals(24,low[0],.001F);
            }
        }
    }
}
