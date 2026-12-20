package org.realisticworldgen.client.volcanic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;

public class EmberGlowLayer<S extends LivingEntityRenderState,M extends EntityModel<? super S>> extends RenderLayer<S,M> {
    // Retain the vanilla eyes shader and depth test, including the order-independent transparency passes.
    static final EntityRenderPipelineVariant ADDITIVE=additiveEyes();

    private static EntityRenderPipelineVariant additiveEyes() {
        var eyes=EntityRenderPipelineVariant.EYES;
        return new EntityRenderPipelineVariant(RealisticWorldgen.ID+"_ember_glow_additive",
                new ColorTargetState(BlendFunction.ADDITIVE),eyes.nonOitDepthStencilState(),eyes.lighting(),
                eyes.supportsOit(),eyes.hasOverlay(),eyes.hasAlphaCutout(),eyes.hasBackFaceCulling(),
                eyes.hasGlint(),eyes.isEmissive(),eyes.applyTextureMatrix(),eyes.dissolve(),true);
    }

    private final RenderType type;
    private final RenderType babyType;

    /** The replacing eyes glow (the Smoldered). */
    public EmberGlowLayer(RenderLayerParent<S,M> parent,Identifier texture,Identifier babyTexture) {
        this(parent,texture,babyTexture,false);
    }

    /** @param texture the ember texels of the adult, the rest transparent, laid out as the body's own skin
     *  @param babyTexture the same for the baby's skin, or null when the mob has no baby (the adult's is used)
     *  @param additive true to add the mask to the lit skin (the Embered), false to replace the skin under it (EYES) */
    public EmberGlowLayer(RenderLayerParent<S,M> parent,Identifier texture,Identifier babyTexture,boolean additive) {
        super(parent);
        this.type=glow(texture,additive);
        this.babyType=babyTexture!=null?glow(babyTexture,additive):type;
    }

    private static RenderType glow(Identifier texture,boolean additive) {
        if(!additive) return RenderTypes.eyes(texture);
        var setup=RenderSetup.builder(stage->RenderPipelines.entity(new RenderPipelines.EntityParameters(ADDITIVE,stage)))
                .withTexture("Sampler0",texture).sortOnUpload().createRenderSetup();
        return RenderType.create("realistic_worldgen_ember_glow_additive_"+texture.getPath(),setup);
    }

    @Override public void submit(PoseStack pose,SubmitNodeCollector collector,int light,S state,float yRot,float xRot) {
        if(state.isInvisible) return;
        collector.order(1).submitModel(getParentModel(),state,pose,state.isBaby?babyType:type,light,OverlayTexture.NO_OVERLAY,state.outlineColor);
    }
}
