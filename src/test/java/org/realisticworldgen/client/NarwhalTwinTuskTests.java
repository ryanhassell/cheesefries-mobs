package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Narwhal.Work;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NarwhalTwinTuskTests {
    private final ModelPart root=NarwhalModel.createBodyLayer().bakeRoot();
    private final NarwhalModel model=new NarwhalModel(root);
    private final ModelPart jaw=jaw(root);
    private final ModelPart left=jaw.getChild("tusk0"),right=jaw.getChild("tusk_right0");
    private final NarwhalRenderState state=new NarwhalRenderState();

    private static ModelPart jaw(ModelPart root) {
        return root.getChild("body").getChild("head").getChild("melon");
    }

    private static List<ModelPart.Vertex> mesh(ModelPart link) {
        var vertices=new ArrayList<ModelPart.Vertex>();
        link.visit(new PoseStack(),(pose,path,index,cube)->{
            for(var face:cube.polygons) vertices.addAll(List.of(face.vertices()));
        });
        return vertices;
    }

    @Test void bothSocketsUseTheNativeMeshAndLeftHandedTwist() {
        state.tusked=state.twinTusked=true;
        model.setupAnim(state);
        assertEquals(1.5f,left.x);
        assertTrue(right.x<0 && right.y==left.y && right.z==left.z);
        assertTrue(left.yRot<0 && right.yRot>0);
        assertEquals(.90f,right.zScale);
        assertEquals(NarwhalModel.TUSK_LINKS*24,mesh(left).size());
        assertEquals(mesh(left),mesh(right),"same vertex order, taper and UVs");
        for(var link:right.getAllParts()) if(link!=right) assertTrue(link.zRot>0);
    }

    private int draw(boolean tusked,boolean twin) {
        state.tusked=tusked;
        state.twinTusked=twin;
        model.setupAnim(state);
        for(var link:left.getAllParts()) assertEquals(tusked,link.visible);
        for(var link:right.getAllParts()) assertEquals(tusked&&twin,link.visible);
        class Count extends FaunaStudyView.Bounds {
            int vertices;
            @Override public Count addVertex(float x,float y,float z) {vertices++;return this;}
        }
        var count=new Count();
        root.render(new PoseStack(),count,0,0);
        return count.vertices;
    }

    @Test void oneModelCanAlternateBetweenTwoOneAndNoTeeth() {
        int empty=draw(false,false),tooth=24*NarwhalModel.TUSK_LINKS;
        for(int i=0;i<2;i++) {
            assertEquals(empty+2*tooth,draw(true,true));
            assertEquals(empty+tooth,draw(true,false));
            assertEquals(empty+2*tooth,draw(true,true));
            assertEquals(empty,draw(false,false));
            assertEquals(empty,draw(false,true),"a stale second flag cannot expose a lone right tooth");
        }
    }

    // Bound each rendered link in a shared frame following the midpoint of the two socket yaws.
    // A gap on either X or Z separates the entire pair of cubes, including the spiral corners.
    private static List<AABB> sections(ModelPart tooth,PoseStack poseStack) {
        var boxes=new ArrayList<AABB>();
        tooth.visit(poseStack,(pose,path,index,cube)->{
            var min=new Vector3f(Float.POSITIVE_INFINITY);
            var max=new Vector3f(Float.NEGATIVE_INFINITY);
            var point=new Vector3f();
            for(var face:cube.polygons) for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                min.min(point);
                max.max(point);
            }
            boxes.add(new AABB(min.x,min.y,min.z,max.x,max.y,max.z));
        });
        assertEquals(NarwhalModel.TUSK_LINKS,boxes.size());
        return boxes;
    }

    @Test void neitherToothCutsAcrossTheOtherEvenAtFullExtension() {
        state.tusked=state.twinTusked=true;
        for(var work:Work.values()) for(int i=0;i<256;i++) {
            state.work=work;
            state.ageInTicks=i*17.513f;
            state.individual=(i%31)/31f;
            float f=(i%17)/16f;
            state.answer=work==Work.ANSWER_LEFT?f:work==Work.ANSWER_RIGHT?-f:0;
            state.up=work==Work.BREATHE?1:work==Work.RISE?f:0;
            state.sweep=work==Work.SPAR||work==Work.STUN?1:work==Work.CRUISE?f:0;
            state.stunSweep=work==Work.STUN?1:work==Work.CRUISE?f*(i%11)/10:0;
            model.setupAnim(state);
            var stack=new PoseStack();
            stack.mulPose(new Matrix4f().rotationY(-(left.yRot+right.yRot)*.5f));
            var a=sections(left,stack);
            var b=sections(right,stack);
            for(var l:a) for(var r:b)
                assertTrue(l.minX>r.maxX || l.minZ>r.maxZ || r.minZ>l.maxZ,work.name());
            ModelPart l=jaw,r=jaw;
            for(int j=0;j<NarwhalModel.TUSK_LINKS;j++) {
                l=l.getChild("tusk"+j);
                r=r.getChild("tusk_right"+j);
                assertEquals(l.xRot,r.xRot);
                assertEquals(l.zRot,r.zRot);
                assertEquals(j==0?.13f:0,r.yRot-l.yRot,1e-6f);
            }
        }
    }

    @Test void theBookOpensWithBothTipsDistinctOnlyOnTheRarePage() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        for(String form:List.of("base","field_a","shiny")) {
            var face=jaw(FaunaStudies.build("narwhal",form));
            assertTrue(face.getChild("tusk0").visible);
            assertEquals(form.equals("shiny"),face.getChild("tusk_right0").visible);
        }
        var frame=new FaunaStudyView.Frame("narwhal","shiny");
        for(int h:new int[]{72,134}) {
            frame.fit(-52,124,h);
            FaunaTiltTests.assertFrameFits(frame,124,h);
            var base=new Vector3f();
            var l=new Vector3f();
            var r=new Vector3f();
            frame.model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                if(path.endsWith("/tusk0")) pose.pose().transformPosition(0,0,0,base);
                if(path.endsWith("/tusk4")) pose.pose().transformPosition(0,0,cube.minZ/16,l);
                if(path.endsWith("/tusk_right4")) pose.pose().transformPosition(0,0,cube.minZ/16,r);
            });
            l.sub(base);
            r.sub(base);
            double gap=frame.zoom*Math.abs(l.x*r.y-l.y*r.x)/Math.hypot(l.x,l.y);
            assertTrue(gap>4,"right tip clears the left shaft by four screen pixels");
        }
    }
}
