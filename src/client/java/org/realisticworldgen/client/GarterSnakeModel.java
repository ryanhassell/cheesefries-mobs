package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.UvPack;

/** SMALL FAUNA 2.8 (SF2-51, the install of SF2-14): the garter snake, the picked LOOK B (sf2/look-garter_snake, r2): a CHAIN of
 *  eight boxes, head to tail, 24 units long (a block and a half), each hinged on the belly line at its inner end, with the head cut in
 *  two along the mouth (a capped skull and a lower jaw that stays on the ground when the mouth opens) and a forked tongue, a flat plane
 *  that lives inside the head until a flick pushes it out: twelve parts. The tail tapers 2 x 1 x 3, 1 x 1 x 2, 1 x 1 x 1. The eye is one
 *  painted texel on the head; the skin is {@code textures/entity/garter_snake/garter_snake.png} (64 x 32).
 *
 *  Each box is told its heading (yaw) and its elevation and turns by the DIFFERENCE to the box it hangs from, so a wave is one curve
 *  over the length and not eight angles typed by hand. Heading phi(s) is the direction the body points at arclength s from the middle
 *  (negative toward the head): a sine in phi is a sine-ish body, a constant slope is a circle (the coil). The live pose is the idle S
 *  blended toward the slither or the swim by the speed, the coil, the strike (the S drawn back, aimed, then thrown), the tongue's flick and
 *  the thrash, each by its own weight. */
public final class GarterSnakeModel extends EntityModel<GarterSnakeRenderState> {
    public static final int N=9,ANCHOR=3;
    /** Where each box's middle is along the body, from the middle of the root. */
    static final float[] MID={-8.5F,-6F,-3F,0F,3F,6F,9F,11.5F,13F};

    /** One frame: heading and elevation of every box (absolute, along the body), a roll for the thrash, how far the jaw gapes and the
     *  tongue is out (0..1), and how far the whole body has slid forward (model units). */
    public static final class Frame {
        final float[] phi=new float[N],el=new float[N],roll=new float[N];
        float gape,tongue,slide;
        /** The heading of box {@code i}, radians (the test reads the blend through it). */
        public float phiOf(int i) {return phi[i];}
    }

    private final ModelPart[] parts;
    private final ModelPart jaw,tongue;
    private final float tongueZ;

    public GarterSnakeModel(ModelPart root) {
        super(root);
        parts=parts(root);
        jaw=parts[0].getChild("jaw");
        tongue=jaw.getChild("tongue");
        tongueZ=tongue.z;
    }

    public static LayerDefinition createBodyLayer() {
        var uv=new UvPack(64,32);
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",uv.box(-1.5F,-2,-1.5F,3,2,3),PartPose.offset(0,24,0));
        var b1=body.addOrReplaceChild("b1",uv.box(-1.5F,-2,-3,3,2,3),PartPose.offset(0,0,-1.5F));
        var neck=b1.addOrReplaceChild("neck",uv.box(-1,-2,-3,2,2,3),PartPose.offset(0,0,-3));
        var head=neck.addOrReplaceChild("head",uv.box(-1.5F,-2,-2,3,1,2),PartPose.offset(0,0,-3));
        // The muzzle is a texel narrower each side than the back of the head; the lower jaw is as narrow as the muzzle.
        head.addOrReplaceChild("snout",uv.box(-1,-2,-2,2,1,2),PartPose.offset(0,0,-2));
        var jaw=head.addOrReplaceChild("jaw",uv.box(-1,-1,-4,2,1,4),PartPose.ZERO);
        // The tongue lies in the mouth line, three long and three wide, forked at the tip by alpha; z +1.1 keeps the whole tongue behind the
        // snout (inside the 3 wide skull and neck), and a flick slides it out through the front.
        jaw.addOrReplaceChild("tongue",uv.box(-1.5F,-1,-3,3,0,3),PartPose.offset(0,0,1.1F));
        var b3=body.addOrReplaceChild("b3",uv.box(-1.5F,-2,0,3,2,3),PartPose.offset(0,0,1.5F));
        var b4=b3.addOrReplaceChild("b4",uv.box(-1.5F,-2,0,3,2,3),PartPose.offset(0,0,3));
        // THE TAIL TAPERS: 2 wide and 1 high, then 1x1, then a one-texel point (the body is 3x2 up to here).
        var t1=b4.addOrReplaceChild("t1",uv.box(-1,-1,0,2,1,3),PartPose.offset(0,0,3));
        var t2=t1.addOrReplaceChild("t2",uv.box(-.5F,-1,0,1,1,2),PartPose.offset(0,0,3));
        t2.addOrReplaceChild("t3",uv.box(-.5F,-1,0,1,1,1),PartPose.offset(0,0,2));
        return LayerDefinition.create(mesh,64,32);
    }

