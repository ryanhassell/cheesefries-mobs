package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Lynx;

/** MORE FAUNA MF-I5. Draws the lynx with the picked look B ({@link LynxModel}) in the skin of its coat: summer, winter (the synced
 *  coat) or the kitten's own, {@code textures/entity/lynx/lynx_<summer|winter|kitten>.png}. An {@link AgeableMobRenderer} because the
 *  kitten is its own build at true size (drawn at scale 1, its hitbox is the adult's at .5), so its walk position runs three times as
 *  fast and its cycles are cut to match ({@link LynxModel#cycleFor}).
 *
 *  The render contract is {@link LynxRenderState}; {@link #fill} is the whole mapping from the animal to it, pure: the server's
 *  {@link Lynx.Work} gives every state but the two gaits, which are read from the speed (a lynx that is only {@code IDLE} but moving
 *  walks, and trots above {@link #TROT_AT}). */
public final class LynxRenderer extends AgeableMobRenderer<Lynx,LynxRenderState,LynxModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"lynx"),"main");
    public static final ModelLayerLocation KITTEN_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"lynx"),"kitten");
    public static final Identifier SUMMER=skin("lynx_summer"),WINTER=skin("lynx_winter"),KITTEN=skin("lynx_kitten");
    public static final float SHADOW=.4F;
    /** The walk animation speed (0..1) above which an idle lynx walks, and above which it trots. */
    public static final float WALK_AT=.02F,TROT_AT=.75F;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/lynx/"+name+".png");
    }

    public LynxRenderer(EntityRendererProvider.Context context) {
        super(context,new LynxModel(context.bakeLayer(LAYER)),new LynxModel(context.bakeLayer(KITTEN_LAYER)),SHADOW);
    }

    /** The layers, for the slot line: {@code sink.layer(LynxRenderer::registerLayers)}. */
    public static void registerLayers() {
        ModelLayerRegistry.registerModelLayer(LAYER,LynxModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(KITTEN_LAYER,LynxModel::createKittenLayer);
    }

    /** The pose of a server state at a walk speed: the gaits are read from the speed, everything else is the state's own. Pure. */
    public static LynxRenderState.Pose poseFor(Lynx.Work work,float walkSpeed) {
        if(work==Lynx.Work.IDLE) return walkSpeed>TROT_AT?LynxRenderState.Pose.TROT:walkSpeed>WALK_AT?LynxRenderState.Pose.WALK:LynxRenderState.Pose.IDLE;
        return LynxRenderState.Pose.valueOf(work.name());
    }

    /** The whole mapping from the animal's contract to the render state, pure. */
    public static void fill(LynxRenderState state,Lynx.Work work,boolean winter,boolean baby,float individual,float walkSpeed) {
        fill(state,work,winter,baby,individual,walkSpeed,null);
    }

    static void fill(LynxRenderState state,Lynx.Work work,boolean winter,boolean baby,float individual,float walkSpeed,
                     java.util.UUID animationId) {
        state.animationId=animationId;
        state.pose=poseFor(work,walkSpeed);
        state.winter=winter;
        state.baby=baby;
        state.individual=Math.clamp(individual,0F,1F);
        state.gait=walkSpeed>TROT_AT?1:0;
    }

    /** The skin: the kitten's, or the coat's. */
    public static Identifier textureFor(boolean baby,boolean winter) {return baby?KITTEN:winter?WINTER:SUMMER;}

    @Override public Identifier getTextureLocation(LynxRenderState state) {return textureFor(state.isBaby,state.winter);}
    @Override public LynxRenderState createRenderState() {return new LynxRenderState();}
    @Override public void extractRenderState(Lynx lynx,LynxRenderState state,float partialTicks) {
        super.extractRenderState(lynx,state,partialTicks);
        fill(state,lynx.work(),lynx.winter(),lynx.isBaby(),lynx.individual(),state.walkAnimationSpeed,lynx.getUUID());
    }
}
