package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/** R348, R334. The flying fish. The silhouette is the animal: a slim tapering body a block long, a deep forked tail whose
 *  LOWER lobe is half again the upper one (that lobe is the sculling tip, and its length is why the fish can stay up), and
 *  the two pairs of wings a four-winged Exocoetid carries -- pectorals nearly as long as the body and a second, smaller pair
 *  at the belly. Nothing is a stack of squares on one axis: the head is shallower than the body and set forward on it, the
 *  peduncle narrower than both, and every fin is a flat plane drawn from both sides.
 *
 *  Three poses, eased between by the entity rather than switched: swimming, with the wings folded back along the flanks and
 *  a wave running down the spine; gliding, the wings thrown open with the tips raised and the body held rigid; and the scull,
 *  the lower lobe of the tail beating four times as fast as anything else while the rest of the animal holds still. The
 *  resting pose is deliberately not symmetric -- the two pectorals sit at different angles and beat out of phase, as do the
 *  pelvics -- and the gills work, faintly, all the time. */
public final class FlyingFishModel extends EntityModel<FlyingFishRenderState> {
    /** The wings folded back along the flank, and thrown open. A folded pectoral is not a plank held out sideways: the fin
     *  turns up on edge (FOLD_EDGE, about a right angle on its own axis) so it lies flat against the flank, and then sweeps
     *  back from the shoulder (FOLD_YAW). Open, it lies flat on the air with a little dihedral at the tip. */
    static final float FOLD_EDGE=.55F,FOLD_YAW=1.45F,OPEN_YAW=.12F,OPEN_ROLL=-.20F;
    /** What is left of a wing's span when it is folded: a fin collapses along its rays rather than staying its full size. */
    static final float FOLD_SPAN=.40F;
    static final float PELVIC_FOLD=1.00F,PELVIC_OPEN=.18F;
    private final ModelPart body,head,dorsal,peduncle,caudal,lowerLobe;
    private final ModelPart pectoralLeft,pectoralRight,pelvicLeft,pelvicRight,tipLeft,tipRight;

