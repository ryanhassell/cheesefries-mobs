package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;

/** R289, and the first consumer of R366's shared shapes and curves. The shore crab: a carapace that TAPERS front and
 *  back across three sections, a rim tipped down at the front to the eye sockets and a shorter one tipped up behind, the
 *  abdomen folded under it, two short eyestalks, working mouthparts, a heavy crusher claw on the right and a smaller
 *  cutter on the left carried forward across the face, and eight walking legs.
 *
 *  THE LEGS ARE CROSSED PLANES, which is what makes the standard's silhouette test survivable at this size. The upper
 *  length lies FLAT, so the eight of them radiate from under the shell's rim when a player looks down -- which is the
 *  view a crab is recognised from -- and the foot hangs from its end as a plane standing on EDGE, so the legs still read
 *  from the side and the front where the upper lengths are edge on. The legs hang from OUTSIDE the shell and BELOW it:
 *  the first build had them pivoting inside the carapace, and the inner three of each four then never emerged from it at
 *  all, which no amount of animation would have fixed.
 *
 *  NOTHING HERE IS MIRROR-SYMMETRIC. {@link ModelShapes#pairedLimbs} gives every leg its own fan and droop from the
 *  jitter sequence and the two sides different tracks of it; the carapace's widest section is pushed a little to one
 *  side; the crusher is longer and deeper than the cutter and rides higher; the eyestalks lean by different amounts and
 *  swing out of step.
 *
 *  THE WALK IS SIDEWAYS, and it is built from what a sideways walk actually is rather than from a limb swing borrowed
 *  from something with a front. The body travels along its own +x. A planted foot therefore travels backwards through
 *  the body's frame, which SHORTENS the reach of every leg on the right and LENGTHENS every leg on the left at the same
 *  rate: the leading side pulls and the trailing side pushes. {@link MobAnimations#stance} turns each leg at a constant
 *  rate while its foot is down and swings it back quickly when it is up, and the foot counter-rotates by exactly what
 *  the upper length turned, which is the whole of what keeps it planted on the sand instead of skating over it. */
public final class CrabModel extends EntityModel<CrabRenderState> {
    /** Legs a side. */
    public static final int LEGS=4;
    /** THE TWO GAITS, each declared as the GROUND IT COVERS in one cycle, in model units. A crab's stride is SHORT
     *  because its reach sideways is bounded by an upper length of four and a foot of three, and a leg asked for more
     *  than it has cannot put its foot down at all.
     *
     *  AND IT WAS STILL DECLARED TOO LONG, which the check pass found only once a state could say which gait it was in
     *  and the measured ground could be held against the declared one. At six units the far end of every stance asked
     *  for a foot 7.7 units from a hip on a limb seven long; {@link Gait#solve} clamps a limb it cannot straighten any
     *  further and reports the shortfall in {@link Gait.Foot#over}, and this model -- unlike the bear and the otter --
     *  never read it. So the clamp quietly ate the last of every step at both ends and the feet covered 2.7 units of
     *  ground a cycle against the six the gait declared. Nothing about it was visible: the feet still agreed with each
     *  other perfectly, which is all the old pass could ask. Four units, and the whole stance is now inside the limb's
     *  own reach; the scuttle is five and a half for the same reason. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.62F,4),
            SCUTTLE=new Gait.Cycle(Gait.Pattern.WALK,.45F,5.5F);
    /** The walk-position divisor, for the studio. */
    public static final float STRIDE=4/Gait.UNITS_PER_POS;
    /** THE LEG, as two lengths and where the foot stands: out along the body's own x and down to the sand. Both are
     *  planes of the same blade, hinged at the knee, so the whole limb lives in one vertical plane out to the side --
     *  which is why a sideways gait can be solved in it exactly. */
    static final float HIP_Y=1.2F,UPPER=4F,LOWER=3F,OUT=4.3F,CLEAR=2.2F;
    /** How high the carapace rides. A crab is LOW, and lower is also what buys the legs their sideways reach: the
     *  further the body is off the sand the more of the leg is spent getting down to it and the less is left to put a
     *  foot out to the side, which is the direction this animal actually travels in. */
    static final float STAND_Y=20.2F;

