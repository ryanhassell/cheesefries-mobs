package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;
import org.realisticworldgen.fabric.Narwhal;

/** R364, R334. The narwhal. THREE THINGS MAKE THE SILHOUETTE and two of them are absences:
 *  <ul>
 *  <li>NO DORSAL FIN. A narwhal has none -- only a low ridge of knuckles along the back, which is drawn here as a
 *      shallow plane and not a fin. Every other whale shape a player has ever seen has a fin on top, so leaving it
 *      off is the single loudest thing this model does, and putting one on would make it a small beluga-shaped
 *      dolphin with a spike.</li>
 *  <li>NO BEAK. The head is a blunt melon that runs straight into the body, so there is no neck and no snout: the
 *      front of the animal is a dome.</li>
 *  <li>AND THE TUSK, which comes out of the LEFT side of the upper jaw and not the middle. That is what a real one
 *      does, it is free to draw, and it is the detail that makes the animal look observed rather than invented --
 *      a player who notices it once never stops noticing it.</li>
 *  </ul>
 *
 *  THE TUSK IS A SPIRAL and is built as one: five narrowing links, each turned a little further about its own long
 *  axis than the last, so the twist is in the GEOMETRY and the skin only has to shade it. A single long box with a
 *  spiral painted on it reads as a stick from every angle but one.
 *
 *  <h2>A whale beats UP AND DOWN</h2>
 *  The commonest mistake in an animated whale is a fish's tail, and it is a mistake a player spots instantly. The
 *  spine here carries a vertical wave and the flukes are HORIZONTAL planes on the end of it, each link a beat behind
 *  the one in front, so the drive runs backwards down the animal the way it actually does.
 *
 *  <h2>The four states are four different animals</h2>
 *  CRUISING it is level and the wave is shallow. RISING it is nose-up and the beat deepens. BREATHING it is vertical
 *  in a hole with its head out and everything else hanging straight down -- which is the pose R364 promises a player
 *  standing on the ice, and it is the only one they will usually get. And the TUSK states are the head and the whole
 *  front third swinging, with the body following a beat late, because a five-foot tooth is a lever and an animal
 *  swinging one has to put its shoulders into it. */
public final class NarwhalModel extends EntityModel<NarwhalRenderState> {
    /** How many links the spiral tusk has, and how far each is turned about its own axis past the last: the twist. */
    static final int TUSK_LINKS=5;
    static final float TWIST=.42F;
    /** Where the body hangs in the water, and how far the flukes trail the head, in ticks. */
    static final float SWIM_Y=15F;
    static final float TRAIL=3.5F;

    private final ModelPart body,mid,stock,flukes,head,melon,ridge,blowhole;
    private final ModelPart[] tusk=new ModelPart[TUSK_LINKS];
    private final ModelPart finLeft,finRight;

