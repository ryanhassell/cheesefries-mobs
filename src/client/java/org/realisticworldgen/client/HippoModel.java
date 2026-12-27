package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.UvPack;

public final class HippoModel extends EntityModel<HippoRenderState> {
    public static final int ADULT_TEX=128,CALF_TEX=64;
    /** The individual (0 to 1) whose phase is the pick's constant {@code .37 tau}. */
    public static final float REF_INDIVIDUAL=.37F;
    /** Radians of cycle per unit of walk position: the walk, the trot, the charge and the bed walk. */
    public static final float WALK_RATE=.6662F,TROT_RATE=.9F,CHARGE_RATE=1.05F,BED_RATE=.45F;
    /** The idle channels' periods in ticks (the pick's rates .11, .03, .021, .113, .031 and .07 rad per tick, rounded): breath, head pitch, head yaw, the ear flick's two gates, the tail. */
    public static final int[] IDLE_PERIODS={57,209,299,56,203,90};

    /** Rear-centre hinge of the head (x 0), the jaw's hinge in head-local units, and the leg hip heights and z (the pick's {@code Dims}). */
    record Dims(float headY,float headZ,float jawY,float jawZ,float legY,float legZ,float legHalfLen,float legAmp) {}
    /** The most a calf's leg swing may be multiplied in the new gaits: 1 is the pick's own calf walk swing (.45 rad, 26 degrees), which reads right on a 3-tall stump; more folds the four stumps into wedges. */
    static final float CALF_AMP_MUL=1F;
    static final Dims DIMS_B=new Dims(10.5F,-18F,1.5F,-8F,17F,13F,7F,.35F);
    static final Dims DIMS_AY=new Dims(19.5F,-5F,.5F,-4F,21F,3F,3F,.45F);

    // ---------------------------------------------------------------------------------------------------- the pick's geometry
    /** The picked look B, adult: HippoCandidates.adult(true), lines 41-68. */
    public static LayerDefinition adult() {
        var pack=new UvPack(128,128);
        var root=new MeshDefinition();
        var r=root.getRoot();
        Dims d=DIMS_B;
        r.addOrReplaceChild("barrel",pack.box(-11,0,-20,22,16,40),PartPose.offset(0,2,0));
        r.addOrReplaceChild("rump_slab",pack.box(-9,0,0,18,3,18),PartPose.offset(0,0,0));
        var head=r.addOrReplaceChild("head",pack.box(-8,-6.5F,-8,16,13,8),PartPose.offset(0,d.headY(),d.headZ()));
        float my=-6.5F;
        head.addOrReplaceChild("brow",pack.box(-9,-7.5F,-7,18,3,4),PartPose.ZERO);
        head.addOrReplaceChild("muzzle",pack.box(-10,my,-14,20,8,6),PartPose.ZERO);
        var jaw=head.addOrReplaceChild("jaw",pack.box(-9,0,-8,18,3,8),PartPose.offset(0,d.jawY(),d.jawZ()));
        jaw.addOrReplaceChild("tusk_l",pack.box(-1,-3,-7.5F,2,4,2),PartPose.offset(-6,0,0));
        jaw.addOrReplaceChild("tusk_r",pack.box(-1,-3,-7.5F,2,4,2),PartPose.offset(6,0,0));
        float ey=-8.5F,ez=-2.5F;
        head.addOrReplaceChild("ear_l",pack.box(-1.5F,0,0,3,3,0),PartPose.offsetAndRotation(-6,ey,ez,0,.52F,0));
        head.addOrReplaceChild("ear_r",pack.box(-1.5F,0,0,3,3,0),PartPose.offsetAndRotation(6,ey,ez,0,-.52F,0));
        legs(r,pack,new float[]{-7,7,-7,7},new float[]{-13,-13,13,13},d.legY(),7,8,7);
        r.addOrReplaceChild("tail",pack.box(-1.5F,0,0,3,6,2),PartPose.offsetAndRotation(0,5,19,.14F,0,0));
        return LayerDefinition.create(root,128,128);
    }

    private static void legs(PartDefinition r,UvPack pack,float[] x,float[] z,float y,int w,int dz,int h) {
        String[] names={"leg_fl","leg_fr","leg_hl","leg_hr"};
        for(int i=0;i<4;i++) r.addOrReplaceChild(names[i],pack.box(-w/2F,0,-dz/2F,w,h,dz),PartPose.offset(x[i],y,z[i]));
    }

