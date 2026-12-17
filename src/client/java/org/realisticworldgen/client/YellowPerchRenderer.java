package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.YellowPerch;

/** SMALL FAUNA 2.7 (SF-27). Draws a yellow perch with the picked look ({@link YellowPerchModel}) in its one skin. The renderer
 *  copies the animal's render contract (its eased {@code rest} and {@code dorsal}, its {@code flee} and {@code swim}, its
 *  {@code individual}) into a {@link YellowPerchRenderState} and nothing else; the pure part is {@link #fill}, so the mapping is
 *  tested without an entity. Out of the water it lies on its side and flops, as vanilla's fish do. Size: the model is the size
 *  (sixteen units, a cod's length); no scale of its own. */
public final class YellowPerchRenderer extends MobRenderer<YellowPerch,YellowPerchRenderState,YellowPerchModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"yellow_perch"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,
            "textures/entity/yellow_perch/yellow_perch.png");
    static final float SHADOW=.2F;

    public YellowPerchRenderer(EntityRendererProvider.Context context) {
        super(context,new YellowPerchModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(YellowPerchRenderState state,float rest,float dorsal,float flee,float speed,float individual) {
        state.rest=rest;state.dorsal=dorsal;state.flee=flee;state.speed=speed;state.individual=individual;
    }

    @Override public Identifier getTextureLocation(YellowPerchRenderState state) {return TEXTURE;}
    @Override public YellowPerchRenderState createRenderState() {return new YellowPerchRenderState();}
    @Override protected void setupRotations(YellowPerchRenderState state,PoseStack poseStack,float bodyRot,float scale) {
        super.setupRotations(state,poseStack,bodyRot,scale);
        if(!state.isInWater) {
            // Vanilla's fish out of water: a flop, then on the side.
            poseStack.rotateDegrees(Axis.YP,4.3F*Mth.sin(.6F*state.ageInTicks));
            poseStack.translate(.1F,.1F,-.1F);
            poseStack.rotateDegrees(Axis.ZP,90F);
        }
    }
    @Override public void extractRenderState(YellowPerch entity,YellowPerchRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,Mth.lerp(partialTicks,entity.restO,entity.rest),Mth.lerp(partialTicks,entity.dorsalO,entity.dorsal),
                entity.flee(),entity.swim(),entity.individual());
    }
}
