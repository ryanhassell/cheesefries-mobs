package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.MeshTransformer;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.fauna.RaccoonClimb;

import java.util.HashMap;

public final class RaccoonModel extends EntityModel<RaccoonRenderState> {
    public static final int TEX_W=64,TEX_H=32,KIT_TEX_W=64,KIT_TEX_H=32;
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
                     float px,float py,float pz,float rx,float ry,float rz,float grow) {
        P(String name,String parent,int u,int v,float x,float y,float z,int w,int h,int d,float px,float py,float pz,float rx,float ry,float rz) {
            this(name,parent,u,v,x,y,z,w,h,d,px,py,pz,rx,ry,rz,0F);
        }
    }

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
        new P("body","",0,0, -3.5F,-3F,-4.5F,7,6,9, 0F,18F,-1F, 0F,0F,0F),
        new P("neck","",0,15, -3F,-2.5F,-5F,6,5,6, 0F,18F,-4.5F, 0F,0F,0F),
        new P("head","neck",32,0, -3.5F,-3F,-5F,7,6,6, 0F,-.5F,-2.5F, 0F,0F,0F),
        new P("muzzle","head",32,12, -1.5F,-1F,-2F,3,2,2, 0F,1F,-4.75F, 0F,0F,0F),
        new P("ear_l","head",58,0, -1F,-1.5F,-.5F,2,2,1, 2.5F,-3F,-1.5F, 0F,0F,6F),
        new P("ear_r","head",58,3, -1F,-1.5F,-.5F,2,2,1, -2.5F,-3F,-1.5F, 0F,0F,-3F),
        new P("fore_l","",50,16, -1F,0F,-1F,2,4,2, 2.5F,20F,-3.5F, 0F,0F,0F),
        new P("fore_r","",24,23, -1F,0F,-1F,2,4,2, -2.5F,20F,-3.5F, 0F,0F,0F),
        new P("hind_l","",32,23, -1F,0F,-1F,2,4,2, 2.5F,20F,2F, 0F,0F,0F),
        new P("hind_r","",40,23, -1F,0F,-1F,2,4,2, -2.5F,20F,2F, 0F,0F,0F),
        new P("tail_1","",24,16, -1.5F,-1.5F,-1F,3,3,4, 0F,17.5F,3.5F, -25F,0F,0F),
        new P("tail_2","tail_1",38,16, -1.5F,-1.5F,-.5F,3,3,3, 0F,0F,2.5F, -15F,0F,0F,.2F)};

    public static LayerDefinition createBodyLayer() {return layer(ADULT,TEX_W,TEX_H);}
    public static LayerDefinition createKitLayer() {return layer(KIT,KIT_TEX_W,KIT_TEX_H).apply(MeshTransformer.scaling(.5F));}

    private static LayerDefinition layer(P[] rows,int tw,int th) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        for(P r:rows) {
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v()).addBox(r.x(),r.y(),r.z(),r.w(),r.h(),r.d(),new CubeDeformation(r.grow()));
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),r.py(),r.pz(),(float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
        }
        mesh.getRoot().addOrReplaceChild("grip",CubeListBuilder.create(),PartPose.ZERO);
        return LayerDefinition.create(mesh,tw,th);
    }

    private final ModelPart root,body,hq,neck,head,muzzle,earL,earR,ruff,foreL,foreR,hindL,hindR,tail1,tail2,grip;
    /** The units of this rig against the adult's (the kit's translations are smaller). */
    private final float u;
    private final boolean kit;
    private final float[][] rest;
    private final ModelPart[] trunk,all;
    private final Gait.Foot foot=new Gait.Foot();
    private final float foreLen,hindLen;

    public RaccoonModel(ModelPart root) {
        super(root);
        this.root=root;
        body=root.getChild("body");neck=root.hasChild("neck")?root.getChild("neck"):null;
        head=(neck==null?root:neck).getChild("head");muzzle=head.getChild("muzzle");
        earL=head.getChild("ear_l");earR=head.getChild("ear_r");
        foreL=root.getChild("fore_l");foreR=root.getChild("fore_r");hindL=root.getChild("hind_l");hindR=root.getChild("hind_r");
        grip=root.getChild("grip");
        tail1=root.getChild("tail_1");tail2=tail1.getChild("tail_2");
        kit=neck!=null;
        hq=kit?null:root.getChild("hindquarter");
        ruff=kit?null:head.getChild("cheek_ruff");
        u=kit?1.1F:1F;
        foreLen=kit?4:3;hindLen=4;
        trunk=kit?new ModelPart[] {body,neck,tail1,foreL,foreR}:new ModelPart[] {body,hq,head,tail1,foreL,foreR};
        all=new ModelPart[] {body,head,foreL,foreR,hindL,hindR,tail1,tail2,hq,earL,earR,muzzle,ruff,neck};
        rest=new float[all.length][];
        for(int i=0;i<all.length;i++) if(all[i]!=null) {var p=all[i];rest[i]=new float[] {p.x,p.y,p.z,p.xRot,p.yRot,p.zRot};}
    }

    public boolean isKit() {return kit;}
    private float[] r(ModelPart p) {for(int i=0;i<all.length;i++) if(all[i]==p) return rest[i];throw new IllegalArgumentException();}

    /** The chain from the root to the part the jaws hang from: the muzzle (the point of the jaws is in it). */
    public ModelPart[] toMouth() {return kit?new ModelPart[] {root,neck,head,muzzle}:new ModelPart[] {head,muzzle};}
    /** A motion-only joint between the two palms, in the same space as the forelegs. */
    public ModelPart[] toHands() {return kit?new ModelPart[] {root,grip}:new ModelPart[] {grip};}
    /** Whether the item is carried in the hands this frame (DOUSE and EAT), not in the jaws. */
    public static boolean inHands(RaccoonRenderState s) {
        if(s.weight==null) return s.state==RaccoonRenderState.State.DOUSE||s.state==RaccoonRenderState.State.EAT;
        return s.weight[RaccoonRenderState.State.DOUSE.ordinal()]+s.weight[RaccoonRenderState.State.EAT.ordinal()]>.5F;
    }

    // ------------------------------------------------------------------------------------------------------ the poses
    static float c01(float v) {return Math.clamp(v,0,1);}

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
                // Rest on the belly with the chin over folded paws and the tail around the flank.
                out[LIE]=1F;out[DROP]=2F;out[HEAD]=-.15F;out[HEAD_YAW]=.55F;
                out[TAIL]=.2F;out[TAIL_YAW]=1.57F;out[TAIL_CURL]=1.15F;
                out[HIND_X]=-1.45F;out[HIND_DROP]=2.3F;out[FORE_X]=-1.5F;out[EARS]=.6F;
            }
        }
    }

    private final float[] mix=new float[N],tmp=new float[N];

    @Override public void setupAnim(RaccoonRenderState st) {
        super.setupAnim(st);
        for(int i=0;i<all.length;i++) if(all[i]!=null) {var p=all[i];var q=rest[i];p.x=q[0];p.y=q[1];p.z=q[2];p.xRot=q[3];p.yRot=q[4];p.zRot=q[5];p.xScale=p.yScale=p.zScale=1;}
        root.resetPose(); // keep the kit on the ground at half scale
        if(!kit&&st.climb>=0) {
            // Ground is a full block top. Recover it from the expected height and use interpolated
            // movement for the lean, even when position packets trail the shared turn clock.
            double floor=Math.rint(st.y-RaccoonClimb.height(st.climb));
            climb(st.climb,st.barkGap*16,(float)(st.y-floor));
            return;
        }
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
        var cycle=Gait.Cycle.between(Math.clamp((speed-.2F)/.15F,0,1),AMBLE,LOPE).scaled(kit?.6F:1F);
        float phase=pos/cycle.stride(),turn=Mth.TWO_PI;

        // ---- idle life: breath, ear flick, tail sway, a look, the hands fidgeting (periods in IDLE_PERIODS, all moved by the UUID)
        float idle=still*(1-c01(mix[LIE]))*(1-c01(mix[HIND_DROP]*.5F));   // a sitter has its own motion
        float slow=1-.55F*c01(mix[LIE]);                      // asleep it breathes slower than at rest
        float breath=MobAnimations.breathe(t*slow,Mth.TWO_PI/IDLE_PERIODS[0],own);
        float look=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[3]+own*1.9F);
        float fidget=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[4]+own*2.3F);

        // ---- the trunk swings as one about the haunch; the gait adds its sway and arch
        float pitch=mix[PITCH]+gait*.03F*Mth.sin(phase*turn*2F-.6F)+(speed>.3F?gait*.05F*Mth.sin(phase*turn):0)+idle*.012F*breath;
        float eat=weightOf(st,RaccoonRenderState.State.EAT),alert=weightOf(st,RaccoonRenderState.State.ALERT);
        // The adult's separate haunch swings below its torso when sitting upright.
        float drop=mix[DROP]*u+(kit?.8F*mix[LIE]:-.70F*eat-.47F*alert);
        for(var p:trunk) swing(p,24F,mix[PIVOT_Z]*u,pitch,drop);
        body.yRot+=gait*.05F*Mth.sin(phase*turn)+idle*.03F*look;
        if(hq!=null) hq.yRot+=-gait*.06F*Mth.sin(phase*turn-.8F);
        body.xRot-=mix[ARCH]*.3F+gait*.03F*Mth.sin(phase*turn*2F);
        if(hq!=null) {hq.xRot+=mix[ARCH]*.45F;hq.yScale=1+still*.015F*breath;}
        else body.yScale=1+still*.02F*breath;
        body.zScale=1+still*.012F*breath;

        // ---- the head: its own turn on the trunk, the bob twice a cycle, the look
        float nod=mix[HEAD]+gait*.05F*Mth.sin(phase*turn*2F-1.1F)+idle*.05F*Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[3]*2F+own);
        float lookYaw=mix[HEAD_YAW]+idle*.30F*look-gait*.06F*Mth.sin(phase*turn);
        // The kit has a second pivot. Split its turn across the two joints.
        if(kit) {
            nod+=.27F*eat;
            neck.xRot+=.4F*nod;
            neck.yRot+=.4F*lookYaw;
            nod*=.6F;
            lookYaw*=.6F;
        }
        head.xRot+=nod;
        head.yRot+=lookYaw;
        head.zRot+=idle*.05F*Mth.sin(t*.031F+own*3.1F)+gait*.04F*Mth.sin(phase*turn);
        muzzle.xRot+=mix[MUZZLE]+idle*.03F*breath;
        // The adult muzzle lifts around the head origin. Keep a point a quarter
        // down its rear edge (y=.75, z=-2) seated on the face as it tilts up.
        if(!kit&&muzzle.xRot<0)
            muzzle.z+=Math.max(0F,2F*(Mth.cos(muzzle.xRot)-1F)-.75F*Mth.sin(muzzle.xRot));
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
        if(kit) {
            // Include the kit's extra fur around the tail tip.
            tail1.y-=.88F*eat+.32F*alert;
            tail1.xRot+=.24F*mix[LIE];
            tail2.xRot+=.26F*mix[LIE];
        }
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
                Gait.path(foot,cycle.phase(pos,i,4),cycle.duty(),cycle.reach()*(kit?2F:1F),24F-leg.y-(fore?0:mix[HIND_DROP]*u),1.1F*u);
                Gait.solveOne(foot,len,0);
                walk=foot.upper;
                slideY=Math.clamp(foot.slideY,-2F,1F);slideZ=foot.slideZ;
            }
            float own0=fore?mix[FORE_X]:mix[HIND_X];
            float pdl=paddle*(.85F*Mth.sin(t*.42F+(fore?0:Mth.PI)+(i%2)*Mth.PI*.5F+own));
            float fid=fore?idle*.05F*fidget*side:0;
            float angle=Mth.lerp(gait,own0+pdl+fid,walk);
            leg.xRot=angle;
            leg.y+=gait*slideY;leg.z+=gait*slideZ;      // a leg too long for the stance shortens into the body
            leg.zRot+=fore?splay*side*.5F:0;
            if(!fore) leg.y+=mix[HIND_DROP]*u;
            // Folding a paw rotates its front corner down before the sole comes up. Both rigs
            // have one unit of depth either side of the pivot. Leave reaching into water free.
            float fold=fore?mix[LIE]:mix[HIND_DROP];
            if(fold>0) {
                float bottom=leg.y+len*Mth.cos(angle)+Math.abs(Mth.sin(angle));
                leg.y-=Math.clamp(bottom-24F,0F,4F*fold);
            }
        }
        // hands rubbing in DOUSE: the two forepaws go in turn (the pose fixes the mean, this opposes the pair)
        float dw=weightOf(st,RaccoonRenderState.State.DOUSE),fw=weightOf(st,RaccoonRenderState.State.FEEL);
        float turnHands=(dw+fw)*.15F*Mth.sin(t*Mth.TWO_PI/(dw>=fw?DOUSE_PERIOD:FEEL_PERIOD)*2F+own);
        foreL.xRot+=turnHands;foreR.xRot-=turnHands;
        // Close the paws before the layer transfers the item from the mouth. A sitting kit
        // reaches forward under its longer muzzle and bows to meet the food.
        float close=c01((dw+eat)*2F);
        if(close>0) {
            foreL.x=Mth.lerp(close,foreL.x,kit?1.06F:.54F);
            foreR.x=-foreL.x;
            foreL.xRot-=.15F*eat;
            foreR.xRot-=.15F*eat;
            foreL.z-=(kit?1.25F:.60F)*eat;
            foreR.z-=(kit?1.25F:.60F)*eat;
            if(kit) {
                foreL.y-=.3F*eat;
                foreR.y-=.3F*eat;
                foreL.yScale=foreR.yScale=1+.2F*eat;
            }
            // Follow both tips as the paws rub in opposite directions. Keep the food upright.
            float half=foreLen*foreL.yScale*.5F;
            grip.x=0;
            grip.y=(foreL.y+foreR.y)*.5F+half*(Mth.cos(foreL.xRot)+Mth.cos(foreR.xRot))-.50F*eat;
            grip.z=(foreL.z+foreR.z)*.5F+half*(Mth.sin(foreL.xRot)+Mth.sin(foreR.xRot))-(kit?.75F*eat:0);
        }
    }

    private static float ease(float t) {
        float u=c01(t);
        return u*u*(3-2*u);
    }
    private void climb(float t,float gap,float height) {
        // Pivot around the barrel. At the end of the half-turn the facing flips, so the same
        // head-down pose can unwind onto all four paws facing away from the tree.
        boolean up=t<RaccoonClimb.TURN;
        float side=up?-1:1;
        float lean=ease(height/(float)RaccoonClimb.height(12));
        float tilt=side*lean*Mth.HALF_PI;
        float turn=up?Mth.PI*ease((t-18)/14):0;
        float c=Mth.cos(tilt);
        root.xRot=tilt;root.zRot=turn;
        root.x=20*c*Mth.sin(turn);
        root.y=20-20*c*Mth.cos(turn);
        root.z=side*lean*Math.max(0,gap-4-3*c)-20*Mth.sin(tilt);
        float step=lean*Mth.sin(t*Mth.TWO_PI/10);
        gripBark(foreL,3,step);gripBark(hindR,4,step);
        gripBark(foreR,3,-step);gripBark(hindL,4,-step);
        head.xRot-=lean*.15F;
        tail1.xRot+=lean*.85F;
        tail2.xRot+=lean*.28F;
    }
    private static void gripBark(ModelPart paw,float length,float step) {
        float reach=step*.32F;
        paw.xRot=reach;
        paw.y=24-length*Mth.cos(reach)-Math.abs(Mth.sin(reach))-.42F*Math.max(0,step);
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
