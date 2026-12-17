package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.Whale;

/** R319, R334. Draws a great whale with its model ({@link WhaleModel}) and its authored skin.
 *
 *  THE SHADOW RADIUS IS THE ONLY NUMBER HERE AND THERE IS NO SCALE. An entity renderer's scale is the usual way a big
 *  animal is made big, and it is exactly what R334 forbids for this one: scaling the model scales its texels, and a
 *  whale drawn at four times scale has texels four times the size of the world's. So the model is built at its true
 *  size instead -- 222 units of mesh and a 512 by 256 skin -- and this class does nothing but hand it over.
 *
 *  Everything about how the animal is TURNED is the model's, about the body's own axis, and not a rotation on the
 *  pose stack: a rotation here turns the model about the floor of the collision box, which for a fourteen-block
 *  animal swings most of it through the sea bed. That was learned on the narwhal at a quarter of this size. */
public final class WhaleRenderer extends MobRenderer<Whale,WhaleRenderState,WhaleModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"whale"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/whale.png");

    public WhaleRenderer(EntityRendererProvider.Context context) {
        super(context,new WhaleModel(context.bakeLayer(LAYER)),2.6F);
    }
    @Override public Identifier getTextureLocation(WhaleRenderState state) {return TEXTURE;}
    // The tail can be visible after the centre and the collision box leave the view.
    @Override protected net.minecraft.world.phys.AABB getBoundingBoxForCulling(Whale whale,float partialTicks) {
        return super.getBoundingBoxForCulling(whale,partialTicks).inflate(8);
    }

    @Override public WhaleRenderState createRenderState() {return new WhaleRenderState();}
    @Override public void extractRenderState(Whale entity,WhaleRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.work=entity.working();
        state.phase=entity.visualPhase(partialTicks);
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
