package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OarfishRigTests {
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
    @Test void cullingContainsTheTurningTailAndTheUprightCrest() {
        var root=OarfishRenderer.Model.layer().bakeRoot();
        var model=new OarfishRenderer.Model(root);
        var state=new OarfishRenderer.State();
        var stack=new PoseStack();
        var point=new Vector3f();
        // Also test the frame when the juvenile modifier changes before dimensions refresh.
        for(float[] sizes:new float[][]{{.5F,.5F},{.57F,.57F},{1,1},{1.5F,1.5F},{.57F,1},{1,.57F}}) {
            float height=sizes[0],scale=sizes[1];
            double r=.625*height;
            var body=new AABB(-r,0,-r,r,height,r);
            for(int step=0;step<=25;step++) {
                state.hang=step*.04F;
                var visible=OarfishRenderer.visibleBounds(body,scale,state.hang,height).inflate(.5);
                for(int frame=0;frame<80;frame++) {
                    state.ageInTicks=frame*.75F;
                    model.setupAnim(state);
                    root.visit(stack,(pose,path,index,cube)->{
                        for(var face:cube.polygons) for(var v:face.vertices()) {
                            pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                            // Any yaw can bring the full horizontal reach onto either axis.
                            double radius=Math.hypot(point.x,point.z)*scale;
                            double y=(1.501-point.y)*scale;
                            assertTrue(visible.contains(radius,y,0)&&visible.contains(0,y,-radius),path);
                        }
                    });
                }
            }
        }
    }

    @Test void hangsAroundCentre() {
        var m=new OarfishRenderer.Model(OarfishRenderer.Model.layer().bakeRoot());
        var s=new OarfishRenderer.State();
        s.hang=1;
        for(int i=0;i<60;i++) {
            s.ageInTicks=i;
            m.setupAnim(s);
            assertTrue(edge(1,-1,m.front,m.head)>21);
            assertTrue(edge(1,1,m.front,m.mid,m.rear,m.tail,m.tip)>53);
            var stack=new PoseStack();
            m.front.translateAndRotate(stack);
            var pivot=stack.last().pose().transformPosition(new Vector3f(0,0,1.5F)).mul(16);
            assertEquals(0,pivot.x(),.01);
            assertEquals(0,pivot.z(),.01);
            assertEquals(16,pivot.y(),.01);
        }
    }
    @Test void travelsToTail() {
        var m=new OarfishRenderer.Model(OarfishRenderer.Model.layer().bakeRoot());
        var s=new OarfishRenderer.State();
        m.setupAnim(s);
        assertTrue(m.wave2.zRot>.31F&&m.wave5.zRot<-.31F);
        s.ageInTicks=3.74F;
        m.setupAnim(s);
        assertTrue(m.wave1.zRot<-.39F&&m.wave4.zRot>.39F);
    }
    @Test void spreadsStreamers() {
        var m=new OarfishRenderer.Model(OarfishRenderer.Model.layer().bakeRoot());
        var s=new OarfishRenderer.State();
        m.setupAnim(s);
        float aft=edge(2,1,m.front,m.head,m.oar_r);
        assertTrue(aft>-21);
        assertTrue(m.oar_l.zRot*m.oar_r.zRot<0&&m.streamer.xRot<m.plume.xRot);
    }
}