    private final Gait.Foot foot=new Gait.Foot();
    /** A leg's rest droop, the roll that keeps a flat leg from vanishing edge on, and the share the jitter varies
     *  every leg's fan, droop and roll by. */
    /** A leg's rest droop, the roll that keeps a flat leg from vanishing edge on, and the share the jitter varies
     *  every leg's fan, droop and roll by.
     *
     *  THE BANK CAME DOWN FROM .45, and the reason is arithmetic rather than looks. A two-link limb lying along its own
     *  x can be solved exactly in the vertical plane it lies in -- which is what makes a sideways gait plantable at
     *  all -- but only while that plane is really vertical. Rolling the limb about its own length tips the plane, and
     *  the foot then lands out of it by a fraction of a unit that grows with the roll. A quarter radian still shows the
     *  blade from above and from the front and leaves the error under half a texel. */
    static final float DROOP=.20F,BANK=.25F,SPREAD=.22F;

    private final ModelPart body,brow,rear,apron,mouth;
    private final ModelPart[] eyestalks=new ModelPart[2];
    private final ModelPart[] arms=new ModelPart[2],hands=new ModelPart[2],fingers=new ModelPart[2];
    private final ModelPart[][] legs=new ModelPart[2][LEGS],feet=new ModelPart[2][LEGS];

