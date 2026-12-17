package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.Orca;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R333, R334. Draws an orca with its model ({@link OrcaModel}) and its authored skin. No scale, for the same reason
 *  the great whale has none: the model is built at the animal's true size so that one texel is one sixteenth of a
 *  block, here and on a crab and on a stone. A calf is drawn smaller by the entity's own baby scaling, which scales
 *  its texels too -- that is vanilla's own contract for young animals and the one place this mod follows it. */
public final class OrcaRenderer extends MobRenderer<Orca,OrcaRenderState,OrcaModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"orca"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/orca.png");

    public OrcaRenderer(EntityRendererProvider.Context context) {
        super(context,new OrcaModel(context.bakeLayer(LAYER)),1.1F);
    }
    @Override public Identifier getTextureLocation(OrcaRenderState state) {return TEXTURE;}
    @Override public OrcaRenderState createRenderState() {return new OrcaRenderState();}
    @Override public void extractRenderState(Orca entity,OrcaRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.work=entity.working();
        state.phase=entity.phase();
        var work=entity.working();
        state.up=net.minecraft.util.Mth.lerp(partialTicks,entity.upO,entity.up);
        state.pass=work==Orca.Work.PASS?1F:0F;
        state.press=net.minecraft.util.Mth.lerp(partialTicks,entity.pressO,entity.press);
        state.dash=net.minecraft.util.Mth.lerp(partialTicks,entity.dashO,entity.dash);
        state.plunge=net.minecraft.util.Mth.lerp(partialTicks,entity.plungeO,entity.plunge);
        state.ball=net.minecraft.util.Mth.lerp(partialTicks,entity.ballO,entity.ball);
        state.stroke=entity.motion.stroke(partialTicks);
        state.effort=entity.motion.effort(partialTicks);
        state.turn=entity.motion.turn(partialTicks);
        state.pitch=entity.motion.pitch(partialTicks);
        state.individual=MobAnimations.individual(entity.getUUID());
    }
}
