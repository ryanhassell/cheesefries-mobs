package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.SugarGlider;

/** R401. Draws a sugar glider with its model ({@link SugarGliderModel}) and its authored skin.
 *
 *  Nothing is rotated on the pose stack. The climb's stand-on-end, the glide's flat plate and the sleeper's ball are
 *  all the BODY part's own rotation about the body's own pivot, for the reason the beaver's and the otter's renderers
 *  record: a pose produced by swinging the whole stack swings the animal through the thing it is standing on. */
public final class SugarGliderRenderer extends MobRenderer<SugarGlider,SugarGliderRenderState,SugarGliderModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"sugar_glider"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/sugar_glider.png");
    /** The same skin with the painted eyes SHUT: asleep, blinking, and in the wash ({@link SugarGliderModel#eyesShut}). */
    static final Identifier SHUT=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/sugar_glider_sleep.png");

    /** Reported from play: "it's too big to be cute rn". The model is authored at the size its texels read best in the
     *  studio and drawn at this fraction of it -- a sugar glider is a hand's length of animal, and the first one stood
     *  over half a block. A uniform scale here keeps the feet on the ground: the renderer's own translate to the model's
     *  floor comes after it, as vanilla's does for a baby. The collision box and the shadow are cut to match. */
    static final float SIZE=.62F;

    public SugarGliderRenderer(EntityRendererProvider.Context context) {
        super(context,new SugarGliderModel(context.bakeLayer(LAYER)),.28F*SIZE);
    }
    @Override protected void scale(SugarGliderRenderState state,PoseStack poseStack) {poseStack.scale(SIZE,SIZE,SIZE);}
    @Override public Identifier getTextureLocation(SugarGliderRenderState state) {
        return SugarGliderModel.eyesShut(state)?SHUT:TEXTURE;
    }
    @Override public SugarGliderRenderState createRenderState() {return new SugarGliderRenderState();}
    @Override public boolean shouldRender(SugarGlider entity,Frustum frustum,double x,double y,double z,float partialTicks) {
        if(entity.onShoulder()&&entity.getOwner() instanceof Player owner) {
            var client=Minecraft.getInstance();
            if(client.options.getCameraType().isFirstPerson()&&client.getCameraEntity()==owner) return false;
        }
        return super.shouldRender(entity,frustum,x,y,z,partialTicks);
    }
    @Override protected float getShadowRadius(SugarGliderRenderState state) {
        return state.riding?0:super.getShadowRadius(state);
    }
    @Override public void extractRenderState(SugarGlider entity,SugarGliderRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.doing=entity.doing();
        state.phase=entity.phase();
        state.climb=Mth.lerp(partialTicks,entity.climbO,entity.climb);
        state.spread=Mth.lerp(partialTicks,entity.spreadO,entity.spread);
        state.sleep=Mth.lerp(partialTicks,entity.sleepO,entity.sleep);
        state.alarm=Mth.lerp(partialTicks,entity.alarmO,entity.alarm);
        state.steer=Mth.lerp(partialTicks,entity.steerO,entity.steer);
        state.headDown=entity.headDownNow();
        state.riding=entity.onShoulder();
        if(state.riding&&entity.getOwner() instanceof Player owner) {
            var seat=entity.shoulderOf(owner,partialTicks);
            state.x=seat.x;state.y=seat.y;state.z=seat.z;
            state.bodyRot=Mth.rotLerp(partialTicks,owner.yBodyRotO,owner.yBodyRot);
            state.yRot=state.xRot=0;
            state.walkAnimationSpeed=state.walkAnimationPos=0;
        }
        state.leftShoulder=entity.leftShoulder();
        state.individual=(entity.getUUID().getMostSignificantBits()>>>40)/(float)(1<<24);
    }
}
