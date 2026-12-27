package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.UvPack;
import org.realisticworldgen.fabric.fauna.WhiteRhinoceros.Work;

import static org.realisticworldgen.fabric.fauna.WhiteRhinoceros.ANSWER_AT;
import static org.realisticworldgen.fabric.fauna.WhiteRhinoceros.ANSWER_END;
import static org.realisticworldgen.fabric.fauna.WhiteRhinoceros.SQUEAL_TICKS;

public final class RhinocerosModel extends EntityModel<RhinocerosRenderState> {
    public static final int ADULT_W=128,ADULT_H=128,YOUNG_W=64,YOUNG_H=64;
    static final float DEG=Mth.PI/180F;
    private static final float HIND_FOLD=.96F;

    /** The rig height, the body half height and half width, the leg (length, half depth, hip height, x), how far the legs slide into the body when it lies,
     *  the neck and head pitches (degrees): rest, lying, asleep, and the size scale the bob uses. The candidate's own table. */
    record Dims(float rigY,float halfH,float halfW,float legL,float legHd,float hipY,float legX,float tuck,
                float neck,float head,float lieNeck,float lieHead,float sleepNeck,float sleepHead,float sc) {}
    static final Dims ADULT=new Dims(6.5F,7.5F,11F,12F,3.5F,12F,6.5F,1.5F,15,10,0,5,5,10,1F);
    static final Dims YOUNG=new Dims(17F,4F,4F,6F,1.5F,18F,2F,0F,10,8,0,5,3,5,.45F);

    private static PartPose at(Dims d,float x,float y,float z,float rx,float ry,float rz) {return PartPose.offsetAndRotation(x,y-d.rigY(),z,rx,ry,rz);}
    private static PartPose at(Dims d,float x,float y,float z) {return PartPose.offset(x,y-d.rigY(),z);}
    private static CubeListBuilder none() {return CubeListBuilder.create();}

    // ---------------------------------------------------------------- the layers (WhiteRhinocerosDetail.adult() and young())

    public static LayerDefinition createBodyLayer() {
        var pack=new UvPack(128,128);
        var mesh=new MeshDefinition();
        Dims d=ADULT;
        var rig=mesh.getRoot().addOrReplaceChild("rig",none(),PartPose.offset(0,d.rigY(),0));
        // packed in shelves so the sheet stays 128 x 128: body | head, neck, horn tip | hump, muzzle, horn root, ear | legs, tail;
        // the rear horn and the other ear sit in the blank corner of the head net (0,56 to 19,75)
        var bodyBox=pack.box(-11,-1,-19,22,15,40);
        var headBox=pack.box(-6,-6,-16,12,11,19);
        var neckBox=pack.box(-7,-7,-10,14,13,13);
        var tipBox=pack.box(-1,-5,-1,2,5,2);
        var humpBox=pack.box(-9,-3,-20,18,4,13);
        var muzzleBox=pack.box(-7,1,-17,14,5,4);
        var rootBox=pack.box(-3,-3,-3,6,3,6);
        var earLBox=CubeListBuilder.create().texOffs(8,63).addBox(-1,-4,-1,2,4,2);
        var legBoxes=new CubeListBuilder[4];
        for(int i=0;i<4;i++) legBoxes[i]=pack.box(-3.5F,0,-3.5F,7,12,7);
        var tailBox=pack.box(-1,0,-.5F,2,9,2);
        var rearBox=CubeListBuilder.create().texOffs(0,56).addBox(-1.5F,-3,-1.5F,3,3,3);
        var earRBox=CubeListBuilder.create().texOffs(0,63).addBox(-1,-4,-1,2,4,2);
        // the horn tapers in three steps (6, 4, 2 wide: a thick base, round 3) and sweeps back; its net sits in the other blank corner of the head net
        var midBox=CubeListBuilder.create().texOffs(44,56).addBox(-2,-4,-2,4,4,4);
        rig.addOrReplaceChild("body",bodyBox,at(d,0,0,0));
        rig.addOrReplaceChild("hump",humpBox,at(d,0,0,0));
        var neck=rig.addOrReplaceChild("neck",neckBox,at(d,0,5,-15,d.neck()*DEG,0,0));
        var head=neck.addOrReplaceChild("head",headBox,PartPose.offsetAndRotation(0,0,-7,d.head()*DEG,0,0));
        head.addOrReplaceChild("muzzle",muzzleBox,PartPose.ZERO);
        var horn=head.addOrReplaceChild("horn_front",rootBox,PartPose.offsetAndRotation(0,-5,-12,-20*DEG,0,0));
        var mid=horn.addOrReplaceChild("horn_mid",midBox,PartPose.offsetAndRotation(0,-2.5F,.5F,-10*DEG,0,0));
        mid.addOrReplaceChild("horn_tip",tipBox,PartPose.offsetAndRotation(0,-3.5F,.5F,-10*DEG,0,0));
        head.addOrReplaceChild("horn_rear",rearBox,PartPose.offsetAndRotation(0,-5,-6.5F,-20*DEG,0,0));
        head.addOrReplaceChild("ear_l",earLBox,PartPose.offsetAndRotation(4.5F,-5,-5,-20*DEG,0,20*DEG));
        head.addOrReplaceChild("ear_r",earRBox,PartPose.offsetAndRotation(-4.5F,-5,-5,-20*DEG,0,-20*DEG));
        float[] lx={6.5F,-6.5F,6.5F,-6.5F},lz={-13.5F,-13.5F,16.5F,16.5F};
        String[] nm={"leg_fl","leg_fr","leg_hl","leg_hr"};
        for(int i=0;i<4;i++) rig.addOrReplaceChild(nm[i],legBoxes[i],at(d,lx[i],d.hipY(),lz[i]));
        rig.addOrReplaceChild("tail",tailBox,at(d,0,1,20.5F,10*DEG,0,0));
        return LayerDefinition.create(mesh,ADULT_W,ADULT_H);
    }

