package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SecretarybirdRigTests {
    private static float bottom(ModelPart... parts) {return extent(false,parts);}
    private static float extent(boolean forward,ModelPart... parts) {
        var stack=new PoseStack();
        for(int i=0;i<parts.length-1;i++)parts[i].translateAndRotate(stack);
        float[] down={-100};
        parts[parts.length-1].visit(stack,(pose,path,i,cube)->{
            if(!path.isEmpty())return;
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                down[0]=Math.max(down[0],forward?-p.z:p.y);
            }
        });
        return down[0];
    }
    @Test void everyStrideHasOnePlantedFoot() {
        var model=new SecretarybirdRenderer.Model(SecretarybirdRenderer.Model.layer().bakeRoot());
        var state=new SecretarybirdRenderer.State();
        for(float speed:new float[]{0,.41F,.73F,1}) {
            state.walkAnimationSpeed=speed;
            for(int i=0;i<=140;i++) {
                state.ageInTicks=i;
                state.walkAnimationPos=i*.14F;
                model.setupAnim(state);
                float lowest=0;
                for(int j=0;j<2;j++)lowest=Math.max(lowest,bottom(model.body,model.legs[j],model.shins[j],model.feet[j]));
                assertEquals(24,lowest,.02);
            }
        }
    }
    @Test void twoDistinctStampsWithOneSupportLeg() {
        var model=new SecretarybirdRenderer.Model(SecretarybirdRenderer.Model.layer().bakeRoot());
        var state=new SecretarybirdRenderer.State();
        state.focus=1;
        for(int i=0;i<17;i++) {
            state.beat=i;
            model.setupAnim(state);
            assertEquals(24,bottom(model.body,model.legs[1],model.shins[1],model.feet[1]),.02);
            float toe=bottom(model.body,model.legs[0],model.shins[0],model.feet[0]);
            assertTrue(toe<=24.01F,"toe "+toe);
            if(i==3||i==9)assertTrue(toe<21);
            if(i==5||i==11) {
                assertEquals(24,toe,.02);
                assertTrue(extent(true,model.body,model.legs[0],model.shins[0],model.feet[0])>7);
            }
        }
    }
    @Test void wristMarksTurnOutWhenFoldedAndUpWhenSpread() {
        var model = new SecretarybirdRenderer.Model(SecretarybirdRenderer.Model.layer().bakeRoot());
        var state = new SecretarybirdRenderer.State();
        state.ageInTicks = 6;
        // Bounds of the painted brushes on the arm and hand of each wing.
        var wrists = java.util.Map.of(
                "/body/arm_r", new int[]{38,21,4,7},
                "/body/arm_l", new int[]{10,33,4,7},
                "/body/arm_r/hand_r", new int[]{35,42,4,4},
                "/body/arm_l/hand_l", new int[]{12,51,4,4});
        for (boolean open : new boolean[]{false, true}) {
            state.spread = open ? 1 : 0;
            model.setupAnim(state);
            var seen = new java.util.HashSet<String>();
            model.root().visit(new PoseStack(), (pose, path, index, cube) -> {
                if (!wrists.containsKey(path)) return;
                for (var face : cube.polygons) {
                    if (face.normal().y() > -.99F) continue;
                    var normal = pose.pose().transformDirection(new Vector3f(face.normal())).normalize();
                    if (open) assertTrue(normal.y() < -.9F, path);
                    else assertTrue((path.endsWith("_r") ? normal.x() : -normal.x()) > .9F, path);
                    var uv = wrists.get(path);
                    int minU = 64, minV = 64, maxU = 0, maxV = 0;
                    for (var point : face.vertices()) {
                        int u = Math.round(point.u() * 64), v = Math.round(point.v() * 64);
                        minU = Math.min(minU, u);
                        minV = Math.min(minV, v);
                        maxU = Math.max(maxU, u);
                        maxV = Math.max(maxV, v);
                    }
                    assertTrue(uv[0] >= minU && uv[0] + uv[2] <= maxU
                            && uv[1] >= minV && uv[1] + uv[3] <= maxV, path);
                    assertTrue(seen.add(path));
                }
            });
            assertEquals(wrists.keySet(), seen);
        }
    }

    @Test void wristsFollowEachStrokeAndLongLegsStreamBehind() {
        var model=new SecretarybirdRenderer.Model(SecretarybirdRenderer.Model.layer().bakeRoot());
        var state=new SecretarybirdRenderer.State();
        state.spread=1;
        float high=0,low=0;
        for(int i=0;i<=120;i++) {
            state.ageInTicks=i*.2F;
            model.setupAnim(state);
            high=Math.min(high,model.arms[0].zRot);
            low=Math.max(low,model.arms[0].zRot);
            assertEquals(-model.arms[0].zRot,model.arms[1].zRot,.01);
            assertEquals(-model.hands[0].zRot,model.hands[1].zRot,.01);
            assertTrue(Math.abs(model.hands[0].yRot)<.21F);
            for(int j=0;j<2;j++)assertTrue(extent(true,model.body,model.legs[j],model.shins[j],model.feet[j])<-10);
        }
        assertTrue(high<-.86F&&low>.48F);
    }
}