    static ModelPart[] parts(ModelPart root) {
        var parts=new ModelPart[N];
        var body=root.getChild("body");
        parts[3]=body;
        parts[2]=body.getChild("b1");parts[1]=parts[2].getChild("neck");parts[0]=parts[1].getChild("head");
        parts[4]=body.getChild("b3");parts[5]=parts[4].getChild("b4");parts[6]=parts[5].getChild("t1");parts[7]=parts[6].getChild("t2");parts[8]=parts[7].getChild("t3");
        return parts;
    }

    public static float bump(float p,float a,float b) {return p<=a||p>=b?0F:Mth.sin((p-a)/(b-a)*Mth.PI);}
    static float sm(float a,float b,float x) {float t=Math.clamp((x-a)/(b-a),0F,1F);return t*t*(3-2*t);}
    static float lerp(float a,float b,float t) {return a+(b-a)*t;}

    /** The strike pose parameter (the loop of the studio's strike) for the entity's strike value: .5 is the aimed S, 1 the lunge. */
    static float strikeP(float s) {return s<=.5F?s/.5F*.30F:.30F+(s-.5F)/.5F*.22F;}

    /** The frame of a named state at phase {@code p} (0..1 round the loop), for the snake's own number {@code ind}. */
    public static Frame frame(String state,float p,float ind) {
        var f=new Frame();
        float t=p*Mth.TWO_PI;
        switch(state) {
            case "idle" -> {
                // AT REST AND EXTENDED: a loose S laid on the ground, the breath in the ribs, and the head turning to look
                // once a loop and holding, with a flick of the tongue after it.
                float look=Mth.sin(t-.6F);
                for(int i=0;i<N;i++) f.phi[i]=.30F*Mth.sin(.31F*MID[i]+.9F+ind);
                f.phi[0]+=.40F*look;f.phi[1]+=.16F*look;
                f.el[0]=.10F+.05F*Mth.sin(t*2+ind);f.el[1]=.05F;
                for(int i=3;i<6;i++) f.el[i]+=.012F*Mth.sin(t+i);
                f.tongue=bump(p,.62F,.74F)+.7F*bump(p,.80F,.88F);
            }
            case "slither" -> {
                // LATERAL UNDULATION: one wave a loop, running from the head back down the body, a little larger toward the
                // tail, the head carried a little up and steadier than the rest. The body follows the head's own path.
                float k=Mth.TWO_PI/20F;
                for(int i=0;i<N;i++) {
                    float s=MID[i],env=.85F+.35F*(s+12F)/24F;
                    f.phi[i]=.50F*env*Mth.sin(k*s-t+ind*6F);
                }
                f.phi[0]*=.55F;
                f.el[0]=.15F;f.el[1]=.10F;f.el[2]=.04F;
                f.tongue=bump(p,.20F,.32F);
            }
            case "swim" -> {
                // SWIMMING AT THE SURFACE: shorter, quicker waves growing toward the tail, and the front third raised so the
                // head rides well clear of the water.
                float k=Mth.TWO_PI/17F;
                for(int i=0;i<N;i++) {
                    float s=MID[i],env=.45F+.90F*(s+12F)/24F;
                    f.phi[i]=.24F*env*Mth.sin(k*s-t+ind*5F);
                }
                f.phi[0]*=.5F;
                f.el[0]=.22F+.04F*Mth.sin(t*2);f.el[1]=.42F;f.el[2]=.25F;
                f.tongue=bump(p,.55F,.67F);
            }
            case "coil" -> {
                // BASKING: loosely coiled, a constant turn along the whole length, the front of it climbing a ramp of its own
                // neck to lay the head across the coil, and the breath, the slow look and a flick on top of that.
                float kap=.26F,look=Mth.sin(t);
                for(int i=0;i<N;i++) f.phi[i]=kap*MID[i]+.03F*Mth.sin(t+i);
                f.phi[0]+=.20F*look;f.phi[1]+=.08F*look;
                f.el[2]=.10F;f.el[1]=.30F;f.el[0]=.15F+.03F*Mth.sin(t*2);
                for(int i=3;i<7;i++) f.el[i]+=.02F*(1+Mth.sin(t+i));
                f.tongue=bump(p,.55F,.67F)+.7F*bump(p,.76F,.84F);
            }
            case "flick" -> {
                // THE TONGUE FLICK: the front third lifted and still, the head sweeping to take a sample from each side, and
                // three quick flicks, each with the head dipping into it.
                for(int i=0;i<N;i++) f.phi[i]=.20F*Mth.sin(.31F*MID[i]+.9F+ind);
                float look=Mth.sin(t);
                f.phi[0]+=.50F*look;f.phi[1]+=.22F*look;
                f.el[2]=.15F;f.el[1]=.45F;f.el[0]=.28F;
                float flick=bump(p,.10F,.24F)+bump(p,.36F,.50F)+bump(p,.62F,.76F);
                f.tongue=flick;f.gape=.10F*flick;
                f.el[0]-=.16F*flick;
            }
            case "strike" -> {
                // THE STRIKE: the front third drawn back into an S (up, over and aimed), held and trembling for the aim, then
                // the whole S let go in four ticks, the jaw wide as it lands, and drawn back to rest.
                float k=.31F;
                float[] rPhi=new float[N],rEl=new float[N];
                for(int i=0;i<N;i++) rPhi[i]=.26F*Mth.sin(k*MID[i]+.9F+ind);
                rEl[0]=.10F;rEl[1]=.05F;
                float[] cPhi={-.35F,-.20F,.35F,0F,.10F,-.05F,.08F,0F,0F};
                float[] cEl={.50F,.95F,.50F,0F,0F,0F,0F,0F,0F};
                float[] xPhi={0F,.02F,-.04F,0F,.06F,-.04F,.05F,0F,0F};
                float[] xEl={-.03F,.10F,.10F,0F,0F,0F,0F,0F,0F};
                float c=sm(0F,.30F,p)*(1F-sm(.62F,1F,p));
                float x=sm(.45F,.52F,p)*(1F-sm(.58F,.80F,p));
                for(int i=0;i<N;i++) {
                    f.phi[i]=lerp(lerp(rPhi[i],cPhi[i],c),xPhi[i],x);
                    f.el[i]=lerp(lerp(rEl[i],cEl[i],c),xEl[i],x);
                }
                float tremble=p>.30F&&p<.45F?.05F*Mth.sin(p*70F):0F;
                f.phi[0]+=tremble;f.el[0]+=tremble*.6F;
                f.gape=.85F*sm(.46F,.50F,p)*(1F-sm(.56F,.66F,p));
                f.slide=-2.5F*x;
                f.tongue=bump(p,.10F,.20F)+bump(p,.30F,.38F);
            }
            case "thrash" -> {
                // PICKED UP: the whole body writhing in two rhythms at once, arching off the ground in places and rolling on
                // its own axis, the jaw working. Everything is a whole number of cycles a loop.
                float k=Mth.TWO_PI/18F;
                for(int i=0;i<N;i++) {
                    float s=MID[i];
                    f.phi[i]=(.42F+.12F*Mth.sin(2*t+i))*Mth.sin(k*s-3*t+ind*6F)+.10F*Mth.sin(5*t+s*.5F);
                    f.el[i]=i==ANCHOR?0F:Math.max(0F,.26F*Mth.sin(3*t+s*.3F+1F));
                    f.roll[i]=.12F*Mth.sin(4*t+i);
                }
                f.gape=.5F*(.5F+.5F*Mth.sin(6*t));
            }
            default -> throw new IllegalArgumentException("no state "+state);
        }
        return f;
    }

