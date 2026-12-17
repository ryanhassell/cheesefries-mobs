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
import org.realisticworldgen.fabric.Whale;

/** R319, R334. The great whale: two hundred and twenty-two model units of animal, which is thirteen and a half blocks
 *  nose to fluke tip and by a long way the largest thing this mod has drawn.
 *
 *  <h2>A TEXEL ON THIS ANIMAL IS A TEXEL ON A BLOCK</h2>
 *  That is the requirement R334 states and it is the whole reason this file looks the way it does. One model unit is
 *  one texel and one model unit is a sixteenth of a block, EVERYWHERE, on a crab and on this -- so a body fifty-two
 *  units deep is fifty-two texels of skin deep, the layout runs to 512 by 256, and the renderer scales the model by
 *  exactly 1. The alternative, which vanilla's ghast takes and which every big modded animal takes, is a small skin
 *  stretched: a ghast's body is one block of model scaled four and a half times, so a ghast's texels are four and a
 *  half times the size of the world's. Vanilla gets away with it because a ghast is a smooth pale thing with a face;
 *  it would be unmissable on an animal with a jawline, a flipper edge and a fluke notch. Asked for from play, of this
 *  animal by name: "make sure it's texture is pixel size accurate like ghasts (because it'd be huge)" -- and the honest
 *  reading of that is not the ghast's scale factor but the ghast's HONESTY about texel size, which at this animal's
 *  size means a much larger sheet.
 *
 *  <h2>The silhouette is a HUMPBACK's, and that was a choice</h2>
 *  The first draft was a blue whale, because a blue whale is the biggest and R319 says "great whales". At 32 pixels it
 *  was a grey sausage with a nick in it: nothing in a blue whale's outline says whale rather than fish. So it was
 *  rebuilt as a humpback, whose silhouette is made of three things no other animal has:
 *  <ul>
 *  <li>THE FLIPPERS, which are a third of the animal's own length -- {@link #PECTORAL} units, over four blocks. They
 *      are the single loudest feature and they are what makes the shape read from ABOVE, which for a swimming animal
 *      is the angle a player usually has;</li>
 *  <li>THE KNOBBED ROSTRUM -- a ridge of tubercles down the top of the head, drawn as a plane the way the narwhal's
 *      knuckles are, so the head has a line down it instead of being a smooth dome;</li>
 *  <li>AND THE HUMP, a small fin set far back on a rise of the back, which is what the animal is named for and what
 *      breaks the long straight line the spine would otherwise be.</li>
 *  </ul>
 *  Under it all the body is a run of tapering sections with their own across-and-up offsets, never a stack of squares
 *  on one axis: it is thickest a third back from the head and thins both ways, and the back line lifts toward the
 *  hump while the belly keeps going straight, which is what gives a rorqual its wedge.
 *
 *  <h2>It swims by ONE WAVE, and every state is a curve on the same spine (R432)</h2>
 *  Reported from play: "animations for whales and orcas suck." The first animation moved each hinge on a sine of its
 *  own and read as slabs nodding at each other; it ignored the entity's pitch, so a whale dived level; it beat at one
 *  rate whether it was idling or crossing an ocean; and it went round corners as a plank. Now the whole animal is one
 *  {@link SwimWave}: the spine's stations are {@link #SPINE}, the stroke is a wave that starts nearly still at the head,
 *  is stillest a third of the way back, and grows to the flukes, and every link's pitch is the chord of that wave --
 *  so the flukes pitch hardest as they cross the middle of the stroke, a quarter of a cycle after the peduncle, which is
 *  what a fluke does. The stroke's phase and its effort come from how fast the animal is really going
 *  ({@link org.realisticworldgen.fabric.mob.SwimMotion}); a turn bends the spine into an arc and banks the animal into
 *  it, the inside flipper braking and the outside one swept back; and the entity's own pitch is drawn.
 *
 *  THE SEQUENCES are heaves on the same spine, not sets of angles:
 *  <ul>
 *  <li>AT THE SURFACE the back ROLLS OVER once a breath: the head comes up and blows, and a hump runs back along the
 *      animal -- the back, the hump and fin, the stock -- as the whole animal travels along an arc through the surface,
 *      and it sinks a little before the next breath;</li>
 *  <li>THE DIVE is the same roll with the tail's end of it forty units high: the head goes down, the back arches over,
 *      the stock comes up after it and the flukes come CLEAR of the water, and only then does it slide under;</li>
 *  <li>THE BREACH is thrown by strokes from below, the body nearly upright and arched back in the air, turning onto its
 *      side as it goes over and falling back; and THE LUNGE is nose up and jaws open through a ball.</li>
 *  </ul>
 *  The weight is in the rates: a stroke is nearly four seconds at full effort, the head barely heaves, and the bank is
 *  a third of a radian, not an orca's lean.
 *
 *  <h2>It rides on its own floor</h2>
 *  The renderer puts model y=24 on the floor of the collision box, and a fourteen-block animal pitched or rolled swings
 *  a long way through it. So after everything else is posed, {@link SwimWave#lowest} walks the spine for the lowest
 *  belly or flank corner and lifts the animal by exactly what it needs -- which, for a pitched whale, means it turns
 *  about its lowest point: the tail stays on the floor as the nose comes up, and the flukes rise as the head goes down.
 *
 *  AT THE SURFACE the box floor is where {@link org.realisticworldgen.fabric.mob.BlowGoal} holds it, the top of the box
 *  {@link Whale#SURFACED} under the sea; the model then lifts {@link #SURFACE_LIFT} so its back is AT the waterline and
 *  not two blocks over it, which is where the old surfacing put it: a humpback sitting on the sea like a boat. */
