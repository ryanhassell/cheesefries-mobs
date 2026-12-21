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
import org.realisticworldgen.fabric.fauna.AntlerYear.Stage;
import org.realisticworldgen.fabric.mob.ClashGoal;

import java.util.HashMap;

public final class RedDeerModel extends EntityModel<RedDeerRenderState> {
    public static final int TEX_W=128,TEX_H=64,CALF_TEX_W=64,CALF_TEX_H=32;

    private record P(String name,String parent,int u,int v,float x,float y,float z,int w,int h,int d,float px,float py,float pz,float rx,float ry,float rz) {}

    private static final P[] ADULT={
        new P("body","",0,0, -3.5F,-4.5F,-10F,7,9,20, 0F,8.5F,0F, 0F,0F,0F),
        new P("neck","body",54,0, -2.5F,-10F,-2.5F,5,10,5, 0F,-1.5F,-8F, 40F,0F,0F),
        new P("mane","neck",90,13, -2F,0F,-1F,4,7,2, 0F,-8F,-2.4F, -25F,0F,0F),
        new P("head","neck",74,0, -2F,-2F,-9F,4,4,9, 0F,-10F,0F, -20F,0F,0F),
        new P("jaw","head",100,0, -1.5F,0F,-7F,3,2,7, 0F,2F,-1F, -18F,0F,0F),
        new P("ear_l","head",74,13, -1.5F,-4F,-0.5F,3,4,1, 2.4F,-1.5F,-1F, 0F,20F,55F),
        new P("ear_r","head",82,13, -1.5F,-4F,-0.5F,3,4,1, -2.4F,-1.5F,-1F, 0F,-20F,-55F),
        new P("antler_l","head",74,22, 0F,-14F,-3.5F,0,14,10, 1.5F,-2F,-3F, -30F,25F,12F),
        new P("antler_r","head",94,22, 0F,-14F,-3.5F,0,14,10, -1.5F,-2F,-3F, -30F,-25F,-12F),
        new P("leg_fl","",0,29, -1.5F,0F,-1.5F,3,13,3, 2F,11F,-7F, 0F,0F,0F),
        new P("leg_fr","",12,29, -1.5F,0F,-1.5F,3,13,3, -2F,11F,-7F, 0F,0F,0F),
        new P("hind_thigh_l","",24,29, -2F,0F,-2F,4,7,4, 2F,11.15F,7F, -12F,0F,0F),
        new P("hind_thigh_r","",40,29, -2F,0F,-2F,4,7,4, -2F,11.15F,7F, -12F,0F,0F),
        new P("hind_cannon_l","hind_thigh_l",56,29, -1F,0F,-1.5F,2,7,3, 0F,6F,0F, 17F,0F,0F),
        new P("hind_cannon_r","hind_thigh_r",56,40, -1F,0F,-1.5F,2,7,3, 0F,6F,0F, 17F,0F,0F),
        new P("tail","",102,13, -1.5F,0F,-0.5F,3,2,1, 0F,5F,10.5F, 10F,0F,0F)};

    private static final P[] CALF={
        new P("body","",0,0, -2.5F,-2.5F,-5F,5,5,10, 0F,16.5F,0F, 0F,0F,0F),
        new P("neck","body",50,0, -1.5F,-4F,-1.5F,3,4,3, 0F,-1.5F,-4F, 40F,0F,0F),
        new P("head","neck",30,0, -2F,-2F,-6F,4,4,6, 0F,-4F,0F, -28F,0F,0F),
        new P("ear_l","head",30,10, -1.5F,-3F,-0.5F,3,3,1, 2F,-1.5F,-0.5F, 0F,20F,55F),
        new P("ear_r","head",38,10, -1.5F,-3F,-0.5F,3,3,1, -2F,-1.5F,-0.5F, 0F,-20F,-55F),
        new P("leg_fl","",0,15, -1F,0F,-1F,2,6,2, 1.5F,18F,-3.5F, 0F,0F,0F),
        new P("leg_fr","",8,15, -1F,0F,-1F,2,6,2, -1.5F,18F,-3.5F, 0F,0F,0F),
        new P("hind_thigh_l","",16,15, -1.5F,0F,-1.5F,3,4,3, 1.5F,18F,3.5F, -12F,0F,0F),
        new P("hind_thigh_r","",28,15, -1.5F,0F,-1.5F,3,4,3, -1.5F,18F,3.5F, -12F,0F,0F),
        new P("hind_cannon_l","hind_thigh_l",40,15, -1F,0F,-1F,2,3,2, 0F,3F,0F, 17F,0F,0F),
        new P("hind_cannon_r","hind_thigh_r",48,15, -1F,0F,-1F,2,3,2, 0F,3F,0F, 17F,0F,0F),
        new P("tail","",56,15, -1F,0F,-0.5F,2,2,1, 0F,15F,5.2F, 10F,0F,0F)};

