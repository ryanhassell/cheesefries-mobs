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

/** R298, R334. The musk ox.
 *
 *  THE SILHOUETTE FIRST, because R334 says so and because this animal is nothing but silhouette. Three things make a
 *  musk ox at thirty-two pixels and the model is built to them before any skin exists:
 *
 *  <ol>
 *  <li>THE HUMP IS AT THE FRONT. The highest point of the animal is over its shoulders and it falls away to the rump,
 *      which is what tells a musk ox from a cow from across a valley. The body is a
 *      {@link ModelShapes#run} of three sections that begins tall and narrow, swells, and drops -- a profile, not a
 *      stack of equal boxes.</li>
 *  <li>THE SKIRT REACHES THE GROUND. R298 asks for "shaggy fur as flat planes", and the reason it is planes rather
 *      than a fatter body is that the fur is what the LEGS ARE HIDDEN BY: eight planes hang off the flanks to within a
 *      unit of the ground, so the animal reads as a block on stubby posts and not as a cow with long hair. They are
 *      placed by {@link ModelShapes#pairedLimbs}, so no two of the eight hang at the same angle or the same length.</li>
 *  <li>THE HEAD IS BELOW THE SHOULDER. It is carried low and forward on a short thick neck, and the boss and horns sit
 *      on the front of it. An animal with its head up is a cow; the head has to be under the line of the back.</li>
 *  </ol>
 *
 *  THE HORNS ARE CURVED BOXES, which is R298's own phrase. Each is a {@link ModelShapes#chain} of three links with a
 *  rest bend in every one, so the horn comes off the boss sideways, drops beside the face and hooks up and out -- a
 *  curve built out of boxes rather than one box pretending. The two are given different bends, because nothing on this
 *  model is left square to its own midline: the legs stand at different stations, the skirt planes hang at eight
 *  different angles, the ears sit at different heights and the horns are not a matched pair. */
public final class MuskOxModel extends EntityModel<MuskOxRenderState> {
    /** Links in one horn: three, which is the fewest that makes a curve rather than a bend. */
    public static final int HORN=3;
    /** Planes of fur down each flank. */
    public static final int SKIRT=4;
    /** THE TWO GAITS. A musk ox PLODS, and a plod is a thing with a definition: four separate beats in lateral
     *  sequence, three feet on the ground at every moment, and a stride no longer than the short legs under all that
     *  hair can honestly reach. That is the gait it grazes and rings and drifts in, and it is the one a player watches
     *  for minutes at a time.
     *
     *  It also has to be able to move, and it cannot plod at the speed its own movement attribute carries it: eleven
     *  units a cycle at full pace would be nearly six strides a second, which is a blur and not a heavy animal. So the
     *  second gait is a HEAVY TROT -- diagonal pairs, a shorter duty, half again the stride -- and the animal changes
     *  up into it as it gets going, exactly as the real one does. Two gaits, not one cycle at two rates.
     *
     *  Both are declared as the GROUND THEY COVER in one cycle, in model units; {@link Gait} turns that into the walk
     *  position divisor and into the distance a planted hoof has to travel, and the feet cannot then skate. */
    public static final Gait.Cycle PLOD=new Gait.Cycle(Gait.Pattern.WALK,Gait.PLOD_DUTY,11),
            HEAVY=new Gait.Cycle(Gait.Pattern.TROT,.46F,18);
    /** The walk-position divisor at its cruising gait, for the studio. The model asks the gait it is actually in. */
    public static final float STRIDE=18/Gait.UNITS_PER_POS;
    /** THE LEG. Hip to knee, knee to ankle, and the hoof under the ankle.
     *
     *  The hip was at 5.4 and the animal's four hooves were consequently FIVE AND A HALF TEXELS INSIDE THE BLOCK it
     *  was standing on -- the check pass measures it, and nothing else would have, because the skirt hangs to the
     *  ground and hides the whole leg and a large render frames the model and leaves the collision box out of the
     *  picture. The legs are thirteen units long and the belly is nine off the ground, so the only fix that keeps the
     *  silhouette is to hang them from HIGHER UP INSIDE THE BARREL: the thigh is now buried, the knee sits just inside
     *  the belly, and what shows below the hair is the short stout shank a musk ox actually walks on. */
    static final float HIP_Y=2.2F,UPPER=4.6F,LOWER=6.6F,HOOF=2F;
    /** How high the body rides, and how far a hoof lifts clear through a swing -- barely, because a plodding animal
     *  scuffs the ground rather than picking its feet up. */
    static final float STAND_Y=10F,CLEAR=1.9F;
    /** Where the four hips are, counted fore-right, fore-left, hind-right, hind-left. */
    static final float[] LEG_X={4.6F,-4.9F,5.0F,-4.5F},LEG_Z={-9.4F,-9.9F,8.8F,9.4F};

