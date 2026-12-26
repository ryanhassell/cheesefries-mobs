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
import org.realisticworldgen.client.mob.ModelShapes;

public final class CondorModel extends EntityModel<CondorRenderState> {
    public static final int TEX_W=128,TEX_H=64;
    /** The pick's wing, fold, body height and perch pitch (lines 29-32 of the pick). */
    static final BirdBody.Fold FOLD=new BirdBody.Fold(Mth.HALF_PI,Mth.HALF_PI+.08F,.30F,.6F,.4F);
    static final BirdBody.Wing WING=new BirdBody.Wing(8,10,5,10,7,13);
    static final float BODY_Y=16F,PERCH_PITCH=-.262F;
    /** The individual the pick's sheets were posed at: no phase offset (the pick had none). */
    public static final float REF_INDIVIDUAL=.41F;
    /** Walk position per radian of the stride: a 24-tick stride at a walk (speed .8) as the pick's loop. Perch sway and soar ripple loop lengths in ticks, from the pick's states. */
    public static final float WALK_RATE=3F;
    public static final float PERCH_TICKS=90F,SOAR_TICKS=80F,TAKE_OFF_TICKS=14F;
    /** Flying height of the body over the feet (the pick's soar), and the perched one. */
    static final float AIR_HEIGHT=15.5F,PERCH_HEIGHT=8F;
    /** A flapping condor's stroke, a cycle a tick: slow (about 28 ticks a beat). */
    static final float FLAP_RATE=.036F;
    /** How far a full bank lifts one wing and lowers the other (radians of elevation). */
    static final float BANK_LIFT=.16F;

