package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Archerfish;

/** SMALL FAUNA 2.14 (SF-30). Draws an archerfish with the picked look ({@link ArcherfishModel}) in its one skin,
 *  {@code textures/entity/archerfish/archerfish.png} (32 x 32, the drawing in the top 22 rows). The renderer copies the animal's render contract (the eased public
 *  floats of {@link Archerfish}) into an {@link ArcherfishRenderState} and nothing else: the pure part is {@link #fill}, so the
 *  mapping is tested without an entity. Scale 1.0 (the model is 14 units, .875 of a block, long); out of water it lies on its side
 *  and thrashes, as a vanilla fish does. */
public final class ArcherfishRenderer extends MobRenderer<Archerfish,ArcherfishRenderState,ArcherfishModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"archerfish"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/archerfish/archerfish.png");
    static final float SHADOW=.15F;

    public ArcherfishRenderer(EntityRendererProvider.Context context) {
        super(context,new ArcherfishModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. Out of water the tail beats flat out. */
    public static void fill(ArcherfishRenderState state,float aim,float spit,float surface,float flee,float swim,float beat,
                            boolean inWater,float individual) {
        state.aim=aim;state.spit=spit;state.surface=surface;state.flee=flee;
        state.swim=inWater?swim:1F;
        state.beat=beat;state.individual=individual;
    }

    @Override public Identifier getTextureLocation(ArcherfishRenderState state) {return TEXTURE;}
    @Override public ArcherfishRenderState createRenderState() {return new ArcherfishRenderState();}
    @Override public void extractRenderState(Archerfish entity,ArcherfishRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,Mth.lerp(partialTicks,entity.aimO,entity.aim),Mth.lerp(partialTicks,entity.spitO,entity.spit),
                Mth.lerp(partialTicks,entity.surfaceO,entity.surface),Mth.lerp(partialTicks,entity.fleeO,entity.flee),
                Mth.lerp(partialTicks,entity.swimEO,entity.swimE),Mth.lerp(partialTicks,entity.beatO,entity.beat),
                entity.isInWater(),MobAnimations.individual(entity.getUUID()));
    }
    @Override protected void setupRotations(ArcherfishRenderState state,PoseStack pose,float bodyRot,float scale) {
        super.setupRotations(state,pose,bodyRot,scale);
        if(!state.isInWater) {
            pose.translate(.1F,.1F,-.1F);
            pose.rotateDegrees(Axis.ZP,90F);
        }
    }
}
