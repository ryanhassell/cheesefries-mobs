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

/** R300, R334. The reindeer.
 *
 *  THE ANTLERS ARE TWO FLAT PLANES, and that is the requirement's own instruction: "antlers as two flat planes, WHICH
 *  READ AT MINECRAFT'S SCALE WHERE A BUILT ANTLER DOES NOT". It is worth writing down why, because the instinct is to
 *  build one out of boxes and the instinct is wrong. A real rack is a dozen tines an inch or two thick. At sixteen
 *  texels to a block the thinnest box that exists is already six centimetres across, so a built antler is either a set
 *  of scaffolding poles or a shape so simplified it reads as two sticks. A PLANE WITH THE RACK PAINTED INTO ITS ALPHA
 *  has no such floor: the tines can be one texel wide, the shape can branch as often as it likes, and the studio and
 *  the game both cut the transparent texels away, so the silhouette that comes out is a real antler and not a
 *  suggestion of one.
 *
 *  A plane has one weakness -- it vanishes edge on -- and the answer here is the same as the crab's legs: BANK IT. The
 *  two planes are swung out, raked back and rolled, at different angles from each other, so from the front they show
 *  their faces, from the side they show their sweep, and from above they make a V. Held flat in the sagittal plane
 *  they disappeared completely from dead ahead, which is the angle a player meets an animal from.
 *
 *  Everything else is built to be the musk ox's opposite, because the two share their country and must not share a
 *  silhouette: LONG LEGS with daylight under the belly where the musk ox has a skirt to the ground, a level back where
 *  the musk ox has a hump, and the head carried out on a heavy ruffed neck rather than tucked under the shoulder. */
public final class ReindeerModel extends EntityModel<ReindeerRenderState> {
    /** THE THREE GAITS, and they are three gaits and not one cycle at three rates -- which is the whole of what R334
     *  was strengthened to say. Each is declared as the GROUND IT COVERS in one cycle, in model units, so
     *  {@link Gait} can lock the legs to the distance travelled and the feet cannot skate: see that class for why four
     *  model units is one of the game's walk-position units and why a foot only has to reach {@code ground x duty}.
     *
     *  <ul>
     *  <li>WALK, four beats, twelve units a cycle: a lateral-sequence walk with three feet down at any moment. What it
     *      does picking about a crater field.</li>
     *  <li>TROT, two beats, eighteen units: DIAGONAL PAIRS, which is the reindeer's own gait and the one it covers a
     *      migration route at. The body is handed from one diagonal to the other, so it rises and falls twice a stride
     *      -- the light bouncing back this animal is recognised by -- and hardly rolls at all.</li>
     *  <li>GALLOP, four beats gathered into two couplets with flight between them, twenty-six units: a third of the
     *      cycle has a given foot down, which is precisely how an animal covers a stride longer than its legs.</li>
     *  </ul>
     *
     *  The first build ran ONE cycle at three rates with {@code STRIDE = TWO_PI}, which asked the legs to carry the
     *  animal twenty-five units a cycle while the feet moved six. Four fifths of the walk was skate. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,11),
            TROT=new Gait.Cycle(Gait.Pattern.TROT,Gait.TROT_DUTY,16),
            GALLOP=new Gait.Cycle(Gait.Pattern.GALLOP,Gait.GALLOP_DUTY,22);
    /** The walk-position divisor at the animal's own cruising gait, for the studio and for anything that has to guess.
     *  The model itself never uses it: it asks the gait it is actually in. */
    public static final float STRIDE=16/Gait.UNITS_PER_POS;
    /** THE LEG, as three lengths. The hip-to-knee and knee-to-ankle are what {@link Gait#solve} bends; the hoof is how
     *  far under the ankle the sole is, so the foot is planted on the floor and not on the fetlock. The two links are
     *  lengthened a little over the boxes drawn on them -- a joint sits INSIDE the limb above it, which is what a joint
     *  is -- because a leg with no slack cannot reach fore and aft without its foot falling short of the ground. */
    static final float HIP_Y=4.2F,UPPER=5.0F,LOWER=6.0F,HOOF=2F;
    /** How high the body rides at rest. Chosen so the standing leg reaches ten of a possible eleven: dead straight is
     *  the singularity of the leg's own IK and pops through it, and a deer standing with locked knees is a sawhorse.
     *  The one unit of slack is also what lets a hind foot stand behind its hip, which is the whole of a deer's
     *  hindquarter, and what keeps the hoof on the floor at the ends of a stride. */
    static final float STAND_Y=7.8F;
    /** How far a hoof lifts clear of the ground through the swing. */
    static final float CLEAR=2.6F;
    /** How far the head goes down to dig, and how far up it goes to stand alert. */
    static final float DIG_HEAD=1.28F,ALERT_HEAD=-.42F;
    /** Where the four hips are, so the legs can be told how far the ground is from each of them once the body has
     *  breathed, sunk, pitched and rolled. Counted fore-right, fore-left, hind-right, hind-left. */
    static final float[] LEG_X={3.6F,-3.9F,4.0F,-3.6F},LEG_Z={-7.6F,-8.1F,8.2F,8.8F};

