package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Sable;

/** SMALL FAUNA 2.20 (SF-32). Draws a sable with the picked look ({@link SableModel}, look A, the r3 slim tapered tail) in its one
 *  skin, {@code textures/entity/sable/sable.png} (64 x 32). The renderer copies the animal's render contract (the eased public
 *  floats of {@link Sable}) into a {@link SableRenderState} and nothing else; the pure part is {@link #fill}, so the mapping is
 *  tested without an entity. Scale 1.0 for an adult, {@link #KIT} for a kit (the model gives it the bigger head ratio), shadow .35.
 *
 *  The mapping: the bound, the chase and the climb read vanilla's walk position and speed; {@code stand}, {@code climb}, {@code
 *  curl} and {@code tailPuff} are the entity's own eased floats; {@code descend} (head first down the trunk), {@code chase} (flat
 *  out: hunting or fleeing) and {@code eat} (crouched over food or berries) are eased by the entity from its flags and its doing, and
 *  the bite of the eat is the doing's phase. */
public final class SableRenderer extends MobRenderer<Sable,SableRenderState,SableModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"sable"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/sable/sable.png");
    static final float SHADOW=.35F;
    /** The size of a kit against an adult. */
    public static final float KIT=.5F;

    public SableRenderer(EntityRendererProvider.Context context) {
        super(context,new SableModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(SableRenderState state,float stand,float climb,float descend,float curl,float chase,float eat,float tailPuff,
                            float phase,boolean kit,float individual) {
        state.stand=stand;state.climb=climb;state.descend=descend;state.curl=curl;
        state.chase=chase;state.eat=eat;state.tailPuff=tailPuff;state.phase=phase;
        state.kit=kit;state.individual=individual;
    }

    @Override public Identifier getTextureLocation(SableRenderState state) {return TEXTURE;}
    @Override public SableRenderState createRenderState() {return new SableRenderState();}
    @Override protected void scale(SableRenderState state,PoseStack poseStack) {
        if(state.kit) poseStack.scale(KIT,KIT,KIT);
    }
    @Override protected float getShadowRadius(SableRenderState state) {return state.companion.carried?0:super.getShadowRadius(state)*(state.kit?KIT:1F);}
    @Override public boolean shouldRender(Sable entity,net.minecraft.client.renderer.culling.Frustum frustum,
                                          double x,double y,double z,float partial) {
        return !CompanionMotion.hidden(entity)&&super.shouldRender(entity,frustum,x,y,z,partial);
    }
    @Override public void extractRenderState(Sable entity,SableRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.companion.readSeat(entity,state,partialTicks);
        state.scent=Mth.lerp(partialTicks,entity.scentO,entity.scent);
        fill(state,Mth.lerp(partialTicks,entity.standO,entity.stand),Mth.lerp(partialTicks,entity.climbO,entity.climb),
                Mth.lerp(partialTicks,entity.downO,entity.down),Mth.lerp(partialTicks,entity.curlO,entity.curl),
                Mth.lerp(partialTicks,entity.chaseO,entity.chase),Mth.lerp(partialTicks,entity.eatO,entity.eat),
                Mth.lerp(partialTicks,entity.tailPuffO,entity.tailPuff),entity.phase(),entity.isBaby(),
                MobAnimations.individual(entity.getUUID()));
        if(state.companion.carried) {
            state.scale*=.73F;
            state.companion.rest=0;
            state.stand=.25F;
            state.climb=state.descend=state.curl=state.chase=state.eat=state.scent=0;
        }
    }
}
