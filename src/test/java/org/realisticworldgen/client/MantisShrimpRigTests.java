package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MantisShrimpRigTests {
    private static float edge(int axis,float sign,ModelPart... parts) {
        var stack=new PoseStack();
        for(int i=0;i<parts.length-1;i++)parts[i].translateAndRotate(stack);
        float[] max={-100};
        parts[parts.length-1].visit(stack,(pose,path,i,cube)->{
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                max[0]=Math.max(max[0],sign*p.get(axis));
            }
        });
        return max[0];
    }
    @Test void independentStalks() {
        var m=new MantisShrimpRenderer.Model(MantisShrimpRenderer.Model.layer().bakeRoot());
        var s=new MantisShrimpRenderer.State();
        s.left=-28;
        s.right=35;
        m.setupAnim(s);
        assertTrue(m.stalk_l.yRot<-.44&&m.stalk_r.yRot>.55);
        float before=m.stalk_l.yRot;
        s.right=-18;
        m.setupAnim(s);
        assertEquals(before,m.stalk_l.yRot,.001);
    }
    @Test void walkingWarningAndStrikingKeepTheSameLateralShellUVs() {
        var model = new MantisShrimpRenderer.Model(MantisShrimpRenderer.Model.layer().bakeRoot());
        var state = new MantisShrimpRenderer.State();
        state.isInWater = true;
        for (int pose = 0; pose < 3; pose++) {
            state.walkAnimationSpeed = pose == 0 ? .8F : 0;
            state.spread = pose == 1 ? 1 : 0;
            state.step = pose == 2 ? 28 : 0;
            model.setupAnim(state);
            var sides = new java.util.HashSet<Integer>();
            model.root().visit(new PoseStack(), (stack, path, index, cube) -> {
                if (!path.equals("/shield")) return;
                for (var face : cube.polygons) {
                    if (Math.abs(face.normal().x()) < .99F) continue;
                    int u = face.normal().x() > 0 ? 13 : 0;
                    assertTrue(sides.add(u));
                    var corners = new java.util.HashSet<Integer>();
                    for (var v : face.vertices()) {
                        int x = Math.round(v.u() * 128) - u;
                        int y = Math.round(v.v() * 64) - 8;
                        assertTrue((x == 0 || x == 8) && (y == 0 || y == 4));
                        assertTrue(corners.add(y * 128 + x));
                    }
                    assertEquals(4, corners.size());
                }
            });
            assertEquals(java.util.Set.of(0, 13), sides);
        }
    }

    @Test void strikingClub() {
        var m=new MantisShrimpRenderer.Model(MantisShrimpRenderer.Model.layer().bakeRoot());
        var s=new MantisShrimpRenderer.State();
        m.setupAnim(s);
        float front=edge(2,-1,m.shield,m.arm_r,m.hammer_r);
        s.step=28;
        m.setupAnim(s);
        assertTrue(edge(2,-1,m.shield,m.arm_r,m.hammer_r)>front+1.4);
        assertTrue(m.hammer_r.xRot<-2.4&&Math.abs(m.hammer_l.xRot)<.15);
    }
    @Test void walksOnBed() {
        var m=new MantisShrimpRenderer.Model(MantisShrimpRenderer.Model.layer().bakeRoot());
        var s=new MantisShrimpRenderer.State();
        s.walkAnimationSpeed=.76F;
        for(int i=0;i<45;i++) {
            s.walkAnimationPos=i*.07F;
            m.setupAnim(s);
            assertEquals(24,edge(1,1,m.shield),.01);
        }
    }
}
