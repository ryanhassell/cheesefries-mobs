package org.realisticworldgen.client;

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

/** R365, R334. THE RIVER OTTER. A LONG LINE WITH A THICK TAPERING TAIL ON THE END OF IT, and nothing else.
 *
 *  <h2>What makes it the river otter and not the sea otter of R296</h2>
 *  The two share a family and nothing a player can see. R296's animal is a barrel deeper than it is wide that floats
 *  on its back with a stone on its chest and hind flippers half its own length. This one is:
 *  <ul>
 *  <li>LONG AND LOW AND ROUND -- a tube of nearly even section from shoulder to hip, half again as long as the sea
 *      otter's barrel and much shallower, built in TWO segments so the spine can arch, because the arch is the whole
 *      of its gait and the whole of its swim;</li>
 *  <li>with a THICK TAPERING TAIL, round rather than flat, in three links that each trail the one in front -- a
 *      rudder and a counterweight, not a paddle, and the single thing that tells the two otters apart in
 *      silhouette;</li>
 *  <li>a SMALL FLATTENED HEAD held out in line with the back rather than up out of it, with a short muzzle, a plane
 *      of whiskers and two ears so small they are two texels;</li>
 *  <li>SHORT LEGS with webbed pads, and they are legs -- it runs on them -- where the sea otter's hind limbs are
 *      flippers it cannot walk on.</li>
 *  </ul>
 *
 *  <h2>The gait is a BOUND and it has to be</h2>
 *  {@link #BOUND} is both fore feet, then both hind feet gathered under the body, with the spine extending and
 *  flexing between the beats and the animal off the ground in between -- a duty of .42, which is what lets a stride
 *  of twelve units come out of limbs six long. A long-backed short-legged animal cannot walk; it humps. The spine's
 *  arch is driven off the SAME cycle the feet are, so the back gathers exactly when the hind feet land, which is the
 *  whole read of the gait. {@link #SHAMBLE} is the same animal at a dawdle: four separate beats, half the stride,
 *  never airborne.
 *
 *  The hips are BURIED inside the barrel, for the reason {@link Gait} gives and the beaver's model repeats: the belly
 *  is three texels off the ground, so a leg hinged at the belly line could not take a step at all. The hinge is at
 *  {@code BODY_Y + HIP_Y}, five and a bit texels over the sole, with links six and a half long -- a bent standing
 *  leg, and the bend is where the stride comes from.
 *
 *  <h2>The slide is judged first (R334, R365)</h2>
 *  R365's centre is the slide and R334 says animation is judged before anything else, so the slide is the state this
 *  model was built for. It is not a pose: the legs go BACK along the flanks and out of the way, the belly goes flat
 *  on the ground, the chest and head come UP -- an otter on a chute looks where it is going, which is what makes it
 *  read as play rather than as a fall -- the spine goes almost straight, and the tail trails and flicks. The whole
 *  animal drops {@link #FLAT} texels, so it is genuinely on its belly and not hovering in a lying pose. */
public final class RiverOtterModel extends RiverOtterRig {
    /** THE TWO LAND GAITS, declared as the ground each covers in one cycle, in model units. */
    public static final Gait.Cycle BOUND=new Gait.Cycle(Gait.Pattern.BOUND,Gait.BOUND_DUTY,12),
            SHAMBLE=new Gait.Cycle(Gait.Pattern.WALK,.64F,7);
    /** The walk-position divisor at its own gait, for the studio. */
    public static final float STRIDE=12/Gait.UNITS_PER_POS;

    /** Where the body rides and where the hips are buried inside it. The floor of the collision box is model y 24. */
    static final float BODY_Y=18.4F,HIP_Y=-1.2F;
    static final float UPPER=3.6F,LOWER=2.8F,PAD=1F;
    /** How high a foot lifts through a swing. Higher than the beaver's: a bound throws its feet. */
    static final float CLEAR=2.2F;
    /** Where the four hips are, fore-right, fore-left, hind-right, hind-left. Never a mirrored pair. */
    static final float[] LEG_X={2.2F,-2.4F,2.4F,-2.2F},LEG_Z={-3.6F,-3.9F,3.4F,3.7F};
    /** How far the animal drops when it is on its belly on a chute, and how far it drops to swim. */
    /** How far the animal drops when it is on its belly on a chute: EXACTLY enough to put the belly on the ground and
     *  no more. {@code BODY_Y + FLAT + 2.5} is 24, the floor of the collision box, and that is the whole derivation.
     *  At 1.8 the otter slid a texel and a half above the mud, which no render frames closely enough to show. */
    static final float FLAT=3.1F;
    static final float SWIM_DOWN=1.6F;
    /** How many links the tail is. Three: a thick base, a middle, and a tip that trails both. */
    public static final int TAIL=3;

