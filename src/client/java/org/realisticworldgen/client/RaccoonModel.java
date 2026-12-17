package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

import java.util.HashMap;

public final class RaccoonModel extends EntityModel<RaccoonRenderState> {
    public static final int TEX_W=64,TEX_H=32,KIT_TEX_W=32,KIT_TEX_H=16;
    /** The four-beat amble of a plantigrade (hip height 4, 6.4 units a cycle) and the lope it breaks into. */
    public static final Gait.Cycle AMBLE=new Gait.Cycle(Gait.Pattern.AMBLE,Gait.AMBLE_DUTY,6.4F),
            LOPE=new Gait.Cycle(Gait.Pattern.GALLOP,Gait.GALLOP_DUTY+.05F,13F);
    /** The idle channels' periods in ticks: breath, ear flick, tail sway, head look, the hands fidgeting. */
    public static final int[] IDLE_PERIODS={70,110,140,220,170};
    /** Ticks of one rub of the hands in DOUSE, and of one feel. */
    public static final float DOUSE_PERIOD=40,FEEL_PERIOD=60;

    // ---- the numbers of a pose, by index
    private static final int PITCH=0,PIVOT_Z=1,DROP=2,HEAD=3,HEAD_YAW=4,TAIL=5,TAIL_YAW=6,TAIL_CURL=7,BUSH=8,GAIT=9,FORE_X=10,
            HIND_X=11,HIND_DROP=12,PADDLE=13,ARCH=14,EARS=15,LIE=16,MUZZLE=17,FORE_SPLAY=18,TAIL_LIFT=19,N=20;

    /** name, parent, texture origin, box (x,y,z,w,h,d), pivot, rotation in degrees. */
    private record P(String name,String parent,int u,int v,float x,float y,float z,int w,int h,int d,
                     float px,float py,float pz,float rx,float ry,float rz) {}

    private static final P[] ADULT={
        new P("body","",0,0, -2F,-1.5F,-2.5F,4,3,5, 0F,20.5F,-1F, 0F,0F,0F),
        new P("hindquarter","",0,9, -2.5F,-2F,-2F,5,4,4, 0F,20F,1.5F, 0F,0F,0F),
        new P("head","",24,0, -2.5F,-1.5F,-2F,5,3,2, 0F,20F,-3.5F, 4F,0F,0F),
        new P("muzzle","head",40,0, -1.5F,0.5F,-3F,3,1,1, 0F,0F,0F, 0F,0F,0F),
        new P("ear_l","head",40,3, -1F,-2F,-0.5F,2,2,1, 1.5F,-1.5F,-1F, 0F,0F,8F),
        new P("ear_r","head",48,3, -1F,-2F,-0.5F,2,2,1, -1.5F,-1.5F,-1F, 0F,0F,-4F),
        new P("cheek_ruff","head",24,13, -3.5F,-0.5F,-0.25F,7,2,0, 0F,0F,0F, 0F,0F,0F),
        new P("fore_l","",0,18, -0.5F,0F,-1F,1,3,2, 1.25F,21F,-2F, 0F,0F,0F),
        new P("fore_r","",8,18, -0.5F,0F,-1F,1,3,2, -1.25F,21F,-2F, 0F,0F,0F),
        new P("hind_l","",16,18, -0.5F,0F,-1F,1,4,2, 2.25F,20F,2F, 0F,0F,0F),
        new P("hind_r","",24,18, -0.5F,0F,-1F,1,4,2, -2.25F,20F,2F, 0F,0F,0F),
        new P("tail_1","",24,6, -1F,-1F,0F,2,2,3, 0F,19.5F,3.5F, -12F,0F,0F),
        new P("tail_2","tail_1",36,6, -1F,-1F,0F,2,2,2, 0F,0F,3F, 0F,0F,0F)};

