package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Hedgehog;

/** SMALL FAUNA 2.5 (SF2-50). Draws a hedgehog with the picked look A ({@link HedgehogModel}) in its one skin,
 *  {@code textures/entity/hedgehog/hedgehog.png} (64 x 32), at scale 1.0, shadow .15. The renderer copies the animal's render contract
 *  ({@link Hedgehog#ball()}, {@link Hedgehog#snout()}, the inherited walk position) into a {@link HedgehogRenderState} and nothing
 *  else; the pure part is {@link #fill}. The PEEK (the head pushed out of the ball) is the hold at ball {@link Hedgehog#PEEK}: a
 *  narrow window round it, so a roll that only passes through it shows the head for a tick at most. */
public final class HedgehogRenderer extends MobRenderer<Hedgehog,HedgehogRenderState,HedgehogModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"hedgehog"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/hedgehog/hedgehog.png");
    static final float SHADOW=.15F;

    public HedgehogRenderer(EntityRendererProvider.Context context) {
        super(context,new HedgehogModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(HedgehogRenderState state,float ball,float snout,float individual) {
        state.ball=ball;
        state.peek=Mth.clamp(1F-Math.abs(ball-Hedgehog.PEEK)/.05F,0F,1F);
        state.snout=snout;
        state.individual=individual;
    }

    @Override public Identifier getTextureLocation(HedgehogRenderState state) {return TEXTURE;}
    @Override public HedgehogRenderState createRenderState() {return new HedgehogRenderState();}
    @Override public void extractRenderState(Hedgehog entity,HedgehogRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.ball(),entity.snout(),MobAnimations.individual(entity.getUUID()));
    }
}
