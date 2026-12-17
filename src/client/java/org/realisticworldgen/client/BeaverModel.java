package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** R301, R334. THE BEAVER. THE TAIL IS THE SILHOUETTE and everything else is built low and long behind it.
 *
 *  <h2>What makes a beaver a beaver, before any skin</h2>
 *  <ul>
 *  <li>A FLAT PADDLE of a tail, as wide as the animal's own hips and half its length again, carried LOW and nearly
 *      level. Nothing else in the world is that shape. Two links, so the tip trails the base a beat late and the slap
 *      has a hinge in it -- and TWO TEXELS THICK at the base rather than one, which is the difference between a
 *      paddle and a broom handle when the animal is seen from the side. The first build made it a single texel and
 *      the profile silhouette read as an animal dragging a stick.</li>
 *  <li>LOW AND LONG. Eleven texels high and nineteen from nose to rump. The first build was a seven-by-seven-by-eight
 *      brick on posts and at thirty-two pixels it read as a crate; a beaver's belly is three texels off the ground
 *      and its back is one continuous line from the nose to the tail.</li>
 *  <li>A HUMPED RUMP that is the tallest and the widest part of the animal, with the chest lower and narrower in
 *      front of it. A beaver drawn as an even barrel is a capybara.</li>
 *  <li>A BLUNT HEAD carried LOW and FORWARD on a two-texel neck, with the EARS PROUD of the skull's top line so they
 *      break the outline, and a heavy square muzzle -- and the INCISORS, a plane of two orange chisels under the
 *      nose, which are the animal's whole face at distance and are the tool every one of its behaviours is done
 *      with.</li>
 *  <li>SHORT LEGS, the hind pair visibly bigger than the fore, with broad webbed hind feet. The fore paws are little
 *      hands: they hold the trunk while it cuts and they pack the mud into the dam.</li>
 *  </ul>
 *
 *  <h2>The hips are buried, and they have to be</h2>
 *  {@link Gait}'s own lesson, and this animal is the case it is written for. A beaver's belly is three texels off the
 *  ground; a leg hinged at the belly line has a three-texel lever and cannot put a foot anywhere except straight
 *  under itself, so the stride would have to be nothing. The hinges are therefore up INSIDE the barrel at
 *  {@code BODY_Y + HIP_Y}, six and a half texels over the sole, while the links are seven and a bit long -- so the
 *  standing leg is BENT, which is where the slack for a stride comes from, and the drawn boxes start low enough down
 *  that what shows below the belly is the short stout shank a beaver actually walks on.
 *
 *  <h2>The gaits, and why there are two and not one</h2>
 *  {@link #WADDLE} is the land gait and it is a PLOD: four separate beats in lateral sequence, a high duty so three
 *  feet are down at any moment, and a short stride, because the legs are short. The whole character of it is the ROLL
 *  a high duty forces -- a body handed from one foot to the other without ever being carried by both has to lean over
 *  each one in turn -- and that roll is read back off the footfalls by {@link Gait#roll} rather than keyed, so it
 *  cannot drift out of step with the feet.
 *
 *  {@link #HAULING} is the same animal dragging a log in its teeth, and it is a DIFFERENT gait rather than the same
 *  one slowed: a shorter stride, a higher duty still, and the body carried lower and further forward, which is what
 *  an animal pulling a weight does. R334 is explicit that a walk and a run are two patterns and never one cycle at
 *  two rates, and this is the same argument for a load.
 *
 *  In the water the legs stop being legs: the hind feet beat alternately and only backwards, the fore paws are tucked
 *  under the chin where a beaver keeps them, and the tail sculls -- which has to look completely different from the
 *  land gait, because a beaver ashore and a beaver swimming are the two ways a player ever sees one.
 *
 *  <h2>Every behaviour R301 names has its own pose</h2>
 *  GNAWING sits the animal up on its haunches with the tail flat on the ground behind it as the third leg of a tripod
 *  -- which is how a beaver actually braces -- both fore paws on the trunk, and the head driving in on a hard beat
 *  with a slow recovery. BUILDING is down on all fours with the fore paws packing and the head shoving. HAULING
 *  carries the log in the TEETH, level however far the head goes down under it. And the SLAP drives the paddle at the
 *  water on the first frame with the animal rearing under it -- one hard frame and a long recovery, which is why it
 *  is not eased in, and why {@link #SLAP_DOWN} is capped by the ground rather than by taste. */
public final class BeaverModel extends EntityModel<BeaverRenderState> {
    /** THE TWO LAND GAITS, each declared as the GROUND IT COVERS in one cycle, in model units, from which
     *  {@link Gait} derives both the walk-position divisor and the distance a planted foot must travel. Nine units is
     *  as far as this animal's legs can honestly carry it: at a duty of .68 the foot travels 6.1 under a hip with 3.3
     *  texels of slack in it, which is the whole of what the buried hip above bought. */
    public static final Gait.Cycle WADDLE=new Gait.Cycle(Gait.Pattern.WALK,.68F,9),
            HAULING=new Gait.Cycle(Gait.Pattern.WALK,.76F,7);
    /** The walk-position divisor at its ordinary gait, for the studio. */
    public static final float STRIDE=9/Gait.UNITS_PER_POS;

    /** Where the body rides and where the hips are BURIED inside it. The floor of the collision box is model y 24, so
     *  the hips sit 6.4 texels over the sole while the links are 7.2 long: a bent standing leg, and 3.3 texels of
     *  reach for the stride. Half a texel wrong here and the animal walks in the ground. */
    static final float BODY_Y=18F,HIP_Y=-1.4F;
    /** The fore limb and the hind limb, which are NOT the same animal: a beaver's hind legs are bigger than its fore
     *  legs and carry a webbed foot twice the size of its hand. Both sum to 7.2 over a one-texel pad. */
    static final float FORE_UPPER=3.8F,FORE_LOWER=3.4F,PAW=1F;
    static final float HIND_UPPER=4.2F,HIND_LOWER=3.0F,WEB=1F;
    /** How high a foot lifts clear through a swing. Low: a beaver scuffs. */
    static final float CLEAR=1.6F;
    /** Where the four hips are, counted fore-right, fore-left, hind-right, hind-left, relative to the body pivot.
     *  Never a mirrored pair: R334's first named fault is a symmetric pose, and four legs is where it shows. */
    static final float[] LEG_X={2.7F,-2.9F,3.3F,-3.1F},LEG_Z={-3.0F,-3.3F,4.2F,4.5F};
    /** How far the animal sits up on its haunches to gnaw, in radians, and how far the tail drops to prop it. */
    static final float SIT=.92F,PROP=.55F;
    /** How far the tail drives DOWN onto the water for a slap. Capped by the ground and not by taste: the hinge is
     *  five texels over the floor of the collision box and the tail is nine long, so anything past this puts the
     *  paddle through the ground -- measured, at .72, as two texels of tail underground. */
    static final float SLAP_DOWN=.55F;
    /** The three rows of the skin the four limbs are cut from: thigh, shank, foot. */
    static final int LIMB_V=24,SHANK_V=34,FOOT_V=42;
    /** How far it swims below the pose it walks in: a swimming beaver rides with its back at the surface and its legs
     *  trailing, which is well under a standing one. */
    static final float SWIM_DOWN=2.2F;

    private final ModelPart body,rump,tail,tailTip,neck,head,muzzle,incisors,earLeft,earRight,log;
    private final ModelPart[] upper=new ModelPart[4],lower=new ModelPart[4],paw=new ModelPart[4];
    private final Gait.Foot foot=new Gait.Foot();

    public BeaverModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        rump=body.getChild("rump");
        tail=rump.getChild("tail");
        tailTip=tail.getChild("tail_tip");
        neck=body.getChild("neck");
        head=neck.getChild("head");
        muzzle=head.getChild("muzzle");
        incisors=muzzle.getChild("incisors");
        earLeft=head.getChild("ear_left");
        earRight=head.getChild("ear_right");
        log=head.getChild("log");
        for(int i=0;i<4;i++) {
            upper[i]=body.getChild("limb"+i);
            lower[i]=upper[i].getChild("shank"+i);
            paw[i]=lower[i].getChild("foot"+i);
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE CHEST: seven across, six deep, seven long -- lower and narrower than the rump, which is the proportion
        // that makes the animal a beaver rather than a barrel on legs.
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-3.5F,-3.5F,-4.35F,7,6,7,new CubeDeformation(.18F,.44F,.58F)),
                PartPose.offset(0,BODY_Y,-1));
        // THE RUMP: the tallest and widest part of the animal, and the thing the tail comes off. It stands a texel
        // over the chest's back line, which is the hump.
        var rump=body.addOrReplaceChild("rump",CubeListBuilder.create().texOffs(32,0).addBox(-4,-4,-.42F,8,7,5,new CubeDeformation(.14F,.08F,.48F)),
                PartPose.offsetAndRotation(0,-.27F,3,-.05F,0,0));
        // The paddle narrows and thins at the second hinge.
        var tail=rump.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(0,16).addBox(-4,-1,-.37F,8,2,5,new CubeDeformation(-.42F,-.23F,.25F)),
                PartPose.offsetAndRotation(0,1.1F,4.65F,.10F,.03F,0));
        tail.addOrReplaceChild("tail_tip",CubeListBuilder.create().texOffs(28,16).addBox(-3,-.5F,-.65F,6,1,4,new CubeDeformation(.26F,.02F,.38F)),
                PartPose.offsetAndRotation(0,0,5,.06F,-.04F,0));
        // A neck two texels long: a beaver's head sits ON its shoulders and in line with its back.
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(108,0).addBox(-2.5F,-2.5F,-1.8F,5,5,2,new CubeDeformation(.42F,.24F,.45F)),
                PartPose.offsetAndRotation(0,-1.48F,-4,.06F,0,0));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(88,0).addBox(-3,-3,-3,6,6,3,new CubeDeformation(.23F,-.2F,.67F)),
                PartPose.offsetAndRotation(0,-.61F,-1.68F,.05F,0,0));
        // A heavy square muzzle, set LOW and forward, with the chisels under it.
        var muzzle=head.addOrReplaceChild("muzzle",CubeListBuilder.create().texOffs(50,16).addBox(-2,-1.5F,-2,4,3,2),
                PartPose.offset(0,.90F,-3.34F));
        // THE INCISORS. Two orange chisels on a plane under the nose -- the animal's whole face at distance. A plane
        // rather than boxes: they are two texels tall and a box would be four faces of nothing. They hang ONE texel
        // below the muzzle and no more: at two the chisels came within a texel of the ground and the check counted
        // them as a fifth planted FOOT, travelling at the head's rate rather than a leg's, which failed the walk.
        muzzle.addOrReplaceChild("incisors",ModelShapes.plane(64,16,ModelShapes.Axis.Z,-1.5F,0,0,3,2),
                PartPose.offsetAndRotation(0,.5F,-2.05F,.06F,0,0));
        // Two small round ears PROUD OF THE SKULL, so they break the top outline, and deliberately not a pair:
        // different offsets and different rests, because R334 names the mirrored pose first.
        head.addOrReplaceChild("ear_left",CubeListBuilder.create().texOffs(72,16).addBox(-1,-1,-.5F,2,2,1),
                PartPose.offsetAndRotation(2.3F,-2.88F,-1.27F,0,.22F,.24F));
        head.addOrReplaceChild("ear_right",CubeListBuilder.create().texOffs(80,16).mirror().addBox(-1,-1,-.5F,2,2,1),
                PartPose.offsetAndRotation(-2.2F,-2.96F,-1.15F,0,-.18F,-.20F));
        // THE LOG IT IS CARRYING, in its teeth, shown only while it is hauling. R301's whole middle clause is an
        // animal walking about with a piece of a tree in its mouth, and this is that piece.
        head.addOrReplaceChild("log",CubeListBuilder.create().texOffs(62,0).addBox(-1.5F,-1.5F,-5,3,3,9),
                PartPose.offsetAndRotation(0,.85F,-4.15F,0,.30F,.06F));
        // FOUR LEGS, three parts each, hind visibly bigger than fore, every one given its own rest angle.
        limb(body,0,LEG_X[0],LEG_Z[0],FORE_UPPER,FORE_LOWER,3,3,3,0);
        limb(body,1,LEG_X[1],LEG_Z[1],FORE_UPPER,FORE_LOWER,3,3,3,14);
        limb(body,2,LEG_X[2],LEG_Z[2],HIND_UPPER,HIND_LOWER,4,4,5,28);
        limb(body,3,LEG_X[3],LEG_Z[3],HIND_UPPER,HIND_LOWER,4,4,5,48);
        return LayerDefinition.create(mesh,128,64);
    }

    /** One limb: thigh, shank and foot. THE THIGH'S BOX IS DRAWN AT THE BOTTOM OF THE THIGH, not at its pivot, so the
     *  hinge can sit up inside the barrel where a hip belongs while what a player sees below the belly is a short
     *  stout leg. Same geometry at rest, same texels, and a lever long enough to take a step with. The foot is a flat
     *  pad -- a hand in front, a webbed paddle behind -- so the sole lies on the ground however the leg is bent. */
    private static void limb(PartDefinition body,int index,float x,float z,float upper,float lower,
                             int wide,int deep,int footDeep,int col) {
        var top=body.addOrReplaceChild("limb"+index,CubeListBuilder.create().texOffs(col,LIMB_V)
                        .addBox(-wide/2F,upper-3.45F,-deep/2F,wide,3,deep,new CubeDeformation(-.1F,.55F,-.05F)),
                PartPose.offsetAndRotation(x,HIP_Y,z,ModelShapes.jitter(index,1)*.07F,
                        ModelShapes.jitter(index,2)*.11F,ModelShapes.jitter(index,3)*.06F));
        var shank=top.addOrReplaceChild("shank"+index,CubeListBuilder.create().texOffs(col,SHANK_V)
                        .addBox(-(wide-1)/2F,0,-(deep-1)/2F,wide-1,Math.round(lower),deep-1,new CubeDeformation(0,.59F,0)),
                PartPose.offsetAndRotation(0,upper,0,ModelShapes.jitter(index,4)*.09F,0,0));
        shank.addOrReplaceChild("foot"+index,CubeListBuilder.create().texOffs(col,FOOT_V)
                        .addBox(-wide/2F,0,-footDeep+1.5F,wide,1,footDeep,new CubeDeformation(index<2?-.33F:-.35F,0,-.16F)),
                PartPose.offsetAndRotation(0,lower,0,0,ModelShapes.jitter(index,5)*.09F,0));
    }

    @Override public void setupAnim(BeaverRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float speed=Math.min(1,state.walkAnimationSpeed);
        float haul=Mth.clamp(state.haul,0,1),work=Mth.clamp(state.work,0,1);
        float slap=Mth.clamp(state.slap,0,1),swim=Mth.clamp(state.swim,0,1);
        boolean gnawing=state.doing==MobBehaviour.Doing.GNAW;
        float sit=gnawing?work:0;                       // only gnawing sits up; building stays on all fours
        float pack=state.doing==MobBehaviour.Doing.BUILD?work:0;
        // STILL IS NOT "SLOW". It is read off the SAME settle band the gait is, because an animal walking at a tenth
        // of a block a tick has a walk speed of .09 and would otherwise be judged nine tenths still -- and the
        // resting weight shift, applied to a leg holding a planted foot, then moves that foot a quarter of a texel
        // through its own stance. Measured: the check called it a skate, and it was right.
        float still=(1-Gait.settle(speed))*(1-sit)*(1-swim);
        float breath=MobAnimations.breathe(t,.085F,own);

        // WHICH GAIT. A loaded beaver takes shorter, flatter steps, and the change is the whole gait -- pattern, duty
        // and stride together -- rather than the same cycle played slowly.
        var cycle=Gait.Cycle.between(haul,WADDLE,HAULING);
        float pos=state.walkAnimationPos;
        // Sitting up, swimming and slapping all take the feet off the ground, so they scale the whole gait away and
        // the legs settle onto their standing pose rather than pedalling in mid-air.
        float drive=Gait.settle(speed)*(1-sit*.97F)*(1-swim*.95F);
        float sink=Gait.sink(cycle,pos,4,FORE_UPPER+FORE_LOWER)*drive;
        float lean=Gait.roll(cycle,pos,4)*drive;
        float nose=Gait.pitch(cycle,pos,4,FORE_UPPER+FORE_LOWER)*drive;
        float gait=pos/cycle.stride();

        // ---- THE BODY ----
        // THE BREATH IS GATED BY still, and that is not taste. The studio's loop advances the CLOCK across a cycle
        // as well as the gait, so a clock-driven term does not come back to where it started at the wrap -- and a
        // breath that lifts the barrel a fifth of a texel then moves every planted foot on that one frame, which
        // the check reads as a foot travelling at a different rate, because it is. A walking animal's breath is
        // swamped by its own gait in any case; what is left is the resting animal, where it is the whole point.
        // Sitting up lifts the front of the animal onto its haunches; hauling drops it and leans it into the load;
        // swimming drops the whole thing to the surface; the slap rears it. One axis, written together so they add.
        body.y=BODY_Y+sink*1.1F+still*.22F*breath-sit*2.6F+haul*.2F+swim*SWIM_DOWN-slap*1.2F;
        body.xRot=nose*.06F+still*.05F*breath-sit*SIT+haul*.05F-slap*.18F+swim*.06F;
        // THE ROLL IS THE WADDLE. Read off the footfalls, so it cannot drift out of step with them, and big: a high
        // duty on short legs is a body leaning over each foot in turn, and that lean IS what a waddle looks like.
        body.zRot=lean*.14F*(1-swim)+still*.014F*Mth.sin(t*.021F+own*1.7F);
        // NO YAW OFF THE GAIT. A body that yaws with its own footfalls swings every planted foot sideways by the
        // yaw times the leg's own reach -- a quarter of a texel here -- and the check reads that as a foot that does
        // not travel at a constant rate, because it does not. Yaw is for the idle and for the water only.
        body.yRot=still*.026F*Mth.sin(t*.017F+own*2.3F)+swim*.07F*Mth.sin(t*.13F+own);
        // Gated by still for the same reason the breath above is: a body scaled in z moves every hip it carries along z
        // with it, so a chest swelling under a walking animal drags its planted feet by a texel a cycle.
        body.zScale=1+still*.016F*breath;
        // The rump answers the chest a beat late, which is what makes the hump read as loose flesh over a skeleton.
        float late=MobAnimations.lag(t,2.5F);
        rump.xRot=-.05F+.035F*MobAnimations.breathe(late,.085F,own)+sit*.22F-haul*.05F;
        rump.zRot=lean*.05F;

        // ---- THE TAIL: the silhouette, and it never stops ----
        // At rest it lies nearly level and drifts from side to side far too slowly to watch. Sitting up it comes DOWN
        // and flat to prop the animal -- a beaver braces on its tail like a third leg, and without it the sitting
        // pose falls over. Swimming it sculls. The slap drives it at the water on frame one.
        float scull=swim*.42F*Mth.sin(t*.22F+own);
        tail.xRot=.10F+sit*PROP+haul*.06F-slap*SLAP_DOWN+.06F*Mth.sin(t*.035F+own*1.3F)
                +drive*.09F*Mth.sin(gait*Mth.TWO_PI);
        tail.yRot=.03F+scull+still*.07F*Mth.sin(t*.024F+own*2.1F)+lean*.12F;
        tail.zRot=lean*.09F;
        // The tip trails the base: the secondary motion R334 asks for, and the thing that keeps a flat plate from
        // reading as a board nailed on.
        float tailLate=MobAnimations.lag(t,3.2F);
        tailTip.xRot=.05F+.05F*Mth.sin(tailLate*.035F+own*1.3F)+slap*.14F+drive*.07F*Mth.sin((gait-.18F)*Mth.TWO_PI);
        tailTip.yRot=-.04F+swim*.34F*Mth.sin(tailLate*.22F+own)+still*.06F*Mth.sin(tailLate*.024F+own*2.1F);

        // ---- THE HEAD ----
        // Gnawing: the head drives IN on a hard beat and comes back slowly, which is a stroke and not a sine, and it
        // lands on the server's own phase so the chips fly on the right tick. Hauling: down, because the log is in
        // its teeth and it is looking where it is going under it.
        float bite=gnawing?MobAnimations.stroke(state.phase*6%1,.30F)*work:0;
        float shove=pack*MobAnimations.stroke(state.phase*4%1,.35F);
        neck.xRot=.06F-sit*.30F+haul*.10F+pack*.12F-swim*.22F+.03F*breath;
        neck.yRot=still*.05F*Mth.sin(t*.019F+own*1.6F);
        head.xRot=.05F+bite*.34F+shove*.18F-sit*.12F+haul*.05F-swim*.16F+.04F*breath-slap*.22F;
        head.yRot=still*.14F*Mth.sin(t*.0135F+own*2.7F)*(1-haul)+swim*.10F*Mth.sin(t*.06F+own);
        head.zRot=still*.05F*Mth.sin(t*.011F+own*3.3F)+lean*.06F;
        // The muzzle works with the teeth: the whole face pushes into the wood.
        muzzle.xRot=bite*.20F+shove*.12F;
        muzzle.zScale=1+bite*.10F;
        // THE CHISELS. Always out -- a beaver's teeth are -- but they OPEN with the bite, which is the one frame a
        // player can see the animal actually cutting in.
        incisors.xRot=.06F+bite*.42F;
        // An ear apiece, on their own clocks, never together. R334 lists an ear as one of the four things a resting
        // animal must have and it is the cheapest of them.
        earLeft.zRot=.24F+.13F*Mth.sin(t*.095F+own)+slap*.18F;
        earLeft.yRot=.22F+.10F*Mth.sin(t*.062F+own*1.9F);
        earRight.zRot=-.20F-.11F*Mth.sin(t*.081F+own*1.4F+2.1F)-slap*.15F;
        earRight.yRot=-.18F-.09F*Mth.sin(t*.071F+own*2.6F);

        // ---- THE LOG IN ITS TEETH ----
        log.visible=haul>.35F;
        // The branch stays LEVEL however far the animal has its head down under it: a dragged log rides on the ground
        // behind, and one that followed the head would be driven through it.
        log.xRot=-(head.xRot+neck.xRot+body.xRot)+.08F;
        log.yRot=.30F+.05F*Mth.sin(t*.05F+own);
        log.zRot=.06F+drive*.05F*Mth.sin(gait*Mth.TWO_PI);

        // ---- THE LEGS, SOLVED FROM WHERE THE FEET MUST BE ----
        for(int leg=0;leg<4;leg++) {
            boolean fore=leg<2;
            float up=fore?FORE_UPPER:HIND_UPPER,down=fore?FORE_LOWER:HIND_LOWER,pad=fore?PAW:WEB;
            float stand=Gait.toGround(body.y,LEG_X[leg],HIP_Y,LEG_Z[leg],body.xRot,body.zRot,pad);
            Gait.path(foot,cycle.phase(pos,leg,4),cycle.duty(),cycle.reach()*drive,stand,CLEAR*drive);
            // SITTING UP: the fore paws come off the ground entirely and go onto the trunk, and the hind feet gather
            // under the animal. That is a stance, not a step, which is why the gait was scaled away first.
            if(fore) {
                foot.back-=sit*3.2F+pack*1.3F-bite*1.1F;
                foot.down-=sit*7.0F+pack*1.0F;
            } else {
                foot.back+=sit*1.6F;
            }
            // SWIMMING: the legs trail and the hind feet beat, alternately and only backwards -- a webbed foot pushes
            // on the down-stroke and feathers on the way forward, and one that swung both ways would read as
            // pedalling.
            if(swim>0) {
                float beat=t*.24F+own+(leg%2)*Mth.PI;
                foot.back+=swim*(fore?1.4F:2.6F+1.8F*Math.max(0,Mth.sin(beat)));
                foot.down-=swim*(fore?2.4F:1.4F);
            }
            Gait.intoBody(foot,body.xRot);
            Gait.solve(foot,up,down,!fore);
            upper[leg].xRot=foot.upper;
            lower[leg].xRot=foot.lower;
            upper[leg].zRot=Gait.againstRoll(body.zRot,HIP_Y,up+down)+(leg%2==0?1:-1)*(fore?.06F:.12F);
            // The sole is kept flat IN THE WORLD, not in the body: the pad undoes the body's own pitch AND the whole
            // roll the leg above it is carrying, or it tilts with every heave of the barrel and the check measures
            // the tilt as skate -- which it is, because the lowest texel of a tilted pad moves.
            paw[leg].xRot=foot.ankle-body.xRot-foot.clearance*.10F;
            float side=leg%2==0?1:-1;
            float fan=swim*(.5F+.5F*Mth.sin(t*.17F+own+leg*Mth.PI));
            paw[leg].zRot=-body.zRot-upper[leg].zRot;
            paw[leg].xRot+=swim*(fore?1.05F:2.12F)+fan*.42F;
            paw[leg].yRot=side*(fore?.16F*work:-.11F-.34F*fan);
            upper[leg].yRot=(leg%2==0?1:-1)*(.04F+.05F*foot.clearance/Math.max(.1F,CLEAR))
                    +ModelShapes.jitter(leg,7)*.05F;
            // The weight shift at rest, off the beat and different on every leg: nearly the only thing a standing
            // beaver does, and without it the animal is furniture.
            float shift=still*.035F*Mth.sin(t*.0115F+own*3.1F+leg*1.9F);
            upper[leg].xRot+=shift;lower[leg].xRot-=shift*1.2F;
        }
    }
}
