package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.BirdBody;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;
import org.realisticworldgen.fabric.fauna.Ptarmigan;

/** SF2-53, R430. THE PTARMIGAN (look B), BUILT ON THE WOODPECKER: the same bird on the same {@link BirdBody} -- a body of three slabs, a
 *  tail of three planes, a one-link neck, a skull with an upper and a lower mandible and two painted eyes under flat lids, two
 *  four-part wings and two legs -- with the woodpecker's proportions changed for the grouse: a PLUMP round body on feathered boots,
 *  a small head sunk on the shoulders, a short black bill, a short square tail, broad short wings (white all year) and a foot that
 *  is a feathered stump with three toes forward (the climber's two-and-two is gone). Nothing is added to the woodpecker's parts; the
 *  nape and the grub, which a ground bird has no use for, are gone (the comb is PAINTED over the eye).
 *
 *  <p>The skin is the picked look B in three discrete coats on one layout (SUMMER, MOULT, WINTER) and a downy chick skin.
 *
 *  <p>States (the animal's render contract): STAND, WALK (a plump shuffle, the head bobbing a beat behind each foot), PECK (the front
 *  tips, the neck and head drive at the ground), FREEZE ({@code crouch}: belly on the ground, the legs under the feathers, wings pressed,
 *  the head still and up), SNOW ROOST ({@code roost}: sunk, the head drawn into the shoulders, the wings puffed), the FLUSH (a crouch,
 *  a spring, a WHIRR of short wings and then a glide down on set wings and a flare), and the male's DISPLAY. */
public final class PtarmiganModel extends EntityModel<PtarmiganRenderState> {
    static final BirdBody.Link[] NECK_LINKS={new BirdBody.Link(1,3,0)};
    public static final int NECK=1;
    public static final int TAIL=3;
    /** A plump shuffle: short steps, a duty that keeps a foot always down. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WADDLE_DUTY,5F);
    static final float HIP_Y=1F,UPPER=2F,LOWER=1F,TOE=2F,SOLE=1F,STAND_Y=19.2F,CLEAR=1.2F;
    static final float[] LEG_X={1.5F,-1.5F},LEG_Z={.5F,.8F};
    /** Standing: a hair head-up. */
    static final float STAND_PITCH=-.04F;
    static final float TAIL_REST=.30F;
    /** A short broad rounded wing, for a bird that bursts up and glides. */
    static final BirdBody.Wing WING=new BirdBody.Wing(5,4,4,3,2,3);
    static final BirdBody.Fold FOLD=new BirdBody.Fold(Mth.HALF_PI,Mth.HALF_PI+.08F,.30F,.6F,.55F);
    /** The whirr: a stroke every three ticks; a bound is this many strokes and then the wings are set. */
    static final float SWING=1.15F,FOLD_AT=.7F,BEAT_RATE=.30F;
    static final int BOUT=7;

