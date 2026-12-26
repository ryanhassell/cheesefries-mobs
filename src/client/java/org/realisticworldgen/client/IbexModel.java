package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;
import org.realisticworldgen.fabric.Ibex;

/** R331, R334. The ibex. THE HORNS ARE THE ANIMAL and everything else is built to carry them: a heavy neck, a deep
 *  chest well forward, short strong legs and a back that falls away behind. A goat drawn with a goat's proportions
 *  and a pair of spikes on it is a goat; what makes an ibex is that the front half is visibly built as a
 *  counterweight.
 *
 *  <h2>The horns</h2>
 *  Four links each (GOLD PASS rebuild), and the bends are different numbers on purpose --
 *  the musk ox paid for that lesson, where one bend repeated down the links gave a longhorn steer's spike. An ibex's
 *  horn goes UP and slightly out, then BACK over the shoulders in a long shallow arc, then out again at the tip. It
 *  is drawn a little deeper than it is wide in every link, so the KNOBS -- the ridges along the front face, which
 *  are the thing that tells an ibex's horn from a goat's at any distance -- have a face of their own to be drawn on
 *  in the skin rather than being a stripe on a square stick. The two sides are given different lengths and different
 *  spreads, because R334's first named fault is a mirror-symmetric pose and a pair of horns is where it shows.
 *
 *  <h2>The beard</h2>
 *  A plane under the chin, and it is the animal's secondary motion: it swings a beat behind the head that carries
 *  it, which at rest is most of what says the animal is alive.
 *
 *  <h2>Four legs and a real walk</h2>
 *  Three parts a leg -- upper, lower, hoof -- so the stride has a knee in it, and the gait runs on
 *  {@link MobAnimations#stance} and {@link MobAnimations#lift} rather than on a sine, which is what plants a foot
 *  instead of skating it. Diagonal pairs. And the CLIMB is a different gait from the walk rather than the same one
 *  faster: the knees come far higher, the body pitches up, the head goes up to look at where it is going, and the
 *  stance shortens -- an animal going up a rock face takes short high steps, and one that took long flat ones would
 *  read as a cow on a hill.
 *
 *  <h2>The rut</h2>
 *  Four poses and they are a rhythm rather than four states. BACKING is a walk with the head high and turned at the
 *  rival. REARING stands the whole animal on its hind legs with the forelegs tucked and the head thrown back, which
 *  is what gets the horns above the other animal's. CHARGING pitches the whole thing forward onto the horns. And
 *  STRUCK is the recoil -- the head snapping back, the body rocking, and the horns ringing -- which is the frame the
 *  crack lands on and is therefore the one that must not be eased into. */
public final class IbexModel extends EntityModel<IbexRenderState> {
    /** One full stride of walkAnimationPos: the game drives the gait off distance covered, not off the clock. */
    public static final float STRIDE=Mth.TWO_PI;
    /** Where the body hangs (GOLD PASS rebuild, harness design/gold-pass/ibex-detail.md): the body part's pivot is 14 units
     *  over the ground; fore legs are 6 + 3 + 2 from a hinge at height 11 and hind legs 7 + 4 + 2 from one at 13, which puts
     *  every sole on the floor of the collision box (model y 24). */
    static final float BODY_Y=10F;
    /** GOLD PASS r2: the kid's size beside the adult (its box is .4 x .7 against .62 x 1.15). */
    public static final float KID_SIZE=.60F;
    /** How far the animal rears, in radians, and how far it pitches onto its horns in the charge. */
    static final float REAR=.85F,PITCH=.26F;
    /** Links in one horn. */
    static final int LINKS=4;
    /** The brisket's fixed lean. */
    static final float COLLAR=.30F;

    private final Matrix3f torso=new Matrix3f(),limb=new Matrix3f();
    private final ModelPart body,rump,neck,head,muzzle,beard,earLeft,earRight,tail,tongue;
    private final ModelPart[] hornLeft,hornRight;
    private final ModelPart[] upper=new ModelPart[4],lower=new ModelPart[4],hoof=new ModelPart[4];

    /** The links of one horn, parent first. */
    private static ModelPart[] chain(ModelPart head,String name) {
        var links=new ModelPart[LINKS];
        var at=head;
        for(int i=0;i<LINKS;i++) {at=at.getChild(name+i);links[i]=at;}
        return links;
    }

