package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.Narwhal;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** R364. Draws a narwhal with its model ({@link NarwhalModel}) and its authored skin.
 *
 *  The stand-on-its-tail pose at a breathing hole is the MODEL's, about the body's own axis, and not a rotation on
 *  the pose stack: a rotation here turns the model about the floor of the collision box, which for an animal four
 *  metres long would swing most of it through the sea bed. The one thing left here is the swimming pitch, which is
 *  what makes it go down and come up nose first. */
public final class NarwhalRenderer extends MobRenderer<Narwhal,NarwhalRenderState,NarwhalModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"narwhal"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/narwhal.png");

    public NarwhalRenderer(EntityRendererProvider.Context context) {
        super(context,new NarwhalModel(context.bakeLayer(LAYER)),.7F);
    }
    // The tusk reaches three blocks forward at rest and rises above the animal at an ice hole.
    static AABB visibleBounds(AABB box,float size) {return box.inflate(3.25*size);}
    @Override protected AABB getBoundingBoxForCulling(Narwhal entity,float partialTicks) {
        return visibleBounds(super.getBoundingBoxForCulling(entity,partialTicks),entity.getScale());
    }

    @Override public Identifier getTextureLocation(NarwhalRenderState state) {return TEXTURE;}
    @Override public NarwhalRenderState createRenderState() {return new NarwhalRenderState();}
    @Override public void extractRenderState(Narwhal entity,NarwhalRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.work=entity.working();
        state.phase=entity.phase();
        state.up=Mth.lerp(partialTicks,entity.upO,entity.up);
        state.sweep=Mth.lerp(partialTicks,entity.sweepO,entity.sweep);
        state.stunSweep=Mth.lerp(partialTicks,entity.stunSweepO,entity.stunSweep);
        state.answer=Mth.lerp(partialTicks,entity.answerO,entity.answer);
        state.tusked=entity.tusked();
        state.twinTusked=state.tusked&&entity.twinTusked();
        state.individual=MobAnimations.individual(entity.getUUID());
    }
}
