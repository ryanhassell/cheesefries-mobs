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
import org.realisticworldgen.fabric.fauna.SnowshoeHare;
import org.realisticworldgen.fabric.fauna.SnowshoeHare.State;

import java.util.HashMap;

/** MF-I6. THE SNOWSHOE HARE, look A of the pick (mf/l6 b6f144c55, copied: every box, pivot and rest pose is the candidate's).
 *  Whole-unit boxes, 1 texel per unit, texture 32 x 32. Heights are above the ground, z from the nose (-3.5) to the rump (+3.5).
 *  Rows: part (parent) WxHxL, box min corner (x, up, z), pivot (x, up, z), rotation in degrees.
 *
 *  <pre>
 *  ADULT, 9 parts. HBL 7, SH about 3.5, rump 4, hind foot 3 (the identity: long flat pale feet).
 *    head     (root)   3x3x2  (-1.5,1.8,-3.5) pv (0,2.3,-1.5)
 *    ear_l/r  (head)   1x2x1  (0|-1,4.3,-2.5) pv (+-.5,4.3,-2) rot (-18, 0, +12|-18)
 *    body     (root)   2x2x4  (-1,1.7,-2) pv (0,2.7,0) rot (8,0,0), rump up
 *    haunch   (root)   3x3x3  (-1.5,1,.5) pv (0,2.5,2)
 *    foreleg  (root)   1x2x1  (.5|-1.5,0,-2) pv (+-1,1.6,-1.5)
 *    foot     (haunch) 2x1x3  (0|-2,0,0) pv (+-1,1,3) yaw 6 toes out
 *  LEVERET, 8 parts, its own rig (not a scaled adult): head 3x2x2, ears 1x1x1, body 2x2x3, forelegs 1x1x1, feet 1x1x2 (no haunch).
 *  </pre>
 *
 *  THE GAIT. HOP and BOLT are {@link Gait.Pattern#BOUND}: both fore feet, then both hind. The pose is driven by the walk position through
 *  {@link Gait.Cycle#phase}; each foot swings forward in the air, is planted for the cycle's duty and travels back; the body is
 *  carried up in the gap and the spine arches off the same cycle. The poser keeps every sole at or above the floor ({@link #keepAbove}).
 *  Every other state is a pose, and a change of state is eased: the render state carries the state, the one it left and how far across
 *  it is ({@link SnowshoeHareRenderState#mix}). The eyes are painted, the tail is painted (TL 0): no part is named for either. */
public final class SnowshoeHareModel extends EntityModel<SnowshoeHareRenderState> {
    public static final int TEX=32;
    /** The head follows the spine's arch this many turns of the cycle later. */
    public static final float HEAD_LAG=.12F;
    /** HOP: a slow bound, the hind feet landing about level with the fore. BOLT: the bound at the standard duty, a long flight. */
    public static final Gait.Cycle HOP=new Gait.Cycle(Gait.Pattern.BOUND,.50F,10F),BOLT=new Gait.Cycle(Gait.Pattern.BOUND,Gait.BOUND_DUTY,22F);

    private record P(String name,String parent,int u,int v,int w,int h,int d,float x0,float y0,float z0,
                     float px,float py,float pz,float rx,float ry,float rz) {}

    private static P p(String n,String par,int u,int v,int w,int h,int d,float x0,float y0,float z0,float px,float py,float pz,float rx,float ry,float rz) {
        return new P(n,par,u,v,w,h,d,x0,y0,z0,px,py,pz,rx,ry,rz);
    }

