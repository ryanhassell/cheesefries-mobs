package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.Orca;

import static org.realisticworldgen.client.CetaceanMotion.pulse;
import static org.realisticworldgen.client.CetaceanMotion.sample;

/** Eight blocks from nose to fluke. The art and stroke keys live in art/orca. */
public final class OrcaModel extends EntityModel<OrcaRenderState> {
    private static final float SCALE=16F/6,DEG=Mth.DEG_TO_RAD;
    public static final float SWIM_Y=10F,PITCH=.5F;
    private final CetaceanMotion.Clearance clearance=new CetaceanMotion.Clearance();
    private final ModelPart body,head,jaw,mid,dorsal,tail,stock,flukeRight,flukeLeft,pecRight,pecLeft,tipRight,tipLeft;

    public OrcaModel(ModelPart root) {
        super(root,RenderTypes::entityCutoutCull);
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
        tipRight=pecRight.getChild("tip_right");
        tipLeft=pecLeft.getChild("tip_left");
    }

    // Studio faces -Z with +Y up. Minecraft's model frame reverses X and Y.
    // Each paddle bends about its entire shared edge. Culling keeps the pale
    // underside of each zero-thickness fluke separate from the dark upper face.
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,23).addBox(-4,-4.5F,-11,8,9,13,new CubeDeformation(.14F)),
                PartPose.offset(0,SWIM_Y,0).withScale(SCALE));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,64).addBox(-4,-4,-8,8,6,10)
                .texOffs(0,92).addBox(-3,-2.42F,-10,6,4,4,new CubeDeformation(.16F)),PartPose.offset(0,0,-9));
        head.addOrReplaceChild("jaw",CubeListBuilder.create().texOffs(0,80).addBox(-3,-.25F,-7.7F,6,2,10),
                PartPose.offset(0,1.75F,-2));
        var mid=body.addOrReplaceChild("mid",CubeListBuilder.create()
                .texOffs(0,0).addBox(-4,-5,-2,8,10,13,new CubeDeformation(.32F)),PartPose.ZERO);
        mid.addOrReplaceChild("dorsal",CubeListBuilder.create().texOffs(34,45).addBox(0,-10.75F,-3,0,11,7),
                PartPose.offsetAndRotation(0,-4,3,-4*DEG,0,-DEG));
        var tail=mid.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(0,45).addBox(-3,-4,-2,6,8,11),
                PartPose.offset(0,0,9));
        var stock=tail.addOrReplaceChild("stock",CubeListBuilder.create()
                .texOffs(36,64).addBox(-2,-3,-2,4,6,7)
                .texOffs(32,80).addBox(-1,-2,3,2,4,6),PartPose.offset(0,0,7));
        stock.addOrReplaceChild("fluke_right",CubeListBuilder.create().texOffs(20,92).addBox(-7,0,-1,7,0,7),
                PartPose.offsetAndRotation(0,0,7,3*DEG,0,-2*DEG));
        stock.addOrReplaceChild("fluke_left",CubeListBuilder.create().texOffs(0,100).addBox(0,0,-1,7,0,7),
                PartPose.offsetAndRotation(0,0,7,3*DEG,0,3*DEG));
        var right=body.addOrReplaceChild("pec_right",CubeListBuilder.create().texOffs(28,100).addBox(-4.5F,0,-3,5,0,6),
                PartPose.offsetAndRotation(-3.2F,2.5F,-7,6*DEG,18*DEG,-32*DEG));
        var left=body.addOrReplaceChild("pec_left",CubeListBuilder.create().texOffs(0,107).addBox(-.5F,0,-3,5,0,6),
                PartPose.offsetAndRotation(3.2F,2.5F,-7,4*DEG,-19*DEG,34*DEG));
        right.addOrReplaceChild("tip_right",CubeListBuilder.create().texOffs(22,107).addBox(-4,0,-3,4,0,6),
                PartPose.offsetAndRotation(-4.5F,0,0,0,0,-10*DEG));
        left.addOrReplaceChild("tip_left",CubeListBuilder.create().texOffs(42,107).addBox(0,0,-3,4,0,6),
                PartPose.offsetAndRotation(4.5F,0,0,0,0,12*DEG));
        return LayerDefinition.create(mesh,64,128);
    }

    // Local rotations from the swim clip, in Studio degrees. The spine has a key
    // every three frames. The slower paddles and dorsal have one every six.
    private static final float[] HEAVE={-.27F,-.31F,-.13F,.12F,.32F,.26F,.09F,-.1F},
            CHEST={2,.5F,-2,-2.5F,-1,1,2,2.7F},
            ROLL={-1,-1.7F,-1.5F,-.5F,1,1.6F,1.5F,.2F},
            HEAD={-3,-1,2,4,3,.5F,-2,-3.5F},
            MID={-4,2,7,6,3,-3,-7,-6},
            TAIL={-12,-5,7,13,11,4,-5,-11},
            STOCK={-11,-11,-4,7,13,12,5,-6},
            FLUKES={7,-13,-22,-21,-10,9,21,20},
            FLEX_R={-5,-4,-1,2,3,1,-3,-5},
            FLEX_L={4,4,2,-1,-4,-2,2,3},
            DORSAL={3,6,5,2},LEAN={-2,-3,1,0},
            PITCH_R={-8,-3,0,-5},SWEEP_R={-20,-15,-16,-21},DROP_R={-36,-28,-27,-33},TIP_R={-8,-15,-6,-5},
            PITCH_L={-5,1,-2,-9},SWEEP_L={19,17,20,23},DROP_L={33,30,29,38},TIP_L={9,17,11,5};

    @Override public void setupAnim(OrcaRenderState s) {
        super.setupAnim(s);
        float p=Math.clamp(s.phase,0,1);
        float up=Math.clamp(s.up,0,1),dash=Math.clamp(s.dash,0,1),plunge=Math.clamp(s.plunge,0,1);
        float press=Math.clamp(s.press,0,1),ball=Math.clamp(s.ball,0,1)*(1-dash);
        boolean line=s.work==Orca.Work.LINE,blowing=s.work==Orca.Work.BLOW;
        float arch=s.work==Orca.Work.DIVE?pulse(p,0,.47F,1):0;
        float formation=s.formation<0?(line?1:0):s.formation;
        float turn=Math.clamp(s.turn,-1,1)*(1-up)*(1-formation);
        float steering=Math.clamp(s.pitch,-PITCH,PITCH)*(1-Math.max(up,arch));
        float phase=s.stroke/Mth.TWO_PI+(line?0:s.individual);
        float cycle=phase-Mth.floor(phase);
        float effort=Math.max(dash,Math.clamp(s.effort,0,1));
        float power=(.23F+.77F*effort)*(1-.65F*up)*(1-.72F*arch);
        float bank=turn*Mth.lerp(ball,-.37F,.92F);
        // The baitball and seal goals send PASS with phase zero. The dash already
        // eases on and off, including the release as PASS changes back to BALL.
        float pass=s.work==Orca.Work.PASS||s.work==Orca.Work.BALL?dash:0;
        float bite=pass*(.45F+.55F*pulse(cycle,0,.40F,1));
        float circling=s.ageInTicks/50F+s.individual;
        float slap=ball*pulse(circling-Mth.floor(circling),0,.1F,.3F);

        // BlowGoal sends two breaths. Let the crown break the surface before
        // the dorsal comes through, then carry the stock up into the dive.
        float breath=p*Orca.BLOWS;
        float exhale=blowing?up*pulse(breath-Mth.floor(breath),0,.17F,.78F):0;
        float lift=(10.5F+CetaceanMotion.surfaceCorrection(s,1.9F,Orca.SURFACED))*up+2*exhale;
        body.y=SWIM_Y-lift-SCALE*power*sample(HEAVE,cycle);
        body.xRot=steering+.36F*arch+.42F*plunge-.10F*exhale-DEG*power*sample(CHEST,cycle);
        body.yRot=12*DEG*turn;
        body.zRot=bank+DEG*((1-formation)*power*sample(ROLL,cycle)+11*pass+9*press);
        head.xRot=.1F*arch-.05F*dash-DEG*power*sample(HEAD,cycle);
        head.yRot=DEG*(20*turn+press*Math.clamp(s.yRot,-16,16));
        jaw.xRot=DEG*(22*bite+14*press*pulse(cycle,0,.30F,.58F));

        // Each link inherits the previous one's bend. The lobes share both
        // steering axes and feather only at the outer edges.
        mid.xRot=.10F*arch+.14F*exhale-DEG*power*sample(MID,cycle);
        tail.xRot=.14F*arch+.09F*plunge-DEG*power*sample(TAIL,cycle);
        stock.xRot=.17F*arch-.34F*slap-DEG*power*sample(STOCK,cycle);
        flukeRight.xRot=flukeLeft.xRot=.35F*arch+.23F*plunge-.49F*slap-DEG*power*sample(FLUKES,cycle);
        mid.yRot=-13*DEG*turn;
        tail.yRot=-12*DEG*turn;
        stock.yRot=-10*DEG*turn;
        flukeRight.yRot=flukeLeft.yRot=-4*DEG*turn;
        flukeRight.zRot=DEG*sample(FLEX_R,cycle);
        flukeLeft.zRot=DEG*sample(FLEX_L,cycle);
        dorsal.xRot=-DEG*sample(DORSAL,cycle);
        dorsal.zRot=DEG*(sample(LEAN,cycle)+5*turn);

        // Sweep from the shoulder, flex about the wrist's Z axis. Banking
        // opens the inside paddle and folds the far one back against the body.
        float tuck=Math.max(dash,plunge);
        pecRight.xRot=-DEG*sample(PITCH_R,cycle)+.55F*steering+.19F*Math.max(0,turn);
        pecLeft.xRot=-DEG*sample(PITCH_L,cycle)+.55F*steering+.19F*Math.max(0,-turn);
        pecRight.yRot=-DEG*sample(SWEEP_R,cycle)+.29F*tuck-.17F*turn;
        pecLeft.yRot=-DEG*sample(SWEEP_L,cycle)-.29F*tuck-.17F*turn;
        pecRight.zRot=DEG*sample(DROP_R,cycle)-.56F*bank+.18F*tuck;
        pecLeft.zRot=DEG*sample(DROP_L,cycle)-.56F*bank-.18F*tuck;
        tipRight.zRot=DEG*sample(TIP_R,cycle)+.08F*turn;
        tipLeft.zRot=DEG*sample(TIP_L,cycle)+.08F*turn;
        // Follow the adult with a short neck turn and an inside shoulder
        // adjustment. Counter-turn the next joint to preserve the tail stroke.
        if(s.isBaby&&s.watch!=0) {
            float look=s.watch*(1-Math.max(Math.max(up,dash),Math.max(press,plunge)))
                    *(1-.75F*Math.abs(turn));
            body.yRot-=.075F*look;
            mid.yRot+=.075F*look;
            head.yRot-=.14F*look;
            pecLeft.yRot+=.12F*look;
            pecRight.yRot+=.12F*look;
        }
        float pressure=0;
        if(s.kelpBrush!=0) brushPast(s.kelpBrush);
        else if(s.familyRoll!=0&&(s.work==Orca.Work.FAMILY_LEFT||s.work==Orca.Work.FAMILY_RIGHT
                ||s.work==Orca.Work.CRUISE)) showBelly(s);
        else if(s.gravelRub>0&&(s.work==Orca.Work.GRAVEL_RUB||s.work==Orca.Work.CRUISE)) {
            pressure=s.gravelRub;
            rub(pressure,cycle);
        }
        if(blowing&&s.spyhop!=0) lookAround(s,up,cycle);
        float available=s.floorDistance/(s.scale*s.ageScale);
        // The rounded midsection extends .32 model units beyond its box on
        // each axis. Include that painted edge when it rocks across the bed.
        if(available<4) clearance.apply(body,available-pressure/16F);
        CetaceanMotion.scaleCalf(body,s.ageScale);
    }

    /** Settle the belly onto the gravel and rock gently with the swim stroke.
     * Draw both paddles back and raise the chin so the jaw stays off the bed. */
    private void rub(float pressure,float cycle) {
        float rock=Mth.sin(cycle*Mth.TWO_PI);
        body.y+=5.2F*pressure;
        body.xRot=Mth.lerp(pressure,body.xRot,-.012F);
        body.zRot=Mth.lerp(pressure,body.zRot,.16F*rock);
        head.xRot=Mth.lerp(pressure,head.xRot,-.11F);
        mid.xRot*=1-.9F*pressure;
        mid.zRot-=.04F*rock*pressure;
        tail.xRot=Mth.lerp(pressure,tail.xRot,.11F+.04F*rock);
        stock.xRot*=1-.75F*pressure;
        pecRight.yRot+=.54F*pressure;
        pecLeft.yRot-=.54F*pressure;
        pecRight.zRot=Mth.lerp(pressure,pecRight.zRot,.23F);
        pecLeft.zRot=Mth.lerp(pressure,pecLeft.zRot,-.23F);
        tipRight.zRot=Mth.lerp(pressure,tipRight.zRot,.06F);
        tipLeft.zRot=Mth.lerp(pressure,tipLeft.zRot,-.06F);
    }

    /** Bank away, exposing the white belly to the other swimmer. Bring the
     * near paddle forward and unwind down the spine while the flukes beat. */
    private void showBelly(OrcaRenderState s) {
        float lift=Math.clamp(s.familyRoll,-1,1);
        float roll=(s.isBaby?1.07F:.86F)*lift;
        body.zRot-=roll;
        head.yRot-=.12F*lift;
        mid.zRot+=.38F*roll;
        tail.zRot+=.35F*roll;
        stock.zRot+=.18F*roll;
        float glide=1-.35F*Math.abs(lift);
        mid.xRot*=glide;
        tail.xRot*=glide;
        stock.xRot*=glide;
        var near=lift>0?pecLeft:pecRight;
        var wrist=lift>0?tipLeft:tipRight;
        near.yRot+=.42F*lift;
        near.zRot-=.20F*lift;
        wrist.zRot-=.23F*lift*Math.abs(lift);
    }

    /** Roll the near shoulder up, trail its paddle through the fronds and
     * let the wrist yield last. The spine keeps its own stroke and turn. */
    private void brushPast(float signed) {
        float lift=Math.clamp(signed,-1,1);
        float sweep=lift*Math.abs(lift);
        body.zRot-=.16F*lift;
        head.zRot+=.08F*lift;
        mid.zRot+=.07F*lift;
        tail.zRot+=.05F*lift;
        var near=lift>0?pecLeft:pecRight;
        var far=lift>0?pecRight:pecLeft;
        var wrist=lift>0?tipLeft:tipRight;
        near.yRot-=.39F*sweep;
        near.zRot+=.06F*lift;
        wrist.zRot+=.19F*sweep*Math.abs(lift);
        far.zRot+=.13F*lift;
    }

    /** A slow head-first lift. The calf rises less far. The lower spine bows back
     * and the flukes scull while the pectorals steady the animal at the top. */
    private void lookAround(OrcaRenderState s,float up,float cycle) {
        float look=Math.clamp(s.spyhop,-1F,1F)*up;
        float height=Math.abs(look);
        float scull=Mth.sin(cycle*Mth.TWO_PI)*height;
        body.y-=4.3F*height;
        body.xRot-=(s.isBaby?.78F:.97F)*height;
        head.xRot-=.10F*height;
        head.yRot-=.15F*look;
        mid.xRot+=.08F*height;
        tail.xRot+=.14F*height-.06F*scull;
        stock.xRot-=.13F*height+.09F*scull;
        flukeRight.xRot+=.20F*height+.22F*scull;
        flukeLeft.xRot=flukeRight.xRot;
        pecLeft.yRot-=.18F*height;
        pecRight.yRot+=.18F*height;
        pecLeft.zRot-=.17F*height+.08F*scull;
        pecRight.zRot+=.17F*height-.08F*scull;
        tipLeft.zRot+=.08F*scull;
        tipRight.zRot-=.08F*scull;
    }
}
