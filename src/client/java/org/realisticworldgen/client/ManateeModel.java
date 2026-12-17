package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.SwimWave;
import org.realisticworldgen.fabric.fauna.Manatee.Pose;

import java.util.HashMap;

/** MORE FAUNA MF-I20. The installed manatee: look A, the pick (mf/l20 1584f9678, "manatee a"), copied box for box from
 *  {@code ManateeCandidates}. Units are model units (16 to the block), x across (+x is the animal's left), y down, z back; the body's
 *  pivot is 17.25 down, so its belly hangs .75 over the floor of the box. A flippered swimmer with no leg, ear or fin, eyes painted.
 *
 *  <pre>
 *  ADULT, 7 boxes (L 47, depth 12, width 14, HL 5 + 3):
 *    body        14x12x22  the barrel, carries the back line          rump   12x9x10 of body, the taper (top 1 under the back line)
 *    paddle      12x2x10 of rump: one flat plate, ROUND by alpha      head   9x8x5 of body, 6 degrees nose down
 *    snout       8x6x3 of head, a further 12 degrees down: THE BEND   flipper_l/r 3x1x7 of body, swept back 20 and down 25
 *  CALF, 7 boxes of its own (body 7x6x10 ... flippers 2x1x3), drawn at its own size, texture 64x32.
 *  </pre>
 *
 *  THE SWIM is a {@link SwimWave}: the stroke is a travelling wave up the spine head to paddle, the node in the front third, so the
 *  head barely moves and the paddle sweeps most; every link's pitch is the chord of the wave between its two stations, and a part
 *  turns by its link's pitch less its parent's. TURNS are the spine bent into an arc and the flippers go out on the inside. Every
 *  other state is one row of {@link #POSES} (the numbers the pose changes), mixed by the renderer's eased weights, so a change of
 *  state is a blend and never a snap. Every angle is SET from the rest value read at construction, never added to a previous frame. */
public final class ManateeModel extends EntityModel<ManateeRenderState> {
    public static final int TEX_W=128,TEX_H=80,CALF_TEX_W=64,CALF_TEX_H=32;
    /** The idle channels' periods in ticks: the chest swell, the flipper drift, the paddle drift, the head look. Their LCM is far over 400. */
    public static final int[] IDLE_PERIODS={120,170,230,290};
    /** The bed under the box, in model units (the floor y), and the swim's spine: the snout, the head hinge, the body's rear hinge, the
     *  rump's, and the paddle's tip. Pitch up the spine is the chord of the wave between stations. */
    public static final float FLOOR=24F;
    public static final SwimWave.Spine SPINE=new SwimWave.Spine(
            new float[] {-18,-10,10,19,29},new float[] {3,6,6,4.5F,1},new float[] {4,7,7,6,6},1,10);
    public static final int HEAD=0,BODY=1,RUMP=2,PADDLE=3;
    /** The stroke: a hundredth of the length at the snout, the node a quarter back, seven hundredths at the paddle's tip, on a wave a
     *  little longer than the animal, so the paddle is most of a cycle behind the head and a fifth behind the rump. */
    public static final SwimWave.Shape STROKE=new SwimWave.Shape(.012F,.004F,.115F,.25F,1.15F);
    /** Ticks of one stroke at a cruise. About 1.4 times the otter's gesture time (FAUNA-STANDARD A5). */
    public static final float STROKE_TICKS=40F;
    /** The arc a hard turn bends the spine into. */
    public static final float BEND=.55F;
    /** Ticks of one chew of the lips (graze) or one suckle (nurse); and of one step of the flippers on the bed. */
    public static final float CHEW_TICKS=10F,WALK_TICKS=40F;
    /** The sea over the floor of the box in BREATHE, model units: it stands at the snout's top (measured by the install test). */
    public static final float BREATHE_SEA=23F;

    // ---- the numbers of a pose
    private static final int PITCH=0,DROP=1,HEAD_X=2,SNOUT_X=3,RUMP_X=4,PADDLE_X=5,AMP=6,FLIP_X=7,FLIP_OUT=8,WALK=9,BITE=10,LIFT=11,ROLL=12,N=13;

