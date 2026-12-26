package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.BirdBody;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;

/** SF2-53 (design 2.11, USER RULE 2026-10-26). THE BURROWING OWL, picked look B, built ON the woodpecker: the same part layout and names
 *  ({@code body}, {@code tail0..}, {@code neck0}, {@code head}, {@code bill_upper}/{@code bill_lower}, {@code lid_*},
 *  {@code wing_*>arm_*>hand_*>tip_*}, {@code thigh_*>shank_*>foot_*}), the same {@link BirdBody} and the same way of posing a wing, a head
 *  and a tail. What changes is what the bird is: an UPRIGHT pill of a body (a chest four wide and a narrower waist), a big ROUND EAR-LESS
 *  HEAD six wide that sits straight on the shoulders, a stub of a hooked beak, a short tail hung down behind, and two long bare legs a
 *  third of its height. This is the one allowed change of shape (the woodpecker's neck link is a stub inside the head and the woodpecker's
 *  nape is the owl's BROW: a flat ridge of white above the eyes, the look's distinguishing part).
 *
 *  <p>The face is PAINTED on the head's front face: the disc, two yellow eyes with a black pupil texel each, white brows and a white
 *  throat bar. The lids are two flat planes in front of the painted eyes that scale down over them to blink.
 *
 *  <p>States (the animal's render contract): STAND (the guard: a breath in the chest, the round head snapping round and holding, the tail
 *  flicking), BOB (three deep dips at an intruder), CALL (the coo: three throat pulses, the head tipped back), PECK, PREEN, WALK (long legs
 *  on the shared gait), CROUCH (the duck: the body sinks over its planted feet until the legs are gone under the belly), the take-off, FLY
 *  (low, the body laid forward to a flying attitude, the legs trailing), HOVER (the body steep, the head down, the legs dangling, the wings
 *  a blur) and DROP (the wings thrown up in a V and the feet thrust forward). */
public final class BurrowingOwlModel extends EntityModel<BurrowingOwlRenderState> {
    public static final int TEX_W=64,TEX_H=64;
    static final BirdBody.Link[] NECK_LINKS={new BirdBody.Link(1,3,0)};
    public static final int NECK=1,TAIL=3;
    /** Standing: the body's centre (the chest's middle) is 6.3 units above the ground; the hips hang 1.5 below it. */
    static final float STAND_Y=17.52F,HIP_Y=1.5F,UPPER=2F,LOWER=2F,TOE=2F,SOLE=1F,CLEAR=1.6F;
    static final float[] LEG_X={1.2F,-1.2F},LEG_Z={.3F,.5F};
    /** The tail hangs down behind the rump, kicked back. */
    static final float TAIL_REST=-1.45F;
    /** Flying: laid forward. Hovering: steep. Dropping: nearly a dive. */
    static final float FLY_PITCH=.95F,HOVER_PITCH=.50F,DROP_PITCH=.95F,FLY_Y=15F,HOVER_Y=13.5F;
    /** A short broad rounded wing, for a bird that hovers and drops. */
    static final BirdBody.Wing WING=new BirdBody.Wing(5,3,3,3,1,3);
    static final BirdBody.Fold FOLD=new BirdBody.Fold(Mth.HALF_PI,Mth.HALF_PI+.08F,.30F,.6F,.5F);
    /** A leggy stride: a long step, the feet never both off the ground. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WADDLE_DUTY,6F);

    private final ModelPart body,head,billUpper,billLower,brow,lidRight,lidLeft;
    private final ModelPart[] neck=new ModelPart[NECK],tail=new ModelPart[TAIL];
    private final BirdBody.Feathers[] wings=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2],shanks=new ModelPart[2],feet=new ModelPart[2];
    private final Gait.Foot foot=new Gait.Foot();
    /** The head's rest height on the neck, read once off the baked layer (a child's pose is not reset between frames). */
    private final float headRestY;

