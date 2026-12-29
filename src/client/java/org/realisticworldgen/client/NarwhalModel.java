package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;

/** R364, R334. The narwhal. THREE THINGS MAKE THE SILHOUETTE and two of them are absences:
 *  <ul>
 *  <li>NO DORSAL FIN. A narwhal has none -- only a low ridge of knuckles along the back, which is drawn here as a
 *      shallow strip and not a fin. Every other whale shape a player has ever seen has a fin on top, so leaving it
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
 *  spiral painted on it reads as a stick from every angle but one. In the rare two-tusked form the upper right
 *  tooth also erupts. It is a little shorter, with the same left-handed spiral.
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
    private final ModelPart[] tusk=new ModelPart[TUSK_LINKS],rightTusk=new ModelPart[TUSK_LINKS];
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
        ModelPart left=melon,right=melon;
        for(int i=0;i<TUSK_LINKS;i++) {
            left=tusk[i]=left.getChild("tusk"+i);
            right=rightTusk[i]=right.getChild("tusk_right"+i);
        }
    }

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-6F,-6F,-12F,12F,12F,19F),PartPose.offset(0F,15F,0F));
        var mid=body.addOrReplaceChild("mid",CubeListBuilder.create()
                .texOffs(62,0).addBox(-5F,-5F,-1F,10F,10F,13F),PartPose.offset(0F,0F,5F));
        mid.addOrReplaceChild("ridge",CubeListBuilder.create()
                .texOffs(24,54).addBox(-1F,-1.75F,-1.7F,2F,2F,8F),PartPose.offset(0F,-4F,4F));
        var stock=mid.addOrReplaceChild("stock",CubeListBuilder.create()
                .texOffs(46,31).addBox(-3F,-3F,-1F,6F,6F,11F)
                .texOffs(44,54).addBox(-2F,-2F,9F,4F,4F,6F),PartPose.offset(0F,0F,10F));
        stock.addOrReplaceChild("flukes",CubeListBuilder.create()
                .texOffs(0,66).addBox(-8F,-1F,-1F,16F,2F,5F)
                .texOffs(42,66).addBox(-11F,-0.5F,1F,8F,1F,6F)
                .texOffs(70,66).addBox(3F,-0.5F,1F,8F,1F,6F),PartPose.offset(0F,0F,14F));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,31).addBox(-5.5F,-5.6F,-10F,11F,11F,12F),PartPose.offset(0F,0F,-10F));
        head.addOrReplaceChild("blowhole",CubeListBuilder.create()
                .texOffs(54,73).addBox(-1.5F,-0.4F,-1F,3F,1F,2F),PartPose.offset(0F,-5.4F,-5F));
        var melon=head.addOrReplaceChild("melon",CubeListBuilder.create()
                .texOffs(80,31).addBox(-4.5F,-5F,-6F,9F,9F,7F),PartPose.offset(0F,0F,-8F));
        addTusk(melon,"tusk",PartPose.offsetAndRotation(1.5F,0.2F,-5F,-0.0799361F,-0.0600393F,0F));
        addTusk(melon,"tusk_right",PartPose.offsetAndRotation(-2.1F,0.2F,-5F,-.08F,.07F,0F).withScale(.90F));
        body.addOrReplaceChild("fin_left",CubeListBuilder.create()
                .texOffs(98,66).addBox(-1F,-1F,-2F,9F,2F,5F),PartPose.offsetAndRotation(5F,3F,-7F,0.15708F,-0.453786F,0.296706F));
        body.addOrReplaceChild("fin_right",CubeListBuilder.create()
                .texOffs(0,73).addBox(-8F,-1F,-2F,9F,2F,5F),PartPose.offsetAndRotation(-5F,3F,-7F,0.139626F,0.436332F,-0.314159F));
        return LayerDefinition.create(mesh,128,128);
    }

    // Scale the entire chain at its socket so all five sections still meet and keep the native UVs.
    private static void addTusk(PartDefinition melon,String name,PartPose socket) {
        var tusk0=melon.addOrReplaceChild(name+"0",CubeListBuilder.create()
                .texOffs(0,54).addBox(-1.5F,-1.5F,-8F,3F,3F,9F),socket);
        var tusk1=tusk0.addOrReplaceChild(name+"1",CubeListBuilder.create()
                .texOffs(64,54).addBox(-1.5F,-1.5F,-6.5F,3F,3F,7F),PartPose.offsetAndRotation(0F,0F,-7.5F,0F,0F,0.418879F));
        var tusk2=tusk1.addOrReplaceChild(name+"2",CubeListBuilder.create()
                .texOffs(84,54).addBox(-1F,-1F,-5.5F,2F,2F,6F),PartPose.offsetAndRotation(0F,0F,-6F,0F,0F,0.418879F));
        var tusk3=tusk2.addOrReplaceChild(name+"3",CubeListBuilder.create()
                .texOffs(28,73).addBox(-1F,-1F,-4.5F,2F,2F,5F),PartPose.offsetAndRotation(0F,0F,-5F,0F,0F,0.418879F));
        tusk3.addOrReplaceChild(name+"4",CubeListBuilder.create()
                .texOffs(42,73).addBox(-0.5F,-0.5F,-4.5F,1F,1F,5F),PartPose.offsetAndRotation(0F,0F,-4F,0F,0F,0.418879F));
    }

    @Override public void setupAnim(NarwhalRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float rise=Math.clamp(state.up,0,1),swing=Math.clamp(state.sweep,0,1);
        // Work can already be CRUISE while the strike is still at full extension.
        float stun=Math.clamp(state.strikeWeight(),0,swing),spar=swing-stun;

        // ---- THE DRIVE. A whale's tail goes UP AND DOWN. The wave starts at the shoulders and each part behind
        // reads the SAME curve a few ticks earlier, which is what makes it run backwards down the animal instead of
        // the whole body bending at once.
        // Fade the travelling wave as the breathing pose takes over. Changing
        // the rate against lifetime ticks skips whole strokes on older animals.
        float rate=.10F;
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
        body.yRot=(1-rise)*.05F*Mth.sin(t*.04F+own)+(stun*.30F+spar*.14F)*Mth.sin(t*.55F+own);
        // A tusk swung hard also DIPS the animal, which is what makes the sweep read as a blow rather
        // than a turn -- but the dip is spent out of the same clearance the wave uses, so it is small.
        body.xRot+=(stun*.02F+spar*.01F)*Mth.sin(t*.55F+own+.6F);
        body.zRot=(1-rise)*.04F*Mth.sin(t*.07F+own*1.6F)+swing*.03F*Mth.sin(t*.55F+own+.8F);
        // Breathing is a real breath: the barrel swells and empties, slowly, and faster at the surface.
        float breath=Mth.lerp(rise,MobAnimations.breathe(t,.055F,own),MobAnimations.breathe(t,.16F,own));
        body.yScale=1+Mth.lerp(rise,.018F,.035F)*breath;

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
        // reason a ridge on a back does not read as a sticker.
        ridge.xRot=(1-rise)*.05F*wellBehind;
        ridge.yScale=1+.05F*breath;

        // ---- THE HEAD ----
        // A melon is soft and it moves. Cruising, the head leads the wave; breathing, it is held UP clear of the
        // water; sweeping the tusk, the whole front third turns and the body follows it a beat late.
        head.xRot=(1-rise)*-.08F*wave+rise*-.34F+(stun*.10F-spar*.16F);
        head.yRot=(stun*.62F+spar*.26F)*Mth.sin(t*.55F+own+.35F)+(1-rise)*.08F*Mth.sin(t*.03F+own*2.1F);
        head.zRot=swing*.14F*Mth.sin(t*.55F+own+1.1F)+(1-rise)*.03F*Mth.sin(t*.045F+own);
        melon.xScale=1+.04F*breath;
        melon.yScale=1+.05F*breath;
        // The blowhole OPENS at the surface, and it is two texels: it is drawn by being scaled, which is the only
        // honest way to open a hole that small without a second part.
        blowhole.xScale=1+rise*.3F*Math.max(0,Mth.sin(t*.16F+own));
        blowhole.zScale=1+rise*.5F;

        // ---- THE TUSK ----
        // At rest it is straight and it still moves, because it is on a melon that moves. In a sweep it whips, and
        // the whip runs OUT along it -- the tip arrives last, which is what a five-foot lever does.
        for(int i=0;i<TUSK_LINKS;i++) {
            float along=i/(float)(TUSK_LINKS-1);
            float whip=(stun*.20F+spar*.10F)*Mth.sin(MobAnimations.lag(t,i*1.6F)*.55F+own)*(.3F+along);
            tusk[i].yRot=(i==0?-.06F:0)+whip;
            tusk[i].xRot=(i==0?-.08F:0)+(1-rise)*.02F*Mth.sin(MobAnimations.lag(t,i*1.2F)*rate+own)*(1+along)
                    +spar*.05F*along;
            tusk[i].zRot=(i==0?0:TWIST)+swing*.04F*along*Mth.sin(t*.55F+own);
            tusk[i].visible=state.tusked;
            // Both teeth follow the same sweep. Only the socket splays outward, never the twist.
            rightTusk[i].setRotation(tusk[i].xRot,(i==0?.07F:0)+whip,tusk[i].zRot);
            rightTusk[i].visible=state.tusked&&state.twinTusked;
        }

        // ---- THE PECTORALS ----
        // They steer and they scull a little, on their own clock and NOT on each other's: two fins beating together
        // read as one object with a hinge in it.
        finLeft.xRot=.16F+(1-rise)*.20F*Mth.sin(t*.09F+own)+rise*.55F;
        finRight.xRot=.14F+(1-rise)*.19F*Mth.sin(t*.085F+own+1.4F)+rise*.52F;
        finLeft.zRot=.28F+(1-rise)*.10F*Mth.sin(t*.07F+own+.6F)-rise*.20F;
        finRight.zRot=-.32F-(1-rise)*.11F*Mth.sin(t*.075F+own+1.9F)+rise*.20F;
        finLeft.yRot=-.45F+swing*.18F*Mth.sin(t*.55F+own);
        finRight.yRot=.44F-swing*.16F*Mth.sin(t*.55F+own);

        // A listening bank into the whistle. The head leads, with a small counterstroke
        // at the near flipper. Neither the swim clock nor the actual course changes.
        float listen=Math.copySign(MobAnimations.ease(Math.abs(state.answer)),state.answer)*(1-rise)*(1-swing);
        head.yRot-=.17F*listen;
        body.yRot-=.055F*listen;
        mid.yRot+=.055F*listen;
        body.zRot+=.09F*listen;
        finLeft.xRot+=.32F*Math.max(0,listen);
        finRight.xRot+=.32F*Math.max(0,-listen);
    }
}
