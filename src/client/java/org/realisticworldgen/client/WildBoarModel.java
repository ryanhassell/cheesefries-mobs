package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.WildBoarRenderState.Pose;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The grey-faced adult and the striped piglet have separate rigs and UV layouts.
 *  <pre>
 *  adult (SH 13.8, HBL 22): forebody 7x8x9 and hindquarter 6x6x8 laid over one another, skull 6x6x4 pitched 18 deg nose down, snout 4x3x4
 *    (a child of the skull, the wedge), tusk x2 1x3x1 (children of the snout; HIDDEN on the sow), ear x2 2x2x1, leg x4, tail 1x4x1.
 *  piglet (SH 7): forebody 5x5x6, hindquarter 4x4x5, neck 4x5x3, skull 5x5x4, snout 3x3x3, ear x2 2x2x1, leg x4 2x3x2, tail 1x2x1.
 *  </pre>
 *  Zero-thick boxes: none (every box is at least 1 unit in each direction), so there is no flat part to z-fight.
 *
 *  THE POSES. Every state of {@link WildBoarRenderState.Pose} is a row of CHANNELS ({@link #channels}); the renderer hands the model the pose
 *  it is leaving, the pose it is in and how far through the change it is, and the model blends the two rows. The four legs are solved with
 *  {@link Gait#solveOne} in WORLD terms (the legs hang from the root, so the body bobbing never moves a planted foot), the walk's cycle
 *  chosen from the game's walk speed. WALK, TROT and GALLOP are the three gaits (duty .65, .48, .33); ROOT is the signature (head down,
 *  the disc on the ground, the head sweeping); CHARGE holds its tell for the whole 20 ticks and then lowers into the rush.
 *
 *  Not modelled, by design: eyes are painted flush (no part is an eye, and the 13-box cap leaves no lid, so a sleeper's eye stays the
 *  painted texel), the bristles of the crest (painted). */
public final class WildBoarModel extends EntityModel<WildBoarRenderState> {
    public static final int ADULT_W=64,ADULT_H=64,PIGLET_W=64,PIGLET_H=32;

    /** The three gaits as ground per cycle in model units (FAUNA-STANDARD 7 A3: walk 1.1 to 1.6, trot 1.9 to 2.8, gallop 3 to 4.5 times the
     *  standing height 13.8). The piglet's are drawn for the game's x3 baby walk position ({@link #PIGLET_POSITION}). */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,18F),
            TROT=new Gait.Cycle(Gait.Pattern.TROT,Gait.TROT_DUTY,33F),
            GALLOP=new Gait.Cycle(Gait.Pattern.GALLOP,Gait.GALLOP_DUTY,50F);
    /** The game multiplies a baby's walk position by three ({@code LivingEntity.updateWalkAnimation}), so a piglet's cycle is declared at three times
     *  the ground it really covers (a piglet's gaits are half an adult's, SH 7 against 13.8). */
    public static final float PIGLET_POSITION=3F,PIGLET_SIZE=.5F;
    /** The walk speed (the game's walkAnimationSpeed) of the walk, the trot and the flat-out gallop; between them the cycle is blended. */
    public static final float WALK_SPEED=.30F,TROT_SPEED=.55F,GALLOP_SPEED=.95F;

    // ---------------------------------------------------------------- the boxes (the candidate's, copied)

    /** name, parent ("" root), box size w h d, box origin bx by bz, pose px py pz, rotation degrees x and z. */
    record P(String name,String parent,int w,int h,int d,float bx,float by,float bz,float px,float py,float pz,float rx,float rz) {}

    static final P[] ADULT={
        new P("forebody","",7,8,9, -3.5F,-4F,-4.5F, 0F,14.5F,-2.5F, -4F,0F),
        new P("hindquarter","",6,6,8, -3F,-3F,-4F, 0F,14.5F,4F, -6F,0F),
        new P("skull","",6,6,4, -3F,-3F,-4F, 0F,14.5F,-6F, 18F,0F),
        new P("snout","skull",4,3,4, -2F,0F,-8F, 0F,0F,0F, 0F,0F),
        new P("tusk_l","snout",1,3,1, -.5F,-3F,-.5F, 2.5F,2.5F,-5.5F, -18F,15F),
        new P("tusk_r","snout",1,3,1, -.5F,-3F,-.5F, -2.5F,2.5F,-5.5F, -18F,-15F),
        new P("ear_l","skull",2,2,1, -1F,-2F,-.5F, 2F,-3F,-.5F, -18F,15F),
        new P("ear_r","skull",2,2,1, -1F,-2F,-.5F, -2F,-3F,-.5F, -18F,-15F),
        new P("leg_fl","",3,7,3, -1.5F,0F,-1.5F, 2F,17F,-4F, 0F,0F),
        new P("leg_fr","",3,7,3, -1.5F,0F,-1.5F, -2F,17F,-4F, 0F,0F),
        new P("leg_hl","",2,7,3, -1F,0F,-1.5F, 2F,17F,5.5F, 0F,0F),
        new P("leg_hr","",2,7,3, -1F,0F,-1.5F, -2F,17F,5.5F, 0F,0F),
        new P("tail","",1,4,1, -.5F,0F,-.5F, 0F,12.5F,8F, 15F,0F)};

    static final P[] PIGLET={
        new P("forebody","",5,5,6, -2.5F,-2.5F,-3F, 0F,19.5F,-1.5F, 0F,0F),
        new P("hindquarter","",4,4,5, -2F,-2F,-2.5F, 0F,19.5F,2.5F, 0F,0F),
        new P("neck","forebody",4,5,3, -2F,-3F,-5.5F, 0F,0F,0F, 0F,0F),
        new P("skull","",5,5,4, -2.5F,-2.5F,-3.5F, 0F,18F,-5.5F, 8F,0F),
        new P("snout","skull",3,3,3, -1.5F,-.5F,-6F, 0F,0F,0F, 0F,0F),
        new P("ear_l","skull",2,2,1, -1F,-1.5F,-.5F, 1.6F,-2.2F,-1.2F, -20F,18F),
        new P("ear_r","skull",2,2,1, -1F,-1.5F,-.5F, -1.6F,-2.2F,-1.2F, -20F,-18F),
        new P("leg_fl","",2,3,2, -1F,0F,-1F, 1.25F,21F,-3F, 0F,0F),
        new P("leg_fr","",2,3,2, -1F,0F,-1F, -1.25F,21F,-3F, 0F,0F),
        new P("leg_hl","",2,3,2, -1F,0F,-1F, .9F,21F,3.5F, 0F,0F),
        new P("leg_hr","",2,3,2, -1F,0F,-1F, -.9F,21F,3.5F, 0F,0F),
        new P("tail","",1,2,1, -.5F,0F,-.5F, 0F,18.5F,5F, 15F,0F)};

    /** Shelf-packs the boxes' nets (2*(d+w) by d+h) into the texture, tallest first: the layout the picked skins were typed against. */
    static Map<String,int[]> pack(P[] rows,int tw,int th) {
        List<P> order=new ArrayList<>(List.of(rows));
        order.sort(Comparator.comparingInt((P r)->-(r.d()+r.h())).thenComparing(P::name));
        Map<String,int[]> out=new HashMap<>();
        int x=0,y=0,shelf=0;
        for(P r:order) {
            int w=2*(r.d()+r.w()),h=r.d()+r.h();
            if(x+w>tw) {x=0;y+=shelf;shelf=0;}
            if(y+h>th) throw new IllegalStateException("wild boar UV does not fit "+tw+"x"+th+" at "+r.name());
            out.put(r.name(),new int[]{x,y});
            x+=w;shelf=Math.max(shelf,h);
        }
        return out;
    }

    static LayerDefinition layer(P[] rows,int tw,int th) {
        var uv=pack(rows,tw,th);
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        for(P r:rows) {
            int[] o=uv.get(r.name());
            var cubes=CubeListBuilder.create().texOffs(o[0],o[1]).addBox(r.bx(),r.by(),r.bz(),r.w(),r.h(),r.d());
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),r.py(),r.pz(),(float)Math.toRadians(r.rx()),0F,(float)Math.toRadians(r.rz()))));
        }
        return LayerDefinition.create(mesh,tw,th);
    }
    public static LayerDefinition createAdultLayer() {return layer(ADULT,ADULT_W,ADULT_H);}
    public static LayerDefinition createPigletLayer() {return layer(PIGLET,PIGLET_W,PIGLET_H);}

    // ---------------------------------------------------------------- the rig

    /** Channel indices: what a pose does, in model units (y down) and radians. */
    static final int BODY_Y=0,HIND_Y=1,FORE_X=2,HIND_X=3,SKULL_X=4,SKULL_Y=5,SKULL_Z=6,SKULL_YAW=7,TAIL_X=8,TAIL_YAW=9,EAR_Z=10,EAR_X=11,
            FLEG_R=12,FLEG_L=13,HLEG=14,ROLL=15,SNOUT_X=16,LEG_DROP=17,BODY_SWAY=18,BODY_YAW=19,CHANNELS=20;
    /** Periods (ticks) of the idle channels: breath, tail, ear, snout twitch. */
    public static final int[] IDLE_PERIODS={70,89,113,53};
    private static final float BREATH=Mth.TWO_PI/IDLE_PERIODS[0],TAIL_RATE=Mth.TWO_PI/IDLE_PERIODS[1],EAR_RATE=Mth.TWO_PI/IDLE_PERIODS[2],
            TWITCH_RATE=Mth.TWO_PI/IDLE_PERIODS[3];
    /** The rooting cycle: one dig is 70 ticks ({@code DigForageGoal.DIG_TICKS}). */
    public static final int ROOT_TICKS=70;

    private final boolean young;
    private final ModelPart fore,hind,skull,snout,tail,earL,earR,tuskL,tuskR;
    /** Fore-right, fore-left, hind-right, hind-left: the order {@link Gait.Pattern} counts. */
    private final ModelPart[] legs=new ModelPart[4];
    private final float[] legX=new float[4],legY=new float[4],legZ=new float[4];
    private final float foreY,foreX,foreZ,hindY,hindX,skullY,skullX,skullZ,tailX,earLz,earRz,earLx,earRx,tailY;
    private final float legLength,size;
    private final Gait.Foot foot=new Gait.Foot();
    private final float[] from=new float[CHANNELS],to=new float[CHANNELS],mix=new float[CHANNELS];

    public WildBoarModel(ModelPart root) {
        super(root);
        young=!root.getChild("skull").getChild("snout").hasChild("tusk_l");
        fore=root.getChild("forebody");hind=root.getChild("hindquarter");skull=root.getChild("skull");snout=skull.getChild("snout");
        tail=root.getChild("tail");earL=skull.getChild("ear_l");earR=skull.getChild("ear_r");
        tuskL=young?null:snout.getChild("tusk_l");tuskR=young?null:snout.getChild("tusk_r");
        String[] names={"leg_fr","leg_fl","leg_hr","leg_hl"};
        for(int i=0;i<4;i++) {
            legs[i]=root.getChild(names[i]);
            legX[i]=legs[i].x;legY[i]=legs[i].y;legZ[i]=legs[i].z;
        }
        foreY=fore.y;foreX=fore.xRot;foreZ=fore.z;hindY=hind.y;hindX=hind.xRot;skullY=skull.y;skullX=skull.xRot;skullZ=skull.z;
        tailX=tail.xRot;earLz=earL.zRot;earRz=earR.zRot;earLx=earL.xRot;earRx=earR.xRot;tailY=tail.y;
        legLength=young?3F:7F;
        size=young?PIGLET_SIZE:1F;
    }

    /** Whether this is the piglet's layer. */
    public boolean isPiglet() {return young;}

    /** The cycle the model walks in at a walk speed, for the adult (or the piglet: three times the ground, see {@link #PIGLET_POSITION}). */
    public static Gait.Cycle cycle(float walkSpeed,boolean piglet) {
        Gait.Cycle c;
        if(walkSpeed<=WALK_SPEED) c=WALK;
        else if(walkSpeed<TROT_SPEED) c=Gait.Cycle.between((walkSpeed-WALK_SPEED)/(TROT_SPEED-WALK_SPEED),WALK,TROT);
        else if(walkSpeed<GALLOP_SPEED) c=Gait.Cycle.between((walkSpeed-TROT_SPEED)/(GALLOP_SPEED-TROT_SPEED),TROT,GALLOP);
        else c=GALLOP;
        return piglet?c.scaled(PIGLET_SIZE*PIGLET_POSITION):c;
    }
    /** Which of the three gaits a walk speed is in: 0 walk, 1 trot, 2 gallop (what {@code WildBoarRenderState.gait} holds). */
    public static int gaitOf(float walkSpeed) {return walkSpeed<(WALK_SPEED+TROT_SPEED)/2?0:walkSpeed<(TROT_SPEED+GALLOP_SPEED)/2?1:2;}

    private static boolean travels(Pose pose) {return pose==Pose.WALK||pose==Pose.TROT||pose==Pose.GALLOP||pose==Pose.CHARGE||pose==Pose.ALARM||pose==Pose.IDLE;}

    /** One pose as channels. {@code t} is the pose's own clock (ticks), {@code phase} the gait's phase 0 to 1, {@code tell} 0 to 1 through the tell
     *  (1 = the rush), {@code amp} the individual's amplitude. Lengths are scaled by the model's size. */
    private void channels(Pose pose,float[] c,float t,float own,float phase,float tell,float amp) {
        java.util.Arrays.fill(c,0F);
        float u=size;
        float breath=Mth.sin(t*BREATH+own)*amp;
        switch(pose) {
            case IDLE -> {
                c[FORE_X]=.012F*breath;
                c[BODY_Y]=.08F*u*breath;
                c[SKULL_X]=.04F*Mth.sin(t*BREATH-.8F+own);
                c[SKULL_YAW]=.25F*Math.clamp(Mth.sin(t*.023F+own*1.3F)*2.5F,-1F,1F);
                c[TAIL_YAW]=.28F*amp*Mth.sin(t*TAIL_RATE+own);
                c[TAIL_X]=.10F*Mth.sin(t*TAIL_RATE*2F-1F+own);
                c[EAR_Z]=.14F*Math.max(0F,Mth.sin(t*EAR_RATE+own));
                c[SNOUT_X]=.05F*Mth.sin(t*TWITCH_RATE+own)*Math.max(0F,Mth.sin(t*.018F+own));
            }
            case WALK,TROT,GALLOP -> {
                float beat=Mth.sin(phase*Mth.TWO_PI*2F);
                int g=pose==Pose.WALK?0:pose==Pose.TROT?1:2;
                c[BODY_Y]=-(g==0?.25F:g==1?.4F:.2F)*u*Math.abs(Mth.sin(phase*Mth.TWO_PI*(g==2?1F:2F)));
                c[FORE_X]=g==2?.07F*Mth.sin(phase*Mth.TWO_PI+.5F):.015F*beat;
                c[HIND_X]=g==2?-.05F*Mth.sin(phase*Mth.TWO_PI+.5F):0F;
                c[SKULL_X]=(g==0?.04F:g==1?.02F:.14F)*beat*(g==2?.5F:1F)+(g==2?.12F:0F);
                c[SKULL_YAW]=.05F*Mth.sin(phase*Mth.TWO_PI);
                c[TAIL_YAW]=(g==0?.22F:.14F)*Mth.sin(phase*Mth.TWO_PI*2F+1F);
                c[TAIL_X]=g==2?.35F:.1F;
                c[EAR_Z]=g==2?-.1F:0F;
                c[ROLL]=.03F*Mth.sin(phase*Mth.TWO_PI);
            }
            case ROOT -> {
                float tr=t*Mth.TWO_PI/ROOT_TICKS+own;
                // The rooting stroke: the disc is pressed to the ground and held (a plateau), then lifted a little and set down again.
                float press=Math.clamp(Mth.sin(tr*2F)*3F,-1F,1F);
                c[BODY_Y]=1.2F*u;c[HIND_Y]=.3F*u;
                c[FORE_X]=.22F*(young?.5F:1F);c[HIND_X]=.09F*(young?.5F:1F);
                c[SKULL_Y]=(young?.8F:1.1F);
                c[SKULL_X]=.55F+(press-1F)*.07F;
                c[SKULL_YAW]=.18F*Mth.sin(tr);
                c[TAIL_X]=.12F*Mth.sin(tr*2F);
                c[FLEG_R]=-.1F;c[FLEG_L]=-.1F;
                c[EAR_Z]=-.05F;
            }
            case CHEW -> {
                float jaw=Math.abs(Mth.sin(t*1.05F+own));
                c[SKULL_X]=.22F;c[SKULL_Y]=.5F*u;
                c[SNOUT_X]=.11F*jaw;
                c[EAR_Z]=.09F*Mth.sin(t*1.05F+own);
                c[FORE_X]=.03F;c[BODY_Y]=.2F*u;
                c[TAIL_YAW]=.2F*Mth.sin(t*TAIL_RATE*1.7F+own);
                c[SKULL_YAW]=.05F*Mth.sin(t*.12F+own);
            }
            case RUB -> {
                // The upper left shoulder works up the bark, releases slightly and presses again.
                // Its outside corner reaches just inside the .35-block half width, including the
                // shoulder's resting pitch. A sow's collision box scales with the same rig.
                float beat=t*Mth.TWO_PI/20F+own;
                float lift=Mth.sin(beat),press=Mth.cos(beat);
                float lean=.235F+.085F*press;
                c[ROLL]=lean;
                float rim=3.5F*Mth.cos(lean)+(4F*Mth.cos(foreX)-4.5F*Mth.sin(foreX))*Mth.sin(lean);
                c[BODY_SWAY]=5.55F-rim-.17F*(1-press);
                c[BODY_Y]=.32F+.74F*lift;
                c[HIND_Y]=.64F+.21F*Mth.sin(beat-.8F);
                c[SKULL_Y]=.53F*Mth.sin(beat-.45F);
                c[SKULL_X]=-.12F+.09F*lift;
                c[SKULL_YAW]=.17F+.09F*Mth.sin(beat+1F);
                c[TAIL_YAW]=.3F*Mth.sin(beat*2F);c[TAIL_X]=.15F;
                c[EAR_Z]=-.08F+.07F*press;
                c[HLEG]=.08F*Mth.sin(beat+2F);
            }
            case ALARM -> {
                c[SKULL_X]=-.5F;c[SKULL_Y]=-.8F*u;
                c[TAIL_X]=.95F;
                c[EAR_Z]=.12F;c[EAR_X]=-.15F;
                c[FORE_X]=-.03F;c[FLEG_R]=-.05F;c[FLEG_L]=-.05F;
                c[SKULL_YAW]=.12F*Mth.sin(t*.2F+own);
                c[BODY_Y]=-.3F*u;
            }
            case CHARGE -> {
                if(tell<1F) {
                    // THE TELL, held for the whole 20 ticks: head low, tail cocked, ears pinned, a fore foot raking the ground.
                    float rake=Math.max(0F,Mth.sin(t*.55F+own));
                    c[SKULL_X]=.30F;c[SKULL_Y]=.9F*u;c[FORE_X]=.08F;c[HIND_X]=-.04F;c[BODY_Y]=.5F*u;
                    c[TAIL_X]=.55F;c[EAR_Z]=-.10F;c[EAR_X]=.12F;
                    c[FLEG_R]=-.85F*rake;c[SKULL_YAW]=.10F*Mth.sin(t*.55F+own);
                } else {
                    // THE RUSH: the head stays low, the tusks forward, the gait does the legs.
                    c[SKULL_X]=.28F;c[SKULL_Y]=.7F*u;c[FORE_X]=.05F;c[BODY_Y]=.3F*u;
                    c[TAIL_X]=.5F;c[EAR_Z]=-.10F;c[EAR_X]=.12F;
                    c[BODY_Y]-=.2F*u*Math.abs(Mth.sin(phase*Mth.TWO_PI));
                }
            }
            case SLEEP -> {
                float slow=Mth.sin(t*.06F+own);
                float drop=4.6F*u;
                // The piglet's chest is deeper relative to its legs. Leave room for the inhale.
                c[BODY_Y]=(young?1.85F:drop)+.10F*u*slow;
                c[HIND_Y]=drop-.4F*u+.08F*u*slow;c[LEG_DROP]=drop-1.5F*u;
                c[FORE_X]=.02F*slow;
                c[SKULL_X]=.22F;c[SKULL_Y]=young?1.5F:2.8F;c[SKULL_Z]=-.5F*u;
                c[FLEG_R]=-1.35F;c[FLEG_L]=-1.25F;c[HLEG]=-1.2F;
                c[EAR_Z]=-.14F;c[TAIL_X]=-.15F;
                c[TAIL_YAW]=.08F*Mth.sin(t*.03F+own);
            }
            case SWIM -> {
                float stroke=Mth.sin(t*.8F+own);
                c[BODY_Y]=1.6F*u+.15F*u*Mth.sin(t*.4F+own);c[HIND_Y]=2.2F*u;c[FORE_X]=-.05F;c[HIND_X]=.07F;
                c[SKULL_X]=-.40F;c[SKULL_Y]=1.2F*u;
                c[FLEG_R]=.7F*stroke;c[FLEG_L]=-.7F*stroke;c[HLEG]=.6F*stroke;
                c[TAIL_X]=.25F;c[TAIL_YAW]=.3F*Mth.sin(t*.4F+own);
                c[EAR_Z]=-.06F;
            }
        }
    }

    @Override public void setupAnim(WildBoarRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float amp=.85F+.3F*st.individual;
        float speed=Math.clamp(st.walkAnimationSpeed,0F,1F),pos=st.walkAnimationPos;
        var cycle=cycle(speed,young);
        float phase=pos/cycle.stride();
        float tell=Math.clamp(st.tell,0F,1F);
        float blend=Math.clamp(st.blend,0F,1F);
        channels(st.from,from,t,own,phase,tell,amp);
        channels(st.pose,to,t,own,phase,tell,amp);
        float k=MobAnimations.ease(blend);
        for(int i=0;i<CHANNELS;i++) mix[i]=Mth.lerp(k,from[i],to[i]);
        float walking=Mth.lerp(k,travels(st.from)?1F:0F,travels(st.pose)?1F:0F);
        float drive=Gait.settle(speed)*walking;
        boolean stillIdle=drive==0F&&(st.from==Pose.IDLE||k==1F)&&(st.pose==Pose.IDLE||k==0F);
        boolean rubbing=st.pose==Pose.RUB||st.from==Pose.RUB&&k<1F;
        boolean braced=drive==0F&&(st.pose==Pose.ALARM||st.pose==Pose.WALK);

        fore.y=foreY+mix[BODY_Y];fore.xRot=foreX+mix[FORE_X];fore.x=mix[BODY_SWAY];fore.zRot=mix[ROLL];fore.yRot=mix[BODY_YAW];
        hind.y=hindY+mix[HIND_Y];hind.xRot=hindX+mix[HIND_X];hind.x=mix[BODY_SWAY]*.6F;hind.zRot=mix[ROLL]*.7F;hind.yRot=-mix[BODY_YAW]*.6F;
        skull.y=skullY+mix[SKULL_Y];skull.z=skullZ+mix[SKULL_Z];skull.xRot=skullX+mix[SKULL_X];skull.yRot=mix[SKULL_YAW];skull.x=mix[BODY_SWAY];
        snout.xRot=mix[SNOUT_X];
        tail.xRot=tailX+mix[TAIL_X];tail.yRot=mix[TAIL_YAW];tail.y=tailY+mix[HIND_Y];tail.x=hind.x;
        earL.zRot=earLz+mix[EAR_Z];earR.zRot=earRz-mix[EAR_Z];earL.xRot=earLx+mix[EAR_X];earR.xRot=earRx+mix[EAR_X];
        if(tuskL!=null) {tuskL.visible=st.male;tuskR.visible=st.male;}

        for(int leg=0;leg<4;leg++) {
            boolean forward=leg<2;
            float stand=Gait.GROUND-legY[leg];
            Gait.path(foot,cycle.phase(pos,leg,4),cycle.duty(),cycle.reach()/(young?PIGLET_POSITION:1F)*drive,stand,(young?1.2F:2.4F)*drive);
            Gait.solveOne(foot,legLength,0F);
            // The leg is one box with no foot part: tilted, its leading corner would dip below the ground, so the sole is lifted by that corner's dip.
            foot.down-=(young?1F:1.5F)*Math.abs(Mth.sin(foot.upper));
            Gait.solveOne(foot,legLength,0F);
            float pose=forward?(leg==0?mix[FLEG_R]:mix[FLEG_L]):mix[HLEG]*(leg==2?1F:-1F);
            legs[leg].xRot=foot.upper*drive+pose;
            legs[leg].y=legY[leg]+foot.slideY*drive+mix[LEG_DROP];
            legs[leg].z=legZ[leg]+foot.slideZ*drive;
            legs[leg].x=legX[leg]+mix[BODY_SWAY]*.3F;
            legs[leg].zRot=Mth.sin(t*.0125F+own*3F+leg*1.9F)*.012F*(1F-drive)+0F;
            if(mix[LEG_DROP]>0||stillIdle||rubbing||braced) {
                // A folding hoof rests on its leading corner. Account for both pitch and lateral roll
                // after blending, preserving any remaining lift from a step into or out of sleep.
                double pitch=legs[leg].xRot,roll=legs[leg].zRot;
                float halfWidth=young||!forward?1F:1.5F;
                double depth=legLength*Math.max(0,Math.cos(pitch))+(young?1F:1.5F)*Math.abs(Math.sin(pitch));
                float planted=Gait.GROUND-(float)(depth*Math.cos(roll)+halfWidth*Math.abs(Math.sin(roll)));
                legs[leg].y=Math.min(planted,Mth.lerp(drive,planted,legs[leg].y));
            }
        }
    }
}
