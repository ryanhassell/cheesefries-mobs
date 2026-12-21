package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.BirdBody;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

/** R391, R430. THE MALLARD, drake and hen, on the second {@link BirdBody}.
 *
 *  The R391 duck was never on the bird library at all: a box with a stick for a neck, a flat plank of a wing painted on
 *  each side, legs that were two pegs swung on a sine, and a wingbeat that was one quad flapping. A mallard is a BOAT:
 *  a long low hull that rides with its belly under the water, the breast full and round in front, the stern rising to a
 *  short tail; a short thick neck standing up off the front, a round head, and a FLAT SPATULATE BILL. The folded wing
 *  lies along the upper flank with the SPECULUM -- blue, bordered white -- showing at its rear, and the wing tips cross
 *  over the tail. The legs are short, orange, and set far back, which is why it waddles.
 *
 *  THE DABBLE IS THE POSE THAT MATTERS: tipped up about the waterline until the tail points at the sky and the head and
 *  neck are under, the feet out and paddling to hold it there. In the air it is a fast WHIRRING beat that never stops,
 *  the neck out straight. It leaves the water by SPRINGING -- a dabbling duck goes straight up off the surface -- and it
 *  comes down onto it feet first, skiing. */
public final class DuckModel extends EntityModel<DuckRenderState> {
    static final BirdBody.Link[] NECK_LINKS={new BirdBody.Link(2,3,0),new BirdBody.Link(2,3,0)};
    public static final int NECK=2;
    /** THE WADDLE: short legs set far back, a stride of four and a half units, a duty that keeps a foot always down. */
    public static final Gait.Cycle WADDLE=new Gait.Cycle(Gait.Pattern.WALK,Gait.WADDLE_DUTY,4.5F);
    static final float HIP_Y=1.6F,UPPER=2F,LOWER=3F,TOE=2F,SOLE=1F,STAND_Y=17F,CLEAR=1.4F;
    static final float[] LEG_X={1.5F,-1.5F},LEG_Z={1.9F,2.3F};
    /** How far the pivot rises when the bird tips up, so the head under the water stays inside the box and the stern
     *  goes up into the air, which is where a dabbling duck's stern is. */
    static final float DABBLE_RISE=6;
    /** A short, pointed wing: a mallard's is built for speed and beats fast all the way. The arm is FIVE deep, not four:
     *  the speculum is laid across the rear of it -- a white bar, two rows of blue, a white bar -- and on four there
     *  was no room for the blue at all, so the folded wing read as a grey panel with a white stripe (R430). */
    static final BirdBody.Wing WING=new BirdBody.Wing(6,5,6,3,3,3);
    static final BirdBody.Fold FOLD=new BirdBody.Fold(Mth.HALF_PI,Mth.HALF_PI+.10F,.30F,.6F,.55F);
    static final float SWING=1.15F,FOLD_AT=.55F;
    /** The neck's poses as each link's lean off the vertical in the world: UP on the water and on land, FORWARD in the
     *  air, DOWN under the water in the dabble. */
    static final float[] UP={.20F,-.05F},OUT={1.45F,1.50F},UNDER={2.6F,2.7F},SIT={.05F,-.15F};
    // The first link reaches forward, then the second curls down toward the bank.
    private static final float[] PECK={2.07F,2.59F};
    public static final int TAIL=3;

