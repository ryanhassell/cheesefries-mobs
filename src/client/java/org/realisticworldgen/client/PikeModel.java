package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.SwimWave;
import org.realisticworldgen.fabric.fauna.Pike;

import java.util.Arrays;
import java.util.HashMap;

/** MORE FAUNA MF-I18 (design/more-fauna/pike.md 9 and 10; the pick is mf/l18 8fbea7202, look B "bold pike"). The northern pike, twelve
 *  units to the upper snout tip (the underbite adds one), eleven boxes: {@code body_front} (the root), {@code body_mid} and {@code body_back}
 *  chained behind it, {@code head} on the root with {@code snout} and the hinged {@code jaw} on the head, and the fins as planes: {@code tail}
 *  (the fork cut by alpha), {@code dorsal} and {@code anal} on {@code body_back}, {@code pectoral_left} and {@code pectoral_right} on the
 *  root, folded back .5 rad. Every box, pivot and rest pose is the picked look's (clienttools/mf/PikeCandidates.layerB); the eyes are painted
 *  on the head. Skin {@code textures/entity/pike/pike.png}, 32 x 32, from {@code art/pike/pike.properties}.
 *
 *  THE STATES (the render contract of pike.md 9). The swim is a body wave in YAW, head to tail ({@link SwimWave#lateral}: no pitch in the stroke); every
 *  other state is a pose built from the same hinges. {@link #setupAnim} blends the ten modes by {@link PikeRenderState#weight} (the renderer
 *  eases them), so a state is never a snap. The sign of a hinge: a positive yRot turns the front toward the animal's LEFT.
 *  <ul>
 *  <li>SWIM: the wave; HOVER: the fins scull, a slow gill, the tail trims; LURK: the trunk DEAD straight, only the fins and the gill move;
 *  CREEP: straight and gliding, the dorsal and anal ripple; COIL: the S held, the head toward the prey, dorsal and anal raised;
 *  STRIKE: the S unwinds to straight in three ticks while the jaw opens wide; SWALLOW: two head shakes, the jaw works twice;
 *  FLEE: a big, fast wave; REST: low over the bed, the tail curled one way by {@code individual}; FLOP: the whip of a fish on land.</li>
 *  </ul> */
public final class PikeModel extends EntityModel<PikeRenderState> {
    public static final int TEX_W=32,TEX_H=32;
    /** Walk-position units per undulation (one full S). A roaming pike goes about two thirds of a body length for each. */
    public static final float STRIDE=4F,FLEE_STRIDE=2.4F;
    /** The vanilla walk speed of a slow fish is small (a distance times four); this lifts it to a full stroke. */
    public static final float SPEED_GAIN=2.5F;
    /** The periods, in ticks, of the idle channels (fin scull, gill, tail trim, fin ripple): pairwise coprime, so they do not line up for
     *  {@code 31 * 47 * 59 * 83} ticks (A6). */
    public static final int[] IDLE_PERIODS={31,47,59,83};
    /** The ticks the strike's S takes to unwind to straight (Must 11: every yaw under .1 within three ticks of the release). */
    public static final float UNWIND_TICKS=3F;
    /** The ticks the SWALLOW lasts (the behaviour's 30). */
    public static final float SWALLOW_TICKS=30F;

    // The pose vector: every hinge a state can move. Yaws are the part's own yRot (relative to its parent), radians.
    public static final int ROOT_YAW=0,MID_YAW=1,BACK_YAW=2,TAIL_YAW=3,HEAD_YAW=4,HEAD_PITCH=5,JAW=6,DORSAL_Z=7,ANAL_Z=8,RAISE=9,
            PEC_L=10,PEC_R=11,ROLL_L=12,ROLL_R=13,ROOT_PITCH=14,POSE_SIZE=15;

    /** The spine of the wave: the snout, the root's pivot, each link's front, the caudal tip (model z), and the stroke's shape. */
    static final SwimWave.Spine SPINE=new SwimWave.Spine(new float[]{-6F,-2F,0F,2F,4F,6F},new float[6],new float[6],1,-2F);
    static final SwimWave.Shape SHAPE=new SwimWave.Shape(.02F,.015F,.095F,.2F,1.2F);
    /** The wave's amplitude (1 is the shape's own): a swim, and a flight. */
    static final float SWIM_AMPLITUDE=1F,FLEE_AMPLITUDE=1.6F;
    private static final float LEFT_REST=-.5F,RIGHT_REST=.5F;