    /** The picked look B, calf: HippoCandidates.young(true), lines 76-93, at its own size. */
    public static LayerDefinition calf() {
        var pack=new UvPack(64,64);
        var root=new MeshDefinition();
        var r=root.getRoot();
        Dims d=DIMS_AY;
        r.addOrReplaceChild("barrel",pack.box(-4,0,-6,8,6,12),PartPose.offset(0,16,0));
        var head=r.addOrReplaceChild("head",pack.box(-3,-2.5F,-4,6,5,4),PartPose.offset(0,d.headY(),d.headZ()));
        head.addOrReplaceChild("brow",pack.box(-3.5F,-3.5F,-3,7,2,2),PartPose.ZERO);
        head.addOrReplaceChild("muzzle",pack.box(-4,-2.5F,-7,8,3,3),PartPose.ZERO);
        head.addOrReplaceChild("jaw",pack.box(-3,0,-3,6,1,3),PartPose.offset(0,d.jawY(),d.jawZ()));
        head.addOrReplaceChild("ear_l",pack.box(-1,0,0,2,2,0),PartPose.offsetAndRotation(-2,-3.5F,-1.5F,0,.52F,0));
        head.addOrReplaceChild("ear_r",pack.box(-1,0,0,2,2,0),PartPose.offsetAndRotation(2,-3.5F,-1.5F,0,-.52F,0));
        legs(r,pack,new float[]{-2.25F,2.25F,-2.25F,2.25F},new float[]{-3,-3,3,3},d.legY(),3,4,3);
        r.addOrReplaceChild("tail",pack.box(-.5F,0,0,1,2,1),PartPose.offset(0,18,5.5F));
        return LayerDefinition.create(root,64,64);
    }

    public static LayerDefinition createBodyLayer() {return adult();}
    public static LayerDefinition createCalfLayer() {return calf();}

    // ---------------------------------------------------------------------------------------------------- the rig
    private final boolean calf;
    private final Dims d;
    private final ModelPart barrel,slab,head,jaw,earL,earR,tail;
    private final ModelPart[] legs;
    private final ModelPart[] all;
    /** Rest pose of every part in {@link #all}: x y z xRot yRot zRot. */
    private final float[][] rest;
    /** The lie: how far the barrel, the head and the tail drop to lie on the floor, and how far a folded leg's hip drops (the pick draws no lie). */
    private final float bellyDrop,headDrop,legDrop;

    public HippoModel(ModelPart root) {
        super(root);
        calf=!root.hasChild("rump_slab");
        d=calf?DIMS_AY:DIMS_B;
        barrel=root.getChild("barrel");slab=calf?null:root.getChild("rump_slab");head=root.getChild("head");jaw=head.getChild("jaw");
        earL=head.getChild("ear_l");earR=head.getChild("ear_r");tail=root.getChild("tail");
        legs=new ModelPart[]{root.getChild("leg_fl"),root.getChild("leg_fr"),root.getChild("leg_hl"),root.getChild("leg_hr")};
        all=calf?new ModelPart[]{barrel,head,jaw,earL,earR,tail,legs[0],legs[1],legs[2],legs[3]}
                :new ModelPart[]{barrel,slab,head,jaw,earL,earR,tail,legs[0],legs[1],legs[2],legs[3]};
        rest=new float[all.length][];
        for(int i=0;i<all.length;i++) rest[i]=new float[]{all[i].x,all[i].y,all[i].z,all[i].xRot,all[i].yRot,all[i].zRot};
        // the pick's barrels hang their underside at 18 (calf 22) over a floor at 24, and the lowest of the head boxes is 17 (calf 22)
        bellyDrop=calf?2F:6F;headDrop=calf?2F:7F;legDrop=calf?1F:3F;
    }

    /** Back to the rest pose: every pose below SETS its values from here, never adds to the last frame's. */
    private void reset() {
        for(int i=0;i<all.length;i++) {
            var p=all[i];var s=rest[i];
            p.x=s[0];p.y=s[1];p.z=s[2];p.xRot=s[3];p.yRot=s[4];p.zRot=s[5];
        }
    }
    private float[] r(ModelPart p) {for(int i=0;i<all.length;i++) if(all[i]==p) return rest[i];throw new IllegalArgumentException();}

    private static float sin(float x) {return (float)Math.sin(x);}
    private static float cos(float x) {return (float)Math.cos(x);}

    /** The walk position's cycle for a gait pose: radians, 0 for a pose that does not walk. */
    static float cycle(HippoRenderState.Pose pose,float pos) {
        return switch(pose) {
            case WALK->pos*WALK_RATE;case TROT->pos*TROT_RATE;case CHARGE->pos*CHARGE_RATE;case BED_WALK->pos*BED_RATE;default->0F;};
    }

    private static float gape(float progress) {
        float edge=HippoRenderState.YAWN_EDGE;
        float open=Math.clamp(Math.min(progress/edge,(1-progress)/edge),0,1);
        return open*open*(3-2*open);
    }

