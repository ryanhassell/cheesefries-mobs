package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.UvPack;

public final class MooseModel extends EntityModel<MooseRenderState> {
    public static final int ADULT_W=128,ADULT_H=112,YOUNG_W=64,YOUNG_H=64;
    /** The idle channels' periods in ticks (the pick's sine rates 2 pi over .113, .097, .10, .09, .037, .031, .021, .03, .017 and .0125, rounded). */
    public static final int[] IDLE_PERIODS={56,65,70,170,202,209,299,370,502};

    /** What the poser needs about a model that the model's own parts do not tell it (the pick's {@code Dims}). */
    record Dims(float bodyY,float pitch,float[] hipX,float[] hipY,float[] hipZ,int[] len,boolean twoLink,int upper,int lower,float clear,
                float feedNeck,float feedHead,Gait.Cycle cycle) {}

    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,28F);
    static final Gait.Cycle CALF_WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,14F);
    public static final Gait.Cycle CALF_WALK_CYCLE=CALF_WALK;
    /** New gaits (the pick drew only the walk): a diagonal trot and a gallop over longer ground; the calf's are half. */
    public static final Gait.Cycle TROT=new Gait.Cycle(Gait.Pattern.TROT,Gait.TROT_DUTY,36F),GALLOP=new Gait.Cycle(Gait.Pattern.GALLOP,Gait.GALLOP_DUTY,56F);
    static final Gait.Cycle CALF_TROT=TROT.scaled(.5F),CALF_GALLOP=GALLOP.scaled(.5F);

    /** Graze shares the water dip's ear, glance and chewing motion. Dry turf needs a lower stance. */
    static final float GRAZE_FEED=.8F,GRAZE_EARS=.55F;
    /** The sleeper's ears roll out to lie flat to each side of the head (rolled in, their edge-on planes cut a thin X across the cheek). */
    static final float SLEEP_EAR_ROLL=.7F;
    /** The sleeper's rack stands more upright (each palm rolled in), so no palm plane lies edge-on across the cheek. */
    static final float SLEEP_PALM_ROLL=.6F;
    static final float SLEEP_NECK=0F,SLEEP_HEAD=.05F,SLEEP_YAW=-.7F,SLEEP_ROLL=.1F,SLEEP_NECK_CALF=.1F,SLEEP_HEAD_CALF=-.1F,SLEEP_YAW_CALF=-.7F,SLEEP_ROLL_CALF=.1F;

    static final float PITCH=-.035F;       // nose-up 2 degrees
    static final float NECK_WORLD=.21F;    // 12 degrees nose-down
    static final float PALM_PITCH=.42F,PALM_ROLL=.58F,PALM_YAW=-.2F;

    static final Dims DIMS_B=new Dims(1.5F,PITCH,new float[]{4,-4,4,-4},new float[]{3.5F,3.5F,3.5F,3.5F},new float[]{-11,-11,9.5F,9.5F},
            new int[]{19,19,19,19},true,9,11,1.6F,.75F,.75F,WALK);
    static final Dims DIMS_BY=new Dims(13.5F,0,new float[]{2F,-2F,2F,-2F},new float[]{1.5F,1.5F,1.5F,1.5F},new float[]{-5,-5,5,5},
            new int[]{9,9,9,9},false,0,0,1F,.8F,.7F,CALF_WALK);

    // ---------------------------------------------------------------- the boxes (the pick's, B)

    /** The pick's {@code adult(true)}. */
    public static LayerDefinition createBodyLayer() {
        var pack=new UvPack(ADULT_W,ADULT_H);
        var root=new MeshDefinition();
        var r=root.getRoot();
        Dims d=DIMS_B;
        int bw=13,bh=11;
        var body=r.addOrReplaceChild("body",pack.box(-bw/2F,-bh/2F,-14,bw,bh,28),PartPose.offsetAndRotation(0,d.bodyY(),0,PITCH,0,0));
        body.addOrReplaceChild("withers",pack.box(-4.5F,-2,-6,9,4,12),PartPose.offsetAndRotation(0,-5.5F,-8,-.175F,0,0));
        int nw=8,nh=10,nl=10;
        var neck=body.addOrReplaceChild("neck",pack.box(-nw/2F,-nh/2F,-nl,nw,nh,nl),PartPose.offsetAndRotation(0,-2.5F,-12F,NECK_WORLD-PITCH,0,0));
        int hl=8;
        var head=neck.addOrReplaceChild("head",pack.box(-3.5F,0,-hl,7,8,hl),PartPose.offset(0,-5.3F,-6.8F));
        head.addOrReplaceChild("muzzle",pack.box(-3,0,-6,6,7,6),PartPose.offsetAndRotation(0,1.5F,-7,.035F,0,0));
        head.addOrReplaceChild("ear_l",pack.box(-1.5F,-5,-.5F,3,5,1),PartPose.offsetAndRotation(4F,2F,-.8F,-.30F,-.20F,.61F));
        head.addOrReplaceChild("ear_r",pack.box(-1.5F,-5,-.5F,3,5,1),PartPose.offsetAndRotation(-4F,2.3F,-.5F,-.12F,.28F,-.58F));
        neck.addOrReplaceChild("bell",pack.box(-1.5F,0,-1.5F,3,8,3),PartPose.offsetAndRotation(0,4F,-6F,-NECK_WORLD,0,0));
        int pw=13;
        head.addOrReplaceChild("palm_l",pack.box(0,0,-8,pw,0,12),PartPose.offsetAndRotation(2.5F,-.8F,-2F,PALM_PITCH,PALM_YAW,-PALM_ROLL));
        head.addOrReplaceChild("palm_r",pack.box(-pw,0,-8,pw,0,12),PartPose.offsetAndRotation(-2.5F,-.8F,-2F,PALM_PITCH+.05F,-PALM_YAW,PALM_ROLL));
        for(int i=0;i<4;i++) {
            boolean fore=i<2;
            var pose=PartPose.offset(d.hipX()[i],d.hipY()[i],d.hipZ()[i]);
            if(!fore) {
                var thigh=body.addOrReplaceChild("leg"+i,pack.box(-2.5F,0,-1.5F,5,9,6),pose);
                thigh.addOrReplaceChild("shank"+i,pack.box(-2,0,-2,4,11,4),PartPose.offset(0,8,1F));
            } else body.addOrReplaceChild("leg"+i,pack.box(-1.5F,0,-2,3,19,4),pose);
        }
        return LayerDefinition.create(root,ADULT_W,ADULT_H);
    }

    /** The pick's {@code young(true)}. */
    public static LayerDefinition createCalfLayer() {
        var pack=new UvPack(YOUNG_W,YOUNG_H);
        var root=new MeshDefinition();
        var r=root.getRoot();
        Dims d=DIMS_BY;
        int bw=6;
        var body=r.addOrReplaceChild("body",pack.box(-bw/2F,-3.5F,-7.5F,bw,7,15),PartPose.offset(0,d.bodyY(),0));
        var neck=body.addOrReplaceChild("neck",pack.box(-2,-2.5F,-5,4,5,5),PartPose.offset(0,-2,-6.5F));
        int hw=5,hl=5;
        var head=neck.addOrReplaceChild("head",pack.box(-hw/2F,0,-hl,hw,6,hl),PartPose.offsetAndRotation(0,-3,-2.5F,.17F,0,0));
        head.addOrReplaceChild("muzzle",pack.box(-2,0,-4,4,4,4),PartPose.offsetAndRotation(0,1.5F,-4,.21F,0,0));
        head.addOrReplaceChild("ear_l",pack.box(-1,-3,-.5F,2,3,1),PartPose.offsetAndRotation(hw/2F+.4F,1.2F,-.6F,-.25F,-.2F,.78F));
        head.addOrReplaceChild("ear_r",pack.box(-1,-3,-.5F,2,3,1),PartPose.offsetAndRotation(-hw/2F-.4F,1.4F,-.4F,-.10F,.25F,-.74F));
        for(int i=0;i<4;i++) {
            boolean fore=i<2;
            int lw=fore?2:3;
            body.addOrReplaceChild("leg"+i,pack.box(-lw/2F,0,-1.5F,lw,9,3),PartPose.offset(d.hipX()[i],d.hipY()[i],d.hipZ()[i]));
        }
        return LayerDefinition.create(root,YOUNG_W,YOUNG_H);
    }

    // ---------------------------------------------------------------- the rig

    private final boolean calf;
    private final Dims d;
    private final ModelPart body,withers,neck,head,muzzle,earL,earR,bell,palmL,palmR;
    private final ModelPart[] legs=new ModelPart[4],shanks=new ModelPart[4];
    private final float body0,neck0,head0,muz0,eL0,eR0,eLz,eRz,bell0,palmP,palmPr,palmZl,palmZr,withers0;
    private final Gait.Foot foot=new Gait.Foot();
    private final Matrix3f torso=new Matrix3f(),limb=new Matrix3f();

    public MooseModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        withers=body.hasChild("withers")?body.getChild("withers"):null;
        calf=withers==null;
        d=calf?DIMS_BY:DIMS_B;
        neck=body.getChild("neck");head=neck.getChild("head");muzzle=head.getChild("muzzle");
        earL=head.getChild("ear_l");earR=head.getChild("ear_r");
        palmL=head.hasChild("palm_l")?head.getChild("palm_l"):null;palmR=head.hasChild("palm_r")?head.getChild("palm_r"):null;
        bell=neck.hasChild("bell")?neck.getChild("bell"):null;
        for(int i=0;i<4;i++) {
            legs[i]=body.getChild("leg"+i);
            shanks[i]=legs[i].hasChild("shank"+i)?legs[i].getChild("shank"+i):null;
        }
        body0=body.xRot;neck0=neck.xRot;head0=head.xRot;muz0=muzzle.xRot;eL0=earL.xRot;eR0=earR.xRot;
        eLz=earL.zRot;eRz=earR.zRot;bell0=bell==null?0:bell.xRot;palmP=palmL==null?0:palmL.xRot;palmPr=palmR==null?0:palmR.xRot;
        palmZl=palmL==null?0:palmL.zRot;palmZr=palmR==null?0:palmR.zRot;withers0=withers==null?0:withers.xRot;
    }

    private Gait.Cycle cycleOf(MooseRenderState.Pose pose) {
        return switch(pose) {
            case TROT->calf?CALF_TROT:TROT;
            case GALLOP,CHARGE->calf?CALF_GALLOP:GALLOP;
            default->d.cycle();
        };
    }

    // Between banks the walk, paddle and dip solve different joint paths. Sample
    // them at the same clock and mix local pivots, so child parts follow the parent.
    private final float[] shorePose=new float[allParts().size()*5],sole=new float[4];

    @Override public void setupAnim(MooseRenderState state) {
        if(state.bankCount()==0) {
            animate(state,state.pose);
            return;
        }
        animate(state,state.bankPose(0));
        float total=state.bankShare(0);
        for(int i=1;i<state.bankCount();i++) {
            float amount=state.bankShare(i);
            total+=amount;
            mix(state,state.bankPose(i),amount/total);
        }
    }

    private void mix(MooseRenderState state,MooseRenderState.Pose next,float t) {
        var parts=allParts();
        int at=0;
        for(int i=0;i<parts.size();i++) {
            var p=parts.get(i);
            shorePose[at++]=p.y;shorePose[at++]=p.z;
            shorePose[at++]=p.xRot;shorePose[at++]=p.yRot;shorePose[at++]=p.zRot;
        }
        torso.rotationZYX(body.zRot,body.yRot,body.xRot);
        for(int i=0;i<4;i++)sole[i]=hoofBottom(i);
        animate(state,next);
        torso.rotationZYX(body.zRot,body.yRot,body.xRot);
        for(int i=0;i<4;i++)sole[i]=Mth.lerp(t,sole[i],hoofBottom(i));
        at=0;
        for(int i=0;i<parts.size();i++) {
            var p=parts.get(i);
            p.y=Mth.lerp(t,shorePose[at++],p.y);
            p.z=Mth.lerp(t,shorePose[at++],p.z);
            p.xRot=Mth.lerp(t,shorePose[at++],p.xRot);
            p.yRot=Mth.lerp(t,shorePose[at++],p.yRot);
            p.zRot=Mth.lerp(t,shorePose[at++],p.zRot);
        }
        // A rotating toe describes an arc. Don't let that arc dig below the bed
        // beyond the penetration already present in the authored stride.
        torso.rotationZYX(body.zRot,body.yRot,body.xRot);
        for(int i=0;i<4;i++) {
            float limit=Math.max(Gait.GROUND,sole[i]);
            legs[i].y+=Math.min(0,limit-hoofBottom(i))/torso.m11();
        }
    }

    private void animate(MooseRenderState state,MooseRenderState.Pose pose) {
        super.setupAnim(state);
        float graze=state.graze<0||calf?(pose==MooseRenderState.Pose.GRAZE?1:0):MobAnimations.ease(state.graze);
        if(graze==1)pose=MooseRenderState.Pose.GRAZE;
        else if(pose==MooseRenderState.Pose.GRAZE)
            pose=MooseRenderState.poseOf(org.realisticworldgen.fabric.fauna.Moose.Work.IDLE,state.grazeApproach);
        var cycle=cycleOf(pose);
        boolean walking=pose==MooseRenderState.Pose.WALK||pose==MooseRenderState.Pose.TROT||pose==MooseRenderState.Pose.GALLOP
                ||pose==MooseRenderState.Pose.WADE||pose==MooseRenderState.Pose.CHARGE;
        boolean swim=pose==MooseRenderState.Pose.SWIM,sleep=pose==MooseRenderState.Pose.SLEEP;
        // ---- the pick's clock (MooseCandidates.poser): t is the age, pos the walk position in the gait's own units, speed 0 to 1
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float pos=walking?BabyWalk.pos(state.walkAnimationPos,state.isBaby):0;
        float speed=walking?Math.min(1,state.walkAnimationSpeed):0;
        float drive=Gait.settle(speed)*(1-graze),still=1-drive;
        float cyc=pos/cycle.stride()*Mth.TWO_PI;
        float breath=MobAnimations.breathe(t,.11F,own);
        boolean grazing=graze>0;
        float lick=!calf&&!state.isBaby&&state.pose==MooseRenderState.Pose.IDLE?MobAnimations.ease(state.lick):0;
        float spread=graze;
        float dip=pose==MooseRenderState.Pose.WADE_FEED?Math.clamp(Mth.sin(state.feed*Mth.PI)*1.6F,0,1):0;
        float feed=grazing?graze*(GRAZE_FEED+.04F*Mth.sin(t*.05F+own)):dip;
        float bob=Mth.abs(Mth.sin(cyc))*drive;

        // ---- poses the pick never drew: extra terms, all zero in idle, walk and wade_feed
        float browse=pose==MooseRenderState.Pose.BROWSE?1:0;
        float tell=pose==MooseRenderState.Pose.STAND?state.tell:0;
        boolean rush=pose==MooseRenderState.Pose.CHARGE,run=pose==MooseRenderState.Pose.GALLOP||rush;
        float xNeck=-.26F*browse+.30F*tell+(rush?.5F:0)-(swim?.18F:0)-(pose==MooseRenderState.Pose.WADE?.08F:0);
        float xHead=-.12F*browse+.15F*tell+(rush?.25F:0)-(swim?.1F:0)+(run&&!rush?.06F:0);
        float xBody=(run?.05F*Mth.sin(cyc)*drive:0)+(swim?-.05F:0)+.05F*tell;

        body.y=d.bodyY()-.30F*bob+.10F*breath*still-(run?.5F*Mth.cos(cyc*2)*drive:0);
        body.xRot=body0+.012F*Mth.sin(cyc*2)*drive+.008F*breath*still-.04F*dip+xBody;
        body.zRot=.02F*Mth.sin(cyc)*drive+.01F*Mth.sin(t*.031F+own*1.7F)*still;
        body.yRot=.025F*Mth.sin(cyc)*drive;
        neck.xRot=neck0+d.feedNeck()*dip+.035F*Mth.sin(cyc*2-.8F)*drive+.015F*breath*still+xNeck;
        head.xRot=head0+d.feedHead()*dip+.04F*Mth.sin(cyc*2-1.4F)*drive+.02F*Mth.sin(t*.03F+own)*still+xHead;
        head.yRot=.22F*Mth.sin(t*.021F+own)*still*(1-feed)+.05F*Mth.sin(cyc)*drive;
        head.zRot=.04F*Mth.sin(t*.017F+own*2.3F)*still;
        muzzle.xRot=muz0+.05F*Mth.sin(t*.4F+own)*feed+.02F*breath+(browse>0?.05F*Mth.sin(t*.33F+own):0)+(grazing?graze*.03F*Mth.sin(t*.7F):0);
        if(grazing) {
            // Pitch about the rear hips. The grazing muzzle reaches ahead of the forelegs,
            // with the bite nearly flat against the turf rather than curled under the chin.
            float bow=calf?.15F:.224F;
            float targetY=d.bodyY()+d.hipZ()[2]*Mth.sin(bow)+d.hipY()[2]*(1-Mth.cos(bow));
            body.xRot=body.xRot*(1-graze)+bow*graze;
            body.zRot*=1-graze;
            body.y=body.y*(1-graze)+targetY*graze;
            neck.xRot=neck.xRot*(1-graze)+((calf?1.10F:1.18F)-bow+.012F*breath)*graze;
            head.xRot=head.xRot*(1-graze)+((calf?-.21F:-.16F)+.01F*Mth.sin(t*.05F+own))*graze;
            head.zRot*=1-.5F*graze;
        }
        if(lick>0) {
            // Keep the neck's world pitch steady. Rock forward about the rear hips just far enough
            // for the lip to brush the surface, then work the nose from side to side.
            int layers=Math.clamp(state.saltLayers,0,3);
            float bow=.233F-.090F*layers-.0005F*layers*layers;
            float sweep=t*.28F+own;
            body.xRot=Mth.lerp(lick,body.xRot,bow);
            body.zRot*=1-lick;
            body.y=Mth.lerp(lick,body.y,d.bodyY()+d.hipZ()[2]*Mth.sin(bow)+d.hipY()[2]*(1-Mth.cos(bow)));
            neck.xRot=Mth.lerp(lick,neck.xRot,1.18F-bow);
            head.xRot=Mth.lerp(lick,head.xRot,-.16F);
            head.yRot=Mth.lerp(lick,head.yRot,.09F*Mth.sin(sweep));
            head.zRot*=1-lick;
            muzzle.xRot=Mth.lerp(lick,muzzle.xRot,muz0+.025F*Mth.cos(2*sweep));
            spread=lick*(1-.32F*layers);
        }
        float flickL=Math.max(0,Mth.sin(t*.113F+own))*Math.max(0,Mth.sin(t*.031F+own*1.3F-1));
        float flickR=Math.max(0,Mth.sin(t*.097F+own*2.2F+2.1F))*Math.max(0,Mth.sin(t*.037F+own*.7F+1));
        float back=.55F*Math.max(tell,rush?1:0)+(grazing?GRAZE_EARS*feed:0);   // ears laid back for the tell and the rush
        earL.xRot=eL0+.30F*flickL*still-.10F*drive+back;
        earR.xRot=eR0+.28F*flickR*still-.10F*drive+back;
        earL.zRot=eLz+.08F*Mth.sin(t*.10F+own)*still;
        earR.zRot=eRz-.08F*Mth.sin(t*.09F+own+2F)*still;
        if(palmL!=null) {
            palmL.xRot=palmP+.015F*Mth.sin(t*.04F+own)+.03F*Mth.sin(cyc*2)*drive+(rush?.18F:0);palmL.zRot=palmZl+.03F*Mth.sin(t*.03F+own*1.5F);
            palmR.xRot=palmPr+.015F*Mth.sin(t*.04F+own+1F)+.03F*Mth.sin(cyc*2+.4F)*drive+(rush?.18F:0);palmR.zRot=palmZr+.03F*Mth.sin(t*.03F+own*1.2F+1F);
            palmL.visible=palmR.visible=state.male&&!state.isBaby&&state.rack!=org.realisticworldgen.fabric.fauna.MooseRack.NONE;
        }
        // the bell hangs plumb: it takes back out whatever the body and neck turn
        if(bell!=null) bell.xRot=bell0-(neck.xRot-neck0)-(body.xRot-body0)+.05F*Mth.sin(cyc*2-.4F)*drive;
        // the hackles: the withers slab lifts with the tell and the rush (the pick leaves it still)
        if(withers!=null) withers.xRot=withers0-.16F*Math.max(tell,rush?.6F:0);

        float clear=d.clear()*(pose==MooseRenderState.Pose.WADE?1.9F:run?1.5F:1F);
        for(int leg=0;leg<4;leg++) {
            boolean fore=leg<2;
            float stand=Gait.toGround(body.y,d.hipX()[leg],d.hipY()[leg],d.hipZ()[leg],body.xRot,body.zRot,0);
            Gait.path(foot,cycle.phase(pos,leg,4),cycle.duty(),cycle.reach()*drive,stand,clear*drive);
            Gait.intoBody(foot,body.xRot);
            if(d.twoLink()&&!fore) {
                // Two links this close to full reach bend hard for a tiny shortfall, which leaned the standing leg rearward. Standing it is
                // plumb under the hip; only a walking leg is solved.
                Gait.solve(foot,d.upper()-1,d.lower(),false);
                legs[leg].xRot=foot.upper*drive-body.xRot*still;
                shanks[leg].xRot=foot.lower*drive;
            } else {
                Gait.solveOne(foot,d.len()[leg],0);
                legs[leg].xRot=foot.upper;
            }
            // a tilted box's lower corner dips below its foot: lift the leg by that much so the sole stays on the floor
            float half=d.len()[leg]==9?1.5F:(d.twoLink()&&!fore?2F:(fore?2F:2.5F));
            float tilt=d.twoLink()&&!fore?legs[leg].xRot+shanks[leg].xRot:foot.upper;
            legs[leg].y=d.hipY()[leg]+foot.slideY-half*Math.abs(Mth.sin(tilt));
            legs[leg].z=d.hipZ()[leg]+foot.slideZ;
            legs[leg].zRot=Gait.againstRoll(body.zRot,d.hipY()[leg],d.len()[leg]);
            legs[leg].yRot=(leg%2==0?1:-1)*.03F;
            if(still>0) legs[leg].xRot+=still*.03F*Mth.sin(t*.0125F+own*3.1F+leg*1.9F);
        }

        if(swim) swimming(t,own);
        else if(sleep) lying(t,own,breath);
        else if(!walking&&pose!=MooseRenderState.Pose.WADE_FEED) plantHooves(spread,1);
        else if(grazing) plantHooves(spread,1-drive);
        if(!calf) {
            muzzle.xScale=.97F; muzzle.yScale=.94F; muzzle.xRot-=.035F;
            if(palmL!=null) {
                palmL.zScale=palmR.zScale=1.09F;
                palmL.xRot-=.052F; palmR.xRot-=.052F;
                palmL.y=palmR.y=.05F;
            }
        }
    }

    /** The idle sway comes after the gait solve. Project the final hoof corners, including
     * the offset second link on a grown moose, and slide each leg along the body's Y axis. */
    private void plantHooves(float spread,float amount) {
        torso.rotationZYX(body.zRot,body.yRot,body.xRot);
        for(int i=0;i<4;i++) {
            ModelPart leg=legs[i];
            if(spread>0&&i<2) {
                leg.z=Mth.lerp(spread,leg.z,d.hipZ()[i]);
                leg.zRot=Mth.lerp(spread,leg.zRot,i==0?-.52F:.52F);
                leg.xRot=Mth.lerp(spread,leg.xRot,-body.xRot);
            }
            leg.y+=amount*(Gait.GROUND-hoofBottom(i))/torso.m11();
        }
    }

    private float hoofBottom(int i) {
        ModelPart leg=legs[i],shank=shanks[i];
        float bottom=body.y+torso.m01()*leg.x+torso.m11()*leg.y+torso.m21()*leg.z;
        limb.set(torso).rotateZYX(leg.zRot,leg.yRot,leg.xRot);
        if(shank!=null) {
            bottom+=limb.m11()*shank.y+limb.m21()*shank.z;
            limb.rotateZYX(shank.zRot,shank.yRot,shank.xRot);
        }
        float halfWidth=(calf?1F:1.5F)+(i<2?0:.5F);
        bottom+=limb.m11()*(shank==null?d.len()[i]:d.lower())
                +Math.abs(limb.m01())*halfWidth+Math.abs(limb.m21())*(calf?1.5F:2F);
        return bottom;
    }

    /** SWIM (new): the legs hang and paddle in diagonal pairs under a body carried a little high, the head up. */
    private void swimming(float t,float own) {
        for(int leg=0;leg<4;leg++) {
            float ph=t*.21F+own+((leg==0||leg==3)?0F:Mth.PI);
            legs[leg].y=d.hipY()[leg]-(calf?1.5F:2.6F);legs[leg].z=d.hipZ()[leg];
            legs[leg].xRot=.55F*Mth.sin(ph)+(leg*.03F);
            if(shanks[leg]!=null) shanks[leg].xRot=.4F*Math.max(0,Mth.sin(ph+1.2F));
            legs[leg].zRot=0;
        }
        body.zRot+=.015F*Mth.sin(t*.07F+own);
        head.yRot+=.08F*Mth.sin(t*.05F+own);
    }

    /** SLEEP (new): the body down on the floor, the four legs folded flat inside its footprint (so no hoof faces a camera), the head laid forward
     *  and low with the cheek turned, the ears dropped, only the breath moves. */
    private void lying(float t,float own,float breath) {
        body.xRot=body0+.01F*breath;
        body.y=calf?Gait.GROUND-3.5F*Mth.cos(body.xRot)-7.5F*Math.abs(Mth.sin(body.xRot))
                :d.bodyY()+16.5F+.15F*breath;
        body.zRot=0;body.yRot=0;
        float fold=1.5F;
        for(int leg=0;leg<4;leg++) {
            legs[leg].z=d.hipZ()[leg];legs[leg].zRot=0;
            boolean fore=leg<2;
            // a box turned flat dips its far corner by half its depth: lift the hip by that much so nothing goes under the floor
            legs[leg].y=d.hipY()[leg]-(calf?1.6F:(fore?3.6F:4.06F));
            if(fore) legs[leg].xRot=fold-(leg==0?.05F:.12F);
            else if(shanks[leg]!=null) {legs[leg].xRot=-fold+(leg==3?.06F:0F);shanks[leg].xRot=2.9F-(leg==3?.08F:0F);}
            else legs[leg].xRot=(calf?fold:-fold)+(leg==3?.06F:0F);   // the calf's hind legs lie stretched behind it (a folded leg would show its sole)
            legs[leg].yRot=(leg%2==0?1:-1)*.03F;
        }
        neck.xRot=neck0+(calf?SLEEP_NECK_CALF:SLEEP_NECK)+.012F*breath;
        head.xRot=head0+(calf?SLEEP_HEAD_CALF:SLEEP_HEAD)+.01F*breath;
        head.yRot=calf?SLEEP_YAW_CALF:SLEEP_YAW;head.zRot=calf?SLEEP_ROLL_CALF:SLEEP_ROLL;
        muzzle.xRot=muz0;
        earL.xRot=eL0+.6F;earR.xRot=eR0+.5F;earL.zRot=eLz+SLEEP_EAR_ROLL;earR.zRot=eRz-SLEEP_EAR_ROLL;
        if(bell!=null) bell.xRot=bell0-1.36F;   // lying, the bell is laid forward along the neck's underside
        if(palmL!=null) {palmL.xRot=palmP+.1F;palmR.xRot=palmPr+.1F;palmL.zRot=palmZl-SLEEP_PALM_ROLL;palmR.zRot=palmZr+SLEEP_PALM_ROLL;}
    }
}
