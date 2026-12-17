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

/** R316, R334. The hermit crab, which is mostly a shell it did not make.
 *
 *  THE SHELL IS NOT PART OF THE ANIMAL and is not a child of it. It hangs off the root beside the body, so the crab can
 *  walk out of one, stand naked on the sand between two of them and back into another -- which is the whole of what R316
 *  asks for and cannot be posed at all if the shell is welded on. It carries its own scale, so one model serves every size
 *  of crab on a beach and a player can see at a glance which crab has done well out of the shells he scattered.
 *
 *  It is built as a {@link ModelShapes#chain}: four whorls, each shorter and narrower than the last, each turned about the
 *  last and rolled, so the spire tapers AND curves away up and back over the animal. Four boxes cannot draw the two and a
 *  half turns a real whelk has, and trying is what produced the first attempt's traffic cone; what carries the spiral at
 *  this size is the suture painted round it in the skin, and the geometry's job is only to put a curving, tapering spire
 *  on a fat body whorl. The chain's own jitter leans every whorl differently, so no two crabs' shells read as stamped.
 *
 *  NOTHING HERE IS MIRROR-SYMMETRIC, and none of it had to be forced. A hermit crab's right cheliped is several times its
 *  left and is the DOOR OF THE HOUSE; the shell is carried off the midline as a real one is; the eyestalks sit at
 *  different heights; and {@link ModelShapes#pairedLimbs} gives the two pairs of walking legs their own fan and droop from
 *  the jitter sequence, on different tracks per side.
 *
 *  Only two pairs of walking legs are modelled. The last two pairs of a hermit crab's are reduced and hold the columella
 *  INSIDE the shell, and a model that draws eight legs is drawing a crab in a hat.
 *
 *  Every named behaviour has its own pose:
 *  <ul>
 *  <li>WALKING: the legs step in diagonal opposition on {@link MobAnimations#stance}, so a planted foot turns at the rate
 *      the body travels rather than skating; the shell rocks a BEAT BEHIND the body, because it is carried and not grown,
 *      and the whorls take the rock up a further beat late.</li>
 *  <li>IDLE: it breathes, the antennae sweep, one eyestalk swivels, the big claw works.</li>
 *  <li>OUTGROWN: the shell rides back and high and will not close, and the soft body stands proud of it.</li>
 *  <li>REACHING: both claws go into the aperture of a shell it is measuring and the body tips over it.</li>
 *  <li>BARE: out of the shell altogether, the long soft abdomen uncurled -- the one unarmoured moment it has.</li>
 *  <li>SEALED: legs, antennae and eyestalks drawn right in, the body up the whorl, and the big chela swung flat across
 *      the aperture and held there. A sealed hermit crab is a shell with a claw for a lid.</li>
 *  </ul> */
public final class HermitCrabModel extends EntityModel<HermitCrabRenderState> {
    /** Walking legs a side: two pairs, because the other two hold the shell from inside. */
    public static final int LEGS=2;
    /** THE WALK, declared as the GROUND IT COVERS in one cycle, in model units: seven, in diagonal pairs, with a foot
     *  down for nearly two thirds of the cycle. A hermit crab patters.
     *
     *  ITS STEP IS A YAW, and that is worth writing down because it makes the plant exact. A sprawling arthropod does
     *  not swing its leg fore and aft from a shoulder the way a mammal does -- the limb goes OUT to the side and the
     *  step is a rotation about the vertical, which is protraction and retraction. A yaw preserves both the distance
     *  the foot stands out from the body and its height above the sand, so the two-link solve that puts the foot ON the
     *  sand and the yaw that walks it backwards do not interfere with one another at all: the hinge decides where the
     *  ground is and the yaw decides where along it the foot is standing. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.TROT,.62F,7);
    /** The walk-position divisor, for the studio. */
    public static final float STRIDE=7/Gait.UNITS_PER_POS;
    /** THE LEG: hip to knee, knee to foot tip, and how far out to the side the foot stands. */
    static final float UPPER=3F,LOWER=2F,OUT=3.6F;
    /** How much further the yaw has to be asked for than the geometry suggests: see the walk, below. */
    static final float LEVER=1.30F;

