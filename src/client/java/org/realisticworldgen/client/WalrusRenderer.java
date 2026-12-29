package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.Walrus;

/** R363. Draws a walrus with its model ({@link WalrusModel}) and its authored skin.
 *
 *  NOTHING IS ROTATED HERE, deliberately. The sea otter paid for that lesson: a rotation on the pose stack turns the
 *  model about the entity's origin, which is the centre of the FLOOR of the collision box, and swinging a two-ton
 *  barrel whose centre is eight texels up about a point eight texels below it drives the animal through the shingle.
 *  Every pitch and roll this animal has is the barrel's own, about the barrel's own axis, in the model. */
public final class WalrusRenderer extends MobRenderer<Walrus,WalrusRenderState,WalrusModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"walrus"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/walrus.png");

    static final Identifier BULL=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/walrus_bull.png");

    public WalrusRenderer(EntityRendererProvider.Context context) {
        super(context,new WalrusModel(context.bakeLayer(LAYER)),.9F);
    }
    @Override public Identifier getTextureLocation(WalrusRenderState state) {return state.bull?BULL:TEXTURE;}
    @Override public WalrusRenderState createRenderState() {return new WalrusRenderState();}
    @Override public void extractRenderState(Walrus entity,WalrusRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.work=entity.working();
        state.phase=entity.phase();
        state.bull=entity.bull();
        state.pairedExtraTusks=entity.pairedExtraTusks();
        state.root=Mth.lerp(partialTicks,entity.rootPoseO,entity.rootPose);
        state.dive=Mth.lerp(partialTicks,entity.divePoseO,entity.divePose);
        state.threat=Mth.lerp(partialTicks,entity.threatPoseO,entity.threatPose);
        state.hauled=Mth.lerp(partialTicks,entity.hauledO,entity.hauled);
        state.lever=Mth.lerp(partialTicks,entity.leverO,entity.lever);
        state.shove=Mth.lerp(partialTicks,entity.shoveO,entity.shove);
        state.bellow=Mth.lerp(partialTicks,entity.bellowO,entity.bellow);
        state.spar=Mth.lerp(partialTicks,entity.sparO,entity.spar);
        state.heaped=entity.heaped();
        state.heapLean=entity.heapLean(partialTicks);
        state.shelter=entity.shelterLean(partialTicks);
        state.individual=MobAnimations.individual(entity.getUUID());
    }
}
