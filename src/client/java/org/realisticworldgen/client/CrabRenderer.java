package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.Crab;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R289. Draws a shore crab with its model and its authored skin.
 *
 *  Everything the animal's moods do to the drawing is done in the MODEL, including the sinking: a crab going into the
 *  sand carries its whole body down, so the ground hides it rather than the renderer pretending to. The three moods
 *  arrive here eased on the client rather than as flags, so nothing the model draws ever snaps on. */
public final class CrabRenderer extends MobRenderer<Crab,CrabRenderState,CrabModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"crab"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/crab.png");
    public CrabRenderer(EntityRendererProvider.Context context) {
        super(context,new CrabModel(context.bakeLayer(LAYER)),.3F);
    }
    @Override public Identifier getTextureLocation(CrabRenderState state) {return TEXTURE;}
    @Override public CrabRenderState createRenderState() {return new CrabRenderState();}
    @Override public void extractRenderState(Crab entity,CrabRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.individual=MobAnimations.individual(entity.getUUID());
        state.alarm=Mth.lerp(partialTicks,entity.alarmO,entity.alarm);
        state.threat=Mth.lerp(partialTicks,entity.displayO,entity.display);
        state.buried=Mth.lerp(partialTicks,entity.burrowO,entity.burrow);
        state.siftTime=entity.siftTime(partialTicks);
    }
}
