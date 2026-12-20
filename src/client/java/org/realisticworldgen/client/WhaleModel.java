package org.realisticworldgen.client;

import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;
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

/** The great whale. Spine angles follow the moving animal. A separate wrist in each
 * pectoral and a common fluke hinge let the extremities trail a stroke or brace into a turn. */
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
    private final ModelPart wristRight,wristLeft,stockSkin,peduncle,tailSkin,flukes;
    private final float[] actual=new float[5];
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
        stockSkin=stock.getChild("sleeve");
        peduncle=stock.getChild("peduncle");
        tailSkin=peduncle.getChild("tip");
        flukes=peduncle.getChild("flukes");
        flukeRight=flukes.getChild("fluke_right");
        flukeLeft=flukes.getChild("fluke_left");
        pecRight=body.getChild("pec_right");
        pecLeft=body.getChild("pec_left");
        wristRight=pecRight.getChild("wrist");
        wristLeft=pecLeft.getChild("wrist");
    }

    private static CubeListBuilder stockSkin() {
        return ModelShapes.run(ModelShapes.Axis.Z,0,new ModelShapes.Section(360,0,48,16,24,0,1F));
    }

    // Split the existing two-sided 66 x 16 marking at the wrist. The upper and lower
    // faces are 66 texels apart on both sides of the animal, regardless of bone length.
    private static CubeListBuilder panel(int u,int start,int span,float x) {
        return CubeListBuilder.create()
                .texOffs(u+start,224).addBox(x,0,-8,span,0,16,Set.of(Direction.DOWN))
                .texOffs(u+start+PECTORAL-span,224).addBox(x,0,-8,span,0,16,Set.of(Direction.UP));
    }

    private static void pectoral(PartDefinition body,boolean right) {
        int u=right?0:172,sign=right?1:-1,arm=38,tip=PECTORAL-arm;
        var fin=body.addOrReplaceChild(right?"pec_right":"pec_left",
                panel(u,right?0:tip,arm,right?0:-arm),PartPose.offset(sign*19,2,-30));
        fin.addOrReplaceChild("wrist",panel(u,right?arm:0,tip,right?0:-tip),PartPose.offset(sign*arm,0,0));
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
                PartPose.offset(0,-14.5F,0));
        // THE LOWER JAW, long, and PROUD OF THE SNOUT -- a humpback's lower jaw runs past its upper one, which is the
        // second thing that makes the head read as a head.
        var jaw=head.addOrReplaceChild("jaw",ModelShapes.run(ModelShapes.Axis.Z,-50,
                new ModelShapes.Section(132,108,0,34,12,0,0)),PartPose.offset(0,13F,-2));
        // THE THROAT PLEATS: a flat plane under the jaw, because the grooves of a rorqual's throat are a surface and
        // not a shape, and a box there would give the animal a chin it does not have.
        jaw.addOrReplaceChild("pleats",ModelShapes.plane(0,176,ModelShapes.Axis.Y,-16,0,-48,32,44),
                PartPose.offset(0,6.05F,0));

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
                PartPose.offsetAndRotation(0,-1F,14,-.20F,0,.02F));
        // Keep rotations on unit-scale bones. Only the two skin sections taper. Each
        // extends into its parent so a raised tail cannot expose a gap at the hinge.
        var stock=mid.addOrReplaceChild("stock",CubeListBuilder.create(),PartPose.offset(0,1,36));
        stock.addOrReplaceChild("sleeve",stockSkin(),PartPose.offset(0,0,-6));
        var peduncle=stock.addOrReplaceChild("peduncle",CubeListBuilder.create(),PartPose.offset(0,0,26));
        peduncle.addOrReplaceChild("tip",stockSkin(),PartPose.offset(0,0,-6));
        var flukes=peduncle.addOrReplaceChild("flukes",CubeListBuilder.create(),PartPose.offset(0,0,20));
        flukes.addOrReplaceChild("fluke_right",ModelShapes.plane(248,176,ModelShapes.Axis.Y,0,0,-4,44,24),
                PartPose.offset(1,0,0));
        flukes.addOrReplaceChild("fluke_left",ModelShapes.plane(248,200,ModelShapes.Axis.Y,-44,0,-4,44,24),
                PartPose.offset(-1,0,0));

        pectoral(body,true);
        pectoral(body,false);
        return LayerDefinition.create(mesh,512,256);
    }

    /** One loop of the studio's, or one frame of the game's: see the class note for what each part of it is. */
    @Override public void setupAnim(WhaleRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI,p=Math.clamp(state.phase,0,1);
        var work=state.work;
        float up=Math.clamp(state.up,0,1),rollState=Math.clamp(state.roll,0,1);
        float lunge=Math.clamp(state.lunging,0,1),gulp=Math.clamp(state.gulp,0,1);
        float effort=Math.clamp(state.effort,0,1),turn=Math.clamp(state.turn,-1,1)*(1-up);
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
        System.arraycopy(pitch,0,actual,0,pitch.length);
        actual[FLUKES]=pitch[FLUKES]+flex+flukeLift;

        // ---- THE WHOLE ANIMAL'S PITCH: the entity's own, unless a sequence of its own is steering the body.
        // A dive hands the body back to the entity's own pitch over its last part, so there is no snap when it ends.
        float sequence=breaching?SwimWave.bump(p,0,.90F):sounding?1-SwimWave.ramp(p,.6F,1F):0;
        float steer=Math.max(Math.max(up,lunge),sequence);
        float entity=Math.clamp(state.pitch,-PITCH,PITCH)*(1-steer);
        float bodyPitch=entity-.62F*lunge;
        if(sounding) bodyPitch+=.12F*SwimWave.bump(p,.45F,1F);
        if(breaching) bodyPitch+=-1.0F*(SwimWave.ramp(p,0,.12F)-SwimWave.ramp(p,.30F,.52F))-.12F*SwimWave.bump(p,.52F,.85F);

        // ---- THE TURN, AND EVERY ROLL
        SwimWave.bends(SPINE,turn,BEND,yaw);
        float rolled=work==Whale.Work.ROLL?rollState*ROLL*MobAnimations.stroke(p,.45F):0;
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
        stockSkin.zScale=.76F;
        tailSkin.xScale=.72F;
        tailSkin.yScale=.63F;
        tailSkin.zScale=.59F;
        // The narrow tail follows the power stroke before the two lobes feather.
        float bend=actual[FLUKES]-pitch[STOCK];
        float yawBend=yaw[FLUKES]-yaw[STOCK];
        peduncle.xRot=.38F*bend;
        peduncle.yRot=.43F*yawBend;
        flukes.xRot=bend-peduncle.xRot;
        flukes.yRot=yawBend-peduncle.yRot;
        float cup=Math.clamp(flex*.5F,-.16F,.16F);
        flukeRight.xRot=.03F+cup*.25F;
        flukeLeft.xRot=.025F-cup*.25F;
        flukeRight.yRot=-.40F;
        flukeLeft.yRot=.44F;
        flukeRight.zRot=.02F+cup;
        flukeLeft.zRot=-.03F-cup;
        // The hump is muscle and the fin on it skin over cartilage: both flex with the back they are on, late.
        hump.xRot=.04F*Mth.sin(phase-1.6F)*amplitude;
        hump.yScale=1+.03F*breathing;
        dorsal.xRot=-.20F+.05F*Mth.sin(phase-2.2F)*amplitude;
        dorsal.yRot=.03F*Mth.sin(phase-2.5F);
        dorsal.zRot=.02F+.05F*Mth.sin(phase-2.6F)*amplitude-bodyRoll*.08F;

        // The lower jaw closes onto the rostrum before the pouch drains. Throat
        // pleats ride the jaw surface through the entire swallow.
        float gape=lunge*(1-gulp)*.61F;
        float pouch=Math.max(gape,gulp*.80F);
        jaw.xRot=.009F+gape;
        jaw.yScale=1+.56F*pouch;
        jaw.y=13F+2.4F*pouch;
        jaw.zRot=rolled*.01F;
        ridge.xRot=.005F*Mth.sin(phase-.2F)*amplitude;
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
        float lowRight=Math.clamp(bodyRoll/ROLL,0,1.4F),lowLeft=Math.clamp(-bodyRoll/ROLL,0,1.4F);
        float slap=Math.abs(rolled)/ROLL*MobAnimations.stroke(p*3,.7F);
        float trail=.09F+.12F*effort+.13F*gulp;
        wristRight.yRot=-trail+.04F*scullOther;
        wristLeft.yRot=trail-.04F*scull;
        wristRight.zRot=.08F*scullOther+.12F*turn+.21F*spread;
        wristLeft.zRot=-.08F*scull+.12F*turn-.21F*spread-.26F*slap;
        pecRight.xRot=.12F+.05F*scull+plane+up*.20F+lunge*.30F+.25F*Math.max(0,-turn);
        pecLeft.xRot=.10F+.05F*scullOther+plane+up*.18F+lunge*.26F+.25F*Math.max(0,turn);
        pecRight.yRot=-.44F-.06F*scull-.20F*Math.max(0,turn)+.30F*Math.max(0,-turn)+spread*.35F-lowRight*.90F;
        pecLeft.yRot=.48F+.06F*scullOther+.20F*Math.max(0,-turn)-.30F*Math.max(0,turn)-spread*.35F+lowLeft*.90F;
        pecRight.zRot=.13F+.08F*scull+level-spread*.75F*(1-lowRight)-lowRight*.60F+up*.10F;
        pecLeft.zRot=-.16F-.08F*scullOther+level+spread*.75F*(1-lowLeft)+lowLeft*.60F+slap*.55F-up*.10F;
    }
}
