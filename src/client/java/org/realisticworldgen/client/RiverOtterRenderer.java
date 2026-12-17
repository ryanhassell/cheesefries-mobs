package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.RiverOtter;

/** R365. Draws a river otter with its model ({@link RiverOtterModel}) and its authored skin.
 *
 *  As with the beaver, nothing is rotated on the pose stack: the slide's own pitch and drop are the BODY's, about the
 *  body's own pivot, so the animal lies on the chute instead of being swung through it. */
public final class RiverOtterRenderer extends MobRenderer<RiverOtter,RiverOtterRenderState,RiverOtterModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"river_otter"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/river_otter.png");

    public RiverOtterRenderer(EntityRendererProvider.Context context) {
        super(context,new RiverOtterModel(context.bakeLayer(LAYER)),.45F);
        // OT-5: what the otter has killed is the REAL item in its main hand (the server puts it there), drawn crosswise in
        // its jaws. The pup holds it at the same point; the layer scales a baby by .6.
        addLayer(new HeldMeat.Layer<>(this,RiverOtterModel::toMouth,HeldMeat.OTTER,HeldMeat.OTTER_PUP));
    }
    @Override public Identifier getTextureLocation(RiverOtterRenderState state) {return TEXTURE;}
    @Override public RiverOtterRenderState createRenderState() {return new RiverOtterRenderState();}
    @Override public void extractRenderState(RiverOtter entity,RiverOtterRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.doing=entity.doing();
        state.phase=entity.phase();
        state.swim=Mth.lerp(partialTicks,entity.swimO,entity.swim);
        state.slide=Mth.lerp(partialTicks,entity.slideO,entity.slide);
        state.chase=Mth.lerp(partialTicks,entity.chaseO,entity.chase);
        HeldMeat.extract(entity,state);
        state.surfaced=surfaced(entity);
        state.individual=(entity.getUUID().getMostSignificantBits()>>>40)/(float)(1<<24);
    }

    /** How far the otter's eyes are out of the water, as {@link RiverOtterRenderState#surfaced} (1 in water with the eyes
     *  out, 0 under it or ashore). The eye's depth below the surface comes from the fluid height over its feet; it eases
     *  from 1 to 0 over {@link #EASE} blocks of depth. */
    static final float EASE=.3F;
    static float surfaced(RiverOtter otter) {
        if(!otter.isInWater()) return 0;
        if(!otter.isUnderWater()) return 1;
        return surfacedFor((float)otter.getFluidHeight(FluidTags.WATER)-otter.getEyeHeight());
    }
    /** The pure part: the eye's depth below the surface (zero or less is out of the water). */
    static float surfacedFor(float eyeDepth) {return Mth.clamp(1-eyeDepth/EASE,0,1);}
}
