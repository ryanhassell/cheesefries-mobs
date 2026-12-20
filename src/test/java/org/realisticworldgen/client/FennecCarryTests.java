package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FennecCarryTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static FennecRenderer renderer() {
        return new FennecRenderer(new EntityRendererProvider.Context(null,null,null,null,null,null,null,null,null,null,null) {
            @Override public ModelPart bakeLayer(ModelLayerLocation location) {
                assertEquals(FennecRenderer.LAYER,location);
                return FennecModel.createBodyLayer().bakeRoot();
            }
        });
    }

    // Capture the real renderer's two submissions before they reach the GPU.
    private static final class Capture extends SubmitNodeStorage {
        final PoseStack modelPose=new PoseStack();
        final Matrix4f itemPose=new Matrix4f();
        int items;

        @Override public <S> void submitModel(Model<? super S> model,S state,PoseStack pose,RenderType type,int light,
                                              int overlay,int color,UvMapping uv,int outline) {
            modelPose.last().mulPose(pose.last().pose());
        }
        @Override public void submitItem(PoseStack pose,ItemDisplayContext context,int light,int overlay,int outline,
                                         int[] tints,ItemQuads quads,ItemStackRenderState.FoilType foil) {
            items++;
            itemPose.set(pose.last().pose());
            assertEquals(0xC00080,light);
            assertEquals(OverlayTexture.NO_OVERLAY,overlay);
            assertEquals(0xFF337722,outline);
        }
    }

    @Test void itemFollowsTheLowerLipAcrossPosesAndDisappearsWhenDropped() {
        var renderer=renderer();
        var state=renderer.createRenderState();
        state.lightCoords=0xC00080;
        state.outlineColor=0xFF337722;
        // The vanilla generated item model's GROUND transform.
        state.heldItem.newLayer().setItemTransform(new ItemTransform(new Vector3f(),new Vector3f(0,2F/16F,0),new Vector3f(.5F)));
        // Idle, trot, sit, sleep at a den, crouch, spring, dive, dig and normal sleep.
        for(boolean kit:new boolean[]{false,true}) for(int i=0;i<9;i++) {
            state.isBaby=kit;
            state.bodyRot=23F;
            state.ageInTicks=i*12.4F;
            state.walkAnimationPos=i*2.4F;
            state.walkAnimationSpeed=i==1?1F:0F;
            state.yRot=i%2==0?60F:-60F;
            state.xRot=i%2==0?-25F:32F;
            FennecRenderer.fill(state,i==2,i==3||i==8,i==4,.8F,i==5||i==6,false,i!=5&&i!=6,
                    i==5?.55:-.45,i==7?1F:0F,0,i==3,.39F);
            var poses=new PoseStack();
            poses.translate(.25F,.75F,.5F); // Include an external offset, as for a passenger.
            var before=new Matrix4f(poses.last().pose());
            var capture=new Capture();
            renderer.submit(state,poses,capture,null);
            assertEquals(before,poses.last().pose());
            assertEquals(1,capture.items);

            var lip=new Vector3f();
            var alongSnout=new Vector3f();
            renderer.getModel().root().visit(capture.modelPose,(pose,path,index,cube)->{
                if(path.endsWith("/snout")) {
                    lip.set((cube.minX+cube.maxX)/2,cube.maxY,cube.minZ).div(16F);
                    pose.pose().transformPosition(lip);
                    pose.pose().transformDirection(alongSnout.set(0,0,.5F));
                }
            });
            var center=capture.itemPose.transformPosition(new Vector3f(.5F));
            var itemAxis=capture.itemPose.transformDirection(new Vector3f(0,1,0));
            assertEquals(0,center.distance(lip),1e-5,"kit="+kit+", pose="+i);
            assertEquals(0,itemAxis.distance(alongSnout),1e-5,"kit="+kit+", pose="+i);
        }
        state.heldItem.clear();
        var empty=new Capture();
        renderer.submit(state,new PoseStack(),empty,null);
        assertEquals(0,empty.items);
    }
}
