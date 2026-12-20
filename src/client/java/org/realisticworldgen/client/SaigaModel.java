package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.joml.Matrix3f;

import java.util.HashMap;

public final class SaigaModel extends EntityModel<SaigaRenderState> {
    public static final int TEX_W=64,ADULT_H=64,YOUNG_H=32;
    /** The idle channels' periods in ticks: the nose breath, the head's drift, the ear flick, the tail. */
    public static final int[] IDLE_PERIODS={53,89,131,181};

    /** One box: name, parent ("" is the root), UV u v, pivot (x, height above ground, z), box origin from the pivot, size, pitch yaw roll in degrees (the pick's row). */
    public record P(String name,String parent,int u,int v,float px,float ph,float pz,float bx,float by,float bz,int w,int h,int d,float rx,float ry,float rz) {}
    private static P p(String n,String par,int u,int v,float px,float ph,float pz,float bx,float by,float bz,int w,int h,int d,float rx,float ry,float rz) {
        return new P(n,par,u,v,px,ph,pz,bx,by,bz,w,h,d,rx,ry,rz);
    }

    /** The picked look B, adult: SaigaCandidates rows 55-67 (angles in degrees here; the pick's deg() is applied when baked). */
    public static final P[] ADULT_ROWS = {
        p("body","",0,0, 0,8.5F,1, -3,-2.5F,-6, 6,5,12, 0,0,0),
        p("neck","",38,0, 0,10,-4, -1.5F,-1.5F,-4, 3,3,4, -14,0,0),
        p("head","",0,18, 0,11,-9, -2,-2,-2, 4,4,4, 5,0,0),
        p("nose","head",18,18, 0,11,-10, -3,0,-3, 6,4,3, 14,0,0),
        p("ear_r","head",38,18, -1.9F,12,-8, -2,-2,0, 2,2,0, 0,-20,-15),
        p("ear_l","head",44,18, 1.9F,12,-8, 0,-2,0, 2,2,0, 0,20,15),
        p("horn_r","head",0,28, -1,12,-9, -.5F,-5,-.5F, 1,5,1, -8,0,-6),
        p("horn_l","head",6,28, 1,12,-9, -.5F,-5,-.5F, 1,5,1, -8,0,4),
        p("leg_fr","",12,28, -1.75F,7,-3.5F, -1,0,-1, 2,7,2, 0,0,0),
        p("leg_fl","",22,28, 1.75F,7,-3.5F, -1,0,-1, 2,7,2, 0,0,0),
        p("leg_hr","",32,28, -1.75F,7,5.5F, -1,0,-1, 2,7,2, 0,0,0),
        p("leg_hl","",42,28, 1.75F,7,5.5F, -1,0,-1, 2,7,2, 0,0,0),
        p("tail","",52,28, 0,10.5F,7, -1,0,-.5F, 2,2,1, 0,0,0)};

    /** The picked look B, lamb: SaigaCandidates rows 82-92, at true size. */
    public static final P[] YOUNG_ROWS = {
        p("body","",0,0, 0,4.5F,1, -2,-1.5F,-3, 4,3,6, 0,0,0),
        p("neck","",22,0, 0,5.5F,-1, -1,-1,-3, 2,2,3, -10,0,0),
        p("head","",0,11, 0,6,-5, -2,-1.5F,-1.5F, 4,3,3, 6,0,0),
        p("nose","head",16,11, 0,5.5F,-5.5F, -2.5F,0,-2, 5,2,2, 10,0,0),
        p("ear_r","head",32,11, -1.9F,7.5F,-4.5F, -2,-1,0, 2,1,0, 0,-20,-12),
        p("ear_l","head",38,11, 1.9F,7.5F,-4.5F, 0,-1,0, 2,1,0, 0,20,12),
        p("leg_fr","",0,19, -1.25F,4,-1, -.5F,0,-.5F, 1,4,1, 0,0,0),
        p("leg_fl","",5,19, 1.25F,4,-1, -.5F,0,-.5F, 1,4,1, 0,0,0),
        p("leg_hr","",10,19, -1.25F,4,3, -.5F,0,-.5F, 1,4,1, 0,0,0),
        p("leg_hl","",15,19, 1.25F,4,3, -.5F,0,-.5F, 1,4,1, 0,0,0),
        p("tail","",20,19, 0,5.5F,4.3F, -.5F,0,-.5F, 1,1,1, 0,0,0)};

