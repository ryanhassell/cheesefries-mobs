package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.mob.GatherGoal;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Hagfish;

import java.util.WeakHashMap;

/** MORE FAUNA MF-I14. Draws a hagfish with its picked look ({@link HagfishModel}, look B) and its one skin,
 *  {@code textures/entity/hagfish/hagfish.png} (32 x 16, Atlantic dusk). No young: a hagfish hatches as a small adult.
 *
 *  What it takes off the entity is the render contract of hagfish.md 9 ({@link HagfishRenderState}): the pose, the eased bury and knot, the
 *  bite, the body wave and the UUID's {@code individual}. The pose is not drawn as a snap: the renderer keeps, for each hagfish, the pose it
 *  came from and the tick the change began, and the model mixes the two over {@link HagfishModel#EASE_TICKS} ticks. Out of the water it lies
 *  on its side as vanilla's fish do (the body's side-to-side yaw then arches it along the ground); the slime cloud is the entity's own
 *  ({@code StrikeBurst.onEvent}, near a player only), not drawn here. */
public final class HagfishRenderer extends MobRenderer<Hagfish,HagfishRenderState,HagfishModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"hagfish"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/hagfish/hagfish.png");
    public static final float SHADOW=.1F;

    public HagfishRenderer(EntityRendererProvider.Context context) {
        super(context,new HagfishModel(context.bakeLayer(LAYER)),SHADOW);
    }

    @Override public Identifier getTextureLocation(HagfishRenderState state) {return TEXTURE;}
    @Override public HagfishRenderState createRenderState() {return new HagfishRenderState();}

    /** Smooth the two-tick gather updates without playing a missed bite backwards on reset. */
    record Seen(Hagfish.Pose pose,Hagfish.Pose prior,float since,float from,float bite,float received) {
        float sample(float now) {
            return Mth.lerp(Math.clamp((now-received)*.5F,0F,1F),from,bite);
        }
        static Seen update(Seen old,Hagfish.Pose pose,float now,float phase) {
            float bite=pose==Hagfish.Pose.FEED?phase:0F;
            if(old==null||now<old.received) return new Seen(pose,pose,now-HagfishModel.EASE_TICKS,bite,bite,now);
            if(old.pose!=pose) {
                // Between consecutive mouthfuls the gather phase briefly goes to zero. Reverse the
                // unfinished blend instead of snapping all the way to the resting or swimming curve.
                float since=now;
                if(pose==Hagfish.Pose.FEED&&old.prior==pose&&(old.pose==Hagfish.Pose.LIE||old.pose==Hagfish.Pose.SWIM))
                    since-=(1-blendOf(now-old.since))*HagfishModel.EASE_TICKS;
                return new Seen(pose,old.pose,since,bite,bite,now);
            }
            if(bite==old.bite) return old;
            float from=bite>old.bite&&bite-old.bite<=2.01F/GatherGoal.BITE
                    ?old.sample(now):bite;
            return new Seen(pose,old.prior,old.since,from,bite,now);
        }
    }
    private final WeakHashMap<Hagfish,Seen> seen=new WeakHashMap<>();

    @Override public void extractRenderState(Hagfish entity,HagfishRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.pose=entity.pose();
        state.buried=entity.buried(partialTicks);
        state.knot=entity.knot(partialTicks);
        state.wave=entity.wave(partialTicks);
        state.individual=entity.individual();
        float now=entity.tickCount+partialTicks;
        var was=Seen.update(seen.get(entity),state.pose,now,entity.bite());
        state.bite=was.sample(now);
        seen.put(entity,was);
        state.prior=was.prior;
        state.blend=blendOf(now-was.since);
    }

    /** Pure: how far a change of pose has run after {@code ticks}. */
    public static float blendOf(float ticks) {return Math.clamp(ticks/HagfishModel.EASE_TICKS,0F,1F);}

    @Override protected void setupRotations(HagfishRenderState state,PoseStack pose,float bodyRot,float scale) {
        super.setupRotations(state,pose,bodyRot,scale);
        if(!state.isInWater) {
            // Vanilla's fish out of water: a small turn, then on the side.
            pose.translate(.1F,.1F,-.1F);
            pose.rotateDegrees(com.mojang.math.Axis.ZP,90F);
        }
    }
}
