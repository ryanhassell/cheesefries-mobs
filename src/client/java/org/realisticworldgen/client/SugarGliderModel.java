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
import org.realisticworldgen.fabric.mob.MobBehaviour;

public final class SugarGliderModel extends EntityModel<SugarGliderRenderState> {
    /** THE TWO GROUND GAITS. A short-legged long-backed animal has no walk worth the name: it SCAMPERS at a dawdle and
     *  BOUNDS at anything else, and both are quick, because everything this animal does is quick. */
    public static final Gait.Cycle SCAMPER=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,5),
            BOUND=new Gait.Cycle(Gait.Pattern.BOUND,Gait.BOUND_DUTY,9);
    /** The walk-position divisor at its own gait, for the studio. */
    public static final float STRIDE=9/Gait.UNITS_PER_POS;

    /** Where the body rides, and where the hips are buried in it. The floor of the collision box is model y 24. */
    static final float BODY_Y=20.4F,HIP_Y=-1.0F;
    /** The leg links and the sole. Long enough to be bent hard at rest: a glider on a branch is a crouched animal. */
    static final float UPPER=2.7F,LOWER=2.4F,PAD=.8F;
    /** How high a foot lifts through a swing. */
    static final float CLEAR=1.2F;
    /** The four hips: fore-right, fore-left, hind-right, hind-left, and never a mirrored pair. */
    static final float[] LEG_X={2.0F,-2.1F,2.6F,-2.5F},LEG_Z={-1.9F,-2.2F,3.3F,3.6F};

    /** THE HEAD: five across, four tall, three deep -- never wider than the five-wide chest. */
    static final int HEAD_W=5,HEAD_H=4,HEAD_D=3;
    /** The cheek fluff, across: a texel wider than the skull each side. */
    static final int CHEEKS=7;
    /** The ear, a thin plane four by four. */
    static final int EAR=4;
    /** The membrane, as a plane: how far out it reaches and how long it is fore and aft, wrist to ankle. */
    static final float WING_SPAN=6,WING_LONG=9;
    /** How far the membrane is folded back when it is not in use, as a share of its span. */
    static final float FOLDED=.34F;

    /** Tail links. FOUR, and four across every one: a sugar glider's tail is a bottle brush of even thickness, as long
     *  as the head and body together -- a tail that tapered would be a rat's. Four across on five-wide shoulders is what
     *  reads as bushy; three across read as a rope. */
    public static final int TAIL=4,TAIL_SIZE=4;
    private static final int[] TAIL_LONG={3,3,3,4};
    private static final int[] TAIL_U={0,14,28,42};
    private static final int TAIL_V=10;
    /** The tail's S at rest, link by link: down off the rump, then curving back up. */
    private static final float[] REST_TAIL={.10F,.06F,.10F,.14F};

    private final ModelPart body,hind,neck,head,muzzle,nose,earLeft,earRight;
    private final ModelPart[] tail=new ModelPart[TAIL];
    private final ModelPart[] upper=new ModelPart[4],lower=new ModelPart[4],pad=new ModelPart[4];
    private final ModelPart[] grip=new ModelPart[2];
    private final ModelPart wingRight,wingLeft;
    private final Gait.Foot foot=new Gait.Foot();

    public SugarGliderModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        hind=body.getChild("hind");
        var at=hind;
        for(int i=0;i<TAIL;i++) {at=at.getChild("tail"+i);tail[i]=at;}
        neck=body.getChild("neck");
        head=neck.getChild("head");
        muzzle=head.getChild("muzzle");
        nose=muzzle.getChild("nose");
        earLeft=head.getChild("ear_left");
        earRight=head.getChild("ear_right");
        wingRight=body.getChild("wing_right");
        wingLeft=body.getChild("wing_left");
        for(int i=0;i<4;i++) {
            upper[i]=body.getChild("limb"+i);
            lower[i]=upper[i].getChild("shank"+i);
            pad[i]=lower[i].getChild("pad"+i);
        }
        grip[0]=pad[0].getChild("grip0");
        grip[1]=pad[1].getChild("grip1");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE CHEST: five across, five deep, four long -- a small round loaf, and the head in front of it is no wider.
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-2.5F,-2.5F,-3,5,5,4),
                PartPose.offset(0,BODY_Y,-.5F));
        // THE HIPS, hinged off it and a texel WIDER: the loose skin of the folded membrane gathers at the haunches, so
        // a glider sitting is pear-shaped and not a tube. This joint is the bound, the curl and the arch of a climb.
        var hind=body.addOrReplaceChild("hind",CubeListBuilder.create().texOffs(18,0).addBox(-3,-2.4F,0,6,5,4),
                PartPose.offsetAndRotation(0,-.1F,1,-.05F,.03F,0));
        // THE TAIL: four links, held nearly level. Every link given a tenth of a turn of rest bend summed to a
        // scorpion's tail over the back, which the silhouette showed at once.
        var at=hind;
        for(int i=0;i<TAIL;i++) {
            at=at.addOrReplaceChild("tail"+i,CubeListBuilder.create().texOffs(TAIL_U[i],TAIL_V)
                            .addBox(-TAIL_SIZE/2F,-TAIL_SIZE/2F,0,TAIL_SIZE,TAIL_SIZE,TAIL_LONG[i]),
                    i==0?PartPose.offsetAndRotation(0,-.7F,4,.12F,.04F,0)
                        :PartPose.offsetAndRotation(0,0,TAIL_LONG[i-1],
                                .005F+ModelShapes.jitter(i,11)*.02F,ModelShapes.jitter(i,12)*.05F,0));
        }
        // A NECK THAT IS A HINGE AND NOT A LENGTH: it exists so the head can be carried UP in front of the shoulders.
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(38,0).addBox(-1.5F,-1.5F,-2,3,3,2),
                PartPose.offsetAndRotation(0,-1.8F,-2.4F,-.60F,0,0));
        // THE HEAD: round, snub, and SMALLER than the body. The eyes are painted on its face (see the skin script).
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(48,0)
                        .addBox(-HEAD_W/2F,-HEAD_H/2F,-HEAD_D,HEAD_W,HEAD_H,HEAD_D),
                PartPose.offsetAndRotation(0,-1.1F,-1.0F,.50F,0,0));
        // THE MUZZLE: a SNUB, one tall across the bottom row of the face, so the two rows above it are the eyes'.
        var muzzle=head.addOrReplaceChild("muzzle",CubeListBuilder.create().texOffs(66,0).addBox(-1.5F,0,-1,3,1,1),
                PartPose.offset(0,HEAD_H/2F-1,-HEAD_D));
        // THE NOSE: bare pink skin at the tip, half sunk into the muzzle -- standing its whole depth proud it read from the
        // side as a pink bar and from the front as a mouth.
        muzzle.addOrReplaceChild("nose",CubeListBuilder.create().texOffs(76,0).addBox(-.5F,-.5F,-1,1,1,1),
                PartPose.offset(0,.5F,-.5F));
        // THE EARS: planes, because an ear is a thin fan of skin and a box one texel thick is a paddle seen edge on from
        // the front. Turned to face forward and out, leaned out and back, the two at different angles.
        head.addOrReplaceChild("ear_left",ModelShapes.plane(98,0,ModelShapes.Axis.Z,-EAR/2F,-EAR,0,EAR,EAR),
                PartPose.offsetAndRotation(HEAD_W/2F-.65F,-HEAD_H/2F+.4F,-1.3F,-.16F,-.48F,.36F));
        head.addOrReplaceChild("ear_right",ModelShapes.plane(108,0,ModelShapes.Axis.Z,-EAR/2F,-EAR,0,EAR,EAR),
                PartPose.offsetAndRotation(-HEAD_W/2F+.6F,-HEAD_H/2F+.3F,-1.2F,-.12F,.44F,-.32F));
        // THE CHEEKS: fluff across the lower face, a texel wider than the skull each side, so the head reads ROUND from
        // the front and not as a box. Flush with the skull's underside and a tenth behind its face (flush would fight it
        // for the same depth): hung higher and further back, as the candidate had them, they left a step under the jaw.
        head.addOrReplaceChild("cheeks",CubeListBuilder.create().texOffs(0,38).addBox(-CHEEKS/2F,0,0,CHEEKS,2,2),
                PartPose.offset(0,HEAD_H/2F-2,-HEAD_D+.1F));
        // THE PATAGIUM. One plane a side, wrist to ankle, hung off the flank so it swings with the body.
        body.addOrReplaceChild("wing_right",ModelShapes.plane(0,28,ModelShapes.Axis.Y,
                        0,0,-4.5F,WING_SPAN,WING_LONG),
                PartPose.offsetAndRotation(2.6F,-.4F,.5F,0,0,1.30F));
        body.addOrReplaceChild("wing_left",ModelShapes.plane(12,28,ModelShapes.Axis.Y,
                        -WING_SPAN,0,-4.5F,WING_SPAN,WING_LONG),
                PartPose.offsetAndRotation(-2.6F,-.4F,.5F,0,0,-1.26F));
        // FOUR LIMBS, each with its own rest angle.
        for(int i=0;i<4;i++) limb(body,i,LEG_X[i],LEG_Z[i]);
        return LayerDefinition.create(mesh,128,64);
    }

    /** One limb. The thigh's BOX is drawn at the bottom of the thigh so the hinge can be buried in the barrel and the
     *  whole leg is the lever, as on the beaver and the otter. The FORE pair carry a splayed hand on the end -- R401's
     *  "tiny hands with fingers that grip" -- because the fore hands are the pair a player watches: they hold the bark,
     *  they hold the blossom, and they wash the face. */
    private static void limb(PartDefinition body,int index,float x,float z) {
        var top=body.addOrReplaceChild("limb"+index,CubeListBuilder.create().texOffs(index*8,18)
                        .addBox(-1,UPPER-3,-1,2,3,2),
                PartPose.offsetAndRotation(x,HIP_Y,z,ModelShapes.jitter(index,1)*.10F,
                        ModelShapes.jitter(index,2)*.14F,ModelShapes.jitter(index,3)*.08F));
        var shank=top.addOrReplaceChild("shank"+index,CubeListBuilder.create().texOffs(32+index*8,18)
                        .addBox(-1,0,-1,2,3,2),
                PartPose.offsetAndRotation(0,UPPER,0,ModelShapes.jitter(index,4)*.12F,0,0));
        var sole=shank.addOrReplaceChild("pad"+index,CubeListBuilder.create().texOffs(64+index*12,18)
                        .addBox(-1.5F,0,-2,3,1,3),
                PartPose.offsetAndRotation(0,LOWER,0,0,ModelShapes.jitter(index,5)*.12F,0));
        if(index<2) sole.addOrReplaceChild("grip"+index,
                ModelShapes.plane(index==0?0:12,24,ModelShapes.Axis.Y,-1.5F,0,-3,3,3),
                PartPose.offsetAndRotation(0,.6F,-2,-.14F,0,0));
    }

    @Override public void setupAnim(SugarGliderRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float speed=Math.min(1,state.walkAnimationSpeed);
        float spread=Mth.clamp(state.spread,0,1),climb=Mth.clamp(state.climb,0,1);
        float asleep=Mth.clamp(state.sleep,0,1),alarm=Mth.clamp(state.alarm,0,1);
        boolean grooming=state.doing==MobBehaviour.Doing.GROOM;
        float groom=grooming?1:0;
        float feeding=state.doing==MobBehaviour.Doing.BROWSE?1:0;
        // The three poses are exclusive in the order they matter: in the air, then on bark, then on the ground.
        float air=spread,bark=climb*(1-spread),floor=Math.max(0,1-air-bark);
        // THE FLARE lifts the whole animal as its feet come forward, which is what arresting a sink IS.
        float flare=Mth.clamp(state.phase,0,1)*air;
        // STILL is read off the same settle band the gait is: an idle term applied to a leg holding a planted foot
        // moves that foot, which is the note the beaver's model records at length.
        float still=(1-Gait.settle(speed))*floor*(1-asleep);
        float breath=MobAnimations.breathe(t,asleep>.5F?.055F:.16F,own);

        // ---- THE GAIT ----
        var cycle=Gait.Cycle.between(Mth.clamp((speed-.06F)/.06F,0,1),SCAMPER,BOUND);
        float pos=state.walkAnimationPos;
        float drive=Gait.settle(speed)*floor*(1-asleep)*(1-groom*.9F);
        float sink=Gait.sink(cycle,pos,4,UPPER+LOWER)*drive;
        float lean=Gait.roll(cycle,pos,4)*drive;
        float nod=Gait.pitch(cycle,pos,4,UPPER+LOWER)*drive;
        float gait=pos/cycle.stride();

        // ---- THE BODY ----
        // On bark it stands the animal on end; in the air it goes FLAT and level, because a gliding animal is a plate;
        // asleep it drops and rolls onto its side into a ball.
        body.y=BODY_Y+sink*.9F+still*.14F*breath+asleep*-2.2F+groom*-.9F-bark*2.5F-air*1.8F-flare*2.6F;
        body.xRot=nod*.05F+still*.05F*breath
                // THE CLIMB stands it up. Head DOWN is the same animal turned over, which is how it comes down a trunk.
                +bark*(state.headDown?1.32F:-1.34F)
                // In the air it is level and very slightly nose down, and the flare brings the nose UP.
                +air*(-.10F-.50F*Mth.clamp(state.phase,0,1))
                +asleep*.55F+groom*-.62F+feeding*.30F
                // AT REST the shoulders come down a shade and the hips a good deal more (below), so the back is a HUMP
                // -- a glider sitting is a hunched little loaf with its head raised off it on the neck, and a level
                // back from the shoulders to the tail is the silhouette of a rat.
                +still*.08F;
        body.zRot=lean*.10F+still*.020F*Mth.sin(t*.021F+own*1.7F)
                +air*.10F*state.steer+asleep*.42F;
        body.yRot=still*.035F*Mth.sin(t*.017F+own*2.3F)+air*.06F*state.steer;
        body.zScale=1+still*.022F*breath;
        // RIDING A SHOULDER: it leans INTO the player's neck, from whichever side it is sitting on.
        if(state.riding) body.zRot+=(state.leftShoulder?-1:1)*.22F;

        // ---- THE SPINE ----
        float arch=drive*.46F*Mth.sin((gait+.20F)*Mth.TWO_PI);
        // The hump's other half: at rest the rump drops away behind the shoulders.
        hind.xRot=-.05F-.20F*still+arch
                // ASLEEP the hips come right under the chest: this joint is most of the ball.
                +asleep*.95F+groom*.50F+bark*-.18F+air*.08F;
        hind.yRot=.03F+still*.035F*Mth.sin(t*.019F+own*1.3F)+air*.10F*state.steer;
        hind.zRot=lean*.05F+asleep*.18F;

        // ---- THE TAIL: as long as the animal, and it does four different jobs ----
        for(int i=0;i<TAIL;i++) {
            float late=MobAnimations.lag(t,1.8F+i*1.3F);
            float share=(i+1)/(float)TAIL;
            // AT REST the tail leaves the dropped rump and curves back UP along its length -- a sweep rather than a
            // pole: carried level and straight it was the rat's silhouette again. The S is the resting pose's alone; a moving animal and every
            // other pose carry the tail nearly straight behind, or a bound swings the droop through the ground.
            tail[i].xRot=REST_TAIL[i]*still+(.09F+i*.015F)*(1-still)
                    // The tail GIVES BACK most of the spine's arch, or a bound swings it into the ground.
                    -arch*.34F
                    +drive*.14F*share*Mth.sin((gait-.16F*(i+1))*Mth.TWO_PI)
                    +still*.055F*Mth.sin(late*.038F+own*(1.2F+i*.4F))
                    // ON BARK the tail ARCS UP over the back, as a squirrel's does on a trunk, and THE FIRST LINK DOES
                    // ALL THE WORK: it cancels the body's own stand-on-end in one go and the rest only curve. A tail
                    // that gave the pitch back gradually dived thirteen texels under the collision box before it
                    // recovered.
                    +bark*(state.headDown?(i==0?-1.52F:-.26F):(i==0?1.62F:.26F))
                    // IN THE AIR it is a rudder: out straight behind, and the curl is the steering. THE FLARE brings it
                    // up with the nose, or it is dragged through whatever the animal is landing on.
                    +air*(-.06F-i*.02F)+flare*(i==0?.95F:.18F)
                    // ASLEEP it comes right over the top of the animal and lies on its face. The whole curl is here.
                    +asleep*(-.66F-i*.34F)
                    +groom*.34F*share;
            tail[i].yRot=ModelShapes.jitter(i,12)*.05F
                    // THE TAIL STEERS, IT DOES NOT COIL: a quarter of a radian a link summed to a turn and a half.
                    +air*(.09F+i*.05F)*state.steer
                    +still*.06F*Mth.sin(late*.029F+own*2.1F+i)
                    +groom*(.16F+i*.13F)
                    +asleep*(.10F+i*.06F);
            tail[i].zRot=lean*.045F*share+asleep*.10F*share;
        }

        // ---- THE HEAD, THE EARS, THE EYES, THE NOSE ----
        float wash=grooming?MobAnimations.stroke(state.phase*6%1,.42F):0;
        neck.xRot=-.10F-still*.22F+still*.04F*breath
                +bark*(state.headDown?-.55F:.42F)
                +air*.34F+asleep*-.90F+groom*.66F+feeding*.34F+alarm*.02F;
        neck.yRot=still*.08F*Mth.sin(t*.022F+own*1.6F)*(1-alarm)+groom*-.10F;
        head.xRot=.12F+still*.06F+still*.05F*breath
                +bark*(state.headDown?-.34F:.30F)
                // IN THE AIR THE HEAD IS UP AND LOOKING WHERE IT IS GOING, whatever the body is doing: an animal
                // gliding with its face in the airstream reads as thrown rather than as flying.
                +air*(.46F-body.xRot*.5F)
                +asleep*-.55F+groom*(.42F+wash*.30F)+feeding*.30F-alarm*.12F;
        head.yRot=still*.22F*Mth.sin(t*.0155F+own*2.7F)*(1-alarm)
                +groom*.26F*Mth.sin(state.phase*Mth.TWO_PI*3)
                +air*.10F*state.steer;
        head.zRot=still*.08F*Mth.sin(t*.013F+own*3.3F)+lean*.05F
                +groom*.20F*Mth.sin(state.phase*Mth.TWO_PI*3+1.1F)+asleep*.22F;
        // THE NOSE TWITCHES, fast and in bursts -- a small mammal's nose is never still for long and never moves slowly.
        // The burst is a cubed sine, so it is mostly off and then a flurry.
        float sniff=Mth.abs(Mth.sin(t*.037F+own));
        float twitch=sniff*sniff*sniff*MobAnimations.tremble(t,.9F);
        muzzle.xRot=twitch*.10F+groom*wash*.16F+feeding*.14F;
        muzzle.yRot=twitch*.06F;
        nose.xRot=twitch*.22F;
        nose.zRot=twitch*.14F;
        nose.yScale=1+twitch*.18F;
        // THE EARS: two of them, never together, and they swivel FORWARD and go still when the animal is alarmed --
        // which is the read a player gets that it has been noticed. Asleep they lie back flat along the skull.
        float flickLeft=burst(t*.021F+own*1.9F),flickRight=burst(t*.018F+own*3.1F+1.7F);
        earLeft.zRot=.36F+.26F*flickLeft-alarm*.14F+asleep*.30F+air*.16F;
        earLeft.yRot=-.48F+.16F*Mth.sin(t*.036F+own*1.4F)*(1-alarm)+alarm*.26F+air*.30F;
        earLeft.xRot=-.16F-.22F*flickLeft-asleep*1.05F+alarm*.10F-air*.55F;
        earRight.zRot=-.32F-.24F*flickRight+alarm*.14F-asleep*.28F-air*.14F;
        earRight.yRot=.44F-.15F*Mth.sin(t*.031F+own*2.6F)*(1-alarm)-alarm*.26F-air*.28F;
        earRight.xRot=-.12F-.20F*flickRight-asleep*1.00F+alarm*.10F-air*.52F;

        // ---- THE MEMBRANE ----
        // FOLDED it is a third of its span, rolled down the flank and rippling a little, because a loose sheet of skin
        // on a moving animal never hangs still. OPEN it is flat, taut, and the whole animal.
        float open2=MobAnimations.ease(spread);
        float span=Mth.lerp(open2,FOLDED,1F);
        float slack=(1-open2)*(.05F*Mth.sin(t*.09F+own)+.03F*Mth.sin(t*.14F+own*2.2F));
        wingRight.xScale=span;wingLeft.xScale=span;
        wingRight.zScale=Mth.lerp(open2,.62F,1F);wingLeft.zScale=Mth.lerp(open2,.62F,1F);
        // A dihedral, not a flat board: the open membrane is held slightly ABOVE the body line, which is what stops a
        // gliding animal reading as a dead one falling flat, and the steer banks it.
        wingRight.zRot=Mth.lerp(open2,1.30F,-.16F)+slack+air*.40F*state.steer;
        wingLeft.zRot=Mth.lerp(open2,-1.26F,.14F)-slack+air*.40F*state.steer;
        wingRight.xRot=Mth.lerp(open2,.10F,-.05F)+asleep*.20F+still*.03F*breath;
        wingLeft.xRot=Mth.lerp(open2,.08F,-.04F)+asleep*.18F-still*.03F*breath;
        wingRight.yRot=(1-open2)*(.08F+slack)+air*-.10F*state.steer;
        wingLeft.yRot=(1-open2)*(-.07F-slack)+air*-.10F*state.steer;
        wingRight.visible=true;wingLeft.visible=true;

        // ---- THE LEGS: three solutions, blended ----
        for(int leg=0;leg<4;leg++) {
            boolean fore=leg<2;
            int side=leg%2==0?1:-1;
            // 1. ON THE GROUND, by the gait solver, which is the one the skate check measures.
            float stand=Gait.toGround(body.y,LEG_X[leg],HIP_Y,LEG_Z[leg],body.xRot*floor,body.zRot*floor,PAD);
            Gait.path(foot,cycle.phase(pos,leg,4),cycle.duty(),cycle.reach()*drive,stand,CLEAR*drive);
            // GROOMING it is up on its haunches with both hands at its face: the hind pair gather under it and the
            // fore pair come OFF the ground entirely, which the solver has no way to express, so they are pushed.
            if(groom>0) {
                foot.back-=groom*(fore?1.8F:-1.4F);
                foot.down-=groom*(fore?4.4F:.4F);
            }
            if(feeding>0) {foot.back-=feeding*(fore?1.2F:-.8F);foot.down-=feeding*(fore?2.0F:0);}
            Gait.intoBody(foot,body.xRot*floor);
            Gait.solve(foot,UPPER,LOWER,!fore);
            float groundUpper=foot.upper,groundLower=foot.lower,groundAnkle=foot.ankle;
            float clearance=foot.clearance;

            // 2. ON BARK. Diagonal pairs reach and hold: a climbing animal moves one fore and the opposite hind
            //    together and never lets go with three. The reach runs on the same walk position the gait does, so an
            //    animal climbing quickly reaches quickly.
            float beat=(pos/3F+(leg==0||leg==3?0:.5F))*Mth.TWO_PI;
            float reach=Mth.sin(beat);
            float barkUpper=(fore?-.95F:-.30F)+reach*.55F;
            float barkLower=(fore?.70F:1.15F)-reach*.30F;
            float barkAnkle=(fore?.40F:.20F)+reach*.25F;

            // 3. IN THE AIR. All four go OUT to the corners and hold the membrane open, and they are the only thing
            //    holding it: the fore pair forward and wide, the hind pair back and wide, and the flare brings them
            //    all forward to take the trunk.
            float land=Mth.clamp(state.phase,0,1)*air;
            float airUpper=(fore?-1.05F:.62F)+land*(fore?.55F:-1.05F);
            float airLower=(fore?.22F:.30F)+land*.55F;
            float airAnkle=(fore?.30F:-.20F)+land*.45F;

            upper[leg].xRot=groundUpper*floor+barkUpper*bark+airUpper*air;
            lower[leg].xRot=groundLower*floor+barkLower*bark+airLower*air;
            pad[leg].xRot=(groundAnkle-body.xRot*floor-clearance*.08F)*floor+barkAnkle*bark+airAnkle*air;

            // OUT TO THE SIDE: on the ground almost nothing, on bark a little (it hugs the trunk), in the air a LOT,
            // because the membrane is stretched between the wrist and the ankle and the limbs are its spars.
            upper[leg].zRot=Gait.againstRoll(body.zRot,HIP_Y,UPPER+LOWER)*floor
                    +side*(floor*(fore?.06F:.11F)+bark*.34F+air*(fore?1.02F:.84F)*(1-land*.55F))
                    +groom*side*(fore?.55F:.12F);
            upper[leg].yRot=side*(.05F+.07F*clearance/Math.max(.1F,CLEAR))*floor
                    +side*air*(fore?-.34F:.30F)
                    +ModelShapes.jitter(leg,7)*.07F;
            pad[leg].zRot=-body.zRot*floor+side*air*-.30F;
            // A hand on bark is turned to hold it, and a hand in the air is turned flat into the airflow.
            pad[leg].yRot=side*(bark*.30F+air*.22F)+ModelShapes.jitter(leg,9)*.10F;
            float shift=still*.045F*Mth.sin(t*.0132F+own*3.1F+leg*1.9F);
            upper[leg].xRot+=shift;lower[leg].xRot-=shift*1.3F;
            // ASLEEP everything folds under the body: the legs are not visible and must not stick out of the ball.
            if(asleep>0) {
                upper[leg].xRot=Mth.lerp(asleep,upper[leg].xRot,fore?-1.35F:1.45F);
                lower[leg].xRot=Mth.lerp(asleep,lower[leg].xRot,2.30F);
                upper[leg].zRot=Mth.lerp(asleep,upper[leg].zRot,side*.20F);
                pad[leg].xRot=Mth.lerp(asleep,pad[leg].xRot,-.30F);
            }
        }
        // THE HANDS. R401 asks for fingers that grip, so they do: they close on bark and on a flower, they SPLAY in the
        // air, and in the groom they are the thing the animal is using.
        for(int i=0;i<2;i++) {
            float close=bark*.55F+feeding*.45F+groom*(.30F+wash*.45F)+asleep*.60F;
            grip[i].xRot=-.14F-close*.85F+air*.30F;
            grip[i].yRot=(i==0?1:-1)*(.10F+air*.34F-close*.22F)
                    +groom*(i==0?1:-1)*.26F*Mth.sin(state.phase*Mth.TWO_PI*6);
            grip[i].zRot=(i==0?1:-1)*(air*.20F+groom*.30F*wash);
            grip[i].xScale=1+air*.18F-close*.20F;
        }
    }

    /** WHETHER THE PAINTED EYES ARE SHUT THIS FRAME, which the renderer answers by drawing the skin with the eyes shut
     *  ({@code sugar_glider_sleep.png}), as vanilla's fox does. An eye that is texels cannot close any other way, and a
     *  small animal that never blinks is a toy. Shut ASLEEP; shut for three or four ticks in every seven seconds or so,
     *  on the animal's own clock so a colony never blinks together; and SQUEEZED shut at the top of each stroke of a
     *  face wash, when the hands are over the eyes. Never while it is frozen staring at something: an alarmed glider
     *  does not take its eyes off the thing. */
    public static boolean eyesShut(SugarGliderRenderState state) {
        if(state.sleep>.5F) return true;
        if(state.alarm>.1F) return false;
        if(state.doing==MobBehaviour.Doing.GROOM&&MobAnimations.stroke(state.phase*6%1,.42F)>.75F) return true;
        float p=state.ageInTicks*.0072F+state.individual*Mth.TWO_PI*1.3F;
        return p-Mth.floor(p)>.975F;
    }

    /** A FLICK: nothing, nothing, nothing, then a sharp one. An ear driven by a sine waves like a fan; an ear driven by
     *  this sits still and then snaps, which is what an ear does. */
    private static float burst(float phase) {
        float p=phase-Mth.floor(phase);
        return p>.86F?Mth.sin((p-.86F)/.14F*Mth.PI):0;
    }
}
