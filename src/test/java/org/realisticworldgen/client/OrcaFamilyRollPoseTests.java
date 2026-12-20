package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Orca;

import static org.junit.jupiter.api.Assertions.*;

class OrcaFamilyRollPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final OrcaModel model=new OrcaModel(OrcaModel.createBodyLayer().bakeRoot());
    private final OrcaRenderState s=new OrcaRenderState();
    private final net.minecraft.client.model.geom.ModelPart body=model.root().getChild("body");

    private void pose(int side,boolean calf,float lift) {
        s.work=side>0?Orca.Work.FAMILY_LEFT:Orca.Work.FAMILY_RIGHT;
        s.familyRoll=side*lift;
        s.isBaby=calf;
        s.ageScale=calf?.5F:1;
        s.effort=1;
        model.setupAnim(s);
    }

    @Test void pairedBanksLiftTheInnerPaddleAndUnwindAlongTheSpine() {
        var mid=body.getChild("mid");
        var tail=mid.getChild("tail");
        var stock=tail.getChild("stock");
        for(boolean calf:new boolean[]{false,true}) for(int side:new int[]{-1,1}) {
            float peak=0,low=0;
            for(int i=0;i<32;i++) {
                s.stroke=i*Mth.TWO_PI/32;
                pose(side,calf,0);
                float neutral=body.zRot;
                pose(side,calf,1);
                float roll=neutral-body.zRot;
                assertEquals(calf?1.07:.86,roll*side,.001);
                assertTrue(mid.zRot*side>0&&tail.zRot*side>0&&stock.zRot*side>0);
                assertEquals(.09*roll,roll-mid.zRot-tail.zRot-stock.zRot,.001);
                peak=Math.max(peak,stock.xRot);
                low=Math.min(low,stock.xRot);
                var stack=new PoseStack();
                body.translateAndRotate(stack);
                String near=side>0?"left":"right";
                var arm=body.getChild("pec_"+near);
                arm.translateAndRotate(stack);
                arm.getChild("tip_"+near).translateAndRotate(stack);
                var tip=stack.last().pose().transformPosition(side*.25F,0,0,new Vector3f());
                assertTrue(side*tip.x>1.1*s.ageScale);
                assertTrue(1.5F-tip.y>1.1*s.ageScale);
                for(var order:new Orca.Work[]{Orca.Work.PASS,Orca.Work.HARRY,Orca.Work.LINE,Orca.Work.BLOW}) {
                    s.work=order;
                    s.familyRoll=0;
                    model.setupAnim(s);
                    float unbanked=body.zRot;
                    s.familyRoll=side;
                    model.setupAnim(s);
                    assertEquals(unbanked,body.zRot,.0001,"stale roll during "+order);
                }
            }
            assertTrue(peak-low>.2F,"tail stopped during bank");
        }
    }

    private static final class Reach {
        float near=-10,front=-10,back=10;
    }

    // Enclose each separate part over independent strokes, roll phases and the
    // allowed pitch, steering and relative headings. X is positive to our left.
    private Map<String,Reach> envelope(boolean calf,int side) {
        var ranges=new HashMap<String,Reach>();
        var vertex=new Vector3f();
        for(float yaw:calf?new float[]{-.101F,0,.101F}:new float[]{0})
            for(float turn:new float[]{-.15F,0,.15F}) for(float pitch:new float[]{-.09F,.09F})
                for(int i=0;i<24;i++) for(int j=0;j<=8;j++) {
                    s.stroke=i*Mth.TWO_PI/24;
                    s.pitch=pitch;
                    s.turn=turn;
                    pose(side,calf,j/8F);
                    var poses=new PoseStack();
                    poses.mulPose(new Matrix4f().rotationY(yaw));
                    model.root().visit(poses,(m,path,index,cube)->{
                        var r=ranges.computeIfAbsent(path+"/"+index,key->new Reach());
                        for(var face:cube.polygons) for(var v:face.vertices()) {
                            m.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),vertex);
                            r.near=Math.max(r.near,side*vertex.x);
                            r.front=Math.max(r.front,-vertex.z);
                            r.back=Math.min(r.back,-vertex.z);
                            double height=(1.5-vertex.y)/s.ageScale;
                            assertTrue(height>=-1.7&&height<=3.7,path);
                            if(yaw==0) {
                                assertTrue(Math.abs(vertex.x)<=2.6*s.ageScale,path);
                                assertTrue(vertex.z>=-3.5*s.ageScale&&vertex.z<=5.35*s.ageScale,path);
                            }
                        }
                    });
                }
        return ranges;
    }

    @Test void noOverlapAcrossTheWholeAllowedFlankAndAftRange() {
        for(int side:new int[]{-1,1}) {
            var cow=envelope(false,side);
            var calf=envelope(true,-side);
            assertTrue(cow.size()>=14&&cow.size()==calf.size());
            float reach=0;
            for(var adult:cow.values()) for(var young:calf.values())
                if(adult.front>=young.back-2.8&&adult.back<=young.front-1.1)
                    reach=Math.max(reach,adult.near+young.near);
            assertTrue(reach>2.2,"old spacing would admit contact");
            assertTrue(reach<3.15&&Orca.FLANK>=3.15,"combined reach "+reach);
        }
    }

    @Test void anInterruptedBankKeepsThePaddlesOffTheBedAndInsideTheCameraBounds() {
        s.floorDistance=0;
        for(boolean calf:new boolean[]{true,false}) for(int side:new int[]{1,-1}) for(int i=0;i<48;i++) {
            s.stroke=i*Mth.TWO_PI/48;
            s.pitch=.25F*Mth.cos(s.stroke);
            s.turn=.4F*Mth.sin(s.stroke);
            pose(side,calf,(i%9)/8F);
            var bounds=OrcaRenderer.visibleBounds(0,0,0,s.ageScale);
            var p=new Vector3f();
            model.root().visit(new PoseStack(),(m,path,index,cube)->{
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    m.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                    assertTrue(p.y<=1.501F,path);
                    assertTrue(bounds.contains(Math.hypot(p.x,p.z),1.501-p.y,0),path);
                }
            });
        }
    }
}