    private final Gait.Foot foot=new Gait.Foot();

    private final ModelPart body,neck,head,muzzle,tail;
    private final ModelPart[] antlers=new ModelPart[2],ears=new ModelPart[2],ruff=new ModelPart[2];
    private final ModelPart[] thighs=new ModelPart[4],shanks=new ModelPart[4],hooves=new ModelPart[4];

    public ReindeerModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        tail=body.getChild("tail");
        neck=body.getChild("neck");
        head=neck.getChild("head");
        muzzle=head.getChild("muzzle");
        for(int s=0;s<2;s++) {
            antlers[s]=head.getChild(s==0?"antler_right":"antler_left");
            ears[s]=head.getChild(s==0?"ear_right":"ear_left");
            ruff[s]=neck.getChild(s==0?"ruff_right":"ruff_left");
        }
        for(int leg=0;leg<4;leg++) {
            thighs[leg]=body.getChild("thigh"+leg);
            shanks[leg]=thighs[leg].getChild("shank");
            hooves[leg]=shanks[leg].getChild("hoof");
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE BODY: a deep chest at the front, a barrel, and a rump that narrows -- a deer's profile, which is
        // deepest just behind the shoulder and not at the hip. Carried LEVEL and high off the ground.
        var body=root.addOrReplaceChild("body",ModelShapes.run(ModelShapes.Axis.Z,-11,
                        new ModelShapes.Section(0,0,-3,11,12,0,-.4F),
                        new ModelShapes.Section(40,0,4,12,12,.4F,.5F),
                        new ModelShapes.Section(80,0,11,11,11,-.3F,.7F)),
                PartPose.offset(0,7.4F,0));
        body.addOrReplaceChild("tail",ModelShapes.plane(104,22,ModelShapes.Axis.X,0,-1,0,4,4),
                PartPose.offsetAndRotation(.5F,-2.0F,10.6F,-.55F,.14F,0));

        // THE NECK is heavy and goes UP and FORWARD -- a reindeer's neck is thick and its head finishes well clear of
        // its shoulder, which is the line that makes it a deer and not a pony.
        var neck=body.addOrReplaceChild("neck",ModelShapes.run(ModelShapes.Axis.Z,-9,
                        new ModelShapes.Section(0,22,-4,8,9,0,0),
                        new ModelShapes.Section(28,22,0,7,8,0,-.4F)),
                PartPose.offsetAndRotation(0,-2.2F,-8.6F,-.62F,0,0));
        // THE RUFF, the pale mane a reindeer carries under its neck, as two planes hanging either side of it. Planes
        // because it is hair, and two because one down the midline vanishes from the front.
        // Small, and hung UNDER THE THROAT. The first build made them ten deep and seven tall and hung them off the
        // top of the neck: from every side they read as a pair of pale saddlebags over the shoulder, which is a pack
        // pony and not a deer. A ruff is a fringe under the jaw and along the underside of the neck, and it has to be
        // small enough that the neck is still a neck.
        neck.addOrReplaceChild("ruff_right",ModelShapes.plane(0,42,ModelShapes.Axis.X,0,0,-8,5,8),
                PartPose.offsetAndRotation(2.3F,3.8F,-2.6F,.14F,-.05F,-.16F));
        neck.addOrReplaceChild("ruff_left",ModelShapes.plane(22,42,ModelShapes.Axis.X,0,0,-8,4,8),
                PartPose.offsetAndRotation(-2.5F,3.5F,-2.2F,-.08F,.06F,.19F));

        var head=neck.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(52,22).addBox(-3.5F,-3.5F,-6,7,7,7),
                PartPose.offsetAndRotation(0,-.4F,-8.0F,.58F,0,.02F));
        head.addOrReplaceChild("muzzle",
                CubeListBuilder.create().texOffs(82,22).addBox(-2.5F,-1.5F,-5,5,5,5),
                PartPose.offsetAndRotation(0,1.4F,-5.4F,.14F,-.05F,0));
        head.addOrReplaceChild("ear_right",ModelShapes.plane(104,32,ModelShapes.Axis.Y,0,0,-2,4,4),
                PartPose.offsetAndRotation(3.4F,-2.2F,-1.0F,.06F,-.50F,-.70F));
        head.addOrReplaceChild("ear_left",ModelShapes.plane(104,38,ModelShapes.Axis.Y,-4,0,-2,4,4),
                PartPose.offsetAndRotation(-3.4F,-1.7F,-1.5F,-.10F,.44F,.76F));
        // THE EYES ARE PAINTED on the skull (see tools/author-herd-skins.py), HIGH and FORWARD: reported from play,
        // "reindeer need eyes further up", and then, of a first fix that stood them proud as beads, "the eyes should be a
        // texture on the head".
        // THE RACK. One plane a side, the whole antler painted into it with the space between the tines left
        // transparent -- which is why it can branch at all. Swung out, raked back and rolled, and the two sides at
        // DIFFERENT angles, because a matched pair reads as a printed decal and a real rack never matches.
        // Raked back far enough to read as a rack from the front, and no further: the first build laid them back at
        // two thirds of a radian and swung them out nearly a quarter turn, and from DIRECTLY BESIDE the animal -- the
        // angle a player walking past a herd actually has -- the plane was so foreshortened that the whole rack was a
        // single beam. A plane's one weakness is that it vanishes edge on, and the answer is the crab's: bank it, and
        // do not spend all of its angle on one view.
        antler(head,0,-.30F,-.33F,-.24F);
        antler(head,1,-.23F,.38F,.29F);

