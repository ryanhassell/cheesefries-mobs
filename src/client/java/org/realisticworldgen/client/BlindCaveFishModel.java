package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;

/** R291, R334. The blind cave fish.
 *
 *  <h2>The silhouette is what a fish loses in a cave, not what it gains</h2>
 *  It is not a cod with the paint taken off. A cave fish is BLUNT: the skull is rounded over where the eye sockets
 *  would be -- there is no socket, no bulge and no shadow, which is why the head reads as a thumb rather than as a
 *  face -- the body is deep at the shoulder and falls away fast to a narrow peduncle, and the tail is a ROUND fan and
 *  not a fork, because nothing that lives in still black water needs a fork. Against a cod's flat plank this animal
 *  is short, deep and tapered, and that is the whole of what tells the two apart at eight blocks in a cave.
 *
 *  The one thing it has that a surface fish has not is the LATERAL LINE, and it is the only detail on the animal: a
 *  row of pits along each flank and a spray of them over the snout, which is what it reads the water with. It is
 *  painted and not modelled -- at one texel to the model unit a pit is a texel -- and it is the reason there is no
 *  eye texel anywhere on the skin.
 *
 *  <h2>Three states, and the middle one is the animal</h2>
 *  <ul>
 *  <li><b>Drift.</b> Slow, nose a little down, a long lazy wave running the length of it, the pectorals sculling out
 *      of step with one another, the gills working. It is going nowhere and looks it.</li>
 *  <li><b>Hold.</b> Facing the current. THE BODY GOES STIFF -- the travelling wave all but stops -- and the TAIL
 *      alone beats, fast and shallow, against water that is trying to take the animal away; the pectorals come
 *      forward and brace out flat, and the whole fish trembles. That is what holding station looks like, and it is the
 *      opposite of the drift in every term: rate up, amplitude down, body rigid, fins locked. A player watching a
 *      shoal of them do it together is reading the current off them, which is the point (R291).</li>
 *  <li><b>Flinch.</b> A C-start: the body folds into a C in two frames and unfolds through the next four, the tail
 *      cracking round behind it, every fin clamped flat against the flank. Fast, ugly, and over in under two seconds.</li>
 *  </ul>
 *
 *  Nothing in any of the three is mirror-symmetric: the two pectorals sit at different angles, beat at different
 *  rates and are a beat and a half apart, and the whole animal rolls slowly about its own length at rest. */
public final class BlindCaveFishModel extends EntityModel<BlindCaveFishRenderState> {
    /** How the pectorals lie: out and level when the fish is braced, back along the flank when it bolts. */
    static final float FIN_BRACE=.30F,FIN_CLAMP=1.30F;
    /** The rates the body wave runs at in the three states. A hold is nearly four times a drift and a tenth of its
     *  amplitude, which is the difference between going nowhere slowly and working hard to stay put. */
    static final float DRIFT_RATE=.30F,HOLD_RATE=1.05F,BOLT_RATE=1.55F;

    private final ModelPart body,head,dorsal,anal,caudal,tip;
    private final ModelPart[] pectorals=new ModelPart[2];