    public NarwhalModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        mid=body.getChild("mid");
        stock=mid.getChild("stock");
        flukes=stock.getChild("flukes");
        head=body.getChild("head");
        melon=head.getChild("melon");
        blowhole=head.getChild("blowhole");
        ridge=mid.getChild("ridge");
        finLeft=body.getChild("fin_left");
        finRight=body.getChild("fin_right");
        var at=melon;
        for(int i=0;i<TUSK_LINKS;i++) {at=at.getChild("tusk"+i);tusk[i]=at;}
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE SPINDLE. Thickest a third back from the head and tapering both ways, with the back line lifting a
        // little towards the tail stock -- a whale is not a cylinder and the "up" offsets are what say so.
        var body=root.addOrReplaceChild("body",ModelShapes.run(ModelShapes.Axis.Z,-12,
                new ModelShapes.Section(0,0,0,12,11,0,0),
                new ModelShapes.Section(0,25,12,13,12,0,.5F)),PartPose.offset(0,SWIM_Y,0));
        // Hinged twice behind the middle, so the drive is a WAVE running back and not a hinge in one place.
        var mid=body.addOrReplaceChild("mid",ModelShapes.run(ModelShapes.Axis.Z,0,
                new ModelShapes.Section(0,51,9,10,9,0,.5F),
                new ModelShapes.Section(0,71,17,6,6,0,1F)),PartPose.offset(0,0,12));
        // THE RIDGE, not a fin: a low line of knuckles along the back, drawn as one shallow upright plane. The
        // absence of a dorsal fin is the animal's loudest feature and this is what stands in its place.
        mid.addOrReplaceChild("ridge",ModelShapes.plane(44,99,ModelShapes.Axis.X,0,-2,0,2,12),
                PartPose.offset(0,-4.6F,0));
        var stock=mid.addOrReplaceChild("stock",CubeListBuilder.create().texOffs(0,87).addBox(-2,-2,0,4,4,6),
                PartPose.offset(0,1F,17));
        // THE FLUKES ARE HORIZONTAL. A plane lying flat, wide, and drawn as two halves that are NOT the same width
        // -- nothing on this animal is left mirror-symmetric.
        stock.addOrReplaceChild("flukes",
                CubeListBuilder.create().texOffs(0,99).addBox(0,0,0,11,0,10)
                        .texOffs(0,111).addBox(-10,0,-.5F,10,0,10),
                PartPose.offsetAndRotation(0,0,6,.04F,0,.03F));
        // THE HEAD IS A DOME with no neck and no beak: the front of a narwhal is a melon and then it is the body.
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(52,0).addBox(-6,-5.5F,-8,12,11,8),
                PartPose.offset(0,0,-12));
        var melon=head.addOrReplaceChild("melon",CubeListBuilder.create().texOffs(52,21).addBox(-4.5F,-4,-6,9,8,6),
                PartPose.offset(0,.5F,-8));
        head.addOrReplaceChild("blowhole",ModelShapes.plane(52,37,ModelShapes.Axis.Y,-1.5F,0,-2,3,4),
                PartPose.offset(0,-5.6F,-3F));
        // FR-0: the root link tips UP a little (-xRot lifts the -z end): pointing forward and drooping, the tip of a 2-block tusk
        // dipped 2.4 units under the box floor in the stun head-shake and failed the studio sink check.
        // FR-0: THE HEAD FACES -Z, so every link is built from -length to 0 and the next link sits a link's length further
        // towards -z; built the other way (+z) the whole tusk lay backward inside the melon and no view ever showed it.
        // THE TUSK, out of the LEFT side of the upper jaw, five narrowing links each turned further about its own
        // axis than the last, so the SPIRAL is geometry rather than a painted stripe.
        var at=melon;
        float length=8,thick=4;
        int v=0;
        for(int i=0;i<TUSK_LINKS;i++) {
            at=at.addOrReplaceChild("tusk"+i,
                    CubeListBuilder.create().texOffs(94,v).addBox(-thick/2,-thick/2,-Math.round(length),Math.round(thick),Math.round(thick),Math.round(length)),
                    i==0?PartPose.offsetAndRotation(2.2F,1.6F,-6,-.08F,-.06F,0)
                        :PartPose.offsetAndRotation(0,0,-length/.82F,ModelShapes.jitter(i,1)*.02F,ModelShapes.jitter(i,2)*.02F,TWIST));
            v+=Math.round(thick)+Math.round(length)+1;
            length*=.82F;thick=Math.max(2,thick*.85F);
        }
        // THE PECTORALS: small planes low on the flanks, banked differently on the two sides.
        body.addOrReplaceChild("fin_left",ModelShapes.plane(52,43,ModelShapes.Axis.Y,0,0,-3,7,6),
                PartPose.offsetAndRotation(5.5F,3.5F,-4,.16F,.22F,.28F));
        body.addOrReplaceChild("fin_right",ModelShapes.plane(52,51,ModelShapes.Axis.Y,-7,0,-3,7,6),
                PartPose.offsetAndRotation(-5.5F,3.5F,-4,.14F,-.26F,-.32F));
        return LayerDefinition.create(mesh,128,128);
    }

    @Override public void setupAnim(NarwhalRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float rise=Mth.clamp(state.up,0,1),swing=Mth.clamp(state.sweep,0,1);
        boolean spar=state.work==Narwhal.Work.SPAR;
        boolean stun=state.work==Narwhal.Work.STUN;

        // ---- THE DRIVE. A whale's tail goes UP AND DOWN. The wave starts at the shoulders and each part behind
        // reads the SAME curve a few ticks earlier, which is what makes it run backwards down the animal instead of
        // the whole body bending at once.
        float rate=.10F+.05F*rise;
        float wave=Mth.sin(t*rate+own);
        float behind=Mth.sin(MobAnimations.lag(t,TRAIL)*rate+own);
        float wellBehind=Mth.sin(MobAnimations.lag(t,TRAIL*2)*rate+own);

        // ---- THE BODY ----
        // Breathing in the hole it is VERTICAL with its head out: the whole animal stands on its tail, which is
        // exactly what a narwhal at a breathing hole does and is the one pose a player on the ice will ever see.
        // A NARWHAL COMING UP FOR AIR RISES, and this is where that is paid for. Its tail is three blocks behind
        // its middle: pitch the nose up without lifting the animal and the flukes go a block and a half through
        // the sea bed. So the rise lifts as it pitches -- which is what rising in the water IS.
        body.y=SWIM_Y-rise*15F;
        body.xRot=-rise*.45F+(1-rise)*.04F*wave;
        body.yRot=(1-rise)*.05F*Mth.sin(t*.04F+own)+swing*(stun?.30F:.14F)*Mth.sin(t*.55F+own);
        // A tusk swung hard also DIPS the animal, which is what makes the sweep read as a blow rather
        // than a turn -- but the dip is spent out of the same clearance the wave uses, so it is small.
        body.xRot+=swing*(stun?.02F:.01F)*Mth.sin(t*.55F+own+.6F);
        body.zRot=(1-rise)*.04F*Mth.sin(t*.07F+own*1.6F)+swing*.03F*Mth.sin(t*.55F+own+.8F);
        // Breathing is a real breath: the barrel swells and empties, slowly, and faster at the surface.
        float breath=MobAnimations.breathe(t,rise>.5F?.16F:.055F,own);
        body.yScale=1+(rise>.5F?.035F:.018F)*breath;

        // ---- THE WAVE DOWN THE SPINE ----
        mid.xRot=(1-rise)*.10F*behind+rise*.05F*Mth.sin(t*.05F+own);
        mid.yRot=swing*.10F*Mth.sin(MobAnimations.lag(t,2)*.55F+own);
        stock.xRot=(1-rise)*.15F*wellBehind+rise*.07F*Mth.sin(MobAnimations.lag(t,4)*.05F+own);
        // The flukes are the end of the wave and they trail furthest: the beat lands here last, which is the whole
        // reason the animal reads as driven from the middle rather than wagged from the tail.
        flukes.xRot=.04F+(1-rise)*.18F*Mth.sin(MobAnimations.lag(t,TRAIL*3)*rate+own)
                +rise*.09F*Mth.sin(MobAnimations.lag(t,6)*.05F+own);
        flukes.zRot=.03F+(1-rise)*.06F*wellBehind;
        // The ridge is skin over knuckles: it flexes with the back it is on, a beat behind it, which is the only
        // reason a flat plane on a back does not read as a sticker.
        ridge.xRot=(1-rise)*.05F*wellBehind;
        ridge.yScale=1+.05F*breath;

        // ---- THE HEAD ----
        // A melon is soft and it moves. Cruising, the head leads the wave; breathing, it is held UP clear of the
        // water; sweeping the tusk, the whole front third turns and the body follows it a beat late.
        head.xRot=(1-rise)*-.08F*wave+rise*-.34F+swing*(stun?.10F:-.16F);
        head.yRot=swing*(stun?.62F:.26F)*Mth.sin(t*.55F+own+.35F)+(1-rise)*.08F*Mth.sin(t*.03F+own*2.1F);
        head.zRot=swing*.14F*Mth.sin(t*.55F+own+1.1F)+(1-rise)*.03F*Mth.sin(t*.045F+own);
        melon.xScale=1+.04F*breath;
        melon.yScale=1+.05F*breath;
        // The blowhole OPENS at the surface, and it is two texels: it is drawn by being scaled, which is the only
        // honest way to open a hole that small without a second part.
        blowhole.yScale=1+rise*1.8F*Math.max(0,Mth.sin(t*.16F+own));
        blowhole.zScale=1+rise*.5F;

        // ---- THE TUSK ----
        // At rest it is straight and it still moves, because it is on a melon that moves. In a sweep it whips, and
        // the whip runs OUT along it -- the tip arrives last, which is what a five-foot lever does.
        for(int i=0;i<TUSK_LINKS;i++) {
            float along=i/(float)(TUSK_LINKS-1);
            float whip=swing*Mth.sin(MobAnimations.lag(t,i*1.6F)*.55F+own)*(stun?.20F:.10F)*(.3F+along);
            tusk[i].yRot=(i==0?-.06F:0)+whip;
            tusk[i].xRot=(i==0?-.08F:0)+(1-rise)*.02F*Mth.sin(MobAnimations.lag(t,i*1.2F)*rate+own)*(1+along)
                    +(spar?.05F*along:0);
            tusk[i].zRot=(i==0?0:TWIST)+swing*.04F*along*Mth.sin(t*.55F+own);
            tusk[i].visible=state.tusked;
        }

        // ---- THE PECTORALS ----
        // They steer and they scull a little, on their own clock and NOT on each other's: two fins beating together
        // read as one object with a hinge in it.
        finLeft.xRot=.16F+(1-rise)*.20F*Mth.sin(t*.09F+own)+rise*.55F;
        finRight.xRot=.14F+(1-rise)*.19F*Mth.sin(t*.085F+own+1.4F)+rise*.52F;
        finLeft.zRot=.28F+(1-rise)*.10F*Mth.sin(t*.07F+own+.6F)-rise*.20F;
        finRight.zRot=-.32F-(1-rise)*.11F*Mth.sin(t*.075F+own+1.9F)+rise*.20F;
        finLeft.yRot=.22F+swing*.18F*Mth.sin(t*.55F+own);
        finRight.yRot=-.26F-swing*.16F*Mth.sin(t*.55F+own);
    }
}
