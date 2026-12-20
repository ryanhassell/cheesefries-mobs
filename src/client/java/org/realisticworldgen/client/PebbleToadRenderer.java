package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.PebbleToad;

/** SMALL FAUNA 2.32 (SF2-37 look A r2, installed by SF3 install card SF2-60). Draws a pebble toad with the picked look
 *  ({@link PebbleToadModel}): scale 1.0 (the model is 4 units, a quarter of a block, long; the hitbox is .2 x .19), shadow .06. The
 *  renderer copies the animal's render contract (the eased public floats of {@link PebbleToad}) into a {@link PebbleToadRenderState}
 *  and nothing else; the pure part is {@link #fill}, so the mapping is tested without an entity.
 *
 *  The mapping: the ball is the synced 0..1; the roll is the entity's rolled degrees eased over the wrap; the peep is the synced 0..1
 *  through one call; the walk is the DISTANCE the toad has walked (in model units), so a planted foot stays planted at any speed,
 *  and its speed is the entity's own 0..1 walk. */
public final class PebbleToadRenderer extends MobRenderer<PebbleToad,PebbleToadRenderState,PebbleToadModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"pebble_toad"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/pebble_toad/pebble_toad.png");
    static final float SHADOW=.06F;
    /** A walk this fast (the entity's 0..1) already drives the legs in full: a plod is slow, and the drive must not be timid. */
    static final float DRIVE_PER_WALK=5F;

    public PebbleToadRenderer(EntityRendererProvider.Context context) {
        super(context,new PebbleToadModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. {@code gaitBlocks} is the distance walked in blocks. */
    public static void fill(PebbleToadRenderState state,float ball,float rollDegrees,float peep,float individual,float gaitBlocks,float walk) {
        state.ball=Math.clamp(ball,0F,1F);
        state.roll=rollDegrees*Mth.DEG_TO_RAD;
        state.peep=Math.clamp(peep,0F,1F);
        state.individual=individual;
        state.hop=0F;
        state.walkAnimationPos=gaitBlocks*16F;
        state.walkAnimationSpeed=Math.clamp(walk*DRIVE_PER_WALK,0F,1F);
    }

    @Override public Identifier getTextureLocation(PebbleToadRenderState state) {return TEXTURE;}
    @Override public PebbleToadRenderState createRenderState() {return new PebbleToadRenderState();}
    @Override public void extractRenderState(PebbleToad toad,PebbleToadRenderState state,float partialTicks) {
        super.extractRenderState(toad,state,partialTicks);
        fill(state,toad.ball(),Mth.rotLerp(partialTicks,toad.rollO(),toad.roll()),toad.peep(),toad.individual(),
                Mth.lerp(partialTicks,toad.gaitO(),toad.gait()),Mth.lerp(partialTicks,toad.walkO(),toad.walk()));
    }
}
