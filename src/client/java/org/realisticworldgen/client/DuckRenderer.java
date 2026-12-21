package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.Duck;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R391. Draws a duck with its model ({@link DuckModel}) and one of its two authored skins: a raft of mallards on a
 *  pothole is drakes and hens together, and a player tells them apart at forty blocks by the drake's green head. Which
 *  one a bird is comes from its own UUID, so it never changes and needs nothing synced. */
public final class DuckRenderer extends MobRenderer<Duck,DuckRenderState,DuckModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"duck"),"main");
    static final Identifier DRAKE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/duck_drake.png");
    static final Identifier HEN=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/duck_hen.png");

    public DuckRenderer(EntityRendererProvider.Context context) {
        super(context,new DuckModel(context.bakeLayer(LAYER)),.25F);
    }
    @Override public Identifier getTextureLocation(DuckRenderState state) {return state.drake?DRAKE:HEN;}
    @Override public DuckRenderState createRenderState() {return new DuckRenderState();}
    @Override public void extractRenderState(Duck entity,DuckRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.tip=Mth.lerp(partialTicks,entity.tipO,entity.tip);
        state.peck=Mth.lerp(partialTicks,entity.peckO,entity.peck);
        state.pump=Mth.lerp(partialTicks,entity.pumpO,entity.pump);
        state.pumpTime=state.pump>0?pumpTime(entity.level().getGameTime(),partialTicks,entity.answering):0;
        state.fly=Mth.lerp(partialTicks,entity.flightO,entity.flight);
        state.brood=Mth.lerp(partialTicks,entity.broodO,entity.brood);
        state.beat=BirdAnimations.phase(entity.beatO,entity.beat,partialTicks);
        state.floating=entity.isInWater()?1:0;
        state.individual=MobAnimations.individual(entity.getUUID());
        state.drake=(entity.getUUID().getLeastSignificantBits()&1L)==0;
        state.launch=entity.motion.launch(partialTicks);
        state.climb=entity.motion.climb(partialTicks);
        state.land=entity.motion.land(partialTicks);
    }

    static float pumpTime(long time,float partial,boolean answer) {
        return Math.floorMod(time-(answer?5:0),40)+partial;
    }

    /** BN-12. A chick is drawn at the BABY SCALE the game gives every young mob (half): the model already draws a chick's
     *  proportions; without this a hatchling stood as tall as its parent. The origin is the bird's feet, so a small chick still
     *  stands on the ground. */
    @Override protected void scale(DuckRenderState state,com.mojang.blaze3d.vertex.PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(state.ageScale,state.ageScale,state.ageScale);
    }
}
