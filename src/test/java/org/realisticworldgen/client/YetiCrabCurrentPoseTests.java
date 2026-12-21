package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class YetiCrabCurrentPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final ModelPart root=YetiCrabClusterModel.createBodyLayer().bakeRoot();
    private final YetiCrabClusterModel model=new YetiCrabClusterModel(root);
    private final YetiCrabClusterRenderState state=new YetiCrabClusterRenderState();

    private ModelPart body(int index) {
        return root.getChild("crab"+index).getChild("yaw").getChild("body");
    }

    private void pose(float flow) {
        state.negativeX=state.middle=state.positiveX=flow;
        model.setupAnim(state);
    }

    @Test void theShufflingMemberEntersTheCurrentOnItsOwnSide() {
        state.positiveX=1;
        state.negativeX=-1;
        assertEquals(.5F,state.flow(.5F),.0001F);
        assertEquals(-.5F,state.flow(-.5F),.0001F);
        assertEquals(0,state.flow(0));
        state.count=5;
        model.setupAnim(state);
        int up=0,down=0;
        for(int i=0;i<5;i++) {
            var group=root.getChild("crab"+i);
            var wrist=body(i).getChild("arm_right").getChild("fore_right");
            if(group.x>11) {
                assertTrue(wrist.xRot>=-.59F&&wrist.xRot<=-.29F);
                up++;
            }
            if(group.x< -11) {
                assertTrue(wrist.xRot<=-.85F);
                down++;
            }
        }
        assertTrue(up>0&&down>0);
    }

    @Test void forearmsStillWaveAndTheFeetStayPlanted() {
        var crab=body(0);
        var wrist=crab.getChild("arm_left").getChild("fore_left");
        var leg=crab.getChild("legs_right");
        float least=0,most=-2;
        for(int i=0;i<60;i++) {
            state.ageInTicks=i;
            pose(0);
            float roll=leg.zRot,step=leg.yRot,y=crab.y;
            pose(1);
            least=Math.min(least,wrist.xRot);
            most=Math.max(most,wrist.xRot);
            assertEquals(roll,leg.zRot);
            assertEquals(step,leg.yRot);
            assertEquals(y,crab.y);
        }
        assertTrue(most-least>.26F);
    }

    @Test void releasedCrabTumblesWithoutFollowingThePlume() {
        state.count=3;
        state.dropIndex=3;
        var falling=root.getChild("crab3");
        var fore=body(3).getChild("arm_left").getChild("fore_left");
        for(float drop:new float[]{.15F,.5F,.99F}) {
            state.drop=drop;
            pose(0);
            float height=falling.y,angle=fore.xRot;
            pose(1);
            assertTrue(falling.visible);
            assertEquals(height,falling.y);
            assertEquals(angle,fore.xRot);
        }
        state.drop=1;
        pose(-1);
        assertFalse(falling.visible);
    }

    @Test void clingingClawsStayApartInFrontOfTheRockAndWithinTheCullBox() {
        var box=YetiCrabClusterRenderer.cullingBox(0,0,0);
        state.count=5;
        for(int k=0;k<64;k++) {
            state.seed=k/8*1543;
            state.ageInTicks=k*3.35F;
            for(float flow:new float[]{0,-1,-.5F,.5F,1}) {
                pose(flow);
                root.visit(new PoseStack(),(matrix,path,index,cube)->{
                    if(!path.contains("arm_"))return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        assertTrue(p.z>-.5F,"arm through wall");
                        assertTrue(box.contains(p.x,1.5F-p.y,p.z),"claw outside renderer bounds");
                    }
                });
                for(int member=0;member<5;member++) {
                    float[] gap={2,2};
                    body(member).visit(new PoseStack(),(matrix,path,index,cube)->{
                        if(!path.contains("arm_"))return;
                        int side=path.contains("arm_right")?0:1;
                        for(var face:cube.polygons)for(var v:face.vertices()) {
                            var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                            gap[side]=Math.min(gap[side],side==0?p.x:-p.x);
                        }
                    });
                    assertTrue(gap[0]+gap[1]>0,"claws crossed");
                }
            }
        }
    }
}