    public CrabModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        brow=body.getChild("brow");
        rear=body.getChild("rear");
        apron=body.getChild("apron");
        mouth=brow.getChild("mouth");
        eyestalks[0]=brow.getChild("eyestalk_right");
        eyestalks[1]=brow.getChild("eyestalk_left");
        for(int s=0;s<2;s++) {
            arms[s]=body.getChild(s==0?"arm_right":"arm_left");
            hands[s]=arms[s].getChild("hand");
            fingers[s]=hands[s].getChild("finger");
            for(int i=0;i<LEGS;i++) {
                legs[s][i]=body.getChild((s==0?"leg_right":"leg_left")+i);
                feet[s][i]=legs[s][i].getChild("foot");
            }
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // The carapace: three sections down its length, narrow at the eyes, widest just behind them and pushed a little
        // to the left of centre, narrowing again to the back. Nine wide against six long is a crab's own proportion, and
        // the taper is what keeps it from reading as a slab.
        var body=root.addOrReplaceChild("body",ModelShapes.run(ModelShapes.Axis.Z,-3,
                new ModelShapes.Section(0,0,-1,7,2,0,0),
                new ModelShapes.Section(18,0,1,9,2,.3F,-.2F),
                new ModelShapes.Section(40,0,3,7,2,-.2F,.1F)),PartPose.offset(0,STAND_Y,0));
        // The front rim, tipped down to the eye sockets and the mouth, and a shorter back rim tipped up, so the shell is
        // domed along its length rather than flat.
        var brow=body.addOrReplaceChild("brow",CubeListBuilder.create()
                .texOffs(0,4).addBox(-3.5F,-1,-2,7,2,2),PartPose.offsetAndRotation(0,-.1F,-3,.32F,0,0));
        body.addOrReplaceChild("rear",CubeListBuilder.create()
                .texOffs(18,4).addBox(-2.5F,-1,0,5,1,2),PartPose.offsetAndRotation(0,-.2F,3,-.46F,0,0));
        body.addOrReplaceChild("apron",CubeListBuilder.create()
                .texOffs(32,4).addBox(-1.5F,0,-1.5F,3,1,3),PartPose.offsetAndRotation(0,1,1.4F,.15F,0,0));
        // Two short eyestalks on the rim's outer corners, leaning out and apart and by different amounts.
        brow.addOrReplaceChild("eyestalk_right",CubeListBuilder.create()
                .texOffs(44,4).addBox(-.5F,-2,-.5F,1,2,1),PartPose.offsetAndRotation(2.4F,-.8F,-1.1F,-.14F,0,-.30F));
        brow.addOrReplaceChild("eyestalk_left",CubeListBuilder.create()
                .texOffs(48,4).addBox(-.5F,-2,-.5F,1,2,1),PartPose.offsetAndRotation(-2.2F,-.7F,-1.2F,-.22F,0,.38F));
        brow.addOrReplaceChild("mouth",CubeListBuilder.create()
                .texOffs(52,4).addBox(-1.5F,0,-1,3,1,1),PartPose.offset(0,.7F,-1.2F));
        // THE CLAWS COME FORWARD AND FOLD BACK IN. A short arm reaches ahead and out from the shell's front corner and
        // the wrist turns the hand in across the face, which is how a crab carries them, puts an elbow outside the
        // shell's own outline, and leaves a gap between the folded claw and the rim. Claws held out to the SIDES, which
        // is what the first build had, read as a beetle's legs and not as claws at all.
        var armRight=body.addOrReplaceChild("arm_right",CubeListBuilder.create()
                .texOffs(0,8).addBox(0,-1,-1,2,2,2),PartPose.offsetAndRotation(3.4F,-.5F,-2.8F,0,1.18F,-.30F));
        var handRight=armRight.addOrReplaceChild("hand",CubeListBuilder.create()
                .texOffs(8,8).addBox(0,-1,-1,4,2,2),PartPose.offsetAndRotation(2,0,0,0,1.06F,-.04F));
        handRight.addOrReplaceChild("finger",CubeListBuilder.create()
                .texOffs(38,8).addBox(0,-.5F,-1,3,1,2),PartPose.offsetAndRotation(1.1F,-1,0,0,0,.48F));
        var armLeft=body.addOrReplaceChild("arm_left",CubeListBuilder.create()
                .texOffs(20,8).addBox(-2,-1,-1,2,2,2),PartPose.offsetAndRotation(-3.4F,-.2F,-2.8F,0,-1.30F,.22F));
        var handLeft=armLeft.addOrReplaceChild("hand",CubeListBuilder.create()
                .texOffs(28,8).addBox(-3,-1,-1,3,2,2),PartPose.offsetAndRotation(-2,0,0,0,-1.18F,.02F));
        handLeft.addOrReplaceChild("finger",CubeListBuilder.create()
                .texOffs(48,8).addBox(-2,-.5F,-1,2,1,2),PartPose.offsetAndRotation(-.8F,-1,0,0,0,-.56F));
        // The legs, hung from outside the shell's widest section and under its rim, each given its own fan and droop.
        // The fan runs from well forward to well back and is NOT symmetric about straight out, because a symmetric one
        // put the four feet of a side at two x values between them and the front view showed two struts where it should
        // have shown four. Off-centre, with the jitter on top, the eight feet land at eight different places.
        //
        // Both lengths of a leg are the SAME blade, bent at the knee: the upper length reaches out almost level and the
        // foot bends sharply down off the end of it, which is a crab's own joint. Banking the pair well over is what
        // lets one plane do the work of a box -- level, the legs vanished edge on from the front, and upright they
        // vanished from above, and the animal has to read from both.
        var built=ModelShapes.pairedLimbs(body,"leg",LEGS,4.6F,HIP_Y,-2.4F,2.4F,-.36F,.56F,DROOP,BANK,SPREAD,
                (side,index)->ModelShapes.plane(0,12+((side>0?0:LEGS)+index)*2,ModelShapes.Axis.Y,
                        side>0?0:-4,-.5F,-1,4,2));
        for(int s=0;s<2;s++) for(int i=0;i<LEGS;i++) {
            int slot=s*LEGS+i;
            built[s][i].addOrReplaceChild("foot",
                    ModelShapes.plane(14,12+slot*2,ModelShapes.Axis.Y,s==0?0:-3,-.5F,-1,3,2),
                    PartPose.offsetAndRotation(s==0?4:-4,0,0,0,0,
                            (s==0?1:-1)*ModelShapes.vary(1.35F,SPREAD,i,s+6)));
        }
        return LayerDefinition.create(mesh,64,32);
    }

