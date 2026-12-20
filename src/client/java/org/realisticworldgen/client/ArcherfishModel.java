package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;

/** SMALL FAUNA 2.14 (SF-30 INSTALL of the picked look D). The ARCHERFISH: NINE parts, 14 units nose to tail, 1 texel = 1 unit.
 *
 *  <pre>
 *   body       2 x 4 x 6 and a BELLY KEEL (2 x 1 x 4) under its middle: a convex belly, deepest at the anal fin's front;
 *              the ANAL fin a plane hung from the keel, four long
 *   head       3 long, 3 deep, its top the back line; the UPPER JAW a 2 x 1 x 1 point flush with the top
 *   jaw        the LOWER JAW on its own hinge: a narrow 1 x 1 x 2 chin set 0.5 inside the cheeks, rotated up so it juts past the
 *              upper jaw (the upturned mouth), dropping 0.3 radians on the spit
 *   tail       the stalk 1 x 2 x 1
 *   caudal     the fin, a plane 5 tall and 3 long on its own hinge on the stalk's end
 *   dorsal     a plane 2 tall, far back (z 0..3), standing on the back line
 *   pectoral   a small plane a side, swept back
 *  </pre>
 *  The body pivots at THE EYE (z -5, y -1), on the head's front: the aim pitches the snout up about it, so the mouth stays at the
 *  surface while the tail drops. The eye is painted flush, 2 x 2, on the front of the head side. The poses it answers are the
 *  entity's: hover (the rest), swim, aim, spit and flee (the dart). */
public final class ArcherfishModel extends EntityModel<ArcherfishRenderState> {
    static final float Y=18.5F;
    static final float EY=-1F,EZ=-5F;
    /** One ambient cycle is 50.27 ticks (every ambient rate is a multiple of this, so a studio loop closes on itself). */
    public static final float BASE=.125F,LOOP=Mth.TWO_PI/BASE;
    /** Twenty-seven degrees nose up; how far the body rises so the snout tip sits about 2 under the surface. */
    static final float AIM=.471F,LIFT=-1.7F;
    /** The lower jaw's rest angle (up) and how far it drops on the shot. */
    static final float JAW_UP=-.35F,JAW_DROP=.30F;
    /** The body recoils this far (units) back along its axis on the shot. */
    static final float RECOIL=.5F;
    private final ModelPart body,head,jaw,tail,caudal,dorsal,finLeft,finRight;

