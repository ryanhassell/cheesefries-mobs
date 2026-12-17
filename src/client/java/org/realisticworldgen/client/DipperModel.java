package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;

import java.util.HashMap;
import java.util.List;

/** PF-W1I. THE DIPPER, THE JUDGE-PASSED LOOK A, EXACTLY (rwg-harness art/prospecting-fauna/dipper, branch pf/dipper-art, DipperCandidates A and
 *  the nestling A; frozen: the install changes nothing of the look). Adult, 8 boxes on a 32 x 32 net: a body 4x3x4, a head 3x3x3, one stub
 *  bill 1x1x1, a cocked tail 3x1x2, an arm slab 1x2x4 on each side and a thin leg (a 1x2x1 net drawn half a unit thick) on each side.
 *  Nestling, 7 boxes: body 3x2x3, head 3x2x2, a bill, a wing stub 1x1x2 and a leg 1x1x1 on each side, no tail box. Every number is a HEIGHT above
 *  the ground (model y = 24 - height); the boxes are written the candidate's way ({@link #A} and {@link #YOUNG} rows: name, parent, texture
 *  origin, absolute box, absolute pivot, deformation) and every box is whole units. The eyes are painted on the head; there is no blink (the
 *  lead dropped it).
 *
 *  Names are the woodpecker's: {@code body}, {@code neck0} (an empty joint), {@code head}, {@code bill_upper}, {@code tail0}, {@code wing_*}
 *  (an empty shoulder) {@code > arm_*} and {@code thigh_*}. The nestling is drawn at true size in these units (the entity's hitbox is half), so
 *  the renderer applies no age scale; its walk reads {@link BabyWalk#pos} (vanilla hands a baby a walk position three times an adult's).
 *
 *  POSES are the look's own numbers (DipperCandidates.perch, bob, bedWalk, fly, sing, nestling), blended by the render state: PERCH (a
 *  breath, the head glancing in bursts and held, the tail cocked and flicking, the weight shifting), THE BOB (the knees fold, the whole
 *  bird drops about .8 of a unit and comes back, twice and a pause, the tail flicking up as it rises), THE BED WALK (body level, head down
 *  20 degrees, wings half open and rowing, the feet stepping along the bed), LOW FLIGHT and the SONG (head up 15 degrees, the bill open on
 *  each of six notes). */
public final class DipperModel extends EntityModel<DipperRenderState> {
    public static final int TEX_W=32,TEX_H=32;

    /** One box: name, parent, texture origin (u<0 = an empty joint), absolute box (x0,x1,h0,h1,z0,z1), absolute pivot (x,h,z), deformation. */
    record P(String name,String parent,int u,int v,float x0,float x1,float h0,float h1,float z0,float z1,
             float px,float ph,float pz,float dx,float dy,float dz) {}
    private static P p(String n,String par,int u,int v,float x0,float x1,float h0,float h1,float z0,float z1,float px,float ph,float pz,
                       float dx,float dy,float dz) {return new P(n,par,u,v,x0,x1,h0,h1,z0,z1,px,ph,pz,dx,dy,dz);}
    private static P joint(String n,String par,float px,float ph,float pz) {return new P(n,par,-1,0,0,0,0,0,0,0,px,ph,pz,0,0,0);}

    /** Look A, the adult's eleven rows (eight boxes and three empty joints). */
    static final List<P> A=List.of(
        p("body","",0,0, -2,2,1,4,-2,2, 0,2.5F,0, 0,0,0),
        joint("neck0","body",0,4.5F,-1),
        p("head","neck0",16,0, -1.5F,1.5F,3,6,-4,-1, 0,4.5F,-1, 0,0,0),
        p("bill_upper","head",28,0, -.5F,.5F,4,5,-5,-4, 0,4.5F,-4, 0,0,0),
        p("tail0","body",0,7, -1.5F,1.5F,3,4,1.6F,3.6F, 0,3.5F,1.6F, -.02F,-.02F,-.02F),
        joint("wing_right","body",1.5F,4,-1.5F),
        p("arm_right","wing_right",0,10, 1.5F,2.5F,2,4,-1.5F,2.5F, 1.5F,4,-1.5F, -.03F,-.03F,-.03F),
        joint("wing_left","body",-1.5F,4,-1.5F),
        p("arm_left","wing_left",10,10, -2.5F,-1.5F,2,4,-1.5F,2.5F, -1.5F,4,-1.5F, -.03F,-.03F,-.03F),
        p("thigh_right","body",20,10, .3F,1.3F,0,2,-.2F,.8F, .8F,2,.3F, -.25F,0,-.25F),
        p("thigh_left","body",24,10, -1.3F,-.3F,0,2,0,1, -.8F,2,.5F, -.25F,0,-.25F));

