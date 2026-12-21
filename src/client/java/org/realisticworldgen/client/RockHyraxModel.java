package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.MeshTransformer;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.RockHyraxRenderState.Pose;
import org.realisticworldgen.client.mob.Gait;

import java.util.Arrays;

/** MORE FAUNA MF-I9. THE ROCK HYRAX, look A "kopje umber" (user pick 2026-11-02, frozen at mf/l9 5fa8dd808): a tailless brown loaf, EIGHT boxes.
 *  Every box, pivot and rest pose is the pick's ({@code RockHyraxCandidates.a()} and {@code young('a')}, copied number for number; the
 *  test {@code theInstallIsThePick} compares them). Units are model units, a model faces -z, the ground is y 24.
 *
 *  <pre>
 *   body        4 x 3 x 7, pitched 8 degrees nose-down, so the loins stand a unit over the withers (SH 4, loins 5)
 *   head        3 x 3 x 2, carried low; the EYES are painted on it (a near-black texel, a cream brow above), never a part
 *   ear x2      1 x 1 x 1 nubs on the crown's back corners, never alike (the left rolled .15)
 *   foreleg x2  1 x 2 x 1, one link each, the hip buried in the barrel
 *   hindleg x2  2 x 3 x 2, the haunch, hip buried
 *  </pre>
 *  The young is the same eight parts built in whole units at a pup's proportions (head 4 x 4 x 3, body 4 x 3 x 6, legs 2 high) and scaled
 *  .5 about the ground by {@link MeshTransformer#scaling}; its skin is its own sheet. There is NO tail part, no jaw and no dorsal plane:
 *  the dorsal spot is painted on the body top.
 *
 *  <h2>How it is posed</h2>
 *  Every {@link Pose} is a vector of offsets from the rest pose (a body height, pitch, roll and yaw, a head height,
 *  pitch, yaw and roll, the four ear angles, and per leg a swing, a hip slide and a splay). {@link RockHyraxRenderState#weight} says how
 *  much of each pose is shown (the renderer eases it over a few ticks, since one model draws every hyrax), and the model adds the poses
 *  up by those weights, so a change of state is a blend and never a snap. The walk and the scurry solve every leg with
 *  {@link Gait#solveOne} off the game's walk position, so a planted foot is dead still.
 *
 *  <h2>The states</h2>
 *  IDLE sits as a loaf (breath, ear flicks and a look round, each on its own period), WALK is quick short steps (Gait WALK), SCURRY the
 *  dash to cover (BOUND, the spine driven off the foot cycle), HOP crouches, springs and lands forefeet first, FEED puts the nose to the
 *  ground and chews, BASK lies flat with the hind legs splayed back, SENTRY sits up on the hind feet nose-up and turns its head slowly,
 *  ALARM is the same held higher with the call's throb, SHELTER is tucked low and peeking, SLEEP a huddled ball with a slow breath, and SING
 *  the male's song with the head raised and nodding to the beat. The pick has no jaw and no dorsal flare, so the call is shown by the head,
 *  the throat's throb and the ears; closed lids cannot be drawn on a painted eye, so SLEEP shows the huddle and the slow breath. */
