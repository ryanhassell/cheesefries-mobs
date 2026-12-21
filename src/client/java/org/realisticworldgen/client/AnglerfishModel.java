package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.SwimWave;
import org.realisticworldgen.fabric.fauna.Anglerfish.Pose;

/** MORE FAUNA MF-I15. The ANGLERFISH, the picked look A (mf/l15 b4d2d6317): SEVEN parts, "the cube". Every box, pivot and rest pose is the
 *  pick's; only the animation is new. Units are model units (16 to the block); the fish faces -z, x across, y down; the root sits at the
 *  body's centre, 3 units over the feet (the floor line is y 24). A fish: no young.
 *
 *  <pre>
 *  body        4x4x4  box -2,-2,-2
 *  jaw         4x1x3  child of body, pivot 0,3,0, box -2,-1,-3 (the box 0.06 narrower on x so its sides leave the body's side planes),
 *                     xRot -15 at rest (the front up: the oblique mouth); it juts 1 unit past the body's front face
 *  rod         1x3x1  child of body, pivot .5,-1.5,-2 (the snout, the body's top front edge), box -.5,-3,-.5, leans 55 forward, 3 to the side
 *  bulb        2x2x2  child of rod, pivot 0,-3,0, counter-rotated level, box -1,0,-1
 *  tail        0x3x2  child of body, pivot 0,0,2: a plane, its outline in alpha
 *  pectoral_l, pectoral_r  0x2x2  children of body, pivots +-2,0,1, flared 35 degrees
 *  </pre>
 *
 *  <b>Motion</b> (anglerfish.md 9): eight poses, each a handful of channels ({@link #channels}); a change of pose is mixed over
 *  {@link #easeTicks} ticks by the pose that was shown before ({@link AnglerfishRenderState#prior}). HOVER sculls with the pectorals,
 *  sways the rod and pumps the jaw on periods of 30, 50 and 40 ticks (least common multiple 600) shifted by the UUID's {@code individual}.
 *  DRIFT is a slow body wave in YAW from {@link SwimWave#lateral} (the tail tip a good part of a cycle behind the body) with the rod
 *  trailing. TEMPT jigs the rod in quick twitches, the jaw a little open. GULP drops the jaw to 78 degrees in a tick and a half and
 *  holds it, the body lunging and the rod whipping back; SWALLOW closes it in two beats with a nod; DARK folds the rod back on the
 *  head and flares the fins. The bulb is a pendulum: its angle is the rod's a few ticks late ({@link #lagTicks}), so it trails the
 *  rod's every move (the rod's second link in the pick's own words: there are no more links, the pick is A). */
public final class AnglerfishModel extends EntityModel<AnglerfishRenderState> {
    public static final int TEX_W=32,TEX_H=32;
    /** The seven parts, root-first. */
    public static final String[] PARTS={"body","jaw","rod","bulb","tail","pectoral_l","pectoral_r"};
    /** The rest pose of the pick: the jaw's tilt, the rod's lean and side tilt, the pectorals' flare (degrees). */
    public static final float REST_JAW=-15F,REST_ROD=55F,REST_ROD_Z=3F,REST_PEC=35F;
    /** Ticks a blend between two poses takes (A7: at least five), and the quick ones: into the gulp, and into the dark. */
    public static final float EASE_TICKS=6F,GULP_EASE_TICKS=1.5F,DARK_EASE_TICKS=2F;
    /** The jaw's peak in the gulp (degrees; the Must asks 70 or more), and the ticks the lunge runs before the swallow (SnapPreyGoal). */
    public static final float GULP_JAW=78F;
    /** Idle channel periods, ticks: the pectoral scull, the rod's sway, the jaw's pump. */
    public static final int[] IDLE_PERIODS={30,50,40};

    // The channels of one pose, degrees unless noted.
    static final int BODY_YAW=0,BODY_PITCH=1,BODY_Z=2,TAIL_YAW=3,JAW=4,ROD_X=5,ROD_Z=6,PEC_L=7,PEC_R=8,ROD_X0=9,ROD_Z0=10,N=11;

    /** The spine of the body wave: the jaw's tip, the tail's hinge, the tail's tip. Link 0 is the body, link 1 the tail. */
    static final SwimWave.Spine SPINE=new SwimWave.Spine(new float[]{-3F,2F,4F},new float[]{2F,2F,0F},new float[]{2F,2F,0F},0,0F);
    static final SwimWave.Shape STROKE=new SwimWave.Shape(.02F,.01F,.15F,.25F,1.25F);
    /** The swim: ticks a cycle takes, and how much harder than the stroke's own it swings. */
    static final float DRIFT_PERIOD=30F,DRIFT_AMP=2.2F;