    public ArcherfishModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        body=root.getChild("body");
        head=body.getChild("head");
        jaw=head.getChild("jaw");
        tail=body.getChild("tail");
        caudal=tail.getChild("caudal");
        dorsal=body.getChild("dorsal");
        finLeft=body.getChild("pectoral_left");
        finRight=body.getChild("pectoral_right");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1,-2-EY,-3-EZ,2,4,6)
                .texOffs(0,10).addBox(-1,2-EY,-2-EZ,2,1,4)
                .texOffs(6,15).addBox(0,3-EY,-2-EZ,0,2,4),PartPose.offset(0,Y+EY,EZ));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(16,0).addBox(-1,-2,-3,2,3,3)
                .texOffs(26,0).addBox(-1,-2,-4,2,1,1),PartPose.offset(0,-EY,-3-EZ));
        head.addOrReplaceChild("jaw",CubeListBuilder.create().texOffs(26,2).addBox(-.5F,0,-2,1,1,2),
                PartPose.offsetAndRotation(0,0,-2.5F,JAW_UP,0,0));
        var tail=body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(16,6).addBox(-.5F,-1,0,1,2,1),
                PartPose.offset(0,-EY,3-EZ));
        tail.addOrReplaceChild("caudal",CubeListBuilder.create().texOffs(22,6).addBox(0,-2.5F,0,0,5,3),PartPose.offset(0,0,1));
        body.addOrReplaceChild("dorsal",CubeListBuilder.create().texOffs(0,15).addBox(0,-2,0,0,2,3),PartPose.offset(0,-2-EY,-EZ));
        body.addOrReplaceChild("pectoral_left",CubeListBuilder.create().texOffs(14,15).addBox(0,-.5F,0,0,1,2),
                PartPose.offsetAndRotation(1.05F,.5F-EY,-2.5F-EZ,0,.30F,0));
        body.addOrReplaceChild("pectoral_right",CubeListBuilder.create().texOffs(18,15).addBox(0,-.5F,0,0,1,2),
                PartPose.offsetAndRotation(-1.05F,.5F-EY,-2.5F-EZ,0,-.30F,0));
        return LayerDefinition.create(mesh,32,32);
    }

    /** 0 outside (a,c), rising to 1 at b. */
    static float bump(float p,float a,float b,float c) {
        if(p<=a||p>=c) return 0;
        return p<b?MobAnimations.ease((p-a)/(b-a)):1-MobAnimations.ease((p-b)/(c-b));
    }
    private static float clamp01(float v) {return Math.clamp(v,0,1);}

    /** The pose as numbers: pure over the state, so it is tested and drawn from one place. */
    public static final class Motion {
        public float pitch,lift,bob,recoil,jaw,headYaw,bodyYaw,tailYaw,caudalYaw,dorsalFold,aim,swim,dart;
        public final float[] fin=new float[2],finRoll=new float[2];

        public static Motion of(ArcherfishRenderState st) {
            var m=new Motion();
            float t=st.ageInTicks,own=st.individual*Mth.TWO_PI,B=BASE;
            m.aim=MobAnimations.ease(st.aim);m.dart=st.flee;m.swim=Math.max(st.swim,st.flee);
            float sp=st.spit;
            float shot=sp>0?bump(sp,0,.10F,.40F):0;
            m.recoil=sp>0?RECOIL*bump(sp,0,.08F,.55F):0;
            float snap=sp>0?bump(sp,0,.12F,.34F):0;
            // The lower jaw is upturned at rest (the archerfish's up-slanted mouth), breathes a little, drops on the shot.
            m.jaw=JAW_UP+JAW_DROP*snap+.04F*(1+Mth.sin(t*B*2+own))*(1-m.aim)*(1-m.swim);
            // Rise first, then pitch.
            float rise=MobAnimations.ease(clamp01(st.aim/.6F)),pitchK=MobAnimations.ease(clamp01((st.aim-.3F)/.7F));
            m.lift=LIFT*rise;
            m.pitch=-AIM*pitchK-.025F*m.aim*Mth.sin(t*B*6+own)-.07F*m.dart+.03F*(1-m.aim)*(1-m.swim)*Mth.sin(t*B+own);
            // A fish hanging at the top bobs less, so its back never breaks the water.
            m.bob=.45F*(1-.6F*st.surface)*Mth.sin(t*B+own)*(1-m.swim)*(1-m.aim);
            // The tail: a cod's swing (about 25 degrees = .44 rad) at a cruise, small at a hover, bigger in the dart.
            float hold=1-.8F*m.aim;
            float amp=(.07F+.37F*m.swim+.12F*m.dart)*hold;
            float flick=.13F*m.aim*Mth.sin(t*B*8+own);
            m.tailYaw=amp*Mth.sin(st.beat-.6F)+flick;
            m.caudalYaw=.7F*amp*Mth.sin(st.beat-1.7F)+.6F*flick;
            m.bodyYaw=.28F*amp*Mth.sin(st.beat);
            m.headYaw=-.5F*m.bodyYaw;
            // Dorsal and anal are rigid; only the dart lays the dorsal flat.
            m.dorsalFold=-1.0F*m.dart;
            float rate=B*4+B*8*m.aim;
            for(int s=0;s<2;s++) {
                float hover=.30F+.20F*Mth.sin(t*rate+own+s*1.4F);
                float cruise=.52F+.10F*Mth.sin(t*rate+own+s*1.4F);
                float out=Mth.lerp(m.swim,hover,cruise);
                m.fin[s]=Mth.lerp(m.dart,out,.02F)+.25F*shot;
                m.finRoll[s]=.14F*Mth.sin(t*rate+own+s*2.1F)*(1-m.dart);
            }
            return m;
        }
    }

    @Override public void setupAnim(ArcherfishRenderState st) {
        super.setupAnim(st);
        var m=Motion.of(st);
        float c=Mth.cos(m.pitch),s=Mth.sin(m.pitch);
        body.y=Y+EY+m.lift+m.bob-m.recoil*s;body.z=EZ+m.recoil*c;
        body.xRot=m.pitch;body.yRot=m.bodyYaw;
        head.yRot=m.headYaw;
        jaw.xRot=m.jaw;
        tail.yRot=m.tailYaw;caudal.yRot=m.caudalYaw;
        dorsal.xRot=m.dorsalFold;
        finLeft.yRot=m.fin[0];finRight.yRot=-m.fin[1];
        finLeft.zRot=m.finRoll[0];finRight.zRot=-m.finRoll[1];
    }
}
