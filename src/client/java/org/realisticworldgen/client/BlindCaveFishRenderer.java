package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.BlindCaveFish;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R291. Draws a blind cave fish with its model and its authored skin. The two moods arrive eased from the entity
 *  rather than as flags, so nothing the model draws ever snaps on. */
public final class BlindCaveFishRenderer extends MobRenderer<BlindCaveFish,BlindCaveFishRenderState,BlindCaveFishModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"blind_cave_fish"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/blind_cave_fish.png");
    public BlindCaveFishRenderer(EntityRendererProvider.Context context) {
        super(context,new BlindCaveFishModel(context.bakeLayer(LAYER)),.15F);
    }
    @Override public Identifier getTextureLocation(BlindCaveFishRenderState state) {return TEXTURE;}
    @Override public BlindCaveFishRenderState createRenderState() {return new BlindCaveFishRenderState();}
    @Override public void extractRenderState(BlindCaveFish entity,BlindCaveFishRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.individual=MobAnimations.individual(entity.getUUID());
        state.hold=Mth.lerp(partialTicks,entity.holdO,entity.hold);
        state.startle=Mth.lerp(partialTicks,entity.startleO,entity.startle);
    }
}