    private static float rad(float deg) {return deg*(float)Math.PI/180F;}

    /** The pick's {@code layer()}: pivots are heights above the ground, a child's pose is relative to its parent's pivot. */
    static LayerDefinition layer(P[] rows,int texH) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var at=new HashMap<String,P>();
        defs.put("",mesh.getRoot());
        for(P r:rows) {
            P par=r.parent().isEmpty()?null:at.get(r.parent());
            float ox=par==null?r.px():r.px()-par.px(),oy=par==null?24F-r.ph():par.ph()-r.ph(),oz=par==null?r.pz():r.pz()-par.pz();
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v()).addBox(r.bx(),r.by(),r.bz(),r.w(),r.h(),r.d());
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(ox,oy,oz,rad(r.rx()),rad(r.ry()),rad(r.rz()))));
            at.put(r.name(),r);
        }
        return LayerDefinition.create(mesh,TEX_W,texH);
    }
    public static LayerDefinition createBodyLayer() {return layer(ADULT_ROWS,ADULT_H);}
    public static LayerDefinition createLambLayer() {return layer(YOUNG_ROWS,YOUNG_H);}

    // ---------------------------------------------------------------- the rig

    private final boolean lamb;
    private final ModelPart body,neck,head,nose,earR,earL,hornR,hornL,fl,fr,hl,hr,tail;
    private final ModelPart[] all;
    /** Rest pose of every part: x y z xRot yRot zRot. */
    private final float[][] rest;
    /** Head offset from the neck pivot and the distance the torso settles in sleep. */
    private final float neckDy,neckDz,bodyDrop;
    private final Matrix3f contactRotation=new Matrix3f();

    public SaigaModel(ModelPart root) {
        super(root);
        lamb=!root.getChild("head").hasChild("horn_r");
        body=root.getChild("body");neck=root.getChild("neck");head=root.getChild("head");nose=head.getChild("nose");
        earR=head.getChild("ear_r");earL=head.getChild("ear_l");
        hornR=lamb?null:head.getChild("horn_r");hornL=lamb?null:head.getChild("horn_l");
        fl=root.getChild("leg_fl");fr=root.getChild("leg_fr");hl=root.getChild("leg_hl");hr=root.getChild("leg_hr");tail=root.getChild("tail");
        all=new ModelPart[]{body,neck,head,nose,earR,earL,fl,fr,hl,hr,tail};
        rest=new float[all.length][];
        for(int i=0;i<all.length;i++) rest[i]=new float[]{all[i].x,all[i].y,all[i].z,all[i].xRot,all[i].yRot,all[i].zRot};
        neckDy=head.y-neck.y;neckDz=head.z-neck.z;
        bodyDrop=lamb?3F:6F;
    }

    private float[] r(ModelPart p) {for(int i=0;i<all.length;i++) if(all[i]==p) return rest[i];throw new IllegalArgumentException();}

    /** Back to the rest pose: every pose below SETS its angles from here, never adds to the last frame's. */
    private void reset() {
        for(int i=0;i<all.length;i++) {
            var p=all[i];var s=rest[i];
            p.x=s[0];p.y=s[1];p.z=s[2];p.xRot=s[3];p.yRot=s[4];p.zRot=s[5];
        }
    }

    /** Pitches the neck by {@code d} radians (positive is down) and carries the head's pivot round the neck's, as the pick's rig hangs the head on the root. */
    private void pitchNeck(float d) {
        neck.xRot=r(neck)[3]+d;
        float c=(float)Math.cos(d),s=(float)Math.sin(d);
        float dy=neckDy*c-neckDz*s,dz=neckDy*s+neckDz*c;
        head.y=r(head)[1]+(dy-neckDy);head.z=r(head)[2]+(dz-neckDz);
        head.xRot=r(head)[3]+d;
    }

    private static float sin(float x) {return (float)Math.sin(x);}
    private static float tau(float age,int period,float own) {return (age/period+own)*(float)(Math.PI*2);}

    @Override public void setupAnim(SaigaRenderState state) {
        super.setupAnim(state);
        float age=state.ageInTicks,own=state.individual,pos=BabyWalk.pos(state.walkAnimationPos,state.isBaby),speed=Math.min(1F,state.walkAnimationSpeed);
        reset();
        if(hornR!=null) hornR.visible=hornL.visible=state.male&&!state.isBaby;
        var pose=state.pose;
        boolean licking=!lamb&&state.lick>0&&(pose==SaigaRenderState.Pose.LICK||pose==SaigaRenderState.Pose.IDLE);
        boolean moving=false;
        float bound=0,t=0;
        switch(pose) {
            case WALK->{
                t=pos*.6662F;float stride=sin(t)*.5F*speed;moving=true;
                swing(stride);pitchNeck(.1F);}
            case AMBLE->{
                // the pick's amble: diagonal pairs, head carried low, nose swinging
                t=pos*.8F;float stride=sin(t)*.45F*speed;moving=true;
                // TERM FOR TERM: the pick sets the neck and the head angle and leaves the head's pivot where it is (its head hangs on the root)
                swing(stride);neck.xRot=r(neck)[3]+.12F;head.xRot=r(head)[3]+.22F+sin(t*2)*.03F;}
            case GALLOP,BOLT->{
                // the pick's bolt: fore and hind legs gathered together, the body bounding
                boolean bolt=pose==SaigaRenderState.Pose.BOLT;
                t=pos*(bolt?1.4F:1.1F);float g=sin(t)*(bolt?.85F:.7F)*speed;moving=true;
                fl.xRot+=g;fr.xRot+=g*.9F;hl.xRot-=g;hr.xRot-=g*.9F;
                bound=(float)Math.cos(t*2)*.5F*speed;
                body.xRot+=sin(t)*.08F*speed;
                if(bolt) {
                    // TERM FOR TERM, as the amble: the neck and head angles only, no pivot carried, no tail lift (the pick's bolt has none)
                    neck.xRot=r(neck)[3]+.05F;head.xRot=r(head)[3]+.05F+sin(t)*.06F;
                } else {pitchNeck(.05F);head.xRot+=sin(t)*.06F;}   // GALLOP is a new pose: the carried head
                nose.xRot+=sin(t*2)*.04F;}
            case GRAZE->{
                // Keep the neck and head joined. The adult's upturned nose needs a lower reach.
                pitchNeck((lamb?.95F:1.15F)+sin(tau(age,60,own))*.03F);head.xRot+=.35F+(sin(tau(age,23,own))>.4F?.06F:0F);
                float reach=lamb?-.125F:1.65F;
                neck.y+=reach;head.y+=reach;
                body.xRot+=.03F;}
            case ROAR->{
                // thrown up and out, the bulb swelling and shaking: roared through the nose
                float k=.5F+.5F*sin(tau(age,12,own));
                pitchNeck(-.45F);head.xRot+=-.3F;nose.xRot+=-.18F+k*.12F;nose.zRot=sin(tau(age,6,own))*.04F;
                body.xRot+=-.04F;}
            case SLEEP->{
                // lying: the body on the ground, legs folded under, the head up and still, only the breath
                neck.y+=bodyDrop;tail.y+=bodyDrop;
                pitchNeck(.15F);head.y+=bodyDrop-(lamb?1.0F:1.5F);   // the head carried up off the ground, as a lying saiga does

                // every leg folded exactly flat (a quarter turn) so it lies ON the ground; the asymmetry is in the splay
                fl.xRot=fr.xRot=hl.xRot=hr.xRot=-(float)(Math.PI/2);
                fl.yRot-=.06F;fr.yRot+=.14F;hl.yRot+=.09F;hr.yRot-=.12F;fr.zRot+=.03F;hl.zRot-=.02F;
                body.xRot+=sin(tau(age,70,own))*.012F;
                // Let the belly rock on its lower edge as the chest rises.
                body.y=24F-(lamb?1.5F:2.5F)*(float)Math.cos(body.xRot)-(lamb?3F:6F)*Math.abs(sin(body.xRot));
                head.xRot+=.05F;}
            default->pitchNeck(sin(tau(age,IDLE_PERIODS[1],own))*.02F);
        }
        boolean calm=licking||pose==SaigaRenderState.Pose.IDLE||pose==SaigaRenderState.Pose.GRAZE||pose==SaigaRenderState.Pose.SLEEP;
        // the nose breath (the picked idle), the ear flick and the tail, each on its own period and the animal's own phase
        float breath=sin(tau(age,IDLE_PERIODS[0],own));
        switch(pose) {
            case IDLE->nose.xRot+=breath*.035F;
            case SLEEP->nose.xRot+=breath*.012F;
            case GRAZE->nose.xRot+=breath*.03F;
            case WALK->nose.xRot+=sin(t*2)*.035F;   // a new pose
            case AMBLE->nose.xRot+=sin(t)*.035F;    // the pick's amble nose, at the pick's rate
            default->{}
        }
        if(pose==SaigaRenderState.Pose.IDLE) head.yRot+=sin(tau(age,IDLE_PERIODS[1],own+.3F))*.06F;
        float flick=sin(tau(age,IDLE_PERIODS[2],own));
        if(flick>.93F&&pose!=SaigaRenderState.Pose.SLEEP) {earL.zRot+=.3F*(flick-.93F)/.07F;earR.zRot-=.1F*(flick-.93F)/.07F;}
        if(pose==SaigaRenderState.Pose.SLEEP) {earR.zRot+=.35F;earL.zRot-=.35F;}
        // each ear wanders on its own period, so the pair is never a mirror image
        earR.zRot+=sin(tau(age,97,own+.5F))*.05F;earL.zRot-=sin(tau(age,131,own+.1F))*.04F;
        tail.xRot+=sin(tau(age,IDLE_PERIODS[3],own))*(calm?.08F:0F)+(moving?sin(t*2)*.1F:0F);
        if(pose==SaigaRenderState.Pose.GALLOP) tail.xRot-=.5F;   // the raised tail lives only in the new gallop pose; the pick's bolt has none
        body.y-=bound*.5F;
        if(!moving&&pose!=SaigaRenderState.Pose.SLEEP) {
            // a weight shift: never mirror-symmetric
            fr.xRot+=sin(tau(age,IDLE_PERIODS[3],own+.2F))*.015F;hl.xRot-=sin(tau(age,IDLE_PERIODS[1],own))*.012F;
        }
        if(licking) lick(age,own,state.lick,state.saltLayers);
        if(licking||pose==SaigaRenderState.Pose.SLEEP||pose==SaigaRenderState.Pose.GRAZE) {
            plant(fl);plant(fr);plant(hl);plant(hr);
        }
        if(!lamb) {
            head.xScale=1.06F; head.zScale=1.07F;
            nose.xScale=.63F; nose.yScale=.93F; nose.zScale=1.03F;
            nose.y+=.12F; nose.z+=.25F; nose.xRot-=.14F;
            hornL.yScale=hornR.yScale=1.12F;
            hornL.xRot-=.14F; hornR.xRot-=.14F; hornL.zRot+=.11F; hornR.zRot-=.11F;
            neck.xScale=1.07F; neck.yScale=1.13F; neck.zScale=1.08F;
        }
    }

    // The nose is wider than the jaw. Sweep it sideways, lifting between passes.
    // Angles and shoulder travel are fitted to the adult nose at 0, 2, 4 and 6 model units.
    private static final float[] DIP={1.10F,.75F,.38F,.10F},DROP={1.81F,.05F,-.52F,-.59F};
    private void lick(float age,float own,float amount,int layers) {
        layers=Math.clamp(layers,0,3);
        float blend=amount*amount*(3-2*amount);
        float lift=.5F+.5F*sin(tau(age,18,own));
        pitchNeck((DIP[layers]-.08F*lift)*blend);
        head.xRot+=(.32F-.075F*layers)*blend;
        head.yRot=.12F*sin(tau(age,36,own))*blend;
        nose.xRot+=.06F*lift*blend;
        float reach=(DROP[layers]-.25F*lift)*blend;
        neck.y+=reach;
        head.y+=reach;
    }

    /** Project the lowest corner after both the fold and the sideways splay. */
    private void plant(ModelPart leg) {
        var m=contactRotation.rotationZYX(leg.zRot,leg.yRot,leg.xRot);
        float radius=lamb?.5F:1F,length=lamb?4F:7F;
        leg.y=24F-length*Math.max(0F,m.m11())-radius*(Math.abs(m.m01())+Math.abs(m.m21()));
    }

    /** The diagonal walk: the left fore and the right hind together, the right fore and the left hind against them. */
    private void swing(float a) {
        fl.xRot+=a;hr.xRot+=a;fr.xRot-=a;hl.xRot-=a;
    }
}
