package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.KrillSwarm;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;

/** SMALL FAUNA 2.16 (SF2-22, installed by SF2-55). Draws a krill swarm with the picked look B ({@link KrillSwarmModel}): one entity, one model of up to 48
 *  krill, none drawn beyond the cull distance ({@link SwarmDraw}). At night the glow layer draws each krill's blue photophore texel bright. */
public final class KrillSwarmRenderer extends MobRenderer<KrillSwarm,KrillSwarmRenderState,KrillSwarmModel> {
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/krill/krill_swarm.png");
    static final Identifier GLOW=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/krill/krill_swarm_glow.png");
    static final float SHADOW=0F;

    public KrillSwarmRenderer(EntityRendererProvider.Context context) {
        super(context,new KrillSwarmModel(context.bakeLayer(KrillSwarmModel.LAYER)),SHADOW);
        addLayer(new Glow(this));
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(KrillSwarmRenderState state,int count,int seed,float flee,boolean night) {
        state.count=count;state.seed=seed;state.flee=flee;state.night=night;
    }
    private static boolean hasMembers(KrillSwarmRenderState state) {
        return SwarmDraw.members(state.count,state.distanceToCameraSq,KrillSwarmModel.MEMBERS)>0;
    }
    // A nonempty layer list makes vanilla pose the full model even when Glow will submit nothing.
    // Keep any additional layers installed by other mods.
    @Override protected boolean shouldRenderLayers(KrillSwarmRenderState state) {
        if(layers.size()==1&&layers.getFirst() instanceof Glow&&(!state.night||!hasMembers(state))) return false;
        return super.shouldRenderLayers(state);
    }
    // Skip only the empty model. Vanilla still handles names, leashes and shadows.
    @Override protected RenderType getRenderType(KrillSwarmRenderState state,boolean visible,boolean translucent,boolean glowing) {
        if(!hasMembers(state)) return null;
        return super.getRenderType(state,visible,translucent,glowing);
    }
    @Override public Identifier getTextureLocation(KrillSwarmRenderState state) {return TEXTURE;}
    @Override public KrillSwarmRenderState createRenderState() {return new KrillSwarmRenderState();}
    @Override public void extractRenderState(KrillSwarm entity,KrillSwarmRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.swarmCount(),entity.swarmSeed(),entity.flee(),SmallFaunaStock.Rules.night(entity.level().getDefaultClockTime()));
    }

    /** The photophores: the glow texture over the same model, fully lit, only at night. */
    static final class Glow extends EyesLayer<KrillSwarmRenderState,KrillSwarmModel> {
        Glow(RenderLayerParent<KrillSwarmRenderState,KrillSwarmModel> parent) {super(parent);}
        @Override public void submit(PoseStack pose,SubmitNodeCollector collector,int light,KrillSwarmRenderState state,float yaw,float pitch) {
            if(state.night&&hasMembers(state)) super.submit(pose,collector,light,state,yaw,pitch);
        }
        @Override public RenderType renderType() {return RenderTypes.eyes(GLOW);}
    }
}
