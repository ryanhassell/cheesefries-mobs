package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Orca;
import static org.junit.jupiter.api.Assertions.*;

class OrcaLessonPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final OrcaModel model=new OrcaModel(OrcaModel.createBodyLayer().bakeRoot());
    private final OrcaRenderState state=new OrcaRenderState();
    private final net.minecraft.client.model.geom.ModelPart body=model.root().getChild("body");

    private float nose(float side) {
        state.watch=side;
        model.setupAnim(state);
        var stack=new PoseStack();
        body.translateAndRotate(stack);
        body.getChild("head").translateAndRotate(stack);
        return stack.last().pose().transformPosition(0,0,-10F/16,new Vector3f()).x;
    }

    @Test void looksTowardTheCorrectSideWithoutBitingOrChangingTheStroke() {
        state.work=Orca.Work.BALL;
        state.ball=1;
        state.isBaby=true;
        state.ageScale=.5F;
        state.effort=.7F;
        var tail=body.getChild("mid").getChild("tail").getChild("stock").getChild("fluke_right");
        var head=body.getChild("head");
        for(int i=0;i<32;i++) {
            state.stroke=.2F*i;
            float centre=nose(0);
            float hinge=tail.xRot;
            float shoulder=body.getChild("pec_left").yRot;
            assertTrue(nose(1)>centre+.10F);
            assertTrue(body.getChild("pec_left").yRot>shoulder);
            assertEquals(0,head.getChild("jaw").xRot);
            assertEquals(hinge,tail.xRot);
            assertTrue(nose(-1)<centre-.10F);
            assertEquals(hinge,tail.xRot);
            assertEquals(0,body.yRot+body.getChild("mid").yRot,.0001);
        }
    }

    @Test void anAdultAndAFullPassOrBreathIgnoreResidualAttention() {
        state.work=Orca.Work.BALL;
        assertEquals(nose(0),nose(1));
        state.isBaby=true;
        state.ageScale=.5F;
        state.work=Orca.Work.PASS;
        state.dash=1;
        assertEquals(nose(0),nose(1));
        assertTrue(body.getChild("head").getChild("jaw").xRot>0);
        state.dash=0;
        state.work=Orca.Work.BLOW;
        state.up=1;
        assertEquals(nose(0),nose(-1));
    }

    @Test void watchingWhileBankedFitsTheCalfBoundsAndClearsTheSeabed() {
        state.work=Orca.Work.BALL;
        state.isBaby=true;
        state.ageScale=.5F;
        state.floorDistance=0;
        state.ball=1;
        state.effort=1;
        var bounds=OrcaRenderer.visibleBounds(0,0,0,.5F);
        for(int i=0;i<40;i++)for(int side:new int[]{-1,1}) {
            state.stroke=.16F*i;
            state.turn=(i%9-4)*.25F;
            nose(side);
            model.root().visit(new PoseStack(),(pose,path,j,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    assertTrue(p.y<=1.501F,path);
                    assertTrue(bounds.contains(Math.hypot(p.x,p.z),1.5-p.y,0),path);
                }
            });
        }
    }
}
