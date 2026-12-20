package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** SMALL FAUNA 2.29 (SF2-35 look B r2, installed by SF3 install card SF2-59). The SIDEWINDER: a CHAIN of ten parts, the middle one (the
 *  anchor) fixed to the root and the rest hung off it in both directions, so the animal never walks out of its own box however far the
 *  wave throws the ends.
 *  <pre>
 *   mid 4x3x3 > neck2 4x3x2 > neck1 4x3x3 > neck0 3x3x3 > head 5x2x3 + snout 3x2x2 (jaw 4x1x4 under it, horns 2 x 1x1x1 over the eyes)
 *   mid > tail0 3x3x2 > tail1 2x2x2 > rattle 3x3x5
 *  </pre>
 *  Every part's +z points tailward (the head is toward -z, as every vanilla model), so one angle per part, its absolute tangent yaw,
 *  describes the whole body, and a part's own rotation is that angle minus its parent's. LIFT is the same idea in the vertical: a height
 *  at each joint, every part pitched to span its two joints, which is what makes the loops of a sidewinding body (two contact points on
 *  the sand, the body between them held clear) and the raised neck of a rattle come out of ONE height curve.
 *
 *  <p>The pose is a BLEND of five body curves (an angle and a height along the body): the idle S, the sidewind, the buried coil, the
 *  rattle's horseshoe and the strike (cock then lunge). The entity's render contract gives each its weight. The eyes are PAINTED on the
 *  head (an amber patch with one dark texel, offset per side); nothing bulges. One 32 x 32 sheet. */
public final class SidewinderModel extends EntityModel<SidewinderRenderState> {
    public static final int TEX_W=32,TEX_H=32;
    static final float Y=22.5F;
    /** Tailward arc length of each joint from the anchor's centre, head tip first, and each part's length. */
    static final float[] JOINT={-14.5F,-9.5F,-6.5F,-3.5F,-1.5F,1.5F,3.5F,5.5F,10.5F};
    static final float[] LEN={5,3,3,2,3,2,2,5};
    static final int ANCHOR=4;
    static final float TAU=(float)(Math.PI*2);
    /** The sidewind's wave and loop lengths, its sideways swing (radians) and how high a lifted loop is held (units). */
    static final float WAVE=20,LOOP=11,SWING=.6F,LIFT=3.8F;

    private final ModelPart[] p=new ModelPart[8];
    private final ModelPart jaw;
    private final float restY;
    private final float[] a=new float[8],h=new float[9];
    private final Quaternionf[] q=new Quaternionf[8];
    private final Quaternionf local=new Quaternionf();
    private final Vector3f euler=new Vector3f();

    public SidewinderModel(ModelPart root) {
        super(root);
        p[4]=root.getChild("mid");
        p[3]=p[4].getChild("neck2");p[2]=p[3].getChild("neck1");p[1]=p[2].getChild("neck0");p[0]=p[1].getChild("head");
        p[5]=p[4].getChild("tail0");p[6]=p[5].getChild("tail1");p[7]=p[6].getChild("rattle");
        jaw=p[0].getChild("jaw");
        restY=p[4].getInitialPose().y();
        for(int i=0;i<8;i++) q[i]=new Quaternionf();
    }

