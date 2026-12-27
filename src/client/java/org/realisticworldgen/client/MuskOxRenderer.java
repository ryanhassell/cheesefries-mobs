package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.MuskOx;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R298, GOLD PASS. Draws a musk ox with its model ({@link MuskOxModel}) and its typed skin.
 *
 *  An ageable renderer with two baked layers: the calf has its OWN mesh and its own skin (it was the adult drawn at
 *  .55, a miniature horned bull). The calf's layer stands on the ground by its own numbers ({@link MuskOxModel#CALF}),
 *  so no pose-stack scale is applied. */
public final class MuskOxRenderer extends AgeableMobRenderer<MuskOx,MuskOxRenderState,MuskOxModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"musk_ox"),"main");
    public static final ModelLayerLocation CALF_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"musk_ox"),"calf");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/musk_ox.png"),
            CALF_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/musk_ox_calf.png");
    /** The calf's shadow against the adult's. */
    public static final float CALF=.55F;

    public MuskOxRenderer(EntityRendererProvider.Context context) {
        super(context,new MuskOxModel(context.bakeLayer(LAYER),false),new MuskOxModel(context.bakeLayer(CALF_LAYER),true),.95F);
    }
    @Override public Identifier getTextureLocation(MuskOxRenderState state) {return state.isBaby?CALF_TEXTURE:TEXTURE;}
    @Override public MuskOxRenderState createRenderState() {return new MuskOxRenderState();}
    @Override public void extractRenderState(MuskOx entity,MuskOxRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        // The ring and the graze are eased on the entity, on the client, so the head comes down over a second rather
        // than snapping down on the tick the server changed its mind.
        state.ring=Mth.lerp(partialTicks,entity.ringO,entity.ring);
        state.graze=Mth.lerp(partialTicks,entity.grazeO,entity.graze);
        state.charge=Mth.lerp(partialTicks,entity.rushO,entity.rush);
        state.releasing=entity.browseO>entity.browse||entity.lickO>entity.lick;
        state.browse=Mth.lerp(partialTicks,entity.browseO,entity.browse);
        state.lick=Mth.lerp(partialTicks,entity.lickO,entity.lick);
        state.saltLayers=entity.saltLayers;
        state.individual=MobAnimations.individual(entity.getUUID());
    }
    @Override protected float getShadowRadius(MuskOxRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?CALF:1);
    }
}
