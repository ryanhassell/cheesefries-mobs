package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.FlyingFish;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R348. Draws a flying fish with its model ({@link FlyingFishModel}) and its authored skin. Two rotations the model itself
 *  cannot carry are put on here: the pitch, so a fish leaves the water nose-up and comes back in nose-down along its own
 *  velocity instead of skating through the air flat; and the roll, which lays it on its side once it is flopping in the
 *  bilge of the boat that drew it. */
public final class FlyingFishRenderer extends MobRenderer<FlyingFish,FlyingFishRenderState,FlyingFishModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"flying_fish"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/flying_fish.png");

    public FlyingFishRenderer(EntityRendererProvider.Context context) {
        super(context,new FlyingFishModel(context.bakeLayer(LAYER)),.3F);
    }
    @Override public Identifier getTextureLocation(FlyingFishRenderState state) {return TEXTURE;}
    @Override public FlyingFishRenderState createRenderState() {return new FlyingFishRenderState();}
    @Override public void extractRenderState(FlyingFish entity,FlyingFishRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.glide=Mth.lerp(partialTicks,entity.glideO,entity.glide);
        state.scull=Mth.lerp(partialTicks,entity.scullO,entity.scull);
        state.flop=Mth.lerp(partialTicks,entity.flopO,entity.flop);
        state.individual=(entity.getUUID().getMostSignificantBits()>>>40)/(float)(1<<24);
    }
    @Override protected void setupRotations(FlyingFishRenderState state,PoseStack pose,float bodyRot,float scale) {
        super.setupRotations(state,pose,bodyRot,scale);
        tilt(state,pose);
    }
    static void tilt(FlyingFishRenderState state,PoseStack pose) {
        // The mesh faces -Z. A rising fish has negative entity pitch.
        pose.rotateDegrees(Axis.XP,-state.xRot);
        if(state.flop>0) pose.rotateDegrees(Axis.ZP,state.flop*78);
    }
}
