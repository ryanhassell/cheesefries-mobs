package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.MeshTransformer;
import net.minecraft.client.model.geom.builders.PartDefinition;

import org.joml.Matrix4f;
import org.realisticworldgen.fabric.fauna.Bison;
import org.realisticworldgen.fabric.mob.WallowGoal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class BisonModel extends EntityModel<BisonRenderState> {
    public static final int ADULT_W=128,ADULT_H=128,YOUNG_W=128,YOUNG_H=96;
    public static final float RIG_Y=12F,RIG_Y_YOUNG=7F,YOUNG_SCALE=.45F;

    /** One box: name, parent ("" is the rig), size w h d, box origin, pivot, pitch and roll in degrees (the pick's row). */
    public record P(String name,String parent,int w,int h,int d,float bx,float by,float bz,float px,float py,float pz,float rx,float rz) {}
    private static P p(String n,String par,int w,int h,int d,float bx,float by,float bz,float px,float py,float pz,float rx,float rz) {
        return new P(n,par,w,h,d,bx,by,bz,px,py,pz,rx,rz);
    }

    /** The picked look B, adult: BisonCandidates rows 58-72. */
    public static final P[] ADULT_ROWS = {
        p("fore","",18,17,16, -9F,-8.5F,-8F, 0F,5.5F,-6F, -6F,0F),
        p("loin","",14,9,11, -7F,-4.5F,-5.5F, 0F,4F,5.5F, -4F,0F),
        p("hind","",12,13,21, -6F,-6.5F,-10.5F, 0F,8F,11.5F, 2F,0F),
        p("head","",11,11,7, -5.5F,-5.5F,-7F, 0F,9F,-13F, 10F,0F),
        p("muzzle","head",7,5,3, -3.5F,.5F,-9.5F, 0F,0F,0F, 0F,0F),
        p("horn_l","head",5,3,3, 0F,-1.5F,-1.5F, 4.5F,-3.5F,-3.5F, 0F,-55F),
        p("horn_r","head",5,3,3, -5F,-1.5F,-1.5F, -4.5F,-3.5F,-3.5F, 0F,55F),
        p("beard","head",5,6,3, -2.5F,0F,0F, 0F,4.5F,-6.5F, 0F,0F),
        p("foreleg_l","",6,12,6, -3F,0F,-3F, 5.5F,12F,-8F, 0F,0F),
        p("foreleg_r","",6,12,6, -3F,0F,-3F, -5.5F,12F,-8F, 0F,0F),
        p("chap_l","foreleg_l",8,7,8, -4F,0F,-4F, 0F,0F,0F, 0F,0F),
        p("chap_r","foreleg_r",8,7,8, -4F,0F,-4F, 0F,0F,0F, 0F,0F),
        p("hindleg_l","",5,11,6, -2.5F,0F,-3F, 3F,13F,16F, 0F,0F),
        p("hindleg_r","",5,11,6, -2.5F,0F,-3F, -3F,13F,16F, 0F,0F),
        p("tail","",2,8,2, -1F,0F,-1F, 0F,4F,21.5F, 0F,0F)};

    /** The picked look B, calf: BisonCandidates rows 84-93 (drawn at {@link #YOUNG_SCALE}). */
    public static final P[] YOUNG_ROWS = {
        p("body","",16,16,30, -8F,-8F,-15F, 0F,7F,4F, 0F,0F),
        p("head","",12,12,9, -6F,-6F,-9F, 0F,5F,-11F, 4F,0F),
        p("muzzle","head",7,4,3, -3.5F,2F,-11.5F, 0F,0F,0F, 0F,0F),
        p("ear_l","head",3,2,1, 0F,0F,-.5F, 5F,-5F,-3F, 0F,15F),
        p("ear_r","head",3,2,1, -3F,0F,-.5F, -5F,-5F,-3F, 0F,-15F),
        p("leg_fl","",5,10,5, -2.5F,0F,-2.5F, 5F,14F,-5.5F, 0F,0F),
        p("leg_fr","",5,10,5, -2.5F,0F,-2.5F, -5F,14F,-5.5F, 0F,0F),
        p("leg_hl","",5,10,5, -2.5F,0F,-2.5F, 5F,14F,14.5F, 0F,0F),
        p("leg_hr","",5,10,5, -2.5F,0F,-2.5F, -5F,14F,14.5F, 0F,0F),
        p("tail","",2,9,2, -1F,0F,-1F, 0F,2F,18.5F, 0F,0F)};

    /** Shelf-packs the boxes' nets (2*(d+w) by d+h) into the texture, tallest first: the pick's own packing, which the typed skins were laid on. */
    public static Map<String,int[]> pack(P[] rows,int tw,int th) {
        List<P> order=new ArrayList<>(List.of(rows));
        order.sort(Comparator.comparingInt((P r)->-(r.d()+r.h())).thenComparing(P::name));
        Map<String,int[]> out=new HashMap<>();
        int x=0,y=0,shelf=0;
        for(P r:order) {
            int w=2*(r.d()+r.w()),h=r.d()+r.h();
            if(x+w>tw) {x=0;y+=shelf;shelf=0;}
            if(y+h>th) throw new IllegalStateException("bison UV does not fit "+tw+"x"+th+" at "+r.name());
            out.put(r.name(),new int[]{x,y});
            x+=w;shelf=Math.max(shelf,h);
        }
        return out;
    }

    /** The layer of the picked look at its authored size (the calf's .45 is applied by {@link #createCalfLayer}). */
    static LayerDefinition layer(P[] rows,int tw,int th,float rigY) {
        var uv=pack(rows,tw,th);
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        PartDefinition rig=mesh.getRoot().addOrReplaceChild("rig",CubeListBuilder.create(),PartPose.offset(0F,rigY,0F));
        defs.put("",rig);
        for(P r:rows) {
            int[] o=uv.get(r.name());
            var cubes=CubeListBuilder.create().texOffs(o[0],o[1]).addBox(r.bx(),r.by(),r.bz(),r.w(),r.h(),r.d());
            float py=r.parent().isEmpty()?r.py()-rigY:r.py();
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),py,r.pz(),(float)Math.toRadians(r.rx()),0F,(float)Math.toRadians(r.rz()))));
        }
        return LayerDefinition.create(mesh,tw,th);
    }
    public static LayerDefinition createBodyLayer() {return layer(ADULT_ROWS,ADULT_W,ADULT_H,RIG_Y);}
    public static LayerDefinition createCalfLayer() {return layer(YOUNG_ROWS,YOUNG_W,YOUNG_H,RIG_Y_YOUNG).apply(MeshTransformer.scaling(YOUNG_SCALE));}

    // ---------------------------------------------------------------- the rig

    private final boolean calf;
    private final ModelPart rig,fore,hind,head,tail,fl,fr,hl,hr;
    /** The rest values, read off the baked (and, for the calf, scaled) parts as the pick's poser reads them. */
    private final float rigY,rigZ,rigX,fore0,foreY,hind0,head0,headY,tail0,fl0,fr0,hl0,hr0,flY,frY,hlY,hrY;
    // The wallow shape, in authored units above the ground and from the rig pivot (BisonCandidates 160-170).
    private final float stand,lying,backTilt,headLift,headIn,foreDrop,hindDrop,hindLift,foreLift,foreLen,hindLen,legDepth,k;
    private final Support[] supports;
    private final Matrix4f turn=new Matrix4f(),projection=new Matrix4f();

    public BisonModel(ModelPart root,boolean calf) {
        super(root);
        this.calf=calf;
        rig=root.getChild("rig");
        fore=part(calf?"body":"fore");
        hind=calf?null:part("hind");
        head=part("head");
        tail=part("tail");
        fl=part(calf?"leg_fl":"foreleg_l");
        fr=part(calf?"leg_fr":"foreleg_r");
        hl=part(calf?"leg_hl":"hindleg_l");
        hr=part(calf?"leg_hr":"hindleg_r");
        rigY=rig.y;rigZ=rig.zRot;rigX=rig.xRot;fore0=fore.xRot;foreY=fore.y;hind0=hind==null?0F:hind.xRot;head0=head.xRot;headY=head.y;tail0=tail.xRot;
        fl0=fl.xRot;fr0=fr.xRot;hl0=hl.xRot;hr0=hr.xRot;flY=fl.y;frY=fr.y;hlY=hl.y;hrY=hr.y;
        k=calf?YOUNG_SCALE:1F;
        stand=calf?17F:12F;lying=calf?9.7F:3.2F;
        backTilt=calf?0F:.17F;headLift=calf?0F:4.5F;headIn=calf?1.6F:0F;
        foreDrop=calf?7F:0F;hindDrop=calf?7F:1F;hindLift=calf?0F:1F;foreLift=calf?0F:.8F;   // the pick: foreLift=lookB?.8F:0F, and only the adult (look B) has a loin
        foreLen=calf?10F:12F;hindLen=calf?10F:11F;legDepth=calf?5F:6F;
        P[] rows=calf?YOUNG_ROWS:ADULT_ROWS;
        supports=new Support[rows.length];
        for(int i=0;i<rows.length;i++) {
            P row=rows[i];
            supports[i]=new Support(row,row.parent().isEmpty()?null:part(row.parent()),part(row.name()));
        }
    }

    private ModelPart part(String name) {
        if(rig.hasChild(name)) return rig.getChild(name);
        for(String c:new String[]{"head","foreleg_l","foreleg_r"}) if(rig.hasChild(c)&&rig.getChild(c).hasChild(name)) return rig.getChild(c).getChild(name);
        throw new IllegalStateException("bison has no part "+name);
    }

    public ModelPart rig() {return rig;}
    public boolean isCalf() {return calf;}

    // ---------------------------------------------------------------- the animation

    /** The idle channels' periods in ticks (breath, head, tail); the individual stretches each by up to a tenth and shifts its phase, so two
     *  bison are out of step (A6). */
    public static final int[] IDLE_PERIODS={79,113,53};

    @Override public void setupAnim(BisonRenderState s) {
        super.setupAnim(s);
        float ind=s.individual,t=s.ageInTicks;
        float breath=(float)Math.sin(t*6.2832F/(IDLE_PERIODS[0]*(1F+.1F*ind))+ind*6.28F);
        float look=(float)Math.sin(t*6.2832F/(IDLE_PERIODS[1]*(1F+.1F*ind))+.8F+ind*3.1F);
        float swish=(float)Math.sin(t*6.2832F/(IDLE_PERIODS[2]*(1F+.1F*ind))-1F+ind*5F);
        float speed=Math.min(1F,s.walkAnimationSpeed*1.6F),pos=BabyWalk.pos(s.walkAnimationPos,s.isBaby);
        switch(s.work) {
            case WALK -> {
                float w=(float)Math.sin(pos*.62F)*.5F*speed;
                diagonal(w);
                head.xRot=head0+(float)Math.sin(pos*1.24F)*.05F*speed;
                tail.xRot=tail0+(float)Math.sin(pos*.62F-.75F)*.12F;   // trails the legs by about an eighth of the cycle (A1)
                rig.y=rigY-(float)Math.abs(Math.sin(pos*.62F))*.5F*k*speed;
            }
            case TROT -> {
                float w=(float)Math.sin(pos*.8F)*.75F*speed;
                diagonal(w);
                head.xRot=head0+(float)Math.sin(pos*1.6F)*.07F*speed;
                tail.xRot=tail0-.25F+(float)Math.sin(pos*1.6F+1F)*.15F;
                rig.y=rigY-(float)Math.abs(Math.sin(pos*.8F))*.9F*k*speed;
            }
            case GALLOP -> {
                // The bound: the forelegs reach together, the hind pair follows a third of a cycle behind; the hump rolls.
                float ph=pos*.7F;
                float a=(float)Math.sin(ph)*.95F*speed,b=(float)Math.sin(ph-2.1F)*.95F*speed;
                fl.xRot=fl0+a;fr.xRot=fr0+a*.9F;hl.xRot=hl0+b;hr.xRot=hr0+b*.9F;
                rig.xRot=rigX+(float)Math.sin(ph-1F)*.07F*speed;
                rig.y=rigY-(float)Math.abs(Math.sin(ph-.5F))*1.6F*k*speed;
                head.xRot=head0+.12F*speed+(float)Math.sin(ph*2F)*.06F*speed;
                tail.xRot=tail0-.6F*speed+(float)Math.sin(ph*2F+1F)*.12F;
            }
            case GRAZE -> {
                float d=smooth(s.graze)*smooth(.5F+.95F*(float)Math.sin(t*6.2832F/(90F*(1F+.1F*ind))+ind*6F));
                head.xRot=head0+d*(1.15F+(float)Math.sin(t*.4F)*.05F);
                head.y=headY+d*(calf?5.6F:4.1F);
                fore.xRot=fore0+d*.06F;
                fl.xRot=fl0+d*.08F;
                fl.y-=overlap(fl.xRot,stand-fl.y,true);
                tail.xRot=tail0+swish*.15F;
            }
            case WALLOW -> wallow(s.wallow,1);
            case RING -> {
                // Head down and braced facing out: a slow paw with one foreleg, the tail up.
                float r=smooth(s.ring);
                head.xRot=head0+r*.95F+look*.03F;
                head.y=headY+r*2.5F*k;
                fore.xRot=fore0+r*.08F;
                fl.xRot=fl0+r*.12F+r*Math.max(0F,(float)Math.sin(t*.35F+ind*6F))*.35F;
                fr.xRot=fr0+r*.12F;
                fl.y-=overlap(fl.xRot,stand-fl.y,true);
                fr.y-=overlap(fr.xRot,stand-fr.y,true);
                tail.xRot=tail0-r*.7F+swish*.08F;
            }
            case BELLOW -> {
                // The head thrown up and out, the chest heaved in a throb.
                float throb=(float)Math.sin(t*1.7F);
                head.xRot=head0-.55F+throb*.025F;
                head.y=headY-1.5F*k;
                fore.xRot=fore0-.05F+throb*.02F;
                tail.xRot=tail0-.4F+swish*.1F;
            }
            case IDLE,LICK,LICK_PILE,SLEEP -> {
                fore.xRot=fore0+breath*.012F;
                head.xRot=head0+look*.03F;
                tail.xRot=tail0+swish*.1F;
                if(!calf&&s.lick>0&&s.work!=Bison.Work.SLEEP) {
                    // A low, sustained brush across the rock with small lifts between strokes.
                    float d=smooth(s.lick);
                    float stroke=(float)Math.sin(t*.33F+ind*6F);
                    head.xRot+=d*(head0+.92F+.028F*stroke-head.xRot);
                    head.y=headY+d*(4F-.18F*stroke*stroke-16F*s.lickHeight/s.scale);
                    head.z-=2.8F*d;
                    head.yRot=.085F*d*stroke;
                    fore.xRot+=d*.055F;
                    tail.xRot+=d*swish*.08F;
                }
            }
        }
        float rest=s.recline<0?(s.work==Bison.Work.SLEEP?1F:0F):smooth(s.recline);
        if(rest>0) {
            // Fold over the current pose, so even a wake into a run has no standing frame.
            lie(1F,0F,0F,rest,true);
            fore.xRot+=breath*.012F*rest;
            tail.xRot+=swish*.04F*rest;
        }
        if(s.release>0)wallow(s.wallow,s.release);
    }

    private void wallow(float progress,float weight) {
        // 0-.17 lie down, .17-.4 roll on to the back, .4-.7 kick, .7-.85 roll back, .85-1 rise (the pick's stages).
        float phase=pickPhase(Math.max(0F,progress));
        float lie,roll,kick=0F;
        if(phase<.17F) {lie=smooth(phase/.17F);roll=0F;}
        else if(phase<.4F) {lie=1F;roll=smooth((phase-.17F)/.23F);}
        else if(phase<.7F) {lie=1F;roll=1F;kick=(float)Math.sin((phase-.4F)/.3F*Math.PI*5F);}
        else if(phase<.85F) {lie=1F;roll=1F-smooth((phase-.7F)/.15F);}
        else {lie=1F-smooth((phase-.85F)/.15F);roll=0F;}
        lie(lie,roll,kick,weight,false);
    }

    /** The game's wallow timeline ({@code WallowGoal}: lie to .19, roll to .5, kick to .75, rise to 1) laid onto the pick's (lie .17, roll .4, kick .7, roll
     *  back and rise 1), piece by piece, so the server's stages and the picked poses meet. */
    public static float pickPhase(float game) {
        float t=WallowGoal.TOTAL;
        float[] g={0F,WallowGoal.LIE_END/t,WallowGoal.ROLL_END/t,WallowGoal.KICK_END/t,1F},q={0F,.17F,.4F,.7F,1F};
        game=Math.max(0F,Math.min(1F,game));
        for(int i=1;i<g.length;i++) if(game<=g[i]) return q[i-1]+(q[i]-q[i-1])*(game-g[i-1])/(g[i]-g[i-1]);
        return 1F;
    }

    /** A walk or trot: diagonal pairs swing together. */
    private void diagonal(float w) {
        fl.xRot=fl0+w;hr.xRot=hr0+w;fr.xRot=fr0-w;hl.xRot=hl0-w;
    }

    /** The pick's lie / roll / kick body (BisonCandidates 195-215): the pivot height keeps the lowest corner of the turning body on the ground at
     *  every angle of the roll; the legs fold so the feet stay on the ground as the body sinks, open and kick on the back. */
    private void lie(float lie,float roll,float kick,float weight,boolean asleep) {
        float phi=roll*(float)Math.PI;
        float tilt=smooth((roll-.5F)*2F);
        // The calf's root already scales everything beneath it, including the rig's travel.
        // Retain only the incoming gait's own clearance as the legs take over from the flank.
        float travel=weight<1?rig.y-supportedY():0;
        fore.xRot=mix(fore.xRot,fore0,weight);
        head.yRot*=1-weight;
        head.z=mix(head.z,head.getInitialPose().z(),weight);
        rig.y=rigY+lie*(stand-lying);
        rig.zRot=rigZ+phi*weight;
        rig.xRot=mix(rig.xRot,rigX+tilt*backTilt,weight);
        float legH=stand+(lying-stand)*lie,open=1F-.55F*tilt;
        float front=legH-foreDrop+foreLift*lie,back=legH-hindDrop+hindLift*lie;
        float foldF=legFold(front,foreLen,legDepth),foldH=legFold(back,hindLen,legDepth);
        // Keep the folded legs tucked until the kick opens them on the far side of the roll.
        float liftF=foreLift*lie+overlap(foldF,front,true)*(1-tilt);
        float liftH=hindLift*lie+overlap(foldH,back,false)*(1-tilt);
        fl.y=mix(fl.y,flY-liftF,weight);fr.y=mix(fr.y,frY-liftF,weight);
        hl.y=mix(hl.y,hlY-liftH,weight);hr.y=mix(hr.y,hrY-liftH,weight);
        foldF*=open;foldH*=open;
        fl.xRot=mix(fl.xRot,fl0-foldF+kick*.35F*roll,weight);
        fr.xRot=mix(fr.xRot,fr0-foldF-kick*.35F*roll,weight);
        hl.xRot=mix(hl.xRot,hl0+foldH-kick*.4F*roll,weight);
        hr.xRot=mix(hr.xRot,hr0+foldH+kick*.4F*roll,weight);
        head.xRot=mix(head.xRot,head0-lie*.3F+roll*.25F,weight);
        head.y=mix(head.y,headY-lie*(1F-roll)*headLift+roll*headIn,weight);
        if(asleep) {
            // Level the head and lift the beard (.77 below the floor) before projecting the feet.
            head.y-=.8F*weight;
            head.xRot+=.3F*weight;
        }
        tail.xRot=mix(tail.xRot,tail0+roll*.5F,weight);
        if(roll>0||weight<1)rig.y=supportedY()+travel*(1-weight);
    }

    private float supportedY() {
        float lowest=0;
        turn.rotationZYX(rig.zRot,rig.yRot,rig.xRot);
        for(var support:supports) lowest=Math.max(lowest,support.bottom(projection.set(turn)));
        return rigY+stand-lowest;
    }

    private static float mix(float from,float to,float weight) {
        return weight==1?to:from+(to-from)*weight;
    }

    /** Rotating a square hoof initially lowers a corner. As the adult folds its forelegs,
     * the 8-wide fur cuff can reach the floor even before the hoof. */
    private float overlap(float pitch,float height,boolean front) {
        float c=(float)Math.cos(pitch),s=Math.abs((float)Math.sin(pitch));
        float bottom=(front?foreLen:hindLen)*c+legDepth*.5F*s;
        if(!calf&&front) bottom=Math.max(bottom,7F*c+4F*s);
        return Math.max(0,bottom-height);
    }

    /** During a roll the support moves from folded legs to a flank to the hump. Project
     * the lowest corner of each authored box along world Y, reusing one matrix. */
    private record Support(P box,ModelPart parent,ModelPart part) {
        float bottom(Matrix4f m) {
            if(parent!=null) apply(m,parent);
            apply(m,part);
            return m.m31()+m.m01()*box.bx()+m.m11()*box.by()+m.m21()*box.bz()
                    +Math.max(0,m.m01()*box.w())+Math.max(0,m.m11()*box.h())+Math.max(0,m.m21()*box.d());
        }

        private static void apply(Matrix4f m,ModelPart part) {
            m.translate(part.x,part.y,part.z).rotateZYX(part.zRot,part.yRot,part.xRot);
        }
    }

    /** The angle at which a leg box (length, depth) swung from a pivot at this height just touches the ground; 0 at full standing height. */
    private static float legFold(float pivotHeight,float length,float depth) {
        float reach=(float)Math.hypot(length,depth/2F),corner=(float)Math.atan2(depth/2F,length);
        float swing=(float)Math.acos(Math.max(0F,Math.min(1F,pivotHeight/reach)));
        float open=Math.max(0F,Math.min(1F,(length-pivotHeight)/1.5F));
        return Math.max(0F,swing+corner*(2F*open-1F));
    }

    private static float smooth(float x) {x=Math.max(0F,Math.min(1F,x));return x*x*(3F-2F*x);}
}