    private static final P[] ADULT={
        p("head","",0,0,3,3,2, -1.5F,1.8F,-3.5F, 0,2.3F,-1.5F, 0,0,0),
        p("ear_l","head",22,0,1,2,1, 0F,4.3F,-2.5F, .5F,4.3F,-2F, -18,0,12),
        p("ear_r","head",26,0,1,2,1, -1F,4.3F,-2.5F, -.5F,4.3F,-2F, -18,0,-18),
        p("body","",10,0,2,2,4, -1F,1.7F,-2F, 0,2.7F,0, 8,0,0),
        p("haunch","",0,6,3,3,3, -1.5F,1F,.5F, 0,2.5F,2F, 0,0,0),
        p("foreleg_l","",22,6,1,2,1, .5F,0F,-2F, 1F,1.6F,-1.5F, 0,0,0),
        p("foreleg_r","",26,6,1,2,1, -1.5F,0F,-2F, -1F,1.6F,-1.5F, 0,0,0),
        p("foot_l","haunch",12,6,2,1,3, 0F,0F,0F, 1F,1F,3F, 0,-6,0),
        p("foot_r","haunch",0,12,2,1,3, -2F,0F,0F, -1F,1F,3F, 0,6,0)};

    private static final P[] LEVERET={
        p("head","",0,0,3,2,2, -1.5F,1.5F,-2.5F, 0,2F,-.5F, 0,0,0),
        p("ear_l","head",20,0,1,1,1, 0F,3.25F,-1.5F, .5F,3.25F,-1F, -12,0,10),
        p("ear_r","head",24,0,1,1,1, -1F,3.25F,-1.5F, -.5F,3.25F,-1F, -12,0,-16),
        p("body","",10,0,2,2,3, -1F,1F,-1F, 0,2F,.5F, 0,0,0),
        p("foreleg_l","",0,5,1,1,1, .5F,0F,-1F, 1F,1F,-.5F, 0,0,0),
        p("foreleg_r","",4,5,1,1,1, -1.5F,0F,-1F, -1F,1F,-.5F, 0,0,0),
        p("foot_l","",8,5,1,1,2, .5F,0F,.5F, 1F,1F,2.5F, 0,0,0),
        p("foot_r","",14,5,1,1,2, -1.5F,0F,.5F, -1F,1F,2.5F, 0,0,0)};

    public static LayerDefinition createBodyLayer() {return layer(ADULT);}
    public static LayerDefinition createLeveretLayer() {return layer(LEVERET);}

    /** The adult's part names and the leveret's, for the tests (the pick's name sets). */
    public static final java.util.Set<String> ADULT_PARTS=names(ADULT),LEVERET_PARTS=names(LEVERET);
    private static java.util.Set<String> names(P[] rows) {
        var out=new java.util.LinkedHashSet<String>();
        for(P r:rows) out.add(r.name());
        return java.util.Collections.unmodifiableSet(out);
    }

