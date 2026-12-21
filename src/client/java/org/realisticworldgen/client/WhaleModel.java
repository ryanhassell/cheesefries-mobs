package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.SwimWave;
import org.realisticworldgen.fabric.Whale;
import org.realisticworldgen.fabric.WhaleDisplay;

import static org.realisticworldgen.client.CetaceanMotion.pulse;
import static org.realisticworldgen.client.CetaceanMotion.sample;

/** A fourteen-block humpback, drawn at the six texels per block used by the whale shark. */
public final class WhaleModel extends EntityModel<WhaleRenderState> {
    public static final float SWIM_Y=-3F;
    private static final float CRUISE_Y=SWIM_Y-18;
    public static final int PECTORAL=66;
    static final float PEAK_BANK=.45F;
    public static final float BEND=.70F,BANK=.35F,PITCH=.35F,ROLL=.85F;
    public static final float BOX=3.4F,SEA=(float)((BOX+Whale.SURFACED)*16);
    public static final float SURFACE_LIFT=12;
    private static final float SCALE=16F/6;

    private final ModelPart body,head,jaw,mid,stock,peduncle,flukes,flukeRight,flukeLeft;
    private final ModelPart pecRight,pecLeft,wristRight,wristLeft;

    public WhaleModel(ModelPart root) {
        // The two surfaces of each fin have independent paint at identical depth.
        super(root,RenderTypes::entityCutoutCull);
        body=root.getChild("body");
        head=body.getChild("head");
        jaw=head.getChild("jaw");
        mid=body.getChild("mid");
        stock=mid.getChild("stock");
        peduncle=stock.getChild("peduncle");
        flukes=peduncle.getChild("flukes");
        flukeRight=flukes.getChild("fluke_right");
        flukeLeft=flukes.getChild("fluke_left");
        pecRight=body.getChild("pec_right");
        pecLeft=body.getChild("pec_left");
        wristRight=pecRight.getChild("wrist");
        wristLeft=pecLeft.getChild("wrist");
    }

