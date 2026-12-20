package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.Pangolin;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R318. Draws the mound-breaker with its model and its authored skin.
 *
 *  Everything the animal's states do to the drawing is done in the MODEL, including the ball: an animal that curls up
 *  really does close on itself, so the hips, the chest, the four legs and the five links of the tail all move and
 *  nothing is scaled away. The states arrive here eased on the client rather than as flags, so nothing snaps on. */
public final class PangolinRenderer extends MobRenderer<Pangolin,PangolinRenderState,PangolinModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"pangolin"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/pangolin.png");
    public PangolinRenderer(EntityRendererProvider.Context context) {
        super(context,new PangolinModel(context.bakeLayer(LAYER)),.45F);
    }
    @Override public Identifier getTextureLocation(PangolinRenderState state) {return TEXTURE;}
    @Override public PangolinRenderState createRenderState() {return new PangolinRenderState();}
    @Override public void extractRenderState(Pangolin entity,PangolinRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.individual=MobAnimations.individual(entity.getUUID());
        state.curled=Mth.lerp(partialTicks,entity.curledO,entity.curled);
        state.work=Mth.lerp(partialTicks,entity.workO,entity.work);
        state.sleep=Mth.lerp(partialTicks,entity.sleepO,entity.sleep);
        state.alarm=Mth.lerp(partialTicks,entity.alarmO,entity.alarm);
    }
}
