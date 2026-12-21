package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.Whale;

/** The model owns all swimming transforms, including pitch about the spine. */
public final class WhaleRenderer extends MobRenderer<Whale,WhaleRenderState,WhaleModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"whale"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/whale.png");

    public WhaleRenderer(EntityRendererProvider.Context context) {
        super(context,new WhaleModel(context.bakeLayer(LAYER)),2.6F);
    }
    @Override public Identifier getTextureLocation(WhaleRenderState state) {return TEXTURE;}
    static AABB visibleBounds(AABB box) {return visibleBounds(box,1);}
    static AABB visibleBounds(AABB box,float size) {
        // In a breach the low flukes stay near the water while the head rises
        // above the ordinary horizontal reach of the fourteen-block body.
        return box.inflate(8*size).expandTowards(0,2*size,0);
    }

    @Override protected AABB getBoundingBoxForCulling(Whale whale,float partialTicks) {
        return visibleBounds(super.getBoundingBoxForCulling(whale,partialTicks),whale.getScale()*whale.getAgeScale());
    }

    @Override public WhaleRenderState createRenderState() {return new WhaleRenderState();}
    @Override public void extractRenderState(Whale entity,WhaleRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        copyMotion(entity,state,partialTicks);
    }

    static void copyMotion(Whale entity,WhaleRenderState state,float partialTicks) {
        state.work=entity.working();
        state.leftRoll=entity.leftRoll();
        state.phase=entity.visualPhase(partialTicks);
        state.release=entity.release(partialTicks);
        state.up=Mth.lerp(partialTicks,entity.upO,entity.up);
        state.roll=Mth.lerp(partialTicks,entity.rollO,entity.roll);
        state.leap=Mth.lerp(partialTicks,entity.leapO,entity.leap);
        state.lunging=Mth.lerp(partialTicks,entity.lungingO,entity.lunging);
        state.gulp=Mth.lerp(partialTicks,entity.gulpO,entity.gulp);
        state.stroke=entity.motion.stroke(partialTicks);
        state.effort=entity.motion.effort(partialTicks);
        state.turn=entity.motion.turn(partialTicks);
        state.pitch=entity.motion.pitch(partialTicks);
        state.individual=MobAnimations.individual(entity.getUUID());
    }
}