    private final Gait.Foot foot=new Gait.Foot();

    /** How far the head drops between standing and the ring. A ringing musk ox does not just stop -- it puts its head
     *  DOWN, which is what turns a row of standing animals into a wall of horns. */
    /** ...and how far it drops to graze. GRAZE was 1.16 and the two hinges together carried the head PAST vertical --
     *  a hundred and five degrees, so the muzzle drove back into the animal's own chest curtain and the whole head
     *  disappeared inside it. A musk ox's neck is short and its head is already low; .85 puts the nose on the ground
     *  in FRONT of the brisket, which is where it has to be to be eating anything. */
    static final float RING_HEAD=.30F,GRAZE_HEAD=.70F;

    private final ModelPart body,neck,head,muzzle,boss,tail;
    private final ModelPart[][] horns=new ModelPart[2][HORN];
    private final ModelPart[][] skirt=new ModelPart[2][SKIRT];
    private final ModelPart[] ears=new ModelPart[2];
    private final ModelPart[] thighs=new ModelPart[4],shanks=new ModelPart[4],hooves=new ModelPart[4];
    private final ModelPart chestCurtain,rumpCurtain;

    public MuskOxModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        tail=body.getChild("tail");
        chestCurtain=body.getChild("chest_curtain");
        rumpCurtain=body.getChild("rump_curtain");
        neck=body.getChild("neck");
        head=neck.getChild("head");
        muzzle=head.getChild("muzzle");
        boss=head.getChild("boss");
        for(int s=0;s<2;s++) {
            var at=boss;
            for(int i=0;i<HORN;i++) {horns[s][i]=at.getChild((s==0?"horn_right":"horn_left")+i);at=horns[s][i];}
            for(int i=0;i<SKIRT;i++) skirt[s][i]=body.getChild((s==0?"skirt_right":"skirt_left")+i);
            ears[s]=head.getChild(s==0?"ear_right":"ear_left");
        }
        for(int leg=0;leg<4;leg++) {
            thighs[leg]=body.getChild("thigh"+leg);
            shanks[leg]=thighs[leg].getChild("shank");
            hooves[leg]=shanks[leg].getChild("hoof");
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE BODY, as a profile down its own length: a tall narrow shoulder that is the hump, a wider deeper barrel,
        // and a rump that narrows and DROPS (its `up` pushes it down the sheet), so the back line falls away to the
        // tail. The first build made the three sections the same height and the animal read as a hay bale.
        var body=root.addOrReplaceChild("body",ModelShapes.run(ModelShapes.Axis.Z,-13,
                        new ModelShapes.Section(0,0,-6,16,18,0,-2.2F),
                        new ModelShapes.Section(48,0,4,17,15,.5F,.9F),
                        new ModelShapes.Section(0,26,13,13,11,-.5F,2.9F)),
                PartPose.offset(0,10,0));
        body.addOrReplaceChild("tail",ModelShapes.plane(94,48,ModelShapes.Axis.X,0,-1,0,5,4),
                PartPose.offsetAndRotation(.6F,2.2F,12.6F,-.30F,.12F,0));

        // THE SKIRT. Eight planes of hanging fur, four a side, every one at its own fan, droop and bank because
        // pairedLimbs gives them one from the jitter sequence and an author cannot forget. They hang from the flank to
        // within a unit of the ground, which is where the legs go.
        ModelShapes.pairedLimbs(body,"skirt",SKIRT,8.8F,-3.4F,-9.5F,8.5F,
                .04F,-.03F,.12F,.07F,.45F,
                (side,index)->ModelShapes.plane(52+index*18,72,ModelShapes.Axis.X,0,0,-4,
                        15.5F-index*.8F,8));
        // The chest and the rump carry their own curtain, because a musk ox seen head on is a curtain of hair with two
        // horns over it and nothing else. Planes across the animal rather than along it, so they read from the front
        // where the flank planes vanish edge on.
        body.addOrReplaceChild("chest_curtain",
                ModelShapes.plane(42,48,ModelShapes.Axis.Z,-6,0,0,12,11),
                PartPose.offsetAndRotation(0,0.0F,-12.8F,.10F,0,.05F));
        body.addOrReplaceChild("rump_curtain",
                ModelShapes.plane(68,48,ModelShapes.Axis.Z,-6,0,0,12,9),
                PartPose.offsetAndRotation(.4F,1.0F,12.8F,-.08F,0,-.06F));

        // THE NECK is short, thick and angled DOWN: the head has to finish under the line of the back.
        var neck=body.addOrReplaceChild("neck",
                CubeListBuilder.create().texOffs(46,26).addBox(-5,-5,-6,10,10,6),
                PartPose.offsetAndRotation(0,-3.0F,-12.6F,.38F,0,0));
        var head=neck.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(80,26).addBox(-4.5F,-4.5F,-7,9,9,8),
                PartPose.offsetAndRotation(0,1.5F,-5.4F,.16F,0,.03F));
        head.addOrReplaceChild("muzzle",
                CubeListBuilder.create().texOffs(18,48).addBox(-3,-3,-5,6,6,5),
                PartPose.offsetAndRotation(0,1.7F,-6.8F,.10F,-.04F,0));
        // THE BOSS: the horn bases meeting across the brow in one pale helmet, which is the mark on this animal a
        // player sees first and the thing a pair of separate horns loses entirely.
        var boss=head.addOrReplaceChild("boss",
                CubeListBuilder.create().texOffs(18,60).addBox(-5,-2.5F,-3,10,5,6),
                PartPose.offsetAndRotation(0,-3.6F,-4.8F,-.12F,0,0));
        horn(boss,0,.10F,-.09F);
        horn(boss,1,.04F,.12F);
        head.addOrReplaceChild("ear_right",ModelShapes.plane(104,48,ModelShapes.Axis.Y,0,0,-2,4,4),
                PartPose.offsetAndRotation(4.4F,-1.6F,-1.6F,.10F,-.42F,-.55F));
        head.addOrReplaceChild("ear_left",ModelShapes.plane(104,54,ModelShapes.Axis.Y,-4,0,-2,4,4),
                PartPose.offsetAndRotation(-4.4F,-1.1F,-2.2F,-.06F,.38F,.61F));
        // THE EYES ARE PAINTED on the skull (see tools/author-herd-skins.py): reported from play, "musk ox is good needs
        // more apparent eys", and then, of a first fix that stood them proud as beads, "the eyes should be a texture on
        // the head". They sit under the boss's rim, forward under the horn's drop and low enough to clear its hook.

