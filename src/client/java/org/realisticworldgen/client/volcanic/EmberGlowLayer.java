package org.realisticworldgen.client.volcanic;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.BindGroupLayouts;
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
    /** The EYES pipeline of 26.3 (RenderPipelines.EYES = ENTITY_NO_LIGHTMAP plus the EYES snippet) with the blend swapped from
     *  TRANSLUCENT to ADDITIVE. Every other part is vanilla's own: the core/entity shaders with the three eyes defines, the
     *  entity vertex format, quads, and a depth test that passes on the skin's own depth without writing. */
    static final RenderPipeline ADDITIVE=RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"pipeline/ember_glow_additive"))
            .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.FOG)
            .withVertexShader(Identifier.withDefaultNamespace("core/entity"))
            .withFragmentShader(Identifier.withDefaultNamespace("core/entity"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0,DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withShaderDefine("EMISSIVE")
            .withShaderDefine("NO_OVERLAY")
            .withShaderDefine("NO_CARDINAL_LIGHTING")
            .withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL,false))
            .build();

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
        var setup=RenderSetup.builder(ADDITIVE).withTexture("Sampler0",texture).sortOnUpload().createRenderSetup();
        return RenderType.create("realistic_worldgen_ember_glow_additive_"+texture.getPath(),setup);
    }

    @Override public void submit(PoseStack pose,SubmitNodeCollector collector,int light,S state,float yRot,float xRot) {
        if(state.isInvisible) return;
        collector.order(1).submitModel(getParentModel(),state,pose,state.isBaby?babyType:type,light,OverlayTexture.NO_OVERLAY,state.outlineColor);
    }
}
