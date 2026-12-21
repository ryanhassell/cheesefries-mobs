package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.UpsideDownJellyfish;

/** R212. Draws an upside-down jellyfish with its model ({@link UpsideDownJellyfishModel}) and its authored skin, translucent so
 *  the pale bell lets the bed show through a little. */
public final class UpsideDownJellyfishRenderer extends MobRenderer<UpsideDownJellyfish,UpsideDownJellyfishRenderState,UpsideDownJellyfishModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"upside_down_jellyfish"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/upside_down_jellyfish.png");

    public UpsideDownJellyfishRenderer(EntityRendererProvider.Context context) {
        super(context,new UpsideDownJellyfishModel(context.bakeLayer(LAYER)),.22F);
    }
    @Override public Identifier getTextureLocation(UpsideDownJellyfishRenderState state) {return TEXTURE;}
    @Override public UpsideDownJellyfishRenderState createRenderState() {return new UpsideDownJellyfishRenderState();}
    @Override public void extractRenderState(UpsideDownJellyfish entity,UpsideDownJellyfishRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.pulse=Mth.lerp(partialTicks,entity.pulseO,entity.pulse);
        state.flight=Mth.lerp(partialTicks,entity.flightO,entity.flight);
        state.rest=entity.rest(partialTicks);
        state.individual=(entity.getUUID().getMostSignificantBits()>>>40)/(float)(1<<24);
    }
}