    /** The blend of two frames by {@code w} (0 is a, 1 is b). */
    static Frame mix(Frame a,Frame b,float w) {
        var f=new Frame();
        for(int i=0;i<N;i++) {
            f.phi[i]=lerp(a.phi[i],b.phi[i],w);f.el[i]=lerp(a.el[i],b.el[i],w);f.roll[i]=lerp(a.roll[i],b.roll[i],w);
        }
        f.gape=lerp(a.gape,b.gape,w);f.tongue=lerp(a.tongue,b.tongue,w);f.slide=lerp(a.slide,b.slide,w);
        return f;
    }

    /** Puts the frame on the parts: each box turns by its heading and elevation RELATIVE to the box it hangs from. The front boxes
     *  extend toward -z, so raising their far end is a negative x turn; the rear boxes the other way. */
    static void apply(ModelPart[] parts,Frame f) {
        for(int i=0;i<N;i++) {
            var part=parts[i];
            if(i==ANCHOR) {part.yRot=f.phi[i];part.zRot=f.roll[i];part.z=f.slide;continue;}
            int parent=i<ANCHOR?i+1:i-1;
            part.yRot=f.phi[i]-f.phi[parent];
            float d=f.el[i]-(parent==ANCHOR?0F:f.el[parent]);
            part.xRot=i<ANCHOR?-d:d;
            part.zRot=f.roll[i]-f.roll[parent];
        }
    }