    /** UV blocks: head (0,0) with its snout (0,17), neck1 (0,6), neck0 (14,6), neck2 (0,12), mid (16,0), tail0 (12,12), tail1 (10,17),
     *  jaw (0,21), rattle (16,21), horns (0,26) and (4,26). */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var mid=root.addOrReplaceChild("mid",CubeListBuilder.create().texOffs(16,0).addBox(-2,-1.5F,-1.5F,4,3,3),PartPose.offset(0,Y,0));
        var n2=mid.addOrReplaceChild("neck2",CubeListBuilder.create().texOffs(0,12).addBox(-2,-1.5F,-2,4,3,2),PartPose.offset(0,0,-1.5F));
        var n1=n2.addOrReplaceChild("neck1",CubeListBuilder.create().texOffs(0,6).addBox(-2,-1.5F,-3,4,3,3),PartPose.offset(0,0,-2));
        var n0=n1.addOrReplaceChild("neck0",CubeListBuilder.create().texOffs(14,6).addBox(-1.5F,-1.5F,-3,3,3,3),PartPose.offset(0,0,-3));
        var head=n0.addOrReplaceChild("head",CubeListBuilder.create().texOffs(0,0).addBox(-2.5F,-1.5F,-3,5,2,3)
                .texOffs(0,17).addBox(-1.5F,-1.5F,-5,3,2,2),PartPose.offset(0,0,-3));
        head.addOrReplaceChild("jaw",CubeListBuilder.create().texOffs(0,21).addBox(-2,0,-4,4,1,4),PartPose.offset(0,.5F,-.5F));
        head.addOrReplaceChild("horns",CubeListBuilder.create().texOffs(0,26).addBox(1.5F,-2.5F,-3,1,1,1)
                .texOffs(4,26).addBox(-2.5F,-2.5F,-3,1,1,1),PartPose.ZERO);
        var t0=mid.addOrReplaceChild("tail0",CubeListBuilder.create().texOffs(12,12).addBox(-1.5F,-1.5F,0,3,3,2),PartPose.offset(0,0,1.5F));
        var t1=t0.addOrReplaceChild("tail1",CubeListBuilder.create().texOffs(10,17).addBox(-1,-1,0,2,2,2),PartPose.offset(0,.5F,2));
        t1.addOrReplaceChild("rattle",CubeListBuilder.create().texOffs(16,21).addBox(-1.5F,-1.5F,0,3,3,5),PartPose.offset(0,-.5F,2));
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    static float sin(double x) {return (float)Math.sin(x);}
    static float ss(float x) {x=Math.clamp(x,0,1);return x*x*(3-2*x);}
    /** 0 outside [lo,hi], a smooth hump inside. */
    static float bump(float x,float lo,float hi) {return x<=lo||x>=hi?0:sin(Math.PI*(x-lo)/(hi-lo));}
    static float frac(float x) {return x-Mth.floor(x);}

    /** The strike's lunge, 0..1, from the render value (.5 is the cock, 1 the lunge). Pure. */
    public static float lunge(float strike) {return Math.clamp((strike-.5F)*2F,0F,1F);}
    /** The strike's weight in the blend, 0..1: full from the aimed cock on. Pure. */
    public static float strikeWeight(float strike) {return Math.clamp(strike*2F,0F,1F);}

    @Override public void setupAnim(SidewinderRenderState s) {
        super.setupAnim(s);
        float age=s.ageInTicks,ind=s.individual;
        float mv=Math.clamp(s.moving,0,1),coil=Math.max(Math.clamp(s.coil,0,1),Math.clamp(s.bury,0,1));
        float rat=Math.clamp(s.rattle,0,1),sw=strikeWeight(s.strike),e=lunge(s.strike);
        float wind=s.wind;
        float ip=frac(age/80F+ind),bp=frac(age/120F+ind),rp=frac(age/8F+ind);
        float cock=1-e,wobble=sin(TAU*age/8F+ind*4);
        float sway=.1F*sin(TAU*rp*2+ind*4);
        for(int i=0;i<8;i++) a[i]=alpha((JOINT[i]+JOINT[i+1])/2,ind,mv,coil,rat,sw,e,cock,wind,ip,bp,rp,sway,wobble);
        for(int i=0;i<9;i++) h[i]=Math.max(0,height(JOINT[i],mv,coil,rat,sw,e,cock,wind,ip,bp,rp));
        pose();
        jaw.xRot=Math.max(Math.max(.12F*bump(ip,.3F,.5F)*(1-mv)*(1-sw),.1F*rat),.95F*e);
    }

