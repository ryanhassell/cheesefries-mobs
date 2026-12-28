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
    static final float UPPER=2.6F,LOWER=1.55F,PAD=1F;
    /** How high a foot lifts through a swing. */
    static final float CLEAR=1.2F;
    // Keep the gait solver on the four shoulder pivots in the baked layer.
    static final float[] LEG_X={2.35F,-2.35F,2.65F,-2.65F},LEG_Z={-2.15F,-2.3F,3.65F,3.8F};
    public static final int TAIL=4,TAIL_SIZE=4;
    /** The tail's S at rest, link by link: down off the rump, then curving back up. */
    private static final float[] REST_TAIL={.10F,.06F,.10F,.14F};

    private final ModelPart body,hind,neck,head,muzzle,earLeft,earRight;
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

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-3F,-2.4F,-3.5F,6F,5F,7F),PartPose.offset(0F,20.4F,-0.5F));
        var hind=body.addOrReplaceChild("hind",CubeListBuilder.create()
                .texOffs(50,0).addBox(-2.86F,-2.45F,-0.6F,6F,5F,5F),PartPose.offset(0F,-0.1F,1.5F));
        var tail0=hind.addOrReplaceChild("tail0",CubeListBuilder.create()
                .texOffs(72,0).addBox(-2F,-2F,-0.7F,4F,4F,4F),PartPose.offset(0F,-0.3F,3.7F));
        var tail1=tail0.addOrReplaceChild("tail1",CubeListBuilder.create()
                .texOffs(88,0).addBox(-2F,-2F,-0.25F,4F,4F,4F),PartPose.offsetAndRotation(0F,0F,2.55F,0.10472F,0.139626F,0F));
        var tail2=tail1.addOrReplaceChild("tail2",CubeListBuilder.create()
                .texOffs(104,0).addBox(-2F,-2F,-0.25F,4F,4F,4F),PartPose.offsetAndRotation(0F,0F,3F,0.15708F,0.15708F,0F));
        tail2.addOrReplaceChild("tail3",CubeListBuilder.create()
                .texOffs(0,12).addBox(-2F,-2F,-0.25F,4F,4F,4F),PartPose.offsetAndRotation(0F,0F,3F,0.15708F,0.226893F,0F));
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create(),PartPose.offset(0,-1F,-2.5F));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(26,0).addBox(-3.5F,-2.5F,-4F,7F,5F,5F),PartPose.ZERO);
        head.addOrReplaceChild("muzzle",CubeListBuilder.create()
                .texOffs(76,12).addBox(-1.5F,-0.9F,-1.55F,3F,2F,2F),PartPose.offset(0F,1.15F,-3.6F));
        head.addOrReplaceChild("ear_left",CubeListBuilder.create()
                .texOffs(106,12).addBox(-1.5F,-2.45F,-0.5F,3F,3F,1F),PartPose.offsetAndRotation(2.45F,-1.9F,-1.5F,-0.174533F,-0.418879F,0.314159F));
        head.addOrReplaceChild("ear_right",CubeListBuilder.create()
                .texOffs(114,12).addBox(-1.5F,-2.45F,-0.5F,3F,3F,1F),PartPose.offsetAndRotation(-2.45F,-1.9F,-1.5F,-0.15708F,0.436332F,-0.279253F));
        body.addOrReplaceChild("wing_right",CubeListBuilder.create()
                .texOffs(16,12).addBox(0.06F,-0.45F,-2.5F,1F,3F,5F),PartPose.offset(2.75F,-0.6F,0.75F));
        body.addOrReplaceChild("wing_left",CubeListBuilder.create()
                .texOffs(28,12).addBox(-1.06F,-0.45F,-2.5F,1F,3F,5F),PartPose.offset(-2.75F,-0.6F,0.75F));
        var limb0=body.addOrReplaceChild("limb0",CubeListBuilder.create()
                .texOffs(60,12).addBox(-1F,-0.3F,-1F,2F,3F,2F),PartPose.offset(2.35F,-1F,-2.15F));
        var shank0=limb0.addOrReplaceChild("shank0",CubeListBuilder.create()
                .texOffs(0,20).addBox(-1.17F,-0.45F,-1.1F,2F,2F,2F),PartPose.offset(0F,UPPER,0F));
        var pad0=shank0.addOrReplaceChild("pad0",CubeListBuilder.create()
                .texOffs(32,20).addBox(-1F,0F,-1.35F,2F,1F,2F),PartPose.offset(0F,LOWER,0F));
        pad0.addOrReplaceChild("grip0",CubeListBuilder.create()
                .texOffs(48,20).addBox(-1.2F,-0.475F,-0.9F,2F,1F,1F),PartPose.offset(0F,0.45F,-1.25F));
        var limb1=body.addOrReplaceChild("limb1",CubeListBuilder.create()
                .texOffs(68,12).addBox(-1F,-0.3F,-1F,2F,3F,2F),PartPose.offset(-2.35F,-1F,-2.3F));
        var shank1=limb1.addOrReplaceChild("shank1",CubeListBuilder.create()
                .texOffs(8,20).addBox(-0.83F,-0.45F,-1.15F,2F,2F,2F),PartPose.offset(0F,UPPER,0F));
        var pad1=shank1.addOrReplaceChild("pad1",CubeListBuilder.create()
                .texOffs(40,20).addBox(-1F,0F,-1.35F,2F,1F,2F),PartPose.offset(0F,LOWER,0F));
        pad1.addOrReplaceChild("grip1",CubeListBuilder.create()
                .texOffs(54,20).addBox(-0.8F,-0.475F,-0.9F,2F,1F,1F),PartPose.offset(0F,0.45F,-1.25F));
        var limb2=body.addOrReplaceChild("limb2",CubeListBuilder.create()
                .texOffs(40,12).addBox(-1F,-0.3F,-1F,2F,3F,3F),PartPose.offset(2.65F,-1F,3.65F));
        var shank2=limb2.addOrReplaceChild("shank2",CubeListBuilder.create()
                .texOffs(16,20).addBox(-1.23F,-0.45F,-1.15F,2F,2F,2F),PartPose.offset(0F,UPPER,0F));
        shank2.addOrReplaceChild("pad2",CubeListBuilder.create()
                .texOffs(86,12).addBox(-1F,0F,-2.05F,2F,1F,3F),PartPose.offset(0F,LOWER,0F));
        var limb3=body.addOrReplaceChild("limb3",CubeListBuilder.create()
                .texOffs(50,12).addBox(-1F,-0.3F,-1F,2F,3F,3F),PartPose.offset(-2.65F,-1F,3.8F));
        var shank3=limb3.addOrReplaceChild("shank3",CubeListBuilder.create()
                .texOffs(24,20).addBox(-0.77F,-0.45F,-1.15F,2F,2F,2F),PartPose.offset(0F,UPPER,0F));
        shank3.addOrReplaceChild("pad3",CubeListBuilder.create()
                .texOffs(96,12).addBox(-1F,0F,-2.05F,2F,1F,3F),PartPose.offset(0F,LOWER,0F));
        return LayerDefinition.create(mesh,128,64);
    }

    @Override public void setupAnim(SugarGliderRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float speed=Math.min(1,state.walkAnimationSpeed);
        float spread=Math.clamp(state.spread,0,1),climb=Math.clamp(state.climb,0,1);
        float asleep=Math.clamp(state.sleep,0,1),alarm=Math.clamp(state.alarm,0,1);
        boolean grooming=state.doing==MobBehaviour.Doing.GROOM;
        float groom=grooming?1:0;
        float feeding=state.doing==MobBehaviour.Doing.BROWSE?1:0;
        // The three poses are exclusive in the order they matter: in the air, then on bark, then on the ground.
        float air=spread,bark=climb*(1-spread),floor=Math.max(0,1-air-bark);
        // THE FLARE lifts the whole animal as its feet come forward, which is what arresting a sink IS.
        float flare=Math.clamp(state.phase,0,1)*air;
        // STILL is read off the same settle band the gait is: an idle term applied to a leg holding a planted foot
        // moves that foot, which is the note the beaver's model records at length.
        float still=(1-Gait.settle(speed))*floor*(1-asleep);
        // A hand offering is held up to the mouth. Reaching down as for blossom would bury the nose.
        float hold=state.doing==MobBehaviour.Doing.GNAW?still*Math.clamp(6*Math.min(state.phase,1-state.phase),0,1):0;
        float bite=hold>0?hold*MobAnimations.stroke(state.phase*3%1,.5F):0;
        float breath=MobAnimations.breathe(t,asleep>.5F?.055F:.16F,own);

        // ---- THE GAIT ----
        var cycle=Gait.Cycle.between(Math.clamp((speed-.06F)/.06F,0,1),SCAMPER,BOUND);
        float pos=state.walkAnimationPos;
        float drive=Gait.settle(speed)*floor*(1-asleep)*(1-groom*.9F);
        float sink=Gait.sink(cycle,pos,4,UPPER+LOWER)*drive;
        float lean=Gait.roll(cycle,pos,4)*drive;
        float nod=Gait.pitch(cycle,pos,4,UPPER+LOWER)*drive;
        float gait=pos/cycle.stride();

        // ---- THE BODY ----
        // On bark it stands the animal on end; in the air it goes FLAT and level, because a gliding animal is a plate;
        // asleep the belly settles onto the branch with the chin just above it.
        body.y=BODY_Y+sink*.9F+still*.14F*breath+asleep*(.63F+.045F*breath)+groom*-.9F-bark*2.5F-air*1.8F-flare*2.6F;
        body.xRot=nod*.05F+still*.05F*breath
                // THE CLIMB stands it up. Head DOWN is the same animal turned over, which is how it comes down a trunk.
                +bark*(state.headDown?1.32F:-1.34F)
                // In the air it is level and very slightly nose down, and the flare brings the nose UP.
                +air*(-.10F-.50F*Math.clamp(state.phase,0,1))
                +asleep*.02F+groom*-.62F+feeding*.30F
                // AT REST the shoulders come down a shade and the hips a good deal more (below), so the back is a HUMP
                // -- a glider sitting is a hunched little loaf with its head raised off it on the neck, and a level
                // back from the shoulders to the tail is the silhouette of a rat.
                +still*.08F;
        body.zRot=lean*.10F+still*.020F*Mth.sin(t*.021F+own*1.7F)
                +air*.10F*state.steer+asleep*.025F;
        body.yRot=still*.035F*Mth.sin(t*.017F+own*2.3F)+air*.06F*state.steer;
        body.zScale=1+still*.022F*breath;
        // RIDING A SHOULDER: it leans INTO the player's neck, from whichever side it is sitting on.
        if(state.riding) body.zRot+=(state.leftShoulder?-1:1)*.22F;

        // ---- THE SPINE ----
        float arch=drive*.46F*Mth.sin((gait+.20F)*Mth.TWO_PI);
        // The hump's other half: at rest the rump drops away behind the shoulders.
        hind.xRot=-.05F-.06F*still+arch
                // Settle the hips beside the chest.
                +asleep*.055F+groom*.50F+bark*-.18F+air*.08F;
        hind.yRot=.03F+still*.035F*Mth.sin(t*.019F+own*1.3F)+air*.10F*state.steer;
        hind.zRot=lean*.05F+asleep*.01F;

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
                    // Remove the upward lift so the brush can wrap around the flank.
                    -asleep*(.09F+i*.015F)
                    +groom*.34F*share;
            tail[i].yRot=ModelShapes.jitter(i,12)*.05F
                    // THE TAIL STEERS, IT DOES NOT COIL: a quarter of a radian a link summed to a turn and a half.
                    +air*(.09F+i*.05F)*state.steer
                    +still*.06F*Mth.sin(late*.029F+own*2.1F+i)
                    +groom*(.16F+i*.13F)
                    +asleep*switch(i) {case 0 -> 1.12F; case 1 -> 1.10F; case 2 -> .66F; default -> .31F;};
            tail[i].zRot=lean*.045F*share+asleep*.015F*share;
        }

        // ---- THE HEAD, THE EARS, THE EYES, THE NOSE ----
        float wash=grooming?MobAnimations.stroke(state.phase*6%1,.42F):0;
        neck.xRot=-.10F-still*.22F+still*.04F*breath
                +bark*(state.headDown?-.55F:.42F)
                -air*.09F+asleep*.06F+groom*.66F+feeding*.34F+alarm*.02F;
        neck.yRot=still*.08F*Mth.sin(t*.022F+own*1.6F)*(1-alarm)+groom*-.10F;
        head.xRot=.12F+still*.06F+still*.05F*breath
                +bark*(state.headDown?-.34F:.30F)
                // IN THE AIR THE HEAD IS UP AND LOOKING WHERE IT IS GOING, whatever the body is doing: an animal
                // gliding with its face in the airstream reads as thrown rather than as flying.
                +air*(.06F-body.xRot*.55F)
                +asleep*.08F+groom*(.42F+wash*.30F)+feeding*.30F-alarm*.12F+bite*.16F;
        head.yRot=still*.22F*Mth.sin(t*.0155F+own*2.7F)*(1-alarm)
                +asleep*.26F+groom*.26F*Mth.sin(state.phase*Mth.TWO_PI*3)
                +air*.10F*state.steer;
        head.zRot=still*.08F*Mth.sin(t*.013F+own*3.3F)+lean*.05F
                +groom*.20F*Mth.sin(state.phase*Mth.TWO_PI*3+1.1F)+asleep*.04F;
        // THE NOSE TWITCHES, fast and in bursts -- a small mammal's nose is never still for long and never moves slowly.
        // The burst is a cubed sine, so it is mostly off and then a flurry.
        float sniff=Mth.abs(Mth.sin(t*.037F+own));
        float twitch=sniff*sniff*sniff*MobAnimations.tremble(t,.9F);
        muzzle.xRot=twitch*.10F+groom*wash*.16F+feeding*.14F+bite*.11F;
        muzzle.yRot=twitch*.06F;
        muzzle.zRot=twitch*.035F;
        // THE EARS: two of them, never together, and they swivel FORWARD and go still when the animal is alarmed --
        // which is the read a player gets that it has been noticed. Asleep they lie back flat along the skull.
        float flickLeft=burst(t*.021F+own*1.9F),flickRight=burst(t*.018F+own*3.1F+1.7F);
        earLeft.zRot=.36F+.26F*flickLeft-alarm*.14F+asleep*.30F+air*.16F;
        earLeft.yRot=-.48F+.16F*Mth.sin(t*.036F+own*1.4F)*(1-alarm)+alarm*.26F+air*.30F;
        earLeft.xRot=-.16F-.22F*flickLeft-asleep*1.05F+alarm*.10F-air*.55F;
        earRight.zRot=-.32F-.24F*flickRight+alarm*.14F-asleep*.28F-air*.14F;
        earRight.yRot=.44F-.15F*Mth.sin(t*.031F+own*2.6F)*(1-alarm)-alarm*.26F-air*.28F;
        earRight.xRot=-.12F-.20F*flickRight-asleep*1.00F+alarm*.10F-air*.52F;

        if(hold>0) {
            // A little satisfied head turn on the last bite, with the ears settling one after the other.
            float relish=hold*MobAnimations.ease(Math.max(0,1-Math.abs(state.phase-.84F)/.16F));
            head.zRot+=.15F*relish;
            neck.xRot-=.08F*relish;
            earLeft.xRot-=.26F*bite;
            earRight.xRot-=.33F*relish;
        }

        // ---- THE MEMBRANE ----
        // The outer faces of the folded fur turn upward as the wrists extend.
        // Keep some thickness so the wing has a visible edge at a grazing angle.
        float open2=MobAnimations.ease(spread);
        float slack=(1-open2)*(.05F*Mth.sin(t*.09F+own)+.03F*Mth.sin(t*.14F+own*2.2F));
        wingRight.xScale=wingLeft.xScale=Mth.lerp(open2,1F,.22F);
        wingRight.yScale=wingLeft.yScale=Mth.lerp(open2,1F,1.65F);
        wingRight.zScale=wingLeft.zScale=Mth.lerp(open2,1F,1.82F);
        wingRight.zRot=-1.65F*open2+slack+air*.26F*state.steer;
        wingLeft.zRot=1.65F*open2-slack+air*.26F*state.steer;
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
            if(fore&&hold>0) {foot.back-=hold*2.1F;foot.down-=hold*2.7F+bite*.22F;}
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
            float land=Math.clamp(state.phase,0,1)*air;
            float airUpper=(fore?-.38F:.28F)+land*(fore?.55F:-1.05F);
            float airLower=(fore?-.06F:.05F)+land*.55F;
            float airAnkle=(fore?.30F:-.20F)+land*.45F;

            upper[leg].xRot=groundUpper*floor+barkUpper*bark+airUpper*air;
            lower[leg].xRot=groundLower*floor+barkLower*bark+airLower*air;
            pad[leg].xRot=(groundAnkle-body.xRot*floor-clearance*.08F)*floor+barkAnkle*bark+airAnkle*air;

            // OUT TO THE SIDE: on the ground almost nothing, on bark a little (it hugs the trunk), in the air a LOT,
            // because the membrane is stretched between the wrist and the ankle and the limbs are its spars.
            upper[leg].zRot=Gait.againstRoll(body.zRot,HIP_Y,UPPER+LOWER)*floor
                    +side*(floor*(fore?.06F:.11F)+bark*.34F-air*(fore?1.46F:1.42F)*(1-land*.44F))
                    +groom*side*(fore?.55F:.12F)+(fore?hold*side*.35F:0);
            upper[leg].yRot=side*(.05F+.07F*clearance/Math.max(.1F,CLEAR))*floor
                    +side*air*(fore?.12F:-.12F)
                    +ModelShapes.jitter(leg,7)*.07F;
            pad[leg].zRot=-body.zRot*floor+side*air*-.30F;
            // A hand on bark is turned to hold it, and a hand in the air is turned flat into the airflow.
            pad[leg].yRot=side*(bark*.30F+air*.22F)+ModelShapes.jitter(leg,9)*.10F;
            float shift=still*.045F*Mth.sin(t*.0132F+own*3.1F+leg*1.9F);
            upper[leg].xRot+=shift;lower[leg].xRot-=shift*1.3F;
            // Retract both pairs of feet under the belly.
            if(asleep>0) {
                upper[leg].xRot=Mth.lerp(asleep,upper[leg].xRot,fore?.9F:-.9F);
                lower[leg].xRot=Mth.lerp(asleep,lower[leg].xRot,fore?-1.55F:1.55F);
                upper[leg].zRot=Mth.lerp(asleep,upper[leg].zRot,side*.20F);
                pad[leg].xRot=Mth.lerp(asleep,pad[leg].xRot,fore?.65F:-.65F);
            }
        }
        // THE HANDS. R401 asks for fingers that grip, so they do: they close on bark and on a flower, they SPLAY in the
        // air, and in the groom they are the thing the animal is using.
        for(int i=0;i<2;i++) {
            float close=bark*.55F+feeding*.45F+groom*(.30F+wash*.45F)+asleep*.60F+hold*.45F+bite*.15F;
            grip[i].xRot=.05F-close*.85F+air*.30F;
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
        if(state.doing==MobBehaviour.Doing.GNAW&&state.phase>.78F&&state.phase<.91F) return true;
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
