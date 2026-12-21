package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.fauna.MantaRay;

import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;

/** Adult reef manta with a swept disc, stepped wing tips and a tapered tail.
 *  Both adults and pups have three wing hinges and separate feeding lobes.
 *
 *  THE BEAT is a wave along the wing's span: the inner link leads, the mid lags {@link #MID_LAG} of a cycle and the tip {@link #TIP_LAG}
 *  (A1: .05 to .25). The cycle has a glide in it (a share of each cycle with no stroke) so a cruise is slow beats between glides. The
 *  core heaves against the beat (it rises on the downstroke) and its pitch and the tail trail it. The pose is a MIX of one row of
 *  {@link #target} numbers per {@link MantaRay.State}: the renderer eases the numbers ({@code pose}) so a change of state is a blend,
 *  and integrates the beat phase ({@code beat}, in cycles) so a change of tempo never jumps the wing. The only terms driven by the
 *  state's own age are the LOOP's back-flip (ends where it began: 360 degrees) and the SPLASH slap (ends where it began). Every angle
 *  is SET from the rest value read at construction, never added to a previous frame's. The rest pose is never mirrored: the left wing
 *  rides 3 degrees high and the tail bends to one side. */
public final class MantaRayModel extends EntityModel<MantaRayRenderState> {
    public static final int TEX_W=128,TEX_H=96,PUP_TEX_H=64;
    private static final float CORE_TOP=17F;

    // ---- the numbers of a pose, by index
    /** PERIOD ticks a cycle; GLIDE the share of the cycle with no stroke; LIFT the inner wing's stroke (rad); TIP the tip's; FIN the fins' unroll
     *  (1 FEED, 0 CRUISE, below 0 rolled tight); JAW the gape (0..1); HEAVE the core's rise on a downstroke (units); PITCH the body's pitch
     *  (negative is nose up); BANK its roll; TAIL the tail's swing; CARRY the wings' bias (up positive); IDLE the weight of the idle life;
     *  FLOP 1 where the wings only slap down (STRANDED); BEND 1 where the tail keeps its rest bend, 0 where it is straight (FLEE);
     *  TURN the weight of the head lead during a curious pass. */
    public static final int PERIOD=0,GLIDE=1,LIFT=2,TIP=3,FIN=4,JAW=5,HEAVE=6,PITCH=7,BANK=8,TAIL=9,CARRY=10,IDLE=11,FLOP=12,BEND=13,TURN=14,N=15;

    /** The fractions of a cycle the mid and the tip trail the inner wing, and the core's pitch trails the beat, and the tail the core. */
    public static final float MID_LAG=.12F,TIP_LAG=.22F,CORE_LAG=.04F,TAIL_LAG=.12F;
    /** LOOP: the back-flip turns once round in this many ticks (30 to 40 is the page's band), then the body beats on, level. */
    public static final float LOOP_TICKS=MantaRay.LOOP_MIN;
    /** SPLASH: ticks of the slap (the state lasts as long). */
    public static final float SPLASH_TICKS=10F;
    /** The idle channels' periods in ticks: tip scull, fin curl, tail sway, jaw pulse (breathing water). Their LCM is 13,860. */
    public static final int[] IDLE_PERIODS={90,140,110,70};
    /** The wing rides this much higher on the left, the tail bends to one side (never mirrored). */
    private static final float LEFT_HIGH=.05F,TAIL_BEND=.12F;
    private static final float[] NO_POSE=new float[N];

    /** One part: name, parent, texture origin, box (w,h,d), the box origin in the part's own frame, the pivot in the parent's frame. */
    private record P(String name,String parent,int u,int v,int w,int h,int d,float bx,float by,float bz,float px,float py,float pz) {}

    /** Look B's shape numbers. */
    private record Shape(int cw,int cd,int jw,int fw,int fd,int ww,int wd,float wz,int mw,int md,float mz,int tw,int td,float tz,int tail,int whip) {}
    private static final Shape PUP=new Shape(18,18,10,3,5,5,14,-7F,4,12,-6F,7,13,-6F,8,8);

