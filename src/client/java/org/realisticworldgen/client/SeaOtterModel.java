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

/** R296, FOURTH PASS: THE SEA OTTER, REBUILT FROM NOTHING.
 *
 *  Reported from play: "sea otter is very bad it needs to be completely redone". The third pass was a barrel with a small
 *  dark head and splayed boards for flippers, and on its back it read as a heap of parts. This is a new animal, built to
 *  the river otter's standard as the animal it actually is:
 *  <ul>
 *  <li>A HEAVY ROUND BODY -- the chest eight across and seven deep, the belly nine across and eight deep and bulging on its
 *      underside, the rump tapering -- in two segments hinged at the waist, so the spine can arch in the bound, undulate in
 *      the swim and curl in sleep. The river otter's is five across: this one is the heaviest otter there is.</li>
 *  <li>NO NECK TO SPEAK OF: a neck as thick as the shoulders, and on it a BIG ROUND HEAD, six across and five long, with a
 *      BLUNT FACE -- a short broad muzzle, a leather nose pad, a lower jaw that works, a plane of long pale whiskers and two
 *      small ears set low on the sides.</li>
 *  <li>SHORT FORELIMBS with mitten paws, jointed at the elbow so the paws come together on the chest.</li>
 *  <li>HIND FLIPPERS: a short leg ending in a broad webbed paddle -- a heel and a web that flares wider than it -- that
 *      trails behind it in the water and stands up out of it when it floats.</li>
 *  <li>A SHORT FLAT TAIL in three links, flattened and broad at the root.</li>
 *  </ul>
 *
 *  <h2>It lives on its back, so the back is the frame everything is written in</h2>
 *  The roll onto its back is {@code body.zRot}, about the body's own long axis through the middle of the chest, so the
 *  animal rolls in place. Everything else is a child of the body and is posed in the BODY'S frame: "toward the belly" is
 *  {@code +y} and "nose toward the belly" is {@code +xRot} whichever way up the animal is. On its back the belly faces the
 *  sky, so flexing the neck toward the belly LIFTS the head out of the water, and the paws folded onto the belly are paws
 *  on its chest. Nothing is rotated on the pose stack.
 *
 *  <h2>Every state is a weighted sum of eased scalars</h2>
 *  Three regimes -- on its back in the water, belly down in the water, and ashore -- each give every joint an angle, and
 *  the pose is their sum weighted by how far the otter is into each; within a regime each behaviour (paddling, grooming,
 *  cracking a shell, eating, sleeping, the alarm, the dive) adds its own term by its own eased amount. So any state
 *  cross-fades into any other and nothing can jump between frames. */
public final class SeaOtterModel extends EntityModel<SeaOtterRenderState> {
    /** THE TWO LAND GAITS, by the ground each covers in one cycle, in model units. A sea otter ashore is slow and humps. */
    public static final Gait.Cycle BOUND=new Gait.Cycle(Gait.Pattern.BOUND,Gait.BOUND_DUTY,10),
            SHAMBLE=new Gait.Cycle(Gait.Pattern.WALK,.66F,6);

    /** Where the chest's middle rides: lying or floating (the chest's back on the floor of the box), and standing on its
     *  legs ashore. The floor of the collision box is model y 24. */
    static final float LIE_Y=20.5F,BELLY_Y=19.4F,STAND_Y=18.2F;
    /** Fore limb: shoulder, upper arm, forearm, paw. Hind limb: hip, thigh, shank, sole. */
    static final float SHOULDER_X=3.2F,SHOULDER_Y=2.2F,SHOULDER_Z=-4.6F,ARM=2.5F,FOREARM=2F,PAW=1F;
    static final float HIP_X=3.1F,HIP_Y=1.6F,HIP_Z=5.4F,THIGH=2F,SHANK=2F,SOLE=1F;
    static final float CLEAR=1.8F;
    /** The lowest point of the animal, below the chest's middle, when it is pitched: the chest, the head and the rear. */
    static final float CHEST_DOWN=4.6F,HEAD_REACH=12F,HEAD_DOWN=3F,TAIL_REACH=17F,TAIL_DOWN=3F;

    private final ModelPart body,hips,neck,head,muzzle,nose,jaw,whiskers,stone,wrap,held,clam,urchin,crab;
    private final ModelPart[] ear=new ModelPart[2],frond=new ModelPart[2],tail=new ModelPart[3];
    private final ModelPart[] arm=new ModelPart[2],forearm=new ModelPart[2],paw=new ModelPart[2];
    private final ModelPart[] thigh=new ModelPart[2],shank=new ModelPart[2],foot=new ModelPart[2],web=new ModelPart[2];
    private final Gait.Foot step=new Gait.Foot();

