package org.realisticworldgen.client;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Items;
import org.realisticworldgen.fabric.wood.WoodlandContent;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.Squirrel;
import org.realisticworldgen.fabric.fauna.ExtraCoats;

/** R306. Draws a squirrel with its model ({@link SquirrelModel}) and its authored skin. */
public final class SquirrelRenderer extends MobRenderer<Squirrel,SquirrelRenderState,SquirrelModel> {
    private static final String SPECIES="squirrel";
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,SPECIES),"main");
    private static final ExtraCoatTextures COATS=new ExtraCoatTextures(SPECIES,"_baby");

    public SquirrelRenderer(EntityRendererProvider.Context context) {
        super(context,new SquirrelModel(context.bakeLayer(LAYER)),.22F);
        addLayer(new RenderLayer<SquirrelRenderState,SquirrelModel>(this) {
            @Override public void submit(com.mojang.blaze3d.vertex.PoseStack pose,SubmitNodeCollector collector,
                    int light,SquirrelRenderState state,float yaw,float pitch) {
                if(state.seed==null||state.seed.isEmpty()) return;
                pose.pushPose();
                for(var part:getParentModel().mouth()) part.translateAndRotate(pose);
                pose.translate(0,2.15F/16F,-2.28F/16F);
                pose.rotateDegrees(Axis.ZP,180);
                pose.rotateDegrees(Axis.YP,32+state.chew*14*Mth.sin(state.ageInTicks*.6F));
                pose.scale(.31F,.31F,.31F);
                state.seed.submit(pose,collector,light,OverlayTexture.NO_OVERLAY,state.outlineColor);
                pose.popPose();
            }
        });
    }
    @Override public Identifier getTextureLocation(SquirrelRenderState state) {return COATS.get(state.coat,state.isBaby);}
    @Override public SquirrelRenderState createRenderState() {return new SquirrelRenderState();}
    @Override public boolean shouldRender(Squirrel entity,net.minecraft.client.renderer.culling.Frustum frustum,
                                          double x,double y,double z,float partial) {
        return !CompanionMotion.hidden(entity)&&super.shouldRender(entity,frustum,x,y,z,partial);
    }
    @Override public void extractRenderState(Squirrel entity,SquirrelRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.companion.readSeat(entity,state,partialTicks);
        state.coat=ExtraCoats.variant(SPECIES,entity);
        state.bark=Mth.lerp(partialTicks,entity.barkO,entity.bark);
        state.headDown=Mth.lerp(partialTicks,entity.headDownO,entity.headDown);
        state.sit=Mth.lerp(partialTicks,entity.sitO,entity.sit);
        var work=entity.working();
        state.offer=work==Squirrel.Work.SNIFF?entity.phase():0;
        state.flick=Mth.lerp(partialTicks,entity.flickO,entity.flick);
        state.leap=Mth.lerp(partialTicks,entity.leapO,entity.leap);
        state.leaping=work==Squirrel.Work.LEAP?1:0;
        state.dig=Mth.lerp(partialTicks,entity.digO,entity.dig);
        state.chew=Mth.lerp(partialTicks,entity.chewO,entity.chew);
        state.den=Mth.lerp(partialTicks,entity.denO,entity.denning);
        state.scold=Mth.lerp(partialTicks,entity.scoldO,entity.scold);
        state.climb=work==Squirrel.Work.CLIMB?1:0;
        var carried=entity.carrying();
        state.prepareCarry(carried==null?0:carried==org.realisticworldgen.fabric.wood.Wood.Nut.ACORN?1:2);
        if(state.seed!=null) {
            var item=state.carry==1?Items.OAK_SAPLING:WoodlandContent.SPRUCE_CONE;
            Minecraft.getInstance().getItemModelResolver().updateForLiving(state.seed,item.getDefaultInstance(),
                    ItemDisplayContext.FIXED,entity);
        }
        state.individual=MobAnimations.individual(entity.getUUID());
        if(state.companion.carried) {
            state.bark=state.headDown=state.offer=state.leap=state.leaping=state.dig=0;
            state.chew=state.den=state.scold=state.climb=0;
            state.scale*=.86F;
            state.sit=1;
        }
    }
    @Override protected float getShadowRadius(SquirrelRenderState state) {
        // Minecraft resolves the ground shadow after extractRenderState.
        return state.companion.carried||state.bark>.5F||state.den>.5F?0:super.getShadowRadius(state);
    }
}
