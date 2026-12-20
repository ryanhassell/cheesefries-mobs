package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

/** SMALL FAUNA 2.32 (SF2-37 look A r2, installed by SF3 install card SF2-60). The PEBBLE TOAD (Oreophrynella nigra): six parts, 4 units
 *  long and 3 wide.
 *  <pre>
 *   body   3 x 2 x 2, the arched back
 *   head   3 x 2 x 2 butted on its front and carried a quarter lower; the eyes are PAINTED flush on its sides (a gold iris texel with the
 *          pupil behind it), nothing bulges
 *   legs   fore 1 x 2 x 1, hind 1 x 2 x 2, hips buried in the body so a one-link leg can plant exactly
 *  </pre>
 *  Every part hangs from a SPIN pivot at the centre of the ball, so the tumble rolls the whole animal about the middle of the ball it
 *  makes. In the ball the legs are inset stubs showing a 1-texel sole each. One 32 x 16 sheet ({@code textures/entity/pebble_toad/}). */
public final class PebbleToadModel extends EntityModel<PebbleToadRenderState> {
    public static final int TEX_W=32,TEX_H=16;
    /** A slow, four-beat lateral walk over a very short stride: the toad cannot hop, it plods. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,2.4F);
    static final float PIVOT_Y=22.5F,PIVOT_Z=1F,LEG=2F,STAND=2.5F,RAISE=.5F,CLEAR=.7F;
    static final String[] LEG_NAME={"leg_fr","leg_fl","leg_hr","leg_hl"};
    /** Where each leg's stub sits in the ball (height and fore-aft), uneven on purpose. */
    static final float[] BALL_Y={.15F,.55F,.75F,.2F},BALL_Z={-.9F,-.6F,.8F,1F};

    private final ModelPart spin,body,head;
    private final ModelPart[] legs=new ModelPart[4];
    private final Gait.Foot foot=new Gait.Foot();

    public PebbleToadModel(ModelPart root) {
        super(root);
        spin=root.getChild("spin");
        body=spin.getChild("body");
        head=spin.getChild("head");
        for(int i=0;i<4;i++) legs[i]=spin.getChild(LEG_NAME[i]);
    }

    /** UV blocks: body (0,0), head (10,0), fore right (20,0), fore left (24,0), hind right (0,4), hind left (6,4). */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var spin=mesh.getRoot().addOrReplaceChild("spin",CubeListBuilder.create(),PartPose.offset(0,PIVOT_Y,PIVOT_Z));
        spin.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1.5F,-1F,-1F,3,2,2),PartPose.ZERO);
        spin.addOrReplaceChild("head",CubeListBuilder.create().texOffs(10,0).addBox(-1.5F,-1F,-2F,3,2,2),PartPose.offset(0,.25F,-1F));
        spin.addOrReplaceChild("leg_fr",CubeListBuilder.create().texOffs(20,0).addBox(-.5F,0,-.5F,1,2,1),PartPose.offset(1F,-.5F,-1.5F));
        spin.addOrReplaceChild("leg_fl",CubeListBuilder.create().texOffs(24,0).addBox(-.5F,0,-.5F,1,2,1),PartPose.offset(-1F,-.5F,-1.5F));
        spin.addOrReplaceChild("leg_hr",CubeListBuilder.create().texOffs(0,4).addBox(-.5F,0,-1.5F,1,2,2),PartPose.offset(1F,-.5F,.5F));
        spin.addOrReplaceChild("leg_hl",CubeListBuilder.create().texOffs(6,4).addBox(-.5F,0,-1.5F,1,2,2),PartPose.offset(-1F,-.5F,.5F));
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    @Override public void setupAnim(PebbleToadRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float c=Math.clamp(st.ball,0,1);
        float speed=Math.min(1,st.walkAnimationSpeed);
        float drive=Gait.settle(speed)*(1-c);
        float gait=st.walkAnimationPos/WALK.stride();
        float sway=Mth.sin(gait*Mth.TWO_PI)*drive;
        float breath=MobAnimations.breathe(t,.12F,own);
        float pulse=st.peep>0&&st.peep<1?Mth.square(Mth.sin(st.peep*Mth.PI*3)):0;

        // THE SPIN: the ball turns about its own centre; its lowest point is kept on the floor (a 3-unit cube turning).
        float ang=st.roll,low=1.5F*(Math.abs(Mth.cos(ang))+Math.abs(Mth.sin(ang)));
        spin.y=PIVOT_Y-RAISE*(1-c)-c*(low-1.5F)-st.hop;
        spin.xRot=ang*c;

        // THE HEAD: looks about slowly, bobs against the sway, lifts and drops in a peep, and tucks under the front of the ball.
        float look=.22F*Mth.sin(t*.031F+own)+.14F*Mth.sin(t*.0113F+own*2F);
        head.xRot=(.22F+.05F*Mth.sin(t*.043F+own+1F)-.06F*breath-.34F*pulse)*(1-c)+1.45F*c;
        head.yRot=(look-.12F*sway)*(1-c);
        head.zRot=.04F*Mth.sin(t*.027F+own*3F)*(1-c);
        head.y=.25F-.5F*c-.04F*pulse;
        head.z=-1F+.3F*c;
        head.xScale=(.82F+.18F*c)*(1-.2F*c);head.yScale=head.zScale=1-.2F*c;

        // THE LEGS: one straight link each, planted exactly; a toad plods, the hind feet landing before the fore.
        for(int i=0;i<4;i++) {
            Gait.path(foot,WALK.phase(st.walkAnimationPos,i,4),WALK.duty(),WALK.reach()*drive,STAND,CLEAR*drive);
            float length=Mth.sqrt(foot.back*foot.back+foot.down*foot.down);
            legs[i].xRot=(float)Math.atan2(foot.back,foot.down)*(1-c);
            legs[i].yScale=Mth.lerp(c,length/LEG,.5F);
            float side=i%2==0?1F:-1F;
            // IN THE BALL each leg is an inset stub: it points out of a side face and its sole shows as a 1-texel bump
            // (about half a unit proud of the surface), the four set at different heights so the ball is not a dice.
            legs[i].x=side;
            legs[i].y=Mth.lerp(c,-.5F,BALL_Y[i]);
            legs[i].z=Mth.lerp(c,i<2?-1.5F:.5F,BALL_Z[i]);
            legs[i].zRot=-side*Mth.HALF_PI*c;
            legs[i].zScale=i<2?1F:Mth.lerp(c,1F,.5F);
            // a hind foot is idle-shuffled now and then, never both together
            if(i>=2) legs[i].xRot+=(1-c)*.05F*Mth.sin(t*.021F+own*(i+1))*(1-drive);
        }

        // THE BODY: the arch breathes, sways and swells to the ball (and with each throat pulse of a peep).
        body.xRot=.08F*(1-c);
        body.y=(.05F*breath+.09F*Mth.sin(gait*Mth.TWO_PI*2F)*drive)*(1-c);
        body.zRot=.07F*sway+.02F*Mth.sin(t*.05F+own)*(1-c);
        body.yRot=.05F*Mth.sin(gait*Mth.TWO_PI+.6F)*drive;
        body.xScale=1+.04F*c+.05F*pulse;
        body.yScale=1+.5F*c+.14F*pulse*(1-c);
        body.zScale=1+.5F*c;
    }
}
