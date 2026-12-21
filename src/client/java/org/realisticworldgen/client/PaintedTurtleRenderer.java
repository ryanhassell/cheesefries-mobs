package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.PaintedTurtle;

/** SMALL FAUNA 2.19 (SF-28). Draws a painted turtle with the picked look ({@link PaintedTurtleModel}, look B) in its one skin,
 *  {@code textures/entity/painted_turtle/painted_turtle.png} (64 x 32). The renderer copies the animal's render contract (the eased
 *  public floats of {@link PaintedTurtle}) into a {@link PaintedTurtleRenderState} and nothing else; the pure part is {@link #fill},
 *  so the mapping is tested without an entity. Scale 1.0 (the shell is 10 units, .63 of a block, long), shadow .3.
 *
 *  The mapping: the walk is vanilla's walk position and speed; {@code bask} (legs out, neck long, belly down), {@code slide}
 *  (the push off the log) and {@code neck} are the entity's own eased floats; swimming is the entity's eased in-water weight. */
public final class PaintedTurtleRenderer extends MobRenderer<PaintedTurtle,PaintedTurtleRenderState,PaintedTurtleModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"painted_turtle"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/painted_turtle/painted_turtle.png");
    static final float SHADOW=.3F;

    public PaintedTurtleRenderer(EntityRendererProvider.Context context) {
        super(context,new PaintedTurtleModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(PaintedTurtleRenderState state,float bask,float slide,float swim,float neck,float individual) {
        state.bask=Math.clamp(bask,0F,1F);state.slide=Math.clamp(slide,0F,1F);
        state.swim=Math.clamp(swim,0F,1F);state.neck=Math.clamp(neck,0F,1F);
        state.individual=individual;
        state.tug=0;
    }

    @Override public Identifier getTextureLocation(PaintedTurtleRenderState state) {return TEXTURE;}
    @Override public PaintedTurtleRenderState createRenderState() {return new PaintedTurtleRenderState();}
    @Override public void extractRenderState(PaintedTurtle entity,PaintedTurtleRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,Mth.lerp(partialTicks,entity.baskO,entity.bask),Mth.lerp(partialTicks,entity.slideO,entity.slide),
                Mth.lerp(partialTicks,entity.swimEO,entity.swimE),Mth.lerp(partialTicks,entity.neckO,entity.neck),
                MobAnimations.individual(entity.getUUID()));
        state.tug=Mth.lerp(partialTicks,entity.tugO,entity.tug);
    }
}