public final class WhaleModel extends EntityModel<WhaleRenderState> {
    /** Where the animal hangs in the water: the model's own middle, so its belly sits on the floor of its box. */
    public static final float SWIM_Y=-3F;
    /** How high over the floor of its box the root's pivot rides at rest: the renderer puts model y 24 on that floor. */
    static final float REST=24-SWIM_Y;
    /** How long the pectorals are. A third of the animal, which is a humpback's and nothing else's. */
    public static final int PECTORAL=66;

    /** THE SPINE: the snout, the hinges of the head, the middle, the stock and the flukes, and the fluke tip, along the
     *  body's own z; the belly under each and the half-width beside each -- the flipper roots at the head's hinge and
     *  the fluke's span at the tip, because those are what reach the floor first when it rolls. The tip is thirty-six
     *  behind the flukes' hinge because the lobes are swept BACK, and a lobe's outer corner trails its root by that; the
     *  jaw's hinge lets it drop a few units under the rostrum, which is the snout's belly. The flippers are not in the
     *  half-width at their roots, because a flipper on the low side of a roll FOLDS against the flank and one in a bank
     *  is held level in the world. */
    static final SwimWave.Spine SPINE=new SwimWave.Spine(
            new float[]{-104,-52,0,36,82,118},
            new float[]{26,27,27,24,14,16},
            new float[]{17,30,22,16,8,44},1,0);
    static final int HEAD=0,BODY=1,MID=2,STOCK=3,FLUKES=4;
    /** THE STROKE: under two hundredths of the length at the snout, still a fifth of the way back, and twelve
     *  hundredths at the flukes -- a quarter of the animal from the top of the stroke to the bottom, more than a real
     *  humpback's fifth, because the first pass at the real figure was a tail flicking on a rigid log beside the river
     *  otter's swim -- on a body wave a little longer than the whale. */
    static final SwimWave.Shape STROKE=new SwimWave.Shape(.018F,.004F,.12F,.22F,1.1F);
    /** The arc a hard turn bends it into, the bank it leans at, and the most of the entity's own pitch it draws. */
    public static final float BEND=.70F,BANK=.35F,PITCH=.35F;
    /** How big the box is, in blocks, and where the sea stands over its floor while the animal is up: BlowGoal holds
     *  the top of the box {@link Whale#SURFACED} under it. */
    public static final float BOX=3.4F,SEA=(float)((BOX+Whale.SURFACED)*16);
    /** How far the model lifts at the surface, which puts the top of its back on the waterline. */
    public static final float SURFACE_LIFT=12;
    /** How much room the floor walk keeps, in model units. */
    static final float CLEAR=.9F;
    /** How far over the animal goes in a full roll. Sixty degrees: far enough to put a flipper clear of the water. */
    public static final float ROLL=.85F;