    /** The part names of each layer, the pick's, for the tests. */
    public static java.util.List<String> adultParts() {return java.util.Arrays.stream(ADULT).map(P::name).toList();}
    public static java.util.List<String> calfParts() {return java.util.Arrays.stream(CALF).map(P::name).toList();}

    public static LayerDefinition createBodyLayer() {return layer(ADULT,TEX_W,TEX_H);}
    public static LayerDefinition createCalfLayer() {return layer(CALF,CALF_TEX_W,CALF_TEX_H);}

    private static LayerDefinition layer(P[] rows,int texW,int texH) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        for(P r:rows) {
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v()).addBox(r.x(),r.y(),r.z(),r.w(),r.h(),r.d());
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),r.py(),r.pz(),(float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
        }
        return LayerDefinition.create(mesh,texW,texH);
    }

    // ------------------------------------------------------------------------------------------------------ the gaits

    /** Ground per cycle in the ADULT's model units over a hip height of 13 (FAUNA-STANDARD 7 A3: walk 1.1 to 1.6, trot 1.9 to 2.8, gallop 3.0 to 4.5
     *  hip heights): 1.38, 2.31 and 3.62. The duties are the library's (walk .65, trot .48, gallop .33); the gallop is the deer's rotary one. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,18F),
            TROT=new Gait.Cycle(Gait.Pattern.TROT,Gait.TROT_DUTY,30F),
            GALLOP=new Gait.Cycle(Gait.Pattern.ROTARY,Gait.GALLOP_DUTY,47F);
    /** The leg lengths the gaits were declared over: the adult's fore leg, and the calf's (its own rig). */
    public static final float FORE_LEN=13F,CALF_FORE_LEN=6F;

    /** The cycle of gait {@code g} (0 walk, 1 trot, 2 gallop) for the adult, or for the calf: the same gait over its shorter legs. The
     *  calf's walk position runs three times as fast (vanilla's positionScale), which {@link #setupAnim} divides out, so this is its true
     *  ground per cycle. */
    public static Gait.Cycle cycle(int g,boolean calf) {
        var c=g>=2?GALLOP:g==1?TROT:WALK;
        return calf?c.scaled(CALF_FORE_LEN/FORE_LEN):c;
    }

    /** The idle channels' periods in ticks: a breath, an ear flick, a tail drift, a glance, the cud (bursts of chewing). Their least common
     *  multiple is far over 400, and the UUID's individual shifts the phase of every one. */
    public static final int[] IDLE_PERIODS={76,130,90,170,230};
    /** The tick length of a cast's toss (RedDeer.CAST_TICKS): the loop the toss runs when the server gives no phase. */
    public static final int CAST_LOOP=20;

    // ------------------------------------------------------------------------------------------------------ the poses
    private static final int PITCH=0,DROP=1,NECK=2,HEAD=3,YAW=4,TILT=5,JAW=6,EARF=7,TAIL=8,GAIT=9,STAMP=10,LIE=11,PADDLE=12,CHEW=13,N=14;

    static float c01(float v) {return Math.clamp(v,0,1);}
    private static float tossCurve(float tp) {return Mth.sin(Mth.PI*c01(tp));}

    /** One state's pose, in {@code out}: PITCH the body's nose-down turn, DROP its sink (adult units), NECK and HEAD the angles added to the
     *  rest rake (positive lowers the head), YAW and TILT the head's turn and roll, JAW the opening added, EARF the ears forward (negative:
     *  laid back), TAIL (negative lifts it), GAIT how much the legs walk, STAMP a fore-foot stamp, LIE the folded legs, PADDLE the swimming
     *  legs, CHEW the cud. Rest rake: the neck 40 degrees off the vertical, the head 20 degrees nose-down, so a head at neck+head = 60 is
     *  pointing 60 down. */
    static void pose(RedDeerRenderState.State s,ClashGoal.Beat beat,float phase,float t,float own,boolean calf,float[] o) {
        java.util.Arrays.fill(o,0);
        switch(s) {
            case IDLE -> {}
            case WALK -> {o[GAIT]=1;o[HEAD]=.10F;}
            case TROT -> {o[GAIT]=1;o[NECK]=-.06F;o[HEAD]=.05F;o[TAIL]=-.12F;}
            case GALLOP -> {o[GAIT]=1;o[NECK]=.30F;o[HEAD]=.12F;o[TAIL]=-.38F;o[EARF]=-.6F;}
            case SWIM -> {o[PADDLE]=1;o[PITCH]=-.06F;o[DROP]=.5F;o[NECK]=-.20F;o[HEAD]=-.14F;o[TAIL]=.30F;o[EARF]=-.3F;o[CHEW]=0;}
            case LICK -> {
                if(!calf) {o[PITCH]=.13F;o[DROP]=.8F;o[CHEW]=.5F;}
            }
            case GRAZE -> {
                // the bite: the head down, then a tearing lift (.55 to .9 of the phase) and the chew
                float tear=Mth.sin(Mth.PI*c01((phase-.55F)/.35F));
                o[GAIT]=1;o[PITCH]=.13F;o[DROP]=.8F;o[NECK]=1.38F-.22F*tear;o[HEAD]=-.40F+.26F*tear;o[CHEW]=1;o[TAIL]=.05F;
            }
            case ALERT -> {
                float q=t/72F+own/Mth.TWO_PI;q-=Mth.floor(q);
                o[GAIT]=1;o[NECK]=-.15F;o[HEAD]=-.20F;o[EARF]=1F;o[TAIL]=-.18F;
                o[YAW]=.38F*Mth.sin(t*Mth.TWO_PI/150F+own*1.7F);
                o[STAMP]=q<.16F?Mth.sin(q/.16F*Mth.PI):0F;
            }
            case LIE -> {
                o[LIE]=1;o[DROP]=10.5F;o[CHEW]=1;o[EARF]=-.2F;
                if(calf) {o[NECK]=1.0F;o[HEAD]=-1.03F;o[TAIL]=.15F;}
                else {o[NECK]=-.22F;o[HEAD]=.16F;o[TAIL]=.1F;}
            }
            case ROAR -> {
                // the stag's bellow: the neck stretched forward, the head thrown up, the jaw wide, held through the middle of the phase
                float e=MobAnimations.ease(phase/.15F)*(1F-MobAnimations.ease((phase-.85F)/.15F));
                o[NECK]=.52F*e;o[HEAD]=-1.30F*e;o[JAW]=.60F*e+.04F*e*Mth.sin(t*1.3F);
                o[TAIL]=-.25F*e;o[EARF]=-.4F*e;o[GAIT]=1;
            }
            case CLASH -> {
                var b=beat==null?ClashGoal.Beat.BACKING:beat;
                switch(b) {
                    case BACKING -> {o[GAIT]=1;o[NECK]=.22F;o[HEAD]=.30F;o[EARF]=-.7F;o[TAIL]=-.1F;}
                    case REARING -> {
                        // deer do not rear to clash: a braced, head-low crouch, the haunches gathered, trembling with the held push
                        o[PITCH]=.10F;o[DROP]=1.5F;o[NECK]=.40F;o[HEAD]=.30F+.02F*Mth.sin(t*1.9F);o[EARF]=-.8F;o[TAIL]=-.2F;o[GAIT]=1;
                    }
                    case CHARGING -> {o[GAIT]=1;o[PITCH]=.08F;o[NECK]=.42F;o[HEAD]=.38F;o[EARF]=-.9F;o[TAIL]=-.3F;}
                    case STRUCK -> {
                        o[PITCH]=.12F;o[DROP]=1.2F;o[NECK]=.50F;o[HEAD]=.42F+.05F*Mth.sin(t*2.1F);
                        o[YAW]=.12F*Mth.sin(t*1.7F);o[EARF]=-.9F;o[TAIL]=-.2F;
                    }
                }
            }
            case CAST -> {
                // the toss: the head thrown up and back at the peak (the middle of the phase, where the plane leaves) and brought down shaking
                float tp=phase>0F?phase:(t%CAST_LOOP)/CAST_LOOP;
                float c=tossCurve(tp);
                o[GAIT]=1;o[NECK]=-.14F*c;o[HEAD]=-.62F*c;o[YAW]=.40F*Mth.sin(tp*Mth.TWO_PI*2F)*c;o[TILT]=.18F*c;o[EARF]=-.5F*c;
            }
        }
    }

    private final ModelPart root,body,neck,head,jaw,tail,legFl,legFr,thighL,thighR,cannonL,cannonR,earL,earR,mane,antlerL,antlerR;
    private final ModelPart[] all;
    private final float[][] rest;
    private final boolean calf;
    private final float u,foreLen,hindUpper,hindLower,wheel,hindBack0,hindSlack;
    private final Gait.Foot foot=new Gait.Foot();
    private final float[] mix=new float[N],tmp=new float[N];

    public RedDeerModel(ModelPart root) {
        super(root);
        this.root=root;
        body=root.getChild("body");
        neck=body.getChild("neck");
        head=neck.getChild("head");
        tail=root.getChild("tail");
        legFl=root.getChild("leg_fl");
        legFr=root.getChild("leg_fr");
        thighL=root.getChild("hind_thigh_l");
        thighR=root.getChild("hind_thigh_r");
        cannonL=thighL.getChild("hind_cannon_l");
        cannonR=thighR.getChild("hind_cannon_r");
        earL=head.getChild("ear_l");
        earR=head.getChild("ear_r");
        jaw=head.hasChild("jaw")?head.getChild("jaw"):null;
        mane=neck.hasChild("mane")?neck.getChild("mane"):null;
        antlerL=head.hasChild("antler_l")?head.getChild("antler_l"):null;
        antlerR=head.hasChild("antler_r")?head.getChild("antler_r"):null;
        calf=jaw==null;
        foreLen=calf?CALF_FORE_LEN:FORE_LEN;
        u=foreLen/FORE_LEN;
        hindUpper=cannonL.y;
        hindLower=calf?3F:7F;
        wheel=thighL.z-legFl.z;
        hindBack0=hindUpper*Mth.sin(thighL.xRot)+hindLower*Mth.sin(thighL.xRot+cannonL.xRot);
        // the baked hind leg's sole sits on the floor to within a hair; the hair is carried so a standstill is exactly the baked pose
        hindSlack=(Gait.GROUND-thighL.y)-(hindUpper*Mth.cos(thighL.xRot)+hindLower*Mth.cos(thighL.xRot+cannonL.xRot));
        all=new ModelPart[] {body,neck,head,jaw,tail,legFl,legFr,thighL,thighR,cannonL,cannonR,earL,earR,mane};
        rest=new float[all.length][];
        for(int i=0;i<all.length;i++) if(all[i]!=null) {var p=all[i];rest[i]=new float[] {p.x,p.y,p.z,p.xRot,p.yRot,p.zRot};}
    }

    /** Whether this is the calf's rig (no jaw, no rack, no mane). */
    public boolean isCalf() {return calf;}
    private float[] r(ModelPart p) {for(int i=0;i<all.length;i++) if(all[i]==p) return rest[i];throw new IllegalArgumentException();}

    /** Which of the two antler planes are drawn: the stag's, by the rack stage. CAST and BUD-less heads draw none; HALF draws only the one that
     *  has not fallen ({@code halfSide} true: the left has fallen). A hind or a calf draws none. */
    public static boolean[] planesShown(boolean stag,Stage rack,boolean halfSide) {
        if(!stag||rack==null||rack==Stage.CAST) return new boolean[]{false,false};
        if(rack==Stage.HALF) return new boolean[]{!halfSide,halfSide};
        return new boolean[]{true,true};
    }

    /** The mane plane's rule: a stag in the winter coat (a hind and a calf have none, and a summer stag has shed it). */
    public static boolean maneShown(boolean stag,RedDeerRenderState.Coat coat) {return stag&&coat==RedDeerRenderState.Coat.WINTER;}

    private static float weightOf(RedDeerRenderState st,RedDeerRenderState.State s) {
        return st.weight==null?(st.state==s?1F:0F):st.weight[s.ordinal()];
    }

    /** The body's nose-down turn the feet imply at walk position {@code pos}, in radians, kept small. */
    private float spine(Gait.Cycle c,float pos) {
        // the fore and hind legs' loading, plus the body's own rise and fall over the feet (a trot's diagonals load both ends alike and pitch nothing)
        float lift=Gait.sink(c,pos,4,foreLen)/foreLen*.35F;
        return Math.clamp((float)Math.atan(Gait.pitch(c,pos,4,foreLen)/wheel)+lift,-.14F,.14F);
    }

    @Override public void setupAnim(RedDeerRenderState st) {
        super.setupAnim(st);
        for(int i=0;i<all.length;i++) if(all[i]!=null) {var p=all[i];var q=rest[i];p.x=q[0];p.y=q[1];p.z=q[2];p.xRot=q[3];p.yRot=q[4];p.zRot=q[5];p.xScale=p.yScale=p.zScale=1;}
        boolean stag=!st.isBaby&&st.sex==RedDeerRenderState.Sex.STAG;
        if(mane!=null) mane.visible=maneShown(stag,st.coat);
        var planes=planesShown(stag,st.rack,st.halfSide);
        if(antlerL!=null) antlerL.visible=planes[0];
        if(antlerR!=null) antlerR.visible=planes[1];

        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        // ---- the pose: the weighted mix of every state that has weight
        java.util.Arrays.fill(mix,0);
        var states=RedDeerRenderState.State.values();
        if(st.weight==null) pose(st.state,st.beat,st.phase,t,own,calf,mix);
        else for(int i=0;i<states.length;i++) {
            float w=st.weight[i];
            if(w<=.001F) continue;
            pose(states[i],st.beat,st.phase,t,own,calf,tmp);
            for(int k=0;k<N;k++) mix[k]+=tmp[k]*w;
        }
        float speed=Math.min(1F,st.walkAnimationSpeed),drive=Gait.settle(speed);
        float gaitW=c01(mix[GAIT])*drive,still=1F-gaitW;
        float lieW=c01(mix[LIE]),padW=c01(mix[PADDLE]),freeW=c01(lieW+padW);
        // The hind is this rig at SCALE .88 (the entity's attribute turns the render state's scale): its feet must travel 1/.88 as far in the
        // model for the same ground, and its walk position is read in the same units, so a hind's feet plant like the stag's.
        float sc=calf||st.scale<.05F?1F:st.scale;
        float lick=calf?0F:weightOf(st,RedDeerRenderState.State.LICK);
        if(lick>0) {
            // Keep the muzzle pitched 1.4 radians. With the body tipped .13 the nose would sit
            // 5.94 model pixels above ground for a horizontal neck. The neck is ten pixels long.
            float top=(st.saltHeight+.003F+.014F*(1+Mth.cos(t*Mth.TWO_PI/16+own)))/sc;
            float angle=(float)Math.acos(Math.clamp(-.59413F+1.6F*top,-1F,1F));
            mix[NECK]+=lick*(angle-.13F-40*Mth.DEG_TO_RAD);
            mix[HEAD]+=lick*(1.4F-angle+20*Mth.DEG_TO_RAD);
        }
        var cyc=cycle(st.gait,calf).scaled(1F/sc);
        // a calf's position runs three times as fast as an adult's for the same ground (vanilla's positionScale)
        float pos=(calf?st.walkAnimationPos/3F:st.walkAnimationPos)/sc;
        float phase=pos/cyc.stride(),turn=Mth.TWO_PI;

        // ---- idle life: the periods in IDLE_PERIODS, every one shifted by the UUID
        float idleW=weightOf(st,RedDeerRenderState.State.IDLE)+.6F*weightOf(st,RedDeerRenderState.State.ALERT)+.5F*weightOf(st,RedDeerRenderState.State.LIE)
                +.5F*weightOf(st,RedDeerRenderState.State.GRAZE);
        float idle=still*c01(idleW)*(calf?1F-lieW:1F);
        float breath=(1F-lick)*MobAnimations.breathe(t*(1F-.3F*lieW),turn/IDLE_PERIODS[0],own);
        float look=Mth.sin(t*turn/IDLE_PERIODS[3]+own*1.9F);
        float burst=c01((Mth.sin(t*turn/IDLE_PERIODS[4]+own*2.7F)-.1F)*3F);
        float chew=Math.max(c01(mix[CHEW]),idle*burst);

        // ---- the body: pitch and sink from the feet (the spine answers the legs), hips carried with it
        float gp=gaitW>0?spine(cyc,pos):0F,sk=gaitW>0?Gait.sink(cyc,pos,4,foreLen):0F;
        float pitch=mix[PITCH]+gaitW*gp;
        float sink=mix[DROP]*u+gaitW*sk;
        var b0=r(body);
        float c=Mth.cos(pitch),s=Mth.sin(pitch);
        body.y=b0[1]+sink;body.xRot=b0[3]+pitch;
        body.yRot=gaitW*.035F*Mth.sin(phase*turn)+idle*.02F*look;
        body.yScale=1F+still*.012F*breath;body.zScale=1F+still*.01F*breath;
        // ---- the neck and head: the pose, the bob twice a cycle a beat behind the shoulders, the glance
        float bobN=gaitW*bobGain(st.gait)*.7F*spine(cyc,Gait.lagPos(pos,cyc,.05F));
        float bobH=gaitW*bobGain(st.gait)*spine(cyc,Gait.lagPos(pos,cyc,.10F));
        neck.xRot+=mix[NECK]+bobN+idle*.025F*breath;
        head.xRot+=mix[HEAD]+bobH+idle*.05F*Mth.sin(t*turn/IDLE_PERIODS[3]*2F+own);
        head.yRot+=mix[YAW]+idle*.30F*look-gaitW*.05F*Mth.sin(phase*turn-.6F);
        head.zRot+=mix[TILT]+idle*.05F*Mth.sin(t*.031F+own*3.1F);
        // the head's pivot is the middle of the neck's end, so as the head turns toward a right angle to the neck one rear corner of its box comes off
        // the neck's end plane and a 1 px slit of daylight shows across the nape or the throat (the roar). The pivot sinks into the neck along its axis,
        // in proportion to how far past HEAD_SINK_FROM the head has turned up: both rear corners stay buried, and no pose below it moves at all.
        head.y+=headSink(head.xRot);
        if(jaw!=null) {
            jaw.xRot+=mix[JAW]+chew*(.045F+.06F*Mth.sin(t*turn/14F+own));
            // the hinge rides up into the head as the jaw opens, so the jaw's rear stays buried in the skull and the mouth is a wedge that starts
            // inside the head (a hinge left on the head's bottom face showed daylight along its whole length); a closed or chewing mouth is untouched
            float open=Math.max(0F,jaw.xRot-r(jaw)[3]);
            jaw.y=r(jaw)[1]-JAW_LIFT*open;
        }
        // the mane hangs from the throat: it follows the neck, and in a big pitch the rake changes so it neither lifts away nor stands out as a plank
        if(mane!=null) {
            float dn=neck.xRot-r(neck)[3];
            mane.xRot=r(mane)[3]+maneRake(dn);
        }
        // ---- the ears: flicked in turn and never alike, forward when alert, back when the head is lowered to fight
        float flickL=Mth.sin(t*turn/IDLE_PERIODS[1]+own*1.4F),flickR=Mth.sin(t*turn/(IDLE_PERIODS[1]*1.4F)+own*2.2F);
        earL.zRot+=idle*Math.max(0,flickL)*Math.max(0,flickL)*Math.max(0,flickL)*.45F-mix[EARF]*.3F;
        earR.zRot-=idle*Math.max(0,flickR)*Math.max(0,flickR)*Math.max(0,flickR)*.35F-mix[EARF]*.3F;
        earL.xRot+=mix[EARF]*.35F;earR.xRot+=mix[EARF]*.35F;
        // ---- the tail: lifted by the pose, flicked at rest, swaying a beat behind the body on the move
        float tailSway=Mth.sin(t*turn/IDLE_PERIODS[2]+own*1.2F);
        float flick=Math.max(0F,Mth.sin(t*turn/IDLE_PERIODS[2]*3F+own*.8F));
        tail.xRot+=mix[TAIL]-idle*.5F*flick*flick*flick+gaitW*.9F*spine(cyc,Gait.lagPos(pos,cyc,.14F));
        tail.yRot+=idle*.14F*tailSway+gaitW*.20F*Mth.sin(phase*turn-1F);
        // ---- the hips ride the body (the legs hang from the root, so they are carried by hand)
        carry(legFl,r(legFl),b0,c,s,sink);carry(legFr,r(legFr),b0,c,s,sink);
        carry(thighL,r(thighL),b0,c,s,sink);carry(thighR,r(thighR),b0,c,s,sink);
        carry(tail,r(tail),b0,c,s,sink);

        // ---- the legs: planted by the solver where the pose walks or stands, free where it folds or swims
        for(int i=0;i<4;i++) {
            boolean fore=i<2;
            var leg=fore?(i==0?legFl:legFr):(i==2?thighL:thighR);
            var low=fore?null:(i==2?cannonL:cannonR);
            float h=Gait.GROUND-leg.y;
            // solved: where the foot must be (a standstill is the baked pose), bent to put it there
            Gait.path(foot,cyc.phase(pos,i,4),cyc.duty(),cyc.reach()*gaitW,fore?h:h-hindSlack,(fore?3.2F:3.6F)*u*gaitW/sc);
            if(!fore) foot.back+=hindBack0;
            float solvedU=0F,solvedL=0F,slideY,slideZ;
            // The foot is the end of a box with no hoof joint to keep it flat, so when the leg tilts the box's lower corner dips below its sole's
            // middle by half its depth times the sine of the tilt. The target is lifted by that much (a first solve gives the tilt), so the
            // CORNER stays on the floor through the stance, as a hoof rolling on its toe does, and the sole's middle still travels in a line.
            for(int pass=0;pass<2;pass++) {
                if(fore) {
                    Gait.solveOne(foot,foreLen,0F);
                    solvedU=foot.upper;
                } else {
                    Gait.solve(foot,hindUpper,hindLower,true);
                    solvedU=foot.upper;solvedL=foot.lower;
                }
                if(pass==0) {
                    float tilt=fore?Math.abs(foot.upper):Math.abs(foot.upper+foot.lower);
                    foot.down-=gaitW*(calf?1F:1.5F)*Mth.sin(Math.min(tilt,1.2F));
                }
            }
            slideY=Math.clamp(foot.slideY,-2.5F*u,2F*u);slideZ=foot.slideZ*(Math.abs(foot.slideY)>2.5F*u?0F:1F);
            // free: folded under a lying deer, or paddling
            float side=i%2==0?1F:-1F;
            float freeU,freeL=0F;
            float pa=t*.45F+own+(fore?0F:Mth.PI)+(i%2)*Mth.PI*.5F;
            if(fore) freeU=lieW*(i==0?1.55F:1.50F)+padW*(-.25F+.60F*Mth.sin(pa));
            else {
                freeU=lieW*(i==2?-1.45F:-1.40F)+padW*(-.35F+.60F*Mth.sin(pa));
                freeL=lieW*(i==2?2.90F:2.85F)+padW*(1.15F+.40F*Mth.sin(MobAnimations.lag(pa,.9F)));
            }
            float fw=Math.max(1e-4F,freeW);
            float ownU=freeU/fw,ownL=freeL/fw;
            leg.xRot=Mth.lerp(freeW,solvedU,ownU);
            if(low!=null) low.xRot=Mth.lerp(freeW,solvedL,ownL);
            leg.y+=(1F-freeW)*slideY;leg.z+=(1F-freeW)*slideZ;
            leg.zRot+=padW*.12F*side*Mth.sin(pa*.5F);
            // A calf folds onto the broad thigh before the short lower leg finishes tucking.
            // Seat whichever corner is lowest, including the frames between standing and lying.
            if(calf&&lieW>0&&padW==0) {
                float upper=leg.xRot;
                float reach=fore?foreLen*Mth.cos(upper)+Math.abs(Mth.sin(upper)):
                        Math.max(4*Mth.cos(upper)+1.5F*Math.abs(Mth.sin(upper)),
                                hindUpper*Mth.cos(upper)+hindLower*Mth.cos(upper+low.xRot)+Math.abs(Mth.sin(upper+low.xRot)));
                float seat=Gait.GROUND-reach;
                leg.y=Math.min(seat,Mth.lerp(Math.min(1,lieW*8)*(1-gaitW),leg.y,seat));
            }
        }
        // the stamp: the near fore foot lifts forward and comes down
        legFl.xRot-=mix[STAMP]*.95F;
    }

    /** The head has turned up this far (radians, from the neck's axis) before its pivot starts to sink into the neck: past the walk, the graze, the alert
     *  and the cast, short of the roar's hold at about 1.65. */
    static final float HEAD_SINK_FROM=1.1F;
    /** The sink per radian past {@link #HEAD_SINK_FROM}, in model units: .41 at the roar's hold (1.65 rad), where the throat corner would stand .16 off the
     *  neck without it (2 cos(1.65)); it also buries the nape corner of the milder 1.5 rad throw (.14, with .3 of sink) and the throat corner at any
     *  angle up to about 1.8 rad. */
    static final float HEAD_SINK=.75F;

    /** How far the head's pivot sinks into the neck (model units along the neck's axis, positive toward the body) for the head's pitch {@code headXRot}
     *  against the neck (radians, negative: thrown up): zero until the head is turned up past {@link #HEAD_SINK_FROM}, then in proportion. */
    static float headSink(float headXRot) {return HEAD_SINK*Math.max(0F,-headXRot-HEAD_SINK_FROM);}

    /** The jaw hinge's rise per radian of opening (model units): about 1 unit at the roar's full opening. */
    static final float JAW_LIFT=1.7F;

    /** The change of the mane's own rake for a neck pitch change {@code dn} from rest (radians, positive lowers the head): none below .18 (rest, walk
     *  and the bob keep the raked mane), then it eases flush against the throat, fully by .52 (the roar), so a pitched neck never carries the raked
     *  mane out as a loose plank (the counter-rotated candidate B of the sheet did, in the graze and the roar). */
    static float maneRake(float dn) {
        float f=c01((dn-.18F)/.34F);
        return .436F*f*f*(3F-2F*f);
    }

    /** The head-bob gain of a gait: a walk dips the head twice a cycle by 2 to 5 degrees, a trot holds it steadier, a gallop nods harder. */
    static float bobGain(int gait) {return gait>=2?1.5F:gait==1?.8F:1.6F;}

    /** Carries a part hung from the root by hand with the body: its pivot turned by {@code c,s} (the cosine and sine of the body's pitch) about the
     *  body's pivot and sunk by {@code dy}. */
    private void carry(ModelPart p,float[] q,float[] b0,float c,float s,float dy) {
        float ry=q[1]-b0[1],rz=q[2]-b0[2];
        p.y=b0[1]+ry*c-rz*s+dy;
        p.z=b0[2]+ry*s+rz*c;
    }
}
