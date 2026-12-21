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

/** R300, R334, GOLD PASS (harness design/gold-pass/reindeer-detail.md). The reindeer, REBUILT in solid boxes.
 *
 *  The first build was a short crate of three offset sections, a dark head cube hung off a pale neck box at an opposing
 *  angle, a ruff, ears and tail of zero-thickness planes, three open-cornered boxes a leg, and one alpha plane a side for
 *  a rack. At game scale it did not read as a deer and its head read as a separate block. What is kept is every IDEA
 *  (long legs with daylight under the belly, a level back, a heavy pale-maned neck carried low, a big rack) and every
 *  ANIMATION; every shape that carries them is now an axis-aligned chunky box, like the vanilla cow and horse.
 *
 *  THE JOINS are the point of the rebuild. The neck runs 3 units BEHIND its pivot inside the chest; the head is hinged at
 *  the POLL with 2 units buried in the neck, so pitching it down swings its lower rear INTO the neck; each thigh stands 3
 *  above its hip inside the body and each shank starts 1 inside its thigh.
 *
 *  THE RACK IS BOXES NOW, eight a side and one unit thick. This reverses R300's "two flat planes": on the audit sheet a
 *  plane was a grey twig from the side and a line from the front, the back and above. A beam one unit thick never
 *  vanishes edge on.
 *
 *  THE CALF IS ITS OWN MESH ({@link #createCalfLayer}): leggy, big-headed, short-faced, no mane and no rack, under the
 *  same part names so one {@link #setupAnim} poses both. The renderer still draws it scaled about its feet. */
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
    static final float[] LEG_X={3.75F,-3.75F,3.75F,-3.75F},LEG_Z={-7.6F,-8.1F,8.2F,8.8F};
    /** The calf's own hips: the same leg lengths under a smaller body. */
    static final float[] CALF_LEG_X={3.25F,-3.25F,3.25F,-3.25F},CALF_LEG_Z={-6.0F,-6.4F,6.0F,6.5F};
    /** Where the neck and the head rest. The neck is carried lower than the first build's (-.62) and the head less
     *  tucked (.52), so the two boxes run on into one another instead of meeting at opposing angles. */
    static final float NECK_REST=-.35F,HEAD_REST=.42F,TAIL_REST=.20F;
    /** The head's own share of the dig. The first build's (down x .52) curled the skull to 2.2 radians; this puts it at
     *  about 1.72 in the world with the nose pad half a unit over the ground; the neck goes a little further down than it
     *  did (dig x .62) so its buried rear corner stays under the withers. */
    static final float DIG_SKULL=.07F;

    /** THE WITHERS, round 3. The neck turns about a pivot three units in front of and three under its own top rear
     *  edge, so pitching it down to dig LIFTED that edge: at full dig it stood a fifth of a unit proud of the chest's top
     *  just behind the chest's front face, and the chest's pale top strip showed over the dark neck top as a lid ajar
     *  over a slit (the calf's came out through the front face altogether). The edge is now PINNED as the neck goes
     *  down: it is never let above the chest's top, and it is carried to just inside the chest's top front edge, so the
     *  neck's top runs out from under the withers with nothing standing over it. Per mesh: the neck's pivot (y, z) in
     *  the body, how far its top is over and its rear behind that pivot, and where the edge is held (y, z). */
    static final float[] WITHERS={-2,-9,5,3,-6.95F,-11.95F},CALF_WITHERS={-2,-7,4,2,-4.95F,-8.95F};
    /** How much of the dig's sweep the skull takes as yaw and as roll. Round 3 halves both (.42, .16): at the top of the
     *  old sweep the near rack stood edge on to a three-quarter viewer and crossed the neck and the skull as one bar. */
    static final float DIG_YAW=.21F,DIG_ROLL=.08F;
    /** What the rack does as the head goes down, round 3: it lies BACK toward the neck (the old term tipped it .03
     *  forward, which laid the beams almost level out over the snow in front of the face), its two sides come nearer
     *  parallel, and each leans a little further out. Measured on the posed boxes over the whole sweep: the near rack's
     *  plane stays at least .30 (sine) off a three-quarter viewer's line of sight, where the old sweep reached 0. */
    static final float DIG_RACK_BACK=.35F,DIG_RACK_PARALLEL=.25F,DIG_RACK_OUT=.20F;

    private final float[] legX,legZ,withers;

    private final Gait.Foot foot=new Gait.Foot();

    private final ModelPart body,neck,head,muzzle,tail;
    private final ModelPart ruff;
    private final ModelPart[] antlers=new ModelPart[2],ears=new ModelPart[2];
    private final ModelPart[] thighs=new ModelPart[4],shanks=new ModelPart[4],hooves=new ModelPart[4];

    public ReindeerModel(ModelPart root) {this(root,false);}
    public ReindeerModel(ModelPart root,boolean calf) {
        super(root);
        legX=calf?CALF_LEG_X:LEG_X;legZ=calf?CALF_LEG_Z:LEG_Z;withers=calf?CALF_WITHERS:WITHERS;
        body=root.getChild("body");
        tail=body.getChild("tail");
        neck=body.getChild("neck");
        ruff=neck.getChild("ruff");
        head=neck.getChild("head");
        muzzle=head.getChild("muzzle");
        for(int s=0;s<2;s++) {
            antlers[s]=head.getChild(s==0?"antler_right":"antler_left");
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
        // THE BODY is two plain boxes: a barrel, and a chest that stands one unit proud of it above, below and on each
        // side -- the deep shoulder and brisket of a deer. No fractions, no sideways offsets: a level back.
        var body=root.addOrReplaceChild("body",CubeListBuilder.create()
                        .texOffs(0,0).addBox(-6,-6,-4,12,11,16)
                        .texOffs(56,0).addBox(-7,-7,-12,14,13,9),
                PartPose.offset(0,STAND_Y,0));
        // A short hanging tail with a pale underside, hinged on the rump's face: flagged, it shows the pale.
        body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(102,0).addBox(-1,0,-1,2,4,2),
                PartPose.offsetAndRotation(0,-4,12,TAIL_REST,0,0));
        // THE NECK: heavy, carried low and forward, and three units of it BEHIND the pivot inside the chest.
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(0,27).addBox(-4,-5,-10,8,10,13),
                PartPose.offsetAndRotation(0,-2,-9,NECK_REST,0,0));
        // THE RUFF: the mane's hanging fringe under the throat, one solid box, its top buried in the neck's underside
        // and its rear inside the chest so it runs into the bib.
        neck.addOrReplaceChild("ruff",CubeListBuilder.create().texOffs(96,22).addBox(-3,0,-9,6,4,10),
                PartPose.offset(0,4,0));
        // THE HEAD, hinged at the POLL: one unit under the neck's top and one inside its front face, two units buried.
        // Round 2: the poll sits HALF a unit under the neck's top, not one. Pitched down at rest, the head's top dropped
        // under the neck's top edge and the neck's front face showed over it as a dark line from ear to ear.
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(42,27).addBox(-3.5F,-1,-7,7,7,9),
                PartPose.offsetAndRotation(0,-4.5F,-9,HEAD_REST,0,.02F));
        head.addOrReplaceChild("muzzle",CubeListBuilder.create().texOffs(74,27).addBox(-2.5F,-2,-5,5,4,6),
                PartPose.offsetAndRotation(0,3.5F,-6,.14F,0,0));
        // THE EYES ARE PAINTED on the skull. The ears are small leaves out of the head's top rear corners.
        head.addOrReplaceChild("ear_right",CubeListBuilder.create().texOffs(102,6).addBox(-1,-3,-.5F,2,3,1),
                PartPose.offsetAndRotation(3,-.5F,.5F,0,-.30F,.90F));
        head.addOrReplaceChild("ear_left",CubeListBuilder.create().texOffs(108,6).addBox(-1,-3,-.5F,2,3,1),
                PartPose.offsetAndRotation(-3,-.5F,.5F,0,.30F,-.90F));
        antler(head,0,ANTLER_RIGHT[0],ANTLER_RIGHT[1],ANTLER_RIGHT[2]);
        antler(head,1,ANTLER_LEFT[0],ANTLER_LEFT[1],ANTLER_LEFT[2]);
        leg(body,0,0,50,-.05F,LEG_X,LEG_Z,false);
        leg(body,1,16,50,.06F,LEG_X,LEG_Z,false);
        leg(body,2,32,50,.04F,LEG_X,LEG_Z,false);
        leg(body,3,52,50,-.06F,LEG_X,LEG_Z,false);
        return LayerDefinition.create(mesh,128,128);
    }

    /** The rack's rest angles (rake, swing, roll), a side each and never a matched pair. The first build's signs leaned the
     *  two racks INWARD: as planes that passed, as solid beams they crossed in an X from the front. These open a V. */
    static final float[] ANTLER_RIGHT={-.30F,.25F,.30F},ANTLER_LEFT={-.23F,-.30F,-.36F};

    /** THE CALF: one box of a body, a short thick neck, a big short-faced head, adult-sized ears, the adult's leg lengths
     *  in thinner boxes. The ruff and the antlers are kept as empty parts so the one animation poses both meshes. */
    public static LayerDefinition createCalfLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-5,-5,-9,10,10,18),
                PartPose.offset(0,STAND_Y,0));
        body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(116,0).addBox(-1,0,-1,2,3,2),
                PartPose.offsetAndRotation(0,-3,9,TAIL_REST,0,0));
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(0,28).addBox(-3.5F,-4,-8,7,8,10),
                PartPose.offsetAndRotation(0,-2,-7,NECK_REST,0,0));
        neck.addOrReplaceChild("ruff",CubeListBuilder.create(),PartPose.offset(0,4,0));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(34,28).addBox(-3,-1,-5,6,6,7),
                PartPose.offsetAndRotation(0,-3.5F,-7,HEAD_REST,0,.02F));
        head.addOrReplaceChild("muzzle",CubeListBuilder.create().texOffs(60,28).addBox(-2,-1.5F,-3,4,3,4),
                PartPose.offsetAndRotation(0,3,-4,.14F,0,0));
        head.addOrReplaceChild("ear_right",CubeListBuilder.create().texOffs(116,6).addBox(-1,-3,-.5F,2,3,1),
                PartPose.offsetAndRotation(2.5F,-.5F,.5F,0,-.30F,.90F));
        head.addOrReplaceChild("ear_left",CubeListBuilder.create().texOffs(122,6).addBox(-1,-3,-.5F,2,3,1),
                PartPose.offsetAndRotation(-2.5F,-.5F,.5F,0,.30F,-.90F));
        head.addOrReplaceChild("antler_right",CubeListBuilder.create(),PartPose.offset(2,0,0));
        head.addOrReplaceChild("antler_left",CubeListBuilder.create(),PartPose.offset(-2,0,0));
        leg(body,0,64,0,-.05F,CALF_LEG_X,CALF_LEG_Z,true);
        leg(body,1,76,0,.06F,CALF_LEG_X,CALF_LEG_Z,true);
        leg(body,2,88,0,.04F,CALF_LEG_X,CALF_LEG_Z,true);
        leg(body,3,102,0,-.06F,CALF_LEG_X,CALF_LEG_Z,true);
        return LayerDefinition.create(mesh,128,64);
    }

    /** One rack: eight boxes in one part, each one unit thick, every one sharing a face or a row with its neighbour.
     *  a the lower beam, b the brow tine and b2 its upturned shovel, c the upper beam, d the rear tine, e the crown,
     *  f and g the crown's points. The right side's boxes lie on x 0..1, the left's on -1..0. */
    private static void antler(PartDefinition head,int side,float rake,float swing,float roll) {
        float sign=side==0?1:-1,x=side==0?0:-1;
        int u=side==0?0:64;
        head.addOrReplaceChild(side==0?"antler_right":"antler_left",CubeListBuilder.create()
                        .texOffs(u,72).addBox(x,-6,0,1,6,2)
                        .texOffs(u+6,72).addBox(x,-3,-5,1,2,5)
                        .texOffs(u+18,72).addBox(x,-5,-5,1,2,1)
                        .texOffs(u+22,72).addBox(x,-11,2,1,6,2)
                        .texOffs(u+28,72).addBox(x,-9,4,1,1,3)
                        .texOffs(u+36,72).addBox(x,-13,-2,1,2,6)
                        .texOffs(u+50,72).addBox(x,-15,-2,1,2,1)
                        .texOffs(u+54,72).addBox(x,-15,1,1,2,1),
                PartPose.offsetAndRotation(sign*2.0F,0,0,rake,swing,roll));
    }
    /** One leg at its own station. The thigh stands three units ABOVE its hip, inside the body, and the shank starts one
     *  unit above the knee, inside the thigh: no joint has an open corner at any bend the solver gives. The rest pose is
     *  straight and the ANIMATION bends it (the legs are solved every frame); the {@code lean} is the sideways splay and
     *  the yaw that stop the four legs being four copies. */
    private static void leg(PartDefinition body,int index,int u,int v,float lean,float[] legX,float[] legZ,boolean calf) {
        boolean hind=index>=2;
        var thighBox=CubeListBuilder.create().texOffs(u,v);
        if(calf) {if(hind) thighBox.addBox(-1.5F,-3,-2,3,8,4);else thighBox.addBox(-1.5F,-3,-1.5F,3,8,3);}
        else if(hind) thighBox.addBox(-2,-3,-3,4,8,6);else thighBox.addBox(-2,-3,-2,4,8,4);
        var thigh=body.addOrReplaceChild("thigh"+index,thighBox,
                PartPose.offsetAndRotation(legX[index],HIP_Y,legZ[index],0,lean*.4F,lean*.5F));
        int su=calf?64+index*8:72+index*12,sv=calf?12:50;
        var shank=thigh.addOrReplaceChild("shank",calf
                        ?CubeListBuilder.create().texOffs(su,sv).addBox(-1,-1,-1,2,7,2)
                        :CubeListBuilder.create().texOffs(su,sv).addBox(-1.5F,-1,-1.5F,3,7,3),
                PartPose.offset(0,UPPER,0));
        int hu=calf?76+index*12:(index<3?72+index*16:0),hv=calf?28:(index<3?60:64);
        shank.addOrReplaceChild("hoof",calf
                        ?CubeListBuilder.create().texOffs(hu,hv).addBox(-1.5F,0,-1.5F,3,2,3)
                        :CubeListBuilder.create().texOffs(hu,hv).addBox(-2,0,-2.5F,4,2,4),
                PartPose.offsetAndRotation(0,LOWER,0,0,0,lean*.6F));
    }

    @Override public void setupAnim(ReindeerRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float dig=Math.clamp(state.dig,0,1),alert=Math.clamp(state.alert,0,1),run=Math.clamp(state.run,0,1);
        float speed=Math.min(1,state.walkAnimationSpeed);
        float still=(1-speed)*(1-run);
        float breath=MobAnimations.breathe(t,.058F,own)*(1-alert*.6F);

        // ---- WHICH GAIT. A walk under a third of full pace, a trot over two thirds of it, and the gallop only when
        // the animal is actually running. The blend moves the PATTERN, the DUTY and the STRIDE together, which is what
        // makes these three gaits rather than three speeds of one -- and it is the whole of R334's "walk and run are
        // different gaits, not the same cycle played faster".
        float up=Math.clamp((speed-.34F)/.34F,0,1);
        var cycle=Gait.Cycle.between(run,Gait.Cycle.between(up,WALK,TROT),GALLOP);
        // Undo vanilla's baby counter, then measure travel in this rig's own units.
        // The renderer scales a calf's hoof reach as well as its body.
        float pos=BabyWalk.pos(state.walkAnimationPos,state.isBaby);
        if(state.isBaby)pos/=ReindeerRenderer.CALF;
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
        // The tail HANGS now and comes up through more than a right angle, which shows its pale underside.
        tail.xRot+=run*1.25F+.10F*Mth.sin(t*.13F+own)+speed*.12F*Mth.sin(gait*Mth.TWO_PI);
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
        neck.xRot=NECK_REST+down*.70F+dig*.56F+.04F*breath+nod
                // The neck's own swing, a beat behind the step rather than on it: a reindeer's head goes down as the
                // forefoot lands and comes back up as it leaves, and the lag is what makes it look carried.
                +drive*.07F*Mth.sin((gait-.18F)*Mth.TWO_PI)+run*.16F*Mth.sin(gait*Mth.TWO_PI-.6F);
        // Round 3: the idle look-about is the STANDING animal's. Digging, the sweep is the head's whole sideways life,
        // and the neck's own yaw and roll would carry one corner of its pinned rear edge out of the chest.
        float idle=still*(1-dig);
        neck.yRot=idle*(1-alert)*.11F*Mth.sin(t*.0175F+own*1.1F);
        neck.zRot=idle*.035F*Mth.cos(t*.023F+own);
        // THE WITHERS (see WITHERS): where the neck's top rear edge is for this pitch, and where it is held instead.
        float pitch=neck.xRot,cos=Mth.cos(pitch),sin=Mth.sin(pitch);
        float edgeY=-withers[2]*cos-withers[3]*sin,edgeZ=-withers[2]*sin+withers[3]*cos;
        float pin=Math.clamp((pitch-.35F)/.60F,0,1);pin=pin*pin*(3-2*pin);
        neck.y=withers[0]+pin*(withers[4]-withers[0]-edgeY);
        neck.z=withers[1]+pin*(withers[5]-withers[1]-edgeZ);
        if(neck.y+edgeY<withers[4]) neck.y=withers[4]-edgeY;
        head.xRot=HEAD_REST+dig*DIG_SKULL+alert*ALERT_HEAD*.52F-alert*.10F+.025F*breath
                // DIGGING is a SWEEP, not a peck: the head goes down and then works side to side through the snow,
                // which is what actually clears a crater and is the part a player recognises.
                +dig*.09F*Mth.sin(t*.38F);
        head.yRot=dig*DIG_YAW*Mth.sin(t*.21F)
                +idle*(1-alert)*.17F*Mth.sin(t*.0145F+own*2.7F)
                +alert*.05F*Mth.sin(t*.011F+own);
        head.zRot=.02F+dig*DIG_ROLL*Mth.sin(t*.27F+.8F)+idle*.05F*Mth.sin(t*.0165F+own*1.9F);
        muzzle.xRot=.14F+dig*.18F*Mth.sin(t*.46F)+still*.05F*Mth.sin(t*.07F+own);

        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            // Not every animal carries a full head, and a herd of identical racks reads as a row of copies.
            antlers[s].visible=state.antlered;
            // Bone: it moves with the head and no more, but it is given a breath of its own a beat behind the skull,
            // so the rack is carried rather than bolted on -- and so the check pass sees a part that moves.
            float late=MobAnimations.lag(t,2.2F+s);
            antlers[s].zRot+=side*(.02F*MobAnimations.breathe(late,.058F,own)+run*.05F*Mth.sin(gait*Mth.TWO_PI-.4F)-dig*DIG_RACK_PARALLEL);
            antlers[s].xRot+=run*.06F*Mth.cos(gait*Mth.TWO_PI)-dig*DIG_RACK_BACK;
            antlers[s].yRot+=side*dig*DIG_RACK_OUT;
            // An ear on its own clock, which R334 lists as a thing a resting animal must have; forward and locked when
            // it is alert, which is how a player can tell it has seen him.
            ears[s].yRot+=side*(alert*-.30F+.30F*Mth.sin(t*(.10F+s*.023F)+own*(1+s))*(1-alert*.85F));
            ears[s].zRot+=side*(.12F*Mth.sin(t*(.14F+s*.031F)+own*1.6F+s*2.2F)*(1-alert*.8F)-alert*.18F);
        }

        // The ruff swings a beat behind the neck, which is the whole of what makes it hair. One solid fringe now.
        ruff.xRot+=.10F*MobAnimations.breathe(MobAnimations.lag(t,3.4F),.058F,own)
                +speed*.08F*Mth.sin((gait-.14F)*Mth.TWO_PI)+run*.05F;
        ruff.zRot+=.07F*Mth.sin(MobAnimations.lag(t,4F)*.04F+own);

        // ---- THE LEGS, SOLVED RATHER THAN SWUNG ----
        //
        // This is the change the user asked for. Every leg here used to be driven by an ANGLE: swing the thigh through
        // an arc, swing the shank back through a bigger one, and hope. A limb driven by an angle cannot plant a foot
        // even in principle, because the foot then travels on an arc -- it digs in at mid-stance, lifts off at both
        // ends of it, and its backward speed is the cosine of the swing rather than the animal's own. Now each foot is
        // told WHERE to be -- straight back at exactly the rate the ground goes past, at exactly the height of the
        // ground, for exactly the share of the cycle it is down -- and the two links are bent to put it there
        // (Gait.path and Gait.solve). A planted hoof is now still in the world, which is the one thing R334 asks of a
        // walk before anything else.
        for(int leg=0;leg<4;leg++) {
            boolean front=leg<2;
            // How far the ground is from THIS hip, once the body has breathed, sunk, pitched and rolled. Each of the
            // four gets its own answer, which is what keeps the feet on the floor from the front as well as the side.
            float stand=Gait.toGround(body.y,legX[leg],HIP_Y,legZ[leg],body.xRot,body.zRot,HOOF);
            Gait.path(foot,cycle.phase(pos,leg,4),cycle.duty(),cycle.reach()*drive,stand,CLEAR*drive);
            // A HIND FOOT STANDS BEHIND ITS HIP and a fore foot under it -- that offset is the whole of a deer's
            // hindquarter, the thing that puts the angle in the hock, and it costs one number.
            foot.back+=(front?-.3F:.7F)-Gait.carriedBack(HIP_Y+stand+HOOF,legZ[leg],body.xRot);
            // Both joints point BACKWARD: a deer's elbow and its hock both do, and it is why the legs read as a deer's
            // and not as a dog's. The hind one shows because the hind foot stands back of its hip; the fore one barely
            // does, which is correct -- an ungulate's foreleg is a column.
            // DIGGING is done with a FOREFOOT. The near front leg paws at the snow while the head is down, which is
            // how a reindeer actually opens a crater. Round 2 of the gold pass: the paw is a TARGET handed to the solver
            // (the hoof reaches forward in the air, comes down and scrapes back along the ground) and not angles added
            // after it: the added angles straightened the thigh and drove the toe .94 under the floor of the box. A
            // target can only ever be at the ground or above it, and the sole stays flat because the solver's own ankle
            // is kept.
            // Both forefeet stood about a third of a unit deeper digging than standing (the pitched body carries them down
            // and the small-angle correction above does not take all of it back): the measured residue, taken out.
            if(front) foot.down-=dig*.36F;
            if(leg==0) {
                float beat=t*.42F;
                foot.back-=dig*(1.3F+1.3F*Mth.sin(beat));
                foot.down-=dig*(.45F+.45F*Mth.cos(beat));
                // The leg turns in the BODY's frame and the body is pitched nose down to dig, so a hoof reached forward is
                // carried DOWN by its reach times the sine of that pitch: taken back out here, or it goes under the floor.
                foot.down-=Math.max(0,-foot.back)*Mth.sin(Math.max(0,body.xRot));
            }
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
            // The weight shift at rest, off the beat and different on every leg.
            float shift=still*.032F*Mth.sin(t*.0165F+own*3.1F+leg*1.9F);
            thighs[leg].xRot+=shift;shanks[leg].xRot-=shift*1.3F;
        }
    }
}