    public BurrowingOwlModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        for(int i=0;i<TAIL;i++) tail[i]=body.getChild("tail"+i);
        var at=body;
        for(int i=0;i<NECK;i++) {neck[i]=at.getChild("neck"+i);at=neck[i];}
        head=neck[NECK-1].getChild("head");
        billUpper=head.getChild("bill_upper");
        billLower=head.getChild("bill_lower");
        headRestY=head.y;
        brow=head.getChild("brow");
        lidRight=head.getChild("lid_right");
        lidLeft=head.getChild("lid_left");
        for(int s=0;s<2;s++) {
            wings[s]=BirdBody.feathers(body,s==0?1:-1);
            thighs[s]=body.getChild(s==0?"thigh_right":"thigh_left");
            shanks[s]=thighs[s].getChild(s==0?"shank_right":"shank_left");
            feet[s]=shanks[s].getChild(s==0?"foot_right":"foot_left");
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE BODY: a tapered upright pill in two slabs -- a chest four wide and three tall, a waist three wide and two tall under it, four deep both.
        var shape=BirdBody.slab(0,0,4,-2.5F,3,-2,4);
        BirdBody.slab(shape,16,0,3,.5F,2,-2,4);
        var body=root.addOrReplaceChild("body",shape,PartPose.offset(0,STAND_Y,0));
        // THE TAIL: three short planes off the bottom of the rump, hung down and kicked back.
        BirdBody.tail(body,32,0,0,1.6F,1.9F,TAIL,2,3,TAIL_REST);
        // THE NECK is a stub inside the head: the head sits straight on the shoulders.
        var links=BirdBody.neck(body,0,8,0,-2.5F,-.5F,NECK_LINKS);
        // THE ROUND EAR-LESS HEAD, six wide, four tall, four deep; the face disc is painted on its front.
        var head=BirdBody.skull(links[NECK-1],0,14,-1,0,0,6,4,4,2,2);
        // A STUB OF A HOOKED BEAK, one wide, an upper unit and a lower unit, one forward of the face.
        BirdBody.mandible(head,"bill_upper",true,24,8,1,-2,1,1,1,0,0,0);
        BirdBody.mandible(head,"bill_lower",false,30,8,1,-2,1,1,1,0,0,0);
        // THE BROW (the woodpecker's nape slot): a flat ridge across the top of the face, white, a unit proud of it.
        head.addOrReplaceChild("brow",CubeListBuilder.create().texOffs(36,8).addBox(-3,-2,-3,6,1,1),PartPose.ZERO);
        // THE LIDS: two planes in front of the two painted eyes (columns 0-1 and 4-5 of the face, rows 1-2), pivoted at their top edge.
        for(int e=0;e<2;e++) {
            head.addOrReplaceChild(e==0?"lid_right":"lid_left",
                    ModelShapes.plane(52+e*4,10,ModelShapes.Axis.Z,e==0?1:-3,0,0,2,2),PartPose.offset(0,-1,-2.03F));
        }
        BirdBody.wing(body,1,2.55F,-2.0F,-1.6F,WING,0,24,16,24,32,24);
        BirdBody.wing(body,-1,-2.55F,-2.0F,-1.6F,WING,0,29,16,29,32,29);
        // THE LEGS: long, bare: a thigh whose lower half shows under the waist, a shank, a flat foot with three toes forward and a hallux.
        BirdBody.leg(body,1,LEG_X[0],HIP_Y,LEG_Z[0],UPPER,LOWER,TOE,1F,false,0,34,6,34,12,34,18,34);
        BirdBody.leg(body,-1,LEG_X[1],HIP_Y,LEG_Z[1],UPPER,LOWER,TOE,1F,false,26,34,32,34,38,34,44,34);
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    private static final BirdAnimations.Beat SCOOP=new BirdAnimations.Beat(-.32F,0,0,1,0,0);
    private static float sq(float x) {return x*x;}

    @Override public void setupAnim(BurrowingOwlRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float hover=Math.clamp(state.hover,0,1),drop=Math.clamp(state.drop,0,1);
        float fly=Math.max(Math.clamp(state.fly,0,1),Math.max(hover,drop));
        float ground=1-fly;
        float chick=state.chick,beg=Math.clamp(state.beg,0,1)*chick;
        float sit=Math.clamp(state.crouch,0,1)*ground;
        float breath=MobAnimations.breathe(t,.11F,own);
        float bobK=Math.clamp(state.bob,0,1);
        float dip=bobK>0?(float)Math.pow(Math.max(0,Mth.sin(bobK*3*Mth.PI)),1.4):0;
        float peck=Math.clamp(state.peck,0,1)*ground;
        float callK=Math.clamp(state.call,0,1);
        float pulse=callK>0?sq(Math.max(0,Mth.sin(callK*3*Mth.PI))):0;
        float pr=state.preen>=0?1:0;
        float[] preen=pr>0?BirdAnimations.preen(state.preen):new float[3];
        float speed=Math.min(1,state.walkAnimationSpeed),pos=state.walkAnimationPos;
        float drive=Gait.settle(speed)*ground*(1-sit);
        float gait=pos/WALK.stride();
        float launching=state.launch>0&&state.launch<1?1:0;
        float[] off=BirdAnimations.takeOff(state.launch);
        // Follow the hunting owls' handoff. Lose the spring lift as the
        // last launch stroke gives way to this bird's own flight clock.
        float join=launching>0?MobAnimations.ease((state.launch-.78F)/.22F):1F;
        float crouchL=off[0]*launching,spring=off[1]*(1-join);
        float[] flare=BirdAnimations.flare(state.land);
        float cup=flare[0]*(state.land>0?1:0),brake=flare[1]*(state.land>0?1:0);
        // Sink onto the long legs, rake loose soil into each flank in turn,
        // shake the head and stand. All movement follows the synced perch act.
        float bath=0,rake=0,shake=0;
        if(state.dust>0) {
            float u=state.dust;
            bath=sq(Mth.sin(Mth.HALF_PI*Math.min(1F,Math.min(u,1-u)*5)));
            float strokes=Math.clamp((u-.14F)/.52F,0,1);
            rake=bath*Mth.sin(2*Mth.TWO_PI*strokes);
            float finish=Math.clamp((u-.66F)/.26F,0,1);
            shake=Mth.sin(Mth.PI*finish)*Mth.sin(3*Mth.TWO_PI*finish);
        }
        float still=ground*(1-pr)*(1-drive)*(1-peck)*(1-bath);

        // ---- THE BODY: upright, laid forward to fly, steep to hover, nearly pitched over to drop ----
        float airPitch=Mth.lerp(drop,Mth.lerp(hover,FLY_PITCH,HOVER_PITCH),DROP_PITCH)-.35F*brake;
        float airY=Mth.lerp(drop,Mth.lerp(hover,FLY_Y,HOVER_Y),HOVER_Y)-1.2F*spring;
        body.xRot=ground*(.02F*breath+.17F*bath+.30F*dip+.55F*peck+.12F*pr*preen[0]+.04F*sq(Mth.sin(t*.043F+own))*still-.06F*pulse)+fly*airPitch;
        body.y=ground*(STAND_Y+Gait.sink(WALK,pos,2,UPPER+LOWER)*drive+1.85F*bath+2.0F*sit+.9F*crouchL-2.2F*spring+.9F*peck)+fly*airY;
        body.yRot=ground*.04F*Mth.sin(t*.021F+own)*still;
        body.zRot=ground*(.13F*rake+Gait.roll(WALK,pos,2)*drive*.10F+.012F*BirdAnimations.shift(t,own)*still);
        body.zScale=1+.10F*pulse;
        body.yScale=1+.04F*pulse;

        // ---- THE TAIL: hung down behind, flicked now and then, pumped with the bob, fanned to hover and to land ----
        float flick=still*Math.clamp(Mth.sin(t*.047F+own*2)*5-4,0,1);
        float fan=Math.clamp(.65F*bath+hover*.9F+brake*.8F+drop*.4F,0,1);
        for(int i=0;i<TAIL;i++) {
            float side=i==0?0:i==1?1:-1;
            tail[i].xRot=TAIL_REST+.30F*flick-.45F*dip+.04F*breath+fly*(.18F-.2F*hover)+.25F*peck+.2F*pulse;
            tail[i].yRot=side*(.05F+fan*.34F)+drive*.04F*Mth.sin(gait*Mth.TWO_PI+own);
            tail[i].zRot=side*.05F;
        }

        // ---- THE NECK AND THE HEAD, as leans in the world: the round head holds level and SNAPS round ----
        float lean=ground*(.0F+.25F*dip+.55F*peck+drive*BirdAnimations.bob(gait-.2F,.06F)-.30F*pr*preen[0]-.12F*pulse)
                +fly*(.10F+.35F*hover+.45F*drop);
        lean=Mth.lerp(beg,lean,0);
        // The glance: the head FACES FRONT the half of the time (the picked look B is drawn square to the viewer) and only now and then snaps
        // round to look, a turn the dead zone keeps clear of the rest pose; a turned head is never also rolled over to one shoulder.
        float glance=still*BirdAnimations.headTurn(t*.012F+own,1);
        float jerk=Math.signum(glance)*Math.max(0,Math.abs(glance)-.5F)/.5F;
        float look=BirdAnimations.look(state.yRot,70)*(1-drop);
        neck[0].xRot=lean-body.xRot+still*.02F*Mth.sin(t*.06F+own);
        neck[0].yRot=ground*(.15F*jerk+pr*preen[1]*.3F)*(1-beg)+look*.2F;
        float pitchWorld=ground*(.02F*Mth.sin(t*.05F+own)+.55F*dip+.55F*peck-.42F*pulse+.55F*pr*preen[0]
                -beg*(.50F+.20F*Math.abs(Mth.sin(t*.9F))))+fly*(.06F+.55F*hover+.50F*drop);
        head.xRot=pitchWorld-lean;
        head.yRot=ground*((.60F*jerk+pr*preen[1]*1.0F)*(1-beg)+.36F*dip)+look*.6F;
        head.zRot=ground*(.06F*jerk*jerk*Math.signum(jerk)*(1-beg)+.20F*dip+pr*preen[1]*.3F)
                +still*.02F*ModelShapes.jitter(Mth.floor(t/11F+own*5),9)+.15F*hover*Mth.sin(t*.1F+own);
        head.zRot+=.28F*shake-.10F*rake;
        head.y=headRestY+.7F*dip;
        float call=Math.clamp(Mth.sin(t*.07F+own*3)*4-3,0,1)*still*.5F;
        billUpper.xRot=-.06F*call-.20F*pulse-.20F*beg;
        billLower.xRot=.22F*call+.30F*pulse+.45F*beg*(.6F+.4F*Mth.sin(t*1.3F))+pr*preen[2]*.2F;
        float blink=BirdAnimations.blink(t*.011F+own*1.9F);
        lidRight.yScale=lidLeft.yScale=blink;
        lidRight.xScale=lidLeft.xScale=blink>0?1:0;
        head.xScale=head.yScale=head.zScale=1+.35F*chick;
        brow.xScale=brow.yScale=brow.zScale=1;

        // ---- THE WINGS: put away on the flank; round and quick in flight; a blur to hover; thrown up in a V to drop ----
        float open=Math.clamp(fly*(1-.08F*drop)+crouchL*.3F+spring*.6F,0,1);
        // Keep both clocks at their own rates. Multiplying the whole age by a
        // changing rate makes an older owl skip strokes as it enters a hover.
        float wingTicks=state.wingTicks>=0?state.wingTicks:t%50F;
        float rate=hover==1F?.78F:.36F;
        float cycle=wingTicks*rate+own;
        float swingAmp=Mth.lerp(hover,1.05F,.95F);
        var armBeat=BirdAnimations.beat(cycle,swingAmp,.85F);
        var handBeat=BirdAnimations.beat(cycle-.06F,swingAmp,.85F);
        if(hover>0&&hover<1) {
            float fast=wingTicks*.78F+own;
            armBeat=BirdAnimations.mix(armBeat,BirdAnimations.beat(fast,swingAmp,.85F),hover);
            handBeat=BirdAnimations.mix(handBeat,BirdAnimations.beat(fast-.06F,swingAmp,.85F),hover);
        }
        if(launching>0) {
            float first=Math.max(0F,state.launch-.34F)*2.4F;
            armBeat=BirdAnimations.mix(BirdAnimations.beat(first,.9F,.85F),armBeat,join);
            handBeat=BirdAnimations.mix(BirdAnimations.beat(first-.06F,.9F,.85F),handBeat,join);
        }
        var vee=new BirdAnimations.Beat(-1.25F,0,.12F,1,0,0);
        armBeat=BirdAnimations.mix(armBeat,vee,drop);
        handBeat=BirdAnimations.mix(handBeat,vee,drop);
        float settle=still*BirdAnimations.ruffle(t*.0061F+own*2.4F)+.3F*pr*preen[0];
        for(int s=0;s<2;s++) {
            int side=s==0?1:-1;
            float scoop=.24F*bath+.17F*side*rake;
            BirdAnimations.wing(wings[s],side,FOLD,open+scoop,bath>0?SCOOP:armBeat,bath>0?SCOOP:handBeat,cup,settle*(s==0?1F:.6F));
            // the wing keeps to the world's planes while the body pitches
            wings[s].root().xRot=-.8F*body.xRot*fly;
            wings[s].root().xScale=wings[s].root().yScale=wings[s].root().zScale=1-.55F*chick;
        }

        // ---- THE FEET: the long walk solved so every planted foot is still; gone under the belly crouching; trailing, dangling or thrust forward in the air ----
        float legWorld=Mth.lerp(drop,Mth.lerp(hover,.85F,.05F),-.95F);
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float stand=Gait.toGround(body.y,LEG_X[s],HIP_Y,LEG_Z[s],body.xRot,body.zRot,SOLE);
            Gait.path(foot,WALK.phase(pos,s,2),WALK.duty(),WALK.reach()*drive,stand,CLEAR*drive);
            Gait.intoBody(foot,body.xRot);
            Gait.solve(foot,UPPER,LOWER,false);
            float upperGround=foot.upper+.5F*crouchL;
            float lowerGround=foot.lower;
            float ankleGround=foot.ankle-body.xRot-foot.clearance*.1F;
            float upperAir=legWorld-airPitch+.25F*side*Mth.sin(t*.4F+own);
            float lowerAir=.30F;
            float ankleAir=-(upperAir+lowerAir)+(.7F*(1-drop))*(1-hover*.5F)-.4F*drop;
            thighs[s].xRot=Mth.lerp(fly,upperGround,upperAir);
            thighs[s].zRot=side*.05F+Gait.againstRoll(body.zRot,HIP_Y,UPPER+LOWER)*ground;
            shanks[s].xRot=Mth.lerp(fly,lowerGround,lowerAir);
            feet[s].xRot=Mth.lerp(fly,ankleGround,ankleAir);
            feet[s].yRot=side*.10F;
            float gone=sit*.9F;
            thighs[s].xScale=thighs[s].yScale=thighs[s].zScale=1-gone;
        }
    }
}
