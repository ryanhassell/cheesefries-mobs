package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;

/** R292, R334. The cave olm.
 *
 *  <h2>Long, low, and three things stuck on it</h2>
 *  The proportions are the animal and they are extreme: it is a block long and a fifth of a block tall, so from the
 *  side it is a LINE, and the three things that break the line are what a player recognises -- the flat blunt head, the
 *  six red gill frills standing out behind it, and the tail, which is the back half of the animal and is flattened into
 *  a blade. The legs are almost not there: four planes an inch long, which is exactly what an olm's are, and which is
 *  why an olm on a cave floor reads as an eel with a mistake in it until it moves.
 *
 *  Built as a CHAIN (R366): the tail is four linked parts off the back of the body, each shorter and narrower than the
 *  one in front, each with its own rest bend out of the jitter sequence -- so the animal lies in a shallow S at rest
 *  rather than dead straight, and the ripple has somewhere to travel.
 *
 *  <h2>Three states, and the first one is the point</h2>
 *  <ul>
 *  <li><b>Still.</b> It is lying on the bottom and it is NOT a statue, which is the whole difficulty. What moves is
 *      the gills -- six of them, each on its own beat, wafting the way a frill in still water does -- the flanks, very
 *      slowly, and one foot, now and then. The tail lies over to one side and drifts back across the floor over about
 *      twenty seconds, too slowly to watch and fast enough that it is somewhere else when you look again. Nothing
 *      travels, nothing repeats on a beat a viewer can pick out, and a player who stops and watches it can tell it is
 *      alive.</li>
 *  <li><b>Ripple.</b> Disturbed, it swims -- with the WHOLE BODY, nose to tail-tip, one wave, and slowly. The head
 *      leads, every link reads the wave later than the one in front of it, and the amplitude grows all the way back so
 *      the tail is doing four times what the shoulders are. The legs fold back along the flanks and trail, because a
 *      swimming salamander has no use for them and does not hold them out.</li>
 *  <li><b>Take.</b> The one fast thing it ever does: the head comes up off the floor, the body gathers, and it lunges
 *      the length of itself at whatever it has come for. Over in a second, and then it settles again.</li>
 *  </ul> */
public final class CaveOlmModel extends EntityModel<CaveOlmRenderState> {
    /** Links in the tail. Four is the fewest that reads as a travelling wave rather than as a hinge. */
    public static final int TAIL=4;
    /** Gill frills a side. */
    public static final int GILLS=3;
    /** How high the body rides: an olm at rest is ON the floor, so the belly sits at the floor of its own box. */
    static final float LIE_Y=22.6F;
    /** How far the body lifts off the bottom once it is swimming. */
    static final float SWIM_LIFT=1.1F;

    private final ModelPart body,head,snout;
    private final ModelPart[] tail=new ModelPart[TAIL];
    private final ModelPart[] fins=new ModelPart[2];
    private final ModelPart[][] gills=new ModelPart[2][GILLS];
    private final ModelPart[][] legs=new ModelPart[2][2],feet=new ModelPart[2][2];