    private final ModelPart body,head,jaw,pleats,ridge,mid,hump,dorsal,stock,flukeRight,flukeLeft,pecRight,pecLeft;
    private final float[] pitch=new float[5],plain=new float[5],lagged=new float[5],yaw=new float[5];

    public WhaleModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        jaw=head.getChild("jaw");
        pleats=jaw.getChild("pleats");
        ridge=head.getChild("ridge");
        mid=body.getChild("mid");
        hump=mid.getChild("hump");
        dorsal=hump.getChild("dorsal");
        stock=mid.getChild("stock");
        flukeRight=stock.getChild("fluke_right");
        flukeLeft=stock.getChild("fluke_left");
        pecRight=body.getChild("pec_right");
        pecLeft=body.getChild("pec_left");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();

        // EVERY SECTION OVERLAPS THE ONE IN FRONT OF IT, and the sizes step by a few units and never by ten. That
        // sentence is the whole of what the second render pass changed. The first build butted a 40-wide head against
        // a 42-wide body that was eighteen units deeper, and butted a 38-deep middle onto the back of that: at game
        // scale it read as four slabs lying near each other, which is the "stack of squares" R334 names as the first
        // fault and which no amount of skin would have hidden. Each part now starts a few units INSIDE the one ahead,
        // so the joints are buried rather than drawn.

        // THE BARREL. Forty-four across and fifty-two deep: DEEPER THAN IT IS WIDE, which is what a rorqual's section
        // actually is and is what stops the front silhouette reading as a square. The "up" offset lifts the back line
        // toward the hump while the belly stays where it is, which is the wedge.
        var body=root.addOrReplaceChild("body",ModelShapes.run(ModelShapes.Axis.Z,-56,
                new ModelShapes.Section(0,0,0,44,52,0,1F)),PartPose.offset(0,SWIM_Y,0));

        // THE HEAD, a third of the animal and TAPERED: a skull nearly as deep as the barrel behind it, and a rostrum
        // a little over half its width in front, dropped, so the head reads as a wedge rather than as a nose cone.
        var head=body.addOrReplaceChild("head",ModelShapes.run(ModelShapes.Axis.Z,-50,
                new ModelShapes.Section(304,108,-22,26,26,0,-2F),
                new ModelShapes.Section(0,108,0,42,44,0,1F)),PartPose.offset(0,1F,-52));
        // THE KNOBBED ROSTRUM. A humpback's head carries a double row of tubercles and they are the reason its head
        // does not read as a dome. One upright plane down the top of it, which is exactly what the narwhal's ridge of
        // knuckles is and is the same answer to the same problem: a line on a head, drawn with two quads.
        head.addOrReplaceChild("ridge",ModelShapes.plane(416,108,ModelShapes.Axis.X,0,-4,-46,4,34),
                PartPose.offset(0,-17F,0));
        // THE LOWER JAW, long, and PROUD OF THE SNOUT -- a humpback's lower jaw runs past its upper one, which is the
        // second thing that makes the head read as a head.
        var jaw=head.addOrReplaceChild("jaw",ModelShapes.run(ModelShapes.Axis.Z,-50,
                new ModelShapes.Section(132,108,0,34,12,0,0)),PartPose.offsetAndRotation(0,15F,-2,.04F,0,.015F));
        // THE THROAT PLEATS: a flat plane under the jaw, because the grooves of a rorqual's throat are a surface and
        // not a shape, and a box there would give the animal a chin it does not have.
        jaw.addOrReplaceChild("pleats",ModelShapes.plane(0,176,ModelShapes.Axis.Y,-16,0,-48,32,44),
                PartPose.offset(0,6F,0));