    public IbexModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        rump=body.getChild("rump");
        tail=rump.getChild("tail");
        neck=body.getChild("neck");
        head=neck.getChild("head");
        muzzle=head.getChild("muzzle");
        tongue=muzzle.getChild("tongue");
        beard=head.getChild("beard");
        earLeft=head.getChild("ear_left");
        earRight=head.getChild("ear_right");
        hornLeft=chain(head,"horn_left");
        hornRight=chain(head,"horn_right");
        for(int i=0;i<4;i++) {
            upper[i]=body.getChild("leg"+i);
            lower[i]=upper[i].getChild("shin"+i);
            hoof[i]=lower[i].getChild("hoof"+i);
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE BODY IS THREE CUBES: a deep chest well forward, a barrel one unit lower on top and one higher below (the
        // tuck), and the withers hump that carries the mane and the dorsal stripe. The shoulder stands over the croup.
        var body=root.addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-5,-5,-9,10,11,10)
                .texOffs(0,21).addBox(-4.5F,-4,0,9,9,8)
                .texOffs(62,21).addBox(-3,-6,-9,6,2,8),PartPose.offset(0,BODY_Y,0));
        // THE BRISKET: a fixed collar that fills the angle under the neck, so the neck never leaves the chest as a bar.
        body.addOrReplaceChild("collar",CubeListBuilder.create().texOffs(90,21).addBox(-4,-4,-3,8,8,4),
                PartPose.offsetAndRotation(0,0,-8,COLLAR,0,0));
        var rump=body.addOrReplaceChild("rump",CubeListBuilder.create().texOffs(34,21).addBox(-4,-.5F,-1,8,9,6),
                PartPose.offsetAndRotation(0,-3,8,.06F,0,0));
        rump.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(114,0).addBox(-1,0,-.5F,2,4,2),
                PartPose.offsetAndRotation(0,.5F,5,.55F,0,0));
        // THE NECK IS HEAVY and carried UP; its pivot is three units inside the chest's front and its rear face is at the
        // pivot, so it crosses the chest's front plane in every pose.
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(40,0).addBox(-3.5F,-4.5F,-9,7,9,9),
                PartPose.offsetAndRotation(0,-1.5F,-6,-.60F,0,0));
        // The head's rear face is three units inside the neck, and it is half a unit narrower each side: a flesh ring.
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(72,0).addBox(-3,-4,-5.5F,6,7,7),
                PartPose.offsetAndRotation(0,-1,-7.5F,.55F,0,0));
        var muzzle=head.addOrReplaceChild("muzzle",CubeListBuilder.create().texOffs(98,0).addBox(-2,-2,-4,4,4,4),
                PartPose.offset(0,.5F,-4.5F));
        // The tongue, out only at the salt.
        muzzle.addOrReplaceChild("tongue",ModelShapes.plane(104,12,ModelShapes.Axis.Y,-1,0,-3,2,3),
                PartPose.offsetAndRotation(0,1.9F,-3.4F,.30F,0,0));
        // THE BEARD: a short plane under the chin, the male's only, and the animal's secondary motion.
        head.addOrReplaceChild("beard",ModelShapes.plane(98,12,ModelShapes.Axis.X,0,0,-1.5F,5,3),
                PartPose.offsetAndRotation(.2F,2F,-4F,.18F,.06F,0));
        head.addOrReplaceChild("ear_left",CubeListBuilder.create().texOffs(98,8).addBox(0,-1,-.5F,3,2,1),
                PartPose.offsetAndRotation(2.5F,-2.5F,0F,.20F,.42F,.34F));
        head.addOrReplaceChild("ear_right",CubeListBuilder.create().texOffs(106,8).addBox(-3,-1,-.5F,3,2,1),
                PartPose.offsetAndRotation(-2.5F,-2.5F,0F,.16F,-.46F,-.30F));
        // THE HORNS: four links each, every one an integer box with its own rectangle of skin. A +z box is LIFTED by a
        // positive pitch, so the first link stands up off the crown, the next two turn it back over the withers and the
        // last curls the tip down: cumulative pitch 1.15, .65, .10, -.40. They stay near the midline (a scimitar, not a
        // longhorn's wings); the two sides differ a little in every yaw.
        horn(head,"horn_left",1.5F,0,38,.13F,.06F,0F,-.05F);
        horn(head,"horn_right",-1.5F,0,48,-.16F,-.04F,0F,.07F);
        // FOUR LEGS, three parts each: an upper buried in the body, a shin that sits one unit up inside it so the knee
        // never opens, and a hoof wider than the shin. The hind upper is a real thigh, half a unit proud of the barrel.
        leg(body,0,2.5F,-6F,true,0,58);
        leg(body,1,-2.5F,-6F,true,16,58);
        leg(body,2,3F,8F,false,66,38);
        leg(body,3,-3F,8F,false,86,38);
        return LayerDefinition.create(mesh,128,128);
    }
    /** One horn: four links, each with its own pitch and yaw and its own rectangle of skin. */
    private static void horn(PartDefinition head,String name,float x,int u,int v,float... yaw) {
        float[] pitch={1.15F,-.50F,-.55F,-.50F};
        int[][] box={{3,4,6},{3,4,6},{2,3,6},{2,2,5}};
        int[] us={u,u+18,u+36,u+52};
        var attach=head;
        for(int i=0;i<LINKS;i++) {
            int w=box[i][0],h=box[i][1],d=box[i][2];
            // Links two and three sit on the parent's TOP edge (y -2), so the knob face runs on unbroken.
            var cube=CubeListBuilder.create().texOffs(us[i],v).addBox(-w/2F,-2,0,w,h,d);
            attach=attach.addOrReplaceChild(name+i,cube,i==0
                    ?PartPose.offsetAndRotation(x,-3F,0F,pitch[i],yaw[i],0)
                    :PartPose.offsetAndRotation(0,0,5,pitch[i],yaw[i],0));
        }
    }
    private static void leg(PartDefinition body,int index,float x,float z,boolean fore,int u,int v) {
        var upperBox=fore?CubeListBuilder.create().texOffs(u,v).addBox(-2,0,-2,4,7,4)
                :CubeListBuilder.create().texOffs(u,v).addBox(-2,0,-3,4,8,6);
        var top=body.addOrReplaceChild("leg"+index,upperBox,
                PartPose.offsetAndRotation(x,fore?3F:1F,z,ModelShapes.jitter(index,1)*.06F,ModelShapes.jitter(index,2)*.10F,
                        ModelShapes.jitter(index,3)*.05F));
        int su=fore?32+12*index:106,sv=fore?58:38+9*(index-2);
        var shinBox=CubeListBuilder.create().texOffs(su,sv).addBox(-1.5F,-1,-1.5F,3,fore?5:6,3);
        var shin=top.addOrReplaceChild("shin"+index,shinBox,
                PartPose.offsetAndRotation(0,fore?6:7,fore?0:1,ModelShapes.jitter(index,4)*.08F,0,0));
        shin.addOrReplaceChild("hoof"+index,CubeListBuilder.create().texOffs(56+16*index,58).addBox(-2,0,-2.4F,4,2,4),
                PartPose.offsetAndRotation(0,fore?3:4,0,0,ModelShapes.jitter(index,5)*.08F,0));
    }

    @Override public void setupAnim(IbexRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float speed=Math.min(1,state.walkAnimationSpeed),gait=BabyWalk.pos(state.walkAnimationPos,state.kid)/STRIDE;
        float down=Math.clamp(state.lick,0,1),up=Math.clamp(state.rear,0,1),hit=Math.clamp(state.struck,0,1);
        float climb=state.climb<0?(state.work==Ibex.Work.CLIMB?1F:0F):state.climb;
        boolean charge=state.work==Ibex.Work.CHARGE;
        // Two long draws with a short lift to swallow. The salt tongue and the rut keep their own poses.
        float sip=0,swallow=0;
        if(state.work==Ibex.Work.STAND&&state.sipTicks>=0&&state.sipTicks<Ibex.SIP_TICKS
                &&down==0&&up==0&&hit==0) {
            float tick=state.sipTicks;
            sip=MobAnimations.ease(tick/12)*(1-MobAnimations.ease((tick-47)/13));
            swallow=MobAnimations.ease((tick-22)/6)*(1-MobAnimations.ease((tick-29)/7));
        }
        float still=(1-speed)*(1-down)*(1-up)*(1-sip);
        float breath=MobAnimations.breathe(t,.075F,own);
        float lagged=MobAnimations.lag(t,3.5F);

        // ---- THE BODY ----
        // Rearing lifts the whole animal onto its hocks and stands it up; charging pitches it forward onto the
        // horns; a hit rocks it back. All three are the SAME axis and they are written in one place so they add
        // rather than fight.
        // GOLD PASS r2, THE KID IS SMALL IN THE MODEL: the game's renderer does not shrink a baby (LivingEntityRenderer scales
        // by the scale attribute only), so the kid was being drawn at the adult's size inside a .4 x .7 box. The whole
        // animal hangs off the body, so the size is set once here; its legs are a fifth longer for its size (the hind a
        // touch less, so all four soles meet the ground: 3+11*1.2127 = 1+13*1.18 = 16.34 units under the body's pivot).
        float size=state.kid?KID_SIZE:1F,drop=state.kid?16.34F:24F-BODY_Y;
        // AT THE SALT the forequarters go down a little and the hind hooves STAY PLANTED: the body pitches about the hind
        // pivots (z 8, so it sinks by 8 sin) instead of being lifted, which is what left the hind hooves a unit in the air.
        float bow=down*.05F+sip*(state.kid?.39F:.19F);
        // Keep the forefeet planted as the shoulders drop. The kid has stretched upper legs.
        float bend=sip>0?(float)Math.acos(1-14*Mth.sin(bow)/(state.kid?12.9F:9F)):.40F*down;
        body.y=24F-size*(drop+up*5.4F+(charge?1.2F:0)+hit*1.4F+climb*1.4F-8F*Mth.sin(bow));
        body.xScale=body.zScale=size;
        body.xRot=-up*REAR+(charge?PITCH:0)+hit*-.20F+bow-climb*.18F
                +.02F*breath*(1-sip)+still*.02F*Mth.sin(t*.05F+own);
        body.zRot=still*.02F*Mth.sin(t*.031F+own*1.7F)+hit*.09F*Mth.sin(t*1.9F)
                // A walking quadruped rolls a little over the planted diagonal, which is what keeps a walk from
                // reading as a toy on wheels.
                +speed*.05F*Mth.sin(gait*Mth.TWO_PI);
        body.yRot=still*.03F*Mth.sin(t*.024F+own*2.3F);
        body.yScale=size*(1+.018F*breath*(1-sip));
        // The rump follows the body a beat late, which is the whole difference between a spine and a plank.
        rump.xRot=.06F-up*.30F+speed*.07F*Mth.sin(MobAnimations.lag(t,2)*.2F+gait*Mth.TWO_PI)
                +hit*-.14F;
        rump.zRot=speed*.04F*Mth.sin(gait*Mth.TWO_PI+.7F);
        tail.xRot=.55F+.22F*Mth.sin(lagged*.09F+own)+speed*.20F*Mth.sin(gait*Mth.TWO_PI+1.2F)+up*.34F;
        tail.zRot=.12F+.14F*Mth.sin(lagged*.07F+own*1.4F);

        // ---- THE NECK AND HEAD ----
        // At the salt the head goes right DOWN and stays down -- it is the pose R331 makes the animal reachable in,
        // so it has to read from across a valley. Rearing throws it back; a hit snaps it back further and faster.
        neck.xRot=-.60F+down*1.30F-up*.30F+(charge?.30F:0)+hit*-.35F-climb*.26F
                +still*.05F*Mth.sin(t*.04F+own)+.02F*breath;
        neck.yRot=still*.14F*Mth.sin(t*.021F+own*2.1F)+speed*.05F*Mth.sin(gait*Mth.TWO_PI+2.1F);
        neck.zRot=still*.04F*Mth.sin(t*.017F+own*3.1F)+hit*.12F*Mth.sin(t*2.1F);
        head.xRot=.55F+down*.62F-up*.20F+(charge?.22F:0)+hit*-.25F
                +still*.06F*Mth.sin(lagged*.04F+own)+speed*.06F*Mth.sin(gait*Mth.TWO_PI+.4F);
        head.yRot=still*.18F*Mth.sin(lagged*.021F+own*2.1F);
        head.zRot=still*.05F*Mth.sin(lagged*.017F+own*3.1F)+hit*.16F*Mth.sin(t*2.3F);
        if(sip>0) {
            // Gently flex at the poll as the muzzle lifts from the water.
            float dip=(state.kid?1.20F:1.08F)-.56F*swallow;
            neck.xRot=Mth.lerp(sip,neck.xRot,dip-bow);
            head.xRot=Mth.lerp(sip,head.xRot,1.48F-dip-.73F*swallow);
        }
        // The muzzle works at the salt: a scrape, side to side, not a nod.
        muzzle.yRot=down*.26F*Mth.sin(t*.42F+own);
        muzzle.xRot=.04F*breath+down*.14F*Mth.sin(t*.30F+own);
        if(sip>0)muzzle.xRot+=sip*.06F*Mth.sin(state.sipTicks*.9F);
        tongue.visible=down>.25F;
        tongue.xRot=.30F+down*.42F*Math.max(0,Mth.sin(t*.42F+own));
        tongue.zScale=1+down*.5F*Math.max(0,Mth.sin(t*.42F+own+.6F));
        // THE BEARD, a beat behind the head that carries it. At rest this is most of what says the animal is alive.
        beard.xRot=.18F+.20F*Mth.sin(MobAnimations.lag(t,5)*.06F+own)+down*.30F+up*-.26F+speed*.14F*Mth.sin(gait*Mth.TWO_PI-.6F);
        beard.zRot=.06F+.16F*Mth.sin(MobAnimations.lag(t,5)*.05F+own*1.9F);
        // Ears on their OWN clocks, never together, which is the cheapest idle there is.
        earLeft.zRot=.34F+.16F*Mth.sin(t*.13F+own);
        earRight.zRot=-.30F-.14F*Mth.sin(t*.11F+own*1.6F+1.9F);
        earLeft.yRot=.42F+.10F*Mth.sin(t*.09F+own*2.2F);
        earRight.yRot=-.46F-.09F*Mth.sin(t*.10F+own*2.6F);

        // ---- THE HORNS ----
        // They are bone and they do not bend, so what they do is RING: after a hit the whole pair shivers, fast and
        // dying away, which is the frame the crack lands on made visible.
        float ring=hit*Mth.sin(t*2.6F)*.09F;
        boolean grown=state.male&&!state.kid;
        beard.visible=grown;
        for(int i=0;i<LINKS;i++) {
            float along=i/3F;
            hornLeft[i].zRot+=ring*(.4F+along);
            hornRight[i].zRot-=ring*(.35F+along);
            hornLeft[i].xRot+=ring*.5F*along;
            hornRight[i].xRot+=ring*.45F*along;
            hornLeft[i].visible=hornRight[i].visible=!state.kid||i==0;
        }
        // A part's scale carries on to its children, so the size is set ONCE, on the first link: a male's is full; a
        // female's is a short curved pair, the same arc at six tenths; a kid's is a nub of the first link alone.
        float wide=grown?1F:.6F,longways=state.kid?.4F:grown?1F:.6F;
        hornLeft[0].xScale=hornLeft[0].yScale=hornRight[0].xScale=hornRight[0].yScale=wide;
        hornLeft[0].zScale=hornRight[0].zScale=longways;
        // A kid is not a small ibex: shorter in the face and rounder in the skull.
        muzzle.zScale=1-.30F*(state.kid?1:0);
        head.xScale=head.yScale=state.kid?1.30F:1F;
        head.zScale=state.kid?1.20F:1F;

        // ---- THE LEGS ----
        // Diagonal pairs, on stance and lift rather than on a sine, so the hoof turns at a constant rate while it
        // is down and does not skate. The CLIMB is its own gait: shorter stance, far higher lift, because an animal
        // going up rock takes short high steps.
        float reach=Mth.lerp(climb,.72F,.42F),knee=Mth.lerp(climb,.55F,1.15F);
        for(int i=0;i<4;i++) {
            boolean front=i<2;
            float phase=gait+(i==0||i==3?0:.5F);
            float step=MobAnimations.stance(phase)-.5F,lift=MobAnimations.lift(phase);
            float drive=speed;
            // REARING folds the forelegs up under the chest and straightens the hind ones; CHARGING drives them all
            // back; a hit braces all four.
            float tuck=front?up*1.45F:up*.10F;
            // At the salt the fore knees give (knee forward, cannon back) by exactly what the bow lowers the shoulder:
            // 9 cos a + 2 = 11 - 14 sin(bow), so the fore hooves stay on the ground too.
            float kneel=front?bend:0F;
            upper[i].yScale=state.kid?(front?1.2127F:1.18F):1F;
            upper[i].xRot=drive*step*reach+tuck-kneel+(charge?(front?-.22F:.14F):0)+hit*(front?-.12F:.08F)
                    +(1-drive)*.02F*Mth.sin(t*.05F+own+i)
                    // The whole body is pitching; the feet stay on the ground, so they take its pitch back out of
                    // themselves. Without this every degree of rear drives the hooves through the rock.
                    // THE FEET STAY ON THE GROUND WHILE THE BODY PITCHES OVER THEM, so they take the body's own
                    // pitch back out of themselves. The hind legs do it even while the animal is reared, because
                    // they are the pair still standing on the rock.
                    -body.xRot*(front?1-up:1);
            upper[i].yRot=ModelShapes.jitter(i,2)*.10F+drive*.04F*Mth.sin(phase*Mth.TWO_PI);
            // The knee. It folds on the swing and straightens on the stance, and it folds far more on a climb.
            lower[i].xRot=drive*lift*knee+2F*kneel+(front?up*1.30F:up*.20F)+ModelShapes.jitter(i,4)*.08F
                    +(charge?.18F:0);
            // Toes up on the recovery and never down: a hoof rolled the other way goes through the ground, which is
            // the same sign error the otter's flippers cost us.
            // TOES UP ON THE RECOVERY, NEVER DOWN. The hoof box runs two texels FORWARD of its hinge, so a
            // negative turn here drives its toe straight into the rock -- the same sign error, on the same axis,
            // that the sea otter's hind flippers cost us.
            hoof[i].xRot=drive*lift*Mth.lerp(climb,.35F,.60F)-up*(front?.9F:0);
            // GOLD PASS: the hoof is four units long now, so a planted one is held LEVEL: it takes the leg's and the body's
            // pitch back out of itself while it is down (not on the swing, and not on the forelegs of a reared animal).
            hoof[i].xRot-=(body.xRot+upper[i].xRot+lower[i].xRot)*(1-Math.min(1,drive*lift))*(front?1-up:1);
            hoof[i].yRot=ModelShapes.jitter(i,5)*.08F;
        }
        if(charge||state.work==Ibex.Work.CLIMB||state.work==Ibex.Work.WALK||state.work==Ibex.Work.BACK||state.work==Ibex.Work.REAR)
            groundHooves(charge);
    }

    // A level ankle still leaves a corner of the wide hoof under the rock as the barrel rolls.
    // In the charge the forward pitch lifts BOTH hind feet before the forelegs finish unfolding.
    private void groundHooves(boolean charge) {
        torso.rotationZYX(body.zRot,body.yRot,body.xRot).scale(body.xScale,body.yScale,body.zScale);
        float deepest=Float.NEGATIVE_INFINITY;
        for(int i=0;i<4;i++) {
            var thigh=upper[i];
            var shin=lower[i];
            var foot=hoof[i];
            float y=body.y+torso.m01()*thigh.x+torso.m11()*thigh.y+torso.m21()*thigh.z;
            limb.set(torso).rotateZYX(thigh.zRot,thigh.yRot,thigh.xRot).scale(1,thigh.yScale,1);
            y+=limb.m11()*shin.y+limb.m21()*shin.z;
            limb.rotateX(shin.xRot);
            y+=limb.m11()*foot.y;
            limb.rotateY(foot.yRot).rotateX(foot.xRot);
            // Project just the lowest corner of the hoof box, including its longer toe.
            y+=2*Math.abs(limb.m01())+2*Math.max(0,limb.m11())+Math.max(-2.4F*limb.m21(),1.6F*limb.m21());
            if(charge)deepest=Math.max(deepest,y);
            else if(y>24)thigh.y-=(y-24)/torso.m11();
        }
        // Settle the charge as a whole. A climbing or swinging foot must never be pulled down.
        if(charge)body.y+=24-deepest;
    }
}