    /** The texture origin of each part, as the pick laid them out (shelf-packed by the candidate; read off its typed face files). */
    private static final HashMap<String,int[]> UV_PUP=uv("core",0,0,"fin_l",54,41,"fin_r",70,41,"jaw",86,41,"tail",110,0,"tail_whip",102,24,
            "wing_l",72,0,"wing_mid_l",38,24,"tip_l",0,41,"wing_r",0,24,"wing_mid_r",70,24,"tip_r",27,41);
    private static HashMap<String,int[]> uv(Object... kv) {
        var m=new HashMap<String,int[]>();
        for(int i=0;i<kv.length;i+=3) m.put((String)kv[i],new int[] {(Integer)kv[i+1],(Integer)kv[i+2]});
        return m;
    }

    private static List<P> parts(Shape s,HashMap<String,int[]> uv) {
        var l=new ArrayList<P>();
        l.add(p("core","",uv,s.cw,6,s.cd,-s.cw/2F,0,-s.cd/2F,0,CORE_TOP,0));
        l.add(p("jaw","core",uv,s.jw,1,3,-s.jw/2F,0,-3,0,6,-s.cd/2F+2));
        for(int side=0;side<2;side++) {
            String sfx=side==0?"_l":"_r";
            float sg=side==0?1:-1;
            l.add(p("fin"+sfx,"core",uv,s.fw,3,s.fd,-s.fw/2F,-1.5F,-s.fd,sg*(s.cw/2F-s.fw/2F),2.5F,-s.cd/2F));
            l.add(p("wing"+sfx,"core",uv,s.ww,3,s.wd,side==0?0:-s.ww,-1.5F,s.wz,sg*s.cw/2F,2.5F,0));
            l.add(p("wing_mid"+sfx,"wing"+sfx,uv,s.mw,1,s.md,side==0?0:-s.mw,-.5F,s.mz,sg*s.ww,0,0));
            l.add(p("tip"+sfx,"wing_mid"+sfx,uv,s.tw,0,s.td,side==0?0:-s.tw,0,s.tz,sg*s.mw,0,0));
        }
        l.add(p("tail","core",uv,1,1,s.tail,-.5F,-.5F,0,0,2.5F,s.cd/2F));
        l.add(p("tail_whip","tail",uv,1,1,s.whip,-.5F,-.5F,0,0,0,s.tail));
        return l;
    }
    private static P p(String name,String parent,HashMap<String,int[]> uv,int w,int h,int d,float bx,float by,float bz,float px,float py,float pz) {
        var at=uv.get(name);
        return new P(name,parent,at[0],at[1],w,h,d,bx,by,bz,px,py,pz);
    }