    public FlyingFishModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        body=root.getChild("body");
        head=body.getChild("head");
        dorsal=body.getChild("dorsal");
        pectoralLeft=body.getChild("pectoral_left");
        pectoralRight=body.getChild("pectoral_right");
        tipLeft=pectoralLeft.getChild("tip");
        tipRight=pectoralRight.getChild("tip");
        pelvicLeft=body.getChild("pelvic_left");
        pelvicRight=body.getChild("pelvic_right");
        peduncle=body.getChild("peduncle");
        caudal=peduncle.getChild("caudal");
        lowerLobe=caudal.getChild("lower_lobe");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // Second pass, from play: this fish was as long as vanilla's salmon and read as a plank. A flying fish is a
        // hand-sized animal, so the whole model is now eleven units nose to tail tip against a cod's fifteen, and every
        // box shrank with it. One texel is still one model unit, which is why the skin shrank to 32 by 16 rather than
        // keeping detail a fish this size has no room for (R334).
        // The body hangs at 21 and not at the middle of the box, because the lowest texel of this animal is the tip of the
        // lower tail lobe three units under it, and THAT is what has to stand on the floor of the collision box.
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1.5F,-1.5F,-2,3,3,4),PartPose.offset(0,21,0));
        // The head is narrower and shallower than the body and set forward of it, so the profile tapers into the snout.
        body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(14,0).addBox(-1,-1,-2,2,2,2),PartPose.offset(0,-.2F,-2));
        body.addOrReplaceChild("dorsal",CubeListBuilder.create().texOffs(14,4).addBox(0,-2,0,0,2,2),PartPose.offset(0,-1F,.5F));
        // The wings. Two planes each, an inner and a narrower outer one hinged at the elbow: the taper is built rather than
        // painted as transparency, so the silhouette is the same from both sides, and the outer half can trail the inner one
        // a beat late the way a real fin does.
        var pectoralLeft=body.addOrReplaceChild("pectoral_left",CubeListBuilder.create().texOffs(0,8).addBox(0,0,-1,3,0,3),
                PartPose.offsetAndRotation(1.6F,.3F,-1,FOLD_EDGE,-FOLD_YAW,0));
        pectoralLeft.addOrReplaceChild("tip",CubeListBuilder.create().texOffs(9,8).addBox(0,0,-1,2,0,2),PartPose.offset(3,0,0));
        var pectoralRight=body.addOrReplaceChild("pectoral_right",CubeListBuilder.create().texOffs(0,11).mirror().addBox(-3,0,-1,3,0,3),
                PartPose.offsetAndRotation(-1.6F,.3F,-1,FOLD_EDGE,FOLD_YAW,0));
        pectoralRight.addOrReplaceChild("tip",CubeListBuilder.create().texOffs(9,11).mirror().addBox(-2,0,-1,2,0,2),PartPose.offset(-3,0,0));
        body.addOrReplaceChild("pelvic_left",CubeListBuilder.create().texOffs(15,10).addBox(0,0,-1,2,0,2),
                PartPose.offsetAndRotation(1.1F,1.2F,1,FOLD_EDGE,-PELVIC_FOLD,0));
        body.addOrReplaceChild("pelvic_right",CubeListBuilder.create().texOffs(21,10).mirror().addBox(-2,0,-1,2,0,2),
                PartPose.offsetAndRotation(-1.1F,1.2F,1,FOLD_EDGE,PELVIC_FOLD,0));
        var peduncle=body.addOrReplaceChild("peduncle",CubeListBuilder.create().texOffs(22,0).addBox(-.5F,-.5F,0,1,1,2),PartPose.offset(0,0,2));
        // The fork, in two parts because they are not the same fin: the upper lobe is a rudder and the lower one, half again
        // as long, is the oar the fish sculls the air with. Each is a square plane whose skin cuts the raked blade out of it,
        // which is the only way a box gets a concave trailing edge -- and the notch between them IS the fork.
        var caudal=peduncle.addOrReplaceChild("caudal",CubeListBuilder.create().texOffs(18,4).addBox(0,-2,0,0,2,3),PartPose.offset(0,0,2));
        caudal.addOrReplaceChild("lower_lobe",CubeListBuilder.create().texOffs(24,4).addBox(0,0,0,0,3,3),PartPose.ZERO);
        return LayerDefinition.create(mesh,32,16);
    }

    @Override public void setupAnim(FlyingFishRenderState state) {
        super.setupAnim(state);
        float glide=state.glide,scull=state.scull,thrash=state.flop;
        float swim=Math.max(0,1-glide-thrash);
        float t=state.ageInTicks,ind=state.individual*Mth.TWO_PI;
        // The spine. A wave runs from the shoulder to the tail, each part later and wider than the one before it, and it dies
        // away as the wings open: a gliding fish holds itself rigid, which is what makes the glide read as a glide.
        float beat=t*.42F+ind;
        body.yRot+=swim*.055F*Mth.sin(beat);
        peduncle.yRot+=swim*.26F*Mth.sin(beat-.85F);
        caudal.yRot+=swim*.42F*Mth.sin(beat-1.6F);
        // The sculling tip: four times the frequency of anything else on the animal, and it is the only thing moving while it
        // runs, so a player reads the blur at the tail against a still fish.
        float fast=t*1.65F+ind;
        lowerLobe.yRot+=scull*.80F*Mth.sin(fast)+swim*(1-scull)*.22F*Mth.sin(beat-2.2F);
        lowerLobe.xRot+=scull*.16F*Mth.sin(fast*.5F);
        // The wings, folded to open. The two sides are given different phases and a hair of difference in their angles, so no
        // frame of this animal is mirror-symmetric.
        float flutterL=.05F*Mth.sin(t*.31F+ind),flutterR=.05F*Mth.sin(t*.29F+ind+2.1F);
        float yaw=Mth.lerp(glide,FOLD_YAW,OPEN_YAW),edge=Mth.lerp(glide,FOLD_EDGE,0),roll=glide*OPEN_ROLL;
        // A folded fin does not stay its full size and lie flat on the flank like a plank: it collapses along its own rays,
        // which is what the span scale is. Folded it is under half its span; thrown open it is the whole wing, and the
        // opening reads as an opening rather than as a plank swinging out.
        // A fin collapses in BOTH directions along its rays, not just in span: at this size a wing folded to full chord
        // stood off the flank like a sail, which is what the first render of the small fish showed.
        float span=Mth.lerp(glide,FOLD_SPAN,1);
        pectoralLeft.xScale=pectoralRight.xScale=span;
        pectoralLeft.zScale=pectoralRight.zScale=Mth.lerp(glide,FOLD_SPAN,1);
        pectoralLeft.xRot=edge;pectoralRight.xRot=edge*.97F;
        pectoralLeft.yRot=-yaw+swim*(.09F*Mth.sin(t*.5F+ind));
        pectoralRight.yRot=yaw*1.04F-swim*(.09F*Mth.sin(t*.5F+ind+1.7F));
        pectoralLeft.zRot=roll+glide*flutterL;
        pectoralRight.zRot=-roll*.96F-glide*flutterR;
        // The outer half of each wing follows the inner one a beat late: the secondary motion R334 asks for, and the thing
        // that keeps a spread wing from reading as a board.
        tipLeft.zRot=glide*(.16F*Mth.sin(t*.31F+ind-.8F))+swim*.22F;
        tipRight.zRot=-glide*(.16F*Mth.sin(t*.29F+ind+1.3F))-swim*.20F;
        tipLeft.yRot=swim*.30F+glide*.05F*Mth.sin(t*.23F+ind);
        tipRight.yRot=-swim*.30F-glide*.05F*Mth.sin(t*.21F+ind+2.2F);
        float pelvic=Mth.lerp(glide,PELVIC_FOLD,PELVIC_OPEN);
        pelvicLeft.xScale=pelvicRight.xScale=Mth.lerp(glide,FOLD_SPAN,1);
        pelvicLeft.zScale=pelvicRight.zScale=Mth.lerp(glide,FOLD_SPAN,1);
        pelvicLeft.xRot=edge;pelvicRight.xRot=edge*1.03F;
        pelvicLeft.yRot=-pelvic;pelvicRight.yRot=pelvic*1.06F;
        pelvicLeft.zRot=glide*.16F+glide*flutterR;pelvicRight.zRot=-glide*.14F-glide*flutterL;
        // The dorsal stands up out of the water on the launch and lies back down as the fish settles, and trails the body's
        // own wave a beat late.
        dorsal.xRot+=-.22F*glide+swim*.10F*Mth.sin(beat-.4F);
        dorsal.yRot+=swim*.06F*Mth.sin(beat-1.1F);
        // Idle: the gills work whatever else the fish is doing, and it rolls a little as it glides.
        float gill=.04F*Mth.sin(t*.22F+ind);
        head.xScale=head.zScale=1+gill;
        head.yRot+=swim*.09F*Mth.sin(beat+.6F);
        body.zRot+=glide*.10F*Mth.sin(t*.27F+ind*1.3F);
        body.xRot+=glide*.05F*Mth.sin(t*.19F+ind);
        // Flopping in the bilge: everything goes at once and out of time with everything else, which is what a fish out of
        // water looks like and what makes it read as dying rather than swimming in air.
        if(thrash>0) {
            float f=t*.95F+ind;
            body.yRot+=thrash*.30F*Mth.sin(f);
            peduncle.yRot+=thrash*.55F*Mth.sin(f-.6F);
            caudal.yRot+=thrash*.70F*Mth.sin(f-1.2F);
            lowerLobe.yRot+=thrash*.50F*Mth.sin(f*1.4F);
            pectoralLeft.yRot+=thrash*(FOLD_YAW-.5F)*(.5F+.5F*Mth.sin(f*1.3F));
            pectoralRight.yRot-=thrash*(FOLD_YAW-.5F)*(.5F+.5F*Mth.sin(f*1.21F+.8F));
            head.yRot+=thrash*.22F*Mth.sin(f+.9F);
        }
    }
}