    private static PartDefinition panel(PartDefinition parent,String name,int u,int v,
                                        float x,float y,float z,int w,int h,int d,PartPose pose) {
        return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v).addBox(x,y,z,w,h,d),pose);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        // Studio has +Y up and +X to the animal's right. Both axes reverse here.
        var body=panel(mesh.getRoot(),"body",0,0,-8,-6.2F,-20,16,16,22,PartPose.offset(0,CRUISE_Y,0).withScale(SCALE));
        var head=panel(body,"head",66,38,-7.5F,-6,-10,15,14,12,PartPose.offset(0,0,-18));
        panel(head,"ridge",0,97,-6.5F,-4.7F,-12.5F,13,8,14,PartPose.offset(0,0,-7.5F));
        // The grooved throat and tongue are opposite faces of the same moving lower jaw.
        var jaw=head.addOrReplaceChild("jaw",CubeListBuilder.create(),PartPose.offset(0,.75F,-6));
        panel(jaw,"pleats",48,72,-7,-4,-15,14,4,18,PartPose.offset(0,6.05F,0));

        var mid=panel(body,"mid",0,38,-6.5F,-5.5F,-2,13,14,20,PartPose.ZERO);
        panel(mid,"dorsal",92,97,0,-5.5F,-4,0,6,9,PartPose.offset(0,-4,11));
        var stock=panel(mid,"stock",0,72,-5,-4.8F,-2,10,11,14,PartPose.offset(0,0,16));
        var peduncle=stock.addOrReplaceChild("peduncle",CubeListBuilder.create(),PartPose.offset(0,0,10));
        panel(peduncle,"tip",54,97,-3,-3,-2,6,7,13,PartPose.ZERO);
        var fan=peduncle.addOrReplaceChild("flukes",CubeListBuilder.create(),PartPose.offset(0,0,9));
        panel(fan,"fluke_right",0,119,-17,0,-2,17,0,9,PartPose.rotation(0,16*Mth.DEG_TO_RAD,4*Mth.DEG_TO_RAD));
        panel(fan,"fluke_left",52,119,0,0,-2,17,0,9,PartPose.rotation(0,-16*Mth.DEG_TO_RAD,-4*Mth.DEG_TO_RAD));

        var right=panel(body,"pec_right",0,128,-14.5F,0,-3.5F,15,0,7,PartPose.offsetAndRotation(-6.5F,4.25F,-13,6*DEG,32*DEG,-28*DEG));
        var left=panel(body,"pec_left",44,128,-.5F,0,-3.5F,15,0,7,PartPose.offsetAndRotation(6.5F,4.25F,-13,5*DEG,-33*DEG,29*DEG));
        panel(right,"wrist",88,128,-11,0,-3.5F,11,0,7,PartPose.offsetAndRotation(-14.5F,0,0,0,0,-5*DEG));
        panel(left,"wrist",0,135,0,0,-3.5F,11,0,7,PartPose.offsetAndRotation(14.5F,0,0,0,0,4*DEG));
        return LayerDefinition.create(mesh,128,256);
    }

    // The hand-keyed loop in art/whale. Four-frame intervals for the power
    // stroke and eight-frame intervals for the head, blades and wing tips.
    private static final float DEG=Mth.DEG_TO_RAD;
    private static final float[] HEAVE={-.42F,-.35F,.10F,.53F,.70F,.57F,.16F,-.21F},
            CHEST={-2,-1.5F,1,2.3F,2,.8F,-1,-1.8F},
            HEAD={3,-2,-3,1},
            MID={-5,1,6,7,5,-1,-5,-7},
            STOCK={-12,-6,6,12,11,4,-7,-13},
            TAIL={-9,-12,-7,4,10,13,6,-3},
            FLUKES={13,-5,-21,-24,-12,6,22,25},
            CUP_R={6,-3,-6,2},CUP_L={-5,4,6,-3},
            PITCH_R={-8,-3,-7,-9},SWEEP_R={-31,-36,-38,-33},DROP_R={-24,-26,-29,-25},TIP_R={-7,-2,-6,-9},
            PITCH_L={-6,-6,-4,-8},SWEEP_L={35,38,38,34},DROP_L={26,24,28,27},TIP_L={5,3,7,8};

    private final CetaceanMotion.Clearance clearance=new CetaceanMotion.Clearance();

    /** Positions on the painted trailing edges, in blocks in the model frame. */
    void flukeEdges(PoseStack stack,Vector3f left,Vector3f right) {
        stack.pushPose();
        body.translateAndRotate(stack);
        mid.translateAndRotate(stack);
        stock.translateAndRotate(stack);
        peduncle.translateAndRotate(stack);
        flukes.translateAndRotate(stack);
        stack.pushPose();
        flukeLeft.translateAndRotate(stack);
        stack.last().pose().transformPosition(9/16F,0,4/16F,left);
        stack.popPose();
        flukeRight.translateAndRotate(stack);
        stack.last().pose().transformPosition(-9/16F,0,4/16F,right);
        stack.popPose();
    }

    private boolean leftRoll;

    /** Last painted unit of the long paddle that lifts during the roll. */
    void rollingTip(PoseStack stack,Vector3f out) {
        stack.pushPose();
        body.translateAndRotate(stack);
        (leftRoll?pecLeft:pecRight).translateAndRotate(stack);
        (leftRoll?wristLeft:wristRight).translateAndRotate(stack);
        stack.last().pose().transformPosition((leftRoll?10:-10)/16F,0,0,out);
        stack.popPose();
    }

    /** Just clear of the crown of the posed head, 3.6 blocks forward at rest. */
    void vent(PoseStack stack,Vector3f out) {
        stack.pushPose();
        body.translateAndRotate(stack);
        head.translateAndRotate(stack);
        stack.last().pose().transformPosition(0,-6.55F/16,-3.6F/16,out);
        stack.popPose();
    }

    static float breachRise(float phase) {
        return pulse(phase,.03F,.26F,.53F);
    }

    // The breach splash and the model share this exact water crossing.
    static float breachRise(Whale.Work work,float phase,WhaleDisplay.Release release) {
        if(work==Whale.Work.BREACH) return breachRise(phase);
        return release.work()==Whale.Work.BREACH?release.weight()*breachRise(release.phase()):0;
    }

    @Override public void setupAnim(WhaleRenderState s) {
        super.setupAnim(s);
        float p=Math.clamp(s.phase,0,1),up=Math.clamp(s.up,0,1);
        float roll=Math.clamp(s.roll,0,1),lunge=Math.clamp(s.lunging,0,1),gulp=Math.clamp(s.gulp,0,1);
        float turn=Math.clamp(s.turn,-1,1)*(1-up);
        boolean sounding=s.work==Whale.Work.SOUND,breach=s.work==Whale.Work.BREACH;
        float dive=sounding?pulse(p,.03F,.50F,1):0;
        float bow=breachRise(s.work,p,s.release);
        float arc=breach?p:s.release.phase();
        float weight=breach?1:s.release.amount(Whale.Work.BREACH);
        float twist=weight>0?weight*pulse(arc,.10F,.44F,.95F):0;
        float bankPhase=s.work==Whale.Work.ROLL?p:s.release.phase();
        float bank=s.work==Whale.Work.ROLL?roll:s.release.amount(Whale.Work.ROLL);
        leftRoll=s.leftRoll;
        float side=bank>0?bank*MobAnimations.stroke(bankPhase,PEAK_BANK):0;
        float steer=Math.clamp(s.pitch,-PITCH,PITCH)*(1-Math.max(Math.max(up,lunge),Math.max(dive,bow)));

        // The server supplies phase in radians and effort independently. A
        // travelling stroke stays continuous as the animal slows or surfaces.
        float phase=s.stroke/Mth.TWO_PI+s.individual;
        float cycle=phase-Mth.floor(phase);
        float power=(.28F+.72F*Math.clamp(s.effort,0,1))*(1-.70F*up)*(1-.92F*dive);
        // A launch has one power stroke, independent of where the individual
        // happened to be in its long cruise loop. Coast through the airborne
        // twist, then pick up the still-running swim clock after re-entry.
        if(weight>0) {
            float coast=SwimWave.ramp(arc,0,.11F)-SwimWave.ramp(arc,.49F,.87F);
            power*=1-weight*coast;
        }
        power+=lunge*.14F*(1-gulp);
        float breath=p*Whale.BLOWS;
        float exhale=s.work==Whale.Work.BLOW?up*pulse(breath-Mth.floor(breath),0,.16F,.72F):0;
        float arch=sounding?1-SwimWave.ramp(p,.47F,.95F):0;
        float rise=Math.max(up,arch);

        // Float near the surface with the wings level. The crown breaks the
        // water on each breath, followed by the back and then the flukes.
        float surface=SURFACE_LIFT*.30F+CetaceanMotion.surfaceCorrection(s,BOX,Whale.SURFACED);
        body.y=CRUISE_Y-surface*rise-3.5F*exhale-SCALE*power*sample(HEAVE,cycle);
        // A feeding lunge can interrupt the arc. Hand the pitch to the lunge
        // as the bow relaxes while the jaw follows the new action immediately.
        float climb=lunge*(1-bow);
        body.xRot=steer+.35F*dive-1.02F*bow-.57F*climb-.07F*exhale-DEG*power*sample(CHEST,cycle);
        body.yRot=10*DEG*turn;
        float lean=leftRoll?-side:side;
        body.zRot=-BANK*turn+ROLL*lean+twist+.18F*lunge;
        head.xRot=.11F*dive-.13F*bow-.10F*climb*(1-gulp)-DEG*power*sample(HEAD,cycle);
        head.yRot=11*DEG*turn;
        head.zRot=.04F*lean;

        // Stack local angles down the back. Each hinge transmits the bend
        // to its child before the two blades feather about the common fan.
        mid.xRot=.09F*exhale+.10F*dive+.09F*bow-DEG*power*sample(MID,cycle);
        stock.xRot=.18F*dive+.12F*bow-DEG*power*sample(STOCK,cycle);
        peduncle.xRot=.24F*dive+.15F*bow-DEG*power*sample(TAIL,cycle);
        flukes.xRot=.76F*dive-DEG*power*sample(FLUKES,cycle);
        if(weight>0&&arc<.36F) {
            // Run the loaded half-beat down the existing spine. The flukes
            // feather after the stock reverses. Release keeps this exact arc.
            float kick=.92F*DEG*weight*pulse(arc,0,.11F,.36F);
            float drive=.56F*SwimWave.ramp(arc,.10F,.24F);
            mid.xRot-=kick*sample(MID,drive);
            stock.xRot-=kick*sample(STOCK,drive);
            peduncle.xRot-=kick*sample(TAIL,drive);
            flukes.xRot-=kick*sample(FLUKES,drive);
        }
        mid.yRot=-14*DEG*turn;
        stock.yRot=-12*DEG*turn;
        peduncle.yRot=-8*DEG*turn;
        flukes.yRot=-6*DEG*turn;
        flukeRight.zRot=DEG*sample(CUP_R,cycle);
        flukeLeft.zRot=DEG*sample(CUP_L,cycle);

        // Expand down from the gum line so it stays closed when the pouch
        // remains full for several ticks after the bite.
        float gape=lunge*(1-gulp);
        jaw.xRot=.56F*gape;
        jaw.yScale=1+.52F*Math.max(gape,gulp);
        jaw.y=.75F-2.05F*(jaw.yScale-1);

        // All sweep comes from the shoulder. A local Z rotation leaves
        // the complete leading-to-trailing edge fixed at the wrist.
        float spread=Math.max(bow,lunge);
        float slap=side>0?side*MobAnimations.stroke(bankPhase*3,.7F):0;
        float trim=-.8F*body.zRot;
        float flare=.30F*up+.54F*spread;
        pecRight.xRot=-DEG*sample(PITCH_R,cycle)+.5F*steer+.23F*lunge+.16F*Math.max(0,turn);
        pecLeft.xRot=-DEG*sample(PITCH_L,cycle)+.5F*steer+.21F*lunge+.16F*Math.max(0,-turn);
        pecRight.yRot=-DEG*sample(SWEEP_R,cycle)-.31F*turn-.32F*spread;
        pecLeft.yRot=-DEG*sample(SWEEP_L,cycle)-.31F*turn+.32F*spread;
        pecRight.zRot=DEG*sample(DROP_R,cycle)+trim+flare;
        pecLeft.zRot=DEG*sample(DROP_L,cycle)+trim-flare;
        wristRight.zRot=DEG*sample(TIP_R,cycle)+.15F*turn+.21F*spread;
        wristLeft.zRot=DEG*sample(TIP_L,cycle)+.15F*turn-.21F*spread;
        // Mirror only the display. The asymmetric cruise and steering
        // transforms stay on their own shoulders throughout the bank.
        if(leftRoll) {
            pecLeft.yRot-=.45F*side;
            pecLeft.zRot-=.45F*side;
            pecRight.zRot-=.62F*slap;
            wristRight.zRot+=.26F*slap;
        } else {
            pecRight.yRot+=.45F*side;
            pecRight.zRot+=.45F*side;
            pecLeft.zRot+=.62F*slap;
            wristLeft.zRot-=.26F*slap;
        }
        // Brace the long flippers as the head dips and the bubbles escape.
        // Leave both wrists and the swimming stroke in their original cycles.
        if(s.work==Whale.Work.BUBBLES) {
            float brace=pulse(p,0,.32F,1);
            head.xRot+=.07F*brace;
            body.xRot+=.035F*brace;
            pecLeft.yRot+=.21F*brace;
            pecRight.yRot-=.21F*brace;
            pecLeft.zRot-=.12F*brace;
            pecRight.zRot+=.12F*brace;
        }
        clearance.apply(body,0);
        CetaceanMotion.scaleCalf(body,s.ageScale);
    }
}
