package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.GiantAnteater;

/** TM-I1. Draws the giant anteater with the picked look (B, {@link GiantAnteaterModel}) in its two skins: the adult on
 *  {@code textures/entity/giant_anteater.png} (128 x 40) and the pup on {@code giant_anteater_pup.png} (128 x 16). Both skins are the
 *  typed art of branch tm/l1, byte for byte (the install test holds their hashes).
 *
 *  An {@link AgeableMobRenderer} because the pup is its own build and not the adult scaled (as the brown bear's cub): drawn at scale 1.
 *  The renderer copies the animal's eased public floats and the server's phase into a {@link GiantAnteaterRenderState} and nothing
 *  else; the pure part is {@link #fill}, so the mapping is tested without an entity. The culling box is wider than the .9 hitbox,
 *  since the animal is 2.4 blocks nose to banner and a hitbox box would cull it at a screen edge. */
public final class GiantAnteaterRenderer extends AgeableMobRenderer<GiantAnteater,GiantAnteaterRenderState,GiantAnteaterModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"giant_anteater"),"main");
    public static final ModelLayerLocation PUP_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"giant_anteater"),"pup");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/giant_anteater.png"),
            PUP_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/giant_anteater_pup.png");
    static final float SHADOW=.6F;
    /** The drawn reach round the animal's feet, blocks: snout and banner at 19 units each way, plus a margin; and the height of a
     *  full rear (the head's tip 50 degrees up). */
    static final double REACH=1.35,RISE=2.3;

    public GiantAnteaterRenderer(EntityRendererProvider.Context context) {
        super(context,new GiantAnteaterModel(context.bakeLayer(LAYER)),new GiantAnteaterModel(context.bakeLayer(PUP_LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(GiantAnteaterRenderState state,float rear,float rest,float sip,float swipe,float alarm,float phase,float individual) {
        state.rear=rear;state.rest=rest;state.sip=sip;state.swipe=swipe;state.alarm=alarm;
        state.phase=phase;state.individual=individual;
    }
    /** The culling box, pure: square round the feet and tall enough for a rear. {@code x,y,z} is the entity's position. */
    public static AABB cullingBox(double x,double y,double z) {
        return new AABB(x-REACH,y,z-REACH,x+REACH,y+RISE,z+REACH);
    }
    @Override protected AABB getBoundingBoxForCulling(GiantAnteater entity,float partialTicks) {
        return cullingBox(entity.getX(),entity.getY(),entity.getZ()).minmax(super.getBoundingBoxForCulling(entity,partialTicks));
    }
    @Override public Identifier getTextureLocation(GiantAnteaterRenderState state) {return state.isBaby?PUP_TEXTURE:TEXTURE;}
    @Override public GiantAnteaterRenderState createRenderState() {return new GiantAnteaterRenderState();}
    @Override public void extractRenderState(GiantAnteater entity,GiantAnteaterRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.shakePhase=entity.shakePhase(partialTicks);
        fill(state,Mth.lerp(partialTicks,entity.rearO,entity.rear),Mth.lerp(partialTicks,entity.restO,entity.rest),
                Mth.lerp(partialTicks,entity.sipO,entity.sip),Mth.lerp(partialTicks,entity.swipeO,entity.swipe),
                Mth.lerp(partialTicks,entity.alarmO,entity.alarm),entity.phase(),MobAnimations.individual(entity.getUUID()));
    }
}
