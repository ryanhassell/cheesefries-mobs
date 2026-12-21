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
import org.realisticworldgen.fabric.fauna.Hagfish.Pose;

/** MORE FAUNA MF-I14. The HAGFISH, the picked look B (mf/l14 ddc1c67fc), TEN parts on a chain hung off one anchor, the sidewinder's and the
 *  eel's way. Every box, pivot and rest pose is the pick's; only the animation is new. Units are model units (16 to the block), x across,
 *  y down, z back (it faces -z); straightened it runs from the snout at z -4 to the fin fold's tip at z 4, 1 x 1 in section, floating one
 *  unit over the bed (the floor line is y 24).
 *
 *  <pre>
 *  seg0       1x1x1  pivot (0, 22.5, -2)      the first link
 *  head       1x1x2  child of seg0            snout at z -4; counter-yaws as it leads the wave; no eye: the real eyes lie under the skin
 *  barbels_l  3x0x3  child of head, rot z +35 degrees   the two planes make an X of whiskers round the nostril (alpha-cut points)
 *  barbels_r  3x0x3  child of head, rot z -35 degrees
 *  tooth_plate 1x0x1 child of head, pivot (0, .3, -1)   inside the head at rest, rakes out under the snout in FEED
 *  seg1..seg4 1x1x1  each the child of the one before, pivot (0, 0, 1)
 *  fin_fold   0x3x2  child of seg4            the paddle: a plane, reaching 1 past the last link and 1 above and below it
 *  </pre>
 *
 *  <b>Motion.</b> One body, every pose a blend of a few body curves (the sidewinder's way). The swim, the flight, the lie's drift and the
 *  flop are {@link SwimWave#lateral}'s side-to-side travelling wave written to the links' YAW, never to pitch; the knot is a loop that forms
 *  near the tail and slides to the head (one link over another, lifted a whole unit so the faces never fight); the burial lowers the chain
 *  into the bed until only the head and half of the first link show; the shudder of a slime burst is a standing zigzag. A change of pose is
 *  mixed over {@link #EASE_TICKS} ticks by the renderer ({@link HagfishRenderState#prior}, {@link HagfishRenderState#blend}). The rest of
 *  the time it idles: gill pulse, barbel flick, head look and fin ripple, on periods whose least common multiple is far over 400 ticks,
 *  each phased by the UUID's {@code individual}. */
public final class HagfishModel extends EntityModel<HagfishRenderState> {
    public static final int TEX_W=32,TEX_H=16;
    /** The chain's links in order, the fin fold last. */
    public static final String[] LINKS={"seg0","seg1","seg2","seg3","seg4","fin_fold"};
    /** The bed line (the entity's feet) and the height of the link centres at rest. */
    public static final float FLOOR=24F,BODY_Y=22.5F;
    /** Ticks a blend between two poses takes (A7: at least five). */
    public static final float EASE_TICKS=6F;
    /** Idle channel periods, ticks: the gill pulse, the barbel flick, the head look, the fin ripple. */
    public static final int[] IDLE_PERIODS={72,110,150,55};

    /** The spine for {@link SwimWave#lateral}: the snout, the pivots of seg0 to seg4 and the fin fold's tip. Link 0 is the head, links 1 to 5
     *  are seg0 to seg4 (seg4 carries the fin). */
    static final SwimWave.Spine SPINE=new SwimWave.Spine(new float[]{-4,-2,-1,0,1,2,4},
            new float[]{.5F,.5F,.5F,.5F,.5F,.5F,0},new float[]{.5F,.5F,.5F,.5F,.5F,.5F,0},1,-2);
    /** A fish's stroke: little at the snout, a node a quarter of the way back, a sweep of about an eighth of the length at the tail, a wave a
     *  quarter longer than the animal (so the tail is most of a cycle behind the head). */
    static final SwimWave.Shape STROKE=new SwimWave.Shape(.02F,.01F,.12F,.25F,1.25F);
    /** How hard each travelling pose swings (1 is the stroke's own). */
    static final float SWIM_AMP=1.3F,FLEE_AMP=2.4F,FLOP_AMP=2.2F,LIE_DRIFT=.35F;
    /** The knot: the loop's turning is 2 pi over the chain, shared by a gaussian of this width. */
    static final float LOOP_WIDTH=2F,LOOP_LIFT_OFF=.7F,LOOP_LIFT_WIDTH=.5F;
    static final float LOOP_FROM=6.5F,LOOP_TO=-1.8F;
    /** The brace behind the head while it feeds: the loop held centred on seg2 (the head stays straight ahead of it). */
    static final float FEED_LOOP=2F;
    private static final float LOOP_TURN=Mth.TWO_PI/loopWeight();