    private final ModelPart body,head,billUpper,billLower,lidRight,lidLeft;
    private final ModelPart[] neck=new ModelPart[NECK],tail=new ModelPart[TAIL];
    private final BirdBody.Feathers[] wings=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2],shanks=new ModelPart[2],feet=new ModelPart[2];
    private final Gait.Foot foot=new Gait.Foot();
    /** The neck's rest height, read once off the baked layer (a child's pose is not reset between frames). */
    private final float neckRestY;

    public PtarmiganModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        for(int i=0;i<TAIL;i++) tail[i]=body.getChild("tail"+i);
        var at=body;
        for(int i=0;i<NECK;i++) {neck[i]=at.getChild("neck"+i);at=neck[i];}
        head=neck[NECK-1].getChild("head");
        billUpper=head.getChild("bill_upper");
        billLower=head.getChild("bill_lower");
        lidRight=head.getChild("lid_right");
        lidLeft=head.getChild("lid_left");
        for(int s=0;s<2;s++) {
            wings[s]=BirdBody.feathers(body,s==0?1:-1);
            thighs[s]=body.getChild(s==0?"thigh_right":"thigh_left");
            shanks[s]=thighs[s].getChild(s==0?"shank_right":"shank_left");
            feet[s]=shanks[s].getChild(s==0?"foot_right":"foot_left");
        }
        neckRestY=neck[0].y;
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE BODY: the woodpecker's three slabs, plumped: a core carrying the back, a deep breast hung low in front, a short rump.
        var shape=BirdBody.slab(0,0,6,-3,5,-3,5);
        BirdBody.slab(shape,24,0,5,-1,4,-5,3);
        BirdBody.slab(shape,40,0,5,-2,3,2,3);
        var body=root.addOrReplaceChild("body",shape,PartPose.offset(0,STAND_Y,0));
        // THE TAIL: three planes, short and square; shut they stack into one black blade, spread they fan.
        BirdBody.tail(body,44,12,0,-.5F,4.8F,TAIL,2,4,TAIL_REST);
        var links=BirdBody.neck(body,0,12,0,-1.5F,-2.6F,NECK_LINKS);
        // A small round head sunk on the shoulders, and a short stout bill.
        var head=BirdBody.skull(links[NECK-1],12,12,-1,0,0,3,3,4,1,1);
        BirdBody.mandible(head,"bill_upper",true,26,12,0,-3,2,1,1,1,1,1);
        BirdBody.mandible(head,"bill_lower",false,36,12,0,-3,1,1,1,0,0,0);
        BirdBody.lids(head,56,24,1.5F,-.5F,-1.5F,1);
        BirdBody.wing(body,1,3.55F,-2.8F,-2.2F,WING,0,20,18,20,32,20);
        BirdBody.wing(body,-1,-3.55F,-2.8F,-2.2F,WING,0,25,18,25,32,25);
        // FEATHERED BOOTS: a thick drawn thigh, a two-wide shank and a two-wide foot, three toes forward and a short hallux behind.
        BirdBody.leg(body,1,LEG_X[0],HIP_Y,LEG_Z[0],UPPER,LOWER,TOE,3F,1F,false,0,30,12,30,20,30,28,30);
        BirdBody.leg(body,-1,LEG_X[1],HIP_Y,LEG_Z[1],UPPER,LOWER,TOE,3F,1F,false,32,30,44,30,52,30,58,34);
        return LayerDefinition.create(mesh,64,64);
    }

    @Override public void setupAnim(PtarmiganRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float fly=Math.clamp(state.fly,0,1),crouch=Math.clamp(state.crouch,0,1),roost=Math.clamp(state.roost,0,1);
        float peck=Math.clamp(state.peck,0,1)*(1-fly),display=Math.clamp(state.display,0,1),chick=state.chick;
        float bath=fly==0&&roost==0&&crouch==0&&chick==0&&display==0?state.bathTime:0;
        float roll=0;
        if(bath>0) {
            roll=Ptarmigan.bathRoll(bath);
            crouch=.62F*MobAnimations.ease(Math.clamp(Math.min(bath,Ptarmigan.Act.DUST.ticks-bath)/10F,0,1));
            peck=0;
        }
        float low=Math.max(crouch,roost);
        float speed=Math.min(1,state.walkAnimationSpeed),pos=state.walkAnimationPos;
        float drive=Gait.settle(speed)*(1-fly)*(1-low);
        float gait=pos/WALK.stride();
        float launching=state.launch>0&&state.launch<1?1:0;
        float[] off=BirdAnimations.takeOff(state.launch);
        float crouchL=off[0]*launching,spring=off[1]*launching,stroke=off[2]*launching;
        float settled=launching>0?MobAnimations.ease(Math.clamp((state.launch-.55F)/.45F,0,1)):1;
        float[] flare=BirdAnimations.flare(state.land);
        float air=Math.max(fly,spring),cruising=fly*settled;
        float still=(1-drive)*(1-air)*(1-peck)*(1-low);
        float breath=MobAnimations.breathe(t,.10F+.35F*crouch,own);

        // ---- THE BODY: low and round on its boots; belly to the ground frozen; sunk in the snow roosting; tipped to the ground pecking ----
        body.y=STAND_Y+Gait.sink(WALK,pos,2,UPPER+LOWER)*drive+2.4F*crouch+2.4F*roost+.9F*crouchL+.7F*peck
                -2.2F*spring*(1-settled)-1.2F*cruising-1.5F*flare[1]*fly+.07F*breath*(1-drive);
        body.xRot=STAND_PITCH+.52F*peck-.25F*spring*(1-stroke)-.35F*flare[1]*fly+.05F*cruising-.06F*crouch
                -.30F*display*fly;
        body.zRot=Gait.roll(WALK,pos,2)*drive*.14F+.015F*breath+still*.012F*BirdAnimations.shift(t,own)+.17F*roll;
        body.yRot=still*.04F*Mth.sin(t*.02F+own);

        // ---- THE TAIL: cocked a little, flicked now and then, cocked higher as the head dips, a fan for the flush and the display ----
        float flick=still*Math.clamp(Mth.sin(t*.043F+own*2)*5-4,0,1);
        float fan=Math.clamp(Math.max(air*.65F,display)+.5F*flare[1]*fly+.1F*peck,0,1);
        for(int i=0;i<TAIL;i++) {
            float side=i==0?0:i==1?1:-1;
            tail[i].xRot=TAIL_REST*(1-air)+.34F*peck+.18F*flick-.45F*crouch-.35F*roost+.10F*air-.30F*flare[1]*fly+.35F*display;
            tail[i].yRot=side*(.04F+fan*.50F)+drive*.05F*Mth.sin(gait*Mth.TWO_PI+own);
            tail[i].zRot=side*.04F;
        }

        // ---- THE NECK AND THE HEAD, as leans in the world ----
        float look=BirdAnimations.look(state.yRot,70)*(1-air)*(1-roost);
        float jerk=still*(1-crouch)*BirdAnimations.headTurn(t*.012F+own,1);
        float freezeLook=crouch*.30F*Mth.sin(t*.025F+own);
        float lean=.30F+.85F*peck+drive*BirdAnimations.bob(gait-.2F,.07F)+.55F*air+.10F*display-.35F*roost-.14F*crouch;
        neck[0].xRot=lean-body.xRot+still*.02F*Mth.sin(t*.06F+own);
        neck[0].y=neckRestY+1F*roost;
        neck[0].yRot=look*.15F+(jerk*.3F+freezeLook*.4F)*(1-roost);
        float pitchWorld=.08F+1.10F*peck+.05F*air-.55F*display*fly-.10F*roost;
        head.xRot=pitchWorld-lean;
        head.yRot=look*.6F+(jerk*.45F+freezeLook)*(1-roost);
        head.zRot=still*.12F*ModelShapes.jitter(Mth.floor(t/13F+own*5),9);
        float call=Math.clamp(Mth.sin(t*.06F+own*3)*4-3,0,1)*still;
        billUpper.xRot=-.05F*call-.12F*display*Mth.abs(Mth.sin(t*.7F));
        billLower.xRot=.20F*call+.30F*display*Mth.abs(Mth.sin(t*.7F));
        float blink=BirdAnimations.blink(t*.011F+own*1.9F);
        lidRight.yScale=lidLeft.yScale=blink;
        lidRight.zScale=lidLeft.zScale=blink>0?1:0;
        head.xScale=head.yScale=head.zScale=1+.30F*chick;

        // ---- THE WINGS: put away white against the flank; a WHIRR climbing; a few beats and a glide cruising; cupped to land ----
        float open=Math.max(air,crouchL);
        float cycle=t*BEAT_RATE+own;
        var whirrArm=BirdAnimations.beat(cycle,SWING,FOLD_AT);
        var whirrHand=BirdAnimations.beat(cycle-.06F,SWING,FOLD_AT);
        var boundArm=BirdAnimations.flapGlide(cycle/BOUT,.55F,BOUT,SWING,FOLD_AT,t,own);
        var boundHand=BirdAnimations.flapGlide(cycle/BOUT-.008F,.55F,BOUT,SWING,FOLD_AT,t,own);
        float whirr=Math.clamp(state.climb+.5F*display,0,1);
        var armBeat=BirdAnimations.mix(boundArm,whirrArm,whirr);
        var handBeat=BirdAnimations.mix(boundHand,whirrHand,whirr);
        armBeat=BirdAnimations.mix(armBeat,BirdAnimations.glide(t,own),flare[0]*.7F);
        handBeat=BirdAnimations.mix(handBeat,BirdAnimations.glide(t,own),flare[0]*.7F);
        if(launching>0) {
            float raised=-1.2F*Math.max(crouchL,spring);
            float into=MobAnimations.ease(Math.clamp((state.launch-.8F)/.2F,0,1));
            armBeat=BirdAnimations.mix(new BirdAnimations.Beat(Mth.lerp(MobAnimations.ease(stroke),raised,.35F),
                    .30F*stroke,.20F*(1-stroke),1,-.22F*stroke,stroke),armBeat,into);
            handBeat=BirdAnimations.mix(new BirdAnimations.Beat(Mth.lerp(MobAnimations.ease(stroke-.08F),raised*1.1F,.32F),
                    .30F*stroke,.25F*(1-stroke),1,-.2F*stroke,stroke),handBeat,into);
        }
        float settle=still*BirdAnimations.ruffle(t*.0058F+own*2.4F)+.5F*roost;
        for(int s=0;s<2;s++) {
            int side=s==0?1:-1;
            float shake=Math.max(0,side*roll);
            BirdAnimations.wing(wings[s],side,FOLD,Math.max(open,.21F*shake),armBeat,handBeat,flare[0]*fly,settle);
            wings[s].root().xScale=wings[s].root().yScale=wings[s].root().zScale=1-.45F*chick;
        }

        // ---- THE FEET: the shuffle solved so every planted foot is still; gone under the feathers frozen and roosting; tucked in the air ----
        float reach=flare[2]*fly;
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float stand=Gait.toGround(body.y,LEG_X[s],HIP_Y,LEG_Z[s],body.xRot,body.zRot,SOLE);
            Gait.path(foot,WALK.phase(pos,s,2),WALK.duty(),WALK.reach()*drive,stand,CLEAR*drive);
            foot.back=Mth.lerp(reach,foot.back,-2F);
            Gait.intoBody(foot,body.xRot);
            Gait.solve(foot,UPPER,LOWER,false);
            float tuck=1.5F*cruising*(1-reach)+1.2F*low;
            thighs[s].xRot=foot.upper-tuck;
            thighs[s].zRot=side*.05F+Gait.againstRoll(body.zRot,HIP_Y,UPPER+LOWER);
            shanks[s].xRot=foot.lower+tuck*.5F;
            feet[s].xRot=foot.ankle-body.xRot-foot.clearance*.1F+.5F*cruising*(1-reach);
            feet[s].yRot=side*.10F;
            thighs[s].xScale=thighs[s].yScale=thighs[s].zScale=1-.9F*low;
        }
    }
}
