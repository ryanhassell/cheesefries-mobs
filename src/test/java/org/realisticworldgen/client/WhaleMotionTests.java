package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Whale;

import static org.junit.jupiter.api.Assertions.*;

class WhaleMotionTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static WhaleRenderState pose(Whale.Work work,int tick,float turn,float pitch) {
        var s=new WhaleRenderState();
        s.work=work;
        s.phase=tick/160F;
        s.ageInTicks=tick;
        s.stroke=tick*.082F;
        s.effort=.3F;
        s.turn=turn;
        s.pitch=pitch;
        s.roll=work==Whale.Work.ROLL?1:0;
        s.up=work==Whale.Work.BLOW?1:0;
        if(work==Whale.Work.LUNGE) {
            s.lunging=Math.clamp(Math.min(s.phase,1-s.phase)*5,0,1);
            s.gulp=Math.clamp((s.phase-.5F)*10,0,1);
        }
        return s;
    }

    @Test void breachStaysVisibleWhenOnlyTheHeadIsOnScreen() {
        var root=WhaleModel.createBodyLayer().bakeRoot();
        var model=new WhaleModel(root);
        var bounds=WhaleRenderer.visibleBounds(new AABB(-1.7,0,-1.7,1.7,3.4,1.7));
        for(int i=0;i<=160;i++) {
            model.setupAnim(pose(Whale.Work.BREACH,i,-1,-.35F));
            root.visit(new PoseStack(),(matrix,path,index,cube)->{
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    assertTrue(bounds.contains(Math.hypot(p.x,p.z),1.501-p.y,0),()->path+" culled at "+p);
                }
            });
        }
    }

    @Test void lowJawAndBankedFinsStayAboveTheSeabed() {
        var root=WhaleModel.createBodyLayer().bakeRoot();
        var model=new WhaleModel(root);
        for(var work:Whale.Work.values()) for(int tick=0;tick<=160;tick+=2) {
            var s=pose(work,tick,1,.35F);
            model.setupAnim(s);
            root.visit(new PoseStack(),(matrix,path,index,cube)->{
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    float y=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f()).y;
                    assertTrue(y<=1.501F,()->work+" "+path+" below floor at "+s.phase);
                }
            });
        }
    }

    @Test void bothEdgesOfEachFlipperStayClosedAcrossTheWrist() {
        var root=WhaleModel.createBodyLayer().bakeRoot();
        var model=new WhaleModel(root);
        for(String side:new String[]{"pec_left","pec_right"}) {
            var arm=root.getChild("body").getChild(side);
            var wrist=arm.getChild("wrist");
            for(var work:Whale.Work.values()) for(int tick=0;tick<=160;tick+=4) {
                var s=pose(work,tick,-1,.35F);
                s.effort=1;
                model.setupAnim(s);
                var pose=new PoseStack();
                wrist.translateAndRotate(pose);
                // A shared centre alone leaves a triangular slit at either edge.
                for(float z:new float[]{-3.5F,3.5F}) {
                    var p=pose.last().pose().transformPosition(0,0,z/16,new Vector3f()).mul(16);
                    assertEquals(0,p.distance(wrist.x,0,z),.001F,side+" in "+work);
                }
            }
        }
    }

    @Test void swimmingBendsTheSpineInSequenceAndClosesTheLoop() {
        var root=WhaleModel.createBodyLayer().bakeRoot();
        var model=new WhaleModel(root);
        var body=root.getChild("body");
        var mid=body.getChild("mid");
        var stock=mid.getChild("stock");
        var tail=stock.getChild("peduncle");
        var blades=tail.getChild("flukes");
        var s=new WhaleRenderState();
        s.effort=1;
        model.setupAnim(s);
        float high=body.y,raised=stock.xRot;
        assertTrue(raised>.15F&&tail.xRot>.1F&&blades.xRot<-.15F);
        s.stroke=Mth.HALF_PI;
        model.setupAnim(s);
        assertTrue(stock.xRot<0&&tail.xRot>0&&blades.xRot>.3F);
        s.stroke=Mth.PI;
        model.setupAnim(s);
        assertTrue(stock.xRot<-.15F&&tail.xRot<-.1F);
        s.stroke=Mth.TWO_PI;
        model.setupAnim(s);
        assertEquals(high,body.y,.001F);
        assertEquals(raised,stock.xRot,.001F);
        for(int sign:new int[]{-1,1}) {
            s.turn=sign;
            model.setupAnim(s);
            assertTrue(body.zRot*sign<-.25F&&body.getChild("head").yRot*sign>.15F);
            assertTrue(mid.yRot*sign<-.1F&&stock.yRot*sign<-.1F&&tail.yRot*sign<-.1F);
        }
    }

    @Test void eachFinIsATwoSidedPlaneWithIndependentPaint() {
        var root=WhaleModel.createBodyLayer().bakeRoot();
        var model=new WhaleModel(root);
        assertSame(net.minecraft.client.renderer.rendertype.RenderTypes.entityCutoutCull(WhaleRenderer.TEXTURE),model.renderType(WhaleRenderer.TEXTURE));
        var body=root.getChild("body");
        var mid=body.getChild("mid");
        var fan=mid.getChild("stock").getChild("peduncle").getChild("flukes");
        FinPlaneRigTests.flat(mid.getChild("dorsal"),0,1);
        for(String side:new String[]{"left","right"}) {
            FinPlaneRigTests.flat(body.getChild("pec_"+side),1,2);
            FinPlaneRigTests.flat(fan.getChild("fluke_"+side),1,1);
        }
    }


    @Test void calfIsHalfLengthAndCanStillReachTheSurface() {
        var root=WhaleModel.createBodyLayer().bakeRoot();
        var model=new WhaleModel(root);
        var s=new WhaleRenderState();
        s.work=Whale.Work.BLOW;
        s.up=1;
        s.phase=.04F;
        for(int i=0;i<4;i++) {
            s.isBaby=i==1||i==2;
            s.ageScale=s.isBaby?.5F:1;
            s.boundingBoxHeight=s.isBaby?1.8F:3.4F;
            model.setupAnim(s);
            var stack=new PoseStack();
            var body=root.getChild("body");
            body.translateAndRotate(stack);
            var stern=stack.last().pose().transformPosition(0,0,45/16F,new Vector3f());
            body.getChild("head").translateAndRotate(stack);
            var nose=stack.last().pose().transformPosition(0,0,-20/16F,new Vector3f());
            var crown=stack.last().pose().transformPosition(0,-6/16F,-3.6F/16,new Vector3f());
            assertEquals(s.isBaby?7:14,nose.distance(stern),.3F);
            assertTrue(1.501F-crown.y>=s.boundingBoxHeight+Whale.SURFACED-.12,"blowhole at the surface");
        }
    }

    @Test void curtainWaitsForTheTailAndLeavesOnePrintAsItSubmerges() {
        var root=WhaleModel.createBodyLayer().bakeRoot();
        var model=new WhaleModel(root);
        var stack=new PoseStack();
        var left=new Vector3f();
        var right=new Vector3f();
        for(float size:new float[]{1,.5F}) {
            var s=new WhaleRenderState();
            s.work=Whale.Work.SOUND;
            s.ageScale=size;
            s.isBaby=size<1;
            s.boundingBoxHeight=s.isBaby?1.8F:3.4F;
            s.effort=.3F;
            var watch=new WhaleThrows.Watch();
            watch.fluke=0;
            int wetTicks=0,prints=0;
            for(int tick=0;tick<=Whale.RISE_TICKS;tick++) {
                s.phase=tick/(float)Whale.RISE_TICKS;
                s.up=Math.max(0,1-.03F*tick);
                s.stroke=.093F*tick;
                model.setupAnim(s);
                model.flukeEdges(stack,left,right);
                // The rendered surface of a still source block lies 1/9 below its top.
                double water=s.boundingBoxHeight+Whale.SURFACED-1D/9;
                double height=1.501-(left.y+right.y)*.5-water;
                byte event=watch.drain(true,height,size);
                if(tick==0) {
                    assertTrue(height<0);
                    assertEquals(0,watch.fluke);
                }
                if(event==WhaleThrows.CURTAIN) {
                    assertTrue(height>.3*size);
                    wetTicks++;
                }
                if(tick==Whale.RISE_TICKS/2) {
                    assertTrue(height>3*size);
                    assertTrue((left.z+right.z)/2<5.2*size,"spray follows the curling stock");
                    assertTrue(wetTicks>0);
                }
                if(event==WhaleThrows.PRINT) {
                    assertTrue(wetTicks>0&&height<=.3*size);
                    prints++;
                }
                assertTrue(stack.isEmpty());
            }
            assertEquals(AirThrows.FLUKE_TICKS,wetTicks);
            assertEquals(1,prints);
            assertEquals(-1,watch.fluke);
        }
    }

    @Test void drySurfaceCannotProduceACurtainOrPrint() {
        var watch=new WhaleThrows.Watch();
        watch.fluke=0;
        assertEquals(WhaleThrows.NONE,watch.drain(false,100,1));
        assertEquals(WhaleThrows.CURTAIN,watch.drain(true,1,1));
        assertEquals(WhaleThrows.NONE,watch.drain(false,100,1));
        assertEquals(WhaleThrows.NONE,watch.drain(true,.1,1));
    }

    @Test void breachSprayReturnsWithTheBowingBody() {
        assertTrue(WhaleModel.breachRise(.26F)>.9F);
        assertTrue(WhaleModel.breachRise(.53F)<.05F);
        assertEquals(0,WhaleModel.breachRise(1),.001F);
    }
}
