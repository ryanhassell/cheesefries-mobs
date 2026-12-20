package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.DungBeetle;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R321, FR-B1. Draws the dung beetle and its ball (always there) with the model and its authored skin.
 *
 *  The SPIN is the one number here that is not a mood: it is the ball's own turn, accumulated on the animal from the
 *  distance it has actually travelled, so the ball rolls rather than spinning in place. Everything else is a state
 *  eased on the client, so nothing the model draws snaps on. */
public final class DungBeetleRenderer extends MobRenderer<DungBeetle,DungBeetleRenderState,DungBeetleModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"dung_beetle"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/dung_beetle.png");
    public DungBeetleRenderer(EntityRendererProvider.Context context) {
        super(context,new DungBeetleModel(context.bakeLayer(LAYER)),.12F);
    }
    @Override public Identifier getTextureLocation(DungBeetleRenderState state) {return TEXTURE;}
    @Override public DungBeetleRenderState createRenderState() {return new DungBeetleRenderState();}
    @Override public void extractRenderState(DungBeetle entity,DungBeetleRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,MobAnimations.individual(entity.getUUID()),entity.size(),Mth.lerp(partialTicks,entity.rollO,entity.roll),
                Mth.lerp(partialTicks,entity.spinO,entity.spin));
    }
    /** The pure half: the beetle's contract to the model's state. The ball is 1 whatever the roll, because the beetle
     *  always has it (FR-B1). */
    static void fill(DungBeetleRenderState state,float individual,float size,float rolling,float spin) {
        state.individual=individual;
        state.size=size;
        state.ball=1F;
        state.rolling=Math.clamp(rolling,0F,1F);
        state.spin=spin;
    }
}
