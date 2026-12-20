package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.CombJelly;
import org.realisticworldgen.fabric.fauna.CombJellyRules;

/** SMALL FAUNA 2.2 and 2.25 (SF2-31, installed in program 3). Draws a comb jelly with the picked look ({@link CombJellyModel}: look A's body
 *  with look B's lobes and tentacle planes; a glass body drawn with the translucent render type, opaque comb rows). Eight comb rows are glow
 *  texels drawn fully bright by glow layers: the six-step rainbow (one sheet per phase, a pulse of three or four lit texels in a row, shifting
 *  one texel every three ticks) ONLY when the night is dark enough, and a blue-green sheet while the disturbance flash lasts. The skins are laid
 *  by {@code art/comb_jelly/lay_comb_jelly.py}. */
public final class CombJellyRenderer extends MobRenderer<CombJelly,CombJellyRenderState,CombJellyModel> {
    static final Identifier TEXTURE=tex("comb_jelly");
    static final Identifier FLASH_SHEET=tex("comb_jelly_glow_flash");
    static final float SHADOW=.1F;

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/comb_jelly/"+name+".png");
    }
    /** The glow sheet of a rainbow phase (a test reads this). */
    public static Identifier rainbowSheet(int phase) {return tex("comb_jelly_glow_"+phase);}

    public CombJellyRenderer(EntityRendererProvider.Context context) {
        super(context,new CombJellyModel(context.bakeLayer(CombJellyModel.LAYER)),SHADOW);
        for(int phase=0;phase<CombJellyRules.STEPS;phase++) addLayer(new Glow(this,rainbowSheet(phase),phase));
        addLayer(new Glow(this,FLASH_SHEET,-1));
    }

    /** The whole mapping from the animal's contract to the model's state, pure (a test calls it). */
    public static void fill(CombJellyRenderState state,float beat,float flash,float night,long tick) {
        state.beat=beat;state.flash=flash;state.night=night;state.phase=CombJellyRules.phase(tick);
    }
    /** Which glow sheet is drawn for a state: the flash sheet while it flashes, else the rainbow phase's sheet when the night is dark
     *  enough, else none (-2). A test reads this: by day, nothing glows. */
    public static int sheet(CombJellyRenderState state) {
        if(state.flash>0F) return -1;
        return CombJellyRules.glows(state.night)?state.phase:-2;
    }

    @Override public Identifier getTextureLocation(CombJellyRenderState state) {return TEXTURE;}
    @Override public CombJellyRenderState createRenderState() {return new CombJellyRenderState();}
    @Override public void extractRenderState(CombJelly jelly,CombJellyRenderState state,float partial) {
        super.extractRenderState(jelly,state,partial);
        fill(state,jelly.beat(partial),jelly.flash(partial),jelly.night(),jelly.tickCount);
        state.individual=jelly.individual();
        state.inWater=jelly.inWater();
        state.turn=Math.clamp(Mth.wrapDegrees(jelly.yBodyRot-jelly.yBodyRotO)/10F,-1F,1F);
    }

    /** One glow sheet over the same model, fully lit: {@code phase} 0..5 is a rainbow phase, -1 the flash sheet. */
    static final class Glow extends RenderLayer<CombJellyRenderState,CombJellyModel> {
        private final Identifier sheet;
        private final int which;
        Glow(RenderLayerParent<CombJellyRenderState,CombJellyModel> parent,Identifier sheet,int which) {super(parent);this.sheet=sheet;this.which=which;}
        @Override public void submit(PoseStack pose,SubmitNodeCollector collector,int light,CombJellyRenderState state,float yaw,float pitch) {
            if(sheet(state)==which)
                collector.order(1).submitModel(getParentModel(),state,pose,RenderTypes.eyes(sheet),light,OverlayTexture.NO_OVERLAY,state.outlineColor);
        }
    }

    /** The one line the comb jelly's slot in {@link FaunaTwoClient} calls: the model layer and the renderer. */
    public static void register(EntityType<CombJelly> type) {
        ModelLayerRegistry.registerModelLayer(CombJellyModel.LAYER,CombJellyModel::createBodyLayer);
        // A constructor reference can be the same object on every call. Each registry entry needs its own provider.
        EntityRenderers.register(ENTITY_RENDERER,type,new EntityRendererProvider<CombJelly>() {
            @Override public CombJellyRenderer create(EntityRendererProvider.Context context) {
                return new CombJellyRenderer(context);
            }
        });
    }
}
