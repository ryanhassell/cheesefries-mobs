package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BrineShrimpSwarm;

/** SMALL FAUNA 2.17 (SF2-23, installed by SF2-55). Draws a brine shrimp swarm with the picked look B ({@link BrineShrimpSwarmModel}): one entity,
 *  one model of up to 16 shrimp (round 2), belly up, none drawn beyond the cull distance ({@link SwarmDraw}). The leg fringe's shimmer is the
 *  skin toggling between two frames every {@link #BEAT} ticks. */
public final class BrineShrimpSwarmRenderer extends MobRenderer<BrineShrimpSwarm,BrineShrimpSwarmRenderState,BrineShrimpSwarmModel> {
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/brine_shrimp/brine_shrimp_swarm.png");
    static final Identifier TEXTURE_BEAT=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/brine_shrimp/brine_shrimp_swarm_beat.png");
    static final float SHADOW=0F;
    /** Ticks a leg-fringe skin frame holds (look B: "toggled every 3 ticks"). */
    public static final int BEAT=3;

    public BrineShrimpSwarmRenderer(EntityRendererProvider.Context context) {
        super(context,new BrineShrimpSwarmModel(context.bakeLayer(BrineShrimpSwarmModel.LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(BrineShrimpSwarmRenderState state,int count,int seed,float flee) {
        state.count=count;state.seed=seed;state.flee=flee;state.filtering=0;
    }
    /** Pure: which of the two skins is drawn at this age (the leg fringe's shimmer). */
    public static boolean beatFrame(float ageInTicks) {return ((int)Math.floor(ageInTicks/BEAT)&1)==1;}
    static boolean beatFrame(BrineShrimpSwarmRenderState state) {
        // Fan the same leg fringe faster while straining the water.
        return state.filtering>.5F&&state.flee<=0?((int)Math.floor(state.ageInTicks/2)&1)==1:beatFrame(state.ageInTicks);
    }
    // Skip only the empty model. Vanilla still handles names, leashes and shadows.
    @Override protected RenderType getRenderType(BrineShrimpSwarmRenderState state,boolean visible,boolean translucent,boolean glowing) {
        if(SwarmDraw.members(state.count,state.distanceToCameraSq,BrineShrimpSwarmModel.MEMBERS)==0) return null;
        return super.getRenderType(state,visible,translucent,glowing);
    }
    @Override public Identifier getTextureLocation(BrineShrimpSwarmRenderState state) {return beatFrame(state)?TEXTURE_BEAT:TEXTURE;}
    @Override public BrineShrimpSwarmRenderState createRenderState() {return new BrineShrimpSwarmRenderState();}
    @Override public void extractRenderState(BrineShrimpSwarm entity,BrineShrimpSwarmRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.swarmCount(),entity.swarmSeed(),entity.flee());
        state.filtering=entity.filtering(partialTicks);
    }
}
