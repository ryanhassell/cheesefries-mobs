package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.HermitCrab;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R316. Draws a hermit crab with its model ({@link HermitCrabModel}) and its authored skin.
 *
 *  The one thing that belongs here rather than in the model is SIZE. A hermit crab's shell is scaled by the model, but
 *  the ANIMAL grows too, and a crab that has traded its way up a beach's shells should be visibly the bigger animal --
 *  so the whole render is scaled with the body, a fifth again from the newly settled to the beach's best. That is what
 *  R316's "a beach where shells are scattered carries bigger crabs" looks like from ten blocks away. */
public final class HermitCrabRenderer extends MobRenderer<HermitCrab,HermitCrabRenderState,HermitCrabModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"hermit_crab"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/hermit_crab.png");
    /** What the whole animal is scaled by at the smallest size and at the biggest. */
    static final float SMALL=.82F,LARGE=1.18F;

    public HermitCrabRenderer(EntityRendererProvider.Context context) {
        super(context,new HermitCrabModel(context.bakeLayer(LAYER)),.3F);
    }
    @Override public Identifier getTextureLocation(HermitCrabRenderState state) {return TEXTURE;}
    @Override public HermitCrabRenderState createRenderState() {return new HermitCrabRenderState();}
    @Override public void extractRenderState(HermitCrab entity,HermitCrabRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        byte shell=entity.shell(),body=entity.body();
        state.shell=shell==HermitCrab.NAKED?0:shell/(float)HermitCrab.BIGGEST;
        // Not a flag: how far past its shell the animal has grown, so a crab one size over rides a little proud of it
        // and one three sizes over cannot get in at all.
        state.outgrown=shell==HermitCrab.NAKED?0:Math.clamp((body-shell)/2F,0,1);
        state.hide=Mth.lerp(partialTicks,entity.hideO,entity.hide);
        state.bare=Mth.lerp(partialTicks,entity.bareO,entity.bare);
        state.reach=Mth.lerp(partialTicks,entity.reachO,entity.reach);
        state.individual=MobAnimations.individual(entity.getUUID());
        state.scale=Mth.lerp(body/(float)HermitCrab.BIGGEST,SMALL,LARGE);
    }
}
