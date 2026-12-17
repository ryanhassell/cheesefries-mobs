package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

import java.util.HashMap;

public final class MeerkatModel extends EntityModel<MeerkatRenderState> {
    public static final int TEX_W=64,TEX_H=32;
    /** How far a fully sunk meerkat is drawn below the ground, in the adult's units: more than the stood crown's reach, so SINK 1 hides
     *  the rest pose and PEEK (.6) leaves the stood head and shoulders out. The pup, drawn at half scale, sinks half as far. */
    public static final float SINK_UNITS=5F;
    /** The legs are 2 units, hips buried. */
    public static final float LEG=2F;
    /** The three gaits (RUN2 / meerkat.md 10): a walk (.65), a scurrying trot (.48), the bolt's gallop (.33). Ground per cycle in units. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,3.5F),
            TROT=new Gait.Cycle(Gait.Pattern.TROT,Gait.TROT_DUTY,4.5F),
            GALLOP=new Gait.Cycle(Gait.Pattern.GALLOP,Gait.GALLOP_DUTY,7F);
    /** Walk animation speed (0..1) above which a walk becomes the scurrying trot. */
    public static final float TROT_SPEED=.42F;
    /** The pose mix: indexes of {@link #mixOf(MeerkatRenderState.State)}. */
    public static final int STAND=0,ALARM=1,DIG=2,EAT=3,BASK=4,SPRAWL=5,GROOM=6,PLAY=7,POSES=8;
    /** The idle channels' periods in ticks (breath, head scan step, tail-tip twitch, ear flick): their LCM is 1800. */
    public static final int[] IDLE_PERIODS={30,40,50,90};
    /** Hop of the pup's play and the radians of the stand. */
    static final float HIP_ROCK=.70F,CHEST_ROCK=.70F;

    private final ModelPart r,hips,chest,head,snout,tailRoot,tailMid,tailTip,earW,earE;
    private final ModelPart[] leg=new ModelPart[4];
    private final boolean pup;
    private final Gait.Foot foot=new Gait.Foot();
    /** A pose mix to use instead of the state's one-hot (the studio's rise, a test); null in the game, where the renderer's eased mix rides the state. */
    public float[] pose;
    public ModelPart rootPart() {return r;}

    public MeerkatModel(ModelPart root) {
        super(root);
        r=root.getChild("r");
        hips=r.getChild("hips");
        chest=hips.getChild("chest");
        head=chest.getChild("head");
        snout=head.getChild("snout");
        tailRoot=hips.getChild("tail_root");
        pup=!tailRoot.hasChild("tail_mid");
        tailMid=pup?tailRoot:tailRoot.getChild("tail_mid");
        tailTip=pup?tailRoot.getChild("tail_tip"):tailMid.getChild("tail_tip");
        earW=pup?null:head.getChild("ear_w");
        earE=pup?null:head.getChild("ear_e");
        leg[0]=chest.getChild("leg_fl");
        leg[1]=chest.getChild("leg_fr");
        leg[2]=r.getChild("leg_hl");
        leg[3]=r.getChild("leg_hr");
    }

    // ------------------------------------------------------------------------------------------------------- geometry

    /** name, parent, texture origin, box (x0,x1,h0,h1,z0,z1 absolute), pivot (x,h,z absolute), rotation degrees, deformation. */
    record P(String name,String parent,int u,int v,float x0,float x1,float h0,float h1,float z0,float z1,
             float px,float ph,float pz,float rx,float ry,float rz,float def) {}

    private static P p(String n,String par,int u,int v,float x0,float x1,float h0,float h1,float z0,float z1,
                       float px,float ph,float pz,float rx,float ry,float rz,float def) {
        return new P(n,par,u,v,x0,x1,h0,h1,z0,z1,px,ph,pz,rx,ry,rz,def);
    }

