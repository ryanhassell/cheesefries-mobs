package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.BioBayContent;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Anglerfish;

import java.util.WeakHashMap;

/** MORE FAUNA MF-I15. Draws an anglerfish with its picked look ({@link AnglerfishModel}, look A) and its one skin,
 *  {@code textures/entity/anglerfish/anglerfish.png} (32 x 32, matt umber; the base skin holds the bulb bright). The fish only GLOWS, with no
 *  moving light: the bulb's top, front and side texels are drawn again, fully bright, by a glow layer (the comb jelly's method,
 *  {@link CombJellyRenderer}), one of three sheets by pose ({@link Anglerfish.Pose#glow()}): DIM, LIT or BRIGHT, and none while it is startled
 *  (DARK). Near the camera, a lit bulb now and then gives off one {@code BIOLUMINESCENT_SPARK} (every {@link #SPARK_EVERY} ticks within
 *  {@link #SPARK_RANGE} blocks of the camera, only when the particle switch allows it), so the point of light reads at a distance.
 *
 *  What it takes off the entity is the render contract of anglerfish.md 9 ({@link AnglerfishRenderState}). A pose is not drawn as a snap:
 *  the renderer keeps, for each fish, the pose it came from and the tick the change began, and the model mixes the two over
 *  {@link AnglerfishModel#easeTicks}. Out of the water it lies on its side and flops, as vanilla's fish do. */
public final class AnglerfishRenderer extends MobRenderer<Anglerfish,AnglerfishRenderState,AnglerfishModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"anglerfish"),"main");
    public static final Identifier TEXTURE=tex("anglerfish");
    public static final float SHADOW=.15F;
    /** A spark every this many ticks from a lit bulb, within this many blocks of the camera. */
    public static final int SPARK_EVERY=40;
    public static final double SPARK_RANGE=16D;

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/anglerfish/"+name+".png");
    }
    /** The glow sheet of a glow level, or null for none (a startled fish draws no glow layer). */
    public static Identifier glowSheet(Anglerfish.Glow glow) {
        return switch(glow) {
            case DIM->tex("anglerfish_glow_dim");
            case LIT->tex("anglerfish_glow_lit");
            case BRIGHT->tex("anglerfish_glow_bright");
            case NONE->null;
        };
    }

    public AnglerfishRenderer(EntityRendererProvider.Context context) {
        super(context,new AnglerfishModel(context.bakeLayer(LAYER)),SHADOW);
        addLayer(new Glow(this));
    }

    @Override public Identifier getTextureLocation(AnglerfishRenderState state) {return TEXTURE;}
    @Override public AnglerfishRenderState createRenderState() {return new AnglerfishRenderState();}

    /** Per fish: the pose it is in, the one before it, the tick the change began, and the tick of its last spark. */
    private record Seen(Anglerfish.Pose pose,Anglerfish.Pose prior,float since,int spark) {}
    private final WeakHashMap<Anglerfish,Seen> seen=new WeakHashMap<>();

    @Override public void extractRenderState(Anglerfish entity,AnglerfishRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.pose=entity.pose();
        state.gulpTick=entity.gulpTick();
        state.swim=entity.swim();
        state.individual=entity.individual();
        state.inWater=entity.inWater();
        state.searchAge=entity.searchAge(partialTicks);
        state.searchWeight=entity.searchWeight(partialTicks);
        float now=entity.tickCount+partialTicks;
        var was=seen.get(entity);
        if(was==null) was=new Seen(state.pose,state.pose,now-AnglerfishModel.EASE_TICKS,-1);
        else if(was.pose!=state.pose) was=new Seen(state.pose,was.pose,now,was.spark);
        else if(now<was.since) was=new Seen(state.pose,state.pose,now-AnglerfishModel.EASE_TICKS,was.spark);
        state.prior=was.prior;
        state.poseAge=Math.max(0F,now-was.since);
        state.blend=blendOf(state.pose,state.poseAge);
        if(sparkDue(entity.tickCount,was.spark,state.individual,state.pose.glow(),state.distanceToCameraSq,ParticleSettings.enabled(BioBayContent.BIOLUMINESCENT_SPARK))) {
            var at=entity.bulb();
            entity.level().addParticle(BioBayContent.BIOLUMINESCENT_SPARK,at.x,at.y,at.z,0,.004,0);
            was=new Seen(was.pose,was.prior,was.since,entity.tickCount);
        }
        seen.put(entity,was);
    }

    /** Pure: how far a change into {@code pose} has run after {@code ticks}. */
    public static float blendOf(Anglerfish.Pose pose,float ticks) {
        return Math.max(0F,Math.min(1F,ticks/AnglerfishModel.easeTicks(pose)));
    }

    /** Pure: whether this fish gives a spark this tick. Every {@link #SPARK_EVERY} ticks, offset by the fish's own number so no two fish
     *  spark together, only while the glow is LIT or BRIGHT, only within {@link #SPARK_RANGE} blocks of the camera, only when the particle
     *  switch allows it, and never twice in one tick (the renderer is asked every frame). */
    public static boolean sparkDue(int tickCount,int lastSpark,float individual,Anglerfish.Glow glow,double distanceToCameraSq,boolean enabled) {
        if(!enabled||(glow!=Anglerfish.Glow.LIT&&glow!=Anglerfish.Glow.BRIGHT)) return false;
        if(distanceToCameraSq>SPARK_RANGE*SPARK_RANGE) return false;
        if(tickCount==lastSpark) return false;
        return Math.floorMod(tickCount,SPARK_EVERY)==Math.min(SPARK_EVERY-1,(int)(individual*SPARK_EVERY));
    }

    @Override protected void setupRotations(AnglerfishRenderState state,PoseStack pose,float bodyRot,float scale) {
        super.setupRotations(state,pose,bodyRot,scale);
        FishFlop.apply(state.isInWater,state.ageInTicks,pose,scale);
    }

    /** The glow sheet over the same model, fully lit: the pose's own sheet, nothing in the dark pose. */
    static final class Glow extends RenderLayer<AnglerfishRenderState,AnglerfishModel> {
        Glow(RenderLayerParent<AnglerfishRenderState,AnglerfishModel> parent) {super(parent);}
        @Override public void submit(PoseStack pose,SubmitNodeCollector collector,int light,AnglerfishRenderState state,float yaw,float pitch) {
            var sheet=glowSheet(state.pose.glow());
            if(sheet!=null)
                collector.order(1).submitModel(getParentModel(),state,pose,RenderTypes.eyes(sheet),light,OverlayTexture.NO_OVERLAY,state.outlineColor);
        }
    }
}
