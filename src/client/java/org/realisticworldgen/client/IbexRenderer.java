package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.Ibex;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R331. Draws an ibex with its model ({@link IbexModel}) and its authored skin. */
public final class IbexRenderer extends MobRenderer<Ibex,IbexRenderState,IbexModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"ibex"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/ibex.png");

    public IbexRenderer(EntityRendererProvider.Context context) {
        super(context,new IbexModel(context.bakeLayer(LAYER)),.4F);
    }
    @Override public Identifier getTextureLocation(IbexRenderState state) {return TEXTURE;}
    @Override public IbexRenderState createRenderState() {return new IbexRenderState();}
    @Override public void extractRenderState(Ibex entity,IbexRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.work=entity.working();
        state.lick=Mth.lerp(partialTicks,entity.lickO,entity.lick);
        state.rear=Mth.lerp(partialTicks,entity.rearO,entity.rear);
        // The strike must NOT be interpolated up from zero: it lands on the tick the crack plays and a lerped
        // recoil would arrive a frame after the sound.
        state.struck=Math.max(entity.struck,entity.struckO);
        state.male=entity.male();
        state.kid=entity.isBaby();
        state.individual=MobAnimations.individual(entity.getUUID());
    }
}