    public static LayerDefinition createCalfLayer() {
        var pack=new UvPack(64,64);
        var mesh=new MeshDefinition();
        Dims d=YOUNG;
        var rig=mesh.getRoot().addOrReplaceChild("rig",none(),PartPose.offset(0,d.rigY(),0));
        var bodyBox=pack.box(-4,13,-7.5F,8,8,15);
        var tailBox=pack.box(-.5F,0,0,1,4,1);
        var earLBox=pack.box(-.5F,-2,-.5F,1,2,1);
        var earRBox=pack.box(-.5F,-2,-.5F,1,2,1);
        var headBox=pack.box(-3,-3,-7.5F,6,6,9);
        var neckBox=pack.box(-3.5F,-3.5F,-3,7,7,4);
        var legBoxes=new CubeListBuilder[4];
        for(int i=0;i<4;i++) legBoxes[i]=pack.box(-1.5F,0,-1.5F,3,6,3);
        rig.addOrReplaceChild("body",bodyBox,at(d,0,0,0));
        var neck=rig.addOrReplaceChild("neck",neckBox,at(d,0,16.8F,-6,d.neck()*DEG,0,0));
        var head=neck.addOrReplaceChild("head",headBox,PartPose.offsetAndRotation(0,0,-1.5F,d.head()*DEG,0,0));
        head.addOrReplaceChild("ear_l",earLBox,PartPose.offsetAndRotation(2.5F,-2,-2.5F,-20*DEG,0,20*DEG));
        head.addOrReplaceChild("ear_r",earRBox,PartPose.offsetAndRotation(-2.5F,-2,-2.5F,-20*DEG,0,-20*DEG));
        float[] lx={2,-2,2,-2},lz={-5,-5,5,5};
        String[] nm={"leg_fl","leg_fr","leg_hl","leg_hr"};
        for(int i=0;i<4;i++) rig.addOrReplaceChild(nm[i],legBoxes[i],at(d,lx[i],d.hipY(),lz[i]));
        rig.addOrReplaceChild("tail",tailBox,at(d,0,14,7F,10*DEG,0,0));
        return LayerDefinition.create(mesh,YOUNG_W,YOUNG_H);
    }

    // ---------------------------------------------------------------- the rig

    private final boolean calf;
    private final Dims d;
    private final ModelPart rig,neck,head,earL,earR,tail;
    private final ModelPart[] legs;
    private final float eLx,eRx,eLz,eRz,tail0,hip;
    private static final float[] PHASE_OF={0,Mth.PI,Mth.PI,0};

    public RhinocerosModel(ModelPart root,boolean calf) {
        super(root);
        this.calf=calf;
        d=calf?YOUNG:ADULT;
        rig=root.getChild("rig");
        neck=rig.getChild("neck");
        head=neck.getChild("head");
        earL=head.getChild("ear_l");
        earR=head.getChild("ear_r");
        tail=rig.getChild("tail");
        legs=new ModelPart[]{rig.getChild("leg_fl"),rig.getChild("leg_fr"),rig.getChild("leg_hl"),rig.getChild("leg_hr")};
        eLx=earL.xRot;eRx=earR.xRot;eLz=earL.zRot;eRz=earR.zRot;tail0=tail.xRot;
        hip=d.hipY()-d.rigY();
    }

