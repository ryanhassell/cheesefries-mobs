package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Mudskipper;

/** SMALL FAUNA 2.11 (SF-30). Draws a mudskipper with the picked look ({@link MudskipperModel}, look E) in its one skin,
 *  {@code textures/entity/mudskipper/mudskipper.png} (64 x 32). The renderer copies the animal's render contract (the eased public
 *  floats and counters of {@link Mudskipper}) into a {@link MudskipperRenderState} and nothing else; the pure part is {@link #fill},
 *  so the mapping is tested without an entity. Scale 1.0 (the model is 13.5 units, .84 of a block, long at rest), shadow .25.
 *
 *  The mapping: the walk is the entity's crutch phase and speed; a show is a progress through its run ({@link #progress}); the
 *  skip's progress is its time in the air against the time the skip is expected to take, then the landing; the male's display
 *  hides the skip (the leap is part of the display). */
public final class MudskipperRenderer extends MobRenderer<Mudskipper,MudskipperRenderState,MudskipperModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"mudskipper"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/mudskipper/mudskipper.png");
    static final float SHADOW=.25F;

    public MudskipperRenderer(EntityRendererProvider.Context context) {
        super(context,new MudskipperModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** Progress 0..1 (just under 1) through a show that has run {@code ticks} whole ticks of {@code total}, or -1 when it is not on. */
    public static float progress(int ticks,float partial,int total) {
        return ticks<=0?-1F:Math.clamp((ticks+partial)/total,0F,.999F);
    }
    /** The skip's progress: the air takes the first .78 of the show; the landing the last .2; -1 on the mud. */
    public static float hopProgress(int airTicks,int total,int landLeft,float partial,int landTicks) {
        if(airTicks>0) return .78F*Math.clamp((airTicks+partial)/Math.max(1,total),0F,1F);
        if(landLeft>0) return .78F+.2F*(1F-Math.clamp((landLeft-partial)/landTicks,0F,1F));
        return -1F;
    }
    /** A phase 0..1 eased between two ticks along the shorter way round. */
    public static float lerpPhase(float last,float now,float partial) {
        float d=((now-last+1.5F)%1F+1F)%1F-.5F;
        return ((last+d*partial)%1F+1F)%1F;
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(MudskipperRenderState state,float crutch,float walkSpeed,boolean onGround,float hop,float display,float peck,
                            float slide,float flee,float swim,float beat,float moist,float individual) {
        state.walkAnimationPos=crutch;
        state.walkAnimationSpeed=onGround&&!state.isInWater?Math.clamp(walkSpeed,0F,1F):0F;
        state.display=display;
        state.hop=display>=0?-1F:hop;
        state.peck=peck;state.slide=slide;state.bask=-1F;state.bathDip=0;
        state.flee=flee;state.swim=swim;state.beat=beat;state.moist=moist;state.individual=individual;
    }

    @Override public Identifier getTextureLocation(MudskipperRenderState state) {return TEXTURE;}
    @Override public MudskipperRenderState createRenderState() {return new MudskipperRenderState();}
    @Override public void extractRenderState(Mudskipper entity,MudskipperRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,lerpPhase(entity.crutchO,entity.crutch,partialTicks),Math.clamp(Mth.lerp(partialTicks,entity.swimEO,entity.swimE)*2.5F,0F,1F),
                entity.onGround(),
                hopProgress(entity.airT,entity.hopTotal,entity.landLeft,partialTicks,Mudskipper.LAND_TICKS),
                progress(entity.displayT,partialTicks,MudskipperModel.DISPLAY_TICKS),
                progress(entity.peckT,partialTicks,MudskipperModel.PECK_TICKS),
                progress(entity.slideT,partialTicks,Mudskipper.SLIDE_TICKS),
                Mth.lerp(partialTicks,entity.fleeO,entity.flee),Mth.lerp(partialTicks,entity.swimEO,entity.swimE),
                Mth.lerp(partialTicks,entity.beatO,entity.beat),entity.moist(),MobAnimations.individual(entity.getUUID()));
        state.bathDip=entity.bathDip(partialTicks);
    }
}