    private static final P[] KIT={
        new P("body","",0,0, -1.5F,-1F,-2F,3,2,4, 0F,22F,0F, 0F,0F,0F),
        new P("head","",16,0, -1.5F,-1.5F,-2F,3,3,2, 0F,21.5F,-2F, 0F,0F,0F),
        new P("muzzle","head",28,0, -0.5F,0.5F,-3F,1,1,1, 0F,0F,0F, 0F,0F,0F),
        new P("ear_l","head",0,7, -0.5F,-2F,-0.5F,1,2,1, 1F,-1.5F,-0.5F, 0F,0F,6F),
        new P("ear_r","head",5,7, -0.5F,-2F,-0.5F,1,2,1, -1F,-1.5F,-0.5F, 0F,0F,-3F),
        new P("fore_l","",10,7, -0.5F,0F,-0.5F,1,2,1, 1.25F,22F,-1F, 0F,0F,0F),
        new P("fore_r","",15,7, -0.5F,0F,-0.5F,1,2,1, -1.25F,22F,-1F, 0F,0F,0F),
        new P("hind_l","",20,7, -0.5F,0F,-0.5F,1,2,1, 1.25F,22F,1F, 0F,0F,0F),
        new P("hind_r","",25,7, -0.5F,0F,-0.5F,1,2,1, -1.25F,22F,1F, 0F,0F,0F),
        new P("tail_1","",0,11, -0.5F,-0.5F,0F,1,1,2, 0F,21.5F,2F, -12F,0F,0F),
        new P("tail_2","tail_1",7,11, -0.5F,-0.5F,0F,1,1,1, 0F,0F,2F, 0F,0F,0F)};

    public static LayerDefinition createBodyLayer() {return layer(ADULT,TEX_W,TEX_H);}
    public static LayerDefinition createKitLayer() {return layer(KIT,KIT_TEX_W,KIT_TEX_H);}

