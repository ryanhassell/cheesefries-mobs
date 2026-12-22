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
import org.realisticworldgen.client.mob.ModelShapes;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Eurasian lynx with a split ruff, a black bobtail and distinct summer and winter coats.
 *  The head and legs stay on separate pivots so breathing leaves planted paws in place. */
public final class LynxModel extends EntityModel<LynxRenderState> {
    public static final int TEX_W=64,ADULT_TEX_H=64,KITTEN_TEX_H=32;
    /** The adult's gaits (ground units per cycle). The kitten's are these scaled by its size and by {@link #POS_SCALE} (see {@link #cycleFor}). */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,8F),
            TROT=new Gait.Cycle(Gait.Pattern.TROT,Gait.TROT_DUTY,12F),
            STALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.STALK_DUTY,5F),
            RUSH=new Gait.Cycle(Gait.Pattern.GALLOP,Gait.GALLOP_DUTY,24F);
    /** Ticks the POUNCE runs (the last ten of a rush that reaches its prey), and the share of it spent gathering. */
    public static final float POUNCE_TICKS=10F,GATHER=.6F;
    /** The adult's body centre above the ground at rest: what a crouch is measured against. */
    public static final float STAND=8.5F;
    /** A baby's walk position runs three times as fast (WalkAnimationState.positionScale), so a kitten's cycle is longer in position by this
     *  and its stance sweeps a third of the cycle's reach per position unit: a planted foot is still. */
    public static final float POS_SCALE=3F;
    /** How far the box at the end of each leg (fore_l, fore_r, hind_l, hind_r) reaches in front of, and behind, its axis, and half its width: what digs in when a foot is tilted. */
    private static final float[] ADULT_FRONT={2F,2F,1.5F,1.5F},ADULT_REAR={1F,1F,1.5F,1.5F},ADULT_WIDTH={1.8F,1.8F,1.6F,1.6F},
            KITTEN_FRONT={1F,1F,1F,1F},KITTEN_REAR={2F,2F,1F,1F},KITTEN_WIDTH={1F,1F,.5F,.5F};

    /** name, parent ("" root), box x,y,z, w,h,d, texture u,v, pivot x,y,z, rotation degrees. */
    private record P(String name,String parent,float x,float y,float z,int w,int h,int d,int u,int v,float px,float py,float pz,
                     float rx,float ry,float rz) {}
    private static P p(String n,String par,float x,float y,float z,int w,int h,int d,int u,int v,float px,float py,float pz,
                       float rx,float ry,float rz) {
        return new P(n,par,x,y,z,w,h,d,u,v,px,py,pz,rx,ry,rz);
    }
    private static final P[] KITTEN={
        p("body","",-2,-1.5F,-3,4,3,6,0,0, 0,20.5F,0, 0,0,0),
        p("head","",-2.5F,-2,-1,5,4,2,20,0, 0,20,-4, 0,0,0),
        p("muzzle","head",-1.5F,-.5F,-.5F,3,1,1,34,0, 0,.5F,-1.5F, 0,0,0),
        p("ear_l","head",-1,-2,-.5F,2,2,1,42,0, 1.5F,-2,0, 0,0,6),
        p("ear_r","head",-1,-2,-.5F,2,2,1,48,0, -1.5F,-2,0, 0,0,-4),
        p("fore_l","",-.5F,0,-1,1,2,2,54,0, 1.5F,21,-2, 0,0,0),
        p("fore_r","",-.5F,0,-1,1,2,2,0,9, -1.5F,21,-2, 0,0,0),
        p("forepaw_l","fore_l",-.5F,2,-1,2,1,3,6,9, 0,0,0, 0,0,0),
        p("forepaw_r","fore_r",-1.5F,2,-1,2,1,3,16,9, 0,0,0, 0,0,0),
        p("hind_l","",-.5F,0,-1,1,3,2,26,9, 1.5F,21,2, 0,0,0),
        p("hind_r","",-.5F,0,-1,1,3,2,32,9, -1.5F,21,2, 0,0,0),
        p("tail","",-.5F,-.5F,0,1,1,2,38,9, 0,20,3, -20,0,0)};

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-3.5F,-3F,-7F,7F,6F,14F)
                .texOffs(34,20).addBox(-2.5F,-3.4F,-8.5F,5F,5F,5F),PartPose.offsetAndRotation(0F,15.5F,0.5F,0.0872665F,0F,0F));
        var head=mesh.getRoot().addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(12,20).addBox(-3F,-2.5F,-3F,6F,5F,5F),PartPose.offset(0F,13.5F,-7.5F));
        head.addOrReplaceChild("ruff",CubeListBuilder.create()
                .texOffs(14,32).addBox(2F,-1.6F,-1.7F,2F,4F,3F)
                .texOffs(24,32).addBox(-4F,-1.6F,-1.7F,2F,4F,3F),PartPose.offset(0F,0.5F,-0.5F));
        head.addOrReplaceChild("muzzle",CubeListBuilder.create()
                .texOffs(28,39).addBox(-2F,-0.6F,-1.7F,4F,2F,2F),PartPose.offset(0F,1F,-2.5F));
        head.addOrReplaceChild("ear_l",CubeListBuilder.create()
                .texOffs(12,39).addBox(-1F,-2.5F,-1F,2F,3F,2F)
                .texOffs(40,39).addBox(-0.1F,-4F,-0.5F,1F,2F,1F),PartPose.offsetAndRotation(2F,-2F,-0.1F,0F,0F,0.139626F));
        head.addOrReplaceChild("ear_r",CubeListBuilder.create()
                .texOffs(20,39).addBox(-1F,-2.5F,-1F,2F,3F,2F)
                .texOffs(44,39).addBox(-0.9F,-4F,-0.5F,1F,2F,1F),PartPose.offsetAndRotation(-2F,-2F,-0.1F,0F,0F,-0.10472F));
        var fore_l=mesh.getRoot().addOrReplaceChild("fore_l",CubeListBuilder.create()
                .texOffs(34,32).addBox(-1F,0F,-1F,2F,5F,2F),PartPose.offset(2F,17F,-4F));
        var fore_r=mesh.getRoot().addOrReplaceChild("fore_r",CubeListBuilder.create()
                .texOffs(42,32).addBox(-1F,0F,-1F,2F,5F,2F),PartPose.offset(-2F,17F,-4F));
        fore_l.addOrReplaceChild("forepaw_l",CubeListBuilder.create()
                .texOffs(50,32).addBox(-1.2F,5F,-2F,3F,2F,3F),PartPose.offset(0F,0F,0F));
        fore_r.addOrReplaceChild("forepaw_r",CubeListBuilder.create()
                .texOffs(0,39).addBox(-1.8F,5F,-2F,3F,2F,3F),PartPose.offset(0F,0F,0F));
        mesh.getRoot().addOrReplaceChild("hind_l",CubeListBuilder.create()
                .texOffs(42,0).addBox(-1.6F,0F,-1.5F,3F,9F,3F),PartPose.offset(2F,15F,4.5F));
        mesh.getRoot().addOrReplaceChild("hind_r",CubeListBuilder.create()
                .texOffs(0,20).addBox(-1.4F,0F,-1.5F,3F,9F,3F),PartPose.offset(-2F,15F,4.5F));
        mesh.getRoot().addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(0,32).addBox(-1F,-1F,-1F,2F,2F,5F),PartPose.offsetAndRotation(0F,13.3F,6F,0.436332F,0F,0F));
        return LayerDefinition.create(mesh,64,64);
    }

    public static LayerDefinition createKittenLayer() {return layer(KITTEN,TEX_W,KITTEN_TEX_H);}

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

    // ---------------------------------------------------------------- the pose vector (offsets from rest, blended as a whole)
    private static final int B_Y=0,B_X=1,B_YR=2,B_ZR=3,B_SY=4,
            H_Y=5,H_Z=6,H_X=7,H_YR=8,H_ZR=9,RUFF=10,MUZ=11,
            EL_Z=12,EL_X=13,EL_Y=14,ER_Z=15,ER_X=16,ER_Y=17,T_X=18,T_Y=19,T_Z=20,
            LEG=21,PAW=37,T_DY=39,T_DX=40,T_DZ=41,N=42;

    private final ModelPart body,head,muzzle,ruff,earL,earR,tail,paws[]=new ModelPart[2],legs[]=new ModelPart[4];
    private final boolean kitten;
    private final float k,foreLen,hindLen,legBox,pawH;
    private final float bodyY0,bodyX0,headY0,headZ0,tailX0,tailY0,tailXp0,tailZ0,earLz0,earRz0;
    /** The stub's pivot as seen from the body's pivot at rest (x, y, z): the stub is carried by the rump, so it turns with the body about that pivot. */
    private final org.joml.Vector3f stubOffset;
    private final org.joml.Quaternionf bodyRestTurn;
    private final float[] legY0=new float[4],legZ0=new float[4],legX=new float[4];
    private final Gait.Foot foot=new Gait.Foot();
    private final org.joml.Matrix3f faceTurn=new org.joml.Matrix3f();
    private final float[] cur=new float[N],prev=new float[N];

    public LynxModel(ModelPart root) {
        super(root);
        body=root.getChild("body");head=root.getChild("head");
        muzzle=head.getChild("muzzle");
        kitten=!head.hasChild("ruff");
        ruff=kitten?null:head.getChild("ruff");
        earL=head.getChild("ear_l");earR=head.getChild("ear_r");
        legs[0]=root.getChild("fore_l");legs[1]=root.getChild("fore_r");legs[2]=root.getChild("hind_l");legs[3]=root.getChild("hind_r");
        paws[0]=legs[0].getChild("forepaw_l");paws[1]=legs[1].getChild("forepaw_r");
        tail=root.getChild("tail");
        bodyY0=body.y;bodyX0=body.xRot;headY0=head.y;headZ0=head.z;tailX0=tail.xRot;tailY0=tail.y;tailXp0=tail.x;tailZ0=tail.z;earLz0=earL.zRot;earRz0=earR.zRot;
        stubOffset=new org.joml.Vector3f(tail.x-body.x,tail.y-body.y,tail.z-body.z);
        bodyRestTurn=new org.joml.Quaternionf().rotationZYX(body.zRot,body.yRot,body.xRot);
        for(int i=0;i<4;i++) {legY0[i]=legs[i].y;legZ0[i]=legs[i].z;legX[i]=legs[i].x;}
        foreLen=Gait.GROUND-legs[0].y;hindLen=Gait.GROUND-legs[2].y;
        pawH=kitten?1F:2F;legBox=foreLen-pawH;
        k=(Gait.GROUND-bodyY0)/STAND;
    }

    /** The cycle of a pose for this rig (the kitten's is its size, and a baby's walk position runs three times as fast). */
    public Gait.Cycle cycleFor(LynxRenderState.Pose pose) {
        var c=switch(pose) {case TROT->TROT;case STALK->STALK;case RUSH->RUSH;default->WALK;};
        return kitten?c.scaled(k*POS_SCALE):c;
    }

    // ---------------------------------------------------------------- the easing between poses (per lynx UUID)
    private static final class Ease {
        LynxRenderState.Pose cur,prev;float since,last;
    }
    private final Map<UUID,Ease> eases=new LinkedHashMap<>(16,.75F,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<UUID,Ease> eldest) {return size()>48;}
    };
    /** Ticks a change of pose is eased over (a strike or a hiss is nearly instant). */
    static float easeTicks(LynxRenderState.Pose to) {
        return switch(to) {case POUNCE,HISS->2F;case CROUCH,RUSH->4F;default->7F;};
    }

    @Override public void setupAnim(LynxRenderState st) {
        // Untracked previews have no shared pose history.
        if(st.animationId==null) {pose(st,st.pose,1F,100F);return;}
        var e=eases.computeIfAbsent(st.animationId,id->new Ease());
        if(e.cur==null||st.ageInTicks<e.last-2F) {e.cur=e.prev=st.pose;e.since=st.ageInTicks-100F;}
        else if(st.pose!=e.cur) {e.prev=e.cur;e.cur=st.pose;e.since=st.ageInTicks;}
        e.last=st.ageInTicks;
        float ticks=st.ageInTicks-e.since;
        pose(st,e.prev,Math.clamp(ticks/easeTicks(e.cur),0F,1F),ticks);
    }

    /** Poses the model for {@code st.pose}, eased {@code blend} (0..1) from {@code from}, the current pose having run {@code poseTicks}. */
    public void pose(LynxRenderState st,LynxRenderState.Pose from,float blend,float poseTicks) {
        resetPose();
        compute(st.pose,st,poseTicks,cur);
        float e=MobAnimations.ease(blend);
        if(e<1F&&from!=st.pose) {
            compute(from,st,poseTicks+easeTicks(st.pose),prev);
            for(int i=0;i<N;i++) cur[i]=Mth.lerp(e,prev[i],cur[i]);
        }
        apply(cur);
        if(e<1F&&from!=st.pose) {
            // Interpolating two planted endpoints rotates a long leg through the floor midway.
            // Correct the blended pivot, leaving any deliberately lifted paw in the air.
            for(int i=0;i<4;i++) {
                float low=soleY(i);
                if(i<2) {
                    float pitch=legs[i].xRot+paws[i].xRot;
                    float depth=pitch>0?(kitten?1:2):(kitten?2:1);
                    low+=pawH*(Mth.cos(pitch)-1)+depth*Math.abs(Mth.sin(pitch));
                }
                legs[i].y-=Math.max(0,low-Gait.GROUND);
            }
        }
        if(kitten) clearChin();
    }

    /** A kitten's cheek is wider than its muzzle. Either can be the lowest point when the head rolls. */
    private void clearChin() {
        var turn=faceTurn.rotationZYX(head.zRot,head.yRot,head.xRot);
        float cheek=2.5F*Math.abs(turn.m01())+2F*Math.abs(turn.m11())+Math.abs(turn.m21());
        float nose=muzzle.y*turn.m11()+muzzle.z*turn.m21();
        turn.rotateX(muzzle.xRot);
        nose+=1.5F*Math.abs(turn.m01())+.5F*(Math.abs(turn.m11())+Math.abs(turn.m21()));
        head.y=Math.min(head.y,Gait.GROUND-.04F-Math.max(cheek,nose));
    }

    private void apply(float[] o) {
        body.y=bodyY0+o[B_Y];body.xRot=bodyX0+o[B_X];body.yRot=o[B_YR];body.zRot=o[B_ZR];body.yScale=1F+o[B_SY];
        head.y=headY0+o[H_Y];head.z=headZ0+o[H_Z];head.xRot=o[H_X];head.yRot=o[H_YR];head.zRot=o[H_ZR];
        muzzle.xRot=o[MUZ];
        if(ruff!=null) {ruff.xScale=1F+o[RUFF];ruff.yScale=1F+o[RUFF]*.6F;}
        earL.zRot=earLz0+o[EL_Z];earL.xRot=o[EL_X];earL.yRot=o[EL_Y];
        earR.zRot=earRz0+o[ER_Z];earR.xRot=o[ER_X];earR.yRot=o[ER_Y];
        tail.x=tailXp0+o[T_DX];tail.y=tailY0+o[T_DY];tail.z=tailZ0+o[T_DZ];tail.xRot=tailX0+o[T_X];tail.yRot=o[T_Y];tail.zRot=o[T_Z];
        for(int i=0;i<4;i++) {
            int b=LEG+i*4;
            legs[i].y=legY0[i]+o[b];legs[i].z=legZ0[i]+o[b+1];legs[i].xRot=o[b+2];legs[i].zRot=o[b+3];
            legs[i].yRot=yawOf(i);
        }
        // the paw turns about the ankle (the end of the leg box) so it stays flat on the floor whatever the leg does
        for(int i=0;i<2;i++) {
            float phi=o[PAW+i];
            paws[i].xRot=phi;paws[i].y=legBox*(1F-Mth.cos(phi));paws[i].z=-legBox*Mth.sin(phi);
        }
    }

    /** Where the sole of leg {@code i} must be, and how the leg is told to get there (planted, folded, raised or leaping). */
    private void leg(float[] o,int i,float back,float down,float lift,float roll) {
        foot.back=back;foot.down=down-lift;
        solveLeg(o,i,roll);
    }
    /** Solves the leg to the target in {@code foot}: the end of the leg's axis rides above the sole by the heel, so the corner of a tilted
     *  foot touches the floor instead of sinking into it. */
    private void solveLeg(float[] o,int i,float roll) {
        if(i<2) {
            // a fore leg is the leg box to the ankle and a paw kept FLAT under it: the ankle is the target, the paw's height below it
            Gait.solveOne(foot,legBox,pawH);
            int b=LEG+i*4;
            o[b]=foot.slideY;o[b+1]=foot.slideZ;o[b+2]=foot.upper;o[b+3]=roll;
            o[PAW+i]=-foot.upper;
            return;
        }
        float len=hindLen;
        float down=foot.down,heel=0F;
        for(int pass=0;pass<4;pass++) heel=heel((float)Mth.atan2(foot.back,Math.max(.01F,down-heel)),roll,i);   // the heel depends on the tilt it changes
        foot.down=Math.max(.01F,down-heel);
        Gait.solveOne(foot,len,0);
        int b=LEG+i*4;
        o[b]=foot.slideY;o[b+1]=foot.slideZ;o[b+2]=foot.upper;o[b+3]=roll;
    }
    private float heel(float pitch,float roll,int leg) {
        float depth=pitch>0?(kitten?KITTEN_FRONT:ADULT_FRONT)[leg]:(kitten?KITTEN_REAR:ADULT_REAR)[leg],width=(kitten?KITTEN_WIDTH:ADULT_WIDTH)[leg],yaw=yawOf(leg);
        // the low corner of a tilted box: its depth along the tilt, its width along the roll, and the yaw turning the depth toward the width
        return depth*Math.abs(Mth.sin(pitch))*Mth.cos(yaw)+width*(Math.abs(Mth.sin(roll))+Math.abs(Mth.sin(pitch)*Mth.sin(yaw)));
    }
    /** Each foot is turned a little off true, out of step with its pair. */
    private static float yawOf(int leg) {return (leg%2==0?1:-1)*.03F+ModelShapes.jitter(leg,7)*.04F;}
    /** How far the end of leg {@code i}'s axis rides above the sole in the pose last applied (the tilted foot's low corner). */
    public float heel(int leg) {return heel(legs[leg].xRot,legs[leg].zRot,leg);}
    private float hip(int i,float drop) {return (i<2?foreLen:hindLen)-drop;}

    static float bell(float s) {return (float)Math.pow(Math.max(0F,Mth.sin(Mth.PI*Math.clamp(s,0F,1F))),.8);}

    /** One pose as offsets from the rest pose. {@code drop} is how far the whole body is lowered; every leg then reaches the floor. */
    private void compute(LynxRenderState.Pose pose,LynxRenderState st,float poseTicks,float[] o) {
        java.util.Arrays.fill(o,0F);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float speed=Math.min(1F,st.walkAnimationSpeed),pos=st.walkAnimationPos;
        var cycle=cycleFor(pose);
        float drive=Gait.settle(speed),still=1F-drive;
        float g=pos/cycle.stride();
        float breath=Mth.sin(t*.11F+own);
        float drop=0,headDrop=0,headFwd=0,headX=0,headYaw=0,headRoll=0,bodyX=0,bodyYaw=0,tailX=0,tailYaw=0,earOut=0,earBack=0,earFwd=0,
                ruffOut=0,mouth=0,clear=1.2F*k,bob=0,breathAmp=.012F,breathRate=1F,calm=1F;
        // 0 gait (a planted foot on the cycle), 1 a given sole target; per leg
        boolean gaited=true;
        float[] back=new float[4],down=new float[4],lift=new float[4];
        boolean[] given=new boolean[4];
        float legDropExtra=0;

        switch(pose) {
            case IDLE -> {
                headYaw=.30F*Math.clamp(Mth.sin(t*Mth.PI/70F+own)*3F,-1,1)*still;
                headX=.03F*breath*still;
                headRoll=.07F*Mth.sin(t*.017F+own*3.3F)*still;
                tailYaw=.12F*Mth.sin(t*.043F+own*1.9F);
            }
            case WALK,TROT -> {
                bob=Mth.abs(Mth.sin(g*Mth.TWO_PI))*drive;
                headYaw=.07F*Mth.sin(g*Mth.TWO_PI)*drive;
                headX=-.04F*Mth.sin(g*Mth.TWO_PI*2)*drive;
                bodyX=.03F*Mth.sin(g*Mth.TWO_PI*2+.6F)*drive;
                bodyYaw=.04F*Mth.sin(g*Mth.TWO_PI)*drive;
                tailYaw=.2F*Mth.sin(g*Mth.TWO_PI-.7F)*drive+.1F*Mth.sin(t*.03F+own)*still;
                if(pose==LynxRenderState.Pose.TROT) {clear=1.7F*k;earBack=.12F;}
            }
            case STALK -> {
                drop=2.7F*k;headDrop=3.4F*k;headFwd=-1F*k;headX=.30F;clear=1F*k;earFwd=.22F;
                headYaw=.10F*Mth.sin(t*.05F+own)*still;
                tailYaw=.3F*Mth.sin(t*.07F+own)+.1F*Mth.sin(g*Mth.TWO_PI)*drive;
                tailX=-.2F;
                bodyYaw=.03F*Mth.sin(g*Mth.TWO_PI)*drive;
            }
            case RUSH -> {
                drop=1.2F*k;headDrop=.8F*k;headFwd=-1.5F*k;headX=.12F;clear=2.4F*k;earBack=.55F;
                float arch=Mth.sin(g*Mth.TWO_PI+.4F);
                bodyX=.13F*arch*Math.max(drive,.2F);
                bob=(.5F+.5F*arch)*1.0F*Math.max(drive,.2F);
                headX+=-.5F*bodyX;
                tailX=.25F*arch;tailYaw=.12F*Mth.sin(g*Mth.TWO_PI);
            }
            case CROUCH -> {
                // belly down for the ambush: the body centre at 41 per cent of its standing height, the head low and still
                drop=5.0F*k;headDrop=.9F*k;headFwd=-.7F*k;headX=.28F;bodyX=-.06F;
                gaited=false;
                for(int i=0;i<4;i++) given[i]=true;
                float hf=hip(0,drop),hh=hip(2,drop);
                back[0]=back[1]=-.74F*foreLen;
                back[2]=-(float)Math.sqrt(Math.max(0,hindLen*hindLen-hh*hh));
                back[3]=back[2];
                down[0]=down[1]=hf;down[2]=down[3]=hh;
                breathAmp=.03F;
                calm=1F;
                tailYaw=.18F*Mth.sin(t*.047F+own)+.05F;
                tailX=.12F*Mth.sin(t*.083F+own*2)+.15F;
            }
            case POUNCE -> {
                float u=Math.clamp(poseTicks/POUNCE_TICKS,0F,1F);
                gaited=false;
                for(int i=0;i<4;i++) given[i]=true;
                if(u<GATHER) {
                    float gt=MobAnimations.ease(u/GATHER);
                    drop=3.0F*k*gt;bodyX=-.14F*gt;headDrop=.6F*k*gt;headX=.12F+.12F*gt;headFwd=-.4F*k*gt;
                    float hf=hip(0,drop),hh=hip(2,drop+1.2F*k*gt);
                    back[0]=back[1]=0F;back[2]=back[3]=0F;   // the feet stay where they were put while the body settles onto them
                    down[0]=down[1]=hf;down[2]=down[3]=hh;
                    legDropExtra=1.2F*k*gt;
                    earFwd=.3F;tailX=.1F;tailYaw=.5F*Mth.sin(t*.4F)*gt;
                } else {
                    float s=(u-GATHER)/(1F-GATHER),sig=MobAnimations.ease((s-.15F)/.15F)*MobAnimations.ease((.95F-s)/.2F);   // planted until the take-off, then reaching
                    drop=3.0F*k*(1F-s)-4.0F*k*Mth.sin(Mth.PI*s);
                    bodyX=-.14F*(1F-s)+.10F*sig;headDrop=.6F*k*(1F-s);headFwd=-.3F*k*sig;headX=.24F*(1F-s)-.08F*sig;
                    earBack=.5F*sig;tailX=.5F*sig;
                    float hf=hip(0,drop),hh=hip(2,drop);
                    float fa=1.38F,ha=-.9F;
                    float fB=foreLen*Mth.sin(fa),fD=foreLen*Mth.cos(fa),hB=hindLen*Mth.sin(-ha),hD=hindLen*Mth.cos(ha);
                    back[0]=back[1]=-fB*sig;down[0]=down[1]=Mth.lerp(sig,hf,fD);
                    back[2]=back[3]=hB*sig;
                    down[2]=down[3]=Mth.lerp(sig,hh,hD);
                }
            }
            case EAT -> {
                drop=1.5F*k;headDrop=4.0F*k;headFwd=-2F*k;headX=.85F+.10F*Mth.sin(t*.6F+own)*calm;
                headYaw=.12F*Mth.sin(t*.13F+own);bodyX=.06F;earBack=.1F;
                tailYaw=.1F*Mth.sin(t*.05F+own);
            }
            case GROOM -> {
                // sat back on the haunches is too much for one box: the near forepaw is lifted to the mouth and the head dips to lick it
                drop=.8F*k;headDrop=(kitten?.1F:1.4F)*k;headFwd=-.6F*k;
                headX=.55F+.14F*Mth.sin(t*.35F+own);headYaw=-.45F;headRoll=.03F;
                given[0]=true;back[0]=(kitten?-.91F:-.85F)*foreLen;down[0]=hip(0,drop)-.05F*foreLen;
                lift[0]=kitten?.25F:1.25F;
                tailYaw=.2F*Mth.sin(t*.04F+own);earOut=.05F;
            }
            case REST -> {
                drop=5.0F*k;headDrop=1.0F*k;headFwd=-.4F*k;headX=.10F;bodyX=-.06F;
                gaited=false;for(int i=0;i<4;i++) given[i]=true;
                float hh=hip(2,drop);
                back[0]=back[1]=-.43F*foreLen;down[0]=down[1]=hip(0,drop);
                back[2]=back[3]=-(float)Math.sqrt(Math.max(0,hindLen*hindLen-hh*hh));down[2]=down[3]=hh;
                breathAmp=.03F;breathRate=.55F;earOut=.12F;
                headYaw=.2F*Mth.sin(t*.0125F+own);tailYaw=.5F;
            }
            case SLEEP -> {
                drop=5.2F*k;headDrop=3.0F*k;headFwd=-.2F*k;headX=.45F;headYaw=-.9F;headRoll=.12F;bodyX=-.04F;bodyYaw=.12F;
                gaited=false;for(int i=0;i<4;i++) given[i]=true;
                float hh=hip(2,drop);
                back[0]=back[1]=-.28F*foreLen;down[0]=down[1]=hip(0,drop);
                back[2]=back[3]=-(float)Math.sqrt(Math.max(0,hindLen*hindLen-hh*hh));down[2]=down[3]=hh;
                breathAmp=.04F;breathRate=.38F;earOut=.3F;tailYaw=1.3F;tailX=.1F;
            }
            case HISS -> {
                drop=1.5F*k;headDrop=1.0F*k;headFwd=-1.0F*k;headX=-.08F;bodyX=.10F;
                headYaw=.07F*Mth.sin(t*1.7F+own);earOut=.5F;earBack=.9F;ruffOut=.18F;mouth=-.35F;
                tailX=.9F;tailYaw=.3F*Mth.sin(t*.9F+own);
            }
            case CALL -> {
                headDrop=-.6F*k;headFwd=-1.0F*k;headX=-.55F+.04F*Mth.sin(t*.5F);bodyX=-.08F;
                ruffOut=.10F+.05F*Mth.sin(t*.5F);mouth=-.30F;breathAmp=.03F;breathRate=2.2F;
                earFwd=.1F;tailX=.05F;
            }
        }

        // the body may not sink through the floor (a kitten's belly is nearer it): its lowest corner stays on or above the ground
        {
            float bx=Math.abs(bodyX0+bodyX)+Math.abs(breathAmp)+.02F;
            float lowest=bodyY0+drop-bob*.3F*k+(kitten?1.5F:3F)*Mth.cos(bx)+(kitten?3F:7F)*Math.abs(Mth.sin(bx));
            if(lowest>Gait.GROUND) {
                float cut=lowest-Gait.GROUND;
                drop-=cut;
                for(int i=0;i<4;i++) if(given[i]) down[i]+=cut;   // the hips are that much higher
            }
        }
        // The legs
        for(int i=0;i<4;i++) {
            float extra=i>=2?legDropExtra:0F;
            float h=hip(i,drop+extra);
            float roll=i<2?0F:(i%2==0?1:-1)*.04F*(1F+.5F*Math.min(1F,drop/(5F*k+1e-3F)));   // a fore paw stays flat: no roll
            if(given[i]) {
                leg(o,i,back[i],down[i],lift[i],roll);
            } else {
                Gait.path(foot,cycle.phase(pos,i,4),cycle.duty(),cycle.reach()*drive/(kitten?POS_SCALE:1F),h,clear*drive);
                solveLeg(o,i,roll);
            }
            // the hips are fixed in the air: the lowered hip is the rest hip plus the drop (+ the haunch's extra for the pounce)
            o[LEG+i*4]+=drop+extra;
        }
        // paws: kept flat by the solver; an adult's foot leaving the ground rolls its toes down (a kitten's one-unit paw does not: its toe would stay in the studio's contact band while the sole's middle moves, which reads as a skate), a raised paw is bent, a leap points them
        for(int i=0;i<2;i++) {
            float ph=cycle.phase(pos,i,4);ph-=Mth.floor(ph);
            if(gaited&&!kitten&&ph>=cycle.duty()) o[PAW+i]+=.35F*Mth.sin((ph-cycle.duty())/(1F-cycle.duty())*Mth.PI)*drive;
            if(pose==LynxRenderState.Pose.POUNCE&&poseTicks>=POUNCE_TICKS*GATHER) {
                float s2=(poseTicks/POUNCE_TICKS-GATHER)/(1F-GATHER);
                o[PAW+i]+=.5F*MobAnimations.ease((s2-.15F)/.15F)*MobAnimations.ease((.95F-s2)/.2F);
            }
        }
        if(pose==LynxRenderState.Pose.GROOM) o[PAW]-=.12F+.04F*Mth.sin(t*.35F+own);

        // The body
        float rate=breathRate;
        float br=Mth.sin(t*.11F*rate+own);
        o[B_Y]=drop-.30F*k*bob;
        o[B_X]=bodyX+breathAmp*br+(pose==LynxRenderState.Pose.IDLE?.02F*Mth.sin(t*.05F+own)*still:0F);
        o[B_YR]=bodyYaw;
        o[B_ZR]=pose==LynxRenderState.Pose.IDLE?.02F*Mth.sin(t*.031F+own*1.7F)*still:0F;
        o[B_SY]=pose==LynxRenderState.Pose.CROUCH?0F:.015F*br;
        // The head
        // the head may not sink through the floor (a kitten's is wider than its body is deep)
        float low=headY0+drop+headDrop+(kitten?2F:2.9F)*Mth.cos(headX)+(kitten?1F:4.2F)*Math.abs(Mth.sin(headX));
        if(low>Gait.GROUND-.05F) headDrop-=low-(Gait.GROUND-.05F);
        o[H_Y]=drop+headDrop;o[H_Z]=headFwd;o[H_X]=headX;o[H_YR]=headYaw;o[H_ZR]=headRoll;
        o[RUFF]=ruffOut;o[MUZ]=mouth;
        // The ears, one at a time: a slow sway for both, a flick that is its own for each, forward when alert, flat when hissing
        float flickL=Math.max(0F,Mth.sin(t*.113F+own))*Math.max(0F,Mth.sin(t*.031F+own*1.3F-1F));
        float flickR=Math.max(0F,Mth.sin(t*.097F+own*2.2F+2.1F))*Math.max(0F,Mth.sin(t*.037F+own*.7F+1F));
        o[EL_Z]=.09F*Mth.sin(t*.10F+own)*calm+earOut;
        o[EL_X]=.35F*flickL*calm-earBack+earFwd;
        o[EL_Y]=.05F*Mth.sin(t*.068F+own*1.9F)*calm;
        o[ER_Z]=-.08F*Mth.sin(t*.086F+own*1.4F+2.1F)*calm-earOut;
        o[ER_X]=.35F*flickR*calm-earBack+earFwd;
        o[ER_Y]=.05F*Mth.sin(t*.077F+own*2.6F)*calm;
        // The stub: the base answers the body, and it twitches on its own
        float late=MobAnimations.lag(t,2.4F);
        o[T_X]=tailX+.08F*Mth.sin(late*.034F+own+1F)*calm;
        o[T_DY]=drop-.30F*k*bob;   // the stub is carried by the rump: lowered with the body AND turned with it about the body's pivot
        {
            var turn=new org.joml.Quaternionf().rotationZYX(o[B_ZR],o[B_YR],bodyX0+o[B_X]);
            var moved=turn.mul(new org.joml.Quaternionf(bodyRestTurn).invert(),new org.joml.Quaternionf()).transform(new org.joml.Vector3f(stubOffset));
            o[T_DX]=moved.x-stubOffset.x;o[T_DY]+=moved.y-stubOffset.y;o[T_DZ]=moved.z-stubOffset.z;
        }
        o[T_Y]=tailYaw+.08F*Mth.sin(late*.021F+own*1.9F)*calm;
    }

    /** The height of the sole of leg {@code i} above... below the origin, in model units (24 when planted) in the pose last applied. */
    public float soleY(int leg) {
        var p=legs[leg];
        return leg<2?p.y+legBox*Mth.cos(p.xRot)+pawH:p.y+hindLen*Mth.cos(p.xRot)+heel(leg);
    }
    /** The z of the sole's reference point (the ankle for a fore leg, the axis end for a hind one) in the pose last applied. */
    public float soleZ(int leg) {
        var p=legs[leg];
        return p.z+(leg<2?legBox:hindLen)*Mth.sin(p.xRot);
    }

    /** The body centre's height above the ground in a pose, in units: what the CROUCH and STALK Musts measure. */
    public float standingCentre() {return Gait.GROUND-bodyY0;}
}
