package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.GarterSnake;

/** SMALL FAUNA 2.8 (SF2-51). Draws a garter snake with the picked look B ({@link GarterSnakeModel}) in its one skin,
 *  {@code textures/entity/garter_snake/garter_snake.png} (64 x 32), at scale 1.0, shadow .15. The renderer copies the animal's render
 *  contract ({@link GarterSnake#swim()}, {@link GarterSnake#wave()} eased across the wrap, {@link GarterSnake#coil()},
 *  {@link GarterSnake#tongue()}, {@link GarterSnake#thrash()}, {@link GarterSnake#strike()}) into a {@link GarterSnakeRenderState}; the
 *  pure part is {@link #fill}. */
public final class GarterSnakeRenderer extends MobRenderer<GarterSnake,GarterSnakeRenderState,GarterSnakeModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"garter_snake"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/garter_snake/garter_snake.png");
    static final float SHADOW=.15F;

    public GarterSnakeRenderer(EntityRendererProvider.Context context) {
        super(context,new GarterSnakeModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(GarterSnakeRenderState state,float swim,boolean inWater,float wave,float coil,float tongue,float thrash,
                            float strike,float individual) {
        state.speed=swim;state.inWater=inWater;state.wave=wave;state.coil=coil;state.tongue=tongue;state.thrash=thrash;
        state.strike=strike;state.individual=individual;
        state.lift=Mth.clamp(tongue*2.5F,0F,1F);
    }

    @Override public Identifier getTextureLocation(GarterSnakeRenderState state) {return TEXTURE;}
    @Override public GarterSnakeRenderState createRenderState() {return new GarterSnakeRenderState();}
    @Override public void extractRenderState(GarterSnake entity,GarterSnakeRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.swim(),entity.inWater(),NewtRenderer.lerpPhase(entity.waveO(),entity.wave(),partialTicks),entity.coil(),
                entity.tongue(),entity.thrash(),entity.strike(),MobAnimations.individual(entity.getUUID()));
    }
}
