package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Herring;
import org.realisticworldgen.fabric.fauna.BucketFishSize;

/** SMALL FAUNA SF-10 look B, installed by SF-29. Draws a herring with {@link HerringModel}: the silver skin, and the FLASH skin
 *  (the same net, the flank near white) while the flash of a turn is above .5. The entity has no colour variants.
 *
 *  The renderer copies the animal's render contract ({@link Herring#individual}, {@code swim}, {@code flee}, {@code flash},
 *  {@code inWater}) into a {@link HerringRenderState}; the pure part is {@link #fill}. Out of the water a herring lies on its side
 *  as vanilla's fish do. Size is the animal's own times an individual factor of .92 to 1.08 (a shoal is not one fish twelve
 *  times), shadow .15. */
public final class HerringRenderer extends MobRenderer<Herring,HerringRenderState,HerringModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"herring"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/herring/herring.png");
    public static final Identifier FLASH_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/herring/herring_flash.png");
    /** Above this the flash skin is drawn. */
    public static final float FLASH_SKIN=.5F;
    static final float SHADOW=.15F;

    public HerringRenderer(EntityRendererProvider.Context context) {
        super(context,new HerringModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The skin for a flash value: the flash skin above {@link #FLASH_SKIN}, the plain one otherwise. */
    public static Identifier texture(float flash) {return flash>FLASH_SKIN?FLASH_TEXTURE:TEXTURE;}
    /** The individual spread: .92 for the smallest to 1.08 for the largest. */
    public static float scaleOf(float individual) {return .92F+.16F*individual;}

    /** Only expose the bright flank while the actual roll is strong enough, including on a reversal. */
    public static void fill(HerringRenderState state,float swim,float flee,float bank,boolean inWater,float individual) {
        state.swim=swim;state.flee=flee;state.inWater=inWater;state.individual=individual;
        state.flash=inWater?Math.abs(bank):0;
        state.turnSide=inWater?Math.signum(bank):0;
    }

    @Override public Identifier getTextureLocation(HerringRenderState state) {return texture(state.flash);}
    @Override public HerringRenderState createRenderState() {return new HerringRenderState();}
    @Override protected void scale(HerringRenderState state,PoseStack poseStack) {
        float s=scaleOf(state.bucketSizeSample>=0?state.bucketSizeSample:state.individual);
        poseStack.scale(s,s,s);
    }
    @Override protected void setupRotations(HerringRenderState state,PoseStack pose,float bodyRot,float scale) {
        super.setupRotations(state,pose,bodyRot,scale);
        if(!state.inWater) {
            pose.translate(.1F,.1F,-.1F);
            pose.rotateDegrees(Axis.ZP,90F);
        }
    }
    @Override public void extractRenderState(Herring entity,HerringRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.bucketSizeSample=BucketFishSize.captured(entity);
        fill(state,entity.swim(),entity.flee(),entity.bank(partialTicks),entity.inWater(),entity.individual());
    }
}