public final class RockHyraxModel extends EntityModel<RockHyraxRenderState> {
    public static final int TEX_W=64,TEX_H=32;
    /** The walk: Gait WALK, duty .65, 4 units of ground a cycle (1.33 hip heights of the 3-unit haunch). */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,4F);
    /** The scurry: the BOUND, both fore feet then both hind, duty .42, 6 units a cycle. */
    public static final Gait.Cycle SCURRY=new Gait.Cycle(Gait.Pattern.BOUND,Gait.BOUND_DUTY,6F);

    /** Idle channel periods in ticks: breath, left ear, right ear, look, head roll (A6: the least common multiple is far over 400). */
    public static final int[] IDLE_PERIODS={44,97,89,163,211};
    /** The slow breath of a sleeper. */
    public static final int SLEEP_BREATH=90;

    // ---- the parameter vector: offsets from the rest pose ----
    static final int BODY_Y=0,BODY_X=1,BODY_Z=2,BODY_YAW=3,BODY_SCALE=4,HEAD_Y=5,HEAD_X=6,HEAD_YAW=7,HEAD_ROLL=8,
            EAR_LX=9,EAR_LZ=10,EAR_RX=11,EAR_RZ=12,LEG=13,COUNT=LEG+16;
    /** Fore-left, fore-right, hind-left, hind-right; per leg: swing (xRot), hip slide down, hip slide back, splay (zRot). */
    static int leg(int index,int what) {return LEG+index*4+what;}

    /** The pup's gaits are in the layer's own (authoring) units, which the layer's .5 root scale halves in the world: hip height 2, so strides of 3 and 5. */
    public static Gait.Cycle walkCycle(boolean young) {return young?WALK.scaled(.75F):WALK;}
    public static Gait.Cycle scurryCycle(boolean young) {return young?SCURRY.scaled(5F/6F):SCURRY;}
    /** The game multiplies a baby's walk position by three; the pup is drawn at .5, so its authoring-unit feet need two thirds of the game's position
     *  ({@link Gait#babyGround}). */
    public static final float PUP_POS=Gait.babyGround(.5F);

    private final boolean young;
    /** Every offset is in the layer's own units: the pup's root scale takes the .5. */
    private static final float k=1F;
    private final Gait.Cycle walk,scurry;
    private final float lenFore,lenHind;
    private final ModelPart body,head,earLeft,earRight;
    private final ModelPart[] legs=new ModelPart[4];
    private final float bodyY,bodyX,bodyScale,headY,headX,earLZ,earRZ;
    private final float[] legY=new float[4],legZ=new float[4],legX=new float[4];
    private final Gait.Foot foot=new Gait.Foot();
    private final float[] sum=new float[COUNT],one=new float[COUNT];

    public RockHyraxModel(ModelPart root) {this(root,false);}

    public RockHyraxModel(ModelPart root,boolean young) {
        super(root);
        this.young=young;
        walk=walkCycle(young);
        scurry=scurryCycle(young);
        lenFore=2F;
        lenHind=young?2F:3F;
        body=root.getChild("body");
        head=root.getChild("head");
        earLeft=head.getChild("ear_left");
        earRight=head.getChild("ear_right");
        legs[0]=root.getChild("foreleg_left");
        legs[1]=root.getChild("foreleg_right");
        legs[2]=root.getChild("hindleg_left");
        legs[3]=root.getChild("hindleg_right");
        bodyY=body.y;bodyX=body.xRot;bodyScale=body.yScale;headY=head.y;headX=head.xRot;earLZ=earLeft.zRot;earRZ=earRight.zRot;
        for(int i=0;i<4;i++) {legY[i]=legs[i].y;legZ[i]=legs[i].z;legX[i]=legs[i].xRot;}
    }

    // ---------------------------------------------------------------------------------------------------- the layers

    private static void add(PartDefinitionHolder h,String name,String parent,int u,int v,float x,float y,float z,int w,int hh,int d,
                            float px,float py,float pz,float rxDeg,float rzDeg) {
        h.add(name,parent,CubeListBuilder.create().texOffs(u,v).addBox(x,y,z,w,hh,d),
                PartPose.offsetAndRotation(px,py,pz,(float)Math.toRadians(rxDeg),0F,(float)Math.toRadians(rzDeg)));
    }

    /** The adult: look A's eight boxes, a root part's pivot given as a height above the ground (the ground is y 24). */
    public static LayerDefinition createBodyLayer() {
        var h=new PartDefinitionHolder();
        add(h,"body","",0,0,-2F,-1.5F,-3.5F,4,3,7,0F,24F-3F,0F,8F,0F);
        add(h,"head","",0,10,-1.5F,-1.5F,-1F,3,3,2,0F,24F-2F,-4F,0F,0F);
        add(h,"ear_left","head",10,10,-.5F,-.5F,-.5F,1,1,1,1F,-2F,0F,0F,8.6F);
        add(h,"ear_right","head",14,10,-.5F,-.5F,-.5F,1,1,1,-1F,-2F,0F,0F,0F);
        add(h,"foreleg_left","",18,10,-.5F,0F,-.5F,1,2,1,1.25F,24F-2F,-2F,0F,0F);
        add(h,"foreleg_right","",22,10,-.5F,0F,-.5F,1,2,1,-1.25F,24F-2F,-2F,0F,0F);
        add(h,"hindleg_left","",0,16,-1F,0F,-1F,2,3,2,1.25F,24F-3F,2F,0F,0F);
        add(h,"hindleg_right","",8,16,-1F,0F,-1F,2,3,2,-1.25F,24F-3F,2F,0F,0F);
        return LayerDefinition.create(h.mesh,TEX_W,TEX_H);
    }

    /** The pup: the same eight parts in whole units on a ground at 24, scaled .5 about it. */
    public static LayerDefinition createYoungLayer() {
        var h=new PartDefinitionHolder();
        add(h,"body","",0,0,-2F,-1.5F,-3F,4,3,6,0F,24F-2.5F,0F,4F,0F);
        add(h,"head","",0,9,-2F,-2F,-1.5F,4,4,3,0F,24F-2.3F,-4F,0F,0F);
        add(h,"ear_left","head",14,9,-.5F,-.5F,-.5F,1,1,1,1.5F,-2.5F,0F,0F,8.6F);
        add(h,"ear_right","head",18,9,-.5F,-.5F,-.5F,1,1,1,-1.5F,-2.5F,0F,0F,0F);
        add(h,"foreleg_left","",22,9,-.5F,0F,-.5F,1,2,1,1.25F,24F-2F,-1.5F,0F,0F);
        add(h,"foreleg_right","",26,9,-.5F,0F,-.5F,1,2,1,-1.25F,24F-2F,-1.5F,0F,0F);
        add(h,"hindleg_left","",0,16,-1F,0F,-1F,2,2,2,1.25F,24F-2F,1.5F,0F,0F);
        add(h,"hindleg_right","",8,16,-1F,0F,-1F,2,2,2,-1.25F,24F-2F,1.5F,0F,0F);
        return LayerDefinition.create(h.mesh,TEX_W,TEX_H).apply(MeshTransformer.scaling(.5F));
    }

    /** Keeps the parts by name while a layer is built. */
    private static final class PartDefinitionHolder {
        final MeshDefinition mesh=new MeshDefinition();
        final java.util.Map<String,net.minecraft.client.model.geom.builders.PartDefinition> defs=new java.util.HashMap<>();
        PartDefinitionHolder() {defs.put("",mesh.getRoot());}
        void add(String name,String parent,CubeListBuilder cubes,PartPose pose) {
            defs.put(name,defs.get(parent).addOrReplaceChild(name,cubes,pose));
        }
    }

    // ---------------------------------------------------------------------------------------------------- the pose

    @Override public void setupAnim(RockHyraxRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float pos=young?st.walkAnimationPos*PUP_POS:st.walkAnimationPos;
        float drive=Gait.settle(st.walkAnimationSpeed);
        Arrays.fill(sum,0F);
        for(var pose:Pose.values()) {
            float w=st.weight[pose.ordinal()];
            if(w<1e-4F) continue;
            Arrays.fill(one,0F);
            pose(pose,one,st,t,own,pos,drive);
            for(int i=0;i<COUNT;i++) sum[i]+=w*one[i];
        }
        body.y=bodyY+sum[BODY_Y];
        body.xRot=bodyX+sum[BODY_X];
        body.zRot=sum[BODY_Z];
        body.yRot=sum[BODY_YAW];
        body.yScale=bodyScale*(1F+sum[BODY_SCALE]);   // the pup's parts carry the .5 of the layer's scaling
        head.y=headY+sum[HEAD_Y];
        head.xRot=headX+sum[HEAD_X];
        head.yRot=sum[HEAD_YAW];
        head.zRot=sum[HEAD_ROLL];
        earLeft.xRot=sum[EAR_LX];earLeft.zRot=earLZ+sum[EAR_LZ];
        earRight.xRot=sum[EAR_RX];earRight.zRot=earRZ+sum[EAR_RZ];
        for(int i=0;i<4;i++) {
            legs[i].xRot=legX[i]+sum[leg(i,0)];
            legs[i].y=legY[i]+sum[leg(i,1)];
            legs[i].z=legZ[i]+sum[leg(i,2)];
            legs[i].zRot=sum[leg(i,3)];
            // Never a mirrored pair: a hair of toe-out that differs leg to leg.
            legs[i].yRot=(i%2==0?1:-1)*.03F+(i==1?.02F:i==2?-.015F:0F);
            // Interpolating a folded leg's angle and hip height separately drives a toe through the rock.
            float shade=st.weight[Pose.SHADE.ordinal()];
            if(shade>0) {
                var foot=legs[i];
                float length=i<2?lenFore:lenHind,radius=i<2?.5F:1;
                float contact=legY[i]+length*(1-Mth.cos(foot.xRot))-radius*Math.abs(Mth.sin(foot.xRot));
                if(foot.y>contact)foot.y=Mth.lerp(Math.min(1,6*shade),foot.y,contact);
            }
        }
    }

    /** Smooth 0..1..0 window over [lo,hi] of a phase. */
    private static float arc(float p,float lo,float hi) {
        return p<=lo||p>=hi?0F:Mth.sin((p-lo)/(hi-lo)*Mth.PI);
    }

    /** The breath, the ear flicks and the look round, scaled by how much of each this pose keeps. */
    private void life(float[] p,float t,float own,float breath,float ears,float look) {
        float b=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[0]+own);
        p[BODY_SCALE]+=.05F*breath*b;
        p[BODY_Y]+=-.05F*k*breath*b;
        p[HEAD_X]+=.03F*breath*Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[0]+own+.5F);
        float gl=Math.max(0F,Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[1]+own*1.3F))*Math.max(0F,Mth.sin(t*Mth.TWO_PI/331F+own*.7F-1F));
        float gr=Math.max(0F,Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[2]+own*2.2F+2F))*Math.max(0F,Mth.sin(t*Mth.TWO_PI/277F+own*1.9F+1F));
        p[EAR_LZ]+=.55F*ears*gl;p[EAR_LX]+=-.25F*ears*gl;
        p[EAR_RZ]-=.45F*ears*gr;p[EAR_RX]+=-.2F*ears*gr;
        p[HEAD_YAW]+=.30F*look*Math.clamp(Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[3]+own*2F)*3F,-1F,1F);
        p[HEAD_ROLL]+=.04F*look*Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[4]+own*3F);
    }

    /** All four legs off a gait, planted exactly: the foot goes back at the ground's pace, the link points at it. */
    private void gaitLegs(float[] p,Gait.Cycle cycle,float pos,float drive,float clear) {
        for(int i=0;i<4;i++) {
            float len=i<2?lenFore:lenHind;
            Gait.path(foot,cycle.phase(pos,i,4),cycle.duty(),cycle.reach()*drive,len,clear*drive);
            Gait.solveOne(foot,len,0F);
            p[leg(i,0)]+=foot.upper;p[leg(i,1)]+=foot.slideY;p[leg(i,2)]+=foot.slideZ;
        }
    }

    private void legs(float[] p,float fore,float foreDown,float hind,float hindDown,float splay) {
        p[leg(0,0)]+=fore;p[leg(1,0)]+=fore*.92F;
        p[leg(0,1)]+=foreDown;p[leg(1,1)]+=foreDown;
        p[leg(2,0)]+=hind;p[leg(3,0)]+=hind*.95F;
        p[leg(2,1)]+=hindDown;p[leg(3,1)]+=hindDown;
        p[leg(2,3)]+=-splay;p[leg(3,3)]+=splay;
    }

    private void pose(Pose pose,float[] p,RockHyraxRenderState st,float t,float own,float pos,float drive) {
        switch(pose) {
            case IDLE -> {
                life(p,t,own,1F,1F,1F);
                for(int i=0;i<4;i++) p[leg(i,0)]+=.025F*Mth.sin(t*Mth.TWO_PI/301F+own*3.1F+i*1.9F);
            }
            case WALK -> {
                float u=pos/walk.stride(),s=Mth.sin(u*Mth.TWO_PI);
                gaitLegs(p,walk,pos,drive,.9F*k);
                p[BODY_Y]+=-.2F*k*Math.abs(s)*drive;
                p[BODY_X]+=.03F*Mth.sin(2F*u*Mth.TWO_PI+.6F)*drive;
                p[BODY_Z]+=.03F*s*drive;
                p[BODY_YAW]+=.05F*s*drive;
                // The head dips twice a cycle, each dip a beat behind the shoulders, and holds its heading against the body's yaw.
                p[HEAD_X]+=.045F*Mth.sin(2F*u*Mth.TWO_PI-1.1F)*drive;
                p[HEAD_YAW]+=-.04F*s*drive;
                life(p,t,own,.4F*(1F-drive),.5F,0F);
            }
            case SCURRY -> {
                float u=pos/scurry.stride(),spine=Mth.sin(u*Mth.TWO_PI+.8F);
                gaitLegs(p,scurry,pos,drive,1.4F*k);
                // The otter's bound: the spine is driven off the foot cycle, the head a beat behind it.
                p[BODY_X]+=.07F*spine*drive;
                p[BODY_Y]+=(.1F-.06F*(.5F+.5F*spine))*k*drive;
                p[BODY_YAW]+=.04F*Mth.sin(u*Mth.TWO_PI)*drive;
                p[HEAD_X]+=-.08F*drive+.05F*Mth.sin(u*Mth.TWO_PI+.8F-.9F)*drive;
                p[EAR_LZ]+=.25F;p[EAR_RZ]+=-.25F;
            }
            case HOP -> {
                float h=st.hop;
                float crouch=h<.2F?h/.2F:h<.3F?1F-(h-.2F)/.1F:0F;
                float absorb=h>.8F?Mth.sin((h-.8F)/.2F*Mth.PI):0F;
                float foreAir=arc(h,.3F,.8F),hindAir=arc(h,.35F,.95F),air=arc(h,.3F,.8F);
                p[BODY_Y]+=(crouch*.6F+absorb*.4F)*k;
                p[HEAD_Y]+=(crouch*.3F+absorb*.2F)*k;
                p[BODY_X]+=crouch*.06F-air*.2F+absorb*.04F;
                p[HEAD_X]+=-air*.15F;
                // The crouch and the landing keep the feet on the floor; only the air stretches them: hind legs thrown back, fore legs reached
                // forward to land first.
                legs(p,-.9F*foreAir,0F,1.1F*hindAir,0F,0F);
                p[EAR_LZ]+=.3F*air;p[EAR_RZ]+=-.3F*air;
            }
            case FEED -> {
                float chew=Mth.sin(t*Mth.TWO_PI/6F+own);
                float lift=Math.max(0F,Mth.sin(t*Mth.TWO_PI/131F+own*2F)-.75F)/.25F;   // now and then the head comes up to look
                p[HEAD_X]+=.55F*(1F-lift)-.1F*lift+.05F*chew*(1F-lift);
                p[HEAD_Y]+=(.2F+.1F*Math.max(0F,chew))*k*(1F-lift)-.4F*k*lift;
                p[BODY_X]+=.10F;
                p[LEG]+=.1F;p[LEG+4]+=.14F;
                life(p,t,own,.8F,.6F,0F);
            }
            case BASK -> {
                // Flat on the rock: the belly on the floor, the hind legs splayed back, the forelegs forward under the chin.
                p[BODY_Y]+=1.2F*k;
                p[BODY_X]+=-bodyX*.8F;
                p[HEAD_Y]+=.5F*k;
                p[HEAD_X]+=.3F+Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[0]+own)*.02F;
                legs(p,-1.3F,.9F*k,1.3F,1.3F*k,.35F);
                p[EAR_LZ]+=.15F;p[EAR_RZ]+=-.1F;
                life(p,t,own,.9F,.5F,.2F);
            }
            case SENTRY -> {
                p[BODY_X]+=-.56F;
                p[HEAD_Y]+=-3.2F*k;
                p[HEAD_X]+=-.2F;
                p[HEAD_YAW]+=.6F*Mth.sin(t*Mth.TWO_PI/150F+own);
                legs(p,-.45F,-2F*k,0F,0F,0F);
                p[EAR_LX]+=-.1F;p[EAR_RX]+=-.1F;
                life(p,t,own,1F,.5F,0F);
            }
            case ALARM -> {
                p[BODY_X]+=-.62F;
                p[HEAD_Y]+=-3.6F*k;
                p[HEAD_X]+=-.45F+.04F*Mth.sin(t*Mth.TWO_PI/4F);
                p[HEAD_YAW]+=.25F*Mth.sin(t*Mth.TWO_PI/40F+own);
                p[BODY_SCALE]+=.06F*Mth.sin(t*Mth.TWO_PI/5F);
                legs(p,-.55F,-2.2F*k,0F,0F,0F);
                p[EAR_LZ]+=.4F;p[EAR_RZ]+=-.4F;p[EAR_LX]+=-.2F;p[EAR_RX]+=-.2F;
            }
            case SHELTER -> {
                p[BODY_Y]+=.9F*k;
                p[BODY_X]+=-.06F;
                p[HEAD_Y]+=.2F*k;
                p[HEAD_X]+=-.1F;
                p[HEAD_YAW]+=.4F*Mth.sin(t*Mth.TWO_PI/120F+own);
                legs(p,-.6F,.5F*k,.7F,.8F*k,0F);
                life(p,t,own,.8F,.8F,0F);
            }
            case SHADE -> {
                // Tuck the feet on the cooler rock, keeping the head up to watch the opening.
                float glance=Mth.sin(t*Mth.TWO_PI/103+own);
                float flick=Math.max(0,Mth.sin(t*Mth.TWO_PI/47+own));
                p[BODY_Y]+=young?.48F:.7F;
                p[BODY_X]+=-bodyX*.65F;
                p[HEAD_Y]-=.12F+.16F*glance*glance;
                p[HEAD_X]-=.12F+.07F*glance;
                p[HEAD_YAW]+=.51F*glance;
                p[EAR_LZ]+=.15F+.36F*flick*flick;
                p[EAR_RX]-=.12F+.2F*(1-flick);
                legs(p,-.76F,.21F,.99F,young?.06F:.53F,0);
                life(p,t,own,.75F,.45F,0);
            }
            case SLEEP -> {
                float b=Mth.sin(t*Mth.TWO_PI/SLEEP_BREATH+own);
                p[BODY_Y]+=1.3F*k-.06F*k*b;
                p[BODY_X]+=-.1F;
                p[BODY_SCALE]+=.06F*b;
                p[HEAD_Y]+=.9F*k;
                p[HEAD_X]+=.45F;
                p[HEAD_YAW]+=.7F;
                p[HEAD_ROLL]+=.3F;
                legs(p,-1.2F,.9F*k,1.3F,1.3F*k,.3F);
                p[EAR_LZ]+=.3F;p[EAR_RZ]+=-.3F;
            }
            case SING -> {
                float beat=Mth.sin(t*Mth.TWO_PI/5F);
                p[BODY_X]+=-.35F;
                p[HEAD_Y]+=-2F*k;
                p[HEAD_X]+=-.45F+.12F*beat;
                p[BODY_SCALE]+=.06F*Mth.sin(t*Mth.TWO_PI/5F-.5F);
                legs(p,-.3F,-1F*k,0F,0F,0F);
                p[EAR_LZ]+=.15F;p[EAR_RZ]+=-.15F;
            }
        }
    }
}