    /** Look B "Karoo tan", 13 boxes (MeerkatCandidates.B, frozen). */
    static final P[] ADULT={
        p("hips","",8,0, -1,1,1,3,0,2, 0,2,1.5F, 0,0,0, 0),
        p("chest","hips",0,0, -1,1,1,3,-1,1, 0,2,.5F, 0,0,0, -.02F),
        p("head","chest",16,0, -1.5F,1.5F,1.5F,3.5F,-2.25F,-.25F, 0,2.5F,-1, 0,0,0, 0),
        p("snout","head",26,0, -.5F,.5F,1.5F,2.5F,-2.75F,-1.75F, 0,2.5F,-1, 0,0,0, 0),
        p("ear_w","head",30,0, -1.75F,-.75F,1.5F,2.5F,-1.25F,-.25F, -1.25F,2,-.75F, 0,0,0, 0),
        p("ear_e","head",34,0, .75F,1.75F,1.5F,2.5F,-1.25F,-.25F, 1.25F,2,-.75F, 0,12,0, 0),
        p("tail_root","hips",38,0, -.5F,.5F,1.5F,2.5F,1.5F,3.5F, 0,2,1.5F, -10,0,0, 0),
        p("tail_mid","tail_root",44,0, -.5F,.5F,1.5F,2.5F,3.25F,4.25F, 0,2,3.25F, 0,0,0, 0),
        p("tail_tip","tail_mid",48,0, -.5F,.5F,1.5F,2.5F,4,5, 0,2,4, 0,0,0, 0),
        p("leg_fl","chest",0,5, 0,1,0,2,-1,0, .5F,2,-.5F, 0,0,0, -.02F),
        p("leg_fr","chest",4,5, -1,0,0,2,-1,0, -.5F,2,-.5F, 0,0,0, -.02F),
        p("leg_hl","",8,5, 0,1,0,2,1,2, .5F,2,1.5F, 0,0,0, -.02F),
        p("leg_hr","",12,5, -1,0,0,2,1,2, -.5F,2,1.5F, 0,0,0, -.02F)};

    /** The pup of look B, 10 boxes, drawn in whole units and scaled .5 about the ground (MeerkatCandidates.B_YOUNG, frozen). */
    static final P[] PUP={
        p("hips","",8,0, -1,1,.75F,2.75F,0,2, 0,1.75F,1.5F, 0,0,0, 0),
        p("chest","hips",0,0, -1,1,.75F,2.75F,-1,1, 0,1.75F,.5F, 0,0,0, -.02F),
        p("head","chest",16,0, -1.5F,1.5F,1.25F,4.25F,-2.5F,.5F, 0,2.75F,-1, 0,0,0, 0),
        p("snout","head",28,0, -.5F,.5F,1.25F,2.25F,-3,-2, 0,2.75F,-1, 0,0,0, 0),
        p("tail_root","hips",32,0, -.5F,.5F,1.25F,2.25F,1.5F,2.5F, 0,1.75F,1.5F, -10,0,0, 0),
        p("tail_tip","tail_root",36,0, -.5F,.5F,1.25F,2.25F,2.25F,3.25F, 0,1.75F,2.25F, 0,0,0, 0),
        p("leg_fl","chest",40,0, 0,1,0,2,-1,0, .5F,2,-.5F, 0,0,0, -.02F),
        p("leg_fr","chest",44,0, -1,0,0,2,-1,0, -.5F,2,-.5F, 0,0,0, -.02F),
        p("leg_hl","",48,0, 0,1,0,2,1,2, .5F,2,1.5F, 0,0,0, -.02F),
        p("leg_hr","",52,0, -1,0,0,2,1,2, -.5F,2,1.5F, 0,0,0, -.02F)};

    static LayerDefinition layer(P[] rows,float scale) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var abs=new HashMap<String,P>();
        defs.put("",mesh.getRoot().addOrReplaceChild("r",CubeListBuilder.create(),PartPose.offset(0,24,0).withScale(scale)));
        for(P row:rows) {
            P par=row.parent().isEmpty()?null:abs.get(row.parent());
            float ox=par==null?0:par.px(),oh=par==null?0:par.ph(),oz=par==null?0:par.pz();
            var cubes=CubeListBuilder.create().texOffs(row.u(),row.v()).addBox(row.x0()-row.px(),-(row.h1()-row.ph()),row.z0()-row.pz(),
                    row.x1()-row.x0(),row.h1()-row.h0(),row.z1()-row.z0(),new CubeDeformation(row.def()));
            defs.put(row.name(),defs.get(row.parent()).addOrReplaceChild(row.name(),cubes,
                    PartPose.offsetAndRotation(row.px()-ox,-(row.ph()-oh),row.pz()-oz,(float)Math.toRadians(row.rx()),
                            (float)Math.toRadians(row.ry()),(float)Math.toRadians(row.rz()))));
            abs.put(row.name(),row);
        }
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    public static LayerDefinition createBodyLayer() {return layer(ADULT,1F);}
    public static LayerDefinition createPupLayer() {return layer(PUP,.5F);}

    // ------------------------------------------------------------------------------------------------------- the pose mix

