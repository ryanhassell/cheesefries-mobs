package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

/** BIG FAUNA BF-I4. THE GREY SEAL, the PICKED look A (BF-L4, frozen at {@code bf/look-grey-seal} 95ad65257), its pup included. Every box,
 *  pivot, rest pose and packed UV below is {@code GreySealCandidates}' (the rows {@code A} and {@code A_YOUNG}, the {@code pack} and
 *  {@code layer} code), copied unchanged; the studio's poser for haul, galumph and swim is ported to {@link #pose} term for term. The
 *  other seven states (idle, dive, bottle, catch, flee, sleep, nurse) are poses of the same eight joints, authored here.
 *
 *  <pre>
 *  ADULT, 8 boxes, L 35, skin 64 x 56: torso 11x8x13, hind 8x5x10, head 7x6x6, muzzle 5x3x4 (nose down .20), ff_l/ff_r 2x4x3 (rolled
 *  out .30, back .35), hf_l/hf_r 4x1x6 (up .20, yaw out .20, outer edge rolled up .70: a V from behind).
 *  PUP,   8 boxes, L 18, skin 64 x 24: torso 7x4x7, hind 5x3x4, head 6x4x5, muzzle 4x2x2, ff 1x2x2 x2, hf 2x1x3 x2.
 *  </pre>
 *  The parts are a chain (torso > hind > hf, torso > head > muzzle, torso > ff), so the spine's wave carries the hind flippers. The eyes are
 *  PAINTED on the head; there is no ear box (a grey seal has no ear flap). The bull scale 1.1 and the cow's .9 are the entity's SCALE
 *  attribute; the pup is its own build at true size. */
public final class GreySealModel extends EntityModel<GreySealRenderState> {
    public static final int TEX_W=64,ADULT_TEX_H=56,PUP_TEX_H=24;
    /** The picked look's constants. */
    public static final float MUZ_A=.20F,FF_ROLL=.30F,FF_BACK=.35F,HF_UP=.20F,HF_YAW=.20F,HF_ROLL=.70F;
    /** Ticks of the looping states (the picked sheet's 80 and 40); the galumph runs on the walk position instead. */
    public static final float HAUL_TICKS=80F,SWIM_TICKS=40F,FLEE_TICKS=22F,DIVE_TICKS=32F,GALUMPH_PER_POS=.35F;
    /** Idle channel periods in ticks: their least common multiple is the idle's length, and the UUID moves each. */
    public static final int[] IDLE_PERIODS={80,57,133,91};

    /** name, parent, pivot (x = box centre x, height, z), box width, bottom height, height, front z, depth, WORLD pitch, yaw, roll. */
    private record P(String name,String parent,float px,float ph,float pz,int w,float h0,int h,float z0,int d,float wp,float ry,float rz) {}
    private static P p(String n,String par,float px,float ph,float pz,int w,float h0,int h,float z0,int d,float wp,float ry,float rz) {
        return new P(n,par,px,ph,pz,w,h0,h,z0,d,wp,ry,rz);
    }

    private static final P[] ADULT={
        p("torso","",0,4,13.5F, 11,0,8,7,13, 0,0,0),
        p("hind","torso",0,3.5F,20, 8,1,5,19,10, 0,0,0),
        p("head","torso",0,6,8, 7,3,6,3,6, 0,0,0),
        p("muzzle","head",0,8.8F,4, 5,5.8F,3,0,4, MUZ_A,0,0),
        p("ff_l","torso",5.5F,3.8F,11.5F, 2,-.2F,4,10,3, FF_BACK,0,-FF_ROLL),
        p("ff_r","torso",-5.5F,3.8F,11.5F, 2,-.2F,4,10,3, FF_BACK,0,FF_ROLL),
        p("hf_l","hind",2.06F,3.5F,28.5F, 4,3,1,28.5F,6, HF_UP,HF_YAW,-HF_ROLL),
        p("hf_r","hind",-2.06F,3.5F,28.5F, 4,3,1,28.5F,6, HF_UP,-HF_YAW,HF_ROLL)};

    private static final P[] PUP={
        p("torso","",0,2,8.5F, 7,0,4,5,7, 0,0,0),
        p("hind","torso",0,2,12, 5,.5F,3,11,4, 0,0,0),
        p("head","torso",0,3,5.5F, 6,1,4,1,5, 0,0,0),
        p("muzzle","head",0,3.5F,2, 4,1.5F,2,0,2, 0,0,0),
        p("ff_l","torso",3.5F,2,7, 1,0,2,6,2, .2F,0,-.45F),
        p("ff_r","torso",-3.5F,2,7, 1,0,2,6,2, .2F,0,.45F),
        p("hf_l","hind",1.06F,2,14.5F, 2,1.5F,1,14.5F,3, .25F,.12F,0),
        p("hf_r","hind",-1.06F,2,14.5F, 2,1.5F,1,14.5F,3, .25F,-.12F,0)};

