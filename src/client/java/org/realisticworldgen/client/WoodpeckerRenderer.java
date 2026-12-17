package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.Woodpecker;

/** R307. Draws a woodpecker with its model ({@link WoodpeckerModel}) and its authored skin. */
public final class WoodpeckerRenderer extends MobRenderer<Woodpecker,WoodpeckerRenderState,WoodpeckerModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"woodpecker"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/woodpecker.png");

    public WoodpeckerRenderer(EntityRendererProvider.Context context) {
        super(context,new WoodpeckerModel(context.bakeLayer(LAYER)),.22F);
    }
    @Override public Identifier getTextureLocation(WoodpeckerRenderState state) {return TEXTURE;}
    @Override public WoodpeckerRenderState createRenderState() {return new WoodpeckerRenderState();}
    @Override public void extractRenderState(Woodpecker entity,WoodpeckerRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.clung=Mth.lerp(partialTicks,entity.clingO,entity.clung);
        state.fly=Mth.lerp(partialTicks,entity.flyO,entity.fly);
        state.hole=Mth.lerp(partialTicks,entity.holeO,entity.hole);
        state.drum=Mth.lerp(partialTicks,entity.drumO,entity.drum);
        state.peck=Mth.lerp(partialTicks,entity.peckO,entity.peck);
        state.hop=Mth.lerp(partialTicks,entity.hopO,entity.hop);
        state.grub=Mth.lerp(partialTicks,entity.grubO,entity.grub);
        // The cycles wrap, so lerping across the wrap would flick the wings or the head backwards once a cycle.
        state.beat=BirdAnimations.phase(entity.beatO,entity.beat,partialTicks);
        state.strike=Math.abs(entity.strike-entity.strikeO)>.5F?entity.strike:Mth.lerp(partialTicks,entity.strikeO,entity.strike);
        state.chick=entity.isBaby()?1:0;
        state.beg=entity.isBaby()&&entity.working()==Woodpecker.Work.HOLE?entity.phase():0;
        state.individual=MobAnimations.individual(entity.getUUID());
        state.launch=entity.motion.launch(partialTicks);
        // No shadow on the bark: a shadow is cast on the ground under an animal, and a bird on a trunk is not over it.
        if(state.clung>.5F||state.hole>.5F) state.shadowRadius=0;
    }

    /** BN-12. A chick is drawn at the BABY SCALE the game gives every young mob (half): the model already draws a chick's
     *  proportions; without this a hatchling stood as tall as its parent. The origin is the bird's feet, so a small chick still
     *  stands on the ground. */
    @Override protected void scale(WoodpeckerRenderState state,com.mojang.blaze3d.vertex.PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override protected float getShadowRadius(WoodpeckerRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?state.ageScale:1F);
    }
}
