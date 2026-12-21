package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.EntityModel;

import java.util.HashMap;

/** LF2-I4. The round-six lioness and cub, with the revised male mane and head. */
public final class LionModel extends EntityModel<LionRenderState> {
    private interface Poser {void apply(LionRenderState.Pose state,float phase);}
    private final Poser poser;

    public LionModel(ModelPart root,boolean cub) {
        super(root);
        poser=bind(root,cub);
    }

    @Override public void setupAnim(LionRenderState state) {
        super.setupAnim(state);
        poser.apply(state.pose,state.phase);
    }

    /** name, parent ("" root), box x,y,z (from the pivot), w,h,d, pivot x,y,z (relative to the parent), rotation degrees. */
    private record P(String name,String parent,float x,float y,float z,float w,float h,float d,float px,float py,float pz,float rx,float ry,float rz) {}

    private static P p(String n,String par,float x,float y,float z,float w,float h,float d,float px,float py,float pz,float rx,float ry,float rz) {
        return new P(n,par,x,y,z,w,h,d,px,py,pz,rx,ry,rz);
    }

    /** An ear 2x2x1, turned 30 degrees outward so the right view shows an ear's face and its dark back, not a 1-wide post. */
    private static P ear(String n,boolean right) {return p(n,"head",-1,-2,-.5F,2,2,1, right?-2.5F:2.5F,-3,-2.5F, 0,right?30:-30,right?-3:4);}

    private static final P[] A = {
        p("chest","",-5,6.5F,0,10,10,7, 0,0,0, 0,0,0),
        p("body","chest",-4,-4.5F,.5F,8,8,6, 0,11,6.5F, 0,0,0),
        p("haunch","chest",-5,6.5F,13,10,9,5, 0,0,0, 0,0,0),
        p("neck","chest",-3,-2.25F,-5.5F,6,6,6, 0,10,1.5F, 0,0,0),
        p("head","neck",-3.5F,-3.5F,-4.5F,7,7,6, 0,-.75F,-4, 0,0,0),
        p("muzzle","head",-2.5F,-.5F,-7.5F,5,2,4, 0,0,0, 0,0,0),
        p("jaw","head",-2.5F,0,-4.25F,5,2,4, 0,1.5F,-3.25F, 0,0,0),
        ear("ear_r",true),ear("ear_l",false),
        p("leg_fr","chest",-1.5F,-1,-2,3,10,4, -3.4F,15,3.5F, 0,0,0),
        p("leg_fl","chest",-1.5F,-1,-2,3,10,4, 3.4F,15,3.5F, 0,0,0),
        p("leg_hr","haunch",-1.5F,-1,-2,3,10,4, -3.4F,15,15.5F, 0,0,0),
        p("leg_hl","haunch",-1.5F,-1,-2,3,10,4, 3.4F,15,15.5F, 0,0,0),
        p("tail","haunch",-1,-1,0,2,2,6, 0,8.5F,17, -50,0,0),
        p("tail_end","tail",-1,-1,-.5F,2,2,5, 0,0,5.5F, 35,0,0),
        p("tail_tuft","tail_end",-1,-1,0,2,2,3, 0,0,4.5F, 0,0,0)};

    /** The mane in two parts, split across the neck (round 5). The COLLAR 13x11x4 is a child of the NECK (pivot at the neck's own
     *  pivot): h 8..19, z -3..1, x +-6.5; the head's rear 2 units (z -3..-1) are inside it. The CAPE 12x11x5 is a child of the
     *  CHEST and never moves: h 7.75..18.75, z -1..4, its front 2 units inside the collar. */
    private static final P COLLAR=p("collar","neck",-6.5F,-5,-4.5F,13,11,4, 0,0,0, 0,0,0);
    private static final P CAPE=p("cape","chest",-6,5.25F,-1,12,11,5, 0,0,0, 0,0,0);