    private static float alpha(float x,float ind,float mv,float coil,float rat,float sw,float e,float cock,float wind,
                               float ip,float bp,float rp,float sway,float wobble) {
        float idle=.5F*sin(TAU*(x+3)/15+ind*5+.4F*sin(TAU*ip))
                +(x<-9.5F?.2F*sin(TAU*ip+ind*4)*ss((-x-9.5F)/3):0)
                +(x>5.5F?.28F*bump(ip,.5F,.72F)*sin(TAU*ip*12):0);
        float side=SWING*(sin(TAU*(x/WAVE-wind))-sin(-TAU*wind))+.55F*ss((-x-6)/6);
        float v=Mth.lerp(mv,idle,side);
        float buried=.28F*x+(x<-9.5F?.16F*sin(TAU*bp+ind*3)*ss((-x-9.5F)/3):0);
        v=Mth.lerp(coil,v,buried);
        float rattle=.17F*x+(x<-1.5F?.75F*sin(TAU*(x+1.5F)/15)*ss((-x-1.5F)/4):0)+sway*ss((-x-4)/8)
                +(x>5.5F?.42F*sin(TAU*rp*5)+.2F*sin(TAU*rp*7+1):0);
        v=Mth.lerp(rat,v,rattle);
        float coiled=.17F*x+(x<-1.5F?.8F*sin(TAU*(x+1.5F)/15)*ss((-x-1.5F)/4):0);
        float lunged=.06F*sin(TAU*x/20)+.04F*wobble;
        return Mth.lerp(sw,v,Mth.lerp(e,coiled,lunged));
    }

    private static float height(float x,float mv,float coil,float rat,float sw,float e,float cock,float wind,float ip,float bp,float rp) {
        float idle=.3F*(1+sin(TAU*(ip-(x+14.5F)/22)))/2+2.2F*ss((-x-4)/10)+(x<-9.5F?.4F*(.5F+.5F*sin(TAU*ip+1)):0);
        float side=LIFT*(float)Math.pow((1-Math.cos(TAU*(x/LOOP-wind+.25F)))/2,.7);
        float v=Mth.lerp(mv,idle,side);
        float buried=.18F*(1+sin(TAU*(bp-(x+14.5F)/22)))/2+4.4F*ss((-x-5)/8);
        v=Mth.lerp(coil,v,buried);
        float rattle=4.6F*ss((-x-3)/9)+5.4F*ss((x-1)/9.5F);
        v=Mth.lerp(rat,v,rattle);
        float coiled=(4.2F+1.2F*cock)*ss((-x-3)/9);
        float lunged=2.8F*ss((-x-4)/9)+(x<-9.5F?.8F:0);
        return Mth.lerp(sw,v,Mth.lerp(e,coiled,lunged));
    }

    /** Lays the ten parts along the angles {@code a} (per part, the absolute tangent yaw) and the joint heights {@code h}. */
    private void pose() {
        float[] beta=new float[8];
        for(int i=0;i<8;i++) beta[i]=(float)Math.asin(Math.clamp((h[i+1]-h[i])/LEN[i],-.75F,.75F));
        // Each part's ABSOLUTE attitude is "pitch inside, heading outside" (Ry * Rx), so a joint's height really is the sum of length x
        // sin(pitch) however far the body has turned; a part's own rotation is its parent's inverse times that, handed back in the ZYX
        // order a ModelPart composes. Subtracting angles instead is only right while nothing is both turned and tilted, and a
        // sidewinding body always is: it put the head 2.9 units under the sand.
        for(int i=0;i<8;i++) q[i].rotationZYX(0,a[i],beta[i]);
        for(int i=0;i<8;i++) {
            int parent=i<ANCHOR?i+1:i>ANCHOR?i-1:-1;
            if(parent<0) local.set(q[i]);else local.set(q[parent]).invert().mul(q[i]);
            local.getEulerAnglesZYX(euler);
            p[i].xRot=euler.x;p[i].yRot=euler.y;p[i].zRot=euler.z;
        }
        p[ANCHOR].y=restY-(h[ANCHOR]+h[ANCHOR+1])/2;
    }
}