    private final ModelPart fish,body,jaw,rod,bulb,tail,pectoralL,pectoralR;
    private final float jawY;

    public AnglerfishModel(ModelPart root) {
        super(root);
        fish=root.getChild("root");
        body=fish.getChild("body");
        jaw=body.getChild("jaw");
        rod=body.getChild("rod");
        bulb=rod.getChild("bulb");
        tail=body.getChild("tail");
        pectoralL=body.getChild("pectoral_l");
        pectoralR=body.getChild("pectoral_r");
        jawY=jaw.y;
    }

    // ---------------------------------------------------------------------------------------------- the geometry (the pick's)
    private static PartPose at(float x,float y,float z,float xr,float yr,float zr) {
        return PartPose.offsetAndRotation(x,y,z,xr*Mth.DEG_TO_RAD,yr*Mth.DEG_TO_RAD,zr*Mth.DEG_TO_RAD);
    }
    public static MeshDefinition mesh() {
        MeshDefinition mesh=new MeshDefinition();
        PartDefinition root=mesh.getRoot().addOrReplaceChild("root",CubeListBuilder.create(),PartPose.offset(0,21,0));
        PartDefinition body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-2,-2,-2,4,4,4),PartPose.ZERO);
        body.addOrReplaceChild("jaw",CubeListBuilder.create().texOffs(0,8).addBox(-2,-1,-3,4,1,3,new CubeDeformation(-.06F,0,0)),at(0,3,0,-15,0,0));
        PartDefinition rod=body.addOrReplaceChild("rod",CubeListBuilder.create().texOffs(16,8).addBox(-.5F,-3,-.5F,1,3,1),at(.5F,-1.5F,-2,55,0,3));
        rod.addOrReplaceChild("bulb",CubeListBuilder.create().texOffs(0,12).addBox(-1,0,-1,2,2,2),at(0,-3,0,-55,0,-3));
        body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(16,0).addBox(0,-1.5F,0,0,3,2),at(0,0,2,0,0,0));
        body.addOrReplaceChild("pectoral_l",CubeListBuilder.create().texOffs(20,0).addBox(0,-1,0,0,2,2),at(2,0,1,0,35,0));
        body.addOrReplaceChild("pectoral_r",CubeListBuilder.create().texOffs(24,0).addBox(0,-1,0,0,2,2),at(-2,0,1,0,-35,0));
        return mesh;
    }
    public static LayerDefinition createBodyLayer() {return LayerDefinition.create(mesh(),TEX_W,TEX_H);}

    // ---------------------------------------------------------------------------------------------- the poses, pure
    private static float smooth(float x) {x=Math.clamp(x,0F,1F);return x*x*(3F-2F*x);}
    private static float sin(float cycles) {return Mth.sin(cycles*Mth.TWO_PI);}

    /** Ticks a change into {@code to} takes to run. */
    public static float easeTicks(Pose to) {
        return switch(to) {case GULP->GULP_EASE_TICKS;case DARK->DARK_EASE_TICKS;default->EASE_TICKS;};
    }
    /** Ticks by which the bulb's angle trails the rod's in this pose: a tenth to a fifth of the sway's period in the idle poses, a twitch in
     *  the tempt, a beat in the gulp (the bulb's world angle is the rod's angle that many ticks ago, so it lags by exactly this). */
    public static float lagTicks(Pose pose) {
        return switch(pose) {case HOVER,SATED->7.5F;case DRIFT->4F;case TEMPT->2F;case GULP,SWALLOW->1F;case DARK->1.5F;case FLOP->2F;};
    }

    /** The jaw in the swallow, degrees, {@code g} ticks after the gulp: held at the gulp's peak for three ticks, then two beats shut (to 38 by
     *  tick 5.5, held, to the rest tilt by tick 10.5). */
    static float swallowJaw(float g) {
        return GULP_JAW-(GULP_JAW-38F)*smooth((g-3F)/2.5F)-(38F-REST_JAW)*smooth((g-7F)/3.5F);
    }

    /** One pose at time {@code t} ticks into the pose's own clock {@code age} (the game's time for the idle channels): fills {@code o}. Pure. */
    static void channels(Pose pose,float t,float age,float individual,float swim,float[] o) {
        java.util.Arrays.fill(o,0F);
        o[JAW]=REST_JAW;o[ROD_X]=REST_ROD;o[ROD_Z]=REST_ROD_Z;o[PEC_L]=REST_PEC;o[PEC_R]=REST_PEC;
        // The rod's steady angles in this pose (what is left when its sway is taken off): the bulb hangs level from them.
        o[ROD_X0]=REST_ROD;o[ROD_Z0]=REST_ROD_Z;
        float own=individual,k=.85F+.3F*individual;
        switch(pose) {
            case HOVER,SATED -> {
                float h=pose==Pose.SATED?.5F:1F,ts=pose==Pose.SATED?t/1.5F:t;   // sated: half as big, half as quick again
                o[PEC_L]=REST_PEC+12F*h*k*sin(ts/IDLE_PERIODS[0]+own);
                o[PEC_R]=REST_PEC+12F*h*k*sin(ts/IDLE_PERIODS[0]+own+.15F);
                o[ROD_Z]=REST_ROD_Z+4F*h*k*sin(ts/IDLE_PERIODS[1]+own*1.7F);
                o[ROD_X]=REST_ROD+2F*h*sin(ts/100F+own);
                o[JAW]=REST_JAW+20F*h*k*Math.max(0F,sin(ts/IDLE_PERIODS[2]+own*2.3F));
                o[BODY_YAW]=1.5F*h*sin(ts/120F+own);
                o[BODY_PITCH]=.8F*h*sin(ts/60F+own*3F);
                o[TAIL_YAW]=6F*h*sin(ts/40F+own-.12F);
            }
            case DRIFT -> {
                float phase=Mth.TWO_PI*(t/DRIFT_PERIOD+own);
                float[] yaw=new float[2];
                SwimWave.lateral(SPINE,SwimWave.stroke(SPINE,STROKE,phase,DRIFT_AMP*(.8F+.4F*swim)*k),yaw);
                // lateral: positive points right; a part's yRot is positive toward the left, the tail's relative to the body's.
                o[BODY_YAW]=-yaw[0]*Mth.RAD_TO_DEG;
                o[TAIL_YAW]=-(yaw[1]-yaw[0])*Mth.RAD_TO_DEG;
                o[ROD_X0]=REST_ROD-14F;
                o[ROD_X]=o[ROD_X0]+3F*sin(phase/Mth.TWO_PI-.18F);
                o[ROD_Z]=REST_ROD_Z+3F*sin(phase/Mth.TWO_PI-.1F);
                o[JAW]=REST_JAW+3F*sin(t/IDLE_PERIODS[2]+own);
                o[PEC_L]=18F+6F*sin(t/IDLE_PERIODS[0]+own);
                o[PEC_R]=18F+6F*sin(t/IDLE_PERIODS[0]+own+.15F);
            }
            case TEMPT -> {
                float jig=sin(t/6F)+.5F*sin(t/4F+own);
                o[ROD_X]=REST_ROD+5F*jig;
                o[ROD_Z]=REST_ROD_Z+2F*sin(t/9F+own);
                o[JAW]=-8F;
                o[PEC_L]=30F+3F*sin(t/IDLE_PERIODS[0]+own);
                o[PEC_R]=30F+3F*sin(t/IDLE_PERIODS[0]+own+.15F);
                o[BODY_YAW]=1F*sin(t/40F+own);
                o[TAIL_YAW]=4F*sin(t/18F+own);
            }
            case GULP -> {
                float a=smooth(age/GULP_EASE_TICKS);
                o[JAW]=REST_JAW+(GULP_JAW-REST_JAW)*a;
                o[ROD_X]=o[ROD_X0]=REST_ROD-35F*a;
                o[BODY_Z]=-2.5F*a;
                o[PEC_L]=o[PEC_R]=REST_PEC+20F*a;
                o[TAIL_YAW]=10F*a*sin(age/5F+own);
            }
            case SWALLOW -> {
                float g=age,back=1F-smooth(g/12F);
                o[JAW]=swallowJaw(g);
                o[ROD_X]=o[ROD_X0]=REST_ROD-35F*back;
                o[BODY_Z]=-2.5F*back;
                o[BODY_PITCH]=6F*sin(Math.clamp(g,0F,12F)/24F);
                o[PEC_L]=o[PEC_R]=REST_PEC+20F*back;
                o[TAIL_YAW]=6F*back*sin(g/5F+own);
            }
            case DARK -> {
                o[ROD_X]=o[ROD_X0]=-65F;
                o[JAW]=REST_JAW;
                o[PEC_L]=62F+4F*sin(t/5F+own);
                o[PEC_R]=62F+4F*sin(t/5F+own+.2F);
                o[BODY_YAW]=3F*sin(t/7F+own);
                o[BODY_PITCH]=-6F;
                o[TAIL_YAW]=12F*sin(t/6F+own);
            }
            case FLOP -> {
                o[TAIL_YAW]=32F*sin(t/7F+own);
                o[BODY_YAW]=14F*sin(t/7F+own-.07F);
                o[PEC_L]=55F+10F*sin(t/7F);
                o[PEC_R]=55F+10F*sin(t/7F+.2F);
                o[JAW]=REST_JAW+12F*Math.max(0F,sin(t/14F));
                o[ROD_X0]=30F;
                o[ROD_X]=30F+15F*sin(t/7F-.15F);
            }
        }
    }

    // Sweep out to one side and back past centre, lifting the rod on
    // the return. The existing pendulum samples this same arc 7.5 ticks late.
    private static void search(AnglerfishRenderState s,float lag,float[] values) {
        float age=s.searchAge-lag;
        if(!s.inWater||age<=0||age>=24||s.searchWeight<=0)return;
        float envelope=smooth(age/5)*smooth((24-age)/5)*s.searchWeight;
        float side=s.individual<.5F?1:-1;
        values[ROD_Z]+=side*23F*envelope*sin(age/24);
        values[ROD_X]-=10F*envelope*smooth((age-4)/8);
    }

    /** The blended channels of a state {@code lag} ticks ago (0 for now): the prior pose mixed into the current over its ease. */
    static void blended(AnglerfishRenderState s,float lag,float[] o) {
        float[] a=new float[N],b=new float[N];
        float t=s.ageInTicks-lag,age=Math.max(0F,s.poseAge-lag);
        channels(s.pose,t,age,s.individual,s.swim,b);
        if(s.pose==Pose.HOVER)search(s,lag,b);
        if(s.blend>=1F||s.prior==s.pose) {System.arraycopy(b,0,o,0,N);return;}
        channels(s.prior,t,age+(s.prior==Pose.GULP?GULP_EASE_TICKS*2F:0F)+10F,s.individual,s.swim,a);
        if(s.prior==Pose.HOVER)search(s,lag,a);
        float k=Math.clamp(s.blend,0F,1F);
        for(int i=0;i<N;i++) o[i]=Mth.lerp(k,a[i],b[i]);
    }

    @Override public void setupAnim(AnglerfishRenderState s) {
        super.setupAnim(s);
        float[] o=new float[N],late=new float[N];
        blended(s,0F,o);
        blended(s,lagTicks(s.pose),late);
        apply(o,late);
    }
    /** Writes the channels to the parts; {@code late} is the same pose a few ticks ago, which the bulb hangs from. */
    private void apply(float[] o,float[] late) {
        float d=Mth.DEG_TO_RAD;
        body.yRot=o[BODY_YAW]*d;body.xRot=o[BODY_PITCH]*d;body.z=o[BODY_Z];
        tail.yRot=o[TAIL_YAW]*d;
        pectoralL.yRot=o[PEC_L]*d;pectoralR.yRot=-o[PEC_R]*d;
        jaw.xRot=o[JAW]*d;
        // The hinge slides up into the head as the jaw opens, so it stays rooted in it; the whole fish rises so the open jaw clears the floor.
        jaw.y=jawY-1.6F*Math.max(0F,o[JAW])/70F;
        fish.y=21F-3.05F*Math.max(0F,Mth.sin(o[JAW]*d));
        rod.xRot=o[ROD_X]*d;rod.zRot=o[ROD_Z]*d;
        // Level at rest and in every steady pose: the bulb undoes the rod's whole angle and then swings by the rod's SWAY as the rod had it a
        // few ticks ago, so its own angle in the world is the rod's sway, that much late (a pendulum hung from the rod's tip).
        bulb.xRot=(late[ROD_X]-late[ROD_X0]-o[ROD_X])*d;bulb.zRot=(late[ROD_Z]-late[ROD_Z0]-o[ROD_Z])*d;
    }

    /** The pick's rest pose (the studio's {@code rest} state): every part at its baked pose. */
    public void rest() {
        super.setupAnim(new AnglerfishRenderState());
    }
}
