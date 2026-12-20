package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.DartFrog;

/** SMALL FAUNA 2.30 (SF2-60). Draws a poison dart frog with the picked look ({@link DartFrogModel}, look B r2) in the skin of its
 *  MORPH: strawberry, azureus, golden, green-black or yellow-banded, five 32 x 16 skins of one layout under
 *  {@code textures/entity/poison_dart_frog/}. The renderer copies the animal's render contract (the eased public floats of
 *  {@link DartFrog}) into a {@link DartFrogRenderState} and nothing else; the pure part is {@link #fill}, so the mapping is tested
 *  without an entity. Scale 1.0 (the model is five units, .31 of a block, long; the hitbox is .25 x .22), shadow .08.
 *
 *  The mapping: the hop is the entity's flight phase eased between ticks (a landing snaps to rest: the phase is clamped to 1 in the
 *  air and 0 on the ground, so it is never eased back down); the call pulse and the tongue flick are the synced values; the calling
 *  posture ({@code callHold}) is the entity's own eased envelope over the pulses, so the head stays up between them. */
public final class DartFrogRenderer extends MobRenderer<DartFrog,DartFrogRenderState,DartFrogModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"dart_frog"),"main");
    /** The morph skins in {@link DartFrog.Variant} order. */
    public static final String[] SKINS={"strawberry","azureus","golden","green_black","yellow_banded"};
    static final float SHADOW=.08F;

    public DartFrogRenderer(EntityRendererProvider.Context context) {
        super(context,new DartFrogModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The skin of a morph (a bad id draws the strawberry, the first). */
    public static Identifier texture(int variant) {
        String name=SKINS[Math.clamp(variant,0,SKINS.length-1)];
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/poison_dart_frog/poison_dart_frog_"+name+".png");
    }

    /** The hop phase eased between two ticks: only while it is rising through the air. On the ground, and on the tick it lands
     *  (the phase goes from nearly 1 to 0), the frog is at rest. */
    public static float easeHop(float last,float now,float partial) {
        return now<=0F?0F:Mth.lerp(partial,last,now);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(DartFrogRenderState state,float hop,float call,float callHold,float tongue,int tadpoles,
                            float individual,int variant) {
        state.hop=Math.clamp(hop,0F,1F);
        state.call=Math.clamp(call,0F,1F);
        state.callHold=Math.clamp(callHold,0F,1F);
        state.tongue=Math.clamp(tongue,0F,1F);
        state.tadpoles=Math.clamp(tadpoles,0,DartFrog.CARRY_MOST);
        state.individual=individual;
        state.variant=Math.clamp(variant,0,SKINS.length-1);
    }

    @Override public Identifier getTextureLocation(DartFrogRenderState state) {return texture(state.variant);}
    @Override public DartFrogRenderState createRenderState() {return new DartFrogRenderState();}
    @Override public void extractRenderState(DartFrog entity,DartFrogRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,easeHop(entity.hopO(),entity.hop(),partialTicks),entity.call(),
                Mth.lerp(partialTicks,entity.callHoldO(),entity.callHold()),entity.tongue(),entity.tadpoles(),
                entity.individual(),entity.variant());
    }
}