    /** The live frame for a render state: the idle S, blended toward each active pose by its weight. Pure. */
    public static Frame pose(GarterSnakeRenderState st) {
        float t=st.ageInTicks,ind=st.individual;
        var f=frame("idle",(t/80F)%1F,ind);
        float gape=0;
        float move=Math.clamp(st.speed,0F,1F);
        if(move>.001F) f=mix(f,frame(st.inWater?"swim":"slither",st.wave,ind),move);
        if(st.coil>.001F) f=mix(f,frame("coil",(t/90F)%1F,ind),Math.clamp(st.coil,0F,1F));
        if(st.lift>.001F) {
            var fl=frame("flick",(t/50F)%1F,ind);
            f=mix(f,fl,Math.clamp(st.lift,0F,1F)*(1F-Math.clamp(st.coil,0F,1F)));
        }
        if(st.strike>.001F) {
            float s=Math.clamp(st.strike,0F,1F);
            var fs=frame("strike",strikeP(s),ind);
            f=mix(f,fs,Math.min(1F,s*3F));
            gape=fs.gape;
            f.slide=fs.slide;
        }
        if(st.thrash>.001F) {
            var ft=frame("thrash",(t/20F)%1F,ind);
            f=mix(f,ft,Math.clamp(st.thrash,0F,1F));
            gape=Math.max(gape,ft.gape*Math.clamp(st.thrash,0F,1F));
        }
        f.gape=Math.max(gape,.10F*Math.clamp(st.tongue,0F,1F));
        f.tongue=Math.clamp(st.tongue,0F,1F);
        return f;
    }

    @Override public void setupAnim(GarterSnakeRenderState st) {
        super.setupAnim(st);
        var f=pose(st);
        apply(parts,f);
        // THE GAPE LIFTS THE SKULL and leaves the jaw on the ground: a jaw dropped on a hinge at the belly line would go through the
        // floor, and a snake lying down opens its mouth by lifting its upper jaw.
        parts[0].xRot-=f.gape;
        jaw.xRot=f.gape;
        tongue.z=tongueZ-5F*f.tongue;
    }
}