    private static float ramp(float age,float start,float end) {
        float f=Math.clamp((age-start)/(end-start),0,1);
        return f*f*(3-2*f);
    }

    /** Lower the cutter, close the finger on the sand, then lift the
     * whole articulated claw to the mouth before resuming the idle sweep. */
    private void sift(float age) {
        float reach=ramp(age,0,9)*(1-ramp(age,27,36));
        float lift=ramp(age,13,23);
        float pinch=ramp(age,9,13)*(1-ramp(age,23,27));
        float down=reach*(1-lift);
        // Steady the shell during contact, before solving the feet.
        body.y=Mth.lerp(down,body.y,STAND_Y);
        body.zRot*=1-down;
        body.xRot*=1-down;
        body.yRot*=1-reach;
        var arm=arms[1];
        var hand=hands[1];
        arm.y+=.55F*down;
        arm.xRot=Mth.lerp(reach,arm.xRot,Mth.lerp(lift,.60F,.41F));
        arm.yRot=Mth.lerp(reach,arm.yRot,Mth.lerp(lift,-1.63F,-1.43F));
        arm.zRot=Mth.lerp(reach,arm.zRot,Mth.lerp(lift,.44F,.09F));
        hand.xRot=Mth.lerp(reach,hand.xRot,Mth.lerp(lift,.52F,.29F));
        hand.yRot=Mth.lerp(reach,hand.yRot,Mth.lerp(lift,-1.10F,-1.36F));
        hand.zRot=Mth.lerp(reach,hand.zRot,Mth.lerp(lift,-.52F,-.36F));
        fingers[1].zRot=Mth.lerp(reach,fingers[1].zRot,.22F-.56F*pinch);
        // The mouthparts reach out to meet the closed tips.
        mouth.z-=.22F*reach*lift;
        mouth.xRot=Mth.lerp(reach*lift,mouth.xRot,-.18F+.10F*Mth.sin(age*1.7F));
    }

