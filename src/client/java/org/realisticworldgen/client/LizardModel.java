package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;

/** SMALL FAUNA 2.18 (SF-31). The installed lizard (look B, r2 of SF-18): TEN parts (head, a long neck, the body, four legs, the tail in
 *  three links, the last two dropping), built to the SMALL-FAUNA brief and judged in the studio.
 *
 *  A long low body 3 wide and 2 deep with its belly one texel off the ground, legs that SPRAWL out sideways as flat sticks (a
 *  lizard's legs swing in the horizontal plane, not under it), a tail as long again as the body, and the eyes PAINTED on the head
 *  (no eye boxes). The GAIT is a trot (diagonal pairs) at a short fast stride: each leg yaws about the hip to carry the foot back
 *  along the ground and rolls the foot up to carry it forward, and the trunk bends into an S that the tail's links follow later.
 *  Poses: idle (breath, glance, a foreleg shuffled), bask (flat on the rock), the push-up display, the dart, a stump, a tail grown
 *  back (shorter, plain), and, for the studio, the tail-drop picture. */
public final class LizardModel extends EntityModel<LizardRenderState> {
    /** The dart: a trot in diagonal pairs, a short fast stride (model units of ground per cycle). */
    public static final Gait.Cycle DART=new Gait.Cycle(Gait.Pattern.TROT,.5F,3.4F);
    public static final float STRIDE=DART.stride();
    /** How far from the hip the foot is, and how high it lifts clear. */
    static final float LEG=1.5F,CLEAR=.95F;
    /** The legs SPRAWL: each stick hangs from the flank a little above the belly and tilts down and out to the ground, so the body
     *  rides low between them. The body's pivot, the hip's height under it and the downward tilt of a leg at rest. */
    static final float BODY_Y=22.5F,HIP=.35F,TILT=.35F;

    // ------------------------------------------------------------------------------------------------ the shared pose

    static final class Pose {
        float rootY,bodyPitch,bodyYaw,bodyRoll;
        float headPitch,headYaw,headRoll,headY,neckPitch;
        float tail1Yaw,tail1Pitch,tail2Yaw,tail2Pitch,tail3Yaw;
        float tipScale=1,tilt=TILT;
        boolean tipVisible=true,endVisible=true;
        final float[] legYaw=new float[4],legRoll=new float[4],legY=new float[4];
    }

    static float ease(float x) {x=Math.clamp(x,0,1);return x*x*(3-2*x);}
    static float win(float x,float a,float b) {return ease((x-a)/(b-a));}

    /** The legs at a trot, from the gait's own foot path. Leg order: fore +x, fore -x, hind +x, hind -x. */
    static void walk(Pose p,Gait.Foot foot,Gait.Cycle cycle,float pos,float amount) {
        for(int i=0;i<4;i++) {
            boolean fore=i<2;
            int side=i%2==0?1:-1;
            float rest=fore?.32F:-.30F;
            Gait.path(foot,cycle.phase(pos,i,4),cycle.duty(),cycle.reach(),0,CLEAR);
            float ang=(float)Math.asin(Math.clamp(Mth.sin(rest)-foot.back/LEG,-.97F,.97F));
            float lift=(float)Math.asin(Math.clamp(foot.clearance/LEG,0,.97F));
            p.legYaw[i]=Mth.lerp(amount,p.legYaw[i],side*ang);
            // the whole stick comes up off the ground through the swing (the hip rides up with it), the toe a little more
            p.legY[i]=Mth.lerp(amount,p.legY[i],-foot.clearance);
            p.legRoll[i]=Mth.lerp(amount,p.legRoll[i],-side*lift*.35F);
        }
    }

