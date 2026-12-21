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
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.fauna.MeerkatForageGoal;
import org.realisticworldgen.fabric.mob.GroundForage;

import java.util.HashMap;
import java.util.List;

/** The adult stands on its hind feet and the three tail links trail the rise.
 *  A scaled root keeps both the adult and the smaller pup on the same floor. */
public final class MeerkatModel extends EntityModel<MeerkatRenderState> {
    public static final int TEX_W=64,TEX_H=64,PUP_TEX_W=64,PUP_TEX_H=32;
    public static final float SCALE=.4F,PUP_SCALE=.3F;
    /** How far a fully sunk meerkat is drawn below the ground, in sixteenths of a block: more than the stood crown. */
    public static final float SINK_UNITS=8F;
    public static final float LEG=5F,PUP_LEG=4F;
    /** Ground per cycle in fine units (the installed 3.5, 4.5 and 7 units at 2.5 fine units each, rounded). */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,9F),
            TROT=new Gait.Cycle(Gait.Pattern.TROT,Gait.TROT_DUTY,11F),
            GALLOP=new Gait.Cycle(Gait.Pattern.GALLOP,Gait.GALLOP_DUTY,17F);
    /** A pup's share of the adult's reach in its own units: a baby covers a third of the ground a cycle, drawn at .3 against .4. */
    public static final float PUP_REACH=SCALE*Gait.babyGround(PUP_SCALE);
    public static final float TROT_SPEED=.42F;
    public static final int STAND=0,ALARM=1,DIG=2,EAT=3,BASK=4,SPRAWL=5,GROOM=6,PLAY=7,POSES=8;
    public static final int[] IDLE_PERIODS={30,40,50,90};
    static final float HIP_ROCK=1.57F,CHEST_ROCK=-.02F;   // gold r7 (advisor): the hips stand at 90 degrees so their belly face is vertical and lit (at 77 it still faced 13 degrees down and drew grey), the chest keeps its 89; the thighs sit flush (a tenth proud, against z-fighting) so the stand front is 6 over the chest's 5. gold r6: the hips pitch 77 degrees so their belly face turns forward and is lit (at 60 it faced down and drew a dark slab under the chest); the chest keeps its 89 degrees in the world
      // the installed .70 and .70 leaned the longer body 10 degrees forward of its feet (a dinosaur); the haunches sit to 60 degrees and the chest stands plumb
    /** The neck's share of the head's pitch and yaw; the head takes the rest and all the roll. */
    static final float NECK_PITCH=.4F,NECK_YAW=.15F;   // redo 3: .5 was tried first and still drew a small V under the chin from the front (the leaning neck box swung 23 degrees shows its throat edge on a slant); at .15 the neck stands nearly still and the head turns on it. Round 7's .8 hid the old 4x4x4 neck's corner inside the head but twisted the neck 37 degrees on the chest (a V under the chin from the front); the neck is now 3x3 and the head carries the nape, so the head can take the turn: the neck top stays inside the head to 46 degrees (.94 of a unit behind the pivot, the back face is at 1)

    private final ModelPart r,hips,chest,neck,head,snout,tailRoot,tailMid,tailTip,earW,earE;
    private final ModelPart[] leg=new ModelPart[4];
    private final boolean pup;
    private final Gait.Foot foot=new Gait.Foot();
    /** A pose mix to use instead of the state's one-hot (the studio's rise, a test). */
    public float[] pose;
    public ModelPart rootPart() {return r;}

    public MeerkatModel(ModelPart root) {
        super(root);
        r=root.getChild("r");
        hips=r.getChild("hips");
        chest=hips.getChild("chest");
        neck=chest.getChild("neck");
        head=neck.getChild("head");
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

    /** One box: texture origin, x0,x1,h0,h1,z0,z1 absolute, deformation. */
    record B(int u,int v,float x0,float x1,float h0,float h1,float z0,float z1,float def) {}
    /** name, parent, pivot (x,h,z absolute), rotation degrees, boxes. */
    record P(String name,String parent,float px,float ph,float pz,float rx,float ry,float rz,List<B> boxes) {}

    private static B b(int u,int v,float x0,float x1,float h0,float h1,float z0,float z1,float def) {return new B(u,v,x0,x1,h0,h1,z0,z1,def);}
    private static P p(String n,String par,float px,float ph,float pz,float rx,float ry,B... boxes) {return new P(n,par,px,ph,pz,rx,ry,0,List.of(boxes));}

    static final P[] PUP={
        p("hips","",0,4,3,0,0, b(0,0,-2.5F,2.5F,2,6,0,4,0), b(56,2,2,3,1.5F,4.5F,.5F,3.5F,0), b(56,8,-3,-2,1.5F,4.5F,.5F,3.5F,0)),
        p("chest","hips",0,4,1,0,0, b(18,0,-2,2,2.5F,5.5F,-4,2,0)),
        p("neck","chest",0,4.5F,-3,0,0, b(0,9,-1.5F,1.5F,3,6,-7,-3,0)),
        p("head","neck",0,5,-6,0,0, b(38,0,-2.5F,2.5F,3,8,-9,-5,0), b(56,0,2,3,5,6,-6.5F,-5.5F,0), b(60,0,-3,-2,5,6,-6.5F,-5.5F,0)),
        p("snout","head",0,4,-8.5F,0,0, b(14,9,-1.5F,1.5F,3,5,-10.5F,-8.5F,-.03F)),
        p("tail_root","hips",0,4.5F,4,-10,0, b(24,9,-1,1,3.5F,5.5F,3,7,0)),
        p("tail_tip","tail_root",0,4.5F,6,0,0, b(36,9,-1,1,3.5F,5.5F,5,9,-.1F)),
        p("leg_fl","chest",1,4,-2.5F,0,0, b(0,16,0,2,0,4,-3.5F,-1.5F,-.1F)),
        p("leg_fr","chest",-1,4,-2.5F,0,0, b(8,16,-2,0,0,4,-3.5F,-1.5F,-.1F)),
        p("leg_hl","",1.5F,4,3,0,0, b(16,16,.5F,2.5F,0,4,2,4,-.1F)),
        p("leg_hr","",-1.5F,4,3,0,0, b(24,16,-2.5F,-.5F,0,4,2,4,-.1F))};

    static LayerDefinition layer(P[] rows,float scale,int tw,int th) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var abs=new HashMap<String,P>();
        defs.put("",mesh.getRoot().addOrReplaceChild("r",CubeListBuilder.create(),PartPose.offset(0,24,0).withScale(scale)));
        for(P row:rows) {
            P par=row.parent().isEmpty()?null:abs.get(row.parent());
            float ox=par==null?0:par.px(),oh=par==null?0:par.ph(),oz=par==null?0:par.pz();
            var cubes=CubeListBuilder.create();
            for(B box:row.boxes()) cubes.texOffs(box.u(),box.v()).addBox(box.x0()-row.px(),-(box.h1()-row.ph()),box.z0()-row.pz(),
                    box.x1()-box.x0(),box.h1()-box.h0(),box.z1()-box.z0(),new CubeDeformation(box.def()));
            defs.put(row.name(),defs.get(row.parent()).addOrReplaceChild(row.name(),cubes,
                    PartPose.offsetAndRotation(row.px()-ox,-(row.ph()-oh),row.pz()-oz,(float)Math.toRadians(row.rx()),
                            (float)Math.toRadians(row.ry()),(float)Math.toRadians(row.rz()))));
            abs.put(row.name(),row);
        }
        return LayerDefinition.create(mesh,tw,th);
    }

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var r=mesh.getRoot().addOrReplaceChild("r",CubeListBuilder.create(),
                PartPose.offset(0,24F*(1-SCALE),0).withScale(SCALE));
        var hips=r.addOrReplaceChild("hips",CubeListBuilder.create()
                .texOffs(26,0).addBox(-3F,-3.1F,-4.5F,6F,6F,6F),PartPose.offset(0F,18.5F,4.5F));
        var chest=hips.addOrReplaceChild("chest",CubeListBuilder.create()
                .texOffs(0,0).addBox(-2.5F,-2.6F,-7F,5F,5F,8F),PartPose.offset(0F,0F,-3.5F));
        var neck=chest.addOrReplaceChild("neck",CubeListBuilder.create()
                .texOffs(24,13).addBox(-2F,-2F,-4.5F,4F,4F,5F),PartPose.offset(0F,-0.5F,-5.5F));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,13).addBox(-3F,-3.4F,-4.5F,6F,5F,6F),PartPose.offset(0F,-0.6F,-3F));
        head.addOrReplaceChild("snout",CubeListBuilder.create()
                .texOffs(0,32).addBox(-2F,-1.1F,-3F,4F,2F,3F),PartPose.offset(0F,0.6F,-3.5F));
        head.addOrReplaceChild("ear_w",CubeListBuilder.create()
                .texOffs(14,32).addBox(-0.4F,-1F,-1F,1F,2F,2F),PartPose.offsetAndRotation(-3F,-1.4F,0F,0F,0.20944F,0F));
        head.addOrReplaceChild("ear_e",CubeListBuilder.create()
                .texOffs(20,32).addBox(-0.6F,-1F,-1F,1F,2F,2F),PartPose.offsetAndRotation(3F,-1.4F,0F,0F,-0.261799F,0F));
        var tail_root=hips.addOrReplaceChild("tail_root",CubeListBuilder.create()
                .texOffs(42,13).addBox(-1F,-1F,-1F,2F,2F,6F,new CubeDeformation(0.1F)),PartPose.offsetAndRotation(0F,-0.5F,0.5F,-0.174533F,0F,0F));
        var tail_mid=tail_root.addOrReplaceChild("tail_mid",CubeListBuilder.create()
                .texOffs(0,24).addBox(-1F,-1F,-1F,2F,2F,6F),PartPose.offset(0F,0F,4F));
        tail_mid.addOrReplaceChild("tail_tip",CubeListBuilder.create()
                .texOffs(16,24).addBox(-0.5F,-0.5F,-1F,1F,1F,6F),PartPose.offset(0F,0F,4F));
        chest.addOrReplaceChild("leg_fl",CubeListBuilder.create()
                .texOffs(30,24).addBox(-1F,0F,-1F,2F,5F,2F),PartPose.offset(1.4F,0.5F,-5F));
        chest.addOrReplaceChild("leg_fr",CubeListBuilder.create()
                .texOffs(38,24).addBox(-1F,0F,-1F,2F,5F,2F),PartPose.offset(-1.4F,0.5F,-5F));
        r.addOrReplaceChild("leg_hl",CubeListBuilder.create()
                .texOffs(46,24).addBox(-1F,0F,-1F,2F,5F,2F)
                .texOffs(26,32).addBox(-0.95F,3.96F,-2.1F,2F,1F,2F),PartPose.offset(1.9F,19F,4.5F));
        r.addOrReplaceChild("leg_hr",CubeListBuilder.create()
                .texOffs(54,24).addBox(-1F,0F,-1F,2F,5F,2F)
                .texOffs(34,32).addBox(-1.05F,3.96F,-2.1F,2F,1F,2F),PartPose.offset(-1.9F,19F,4.5F));
        return LayerDefinition.create(mesh,64,64);
    }

    public static LayerDefinition createPupLayer() {return layer(PUP,PUP_SCALE,PUP_TEX_W,PUP_TEX_H);}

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
        float s=Math.clamp(sink,0F,1F);
        float up=Math.min(1F,s/.6F);
        float down=MobAnimations.ease((s-.6F)/.4F);
        return up*(1F-down);
    }

    private static float c(float v) {return Math.clamp(v,0F,1F);}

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

    /** One smooth lift per inspection, after the first few ticks of sitting up. */
    static float liftFood(float t) {
        if(t<0||t>=MeerkatForageGoal.PECKS*GroundForage.PECK_TICKS)return 0;
        float phase=t%GroundForage.PECK_TICKS;
        float pulse=Mth.sin(Mth.PI*c((phase-3)/(GroundForage.PECK_TICKS-4)));
        return pulse*pulse;
    }

    // ------------------------------------------------------------------------------------------------------- the animation

    @Override public void setupAnim(MeerkatRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float[] w=pose!=null?pose:poseOf(s);
        // lengths: the installed model's numbers times the fine units to its unit
        float legLen=pup?PUP_LEG:LEG,k=legLen/2F;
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
        float hipP=-HIP_ROCK*stand+.06F*dig-.45F*eat-.60F*groom-.50F*bask+.04F*sprawl;
        float chestP=-CHEST_ROCK*stand+.18F*dig-.30F*eat-.50F*groom-.75F*bask+.03F*sprawl;
        float gallop=run*drive;
        hipP+=drive*(.03F*Mth.sin(wp*2F+1F)+gallop*.16F*Mth.sin(wp));
        chestP+=drive*(.04F*Mth.sin(wp*2F)-gallop*.20F*Mth.sin(wp+.5F));
        hipP+=.02F*breath*still+play*(.30F*Mth.sin(t*.55F+own)-.1F);
        chestP+=-.02F*breath*still*(1F-stand)+play*.20F*Mth.sin(t*.55F+own+.8F);
        float dy=sprawl*(pup?1.5F:2.5F);  // belly to the ground (the thighs hang half a unit under it)
        float bob=Gait.sink(cycle,pos,4,legLen)*drive*.5F;
        float hop=play*Math.abs(Mth.sin(t*.28F+own))*2.2F*k;
        hips.xRot+=hipP;
        hips.y+=dy+bob-hop+stand*.2F;   // gold r6: the steeper hips raised the peek crown .02 over its 3.5; the stand sits a tenth of a unit lower
        hips.yRot+=side*.02F*(1F-pose)+.12F*Mth.sin(wp)*drive*(.4F+.6F*gallop)+groom*.12F*Mth.sin(t*.4F+own)+play*.3F*Mth.sin(t*.28F+own);
        hips.zRot+=Gait.roll(cycle,pos,4)*.03F*drive+bask*.06F*side;
        chest.xRot+=chestP;
        chest.yRot+=-.10F*Mth.sin(wp)*drive*(.4F+.6F*gallop)+.05F*Mth.sin(t*.031F+own)*calm;

        // ---- the head: level in the world whatever the spine does, then looks about; the neck carries its share ----
        float spine=hipP+chestP;
        float bite=s.peckTicks>=0?liftFood(s.peckTicks):.55F+.35F*Mth.sin(t*1.1F);
        float headWorld=.04F*breath*still
                +dig*(.35F+.06F*Mth.sin(t*.9F))+eat*(.33F+.19F*bite)+groom*(.45F+.12F*Mth.sin(t*.45F+own))
                +stand*.17F   // gold r6: the stand tucks the chin 10 degrees so the head's underside goes out of a front view
                -bask*.85F+sprawl*.25F+play*.2F*Mth.sin(t*.55F+own+1.5F)
                +drive*(.05F*Mth.sin(wp*2F)-.05F);
        int lookEvery=s.guarded?80:40;
        float lookGate=0F;
        if(dig>0F) {
            float q=((t+own*8F)%lookEvery)/lookEvery;
            lookGate=q>.78F?MobAnimations.ease((q-.78F)/.08F)*(1F-MobAnimations.ease((q-.94F)/.06F)):0F;
        }
        headWorld=headWorld-lookGate*dig*.75F;   // the dig angles are the installed ones cut for the longer body and head: at .10, .30 and .95 the muzzle went 2 units into the ground
        float headPitch=headWorld-spine;
        neck.xRot+=NECK_PITCH*headPitch;
        head.xRot+=(1F-NECK_PITCH)*headPitch;
        // gold r6: the alarm throws back the HEAD only (.34, which keeps the 12 degree alarm the install tests pin; it was .26 of world pitch shared with the neck): the neck stays as on the stand, taking back
        // the chest's .05 lean, so its underside does not swing into a front view as a grey strip under the jaw
        // gold r7 (advisor): the alarm leans the whole stand back (.08 on the hips, .16 on the chest; the neck and head follow, NOT compensated)
        // and the head keeps the stand's chin tuck, so the head's underside stays edge-on to a front camera (thrown back on the neck it
        // drew as a grey strip under the jaw). The head's world pitch still rises .24 (14 degrees, the 12 to 30 the install tests pin).
        hips.xRot-=alarm*.08F;
        chest.xRot-=alarm*.16F;
        neck.xRot-=alarm*.25F;   // the neck stands up as the head lifts, so its throat faces the camera (lit), not the ground (a grey strip)
        head.xRot+=alarm*.25F;   // and the head takes it back: its world pitch and its chin tuck are unchanged
        float scanYaw=s.scan*.8F;
        float idleYaw=stepAngle(t/IDLE_PERIODS[1]+own,own,.55F);
        float yaw=scanYaw*stand+idleYaw*(1F-stand)*(calm+.3F*(1F-calm))+lookGate*dig*.3F*Mth.sin(own*3F)
                +.12F*Mth.sin(wp)*drive+play*.3F*Mth.sin(t*.28F+own)+groom*.25F*Mth.sin(t*.4F+own);
        // a turn of the head is about the WORLD's vertical: on the stand the neck's own y axis lies 60 degrees over, and a plain yRot
        // there drew the scan as a roll (the face a diamond from the front). So the yaw is split into the part's y and z by the pitch
        // of what carries it; on all fours (pitch 0) it is the plain yaw.
        float neckCarry=spine,headCarry=spine+NECK_PITCH*headPitch;
        // redo 3: the split is EXACT (the turn about the vertical composed with the part's pitch, read back as the part's z, y, x).
        // The small-angle split (y by the cosine, z by the sine) left a roll of some 8 degrees at a 39 degree turn: the head cocked.
        turn(neck,NECK_YAW*yaw,neckCarry);
        turn(head,(1F-NECK_YAW)*yaw,headCarry);
        head.zRot+=side*.04F*(1F-drive*.7F)*(1F-stand*.6F)+alarm*.06F*Mth.sin(t*1.7F)+groom*.15F*Mth.sin(t*.4F+own+.7F);
        snout.xRot+=.05F*Mth.sin(t*.35F+own)*(1F-pose)+dig*.12F*Mth.sin(t*.9F)
                +eat*(s.peckTicks>=0?.12F*bite:.15F*Mth.sin(t*1.1F));
        if(!pup) {
            float fw=Math.max(0F,Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[3]+own)-.6F)/.4F*calm;
            float fe=Math.max(0F,Mth.sin(t*Mth.TWO_PI/(IDLE_PERIODS[3]+13)+own*2F+1F)-.6F)/.4F*calm;
            earW.xRot+=-.35F*fw+.10F*run*drive;
            earE.xRot+=-.35F*fe+.10F*run*drive;
            earW.yRot+=-.18F*run*drive+.10F*fw+alarm*.10F;
            earE.yRot+=.18F*run*drive-.10F*fe-alarm*.05F;
            // Close the ear flaps during a scoop. They open again on each lookout pause.
            float fold=dig*(1-lookGate)*(1-stand);
            earW.x+=.2F*fold;earE.x-=.2F*fold;
            earW.yRot-=.20944F*fold;earE.yRot+=.261799F*fold;
            earW.xRot-=.65F*fold;earE.xRot-=.65F*fold;
        }

        // ---- the tail: three links, each a beat behind the one before ----
        float twitch=Math.max(0F,Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[2]+own*1.7F)-.7F)/.3F*calm;
        float sway=.16F*Mth.sin(t*.058F+own)*calm+.22F*Mth.sin(wp-.5F)*drive;
        float swayMid=.13F*Mth.sin(t*.058F+own-.5F)*calm+.18F*Mth.sin(wp-1.3F)*drive;
        float swayTip=.10F*Mth.sin(t*.058F+own-1F)*calm+.15F*Mth.sin(wp-2.1F)*drive;
        float lift=gallop*.55F+drive*(1F-gallop)*.05F;
        // the stand: retuned for the longer tail so the dark tip lies on the ground behind the planted feet (the tripod)
        float root=lift+stand*STAND_TAIL[0]+.04F*breath*still+play*.4F*Mth.sin(t*.55F+own+2F)+sprawl*.2F+eat*.25F+groom*.3F+bask*.2F;
        float mid=lift*.7F+stand*STAND_TAIL[1]+.08F*Mth.sin(t*.058F+own-.5F)*calm+play*.45F*Mth.sin(t*.55F+own+2.6F)+sprawl*.1F+eat*.15F+groom*.2F+bask*.15F;
        float tip=lift*.5F+stand*STAND_TAIL[2]+.12F*twitch*Mth.sin(t*.9F)+.15F*Mth.sin(wp-1.1F)*drive+play*.5F*Mth.sin(t*.55F+own+3.2F);
        tailRoot.xRot+=root+alarm*.08F;   // gold r7: the alarm leans the hips back .08; the tail keeps its tripod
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
        float babyReach=pup?PUP_REACH:1F;
        // the fore hip hangs off the waist (hips pivot to chest pivot) and the chest (chest pivot to the shoulder)
        float waist=pup?2F:3.5F,shoulder=pup?3.5F:5F;
        for(int i=0;i<4;i++) {
            boolean fore=i<2;
            float sgn=i%2==0?1F:-1F;
            float hipHeight=fore?Math.max(.3F*k,legLen-waist*Mth.sin(hipP)-shoulder*Mth.sin(hipP+chestP)):legLen;
            Gait.path(foot,cycle.phase(pos,i,4),cycle.duty(),cycle.reach()*babyReach*drive,hipHeight,.9F*k*drive);
            Gait.intoBody(foot,fore?pitchTotal:0F);
            Gait.solveOne(foot,legLen,0F);
            float free=fore?freeFore:freeHind;
            float posed,posedY,posedZ;
            if(fore) {
                float aStand=(HIP_ROCK+CHEST_ROCK);
                float aDig=Mth.sin(turns*3F+(i==0?0F:Mth.PI))*.9F-.35F;
                // The chest already rears .75 radians. Bring the paws up underneath the snout.
                float aEat=-.145F-.31F*bite;
                float aBask=.9F;
                float aGroom=-1.35F+.3F*Mth.sin(t*.9F+(i==0?0F:Mth.PI));
                float aSprawl=.6F;
                float aPlay=Mth.sin(t*.55F+own+(i==0?0F:1.1F))*1.1F;
                float den=stand+dig+eat+bask+groom+sprawl+play;
                posed=den>0F?(aStand*stand+aDig*dig+aEat*eat+aBask*bask+aGroom*groom+aSprawl*sprawl+aPlay*play)/den:0F;
                posedY=den>0F?stand/den:0F;
                posedZ=den>0F?(bask*sgn*.8F+sprawl*sgn*1.1F+play*sgn*.1F+eat*sgn*.08F*bite)/den:0F;
            } else {
                float aPlay=Mth.sin(t*.55F+own+Mth.PI+(i==2?0F:.9F))*.8F;
                float den=sprawl+play;
                posed=den>0F?aPlay*play/den:0F;
                posedY=den>0F?sprawl/den:0F;
                posedZ=den>0F?sprawl*sgn*1.1F/den:0F;
            }
            leg[i].xRot+=Mth.lerp(free,foot.upper,posed);
            leg[i].y+=Mth.lerp(free,foot.slideY*drive,posedY*(fore?(pup?1.2F:1.5F):k));   // the hung paw lies half sunk in the chest, half proud
            if(!fore) leg[i].y-=hop;   // the hind legs hang from r, not the hips: in the play hop they go up with the body (they were left on the ground under it)
            leg[i].z+=Mth.lerp(free,foot.slideZ*drive,0F);
            leg[i].zRot+=posedZ*free;
        }
    }

    private final Quaternionf turnQ=new Quaternionf();
    private final Vector3f turnE=new Vector3f();
    /** Turns a part by {@code yaw} about the world's vertical, which in the frame of what carries it (pitched {@code carry}) is
     *  (0, cos, -sin); the part's own pitch is applied first. With no yaw it changes nothing. */
    private void turn(ModelPart part,float yaw,float carry) {
        if(yaw==0F) return;
        turnQ.identity().rotateAxis(yaw,0F,Mth.cos(carry),-Mth.sin(carry)).rotateX(part.xRot).getEulerAnglesZYX(turnE);
        part.xRot=turnE.x;
        part.yRot+=turnE.y;
        part.zRot+=turnE.z;
    }

    /** The stand's pitch on the three tail links (the installed .35, .35, .26 were for a tail half as long). */
    static final float[] STAND_TAIL={.92F,.55F,.40F};   // gold r7: +.22 for the hips at 90 degrees (the tip sank .93 under the ground); gold r6: the root takes back the .30 the hips pitch further, so the tail lies where it did
}