    private static LayerDefinition layer(P[] rows,int tw,int th) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        for(P r:rows) {
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v()).addBox(r.x(),r.y(),r.z(),r.w(),r.h(),r.d());
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),r.py(),r.pz(),(float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
        }
        return LayerDefinition.create(mesh,tw,th);
    }

    private final ModelPart root,body,hq,head,muzzle,earL,earR,ruff,foreL,foreR,hindL,hindR,tail1,tail2;
    /** The units of this rig against the adult's (the kit's translations are smaller). */
    private final float u;
    private final boolean kit;
    private final float[][] rest;
    private final ModelPart[] trunk,all;
    private final Gait.Foot foot=new Gait.Foot();
    private final float foreLen,hindLen,restHeadX;

    public RaccoonModel(ModelPart root) {
        super(root);
        this.root=root;
        body=root.getChild("body");head=root.getChild("head");muzzle=head.getChild("muzzle");
        earL=head.getChild("ear_l");earR=head.getChild("ear_r");
        foreL=root.getChild("fore_l");foreR=root.getChild("fore_r");hindL=root.getChild("hind_l");hindR=root.getChild("hind_r");
        tail1=root.getChild("tail_1");tail2=tail1.getChild("tail_2");
        kit=!root.hasChild("hindquarter");
        hq=kit?null:root.getChild("hindquarter");
        ruff=kit?null:head.getChild("cheek_ruff");
        u=kit?.6F:1F;
        foreLen=kit?2:3;hindLen=kit?2:4;
        trunk=kit?new ModelPart[] {body,head,tail1,foreL,foreR}:new ModelPart[] {body,hq,head,tail1,foreL,foreR};
        all=new ModelPart[] {body,head,foreL,foreR,hindL,hindR,tail1,tail2,hq,earL,earR,muzzle,ruff};
        rest=new float[all.length][];
        for(int i=0;i<all.length;i++) if(all[i]!=null) {var p=all[i];rest[i]=new float[] {p.x,p.y,p.z,p.xRot,p.yRot,p.zRot};}
        restHeadX=head.xRot;
    }

    public boolean isKit() {return kit;}
    private float[] r(ModelPart p) {for(int i=0;i<all.length;i++) if(all[i]==p) return rest[i];throw new IllegalArgumentException();}

    /** The chain from the root to the part the jaws hang from: the muzzle (the point of the jaws is in it). */
    public ModelPart[] toMouth() {return new ModelPart[] {head,muzzle};}
    /** The chain to the hands: the left fore leg, the item riding at the midline between the two paws. */
    public ModelPart[] toHands() {return new ModelPart[] {foreL};}
    /** Whether the item is carried in the hands this frame (DOUSE and EAT), not in the jaws. */
    public static boolean inHands(RaccoonRenderState s) {
        if(s.weight==null) return s.state==RaccoonRenderState.State.DOUSE||s.state==RaccoonRenderState.State.EAT;
        return s.weight[RaccoonRenderState.State.DOUSE.ordinal()]+s.weight[RaccoonRenderState.State.EAT.ordinal()]>.5F;
    }

    // ------------------------------------------------------------------------------------------------------ the poses
    static float c01(float v) {return Mth.clamp(v,0,1);}

    /** One state's pose, in {@code out}: PITCH the trunk's swing about the haunch (positive nose down), PIVOT_Z where that haunch is,
     *  DROP the trunk's sink in units, HEAD and HEAD_YAW the head's own turn on top, TAIL/TAIL_YAW/TAIL_CURL/BUSH the tail, GAIT how
     *  much the legs walk, FORE_X/HIND_X the legs' own angles when they do not, HIND_DROP the hind legs folded into a sit, PADDLE a dog
     *  paddle, ARCH the back arched, EARS the ears laid back, LIE how far over on its side, MUZZLE the nose lifted. */
    static void pose(RaccoonRenderState.State s,float strike,float t,float own,float[] out) {
        java.util.Arrays.fill(out,0);
        out[PIVOT_Z]=2.25F;
        switch(s) {
            case IDLE -> {}
            case WALK -> {out[GAIT]=1;out[HEAD]=.10F;out[PITCH]=.03F;out[TAIL]=.06F;}
            case RUN -> {out[GAIT]=1;out[HEAD]=.20F;out[PITCH]=.07F;out[ARCH]=.30F;out[TAIL_LIFT]=.30F;}
            case SWIM -> {out[PADDLE]=1;out[PITCH]=-.22F;out[HEAD]=-.30F;out[TAIL]=.45F;out[DROP]=1.5F;}
            case SNIFF -> {out[GAIT]=1;out[HEAD]=.85F;out[MUZZLE]=.15F;}
            case FEEL -> {
                // sits low at the lip, leaning over, hands down in turn; the head up and turned away
                out[PITCH]=.46F;out[DROP]=1.2F;out[HEAD]=-.95F;out[HEAD_YAW]=.55F+.12F*Mth.sin(t*Mth.TWO_PI/FEEL_PERIOD+own);
                out[HIND_X]=-1.45F;out[HIND_DROP]=2F;out[FORE_X]=-.5F+.18F*Mth.sin(t*Mth.TWO_PI/FEEL_PERIOD*2F);
                out[PIVOT_Z]=1.5F;out[TAIL]=-.45F;
            }
            case DOUSE -> {
                out[PITCH]=.46F;out[DROP]=1.2F;out[HEAD]=-.95F;out[HEAD_YAW]=.35F*Mth.sin(t*Mth.TWO_PI/DOUSE_PERIOD*.5F+own);
                out[HIND_X]=-1.45F;out[HIND_DROP]=2F;out[FORE_X]=-.5F+.18F*Mth.sin(t*Mth.TWO_PI/DOUSE_PERIOD*2F);
                out[PIVOT_Z]=1.5F;out[TAIL]=-.45F;
            }
            case STRIKE -> {
                float aim=MobAnimations.ease(Math.min(strike,.5F)*2F),grab=MobAnimations.ease(Math.max(0,strike-.5F)*2F);
                out[PITCH]=.20F+.25F*aim+.15F*grab;out[DROP]=1F*aim+.2F*grab;out[HEAD]=-.3F*aim+.1F*grab;out[TAIL]=-.2F*aim;
                out[HIND_X]=-.5F*aim;out[HIND_DROP]=.8F*aim;
                out[FORE_X]=Mth.lerp(grab,-1.35F*aim,-.25F);out[PIVOT_Z]=2F;
            }
            case EAT -> {
                out[PITCH]=-.95F;out[PIVOT_Z]=-1.5F;out[DROP]=-2.2F;out[HEAD]=.55F+.08F*Mth.sin(t*.55F+own);
                out[HIND_X]=-1.45F;out[HIND_DROP]=3.2F;out[FORE_X]=-1.65F+.06F*Mth.sin(t*.55F+own+1F);
                out[TAIL]=1.15F;
            }
            case ALERT -> {
                out[PITCH]=-1.12F;out[PIVOT_Z]=-1.3F;out[HEAD]=.95F+.1F*Mth.sin(t*.06F+own);out[HEAD_YAW]=.5F*Mth.sin(t*.037F+own*1.7F);
                out[FORE_X]=-.35F;out[TAIL]=1.55F;out[DROP]=-3F;
            }
            case HISS -> {
                out[PITCH]=.06F;out[DROP]=0F;out[HEAD]=.4F;out[ARCH]=.55F;out[BUSH]=1F;out[EARS]=1F;out[MUZZLE]=-.55F;
                out[FORE_X]=.15F;out[HIND_X]=-.15F;out[TAIL_LIFT]=.55F;out[FORE_SPLAY]=.25F;
            }
            case SLEEP -> {
                out[LIE]=1F;out[PITCH]=.1F;out[DROP]=.5F;out[HEAD]=-.4F;out[HEAD_YAW]=-1.6F;out[TAIL_YAW]=2.4F;
                out[HIND_X]=-1.3F;out[HIND_DROP]=1.6F;out[FORE_X]=-1.2F;out[EARS]=.6F;
            }
        }
    }

    private final float[] mix=new float[N],tmp=new float[N];

    @Override public void setupAnim(RaccoonRenderState st) {
        super.setupAnim(st);
        for(int i=0;i<all.length;i++) if(all[i]!=null) {var p=all[i];var q=rest[i];p.x=q[0];p.y=q[1];p.z=q[2];p.xRot=q[3];p.yRot=q[4];p.zRot=q[5];p.xScale=p.yScale=p.zScale=1;}
        root.x=root.y=root.z=0;root.xRot=root.yRot=root.zRot=0;
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        java.util.Arrays.fill(mix,0);
        var states=RaccoonRenderState.State.values();
        if(st.weight==null) {pose(st.state,st.strike,t,own,mix);}
        else for(int i=0;i<states.length;i++) {
            float w=st.weight[i];
            if(w<=.001F) continue;
            pose(states[i],st.strike,t,own,tmp);
            for(int k=0;k<N;k++) mix[k]+=tmp[k]*w;
        }
        float speed=Math.min(1,st.walkAnimationSpeed),drive=Gait.settle(speed);
        float gait=mix[GAIT]*drive,still=1-gait;
        float pos=st.walkAnimationPos;
        var cycle=Gait.Cycle.between(Mth.clamp((speed-.2F)/.15F,0,1),AMBLE,LOPE).scaled(kit?.6F:1F);
        float phase=pos/cycle.stride(),turn=Mth.TWO_PI;

        // ---- idle life: breath, ear flick, tail sway, a look, the hands fidgeting (periods in IDLE_PERIODS, all moved by the UUID)
        float idle=still*(1-c01(mix[LIE]))*(1-c01(mix[HIND_DROP]*.5F));   // a sitter has its own motion
        float slow=1-.55F*c01(mix[LIE]);                      // asleep it breathes slower than at rest
        float breath=MobAnimations.breathe(t*slow,Mth.TWO_PI/IDLE_PERIODS[0],own);
        float look=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[3]+own*1.9F);
        float fidget=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[4]+own*2.3F);

        // ---- the trunk swings as one about the haunch; the gait adds its sway and arch
        float pitch=mix[PITCH]+gait*.03F*Mth.sin(phase*turn*2F-.6F)+(speed>.3F?gait*.05F*Mth.sin(phase*turn):0)+idle*.012F*breath;
        float drop=mix[DROP]*u;
        for(var p:trunk) swing(p,24F,mix[PIVOT_Z]*u,pitch,drop);
        body.yRot+=gait*.05F*Mth.sin(phase*turn)+idle*.03F*look;
        if(hq!=null) hq.yRot+=-gait*.06F*Mth.sin(phase*turn-.8F);
        body.xRot-=mix[ARCH]*.3F+gait*.03F*Mth.sin(phase*turn*2F);
        if(hq!=null) {hq.xRot+=mix[ARCH]*.45F;hq.yScale=1+still*.015F*breath;}
        else body.yScale=1+still*.02F*breath;
        body.zScale=1+still*.012F*breath;

        // ---- the head: its own turn on the trunk, the bob twice a cycle, the look
        head.xRot+=mix[HEAD]+gait*.05F*Mth.sin(phase*turn*2F-1.1F)+idle*.05F*Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[3]*2F+own);
        head.yRot+=mix[HEAD_YAW]+idle*.30F*look-gait*.06F*Mth.sin(phase*turn);
        head.zRot+=idle*.05F*Mth.sin(t*.031F+own*3.1F)+gait*.04F*Mth.sin(phase*turn);
        muzzle.xRot+=mix[MUZZLE]+idle*.03F*breath;
        if(ruff!=null) {ruff.yRot+=idle*.04F*look;ruff.yScale=1+mix[BUSH]*.5F;ruff.xScale=1+mix[BUSH]*.25F;}
        float flick=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[1]+own*1.4F);
        float flickL=idle*Math.max(0,flick)*Math.max(0,flick)*.28F;
        earL.zRot+=flickL+mix[EARS]*.6F;earR.zRot+=-idle*Math.max(0,Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[1]*.7F+own*2.2F))*.18F-mix[EARS]*.6F;
        earL.xRot+=mix[EARS]*.35F;earR.xRot+=mix[EARS]*.35F;

        // ---- the tail: two links, the second a beat late
        float sway=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[2]+own*1.2F),swayLate=Mth.sin(MobAnimations.lag(t,4F)*Mth.TWO_PI/IDLE_PERIODS[2]+own*1.2F);
        float gs=Mth.sin(phase*turn),gsLate=Mth.sin(phase*turn-1.0F);
        tail1.xRot+=mix[TAIL]*1F-mix[TAIL_LIFT]+gait*.05F*Mth.sin(phase*turn*2F-1.4F)+idle*.04F*Mth.sin(t*.043F+own);
        tail1.yRot+=mix[TAIL_YAW]+idle*.16F*sway+gait*.18F*gs;
        tail2.yRot=mix[TAIL_CURL]*.9F+idle*.22F*swayLate+gait*.22F*gsLate;
        tail2.xRot=idle*.06F*Mth.sin(MobAnimations.lag(t,6F)*.043F+own)+gait*.06F*Mth.sin(phase*turn*2F-2.2F)+mix[TAIL_LIFT]*.15F;
        float bush=1+mix[BUSH]*.45F;
        tail1.xScale=tail1.yScale=tail2.xScale=tail2.yScale=bush;

        // ---- the legs: the walk where the pose walks, the pose's own angle where it does not
        float paddle=mix[PADDLE];
        float splay=mix[FORE_SPLAY];
        for(int i=0;i<4;i++) {
            boolean fore=i<2;
            var leg=i==0?foreL:i==1?foreR:i==2?hindL:hindR;
            float len=fore?foreLen:hindLen,side=i%2==0?1:-1;
            float walk=0,slideY=0,slideZ=0;
            if(gait>0) {
                Gait.path(foot,cycle.phase(pos,i,4),cycle.duty(),cycle.reach(),24F-leg.y-(fore?0:mix[HIND_DROP]*u),1.1F*u);
                Gait.solveOne(foot,len,0);
                walk=foot.upper;
                slideY=Mth.clamp(foot.slideY,-2F,1F);slideZ=foot.slideZ;
            }
            float own0=fore?mix[FORE_X]:mix[HIND_X];
            float pdl=paddle*(.85F*Mth.sin(t*.42F+(fore?0:Mth.PI)+(i%2)*Mth.PI*.5F+own));
            float fid=fore?idle*.05F*fidget*side:0;
            float angle=Mth.lerp(gait,own0+pdl+fid,walk);
            leg.xRot=angle;
            leg.y+=gait*slideY;leg.z+=gait*slideZ;      // a leg too long for the stance shortens into the body
            leg.zRot+=fore?splay*side*.5F:0;
            if(!fore) leg.y+=mix[HIND_DROP]*u;
        }
        // hands rubbing in DOUSE: the two forepaws go in turn (the pose fixes the mean, this opposes the pair)
        float dw=weightOf(st,RaccoonRenderState.State.DOUSE),fw=weightOf(st,RaccoonRenderState.State.FEEL);
        float turnHands=(dw+fw)*.15F*Mth.sin(t*Mth.TWO_PI/(dw>=fw?DOUSE_PERIOD:FEEL_PERIOD)*2F+own);
        foreL.xRot+=turnHands;foreR.xRot-=turnHands;

        // ---- lying on its side (SLEEP): the whole animal rolled about the ground under it
        float lie=c01(mix[LIE]);
        if(lie>0) {
            float phi=lie*Mth.HALF_PI;
            root.zRot=phi;root.x=24F*Mth.sin(phi);root.y=24F-24F*Mth.cos(phi)-4F*u*lie;
        }
    }

    private static float weightOf(RaccoonRenderState st,RaccoonRenderState.State s) {
        return st.weight==null?(st.state==s?1F:0F):st.weight[s.ordinal()];
    }

    /** Swings {@code p} about the point (y 24, z {@code hz}) by {@code th} (positive nose down), then sinks it {@code dy}. */
    private void swing(ModelPart p,float hy,float hz,float th,float dy) {
        var q=r(p);
        float ry=q[1]-hy,rz=q[2]-hz,c=Mth.cos(th),s=Mth.sin(th);
        p.y=hy+ry*c-rz*s+dy;
        p.z=hz+ry*s+rz*c;
        p.xRot=q[3]+th;
    }
}
