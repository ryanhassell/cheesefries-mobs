package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Eel;

/** SMALL FAUNA 2.12 (SF-26). Draws an eel with the picked look ({@link EelModel}): the dry skin in the water, the WET skin while it
 *  crosses land. One 32 x 32 sheet per skin (the sheet must be a power of two; the drawn rows are the first 20) under {@code textures/entity/eel/}. Size is 1.0 (the model is the animal's whole 22 texels;
 *  no individual spread), shadow .2.
 *
 *  The renderer copies the animal's render contract (the eased public floats of {@link Eel} and its getters) into an
 *  {@link EelRenderState} and nothing else; the pure part is {@link #fill}, so the mapping is tested without an entity. */
public final class EelRenderer extends MobRenderer<Eel,EelRenderState,EelModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"eel"),"main");
    static final float SHADOW=.2F;
    static final Identifier DRY=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/eel/eel.png"),
            WET=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/eel/eel_wet.png");
    /** Blocks a tick: the lunge runs at .30, the fastest swim (a flight) at .12; the jaw gapes between the two. */
    static final float LUNGE_FROM=.17F,LUNGE_FULL=.27F;

    public EelRenderer(EntityRendererProvider.Context context) {
        super(context,new EelModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The wet skin once it is mostly out of the water. */
    public static Identifier texture(float land) {return land>.5F?WET:DRY;}
    /** The jaw's gape from the eel's speed (blocks a tick) while it hunts: the snap goal's lunge is the only thing that moves a roaming eel that fast. */
    public static float snapOf(boolean roaming,float speed) {
        return roaming?Math.clamp((speed-LUNGE_FROM)/(LUNGE_FULL-LUNGE_FROM),0F,1F):0F;
    }
    /** The whole mapping from the animal's contract to the model's state, pure. {@code wave} is the sine phase in radians. */
    public static void fill(EelRenderState state,float individual,float wave,float effort,float buried,float land,float snap) {
        state.individual=individual;
        state.swim=Mth.positiveModulo(wave/Mth.TWO_PI,1F);
        state.effort=effort;state.buried=buried;state.land=land;state.snap=snap;
    }

    @Override public Identifier getTextureLocation(EelRenderState state) {return texture(state.land);}
    @Override public EelRenderState createRenderState() {return new EelRenderState();}
    @Override public void extractRenderState(Eel entity,EelRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        float speed=(float)Math.sqrt(entity.distanceToSqr(entity.xo,entity.yo,entity.zo));
        fill(state,entity.individual(),entity.wave(partialTicks),entity.swim(),entity.buried(partialTicks),entity.land(partialTicks),
                snapOf(entity.mode()==Eel.Mode.ROAM,speed));
    }
}
