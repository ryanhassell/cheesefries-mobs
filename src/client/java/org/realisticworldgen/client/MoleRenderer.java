package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Mole;

/** SMALL FAUNA 2.6 (SF2-50). Draws a mole with the picked look B ({@link MoleModel}) in its one skin,
 *  {@code textures/entity/mole/mole.png} (32 x 32), at scale 1.0, shadow .1. The renderer copies the animal's render contract
 *  ({@link Mole#swim()} the speed of the shuffle, {@link Mole#paddle()} its phase, {@link Mole#dig()}, {@link Mole#surface()}) into a
 *  {@link MoleRenderState}; the sniff (head up, nose sweeping) is not in the contract, so it is a slow periodic gate of the mole's own
 *  while it stands still. The pure part is {@link #fill}. */
public final class MoleRenderer extends MobRenderer<Mole,MoleRenderState,MoleModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"mole"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/mole/mole.png");
    static final float SHADOW=.1F;

    public MoleRenderer(EntityRendererProvider.Context context) {
        super(context,new MoleModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(MoleRenderState state,float swim,float paddle,float dig,float surface,float individual) {
        state.move=Math.clamp(swim*2F,0F,1F);
        state.phase=paddle;
        state.dig=dig;
        state.surface=surface;
        state.individual=individual;
        float gate=Math.clamp(Mth.sin(state.ageInTicks*.025F+individual*Mth.TWO_PI*3F)*3F-1.8F,0F,1F);
        state.sniff=gate*(1F-state.move)*(1F-Math.clamp(dig*4F,0F,1F))*surface;
    }

    @Override public Identifier getTextureLocation(MoleRenderState state) {return TEXTURE;}
    @Override public MoleRenderState createRenderState() {return new MoleRenderState();}
    @Override public void extractRenderState(Mole entity,MoleRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.swim(),entity.paddle(),entity.dig(),entity.surface(),MobAnimations.individual(entity.getUUID()));
    }
}