        // THE SPINE, hinged behind the middle so the drive is a WAVE running back and not a hinge in one place. The
        // taper is the silhouette from ABOVE, which for a swimming animal is the angle a player usually has: 44 across
        // the barrel, 32 through the middle, 16 at the stock, which is a spindle. The first pass ran 42, 34, 18 and
        // from above that is a bar with a tail on it.
        var mid=body.addOrReplaceChild("mid",ModelShapes.run(ModelShapes.Axis.Z,-4,
                new ModelShapes.Section(204,0,40,32,44,0,2F)),PartPose.offset(0,0,0));
        // THE HUMP, and it is what the animal is named for: a real rise of the back, far aft, with the small hooked
        // fin standing on top of it. The first draft put the fin straight on the back and the side silhouette had no
        // event in it anywhere between the head and the tail -- the hump is what gives the back line a shape.
        var hump=mid.addOrReplaceChild("hump",ModelShapes.run(ModelShapes.Axis.Z,0,
                new ModelShapes.Section(156,176,26,18,10,0,0)),PartPose.offset(0,-18F,18));
        // TWO THIRDS BACK, not half. The first render put the hump over the animal's own middle and the fin then
        // read as a sail amidships; a humpback's is well aft, which is what makes the back line rise LATE.
        hump.addOrReplaceChild("dorsal",ModelShapes.plane(388,176,ModelShapes.Axis.X,0,-20,-16,20,20),
                PartPose.offsetAndRotation(0,-4F,14,-.20F,0,.02F));
        var stock=mid.addOrReplaceChild("stock",ModelShapes.run(ModelShapes.Axis.Z,0,
                new ModelShapes.Section(360,0,48,16,24,0,1F)),PartPose.offset(0,1F,36));

        // THE FLUKES ARE TWO LOBES AND NOT A PLATE. This is the single biggest thing the first silhouette pass
        // changed. One wide rectangle on the end of the tail read, from above, as the crossbar of a letter T -- an
        // aeroplane, not an animal. A fluke is two lobes SWEPT BACK from a NOTCH in the middle, and both halves of
        // that are what the eye recognises: the notch is the only concave feature on the whole animal, and the sweep
        // is what makes the tail read as trailing rather than as bolted on. So it is two planes, turned back about
        // their own roots with a gap between them -- and they are not the same size or the same angle, because a real
        // fluke carries nicks a whale is identified by (R334: never mirror-symmetric).
        stock.addOrReplaceChild("fluke_right",ModelShapes.plane(248,176,ModelShapes.Axis.Y,0,0,-4,44,24),
                PartPose.offsetAndRotation(2,0,46,.03F,-.40F,.02F));
        stock.addOrReplaceChild("fluke_left",ModelShapes.plane(248,200,ModelShapes.Axis.Y,-44,0,-4,44,24),
                PartPose.offsetAndRotation(-2,0,46,.025F,.44F,-.03F));

