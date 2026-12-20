package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;

/** VOLCANIC UNDERWORLD, VU-F3. The lava lizard (a Galapagos lava lizard, Microlophus: a real, heat-proof lizard of black lava
 *  fields) on the SF lizard's model, UNCHANGED: the same ten parts, the same texture layout (28 x 16), the same idle, bask, freeze
 *  and dart (all of it read from {@link LizardModel#pose}), so a skin laid for one fits the other. The one thing it adds is the
 *  DISPLAY a lava lizard is known for: four push-ups, quick and stiff, the whole front half hoisted on straightened arms with
 *  the hind legs braced, the head thrown up to show the throat, a held beat at the top and a drop; the tail drags low behind.
 *
 *  The numbers are worked from the model's own geometry (the legs are two-unit sticks hung 0.35 above the belly, tilted down 0.35
 *  at rest): to stand a foot on the ground again after the body has risen by R, a stick's tilt has to go from t0 to sin(t) =
 *  sin(t0) + R/2, and the fore legs also rise with the pitch. */
public final class LavaLizardModel extends EntityModel<LavaLizardRenderState> {
    /** The dart is the SF lizard's. */
    public static final Gait.Cycle DART=LizardModel.DART;

    public static LayerDefinition createBodyLayer() {return LizardModel.createBodyLayer();}

    private final ModelPart body,neck,head,t1,t2,t3;
    private final ModelPart[] legs=new ModelPart[4];
    private final Gait.Foot foot=new Gait.Foot();

    public LavaLizardModel(ModelPart root) {
        super(root);
        body=root.getChild("body");neck=body.getChild("neck");head=neck.getChild("head");
        t1=body.getChild("tail_1");t2=t1.getChild("tail_2");t3=t2.getChild("tail_3");
        legs[0]=body.getChild("leg_fl");legs[1]=body.getChild("leg_fr");legs[2]=body.getChild("leg_hl");legs[3]=body.getChild("leg_hr");
    }

    /** How high the body is hoisted at the top of a push-up (model units), and how far the front is tipped up. */
    static final float RISE=1.15F,PITCH=-.20F;

    /** The push-up display, laid over the pose the SF lizard's code made. {@code phase} 0..1 holds four push-ups: each is a quick
     *  rise, a held beat at the top and a drop, the first and last a touch lower than the middle two; {@code own} is the
     *  individual's phase, so two lizards never bob in step. */
    static void display(LizardModel.Pose p,float phase,float own) {
        float cyc=phase*4F;
        float f=cyc-(float)Math.floor(cyc);
        float up=LizardModel.win(f,0F,.26F)*(1-LizardModel.win(f,.60F,.84F));
        float set=.78F+.22F*Mth.sin(phase*Mth.PI);                       // the middle push-ups are the deepest
        float e=up*set;
        p.rootY-=RISE*e;
        p.bodyPitch+=PITCH*e;
        // fore sticks straighten to near vertical, the hind ones brace less (see the class note for the numbers)
        for(int i=0;i<4;i++) {
            int side=i%2==0?1:-1;
            p.legRoll[i]+=side*(i<2?.92F:.58F)*e;
            p.legYaw[i]*=1-.55F*e;                                          // the sticks swing in under the body as they straighten
        }
        // the head is thrown up at the top (the throat shows) and nods once on the way down
        float nod=Mth.sin(f*Mth.TWO_PI*2F)*up;
        p.neckPitch+=.40F*e;
        p.headPitch+=-.34F*e+.07F*nod;
        p.headYaw*=1-.8F*e;
        p.headRoll*=1-.8F*e;
        p.bodyYaw*=1-.8F*e;
        // the tail is held low and a little crooked at the tip, dragging behind the raised front
        p.tail1Pitch+=.05F*e;
        p.tail1Yaw*=1-.5F*e;p.tail2Yaw*=1-.4F*e;
        p.tail3Yaw+=.18F*e*Mth.sin(own+cyc*Mth.TWO_PI);
    }

    @Override public void setupAnim(LavaLizardRenderState s) {
        super.setupAnim(s);
        var p=LizardModel.pose(s,foot);
        if(s.display>=0&&s.bask<.5F) display(p,Math.clamp(s.display,0F,.9999F),s.individual*Mth.TWO_PI);
        body.y=LizardModel.BODY_Y+p.rootY;body.xRot=p.bodyPitch;body.yRot=p.bodyYaw;body.zRot=p.bodyRoll;
        LizardModel.neckAndHead(neck,head,p);
        t1.xRot=p.tail1Pitch;t1.yRot=p.tail1Yaw;
        t2.visible=p.tipVisible;t2.yRot=p.tail2Yaw;t2.xRot=p.tail2Pitch;t2.zScale=p.tipScale;
        t3.visible=p.endVisible;t3.yRot=p.tail3Yaw;
        LizardModel.legs(legs,p);
    }
}
