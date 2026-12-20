package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;
import org.realisticworldgen.client.mob.SwimWave;
import org.realisticworldgen.fabric.Orca;

/** R333, R334, R432. The orca: eight blocks of animal built round the one feature everybody can draw from memory.
 *
 *  <h2>THE FIN IS THE ANIMAL</h2>
 *  Ask anyone to draw a killer whale and they draw a black torpedo with a white patch and a triangle on top, and the
 *  triangle is not a detail -- it is most of the silhouette. A bull's dorsal stands nearly two metres, which at this
 *  animal's scale is {@link #FIN} units, most of the body's depth again on top of it, set a little forward of the
 *  middle and raked back only a little: a bull's fin is nearly upright.
 *
 *  <h2>Rebuilt for R432 at its true length, in five links</h2>
 *  Reported from play: "animations for whales and orcas suck. orca textures are bad." The first orca was 180 units --
 *  eleven blocks, most of a humpback -- in three rigid slabs, so it could not bend and it read as a whale calf. It is
 *  now 128 units nose to fluke tip, eight blocks, a big bull's length, and it is built as the animal bends:
 *  <ul>
 *  <li>a HEAD that is a blunt cone -- a rounded melon over a short beak with a straight mouth line and a lower jaw on
 *      its own hinge, which is what carries the white chin;</li>
 *  <li>the THORAX, the deepest part of the animal, carrying the paddles low behind the head;</li>
 *  <li>the MIDDLE with the fin on it;</li>
 *  <li>the TAIL, tapering, where the white flank lobe sweeps up;</li>
 *  <li>the PEDUNCLE, which is not round: it is narrow and deep, a keel -- the thing an orca drives with;</li>
 *  <li>and FLUKES as two lobes swept back from a notch.</li>
 *  </ul>
 *  Every section is a run of tapering boxes with the back line rising to the fin and the belly line falling to the
 *  thorax, so from the side it is a torpedo and from above a spindle.
 *
 *  <h2>It swims by one wave, faster and harder than a whale</h2>
 *  The stroke is a {@link SwimWave} on {@link #SPINE}, from how fast the animal is really going; a turn bends it and
 *  banks it hard, the white belly flashing; its own pitch is drawn. At the surface the back ROLLS OVER once a breath
 *  with the fin coming up through the water after the blowhole; a dive arches it over and lifts the flukes. And the
 *  POD'S MANOEUVRES each have their own shape: circling a ball on its side with the white of the belly toward the fish
 *  and SLAPPING them with the flukes; the pass straight through, jaws open; coming in abreast on a floe, level, straight
 *  and beating in step with the others; the run at the floe, and the plunge under it together, flukes up; and
 *  harrying a whale, head turned to keep it in sight. */
public final class OrcaModel extends EntityModel<OrcaRenderState> {
    /** Where the animal hangs: the thorax's belly on the floor of its box. */
    public static final float SWIM_Y=11F;
    static final float REST=24-SWIM_Y;
    /** How tall the dorsal fin stands. */
    public static final int FIN=24;

    /** THE SPINE: the snout, the hinges of the head, the middle, the tail, the peduncle and the flukes, and the fluke
     *  tip; the belly under each and the half-width beside each. */
    static final SwimWave.Spine SPINE=new SwimWave.Spine(
            new float[]{-48,-28,0,22,42,59,76},
            new float[]{11,12,13.5F,13,9,7,8},
            new float[]{8,13,12,11,7,4,16},1,0);
    static final int HEAD=0,BODY=1,MID=2,TAIL=3,STOCK=4,FLUKES=5;
    /** THE STROKE: a little more at the head and a good deal more at the flukes than a humpback's -- fourteen
     *  hundredths of the animal each way, which is more than a real orca's and is what it takes to read as driving at
     *  game scale beside the river otter -- on a body wave as long as the animal. */
    static final SwimWave.Shape STROKE=new SwimWave.Shape(.022F,.005F,.14F,.22F,1.0F);
    /** The arc a hard turn bends it into, the bank it leans at, and the most of the entity's pitch it draws. An orca
     *  leans far into a turn -- a third of a right angle and more -- which is what flashes the white of its belly. */
    public static final float BEND=.9F,BANK=.6F,PITCH=.5F;
    /** The box, and where the sea stands over its floor while it is up (BlowGoal holds the top of the box
     *  {@link Orca#SURFACED} under it). */
    public static final float BOX=1.9F,SEA=(float)((BOX+Orca.SURFACED)*16);
    /** How far it lifts at the surface: its back on the waterline. */
    public static final float SURFACE_LIFT=8;

