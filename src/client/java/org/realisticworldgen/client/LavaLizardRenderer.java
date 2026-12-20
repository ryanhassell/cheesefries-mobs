package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.LavaLizard;
import org.realisticworldgen.fabric.fauna.LavaLizardContent;

/** VOLCANIC UNDERWORLD, VU-F3. Draws a lava lizard on {@link LavaLizardModel} (the SF lizard's ten parts) in the skin of its colour variant and sex
 *  ({@code textures/entity/lava_lizard/lava_lizard_<a|b|c>_<male|female>.png}, 28 x 16). The renderer copies the animal's contract
 *  into a {@link LavaLizardRenderState}; the pure part is {@link #fill}. The push-up is the entity's {@code bob()} phase (0 off, so -1). */
public final class LavaLizardRenderer extends MobRenderer<LavaLizard,LavaLizardRenderState,LavaLizardModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"lava_lizard"),"main");
    static final float SHADOW=.12F;
    public LavaLizardRenderer(EntityRendererProvider.Context context) {
        super(context,new LavaLizardModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** Called from {@code SmallFaunaClient.register()}. */
    static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,LavaLizardModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,LavaLizardContent.LAVA_LIZARD,LavaLizardRenderer::new);
    }

    /** The skin of a look (its synced ordinal; out of range is look A, as the entity's own {@code byId} does) and a sex. */
    public static Identifier texture(int look,boolean male) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/"+LavaLizard.Look.byId(look).skinPath(male));
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(LavaLizardRenderState state,float bask,float display,float tail,boolean regrown,boolean male,int look,float individual) {
        state.bask=Math.clamp(bask,0F,1F);
        state.display=display>0F?Math.clamp(display,0F,.999F):-1F;
        state.tail=Math.clamp(tail,0F,1F);state.regrown=regrown;
        state.male=male;state.look=look;state.individual=individual;
    }
    @Override public Identifier getTextureLocation(LavaLizardRenderState state) {return texture(state.look,state.male);}
    @Override public LavaLizardRenderState createRenderState() {return new LavaLizardRenderState();}
    @Override public void extractRenderState(LavaLizard entity,LavaLizardRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.bask(),entity.bob(),entity.tail(),entity.regrown(),entity.male(),entity.lookId(),MobAnimations.individual(entity.getUUID()));
    }
}
