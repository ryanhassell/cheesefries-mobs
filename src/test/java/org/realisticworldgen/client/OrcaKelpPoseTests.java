package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Orca;

import static org.junit.jupiter.api.Assertions.*;

class OrcaKelpPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final ModelPart root=OrcaModel.createBodyLayer().bakeRoot(),body=root.getChild("body");
    private final OrcaModel model=new OrcaModel(root);
    private final OrcaRenderState s=new OrcaRenderState();

    private Vector3f fin(int side,float reach) {
        var poses=new PoseStack();
        String name=side>0?"left":"right";
        var paddle=body.getChild("pec_"+name);
        body.translateAndRotate(poses);
        paddle.translateAndRotate(poses);
        paddle.getChild("tip_"+name).translateAndRotate(poses);
        var p=poses.last().pose().transformPosition(side*reach/16,0,0,new Vector3f());
        return p.set(p.x,1.5F-p.y,-p.z);
    }

    @Test void actualPaddlesReachTheFrondAndOnlyTheNearOneSweepsBack() {
        for(float age:new float[]{1,.5F}) for(int side:new int[]{1,-1}) for(int i=0;i<48;i++) {
            s.isBaby=age<1;
            s.ageScale=age;
            s.stroke=i*Mth.TWO_PI/48;
            s.effort=.8F;
            s.kelpBrush=0;
            model.setupAnim(s);
            var center=fin(side,2);
            assertEquals(1.35,side*center.x/age,.15);
            assertEquals(.95,center.z/age,.21);
            assertEquals(-.1,center.y/age,.2);
            var before=fin(side,4);
            var other=fin(-side,4);
            var stock=body.getChild("mid").getChild("tail").getChild("stock");
            float stroke=stock.xRot,roll=body.zRot;
            s.kelpBrush=side;
            model.setupAnim(s);
            var after=fin(side,4);
            assertEquals(.25,after.z/age,.12);
            assertTrue(before.z-after.z>.37*age,"near fin failed to trail");
            assertTrue(after.y-before.y>.12*age,"shoulder failed to lift");
            assertEquals(other.z,fin(-side,4).z,.025*age);
            assertEquals(.16,side*(roll-body.zRot),.001);
            assertEquals(stroke,stock.xRot,.001);
            s.kelpBrush=0;
            model.setupAnim(s);
            assertEquals(0,fin(side,4).distance(before),.0001,"residual fin turn");
        }
    }

    @Test void contactBlendsOnTheWristSeamAndClearsTheBottom() {
        for(float age:new float[]{1,.5F}) for(int side:new int[]{1,-1}) {
            s.isBaby=age<1;
            s.ageScale=age;
            s.work=side>0?Orca.Work.KELP_LEFT:Orca.Work.KELP_RIGHT;
            s.floorDistance=0;
            s.effort=1;
            String name=side>0?"left":"right";
            var wrist=body.getChild("pec_"+name).getChild("tip_"+name);
            for(int i=0;i<48;i++) {
                s.stroke=i*Mth.TWO_PI/48;
                s.turn=.5F*Mth.sin(s.stroke);
                s.pitch=.2F*Mth.cos(s.stroke);
                s.kelpBrush=side*(i%9)/8F;
                model.setupAnim(s);
                var seam=new PoseStack();
                wrist.translateAndRotate(seam);
                for(int z:new int[]{-3,3}) {
                    var p=seam.last().pose().transformPosition(0,0,z/16F,new Vector3f()).mul(16);
                    assertEquals(4.5*side,p.x,.001);
                    assertEquals(0,p.y,.001);
                    assertEquals(z,p.z,.001);
                }
                var bounds=OrcaRenderer.visibleBounds(0,0,0,age);
                root.visit(new PoseStack(),(pose,path,id,cube)->{
                    var p=new Vector3f();
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                        assertTrue(p.y<=1.501F,path);
                        assertTrue(bounds.contains(Math.hypot(p.x,p.z),1.501-p.y,0),path);
                    }
                });
            }
        }
    }
}
