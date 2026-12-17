package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.Heron;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R314. Draws a heron with its model ({@link HeronModel}) and its authored skin.
 *
 *  Everything the model needs is eased on the entity itself, on the client, so the strike is a curve rather than a
 *  switch and the lump runs down the neck at the rate the server is actually swallowing at. The one thing done here is
 *  the read of {@link Heron#phase()}, which is the server's own clock through the current state: a strike that ran on
 *  the client's own timer would land on a different frame from the splash. */
public final class HeronRenderer extends MobRenderer<Heron,HeronRenderState,HeronModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"heron"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/heron.png");

    public HeronRenderer(EntityRendererProvider.Context context) {
        super(context,new HeronModel(context.bakeLayer(LAYER)),.45F);
    }
    @Override public Identifier getTextureLocation(HeronRenderState state) {return TEXTURE;}
    @Override public HeronRenderState createRenderState() {return new HeronRenderState();}
    @Override public void extractRenderState(Heron entity,HeronRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.neck=Mth.lerp(partialTicks,entity.neckO,entity.neck);
        state.strike=Mth.lerp(partialTicks,entity.strikeO,entity.strike);
        state.gape=Mth.lerp(partialTicks,entity.gapeO,entity.gape);
        state.work=Mth.lerp(partialTicks,entity.turnO,entity.turn);
        state.alert=Mth.lerp(partialTicks,entity.alertO,entity.alert);
        state.fly=Mth.lerp(partialTicks,entity.flightO,entity.flight);
        state.roost=entity.working()==Heron.Work.ROOST?1:0;
        state.brood=Mth.lerp(partialTicks,entity.broodO,entity.brood);
        state.climb=entity.motion.climb(partialTicks);
        state.land=entity.motion.land(partialTicks);
        state.launch=entity.motion.launch(partialTicks);
        // A chick is a different ANIMAL to draw, not a smaller one, so the model is told rather than scaled.
        state.chick=entity.isBaby()?1:0;
        // The lump is NOT eased across the frame: it is the server's own phase, so it arrives at the crop on the tick
        // the bird finishes swallowing rather than a moment after.
        state.swallow=entity.working()==Heron.Work.SWALLOW?entity.phase():0;
        // The wingbeat's phase wraps, so lerping it across the wrap would flick the wings backwards once a beat.
        state.beat=BirdAnimations.phase(entity.beatO,entity.beat,partialTicks);
        state.individual=MobAnimations.individual(entity.getUUID());
    }

    /** BN-12. A chick is drawn at the BABY SCALE the game gives every young mob (half): the model already draws a chick's
     *  proportions; without this a hatchling stood as tall as its parent. The origin is the bird's feet, so a small chick still
     *  stands on the ground. */
    @Override protected void scale(HeronRenderState state,com.mojang.blaze3d.vertex.PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override protected float getShadowRadius(HeronRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?state.ageScale:1F);
    }
}
