package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.realisticworldgen.client.CuttlefishRenderState.Pose;

import java.util.HashMap;

/** MORE FAUNA MF-I16 (cuttlefish.md 10, art plan look B). The common cuttlefish, the PICKED look B (mf/l16 e38110ee2, fin angle 45):
 *  ten boxes, copied from the candidate, every box, pivot and rest pose unchanged.
 *
 *  <pre>
 *    mantle     3 x 2 x 4   z -1 to 3      rear_cap  2 x 2 x 1   z 3 to 4      head  2 x 2 x 2   z -3 to -1
 *    arms       2 x 1 x 2   z -5 to -3, pitched 20 degrees down about the arm root
 *    tentacles  1 x 1 x 3   a child of arms, wholly inside head and arms at rest (grown -.1 so it never z-fights); slides out in STRIKE
 *    arms_raised 2 x 0 x 2  a flat plane on the arm cone, a child of arms; up 60 degrees in STALK
 *    fin_left0/1, fin_right0/1  1 x 0 x 3 planes, front halves z -1 to 2 and rear halves z 1 to 4, hanging 45 degrees on the mantle's lower side edge
 *  </pre>
 *
 *  ZERO-THICK PARTS and the flat-part rule (mf-looks.md): the four fin planes and arms_raised draw one plane twice. The picked skins already type both faces
 *  of each as one plane (the colour that dominated on the rendered sheet where they disagreed, the alpha outline kept), and the rear fin planes sit .06
 *  below the front ones so the overlap cannot z-fight. Nothing was changed at install; {@code CuttlefishInstallTests} pins it.
 *
 *  <p>The eyes are PAINTED on the head's sides (one near-black texel under one pale lid texel), never a part. Every skin is one layout (64 x 32)
 *  and the renderer picks it from the entity's skin byte. What the model reads is {@link CuttlefishRenderState}: the pose (blended by
 *  {@link CuttlefishRenderState#weight}), the accumulated fin phase, the arm raise, the flatten, the tentacle and the settle age. Every channel is
 *  SET from the rest value, never added to. */
public final class CuttlefishModel extends EntityModel<CuttlefishRenderState> {
    public static final int TEX_W=64,TEX_H=32;
    public static final int POSES=Pose.values().length;
    /** A fin flick in SETTLE: ticks between flicks, how far each lifts (radians), and the ticks of flicking before the animal lies. */
    public static final int FLICK_PERIOD=8,FLICK_TICKS=20;
    public static final float FLICK_RAD=.62F;
    /** The fin pair's lag along a side and the right fin's lag behind the left, in cycles (cuttlefish.md Must 6: .1 to .25, and at least .05 left to right). */
    public static final float FRONT_TO_REAR=.18F,LEFT_TO_RIGHT=.2F;
    /** The model's floor: the entity box bottom is at y 24 in model space. */
    public static final float FLOOR=24F;
    /** How far a tentacle slides out of the arm cone at a full strike (units): it clears the arm tips by this much. */
    public static final float TENTACLE_REACH=3.5F;