    private final ModelPart[] link=new ModelPart[6];
    private final ModelPart head,barbelsL,barbelsR,tooth;
    private final float[] y0=new float[6];
    private final float toothY,toothZ;

    public HagfishModel(ModelPart root) {
        super(root);
        ModelPart parent=root;
        for(int i=0;i<link.length;i++) {
            link[i]=parent.getChild(LINKS[i]);
            y0[i]=link[i].y;
            parent=link[i];
        }
        head=link[0].getChild("head");
        barbelsL=head.getChild("barbels_l");
        barbelsR=head.getChild("barbels_r");
        tooth=head.getChild("tooth_plate");
        toothY=tooth.y;toothZ=tooth.z;
    }

    // ---------------------------------------------------------------------------------------------- the picked geometry
    private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,int w,int h,int d,
                                      float px,float py,float pz,float rzDegrees) {
        return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v).addBox(x,y,z,w,h,d),
                PartPose.offsetAndRotation(px,py,pz,0F,0F,(float)Math.toRadians(rzDegrees)));
    }

    public static LayerDefinition createBodyLayer() {return LayerDefinition.create(mesh(),TEX_W,TEX_H);}

    /** The picked geometry as a mesh (a test adds a part to a copy to prove a rule catches it). */
    static MeshDefinition mesh() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var seg0=box(root,"seg0",6,0,-.5F,-.5F,0F,1,1,1,0F,22.5F,-2F,0F);
        var head=box(seg0,"head",0,0,-.5F,-.5F,-2F,1,1,2,0F,0F,0F,0F);
        box(head,"barbels_l",0,6,-1.5F,0F,-2F,3,0,3,0F,0F,-2F,35F);
        box(head,"barbels_r",12,6,-1.5F,0F,-2F,3,0,3,0F,0F,-2F,-35F);
        box(head,"tooth_plate",0,10,-.5F,0F,-.5F,1,0,1,0F,.3F,-1F,0F);
        var seg1=box(seg0,"seg1",10,0,-.5F,-.5F,0F,1,1,1,0F,0F,1F,0F);
        var seg2=box(seg1,"seg2",14,0,-.5F,-.5F,0F,1,1,1,0F,0F,1F,0F);
        var seg3=box(seg2,"seg3",18,0,-.5F,-.5F,0F,1,1,1,0F,0F,1F,0F);
        var seg4=box(seg3,"seg4",22,0,-.5F,-.5F,0F,1,1,1,0F,0F,1F,0F);
        box(seg4,"fin_fold",26,0,0F,-1.5F,0F,0,3,2,0F,0F,0F,0F);
        return mesh;
    }

    // ---------------------------------------------------------------------------------------------- the body curves
    /** One pose of the whole body: each link's yaw relative to the one before (the fin fold's too), each link's height above its rest, the
     *  head's yaw, pitch and own height under seg0, how far the tooth plate is out, and how far the barbels sweep. */
    public static final class Frame {
        public final float[] yaw=new float[6],lift=new float[6];
        public float headYaw,headPitch,headY,plate,barbel;
        float feeding,pull;
        static Frame mix(Frame a,Frame b,float k) {
            var f=new Frame();
            for(int i=0;i<6;i++) {f.yaw[i]=Mth.lerp(k,a.yaw[i],b.yaw[i]);f.lift[i]=Mth.lerp(k,a.lift[i],b.lift[i]);}
            f.headYaw=Mth.lerp(k,a.headYaw,b.headYaw);f.headPitch=Mth.lerp(k,a.headPitch,b.headPitch);f.headY=Mth.lerp(k,a.headY,b.headY);
            f.plate=Mth.lerp(k,a.plate,b.plate);f.barbel=Mth.lerp(k,a.barbel,b.barbel);
            f.feeding=Mth.lerp(k,a.feeding,b.feeding);f.pull=Mth.lerp(k,a.pull,b.pull);
            return f;
        }
    }

    private static float loopWeight() {
        float sum=0;
        for(int i=-3;i<8;i++) sum+=(float)Math.exp(-((i-2F)*(i-2F))/LOOP_WIDTH);
        return sum;
    }
    private static float smooth(float x) {x=Math.clamp(x,0F,1F);return x*x*(3-2*x);}

    /** The links' absolute headings of the travelling wave at this phase, into relative yaws: {@code yaw[0..4]} seg0 to seg4, {@code yaw[5]} the
     *  fin fold's own small extra flex, and the head's yaw returned. */
    static float wave(float phase,float amplitude,float[] yaw) {
        float[] abs=new float[6],pitch=new float[6];
        SwimWave.lateral(SPINE,SwimWave.stroke(SPINE,STROKE,phase,amplitude),abs,pitch);
        yaw[0]=abs[1];
        for(int i=1;i<5;i++) yaw[i]=abs[i+1]-abs[i];
        yaw[5]=.3F*yaw[4];
        return abs[0]-abs[1];
    }

    /** The loop of the knot: {@code c} is the link it is centred on (the tail at 4.3, the head at .3), {@code fade} lets it grow and go. */
    static void loop(float c,float fade,float[] yaw,float[] lift) {
        for(int i=0;i<5;i++) yaw[i]+=LOOP_TURN*(float)Math.exp(-((i-c)*(i-c))/LOOP_WIDTH)*fade;
        // the links behind the loop's centre ride a unit over the ones in front, so no two boxes share a plane
        for(int i=0;i<6;i++) lift[i]+=-fade*smooth((i-(c-LOOP_LIFT_OFF))/LOOP_LIFT_WIDTH);
    }
    /** Where the loop is centred, in links from seg0, for a knot travel of 0 (tail) to 1 (head). It starts and ends past the chain, so the
     *  crossing it makes slides a little over 3 units toward the snout while the loop is whole. */
    static float loopAt(float knot) {return LOOP_FROM+(LOOP_TO-LOOP_FROM)*knot;}

    /** The pose {@code pose} asks of the body, with everything the render state carries. */
    public static Frame frame(Pose pose,HagfishRenderState st) {
        var f=new Frame();
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI,w=st.wave+own;
        float phase=Mth.positiveModulo(w,Mth.TWO_PI);
        switch(pose) {
            case LIE -> {
                // a loose, uneven S, a slow wave drifting down it; the body rests on the bed
                float[] lie={.42F,-.5F,.55F,-.3F,.38F,.2F};
                float scale=.85F+.3F*st.individual;
                for(int i=0;i<6;i++) f.yaw[i]=lie[i]*scale;
                float[] drift=new float[6];
                float head=wave(phase,LIE_DRIFT,drift);
                for(int i=0;i<6;i++) f.yaw[i]+=drift[i];
                for(int i=0;i<6;i++) f.lift[i]=.9F;
                f.headYaw=-.2F+head;
            }
            case BURIED -> {
                // lowered into the bed: the head level on the bed line, half of seg0 out, everything else under it
                float b=Math.clamp(st.buried,0F,1F);
                float[] under={1.5F,2.1F,2.7F,3F,3F,3F};
                float[] drift=new float[6];
                float head=wave(phase,.12F,drift);
                for(int i=0;i<6;i++) {f.lift[i]=under[i]*b;f.yaw[i]=drift[i]*(1-.6F*b);}
                f.headYaw=.12F*Mth.sin(Mth.TWO_PI*t/150F+own)+head*.5F;
                f.headY=-.5F*b;
            }
            case SWIM -> {
                float head=wave(phase,SWIM_AMP,f.yaw);
                f.headYaw=head;
                float bob=.25F*Mth.sin(w);
                for(int i=0;i<6;i++) f.lift[i]=bob;
                f.barbel=.12F*Mth.sin(w*2F+1F);
            }
            case FLEE -> {
                float head=wave(phase,FLEE_AMP,f.yaw);
                f.headYaw=head;
                float bob=.15F*Mth.sin(w);
                for(int i=0;i<6;i++) f.lift[i]=bob;
                f.barbel=.25F*Mth.sin(w*2F);
            }
            case FEED -> {
                // snout to the food, the tooth plate out and back on each bite, a crossing braced behind the head
                // A previous FEED frame can still be blended during a strike. Release the grip immediately.
                float bitePhase=st.pose==Pose.FEED?Math.clamp(st.bite,0F,1F):0F;
                float bite=Mth.sin(Mth.PI*bitePhase);
                float k=Math.clamp(st.knot,0F,1F);
                loop(FEED_LOOP,smooth(k*4F),f.yaw,f.lift);
                for(int i=0;i<6;i++) f.lift[i]+=.5F;
                f.yaw[0]+=.15F*Mth.sin(w);
                f.headYaw=-.5F*f.yaw[0];
                // Grip at half a bite, draw back against the formed knot, then release before the phase resets.
                f.feeding=1F;
                f.pull=smooth((k-.25F)/.35F)*smooth((bitePhase-.5F)/.2F)*smooth((.94F-bitePhase)/.24F);
                f.headPitch=.17F+.03F*bite-.025F*f.pull;
                f.plate=bite;
                f.barbel=-.335F-.08F*bite+.05F*f.pull;
            }
            case SLIME -> {
                // the shudder of a burst: a standing zigzag down the whole body, sharp
                float s=Mth.sin(st.wave*2F+own);
                for(int i=0;i<5;i++) f.yaw[i]=(i%2==0?1:-1)*(.3F+.05F*i)*s;
                f.yaw[5]=-.3F*f.yaw[4];
                f.headYaw=-.5F*f.yaw[0];
                f.barbel=.3F*Mth.sin(st.wave*2F+own+1F);
                for(int i=0;i<6;i++) f.lift[i]=.25F*Mth.abs(s);
            }
            case KNOT -> {
                // 40 ticks: a loop forms near the tail and slides to the head, then the body runs straight
                float k=Math.clamp(st.knot,0F,1F);
                float fade=Math.min(1F,k*5F)*Math.min(1F,(1F-k)*5F);
                loop(loopAt(k),fade,f.yaw,f.lift);
                f.headYaw=-.5F*f.yaw[0];
            }
            case FLOP -> {
                // out of the water the renderer lays it on its side: the yaw becomes an arch, side to side along the ground
                float head=wave(phase,FLOP_AMP,f.yaw);
                f.headYaw=head;
            }
        }
        // the idle life, always: the gill pulse, the barbel flick, the head look, the fin ripple
        boolean still=pose==Pose.LIE||pose==Pose.BURIED||pose==Pose.FEED;
        float calm=still?1F:.4F;
        f.headPitch+=calm*.035F*Mth.sin(Mth.TWO_PI*t/IDLE_PERIODS[0]+own);
        f.barbel+=calm*.09F*Mth.sin(Mth.TWO_PI*t/IDLE_PERIODS[1]+own*1.3F);
        f.headYaw+=calm*.1F*Mth.sin(Mth.TWO_PI*t/IDLE_PERIODS[2]+own*.7F);
        f.yaw[5]+=calm*.12F*Mth.sin(Mth.TWO_PI*t/IDLE_PERIODS[3]+own*1.7F);
        return f;
    }

    /** The pose the state is in, mixed with the one it came from while {@link HagfishRenderState#blend} runs. */
    public static Frame blended(HagfishRenderState st) {
        var now=frame(st.pose,st);
        if(st.prior==st.pose||st.blend>=1F) return now;
        float k=smooth(st.blend);
        return Frame.mix(frame(st.prior,st),now,k);
    }

    @Override public void setupAnim(HagfishRenderState st) {
        super.setupAnim(st);
        apply(blended(st));
    }

    /** The straight neutral pose of the pick (the studio's {@code rest}): nothing bent, nothing lifted. */
    public void straighten() {
        super.setupAnim(new HagfishRenderState());
        apply(new Frame());
    }

    /** Writes a frame into the links: a child carries its parent's height, so each link's own offset is the difference. */
    void apply(Frame f) {
        for(int i=0;i<link.length;i++) {
            link[i].yRot=f.yaw[i];
            link[i].y=y0[i]+f.lift[i]-(i==0?0F:f.lift[i-1]);
        }
        head.yRot=f.headYaw;
        if(f.pull>0) {
            // Flex the two links in front of seg2. Subtract their change in reach at the root so the
            // crossing stays planted. Counter-turn the head to keep its grip facing the food.
            float a=f.yaw[0],b=a+f.yaw[1],da=.28F*f.pull,db=.49F*f.pull;
            link[0].x+=Mth.sin(a)-Mth.sin(a+da)+Mth.sin(b)-Mth.sin(b+db);
            link[0].z+=Mth.cos(a)-Mth.cos(a+da)+Mth.cos(b)-Mth.cos(b+db);
            link[0].yRot+=da;
            link[1].yRot+=db-da;
            link[2].yRot-=db;
            head.yRot-=da;
        }
        head.xRot=f.headPitch;
        // the head is the child of seg0; buried, it stays level on the bed line while seg0 sinks
        head.y=f.headY;
        barbelsL.zRot=(float)Math.toRadians(35)+f.barbel;
        barbelsR.zRot=-(float)Math.toRadians(35)-f.barbel;
        // Roll the paddle clear of the front link as the knot tightens.
        link[5].zRot=.44F*f.feeding;
        // Spread the barbels just above the bed and rake the plate nearly parallel to it.
        barbelsL.xRot=barbelsR.xRot=-.22F*f.feeding;
        tooth.z=toothZ-1.4F*f.plate;
        tooth.y=toothY+.08F*f.plate;
        tooth.xRot=-.75F*f.headPitch*f.plate;
    }
}