    /** The nestling A: no tail box; the head's x is inflated .03 and its y and z deflated .05 (the judge's round 4). */
    static final List<P> YOUNG=List.of(
        p("body","",0,0, -1.5F,1.5F,.5F,2.5F,-1.5F,1.5F, 0,1.5F,0, 0,0,0),
        joint("neck0","body",0,2.5F,-.5F),
        p("head","neck0",12,0, -1.5F,1.5F,1.5F,3.5F,-2.5F,-.5F, 0,2.5F,-.5F, .03F,-.05F,-.05F),
        p("bill_upper","head",22,0, -.5F,.5F,2,3,-3.5F,-2.5F, 0,2.5F,-2.5F, 0,0,0),
        joint("wing_right","body",1,2.5F,-.5F),
        p("arm_right","wing_right",0,5, 1,2,1.5F,2.5F,-.5F,1.5F, 1,2.5F,-.5F, -.03F,-.03F,-.03F),
        joint("wing_left","body",-1,2.5F,-.5F),
        p("arm_left","wing_left",6,5, -2,-1,1.5F,2.5F,-.5F,1.5F, -1,2.5F,-.5F, -.03F,-.03F,-.03F),
        p("thigh_right","body",12,5, .1F,1.1F,0,1,-.3F,.7F, .6F,1,.2F, -.25F,0,-.25F),
        p("thigh_left","body",16,5, -1.1F,-.1F,0,1,-.3F,.7F, -.6F,1,.2F, -.25F,0,-.25F));