    /** The pose weights (0..1 each) a render state means when nothing eases them: one-hot by state. SENTRY and PEEK stand; ALARM stands
     *  and barks. WALK, RUN and IDLE are no pose at all (the gait and the idle life carry them). */
    public static float[] mixOf(MeerkatRenderState.State state) {
        float[] w=new float[POSES];
        switch(state) {
            case SENTRY,PEEK -> w[STAND]=1F;
            case ALARM -> {w[STAND]=1F;w[ALARM]=1F;}
            case FORAGE -> w[DIG]=1F;
            case EAT -> w[EAT]=1F;
            case BASK -> w[BASK]=1F;
            case SPRAWL -> w[SPRAWL]=1F;
            case GROOM -> w[GROOM]=1F;
            case PLAY -> w[PLAY]=1F;
            default -> {}
        }
        return w;
    }

    /** How far up out of its hole it is for a burrow amount: 0 on the ground, 1 at PEEK's .6, 0 again fully under (hidden: the rest pose
     *  is the smallest thing to hide). Pure. */
    public static float holeStand(float sink) {
        float s=Mth.clamp(sink,0F,1F);
        float up=Math.min(1F,s/.6F);
        float down=MobAnimations.ease((s-.6F)/.4F);
        return up*(1F-down);
    }

    private static float c(float v) {return Mth.clamp(v,0F,1F);}

    /** Carries the renderer's eased pose mix on the render state (the contract class has no field for it). */
    public static final RenderStateDataKey<float[]> POSE=RenderStateDataKey.create(()->"realistic_worldgen:meerkat_pose");

    /** The eased mix the renderer put on the state, else the one-hot mix of its state (a studio frame, a test). */
    static float[] poseOf(MeerkatRenderState s) {
        if(s instanceof FabricRenderState f) {
            float[] eased;
            try {eased=f.getData(POSE);}
            catch(UnsupportedOperationException noMixin) {eased=null;}   // a plain unit test or studio frame: Fabric's mixin is not applied
            if(eased!=null&&eased.length==POSES) return eased;
        }
        return mixOf(s.state);
    }

    /** Head angles hold, then move in a quick step: {@code x} counts steps. */
    static float stepAngle(float x,float own,float amplitude) {
        int k=Mth.floor(x);
        float f=MobAnimations.ease((x-k)*4F);
        return Mth.lerp(f,angle(k,own),angle(k+1,own))*amplitude;
    }
    private static float angle(int k,float own) {return Mth.sin(k*2.399F+own);}

    // ------------------------------------------------------------------------------------------------------- the animation