    public CaveOlmModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        body=root.getChild("body");
        head=body.getChild("head");
        snout=head.getChild("snout");
        for(int s=0;s<2;s++) {
            for(int g=0;g<GILLS;g++) gills[s][g]=head.getChild((s==0?"gill_right":"gill_left")+g);
            for(int i=0;i<2;i++) {
                legs[s][i]=body.getChild((s==0?"leg_right":"leg_left")+i);
                feet[s][i]=legs[s][i].getChild("foot");
            }
        }
        var at=body;
        for(int i=0;i<TAIL;i++) {at=at.getChild("tail"+i);tail[i]=at;}
        fins[0]=tail[TAIL-2].getChild("fin");
        fins[1]=tail[TAIL-1].getChild("fin");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // The trunk, in two boxes: wider at the shoulder, narrowing and sagging a little behind, offset across so the
        // animal is not a stack of squares on one axis.
        // THE SECTION LENGTHS ARE WHOLE NUMBERS, and that is not tidiness. A box of fractional depth gives every
        // face of it a fractional texel origin, and a skin authored one character to one texel then lands half a
        // texel out along the whole animal -- which no render shows and no check catches, because the geometry is
        // perfectly sound. Four and five, and the UV sheet is on the grid the art is drawn on.
        var body=root.addOrReplaceChild("body",ModelShapes.run(ModelShapes.Axis.Z,-2,
                new ModelShapes.Section(0,0,2,3,2),
                new ModelShapes.Section(0,8,7,3,2,.2F,.15F)),PartPose.offset(0,LIE_Y,0));
        // The head: FLAT and blunt and as wide as the shoulders, held a hair down, with a narrower snout off the front
        // of it. No eyes -- not a socket, not a bulge. Where they would be, the skin has skin.
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(18,0).addBox(-1.5F,-1,-4,3,2,4),
                PartPose.offsetAndRotation(0,.05F,-2,.05F,0,0));
        head.addOrReplaceChild("snout",CubeListBuilder.create().texOffs(34,0).addBox(-1,-.5F,-2,2,1,2),
                PartPose.offsetAndRotation(0,.25F,-4,-.04F,.03F,0));
        // THE GILLS. Three frills a side, standing out and BACK off the skull, each a flat plane banked well over so
        // one quad reads from the side, from above and from in front -- and every one of the six given its own fan,
        // droop and bank out of the jitter sequence, on separate tracks for the two sides.
        ModelShapes.pairedLimbs(head,"gill",GILLS,1.4F,-.5F,-.4F,.9F,-.85F,-1.25F,-.30F,.70F,.34F,
                (side,index)->ModelShapes.plane(side>0?0:14,17+index*4,ModelShapes.Axis.Y,side>0?0:-3,0,-1,3,3));
        // THE LEGS, and there is almost nothing to them: an upper plane two units long with a foot plane off its end,
        // hung far apart -- the fore pair at the shoulder and the hind pair three quarters of the way back, which is
        // where a salamander's are and is what makes the trunk read as long.
        // THE DROOP AND THE BANK ARE BOTH NEARLY NOTHING, and that is measured rather than chosen. A four-unit leg
        // drooping half a radian off a hip a unit and a half above the floor puts its foot a unit and a half INTO the
        // floor, and a blade banked .42 adds four tenths more at its outer edge; the check found both. An olm's legs
        // are tiny and splayed nearly level, which is what the animal actually has and what fits inside its own box.
        // REJECTED: a four-unit leg out of each hip. The front render came back eleven units wide on a body three
        // wide, and the four planes read as WINGS -- which is not a criticism of the angle, it is a fact about the
        // length: an olm's legs are about an eighth of it and nothing longer will ever read as one. Three units, and
        // banked over far enough that they are legs seen from the front and not a pair of paddles.
        var built=ModelShapes.pairedLimbs(body,"leg",2,1.4F,.6F,.4F,5.6F,.10F,-.14F,.10F,.35F,.30F,
                (side,index)->ModelShapes.plane(28,17+index*3,ModelShapes.Axis.Y,side>0?0:-2,0,-1,2,2));
        for(int s=0;s<2;s++) for(int i=0;i<2;i++)
            built[s][i].addOrReplaceChild("foot",
                    ModelShapes.plane(38,17+(s*2+i)*3,ModelShapes.Axis.Y,s==0?0:-1,0,-1,1,2),
                    PartPose.offsetAndRotation(s==0?2:-2,0,0,0,0,(s==0?1:-1)*ModelShapes.vary(.20F,.55F,i,s+6)));
        // THE TAIL: a chain, so the ripple has links to run down. Each carries a rest bend of its own, so the animal
        // lies in a shallow S and never in a straight line.
        var links=ModelShapes.chain(body,"tail",TAIL,0,32,0,.2F,7,
                new ModelShapes.Taper(2.6F,3,2,.84F,0,.075F,0,.75F));
        // The fin is a vertical blade on the back two links only: an olm's tail is flattened at the END and round at
        // the root, and a fin down its whole length would read as an eel.
        links[TAIL-2].addOrReplaceChild("fin",ModelShapes.plane(16,32,ModelShapes.Axis.X,0,-3.3F,0,4,3),PartPose.ZERO);
        links[TAIL-1].addOrReplaceChild("fin",ModelShapes.plane(24,32,ModelShapes.Axis.X,0,-3.3F,0,4,3),PartPose.ZERO);
        return LayerDefinition.create(mesh,64,64);
    }

    @Override public void setupAnim(CaveOlmRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float swim=state.stir,take=state.take;
        float still=Math.max(0,1-swim);

        // THE RIPPLE. One wave, nose to tail tip, every link reading it LATER and HARDER than the one in front. The
        // rate is slow on purpose -- an olm is not a fish -- and there is a trace of it even at rest, which is what
        // keeps the resting pose from being a pose.
        float rate=.085F+.085F*swim;
        float wave=t*rate+own;
        float amp=.020F*still+.115F*swim;
        head.yRot+=amp*.7F*Mth.sin(wave+.5F);
        body.yRot+=amp*Mth.sin(wave);
        for(int i=0;i<TAIL;i++) {
            // Later and wider, link by link: the whole of what makes this a wave travelling down an animal rather than
            // four parts wagging together.
            float grow=1+i*1.15F;
            tail[i].yRot+=amp*grow*Mth.sin(wave-(i+1)*.72F);
            // And a little roll, out of phase with the yaw, so the blade of the tail sculls rather than wipes.
            tail[i].zRot+=amp*grow*.28F*Mth.sin(wave-(i+1)*.72F-1.1F);
        }
        // The fins trail the links they hang on by a beat and a half, which is what a membrane does behind the bone
        // that carries it.
        fins[0].yRot+=amp*3.2F*Mth.sin(wave-3.1F);
        fins[1].yRot+=amp*4.0F*Mth.sin(wave-3.9F);
        fins[0].xRot+=.05F*Mth.sin(t*.06F+own);
        fins[1].xRot+=.06F*Mth.sin(t*.055F+own+1.4F);

        // AT REST THE TAIL LIES OVER, and it comes back across the floor over about twenty seconds: too slow to watch,
        // fast enough to have moved when you look again. This is the single line that stops a motionless animal from
        // reading as a dropped prop.
        float lie=still*.30F*Mth.sin(t*.0075F+own*1.9F);
        tail[0].yRot+=lie;tail[1].yRot+=lie*.8F;tail[2].yRot+=lie*.5F;

        // BREATHING. The flanks, slowly, and the head a beat and a half behind them -- which is the right way round: a
        // salamander pumps its throat after its chest, not with it.
        float breath=MobAnimations.breathe(t,.055F,own);
        body.xScale=1+.045F*breath;
        body.yScale=1+.030F*breath;
        head.yScale=1+.05F*MobAnimations.breathe(MobAnimations.lag(t,3F),.055F,own);
        // The head sways at rest, and it is never in time with anything else on the animal.
        head.yRot+=still*.10F*Mth.sin(t*.031F+own*2.3F);
        head.xRot+=still*.05F*Mth.cos(t*.024F+own)+swim*-.08F;
        snout.yRot+=.09F*Mth.sin(t*.043F+own*1.3F);
        snout.xRot+=.04F*Mth.sin(t*.071F+own);

        // THE GILLS. Six frills, six beats, and no two alike: this is the idle, and on an animal that spends its life
        // not moving it is the whole of what says it is alive. They waft harder once it is swimming, because they are
        // and because it needs them to.
        for(int s=0;s<2;s++) for(int g=0;g<GILLS;g++) {
            float side=s==0?1:-1;
            float beat=t*(.13F+.031F*g+.017F*s)+own+g*1.7F+s*2.6F;
            float open=.22F+.30F*swim;
            gills[s][g].yRot+=side*(open*.55F*Mth.sin(beat)-swim*.22F);
            gills[s][g].zRot+=side*open*.45F*Mth.sin(beat*.71F+1.1F);
            gills[s][g].xRot+=open*.30F*Mth.cos(beat*.53F+g);
            // The frill itself opens and closes: a plane that only swings reads as a flap of skin, one that also
            // spreads reads as a filament.
            gills[s][g].xScale=gills[s][g].zScale=1+.14F*Mth.sin(beat*.9F+g*2.1F)+.12F*swim;
        }

        // THE LEGS. At rest they are braced out to the side and one of them shifts now and then; swimming, they fold
        // back along the flank and trail a beat behind the body's own wave.
        for(int s=0;s<2;s++) for(int i=0;i<2;i++) {
            float side=s==0?1:-1;
            float own2=own+s*1.3F+i*2.2F;
            // The shift: a slow saw wave, so the leg goes somewhere and then stays there, which is what a shift is.
            float shift=still*.16F*MobAnimations.saw(t*.0031F+ModelShapes.jitter(i,s+11));
            legs[s][i].yRot+=side*(-swim*1.05F+shift);
            legs[s][i].zRot+=side*(swim*.35F+still*.07F*Mth.sin(t*.028F+own2));
            legs[s][i].xRot+=still*.09F*Mth.sin(t*.035F+own2+1.1F)-swim*.16F;
            feet[s][i].yRot+=side*(swim*.45F*Mth.sin(wave-(1+i)*.6F)+shift*1.4F);
            feet[s][i].zRot+=side*still*.10F*Mth.cos(t*.033F+own2);
        }

        // OFF THE BOTTOM. A swimming olm rides clear of the floor and nose up a little; a still one has its belly on
        // it. The lift is applied to the body, so everything hung off it comes with it.
        body.y+=-SWIM_LIFT*swim;
        body.xRot+=-.07F*swim+still*.012F*Mth.sin(t*.019F+own);
        body.zRot+=still*.035F*Mth.sin(t*.013F+own*1.7F)+swim*.06F*Mth.sin(wave-.4F);

        // THE TAKE. The head comes up, the body gathers, and it goes: a quick easing forward of the whole animal with
        // the tail cracking once behind it. The phase comes from the goal on the server, so it lands on the same tick
        // on both sides.
        if(take>0) {
            float gather=Mth.sin(Mth.clamp(take,0,1)*Mth.PI);
            head.xRot+=-.42F*gather;
            // NO BODY PITCH HERE. The first build tipped the whole animal nose-up by an eighth of a radian, which on a
            // body this long is the TAIL going down -- and the tail is the part with a fin on it, so the check found
            // two and a third units of blade under the floor of the box. An olm lunging lifts its HEAD; the body goes
            // forward and a little up, and that is all.
            body.z+=-2.2F*MobAnimations.easeIn(take);
            body.y+=-.9F*gather;
            for(int i=0;i<TAIL;i++) tail[i].yRot+=gather*.20F*(i+1)*Mth.sin(t*.9F+own);
        }
    }
}