        // THE LEGS. Short, thick, and set at four different stations, because an animal whose four feet are at two x
        // values and two z values stands like a table. Counted front-right, front-left, back-right, back-left.
        leg(body,0,0,-.06F);
        leg(body,1,22,.05F);
        leg(body,2,44,.04F);
        leg(body,3,66,-.07F);
        return LayerDefinition.create(mesh,128,128);
    }

    /** ONE HORN, and the shape is the whole of why {@link ModelShapes#curve} exists.
     *
     *  A musk ox's horn does three different things in three hand-spans: it comes OUT across the top of the skull as
     *  part of the boss, it drops DOWN hard beside the cheek, and then it hooks UP and a little forward, finishing
     *  about level with the eye and well outside the face. That is three different bends, not one repeated, and the
     *  first build used {@link ModelShapes#chain} -- one rest bend down every link -- and produced three boxes leaning
     *  further and further outward, which is a longhorn steer. From the front, which is the angle the ring is seen
     *  from and therefore the angle that matters most on this animal, it read as two spikes and the animal read as a
     *  wall of hair with antennae.
     *
     *  The two sides are given different drops and different hooks. They are horn, not machinery. */
    private static void horn(PartDefinition boss,int side,float drop,float hook) {
        float sign=side==0?1:-1;
        ModelShapes.curve(boss,side==0?"horn_right":"horn_left",side==0?106:0,side==0?0:48,
                sign*4.2F,-.6F,-1.4F,5F,5F,.76F,
                // OUT across the skull, all but square to the animal. A link's box runs along its own +z, so this
                // first yaw is what points the whole horn sideways and every bend after it is read in that frame.
                new ModelShapes.Bend(3.5F,.06F,sign*(Mth.HALF_PI-.26F),0),
                // DOWN beside the cheek, the hard turn -- and this is ABOUT X, not about z. Model y runs DOWNWARD, so
                // a negative pitch drops the link and a positive one lifts it. The first build bent this link about z
                // instead, which is a ROLL about the horn's own length: it spun the box without moving the tip an
                // inch, and both horns went up and out at forty-five degrees like a pair of raised arms.
                new ModelShapes.Bend(4.5F,-(1.02F+drop),sign*.12F,0),
                // UP and a shade further out: the hook, which finishes about level with the eye and is the thing a
                // player recognises from directly in front -- which is the angle the ring is watched from.
                new ModelShapes.Bend(3.5F,1.16F+hook,sign*.34F,0));
    }
    /** One leg at its own station, left STRAIGHT at rest: the legs are solved from where their feet must be every
     *  frame now, so a rest bend here would be added on top of a solution that has already accounted for it. The
     *  {@code lean} survives only as the sideways splay and yaw that stop the four being four copies. */
    private static void leg(PartDefinition body,int index,int u,float lean) {
        var thigh=body.addOrReplaceChild("thigh"+index,
                CubeListBuilder.create().texOffs(u,96).addBox(-2.5F,0,-2.5F,5,5,5),
                PartPose.offsetAndRotation(LEG_X[index],HIP_Y,LEG_Z[index],0,lean*.5F,lean*.6F));
        var shank=thigh.addOrReplaceChild("shank",
                CubeListBuilder.create().texOffs(u,107).addBox(-2,0,-2,4,7,4),
                PartPose.offsetAndRotation(0,UPPER,0,0,0,0));
        shank.addOrReplaceChild("hoof",
                CubeListBuilder.create().texOffs(u,119).addBox(-2.2F,0,-2.6F,4,2,5),
                PartPose.offsetAndRotation(0,LOWER,0,0,0,lean*.8F));
    }

    @Override public void setupAnim(MuskOxRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float ring=Mth.clamp(state.ring,0,1),graze=Mth.clamp(state.graze,0,1),charge=Mth.clamp(state.charge,0,1);
        float speed=Math.min(1,state.walkAnimationSpeed);
        float still=(1-speed)*(1-charge);
        // WHICH GAIT: the plod up to half pace, the heavy trot above it, and the charge always in the trot. The blend
        // moves the pattern, the duty and the stride together, so changing up lengthens the stride rather than
        // spinning the same one faster.
        float up=Math.max(charge,Mth.clamp((speed-.40F)/.34F,0,1));
        var cycle=Gait.Cycle.between(up,PLOD,HEAVY);
        float pos=state.walkAnimationPos;
        // A RINGED OX DOES NOT MOVE ITS FEET. R298's ring is held, and a ring whose animals shuffle reads as a crowd,
        // so the ring scales the whole gait away and the legs settle onto their stations.
        float drive=Math.max(Gait.settle(speed),charge)*(1-ring*.97F);
        float sink=Gait.sink(cycle,pos,4,UPPER+LOWER)*drive;
        float lean=Gait.roll(cycle,pos,4)*drive;
        float nose=Gait.pitch(cycle,pos,4,UPPER+LOWER)*drive;
        float gait=pos/cycle.stride();
        // IDLE IS NOT OPTIONAL. A musk ox at rest is a very still animal, so what it has is a slow deep breath through
        // a big chest, an ear, a tail, and a weight shift that is never on the beat -- and the SKIRT, which keeps
        // moving after everything else has stopped, because hair does.
        float breath=MobAnimations.breathe(t,.042F,own);

        // ---- THE BODY ----
        // The heave of a heavy animal is READ OFF the feet rather than keyed: with three of the four down at every
        // moment of a plod, the back rises and falls four times a stride by a little, and rolls from side to side by
        // rather more, which is what a ton of animal on short legs actually does.
        body.y=STAND_Y+.35F*breath+sink*1.0F-.10F*charge+.20F*ring;
        // Ringing, the whole animal squares up and drops its front; charging, it pitches forward off its hocks. The
        // charge's pitch is kept to a sixth of a radian: a body pitching about its middle carries its feet fore and
        // aft by the whole depth of the leg, and more than this asks them for reach they have not got.
        body.xRot=.055F*breath+nose*.05F+.06F*ring+.07F*charge-.05F*graze;
        body.zRot=lean*.075F+still*.012F*Mth.sin(t*.023F+own*1.7F);
        body.yRot=still*.030F*Mth.sin(t*.019F+own*2.3F)+lean*.025F;
        // The chest swells rather than the whole animal scaling: a leaf part, so nothing cascades.
        body.zScale=1+.012F*breath;
        tail.xRot+=-.30F+.22F*Mth.sin(t*.10F+own)*(1-ring*.6F)+.35F*ring;
        tail.zRot+=.16F*Mth.sin(t*.073F+own*1.4F);

        // ---- THE SKIRT: the thing that makes the animal shaggy ----
        for(int s=0;s<2;s++) for(int i=0;i<SKIRT;i++) {
            float side=s==0?1:-1;
            // Every plane reads the body's own curve a BEAT LATE, and later the further back it hangs: that lag is the
            // whole difference between hair carried by an animal and hair welded to one. The first build drove them
            // off the same tick as the body and the skirt read as a painted flank.
            float late=MobAnimations.lag(t,2.5F+i*1.7F);
            float sway=MobAnimations.breathe(late,.042F,own+s*1.9F);
            // Heavy hair, not cloth: the first walk swung these at a quarter radian and eight planes flapped like a
            // coat on a line. A musk ox's skirt SWAYS; the animal under it is what moves.
            float swing=speed*.15F*Mth.sin((gait-i*.13F-s*.08F)*Mth.TWO_PI);
            // Under a charge the skirt is thrown back; in the ring it hangs dead, which is what makes a ring read as
            // held rather than as frightened.
            // The skirt hangs by gravity too: most of the body's pitch comes back out of it, which is why a CHARGING
            // ox's hair is thrown back off a pitched barrel instead of being driven through the sand in front of it.
            skirt[s][i].xRot+=swing+still*.018F*sway-charge*.42F-body.xRot*.85F;
            skirt[s][i].zRot+=side*(.05F*sway+speed*.065F*Mth.cos((gait-i*.17F)*Mth.TWO_PI))*(1-ring*.7F);
            skirt[s][i].yRot+=side*.05F*Mth.sin(late*.031F+i*1.1F)*(1-ring*.8F);
        }
        // HAIR HANGS BY GRAVITY, so the curtains take most of the body's own pitch back out of themselves rather than
        // swinging with the barrel: a chest curtain welded to a charging animal's pitch goes straight into the ground.
        chestCurtain.xRot+=.10F*breath*.4F+drive*.16F*Mth.sin(gait*Mth.TWO_PI-1.0F)-charge*.30F-body.xRot*.8F;
        chestCurtain.zRot+=.07F*Mth.sin(MobAnimations.lag(t,3F)*.04F+own);
        rumpCurtain.xRot+=-.06F*breath*.4F+drive*.13F*Mth.sin((gait-.25F)*Mth.TWO_PI)-body.xRot*.8F;
        rumpCurtain.zRot+=-.06F*Mth.sin(MobAnimations.lag(t,4.5F)*.035F+own*1.3F);

        // ---- THE NECK, THE HEAD AND THE HORNS ----
        // THE RING IS A HEAD-DROP. Standing, grazing and ringing are three depths of one movement, and the horns come
        // with the head because they are on it.
        float down=graze*GRAZE_HEAD+ring*RING_HEAD+charge*.10F;
        // THE HEAD SWINGS LOW WITH EACH STEP, and on a plodding animal that swing IS the gait seen from a distance --
        // an ox's head is a counterweight and it nods once per beat of the forehand. It is a beat behind the step and
        // it is big: a fifth of a radian, against the reindeer's twentieth, because this animal is carrying its head
        // out in front of a very heavy body and using it to do so. What it does NOT do is ride on the spine, so most
        // of the body's own pitch is taken back out at the neck first.
        neck.xRot=.42F+down*.62F+.035F*breath+Gait.level(body.xRot,.55F)
                +drive*.14F*Mth.sin((gait-.22F)*Mth.TWO_PI)*(1-ring*.9F)*(1-graze*.7F);
        neck.yRot=still*(1-ring)*.10F*Mth.sin(t*.017F+own*1.1F)+ring*.05F*MobAnimations.tremble(t,.32F);
        neck.zRot=still*.03F*Mth.cos(t*.021F+own);
        // RINGING AND CHARGING, THE NECK GOES DOWN AND THE SKULL COMES BACK UP. That is what a horned animal actually
        // does with its head -- the neck drops so the boss leads, and the face stays level so the horns point FORWARD
        // at the thing in front of it rather than at the ground. It is also the only version that keeps the muzzle out
        // of the block the animal is standing in: dropping neck and skull together put the nose two and a half texels
        // under the floor of its own collision box, which the check pass measures and no side view would show.
        head.xRot=.16F+down*.46F-graze*.06F-ring*.52F-charge*.46F+.02F*breath
                // Held nerve: a ringing animal is not still, it trembles. Small and fast on top of a held pose.
                +ring*.035F*MobAnimations.tremble(t,.55F);
        head.yRot=still*(1-ring)*.16F*Mth.sin(t*.0135F+own*2.7F)+ring*.07F*MobAnimations.tremble(t,.41F);
        head.zRot=.03F+still*.05F*Mth.sin(t*.0165F+own*1.9F)-ring*.04F;
        // The muzzle works while it grazes, and blows while it rings.
        muzzle.xRot=.10F+graze*.16F*Mth.sin(t*.42F)+ring*.05F*Mth.sin(t*.22F);
        boss.xRot=-.12F+charge*.10F;
        boss.zRot=ring*.02F*MobAnimations.tremble(t,.7F);
        for(int s=0;s<2;s++) for(int i=0;i<HORN;i++) {
            // The horn is bone and does not bend, so it moves only as its parent does -- but the link angles are given
            // a breath of their own so the check pass sees a part that moves and a player sees a rack that is not
            // welded stiff. The lower links follow the upper ones a beat late, which is the chain's own point.
            float late=MobAnimations.lag(t,1.6F*i);
            horns[s][i].zRot+=(s==0?1:-1)*.012F*MobAnimations.breathe(late,.042F,own)
                    +charge*.03F*(i+1)*(s==0?1:-1);
        }
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            // An ear, which R334 lists as one of the four things a resting animal must have. They flick on their own
            // clocks, never together.
            ears[s].yRot+=side*.28F*Mth.sin(t*(.09F+s*.021F)+own*(1+s))*(1-ring*.5F);
            ears[s].zRot+=side*(ring*.34F+.10F*Mth.sin(t*(.13F+s*.03F)+own*1.6F+s*2.2F));
        }

        // ---- THE LEGS, SOLVED FROM WHERE THE FEET MUST BE ----
        for(int leg=0;leg<4;leg++) {
            float stand=Gait.toGround(body.y,LEG_X[leg],HIP_Y,LEG_Z[leg],body.xRot,body.zRot,HOOF);
            Gait.path(foot,cycle.phase(pos,leg,4),cycle.duty(),cycle.reach()*drive,stand,CLEAR*drive);
            // RINGING, the animal squares up: the fore feet go forward under the shoulders and the hind ones brace
            // back, which is a stance and not a step, and is why the gait had to be scaled away first.
            foot.back+=(leg<2?-.6F:1.4F)+ring*(leg<2?-1.6F:1.8F)
                    -Gait.carriedBack(HIP_Y+stand+HOOF,LEG_Z[leg],body.xRot);
            Gait.solve(foot,UPPER,LOWER,false);
            thighs[leg].xRot+=foot.upper;
            shanks[leg].xRot+=foot.lower;
            hooves[leg].xRot+=foot.ankle-body.xRot-foot.clearance*.12F;
            hooves[leg].zRot-=body.zRot;
            thighs[leg].zRot+=Gait.againstRoll(body.zRot,HIP_Y,UPPER+LOWER);
            thighs[leg].yRot+=(leg%2==0?1:-1)*(.03F+.05F*foot.clearance/Math.max(.1F,CLEAR));
            // The weight shift, off the beat and different on every leg: nearly the only thing a standing musk ox
            // does, and without it the animal is furniture.
            float shift=still*.030F*Mth.sin(t*.0125F+own*3.1F+leg*1.9F);
            thighs[leg].xRot+=shift;shanks[leg].xRot-=shift*1.3F;
        }
    }
}