        // THE LEGS: long, thin and set at four stations. Daylight under the belly is the whole difference between this
        // animal's silhouette and the musk ox's, so the leg is more than half the height of the body above it.
        leg(body,0,44,-.05F);
        leg(body,1,62,.06F);
        leg(body,2,80,.04F);
        leg(body,3,98,-.06F);
        return LayerDefinition.create(mesh,128,128);
    }

    private static void antler(PartDefinition head,int side,float rake,float swing,float roll) {
        float sign=side==0?1:-1;
        head.addOrReplaceChild(side==0?"antler_right":"antler_left",
                ModelShapes.plane(side==0?0:26,72,ModelShapes.Axis.X,0,-11,-4,12,12),
                PartPose.offsetAndRotation(sign*2.0F,-3.0F,-1.8F,rake,swing,roll));
    }
    /** One leg at its own station. The rest pose is left near straight and the ANIMATION bends it, because the legs
     *  are solved every frame now from where their feet have to be rather than swung off their rest angles: a rest
     *  bend baked in here would be added on top of a solution that has already accounted for it. The {@code lean} is
     *  kept only as the sideways splay and the yaw that stop the four legs being four copies. */
    private static void leg(PartDefinition body,int index,int u,float lean) {
        var thigh=body.addOrReplaceChild("thigh"+index,
                CubeListBuilder.create().texOffs(u,42).addBox(-2,0,-2,4,5,4),
                PartPose.offsetAndRotation(LEG_X[index],HIP_Y,LEG_Z[index],0,lean*.4F,lean*.5F));
        var shank=thigh.addOrReplaceChild("shank",
                CubeListBuilder.create().texOffs(u,52).addBox(-1.5F,0,-1.5F,3,6,3),
                PartPose.offsetAndRotation(0,UPPER,0,0,0,0));
        shank.addOrReplaceChild("hoof",
                CubeListBuilder.create().texOffs(u,62).addBox(-1.6F,0,-2,3,2,4),
                PartPose.offsetAndRotation(0,LOWER,0,0,0,lean*.6F));
    }

    @Override public void setupAnim(ReindeerRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float dig=Mth.clamp(state.dig,0,1),alert=Mth.clamp(state.alert,0,1),run=Mth.clamp(state.run,0,1);
        float speed=Math.min(1,state.walkAnimationSpeed);
        float still=(1-speed)*(1-run);
        float breath=MobAnimations.breathe(t,.058F,own)*(1-alert*.6F);

        // ---- WHICH GAIT. A walk under a third of full pace, a trot over two thirds of it, and the gallop only when
        // the animal is actually running. The blend moves the PATTERN, the DUTY and the STRIDE together, which is what
        // makes these three gaits rather than three speeds of one -- and it is the whole of R334's "walk and run are
        // different gaits, not the same cycle played faster".
        float up=Mth.clamp((speed-.34F)/.34F,0,1);
        var cycle=Gait.Cycle.between(run,Gait.Cycle.between(up,WALK,TROT),GALLOP);
        float pos=state.walkAnimationPos;
        // How much of the gait is SHOWN, which is not how fast it is going: see Gait.SETTLE. The stride is full length
        // at every speed above a crawl, because the game's own walk position already carries the speed.
        float drive=Math.max(Gait.settle(speed),run);

        // ---- THE BODY, WHICH IS TOLD WHAT TO DO BY THE LEGS ----
        // The rise and fall, the roll and the pitch are READ OFF the footfall pattern rather than keyed: a leg holding
        // the body up with its foot out in front carries it lower than one standing square, and the body rides at the
        // mean of what the feet that are down allow. That is why a trot bounces twice a stride and a gallop once, and
        // why the gallop's flight phase -- no foot down at all -- is automatically the highest the animal gets.
        float sink=Gait.sink(cycle,pos,4,UPPER+LOWER)*drive;
        float lean=Gait.roll(cycle,pos,4)*drive;
        float nose=Gait.pitch(cycle,pos,4,UPPER+LOWER)*drive;
        // Digging, the animal RISES a little onto its legs rather than settling onto them: it is reaching a forefoot
        // out and down to scrape, and the first pass of this had it sink instead, which drove the pawing hoof nearly
        // three texels through the floor of its own collision box -- the fault the check pass catches by arithmetic
        // and no render would have shown, since a large render frames the model and leaves the box out of the picture.
        body.y=STAND_Y+.22F*breath+sink-dig*1.25F;
        // THE PITCH IS KEPT SMALL, and that is not timidity. A body pitching about its own middle carries its feet
        // fore and aft by the whole depth of the leg -- sixteen units here -- so six degrees of back already asks the
        // legs for an extra unit and a half of reach at the ends of a stride. The first gallop pitched twelve degrees
        // and drove three of the four feet past what the legs could reach, which the solver answered the only way it
        // can, by straightening the leg and leaving the hoof short of the ground. A real deer's back does not pitch
        // twelve degrees at a gallop either.
        body.xRot=.035F*breath+nose*.06F+dig*.16F-alert*.05F;
        body.zRot=lean*.055F+still*.010F*Mth.sin(t*.026F+own*1.7F);
        body.yRot=still*.035F*Mth.sin(t*.021F+own*2.3F)+lean*.02F;
        body.zScale=1+.014F*breath;
        float gait=pos/cycle.stride();
        // The tail is up and flagging when it runs, which is the signal the rest of the herd is actually reading.
        tail.xRot+=-.55F+run*1.05F+.16F*Mth.sin(t*.13F+own)+speed*.20F*Mth.sin(gait*Mth.TWO_PI);
        tail.zRot+=.14F*Mth.sin(t*.09F+own*1.4F);

        // ---- THE NECK AND THE HEAD ----
        // One number from head-up-alert through standing to head-down-digging, as the heron's neck is one number from
        // roost to strike: three poses of one movement and not three animations.
        // A HEAD IS HELD LEVEL, not carried by the spine. Most of the body's own pitch is taken back out at the neck,
        // so the skull keeps its line while the animal rises and falls under it -- and what is left through of it is
        // the nod, which a trotting deer really does have and which reads as the head answering each step rather than
        // riding on it. Without the subtraction the whole head pumps with the barrel and the animal is a rocking horse.
        float nod=Gait.level(body.xRot,.62F);
        float down=dig*DIG_HEAD+alert*ALERT_HEAD;
        // The DIG gets its own term on the neck as well as its share of `down`. Without it the head pitched straight
        // down off a neck that was still nearly level, and the animal read as sniffing the air a foot over the snow
        // rather than with its nose in it -- which is the whole of what the crater behaviour looks like.
        neck.xRot=-.62F+down*.70F+dig*.55F+.04F*breath+nod
                // The neck's own swing, a beat behind the step rather than on it: a reindeer's head goes down as the
                // forefoot lands and comes back up as it leaves, and the lag is what makes it look carried.
                +drive*.07F*Mth.sin((gait-.18F)*Mth.TWO_PI)+run*.16F*Mth.sin(gait*Mth.TWO_PI-.6F);
        neck.yRot=still*(1-alert)*.11F*Mth.sin(t*.0175F+own*1.1F);
        neck.zRot=still*.035F*Mth.cos(t*.023F+own);
        head.xRot=.52F+down*.52F-alert*.10F+.025F*breath
                // DIGGING is a SWEEP, not a peck: the head goes down and then works side to side through the snow,
                // which is what actually clears a crater and is the part a player recognises.
                +dig*.09F*Mth.sin(t*.38F);
        head.yRot=dig*.42F*Mth.sin(t*.21F)
                +still*(1-alert)*.17F*Mth.sin(t*.0145F+own*2.7F)
                +alert*.05F*Mth.sin(t*.011F+own);
        head.zRot=.02F+dig*.16F*Mth.sin(t*.27F+.8F)+still*.05F*Mth.sin(t*.0165F+own*1.9F);
        muzzle.xRot=.14F+dig*.18F*Mth.sin(t*.46F)+still*.05F*Mth.sin(t*.07F+own);

        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            // Not every animal carries a full head, and a herd of identical racks reads as a row of copies.
            antlers[s].visible=state.antlered;
            // Bone: it moves with the head and no more, but it is given a breath of its own a beat behind the skull,
            // so the rack is carried rather than bolted on -- and so the check pass sees a part that moves.
            float late=MobAnimations.lag(t,2.2F+s);
            antlers[s].zRot+=side*(.02F*MobAnimations.breathe(late,.058F,own)+run*.05F*Mth.sin(gait*Mth.TWO_PI-.4F));
            antlers[s].xRot+=run*.06F*Mth.cos(gait*Mth.TWO_PI)+dig*.03F;
            // An ear on its own clock, which R334 lists as a thing a resting animal must have; forward and locked when
            // it is alert, which is how a player can tell it has seen him.
            ears[s].yRot+=side*(alert*-.30F+.30F*Mth.sin(t*(.10F+s*.023F)+own*(1+s))*(1-alert*.85F));
            ears[s].zRot+=side*(.12F*Mth.sin(t*(.14F+s*.031F)+own*1.6F+s*2.2F)*(1-alert*.8F)-alert*.18F);
            // The ruff swings a beat behind the neck, which is the whole of what makes it hair.
            ruff[s].xRot+=.10F*MobAnimations.breathe(MobAnimations.lag(t,3.4F+s*1.3F),.058F,own)
                    +speed*.17F*Mth.sin((gait-.14F-s*.07F)*Mth.TWO_PI)+run*.20F;
            ruff[s].zRot+=side*(.07F*Mth.sin(MobAnimations.lag(t,4F)*.04F+own+s)+run*.10F);
        }

        for(int leg=0;leg<4;leg++) {
            boolean front=leg<2;
            // How far the ground is from THIS hip, once the body has breathed, sunk, pitched and rolled. Each of the
            // four gets its own answer, which is what keeps the feet on the floor from the front as well as the side.
            float stand=Gait.toGround(body.y,LEG_X[leg],HIP_Y,LEG_Z[leg],body.xRot,body.zRot,HOOF);
            Gait.path(foot,cycle.phase(pos,leg,4),cycle.duty(),cycle.reach()*drive,stand,CLEAR*drive);
            // A HIND FOOT STANDS BEHIND ITS HIP and a fore foot under it -- that offset is the whole of a deer's
            // hindquarter, the thing that puts the angle in the hock, and it costs one number.
            foot.back+=(front?-.3F:.7F)-Gait.carriedBack(HIP_Y+stand+HOOF,LEG_Z[leg],body.xRot);
            // Both joints point BACKWARD: a deer's elbow and its hock both do, and it is why the legs read as a deer's
            // and not as a dog's. The hind one shows because the hind foot stands back of its hip; the fore one barely
            // does, which is correct -- an ungulate's foreleg is a column.
            Gait.solve(foot,UPPER,LOWER,false);
            thighs[leg].xRot+=foot.upper;
            shanks[leg].xRot+=foot.lower;
            // The hoof is flat ON THE GROUND through the stance and rolls its toe up through the swing, which is the
            // difference between a foot being put down and a leg being waved. Flat means flat in the WORLD, so the
            // body's own pitch and roll are taken out of it as well as the two links': a sole that stays flat to the
            // barrel instead of to the floor is a foot that rocks on its heel every time the animal breathes.
            // Through the swing the hoof hangs TOE DOWN, which is what a fetlock does as the leg comes under, and is
            // also the only version that does not drop the heel: the first pass rolled the toe UP, and the heel it put
            // down in exchange came within a third of a texel of the ground, which the skate check duly read as a foot
            // still in contact and reported an honest walk as skating by a quarter.
            hooves[leg].xRot+=foot.ankle-body.xRot-foot.clearance*.10F;
            hooves[leg].zRot-=body.zRot;
            thighs[leg].yRot+=(leg%2==0?1:-1)*(.025F+.05F*foot.clearance/Math.max(.1F,CLEAR));
            // And the leg leans back under the animal as the body rolls over it, so the roll is a weight shift and not
            // four feet being swung sideways.
            thighs[leg].zRot+=Gait.againstRoll(body.zRot,HIP_Y,UPPER+LOWER);
            // DIGGING is done with a FOREFOOT. The near front leg paws at the snow while the head is down, which is
            // how a reindeer actually opens a crater, and it is the one part of the animation a player will copy in
            // his head afterwards.
            if(leg==0) {
                // The scrape runs ALONG the ground and not down through it: the hoof reaches forward, comes back and
                // lifts, and the numbers are held to what keeps the sole within a texel of the floor of the box.
                float paw=Mth.sin(t*.42F);
                thighs[leg].xRot-=dig*(.20F+.16F*paw);
                shanks[leg].xRot+=dig*(.22F+.22F*paw);
                hooves[leg].xRot-=dig*(.10F+.16F*paw);
            }
            // The weight shift at rest, off the beat and different on every leg.
            float shift=still*.032F*Mth.sin(t*.0165F+own*3.1F+leg*1.9F);
            thighs[leg].xRot+=shift;shanks[leg].xRot-=shift*1.3F;
        }
    }
}