    private final ModelPart body,head,billUpper,billLower,curl,lidRight,lidLeft;
    private final ModelPart[] neck=new ModelPart[NECK],tail=new ModelPart[TAIL];
    private final BirdBody.Feathers[] wings=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2],shanks=new ModelPart[2],feet=new ModelPart[2];
    private final Gait.Foot foot=new Gait.Foot();

    public DuckModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        for(int i=0;i<TAIL;i++) tail[i]=body.getChild("tail"+i);
        curl=body.getChild("curl");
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
    }

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-3F,-2.5F,-5F,6F,5F,11F)
                .texOffs(34,0).addBox(-2.5F,-2.1F,-6F,5F,5F,5F)
                .texOffs(16,16).addBox(-2F,-1.8F,5F,4F,3F,3F),PartPose.offset(0F,17F,0F));
        var neck0=body.addOrReplaceChild("neck0",CubeListBuilder.create()
                .texOffs(30,16).addBox(-1.5F,-2.1F,-1.5F,3F,3F,3F),PartPose.offset(0F,-1.8F,-4.2F));
        var neck1=neck0.addOrReplaceChild("neck1",CubeListBuilder.create()
                .texOffs(42,52).addBox(-1.5F,-2.2F,-1.5F,3F,3F,3F,new CubeDeformation(0.1F)),PartPose.offset(0F,-2F,0F));
        var head=neck1.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,16).addBox(-2F,-2.7F,-3F,4F,4F,4F),PartPose.offset(0F,-2F,0F));
        head.addOrReplaceChild("bill_upper",CubeListBuilder.create()
                .texOffs(0,52).addBox(-1.5F,-1F,-3.3F,3F,1F,4F),PartPose.offset(0F,0.1F,-2.5F));
        head.addOrReplaceChild("bill_lower",CubeListBuilder.create()
                .texOffs(14,52).addBox(-1.5F,0F,-3F,3F,1F,4F),PartPose.offset(0F,0.1F,-2.5F));
        // A short pointed tail, and over it the drake's CURL: two black feathers turned up and forward. The hen has
        // the same part and her skin draws it as the ordinary brown of her tail coverts.
        BirdBody.tail(body,50,16,0,-1.6F,6.6F,TAIL,3,3,.35F);
        body.addOrReplaceChild("curl",CubeListBuilder.create().texOffs(56,11).addBox(0,-2,0,0,2,2),
                PartPose.offsetAndRotation(0,-1.8F,5.4F,-.5F,0,0));
        BirdBody.lids(head,48,11,2F,-1.2F,-1.5F,1);
        BirdBody.wing(body,1,3.55F,-2.3F,-3,WING,0,28,22,28,40,28);
        BirdBody.wing(body,-1,-3.55F,-2.3F,-3,WING,0,34,22,34,40,34);
        BirdBody.leg(body,1,LEG_X[0],HIP_Y,LEG_Z[0],UPPER,LOWER,TOE,1,0,40,4,40,8,40,12,40);
        BirdBody.leg(body,-1,LEG_X[1],HIP_Y,LEG_Z[1],UPPER,LOWER,TOE,1,20,40,24,40,28,40,32,40);
        return LayerDefinition.create(mesh,64,64);
    }

    @Override public void setupAnim(DuckRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float tip=state.tip,fly=state.fly,brood=state.brood,swim=state.floating*(1-fly),chick=0;
        float speed=Math.min(1,state.walkAnimationSpeed),pos=state.walkAnimationPos;
        float drive=Gait.settle(speed)*(1-swim)*(1-fly),gait=pos/WADDLE.stride();
        float launching=state.launch>0&&state.launch<1?1:0;
        float[] off=BirdAnimations.takeOff(state.launch);
        float crouch=off[0]*launching,spring=off[1]*launching,stroke=off[2]*launching;
        float settled=launching>0?MobAnimations.ease(Math.clamp((state.launch-.55F)/.45F,0,1)):1;
        float[] flare=BirdAnimations.flare(state.land);
        float air=Math.max(fly,spring),cruising=fly*settled;
        float peck=state.peck*(1-air)*(1-brood)*(1-tip)*(1-swim);
        drive*=1-peck;
        float pump=state.isBaby||air>0||launching>0||brood>0||tip>0||peck>0?0:state.pump;
        // A pair of short, closed-bill head dips, followed by a pause for the answer.
        float dip=pump>0&&state.pumpTime<24?Mth.sin(state.pumpTime*Mth.PI/12):0;
        dip*=dip;
        float still=(1-drive)*(1-air)*(1-brood)*(1-tip)*(1-peck);
        float breath=MobAnimations.breathe(t,.09F,own);
        float[] preen=BirdAnimations.preen(BirdAnimations.bout(t*.0045F+own*1.3F,.25F));
        float preening=still*(preen[0]>0?1:0)*(1-pump);

        // ---- THE HULL ----
        // Afloat it rides low; on its nest it is right down; tipped up it pivots about the waterline until the tail is
        // at the sky; springing off the water it goes STRAIGHT UP.
        body.y=STAND_Y+Gait.sink(WADDLE,pos,2,UPPER+LOWER)*drive-DABBLE_RISE*tip+2.2F*brood-1.2F*cruising
                +1.0F*crouch-2.6F*spring*(1-settled)-1.8F*flare[1]*fly+.08F*breath*(1-drive)-1.0F*swim*(1-tip);
        body.xRot=tip*1.45F+.06F*cruising-.25F*spring*(1-stroke)-.35F*flare[1]*fly
                +swim*(1-tip)*.035F*Mth.sin(t*.07F+own*1.3F)+.10F*preening*preen[0];
        // A slight lean over the planted feet. The waterline pivot would lift them off the ground.
        body.xRot+=.125F*peck;
        body.zRot=Gait.roll(WADDLE,pos,2)*drive*.16F+.02F*breath+still*.012F*BirdAnimations.shift(t,own);
        body.yRot=(1-air)*(1-tip)*.05F*Mth.sin(t*.02F+own);

        // ---- THE TAIL, which WAGS, and the drake's curl ----
        float wag=.28F*Mth.sin(t*.35F+own*3.1F)*Math.clamp(Mth.sin(t*.04F+own)*2,0,1)*(1-air)+.1F*tip*Mth.sin(t*.5F);
        for(int i=0;i<TAIL;i++) {
            float side=i==0?0:i==1?1:-1;
            tail[i].xRot=.35F-.25F*tip+.10F*air-.35F*flare[1]*fly;
            tail[i].yRot=side*(.10F+.30F*flare[1]*fly)+wag;
            tail[i].zRot=side*.05F;
        }
        curl.yRot=wag;

        // ---- THE NECK AND THE HEAD ----
        // Tipped up, the neck goes on DOWN past the horizontal the hull left it at, so the head is under the water;
        // in the air it is stretched straight out; sitting, it is drawn into the shoulders.
        float look=BirdAnimations.look(state.yRot,80)*(1-air)*(1-tip)*(1-brood);
        float prev=body.xRot,column=0;
        for(int i=0;i<NECK;i++) {
            float lean=Mth.lerp(air,UP[i],OUT[i]);
            lean=Mth.lerp(tip,lean,UNDER[i]);
            lean=Mth.lerp(brood,lean,SIT[i]);
            // A WADDLING DUCK'S HEAD BOBS a beat behind the foot taking the weight.
            lean+=drive*BirdAnimations.bob(gait-.2F,.06F)-preening*preen[0]*(i==0?.2F:.9F);
            lean=Mth.lerp(peck,lean,PECK[i]);
            if(pump>0)lean=Mth.lerp(pump,lean,i==0?.06F+1.15F*dip:-.12F+.78F*dip);
            neck[i].xRot=lean-prev;
            prev=lean;column=lean;
            neck[i].yRot=look*.15F*(1-peck)+preening*preen[1]*.30F;
            if(i>0) neck[i].y=-NECK_LINKS[i-1].length()*(1-.4F*brood);
        }
        // Neck lean already points the head forward. Keep the bill level in flight.
        float pitchWorld=Mth.lerp(air,.05F,.02F)+tip*.4F+.5F*preening*preen[0]+swim*.03F*Mth.sin(t*.21F+own);
        pitchWorld=Mth.lerp(pump,pitchWorld,-.15F+.55F*dip);
        head.xRot=Mth.lerp(peck,pitchWorld,1.01F)-column;
        head.yRot=look*.7F+(1-air)*(1-tip)*(1-preening)*.45F*Mth.sin(t*.013F+own*2.3F)*Math.clamp(Mth.sin(t*.005F+own)*3,0,1)
                +preening*preen[1]*1.1F;
        head.yRot*=1-peck;
        head.zRot=preening*preen[1]*.3F;
        // Dabbling, the bill works: a duck sieves the surface with it.
        billLower.xRot=.10F*Math.max(0,Mth.sin(t*.9F+own))*(swim+tip)+preening*preen[2]*.2F;
        billUpper.xRot=-.03F*Math.max(0,Mth.sin(t*.9F+own))*(swim+tip);
        // Part the bill on the way down and close it at contact.
        billLower.xRot+=.32F*peck*(1-peck);
        billLower.xRot*=1-pump;
        billUpper.xRot*=1-pump;
        float blink=BirdAnimations.blink(t*.0091F+own*1.6F);
        lidRight.yScale=lidLeft.yScale=blink;
        lidRight.zScale=lidLeft.zScale=blink>0?1:0;

        // ---- THE WINGS: FAST, a whirring beat that never stops ----
        float open=Math.max(Math.max(air,crouch),brood*.18F);
        var armBeat=BirdAnimations.beat(state.beat,SWING,FOLD_AT);
        var handBeat=BirdAnimations.beat(state.beat-.05F,SWING,FOLD_AT);
        armBeat=BirdAnimations.mix(armBeat,BirdAnimations.glide(t,own),flare[0]*.6F);
        handBeat=BirdAnimations.mix(handBeat,BirdAnimations.glide(t,own),flare[0]*.6F);
        if(launching>0) {
            float raised=-1.2F*Math.max(crouch,spring);
            float into=MobAnimations.ease(Math.clamp((state.launch-.8F)/.2F,0,1));
            armBeat=BirdAnimations.mix(new BirdAnimations.Beat(Mth.lerp(MobAnimations.ease(stroke),raised,.35F),
                    .30F*stroke,.20F*(1-stroke),1,-.22F*stroke,stroke),armBeat,into);
            handBeat=BirdAnimations.mix(new BirdAnimations.Beat(Mth.lerp(MobAnimations.ease(stroke-.08F),raised*1.1F,.32F),
                    .30F*stroke,.25F*(1-stroke),1,-.2F*stroke,stroke),handBeat,into);
        }
        float settle=still*BirdAnimations.ruffle(t*.0052F+own*2.2F);
        for(int s=0;s<2;s++) {
            int side=s==0?1:-1;
            BirdAnimations.wing(wings[s],side,FOLD,open,armBeat,handBeat,flare[0]*fly,
                    settle+.3F*preening*preen[0]*(preen[1]*side>0?1:0)+.3F*brood);
        }

        // ---- THE LEGS ----
        // A waddle on land, SOLVED, so the feet stand still on the mud; a paddle under water (and held out behind to
        // steer while it is tipped up); tucked up in the air; forward to ski onto the water on a landing; folded away
        // on the nest.
        float reach=flare[2]*fly;
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float stand=Gait.toGround(body.y,LEG_X[s],HIP_Y,LEG_Z[s],body.xRot,body.zRot,SOLE);
            Gait.path(foot,WADDLE.phase(pos,s,2),WADDLE.duty(),WADDLE.reach()*drive,stand,CLEAR*drive);
            foot.back=Mth.lerp(reach,foot.back,-2.5F);
            Gait.intoBody(foot,body.xRot);
            Gait.solve(foot,UPPER,LOWER,false);
            float paddle=(swim+tip)*(1-air)*.55F*Mth.sin(t*.25F+s*Mth.PI+own)*(.4F+.6F*Math.max(tip,speed));
            float tuck=1.6F*cruising*(1-reach)+1.4F*brood+1.6F*swim*(1-tip)-.4F*tip;
            float ground=(1-swim)*(1-tip);
            thighs[s].xRot=Mth.lerp(ground,.3F,foot.upper)-tuck+paddle;
            thighs[s].zRot=side*.06F+Gait.againstRoll(body.zRot,HIP_Y,UPPER+LOWER)*ground;
            shanks[s].xRot=Mth.lerp(ground,.4F,foot.lower)+tuck*.5F-paddle*.4F;
            feet[s].xRot=Mth.lerp(ground,.6F,foot.ankle-body.xRot-foot.clearance*.1F)+.5F*cruising*(1-reach)
                    +paddle*.6F;
            feet[s].yRot=side*.14F;
            thighs[s].yScale=1-.85F*brood;
        }
    }
}
