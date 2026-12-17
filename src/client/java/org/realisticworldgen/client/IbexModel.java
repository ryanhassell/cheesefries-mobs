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
import org.realisticworldgen.client.mob.ModelShapes;
import org.realisticworldgen.fabric.Ibex;

/** R331, R334. The ibex. THE HORNS ARE THE ANIMAL and everything else is built to carry them: a heavy neck, a deep
 *  chest well forward, short strong legs and a back that falls away behind. A goat drawn with a goat's proportions
 *  and a pair of spikes on it is a goat; what makes an ibex is that the front half is visibly built as a
 *  counterweight.
 *
 *  <h2>The horns</h2>
 *  Three links each through {@link ModelShapes#curve}, and the three bends are three different numbers on purpose --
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
    /** Where the body hangs: the floor of the collision box is model y 24, the legs are 12 units long, so the body
     *  sits at 12 and the hooves land exactly on the floor. */
    static final float BODY_Y=12F;
    /** How far the animal rears, in radians, and how far it pitches onto its horns in the charge. */
    static final float REAR=.85F,PITCH=.26F;

    private final ModelPart body,rump,neck,head,muzzle,beard,earLeft,earRight,tail,tongue;
    private final ModelPart[] hornLeft,hornRight;
    private final ModelPart[] upper=new ModelPart[4],lower=new ModelPart[4],hoof=new ModelPart[4];

    /** The three links of one horn, parent first. */
    private static ModelPart[] chain(ModelPart head,String name) {
        var links=new ModelPart[3];
        var at=head;
        for(int i=0;i<3;i++) {at=at.getChild(name+i);links[i]=at;}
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
        // THE CHEST IS FORWARD AND DEEP and the back falls away behind it, which is the counterweight the horns
        // need and is the whole difference from a sheep's even barrel.
        var body=root.addOrReplaceChild("body",ModelShapes.run(ModelShapes.Axis.Z,-10,
                new ModelShapes.Section(0,0,-2,9,10,0,-.5F),
                new ModelShapes.Section(0,20,7,8,9,0,.5F)),PartPose.offset(0,BODY_Y,0));
        var rump=body.addOrReplaceChild("rump",CubeListBuilder.create().texOffs(0,40).addBox(-3.5F,-4,0,7,8,6),
                PartPose.offsetAndRotation(0,.5F,7,.06F,0,0));
        rump.addOrReplaceChild("tail",ModelShapes.plane(28,40,ModelShapes.Axis.X,0,0,0,4,3),
                PartPose.offsetAndRotation(.4F,-3F,5.6F,.55F,.12F,0));
        // THE NECK IS HEAVY and carried UP: a goat's is level and an ibex's is a crest.
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(40,0).addBox(-3,-3.5F,-8,6,7,8),
                PartPose.offsetAndRotation(0,-3,-9,-.42F,0,0));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(40,17).addBox(-2.5F,-3,-5,5,6,5),
                PartPose.offsetAndRotation(0,-1,-6.5F,.36F,0,0));
        var muzzle=head.addOrReplaceChild("muzzle",CubeListBuilder.create().texOffs(40,30).addBox(-1.5F,-2,-4,3,4,4),
                PartPose.offset(0,1.4F,-4.6F));
        // The tongue, two texels of it, out only at the salt. R331 spends a clause on the licking, so the licking
        // gets something a player can actually see it with.
        muzzle.addOrReplaceChild("tongue",ModelShapes.plane(40,40,ModelShapes.Axis.Y,-1,0,-3,2,3),
                PartPose.offsetAndRotation(0,2F,-3.6F,.30F,0,0));
        // THE BEARD: a plane under the chin, and the animal's secondary motion.
        head.addOrReplaceChild("beard",ModelShapes.plane(40,45,ModelShapes.Axis.X,0,0,-1,7,4),
                PartPose.offsetAndRotation(.2F,2.2F,-3.2F,.18F,.06F,0));
        head.addOrReplaceChild("ear_left",ModelShapes.plane(52,45,ModelShapes.Axis.Y,0,0,-1.5F,4,3),
                PartPose.offsetAndRotation(2.2F,-1.2F,-1.0F,.20F,.52F,.55F));
        head.addOrReplaceChild("ear_right",ModelShapes.plane(52,50,ModelShapes.Axis.Y,-4,0,-1.5F,4,3),
                PartPose.offsetAndRotation(-2.2F,-1.2F,-1.0F,.16F,-.56F,-.50F));
        // THE HORNS. Three bends, three different numbers: UP and out, BACK over the shoulders, and out again at
        // the tip. Deeper than wide in every link, so the knobs -- the ridges along the front face, which are what
        // tells an ibex's horn from a goat's at any distance -- have a face of their own in the skin.
        //
        // Built here rather than through ModelShapes.curve for ONE reason and it is a UV reason: curve packs each
        // link's texels directly under the last at a stride of (width + height), which is short by the link's
        // LENGTH, so links two and three are cut from the same texels as link one. Every link is given its own
        // rectangle instead.
        // A SCIMITAR AND NOT A PAIR OF WINGS. The first pass turned each link a sixth of a radian OUT as well as
        // back, and the horns came off the skull sideways like a longhorn's -- which is the musk ox's mistake in a
        // different direction. An ibex's horns stay within a hand's width of the midline the whole way: the yaw is
        // a tenth of a radian and the arc is all in the pitch.
        horn(head,"horn_left",1.7F,-2.8F,-1F,72,
                new ModelShapes.Bend(7,-.95F,.13F,.06F),
                new ModelShapes.Bend(8,.50F,.06F,.04F),
                new ModelShapes.Bend(6,.45F,-.05F,-.06F));
        horn(head,"horn_right",-1.7F,-2.8F,-1F,96,
                new ModelShapes.Bend(7,-.92F,-.16F,-.08F),
                new ModelShapes.Bend(7,.55F,-.04F,-.03F),
                new ModelShapes.Bend(6,.40F,.07F,.07F));
        // FOUR LEGS, three parts each, and every one of them given its own angle by the fixed jitter -- a loop that
        // placed them by index alone would produce the mirror-symmetric animal R334 names as the first fault.
        //
        // The lengths are not free: five, four and two is eleven texels from a hinge at model y 13, which puts the
        // soles exactly on 24, the floor of the collision box. An ibex that stood in the rock would be a poor joke
        // on a requirement about ledges.
        leg(body,0,3.2F,-6.5F,60);
        leg(body,1,-3.2F,-6.8F,70);
        leg(body,2,3.0F,6.0F,80);
        leg(body,3,-3.0F,6.3F,90);
        return LayerDefinition.create(mesh,128,128);
    }
    /** One horn: three links, each with its OWN bend and its OWN rectangle of skin. */
    private static void horn(PartDefinition head,String name,float x,float y,float z,int u,ModelShapes.Bend... bends) {
        var attach=head;
        float w=3,h=4;
        int[] rows={0,13,26};
        for(int i=0;i<bends.length;i++) {
            var bend=bends[i];
            var box=CubeListBuilder.create().texOffs(u,rows[i])
                    .addBox(-w/2,-h/2,0,Math.round(w),Math.round(h),Math.round(bend.length()));
            attach=attach.addOrReplaceChild(name+i,box,i==0
                    ?PartPose.offsetAndRotation(x,y,z,bend.x(),bend.y(),bend.z())
                    :PartPose.offsetAndRotation(0,0,bends[i-1].length(),bend.x(),bend.y(),bend.z()));
            w=Math.max(2,w*.84F);h=Math.max(2,h*.84F);
        }
    }
    private static void leg(PartDefinition body,int index,float x,float z,int row) {
        var top=body.addOrReplaceChild("leg"+index,CubeListBuilder.create().texOffs(0,row).addBox(-1.5F,0,-1.5F,3,5,3),
                PartPose.offsetAndRotation(x,1F,z,ModelShapes.jitter(index,1)*.06F,ModelShapes.jitter(index,2)*.10F,
                        ModelShapes.jitter(index,3)*.05F));
        var shin=top.addOrReplaceChild("shin"+index,CubeListBuilder.create().texOffs(14,row).addBox(-1,0,-1,2,4,2),
                PartPose.offsetAndRotation(0,5,0,ModelShapes.jitter(index,4)*.08F,0,0));
        shin.addOrReplaceChild("hoof"+index,CubeListBuilder.create().texOffs(24,row).addBox(-1.5F,0,-2,3,2,3),
                PartPose.offsetAndRotation(0,4,0,0,ModelShapes.jitter(index,5)*.08F,0));
    }

    @Override public void setupAnim(IbexRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float speed=Math.min(1,state.walkAnimationSpeed),gait=state.walkAnimationPos/STRIDE;
        float down=Mth.clamp(state.lick,0,1),up=Mth.clamp(state.rear,0,1),hit=Mth.clamp(state.struck,0,1);
        boolean climb=state.work==Ibex.Work.CLIMB;
        boolean charge=state.work==Ibex.Work.CHARGE;
        float still=(1-speed)*(1-down)*(1-up);
        float breath=MobAnimations.breathe(t,.075F,own);
        float lagged=MobAnimations.lag(t,3.5F);

        // ---- THE BODY ----
        // Rearing lifts the whole animal onto its hocks and stands it up; charging pitches it forward onto the
        // horns; a hit rocks it back. All three are the SAME axis and they are written in one place so they add
        // rather than fight.
        body.y=BODY_Y-up*4.4F-(charge?1.2F:0)-hit*1.4F-(climb?.8F:0)-down*1.2F;
        body.xRot=-up*REAR+(charge?PITCH:0)+hit*-.20F+down*.08F+(climb?-.18F:0)
                +.02F*breath+still*.02F*Mth.sin(t*.05F+own);
        body.zRot=still*.02F*Mth.sin(t*.031F+own*1.7F)+hit*.09F*Mth.sin(t*1.9F)
                // A walking quadruped rolls a little over the planted diagonal, which is what keeps a walk from
                // reading as a toy on wheels.
                +speed*.05F*Mth.sin(gait*Mth.TWO_PI);
        body.yRot=still*.03F*Mth.sin(t*.024F+own*2.3F);
        body.yScale=1+.018F*breath;
        // The rump follows the body a beat late, which is the whole difference between a spine and a plank.
        rump.xRot=.06F-up*.30F+speed*.07F*Mth.sin(MobAnimations.lag(t,2)*.2F+gait*Mth.TWO_PI)
                +hit*-.14F;
        rump.zRot=speed*.04F*Mth.sin(gait*Mth.TWO_PI+.7F);
        tail.xRot=.55F+.22F*Mth.sin(lagged*.09F+own)+speed*.20F*Mth.sin(gait*Mth.TWO_PI+1.2F)+up*.34F;
        tail.zRot=.12F+.14F*Mth.sin(lagged*.07F+own*1.4F);

        // ---- THE NECK AND HEAD ----
        // At the salt the head goes right DOWN and stays down -- it is the pose R331 makes the animal reachable in,
        // so it has to read from across a valley. Rearing throws it back; a hit snaps it back further and faster.
        neck.xRot=-.42F+down*1.30F-up*.55F+(charge?.30F:0)+hit*-.55F+(climb?-.26F:0)
                +still*.05F*Mth.sin(t*.04F+own)+.02F*breath;
        neck.yRot=still*.14F*Mth.sin(t*.021F+own*2.1F)+speed*.05F*Mth.sin(gait*Mth.TWO_PI+2.1F);
        neck.zRot=still*.04F*Mth.sin(t*.017F+own*3.1F)+hit*.12F*Mth.sin(t*2.1F);
        head.xRot=.36F+down*.62F-up*.40F+(charge?.22F:0)+hit*-.40F
                +still*.06F*Mth.sin(lagged*.04F+own)+speed*.06F*Mth.sin(gait*Mth.TWO_PI+.4F);
        head.yRot=still*.18F*Mth.sin(lagged*.021F+own*2.1F);
        head.zRot=still*.05F*Mth.sin(lagged*.017F+own*3.1F)+hit*.16F*Mth.sin(t*2.3F);
        // The muzzle works at the salt: a scrape, side to side, not a nod.
        muzzle.yRot=down*.26F*Mth.sin(t*.42F+own);
        muzzle.xRot=.04F*breath+down*.14F*Mth.sin(t*.30F+own);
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
        for(int i=0;i<3;i++) {
            float along=i/2F;
            hornLeft[i].zRot+=ring*(.4F+along);
            hornRight[i].zRot-=ring*(.35F+along);
            hornLeft[i].xRot+=ring*.5F*along;
            hornRight[i].xRot+=ring*.45F*along;
            // A female's horns are a third the length and the kid's are almost nothing: the same parts, scaled, so
            // one model carries all three and a player reads the difference at distance.
            float size=state.kid?.25F:grown?1F:.42F;
            hornLeft[i].xScale=hornLeft[i].yScale=hornLeft[i].zScale=size;
            hornRight[i].xScale=hornRight[i].yScale=hornRight[i].zScale=size;
        }
        // A kid is not a small ibex: shorter in the face and rounder in the skull.
        muzzle.zScale=1-.30F*(state.kid?1:0);
        head.xScale=head.yScale=1+.10F*(state.kid?1:0);

        // ---- THE LEGS ----
        // Diagonal pairs, on stance and lift rather than on a sine, so the hoof turns at a constant rate while it
        // is down and does not skate. The CLIMB is its own gait: shorter stance, far higher lift, because an animal
        // going up rock takes short high steps.
        float reach=climb?.42F:.72F,knee=climb?1.15F:.55F;
        for(int i=0;i<4;i++) {
            boolean front=i<2;
            float phase=gait+(i==0||i==3?0:.5F);
            float step=MobAnimations.stance(phase)-.5F,lift=MobAnimations.lift(phase);
            float drive=speed;
            // REARING folds the forelegs up under the chest and straightens the hind ones; CHARGING drives them all
            // back; a hit braces all four.
            float tuck=front?up*1.45F:up*.10F;
            upper[i].xRot=drive*step*reach+tuck+(charge?(front?-.22F:.14F):0)+hit*(front?-.12F:.08F)
                    +(1-drive)*.02F*Mth.sin(t*.05F+own+i)
                    // The whole body is pitching; the feet stay on the ground, so they take its pitch back out of
                    // themselves. Without this every degree of rear drives the hooves through the rock.
                    // THE FEET STAY ON THE GROUND WHILE THE BODY PITCHES OVER THEM, so they take the body's own
                    // pitch back out of themselves. The hind legs do it even while the animal is reared, because
                    // they are the pair still standing on the rock.
                    -body.xRot*(front?1-up:1);
            upper[i].yRot=ModelShapes.jitter(i,2)*.10F+drive*.04F*Mth.sin(phase*Mth.TWO_PI);
            // The knee. It folds on the swing and straightens on the stance, and it folds far more on a climb.
            lower[i].xRot=drive*lift*knee+(front?up*1.30F:up*.20F)+ModelShapes.jitter(i,4)*.08F
                    +(charge?.18F:0);
            // Toes up on the recovery and never down: a hoof rolled the other way goes through the ground, which is
            // the same sign error the otter's flippers cost us.
            // TOES UP ON THE RECOVERY, NEVER DOWN. The hoof box runs two texels FORWARD of its hinge, so a
            // negative turn here drives its toe straight into the rock -- the same sign error, on the same axis,
            // that the sea otter's hind flippers cost us.
            hoof[i].xRot=drive*lift*(climb?.60F:.35F)-up*(front?.9F:0);
            hoof[i].yRot=ModelShapes.jitter(i,5)*.08F;
        }
    }
}
