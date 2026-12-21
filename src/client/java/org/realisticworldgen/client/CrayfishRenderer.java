package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.Crayfish;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** CRAYFISH 2.4 and 2.5 (CF-8). Draws a crayfish with the picked look ({@link CrayfishModel}) in the skin of its colour
 *  variant, one 64 x 32 sheet per variant under {@code textures/entity/crayfish/<variant>.png}.
 *
 *  The renderer copies the animal's render contract (the eased public floats of {@link Crayfish} and its getters) into a
 *  {@link CrayfishRenderState} and nothing else: the pure part is {@link #fill}, so the mapping is tested without an
 *  entity. Size is the 2.4 rule: scale 1.0 times an individual factor of .94 to 1.06 (a crayfish is NOT bigger or smaller
 *  by age here, only by the animal), shadow .2. */
public final class CrayfishRenderer extends MobRenderer<Crayfish,CrayfishRenderState,CrayfishModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"crayfish"),"main");
    static final float SHADOW=.2F;

    public CrayfishRenderer(EntityRendererProvider.Context context) {
        super(context,new CrayfishModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The skin of a variant (its synced ordinal; out of range is the olive, as the entity's own {@code byId} does). */
    public static Identifier texture(int variant) {
        int v=variant>=0&&variant<CrayfishModel.VARIANTS.length?variant:0;
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/crayfish/"+CrayfishModel.VARIANTS[v]+".png");
    }
    /** 2.4: the individual spread, .94 for the smallest to 1.06 for the largest. */
    public static float scaleOf(float individual) {return .94F+.12F*individual;}

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(CrayfishRenderState state,int variant,float flip,float display,float hide,float burrow,float forage,
                            float pinch,boolean backing,boolean inWater,float individual) {
        state.variant=variant;
        state.flip=flip;state.display=display;state.hide=hide;state.burrow=burrow;state.forage=forage;state.rakeTicks=0;state.pinch=pinch;
        state.backing=backing;state.inWater=inWater;state.individual=individual;
    }

    @Override public Identifier getTextureLocation(CrayfishRenderState state) {return texture(state.variant);}
    @Override public CrayfishRenderState createRenderState() {return new CrayfishRenderState();}
    @Override protected void scale(CrayfishRenderState state,PoseStack poseStack) {
        float s=scaleOf(state.individual);
        poseStack.scale(s,s,s);
    }
    @Override public void extractRenderState(Crayfish entity,CrayfishRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.variant().ordinal(),
                Mth.lerp(partialTicks,entity.flipO,entity.flip01),
                Mth.lerp(partialTicks,entity.displayO,entity.display),
                Mth.lerp(partialTicks,entity.hideO,entity.hide),
                Mth.lerp(partialTicks,entity.burrowO,entity.burrow),
                Mth.lerp(partialTicks,entity.forageO,entity.forage),
                Mth.lerp(partialTicks,entity.pinchO,entity.pinch),
                entity.backing(),entity.isInWater(),MobAnimations.individual(entity.getUUID()));
        if(entity.rakeTicks>0) state.rakeTicks=Mth.lerp(partialTicks,(float)entity.rakeTicksO,entity.rakeTicks);
    }
}