    private final ModelPart body,ruff,tail,n0,head,up,lo,lr,ll;
    private final BirdBody.Feathers[] wings=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2];

    // Scratch space for the brief overlap of touchdown with the first stride.
    private final ModelPart[] joints;
    private final float[] landing;

    public CondorModel(ModelPart root) {
        super(root);
        joints=root.getAllParts().toArray(ModelPart[]::new);
        landing=new float[joints.length*6];
        body=root.getChild("body");
        ruff=body.getChild("ruff");
        tail=body.getChild("tail0");
        n0=body.getChild("neck0");
        head=n0.getChild("head");
        up=head.getChild("bill_upper");lo=head.getChild("bill_lower");
        lr=head.getChild("lid_right");ll=head.getChild("lid_left");
        for(int s=0;s<2;s++) {
            wings[s]=BirdBody.feathers(body,s==0?1:-1);
            thighs[s]=body.getChild(s==0?"thigh_right":"thigh_left");
        }
    }

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-4F,-3.5F,-4.5F,8F,7F,10F)
                .texOffs(48,0).addBox(-3F,-2.9F,-6F,6F,6F,4F),PartPose.offsetAndRotation(0F,16F,0F,-0.261799F,0F,0F));
        body.addOrReplaceChild("ruff",CubeListBuilder.create()
                .texOffs(68,0).addBox(-4.5F,-3F,-2.7F,9F,4F,4F)
                .texOffs(56,17).addBox(-3.5F,0F,-3F,7F,2F,2F),PartPose.offset(0F,-1F,-4F));
        var neck0=body.addOrReplaceChild("neck0",CubeListBuilder.create()
                .texOffs(36,0).addBox(-1.5F,-7F,-1.5F,3F,8F,3F),PartPose.offsetAndRotation(0F,-1F,-3.5F,1.309F,0F,0F));
        var head=neck0.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(94,0).addBox(-2F,-2.5F,-2.5F,4F,4F,4F),PartPose.offsetAndRotation(0F,-6F,0F,-1.0472F,0F,0F));
        head.addOrReplaceChild("bill_upper",CubeListBuilder.create()
                .texOffs(74,17).addBox(-1.5F,-1F,-2.5F,3F,1F,3F)
                .texOffs(96,17).addBox(-1F,-0.96F,-3.46F,2F,2F,1F,new CubeDeformation(0.09F)),PartPose.offsetAndRotation(0F,0F,-2F,0.15708F,0F,0F));
        head.addOrReplaceChild("bill_lower",CubeListBuilder.create()
                .texOffs(86,17).addBox(-1F,0F,-2.2F,2F,1F,3F),PartPose.offset(0F,0F,-2F));
        var thigh_right=body.addOrReplaceChild("thigh_right",CubeListBuilder.create()
                .texOffs(110,0).addBox(-1.68F,-1.07F,-1.6F,3F,4F,3F),PartPose.offsetAndRotation(2.5F,2.07F,0F,0.261799F,0F,0F));
        var shank_right=thigh_right.addOrReplaceChild("shank_right",CubeListBuilder.create()
                .texOffs(40,17).addBox(-1F,2.23F,-1F,2F,3F,2F),PartPose.offset(0F,0F,0F));
        shank_right.addOrReplaceChild("foot_right",CubeListBuilder.create()
                .texOffs(12,17).addBox(-1.5F,5F,-2.5F,3F,1F,4F),PartPose.offset(0F,0F,0F));
        var thigh_left=body.addOrReplaceChild("thigh_left",CubeListBuilder.create()
                .texOffs(0,17).addBox(-1.32F,-1.07F,-1.6F,3F,4F,3F),PartPose.offsetAndRotation(-2.5F,2.07F,0F,0.261799F,0F,0F));
        var shank_left=thigh_left.addOrReplaceChild("shank_left",CubeListBuilder.create()
                .texOffs(48,17).addBox(-1F,2.23F,-1F,2F,3F,2F),PartPose.offset(0F,0F,0F));
        shank_left.addOrReplaceChild("foot_left",CubeListBuilder.create()
                .texOffs(26,17).addBox(-1.5F,5F,-2.5F,3F,1F,4F),PartPose.offset(0F,0F,0F));
        body.addOrReplaceChild("tail0",ModelShapes.plane(108,22,ModelShapes.Axis.Y,-3,0,0,6,4),PartPose.offset(0,0,3.5F));
        BirdBody.lids(head,106,51,2F,-1F,-1F,1);
        BirdBody.wing(body,1,4.5F,-2.5F,-5F,WING,36,22,0,38,60,38);
        BirdBody.wing(body,-1,-4.5F,-2.5F,-5F,WING,72,22,30,38,0,51);
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    private static final BirdAnimations.Beat SUN_ARM=new BirdAnimations.Beat(-.36F,.03F,.05F,1,0,0);
    private static final BirdAnimations.Beat SUN_HAND=new BirdAnimations.Beat(-.21F,.09F,.16F,1,0,0);

    private static float rad(float deg) {return deg*Mth.DEG_TO_RAD;}

    /** Where the sole of a foot (the middle of its box's floor) is along the body's length, in the entity's frame, for the body's pitch and the thigh's angle in the body's frame.
     *  The hip is 2.07 under the body's origin; the foot box runs 6 down and its middle is half a unit ahead of its pivot. */
    static float footZ(float bodyPitch,float thigh) {
        float y=6F*Mth.cos(thigh)+.5F*Mth.sin(thigh),z=6F*Mth.sin(thigh)-.5F*Mth.cos(thigh);
        return (2.07F+y)*Mth.sin(bodyPitch)+z*Mth.cos(bodyPitch);
    }
    private static float smooth(float x,float a,float b) {
        float k=Math.clamp((x-a)/(b-a),0F,1F);
        return k*k*(3-2*k);
    }

    // At the spring the wings are already raised. Ease each joint to the
    // top of its first full beat instead of jumping into the recovery stroke.
    private static BirdAnimations.Beat launchBeat(float p,float lag) {
        float cycle=p*2.2F-lag;
        if(cycle>=1F)return BirdAnimations.beat(cycle,.9F,.35F);
        var raised=new BirdAnimations.Beat(-.9F,0,0,1,0,0);
        return BirdAnimations.mix(raised,BirdAnimations.beat(0,.9F,.35F),smooth(cycle,.3F*2.2F-lag,1F));
    }

    @Override public void setupAnim(CondorRenderState state) {
        var pose=state.pose;
        boolean moving=pose==CondorRenderState.Pose.WALK||pose==CondorRenderState.Pose.HOP;
        if(!moving||state.aloft||state.ground>=1F) {
            draw(state,pose);
            return;
        }
        // Use the same latched approach as a stationary landing. The landing
        // already eases toward perch, so only blend the new gait on top.
        draw(state,CondorRenderState.Pose.LAND);
        int i=0;
        for(var p:joints) {
            landing[i++]=p.x;landing[i++]=p.y;landing[i++]=p.z;
            landing[i++]=p.xRot;landing[i++]=p.yRot;landing[i++]=p.zRot;
        }
        draw(state,pose);
        float gait=smooth(state.ground,0,1);
        i=0;
        for(var p:joints) {
            p.x=Mth.lerp(gait,landing[i++],p.x);
            p.y=Mth.lerp(gait,landing[i++],p.y);
            p.z=Mth.lerp(gait,landing[i++],p.z);
            p.xRot=Mth.lerp(gait,landing[i++],p.xRot);
            p.yRot=Mth.lerp(gait,landing[i++],p.yRot);
            p.zRot=Mth.lerp(gait,landing[i++],p.zRot);
        }
    }

    private void draw(CondorRenderState state,CondorRenderState.Pose pose) {
        super.setupAnim(state);
        float tau=Mth.TWO_PI,age=state.ageInTicks;
        float own=(state.individual-REF_INDIVIDUAL)*tau;
        // The pick's channels (poser lines 97-159): world leans l0 and l1 of the neck (A has one link, l1 = l0), the body's pitch and height, the wings' openness.
        float pitch=PERCH_PITCH,height=PERCH_HEIGHT,l0=rad(60),l1=l0;
        float open=0,legSwing=0,legBack=0,bob=0,yaw=0;
        var arm=BirdAnimations.Beat.HELD;var hand=BirdAnimations.Beat.HELD;
        // The new poses' channels, every one zero at the pick's poses.
        float bankLift=0,roll=0,cup=0,mantle=0,headWorld=0,neckYaw=0,headYaw=0,billOpen=0,blink=0,shrug=0,sway=0,tailFan=0;
        float[] thighFwd={0,0};
        float thigh=Float.NaN,bodyZ=0;

        switch(pose) {
            case WALK,HOP -> {
                float ang=BabyWalk.pos(state.walkAnimationPos,state.isBaby)/WALK_RATE;
                float w=Math.clamp(state.walkAnimationSpeed*2,0,1);
                float s=Mth.sin(ang);
                if(pose==CondorRenderState.Pose.WALK) {
                    legSwing=.55F*s*w;bob=.35F*Math.abs(Mth.sin(ang))*w;
                    l0+=.06F*s*w;l1=l0;
                } else {
                    // HOP (new): both feet push together; the body rises over the hop and the wings flare a little to balance it.
                    float arc=Math.abs(s)*w;
                    bob=1.6F*arc;
                    thighFwd[0]=thighFwd[1]=.55F*arc;
                    open=.38F*arc;
                    arm=new BirdAnimations.Beat(-.35F*arc,0,.1F,1,0,0);hand=new BirdAnimations.Beat(-.3F*arc,0,.1F,1,0,0);
                    l0+=.12F*arc;l1=l0;
                    pitch=PERCH_PITCH*(1-.5F*arc);
                }
            }
            case SOAR,GLIDE -> {
                height=AIR_HEIGHT;open=1;legBack=1.35F;
                l0=rad(30);l1=l0;
                float ripple=pose==CondorRenderState.Pose.SOAR?1F:.5F;
                float st=Mth.sin(tau*age/SOAR_TICKS+own);
                arm=new BirdAnimations.Beat(-.08F+.015F*st*ripple,0,.03F,1,0,0);
                hand=new BirdAnimations.Beat(-.10F+.02F*st*ripple,0,.15F,1,0,0);
                pitch=.03F*st*ripple+(pose==CondorRenderState.Pose.GLIDE?.06F:0F);
                // THE BANK (new): the body rolls into the turn and the wing on the outside of it is held a little higher.
                roll=state.bank*.42F;
                bankLift=state.bank;
            }
            case TAKE_OFF -> {
                float p=state.launch;
                float[] off=BirdAnimations.takeOff(p);
                float crouch=off[0],spring=off[1],stroke=off[2];
                pitch=PERCH_PITCH*(1-spring)+.10F*stroke;
                height=PERCH_HEIGHT+7F*spring;
                open=Math.clamp(crouch+spring+stroke,0,1);
                if(p>.3F) {
                    arm=launchBeat(p,0);
                    hand=launchBeat(p,.06F);
                } else {
                    arm=new BirdAnimations.Beat(-.9F*crouch,0,0,1,0,0);hand=arm;
                }
                // Keep the feet vertical until the trailing angle overtakes the planted pose.
                thigh=Math.max(-pitch,1.2F*spring);
                l0=Mth.lerp(spring,l0,rad(30));l1=l0;
            }
            case FLAP -> {
                // FLAP (new): a slow climbing stroke, the legs trailing, the body rising on the downstroke.
                float cycle=age*FLAP_RATE+own/tau;
                height=AIR_HEIGHT+.9F*Mth.sin(tau*cycle);open=1;legBack=1.35F;
                l0=rad(34);l1=l0;
                arm=BirdAnimations.beat(cycle,.85F,.3F);
                hand=BirdAnimations.beat(cycle-.06F,.85F,.3F);
                pitch=-.14F-.04F*Mth.sin(tau*cycle);
            }
            case LAND -> {
                // LAND (new): from the soar (aloft, coming down) into the perch (settling after touchdown), by how far into the arrival it is. The two ends are
                // two sets of channels, blended by GROUND (0 in the air, then eased up to 1 from the moment of touchdown), so a bird that touches down part way through
                // its arrival (a short last leg: land is below 1) carries on from the pose it was in instead of jumping to the settled one.
                float k=Math.clamp(state.land,0,1);
                float g=state.aloft?0F:Math.clamp(state.ground,0,1);
                // THE ALOFT END IS HELD WHERE IT TOUCHED DOWN: once it is down land falls again, and an aloft end read at the falling value played the arrival backwards while
                // it blended out (the wing reopened, the height rose). So the aloft end's channels are read at the value latched at touchdown (kA); the settled end keeps k.
                float kA=state.aloft?k:Math.clamp(state.touchdown,0,1);
                float[] flA=BirdAnimations.flare(kA),flG=BirdAnimations.flare(k);
                float[] fl={Mth.lerp(g,flA[0],flG[0]),Mth.lerp(g,flA[1],flG[1]),Mth.lerp(g,flA[2],flG[2])};
                cup=fl[0];
                float airA=1-smooth(kA,.2F,1F);                    // how much of the soar's height is left; none once it is down
                float air=airA*(1-g);
                height=Mth.lerp(air,PERCH_HEIGHT,AIR_HEIGHT);
                open=Mth.lerp(g,Mth.lerp(smooth(kA,.75F,1F),1F,.55F),.55F*k);
                float stA=Mth.sin(tau*age/SOAR_TICKS+own)*(1F-kA);
                float st=stA*(1-g);
                // the brake raises both wings into a V (seen from the side a spread wing is a line, so the lift is what shows the cup) and pitches the body up a little less
                arm=new BirdAnimations.Beat(-.08F+.015F*st-.55F*fl[1],0,.03F,1,0,0);
                hand=new BirdAnimations.Beat(-.10F+.02F*st-.5F*fl[1],0,.15F,1,0,0);
                pitch=Mth.lerp(air,PERCH_PITCH,.03F*st)-.12F*fl[1];
                l0=Mth.lerp(air,rad(60),rad(30));l1=l0;
                thighFwd[0]=thighFwd[1]=-.45F*fl[2];
                // the thigh, in the body's frame: tucked back while aloft, brought forward last; blended across the touchdown
                float pitchA=Mth.lerp(airA,PERCH_PITCH,.03F*stA)-.12F*flA[1],pitchG=PERCH_PITCH-.12F*flG[1];
                float legA=1.35F*(1F-flA[2]);
                float thighA=legA>0?legA:-pitchA-.45F*flA[2],thighG=-pitchG-.45F*flG[2];
                thigh=Mth.lerp(g,thighA,thighG);
                // the perch's own sway carries on once it is down, and comes in over the last of the descent
                float sway2=Mth.lerp(g,smooth(k,.5F,1F),1F);
                bob=.1F*Mth.sin(age*.07F+own)*sway2;
                yaw=.06F*Mth.sin(tau*(age/PERCH_TICKS)+own)*sway2;
                tailFan=fl[1];
                roll=state.bank*.42F*air;
                bankLift=state.bank*air;
                // THE FEET STAY PLANTED: the feet come forward of the body and then stand where they came down while the body settles over them (a bird's
                // body comes forward over its feet), so the body is slid by exactly the way the feet's swing and the body's pitch would carry them.
                float plant=Mth.lerp(g,flA[2],1F);
                bodyZ=plant*(footZ(PERCH_PITCH,-PERCH_PITCH)-footZ(pitch,thigh));
            }
            case FEED -> {
                // FEED (new): grounded, the body tipped forward, the neck reaching down to the meat, the bill tearing.
                float f=Math.clamp(state.feed,0,1);
                pitch=Mth.lerp(f,PERCH_PITCH,.05F);
                height=PERCH_HEIGHT-.8F*f;
                l0=Mth.lerp(f,rad(60),rad(118));l1=l0;
                headWorld=1.05F*f+.14F*f*Mth.sin(age*.45F+own);
                billOpen=.35F*f*Math.max(0,Mth.sin(age*.45F+own+1.2F));
                bob=.12F*f*Mth.sin(age*.45F+own);
                // the head is cocked to one side to tear, so its face is never hidden under the chest
                neckYaw=.2F*f;headYaw=.55F*f;
            }
            case PREEN -> {
                // PREEN (new): the perch, the head brought round to a shoulder and the bill worried through the feathers.
                float[] pr=BirdAnimations.preen(state.preen<0?0:state.preen);
                bob=.1F*Mth.sin(age*.07F+own);
                l0=rad(60)-.55F*pr[0];l1=l0;
                headWorld=.9F*pr[0];
                neckYaw=.5F*pr[1];headYaw=.9F*pr[1];
                billOpen=.25F*pr[2];
                mantle=.3F*pr[0];
            }
            default -> {
                // PERCH is the pick's default pose; IDLE (new) adds the head turns, the ruff shrug, the blink and a sway.
                bob=.1F*Mth.sin(age*.07F+own);
                yaw=.06F*Mth.sin(tau*(age/PERCH_TICKS)+own);
                if(pose==CondorRenderState.Pose.IDLE) {
                    float jerk=BirdAnimations.headTurn(age*.013F+own*.3F,1);
                    float look=BirdAnimations.look(state.yRot,70);
                    neckYaw=.25F*jerk+look*.2F;headYaw=.5F*jerk+look*.6F;
                    headWorld=.05F*Mth.sin(age*.06F+own);
                    shrug=BirdAnimations.ruffle(age*.0061F+own*.4F);
                    mantle=.7F*shrug;
                    blink=BirdAnimations.blink(age*.011F+own*.3F);
                    sway=.03F*Mth.sin(age*.031F+own)+.012F*BirdAnimations.shift(age,own);
                }
                if(state.sun>0&&state.ground>=1F) {
                    // Raise both shoulders, hold the fingertips open, fold the wrists first.
                    // Keep the leg geometry and body pitch of the standing bird.
                    open=smooth(state.sun,0,.32F)*(1-smooth(state.sun,.64F,1));
                    arm=SUN_ARM;hand=SUN_HAND;
                    headWorld-=.19F*open;
                    neckYaw*=1-open;headYaw*=1-open;
                    tailFan=.37F*open;
                    shrug=Mth.lerp(open,shrug,.48F);
                }
            }
        }

        body.y=24F-height-bob;body.z=bodyZ;body.xRot=pitch;body.zRot=roll+sway;
        n0.xRot=l0-pitch;n0.yRot=yaw*.5F+neckYaw;
        head.xRot=-l1+headWorld;head.yRot=yaw*.6F+headYaw;
        up.xRot=.17F-.1F*billOpen;lo.xRot=billOpen*.9F;
        lr.yScale=ll.yScale=blink;
        lr.zScale=ll.zScale=blink>0?1:0;
        ruff.xScale=ruff.zScale=1+.10F*shrug;ruff.yScale=1+.30F*shrug;
        tail.xRot=-.5F*tailFan;
        float[] preen=pose==CondorRenderState.Pose.PREEN?BirdAnimations.preen(state.preen<0?0:state.preen):null;
        for(int s=0;s<2;s++) {
            int side=s==0?1:-1;
            float w=preen==null?mantle:(preen[1]*side>0?mantle:0);
            var armS=arm;var handS=hand;
            if(bankLift!=0) {
                // THE BANK (new): the wing on the inside of the turn is held lower, the outer one higher
                armS=new BirdAnimations.Beat(arm.elevation()+side*bankLift*BANK_LIFT,arm.sweep(),arm.flex(),arm.fan(),arm.twist(),arm.power());
                handS=new BirdAnimations.Beat(hand.elevation()+side*bankLift*BANK_LIFT,hand.sweep(),hand.flex(),hand.fan(),hand.twist(),hand.power());
            }
            BirdAnimations.wing(wings[s],side,FOLD,open,armS,handS,cup,w);
            thighs[s].xRot=!Float.isNaN(thigh)?thigh:legBack>0?legBack:-pitch+legSwing*side+thighFwd[s];
        }
    }
}