    private static LayerDefinition layer(List<P> rows) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var abs=new HashMap<String,P>();
        for(P r:rows) {
            P par=r.parent().isEmpty()?null:abs.get(r.parent());
            float ox=par==null?0:par.px(),oh=par==null?24:par.ph(),oz=par==null?0:par.pz();
            var cubes=CubeListBuilder.create();
            if(r.u()>=0) cubes.texOffs(r.u(),r.v()).addBox(r.x0()-r.px(),-(r.h1()-r.ph()),r.z0()-r.pz(),
                    r.x1()-r.x0(),r.h1()-r.h0(),r.z1()-r.z0(),new CubeDeformation(r.dx(),r.dy(),r.dz()));
            var parent=par==null?mesh.getRoot():defs.get(r.parent());
            defs.put(r.name(),parent.addOrReplaceChild(r.name(),cubes,PartPose.offset(r.px()-ox,-(r.ph()-oh),r.pz()-oz)));
            abs.put(r.name(),r);
        }
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }
    public static LayerDefinition createBodyLayer() {return layer(A);}
    public static LayerDefinition createChickLayer() {return layer(YOUNG);}
    /** The boxes of a layer, for the tests (rows with a texture origin). */
    static List<P> rows(boolean young) {return young?YOUNG:A;}

    private final boolean young;
    private final ModelPart body,neck,head,upper,tail,wingR,wingL,legR,legL;
    private final float baseY;

    public DipperModel(ModelPart root,boolean young) {
        super(root);
        this.young=young;
        body=root.getChild("body");
        neck=body.getChild("neck0");
        head=neck.getChild("head");
        upper=head.getChild("bill_upper");
        tail=young?null:body.getChild("tail0");
        wingR=body.getChild("wing_right");
        wingL=body.getChild("wing_left");
        legR=body.getChild("thigh_right");
        legL=body.getChild("thigh_left");
        baseY=body.y-(young?0F:.2F);
    }

    // ------------------------------------------------------------------------------------------------ poses

    /** Every number one frame sets. Angles are WORLD angles where they say world (the body's pitch is taken out). */
    static final class Pose {
        float bodyY,bodyPitch,headWorld,headYaw,headRoll,bill,tailWorld,tailYaw,wingOpen,wingOpenL,wingBeat,wingYaw,legR,legL,legScale=1;
    }
    static Pose mix(Pose a,Pose b,float t) {
        var o=new Pose();
        o.bodyY=Mth.lerp(t,a.bodyY,b.bodyY);o.bodyPitch=Mth.lerp(t,a.bodyPitch,b.bodyPitch);
        o.headWorld=Mth.lerp(t,a.headWorld,b.headWorld);o.headYaw=Mth.lerp(t,a.headYaw,b.headYaw);o.headRoll=Mth.lerp(t,a.headRoll,b.headRoll);
        o.bill=Mth.lerp(t,a.bill,b.bill);o.tailWorld=Mth.lerp(t,a.tailWorld,b.tailWorld);o.tailYaw=Mth.lerp(t,a.tailYaw,b.tailYaw);
        o.wingOpen=Mth.lerp(t,a.wingOpen,b.wingOpen);o.wingOpenL=Mth.lerp(t,a.wingOpenL,b.wingOpenL);
        o.wingBeat=Mth.lerp(t,a.wingBeat,b.wingBeat);o.wingYaw=Mth.lerp(t,a.wingYaw,b.wingYaw);
        o.legR=Mth.lerp(t,a.legR,b.legR);o.legL=Mth.lerp(t,a.legL,b.legL);o.legScale=Mth.lerp(t,a.legScale,b.legScale);
        return o;
    }
    private static float frac(float v) {return v-Mth.floor(v);}
    private static float glance(float age,float ind) {
        float s=Mth.sin(age*.06F+ind*9F)+Mth.sin(age*.0431F+ind*3F)*.6F;
        float over=Math.max(0,Math.abs(s)-.55F);
        return Mth.clamp(Math.signum(s)*over*2.4F,-1,1);
    }
    private static float flick(float age,float ind) {
        float f=frac(age*.021F+ind);
        return f<.12F?Mth.sin(f/.12F*Mth.PI):0F;
    }

    /** On a stone, a ball: a breath, the head glancing in bursts and held, the tail cocked and flicking once, the weight shifting. */
    static Pose perch(float age,float ind) {
        var p=new Pose();
        p.bodyPitch=-.21F;p.tailWorld=.785F;
        float breath=Mth.sin(age*.19F+3F+ind*6F)*.5F+.5F;
        float look=glance(age,.47F+ind);
        p.headYaw=look*.7F;p.headRoll=look*.08F;
        p.bodyY=breath*.1F;
        p.tailWorld+=flick(age,.47F+ind)*.35F-breath*.04F;p.tailYaw=look*.08F;
        float shift=Mth.sin(age*.043F+3F+ind*5F);
        p.legR=shift*.05F;p.legL=-shift*.05F;
        p.wingOpen=.03F*breath;p.wingOpenL=p.wingOpen;
        return p;
    }
    /** THE BOB, the cue: the knees fold and the whole bird drops about .8 of a unit and comes back, twice and a pause; the tail flicks up. */
    static Pose bob(float phase,float age,float ind) {
        var p=perch(age,ind);
        float cyc=phase*1.25F;
        float on=cyc<1F?1F:0F;
        float sw=Mth.sin(Mth.PI*frac(cyc*2F));
        float d=sw*sw*on;
        p.bodyY+=.8F*d;
        p.legScale=(2F-.8F*d)/2F;
        p.bodyPitch+=.07F*d;
        p.tailWorld+=Mth.sin(Mth.PI*frac(cyc*2F+.25F))*on*.55F;
        p.legR+=d*.12F;p.legL+=d*.16F;
        p.headWorld+=.12F*d;
        p.headYaw*=.4F;
        return p;
    }
    /** THE BED WALK: body level, head down 20 degrees, wings half open and rowing, tail level, the feet stepping; {@code w} is the stride in radians. */
    static Pose bedWalk(float w) {
        var p=new Pose();
        p.bodyPitch=.02F;p.headWorld=.35F;p.tailWorld=0F;
        p.bodyY=.15F*Mth.sin(2*w);
        p.wingOpen=.55F+.12F*Mth.sin(w);p.wingOpenL=.55F-.12F*Mth.sin(w);
        p.wingBeat=.3F*Mth.sin(w+1F);p.wingYaw=.25F*Mth.sin(w);
        p.legR=.55F*Mth.sin(w);p.legL=-.55F*Mth.sin(w);
        p.headYaw=.1F*Mth.sin(w);
        return p;
    }
    /** LOW FLIGHT: level, the wings out and whirring, the legs trailed, the tail level. */
    static Pose fly(float phase) {
        var p=new Pose();
        float w=Mth.TWO_PI*phase;
        p.bodyPitch=-.04F;p.headWorld=-.02F;p.tailWorld=.05F;p.bodyY=-4F;
        float beat=Mth.sin(w);
        p.wingOpen=p.wingOpenL=Mth.HALF_PI+.12F+.82F*beat;
        p.wingBeat=-.23F*Mth.cos(w);p.wingYaw=.14F+.78F*p.wingBeat;
        p.legR=1.25F;p.legL=1.3F;p.legScale=.7F;
        p.bodyY+=.3F*Mth.sin(w+1.6F);
        return p;
    }
    /** SING: head up 15 degrees, the bill open on each of six notes (the one bill box pitches). */
    static Pose sing(float phase,float age,float ind) {
        var p=perch(age,ind);
        float up=phase<.1F?phase/.1F:phase>.9F?(1F-phase)/.1F:1F;
        float notes=Mth.clamp(phase/.9F,0,1)*6F;
        float pulse=phase<.9F?(float)Math.pow(Mth.sin(Mth.PI*frac(notes)),.8):0F;
        p.headWorld=-.26F*up;
        p.bodyPitch+=-.1F*up;
        p.tailWorld+=.2F*up;
        p.bill=.4F*pulse*up;
        p.headYaw=0;
        p.legR+=.1F*up;
        return p;
    }
    /** A nestling: a breath and a glance, or begging with the head thrown up and the bill wide. */
    static Pose nestling(float age,boolean beg,float walk,float moving) {
        var p=new Pose();
        float breath=Mth.sin(age*.3F)*.5F+.5F;
        p.bodyY=.08F*breath;
        p.headWorld=beg?-.85F:-.1F;
        if(beg) {
            float gape=.5F+.3F*Math.abs(Mth.sin(age*.35F));
            p.bill=gape*.6F;
            p.headYaw=.12F*Mth.sin(age*.2F);
        } else p.headYaw=glance(age,.31F)*.6F;
        p.wingOpen=beg?.25F+.1F*Math.abs(Mth.sin(age*.35F)):.04F;p.wingOpenL=p.wingOpen;
        p.legR=.5F*Mth.sin(walk)*moving;p.legL=-.5F*Mth.sin(walk)*moving;
        return p;
    }

    /** The stride of the feet in radians: one cycle per about 5 blocks of walk; a nestling's position is vanilla's baby position, divided back. */
    static float stride(DipperRenderState s) {return BabyWalk.pos(s.walkAnimationPos,s.isBaby)*1.3F;}

    /** The whole frame, pure: which poses the state asks for and how they blend. */
    static Pose pose(DipperRenderState s) {
        float walk=stride(s);
        if(s.chick>.5F) return nestling(s.ageInTicks,s.beg>.5F,walk,Mth.clamp(s.moving,0F,1F));
        Pose stand=s.sing>=0?sing(s.sing,s.ageInTicks,s.individual):s.bob>=0?bob(s.bob,s.ageInTicks,s.individual):perch(s.ageInTicks,s.individual);
        // feet stepping on a bank: the legs only, so a walking bird does not row its wings
        stand.legR+=.5F*Mth.sin(walk)*s.moving;stand.legL-=.5F*Mth.sin(walk)*s.moving;
        Pose out=s.under>0F?mix(stand,bedWalk(walk),Mth.clamp(s.under,0F,1F)):stand;
        return s.fly>0F?mix(out,fly(s.beat),Mth.clamp(s.fly,0F,1F)):out;
    }

    @Override public void setupAnim(DipperRenderState s) {
        super.setupAnim(s);
        root().getAllParts().forEach(ModelPart::resetPose);
        var p=pose(s);
        float look=young?0F:BirdAnimations.look(s.yRot,70)*(1F-Mth.clamp(s.under,0F,1F))*(1F-Mth.clamp(s.fly,0F,1F));
        body.setPos(body.x,baseY+p.bodyY,body.z);body.xRot=p.bodyPitch;
        head.xRot=p.headWorld-p.bodyPitch;head.yRot=p.headYaw+look*.6F;head.zRot=p.headRoll;
        upper.xRot=(young?0F:.1F)-p.bill;
        if(tail!=null) {tail.xRot=p.tailWorld-p.bodyPitch;tail.yRot=p.tailYaw;}
        float fold=young?.05F:.12F;
        wingR.zRot=-p.wingOpen+fold;wingR.xRot=p.wingBeat;wingR.yRot=p.wingYaw;
        float flight=young?0:Mth.clamp(s.fly,0,1);
        wingL.zRot=p.wingOpenL-fold;wingL.xRot=Mth.lerp(flight,-.9F,1)*p.wingBeat;wingL.yRot=-p.wingYaw;
        wingL.yScale=wingR.yScale=1+flight*(1+.55F*p.wingBeat);
        legR.xRot=-p.bodyPitch+p.legR;legL.xRot=-p.bodyPitch+p.legL;
        legR.yScale=legL.yScale=p.legScale;
    }
}