    private final ModelPart front,mid,back,head,jaw,tail,dorsal,anal,pectoralLeft,pectoralRight;
    private final float dorsalY,analY;

    public PikeModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        front=root.getChild("body_front");
        mid=front.getChild("body_mid");
        back=mid.getChild("body_back");
        head=front.getChild("head");
        jaw=head.getChild("jaw");
        tail=back.getChild("tail");
        dorsal=back.getChild("dorsal");
        anal=back.getChild("anal");
        pectoralLeft=front.getChild("pectoral_left");
        pectoralRight=front.getChild("pectoral_right");
        dorsalY=dorsal.getInitialPose().y();
        analY=anal.getInitialPose().y();
    }

    /** One part of the layer: its UV origin, its box corner (absolute, y down from the back line's 20, z from the snout at -6), its size and
     *  its pivot (absolute). The cube is cut relative to the pivot and the pivot is posed relative to the parent's, so a part sits where the
     *  pick put it. */
    private static PartDefinition part(HashMap<String,float[]> pivots,HashMap<String,PartDefinition> defs,String name,String parent,
                                       int u,int v,float x,float y,float z,int w,int h,int d,float px,float py,float pz,float ry) {
        float[] pp=pivots.get(parent);
        var cubes=CubeListBuilder.create().texOffs(u,v).addBox(x-px,y-py,z-pz,w,h,d);
        var def=defs.get(parent).addOrReplaceChild(name,cubes,PartPose.offsetAndRotation(px-pp[0],py-pp[1],pz-pp[2],0F,ry,0F));
        defs.put(name,def);pivots.put(name,new float[]{px,py,pz});
        return def;
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var pivots=new HashMap<String,float[]>();
        defs.put("",mesh.getRoot());pivots.put("",new float[]{0,0,0});
        //   name            parent        u  v    x      y   z  w h d     pivot            yaw
        part(pivots,defs,"body_front","",        0,0,  -1,    20,-2, 2,3,2,  0,21,-2,   0);
        part(pivots,defs,"body_mid","body_front",8,0,  -1,    20, 0, 2,3,2,  0,21, 0,   0);
        part(pivots,defs,"body_back","body_mid", 16,0, -1,    20, 2, 2,2,2,  0,21, 2,   0);
        part(pivots,defs,"head","body_front",    0,5,  -1.5F, 20,-4, 3,2,2,  0,21,-2,   0);
        part(pivots,defs,"snout","head",         10,5, -1.5F, 21,-6, 3,1,2,  0,21,-4,   0);
        // The underbite: the jaw hinges under the head and its tip is one unit past the upper snout.
        part(pivots,defs,"jaw","head",           0,9,  -1,    22,-7, 2,1,5,  0,22,-2,   0);
        // The fins are planes cut to their shape by alpha (flat parts: the skin types both faces as one plane).
        part(pivots,defs,"tail","body_back",     24,0, 0,     19, 4, 0,4,2,  0,21, 4,   0);
        part(pivots,defs,"dorsal","body_back",   28,0, 0,     18, 2, 0,2,2,  0,21, 2,   0);
        part(pivots,defs,"anal","body_back",     24,6, 0,     22, 2, 0,1,2,  0,21, 2,   0);
        // The pectorals sit .12 under the belly so they never share a plane with the belly's face.
        part(pivots,defs,"pectoral_left","body_front",14,11, 0,  23.12F,-2, 2,0,1, 1,23.12F,-2, LEFT_REST);
        part(pivots,defs,"pectoral_right","body_front",14,9,-2,  23.12F,-2, 2,0,1,-1,23.12F,-2, RIGHT_REST);
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    // ------------------------------------------------------------------------------------------------------------------ the poses
    private static float smooth(float x) {x=Math.clamp(x,0F,1F);return x*x*(3F-2F*x);}

    /** The jaw's opening through the strike, radians: wide in a tick and a half, held, then shutting from the fourth tick. */
    public static float strikeJaw(float since) {
        return .70F*smooth(since/1.5F)*(1F-smooth((since-4F)/3F));
    }

    /** The wave at this phase, written to the pose as hinge yaws. {@code phase} is in radians. */
    private static void wave(float[] o,float phase,float amplitude) {
        var yaw=new float[5];
        SwimWave.lateral(SPINE,SwimWave.stroke(SPINE,SHAPE,phase,amplitude),yaw);
        // lateral: positive points right; a part's yRot is positive toward the left. Each part's own yaw is relative to its parent.
        o[ROOT_YAW]=-yaw[1];
        o[HEAD_YAW]=-(yaw[0]-yaw[1]);
        o[MID_YAW]=-(yaw[2]-yaw[1]);
        o[BACK_YAW]=-(yaw[3]-yaw[2]);
        o[TAIL_YAW]=-(yaw[4]-yaw[3]);
    }

    /** The coiled S toward a prey on {@code side} (+1 right, -1 left), scaled by {@code k}: opposite yaws on the middle and rear links,
     *  the head round toward the prey, the dorsal and anal raised. */
    private static void coil(float[] o,float side,float k) {
        o[ROOT_YAW]=-.12F*side*k;
        o[HEAD_YAW]=-.30F*side*k;
        o[MID_YAW]=.30F*side*k;
        o[BACK_YAW]=-.45F*side*k;
        o[TAIL_YAW]=.35F*side*k;
        o[RAISE]=.35F*k;
    }

    /** The pose vector of one mode for this state, written into {@code o} (length {@link #POSE_SIZE}). Pure: a function of the state's
     *  time, walk, individual, coil side and {@code since} only. */
    public static void pose(Pike.Mode mode,PikeRenderState s,float[] o) {
        Arrays.fill(o,0F);
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI,amp=.85F+.3F*s.individual;
        float dir=s.individual<.5F?1F:-1F,side=s.coilSide==1?1F:-1F;
        float sculL=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[0]+own),sculR=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[0]+own+.9F);
        float gill=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[1]+2F*own);
        float rip=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[2]+1.7F*own);
        float trim=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[3]+3F*own);
        float speed=Math.clamp(s.walkAnimationSpeed*SPEED_GAIN,0F,1F);
        switch(mode) {
            case SWIM->{
                wave(o,s.walkAnimationPos/STRIDE*Mth.TWO_PI,SWIM_AMPLITUDE*speed);
                o[PEC_L]=.05F+.07F*sculL;o[PEC_R]=.05F+.07F*sculR;
                o[ROLL_L]=.03F*sculL;o[ROLL_R]=.03F*sculR;
                o[JAW]=.03F+.02F*gill;
                o[DORSAL_Z]=.04F*rip*speed;o[ANAL_Z]=-.04F*rip*speed;
            }
            case HOVER->{
                o[PEC_L]=.20F*amp*sculL;o[PEC_R]=.20F*amp*sculR;
                o[ROLL_L]=.10F*sculL;o[ROLL_R]=.10F*sculR;
                o[JAW]=.035F+.03F*gill;
                o[TAIL_YAW]=.09F*amp*trim;o[BACK_YAW]=.03F*Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[3]+3F*own-.8F);
                o[HEAD_YAW]=.02F*trim;
                o[DORSAL_Z]=.05F*rip;o[ANAL_Z]=-.05F*rip;
            }
            case LURK->{
                // The body DEAD straight (Must 10): no trunk hinge moves; the fins scull and the gill works.
                o[PEC_L]=.30F*amp*sculL;o[PEC_R]=.30F*amp*sculR;
                o[ROLL_L]=.14F*sculL;o[ROLL_R]=.14F*sculR;
                o[JAW]=.03F+.025F*gill;
                o[DORSAL_Z]=.10F*amp*rip;o[ANAL_Z]=-.10F*amp*rip;
            }
            case CREEP->{
                float glide=Mth.sin(t*Mth.TWO_PI/13F+own);
                o[PEC_L]=.20F+.05F*sculL;o[PEC_R]=.20F+.05F*sculR;
                o[TAIL_YAW]=.03F*Mth.sin(t*Mth.TWO_PI/23F+own);
                o[DORSAL_Z]=.16F*glide;o[ANAL_Z]=-.16F*Mth.sin(t*Mth.TWO_PI/13F+own+.9F);
                o[JAW]=.02F+.015F*gill;
            }
            case COIL->{
                coil(o,side,1F);
                float tremor=Mth.sin(t*Mth.TWO_PI/9F+own);
                o[BACK_YAW]+=.02F*side*tremor;
                o[PEC_L]=-.15F;o[PEC_R]=-.15F;
                o[JAW]=.02F;
            }
            case STRIKE->{
                float k=1F-smooth(s.since/UNWIND_TICKS);
                coil(o,side,k);
                float open=strikeJaw(s.since);
                o[JAW]=open;
                o[HEAD_PITCH]=-.28F*open/.70F;
                o[PEC_L]=.30F;o[PEC_R]=.30F;
            }
            case SWALLOW->{
                float env=1F-smooth(s.since/SWALLOW_TICKS),shake=Mth.TWO_PI*2F*s.since/SWALLOW_TICKS;
                o[HEAD_YAW]=.30F*dir*env*Mth.sin(shake);
                o[ROOT_YAW]=.04F*dir*env*Mth.sin(shake-.5F);
                o[BACK_YAW]=.08F*dir*env*Mth.sin(shake-1F);
                o[JAW]=.32F*env*(.5F-.5F*Mth.cos(shake));
                o[PEC_L]=.10F;o[PEC_R]=.10F;
            }
            case FLEE->{
                wave(o,s.walkAnimationPos/FLEE_STRIDE*Mth.TWO_PI,FLEE_AMPLITUDE*speed);
                o[PEC_L]=.35F;o[PEC_R]=.35F;
                o[JAW]=.04F;
            }
            case REST->{
                // Low over the bed, the tail curled one way by individual.
                o[ROOT_PITCH]=.05F;
                o[MID_YAW]=.06F*dir;o[BACK_YAW]=.20F*dir;o[TAIL_YAW]=.34F*dir+.02F*trim;
                float slowL=Mth.sin(t*Mth.TWO_PI/67F+own),slowR=Mth.sin(t*Mth.TWO_PI/67F+own+1.1F);
                o[PEC_L]=.10F*slowL;o[PEC_R]=.10F*slowR;
                o[ROLL_L]=.04F*slowL;o[ROLL_R]=.04F*slowR;
                o[JAW]=.02F+.02F*gill;
                o[DORSAL_Z]=.03F*rip;
            }
            case FLOP->{
                float f=Mth.sin(t*.9F);
                o[MID_YAW]=.20F*f;o[BACK_YAW]=.45F*f;o[TAIL_YAW]=.5F*Mth.sin(t*.9F-1F);o[HEAD_YAW]=-.20F*f;
                o[PEC_L]=.30F*(.5F+.5F*f);o[PEC_R]=.30F*(.5F+.5F*f);
                o[JAW]=.15F*(.5F+.5F*f);
            }
        }
    }

    /** The pose the state asks for: each mode's pose weighted by {@link PikeRenderState#weight} (the one-hot of the mode when null). */
    public static float[] blended(PikeRenderState s) {
        var out=new float[POSE_SIZE];
        var one=new float[POSE_SIZE];
        var modes=Pike.Mode.values();
        for(int i=0;i<modes.length;i++) {
            float w=s.weight==null?(modes[i]==s.mode?1F:0F):(i<s.weight.length?s.weight[i]:0F);
            if(w<=1e-4F) continue;
            pose(modes[i],s,one);
            for(int j=0;j<POSE_SIZE;j++) out[j]+=w*one[j];
        }
        return out;
    }

    @Override public void setupAnim(PikeRenderState s) {
        super.setupAnim(s);
        float[] p=blended(s);
        front.yRot=p[ROOT_YAW];front.xRot=p[ROOT_PITCH];
        mid.yRot=p[MID_YAW];
        back.yRot=p[BACK_YAW];
        tail.yRot=p[TAIL_YAW];
        head.yRot=p[HEAD_YAW];head.xRot=p[HEAD_PITCH];
        jaw.xRot=p[JAW];
        dorsal.zRot=p[DORSAL_Z];anal.zRot=p[ANAL_Z];
        // A raised fin grows from its root on the body: scale in y and slide the pivot so the root edge stays where it was.
        dorsal.yScale=1F+p[RAISE];dorsal.y=dorsalY+p[RAISE];
        anal.yScale=1F+p[RAISE];anal.y=analY-p[RAISE];
        pectoralLeft.yRot=LEFT_REST-p[PEC_L];pectoralRight.yRot=RIGHT_REST+p[PEC_R];
        pectoralLeft.zRot=-p[ROLL_L];pectoralRight.zRot=p[ROLL_R];
    }
}