    private static LayerDefinition layer(Shape s,HashMap<String,int[]> uv) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        for(P r:parts(s,uv)) {
            var cubes=CubeListBuilder.create().texOffs(r.u,r.v);
            // Cull the reverse face so each side uses its own painted UVs.
            cubes.addBox(r.bx,r.by,r.bz,r.w,r.h,r.d);
            defs.put(r.name,defs.get(r.parent).addOrReplaceChild(r.name,cubes,PartPose.offset(r.px,r.py,r.pz)));
        }
        return LayerDefinition.create(mesh,TEX_W,PUP_TEX_H);
    }

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var core=mesh.getRoot().addOrReplaceChild("core",CubeListBuilder.create()
                .texOffs(0,0).addBox(-7F,0F,-10F,14F,6F,17F)
                .texOffs(0,54).addBox(-4F,1F,6F,8F,4F,6F),PartPose.offset(0F,17F,0F));
        core.addOrReplaceChild("jaw",CubeListBuilder.create()
                .texOffs(0,64).addBox(-4F,0.5F,-3F,8F,1F,5F),PartPose.offset(0F,5F,-8F));
        core.addOrReplaceChild("fin_l",CubeListBuilder.create()
                .texOffs(38,41).addBox(-1.5F,-1.5F,-7F,3F,3F,8F),PartPose.offsetAndRotation(5F,2.8F,-9F,0F,0.139626F,0F));
        core.addOrReplaceChild("fin_r",CubeListBuilder.create()
                .texOffs(60,41).addBox(-1.5F,-1.5F,-7F,3F,3F,8F),PartPose.offsetAndRotation(-5F,2.8F,-9F,0F,-0.139626F,0F));
        var wing_l=core.addOrReplaceChild("wing_l",CubeListBuilder.create()
                .texOffs(62,0).addBox(-1F,-1.5F,-6F,8F,3F,15F),PartPose.offset(6F,2.5F,0F));
        var wing_mid_l=wing_l.addOrReplaceChild("wing_mid_l",CubeListBuilder.create()
                .texOffs(76,23).addBox(-1F,-1F,-4F,8F,2F,11F),PartPose.offset(6F,0F,0F));
        wing_mid_l.addOrReplaceChild("tip_l",CubeListBuilder.create()
                .texOffs(28,54).addBox(-1F,0F,-0.5F,6F,0F,8F)
                .texOffs(84,54).addBox(5F,0F,3F,4F,0F,6F),PartPose.offset(6F,0F,0F));
        var wing_r=core.addOrReplaceChild("wing_r",CubeListBuilder.create()
                .texOffs(0,23).addBox(-7F,-1.5F,-6F,8F,3F,15F),PartPose.offset(-6F,2.5F,0F));
        var wing_mid_r=wing_r.addOrReplaceChild("wing_mid_r",CubeListBuilder.create()
                .texOffs(0,41).addBox(-7F,-1F,-4F,8F,2F,11F),PartPose.offset(-6F,0F,0F));
        wing_mid_r.addOrReplaceChild("tip_r",CubeListBuilder.create()
                .texOffs(56,54).addBox(-5F,0F,-0.5F,6F,0F,8F)
                .texOffs(104,54).addBox(-9F,0F,3F,4F,0F,6F),PartPose.offset(-6F,0F,0F));
        var tail=core.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(82,41).addBox(-1F,-1F,-1F,2F,2F,9F),PartPose.offset(0F,2.5F,11F));
        tail.addOrReplaceChild("tail_whip",CubeListBuilder.create()
                .texOffs(46,23).addBox(-0.5F,-0.5F,-1F,1F,1F,14F),PartPose.offset(0F,0F,7F));
        return LayerDefinition.create(mesh,128,96);
    }

    /** The pup's layer: the same tree, at the pick's pup numbers; drawn at {@link MantaRay#PUP_SCALE} by the renderer. */
    public static LayerDefinition createPupLayer() {return layer(PUP,UV_PUP);}

    // ------------------------------------------------------------------------------------------------ the pose table

    private static float[] row(float period,float glide,float lift,float tip,float fin,float jaw,float heave,float pitch,float bank,float tail,
                               float carry,float idle,float flop,float bend) {
        return new float[] {period,glide,lift,tip,fin,jaw,heave,pitch,bank,tail,carry,idle,flop,bend,0F};
    }
    private static final float[][] TARGETS=new float[MantaRay.State.values().length][];
    static {
        //                                              period glide lift  tip   fin   jaw  heave pitch  bank  tail carry idle flop bend
        t(MantaRay.State.IDLE,     row(90F,.30F,.04F,.05F,.40F,0F,.2F, 0F,   0F,  .08F,0F,   1F,  0F,1F));   // station hover: tips scull, fins half unrolled
        t(MantaRay.State.CRUISE,   row(70F,.35F,.26F,.32F,0F,  0F,.9F, 0F,   0F,  .12F,0F,   0F,  0F,1F));   // slow beats with glides between
        t(MantaRay.State.CIRCLE,   row(70F,.30F,.26F,.32F,0F,  0F,.9F, 0F,   .40F,.12F,.02F, 0F,  0F,1F));   // CRUISE held in a bank of 23 degrees
        t(MantaRay.State.FEED,     row(60F,.10F,.20F,.26F,1F,  1F,.5F, .06F, 0F,  .10F,0F,   0F,  0F,1F));   // fins unrolled, jaw open, steady slower beats
        t(MantaRay.State.LOOP,     row(18F,0F,  .30F,.35F,.75F,1F,.5F, 0F,   0F,  .15F,0F,   0F,  0F,1F));   // beating through the back-flip (the flip is the age term)
        t(MantaRay.State.RISE,     row(30F,0F,  .50F,.50F,-.3F,0F,1F,  -.70F,0F,  .05F,0F,   0F,  0F,1F));   // fast strong beats, nose up 40 degrees, fins tight
        t(MantaRay.State.AIRBORNE, row(14F,0F,  .04F,.10F,-.3F,0F,0F,  0F,   0F,  .02F,0F,   0F,  0F,1F));   // wings held out near flat, tips flicked
        t(MantaRay.State.SPLASH,   row(40F,0F,  0F,  0F,  0F,  0F,0F,  0F,   0F,  .05F,0F,   0F,  0F,1F));   // the slap is the age term
        t(MantaRay.State.FLEE,     row(20F,0F,  .40F,.45F,-.3F,0F,.8F, -.10F,0F,  0F,  0F,   0F,  0F,0F));   // fast beats, fins tight, the tail straight
        t(MantaRay.State.STRANDED, row(36F,.30F,.50F,.20F,0F,  .3F,.1F,0F,   .15F,.30F,0F,   0F,  1F,1F));   // out of water: slow, heavy slaps
    }
    private static void t(MantaRay.State s,float[] r) {
        if(s==MantaRay.State.CIRCLE) r[TURN]=1F;
        TARGETS[s.ordinal()]=r;
    }
    /** The pose numbers of a state (a copy). */
    public static float[] target(MantaRay.State s) {return TARGETS[s.ordinal()].clone();}

    // ------------------------------------------------------------------------------------------------ the model

    private final ModelPart core,jaw,tail,whip;
    private final ModelPart[] fin=new ModelPart[2],wing=new ModelPart[2],mid=new ModelPart[2],tip=new ModelPart[2];
    private final float coreX,coreY,coreZ,jawX,tailX,tailY,whipY;
    private final float[] finY=new float[2],finZ=new float[2],wingZ=new float[2],midZ=new float[2],tipZ=new float[2];

    public MantaRayModel(ModelPart root) {
        super(root,net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
        core=root.getChild("core");jaw=core.getChild("jaw");tail=core.getChild("tail");whip=tail.getChild("tail_whip");
        for(int i=0;i<2;i++) {
            String sfx=i==0?"_l":"_r";
            fin[i]=core.getChild("fin"+sfx);wing[i]=core.getChild("wing"+sfx);
            mid[i]=wing[i].getChild("wing_mid"+sfx);tip[i]=mid[i].getChild("tip"+sfx);
            finY[i]=fin[i].yRot;finZ[i]=fin[i].zRot;wingZ[i]=wing[i].zRot;midZ[i]=mid[i].zRot;tipZ[i]=tip[i].zRot;
        }
        coreX=core.xRot;coreY=core.y;coreZ=core.z;jawX=jaw.xRot;tailX=tail.xRot;tailY=tail.yRot;whipY=whip.yRot;
    }

    /** One stroke of the wave at {@code u} cycles: a sine over the beating share of the cycle, then still for the glide. Zero at both ends. */
    public static float wave(float u,float glide) {
        u-=(float)Math.floor(u);
        float beat=1F-glide;
        if(u>=beat) return 0F;
        return Mth.sin(u/beat*Mth.TWO_PI);
    }
    /** The back-flip's pitch at {@code age} ticks into LOOP, unwrapped: 0 to a full turn in {@link #LOOP_TICKS}, slow at both ends. */
    public static float loopPitch(float age) {
        float x=Math.clamp(age/LOOP_TICKS,0F,1F);
        return Mth.TWO_PI*(x-Mth.sin(x*Mth.TWO_PI)/Mth.TWO_PI);
    }
    /** The slap of SPLASH (rad, negative is down) at {@code age}: down and back to flat in {@link #SPLASH_TICKS}. */
    public static float splash(float age) {
        if(age<0F||age>=SPLASH_TICKS) return 0F;
        return -.45F*Mth.sin(age/SPLASH_TICKS*Mth.PI);
    }

    @Override public void setupAnim(MantaRayRenderState st) {
        super.setupAnim(st);
        float[] p=st.pose!=null?st.pose:target(st.state);
        float u=st.beat;
        float ind=st.individual,age=st.stateAge;
        boolean loop=st.state==MantaRay.State.LOOP,splash=st.state==MantaRay.State.SPLASH;
        float glide=p[GLIDE];
        float flop=p[FLOP];
        // the rest pose is not mirrored: the left wing rides high, the right a hair out of step in time
        float[] rest={-LEFT_HIGH,0F},skew={0F,.014F};
        float slap=splash?splash(age):0F;
        for(int i=0;i<2;i++) {
            float sg=i==0?-1F:1F;                              // a negative z lifts the left (+x) wing
            float lead=stroke(wave(u+skew[i],glide),flop);
            float midW=stroke(wave(u+skew[i]-MID_LAG,glide),flop),tipW=stroke(wave(u+skew[i]-TIP_LAG,glide),flop);
            wing[i].zRot=wingZ[i]+rest[i]+sg*(p[CARRY]+p[LIFT]*lead+slap);
            mid[i].zRot=midZ[i]+sg*(p[LIFT]*.5F*midW+slap*.3F);
            tip[i].zRot=tipZ[i]+sg*(p[TIP]*.7F*tipW+idleScull(st,p,i)+slap*.2F);
            float turn=i==0?-1F:1F;                            // the fins turn out, inner faces showing
            fin[i].yRot=finY[i]+turn*.95F*p[FIN];
            fin[i].zRot=finZ[i]-turn*.25F*Math.max(0F,p[FIN])+turn*.04F*Mth.sin(u*Mth.TWO_PI-.4F)+turn*.08F*p[IDLE]*Mth.sin(Mth.TWO_PI*(st.ageInTicks/IDLE_PERIODS[1]+ind*1.3F));
        }
        // the body: heaves against the beat, its pitch trails it, rolls into a turn, flips in LOOP; all about the core's centre, 3 units under its pivot
        float loopRaw=loop?loopPitch(age):0F;
        float loopShown=loop&&age>=LOOP_TICKS?0F:loopRaw;     // a full turn is the pose it began in
        float pitch=coreX+p[PITCH]+.05F*stroke(wave(u+skew[0]-CORE_LAG,glide),flop)+loopShown;
        // The forward edge leads into the turn and the tail trails the core.
        // Ease with the bank so a retreat or a feed can interrupt mid-turn.
        float turn=MantaRay.circleTurn(ind);
        float bank=-p[BANK]*turn;
        float lead=p[TURN]*turn;
        core.yRot=.09F*lead;
        float cp=Mth.cos(pitch),sp=Mth.sin(pitch),cb=Mth.cos(bank),sb=Mth.sin(bank);
        core.xRot=pitch;core.zRot=bank;
        float heave=p[HEAVE]*stroke(wave(u+skew[0],glide),flop);          // wings up, body down: it rises on the downstroke
        core.x=3F*cp*sb;
        core.y=coreY+heave+3F-3F*cp*cb;
        core.z=coreZ-3F*sp;
        // Both jaws open about their baked hinges. The pup's hinge sits flush against the belly.
        float pulse=.5F+.5F*Mth.sin(Mth.TWO_PI*(st.ageInTicks/IDLE_PERIODS[3]+ind));
        jaw.xRot=jawX+.75F*p[JAW]+.10F*p[IDLE]*pulse;
        // Keep the six-tick lag through mid-flip, then ease it to zero before the shortest loop ends.
        float tailLoop=0F;
        if(loop&&age<LOOP_TICKS) {
            float remaining=Math.min(1F,2F*(1F-age/LOOP_TICKS));
            float delay=6F*remaining*remaining*(3F-2F*remaining);
            tailLoop=loopPitch(age-delay)-loopRaw;
        }
        tail.xRot=tailX+p[TAIL]*stroke(wave(u+skew[0]-CORE_LAG-TAIL_LAG,glide),flop)+tailLoop;
        tail.yRot=tailY-.24F*lead+TAIL_BEND*p[BEND]+.1F*p[IDLE]*Mth.sin(Mth.TWO_PI*(st.ageInTicks/IDLE_PERIODS[2]+ind*.7F))
                +.05F*Mth.sin(u*Mth.PI);
        whip.yRot=whipY-.15F*p[BEND]+p[TAIL]*1.2F*stroke(wave(u+skew[0]-CORE_LAG-TAIL_LAG-.1F,glide),flop);
    }

    /** STRANDED's wings only slap down (flop 1): the up half of the stroke is the wing resting on the sand. */
    private static float stroke(float w,float flop) {return Mth.lerp(flop,w,Math.max(0F,w));}

    /** The idle tip scull (period {@link #IDLE_PERIODS}[0]), phased by the individual. */
    private float idleScull(MantaRayRenderState st,float[] p,int i) {
        return .14F*p[IDLE]*Mth.sin(Mth.TWO_PI*(st.ageInTicks/IDLE_PERIODS[0]+st.individual+(i==0?0F:.31F)));
    }

}
