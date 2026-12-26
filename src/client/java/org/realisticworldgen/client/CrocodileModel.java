package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.joml.Vector3f;


public final class CrocodileModel extends EntityModel<CrocodileRenderState> {
    public static final int ADULT_W=128,ADULT_H=64,HATCHLING_W=64,HATCHLING_H=32;
    /** The individual (0 to 1) whose phase is the pick's own. */
    public static final float REF_INDIVIDUAL=.42F;
    /** The pick's loops in ticks (its studio states' tick counts): idle 80, bask 80, high_walk 24, lunge 40 (tell frames 0 to 11 = the first 20). */
    public static final float IDLE_TICKS=80F,BASK_TICKS=80F,WALK_TICKS=24F,LUNGE_TICKS=40F;
    /** Radians of high_walk cycle per unit of walk position, and of the belly crawl (a shorter, quicker stride). */
    public static final float WALK_RATE=.8F,CRAWL_RATE=1.4F;
    /** The loops of the new poses, in ticks. */
    public static final float SLIDE_TICKS=8F,GAPE_TICKS=60F,SWIM_TICKS=40F,SUBMERGE_TICKS=60F,EAT_TICKS=30F;
    /** The pick's lunge phase at the end of the tell (frame 12 of 24: half the loop) and at the end of the recovery. */
    public static final float TELL_END=.5F,LUNGE_END=.9F;

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition adult() {
        var mesh=new MeshDefinition();
        var torso=mesh.getRoot().addOrReplaceChild("torso",CubeListBuilder.create()
                .texOffs(0,0).addBox(-6F,-3F,-9F,12F,6F,17F),PartPose.offset(0F,19F,-4F));
        var pelvis=torso.addOrReplaceChild("pelvis",CubeListBuilder.create()
                .texOffs(0,23).addBox(-5F,-2.55F,-1F,10F,5F,10F),PartPose.offset(0F,0.3F,6F));
        var tail_1=pelvis.addOrReplaceChild("tail_1",CubeListBuilder.create()
                .texOffs(80,23).addBox(-4F,-2.25F,-1F,8F,5F,9F),PartPose.offset(0F,0.2F,7F));
        var tail_2=tail_1.addOrReplaceChild("tail_2",CubeListBuilder.create()
                .texOffs(0,38).addBox(-3F,-1.9F,-0.5F,6F,4F,9F),PartPose.offset(0F,0.9F,6.5F));
        var tail_3=tail_2.addOrReplaceChild("tail_3",CubeListBuilder.create()
                .texOffs(88,38).addBox(-2F,-1.2F,-0.5F,4F,3F,8F),PartPose.offset(0F,0.6F,7F));
        tail_3.addOrReplaceChild("tail_4",CubeListBuilder.create()
                .texOffs(30,38).addBox(-1F,-0.5F,-0.5F,2F,2F,10F),PartPose.offset(0F,0.5F,6F));
        var head=torso.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(40,23).addBox(-5F,-2.5F,-8F,10F,4F,10F),PartPose.offset(0F,-1F,-7F));
        var snout=head.addOrReplaceChild("snout",CubeListBuilder.create()
                .texOffs(54,38).addBox(-4F,-0.25F,-15F,8F,2F,9F),PartPose.ZERO);
        snout.addOrReplaceChild("snout_tip",CubeListBuilder.create()
                .texOffs(76,51).addBox(-3F,-1.5F,-17F,6F,3F,4F),PartPose.ZERO);
        head.addOrReplaceChild("jaw",CubeListBuilder.create()
                .texOffs(58,0).addBox(-3F,-0.5F,-14.7F,6F,2F,16F),PartPose.offset(0F,2F,-2F));
        torso.addOrReplaceChild("fl",CubeListBuilder.create()
                .texOffs(40,51).addBox(-3.75F,-0.4F,-3F,4F,4F,5F),PartPose.offset(-5F,1.4F,-4F));
        torso.addOrReplaceChild("fr",CubeListBuilder.create()
                .texOffs(58,51).addBox(-0.25F,-0.4F,-3F,4F,4F,5F),PartPose.offset(5F,1.4F,-4F));
        pelvis.addOrReplaceChild("hl",CubeListBuilder.create()
                .texOffs(0,51).addBox(-3.45F,-0.4F,-3F,4F,4F,6F),PartPose.offset(-4.3F,1.1F,5F));
        pelvis.addOrReplaceChild("hr",CubeListBuilder.create()
                .texOffs(20,51).addBox(-0.55F,-0.4F,-3F,4F,4F,6F),PartPose.offset(4.3F,1.1F,5F));
        return LayerDefinition.create(mesh,128,64);
    }
    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition hatchling() {
        var mesh=new MeshDefinition();
        var torso=mesh.getRoot().addOrReplaceChild("torso",CubeListBuilder.create()
                .texOffs(0,0).addBox(-2F,-1F,-3.35F,4F,2F,7F),PartPose.offset(0F,22F,-1.75F));
        var tail_1=torso.addOrReplaceChild("tail_1",CubeListBuilder.create()
                .texOffs(40,0).addBox(-1.5F,-0.99F,-0.5F,3F,2F,5F),PartPose.offset(0F,0.1F,2.5F));
        var tail_2=tail_1.addOrReplaceChild("tail_2",CubeListBuilder.create()
                .texOffs(30,9).addBox(-1F,-0.29F,-0.25F,2F,1F,4F),PartPose.offset(0F,0F,3.5F));
        var head=torso.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,9).addBox(-1.89F,-1.03F,-2.95F,4F,2F,4F),PartPose.offset(0F,-0.25F,-3F));
        head.addOrReplaceChild("snout",CubeListBuilder.create()
                .texOffs(16,9).addBox(-1.5F,-0.51F,-3.75F,3F,1F,4F),PartPose.offset(0F,0.25F,-2.25F));
        head.addOrReplaceChild("jaw",CubeListBuilder.create()
                .texOffs(22,0).addBox(-1.5F,-0.01F,-6.3F,3F,1F,6F),PartPose.offset(0F,0.75F,0.5F));
        tail_2.addOrReplaceChild("tail_3",CubeListBuilder.create()
                .texOffs(42,9).addBox(-0.5F,-0.21F,-0.1F,1F,1F,4F),PartPose.offset(0F,0.05F,2.5F));
        torso.addOrReplaceChild("fl",CubeListBuilder.create()
                .texOffs(52,9).addBox(-1F,0F,-1F,2F,2F,2F),PartPose.offset(2.5F,0F,-1.5F));
        torso.addOrReplaceChild("fr",CubeListBuilder.create()
                .texOffs(0,15).addBox(-1F,0F,-1F,2F,2F,2F),PartPose.offset(-2.5F,0F,-1.5F));
        torso.addOrReplaceChild("hl",CubeListBuilder.create()
                .texOffs(8,15).addBox(-1F,0F,-1F,2F,2F,2F),PartPose.offset(2.5F,0F,1.5F));
        torso.addOrReplaceChild("hr",CubeListBuilder.create()
                .texOffs(16,15).addBox(-1F,0F,-1F,2F,2F,2F),PartPose.offset(-2.5F,0F,1.5F));
        return LayerDefinition.create(mesh,64,32);
    }
    public static LayerDefinition createBodyLayer() {return adult();}
    public static LayerDefinition createHatchlingLayer() {return hatchling();}

    // ---------------------------------------------------------------------------------------------------- the rig
    private final ModelPart trunk,pelvis,rear,head,jaw,fl,fr,hl,hr,t1,t2,t3,t4;
    private final ModelPart[] all;
    private final float[][] rest;
    private final ModelPart[] hatchlingFeet;
    private final boolean young;
    /** The jaw box (model units about its pivot): min x, max x, min y, max y, min z, max z. */
    private final float[] jawBox;

    public CrocodileModel(ModelPart root) {
        super(root);
        trunk=root.getChild("torso");
        pelvis=trunk.hasChild("pelvis")?trunk.getChild("pelvis"):null;
        rear=pelvis!=null?pelvis:trunk;
        young=pelvis==null;
        head=trunk.getChild("head");jaw=head.getChild("jaw");
        fl=trunk.getChild("fl");fr=trunk.getChild("fr");hl=rear.getChild("hl");hr=rear.getChild("hr");
        hatchlingFeet=young?new ModelPart[]{fl,fr,hl,hr}:null;
        t1=rear.getChild("tail_1");t2=t1.getChild("tail_2");t3=t2.getChild("tail_3");t4=t3.hasChild("tail_4")?t3.getChild("tail_4"):null;
        all=new ModelPart[]{trunk,pelvis,head,jaw,fl,fr,hl,hr,t1,t2,t3,t4};
        rest=new float[all.length][];
        for(int i=0;i<all.length;i++) rest[i]=all[i]==null?null:snap(all[i]);
        var box=new float[]{1e9F,-1e9F,1e9F,-1e9F,1e9F,-1e9F};
        jaw.visit(new PoseStack(),(pose,path,index,cube)->{
            box[0]=Math.min(box[0],cube.minX);box[1]=Math.max(box[1],cube.maxX);box[2]=Math.min(box[2],cube.minY);box[3]=Math.max(box[3],cube.maxY);
            box[4]=Math.min(box[4],cube.minZ);box[5]=Math.max(box[5],cube.maxZ);
        });
        jawBox=box;
        var leg=new float[]{1e9F,-1e9F,1e9F,-1e9F,1e9F,-1e9F};
        fl.visit(new PoseStack(),(pose,path,index,cube)->{
            leg[0]=Math.min(leg[0],cube.minX);leg[1]=Math.max(leg[1],cube.maxX);leg[2]=Math.min(leg[2],cube.minY);leg[3]=Math.max(leg[3],cube.maxY);
            leg[4]=Math.min(leg[4],cube.minZ);leg[5]=Math.max(leg[5],cube.maxZ);
        });
        legCorners=new float[8][];
        for(int i=0;i<8;i++) legCorners[i]=new float[]{(i&1)==0?leg[0]:leg[1],(i&2)==0?leg[2]:leg[3],(i&4)==0?leg[4]:leg[5]};
    }

    private static float[] snap(ModelPart m) {return new float[]{m.x,m.y,m.z,m.xRot,m.yRot,m.zRot};}
    private static void put(ModelPart m,float[] s) {m.x=s[0];m.y=s[1];m.z=s[2];m.xRot=s[3];m.yRot=s[4];m.zRot=s[5];}
    private static float sin(float x) {return (float)Math.sin(x);}
    /** The pick's smoothstep, verbatim. */
    static float ss(float a,float b,float x) {
        float t=Math.max(0F,Math.min(1F,(x-a)/(b-a)));
        return t*t*(3F-2F*t);
    }

    /** Back to the rest pose: every pose below SETS its values from here, never adds to the last frame's. */
    private void reset() {for(int i=0;i<all.length;i++) if(all[i]!=null) put(all[i],rest[i]);}

    /** A time-driven loop's angle: the age over the loop's ticks, in radians, put out of step by the individual (the pick's phase at {@link #REF_INDIVIDUAL}). */
    static float loop(float age,float ticks,float individual) {return age/ticks*Mth.TWO_PI+(individual-REF_INDIVIDUAL)*Mth.TWO_PI;}

    @Override public void setupAnim(CrocodileRenderState state) {
        super.setupAnim(state);
        reset();
        float age=state.ageInTicks,ind=state.individual;
        float pos=BabyWalk.pos(state.walkAnimationPos,state.isBaby);
        switch(state.pose) {
            case HIGH_WALK->pick("high_walk",pos*WALK_RATE,0F);
            case BASK->pick("bask",0F,0F);
            case STALK->pick("lunge",0F,TELL_END*state.tell);
            case LUNGE->pick("lunge",0F,TELL_END+(LUNGE_END-TELL_END)*state.lunge);
            // ---- NEW poses (the pick drew idle, high_walk, lunge and bask only): each starts from the pick's own channels and adds
            case CRAWL->{pick("high_walk",pos*CRAWL_RATE,0F);crawl(.55F);}
            case SLIDE->{pick("high_walk",loop(age,SLIDE_TICKS,ind),0F);crawl(1F);}
            case STAND->{
                // A defensive display on planted feet, head raised with a slow exhale.
                float breath=sin(loop(age,40F,ind));
                pick("idle",loop(age,40F,ind),0F);
                head.xRot=-.46F-.035F*breath;
                jaw.xRot=.59F+.09F*breath;
                head.yRot*=.35F;
            }
            case GAPE->{pick("bask",0F,0F);jaw.xRot=.4F+.3F*(.5F+.5F*sin(loop(age,GAPE_TICKS,ind)));}
            case SWIM->{pick("idle",0F,0F);swim(loop(age,SWIM_TICKS,ind),1F);}
            case SUBMERGE->{pick("idle",0F,0F);swim(loop(age,SUBMERGE_TICKS,ind),.45F);}
            case EAT->eat(loop(age,EAT_TICKS,ind),loop(age,IDLE_TICKS,ind));
            default->pick("idle",loop(age,IDLE_TICKS,ind),0F);
        }
        if(!young&&state.pose!=CrocodileRenderState.Pose.SUBMERGE&&state.pose!=CrocodileRenderState.Pose.SWIM) {
            // Roll the sole over its lowest corner during a stride. Hip and
            // shoulder boxes have different depths and pivot positions.
            plant(fl,3.6F,3F,2F);
            plant(fr,3.6F,3F,2F);
            plant(hl,3.6F,3F,3F);
            plant(hr,3.6F,3F,3F);
            // The lower tip reaches the bank first. As the belly settles,
            // keep each successive link on the ground once it touches.
            float sink=trunk.y-19F;
            float base=Math.max(0F,sink-1.75F),second=Math.max(0F,sink-1.5F);
            float third=Math.max(0F,sink-1.2F),tip=Math.max(0F,sink-1F);
            t1.y-=base;t2.y-=second-base;t3.y-=third-second;t4.y-=tip-third;
        }
        if(young&&state.pose!=CrocodileRenderState.Pose.SUBMERGE&&state.pose!=CrocodileRenderState.Pose.SWIM) {
            // Each foot is centred on its own pivot, two units square.
            for(var leg:hatchlingFeet) {
                double low=2*Math.cos(leg.xRot)+Math.abs(Math.sin(leg.xRot));
                leg.y=(float)(24F-trunk.y-low*Math.cos(leg.zRot)-Math.abs(Math.sin(leg.zRot)));
            }
            float lift=Math.max(0F,trunk.y-22.89F);
            t1.y-=lift;
            t2.y+=lift;
        }
        liftJawOffFloor();
    }

    private void plant(ModelPart leg,float sole,float toe,float heel) {
        float slope=Mth.sin(leg.xRot);
        float low=sole*Mth.cos(leg.xRot)+(slope>0?toe:-heel)*slope;
        float inset=leg==fl||leg==fr?.25F:.55F;
        float out=leg==fl||leg==hl?inset:-inset;
        float height=low*Mth.cos(leg.zRot)+out*Mth.sin(leg.zRot);
        leg.y+=sole-height-(trunk.y-19F);
    }

    /** THE PICK'S POSER, term for term ({@code CrocodileCandidates.poser}): {@code t} is its {@code phase * 2 pi} (idle and high_walk), {@code phase} its phase (lunge). Every
     *  value is SET from the rest value, never added. */
    private void pick(String state,float t,float phase) {
        float y0=trunk.y,z0=trunk.z;
        float scale=.3F;
        float belly=young?1F:2F; // the belly height over the ground, which bask lowers to the ground
        float drop=0F,fwd=0F,swing=0F,roll=0F,trunkYaw=0F,headX=0F,headY=0F,gape=0F;
        float c1=0F,c2=0F,c3=0F,c4=0F;
        switch(state) {
            case "high_walk" -> {
                swing=sin(t)*.5F;trunkYaw=sin(t)*.07F;headY=-trunkYaw*.6F;
                c1=sin(t-.9F)*.14F;c2=sin(t-1.7F)*.2F;c3=sin(t-2.5F)*.26F;c4=sin(t-3.3F)*.3F;
            }
            case "lunge" -> {
                float tell=ss(0F,.1F,phase)-ss(.5F,.56F,phase);
                float strike=ss(.5F,.58F,phase)-ss(.65F,.9F,phase);
                headX=.2F*tell-.5F*strike;headY=.4F*tell;trunkYaw=.18F*tell;gape=.6F*strike;
                drop=.5F*tell*scale;fwd=-5F*strike*scale;roll=.25F*tell;
                swing=.45F*strike;
                c1=.5F*tell;c2=.65F*tell;c3=.7F*tell;c4=.7F*tell;
            }
            case "bask" -> {
                drop=belly;roll=1.3F;headX=-.55F;gape=.4F; // the jaw stays clear of the ground, it never lies on it
                c1=.12F;c2=.16F;c3=.2F;c4=.2F;
                // At this roll the hatchling's inner foot edge is 2.5 - cos(1.3) = 2.233,
                // outside the two-unit half-width of the belly. Tuck the roots in on the bank.
                if(young)for(var leg:hatchlingFeet)leg.x-=Math.copySign(.375F,leg.x);
            }
            default -> {
                c1=sin(t)*.03F;c2=sin(t-.8F)*.04F;c3=sin(t-1.6F)*.05F;c4=sin(t-2.4F)*.06F;
                headY=sin(t)*.04F;
            }
        }
        trunk.y=y0+drop;trunk.z=z0+fwd;trunk.yRot=trunkYaw;
        head.xRot=headX;head.yRot=headY;jaw.xRot=gape;
        fl.xRot=swing;hr.xRot=swing;fr.xRot=-swing;hl.xRot=-swing;
        if(!young)roll=-roll;
        fl.zRot=-roll;hl.zRot=-roll;fr.zRot=roll;hr.zRot=roll;
        t1.yRot=c1;t2.yRot=c2;t3.yRot=c3;if(t4!=null) t4.yRot=c4;
    }

    /** NEW: the belly crawl, on top of the pick's high_walk channels: the legs roll out and the body is lowered until the lowest foot, at the stride's neutral, rests on the floor
     *  (measured, {@link #lowestLeg}), then the stride halves; the head and tail keep the pick's lag. {@code amount} is 1 for the slide into the water (the legs fully rolled), .55 for a
     *  crawl. */
    private void crawl(float amount) {
        float roll=.45F+.35F*amount;
        float[] swing={fl.xRot,fr.xRot,hl.xRot,hr.xRot};
        fl.xRot=fr.xRot=hl.xRot=hr.xRot=0F;
        if(!young)roll=-roll;
        fl.zRot=-roll;hl.zRot=-roll;fr.zRot=roll;hr.zRot=roll;
        trunk.y+=lowestLeg();
        fl.xRot=swing[0]*.7F;fr.xRot=swing[1]*.7F;hl.xRot=swing[2]*.7F;hr.xRot=swing[3]*.7F;
        head.xRot=-.12F;
    }

    /** The height (model units) of the lowest corner of the four leg boxes in the pose now set: what a body must be lowered by to stand on the floor. */
    // Lowest point in the pitched and rolled foot, measured in body space.
    private float lowestAdultLeg() {
        float low=Float.POSITIVE_INFINITY;
        for(var leg:new ModelPart[]{fl,fr,hl,hr}) {
            boolean back=leg==hl||leg==hr;
            float y=trunk.y+leg.y+(back?pelvis.y:0);
            float outer=back?.55F:.25F;
            float roll=Math.abs(leg.zRot);
            float pitch=leg.xRot;
            float end=pitch>0?3F:back?-3F:-2F;
            float bottom=3.6F*Mth.cos(pitch)+end*Mth.sin(pitch);
            low=Math.min(low,24F-y-bottom*Mth.cos(roll)-outer*Mth.sin(roll));
        }
        return low;
    }

    float lowestLeg() {
        if(!young)return lowestAdultLeg();
        float low=1e9F;
        for(ModelPart leg:new ModelPart[]{fl,fr,hl,hr}) {
            var ps=new PoseStack();
            trunk.translateAndRotate(ps);
            if(leg==hl||leg==hr) pelvis_(ps);
            leg.translateAndRotate(ps);
            var v=new Vector3f();
            for(float[] c:legCorners) {
                ps.last().pose().transformPosition(c[0]/16F,c[1]/16F,c[2]/16F,v);
                low=Math.min(low,24F-v.y*16F);
            }
        }
        return low;
    }
    private void pelvis_(PoseStack ps) {if(pelvis!=null) pelvis.translateAndRotate(ps);}
    private float[][] legCorners;

    /** NEW: the swim. The legs are tucked back along the flanks, the trunk and the tail make the S of a swimming crocodile (the tail leads the wave, each link lagging), the head holds
     *  level against the body's yaw; {@code power} is 1 for a swim and less for the slow sculling of a submerged one. */
    private void swim(float t,float power) {
        for(ModelPart m:new ModelPart[]{fl,fr,hl,hr}) m.xRot=1.25F;
        fl.zRot=-.25F;hl.zRot=-.25F;fr.zRot=.25F;hr.zRot=.25F;
        float s=sin(t);
        trunk.yRot=s*.08F*power;
        head.yRot=-s*.1F*power;
        t1.yRot=sin(t-.7F)*.3F*power;t2.yRot=sin(t-1.5F)*.45F*power;t3.yRot=sin(t-2.3F)*.55F*power;if(t4!=null) t4.yRot=sin(t-3.1F)*.6F*power;
        jaw.xRot=0F;
    }

    /** NEW: eating. The head dips onto the meat and tosses up to swallow, the jaw opening on the toss, the body braced low on its legs. */
    private void eat(float t,float idleT) {
        pick("idle",idleT,0F);
        float s=sin(t);
        head.xRot=-.02F+.2F*s;
        jaw.xRot=.4F*Math.max(0F,-s);
        trunk.yRot=sin(t*.5F)*.04F;
        t1.yRot=sin(idleT)*.12F;
    }

    /** How far below the floor (model units) the jaw box's lowest corner is in the pose now set: 0 when it is clear. The chain torso > head > jaw is turned the way the game turns it. */
    public float jawBelowFloor() {
        var ps=new PoseStack();
        trunk.translateAndRotate(ps);head.translateAndRotate(ps);jaw.translateAndRotate(ps);
        float low=1e9F;
        var v=new Vector3f();
        for(int i=0;i<8;i++) {
            float x=(i&1)==0?jawBox[0]:jawBox[1],y=(i&2)==0?jawBox[2]:jawBox[3],z=(i&4)==0?jawBox[4]:jawBox[5];
            ps.last().pose().transformPosition(x/16F,y/16F,z/16F,v);
            low=Math.min(low,24F-v.y*16F);
        }
        return Math.max(0F,-low);
    }

    /** THE NAMED FIX (hatchling): the pick's bask and lunge sink the jaw into the floor; the head is lifted by the measured depth so the jaw's lowest corner rests on it. */
    private void liftJawOffFloor() {head.y-=jawBelowFloor();}
}