        // THE PECTORALS. Four blocks of flipper each, off the MID-FLANK where a humpback's are, swept back and banked
        // differently on the two sides so neither vanishes edge-on from any angle a player will have. R432: SWEPT BACK
        // is a NEGATIVE yaw on the +x side and a positive one on the -x side; both flippers and both fluke lobes had it
        // the other way round and were swept forward, which the view from above showed and nobody had looked for.
        body.addOrReplaceChild("pec_right",ModelShapes.plane(0,224,ModelShapes.Axis.Y,0,0,-8,PECTORAL,16),
                PartPose.offsetAndRotation(21,2F,-30,.12F,-.44F,.13F));
        body.addOrReplaceChild("pec_left",ModelShapes.plane(172,224,ModelShapes.Axis.Y,-PECTORAL,0,-8,PECTORAL,16),
                PartPose.offsetAndRotation(-21,2F,-30,.10F,.48F,-.16F));
        return LayerDefinition.create(mesh,512,256);
    }

    /** One loop of the studio's, or one frame of the game's: see the class note for what each part of it is. */
    @Override public void setupAnim(WhaleRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI,p=Mth.clamp(state.phase,0,1);
        var work=state.work;
        float up=Mth.clamp(state.up,0,1),rollState=Mth.clamp(state.roll,0,1);
        float lunge=Mth.clamp(state.lunging,0,1),gulp=Mth.clamp(state.gulp,0,1);
        float effort=Mth.clamp(state.effort,0,1),turn=Mth.clamp(state.turn,-1,1)*(1-up);
        boolean blowing=work==Whale.Work.BLOW,sounding=work==Whale.Work.SOUND,breaching=work==Whale.Work.BREACH;

        // ---- WHERE IN EACH SEQUENCE IT IS
        // One breath and the roll over the back after it; the dive's time at the surface; the breach's time out of the
        // water, and the strokes from below that throw it there.
        float breath=blowing?p*Whale.BLOWS-Mth.floor(p*Whale.BLOWS):0;
        float arch=sounding?1-SwimWave.ramp(p,.45F,.95F):0;
        float air=breaching?SwimWave.bump(p,.06F,.46F):0;
        float thrust=breaching?SwimWave.bump(p,-.12F,.16F):0;

        // ---- THE STROKE: shallow at the surface, held still through the dive's arch, hard from below into a breach.
        float amplitude=(.30F+.70F*effort)*(1-.70F*up);
        if(sounding) amplitude*=.1F+.9F*SwimWave.ramp(p,.5F,.9F);
        if(breaching) amplitude=1.5F*thrust+.35F*SwimWave.ramp(p,.55F,.85F);
        amplitude+=lunge*.15F*(1-gulp);
        float phase=state.stroke+own;
        SwimWave.Heave heave=SwimWave.stroke(SPINE,STROKE,phase,amplitude);
        if(blowing) {
            // THE ROLL OVER THE BACK. Between breaths the animal lies a little UNDER the surface; on the breath the
            // head comes up through it -- the blowhole, a quarter of the way back, peaks as the spout goes up -- and
            // a hump runs back along the animal from there, so the back and the hump and fin come up as the head goes
            // down, and the stock last and least. The next breath's hump is the same curve a cycle later, so the head
            // is already rising at the end of this one.
            // Swelling in with the rise, and with no next breath after the last one: the dive follows it.
            float b=breath,next=p<1-1F/Whale.BLOWS?up:0;
            heave=SwimWave.plus(heave,SwimWave.plus(SwimWave.roll(b,-.10F,.45F,.30F,16*up,14*up,3*up),
                    SwimWave.roll(b-1,-.10F,.45F,.30F,16*next,14*next,3*next)));
            float under=-8*up;
            heave=SwimWave.plus(heave,along->under);
        }
        if(sounding) {
            // THE DIVE: the whole animal turned head down and tail up about its middle, and the hump of the arch
            // running back over the top of that -- the head under, the back rolled high, the stock after it.
            // It starts where the last breath left it, a little under, and every part of it is back to nothing by
            // the end, so the cruise it goes on into takes over from a body that is simply pitched down.
            float over=70*(SwimWave.ramp(p,.05F,.5F)-SwimWave.ramp(p,.62F,1F)),under=-8*(1-SwimWave.ramp(p,0,.3F));
            heave=SwimWave.plus(heave,SwimWave.plus(along->over*(along-.45F)+under,SwimWave.roll(p,.12F,.30F,.32F,4,12,16)));
        }
        // THE BREACH: arched back in the air, the head and the tail both thrown back from the middle.
        if(breaching) {float bow=10*air;heave=SwimWave.plus(heave,along->-bow*Mth.sin(along*Mth.PI));}
        SwimWave.pitches(SPINE,heave,pitch);
        // THE FLUKES LAG THE PEDUNCLE: they read the stroke half a radian late on top of wherever the rest put them.
        SwimWave.pitches(SPINE,SwimWave.stroke(SPINE,STROKE,phase,amplitude),plain);
        SwimWave.pitches(SPINE,SwimWave.stroke(SPINE,STROKE,phase-.55F,amplitude),lagged);
        float flex=lagged[FLUKES]-plain[FLUKES];
        // And in the dive they come up past the stock, their undersides to the sky.
        float flukeLift=sounding?1.3F*SwimWave.bump(p,.2F,.8F):0;
        // What the flukes actually do, for the floor as well as for the parts.
        float[] actual=pitch.clone();
        actual[FLUKES]=pitch[FLUKES]+flex+flukeLift;

        // ---- THE WHOLE ANIMAL'S PITCH: the entity's own, unless a sequence of its own is steering the body.
        // A dive hands the body back to the entity's own pitch over its last part, so there is no snap when it ends.
        float steer=Math.max(Math.max(up,lunge),breaching?1:sounding?1-SwimWave.ramp(p,.6F,1F):0);
        float entity=Mth.clamp(state.pitch,-PITCH,PITCH)*(1-steer);
        float bodyPitch=entity-.62F*lunge;
        if(sounding) bodyPitch+=.12F*SwimWave.bump(p,.45F,1.2F);
        if(breaching) bodyPitch+=-1.0F*(SwimWave.ramp(p,0,.12F)-SwimWave.ramp(p,.30F,.52F))-.12F*SwimWave.bump(p,.52F,.85F);

        // ---- THE TURN, AND EVERY ROLL
        SwimWave.bends(SPINE,turn,BEND,yaw);
        float rolled=rollState*ROLL*MobAnimations.stroke(p,.45F);
        float twist=breaching?1.0F*(SwimWave.ramp(p,.12F,.42F)-SwimWave.ramp(p,.52F,.95F)):0;
        float bodyRoll=-BANK*turn+rolled+twist+lunge*.20F+(1-up)*.02F*Mth.sin(t*.033F+own*1.6F);

        // ---- WHERE IT RIDES: the surface's lift, the stroke's own heave at the pivot, and never through its floor.
        float surface=SURFACE_LIFT*Math.max(up,arch);
        float wanted=heave.up(SPINE.along(SPINE.pivot()))+surface;
        float low=SwimWave.lowest(SPINE,actual,yaw,0,bodyPitch,bodyRoll);
        // A texel of room: the boxes' corners between the stations and the lobes' own twist are not in the walk.
        body.y=SWIM_Y-Math.max(wanted,-REST-low+CLEAR);
        body.xRot=pitch[BODY]+bodyPitch;
        body.yRot=yaw[BODY]+(1-up)*.02F*Mth.sin(t*.021F+own);
        body.zRot=bodyRoll;
        float breathing=MobAnimations.breathe(t,up>.5F?.09F:.030F,own);
        body.yScale=1+(up>.5F?.030F:.014F)*breathing;

        // ---- THE SPINE, link by link: each the chord of the wave less its parent's.
        head.xRot=pitch[HEAD]-pitch[BODY]-.10F*air-lunge*(1-gulp)*.12F;
        head.yRot=yaw[HEAD]-yaw[BODY];
        head.zRot=rolled*.05F;
        mid.xRot=pitch[MID]-pitch[BODY];
        mid.yRot=yaw[MID]-yaw[BODY];
        mid.zRot=rolled*.10F;
        stock.xRot=pitch[STOCK]-pitch[MID];
        stock.yRot=yaw[STOCK]-yaw[MID];
        float fluke=actual[FLUKES]-pitch[STOCK];
        float flukeYaw=yaw[FLUKES]-yaw[STOCK];
        // The two lobes are not one plate: the left one arrives a beat after the right, which is a flexible fluke.
        float late=lagged[FLUKES]-plain[FLUKES];
        flukeRight.xRot=.03F+fluke;
        flukeLeft.xRot=.025F+fluke+.25F*(late-flex)+.03F*Mth.sin(phase-1.1F);
        flukeRight.yRot=-.40F+flukeYaw;
        flukeLeft.yRot=.44F+flukeYaw;
        flukeRight.zRot=.02F+.025F*Mth.sin(phase-.9F)*amplitude;
        flukeLeft.zRot=-.03F-.022F*Mth.sin(phase-1.3F)*amplitude;
        // The hump is muscle and the fin on it skin over cartilage: both flex with the back they are on, late.
        hump.xRot=.04F*Mth.sin(phase-1.6F)*amplitude;
        hump.yScale=1+.03F*breathing;
        dorsal.xRot=-.20F+.05F*Mth.sin(phase-2.2F)*amplitude;
        dorsal.yRot=.03F*Mth.sin(phase-2.5F);
        dorsal.zRot=.02F+.05F*Mth.sin(phase-2.6F)*amplitude-bodyRoll*.08F;

        // ---- THE HEAD. The jaw hangs, so it lags the head a little; it opens wide only on a lunge.
        float gape=(1-up)*.04F*Math.max(0,Mth.sin(t*.012F+own));
        gape=Math.max(gape,lunge*(1-gulp)*.64F+gulp*lunge*.08F);
        jaw.xRot=.04F+gape+.02F*Mth.sin(phase-.4F)*amplitude;
        jaw.zRot=.015F+rolled*.02F;
        // THE THROAT PLEATS swell more than the jaw opens and stay swollen after a lunge (R349).
        float pouch=Math.max(gape,gulp*.80F);
        pleats.yScale=1+pouch*2.4F+.06F*breathing;
        pleats.zScale=1+pouch*.30F;
        pleats.xRot=pouch*.18F;
        ridge.xRot=.02F*Mth.sin(phase-.2F)*amplitude;
        ridge.yScale=1+.05F*breathing;
        ridge.zScale=1+.02F*breathing;

        // ---- THE FLIPPERS. pec_right is on +x, which is the animal's LEFT in the world; pec_left is its right.
        // They are held LEVEL IN THE WORLD through a bank -- the body leans and they do not, which is how a flipper
        // steers and is also what keeps four blocks of it out of the sea bed -- with the inside one held forward as a
        // brake and angled against the turn, and the outside one swept back. A pitch angles both as hydroplanes; a
        // breach and a lunge fling them wide; and whenever the body is over on one side the LOW one folds back along
        // the flank, and in a roll the high one comes up out of the water and SLAPS.
        float scull=Mth.sin(t*.028F+own),scullOther=Mth.sin(t*.025F+own+1.7F);
        float spread=Math.max(air,lunge);
        float plane=.6F*entity;
        float level=-.8F*bodyRoll;
        float lowRight=Mth.clamp(bodyRoll/ROLL,0,1.4F),lowLeft=Mth.clamp(-bodyRoll/ROLL,0,1.4F);
        float slap=Math.abs(rolled)/ROLL*MobAnimations.stroke(p*3,.7F);
        pecRight.xRot=.12F+.05F*scull+plane+up*.20F+lunge*.30F+.25F*Math.max(0,-turn);
        pecLeft.xRot=.10F+.05F*scullOther+plane+up*.18F+lunge*.26F+.25F*Math.max(0,turn);
        pecRight.yRot=-.44F-.06F*scull-.20F*Math.max(0,turn)+.30F*Math.max(0,-turn)+spread*.35F-lowRight*.90F;
        pecLeft.yRot=.48F+.06F*scullOther+.20F*Math.max(0,-turn)-.30F*Math.max(0,turn)-spread*.35F+lowLeft*.90F;
        pecRight.zRot=.13F+.08F*scull+level-spread*.75F*(1-lowRight)-lowRight*.60F+up*.10F;
        pecLeft.zRot=-.16F-.08F*scullOther+level+spread*.75F*(1-lowLeft)+lowLeft*.60F+slap*.55F-up*.10F;
    }
}