    public SeaOtterModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        hips=body.getChild("hips");
        neck=body.getChild("neck");
        head=neck.getChild("head");
        muzzle=head.getChild("muzzle");
        nose=muzzle.getChild("nose");
        jaw=muzzle.getChild("jaw");
        whiskers=muzzle.getChild("whiskers");
        for(int s=0;s<2;s++) {
            ear[s]=head.getChild("ear"+s);
            arm[s]=body.getChild("arm"+s);
            forearm[s]=arm[s].getChild("forearm"+s);
            paw[s]=forearm[s].getChild("paw"+s);
            thigh[s]=hips.getChild("thigh"+s);
            shank[s]=thigh[s].getChild("shank"+s);
            foot[s]=shank[s].getChild("foot"+s);
            web[s]=foot[s].getChild("web"+s);
        }
        var at=hips;
        for(int i=0;i<3;i++) {at=at.getChild("tail"+i);tail[i]=at;}
        stone=body.getChild("stone");
        wrap=body.getChild("wrap");
        frond[0]=wrap.getChild("frond0");
        frond[1]=frond[0].getChild("frond1");
        held=body.getChild("held");
        clam=held.getChild("clam");
        urchin=held.getChild("urchin");
        crab=held.getChild("crab");
    }

    /** GOLD PASS (2026-11-10, design/gold-pass/sea_otter-detail.md): the same 27 parts on the same pivots, 14 of them in new
     *  boxes. The chest is one full-section box the neck sinks into; the neck is four long with its rear 1.9 always buried;
     *  the skull runs two units BEHIND its pivot, so the neck's front plane always cuts it and no wedge opens at any pitch;
     *  the limbs are thicker, never longer, so every gait and ground constant holds. */
    public static LayerDefinition createBodyLayer() {return layer(false);}
    /** THE PUP, on the same skeleton and the same animation, drawn at {@code SeaOtterRenderer.PUP_SCALE}: a real round
     *  head eight across with no cheek box, the muzzle and ears moved to it, small soft webs and a stub of a tail tip. */
    public static LayerDefinition createPupLayer() {return layer(true);}
    private static LayerDefinition layer(boolean pup) {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE CHEST: one box of the full section, so the neck sinks into a bigger face on every side.
        var body=root.addOrReplaceChild("body",CubeListBuilder.create()
                        .texOffs(0,0).addBox(-4,-3.5F,-8,8,7,8),
                PartPose.offset(0,LIE_Y,0));
        // THE BELLY AND RUMP, hinged at the waist. The belly is the widest and deepest thing on the animal and bulges on
        // its underside -- which is the side a floating otter shows the sky. It laps a unit into the chest so the waist
        // never opens when the spine bends, and its back sits a tenth under the chest's so the two never fight.
        var hips=body.addOrReplaceChild("hips",CubeListBuilder.create()
                        .texOffs(32,0).addBox(-4.5F,-3.4F,-1,9,8,5)
                        .texOffs(60,0).addBox(-4,-3.2F,4,8,7,4),
                PartPose.offset(0,0,0));
        // THE TAIL: short, flat and broad at the root, three links each trailing the one before.
        var t0=hips.addOrReplaceChild("tail0",CubeListBuilder.create().texOffs(106,0).addBox(-2.5F,-1.5F,0,5,3,4),
                PartPose.offset(0,-1.4F,7.6F));
        var t1=t0.addOrReplaceChild("tail1",CubeListBuilder.create().texOffs(44,15).addBox(-2,-1,0,4,2,3),
                PartPose.offset(0,.1F,3.6F));
        t1.addOrReplaceChild("tail2",pup?CubeListBuilder.create().texOffs(44,20).addBox(-1.5F,-1,0,3,2,2)
                        :CubeListBuilder.create().texOffs(44,20).addBox(-1.5F,-.5F,0,3,1,2),
                PartPose.offset(0,.2F,2.7F));
        // THE NECK, as thick as the shoulders and four long, its rear 1.9 always inside the chest.
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(84,0).addBox(-3.5F,-2.6F,-2.5F,7,6,4),
                PartPose.offset(0,-.8F,-7.6F));
        // The skull, two units of it behind the pivot, and the round cheeks that make the face broader below than the
        // crown is above: the blunt face. The pup's is a ball on its shoulders, with no cheek box.
        var head=neck.addOrReplaceChild("head",pup?CubeListBuilder.create().texOffs(96,27).addBox(-4,-3.9F,-6,8,7,8)
                        :CubeListBuilder.create().texOffs(0,15).addBox(-3,-2.7F,-5,6,5,7)
                        .texOffs(26,15).addBox(-3.5F,-.2F,-4.6F,7,3,2),
                PartPose.offset(0,-.3F,-1.6F));
        var muzzle=head.addOrReplaceChild("muzzle",CubeListBuilder.create().texOffs(26,20).addBox(-2,-1,-2,4,3,2),
                pup?PartPose.offset(0,.9F,-5.6F):PartPose.offset(0,.7F,-4.6F));
        muzzle.addOrReplaceChild("nose",CubeListBuilder.create().texOffs(106,8).addBox(-1,0,-1,2,1,1),
                PartPose.offset(0,-1.1F,-1.5F));
        muzzle.addOrReplaceChild("jaw",CubeListBuilder.create().texOffs(106,11).addBox(-1.5F,0,-1.8F,3,1,2),
                PartPose.offset(0,1.2F,-.1F));
        muzzle.addOrReplaceChild("whiskers",ModelShapes.plane(58,15,ModelShapes.Axis.Y,-4.5F,0,-1.8F,9,3),
                PartPose.offsetAndRotation(0,1.1F,-.2F,.12F,0,0));
        // Two SMALL ears, low on the sides of the skull, never set alike.
        head.addOrReplaceChild("ear0",CubeListBuilder.create().texOffs(114,8).addBox(-.5F,-1.5F,-.5F,1,2,1),
                pup?PartPose.offsetAndRotation(4.1F,-2.6F,-1.5F,-.1F,.2F,.35F):PartPose.offsetAndRotation(3.1F,-2.1F,-1.3F,-.1F,.2F,.35F));
        head.addOrReplaceChild("ear1",CubeListBuilder.create().texOffs(120,8).mirror().addBox(-.5F,-1.5F,-.5F,1,2,1),
                pup?PartPose.offsetAndRotation(-4.1F,-2.6F,-1.5F,-.14F,-.24F,-.3F):PartPose.offsetAndRotation(-3.1F,-2F,-1.1F,-.14F,-.24F,-.3F));
        // THE FORELIMBS: a shoulder three square, a forearm as wide, a mitten paw -- the elbow brings the paws together.
        // Each side has its OWN rectangles (v 27 and v 34), so the two are typed apart.
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;int v=27+7*s;
            var a=body.addOrReplaceChild("arm"+s,CubeListBuilder.create().texOffs(16,v).addBox(-1.5F,-.5F,-1.5F,3,3,3),
                    PartPose.offset(side*SHOULDER_X,SHOULDER_Y,SHOULDER_Z));
            var f=a.addOrReplaceChild("forearm"+s,CubeListBuilder.create().texOffs(40,v).addBox(-1.5F,0,-1,3,2,2),
                    PartPose.offset(0,ARM,0));
            f.addOrReplaceChild("paw"+s,CubeListBuilder.create().texOffs(50,v).addBox(-1.5F,0,-2,3,1,3),
                    PartPose.offset(0,FOREARM,0));
        }
        // THE HIND FLIPPERS: a haunch, a short thick shank, a heel, and a web that flares wider than the heel.
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;int v=27+7*s;
            var th=hips.addOrReplaceChild("thigh"+s,CubeListBuilder.create().texOffs(0,v).addBox(-2,-1,-2,4,3,4),
                    PartPose.offset(side*HIP_X,HIP_Y,HIP_Z));
            var sh=th.addOrReplaceChild("shank"+s,CubeListBuilder.create().texOffs(28,v).addBox(-1.5F,0,-1.5F,3,2,3),
                    PartPose.offset(0,THIGH,0));
            var ft=sh.addOrReplaceChild("foot"+s,CubeListBuilder.create().texOffs(62,v).addBox(-2,0,-2.5F,4,1,3),
                    PartPose.offset(0,SHANK,0));
            ft.addOrReplaceChild("web"+s,pup?CubeListBuilder.create().texOffs(76,v).addBox(-2.5F,0,-3,5,1,3)
                            :CubeListBuilder.create().texOffs(76,v).addBox(-3,0,-4,6,1,4),
                    PartPose.offset(0,0,-2.5F));
        }
        held(body);
        // ITS OWN STONE, carried in the loose skin under its left arm and laid on its chest to crack a shell on.
        body.addOrReplaceChild("stone",CubeListBuilder.create().texOffs(116,11).addBox(-1.5F,-.5F,-1,3,1,2),
                PartPose.offset(-3.4F,2.6F,-4));
        // THE FROND it wraps itself in to sleep: a band round the chest and the frond trailing off to the stipe.
        var wrap=body.addOrReplaceChild("wrap",CubeListBuilder.create().texOffs(0,41).addBox(-4.5F,-4,-1.5F,9,8,3),
                PartPose.offset(0,0,-3.5F));
        var f0=wrap.addOrReplaceChild("frond0",ModelShapes.plane(24,41,ModelShapes.Axis.Y,0,0,-1.5F,6,3),
                PartPose.offset(4.5F,.5F,0));
        f0.addOrReplaceChild("frond1",ModelShapes.plane(24,45,ModelShapes.Axis.Y,0,0,-1.5F,6,3),
                PartPose.offset(6,0,0));
        return LayerDefinition.create(mesh,128,64);
    }
    /** What it brings up in its paws: a clam, a purple urchin with its spines, a crab. One at a time, and only while it
     *  holds one. */
    private static void held(PartDefinition body) {
        var held=body.addOrReplaceChild("held",CubeListBuilder.create(),PartPose.offset(0,5,-5));
        held.addOrReplaceChild("clam",CubeListBuilder.create().texOffs(58,18).addBox(-1.5F,-.5F,-1,3,1,2),
                PartPose.offsetAndRotation(0,0,0,0,.3F,0));
        var urchin=held.addOrReplaceChild("urchin",CubeListBuilder.create().texOffs(82,15).addBox(-1.5F,-1.5F,-1.5F,3,3,3)
                        .texOffs(94,15).addBox(-2.5F,-2.5F,0,5,5,0)
                        .texOffs(94,20).addBox(-2.5F,0,-2.5F,5,0,5),
                PartPose.offsetAndRotation(0,-.8F,0,.4F,.6F,.2F));
        held.addOrReplaceChild("crab",CubeListBuilder.create().texOffs(68,18).addBox(-1.5F,-.5F,-1,3,1,2)
                        .texOffs(58,21).addBox(-2.5F,0,-1.5F,5,0,3),
                PartPose.offsetAndRotation(0,0,0,0,-.4F,0));
    }

    // ------------------------------------------------------------------------------------------------ the pose

    /** One limb's joint angles, summed over the regimes by weight. */
    private static final class Limb {
        float ux,uy,uz,lx,lz,px,py,pz,wx;
        void clear() {ux=uy=uz=lx=lz=px=py=pz=wx=0;}
        void add(float w,float ux,float uy,float uz,float lx,float lz,float px,float py,float pz) {
            if(w==0) return;
            this.ux+=w*ux;this.uy+=w*uy;this.uz+=w*uz;this.lx+=w*lx;this.lz+=w*lz;
            this.px+=w*px;this.py+=w*py;this.pz+=w*pz;
        }
    }
    private final Limb[] fore={new Limb(),new Limb()},hind={new Limb(),new Limb()};

    /** How far under the chest's middle the lowest point of the animal hangs at this pitch, positive nose down: the chest
     *  itself, the head end, or the tail and flippers. */
    static float lowest(float pitch) {
        float c=Mth.cos(pitch),s=Mth.sin(pitch);
        return Math.max(CHEST_DOWN*c+7*Math.abs(s),Math.max(HEAD_DOWN*c+HEAD_REACH*s,TAIL_DOWN*c-TAIL_REACH*s));
    }

    @Override public void setupAnim(SeaOtterRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float land=state.riding?1:Mth.clamp(state.land,0,1),wet=1-land;
        boolean pup=state.isBaby;
        float haul=Mth.clamp(Math.max(state.haul,state.riding?1:0),0,1);
        float back=Mth.clamp(state.back,0,1)*(state.riding?0:1);
        float wB=wet*back*(state.riding?0:1),wS=wet*(1-back)*(state.riding?0:1);
        float lie=Math.max(land*haul,state.riding?1:0),stand=land*(1-haul)*(state.riding?0:1);
        float effort=Mth.clamp(state.effort,0,1),stroke=state.stroke;
        float groom=Mth.clamp(state.groom,0,1),gp=Mth.clamp(state.groomPhase,0,1);
        float crack=Mth.clamp(state.crack,0,1),eat=Mth.clamp(state.eat,0,1),sleep=Mth.clamp(state.sleep,0,1);
        float wrapping=Mth.clamp(state.wrapping,0,1),alarm=Mth.clamp(state.alarm,0,1),forage=Mth.clamp(state.forage,0,1);
        float shake=Mth.clamp(state.shake,0,1)*land,carrying=state.carrying?1:0;
        float breath=MobAnimations.breathe(t,.075F-.03F*sleep,own);

        // ---------------------------------------------------------------- the land gait
        float speed=Math.min(1,state.walkAnimationSpeed);
        float bounding=Mth.clamp((speed-.07F)/.05F,0,1);
        var cycle=Gait.Cycle.between(bounding,SHAMBLE,BOUND);
        // the pup's position runs at vanilla's baby scale (3): take it out so its legs cycle in the adult's ticks
        float pos=BabyWalk.pos(state.walkAnimationPos,pup);
        float drive=Gait.settle(speed)*stand*(1-shake);
        float gait=pos/cycle.stride();
        float sink=Gait.sink(cycle,pos,4,THIGH+SHANK)*drive;
        float lean=Gait.roll(cycle,pos,4)*drive;
        float arch=drive*bounding*.34F*Mth.sin((gait+.22F)*Mth.TWO_PI);
        float stillLand=stand*(1-Gait.settle(speed));

        // ---------------------------------------------------------------- grooming, in its three movements
        // A bout rubs the face, then (if there is no pup aboard) rolls the whole animal over in the water, then works the
        // fur of the chest. Each movement fades in and out over its own stretch of the bout.
        float gFace=groom*SwimBand.bump(gp,0,.38F),gRoll=groom*(1-carrying)*SwimBand.bump(gp,.34F,.68F),
                gChest=groom*SwimBand.bump(gp,.62F,1);
        float rollTurn=MobAnimations.ease(Mth.clamp((gp-.38F)/.26F,0,1))*groom*(1-carrying);

        // ---------------------------------------------------------------- THE BODY
        // The roll: on its back is a half turn about the long axis; a groom rolls it once right round; wrapping itself in
        // a frond rolls it twice round, which is how a real otter winds the kelp on.
        float roll=state.rollSide*(Mth.PI*back+Mth.TWO_PI*rollTurn+Mth.TWO_PI*2*MobAnimations.ease(wrapping));
        // HALF WAY ROUND A ROLL it lies on its side, nine wide: it rides up a little and draws its flippers in along its
        // body, so a roll is a roll in the water and not a flail.
        float onSide=Math.abs(Mth.sin(roll))*wet*(1-land);
        float tuck=Math.max(4*back*(1-back),Math.max(gRoll,4*wrapping*(1-wrapping)))*wet;
        body.zRot=roll+wS*(.10F*state.turn+.03F*Mth.sin(stroke*.5F+own))+lean*.08F
                +shake*.32F*Mth.sin(t*1.9F)*(1-.4F*Mth.sin(t*.25F));
        // Pitch in the BODY's frame. Belly down the entity's own pitch is drawn -- the dive and the rise; on its back the
        // chest rides a little high; the alarm lifts the chest out of the water to look; the forage puts the nose to the
        // rock; the bound nods with its own footfalls.
        float swimPitch=Mth.clamp(state.pitch,-.9F,1.1F);
        float pitchS=swimPitch+.45F*forage;
        body.xRot=wS*(pitchS-.45F*alarm)+wB*(.05F+.02F*breath-.10F*alarm+.12F*(eat+crack))+stand*(Gait.pitch(cycle,pos,4,THIGH+SHANK)*drive*.05F)
                +lie*(.03F*breath)+wS*effort*.06F*Mth.sin(stroke);
        body.yRot=wS*.05F*Mth.sin(stroke*.5F+own)+wB*effort*.06F*Mth.sin(stroke*.5F)
                +shake*.30F*Mth.sin(t*1.9F+1.2F)+stillLand*.03F*Mth.sin(t*.02F+own);
        // On its back the chest's back is on the floor of the box; belly down the round belly is, which hangs a unit
        // further from the middle; standing, the legs hold it up; pitched, whichever end is lowest is.
        float lift=BELLY_Y-(24-lowest(pitchS*wS));
        // In the water the lowest thing is the chest's back when it is on its back, the round belly when it is belly
        // down, and its flank half way round a roll -- whatever the roll is doing, that is what rests on the floor.
        float depth=LIE_Y-BELLY_Y;
        // GOLD PASS: on its side the wider haunch, heel and web (4, 4 and 6 across) reach half a unit lower than the old sticks did,
        // and wringing its coat ashore rolls the wider heel a third of a unit into the rock: 2.2 became 2.7, and the shake lifts .30.
        float waterY=24-(24-LIE_Y+depth*(1+Mth.cos(roll))/2)-2.7F*onSide-Math.max(0,lift)*wS;
        body.y=wet*waterY+land*(haul*BELLY_Y+(1-haul)*STAND_Y)+sink*.9F+.10F*breath*(wB+lie)
                -.30F*shake-.25F*wB*SwimBand.bump(gp,.62F,1)*groom;
        // A PUP is a round thing with a big head: shorter in the body, fluffier all over.
        body.zScale=pup?.86F:1;

        // ---------------------------------------------------------------- THE SPINE
        float wave=stroke;
        hips.xRot=wS*(.14F*effort*Mth.sin(wave-.9F)+.06F*Mth.sin(wave*.5F))+arch+wB*(-.06F-.03F*breath+.10F*sleep)
                +lie*(-.02F+.02F*breath)+wS*.45F*alarm;
        hips.yRot=wB*effort*.10F*Mth.sin(wave*.5F-.6F)+wS*.08F*state.turn+shake*.35F*Mth.sin(t*1.9F-.9F)
                +lie*.06F*Mth.sin(t*.013F+own);
        hips.zRot=lean*.05F;

        // ---------------------------------------------------------------- THE TAIL
        for(int i=0;i<3;i++) {
            float late=MobAnimations.lag(t,2+i*1.5F),share=(i+1)/3F;
            // On its back the tail lies FLAT on the water -- lifted toward the belly, which is up -- and sculls side to side
            // when it paddles; belly down it follows the wave a beat later each link; ashore it drags.
            tail[i].xRot=wB*(-.22F+.06F*i-.05F*Mth.sin(late*.05F+own))
                    +wS*(.10F*effort*Mth.sin(wave-1.5F-i*.8F)+.04F-(i==0?pitchS*.35F:0))
                    +stand*(-arch*.3F+.08F+.05F*drive*Mth.sin((gait-.2F*(i+1))*Mth.TWO_PI))
                    +lie*(.10F-.03F*i)+wB*sleep*(-.30F);
            tail[i].yRot=(i%2==0?1:-1)*.03F+wB*(.10F+.18F*effort)*share*Mth.sin(wave*.5F-i*.9F)
                    +wS*.12F*state.turn*share+.04F*Mth.sin(late*.03F+own*(1.3F+i))
                    +shake*.5F*share*Mth.sin(t*1.9F-1.8F-i);
        }

        // ---------------------------------------------------------------- THE HEAD
        // Floating, the head is up out of the water looking along its body; eating or cracking it looks down at its
        // paws; asleep it lies back; the alarm lifts it high and swings it round. Belly down it is held level against
        // the body's pitch.
        float gTurn=Mth.sin(gp*Mth.TWO_PI*3);
        float strike=Mth.clamp(state.strike,0,1),blowLate=Mth.clamp(state.strike*1.3F-.2F,0,1);
        float neckX=wB*(1-.85F*tuck)*(.70F+.04F*breath-.40F*sleep+.12F*crack+.15F*eat+.30F*gChest+.25F*gFace+.18F*carrying
                        -.12F*alarm+.05F*blowLate)
                +wS*(-pitchS*.45F-.10F+.30F*alarm+.25F*forage)
                +stand*(.05F-Gait.pitch(cycle,pos,4,THIGH+SHANK)*drive*.04F)
                // Hauled out the chin RESTS on the ground: neck and head together stay under about .38 rad, where the muzzle's
                // lower edge is at the ground line (it was up to .70 and the muzzle sank into the beach).
                +lie*(.16F+.10F*Mth.sin(t*.011F+own)*(1-sleep)+.12F*sleep);
        float headX=wB*(1-.85F*tuck)*(.45F-.30F*sleep-.15F*crack+.05F*eat+.35F*gChest+.30F*gFace+.15F*carrying+.10F*blowLate)
                +wS*(-.15F-pitchS*.2F+.30F*alarm+.15F*forage)
                +stand*.05F+lie*(.02F+.07F*Mth.sin(t*.017F+own*1.3F));
        float look=Mth.sin(t*.021F+own*2.1F);
        neck.xRot=neckX+.03F*breath*(1-sleep);
        neck.yRot=.10F*look*(1-sleep)*(1-eat)*(1-crack)+.30F*gFace*gTurn+.35F*alarm*Mth.sin(t*.09F+own)
                +shake*.5F*Mth.sin(t*1.9F-2.4F)+wB*.04F*effort*Mth.sin(wave*.5F+1.1F);
        head.xRot=headX;
        head.yRot=.16F*Mth.sin(t*.017F+own*3.1F)*(1-sleep)*(1-eat)*(1-crack)+.25F*alarm*Mth.sin(t*.13F+own+1)
                +.2F*gFace*gTurn;
        head.zRot=.07F*Mth.sin(t*.013F+own*1.9F)*(1-sleep)+.12F*eat*Mth.sin(t*.21F+own)+.05F*sleep;
        // THE JAW: chewing while it eats, a gape on each blow it watches land, a squeak now and then.
        float chew=eat*Math.max(0,Mth.sin(t*.55F+own));
        jaw.xRot=.05F+.42F*chew+.18F*blowLate*crack+.25F*gChest*Math.max(0,Mth.sin(t*.4F));
        nose.xRot=.04F*Mth.sin(t*.17F+own);
        whiskers.xRot=.12F+.06F*Mth.sin(t*.11F+own)+.10F*forage+.08F*alarm;
        whiskers.yRot=.05F*Mth.sin(t*.13F+own*1.7F);
        ear[0].zRot=.35F+.08F*Mth.sin(t*.07F+own);ear[0].xRot=-.1F+.1F*alarm;
        ear[1].zRot=-.30F-.08F*Mth.sin(t*.083F+own*1.4F+2);ear[1].xRot=-.14F+.1F*alarm;

        // ---------------------------------------------------------------- THE FORELIMBS
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            var L=fore[s];L.clear();
            float mine=s==0?0:Mth.PI;
            // wB and wS for the arms, less whatever a roll has tucked in.
            float aB=wB*(1-tuck),aS=wS*(1-tuck);
            // ON ITS BACK, AT REST: the forearms lying back along the chest and the paws together on it. The shoulder is
            // inside the chest, so the upper arm comes UP out of it first and the elbow lays the forearm down along it.
            float pawIdle=.05F*Mth.sin(t*.05F+own+mine);
            L.add(aB*(1-gFace)*(1-gChest)*(1-crack)*(1-eat)*(1-sleep),-.15F,0,side*(.6F+pawIdle),1.2F,side*.4F,1.3F,0,0);
            // Grooming the face: both paws up at the muzzle and the cheeks, working in circles out of step.
            float rub=Mth.sin(t*.45F+mine),rubC=Mth.cos(t*.45F+mine);
            L.add(aB*gFace,-.25F+.18F*rub,0,side*(.4F+.08F*rubC),-.1F+.25F*rub,side*.25F,.9F,0,0);
            // Grooming the chest: the paws scrubbing the fur of the chest and belly, alternately.
            float scrub=Mth.sin(t*.5F+mine);
            L.add(aB*gChest,-.15F+.25F*scrub,0,side*(.55F+.06F*scrub),1.0F-.4F*scrub,side*.45F,1.3F,0,0);
            // Cracking: the shell held in both paws, raised, then driven down onto the stone -- strike is 1 the moment it
            // lands -- and turned a little between blows.
            float up=1-strike;
            L.add(aB*crack,-.15F+.15F*up,0,side*(.3F+.1F*up),.45F-.6F*up,side*(.9F-.8F*up),1.0F+.12F*Mth.sin(state.blows*1.7F),0,0);
            // Eating: the food held up under the mouth, turned in the paws between bites.
            float turnFood=Mth.sin(t*.12F+own);
            L.add(aB*eat,-.15F+.05F*turnFood,0,side*(.4F+.04F*turnFood),-.15F,side*(.2F+.05F*turnFood),1.0F,0,0);
            // Asleep: the paws held up out of the cold water, loosely bent -- which is what a sleeping sea otter does.
            L.add(aB*sleep,-.1F,0,side*(.55F+.03F*breath),1.15F,side*.45F,1.3F,0,0);
            // BELLY DOWN: the paws tucked back against the chest while it swims, reaching forward to the rock while it
            // forages, and holding the catch to the chest on the way up.
            float dig=Mth.sin(t*.6F+mine);
            L.add(aS*(1-forage),1.2F,0,side*.9F,1.35F,side*1.2F,.3F,0,0);
            // Tucked through a roll: folded up along the sides of the chest, inside its outline.
            L.add(tuck,1.2F,0,side*.9F,1.35F,side*1.2F,.3F,0,0);
            L.add(aS*forage,-1.25F+.30F*dig,0,side*.05F,.35F-.35F*dig,0,.5F,0,0);
            // ASHORE, lying: the paws tucked forward under the chin.
            L.add(lie,-1.5F,0,-side*.1F,.45F,side*1.3F,1.05F,0,0);
        }
        // ASHORE, standing or bounding: the two-link solve, the paw flat on the ground.
        for(int s=0;s<2;s++) {
            var L=fore[s];
            float side=s==0?1:-1;
            if(stand>0) {
                float ground=Gait.toGround(body.y,side*SHOULDER_X,SHOULDER_Y,SHOULDER_Z,body.xRot,body.zRot,PAW);
                Gait.path(step,cycle.phase(pos,s,4),cycle.duty(),cycle.reach()*drive,ground,CLEAR*drive);
                Gait.intoBody(step,body.xRot);
                Gait.solve(step,ARM,FOREARM,false);
                float tilt=Gait.againstRoll(body.zRot,SHOULDER_Y,ARM+FOREARM)+side*.06F;
                L.add(stand,step.upper,0,tilt,step.lower,0,step.ankle-body.xRot,0,-body.zRot-tilt);
            }
            arm[s].xRot=L.ux;arm[s].yRot=L.uy;arm[s].zRot=L.uz;
            forearm[s].xRot=L.lx;forearm[s].zRot=L.lz;
            paw[s].xRot=L.px;paw[s].yRot=L.py;paw[s].zRot=L.pz;
        }

        // ---------------------------------------------------------------- THE HIND FLIPPERS
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            var L=hind[s];L.clear();
            float mine=s==0?0:Mth.PI;
            // ON ITS BACK: the flippers held UP out of the water past the tail, soles to the sky, drifting; paddling they
            // scull in alternation; asleep they curl in toward the belly.
            float scull=Mth.sin(stroke+mine);
            float drift=.06F*Mth.sin(t*.04F+own+mine*.7F);
            L.add(wB*(1-sleep)*(1-tuck),.75F+.30F*effort*scull+drift,side*.05F,-side*.26F,.3F-.25F*effort*scull,0,
                    1.4F+.35F*effort*Mth.sin(stroke+mine-.9F),side*.9F,side*.2F);
            // Tucked through a roll: along the body, trailing.
            L.add(tuck,1.35F,0,-side*.05F,.15F,0,1.75F,0,0);
            L.add(wB*sleep*(1-tuck),.6F,side*.1F,-side*.12F,.2F,0,1.6F,side*.5F,side*.35F);
            // BELLY DOWN: both flippers trailing and beating together, the web a beat behind the heel.
            float kick=Mth.sin(stroke);
            float amp=.3F+.7F*effort;
            L.add(wS*(1-tuck),1.5F+.12F*amp*kick+.2F*forage,-side*.05F,-side*.10F,.2F,0,
                    1.75F+.30F*amp*Mth.sin(stroke-.9F),0,0);
            // ASHORE, lying: the flippers flat out behind, soles up.
            L.add(lie,1.45F,0,-side*.25F,.1F,0,1.55F+.05F*Mth.sin(t*.03F+mine),0,0);
            if(stand>0) {
                // The hip rides on the HIND HALF, which the arch pitches about the waist: its height is that pitch's too.
                float a=hips.xRot,hy=HIP_Y*Mth.cos(a)-HIP_Z*Mth.sin(a),hz=HIP_Y*Mth.sin(a)+HIP_Z*Mth.cos(a);
                float ground=Gait.toGround(body.y,side*HIP_X,hy,hz,body.xRot,body.zRot,SOLE);
                Gait.path(step,cycle.phase(pos,s+2,4),cycle.duty(),cycle.reach()*drive,ground,CLEAR*drive);
                // A hip the arch has carried forward leaves its planted foot that much further behind it.
                step.back+=HIP_Z-hz;
                Gait.intoBody(step,body.xRot+hips.xRot);
                Gait.solve(step,THIGH,SHANK,true);
                float tilt=Gait.againstRoll(body.zRot,HIP_Y,THIGH+SHANK)-side*.05F;
                L.add(stand,step.upper,0,tilt,step.lower,0,step.ankle-body.xRot-hips.xRot,side*.45F,-body.zRot-tilt);
            }
            thigh[s].xRot=L.ux;thigh[s].yRot=L.uy;thigh[s].zRot=L.uz;
            shank[s].xRot=L.lx;shank[s].zRot=L.lz;
            foot[s].xRot=L.px;foot[s].yRot=L.py;foot[s].zRot=L.pz;
            // The web is flexible: it curls behind the heel through a stroke and lies flat at rest.
            web[s].xRot=(wB+wS)*.18F*(.3F+.7F*effort)*Mth.sin(stroke+mine*(wB>wS?1:0)-1.6F)
                    +wB*.10F*Mth.sin(t*.05F+own+s);
        }

        // ---------------------------------------------------------------- WHAT IT CARRIES
        clam.visible=state.prey==1;urchin.visible=state.prey==2;crab.visible=state.prey==3;
        held.visible=state.prey!=0;
        // Between the paws, wherever the paws are: under its mouth while it eats, raised and struck down onto the stone
        // while it cracks, held to its chest on the way up. Body frame, so +y is toward the belly -- up, on its back.
        float heldW=Math.max(.001F,eat+crack+wS);
        held.x=0;
        held.y=(eat*5.8F+crack*Mth.lerp(strike,6.1F,5.0F)+wS*4.4F)/heldW;
        held.z=(eat*-4.6F+crack*-3.7F+wS*-4.6F)/heldW;
        held.yRot=.2F*Mth.sin(state.blows*1.3F)+.3F*eat*Mth.sin(t*.12F+own);
        held.xRot=.25F*eat*Mth.sin(t*.09F+own)+crack*.15F;
        // The stone: in the pouch under the left arm, and out on the chest to crack a shell on it.
        stone.visible=state.stone;
        float out=MobAnimations.ease(state.stoneOut);
        stone.x=Mth.lerp(out,-3.4F,-.4F);
        stone.y=Mth.lerp(out,2.6F,4.0F)+.25F*strike*out;
        stone.z=Mth.lerp(out,-4F,-4.2F);
        stone.yRot=Mth.lerp(out,.3F,-.2F);
        stone.zRot=Mth.lerp(out,.5F,0);
        // The frond: round the chest while it is wrapped, trailing out to the stipe and lifting on the swell.
        float wound=Math.max(state.wrap,wrapping);
        wrap.visible=wound>.02F;
        wrap.xScale=wrap.yScale=.85F+.15F*wound;
        wrap.zScale=wound;
        frond[0].visible=state.wrap>.6F&&wrapping>.98F||state.wrap>.6F&&state.wrapping<.02F;
        frond[0].yRot=-.3F+.15F*Mth.sin(t*.03F+own);
        frond[0].zRot=.1F*Mth.sin(t*.05F+own);
        frond[1].yRot=.25F*Mth.sin(t*.03F+own-1.1F);
        frond[1].zRot=.12F*Mth.sin(t*.05F+own-1.3F);
    }

    /** Smooth humps over a stretch of a phase, for the movements of a bout. */
    static final class SwimBand {
        private SwimBand() {}
        /** 0 outside [from, to], rising smoothly to 1 over the first fifth and falling over the last. */
        static float bump(float at,float from,float to) {
            if(at<=from||at>=to) return 0;
            float u=(at-from)/(to-from),edge=.2F;
            return MobAnimations.ease(Math.min(u/edge,(1-u)/edge));
        }
    }
}