    private static final P[] CUB = {
        p("body","",-2.5F,17,0,5,4,7, 0,0,0, 0,0,0),
        p("neck","body",-1.5F,-1.75F,-2.25F,3,4,3, 0,18,.75F, 0,0,0),
        p("head","neck",-2.5F,-3,-3.5F,5,5,4, 0,-.5F,-1.25F, 0,0,0),
        p("muzzle","head",-1.5F,0,-4.25F,3,2,1, 0,0,0, 0,0,0),
        p("ear_r","head",-.5F,-1,-.5F,1,1,1, -1.5F,-2.75F,-.5F, 0,0,0),
        p("ear_l","head",-.5F,-1,-.5F,1,1,1, 1.5F,-2.75F,-.5F, 0,0,0),
        p("leg_fr","body",-1,0,-1,2,4,2, -1.4F,20,1.5F, 0,0,0),
        p("leg_fl","body",-1,0,-1,2,4,2, 1.4F,20,1.5F, 0,0,0),
        p("leg_hr","body",-1,0,-1,2,4,2, -1.4F,20,5.5F, 0,0,0),
        p("leg_hl","body",-1,0,-1,2,4,2, 1.4F,20,5.5F, 0,0,0),
        p("tail","body",-.5F,-.5F,-.5F,1,1,4, 0,18,6.5F, -50,0,0),
        p("tail_tuft","tail",-.5F,-.5F,0,1,1,2, 0,0,3.25F, 32,0,0)};

    private static P[] plus(P[] base,P... more) {
        var out=new P[base.length+more.length];
        System.arraycopy(base,0,out,0,base.length);
        System.arraycopy(more,0,out,base.length,more.length);
        return out;
    }

    public static LayerDefinition lioness() {return layer(A,128,64);}
    public static LayerDefinition male() {return layer(plus(A,COLLAR,CAPE),128,64);}
    public static LayerDefinition cub() {return layer(CUB,64,32);}