    private record P(String name,String parent,int u,int v,float x,float y,float z,int w,int h,int d,
                     float px,float py,float pz,float rx,float ry,float rz,float grow) {}
    private static final float D45=45F;
    /** The picked look B, from mf/l16 e38110ee2 CuttlefishCandidates. */
    private static final P[] B={
        new P("mantle","",0,0,-1.5F,-1F,-2F,3,2,4, 0F,22F,1F, 0F,0F,0F,0F),
        new P("rear_cap","",14,0,-1F,-1F,0F,2,2,1, 0F,22F,3F, 0F,0F,0F,0F),
        new P("head","",20,0,-1F,-1F,-2F,2,2,2, 0F,22F,-1F, 0F,0F,0F,0F),
        new P("arms","",28,0,-1F,-.5F,-2F,2,1,2, 0F,22.5F,-3F, 20F,0F,0F,0F),
        new P("tentacles","arms",36,0,-.5F,-.5F,-2F,1,1,3, 0F,0F,0F, 0F,0F,0F,-.1F),
        new P("arms_raised","arms",0,6,-1F,0F,-2F,2,0,2, 0F,-.7F,0F, 0F,0F,0F,0F),
        new P("fin_left0","",8,6,0F,0F,-1F,1,0,3, 1.5F,23F,0F, 0F,0F,D45,0F),
        new P("fin_left1","",16,6,0F,0F,1F,1,0,3, 1.5F,23.06F,0F, 0F,0F,D45,0F),
        new P("fin_right0","",24,6,-1F,0F,-1F,1,0,3, -1.5F,23F,0F, 0F,0F,-D45,0F),
        new P("fin_right1","",32,6,-1F,0F,1F,1,0,3, -1.5F,23.06F,0F, 0F,0F,-D45,0F)};

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        for(P r:B) {
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v()).addBox(r.x(),r.y(),r.z(),r.w(),r.h(),r.d(),new CubeDeformation(r.grow()));
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,PartPose.offsetAndRotation(r.px(),r.py(),r.pz(),
                    (float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
        }
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    private final ModelPart mantle,cap,head,arms,tentacles,raised,fl0,fl1,fr0,fr1;
    private final float mantleY,capY,headY,armsY,fl0Y,fl1Y,fr0Y,fr1Y;
    private final float mantleX,armsX,headX,capX,tentZ,raisedX,fl0Z,fl1Z,fr0Z,fr1Z;

    public CuttlefishModel(ModelPart root) {
        super(root);
        mantle=root.getChild("mantle");cap=root.getChild("rear_cap");head=root.getChild("head");arms=root.getChild("arms");
        tentacles=arms.getChild("tentacles");raised=arms.getChild("arms_raised");
        fl0=root.getChild("fin_left0");fl1=root.getChild("fin_left1");fr0=root.getChild("fin_right0");fr1=root.getChild("fin_right1");
        mantleY=mantle.y;capY=cap.y;headY=head.y;armsY=arms.y;fl0Y=fl0.y;fl1Y=fl1.y;fr0Y=fr0.y;fr1Y=fr1.y;
        mantleX=mantle.xRot;armsX=arms.xRot;headX=head.xRot;capX=cap.xRot;tentZ=tentacles.z;raisedX=raised.xRot;
        fl0Z=fl0.zRot;fl1Z=fl1.zRot;fr0Z=fr0.zRot;fr1Z=fr1.zRot;
    }

    /** What one pose asks of the body, every channel absolute: {@code dy} (units, down), the fins' {@code hang} (radians, 45 degrees at rest) and their wave
     *  amplitude {@code amp}, the links' pitch OFFSETS from rest ({@code arms}, {@code head}) and the amplitudes of the swim's wave through the links
     *  ({@code wArms}, {@code wHead}, {@code wMantle}, {@code wCap}), and the strength of the jet's squeeze {@code jet}. Blended by weight, so a change
     *  of pose is an ease, never a jump. */
    record Target(float dy,float hang,float amp,float arms,float head,float wArms,float wHead,float wMantle,float wCap,float jet) {}

    static final float HANG=(float)Math.toRadians(45),FLAT=(float)Math.toRadians(14),FURLED=(float)Math.toRadians(-75);

    /** The pose's target, pure (the tests call it). */
    static Target target(Pose pose,CuttlefishRenderState s) {
        return switch(pose) {
            case HOVER->new Target(0F,HANG,.20F,0F,0F,0F,0F,0F,0F,0F);
            // pitch at most 6 degrees at the arms (.10), 4 at the cap (.065), so the back line never reads as a hinge
            case SWIM->new Target(0F,HANG,.42F,0F,0F,.10F,.07F,.035F,.065F,0F);
            case SETTLE->{
                float t=s.settleAge;
                float lie=smooth((t-8F)/12F);
                // flicks of the fins for twenty ticks, then a slow ripple on the bed
                yield new Target(.9F*smooth(t/12F),HANG+(FLAT-HANG)*lie,t<FLICK_TICKS?0F:.08F,0F,0F,0F,0F,0F,0F,0F);
            }
            case STALK->new Target(.35F,HANG,.12F,-.17F,.10F,0F,0F,0F,0F,0F);
            case STRIKE->new Target(.35F,HANG,.10F,-.30F,.10F,0F,0F,0F,0F,0F);
            case DEIMATIC->new Target(.6F*s.flatten,HANG+(FLAT-HANG)*s.flatten,.10F,-.10F*s.flatten,0F,0F,0F,0F,0F,0F);
            // the arms swept back level with the body axis (20 degrees up from their rest), the fins furled UP against the flanks (75 degrees up: within
            // 15 degrees of the flank plane, and .26 off the mantle wall so a flat part never z-fights it)
            case JET->new Target(0F,FURLED,0F,-(float)Math.toRadians(20),0F,0F,0F,0F,0F,1F);
            case STRANDED->new Target(1F,FLAT,.05F,0F,0F,0F,0F,0F,0F,0F);
        };
    }
    static float smooth(float x) {x=Math.max(0F,Math.min(1F,x));return x*x*(3F-2F*x);}

    @Override public void setupAnim(CuttlefishRenderState s) {
        super.setupAnim(s);
        float[] w=s.weight!=null&&s.weight.length==POSES?s.weight:null;
        float dy=0,hang=0,amp=0,pa=0,ph=0,wa=0,wh=0,wm=0,wc=0,jet=0;
        for(var pose:Pose.values()) {
            float k=w==null?(pose==s.pose?1F:0F):w[pose.ordinal()];
            if(k<=0F) continue;
            var t=target(pose,s);
            dy+=k*t.dy();hang+=k*t.hang();amp+=k*t.amp();pa+=k*t.arms();ph+=k*t.head();
            wa+=k*t.wArms();wh+=k*t.wHead();wm+=k*t.wMantle();wc+=k*t.wCap();jet+=k*t.jet();
        }
        float tau=(float)(Math.PI*2),ind=s.individual,a=s.ageInTicks;
        // the idle's three channels (breath 50 ticks, an arm sway 90, a head turn 140: their least common multiple is 6300), each shifted by the individual
        float breath=(float)Math.sin(tau*(a/50F+ind));
        float sway=(float)Math.sin(tau*(a/90F+ind*.7F));
        float look=(float)Math.sin(tau*(a/140F+ind*1.3F));
        float f=s.fin+ind;
        // the fins: the right trails the left by LEFT_TO_RIGHT of a cycle, each rear plane its front plane by FRONT_TO_REAR; a settle adds its flicks
        float flick=s.pose==Pose.SETTLE&&s.settleAge<FLICK_TICKS?flick(s.settleAge):0F;
        fl0.zRot=hang-lift(f,0F,amp,flick);
        fl1.zRot=hang-lift(f,FRONT_TO_REAR,amp,flick);
        fr0.zRot=-(hang-lift(f,LEFT_TO_RIGHT,amp,flick));
        fr1.zRot=-(hang-lift(f,LEFT_TO_RIGHT+FRONT_TO_REAR,amp,flick));
        // a wave through the links, each lagging the one before: arms, head, mantle, cap
        float t=tau*s.fin;
        arms.xRot=armsX+pa+wa*(float)Math.sin(t)+.012F*sway;
        head.xRot=headX+ph+wh*(float)Math.sin(t-1F)+.02F*look;
        head.yRot=.06F*look;
        mantle.xRot=mantleX+wm*(float)Math.sin(t-2.2F)+.015F*breath;
        cap.xRot=capX+wc*(float)Math.sin(t-3.4F);
        // the jet's squeeze: the rear leads (the cap first, then the mantle, then the head and the arms trail), one pulse per JET_TICKS
        if(jet>0F) {
            cap.xRot+=jet*.20F*jetPulse(a);
            mantle.xRot+=jet*.20F*jetPulse(a-.08F*JET_TICKS);
            head.xRot+=jet*.20F*jetPulse(a-.20F*JET_TICKS);
            arms.xRot+=jet*.20F*jetPulse(a-.28F*JET_TICKS);
        }
        mantle.y=mantleY+dy;cap.y=capY+dy;head.y=headY+dy;arms.y=armsY+dy;
        fl0.y=fl0Y+dy;fl1.y=fl1Y+dy;fr0.y=fr0Y+dy;fr1.y=fr1Y+dy;
        // the first arm pair up to 60 degrees (STALK, STRIKE) and spread with the flatten (DEIMATIC); the tentacles out and back
        raised.xRot=raisedX-1.05F*Math.max(s.armRaise,.8F*s.flatten);
        // Preserve the picked tip travel. Lengthen toward the base so the
        // rear of the tentacles stays inside the arms at full extension.
        // The strike tests contact at the centre of the .2-block body.
        // Account for the eased pose's vertical offset as the arms unfold.
        float level=(float)Math.asin((FLOOR-1.6F-arms.y)/5.4F);
        arms.xRot+=(level-arms.xRot)*s.tentacle;
        float stretch=.32F*s.tentacle;
        tentacles.zScale=1+stretch;
        tentacles.z=tentZ-TENTACLE_REACH*s.tentacle+1.9F*stretch;
        if(s.pose==Pose.STRANDED) {
            float flop=(float)Math.sin(tau*a/18F);
            mantle.xRot+=.05F*flop;cap.xRot+=.08F*flop;
        }
    }

    /** One fin plane's lift (radians): the base wave at the fin phase less {@code lag} cycles; a settle's flick (0..1) lifts it by {@link #FLICK_RAD}. */
    static float lift(float finPhase,float lag,float amp,float flick) {
        float v=amp*(float)Math.sin((finPhase-lag)*Math.PI*2);
        return flick>0F?Math.max(v,FLICK_RAD*flick):v;
    }
    /** 0..1: a flick of the fins in the first twenty ticks of a settle: lifted for the first half of every {@link #FLICK_PERIOD} ticks. */
    static float flick(int age) {
        float p=(age%FLICK_PERIOD)/(float)FLICK_PERIOD;
        return p<.5F?(float)Math.sin(p*2F*Math.PI):0F;
    }
    public static final int JET_TICKS=12;
    /** A jet's pulse, 0..1, over the {@code JET_TICKS} of a jet. */
    static float jetPulse(float age) {float p=Math.floorMod((int)Math.floor(age*1000F),JET_TICKS*1000)/(JET_TICKS*1000F);return p<.5F?(float)Math.sin(p*2F*Math.PI):0F;}
}