    @Override public void setupAnim(MeerkatRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float[] w=pose!=null?pose:poseOf(s);
        boolean walking=(s.state==MeerkatRenderState.State.WALK||s.state==MeerkatRenderState.State.RUN)&&w[STAND]<.05F;
        float hole=holeStand(s.sink);
        float stand=Math.max(c(w[STAND]),hole),alarm=c(w[ALARM])*stand,dig=c(w[DIG]),eat=c(w[EAT]),bask=c(w[BASK]),
                sprawl=c(w[SPRAWL]),groom=c(w[GROOM]),play=c(w[PLAY]);
        float pose=Math.max(Math.max(Math.max(stand,dig),Math.max(eat,bask)),Math.max(Math.max(sprawl,groom),play));
        float run=s.state==MeerkatRenderState.State.RUN?1F:0F;
        float drive=walking?Gait.settle(Math.min(1F,s.walkAnimationSpeed))*(1F-pose):0F;
        var cycle=run>0?GALLOP:s.walkAnimationSpeed>TROT_SPEED?TROT:WALK;
        float pos=s.walkAnimationPos;
        float wp=pos/cycle.stride()*Mth.TWO_PI;
        float still=1F-drive,calm=still*(1F-pose);
        float breath=MobAnimations.breathe(t,Mth.TWO_PI/IDLE_PERIODS[0],own)*(1F-.6F*sprawl+.3F*sprawl);
        float side=Mth.sin(own)>=0?1F:-1F;

        // ---- the spine: hips and chest pitch (positive = nose down), the waist hinge ----
        float hipP=-HIP_ROCK*stand+.10F*dig-.45F*eat-.60F*groom-.50F*bask+.04F*sprawl;
        float chestP=-CHEST_ROCK*stand+.30F*dig-.30F*eat-.50F*groom-.75F*bask+.03F*sprawl;
        // the foot cycle drives the spine (the otter's way): the forehand takes the landing, the haunches the drive
        float gallop=run*drive;
        hipP+=drive*(.03F*Mth.sin(wp*2F+1F)+gallop*.16F*Mth.sin(wp));
        chestP+=drive*(.04F*Mth.sin(wp*2F)-gallop*.20F*Mth.sin(wp+.5F));
        hipP+=.02F*breath*still+play*(.30F*Mth.sin(t*.55F+own)-.1F);
        chestP+=-.02F*breath*still*(1F-stand)+play*.20F*Mth.sin(t*.55F+own+.8F);
        // alarm: the chest straightens a touch more and the whole stand quivers
        chestP-=alarm*.05F;
        float dy=sprawl*1.0F;  // belly to the ground
        float bob=Gait.sink(cycle,pos,4,LEG)*drive*.5F;
        float hop=play*Math.abs(Mth.sin(t*.28F+own))*2.2F;
        hips.xRot+=hipP;
        hips.y+=dy+bob-hop;
        hips.yRot+=side*.02F*(1F-pose)+.12F*Mth.sin(wp)*drive*(.4F+.6F*gallop)+groom*.12F*Mth.sin(t*.4F+own)+play*.3F*Mth.sin(t*.28F+own);
        hips.zRot+=Gait.roll(cycle,pos,4)*.03F*drive+bask*.06F*side;
        chest.xRot+=chestP;
        chest.yRot+=-.10F*Mth.sin(wp)*drive*(.4F+.6F*gallop)+.05F*Mth.sin(t*.031F+own)*calm;

        // ---- the head: level in the world whatever the spine does, then looks about ----
        float spine=hipP+chestP;
        float headWorld=.04F*breath*still
                +dig*(.95F+.06F*Mth.sin(t*.9F))-alarm*.45F+eat*(.55F+.12F*Mth.sin(t*1.1F))+groom*(.45F+.12F*Mth.sin(t*.45F+own))
                -bask*.85F+sprawl*.25F+play*.2F*Mth.sin(t*.55F+own+1.5F)
                +drive*(.05F*Mth.sin(wp*2F)-.05F);
        // a forager lifts its head to look, half as often when a sentinel is up
        int lookEvery=s.guarded?80:40;
        float lookGate=0F;
        if(dig>0F) {
            float q=((t+own*8F)%lookEvery)/lookEvery;
            lookGate=q>.78F?MobAnimations.ease((q-.78F)/.08F)*(1F-MobAnimations.ease((q-.94F)/.06F)):0F;
        }
        headWorld=headWorld-lookGate*dig*1.05F;
        head.xRot+=headWorld-spine+(stand*(1F-alarm)*.0F);
        float scanYaw=s.scan*.8F;
        float idleYaw=stepAngle(t/IDLE_PERIODS[1]+own,own,.55F);
        head.yRot+=scanYaw*stand+idleYaw*(1F-stand)*(calm+.3F*(1F-calm))+lookGate*dig*.3F*Mth.sin(own*3F)
                +.12F*Mth.sin(wp)*drive+play*.3F*Mth.sin(t*.28F+own)+groom*.25F*Mth.sin(t*.4F+own);
        head.zRot+=side*.04F*(1F-drive*.7F)*(1F-stand*.6F)+alarm*.06F*Mth.sin(t*1.7F)+groom*.15F*Mth.sin(t*.4F+own+.7F);
        head.y+=0F;
        snout.xRot+=.05F*Mth.sin(t*.35F+own)*(1F-pose)+dig*.12F*Mth.sin(t*.9F)+eat*.15F*Mth.sin(t*1.1F);
        if(!pup) {
            // ears: low nubs; a flick now and then, each on its own clock, pinned back at the bolt, never alike
            float fw=Math.max(0F,Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[3]+own)-.6F)/.4F*calm;
            float fe=Math.max(0F,Mth.sin(t*Mth.TWO_PI/(IDLE_PERIODS[3]+13)+own*2F+1F)-.6F)/.4F*calm;
            earW.xRot+=-.35F*fw+.10F*run*drive;
            earE.xRot+=-.35F*fe+.10F*run*drive;
            earW.yRot+=-.18F*run*drive+.10F*fw+alarm*.10F;
            earE.yRot+=.18F*run*drive-.10F*fe-alarm*.05F;
        }

