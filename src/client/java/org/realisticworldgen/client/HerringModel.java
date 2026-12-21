package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;

/** SMALL FAUNA SF-10 look B, installed by SF-29: the herring, SEVEN parts, salmon-built, 12 long.
 *
 *  <pre>
 *   body     2 x 4 x 4, the spine's front hinge
 *   head     2 x 3 x 3 on the body's front
 *   rear     1 x 3 x 2, a second hinge in the spine, carrying
 *   caudal   a plane 0 x 6 x 3 (the deep fork is cut in the skin with alpha)
 *   dorsal   a plane 0 x 2 x 3
 *   pectoral two planes 0 x 2 x 3 laid on the flanks
 *  </pre>
 *  The eye is ONE painted texel; the lower jaw, the gill plate and the pelvic and anal hints are painted. The livery is a hard
 *  dark blue-green back line over bright silver flanks with a light row, and a white belly. The FLASH skin is the same net with
 *  the flank near white: the renderer swaps it in when a turning fish rolls ({@code flash > .5}).
 *
 *  The motion answers every state the entity sets: the school swim (a wave running from the head to the fork, the tail a beat
 *  behind the body, the head the stillest thing), the banked turn and its flash (the body rolls onto its flank by {@code flash}),
 *  and the bait ball or a fright ({@code flee}: the beat shivers three times as fast, the dorsal laid, the pectorals clamped).
 *  {@link #pose} is the pure half (the numbers, over the render state); {@link #setupAnim} puts them on the parts. */
public final class HerringModel extends EntityModel<HerringRenderState> {
    /** One school beat: twelve ticks. A bait ball shivers three times as fast. */
    public static final float BEAT=Mth.TWO_PI/12F;
    static final float BODY_Y=20.5F;
    private final ModelPart body,head,rear,caudal,dorsal,pectL,pectR;

    /** Everything the model applies to its parts, in radians (the dorsal's scale is a factor, the lift is model units up). */
    public record Pose(float lift,float bodyYaw,float bodyRoll,float bodyPitch,float headYaw,float tailYaw,float caudalYaw,
                       float dorsalRoll,float dorsalScale,float pectLYaw,float pectRYaw,float pectLRoll,float pectRRoll) {}

    public HerringModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        rear=body.getChild("rear");
        caudal=rear.getChild("caudal");
        dorsal=body.getChild("dorsal");
        pectL=body.getChild("pectoral_left");
        pectR=body.getChild("pectoral_right");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(10,0).addBox(-1,-2,-2,2,4,4),PartPose.offset(0,BODY_Y,0));
        body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(0,0).addBox(-1,-2,-3,2,3,3),PartPose.offset(0,0,-2));
        var rear=body.addOrReplaceChild("rear",CubeListBuilder.create().texOffs(22,0).addBox(-.5F,-1.5F,0,1,3,2),PartPose.offset(0,0,2));
        rear.addOrReplaceChild("caudal",CubeListBuilder.create().texOffs(22,5).addBox(0,-3,0,0,6,3),PartPose.offset(0,0,2));
        body.addOrReplaceChild("dorsal",CubeListBuilder.create().texOffs(0,6).addBox(0,-2,0,0,2,3),PartPose.offset(0,-2,-1.5F));
        body.addOrReplaceChild("pectoral_left",CubeListBuilder.create().texOffs(0,11).addBox(0,0,0,0,2,3),PartPose.offset(1.05F,0,-1.5F));
        body.addOrReplaceChild("pectoral_right",CubeListBuilder.create().texOffs(6,11).addBox(0,0,0,0,2,3),PartPose.offset(-1.05F,0,-1.5F));
        return LayerDefinition.create(mesh,32,16);
    }

    /** The pose of one frame. Pure over the render state. A wave is the swim's beat blended into the ball's shiver by {@code flee}
     *  (two sines added, so the phase never jumps when a fish is balled); {@code lag} is a delay in radians of the swim beat. */
    public static Pose pose(HerringRenderState st) {
        float tau=Mth.TWO_PI,t=st.ageInTicks;
        float ind=Math.clamp(st.individual,0,1);
        float swim=Math.clamp(st.swim,0,1),fold=Math.clamp(st.flee,0,1),flash=Math.clamp(st.flash,0,1);
        float bank=flash*st.turnSide;
        float beat=BEAT*t+ind*tau;
        // A fish out of water thrashes harder, as vanilla's do.
        float amp=(.55F+.45F*swim)*(.9F+.2F*ind)*(1F+.25F*flash)*(st.inWater?1F:1.5F);
        // Positive yaw brings the snout toward local -X. Roll the dorsal that way too,
        // with the existing rear and fork hinges trailing the turn.
        float yaw=.16F*bank;
        // A rolled fish beats its tail up and down, and the tail is the lever: the body rises a little as it rolls, so the
        // swinging fork never dips under the floor of the fish's own box (the studio's check).
        float roll=-.8F*bank+.10F*fold*Mth.sin(beat*6F+ind*tau);
        // At level roll the alarm pitch puts the fork lowest. Trade that small lift for the bank lift.
        float lift=.6F*flash+(st.inWater?.47F*fold*(1F-flash):0F);
        float pitch=-.10F*fold+.025F*Mth.sin(beat+.6F);

        float bodyYaw=.07F*amp*wave(beat,fold,0F)+yaw;
        float headYaw=-.09F*amp*wave(beat,fold,.2F)+.5F*yaw;
        float tailYaw=.22F*amp*wave(beat,fold,-.9F)-.4F*yaw;
        float caudalYaw=.42F*amp*wave(beat,fold,-1.8F)-.3F*yaw;
        float dorsalRoll=(1-.8F*fold)*.10F*Mth.sin(beat*.5F+2F);
        float out=(1-.85F*fold)*(.07F+.06F*Mth.sin(beat*.5F+1F));
        return new Pose(lift,bodyYaw,roll+.02F*Mth.sin(beat*.5F+1F),pitch,headYaw,tailYaw,caudalYaw,
                dorsalRoll,1-.55F*fold,out,-out*.9F,-.04F+.05F*Mth.sin(beat+2F),.04F-.05F*Mth.sin(beat+2.4F));
    }

    /** The swim's wave at {@code lag} radians behind, and the ball's shiver (three times the frequency, the same delay in TIME)
     *  1.3 times as strong, mixed by {@code fold}. */
    static float wave(float beat,float fold,float lag) {
        return (1-fold)*Mth.sin(beat+lag)+fold*1.3F*Mth.sin(3F*(beat+lag));
    }

    @Override public void setupAnim(HerringRenderState st) {
        super.setupAnim(st);
        var p=pose(st);
        body.y=BODY_Y-p.lift();
        body.yRot=p.bodyYaw();body.zRot=p.bodyRoll();body.xRot=p.bodyPitch();
        head.yRot=p.headYaw();
        rear.yRot=p.tailYaw();caudal.yRot=p.caudalYaw();
        dorsal.zRot=p.dorsalRoll();dorsal.yScale=p.dorsalScale();
        pectL.yRot=p.pectLYaw();pectR.yRot=p.pectRYaw();
        pectL.zRot=p.pectLRoll();pectR.zRot=p.pectRRoll();
    }
}