    private final ModelPart hind,whiskers,earLeft,earRight;
    private final ModelPart[] tail=new ModelPart[TAIL];
    private final ModelPart[] upper=new ModelPart[4],lower=new ModelPart[4],paw=new ModelPart[4];
    private final Gait.Foot foot=new Gait.Foot();

    /** OT-5. How much of the entity's pitch the body takes under water (the rest is the swim wave), the largest pitch
     *  drawn, and the share of the body's pitch the neck gives back so the head leads. */
    static final float PITCH_SHARE=.8F,PITCH_MAX=60F,NECK_GIVES_BACK=.2F,NOSE_REACH=10F,TAIL_REACH=14F;

    public RiverOtterModel(ModelPart root) {
        super(root);
        hind=body.getChild("hind");
        var at=hind;
        for(int i=0;i<TAIL;i++) {at=at.getChild("tail"+i);tail[i]=at;}
        whiskers=muzzle.getChild("whiskers");
        earLeft=head.getChild("ear_left");
        earRight=head.getChild("ear_right");
        for(int i=0;i<4;i++) {
            upper[i]=body.getChild("limb"+i);
            lower[i]=upper[i].getChild("shank"+i);
            paw[i]=lower[i].getChild("pad"+i);
        }
    }

    /** The three tail links: how thick each is, how long, and where its texels are cut from. Thick at the base,
     *  tapering to a point, round rather than flat -- which is the whole of what tells this otter from R296's. */
    private static final float[] TAIL_SIZE={4,3,2},TAIL_LONG={5,5,4};
    private static final int[] TAIL_U={0,20,38},TAIL_V={14,14,14};

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE FORE HALF: shoulders and chest, five across and five deep. Nearly round, which is a swimming animal's
        // section.
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-2.5F,-2.5F,-5,5,5,7),
                PartPose.offset(0,BODY_Y,-1));
        // THE HIND HALF, hinged off it: this joint is the animal's gait. A hair wider and a hair shallower -- an
        // otter's hips are the widest part of it -- and it carries the tail.
        var hind=body.addOrReplaceChild("hind",CubeListBuilder.create().texOffs(26,0).addBox(-3,-2.4F,0,6,5,7),
                PartPose.offsetAndRotation(0,-.1F,2,-.04F,.03F,0));
        var at=hind;
        for(int i=0;i<TAIL;i++) {
            float s=TAIL_SIZE[i];
            at=at.addOrReplaceChild("tail"+i,CubeListBuilder.create().texOffs(TAIL_U[i],TAIL_V[i])
                            .addBox(-s/2,-s/2,0,Math.round(s),Math.round(s),Math.round(TAIL_LONG[i])),
                    i==0?PartPose.offsetAndRotation(0,-.2F,7,.12F,.04F,0)
                        :PartPose.offsetAndRotation(0,0,TAIL_LONG[i-1],.08F+i*.02F,(i%2==0?1:-1)*.04F,0));
        }
        // A short thick neck in line with the back: an otter's head is an extension of its body, not a thing on top.
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(54,0).addBox(-2,-2,-3,4,4,3),
                PartPose.offsetAndRotation(0,-.2F,-5,.04F,0,0));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(70,0).addBox(-2.5F,-2,-3,5,4,3),
                PartPose.offsetAndRotation(0,-.4F,-3,.05F,0,0));
        // A short blunt muzzle set low, with the whiskers on it. An otter's face without whiskers is a weasel's.
        var muzzle=head.addOrReplaceChild("muzzle",CubeListBuilder.create().texOffs(88,0).addBox(-1.5F,-1,-2,3,2,2),
                PartPose.offset(0,.6F,-3));
        muzzle.addOrReplaceChild("whiskers",ModelShapes.plane(54,10,ModelShapes.Axis.Y,-2.5F,0,-3,5,3),
                PartPose.offsetAndRotation(0,.2F,-1.4F,.20F,0,0));
        // Two ears so small they are two texels, set differently, because R334 names the mirrored pose first.
        head.addOrReplaceChild("ear_left",CubeListBuilder.create().texOffs(100,0).addBox(-1,-1,-.5F,2,2,1),
                PartPose.offsetAndRotation(1.9F,-1.9F,-.2F,0,.24F,.26F));
        head.addOrReplaceChild("ear_right",CubeListBuilder.create().texOffs(108,0).mirror().addBox(-1,-1,-.5F,2,2,1),
                PartPose.offsetAndRotation(-1.8F,-2.1F,0,0,-.20F,-.22F));
        // OT-5: THE CATCH is no longer a part of the model. What it holds is the real item in its main hand, drawn in the
        // jaws by HeldMeat.Layer along toMouth(). (The texels the old prop used, 76,10 and 92,10, stay as they were:
        // the skin is frozen.)
        // FOUR SHORT LEGS with flat webbed pads.
        int[] cols={0,16,32,48};
        for(int i=0;i<4;i++) limb(body,i,LEG_X[i],LEG_Z[i],cols[i]);
        return LayerDefinition.create(mesh,128,64);
    }

    /** One limb. As on the beaver, the thigh's BOX is drawn at the bottom of the thigh so the hinge can be buried in
     *  the barrel and the lever is the whole length of the leg. */
    private static void limb(PartDefinition body,int index,float x,float z,int col) {
        boolean front=index<2;
        // Keep the existing coat UVs. The visible wrist now reaches beyond both
        // joint centres so the paw stays joined when the limb folds to swim.
        var thigh=front?new CubeDeformation(-.30F,.46F,-.28F):new CubeDeformation(.08F,.55F,.24F);
        var wrist=new CubeDeformation(front?-.15F:.02F,(LOWER-2)*.5F+.34F,front?-.12F:.12F);
        var toes=front?new CubeDeformation(-.42F,0,-.67F):new CubeDeformation(-.17F,0,-.10F);
        var top=body.addOrReplaceChild("limb"+index,CubeListBuilder.create().texOffs(col,26)
                        .addBox(-1.5F,UPPER-3.34F,-1.5F,3,3,3,thigh),
                PartPose.offsetAndRotation(x,HIP_Y,z,ModelShapes.jitter(index,1)*.08F,
                        ModelShapes.jitter(index,2)*.12F,ModelShapes.jitter(index,3)*.07F));
        var shank=top.addOrReplaceChild("shank"+index,CubeListBuilder.create().texOffs(col,34).addBox(-1,(LOWER-2)*.5F,-1,2,2,2,wrist),
                PartPose.offsetAndRotation(0,UPPER,0,ModelShapes.jitter(index,4)*.10F,0,0));
        shank.addOrReplaceChild("pad"+index,CubeListBuilder.create().texOffs(col,40).addBox(-1.5F,0,front?-2.25F:-2.70F,3,1,4,toes),
                PartPose.offsetAndRotation(0,LOWER,0,0,ModelShapes.jitter(index,5)*.10F,0));
    }

    @Override public void setupAnim(RiverOtterRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float speed=Math.min(1,state.walkAnimationSpeed);
        float swim=Math.clamp(state.swim,0,1),slide=Math.clamp(state.slide,0,1),chase=Math.clamp(state.chase,0,1);
        boolean eating=state.doing==MobBehaviour.Doing.BROWSE;
        // OT-5. EATING IS TWO POSES. On a rock it is the haunches-and-paws BROWSE pose (eat, scaled away as the animal
        // is in the water); at the surface it floats level with the head up, working the catch (surfaceEat). The bite
        // itself is the same stroke in both.
        float eatLand=eating?1-swim:0,surfaceEat=eating?swim*Math.clamp(state.surfaced,0,1):0;
        float groom=state.doing==MobBehaviour.Doing.GROOM?1:0;
        float eat=eatLand;
        // STILL IS NOT "SLOW": it is read off the same settle band the gait is, for the reason the beaver's model
        // records at length -- an idle term applied to a leg that is holding a planted foot moves that foot.
        float still=(1-Gait.settle(speed))*(1-swim)*(1-slide)*(1-eat)*(1-groom*.85F);
        float breath=MobAnimations.breathe(t,.10F,own);

        // WHICH GAIT: a dawdle up to a third pace, a bound above it. Two patterns, two duties, two strides, which is
        // what R334 means by a walk and a run never being one cycle at two rates.
        // WHERE THE CHANGE-UP SITS is not a matter of taste either. An otter ashore bounds at anything but a crawl --
        // it has no walk, because a back this long on legs this short cannot take a four-beat step at speed -- so
        // the band is narrow and LOW. Set at a third of full pace it was never reached: a studio loop at the
        // bound's own declared rate reports a walk speed of .15, the blend came back zero, and the model drew the
        // SHAMBLE's stride over the BOUND's walk position -- one and seven tenths of a cycle in a loop meant to be
        // one, which is a gait that does not close and which the check caught as a two-unit jump at the wrap.
        var cycle=Gait.Cycle.between(Math.clamp((speed-.075F)/.05F,0,1),SHAMBLE,BOUND);
        float pos=state.walkAnimationPos;
        float drive=Gait.settle(speed)*(1-swim*.96F)*(1-slide*.98F)*(1-eat*.9F);
        float sink=Gait.sink(cycle,pos,4,UPPER+LOWER)*drive;
        float lean=Gait.roll(cycle,pos,4)*drive;
        float nose=Gait.pitch(cycle,pos,4,UPPER+LOWER)*drive;
        float gait=pos/cycle.stride();

        // The swim's own beat, which is the BODY and not the legs: a long animal swims by undulating, and the faster
        // it goes the tighter and quicker the wave.
        float rate=.16F+.16F*chase;
        float wave=t*rate+own;

        // ---- THE BODY ----
        // On the chute it goes DOWN onto its belly and nearly level; in the water it drops to the surface; ashore it
        // rides on its legs and heaves with the bound. The breath and the z scale are gated by still, because both of
        // them move the hips this body carries and a moving hip drags a planted foot.
        body.y=BODY_Y+sink*.9F+still*.16F*breath+slide*FLAT+swim*SWIM_DOWN+eat*.6F;
        // The chest comes UP on a slide -- an otter going down a bank looks where it is going, and a flat one reads as
        // a corpse -- and the bound pitches the animal with its own footfalls.
        // A SLIDE DOES NOT PITCH THE BODY. The first pass lifted the chest and lifted the hind half to keep it off the
        // ground, and the two together bowed the animal into a banana with both ends in the air. What actually comes
        // up on a chute is the NECK AND HEAD: the back lies flat on the mud from the shoulders to the tail root.
        body.xRot=nose*.05F+still*.04F*breath-eat*.55F+swim*.06F*Mth.sin(wave*2);
        // OT-5. UNDER WATER THE BODY TAKES THE ENTITY'S PITCH: SwimControl.Look keeps the pitch the swim control steers
        // it to, so an otter going down is drawn going down, nose first. At the surface it stays level (swimDeep).
        float swimDeep=swim*(1-Math.clamp(state.surfaced,0,1));
        float dive=swimDeep*Math.clamp(state.xRot,-PITCH_MAX,PITCH_MAX)*Mth.DEG_TO_RAD*PITCH_SHARE;
        body.xRot+=dive;
        // A pitched body swings its nose (8 units ahead of the pivot) or its tail (14 behind it) below the floor of its
        // own box, and a head that dips a third of a block through a river bed is the first thing a player would see. The
        // body is raised by exactly what the lower end drops.
        body.y-=Math.abs(Mth.sin(dive))*(dive>0?NOSE_REACH:TAIL_REACH);
        body.zRot=lean*.09F+still*.016F*Mth.sin(t*.023F+own*1.7F)+slide*.07F*Mth.sin(t*.20F+own);
        // No yaw off the gait: a body that yaws with its own footfalls swings every planted foot sideways.
        body.yRot=still*.030F*Mth.sin(t*.019F+own*2.3F)+swim*.11F*Mth.sin(wave);
        body.zScale=1+still*.020F*breath;

        // ---- THE SPINE: the joint that IS the gait ----
        // The arch is read off the SAME cycle the feet are, so the back gathers exactly as the hind feet land, which
        // is the whole read of a bound. In the water the same joint carries the undulation instead.
        float arch=drive*.42F*Mth.sin((gait+.22F)*Mth.TWO_PI);
        // The hind half GIVES BACK the pitch the chest took: an otter on a chute lifts its head and its BACK stays flat
        // on the mud, which is the difference between sliding and diving. Without this the rear of a sliding animal
        // is driven two texels into the bank it is sliding down -- measured, and the check called it exactly that.
        hind.xRot=-.04F+arch+swim*.16F*Mth.sin(wave*2-.7F)+eat*.34F;
        hind.yRot=.03F+swim*.13F*Mth.sin(wave-.5F)+still*.03F*Mth.sin(t*.021F+own*1.3F);
        hind.zRot=lean*.05F;

        // ---- THE TAIL: three links, each later and wider than the one in front ----
        for(int i=0;i<TAIL;i++) {
            float late=MobAnimations.lag(t,2.2F+i*1.6F);
            float share=(i+1)/(float)TAIL;
            tail[i].xRot=.14F+i*.02F
                    // THE TAIL GIVES BACK MOST OF THE SPINE'S ARCH. A bound flexes the pelvis through nearly half
                    // a radian, and a tail welded rigidly to it is swung a whole texel into the ground on every
                    // beat -- measured, and the check said so. A real tail is carried; the base takes the arch and
                    // the rest of it stays where it was.
                    -arch*.30F
                    +drive*.16F*share*Mth.sin((gait-.14F*(i+1))*Mth.TWO_PI)
                    +still*.05F*Mth.sin(late*.030F+own*(1.2F+i*.4F))
                    // On the chute the tail comes DOWN and trails on the mud: a tail carried up behind a sliding
                    // otter reads as a dog wagging, and a first pass that lifted it did exactly that.
                    -slide*.15F+eat*.10F;
            tail[i].yRot=(i%2==0?1:-1)*.04F
                    +swim*(.16F+i*.10F)*Mth.sin(wave*2-1.0F-i*.55F)
                    +slide*(.10F+i*.07F)*Mth.sin(t*.26F+own-i*.7F)
                    +still*.05F*Mth.sin(late*.024F+own*2.1F+i);
            tail[i].zRot=lean*.04F*share;
        }

        // ---- THE HEAD ----
        // Chasing, the head is LOCKED on the fish and the body works under it, which is what a pursuit looks like. On
        // a chute it is up. Eating, it is down over the fish on the rock and working fast.
        float bite=eating?MobAnimations.stroke(state.phase*8%1,.35F):0;
        // OT-5. GROOMING: the head goes round to the flank, to one side and then the other every 60 ticks, nodding as it
        // works the fur. SURFACE EATING: body level, neck -.20 and head -.25 (up, the catch held clear of the water),
        // a small roll, and the same bite stroke.
        float side=Math.clamp(Mth.sin(t*Mth.PI/60F+own)*3F,-1,1);
        neck.xRot=.04F-slide*.62F+swim*.10F-chase*.12F+eat*.40F+still*.03F*breath-dive*NECK_GIVES_BACK
                +surfaceEat*(-.20F-(.04F+swim*.10F));
        neck.yRot=still*.07F*Mth.sin(t*.020F+own*1.6F)+swim*(1-chase)*.10F*Mth.sin(wave*.5F)*(1-groom)+groom*.7F*side;
        head.xRot=.05F-slide*.34F-chase*.06F+eat*.26F+bite*.22F+still*.04F*breath
                +surfaceEat*(-.25F-.05F)+groom*.15F*Mth.sin(t*.35F+own);
        head.yRot=still*.18F*Mth.sin(t*.0145F+own*2.7F)+swim*(1-chase)*.13F*Mth.sin(wave*.5F+1.2F)*(1-groom)
                +groom*.35F*side;
        head.zRot=still*.06F*Mth.sin(t*.012F+own*3.3F)+lean*.05F+eat*.10F*Mth.sin(t*.09F+own)
                +surfaceEat*.07F*Mth.sin(t*.09F+own)+groom*.18F*side;
        muzzle.xRot=bite*.18F;
        // THE WHISKERS: an otter hunts with them, so they sweep, and they sweep hardest when it is working the water.
        whiskers.xRot=.20F+.10F*Mth.sin(t*.13F+own)+chase*.16F;
        whiskers.yRot=.07F*Mth.sin(t*.11F+own*1.7F)+chase*.10F*Mth.sin(t*.31F+own);
        earLeft.zRot=.26F+.12F*Mth.sin(t*.10F+own);
        earLeft.yRot=.24F+.09F*Mth.sin(t*.068F+own*1.9F);
        earRight.zRot=-.22F-.10F*Mth.sin(t*.086F+own*1.4F+2.1F);
        earRight.yRot=-.20F-.08F*Mth.sin(t*.077F+own*2.6F);

        // Snap the empty nose clear of a claw, flick the whiskers across and settle.
        // Leave the dive, stride and paddle alone, even on the last tick of the chase.
        if(state.recoil>0&&state.recoil<1&&!state.isBaby
                &&(state.doing==MobBehaviour.Doing.CHASE||state.doing==MobBehaviour.Doing.IDLE)) {
            float k=Math.min(state.recoil*3,(1-state.recoil)*1.5F);
            float lift=k*k*(3-2*k);
            float flick=lift*Mth.sin(state.recoil*Mth.TWO_PI);
            neck.xRot-=.23F*lift;
            head.xRot-=.18F*lift;
            head.yRot+=.32F*flick;
            head.zRot+=.20F*flick;
            whiskers.yRot+=.18F*flick;
        }

        // ---- THE LEGS ----
        for(int leg=0;leg<4;leg++) {
            boolean fore=leg<2;
            float stand=Gait.toGround(body.y,LEG_X[leg],HIP_Y,LEG_Z[leg],body.xRot,body.zRot,PAD);
            Gait.path(foot,cycle.phase(pos,leg,4),cycle.duty(),cycle.reach()*drive,stand,CLEAR*drive);
            // ON THE CHUTE the legs go BACK along the flanks and out of the way -- an otter slides with its legs
            // trailing, and a sliding animal with its legs under it would be a toboggan with a dog on it.
            if(slide>0) {
                foot.back+=slide*(fore?-3.2F:4.0F);
                foot.down-=slide*.5F;
            }
            // SWIMMING: the legs are tucked and the body does the work. The hind pair beat a little, out of phase.
            if(swim>0) {
                float beat=wave*2+(leg%2)*Mth.PI;
                foot.back+=swim*(fore?1.4F:4.35F+1.45F*Mth.sin(beat));
                foot.down-=swim*(fore?2.2F:2.55F);
            }
            // EATING on a rock: it is up on its haunches with the fore paws holding the fish.
            if(eat>0) {
                foot.back-=eat*(fore?2.2F:-1.2F);
                foot.down-=eat*(fore?3.6F:0);
            }
            Gait.intoBody(foot,body.xRot);
            Gait.solve(foot,UPPER,LOWER,!fore);
            upper[leg].xRot=foot.upper;
            lower[leg].xRot=foot.lower;
            upper[leg].zRot=Gait.againstRoll(body.zRot,HIP_Y,UPPER+LOWER)+(leg%2==0?1:-1)*(fore?.05F:.10F)
                    +slide*(leg%2==0?.20F:-.18F);
            // The pad is kept flat in the WORLD: it undoes the body's own pitch as well as the leg's.
            paw[leg].xRot=foot.ankle-body.xRot-foot.clearance*.08F;
            float pawSide=leg%2==0?1F:-1F;
            float kick=Mth.sin(wave*2+leg%2*Mth.PI);
            float paddle=swim*(1-slide);
            // Hind webs fan on the power stroke. The little forepaws fold under
            // the chest on recovery and close toward each other around a catch.
            paw[leg].xRot+=paddle*(fore?1.23F:2.56F+.44F*kick)+(fore?eat*.44F:0);
            paw[leg].yRot=pawSide*(fore?.035F+eat*.38F:-.11F-paddle*(.29F+.2F*kick));
            paw[leg].zRot=-body.zRot-upper[leg].zRot+pawSide*paddle*(fore?.38F:.16F*kick);
            upper[leg].yRot=(leg%2==0?1:-1)*(.05F+.06F*foot.clearance/Math.max(.1F,CLEAR))
                    +ModelShapes.jitter(leg,7)*.06F;
            float shift=still*.040F*Mth.sin(t*.0125F+own*3.1F+leg*1.9F);
            upper[leg].xRot+=shift;lower[leg].xRot-=shift*1.25F;
        }

        // Drop the shoulder toward the pup, look across and sweep the near web.
        // The hips follow the roll less than the chest, with the tail still driving.
        float bank=state.playBank();
        body.zRot+=.51F*bank;
        hind.zRot-=.16F*bank;
        neck.zRot-=.25F*bank;
        neck.yRot-=.23F*bank;
        head.yRot-=.21F*bank;
        neck.xRot-=.18F*bank;
        upper[0].zRot-=.38F*bank;
        paw[0].yRot+=.40F*bank;
        tail[0].yRot-=.14F*bank;
    }
}