    static Pose pose(LizardRenderState s,Gait.Foot foot) {
        var p=new Pose();
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float bask=s.bask,fr=s.freeze;
        float breath=Mth.sin(t*(.13F-.06F*bask)+own);

        // ---- IDLE, always: a breath in the throat, the head glancing, the tail's links drifting later than the body, a
        //      foreleg shuffled now and then -- and never both sides alike
        float glance=Mth.sin(t*.043F+own)*Mth.sin(t*.017F+own*2+.5F);
        p.headYaw=.50F*glance;
        p.headRoll=.07F*glance;
        p.headPitch=-.04F+.07F*Mth.sin(t*.071F+own*3);
        p.headY=(.12F+.10F*bask)*breath;
        p.rootY=.05F*breath;
        p.neckPitch=.38F;                                              // the neck always carries the head up off the shoulders
        p.bodyYaw=.03F*Mth.sin(t*.05F+own*2);
        p.tail1Yaw=.10F*Mth.sin(t*.055F+own+.4F);
        p.tail2Yaw=.24F*Mth.sin(t*.055F+own-.9F);
        p.tail3Yaw=.34F*Mth.sin(t*.055F+own-1.9F);
        for(int i=0;i<4;i++) {
            int side=i%2==0?1:-1;
            float rest=i<2?.32F:-.30F;
            p.legYaw[i]=side*(rest+.05F*Mth.sin(own*(i+1)*1.7F));
        }
        float v1=Math.clamp((Mth.sin(t*.037F+own*5)-.86F)/.14F,0,1);
        p.legRoll[1]+=.35F*v1;p.legYaw[1]-=.30F*v1;p.legY[1]-=.8F*v1;     // the right fore picked up and set down ahead
        float v2=Math.clamp((Mth.sin(t*.029F+own*3+1)-.9F)/.1F,0,1);
        p.legRoll[2]-=.30F*v2;p.legYaw[2]-=.25F*v2;p.legY[2]-=.7F*v2;

        // ---- BASK: down flat, the legs splayed out and pressed to the rock, the head just lifted to the sun, the tail laid out
        if(bask>0) {
            p.rootY+=.5F*bask;                                                   // belly down on the rock (it rides .5 off the ground)
            p.tilt*=1-bask;
            p.neckPitch=Mth.lerp(bask,p.neckPitch,.10F);
            for(int i=0;i<4;i++) {
                int side=i%2==0?1:-1;
                p.legYaw[i]=Mth.lerp(bask,p.legYaw[i],side*(i<2?.58F:-.50F));
                p.legRoll[i]=Mth.lerp(bask,p.legRoll[i],0);
            }
            p.headPitch=Mth.lerp(bask,p.headPitch,-.10F);
            p.headYaw*=1-.6F*bask;
            p.tail1Yaw*=1-.6F*bask;p.tail2Yaw*=1-.4F*bask;
        }

        // ---- FREEZE: stock still mid-dart with the head up and the foreleg planted ahead; only the tail's tip alive
        if(fr>0) {
            p.headPitch=Mth.lerp(fr,p.headPitch,-.30F);
            p.neckPitch=Mth.lerp(fr,p.neckPitch,.55F);
            p.headYaw*=1-.8F*fr;
            p.bodyPitch=-.05F*fr;
            p.legYaw[0]=Mth.lerp(fr,p.legYaw[0],.52F);p.legYaw[1]=Mth.lerp(fr,p.legYaw[1],-.20F);
            p.legYaw[2]=Mth.lerp(fr,p.legYaw[2],-.55F);p.legYaw[3]=Mth.lerp(fr,p.legYaw[3],.15F);
            p.tail3Yaw+=fr*.45F*Mth.sin(t*.45F+own);
            p.tail2Yaw+=fr*.14F*Mth.sin(t*.45F+own-.6F);
        }

        // ---- THE PUSH-UP: three, the front half rising on straightened arms, the head lifting with each
        if(s.bob>=0) {
            float e=Mth.sin(s.bob*Mth.PI*3);e*=e;
            p.rootY-=.9F*e;
            for(int i=0;i<4;i++) {
                int side=i%2==0?1:-1;
                p.legRoll[i]+=side*.70F*e;
            }
            p.headPitch+=-.42F*e;
            p.neckPitch+=.25F*e;
            p.bodyPitch+=-.07F*e;
            p.tail1Pitch=.06F*e;                                          // the tail stays down on the rock while the front rises
            p.tail3Yaw*=1-.7F*e;
        }

        // ---- THE DART: a trot, the trunk S-bending against the feet and the tail's links following later
        float drive=Gait.settle(s.walkAnimationSpeed);
        if(drive>0) {
            walk(p,foot,DART,s.walkAnimationPos,drive);
            float c=s.walkAnimationPos/STRIDE*Mth.TWO_PI;
            p.bodyYaw=Mth.lerp(drive,p.bodyYaw,.17F*Mth.sin(c+.3F));
            p.headYaw=Mth.lerp(drive,p.headYaw,-.12F*Mth.sin(c+.3F));
            p.headPitch=Mth.lerp(drive,p.headPitch,-.14F);
            p.neckPitch=Mth.lerp(drive,p.neckPitch,.30F);
            p.tail1Yaw=Mth.lerp(drive,p.tail1Yaw,-.30F*Mth.sin(c-.4F));
            p.tail2Yaw=Mth.lerp(drive,p.tail2Yaw,-.46F*Mth.sin(c-1.3F));
            p.tail3Yaw=Mth.lerp(drive,p.tail3Yaw,-.55F*Mth.sin(c-2.2F));
        }

        // ---- THE TAIL DROP (studio phase): grabbed and pressed down, the snap and whip, then the sprint on a stump
        if(s.dropT>=0) {
            float u=s.dropT;
            float grab=1-win(u,.20F,.24F);
            float snap=win(u,.20F,.24F)*(1-win(u,.30F,.36F));
            float run=win(u,.30F,.36F);
            p.tipVisible=u<.29F;
            p.endVisible=u<.29F;
            // grabbed: pressed to the rock, the head swung round to the thing that has hold of the tail, the tail pulled out straight
            p.rootY+=.30F*grab*(1-.25F*Mth.sin(u*60));
            p.neckPitch=Mth.lerp(grab,p.neckPitch,.15F);
            p.headYaw=Mth.lerp(grab,p.headYaw,.85F)+0F;
            p.bodyYaw=Mth.lerp(grab,p.bodyYaw,-.22F+.05F*Mth.sin(u*70));
            p.tail1Yaw=Mth.lerp(grab,p.tail1Yaw,.18F);
            p.tail2Yaw=Mth.lerp(grab,p.tail2Yaw,.40F+.06F*Mth.sin(u*90));
            p.tail3Yaw=Mth.lerp(grab,p.tail3Yaw,.55F+.08F*Mth.sin(u*90));
            // the snap: the trunk kicks one way, the tail whips the other, the body lurches forward off the break
            float kick=Mth.sin((u-.20F)/.10F*Mth.PI);kick=Math.max(0,kick);
            p.bodyYaw+=snap*(.55F*kick);
            p.bodyPitch+=-.10F*kick;
            p.tail1Yaw+=snap*(-1.0F*kick);
            p.tail2Yaw+=snap*(-1.2F*kick);
            p.tail3Yaw+=snap*(-1.5F*kick);
            p.headYaw=Mth.lerp(snap,p.headYaw,-.45F);
            // the sprint: the gait at full cry, the stump wagging short and stiff
            if(run>0) {
                float cyc=(u-.30F)/.70F*5.5F;
                walk(p,foot,DART,cyc*STRIDE,run);
                float c=cyc*Mth.TWO_PI;
                p.bodyYaw=Mth.lerp(run,p.bodyYaw,.24F*Mth.sin(c+.3F));
                p.headYaw=Mth.lerp(run,p.headYaw,-.16F*Mth.sin(c+.3F));
                p.headPitch=Mth.lerp(run,p.headPitch,-.12F);
                p.tail1Yaw=Mth.lerp(run,p.tail1Yaw,-.45F*Mth.sin(c-.4F));
                p.rootY=Mth.lerp(run,p.rootY,-.15F);
            }
        }

        // ---- THE TAIL AS IT GROWS: the tip is gone at 0, and a regrown one stops short of the old length
        if(s.regrown) {
            p.tipVisible&=s.tail>.02F;
            p.endVisible&=s.tail>.60F;
            p.tipScale=.72F*Math.clamp(s.tail,.1F,1);
        } else if(s.tail<=.02F) {
            p.tipVisible=false;p.endVisible=false;
        }
        return p;
    }

