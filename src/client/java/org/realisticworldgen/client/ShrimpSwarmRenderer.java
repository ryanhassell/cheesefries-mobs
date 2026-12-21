package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.ShrimpSwarm;

/** SMALL FAUNA 2.15 (SF-26). Draws a shrimp swarm with the picked look ({@link ShrimpSwarmModel}): one entity, one model of up to twelve
 *  shrimp, none drawn beyond the cull distance ({@link SwarmDraw}). One 16 x 32 sheet, {@code textures/entity/shrimp/shrimp.png}.
 *
 *  The renderer copies the animal's render contract (its count, its seed and the scatter's age) into a
 *  {@link ShrimpSwarmRenderState} and nothing else; the pure part is {@link #fill}. The scatter's age is the entity's own client
 *  count (smooth, where the synchronised flee comes in tenths) in the look's time. */
public final class ShrimpSwarmRenderer extends MobRenderer<ShrimpSwarm,ShrimpSwarmRenderState,ShrimpSwarmModel> {
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/shrimp/shrimp.png");
    static final float SHADOW=.25F;

    public ShrimpSwarmRenderer(EntityRendererProvider.Context context) {
        super(context,new ShrimpSwarmModel(context.bakeLayer(ShrimpSwarmModel.LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. {@code scatterAge} is game ticks since the scare, or negative at rest. */
    public static void fill(ShrimpSwarmRenderState state,int count,int seed,float scatterAge) {
        state.count=count;state.seed=seed;
        state.since=scatterAge<0?-1F:scatterAge*ShrimpSwarmLayout.LOOK_PER_TICK;
    }

    // Skip only the empty model. Vanilla still handles names, leashes and shadows.
    @Override protected RenderType getRenderType(ShrimpSwarmRenderState state,boolean visible,boolean translucent,boolean glowing) {
        if(SwarmDraw.members(state.count,state.distanceToCameraSq)==0) return null;
        return super.getRenderType(state,visible,translucent,glowing);
    }
    @Override public Identifier getTextureLocation(ShrimpSwarmRenderState state) {return TEXTURE;}
    @Override public ShrimpSwarmRenderState createRenderState() {return new ShrimpSwarmRenderState();}
    @Override public void extractRenderState(ShrimpSwarm entity,ShrimpSwarmRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.swarmCount(),entity.swarmSeed(),entity.scatterAge(partialTicks));
    }
}