        // ---- the tail: three links, each a beat behind the one before ----
        float twitch=Math.max(0F,Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[2]+own*1.7F)-.7F)/.3F*calm;
        // each link a beat (.13 of a cycle) behind the one before it (A1)
        float sway=.16F*Mth.sin(t*.058F+own)*calm+.22F*Mth.sin(wp-.5F)*drive;
        float swayMid=.13F*Mth.sin(t*.058F+own-.5F)*calm+.18F*Mth.sin(wp-1.3F)*drive;
        float swayTip=.10F*Mth.sin(t*.058F+own-1F)*calm+.15F*Mth.sin(wp-2.1F)*drive;
        float lift=gallop*.55F+drive*(1F-gallop)*.05F;   // positive pitch lifts a tail that hangs behind the haunches
        float root=lift+stand*.35F+.04F*breath*still+play*.4F*Mth.sin(t*.55F+own+2F)+sprawl*.2F+eat*.25F+groom*.3F+bask*.2F;
        float mid=lift*.7F+stand*.35F+.08F*Mth.sin(t*.058F+own-.5F)*calm+play*.45F*Mth.sin(t*.55F+own+2.6F)+sprawl*.1F+eat*.15F+groom*.2F+bask*.15F;
        float tip=lift*.5F+stand*.26F+.12F*twitch*Mth.sin(t*.9F)+.15F*Mth.sin(wp-1.1F)*drive+play*.5F*Mth.sin(t*.55F+own+3.2F);
        tailRoot.xRot+=root;
        tailRoot.yRot+=sway+sprawl*side*.5F;
        if(!pup) {
            tailMid.xRot+=mid;
            tailMid.yRot+=swayMid;
        }
        tailTip.xRot+=pup?mid*.8F+tip:tip;
        tailTip.yRot+=(pup?swayMid:swayTip)+twitch*.4F*Mth.sin(t*.7F);

        // ---- the legs ----
        float pitchTotal=hipP+chestP;
        float freeFore=Math.max(Math.max(stand,Math.max(dig,eat)),Math.max(Math.max(bask,groom),Math.max(sprawl,play)));
        float freeHind=Math.max(sprawl,play);
        float turns=t*.45F;
        float babyReach=pup?Gait.babyGround(.5F):1F;
        for(int i=0;i<4;i++) {
            boolean fore=i<2;
            float sgn=i%2==0?1F:-1F;
            float hipHeight=fore?Math.max(.3F,LEG-Mth.sin(hipP)-Mth.sin(hipP+chestP)):LEG;
            Gait.path(foot,cycle.phase(pos,i,4),cycle.duty(),cycle.reach()*babyReach*drive,hipHeight,.9F*drive);
            Gait.intoBody(foot,fore?pitchTotal:0F);
            Gait.solveOne(foot,LEG,0F);
            float free=fore?freeFore:freeHind;
            float posed,posedY,posedZ;
            if(fore) {
                // the stand hangs the paw (the chest's lean undone); the others are scrapes, a held morsel, a wipe of the face
                float aStand=(HIP_ROCK+CHEST_ROCK);
                float aDig=Mth.sin(turns*3F+(i==0?0F:Mth.PI))*.9F-.35F;
                float aEat=-1.15F+.12F*Mth.sin(t*1.1F+sgn);
                float aBask=.9F;
                float aGroom=-1.35F+.3F*Mth.sin(t*.9F+(i==0?0F:Mth.PI));
                float aSprawl=.6F;
                float aPlay=Mth.sin(t*.55F+own+(i==0?0F:1.1F))*1.1F;
                float den=stand+dig+eat+bask+groom+sprawl+play;
                posed=den>0F?(aStand*stand+aDig*dig+aEat*eat+aBask*bask+aGroom*groom+aSprawl*sprawl+aPlay*play)/den:0F;
                posedY=den>0F?stand/den:0F;
                posedZ=den>0F?(bask*sgn*.8F+sprawl*sgn*1.1F+play*sgn*.1F)/den:0F;
            } else {
                float aPlay=Mth.sin(t*.55F+own+Mth.PI+(i==2?0F:.9F))*.8F;
                float den=sprawl+play;
                posed=den>0F?aPlay*play/den:0F;
                posedY=den>0F?sprawl/den:0F;
                posedZ=den>0F?sprawl*sgn*1.1F/den:0F;
            }
            leg[i].xRot+=Mth.lerp(free,foot.upper,posed);
            leg[i].y+=Mth.lerp(free,foot.slideY*drive,posedY);
            leg[i].z+=Mth.lerp(free,foot.slideZ*drive,0F);
            leg[i].zRot+=posedZ*free;
        }
    }
}
