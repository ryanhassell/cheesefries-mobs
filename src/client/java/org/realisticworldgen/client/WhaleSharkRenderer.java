package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.WhaleShark;

public final class WhaleSharkRenderer extends AgeableMobRenderer<WhaleShark,WhaleSharkRenderer.State,WhaleSharkModel> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"whale_shark");
    static final ModelLayerLocation ADULT=new ModelLayerLocation(ID,"main"), PUP=new ModelLayerLocation(ID,"pup");
    static final Identifier SKIN=ID.withPath("textures/entity/whale_shark.png");
    static final Identifier YOUNG=ID.withPath("textures/entity/whale_shark_pup.png");

    public static final class State extends LivingEntityRenderState {
        public float feeding, dive, bend, beat;
    }

    static void registerLayers() {
        ModelLayerRegistry.registerModelLayer(ADULT,()->WhaleSharkModel.layer(false));
        ModelLayerRegistry.registerModelLayer(PUP,()->WhaleSharkModel.layer(true));
    }
    public WhaleSharkRenderer(EntityRendererProvider.Context context) {
        super(context,new WhaleSharkModel(context.bakeLayer(ADULT)),new WhaleSharkModel(context.bakeLayer(PUP)),.8F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State s) {return s.isBaby?YOUNG:SKIN;}
    @Override protected float getShadowRadius(State state) {return state.isBaby?.32F:.8F;}
    @Override protected AABB getBoundingBoxForCulling(WhaleShark e,float partial) {
        return super.getBoundingBoxForCulling(e,partial).inflate(e.pup()?2.6:6.2);
    }
    @Override public void extractRenderState(WhaleShark e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.isBaby=e.pup();
        s.feeding=e.feedingTicks()>0?e.feedingTicks()+partial:0;
        s.dive=Mth.lerp(partial,e.diveO,e.dive);
        s.bend=Mth.lerp(partial,e.bendO,e.bend);
        s.beat=Mth.lerp(partial,e.beatO,e.beat)+(e.getUUID().getLeastSignificantBits()&255)*Mth.TWO_PI/256;
    }
}
