package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.realisticworldgen.client.FreshwaterMusselRenderState.Kind;
import org.realisticworldgen.client.FreshwaterMusselRenderState.Pose;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.FreshwaterMussel;
import org.realisticworldgen.fabric.fauna.FreshwaterMusselContent;

import java.util.WeakHashMap;

/** MORE FAUNA MF-I19. Draws a freshwater mussel with its picked look ({@link FreshwaterMusselModel}, look A) and one of two skins,
 *  {@code textures/entity/freshwater_mussel/pearl.png} or {@code swan.png} (32 x 16), by the entity's synced kind.
 *
 *  <p>The entity is a plain {@code Entity} (a {@code Crawler}), so this is an {@link EntityRenderer} on the render contract
 *  {@link FreshwaterMusselRenderState}. What it takes off the entity: the pose (CLAMPED while its flag is up, PLOUGH while it ploughs),
 *  {@code gape} (the Crawler's eased {@code shut}, inverted), {@code bury} (the entity's eased units, lerped), the kind, the local
 *  winter and the UUID's {@code individual}. Two values the entity does not ease for a drawing are eased here, kept between frames
 *  (the render state is new every frame): {@code siphon} snaps in within {@link #IN_TICKS} and comes out over {@link #OUT_TICKS}
 *  (freshwater_mussel.md M4, look A), and {@code rock}, the lean into a plough bout over {@link #ROCK_TICKS}.
 *
 *  <p>PLACEMENT. The model faces the way a model does, -z; a mussel's SIPHON end is its posterior, +x, and the entity's
 *  {@link FreshwaterMussel#SIPHON_OFFSET} (where the motes aim) is ahead of its heading. So {@link #place} turns the model a quarter
 *  so the siphon points along the heading, and sits the shell {@link #SHELL_BACK} unit behind the entity's middle so the siphon's
 *  tip lands on that point (M5: within a unit). COST: three boxes, drawn inside the entity renderer's own distance and frustum rules. */
public final class FreshwaterMusselRenderer extends EntityRenderer<FreshwaterMussel,FreshwaterMusselRenderState> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"freshwater_mussel"),"main");
    public static final Identifier PEARL=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/freshwater_mussel/pearl.png"),
            SWAN=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/freshwater_mussel/swan.png");
    /** The siphon draws in within 3 ticks and comes out over 20; the shell rocks over for a plough bout in 12. */
    public static final float IN_TICKS=3F,OUT_TICKS=20F,ROCK_TICKS=12F;
    /** Units the shell sits behind the entity's middle along its heading. */
    public static final float SHELL_BACK=1F;
    /** The model's lift above the entity's feet (the same lift a living entity's model gets). */
    private static final float LIFT=1.501F;

    private final FreshwaterMusselModel model;
    /** Per mussel: the eased siphon, the eased rock and the tick they were last moved at. */
    private final WeakHashMap<FreshwaterMussel,float[]> eased=new WeakHashMap<>();

    public FreshwaterMusselRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=0;shadowStrength=0;
        model=new FreshwaterMusselModel(context.bakeLayer(LAYER));
    }

    public static Identifier texture(Kind kind) {return kind==Kind.SWAN?SWAN:PEARL;}

    @Override public FreshwaterMusselRenderState createRenderState() {return new FreshwaterMusselRenderState();}

    @Override public void extractRenderState(FreshwaterMussel mussel,FreshwaterMusselRenderState state,float partialTicks) {
        super.extractRenderState(mussel,state,partialTicks);
        boolean ploughing=mussel.ploughing(),shut=mussel.withdrawn();
        state.pose=ploughing?Pose.PLOUGH:shut?Pose.CLAMPED:Pose.OPEN;
        state.kind=mussel.kind()==FreshwaterMusselContent.Kind.SWAN?Kind.SWAN:Kind.PEARL;
        state.gape=1F-Mth.lerp(partialTicks,mussel.shutO,mussel.shut);
        state.bury=Mth.lerp(partialTicks,mussel.buryO,mussel.bury);
        state.yaw=Mth.rotLerp(partialTicks,mussel.yRotO,mussel.getYRot());
        state.winter=mussel.winter();
        state.individual=mussel.individual();
        state.plough=ploughing?((mussel.tickCount+partialTicks)/PLOUGH_CYCLE+state.individual)%1F:0F;
        float now=mussel.tickCount+partialTicks;
        var e=eased.computeIfAbsent(mussel,m->new float[]{shut||ploughing?0F:1F,ploughing?1F:0F,now});
        float dt=now-e[2];
        if(dt<0F||dt>40F) {e[0]=shut||ploughing?0F:1F;e[1]=ploughing?1F:0F;dt=0F;}
        e[0]=siphonStep(e[0],shut||ploughing,dt);
        e[1]=rockStep(e[1],ploughing,dt);
        e[2]=now;
        state.siphon=e[0];state.rock=e[1];
    }
    /** Ticks of one foot cycle of a plough bout. */
    public static final float PLOUGH_CYCLE=60F;

    /** The siphon after {@code dt} ticks: toward 0 (in) at 1/{@link #IN_TICKS} a tick when {@code shut}, toward 1 (out) at 1/{@link #OUT_TICKS}. Pure. */
    public static float siphonStep(float siphon,boolean shut,float dt) {
        return shut?Math.max(0F,siphon-dt/IN_TICKS):Math.min(1F,siphon+dt/OUT_TICKS);
    }
    /** The rock into a plough bout after {@code dt} ticks, at 1/{@link #ROCK_TICKS} a tick either way. Pure. */
    public static float rockStep(float rock,boolean ploughing,float dt) {
        return ploughing?Math.min(1F,rock+dt/ROCK_TICKS):Math.max(0F,rock-dt/ROCK_TICKS);
    }

    /** The turn that puts the model's front (its -z) on the crawler's heading {@code (-sin yaw, cos yaw)}: the same turn a living
     *  entity gets. Pure. */
    public static Quaternionf headingRotation(float yawDegrees) {return new Quaternionf().rotationY((float)Math.toRadians(180F-yawDegrees));}

    /** The pose stack the model is drawn under, from the entity's feet: the heading turn, the shell's step back along the heading,
     *  the quarter turn that points the siphon (the model's +x) along the heading, and the flip and lift every model gets (the models
     *  are authored y down from the floor). Pure over the stack, so a test places the model the way the game does. */
    public static void place(PoseStack pose,float yawDegrees) {
        pose.rotate(headingRotation(yawDegrees));
        pose.translate(0F,0F,SHELL_BACK/16F);
        pose.rotate(new Quaternionf().rotationY((float)Math.toRadians(-90F)));
        pose.scale(-1F,-1F,1F);
        pose.translate(0F,-LIFT,0F);
    }

    @Override public void submit(FreshwaterMusselRenderState state,PoseStack pose,SubmitNodeCollector collector,CameraRenderState camera) {
        if(state.isInvisible) return;
        pose.pushPose();
        place(pose,state.yaw);
        collector.submitModel(model,state,pose,MorphTextures.skin(state,texture(state.kind)),state.lightCoords,OverlayTexture.NO_OVERLAY,state.outlineColor);
        pose.popPose();
    }
}