    @Override public void setupAnim(CrabRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float speed=Math.min(1,state.walkAnimationSpeed),alarm=state.alarm,threat=state.threat,buried=state.buried;
        float pos=state.walkAnimationPos;
        var cycle=Gait.Cycle.between(Math.clamp((speed-.40F)/.34F,0,1),WALK,SCUTTLE);
        float drive=Gait.settle(speed)*(1-threat)*(1-buried*.8F);
        float gait=pos/cycle.stride();

        // THE BODY. It breathes at rest, drops onto its legs when it runs, rears on them in a threat, rocks with the
        // gait and rises twice a cycle, because the legs of a side are a quarter cycle apart.
        float breath=MobAnimations.breathe(t,.09F,own);
        body.y+=.20F*breath*(1-speed)-1.2F*threat+.9F*alarm*(1-threat)+1.6F*buried
                // The rise and fall is READ OFF the feet: a metachronal wave down four stations lifts the shell four
                // times a cycle by a little, which is what a crab's carapace actually does and what nobody would key.
                +Gait.sink(cycle,pos,4,UPPER+LOWER)*drive*.8F;
        body.zRot+=Gait.roll(cycle,pos,4)*drive*.10F+.035F*breath*(1-speed);
        body.xRot+=-.18F*threat+.10F*alarm*speed+.12F*buried*Mth.sin(t*.9F)+.025F*Mth.cos(t*.07F+own*1.7F);
        body.yRot+=.05F*Mth.sin(t*.05F+own*2.3F)*(1-speed);
        // The rims and the apron read the body's OWN breath a beat late, which is what makes a shell read as carried
        // rather than welded: the front rim dips as the body rises and the back rim answers a moment after.
        brow.xRot+=.06F*MobAnimations.breathe(MobAnimations.lag(t,2.5F),.09F,own)+.12F*threat-.08F*buried;
        rear.xRot+=-.05F*MobAnimations.breathe(MobAnimations.lag(t,5),.09F,own)-.07F*threat;
        apron.xRot+=.10F*Mth.sin(t*.06F+own*1.3F)+.18F*buried;

        // THE EYESTALKS. Up and turning at rest, each on its own beat; drawn down and shortened as it goes under the
        // sand, which is the last thing of a crab a player sees.
        for(int e=0;e<2;e++) {
            eyestalks[e].yRot+=.36F*Mth.sin(t*(.11F+.03F*e)+own+e*2.2F)*(1-buried*.5F);
            eyestalks[e].zRot+=(e==0?-1:1)*.12F*Mth.sin(t*.07F+e*1.1F);
            eyestalks[e].xRot+=-.14F*Mth.cos(t*.08F+own+e)+.26F*buried-.20F*threat;
            eyestalks[e].yScale=1-.4F*buried+.09F*Mth.sin(t*.13F+e*3.1F);
        }
        // The mouthparts, working fast and never quite regularly.
        mouth.xRot+=.26F*Mth.sin(t*.55F)+.09F*Mth.sin(t*1.31F+own);
        mouth.yRot+=.10F*Mth.sin(t*.37F+1.1F);

        // THE CLAWS. At rest the crusher works slowly and the cutter picks at the ground, each lagging the body by its
        // own beat. Cornered, both come up and open and hold there, trembling. Running, they are tucked in.
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float beat=t*(.08F+.02F*s)+own+s*1.9F;
            float raise=threat*(s==0?1.15F:.95F);
            float shiver=threat*.05F*MobAnimations.tremble(t,1.7F);
            arms[s].zRot+=side*(-raise-.09F*Mth.sin(beat)+.20F*alarm*(1-threat))+shiver;
            arms[s].yRot+=side*(-.62F*threat-.26F*alarm*(1-threat)+.08F*Mth.sin(beat*.7F+1.3F));
            arms[s].xRot+=-.12F*threat+.05F*Mth.sin(beat*1.3F);
            hands[s].zRot+=side*(-.30F*threat-.07F*Mth.cos(beat-.8F))+shiver*1.4F;
            hands[s].yRot+=side*(-.80F*threat+.13F*Mth.sin(beat*.9F+2.1F));
            // The finger opens for the display and snips slowly at rest, the two claws never together.
            fingers[s].zRot+=side*(.66F*threat+(s==0?.18F:.24F)*(.5F+.5F*Mth.sin(t*(.21F+.09F*s)+s*2.7F))*(1-threat));
        }

        if(state.siftTime>0&&speed<.015F&&threat==0&&alarm==0&&buried==0)sift(state.siftTime);