    private final Gait.Foot foot=new Gait.Foot();
    /** How far the shell scales between the smallest a crab starts in and the biggest a beach ever offers. */
    public static final float SMALLEST=.62F,BIGGEST=1.26F;
    /** The shell is carried off the midline: nothing about a hermit crab is square to its own body. */
    static final float LEAN=.20F,PITCH=-.20F;
    /** How far the spire stands UP off the body whorl's shoulder. POSITIVE turns +z upward in model space, where y runs
     *  downward -- the first build used a negative angle and buried the whole spire in the sand under the animal. */
    static final float SPIRE=.80F;
    /** A leg's rest droop, the roll that keeps a flat leg from vanishing edge on, and the share the jitter varies by. */
    static final float DROOP=.24F,BANK=.50F,SPREAD=.26F;
    /** How far a leg turns through one stance and how far it lifts through a swing. */
    static final float CLEAR=1.7F;

    private final ModelPart shell,bodyWhorl,spire,crab,abdomen,eyeLeft,eyeRight,antennaLeft,antennaRight;
    private final ModelPart armBig,handBig,dactylBig,armSmall,handSmall;
    private final ModelPart[][] legs=new ModelPart[2][LEGS],feet=new ModelPart[2][LEGS];

    public HermitCrabModel(ModelPart root) {
        super(root);
        shell=root.getChild("shell");
        bodyWhorl=shell.getChild("body_whorl");
        spire=bodyWhorl.getChild("spire");
        crab=root.getChild("crab");
        abdomen=crab.getChild("abdomen");
        eyeLeft=crab.getChild("eye_left");
        eyeRight=crab.getChild("eye_right");
        antennaLeft=crab.getChild("antenna_left");
        antennaRight=crab.getChild("antenna_right");
        armBig=crab.getChild("arm_big");
        handBig=armBig.getChild("hand_big");
        dactylBig=handBig.getChild("dactyl_big");
        armSmall=crab.getChild("arm_small");
        handSmall=armSmall.getChild("hand_small");
        for(int s=0;s<2;s++) for(int i=0;i<LEGS;i++) {
            legs[s][i]=crab.getChild((s==0?"leg_right":"leg_left")+i);
            feet[s][i]=legs[s][i].getChild("foot");
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // ---- the shell ----
        // Its pivot is the APERTURE, at the front and the bottom of the body whorl, which is where the animal actually
        // sits in it: scaling the shell then grows it BACKWARDS and UPWARDS over the crab instead of swallowing it, and
        // every rock of it happens about the mouth, which is where it is held.
        var shell=root.addOrReplaceChild("shell",CubeListBuilder.create(),
                PartPose.offsetAndRotation(0,19.3F,-1.2F,PITCH,0,LEAN));
        // The body whorl: the single biggest mass on the animal, and a BARREL rather than a box. Three sections along its
        // length -- narrow and low at the aperture, eight across and seven deep at the bulge, narrowing and rising again
        // where the spire leaves it -- because one cube of the right size passed every check and still read, in the
        // render, as a crate with a cone on it. Two earlier builds were also thrown away for having it flatter and longer
        // than the crab in front of it, which reads at any size as a lump with legs rather than as a shell.
        var bodyWhorl=shell.addOrReplaceChild("body_whorl",ModelShapes.run(ModelShapes.Axis.Z,0,
                new ModelShapes.Section(0,0,2,6,6,0,.5F),
                new ModelShapes.Section(0,9,5,8,7,.25F,0),
                new ModelShapes.Section(0,20,7,6,5,-.1F,-.7F)),PartPose.ZERO);
        // The spire, as a tapering RUN rather than a chain of hinged links. A gastropod shell is one dead rigid object:
        // the lag that makes a borrowed house read as borrowed belongs between the SHELL and the ANIMAL, not inside the
        // shell, and hinging the whorls against each other was what turned the first build into a pile of bricks.
        //
        // It stands UP and back off the body whorl's shoulder, not along it. That angle is the whole silhouette: a fat
        // dome with a point standing off the top of it is a snail shell at sixteen pixels, and the same dome with the
        // point laid back along it is a slug. Three sections, each narrower and pushed a LITTLE further up and across
        // than the last -- a little, because the offsets that first made it curve pulled the sections apart into a
        // staircase instead.
        bodyWhorl.addOrReplaceChild("spire",ModelShapes.run(ModelShapes.Axis.Z,0,
                        new ModelShapes.Section(24,0,3,5,5),
                        new ModelShapes.Section(24,9,5,4,4,.25F,-.35F),
                        new ModelShapes.Section(24,16,7,2,2,.55F,-.8F)),
                PartPose.offsetAndRotation(.4F,-2.8F,6.2F,SPIRE,.28F,.20F));
        // ---- the animal ----
        // Its pivot is at the aperture too, so withdrawing is one translation up the shell's own axis and not a fudge.
        // The cephalothorax tapers: narrow and shallow at the eyes, wider and deeper behind them and pushed off centre.
        var crab=root.addOrReplaceChild("crab",ModelShapes.run(ModelShapes.Axis.Z,-3,
                new ModelShapes.Section(42,0,-1,5,3),
                new ModelShapes.Section(42,6,2,6,4,.25F,-.15F)),PartPose.offset(0,21.8F,-2.4F));
        // The soft abdomen, which is the reason for the whole arrangement: inside the shell and never seen while it wears
        // one, uncurling behind it when it does not.
        crab.addOrReplaceChild("abdomen",CubeListBuilder.create().texOffs(42,14).addBox(-1.5F,-1.5F,0,3,3,6),
                PartPose.offsetAndRotation(0,-.2F,1.8F,-.30F,0,0));
        // Two stalked eyes at slightly different heights and leaning by different amounts.
        crab.addOrReplaceChild("eye_left",CubeListBuilder.create().texOffs(38,16).addBox(-.5F,-3,-.5F,1,3,1),
                PartPose.offsetAndRotation(1.3F,-1.5F,-2.6F,-.16F,0,.22F));
        crab.addOrReplaceChild("eye_right",CubeListBuilder.create().texOffs(38,21).mirror().addBox(-.5F,-2.6F,-.5F,1,3,1),
                PartPose.offsetAndRotation(-1.3F,-1.8F,-2.6F,-.24F,0,-.31F));
        // The antennae as planes, because an antenna is a line and a box one texel thick is a stick.
        crab.addOrReplaceChild("antenna_left",ModelShapes.plane(24,33,ModelShapes.Axis.Y,0,0,-4,3,4),
                PartPose.offsetAndRotation(1,-1,-3,-.10F,.30F,0));
        crab.addOrReplaceChild("antenna_right",ModelShapes.plane(24,38,ModelShapes.Axis.Y,-3,0,-4,3,4),
                PartPose.offsetAndRotation(-1,-1,-3,-.14F,-.36F,0));
        // THE CLAWS COME FORWARD AND FOLD BACK IN across the mouth of the shell, which is how a hermit crab carries them
        // and what puts the elbow outside the animal's own outline. Held out to the SIDES they read as a beetle's legs.
        // The right cheliped is three times the left and it is the DOOR OF THE HOUSE.
        var armBig=crab.addOrReplaceChild("arm_big",CubeListBuilder.create().texOffs(24,21).addBox(0,-1,-1,3,2,2),
                PartPose.offsetAndRotation(2.4F,-.6F,-2.2F,0,1.22F,-.28F));
        var handBig=armBig.addOrReplaceChild("hand_big",CubeListBuilder.create().texOffs(24,26).addBox(0,-1.5F,-1.5F,4,3,3),
                PartPose.offsetAndRotation(3,0,0,0,1.02F,-.05F));
        handBig.addOrReplaceChild("dactyl_big",CubeListBuilder.create().texOffs(40,26).addBox(0,-1,-1.5F,3,1,3),
                PartPose.offsetAndRotation(1.2F,-1.5F,0,0,0,.44F));
        // The small left one, a third of it. The asymmetry IS the animal, and none of it had to be forced.
        var armSmall=crab.addOrReplaceChild("arm_small",CubeListBuilder.create().texOffs(40,31).mirror().addBox(-2,-1,-1,2,2,2),
                PartPose.offsetAndRotation(-2.4F,-.3F,-2.2F,0,-1.34F,.24F));
        armSmall.addOrReplaceChild("hand_small",CubeListBuilder.create().texOffs(50,31).mirror().addBox(-3,-1,-1,3,2,2),
                PartPose.offsetAndRotation(-2,0,0,0,-1.16F,.04F));
        // The two pairs of walking legs, as crossed planes: the upper length lies FLAT so the legs radiate from under the
        // shell when a player looks down, and the foot hangs off its end as a plane on EDGE so they still read from the
        // side. Banked well over, because a flat limb held level vanishes from the front and held upright from above.
        // They are kept SHORT: a hermit crab's visible legs reach barely past its own shell, and the long splayed ones of
        // the first build widened the animal until the shell stopped being the biggest thing about it.
        var built=ModelShapes.pairedLimbs(crab,"leg",LEGS,2,.7F,-2.2F,.1F,-.46F,.78F,DROOP,BANK,SPREAD,
                (side,index)->ModelShapes.plane(0,28+((side>0?0:LEGS)+index)*2,ModelShapes.Axis.Y,
                        side>0?0:-3,-.5F,-1,3,2));
        for(int s=0;s<2;s++) for(int i=0;i<LEGS;i++) {
            int slot=s*LEGS+i;
            built[s][i].addOrReplaceChild("foot",
                    ModelShapes.plane(12,28+slot*2,ModelShapes.Axis.Y,s==0?0:-2,-.5F,-1,2,2),
                    PartPose.offsetAndRotation(s==0?3:-3,0,0,0,0,(s==0?1:-1)*ModelShapes.vary(1.34F,SPREAD,i,s+6)));
        }
        return LayerDefinition.create(mesh,64,64);
    }

    @Override public void setupAnim(HermitCrabRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float hide=state.hide,out=1-hide,bare=state.bare,reach=state.reach,big=state.outgrown;
        float speed=Math.min(1,state.walkAnimationSpeed),pos=state.walkAnimationPos;
        float gait=pos/WALK.stride(),drive=Gait.settle(speed);
        // Idle, always: a crab at rest still pumps water over its gills. A still one is a shell on a beach.
        float breath=MobAnimations.breathe(t,.11F,own);

        // ---- THE SHELL ----
        shell.visible=bare<.5F;
        float size=Mth.lerp(state.shell,SMALLEST,BIGGEST);
        shell.xScale=shell.yScale=shell.zScale=size;
        // It is CARRIED, not grown, so it rocks a beat behind the body. That one subtraction is the difference between a
        // borrowed house and a shell that grew on the animal, and it is the thing most likely to be left out.
        float carry=MobAnimations.lagPhase(gait,.18F);
        shell.zRot=LEAN+speed*.15F*Mth.sin(carry*Mth.TWO_PI)+.03F*breath;
        shell.xRot=PITCH+speed*.10F*Mth.sin(carry*Mth.TWO_PI*2)-.05F*big;
        shell.yRot=speed*.08F*Mth.sin(carry*Mth.TWO_PI-.9F);
        // A crab that has outgrown its shell cannot get all the way in, so the whole house rides back and high.
        shell.z=-1.2F+big*1.5F;
        shell.y=19.3F-big*.6F;
        // The shell is a dead rigid thing, so the only motion inside it is the WEIGHT of it: the body whorl settles on the
        // animal's back a further beat late and the spire, which is the long end of the lever, a beat later again. That is
        // a shell that is being carried rather than one that grew on the crab, and it is one subtraction each.
        bodyWhorl.zRot+=speed*.05F*Mth.sin(MobAnimations.lagPhase(carry,.12F)*Mth.TWO_PI)
                +.015F*MobAnimations.breathe(MobAnimations.lag(t,3),.11F,own);
        spire.yRot+=.34F+speed*.07F*Mth.sin(MobAnimations.lagPhase(carry,.22F)*Mth.TWO_PI-1.1F);
        spire.xRot+=SPIRE+speed*.05F*Mth.sin(MobAnimations.lagPhase(carry,.22F)*Mth.TWO_PI*2-.6F);

        // ---- WITHDRAWING ----
        // Back up the axis of the shell, which is up and back: one translation, because that is what the animal does.
        crab.z=-2.4F+hide*3.8F+big*1.2F;
        crab.y=21.8F-hide*1.6F+.16F*breath*(1-speed);
        crab.xRot=-.20F*hide+reach*.20F+.10F*big;
        crab.zRot=speed*.09F*Mth.sin(gait*Mth.TWO_PI)+.03F*breath*(1-speed);
        crab.yRot=.05F*Mth.sin(t*.05F+own*2.1F)*(1-speed);
        crab.zScale=1+.03F*breath;
        // The abdomen is only ever seen naked, and then it uncurls.
        abdomen.visible=bare>.02F;
        abdomen.xRot+=bare*.55F+.10F*Mth.sin(t*.17F+own);
        abdomen.yRot+=bare*.18F*Mth.sin(t*.11F+own+1.4F);

        // ---- EYES AND ANTENNAE ----
        // The stalks counter-rotate against the body's roll, because an eye on a stalk holds the horizon, and they pull
        // straight down into the carapace when it hides.
        float stalk=MobAnimations.ease(out);
        eyeLeft.yScale=eyeRight.yScale=.12F+.88F*stalk;
        eyeLeft.zRot+=-speed*.13F*Mth.sin(gait*Mth.TWO_PI)+.11F*Mth.sin(t*.21F+own);
        eyeRight.zRot+=-speed*.13F*Mth.sin(gait*Mth.TWO_PI)-.09F*Mth.sin(t*.19F+own+2.2F);
        eyeLeft.yRot+=.28F*Mth.sin(t*.07F+own);
        eyeRight.yRot+=.23F*Mth.sin(t*.06F+own+1.7F);
        antennaLeft.visible=antennaRight.visible=hide<.55F;
        antennaLeft.yRot+=out*.36F*Mth.sin(t*.23F+own);
        antennaRight.yRot+=-out*.32F*Mth.sin(t*.20F+own+1.1F);
        antennaLeft.xRot+=out*.17F*Mth.sin(t*.31F+own+.6F);
        antennaRight.xRot+=out*.15F*Mth.sin(t*.29F+own+2.6F);

        // ---- THE CLAWS ----
        // Reaching: both go forward and into the aperture of the shell it is measuring, the big one leading.
        armBig.yRot+=out*(-.58F*reach+.11F*Mth.sin(t*.13F+own));
        armBig.zRot+=-out*.24F*reach+speed*.11F*Mth.sin(gait*Mth.TWO_PI+.7F);
        armBig.xRot+=-.32F*reach;
        handBig.yRot+=out*.42F*reach;
        armSmall.yRot+=-out*.48F*reach+.09F*Mth.sin(t*.10F+own+2.4F);
        armSmall.zRot+=out*.15F*reach-speed*.10F*Mth.sin(gait*Mth.TWO_PI+.7F);
        handSmall.yRot+=-out*.37F*reach;
        // THE DOOR. Withdrawn, the big chela swings flat across the aperture and holds there, trembling a little as the
        // animal braces it: a sealed hermit crab is a shell with a claw for a lid, and it is the only part still outside.
        float braced=hide*.035F*MobAnimations.tremble(t,1.4F);
        armBig.yRot+=hide*1.30F;armBig.zRot+=hide*-.88F+braced;armBig.xRot+=hide*.44F;
        handBig.yRot+=hide*-1.14F;handBig.zRot+=hide*.58F+braced*1.5F;
        armSmall.yRot+=hide*1.00F;armSmall.zRot+=hide*.52F;
        // The finger gapes while it works and clamps shut when it seals.
        dactylBig.xRot+=-out*(.17F+.32F*reach+.11F*Mth.sin(t*.27F+own));

        // ---- THE LEGS ----
        // Diagonal opposition -- front right with back left -- on stance and lift, so a planted foot turns at exactly the
        // rate the body travels and the foot counter-rotates by what its leg turned. That pair is the whole of what keeps
        // a leg on the sand instead of skating over it.
        for(int s=0;s<2;s++) for(int i=0;i<LEGS;i++) {
            float side=s==0?1:-1;
            var leg=legs[s][i];var toe=feet[s][i];
            int index=i*2+s;
            float stand=Gait.toGround(crab.y,side*2,.7F,Mth.lerp(i,-2.2F,.1F),crab.xRot,crab.zRot,0);
            Gait.path(foot,WALK.phase(pos,index,4),WALK.duty(),WALK.reach()*drive,stand,CLEAR*drive);
            float along=foot.back,lifted=foot.clearance;
            // THE HINGE PUTS THE FOOT ON THE SAND, in the vertical plane the limb lies in -- the same two-link solve
            // the shore crab uses, with the solver's axes turned a quarter turn, so what it calls "down" is the crab's
            // OUTWARD and what it calls "back" is the crab's downward.
            // AND THE YAW WALKS IT, and the yaw and the hinge have to be solved TOGETHER or neither is right. A foot
            // that must stand OUT to the side and ALONG the body by some amount is at a radius of the hypotenuse of
            // the two, at the arctangent between them -- so the hinge is asked for that radius and not for the
            // sideways distance alone. Using the arcsine and the plain sideways distance, as the first pass did,
            // leaves the foot's radius short by OUT x (1 - cos) at the ends of every step: the foot drifts IN towards
            // the animal as the leg swings past it, which is a skate, and the check pass read it as one.
            // AND THE LEVER IS SHORTER THAN THE RADIUS, because of the order the game multiplies its rotations in.
            // A part's pose is Rz.Ry.Rx, so the YAW is applied INSIDE the hinge rather than to the limb the hinge has
            // already posed: what it swings is the chain's own vector, whose horizontal part is shorter than the
            // distance out to the foot by however much the limb is dropping. The shortfall is a clean gain -- the
            // check pass measured the foot travelling at a dead constant rate, just seventy-seven per cent of the
            // ground -- so it is a constant, and it is calibrated against that measurement rather than guessed.
            float span=(OUT+ModelShapes.jitter(i,s)*.3F);
            along*=LEVER;
            along-=Gait.carriedBack(.7F+stand,Mth.lerp(i,-2.2F,.1F),crab.xRot);
            float swing=(float)Math.atan2(along,span);
            foot.back=foot.down;foot.down=Mth.sqrt(span*span+along*along);
            Gait.solve(foot,UPPER,LOWER,true);
            leg.yRot+=-side*swing+side*(.06F*Mth.sin(t*.09F+ModelShapes.jitter(i,s)*3)*(1-speed));
            leg.zRot=side*(foot.upper+hide*1.15F+.05F*breath);
            leg.xRot+=-.10F*reach;
            toe.zRot=side*(foot.lower-hide*.95F+.05F*Mth.sin(t*.12F+i*2.3F+ModelShapes.jitter(i,s+4)*3));
            // The foot itself stays pointing the way it was put down, so it does not pivot on the sand as the leg
            // swings over it; through the swing it turns with the leg, which is what it is doing in the air.
            toe.yRot+=side*swing*(1-lifted/Math.max(.1F,CLEAR));
            // Drawn right in and shortened when it hides, so they read as gone rather than as folded outside.
            leg.xScale=leg.yScale=leg.zScale=1-hide*.5F;
        }
    }
}
