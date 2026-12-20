package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Orca;

import static org.junit.jupiter.api.Assertions.*;

class OrcaSpyhopPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Pose {
        final ModelPart root=OrcaModel.createBodyLayer().bakeRoot(),body=root.getChild("body");
        final ModelPart head=body.getChild("head"),stock=body.getChild("mid").getChild("tail").getChild("stock");
        final OrcaModel model=new OrcaModel(root);
        final OrcaRenderState state=new OrcaRenderState();
        Pose(boolean calf) {
            state.isBaby=calf;
            state.ageScale=calf?.5F:1;
            state.boundingBoxHeight=calf?.9F:1.9F;
            state.up=1;
            state.work=Orca.Work.BLOW;
            state.phase=.78F;
        }
        Vector3f sample(float weight) {
            state.spyhop=weight;
            model.setupAnim(state);
            var stack=new PoseStack();
            body.translateAndRotate(stack);
            head.translateAndRotate(stack);
            var p=stack.last().pose().transformPosition(0,0,-10F/16,new Vector3f());
            p.y=1.5F-p.y-state.boundingBoxHeight-(float)Orca.SURFACED;
            return p;
        }
    }

    @Test void bothAnimalsLookTowardEachOtherWithTheCalfLower() {
        for(int side:new int[]{-1,1}) {
            var cow=new Pose(false);
            var calf=new Pose(true);
            for(int i=0;i<48;i++) {
                cow.state.stroke=calf.state.stroke=i*.15F;
                var adult=cow.sample(side);
                var young=calf.sample(-side);
                assertTrue(adult.x*side>.12F&&young.x*side<-.05F,"head turned toward the partner");
                assertTrue(adult.y>1.9F&&young.y>.70F&&young.y<adult.y*.48F,"height above water "+adult+" "+young);
                assertTrue(cow.stock.xRot!=cow.body.xRot,"tail counterflex");
            }
        }
    }

    @Test void aLookClearsTheFloorAndStaysInsideTheDrawBounds() {
        for(boolean baby:new boolean[]{false,true}) {
            var r=new Pose(baby);
            var s=r.state;
            var bounds=OrcaRenderer.visibleBounds(0,0,0,s.ageScale);
            for(int start:new int[]{46,54}) for(int i=0;i<=25;i++) {
                s.stroke=i*.28F;
                s.phase=Math.round((start+i)*100F/Orca.UP)*.01F;
                s.effort=.5F;
                s.floorDistance=Float.POSITIVE_INFINITY;
                // Exercise the earliest and latest lesson, including the full hold
                // of the snout over the original roll between breaths.
                int age=i-(baby?6:0);
                float fraction=Math.clamp(Math.min(age/9F,(19-age)/8F),0F,1F);
                r.sample(fraction*fraction*(3-2*fraction));
                var left=r.stock.getChild("fluke_left");
                var right=r.stock.getChild("fluke_right");
                assertEquals(left.xRot,right.xRot,.0001F);
                r.root.visit(new PoseStack(),(part,path,index,cube)->{
                    var v=new Vector3f();
                    for(var face:cube.polygons) for(var vertex:face.vertices()) {
                        part.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),v);
                        float y=1.501F-v.y;
                        assertTrue(bounds.contains(Math.hypot(v.x,v.z),y,0),()->path+" "+v);
                        double h=y-s.boundingBoxHeight-Orca.SURFACED;
                        assertTrue(h> -5.75*s.ageScale&&h<3*s.ageScale,()->path+" outside checked water "+h);
                        assertTrue(Math.abs(v.x)<2.15*s.ageScale,()->path+" past either flank "+v);
                    }
                });
            }
        }
    }

    @Test void noResidualPitchOrFinTurnAfterTheLesson() {
        for(boolean calf:new boolean[]{true,false}) {
            var p=new Pose(calf);
            var normal=p.sample(0);
            float fin=p.body.getChild("pec_left").zRot;
            p.sample(1);
            assertNotEquals(fin,p.body.getChild("pec_left").zRot);
            assertEquals(normal,p.sample(0));
            assertEquals(fin,p.body.getChild("pec_left").zRot);
            for(var work:Orca.Work.values()) if(work!=Orca.Work.BLOW) {
                p.state.work=work;
                assertEquals(p.sample(0),p.sample(1));
            }
        }
    }
}