        // THE LEGS. The gait, as the class comment sets it out: the right legs shorten their reach through the stance
        // while the left legs lengthen theirs, both at the rate the body travels, and each foot turns back by exactly
        // what its leg turned so that it stays where it was put.
        for(int s=0;s<2;s++) for(int i=0;i<LEGS;i++) {
            float side=s==0?1:-1;
            var leg=legs[s][i];var toe=feet[s][i];
            // A METACHRONAL WAVE down the four stations, the two sides a hair out of step, so at any moment several
            // legs a side are down and the shell is never unsupported.
            float phase=pos/cycle.stride()+i*.25F+s*.08F;
            // THE FAN HAS TO BE PAID FOR, AND ONLY THE HORIZONTAL HALF OF IT DOES. Every leg is yawed to its own
            // station along the body -- the back ones by two thirds of a radian -- and a limb lying along its own x
            // that is yawed by f only reaches cos(f) as far OUT for the same hinge angle. It does NOT drop cos(f) as
            // far down: a yaw is a rotation about the VERTICAL and leaves every vertical distance exactly as it was.
            // Dividing the depth by the cosine as well, which is what this did, asked the back legs for a foot a fifth
            // deeper than the sand -- and the only reason nothing showed was that the stride was long enough that
            // Gait.solve was clamping the limb short at the same moment and taking the extra back out again. Shorten
            // the stride so the clamp stops firing, as the gait note above does, and four feet go a texel into the
            // beach. Two faults that had been cancelling, and the check pass found them by disagreeing with the gait.
            float tilt=Math.max(.4F,Mth.cos(leg.yRot));
            float stand=Gait.toGround(body.y,side*4.6F,HIP_Y,Mth.lerp(i/(float)(LEGS-1),-2.4F,2.4F),
                    body.xRot,body.zRot,0);
            Gait.path(foot,phase,cycle.duty(),cycle.reach()*drive/tilt,stand,CLEAR*drive);
            // THE WHOLE OF A SIDEWAYS WALK, and it is one sign. The body travels along its own x, so a planted foot
            // travels backwards through the body's frame -- which SHORTENS the reach of every leg on the leading side
            // and LENGTHENS every leg on the trailing side, at the same rate, at the same moment. The leading side
            // pulls the animal on and the trailing side pushes it, which is what R289 asks for and what a crab does.
            float outward=(OUT+ModelShapes.jitter(i,s)*.45F)/tilt+side*foot.back;
            // The limb lies in a VERTICAL PLANE out to the side, so the two-link solve is the same arithmetic with its
            // axes turned a quarter turn: what the solver calls "down" is the crab's OUTWARD and what it calls "back"
            // is the crab's downward. Its knee then comes out on the upper side of the line, which is where a crab's
            // is -- the leg reaches out almost level and the foot drops sharply off the end of it.
            foot.back=foot.down;foot.down=outward;
            Gait.solve(foot,UPPER,LOWER,true);
            // REJECTED: sliding the hip by Gait.Foot.slideZ to recover what the limb could not reach, as the bear and
            // the otter do. Their slide is along the leg's own line in the solver's own axes; this animal has TURNED
            // those axes a quarter turn, so the solver's z is the crab's DOWN and the slide drove four feet a texel
            // into the sand. With the stride cut to what the limb can actually reach there is nothing left to recover.
            // A THREAT REARS THE BODY, and it does it by RAISING THE BODY and letting the legs straighten to reach
            // the sand, not by pushing the legs down past it. The first pass added a third of a radian to every leg on
            // top of a solution that had already put the foot on the ground, and the crab stood on eight feet a unit
            // and a half inside the beach.
            // ALARM IS A CROUCH, and a crouch is the BODY coming down onto legs that are still standing on the sand --
            // which body.y above already does. Adding a quarter radian to every leg on top of a solved one, as this
            // did, is eight feet driven two units into the beach at exactly the moment the animal is running fastest.
            leg.zRot=side*(foot.upper-.50F*buried
                    +.04F*Mth.sin(t*.10F+i*1.7F+own)*(1-speed));
            leg.yRot+=side*(.22F*foot.clearance/CLEAR+.6F*buried*Mth.sin(t*.8F+i*1.6F+s*2.1F)
                    +.05F*Mth.sin(t*.07F+ModelShapes.jitter(i,s)*3)*(1-speed));
            toe.zRot=side*(foot.lower-.26F*threat-.20F*alarm*(1-threat)+.5F*buried
                    +.045F*Mth.sin(t*.12F+i*2.3F+ModelShapes.jitter(i,s+4)*3));
            toe.yRot+=side*(.4F*buried*Mth.sin(t*.8F+i*1.6F+s*2.1F+1.2F));
        }
    }
}
