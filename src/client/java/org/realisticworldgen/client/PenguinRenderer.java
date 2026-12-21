package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.Penguin;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R362, pkg/penguin2. Draws a penguin of either species: the grown bird with its model and skin, and a CHICK with its
 *  OWN model and skin ({@link PenguinModel.Design}) -- not a small adult -- drawn from small, when it has just hatched, to
 *  near its parent's size as it grows ({@link #chickScale}). */
public final class PenguinRenderer extends AgeableMobRenderer<Penguin,PenguinRenderState,PenguinModel> {
    public static final ModelLayerLocation ADELIE=layer(PenguinModel.Design.ADELIE),EMPEROR=layer(PenguinModel.Design.EMPEROR),
            ADELIE_CHICK=layer(PenguinModel.Design.ADELIE_CHICK),EMPEROR_CHICK=layer(PenguinModel.Design.EMPEROR_CHICK);
    static ModelLayerLocation layer(PenguinModel.Design design) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,design.skin),"main");
    }
    static Identifier skin(PenguinModel.Design design) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/"+design.skin+".png");
    }
    /** How big a chick is drawn against its own model: small enough to ride an emperor's feet when it has just hatched,
     *  and ready to go not much over its own box, which is half its parent's. */
    public static final float HATCHLING=.42F,FLEDGLING=.72F;

    private final Identifier adult,young;

    private PenguinRenderer(EntityRendererProvider.Context context,PenguinModel.Design grown,PenguinModel.Design chick,float shadow) {
        super(context,new PenguinModel(context.bakeLayer(layer(grown)),grown),new PenguinModel(context.bakeLayer(layer(chick)),chick),shadow);
        adult=skin(grown);young=skin(chick);
    }
    public static PenguinRenderer adelie(EntityRendererProvider.Context context) {
        return new PenguinRenderer(context,PenguinModel.Design.ADELIE,PenguinModel.Design.ADELIE_CHICK,.40F);
    }
    public static PenguinRenderer emperor(EntityRendererProvider.Context context) {
        return new PenguinRenderer(context,PenguinModel.Design.EMPEROR,PenguinModel.Design.EMPEROR_CHICK,.50F);
    }
    @Override public Identifier getTextureLocation(PenguinRenderState state) {return state.isBaby?young:adult;}
    @Override public PenguinRenderState createRenderState() {return new PenguinRenderState();}
    @Override public void extractRenderState(Penguin entity,PenguinRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.drying=entity.dryingPhase(partialTicks);
        state.upright=Mth.lerp(partialTicks,entity.uprightO,entity.upright);
        state.belly=Mth.lerp(partialTicks,entity.bellyO,entity.belly);
        state.wet=Mth.lerp(partialTicks,entity.wetO,entity.wet);
        state.arc=Mth.lerp(partialTicks,entity.arcO,entity.arc);
        state.brood=Mth.lerp(partialTicks,entity.broodO,entity.brood);
        state.pebble=Mth.lerp(partialTicks,entity.billO,entity.bill);
        state.dive=Mth.lerp(partialTicks,entity.diveO,entity.dive);
        state.huddle=Mth.lerp(partialTicks,entity.huddleO,entity.huddle);
        state.call=Mth.lerp(partialTicks,entity.callO,entity.call);
        state.callPhase=entity.working()==Penguin.Work.CALL?entity.phase():1;
        state.hop=Mth.lerp(partialTicks,entity.hoppingO,entity.hopping);
        state.pouch=Mth.lerp(partialTicks,entity.pouchO,entity.pouched);
        state.egg=Mth.lerp(partialTicks,entity.eggO,entity.egged);
        state.beg=Mth.lerp(partialTicks,entity.begO,entity.begging);
        state.shelter=Mth.lerp(partialTicks,entity.shelterO,entity.sheltering);
        state.growth=entity.growth();
        // The stroke's phase wraps, so lerping across the wrap would flick the flippers backwards once a beat.
        state.beat=BirdAnimations.phase(entity.beatO,entity.beat,partialTicks);
        state.individual=MobAnimations.individual(entity.getUUID());
    }
    /** A chick's size, from a hatchling to a chick ready to go. Applied here, where the pose stack's origin is the
     *  bird's own feet, so a small chick still stands on the ground (see ReindeerRenderer). */
    public static float chickScale(float growth) {return Mth.lerp(Math.clamp(growth,0,1),HATCHLING,FLEDGLING);}
    @Override protected void scale(PenguinRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) {float s=chickScale(state.growth);poseStack.scale(s,s,s);}
    }
    @Override protected float getShadowRadius(PenguinRenderState state) {
        // MobRenderer already applies vanilla ageScale. Chicks use their own growth curve instead.
        if(state.isBaby)return shadowRadius*state.scale*chickScale(state.growth);
        return super.getShadowRadius(state);
    }
}