    /** Per {@link Pose}, in degrees and units: body pitch (nose down +), body drop (down +), head, snout, rump and paddle bend, stroke
     *  amplitude (1 = a cruise), flipper pitch and spread (spread + opens), flipper walk, chew, head and paddle lift, roll. */
    private static final float[][] POSES=new float[Pose.values().length][];
    static {
        //                         PITCH DROP HEAD SNOUT RUMP PADDLE AMP  FLIPX OUT  WALK BITE LIFT ROLL
        POSES[Pose.IDLE.ordinal()]     =new float[] { 2F,-.5F, 0F,  0F, 0F,  0F, .12F,  0F,  0F, 0F,  0F,  0F, 0F};
        POSES[Pose.SWIM.ordinal()]     =new float[] { 0F, 0F,  0F,  0F, 0F,  0F, 1.0F, 10F,-12F, 0F,  0F,  0F, 0F};
        POSES[Pose.DESCEND.ordinal()]  =new float[] {12F,-4F,  4F,  3F, 0F,  0F, .70F, 10F,-10F, 0F,  0F,  0F, 0F};
        POSES[Pose.GRAZE.ordinal()]    =new float[] {12F,-3F, 10F, 16F,-8F, -6F, .10F, 30F,  6F, 1F,  1F,  0F, 0F};
        POSES[Pose.RISE.ordinal()]     =new float[] {-12F,-4F,-8F, -6F, 0F,  0F, .80F, 10F,-12F, 0F,  0F,  0F, 0F};
        POSES[Pose.BREATHE.ordinal()]  =new float[] {-24F,-7F,-16F, 0F, 0F,  0F, .08F,  6F,  0F, 0F,  0F,  0F, 0F};
        POSES[Pose.REST.ordinal()]     =new float[] { 3F,-1.5F, 6F,  4F, 4F,  8F, .04F,  0F, 10F, 0F,  0F,  0F, 0F};
        POSES[Pose.DUCK.ordinal()]     =new float[] {12F,-4F,  4F,  2F, 0F,  0F, .90F, 10F,-14F, 0F,  0F,  0F, 1F};
        POSES[Pose.NURSE.ordinal()]    =new float[] {-10F,-3F,-6F,-10F, 0F,  0F, .30F, 12F,  4F, .5F, 1F,  0F, 0F};
        POSES[Pose.STRANDED.ordinal()] =new float[] { 0F, .75F,0F,  0F, 0F,  0F, 0F,    0F, 42F, 0F,  0F,  1F, 0F};
    }

    /** name, parent, texture origin, box (x,y,z,w,h,d), pivot, rotation in degrees. */
    private record P(String name,String parent,int u,int v,float x,float y,float z,int w,int h,int d,
                     float px,float py,float pz,float rx,float ry,float rz) {}

    private static final P[] ADULT={
        new P("body","",0,0, -7F,-6F,-11F,14,12,22, 0F,17.25F,0F, 0F,0F,0F),
        new P("rump","body",72,0, -6F,-4.5F,0F,12,9,10, 0F,-0.5F,10F, 0F,0F,0F),
        new P("paddle","rump",72,19, -6F,-1F,0F,12,2,10, 0F,0.5F,9F, 0F,0F,0F),
        new P("head","body",0,34, -4.5F,-4F,-5F,9,8,5, 0F,-1F,-10F, 6F,0F,0F),
        new P("snout","head",28,34, -4F,-3F,-3F,8,6,3, 0F,3F,-5F, 12F,0F,0F),
        new P("flipper_l","body",50,34, -1.5F,-0.5F,0F,3,1,7, 6.5F,1F,-8F, -25F,20F,0F),
        new P("flipper_r","body",70,34, -1.5F,-0.5F,0F,3,1,7, -6.5F,1F,-7F, -25F,-20F,0F)};

    private static final P[] CALF={
        new P("body","",0,0, -3.5F,-3F,-5F,7,6,10, 0F,20.25F,0F, 0F,0F,0F),
        new P("rump","body",34,0, -3F,-2.5F,0F,6,5,4, 0F,0F,5F, 0F,0F,0F),
        new P("paddle","rump",34,9, -3F,-0.5F,0F,6,1,5, 0F,0F,3F, 0F,0F,0F),
        new P("head","body",0,16, -2.5F,-2.5F,-3F,5,5,3, 0F,-0.5F,-5F, 6F,0F,0F),
        new P("snout","head",16,16, -2.5F,-2F,-2F,5,4,2, 0F,1.5F,-3F, 12F,0F,0F),
        new P("flipper_l","body",30,16, -1F,-0.5F,0F,2,1,3, 3F,0.5F,-3F, -25F,20F,0F),
        new P("flipper_r","body",40,16, -1F,-0.5F,0F,2,1,3, -3F,0.5F,-2.5F, -25F,-20F,0F)};

    public static LayerDefinition createBodyLayer() {return layer(ADULT,TEX_W,TEX_H);}
    public static LayerDefinition createCalfLayer() {return layer(CALF,CALF_TEX_W,CALF_TEX_H);}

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

    private final ModelPart body,rump,paddle,head,snout,flipperL,flipperR;
    private final float restBodyY,restHeadX,restSnoutX,restFlipXL,restFlipXR,restFlipYL,restFlipYR;
    /** The calf's units against the adult's: the offsets of a pose are in the adult's units. */
    private final float unit;
    private final float[] pitch=new float[SPINE.links()+1],yaw=new float[SPINE.links()+1];

    public ManateeModel(ModelPart root) {
        super(root);
        body=root.getChild("body");rump=body.getChild("rump");paddle=rump.getChild("paddle");
        head=body.getChild("head");snout=head.getChild("snout");
        flipperL=body.getChild("flipper_l");flipperR=body.getChild("flipper_r");
        restBodyY=body.y;restHeadX=head.xRot;restSnoutX=snout.xRot;
        restFlipXL=flipperL.xRot;restFlipXR=flipperR.xRot;restFlipYL=flipperL.yRot;restFlipYR=flipperR.yRot;
        unit=restBodyY>19F?.6F:1F;
    }