    /** Shelf packing of the standard box nets, tallest net first; fills uv and returns the texture height. */
    private static int pack(P[] rows,int[][] uv) {
        Integer[] order=new Integer[rows.length];
        for(int i=0;i<order.length;i++) order[i]=i;
        Arrays.sort(order,(a,b)->Integer.compare(rows[b].d()+rows[b].h(),rows[a].d()+rows[a].h()));
        int x=0,y=0,shelf=0;
        for(int i:order) {
            int w=2*(rows[i].w()+rows[i].d()),h=rows[i].d()+rows[i].h();
            if(x+w>TEX_W) {y+=shelf;x=0;shelf=0;}
            uv[i][0]=x;uv[i][1]=y;x+=w;shelf=Math.max(shelf,h);
        }
        return (y+shelf+7)/8*8;
    }

    private static LayerDefinition layer(P[] rows,float zShift) {
        int[][] uv=new int[rows.length][2];
        int th=pack(rows,uv);
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var at=new HashMap<String,P>();
        defs.put("",mesh.getRoot());
        for(int i=0;i<rows.length;i++) {
            P r=rows[i];
            P par=r.parent().isEmpty()?null:at.get(r.parent());
            float ox,oy,oz,rx;
            if(par==null) {ox=r.px();oy=24F-r.ph();oz=r.pz()-zShift;rx=r.wp();}
            else {
                float dy=par.ph()-r.ph(),dz=r.pz()-par.pz(),a=-par.wp();
                ox=r.px()-par.px();
                oy=dy*(float)Math.cos(a)-dz*(float)Math.sin(a);
                oz=dy*(float)Math.sin(a)+dz*(float)Math.cos(a);
                rx=r.wp()-par.wp();
            }
            var cubes=CubeListBuilder.create().texOffs(uv[i][0],uv[i][1])
                    .addBox(-r.w()/2F,r.ph()-(r.h0()+r.h()),r.z0()-r.pz(),r.w(),r.h(),r.d());
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,PartPose.offsetAndRotation(ox,oy,oz,rx,r.ry(),r.rz())));
            at.put(r.name(),r);
        }
        return LayerDefinition.create(mesh,TEX_W,th);
    }

    public static LayerDefinition createBodyLayer() {return layer(ADULT,17.5F);}
    public static LayerDefinition createPupLayer() {return layer(PUP,9F);}

    /** One box's net on the skin (the standard box net: the top at (u+d, v), the four faces below it). */
    public record Net(String part,int u,int v,int w,int h,int d) {
        /** The two side faces {x,y,w,h}. */
        public List<int[]> sides() {return List.of(new int[]{u,v+d,d,h},new int[]{u+d+w,v+d,d,h});}
        /** The face toward -z, {x,y,w,h}. */
        public int[] front() {return new int[]{u+d,v+d,w,h};}
    }
    /** Every box's net on the skin, in the picked table's order. */
    public static List<Net> nets(boolean pup) {
        P[] rows=pup?PUP:ADULT;
        int[][] uv=new int[rows.length][2];
        pack(rows,uv);
        var out=new ArrayList<Net>();
        for(int i=0;i<rows.length;i++) out.add(new Net(rows[i].name(),uv[i][0],uv[i][1],rows[i].w(),rows[i].h(),rows[i].d()));
        return out;
    }

    // ---------------------------------------------------------------- the joints
    private static final class J {
        final ModelPart m;final float x0,y0,z0,py,pz;
        J(ModelPart m) {this.m=m;x0=m.xRot;y0=m.yRot;z0=m.zRot;py=m.y;pz=m.z;}
        void set(float rx,float ry,float rz) {m.xRot=x0+rx;m.yRot=y0+ry;m.zRot=z0+rz;}
        void move(float dy,float dz) {m.y=py+dy;m.z=pz+dz;}
        void blend(float weight,float rx,float ry,float rz) {
            m.xRot=Mth.lerp(weight,m.xRot,x0+rx);
            m.yRot=Mth.lerp(weight,m.yRot,y0+ry);
            m.zRot=Mth.lerp(weight,m.zRot,z0+rz);
        }
    }
    private final J torso,hind,head,ffl,ffr,hfl,hfr;

    public GreySealModel(ModelPart root) {
        super(root);
        torso=new J(root.getChild("torso"));
        head=new J(torso.m.getChild("head"));
        hind=new J(torso.m.getChild("hind"));
        ffl=new J(torso.m.getChild("ff_l"));ffr=new J(torso.m.getChild("ff_r"));
        hfl=new J(hind.m.getChild("hf_l"));hfr=new J(hind.m.getChild("hf_r"));
    }

    private static float clamp01(float v) {return v<0?0:Math.min(v,1F);}
    private static float smooth(float v) {v=clamp01(v);return v*v*(3-2*v);}
    /** 0 before a, rises to 1 at b, holds to c, falls to 0 at d. */
    private static float pulse(float t,float a,float b,float c,float d) {return smooth((t-a)/(b-a))*(1-smooth((t-c)/(d-c)));}
    private static float fract(float v) {return v-(float)Math.floor(v);}

    /** The loop phase 0..1 a state runs on at an entity age and walk position. */
    public static float phaseFor(GreySealRenderState.Pose pose,float age,float own,float walkPos) {
        return switch(pose) {
            case GALUMPH->fract(walkPos*GALUMPH_PER_POS);
            case SWIM->fract(age/SWIM_TICKS+own);
            case FLEE->fract(age/FLEE_TICKS+own);
            case DIVE->fract(age/DIVE_TICKS+own);
            case CATCH->fract(age/30F);
            default->fract(age/HAUL_TICKS+own);
        };
    }

    @Override public void setupAnim(GreySealRenderState st) {
        super.setupAnim(st);
        var base=st.pose==GreySealRenderState.Pose.BOTTLE?GreySealRenderState.Pose.SWIM:st.pose;
        float phase=phaseFor(base,st.ageInTicks,st.individual,BabyWalk.pos(st.walkAnimationPos,st.isBaby));
        pose(base,phase,st.ageInTicks,st.individual,st.isBaby,smooth(st.bottle));
    }

    /** Sets every joint for a state. {@code t} is the loop's phase 0..1, {@code age} the entity's ticks (for the slow idle channels),
     *  {@code own} the 0..1 individual. Public so the install tests and the studio drive it directly. */
    public void pose(GreySealRenderState.Pose pose,float t,float age,float own,boolean pup) {
        pose(pose,t,age,own,pup,pose==GreySealRenderState.Pose.BOTTLE?1:0);
    }

    private void pose(GreySealRenderState.Pose pose,float t,float age,float own,boolean pup,float lift) {
        float tau=Mth.TWO_PI;
        torso.set(0,0,0);torso.move(0,0);hind.set(0,0,0);hind.move(0,0);head.set(0,0,0);
        ffl.set(0,0,0);ffr.set(0,0,0);hfl.set(0,0,0);hfr.set(0,0,0);
        float s=(float)Math.sin(tau*t);
        switch(pose) {
            case SWIM,FLEE,DIVE -> { // the picked swim: a side-to-side wave down the spine, the fore flippers folded back
                boolean flee=pose==GreySealRenderState.Pose.FLEE,dive=pose==GreySealRenderState.Pose.DIVE;
                float k=flee?1.25F:1F;
                float aHead=.05F,aTorso=.06F*k,aHind=.25F*k,dHind=.15F,aFl=.50F*k,dFl=.30F;
                float yt=aTorso*(float)Math.sin(tau*t);
                torso.set(dive?.14F:0F,yt,0);
                if(dive) torso.move(-.8F,0);
                head.set(dive?.08F:0F,-aHead*s,0);
                float yh=aHind*(float)Math.sin(tau*(t-dHind));
                hind.set(0,yh,0);
                float yf=aFl*(float)Math.sin(tau*(t-dFl));
                float cum=yt+yh;
                // the hind flippers sweep side to side but never past the body's line: their tips stay behind the pelvis
                float lo=-.6F-cum-HF_YAW,hi=.6F-cum+HF_YAW;
                float yl=Math.max(lo,Math.min(hi,yf));
                hfl.set(0,yl,0);hfr.set(0,yl,0);
                ffl.set(.9F,0,-.8F*ffl.z0);ffr.set(.9F,0,-.8F*ffr.z0);
            }
            case GALUMPH -> { // the picked galumph: brace, haul, lunge, flop
                float brace=pulse(t,0,.12F,.5F,.75F),haul=pulse(t,.2F,.4F,.5F,.6F),lunge=pulse(t,.45F,.6F,.7F,.85F);
                ffl.set(0,0,-.15F*brace);ffr.set(0,0,.15F*brace);
                head.set(-.15F*brace-.1F*lunge,0,0);
                hind.move(0,-1.2F*haul);
                torso.move(-.3F*haul-.4F*lunge,0);
                torso.set(-.12F*lunge,0,0);
                hind.set(.10F*lunge,0,0);
                hfl.set(.2F,0,0);hfr.set(.2F,0,0);
            }
            case HAUL -> { // the picked banana rest: head up, hind flippers up, a slow sway
                head.set(-.25F+.02F*s,.04F*s,0);
                hind.set(.15F,0,0);
                hfl.set(.25F,0,0);hfr.set(.25F,0,0);
            }
            case BOTTLE -> {} // The studio uses the same pivot as the live transition below.
            case CATCH -> { // the head dips and snaps up, the fore flippers sweep in
                float dip=pulse(t,0,.25F,.45F,.7F),snap=pulse(t,.4F,.5F,.55F,.8F);
                torso.set(.06F*dip,0,0);
                torso.move(-.6F*dip,0);
                head.set(.22F*dip-.30F*snap,0,0);
                ffl.set(.5F*dip,0,-.3F*snap);ffr.set(.5F*dip,0,.3F*snap);
                hind.set(.05F*snap,0,0);
                hfl.set(.1F,.1F*s,0);hfr.set(.1F,.1F*s,0);
            }
            case SLEEP -> { // belly down, head on the ground, the breath in the flank
                float breath=(float)Math.sin(tau*(age/90F+own));
                torso.move(.15F*breath,0);
                head.set(.10F+.01F*breath,0,0);
                hfl.set(.05F,0,0);hfr.set(.05F,0,0);
            }
            case NURSE -> { // the dam lies still with the head down toward the pup, the pup's head pushed up under her
                float push=(float)Math.sin(tau*(age/48F+own));
                if(pup) {head.set(-.22F+.05F*push,0,0);hfl.set(.1F*push,.05F,0);hfr.set(.1F*push,-.05F,0);}
                else {head.set(.18F+.02F*push,.05F*push,0);hind.set(.08F,0,0);hfl.set(.2F,0,0);hfr.set(.2F,0,0);}
            }
            default -> { // IDLE: on the sand or afloat, looking about, a flipper scratching now and then; four channels out of step
                float[] c=new float[IDLE_PERIODS.length];
                for(int i=0;i<c.length;i++) c[i]=(float)Math.sin(tau*(age/IDLE_PERIODS[i]+own*(i+1)*.7F));
                head.set(-.10F+.03F*c[0],.14F*c[1],0);
                torso.move(.12F*c[2],0);
                hind.set(.04F*c[0],0,0);
                hfl.set(.2F+.06F*c[3],.05F*c[1],0);hfr.set(.2F-.05F*c[3],-.05F*c[2],0);
                float scratch=Math.max(0F,c[3]*c[1]);
                ffl.set(-.5F*scratch,0,.2F*scratch);
            }
        }
        if(lift>0) {
            // Hang from the waterline. The neck counter-rotates so the nose stays
            // up as the hindquarters swing below the body. The pup has its own rig.
            float phase=tau*(pose==GreySealRenderState.Pose.BOTTLE?t:age/HAUL_TICKS+own);
            float bob=Mth.sin(phase),scull=Mth.cos(phase*2);
            float pitch=-1.39F+.035F*bob;
            torso.blend(lift,pitch,0,.025F*scull);
            float size=pup?.5F:1;
            torso.m.y=Mth.lerp(lift,torso.m.y,torso.py+(pup?2.5F:3.65F)+size*.33F*bob);
            torso.m.z=Mth.lerp(lift,torso.m.z,torso.pz+size*3.2F);
            head.blend(lift,-pitch-.28F,.07F*Mth.sin(phase+own),0);
            hind.blend(lift,.045F,.05F*scull,0);
            ffl.blend(lift,.68F+.14F*scull,.06F*bob,-.17F);
            ffr.blend(lift,.68F-.14F*scull,.06F*bob,.17F);
            hfl.blend(lift,-.04F,.09F*bob,0);
            hfr.blend(lift,-.04F,.09F*bob,0);
        }
        // Never mirror-symmetric (H7): the right fore flipper and hind flipper sit a touch off their left twins, a little more or less per individual.
        ffr.m.xRot+=.03F+.04F*own;
        hfr.m.yRot+=.02F;
    }
}
