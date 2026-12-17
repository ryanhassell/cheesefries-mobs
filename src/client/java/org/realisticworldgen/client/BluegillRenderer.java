package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Bluegill;

/** SMALL FAUNA 2.8 (SF-27). Draws a bluegill with the picked look ({@link BluegillModel}) in the skin of its sex: the male's
 *  orange breast or the female's gold, {@code textures/entity/bluegill/male.png} and {@code female.png}. The renderer copies
 *  the animal's render contract (swim, flee, the nest posture and its tail sweep, the guard, the individual, the sex) into a
 *  {@link BluegillRenderState} and nothing else; the pure part is {@link #fill}. Out of the water it lies on its side and
 *  flops. Size: the model is the size (nine units); no scale of its own. */
public final class BluegillRenderer extends MobRenderer<Bluegill,BluegillRenderState,BluegillModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"bluegill"),"main");
    static final float SHADOW=.15F;

    public BluegillRenderer(EntityRendererProvider.Context context) {
        super(context,new BluegillModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The skin of a sex. */
    public static Identifier texture(boolean male) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/bluegill/"+(male?"male":"female")+".png");
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(BluegillRenderState state,float swim,float flee,float fanning,float fan,float guard,float individual,
                            boolean male) {
        state.swim=swim;state.flee=flee;state.fanning=fanning;state.fan=fan;state.guard=guard;
        state.individual=individual;state.male=male;
    }

    @Override public Identifier getTextureLocation(BluegillRenderState state) {return texture(state.male);}
    @Override public BluegillRenderState createRenderState() {return new BluegillRenderState();}
    @Override protected void setupRotations(BluegillRenderState state,PoseStack poseStack,float bodyRot,float scale) {
        super.setupRotations(state,poseStack,bodyRot,scale);
        if(!state.isInWater) {
            // Vanilla's fish out of water: a flop, then on the side.
            poseStack.rotateDegrees(Axis.YP,4.3F*Mth.sin(.6F*state.ageInTicks));
            poseStack.translate(.1F,.1F,-.1F);
            poseStack.rotateDegrees(Axis.ZP,90F);
        }
    }
    @Override public void extractRenderState(Bluegill entity,BluegillRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.swim(),entity.flee,Mth.lerp(partialTicks,entity.fanShowO,entity.fanShow),entity.fan(partialTicks),
                Mth.lerp(partialTicks,entity.guardO,entity.guard),entity.individual(),entity.male());
    }
}
