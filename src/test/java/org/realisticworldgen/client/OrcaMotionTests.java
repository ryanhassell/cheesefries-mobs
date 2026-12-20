package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Orca;

import static org.junit.jupiter.api.Assertions.*;

class OrcaMotionTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Rig {
        final ModelPart root=OrcaModel.createBodyLayer().bakeRoot(),body=root.getChild("body");
        final ModelPart mid=body.getChild("mid"),tail=mid.getChild("tail"),stock=tail.getChild("stock");
        final ModelPart right=stock.getChild("fluke_right"),left=stock.getChild("fluke_left");
        final OrcaModel model=new OrcaModel(root);
        final OrcaRenderState s=new OrcaRenderState();

        Vector3f tip() {
            var p=new PoseStack();
            body.translateAndRotate(p);
            mid.translateAndRotate(p);
            tail.translateAndRotate(p);
            stock.translateAndRotate(p);
            right.translateAndRotate(p);
            return p.last().pose().transformPosition(-6/16F,0,6/16F,new Vector3f()).mul(16);
        }
    }

    @Test void strokeDrivesTheSharedFlukeHingeWhileTheChestStaysSteady() {
        var r=new Rig();
        float last=0;
        for(float effort:new float[]{0,.5F,1}) {
            r.s.effort=effort;
            float high=100,low=-100,top=100,bottom=-100;
            for(int i=0;i<96;i++) {
                r.s.stroke=i*Mth.TWO_PI/96;
                r.model.setupAnim(r.s);
                assertEquals(r.left.x,r.right.x,.0001);
                assertEquals(r.left.y,r.right.y,.0001);
                assertEquals(r.left.z,r.right.z,.0001);
                assertEquals(r.left.xRot,r.right.xRot,.0001);
                assertEquals(r.left.yRot,r.right.yRot,.0001);
                var p=r.tip();
                high=Math.min(high,p.y);low=Math.max(low,p.y);
                top=Math.min(top,r.body.y);bottom=Math.max(bottom,r.body.y);
            }
            assertTrue(bottom-top<2,"chest follows the tail");
            assertTrue(low-high>last+3,"effort must increase tip excursion");
            last=low-high;
        }
        assertTrue(last>22&&last<48);
    }

    @Test void paddleTipsFoldOnTheEntireSeamInADiveAndBothTurns() {
        var r=new Rig();
        for(String side:new String[]{"left","right"}) {
            var shoulder=r.body.getChild("pec_"+side);
            var tip=shoulder.getChild("tip_"+side);
            float min=100,max=-100;
            for(int i=0;i<=80;i++) {
                r.s.stroke=i*Mth.TWO_PI/40;
                r.s.turn=i/40F-1;
                r.s.plunge=i<32?1:0;
                r.model.setupAnim(r.s);
                min=Math.min(min,tip.zRot);
                max=Math.max(max,tip.zRot);
                var local=new PoseStack();
                tip.translateAndRotate(local);
                for(float z:new float[]{-3,3}) {
                    var edge=local.last().pose().transformPosition(0,0,z/16,new Vector3f()).mul(16);
                    assertEquals(side.equals("left")?4.5:-4.5,edge.x,.0001);
                    assertEquals(0,edge.y,.0001);
                    assertEquals(z,edge.z,.0001);
                }
            }
            assertTrue(max-min>.07F);
        }
    }

    @Test void banksCurveDownTheSpineAndLineUpForTheFloe() {
        var r=new Rig();
        r.s.effort=1;
        for(int turn:new int[]{-1,1}) {
            r.s.turn=turn;
            r.model.setupAnim(r.s);
            assertTrue(turn*r.body.zRot<-.25F);
            assertTrue(turn*r.body.getChild("head").yRot>.1F);
            for(var part:new ModelPart[]{r.mid,r.tail,r.stock}) assertTrue(turn*part.yRot<-.1F);
        }
        r.s.work=Orca.Work.LINE;
        r.s.individual=.2F;
        r.model.setupAnim(r.s);
        var first=r.tip();
        r.s.individual=.8F;
        r.s.turn=-1;
        r.model.setupAnim(r.s);
        assertEquals(0,r.body.zRot,.001);
        assertEquals(0,r.body.yRot,.001);
        assertEquals(0,first.distance(r.tip()),.001);
    }

    @Test void baitballPassOpensAndReleasesTheJawWithZeroServerPhase() {
        var r=new Rig();
        var jaw=r.body.getChild("head").getChild("jaw");
        r.s.work=Orca.Work.PASS;
        r.s.phase=0; // Orca.passing(true) calls setWork(PASS, 0).
        r.s.stroke=.4F*Mth.TWO_PI;
        r.s.dash=1;
        r.model.setupAnim(r.s);
        float bite=jaw.xRot;
        assertTrue(bite>.3F);
        r.s.work=Orca.Work.BALL;
        r.s.dash=.5F;
        r.model.setupAnim(r.s);
        assertTrue(jaw.xRot>0&&jaw.xRot<bite);
        r.s.dash=0;
        r.model.setupAnim(r.s);
        assertEquals(0,jaw.xRot,.001);
        r.s.work=Orca.Work.LINE;
        r.s.dash=1;
        r.model.setupAnim(r.s);
        assertEquals(0,jaw.xRot,.001);
    }

    @Test void fullReachAndDivingTailStayInsideCullingBounds() {
        var r=new Rig();
        var bounds=OrcaRenderer.visibleBounds(0,0,0);
        var s=r.s;
        for(float depth:new float[]{0,Float.POSITIVE_INFINITY}) for(var work:Orca.Work.values()) {
            s.floorDistance=depth;
            s.work=work;
            s.effort=1;
            s.up=work==Orca.Work.BLOW?1:0;
            s.press=work==Orca.Work.HARRY?1:0;
            s.ball=work==Orca.Work.BALL?1:0;
            s.dash=work==Orca.Work.PASS?1:0;
            for(int i=0;i<=64;i++) {
                s.phase=i/64F;
                s.stroke=i*.27F;
                s.ageInTicks=i;
                s.turn=(i%17-8)/8F;
                s.pitch=(i%13-6)/12F;
                s.plunge=work==Orca.Work.LINE?s.phase:0;
                r.model.setupAnim(s);
                r.root.visit(new PoseStack(),(pose,path,id,cube)->{
                    var p=new Vector3f();
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                        assertTrue(bounds.contains(Math.hypot(p.x,p.z),1.501-p.y,0),
                                ()->work+" "+path+" "+p);
                    }
                });
            }
        }
    }

    @Test void authoredLengthAndTwoSidedCutoutsSurviveBaking() {
        var r=new Rig();
        assertSame(net.minecraft.client.renderer.rendertype.RenderTypes.entityCutoutCull(OrcaRenderer.TEXTURE),r.model.renderType(OrcaRenderer.TEXTURE));
        float[] range={100,-100};
        r.root.visit(new PoseStack(),(pose,path,id,cube)->{
            if(path.contains("/pec_")||path.contains("/fluke_")) assertEquals(cube.minY,cube.maxY);
            if(path.endsWith("/dorsal")) assertEquals(cube.minX,cube.maxX);
            var p=new Vector3f();
            for(var face:cube.polygons) for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                range[0]=Math.min(range[0],p.z);
                range[1]=Math.max(range[1],p.z);
            }
        });
        assertEquals(8,range[1]-range[0],.06);
    }

    @Test void diveUsesOnlyTheWaterAvailableBelowTheCollisionBox() {
        var r=new Rig();
        r.s.work=Orca.Work.DIVE;
        r.s.phase=.5F;
        r.s.effort=1;
        r.s.turn=1;
        r.s.stroke=2.8F;
        r.model.setupAnim(r.s);
        float free=r.body.y;
        r.s.floorDistance=0;
        r.model.setupAnim(r.s);
        float shallow=r.body.y;
        assertTrue(shallow<free-4,"nose or fins buried in a shallow dive");
        r.root.visit(new PoseStack(),(pose,path,id,cube)->{
            for(var face:cube.polygons) for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                assertTrue(p.y<=1.501F,path);
            }
        });
        r.s.floorDistance=.25F;
        r.model.setupAnim(r.s);
        assertEquals(shallow+4,r.body.y,.001);
        r.s.floorDistance=4;
        r.model.setupAnim(r.s);
        assertEquals(free,r.body.y,.001);
    }

    @Test void calfUsesHalfLengthAndMeasuresWaterInWorldBlocks() {
        var r=new Rig();
        var s=r.s;
        s.effort=1;
        s.stroke=2.8F;
        s.turn=1;
        s.work=Orca.Work.DIVE;
        s.phase=.5F;
        for(float ageScale:new float[]{1,.5F,.5F,1}) {
            s.isBaby=ageScale<1;
            s.ageScale=ageScale;
            s.boundingBoxHeight=s.isBaby?.9F:1.9F;
            s.floorDistance=0;
            r.model.setupAnim(s);
            assertEquals(8*ageScale,r.body.xScale*48/16,.001);
            float shallow=r.body.y;
            s.floorDistance=.125F;
            r.model.setupAnim(s);
            assertEquals(shallow+2,r.body.y,.001);
            assertEquals(r.body.xScale,r.body.yScale);
            assertEquals(r.body.yScale,r.body.zScale);
        }
    }
}
