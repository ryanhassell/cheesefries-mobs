package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.SeaOtter;

/** R296. Draws a sea otter with its model ({@link SeaOtterModel}) and its authored skin -- a pup with its own. Nothing is
 *  rotated on the pose stack: the roll onto its back and every pitch are the body's own, about its own long axis. */
public final class SeaOtterRenderer extends AgeableMobRenderer<SeaOtter,SeaOtterRenderState,SeaOtterModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"sea_otter"),"main");
    /** GOLD PASS: the pup has its own layer on the same skeleton (a real round head, small webs, a stub tail tip). */
    public static final ModelLayerLocation PUP_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"sea_otter_pup"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/sea_otter.png");
    static final Identifier PUP=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/sea_otter_pup.png");
    /** How big a pup is drawn beside its mother, applied here so the pup stays on its own feet (see ReindeerRenderer). */
    public static final float PUP_SCALE=.5F;

    public SeaOtterRenderer(EntityRendererProvider.Context context) {
        super(context,new SeaOtterModel(context.bakeLayer(LAYER)),new SeaOtterModel(context.bakeLayer(PUP_LAYER)),.5F);
    }
    @Override public Identifier getTextureLocation(SeaOtterRenderState state) {return state.isBaby?PUP:TEXTURE;}
    @Override public SeaOtterRenderState createRenderState() {return new SeaOtterRenderState();}
    @Override public void extractRenderState(SeaOtter entity,SeaOtterRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        var look=entity.look();
        float p=partialTicks;
        state.back=look.back(p);state.land=look.land(p);
        state.effort=look.swim.effort(p);state.stroke=look.swim.stroke(p);
        state.pitch=look.swim.pitch(p);state.turn=look.swim.turn(p);
        state.forage=look.forage(p);
        state.groom=look.groom(p);state.groomPhase=look.phase(p);
        state.crack=look.crack(p);state.strike=look.strike(p);state.blows=entity.blows();
        state.eat=look.eat(p);
        state.wrapping=look.wrapping(p);state.sleep=look.sleep(p);state.wrap=look.wrap(p);
        state.alarm=look.alarm(p);state.haul=look.haul(p);state.shake=look.shake(p);
        state.prey=entity.prey().drawn();
        state.stone=entity.hasStone();state.stoneOut=look.stoneOut(p);
        state.riding=entity.getVehicle() instanceof SeaOtter;
        state.carrying=entity.getFirstPassenger() instanceof SeaOtter;
        state.individual=(entity.getUUID().getMostSignificantBits()>>>40)/(float)(1<<24);
        state.rollSide=(entity.getUUID().getLeastSignificantBits()&1)==0?1:-1;
    }
    @Override protected void scale(SeaOtterRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(PUP_SCALE,PUP_SCALE,PUP_SCALE);
    }
    @Override protected float getShadowRadius(SeaOtterRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?PUP_SCALE:1);
    }
}