    private static LayerDefinition layer(P[] rows) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var pivots=new HashMap<String,float[]>();
        defs.put("",mesh.getRoot());
        pivots.put("",new float[]{0F,24F,0F});
        for(P r:rows) {
            float[] pp=pivots.get(r.parent());
            float top=r.y0()+r.h();
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v())
                    .addBox(r.x0()-r.px(),-(top-r.py()),r.z0()-r.pz(),r.w(),r.h(),r.d());
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px()-pp[0],-(r.py()-pp[1]),r.pz()-pp[2],
                            (float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
            pivots.put(r.name(),new float[]{r.px(),r.py(),r.pz()});
        }
        return LayerDefinition.create(mesh,TEX,TEX);
    }

    // ------------------------------------------------------------------------------------------------ the rig

    private static final int ROOT=0,HEAD=1,BODY=2,EAR_L=3,EAR_R=4,HAUNCH=5,FORE_L=6,FORE_R=7,FOOT_L=8,FOOT_R=9,N=10;
    /** Channels of one part's pose: dy (up is negative, as ModelPart.y), rx, ry, rz as deltas from the rest. */
    private static final int CH=4;

    private final ModelPart[] part=new ModelPart[N];
    private final float[] restY=new float[N],restZ=new float[N],restRx=new float[N],restRy=new float[N],restRz=new float[N];
    private final boolean young;
    private final float lift;
    private final float[] now=new float[N*CH],from=new float[N*CH];

    public SnowshoeHareModel(ModelPart root,boolean leveret) {
        super(root);
        young=leveret;
        lift=leveret?.7F:1F;
        part[ROOT]=root;
        part[HEAD]=root.getChild("head");
        part[BODY]=root.getChild("body");
        part[EAR_L]=part[HEAD].getChild("ear_l");
        part[EAR_R]=part[HEAD].getChild("ear_r");
        part[HAUNCH]=root.hasChild("haunch")?root.getChild("haunch"):null;
        part[FORE_L]=root.getChild("foreleg_l");
        part[FORE_R]=root.getChild("foreleg_r");
        ModelPart hind=part[HAUNCH]==null?root:part[HAUNCH];
        part[FOOT_L]=hind.getChild("foot_l");
        part[FOOT_R]=hind.getChild("foot_r");
        for(int i=0;i<N;i++) if(part[i]!=null) {
            var m=part[i];
            restY[i]=m.y;restZ[i]=m.z;restRx[i]=m.xRot;restRy[i]=m.yRot;restRz[i]=m.zRot;
        }
    }

    /** The named part, for the studio's poser and the tests. */
    public ModelPart part(String name) {
        return switch(name) {
            case "head"->part[HEAD];case "body"->part[BODY];case "ear_l"->part[EAR_L];case "ear_r"->part[EAR_R];
            case "haunch"->part[HAUNCH];case "foreleg_l"->part[FORE_L];case "foreleg_r"->part[FORE_R];
            case "foot_l"->part[FOOT_L];case "foot_r"->part[FOOT_R];default->null;
        };
    }

    // ------------------------------------------------------------------------------------------------ the gait

    /** Where in its step a leg is at the cycle position {@code u} (turns of the cycle), 0 to 1 from the moment its foot lands. */
    public static float legPhase(Gait.Cycle cycle,float u,int leg) {
        float ph=u+cycle.pattern().foot(leg);
        return ph-(float)Math.floor(ph);
    }

    /** The foot's fore-aft position in its swing: +1 at touchdown (forward), -1 at lift-off (back), then forward again in the air. */
    public static float swing(float phase,float duty) {
        return phase<duty?1F-2F*phase/duty:-1F+2F*(phase-duty)/(1F-duty);
    }

    /** True while the foot of this leg is on the ground at cycle position {@code u}. */
    public static boolean planted(Gait.Cycle cycle,float u,int leg) {return legPhase(cycle,u,leg)<cycle.duty();}

    /** How far the body is carried up at {@code u}, 0 to 1: a hump across the flight, the gap in which no foot is down. */
    public static float flight(Gait.Cycle cycle,float u) {
        float land=1F-cycle.pattern().foot(2);              // the first hind foot lands here
        float from=cycle.duty()-.10F,to=land+.04F;
        float f=u-(float)Math.floor(u);
        if(f<from||f>to) return 0F;
        float s=Mth.sin(Mth.PI*(f-from)/(to-from));
        return s*s;
    }

    /** The pose-time offset (model units, up is negative, zero when nothing is under the ground) that keeps the sole of a limb at or
     *  above its resting ground level. {@code links} are the pivot offsets (down, back) of each link of the chain from the root to the
     *  limb, {@code ang} their rotations about x, {@code depth} the box below the limb's pivot, {@code za} and {@code zb} the box's z
     *  span from the pivot, {@code halfW} its half width, {@code yaw} the limb's own yaw, {@code up} how far the root has lifted. Zero at
     *  every rest pose. */
    static float keepAbove(float[][] links,float[] ang,float depth,float za,float zb,float halfW,float yaw,float up) {
        int n=links.length;
        float y=0,rest=0,th=0;
        for(int i=0;i<n-1;i++) {
            y+=links[i][0]*Mth.cos(th)-links[i][1]*Mth.sin(th);
            rest+=links[i][0];
            th+=ang[i];
        }
        float thUp=th;
        y+=links[n-1][0]*Mth.cos(thUp)-links[n-1][1]*Mth.sin(thUp);
        rest+=links[n-1][0];
        float a=ang[n-1],ca=Mth.cos(a),sa=Mth.sin(a),cy=Mth.cos(yaw),sy=Mth.sin(yaw);
        float low=-1e9F;
        for(float zl:new float[]{za,zb}) for(float xl:new float[]{-halfW,halfW}) {
            float y1=depth*ca-zl*sa,z1=depth*sa+zl*ca;
            float zp=-xl*sy+z1*cy;
            low=Math.max(low,y+y1*Mth.cos(thUp)-zp*Mth.sin(thUp));
        }
        float pen=Math.max(0F,low-up-(rest+depth));
        return -pen/Mth.cos(thUp);
    }

    // ------------------------------------------------------------------------------------------------ the poses

    private void clear(float[] pose) {java.util.Arrays.fill(pose,0F);}
    private void set(float[] pose,int p,float dy,float rx,float ry,float rz) {
        pose[p*CH]=dy;pose[p*CH+1]=rx;pose[p*CH+2]=ry;pose[p*CH+3]=rz;
    }

    /** A wave of {@code period} ticks, shifted by {@code off} turns: every idle channel's period divides 400 (breath 50, a look 80, an ear
     *  100, a nose twitch 25, a chew 10, a fast breath 20, a slow one 200), so a cycle of any state closes and the periods' lcm is 400. */
    static float wave(float age,float period,float off) {return Mth.sin(Mth.TWO_PI*(age/period+off));}
    /** The periods of the standing channels, ticks (breath, look, ear, nose). */
    public static final int[] IDLE_PERIODS={50,80,100,25};

    /** The pose of {@code st} (deltas from the alert stand) for a render state, written into {@code out}. */
    private void pose(State st,SnowshoeHareRenderState s,float[] out) {
        clear(out);
        float age=s.ageInTicks,ind=s.individual;
        float ia=.75F+.5F*ind;                                  // a hare's own amplitude
        switch(st) {
            case HOP,BOLT -> hop(st==State.BOLT,s,out);
            case FREEZE -> {
                set(out,BODY,1.0F*lift,.12F+.03F*wave(age,20F,ind),0,0);
                set(out,HEAD,1.5F*lift,.25F,0,0);
                set(out,EAR_L,0,-1.2F,0,-.1F);set(out,EAR_R,0,-1.3F,0,.1F);
                if(part[HAUNCH]!=null) {set(out,HAUNCH,1.0F*lift,0,0,0);set(out,FOOT_L,-1.0F*lift,0,0,0);set(out,FOOT_R,-1.0F*lift,0,0,0);}
                set(out,FORE_L,0,.3F,0,0);set(out,FORE_R,0,.3F,0,0);
            }
            case WATCH,THUMP -> {
                // sits up on the haunches: the front reared, the head high, the ears up and apart, the forelegs hanging
                set(out,BODY,-.3F*lift,-.55F+.015F*ia*wave(age,40F,ind),0,0);
                set(out,HEAD,-.8F*lift,-.35F+.03F*ia*wave(age,80F,ind),.12F*ia*wave(age,80F,ind+.25F),0);
                set(out,EAR_L,0,.35F,0,.30F);set(out,EAR_R,0,.30F,0,-.32F);
                // Keep the haunch level. Pitching this parent would push both long toes through the snow.
                set(out,FORE_L,-.3F*lift,-.35F,0,0);set(out,FORE_R,-.3F*lift,-.30F,0,0);
                if(st==State.THUMP) {
                    // Lift twice, touching down on ticks 3 and 7 with a tick of planted rest after each.
                    float t=s.phase*SnowshoeHare.THUMP_TICKS;
                    float beat=Mth.sin(Mth.PI*Math.min(t%4F/3F,1F));
                    beat*=beat;
                    set(out,FOOT_L,-.35F*lift*beat,-.9F*beat,0,0);
                }
            }
            case GRAZE -> {
                set(out,BODY,.3F*lift,.35F,0,0);
                set(out,HEAD,1.1F*lift,.95F+.05F*wave(age,10F,0F),0,0);          // the jaw chewing: a quick small nod
                set(out,EAR_L,0,-.5F,0,0);set(out,EAR_R,0,-.45F,0,.05F);
                set(out,FORE_L,0,-.15F,0,0);set(out,FORE_R,0,-.15F,0,0);
            }
            case BROWSE -> {
                // stretched up on the hind feet, the forelegs on the stem, the mouth at the height of a bush
                set(out,BODY,-.8F*lift,-.8F,0,0);
                set(out,HEAD,-1.4F*lift,-.55F+.05F*wave(age,10F,0F),0,0);
                set(out,EAR_L,0,.2F,0,.2F);set(out,EAR_R,0,.15F,0,-.2F);
                // Keep both long feet flat under the rising chest, as in WATCH.
                set(out,FORE_L,-.7F*lift,-1.1F,0,0);set(out,FORE_R,-.7F*lift,-1.0F,0,0);
            }
            case FORM,SLEEP -> {
                // the hunched loaf: down on the belly, the feet tucked flat under the haunch, the ears laid on the back
                float period=st==State.SLEEP?200F:100F;
                set(out,BODY,.9F*lift,.12F+.03F*ia*wave(age,period,ind),0,0);
                set(out,HEAD,1.0F*lift,.55F,0,0);
                set(out,EAR_L,0,-.9F,0,-.05F);set(out,EAR_R,0,-.95F,0,.05F);
                if(part[HAUNCH]!=null) {set(out,HAUNCH,.7F*lift,0,0,0);set(out,FOOT_L,-.7F*lift,0,0,0);set(out,FOOT_R,-.7F*lift,0,0,0);}
                set(out,FORE_L,0,.7F,0,0);set(out,FORE_R,0,.7F,0,0);
            }
            default -> { // IDLE: the alert stand, four channels (breath, a look about, an ear swivel, a nose twitch in the head)
                set(out,BODY,0,.01F*ia*wave(age,IDLE_PERIODS[0],ind),0,0);
                float tw=Math.max(0F,wave(age,IDLE_PERIODS[3],ind*3F));
                set(out,HEAD,0,.03F*ia*wave(age,IDLE_PERIODS[0],ind)+.025F*tw,.10F*ia*wave(age,IDLE_PERIODS[1],ind+.2F),0);
                set(out,EAR_L,0,0,0,.12F*ia*Math.max(0F,wave(age,IDLE_PERIODS[2],ind*2F)));
                set(out,EAR_R,0,.05F*wave(age,IDLE_PERIODS[2],ind*3F),0,-.05F*wave(age,IDLE_PERIODS[2],ind*3F));
            }
        }
    }

    private void hop(boolean bolt,SnowshoeHareRenderState s,float[] out) {
        Gait.Cycle cycle=bolt?BOLT:HOP;
        float u=s.walkAnimationPos/cycle.stride();
        float air=flight(cycle,u);
        float amp=bolt?1F:.8F;
        float up=air*(bolt?2.6F:2.0F)*lift;
        float duty=cycle.duty();
        float xFl=swing(legPhase(cycle,u,0),duty),xFr=swing(legPhase(cycle,u,1),duty);
        float xHl=swing(legPhase(cycle,u,2),duty),xHr=swing(legPhase(cycle,u,3),duty);
        float arch=Mth.sin(Mth.TWO_PI*(u-duty*.5F));      // the spine arches off the same cycle
        set(out,ROOT,-up,0,0,0);
        set(out,BODY,0,.16F*amp*arch-.1F*air,0,(bolt?.18F:.08F)*s.jink);
        set(out,HEAD,0,.12F*amp*Mth.sin(Mth.TWO_PI*(u-duty*.5F-HEAD_LAG)),0,0);   // the head follows the spine a beat later
        float flat=bolt?-1.25F:-.7F*air;                      // the ears: flat along the back in a bolt, a lift in a hop
        set(out,EAR_L,0,flat-.2F*air,0,0);set(out,EAR_R,0,flat-.3F*air,0,0);
        float sole=young?1F:1.6F;
        float[] foreX={xFl,xFr},hindX={xHl,xHr};
        for(int side=0;side<2;side++) {
            int fp=side==0?FORE_L:FORE_R;
            float ang=-.8F*amp*foreX[side]*(side==0?1F:.9F);
            set(out,fp,keepAbove(new float[][]{{restY[fp],restZ[fp]}},new float[]{ang},sole,-.5F,.5F,0F,0F,up),ang,0,0);
        }
        float hAng=-.55F*amp,fAng=.45F*amp;
        for(int side=0;side<2;side++) {
            int fp=side==0?FOOT_L:FOOT_R;
            float h=hAng*hindX[side]*(side==0?1F:.9F),f=part[HAUNCH]==null?-h*.9F:fAng*hindX[side]*(side==0?1F:.9F);
            float[][] links;float[] ang;
            if(part[HAUNCH]!=null) {
                links=new float[][]{{restY[HAUNCH],restZ[HAUNCH]},{restY[fp],restZ[fp]}};
                ang=new float[]{h,f};
            } else {
                links=new float[][]{{restY[fp],restZ[fp]}};
                ang=new float[]{f};
            }
            if(side==0&&part[HAUNCH]!=null) set(out,HAUNCH,0,h,0,0);
            float toe=young?-2F:-3F;
            set(out,fp,keepAbove(links,ang,1F,toe,0F,young?.5F:1F,restRy[fp],up),f,0,0);
        }
    }

    /** A loose loaf with an occasional listening ear. Sit up for the snack,
     * flick each ear separately, nibble, then give the nose a final twitch. */
    private void companion(SnowshoeHareRenderState s) {
        var pet=s.companion;
        float meal=pet.meal(),rest=pet.rest*(1-meal),weight=meal+rest;
        if(weight<=0)return;
        float tick=wave(s.ageInTicks,100,s.individual);
        float listen=Math.max(0,(tick-.72F)/.28F);
        float chew=meal*(pet.beat(.31F,.08F)+pet.beat(.46F,.07F)+pet.beat(.60F,.06F));
        float twitch=meal*(pet.beat(.74F,.04F)+pet.beat(.83F,.04F));
        float left=meal*pet.beat(.23F,.13F),right=meal*pet.beat(.42F,.13F);
        // 'from' is free once the gait has been blended. Keep the feet stationary
        // under the haunch and bring only the front paws up off the floor.
        clear(from);
        set(from,BODY,lift*(.58F*rest-.30F*meal),.05F*rest-.44F*meal,0,0);
        set(from,HEAD,lift*(.80F*rest-.56F*meal+.15F*chew-.08F*twitch),
                .19F*rest-.15F*meal+.21F*chew-.10F*twitch,.14F*rest,.13F*(left-right));
        set(from,EAR_L,0,-.85F*rest+.26F*meal-.74F*left,0,.18F*meal);
        set(from,EAR_R,0,(-.98F+.47F*listen)*rest+.31F*meal-.84F*right,0,-.24F*meal);
        set(from,HAUNCH,.51F*rest,0,0,0);
        if(!young) {
            set(from,FOOT_L,-.51F*rest,0,0,0);
            set(from,FOOT_R,-.51F*rest,0,0,0);
        }
        set(from,FORE_L,-.49F*meal*lift,-.61F*meal,0,0);
        set(from,FORE_R,-.49F*meal*lift,-.61F*meal,0,0);
        for(int i=0;i<now.length;i++)now[i]=now[i]*(1-weight)+from[i];
    }

    @Override public void setupAnim(SnowshoeHareRenderState s) {
        super.setupAnim(s);
        State cur=s.state==null?State.IDLE:s.state;
        pose(cur,s,now);
        float mix=Math.clamp(s.mix,0F,1F);
        State was=s.from==null?cur:s.from;
        if(mix<1F&&was!=cur) {
            pose(was,s,from);
            for(int i=0;i<now.length;i++) now[i]=Mth.lerp(mix,from[i],now[i]);
        }
        companion(s);
        for(int i=0;i<N;i++) {
            var m=part[i];
            if(m==null) continue;
            m.y=restY[i]+now[i*CH];
            m.xRot=restRx[i]+now[i*CH+1];
            m.yRot=restRy[i]+now[i*CH+2];
            m.zRot=restRz[i]+now[i*CH+3];
        }
    }
}