    static void legs(ModelPart[] legs,Pose p) {
        for(int i=0;i<4;i++) {
            int side=i%2==0?1:-1;
            legs[i].yRot=p.legYaw[i];
            legs[i].zRot=p.legRoll[i]+side*p.tilt;
            // a tilted stick's toe sits higher the further it is yawed (it is a cone about the hip), so the hip sinks by what the yaw
            // gave away: a planted foot then stays ON the ground through the whole stride instead of rising off it
            float rest=i<2?.32F:.30F,th=side*p.legRoll[i]+p.tilt;
            float comp=2F*Mth.sin(th)*(Mth.cos(rest)-Mth.cos(p.legYaw[i]));
            legs[i].y=HIP+p.legY[i]+comp;
        }
    }

    /** The neck lifts the head up off the shoulders (neckPitch), the head takes most of that back so it stays near level, and the
     *  glance and breath are shared out between them: the neck first, the head a little later. */
    static void neckAndHead(ModelPart neck,ModelPart head,Pose p) {
        neck.xRot=-p.neckPitch+p.headPitch*.45F;neck.yRot=p.headYaw*.45F;neck.zRot=p.headRoll*.4F;
        head.y=p.headY;head.xRot=p.headPitch*.55F+p.neckPitch*.80F;head.yRot=p.headYaw*.55F;head.zRot=p.headRoll*.6F;
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1.5F,-1,-1.5F,3,2,3),PartPose.offset(0,BODY_Y,0));
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(12,4).addBox(-1,-.5F,-2,2,1,2),PartPose.offset(0,-.5F,-1.5F));
        neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(12,0).addBox(-1,-1,-2,2,2,2),PartPose.offset(0,0,-2));
        var t1=body.addOrReplaceChild("tail_1",CubeListBuilder.create().texOffs(0,5).addBox(-1,-1,0,2,2,2),PartPose.offset(0,0,1.5F));
        var t2=t1.addOrReplaceChild("tail_2",CubeListBuilder.create().texOffs(8,7).addBox(-1,0,0,2,1,3),PartPose.offset(0,0,2));
        t2.addOrReplaceChild("tail_3",CubeListBuilder.create().texOffs(0,9).addBox(-.5F,0,0,1,1,3),PartPose.offset(0,0,3));
        body.addOrReplaceChild("leg_fl",CubeListBuilder.create().texOffs(20,0).addBox(0,-.5F,-.5F,2,1,1),PartPose.offset(1.2F,HIP,-.9F));
        body.addOrReplaceChild("leg_fr",CubeListBuilder.create().texOffs(20,2).addBox(-2,-.5F,-.5F,2,1,1),PartPose.offset(-1.2F,HIP,-.9F));
        body.addOrReplaceChild("leg_hl",CubeListBuilder.create().texOffs(20,4).addBox(0,-.5F,-.5F,2,1,1),PartPose.offset(1.2F,HIP,.9F));
        body.addOrReplaceChild("leg_hr",CubeListBuilder.create().texOffs(20,6).addBox(-2,-.5F,-.5F,2,1,1),PartPose.offset(-1.2F,HIP,.9F));
        return LayerDefinition.create(mesh,28,16);
    }


    private final ModelPart body,neck,head,t1,t2,t3;
    private final ModelPart[] legs=new ModelPart[4];
    private final Gait.Foot foot=new Gait.Foot();

    public LizardModel(ModelPart root) {
        super(root);
        body=root.getChild("body");neck=body.getChild("neck");head=neck.getChild("head");
        t1=body.getChild("tail_1");t2=t1.getChild("tail_2");t3=t2.getChild("tail_3");
        legs[0]=body.getChild("leg_fl");legs[1]=body.getChild("leg_fr");legs[2]=body.getChild("leg_hl");legs[3]=body.getChild("leg_hr");
    }
    @Override public void setupAnim(LizardRenderState s) {
        super.setupAnim(s);
        var p=pose(s,foot);
        body.y=BODY_Y+p.rootY;body.xRot=p.bodyPitch;body.yRot=p.bodyYaw;body.zRot=p.bodyRoll;
        neckAndHead(neck,head,p);
        t1.xRot=p.tail1Pitch;t1.yRot=p.tail1Yaw;
        t2.visible=p.tipVisible;t2.yRot=p.tail2Yaw;t2.xRot=p.tail2Pitch;t2.zScale=p.tipScale;
        t3.visible=p.endVisible;t3.yRot=p.tail3Yaw;
        legs(legs,p);
    }
}