    public BlindCaveFishModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        body=root.getChild("body");
        head=body.getChild("head");
        dorsal=body.getChild("dorsal");
        anal=body.getChild("anal");
        pectorals[0]=body.getChild("pectoral_right");
        pectorals[1]=body.getChild("pectoral_left");
        caudal=body.getChild("caudal");
        tip=caudal.getChild("tip");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE BELLY IS A STRAIGHT LINE AND THE BACK TAPERS DOWN TO MEET IT. That one sentence is the whole shape, and
        // it is what two rejected builds got wrong.
        //
        // REJECTED, first: a body four units deep and two and a half long, which at this scale is a CUBE. REJECTED,
        // second: three boxes each CENTRED on the animal's own axis -- 3x3, then 2x2, then a 1x1 peduncle -- which
        // narrows from BOTH sides at once, so the silhouette from the right came out a DUMBBELL: a block, a waist, a
        // block, a tail, with nothing in it that read as a fish. A fish does not narrow from both sides. Its belly
        // runs nearly straight from the throat to the anal fin and the taper is almost all off the BACK, which is why
        // a fish in profile is a wedge; so every section here is hung from a CONSTANT belly line by its own `up`
        // offset, and the steps in the cross-section fall where the dorsal and the anal fin cover them.
        var body=root.addOrReplaceChild("body",ModelShapes.run(ModelShapes.Axis.Z,0,
                new ModelShapes.Section(0,0,3,3,3,0,0),
                new ModelShapes.Section(0,7,5,2,2,.2F,.5F),
                new ModelShapes.Section(0,12,7,1,1,.15F,1F)),PartPose.offset(0,20.9F,0));
        // The head, in two boxes off the front of the body: a blunt rounded snout that steps up into the shoulder, so
        // the profile RISES from the nose to the dorsal and falls the whole rest of the way. No eye, no socket, no
        // bulge anywhere on it.
        body.addOrReplaceChild("head",ModelShapes.run(ModelShapes.Axis.Z,-3,
                new ModelShapes.Section(14,0,-1,2,2,0,.4F),
                new ModelShapes.Section(14,5,0,3,3,0,0)),PartPose.offsetAndRotation(0,0,0,.05F,0,0));
        // The dorsal is set BACK, over the second third, which is where a characin's is and is what keeps the profile
        // from reading as a salmon; the anal sits behind and below it. Both cover a step in the body's cross-section.
        body.addOrReplaceChild("dorsal",ModelShapes.plane(24,0,ModelShapes.Axis.X,0,-2,0,2,2),
                PartPose.offset(0,-1.45F,2.2F));
        body.addOrReplaceChild("anal",ModelShapes.plane(29,0,ModelShapes.Axis.X,0,0,0,2,2),
                PartPose.offset(0,1.35F,4.2F));
        // The pectorals: flat planes at the shoulder, at DIFFERENT angles, which is the one line that keeps the
        // resting pose off the mirror.
        pectoral(body,"pectoral_right",1,34,0);
        pectoral(body,"pectoral_left",-1,34,3);
        // The tail is a ROUND fan in two planes hinged part way along, so the trailing edge follows the root a beat
        // late -- which is what makes a tail read as a membrane and not as a paddle. It hangs off the body's own last
        // section, so there is no separate stalk part for the silhouette to break at.
        var caudal=body.addOrReplaceChild("caudal",ModelShapes.plane(44,0,ModelShapes.Axis.X,0,-1.5F,0,3,2),
                PartPose.offset(0,1F,7));
        caudal.addOrReplaceChild("tip",ModelShapes.plane(49,0,ModelShapes.Axis.X,0,-2,0,4,2),PartPose.offset(0,0,2));
        return LayerDefinition.create(mesh,64,16);
    }
    private static void pectoral(net.minecraft.client.model.geom.builders.PartDefinition body,String name,int side,int u,int v) {
        // Each side gets its own rest angle out of the jitter sequence, on its own track: no two fins alike, by
        // construction rather than by an author remembering (R366).
        float fan=ModelShapes.vary(.55F,.30F,side>0?0:1,side>0?3:5);
        float droop=ModelShapes.vary(.18F,.45F,side>0?0:1,side>0?7:9);
        body.addOrReplaceChild(name,ModelShapes.plane(u,v,ModelShapes.Axis.Y,side>0?0:-2,0,-1,2,2),
                PartPose.offsetAndRotation(side*1.4F,.6F,.4F,side*droop,-side*fan,0));
    }

    @Override public void setupAnim(BlindCaveFishRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float hold=state.hold,bolt=state.startle;
        float drift=Math.max(0,1-hold-bolt);

        // ONE WAVE, THREE SETTINGS. The rate goes up and the amplitude comes down as the fish works harder, which is
        // the whole difference between a drift and a station hold; and each part down the body reads the same wave
        // LATER than the one in front of it, which is what makes it a wave rather than three parts wagging.
        float rate=DRIFT_RATE*drift+HOLD_RATE*hold+BOLT_RATE*bolt;
        float beat=t*rate+own;
        float bodyAmp=.085F*drift+.012F*hold+.26F*bolt;
        float tailAmp=.34F*drift+.30F*hold+.80F*bolt;
        body.yRot+=bodyAmp*Mth.sin(beat);
        caudal.yRot+=tailAmp*Mth.sin(beat-1.55F);
        // The trailing edge of the fan is the same wave two and a half ticks late: the secondary motion R334 asks for,
        // and the cheapest line in the model.
        tip.yRot+=tailAmp*.55F*Mth.sin(t*rate*1F+own-2.35F);

        // THE C-START. A bolt is not a fast swim: the animal folds, and the fold runs OUT of it rather than round it.
        // Half a cycle of a much slower curve on top of the beat, so the first two frames are a C and the rest is the
        // unfolding, which is what a startled fish does and why it ends up pointing somewhere new.
        if(bolt>0) {
            float fold=Mth.sin(t*.55F+own)*bolt;
            body.yRot+=fold*.30F;
            caudal.yRot-=fold*.30F;
        }

        // THE HOLD. Stiff, nose level, and shivering: the tremble is what says the water is pushing and the fish is
        // pushing back, and without it a still fish in a current is just a still fish.
        float shiver=hold*.022F*MobAnimations.tremble(t,1.9F);
        body.zRot+=shiver+drift*.075F*Mth.sin(t*.055F+own*1.7F);
        body.xRot+=drift*.075F+hold*-.03F+.02F*Mth.sin(t*.041F+own)+bolt*.10F*Mth.sin(t*.8F);
        body.y+=drift*.12F*Mth.sin(t*.06F+own*2.1F);

        // THE GILLS, always, whatever else it is doing: the idle R334 will not do without. The head swells a little
        // and sweeps slowly, faster when the fish is working.
        float gill=.055F*Mth.sin(t*(.24F+.5F*hold)+own);
        head.xScale=head.zScale=1+gill;
        head.yRot+=drift*.12F*Mth.sin(beat+.65F)+hold*.03F*Mth.sin(t*1.3F+own);
        head.xRot+=-.05F*Mth.cos(t*.09F+own)+hold*.05F;

        // THE FINS. Sculling out of step at rest, braced forward and flat in the current, clamped to the flank in a
        // bolt. The two sides differ in rate, in phase and in amplitude, in every state.
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float own2=own+s*1.9F;
            float scull=drift*(.30F+.05F*s)*Mth.sin(t*(.17F+.04F*s)+own2);
            float clamp=bolt*FIN_CLAMP;
            pectorals[s].yRot+=side*(-scull-hold*FIN_BRACE*(1+.09F*s)+clamp);
            pectorals[s].zRot+=side*(drift*.16F*Mth.cos(t*(.13F+.03F*s)+own2)+hold*.10F+shiver*(s==0?2:-2.3F));
            pectorals[s].xRot+=drift*.10F*Mth.sin(t*.11F+own2+1.2F)-bolt*.25F;
            // A clamped fin collapses along its rays; it does not stay its full span flat on the flank.
            pectorals[s].xScale=pectorals[s].zScale=1-.45F*bolt;
        }
        // The unpaired fins read the body's own wave a beat late, and lie down when the fish bolts.
        dorsal.yRot+=bodyAmp*1.6F*Mth.sin(MobAnimations.lag(beat,1.6F))-bolt*.10F;
        dorsal.xRot+=-.16F*bolt+drift*.07F*Mth.sin(t*.08F+own);
        dorsal.yScale=1-.35F*bolt;
        anal.yRot+=bodyAmp*2.2F*Mth.sin(MobAnimations.lag(beat,2.4F));
        anal.xRot+=.18F*bolt+drift*.06F*Mth.cos(t*.07F+own*1.4F);
    }
}