    public ModelPart rig() {return rig;}
    public boolean isCalf() {return calf;}

    // ---------------------------------------------------------------- the animation

    /** The idle channels' period in ticks (the candidate's loops: idle and sleep 80, graze 70, lost 60); the individual stretches each by up to a tenth. */
    public static final int IDLE_TICKS=80,GRAZE_TICKS=70,LOST_TICKS=60,TELL_TICKS=20;
    /** Radians of gait cycle a unit of walk position carries, per gait: the walk's loop is 26 ticks, the trot's 14, the charge's 10 at the speeds vanilla's
     *  walk animation holds for them (the candidate's loop lengths). */
    public static final float WALK_K=.525F,TROT_K=.93F,CHARGE_K=.63F;

    @Override public void setupAnim(RhinocerosRenderState s) {
        super.setupAnim(s);
        Work w=s.work;
        boolean walk=w==Work.WALK||s.stride==Work.WALK,trot=w==Work.TROT||s.stride==Work.TROT,
                charge=w==Work.CHARGE,graze=w==Work.GRAZE,tell=w==Work.TELL,lost=w==Work.LOST,
                wallow=w==Work.WALLOW;
        float rest=s.rest<0?(w==Work.SLEEP?1:0):s.rest;
        float bite=s.graze<0?(graze?1:0):s.graze;
        float sip=s.drink<0?(w==Work.DRINK?1:0):s.drink;
        float feed=bite+sip;
        float awake=(1-rest)*(1-feed);
        boolean gait=walk||trot||charge;
        float ind=s.individual,t=s.ageInTicks,own=ind*Mth.TWO_PI,sc=d.sc();
        float stretch=1F+.1F*ind;
        float pos=BabyWalk.pos(s.walkAnimationPos,s.isBaby);
        float sp=gait?(1-feed)*Math.min(1F,s.walkAnimationSpeed*1.6F):1F;
        float cyc;
        if(walk) cyc=pos*WALK_K;
        else if(trot) cyc=pos*TROT_K;
        else if(charge) cyc=pos*CHARGE_K;
        else if(tell) cyc=Math.clamp(s.tell,0F,TELL_TICKS)/TELL_TICKS*Mth.TWO_PI;
        else if(lost) cyc=t*Mth.TWO_PI/(LOST_TICKS*stretch);
        else cyc=t*Mth.TWO_PI/(IDLE_TICKS*stretch);
        float breath=MobAnimations.breathe(t,.11F,own);
        if(rest>0)breath=Mth.lerp(rest,breath,MobAnimations.breathe(t,.07F,own));
        float chew=t*Mth.TWO_PI/(GRAZE_TICKS*stretch);
        float bob=walk?Mth.abs(Mth.sin(cyc))*.3F*sc*sp:gait?Mth.abs(Mth.sin(cyc))*.8F*sc*sp:0;
        float amp=(walk?25:trot?35:40)*DEG*sp;
        // lying: 1 when the animal is down on its folded legs; the roll rocks 22, 8, 22, 8, 22 degrees (the plan caps it at 40)
        float lie=rest,roll=0,rock=0,phase=Math.clamp(s.wallow,0F,1F);
        if(wallow) {
            lie=Math.clamp(Math.min(phase/.2F,(1-phase)/.2F),0,1);lie=lie*lie*(3-2*lie);
            float in=Math.clamp((phase-.2F)/.1F,0,1)*Math.clamp((.8F-phase)/.1F,0,1);
            rock=in;
            roll=in*(15F+7F*Mth.cos((phase-.2F)/.6F*4*Mth.PI))*DEG;
        }
        lie=Math.max(lie,rest);
        float fold=80*DEG*lie;
        // the low side is the RIGHT (-x, the camera side), so the back turns to the camera and the belly away from it
        rig.zRot=-roll;
        float foldedHip=hip-d.tuck()*lie;
        float legLow=foldedHip+d.legL()*Mth.cos(fold)+d.legHd()*Mth.sin(fold);
        float sn=Mth.sin(roll),cs=Mth.cos(roll);
        float lowest=Math.max(d.halfW()*sn+d.halfH()*cs,(d.legX()+d.legHd())*sn+legLow*cs);
        float breathLift=.05F*breath*sc;
        if(rest>0)lowest=Math.min(hip+d.legL(),lowest);
        rig.y=24F-lowest-bob*(1-rest)-breathLift;
        if(rest>0)rig.y=Math.min(rig.y,24F-d.halfH());

        float n,h,nYaw=0,hYaw=0;
        if(tell) {n=22;h=13+4*(.5F-.5F*Mth.cos(cyc*2));}
        else if(charge) {n=10;h=20+1.5F*Mth.sin(cyc*2);}
        else if(lost) {n=-5;h=10;float look=40*Mth.sin(cyc);nYaw=Math.clamp(look,-20,20);hYaw=Math.clamp(look-nYaw,-25,25);}
        else if(wallow) {n=Mth.lerp(lie,d.neck(),d.lieNeck());h=Mth.lerp(lie,d.head(),d.lieHead())-15*rock;nYaw=-15*rock;}
        else if(gait) {n=d.neck()+3*Mth.sin(cyc*2);h=d.head();}
        else {n=d.neck()+3*Mth.sin(cyc);h=d.head();float look=12*Mth.sin(cyc*2);nYaw=Math.clamp(look,-20,20);hYaw=Math.clamp(look-nYaw,-25,25);}
        if(feed>0) {
            // Keep the bite rhythm, with less reach for the calf. Drinking holds the muzzle nearly still.
            float pulse=Mth.sin(chew*3);
            n=n*(1-feed)+bite*((calf?18:22)+1.5F*pulse)+sip*((calf?19:23)+.35F*pulse);
            h=h*(1-feed)+bite*((calf?12:16)+2*pulse)+sip*(calf?14:18);
            nYaw=nYaw*(1-feed)+bite*3*Mth.sin(chew);
            hYaw*=1-feed;
        }
        if(rest>0) {
            // The calf's belly reaches the ground before its legs finish folding.
            float settle=Math.min(1,rest*(calf?1.3F:1F));
            n=Mth.lerp(settle,n,d.sleepNeck()-(calf?0:2.6F));
            h=Mth.lerp(settle,h,d.sleepHead()+.6F*breath);
            nYaw*=1-settle;
            hYaw*=1-settle;
        }
        float listen=0,pant=0;
        int end=calf?SQUEAL_TICKS:ANSWER_END;
        if(s.call>=0&&s.call<end&&(w==Work.IDLE||walk||graze)) {
            // A short chin lift on the squeal. The cow listens, then breathes out twice.
            float u=Math.min(1,Math.min(s.call/(calf?5:8),(end-s.call)/7));
            listen=u*u*(3-2*u);
            if(!calf&&s.call>=ANSWER_AT&&s.call<ANSWER_AT+14)
                pant=.5F-.5F*Mth.cos((s.call-ANSWER_AT)*Mth.TWO_PI/7);
            n=Mth.lerp(listen,n,calf?0:8);
            h=Mth.lerp(listen,h,calf?-6:3+6*pant);
            nYaw=Mth.lerp(listen,nYaw,.55F*s.callTurn);
            hYaw=Mth.lerp(listen,hYaw,.45F*s.callTurn);
        }
        neck.xRot=n*DEG;neck.yRot=nYaw*DEG;head.xRot=h*DEG;head.yRot=hYaw*DEG;

        float flickL=Math.max(0,Mth.sin(t*.113F+own))*Math.max(0,Mth.sin(t*.031F+own*1.3F-1));
        float flickR=Math.max(0,Mth.sin(t*.087F+own*.7F))*Math.max(0,Mth.sin(t*.043F+own-2));
        float swivL=(lost?.6F:.45F)*Mth.sin(cyc*(lost?2:1)+own),swivR=(lost?.6F:.45F)*Mth.sin(cyc*(lost?3:1)+own*1.7F+1);
        float back=(charge?-.45F:tell?.25F:0)*awake;
        float swivelWeight=gait?0:awake;
        earL.yRot=.26F+swivelWeight*swivL;
        earR.yRot=-swivelWeight*swivR;
        earL.xRot=eLx+back;earR.xRot=eRx+back;
        earL.zRot=eLz+.30F*flickL-(charge?.25F:0);earR.zRot=eRz-.30F*flickR+(charge?.25F:0);
        if(listen>0) {
            float swivel=s.callTurn*DEG;
            earL.yRot=Mth.lerp(listen,earL.yRot,.26F+swivel);
            earR.yRot=Mth.lerp(listen,earR.yRot,swivel);
            float perk=listen*(.28F-.1F*pant);
            earL.zRot-=perk;
            earR.zRot+=perk;
        }
        tail.xRot=tail0+(charge?.6F:0)+.10F*Mth.sin(cyc+own)+(walk?.12F*Mth.sin(cyc):0)+(wallow?.5F*rock*Mth.sin(cyc*5):0);
        tail.zRot=.12F+.15F*Mth.sin(cyc*2+own)+(wallow?.6F*rock*Mth.sin(cyc*5+1):0);

        if(rest>0||feed>0) {
            float idle=t*Mth.TWO_PI/(IDLE_TICKS*stretch);
            tail.xRot=Mth.lerp(awake,tail0+.10F*Mth.sin(idle+own),tail.xRot);
            tail.zRot=Mth.lerp(awake,.12F+.15F*Mth.sin(idle*2+own),tail.zRot);
            tail.xRot+=bite*.10F*(Mth.sin(chew+own)-Mth.sin(idle+own));
            tail.zRot+=bite*.15F*(Mth.sin(chew*2+own)-Mth.sin(idle*2+own));
        }
        float paw=tell?.5F-.5F*Mth.cos(cyc*2):0;
        for(int i=0;i<4;i++) {
            float c=cyc+PHASE_OF[i];
            float th=gait?amp*Mth.sin(c):0,lift=gait?(walk?.8F:1.2F)*sc*sp*Math.max(0,-Mth.cos(c)):0;
            if(tell&&i==1) {th=.58F*paw;lift=4.5F*sc*paw;}
            float dip=d.legL()*Mth.cos(th)+d.legHd()*Math.abs(Mth.sin(th))-d.legL();
            if(rest>0||feed>0&&!wallow) {
                // Project each actual foot corner, including the shallower rear fold and the incoming stride.
                float angle=Mth.lerp(lie,th,-80*DEG*(i<2?1F:HIND_FOLD));
                float reach=d.legL()*Mth.cos(angle)+d.legHd()*Math.abs(Mth.sin(angle));
                legs[i].xRot=angle;
                legs[i].y=24F-rig.y-reach-lift*(1-lie);
            } else if(lie>0) {
                // folded forward along the ground under and beside the belly; the high side legs lift with the roll and unfold a little
                float open=i%2==0?rock*(4+4*Mth.sin(cyc*4+i))*DEG:0;
                legs[i].xRot=-(fold-open)*(i<2?1F:HIND_FOLD);
                legs[i].y=foldedHip;
            } else {
                legs[i].xRot=th;
                legs[i].y=hip-dip-lift+bob;
            }
        }
        if(wallow&&!calf&&rest==0) {
            // Keep the two supporting feet planted as the torso breathes. The hind legs fold a little less,
            // so their low corners reach farther. Use the resting folds here to keep the uphill kicks free.
            float front=breathLift/cs;
            float hind=fold*HIND_FOLD;
            float rear=front+legLow-(foldedHip+d.legL()*Mth.cos(hind)+d.legHd()*Mth.sin(hind));
            legs[0].y+=front;legs[1].y+=front;
            legs[2].y+=rear;legs[3].y+=rear;
        }
        if(!calf) {
            var hump=rig.getChild("hump");
            hump.xScale=1.055F; hump.yScale=1.2F; hump.zScale=.98F;
            hump.xRot-=13*DEG; hump.y+=2.7F;
            neck.xScale=1.12F; neck.yScale=1.06F;
            head.xScale=.96F; head.zScale=.97F; head.xRot+=DEG;
            // Keep the lip close to the face with its rear edge under the cheek.
            var lip=head.getChild("muzzle");
            lip.xScale=.891F; lip.yScale=.65F; lip.zScale=1.63F;
            lip.y=2.54F; lip.z=11.28F;
            var horn=head.getChild("horn_front");
            horn.xScale=.81F; horn.yScale=1.32F; horn.zScale=.94F; horn.xRot+=7*DEG;
            var rear=head.getChild("horn_rear");
            rear.xScale=.94F; rear.yScale=1.18F; rear.zScale=.88F;
            earL.xScale=earR.xScale=1.18F; earL.yScale=earR.yScale=1.22F;
            earL.zRot+=.23F; earR.zRot-=.23F;
        }
    }
}
