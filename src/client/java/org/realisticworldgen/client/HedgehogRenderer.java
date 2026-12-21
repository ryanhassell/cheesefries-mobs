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
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Hedgehog;

/** Ground and shoulder poses share the same model and skin. */
public final class HedgehogRenderer extends MobRenderer<Hedgehog,HedgehogRenderState,HedgehogModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"hedgehog"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/hedgehog/hedgehog.png");
    static final float SHADOW=.15F;

    public HedgehogRenderer(EntityRendererProvider.Context context) {
        super(context,new HedgehogModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** Keep the nose out and the feet still even when the wearer runs. */
    public static void fill(HedgehogRenderState state,float ball,float snout,float individual) {
        fill(state,ball,snout,individual,0,0);
    }
    static void fill(HedgehogRenderState state,float ball,float snout,float individual,int shellTick,float partialTicks) {
        if(state.onShoulder) {
            ball=snout=0;
            state.walkAnimationSpeed=state.walkAnimationPos=0;
        }
        state.ball=ball;
        state.bristleTime=0;
        // BALL is synced in hundredths. Closing passes through 67, while the peek holds at 70.
        state.peek=ball==Hedgehog.PEEK?1F:0F;
        state.snout=snout;
        state.shellTime=!state.onShoulder&&ball==0&&shellTick>0
                ?Math.clamp(shellTick-1+partialTicks,0F,Hedgehog.SHELL_TICKS):0F;
        state.individual=individual;
    }

    @Override public Identifier getTextureLocation(HedgehogRenderState state) {return TEXTURE;}
    @Override public HedgehogRenderState createRenderState() {return new HedgehogRenderState();}
    @Override protected void scale(HedgehogRenderState state,PoseStack pose) {
        pose.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override public boolean shouldRender(Hedgehog entity,Frustum frustum,double x,double y,double z,float partialTicks) {
        if(entity.onShoulder()&&entity.getOwner() instanceof Player owner) {
            var client=Minecraft.getInstance();
            if(client.options.getCameraType().isFirstPerson()&&client.getCameraEntity()==owner)return false;
        }
        return super.shouldRender(entity,frustum,x,y,z,partialTicks);
    }
    @Override protected float getShadowRadius(HedgehogRenderState state) {
        return state.onShoulder?0:super.getShadowRadius(state);
    }
    @Override public void extractRenderState(Hedgehog entity,HedgehogRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.onShoulder=entity.onShoulder();
        fill(state,entity.ball(),entity.snout(),MobAnimations.individual(entity.getUUID()),entity.shellTick(),partialTicks);
        state.bristleTime=entity.bristleTime(partialTicks);
        if(state.onShoulder&&entity.getOwner() instanceof Player owner) {
            // Interpolate the wearer locally so turns stay in step between movement packets.
            var seat=Hedgehog.shoulderOf(owner,partialTicks);
            state.x=seat.x;state.y=seat.y;state.z=seat.z;
            state.bodyRot=Mth.rotLerp(partialTicks,owner.yBodyRotO,owner.yBodyRot);
            state.yRot=state.xRot=0;
        }
    }
}