    /** The mix of the pose rows by the renderer's weights (one-hot of the state when there are none). Pure. */
    public static float[] mix(Pose pose,float[] weight) {
        var out=new float[N];
        if(weight==null||weight.length<POSES.length) {
            System.arraycopy(POSES[pose.ordinal()],0,out,0,N);
            return out;
        }
        float sum=0;
        for(int i=0;i<POSES.length;i++) {
            float w=weight[i];
            if(w<=0) continue;
            sum+=w;
            for(int k=0;k<N;k++) out[k]+=w*POSES[i][k];
        }
        if(sum>0) for(int k=0;k<N;k++) out[k]/=sum;
        return out;
    }

    private static float rad(float deg) {return deg*Mth.DEG_TO_RAD;}

    @Override public void setupAnim(ManateeRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI,p=Mth.clamp(state.phase,0,1);
        float[] m=mix(state.pose,state.weight);
        float amp=m[AMP]*(.9F+.2F*state.individual);
        float turn=Mth.clamp(state.turn,-1,1)*Mth.clamp(m[AMP],0,1);

        // ---- THE STROKE: one wave up the spine, the paddle most of a cycle behind the head
        float wave=t/STROKE_TICKS*Mth.TWO_PI+own;
        SwimWave.pitches(SPINE,SwimWave.stroke(SPINE,STROKE,wave,amp),pitch);
        SwimWave.bends(SPINE,turn,BEND,yaw);

        // ---- THE IDLE LIFE: a swell of the chest, the flippers drifting, the paddle drifting, the head looking round
        float swell=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[0]+own);
        float drift=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[1]+own*1.3F),drift2=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[1]+own*1.3F+2.1F);
        float sway=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[2]+own*.7F);
        float look=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[3]+own*1.9F);
        // the idle life goes quiet while the flippers walk the bed or the lips work: that cycle has its own clock
        float calm=(1-Mth.clamp(m[AMP],0,1))*(1-Mth.clamp(m[WALK]+m[BITE],0,1));

        // ---- THE BODY
        float roll=m[ROLL]*.45F*Mth.sin(p*Mth.TWO_PI);
        body.y=restBodyY+(m[DROP]+.18F*swell*calm)*unit;
        body.xRot=pitch[BODY]+rad(m[PITCH]);
        body.yRot=yaw[BODY];
        body.zRot=roll;
        body.yScale=1+.012F*swell*calm;
        rump.xRot=pitch[RUMP]-pitch[BODY]+rad(m[RUMP_X]);
        rump.yRot=yaw[RUMP]-yaw[BODY];
        // the lift of a stranded animal: head up, paddle down, then the other way, slowly
        float lift=m[LIFT]*Mth.sin(t*Mth.TWO_PI/70F+own),raised=m[LIFT]*(.5F+.5F*Mth.sin(t*Mth.TWO_PI/70F+own));
        paddle.xRot=pitch[PADDLE]-pitch[RUMP]+rad(m[PADDLE_X])+rad(3F)*sway*calm-rad(10F)*lift;
        paddle.yRot=yaw[PADDLE]-yaw[RUMP];

        // ---- THE HEAD: nearly still in the stroke, counter to the body; chewing when it grazes, suckling when it nurses
        float chew=m[BITE]*Mth.sin(t*Mth.TWO_PI/CHEW_TICKS+own);
        head.xRot=restHeadX-pitch[HEAD]*.5F-pitch[BODY]*.6F+rad(m[HEAD_X])+rad(2.5F)*chew-rad(20F)*raised;
        head.yRot=yaw[HEAD]-yaw[BODY]+rad(7F)*look*calm;
        snout.xRot=restSnoutX+rad(m[SNOUT_X])+rad(5F)*chew;

        // ---- THE FLIPPERS: held to the flanks in a cruise, out on the inside of a turn, walking the bed in graze, spread when stranded
        float walk=Mth.sin(t*Mth.TWO_PI/WALK_TICKS+own),walkOther=Mth.sin(t*Mth.TWO_PI/WALK_TICKS+own+Mth.PI);
        float inside=Math.max(0,turn),outside=Math.max(0,-turn);
        flipperL.xRot=restFlipXL-rad(m[FLIP_X])+rad(26F)*m[WALK]*walk+rad(6F)*drift*calm-rad(2F);
        flipperR.xRot=restFlipXR-rad(m[FLIP_X])+rad(26F)*m[WALK]*walkOther+rad(6F)*drift2*calm;
        flipperL.yRot=restFlipYL+rad(m[FLIP_OUT])+rad(30F)*outside+rad(7F)*drift*calm+rad(2F);
        flipperR.yRot=restFlipYR-rad(m[FLIP_OUT])-rad(30F)*inside-rad(7F)*drift2*calm;
    }
}
