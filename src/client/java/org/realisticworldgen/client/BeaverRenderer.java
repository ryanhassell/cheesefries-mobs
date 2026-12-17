package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.Beaver;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R301. Draws a beaver with its model ({@link BeaverModel}) and its authored skin.
 *
 *  Nothing is rotated here. Every pose a beaver has -- sitting up to gnaw, leaning into a log, rolling through the
 *  waddle, dropping to the surface to swim -- is the BODY'S own, about the body's own pivot, for the reason the sea
 *  otter's renderer records at length: a rotation on the pose stack turns the model about the centre of the FLOOR of
 *  the collision box, and swinging a barrel whose middle is seven texels up about a point seven texels below it puts
 *  the animal through the ground it is standing on. */
public final class BeaverRenderer extends MobRenderer<Beaver,BeaverRenderState,BeaverModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"beaver"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/beaver.png");

    public BeaverRenderer(EntityRendererProvider.Context context) {
        super(context,new BeaverModel(context.bakeLayer(LAYER)),.5F);
    }
    @Override public Identifier getTextureLocation(BeaverRenderState state) {return TEXTURE;}
    @Override public BeaverRenderState createRenderState() {return new BeaverRenderState();}
    @Override public void extractRenderState(Beaver entity,BeaverRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.doing=entity.doing();
        state.phase=entity.phase();
        state.work=Mth.lerp(partialTicks,entity.workO,entity.work);
        state.haul=Mth.lerp(partialTicks,entity.haulO,entity.haul);
        state.slap=Mth.lerp(partialTicks,entity.slapO,entity.slap);
        state.swim=entity.isInWater()?1:0;
        state.individual=(entity.getUUID().getMostSignificantBits()>>>40)/(float)(1<<24);
    }
}