    @Override public void setupAnim(HippoRenderState state) {
        super.setupAnim(state);
        reset();
        var pose=state.pose;
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        // ---- the pick's poser, term for term (idle, walk, yawn) ----
        boolean walking=pose==HippoRenderState.Pose.WALK||pose==HippoRenderState.Pose.TROT||pose==HippoRenderState.Pose.CHARGE||pose==HippoRenderState.Pose.BED_WALK;
        boolean yawning=pose==HippoRenderState.Pose.YAWN;
        // the gait's weights on the pick's walk: the walk is 1, 1, 1 (the pick); the trot, the charge and the bed walk are new poses
        float bobMul=1F,ampMul=1F,liftMul=1F;
        float[] phaseOf={0,Mth.PI,Mth.PI,0};
        switch(pose) {
            case TROT->{bobMul=2.4F;ampMul=1.55F;liftMul=1.5F;}
            case CHARGE->{bobMul=3.2F;ampMul=1.75F;liftMul=1.7F;}
            case BED_WALK->{bobMul=5F;ampMul=1.7F;liftMul=.6F;phaseOf=new float[]{0,.4F,Mth.PI,Mth.PI+.4F};}
            default->{}
        }
        // a calf's leg is 3 tall by 4 deep: past about 30 degrees the four stumps fold into two wedges and cross (the pick's calf walk swings 26)
        if(calf) ampMul=Math.min(ampMul,CALF_AMP_MUL);
        float cyc=cycle(pose,BabyWalk.pos(state.walkAnimationPos,state.isBaby));
        float amp=d.legAmp(),lift=(calf?.5F:1F)*liftMul;
        float breath=MobAnimations.breathe(t,.11F,own);
        float bob=walking?Mth.abs(Mth.sin(cyc))*.25F*(calf?.5F:1F)*bobMul:0;
        float env=yawning?gape(state.tell):0;

        barrel.y=r(barrel)[1]-bob+.05F*breath;
        if(slab!=null) slab.y=r(slab)[1]-bob+.05F*breath;
        head.y=r(head)[1]-bob+.05F*breath;
        head.xRot=r(head)[3]-.61F*env+(walking?.03F*Mth.sin(cyc*2):0)+(!walking&&!yawning?.02F*Mth.sin(t*.03F+own):0);
        head.yRot=(!walking&&!yawning?.10F*Mth.sin(t*.021F+own):0)+(walking?.03F*Mth.sin(cyc):0);
        jaw.xRot=r(jaw)[3]+1.66F*env;
        float flick=Math.max(0,Mth.sin(t*.113F+own))*Math.max(0,Mth.sin(t*.031F+own*1.3F-1));
        earL.zRot=r(earL)[5]+.35F*flick;
        earR.zRot=r(earR)[5]-.35F*flick;
        // the pick's walk swings the tail with the cycle; the new gaits let it trail the legs by .175 of a cycle (a follower lags its leader)
        float tailCyc=pose==HippoRenderState.Pose.WALK?cyc:cyc-1.1F;
        tail.xRot=r(tail)[3]+.10F*Mth.sin(t*.07F+own)+(walking?.12F*Mth.sin(tailCyc):0);
        tail.y=r(tail)[1]-bob;
        for(int i=0;i<4;i++) {
            float c=cyc+phaseOf[i];
            // the pick's walk swings each leg as a sine; the trot and the charge sweep a planted foot back at a constant rate (a triangle wave), so no foot skates
            float swing=pose==HippoRenderState.Pose.TROT||pose==HippoRenderState.Pose.CHARGE?(2F/Mth.PI)*(float)Math.asin(Mth.sin(c)):Mth.sin(c);
            legs[i].xRot=walking?amp*ampMul*swing:0;
            float th=legs[i].xRot;
            // a tilted box's lower corner dips below its foot: lift the leg by that much, and more while it swings forward
            float dip=d.legHalfLen()*Mth.cos(th)+(calf?2F:4F)*Math.abs(Mth.sin(th))-d.legHalfLen();
            legs[i].y=d.legY()-dip-(walking?lift*Math.max(0,-Mth.cos(c)):0);
        }

        // ---- the poses the pick never drew: each adds to the parts above ----
        float k=calf?.5F:1F;
        switch(pose) {
            case TROT->{head.xRot+=.05F;tail.xRot-=.12F;}
            case CHARGE->{
                // head lowered into the rush, the jaw shut, the ears laid back, the tail up
                head.xRot+=.28F;jaw.xRot=r(jaw)[3];tail.xRot-=.5F;
                earL.zRot+=.4F;earR.zRot-=.4F;
                body(.02F*sin(cyc*2)*k);}
            case BED_WALK->{
                // bounding along the bed: the barrel pitches into each push, the head drifts
                body(-.04F*sin(cyc));head.xRot+=.06F*sin(cyc+.8F);}
            case SUBMERGE->{
                // only the top plane shows: the head sits down to the waterline (water over the feet 1.4 blocks puts the eyes, ears and nostrils at the surface),
                // the ears turning and flicking harder, the breath slow
                float dive=Math.clamp((org.realisticworldgen.fabric.fauna.Hippo.EYES-state.waterline)*16F*k,0F,3F*k);
                head.y+=dive;
                float turn=Math.max(0,sin(t*.083F+own*1.7F))*Math.max(0,sin(t*.047F+own-2));
                earL.zRot+=.3F*turn;earR.zRot-=.25F*turn;
                head.xRot+=.05F;}
            case SURFACE->{
                // up for air: the head lifts, the nostrils blow in a pulse, the jaw cracks for the breath
                float up=Math.clamp((t%34F)/34F,0F,1F);
                float pulse=Math.max(0,sin(up*Mth.PI));
                head.xRot-=.22F*pulse;head.y-=1.2F*pulse*k;jaw.xRot+=.28F*pulse;
                earL.zRot+=.2F*pulse;earR.zRot-=.2F*pulse;}
            case GRAZE->{
                // the head down to the grass, the muzzle cropping, the jaw working; the forelegs stand
                float chew=Math.max(0,sin(t*.31F+own));
                // the lower jaw reaches farthest forward, so it is the jaw that meets the grass: the pitch keeps it above the floor with its chew
                head.xRot+=(calf?.38F:.5F)+.02F*sin(t*.05F+own);
                jaw.xRot+=.16F*chew*k;
                head.yRot+=.18F*sin(t*.033F+own);
                tail.xRot+=.18F*sin(t*.19F+own*2);}
            case SLEEP->{
                // lying on the floor, a loaf: the barrel and the tail on the ground, the head down on it, the legs folded UNDER the barrel
                // (forelegs back, hind legs forward: no hoof sole turns to the front), only the breath moves
                float slow=sin(t*.045F+own);
                float rise=.06F+.04F*(1F+slow);   // the breath only ever lifts the belly off the floor, never into it
                barrel.y+=bellyDrop-rise;if(slab!=null) slab.y+=bellyDrop-rise;tail.y+=bellyDrop-rise;
                head.y=r(head)[1]+headDrop-.45F*k+.03F*slow*k;
                head.xRot=r(head)[3]+.04F;head.yRot=-.3F+.03F*slow;
                jaw.xRot=r(jaw)[3];
                earL.zRot=r(earL)[5]+.5F;earR.zRot=r(earR)[5]-.5F;
                tail.xRot=r(tail)[3]+.55F;tail.yRot=-.25F;
                float half=Mth.HALF_PI;
                legs[0].xRot=half;legs[1].xRot=half;legs[2].xRot=-half;legs[3].xRot=-half;
                for(var leg:legs) leg.y=d.legY()+legDrop;
                // the folded legs differ a little (never mirror-symmetric): each splays on its own, inside the barrel's width
                legs[0].yRot=.10F;legs[1].yRot=.22F;legs[2].yRot=-.16F;legs[3].yRot=-.04F;
                legs[0].z-=.5F*k;legs[3].z+=.5F*k;}
            default->{}
        }
        if(state.warningWeight>0) {
            // Return the head and its hinged jaw together, including the change in waterline.
            float w=state.warningWeight,open=gape(state.warningEnd);
            head.y=Mth.lerp(w,head.y,r(head)[1]+.05F*breath);
            head.xRot=Mth.lerp(w,head.xRot,r(head)[3]-.61F*open);
            head.yRot*=1-w;
            jaw.xRot=Mth.lerp(w,jaw.xRot,r(jaw)[3]+1.66F*open);
            earL.zRot=Mth.lerp(w,earL.zRot,r(earL)[5]+.35F*flick);
            earR.zRot=Mth.lerp(w,earR.zRot,r(earR)[5]-.35F*flick);
        }
        if(!calf) {
            barrel.xScale=1.07F;
            if(pose!=HippoRenderState.Pose.SLEEP) barrel.yScale=1.1F;
            slab.xScale=1.18F; slab.yScale=1.23F; slab.zScale=1.02F; slab.xRot-=.07F;
            head.xScale=1.05F; head.yScale=1.07F; head.zScale=1.07F; head.xRot-=.017F;
            var brow=head.getChild("brow");
            brow.xScale=1.025F; brow.yScale=1.19F; brow.zScale=1.21F;
            var lip=head.getChild("muzzle");
            lip.zScale=1.06F; lip.z=.67F;
            jaw.xScale=1.03F; jaw.zScale=1.025F;
            earL.yScale=earR.yScale=1.23F; earL.zScale=earR.zScale=1.16F;
        }
    }

    /** Pitches the barrel by {@code d} (the pose adds to nothing the barrel does in the pick's three). */
    private void body(float d) {barrel.xRot=r(barrel)[3]+d;if(slab!=null) slab.xRot=r(slab)[3]+d;}
}