    private static LayerDefinition layer(P[] rows,int tw,int th) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        int u=0,v=0,shelf=0;
        for(P r:rows) {
            int fw=(int)(2*(r.d()+r.w())),fh=(int)(r.d()+r.h());
            if(u+fw>tw) {u=0;v+=shelf;shelf=0;}
            var cubes=CubeListBuilder.create().texOffs(u,v).addBox(r.x(),r.y(),r.z(),r.w(),r.h(),r.d());
            u+=fw;shelf=Math.max(shelf,fh);
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),r.py(),r.pz(),(float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
        }
        return LayerDefinition.create(mesh,tw,th);
    }

    private static ModelPart opt(ModelPart parent,String name) {return parent.hasChild(name)?parent.getChild(name):null;}

    /** How high the pivot of a leg (len below the pivot, half its depth) sits when the leg is pitched th and its low corner is on the ground. */
    private static float foldTop(float len,float half,float th) {
        return (float)(len*Math.cos(th)+half*Math.sin(th));
    }

    private static float ease(float x) {return x*x*(3F-2F*x);}

    public static Poser bind(ModelPart root,boolean cub) {
        ModelPart trunk=root.getChild(cub?"body":"chest");
        ModelPart barrel=cub?null:trunk.getChild("body"),haunch=cub?trunk:trunk.getChild("haunch");
        ModelPart neck=trunk.getChild("neck"),head=neck.getChild("head");
        ModelPart jaw=opt(head,"jaw"),collar=opt(neck,"collar"),cape=opt(trunk,"cape");
        ModelPart fr=trunk.getChild("leg_fr"),fl=trunk.getChild("leg_fl"),hr=haunch.getChild("leg_hr"),hl=haunch.getChild("leg_hl");
        ModelPart tail=haunch.getChild("tail"),tailEnd=opt(tail,"tail_end"),tuft=(tailEnd!=null?tailEnd:tail).getChild("tail_tuft");
        boolean male=collar!=null;
        float end0=tailEnd!=null?tailEnd.xRot:0F;
        ModelPart earR=head.getChild("ear_r"),earL=head.getChild("ear_l");
        float scale=male?1.12F:1F;
        float tail0=tail.xRot,tailY0=tail.y,earR0=earR.zRot,earL0=earL.zRot,tuft0=tuft.xRot,headY0=head.y;
        float legY0=fr.y,foreZ0=fr.z,hindZ0=hr.z,frX0=fr.x,flX0=fl.x,hrX0=hr.x,hlX0=hl.x;
        // the leg below its pivot, and half its depth
        float legLen=cub?4F:9F,legHalf=cub?1F:2F,tailHalf=cub?.5F:1F;
        float foreShift=cub?-.75F:-2F,hindShift=cub?.75F:1.5F,hindOut=cub?1.25F:1.75F;
        // the rest: the trunk's underside on the ground (chest h 7.5, cub body h 3)
        float restDrop=cub?3F:7.5F;
        float headLimit=(float)Math.toRadians(male?22:35),neckLimit=(float)Math.toRadians(male?20:35);
        float pitchLimit=(float)Math.toRadians(male?8:90);
        return (state,phase)->{
            float t=phase*(float)(Math.PI*2);
            float drop=0F,fore=0F,hind=0F,swing=0F,neckX=0F,headX=0F,yaw=0F,tailRot=tail0,tailYaw=0F,jw=0F,tuftLift=0F,breath=0F,bob=0F,flickR=0F,flickL=0F,fold=0F;
            boolean lying=false;
            switch(state) {
                case TROT,RUN,CUB_PLAY,SWIPE -> {
                    float[][] keys=switch(state) {
                        case TROT -> TROT;
                        case RUN -> RUN;
                        case SWIPE -> SWIPE;
                        default -> PLAY;
                    };
                    float u=phase*(keys.length-1);
                    int i=Math.min((int)u,keys.length-2);
                    float b=u-i;
                    float[] from=keys[i],to=keys[i+1];
                    fr.xRot=key(from,to,b,0);fl.xRot=key(from,to,b,1);
                    hr.xRot=key(from,to,b,2);hl.xRot=key(from,to,b,3);
                    drop=key(from,to,b,4)*(cub?.4F:1F);
                    neckX=key(from,to,b,5);tailRot=key(from,to,b,6);
                    tailYaw=key(from,to,b,7);jw=key(from,to,b,8);
                }
                case WALK -> {swing=(float)Math.sin(t)*.38F;neckX=(float)Math.sin(t*2)*.03F;tailYaw=(float)Math.sin(t)*.14F;bob=-(float)Math.abs(Math.sin(t))*.25F;}
                case CROUCH -> {drop=cub?1.5F:4.5F;fold=(float)Math.toRadians(12);neckX=.14F;headX=-.06F;tailRot=0F;tailYaw=(float)Math.sin(t)*.1F;tuftLift=(float)Math.sin(t*2)*.25F;breath=(float)Math.sin(t)*.02F;}
                case STALK -> {drop=cub?1F:3F;fold=(float)Math.toRadians(8);swing=(float)Math.sin(t)*.16F;neckX=male?.15F:.3F;headX=male?-.1F:-.2F; /* round 6: the male pitches half as far, so the collar top does not cut a line against the cape */ tailRot=-.15F;tailYaw=(float)Math.sin(t)*.06F;breath=(float)Math.sin(t)*.01F;}
                case GROWL_TELL -> {drop=cub?1.5F:4.5F;fold=(float)Math.toRadians(12);neckX=.1F;tailRot=0F;tailYaw=(float)Math.sin(t*2)*.75F;tuftLift=(float)Math.sin(t*4)*.3F;
                    jw=(float)Math.toRadians(10);breath=(float)Math.sin(t*2)*.02F;}
                case POUNCE -> {float e=ease(phase<.5F?phase*2F:2F-phase*2F);drop=-4.5F*e*(cub?.4F:1F);fore=-1.35F*e;hind=1.25F*e;neckX=-.1F*e;headX=-.05F*e;tailRot=tail0*(1F-e);tuftLift=-.2F*e;jw=(float)Math.toRadians(12)*e;}
                case ROAR -> {float e=ease(phase<.2F?phase/.2F:phase>.8F?(1F-phase)/.2F:1F);
                    neckX=-(float)Math.toRadians(6)*e;headX=-(float)Math.toRadians(4)*e;jw=(float)Math.toRadians(28)*e;
                    tailYaw=(float)Math.sin(t)*.08F;breath=(float)Math.sin(t*3)*.015F*e;}
                case FEED -> {neckX=(float)Math.toRadians(male?20:28);headX=(float)Math.toRadians(male?8:14)+(float)Math.sin(t*2)*.05F;jw=(float)Math.toRadians(9)*(1F+(float)Math.sin(t*2));
                    tailYaw=(float)Math.sin(t)*.12F;breath=(float)Math.sin(t)*.02F;}
                case DRINK -> {
                    // Settle on all four paws, lap at the bank, then lift clear. The male's
                    // longer muzzle needs less drop. The cub has no separate jaw.
                    float reach=ease(Math.min(1F,Math.min(phase,1F-phase)*8F));
                    float lap=(.5F-.5F*(float)Math.cos(t*6))*reach;
                    drop=(cub?1F:male?3F:3.5F)*reach;
                    fold=.32F*reach;
                    neckX=(cub?.61F:.68F)*reach+.026F*lap;
                    headX=(cub?.18F:male?.12F:.20F)*reach+.016F*lap;
                    jw=.085F*lap;
                    tailRot+=.36F*reach;
                    tailYaw=.12F*(float)Math.sin(t);
                    breath=.015F*(float)Math.sin(2*t);
                }
                case LOOK_LEFT -> {yaw=(float)Math.toRadians(60)+(float)Math.sin(t)*.03F;neckX=-.04F;tailYaw=(float)Math.sin(t)*.15F;breath=(float)Math.sin(t)*.02F;
                    flickL=(float)Math.pow(Math.max(0,Math.sin(t*2)),6)*.3F;}
                case SLEEP -> {
                    // The cub's muzzle and the two adult jaws reach the floor at different turns of the neck.
                    lying=true;drop=restDrop;neckX=cub?.165F:male?.20F:.27F;headX=.10F;yaw=.66F;
                    breath=(float)Math.sin(t)*.037F;tailRot=0F;tailYaw=1.32F;
                }
                case REST -> {lying=true;drop=restDrop;neckX=-.1F+(float)Math.sin(t)*.04F;headX=.04F;yaw=.3F+(float)Math.sin(t)*.06F;breath=(float)Math.sin(t)*.04F;
                    tailRot=0F;tailYaw=.75F+(float)Math.sin(t)*.2F;}
                default -> {yaw=(float)Math.sin(t-.6F*(float)Math.PI)*.3F;neckX=(float)Math.sin(t*2)*.03F;tailYaw=(float)Math.sin(t)*.2F;breath=(float)Math.sin(t)*.025F;
                    flickR=(float)Math.pow(Math.max(0,Math.sin(t*2-.5)),6)*.3F;flickL=(float)Math.pow(Math.max(0,Math.sin(t*2+Math.PI-.5)),6)*.3F;}
            }
            trunk.y=drop+bob;
            // the breath widens the barrel (its top stays in the plane of the chest and haunch tops: no seam across the back)
            if(barrel!=null) barrel.xScale=1F+breath;
            // the neck carries the turn: .4 of the yaw, the head (local) .6, inside its limit
            // round 5: the male's collar is on the neck, so his neck turns 20 at most and his head 22 and pitches 8 against the collar
            float neckYaw=Math.max(-neckLimit,Math.min(neckLimit,yaw*.4F)),headYaw=Math.max(-headLimit,Math.min(headLimit,yaw*.6F));
            neck.xRot=neckX;neck.yRot=neckYaw;
            head.xRot=Math.max(-pitchLimit,Math.min(pitchLimit,headX));head.yRot=headYaw;
            if(cub) head.y=headY0-breath*4F;
            // round 5: the collar is a child of the neck and follows it; it only breathes
            if(collar!=null) collar.xScale=1F+breath*.3F;
            if(cape!=null) cape.xScale=1F+breath*.5F;
            if(jaw!=null) jaw.xRot=jw;
            fr.x=frX0;fl.x=flX0;hr.x=hrX0;hl.x=hlX0;
            fr.z=foreZ0;fl.z=foreZ0;hr.z=hindZ0;hl.z=hindZ0;
            fr.y=legY0;fl.y=legY0;hr.y=legY0;hl.y=legY0;
            tail.y=tailY0;
            if(lying) {
                // the legs lie flat on the ground pointing forward (half their depth above it); the hind pair beside the flanks, one a little ahead
                float flat=-(float)(Math.PI/2),ly=24F-legHalf-trunk.y;
                fr.xRot=flat;fl.xRot=flat;hr.xRot=flat;hl.xRot=flat;
                fr.y=ly;fl.y=ly;hr.y=ly;hl.y=ly;
                fl.z=foreZ0+(cub?.5F:1F);hl.z=hindZ0-(cub?.5F:1F);
                hr.x=hrX0-hindOut;hl.x=hlX0+hindOut;
                // The base of the second link extends half a unit behind its hinge.
                tail.y=24F-tailHalf-trunk.y-(cub||male?0:.08F);
            }
            else if(state!=LionRenderState.Pose.TROT&&state!=LionRenderState.Pose.RUN
                    &&state!=LionRenderState.Pose.CUB_PLAY&&state!=LionRenderState.Pose.SWIPE) {
                if(fold>0F) {
                    // the legs fold UNDER the body, the shoulder leaning forward and the hip back, the feet tucked on the ground
                    float py=24F-foldTop(legLen,legHalf,fold)-trunk.y;
                    fr.y=py;fl.y=py;hr.y=py;hl.y=py;
                    float k=fold/(float)Math.toRadians(50);
                    fr.z=foreZ0+foreShift*k;fl.z=foreZ0+foreShift*k;hr.z=hindZ0+hindShift*k;hl.z=hindZ0+hindShift*k;
                    fore+=fold;hind-=fold;
                }
                fl.xRot=fore+swing;hr.xRot=hind+swing;fr.xRot=fore-swing;hl.xRot=hind-swing;
            }
            tail.xRot=tailRot;
            tail.yRot=tailYaw;
            // the end half keeps its upward curve (35 from the base); lying, it lies nearly flat and curls on round the flank
            if(tailEnd!=null) {
                // a tail held level (crouch, stalk, pounce) keeps only 12 degrees of the curve, so its end does not stand up
                float hang=tail0!=0F?Math.max(0F,Math.min(1F,tailRot/tail0)):1F,low=(float)Math.toRadians(12);
                tailEnd.xRot=lying?(float)Math.toRadians(10):low+(end0-low)*hang+tuftLift*.3F;tailEnd.yRot=tailYaw*.6F;
            }
            tuft.xRot=tuft0+tuftLift*.4F;
            earR.zRot=earR0-flickR;earL.zRot=earL0+flickL;
            // the male is drawn at 1.12 about the ground
            root.xScale=scale;root.yScale=scale;root.zScale=scale;
            if(male) {
                // Compress the lower mane against the ground while keeping its top attached at the shoulders.
                cape.xScale*=1.04F;cape.yScale=lying?.935F:1.08F;cape.zScale=1.1F;cape.xRot-=(float)Math.toRadians(9);
                collar.xScale*=1.01F;collar.yScale=lying?(state==LionRenderState.Pose.SLEEP?1.025F:1.11F):1.15F;
                collar.zScale=1.1F;collar.xRot+=(float)Math.toRadians(1);
                cape.y=CAPE.y()*(1.08F-cape.yScale);
                collar.y=COLLAR.y()*(1.15F-collar.yScale);
                head.xScale=1.07F;head.yScale=1.02F;head.zScale=1.13F;head.xRot+=(float)Math.toRadians(3);
                tail.zScale=1.22F;tail.xRot+=(float)Math.toRadians(10);
            }
            root.x=0F;root.y=24F*(1F-scale);root.zRot=0F;
        };
    }

    private static float key(float[] a,float[] b,float t,int i) {return a[i]+(b[i]-a[i])*t;}

    // Fore right/left, hind right/left, drop, neck, tail pitch/yaw, jaw.
    private static final float[][] TROT={
        {-.56F,.54F,.50F,-.51F,-.8F,-.06F,-.39F,.12F,0},
        {0,0,0,0,0,.04F,-.55F,0,0},
        {.54F,-.56F,-.51F,.50F,-.8F,-.06F,-.39F,-.12F,0},
        {0,0,0,0,0,.04F,-.55F,0,0},
        {-.56F,.54F,.50F,-.51F,-.8F,-.06F,-.39F,.12F,0}};
    private static final float[][] RUN={
        {-.99F,-.82F,.93F,1.06F,-1.9F,-.07F,-.02F,.05F,.08F},
        {-.46F,-.13F,.72F,.46F,-.25F,.08F,-.04F,.09F,.12F},
        {.16F,.50F,.09F,-.25F,0,.17F,-.38F,0,.16F},
        {.65F,.77F,-.73F,-.83F,-1.35F,.11F,-.50F,-.08F,.13F},
        {.13F,-.31F,-.45F,-.12F,0,.03F,-.30F,-.12F,.10F},
        {-.66F,-.85F,.09F,.42F,-.22F,-.04F,-.22F,0,.06F},
        {-.99F,-.82F,.93F,1.06F,-1.9F,-.07F,-.02F,.05F,.08F}};
    private static final float[][] PLAY={
        {0,0,0,0,0,.14F,-1.15F,.5F,0},
        {-.23F,-.2F,.2F,.18F,.38F,.32F,-1.32F,.75F,0},
        {-1.4F,-1F,.81F,.94F,-3.5F,-.18F,-.5F,.16F,.12F},
        {-.19F,-.14F,.4F,.21F,-.08F,.32F,-.39F,-.52F,0},
        {0,-1.55F,0,.21F,0,-.04F,-.67F,-.73F,.09F},
        {0,0,0,0,0,.14F,-1.15F,.5F,0}};
    private static final float[][] SWIPE={
        {0,0,0,0,0,.12F,-.36F,.44F,.15F},
        {-.6F,0,.09F,0,0,-.12F,-.16F,.25F,.22F},
        {-1.68F,-.08F,.1F,0,0,-.06F,-.05F,-.3F,.34F},
        {-.79F,0,.23F,0,0,.22F,-.12F,-.48F,.24F},
        {0,0,0,0,0,.12F,-.36F,.44F,.15F}};
}