    private final ModelPart body,head,jaw,mid,dorsal,tail,stock,flukeRight,flukeLeft,pecRight,pecLeft;
    private final float[] pitch=new float[6],plain=new float[6],lagged=new float[6],yaw=new float[6],hang=new float[7];

    public OrcaModel(ModelPart root) {
        super(root,net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
        body=root.getChild("body");
        head=body.getChild("head");
        jaw=head.getChild("jaw");
        mid=body.getChild("mid");
        dorsal=mid.getChild("dorsal");
        tail=mid.getChild("tail");
        stock=tail.getChild("stock");
        flukeRight=stock.getChild("fluke_right");
        flukeLeft=stock.getChild("fluke_left");
        pecRight=body.getChild("pec_right");
        pecLeft=body.getChild("pec_left");
    }

    /** ONE SECTION OF A BARREL: a wide box and a narrower, taller one through it with the same middle, so the section
     *  is an octagon with its corners cut rather than a crate -- three units off each side at the corners and two off
     *  the top and bottom. The single thing that most stops a big smooth animal reading as a stack of boxes. */
    private static net.minecraft.client.model.geom.builders.CubeListBuilder barrel(
            net.minecraft.client.model.geom.builders.CubeListBuilder into,int wideU,int wideV,int tallU,int tallV,
            float from,float to,int width,int height,float up) {
        float length=to-from;
        into.texOffs(wideU,wideV).addBox(-width/2F,-(height-4)/2F+up,from,width,height-4,length);
        into.texOffs(tallU,tallV).addBox(-(width-6)/2F,-height/2F+up,from,width-6,height,length);
        return into;
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE THORAX, the deepest part of the animal: it narrows forward into the head and carries the paddles.
        var body=root.addOrReplaceChild("body",barrel(barrel(net.minecraft.client.model.geom.builders.CubeListBuilder.create(),
                        80,52,150,52,-30,-16,21,23,0),0,52,180,0,-16,0,24,26,0),PartPose.offset(0,SWIM_Y,0));
        // THE HEAD, a blunt cone: the back of the skull round the blowhole, then the melon falling to a short beak.
        // Set LOW, because the back line falls from the fin all the way to the snout.
        var head=body.addOrReplaceChild("head",barrel(barrel(net.minecraft.client.model.geom.builders.CubeListBuilder.create(),
                        92,123,134,123,-20,-12,13,11,1.5F),0,90,60,90,-12,0,18,19,1),PartPose.offset(0,0,-28));
        // THE LOWER JAW on its own hinge at the corner of the mouth: the straight line of the mouth, and the white chin.
        head.addOrReplaceChild("jaw",net.minecraft.client.model.geom.builders.CubeListBuilder.create().texOffs(168,123)
                .addBox(-5,-1,-13,10,4,13),PartPose.offsetAndRotation(0,7F,-7,.02F,0,0));
        // THE MIDDLE, with the fin: the back line at its highest.
        var mid=body.addOrReplaceChild("mid",barrel(net.minecraft.client.model.geom.builders.CubeListBuilder.create(),
                0,0,96,0,-2,24,22,26,-.5F),PartPose.offset(0,0,0));
        // THE FIN. Tall, nearly upright, raked back only a little: its outline is cut into the plane's texels.
        mid.addOrReplaceChild("dorsal",ModelShapes.plane(0,152,ModelShapes.Axis.X,0,-FIN,0,FIN,16),
                PartPose.offsetAndRotation(0,-13F,3,-.12F,0,.015F));
        // THE TAIL, tapering, the belly line rising.
        var tail=mid.addOrReplaceChild("tail",barrel(barrel(net.minecraft.client.model.geom.builders.CubeListBuilder.create(),
                        108,90,166,90,-1,10,18,22,-.5F),0,123,50,123,10,21,14,18,-1),PartPose.offset(0,0,22));
        // THE PEDUNCLE: narrow and DEEP, a keel, and it is the thing an orca drives with.
        var stock=tail.addOrReplaceChild("stock",net.minecraft.client.model.geom.builders.CubeListBuilder.create()
                .texOffs(208,52).addBox(-4.5F,-8,-1,9,14,9)
                .texOffs(212,90).addBox(-2.5F,-9,-1,5,16,9)
                .texOffs(214,123).addBox(-3,-6,8,6,10,10),PartPose.offset(0,0,20));
        // THE FLUKES, two lobes swept back from the notch, not the same angle (R334: never mirror-symmetric). A texel
        // thick and not planes: black above and WHITE BELOW, and a plane's two faces lie at one depth, so the game --
        // which draws an entity without culling -- would show one of them from both sides.
        stock.addOrReplaceChild("fluke_right",net.minecraft.client.model.geom.builders.CubeListBuilder.create()
                .texOffs(32,152).addBox(0,0,-3,16,0,14),PartPose.offsetAndRotation(1,-1F,17,.02F,-.45F,.02F));
        stock.addOrReplaceChild("fluke_left",net.minecraft.client.model.geom.builders.CubeListBuilder.create()
                .texOffs(32,167).addBox(-16,0,-3,16,0,14),PartPose.offsetAndRotation(-1,-1F,17,.015F,.48F,-.025F));
        // THE PADDLES, low behind the head: broad and rounded, nearly as wide as they are long, which is an orca's and
        // what a humpback's blade is not; swept back and hanging a little, and not quite alike.
        body.addOrReplaceChild("pec_right",ModelShapes.plane(92,152,ModelShapes.Axis.Y,0,0,-5,16,11),
                PartPose.offsetAndRotation(9.5F,5.5F,-18,.10F,-.50F,.30F));
        body.addOrReplaceChild("pec_left",ModelShapes.plane(92,163,ModelShapes.Axis.Y,-16,0,-5,16,11),
                PartPose.offsetAndRotation(-9.5F,5.5F,-18,.08F,.54F,-.33F));
        return LayerDefinition.create(mesh,256,256);
    }

    @Override public void setupAnim(OrcaRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI,p=Math.clamp(state.phase,0,1);
        var work=state.work;
        float up=Math.clamp(state.up,0,1),dash=Math.clamp(state.dash,0,1),plunge=Math.clamp(state.plunge,0,1);
        float press=Math.clamp(state.press,0,1),ball=Math.clamp(state.ball,0,1);
        float effort=Math.max(Math.clamp(state.effort,0,1),dash);
        boolean blowing=work==Orca.Work.BLOW,diving=work==Orca.Work.DIVE,line=work==Orca.Work.LINE;
        boolean passing=work==Orca.Work.PASS;
        // IN LINE the pod comes in dead level and dead straight: no wander, no turn, no bank, and in step.
        float steady=line?1-plunge:0;
        float turn=Math.clamp(state.turn,-1,1)*(1-up)*(1-steady);

        // ---- WHERE IN EACH SEQUENCE IT IS
        float breath=blowing?p*Orca.BLOWS-Mth.floor(p*Orca.BLOWS):0;
        float arch=diving?1-SwimWave.ramp(p,.45F,.95F):0;
        // THE SLAP: circling a ball it rolls onto its side and whips the flukes through the fish every two and a half
        // seconds, on a clock of its own so a pod's slaps land one after another.
        float cycle=(t+own*8)/50F,into=cycle-Mth.floor(cycle);
        float slap=ball*(1-dash)*(into<.3F?MobAnimations.stroke(into/.3F,.35F):0);

        // ---- THE STROKE
        float amplitude=(.30F+.70F*effort)*(1-.65F*up)+.30F*dash+.25F*plunge;
        if(diving) amplitude*=.2F+.8F*SwimWave.ramp(p,.5F,.9F);
        float phase=state.stroke+own*(1-steady);
        SwimWave.Heave heave=SwimWave.stroke(SPINE,STROKE,phase,amplitude);
        if(blowing) {
            // THE ROLL OVER THE BACK, once a breath: the blowhole up, then the back and the tall fin rolling up
            // through the surface after it, the stock last, and a little under before the next.
            float b=breath,next=p<1-1F/Orca.BLOWS?up:0;
            heave=SwimWave.plus(heave,SwimWave.plus(SwimWave.roll(b,-.12F,.5F,.30F,17*up,11*up,4*up),
                    SwimWave.roll(b-1,-.12F,.5F,.30F,17*next,11*next,4*next)));
            float under=-6*up;
            heave=SwimWave.plus(heave,along->under);
        }
        if(diving) {
            // THE DIVE: arched over, head down and tail up, the hump of the arch running back over it.
            float over=34*(SwimWave.ramp(p,.05F,.5F)-SwimWave.ramp(p,.62F,1F)),under=-6*(1-SwimWave.ramp(p,0,.3F));
            heave=SwimWave.plus(heave,SwimWave.plus(along->over*(along-.45F)+under,SwimWave.roll(p,.12F,.30F,.32F,3,7,8)));
        }
        if(plunge>0) {
            // THE PLUNGE UNDER A FLOE, all together: nose down, arched, the flukes up and driving -- the wave that
            // washes the seal off is made by this.
            float dip=30*plunge;
            heave=SwimWave.plus(heave,along->dip*(along-.45F));
        }
        SwimWave.pitches(SPINE,heave,pitch);
        SwimWave.pitches(SPINE,SwimWave.stroke(SPINE,STROKE,phase,amplitude),plain);
        SwimWave.pitches(SPINE,SwimWave.stroke(SPINE,STROKE,phase-.5F,amplitude),lagged);
        float flex=lagged[FLUKES]-plain[FLUKES];
        float[] actual=pitch.clone();
        actual[STOCK]+=-.55F*slap;
        actual[FLUKES]=pitch[FLUKES]+flex+(diving?.9F*SwimWave.bump(p,.2F,.8F):0)+.5F*plunge-.85F*slap;

        // ---- THE WHOLE ANIMAL'S PITCH
        float steer=Math.max(up,diving?1-SwimWave.ramp(p,.6F,1F):0);
        float entity=Math.clamp(state.pitch,-PITCH,PITCH)*(1-steer);
        float bodyPitch=entity+(diving?.10F*SwimWave.bump(p,.45F,1.2F):0)+.25F*plunge-(line?.06F*dash:0);

        // ---- THE TURN AND THE ROLL: banked into a turn, over on its side round a ball with the white of its belly to
        // the fish, a pass that rolls a little, and harrying something big, rolling to keep an eye on it.
        SwimWave.bends(SPINE,turn,BEND,yaw);
        // Harrying, the head is turned to keep the quarry in sight; otherwise it goes where the body goes.
        yaw[HEAD]+=press*Math.clamp(state.yRot*Mth.DEG_TO_RAD,-.35F,.35F);
        // Round a ball it rolls with its BELLY TO THE FISH, which is to the inside of the circle: left side down in a
        // turn to the right. So the bank of an ordinary turn is replaced by the opposite lean, not added to it.
        float onSide=ball*(1-dash)*.95F*Math.clamp(turn*4+(own>Mth.PI?.3F:-.3F),-1,1);
        float bodyRoll=-BANK*turn*(1-ball*(1-dash))+onSide+(passing?.25F*Mth.sin(t*.12F+own+.7F):0)+press*.25F*Mth.sin(t*.07F+own)
                +(1-up)*(1-steady)*.03F*Mth.sin(t*.041F+own*1.6F);

        // ---- WHERE IT RIDES
        float surface=SURFACE_LIFT*Math.max(up,arch);
        float wanted=heave.up(SPINE.along(SPINE.pivot()))+surface;
        // The jaw is posed below, but its opening is known now, and an open jaw hangs under the snout.
        float bite=passing?.42F*MobAnimations.stroke(p,.4F):0;
        float snap=press*.25F*Math.max(0,Mth.sin(t*.21F+own));
        float gape=Math.max(bite,snap)+up*.05F+.02F*Math.max(0,Mth.sin(phase-.4F));
        hang[HEAD]=13*Mth.sin(gape);
        float low=SwimWave.lowest(SPINE,actual,yaw,0,bodyPitch,bodyRoll,hang);
        // A texel of room: the boxes' corners between the stations and the lobes' own twist are not in the walk.
        body.y=SWIM_Y-Math.max(wanted,-REST-low+WhaleModel.CLEAR);
        body.xRot=actual[BODY]+bodyPitch;
        body.yRot=yaw[BODY]+(1-steady)*(1-up)*.03F*Mth.sin(t*.028F+own);
        body.zRot=bodyRoll;
        float breathing=MobAnimations.breathe(t,up>.5F?.14F:.05F,own);
        body.yScale=1+(up>.5F?.025F:.010F)*breathing;

        // ---- THE SPINE, link by link
        head.xRot=actual[HEAD]-actual[BODY]-(line?.06F*dash:0);
        head.yRot=yaw[HEAD]-yaw[BODY];
        mid.xRot=actual[MID]-actual[BODY];
        mid.yRot=yaw[MID]-yaw[BODY];
        tail.xRot=actual[TAIL]-actual[MID];
        tail.yRot=yaw[TAIL]-yaw[MID];
        stock.xRot=actual[STOCK]-actual[TAIL];
        stock.yRot=yaw[STOCK]-yaw[TAIL];
        float fluke=actual[FLUKES]-actual[STOCK],flukeYaw=yaw[FLUKES]-yaw[STOCK];
        flukeRight.xRot=.02F+fluke;
        flukeLeft.xRot=.015F+fluke+.04F*Mth.sin(phase-1.2F)*amplitude;
        flukeRight.yRot=-.45F+flukeYaw;
        flukeLeft.yRot=.48F+flukeYaw;
        flukeRight.zRot=.02F+.06F*Mth.sin(phase-.9F)*amplitude;
        flukeLeft.zRot=-.025F-.055F*Mth.sin(phase-1.3F)*amplitude;
        // THE FIN IS NOT RIGID: cartilage, so it wobbles late on the body under it, leans out of a turn, and whips on a
        // slap.
        dorsal.xRot=-.12F+.05F*Mth.sin(phase-2.0F)*amplitude+.05F*dash;
        dorsal.zRot=.015F+.06F*Mth.sin(phase-2.4F)*amplitude+.20F*BANK*turn+.10F*slap;

        // ---- THE JAW opens on a pass, as a fish is taken, and snaps harrying; an animal that swims about with its
        // mouth open is a shark.
        jaw.xRot=.02F+gape;

        // ---- THE PADDLES. pec_right is on +x, the animal's LEFT in the world. Held LEVEL in the world through a bank
        // (the body leans, they do not), the inside one forward and down as a brake, the outside one back; as
        // hydroplanes on a pitch; tucked back on a dash and a plunge; and sculling on two clocks at rest.
        float scull=Mth.sin(t*.06F+own),scullOther=Mth.sin(t*.055F+own+1.5F);
        float level=-.8F*bodyRoll;
        float tuck=Math.max(dash,plunge);
        float plane=.7F*entity;
        pecRight.xRot=.10F+(1-tuck)*.12F*scull+plane+up*.25F+.30F*Math.max(0,-turn);
        pecLeft.xRot=.08F+(1-tuck)*.12F*scullOther+plane+up*.23F+.30F*Math.max(0,turn);
        pecRight.yRot=-.50F-.10F*scull*(1-tuck)-.30F*tuck-.25F*Math.max(0,turn)+.35F*Math.max(0,-turn);
        pecLeft.yRot=.54F+.10F*scullOther*(1-tuck)+.30F*tuck+.25F*Math.max(0,-turn)-.35F*Math.max(0,turn);
        pecRight.zRot=.30F+.08F*scull*(1-tuck)+level-.10F*tuck;
        pecLeft.zRot=-.33F-.08F*scullOther*(1-tuck)+level+.10F*tuck;
    }
}
