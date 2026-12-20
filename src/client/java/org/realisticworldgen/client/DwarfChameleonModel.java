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
import org.realisticworldgen.client.mob.ModelShapes;

/** SMALL FAUNA 2.31 (SF2-61). The Cape dwarf chameleon, picked look A (cape_dwarf_chameleon A, round 4) installed on the game's classes.
 *  NINE PARTS: body, head (skull, snout and a two-step casque in one part), four legs, tail base, tail curl, and a tongue hidden inside
 *  the head. The trunk is FLATTENED SIDE TO SIDE like the real animal (2 wide, 4 tall, 4 long, a one-texel ridge on its back); the head
 *  wedges from the casque peak down to a low snout; the EYE IS NOT A PART: it is the 3 x 3 turret of texels on the skull's side, painted
 *  flush. The legs are short and tucked on the flanks. A 64 x 32 sheet, FOUR skins of one layout (calm, display, dark, pale) swapped whole.
 *
 *  The posing: a rocking diagonal walk solved onto the ground (the legs are ONE part each, solved with {@link Gait#solveOne} and slid along
 *  their own line, so the gait is exact without a knee), a perch with the tail wound tight, a tongue that runs out and back, a
 *  sideways-flattened display, a stress turn and a sleep. */
public final class DwarfChameleonModel extends EntityModel<DwarfChameleonRenderState> {
    public static final int TEX_W=64,TEX_H=32;
    /** The walk: diagonal pairs, four feet down most of the time (duty .66), three units of ground a cycle. */
    public static final Gait.Cycle STEP=new Gait.Cycle(Gait.Pattern.TROT,.66F,3F);
    /** Where the body rides, where the hips sit in it, how long a leg is from hip to sole, how high a foot lifts. */
    static final float BODY_Y=21.6F,HIP_Y=.4F,LEG=2F,CLEAR=.7F;
    static final float[] LEG_X={1.5F,-1.5F,1.5F,-1.5F},LEG_Z={-1.0F,-1.2F,1.0F,.8F};
    static final float[] TAIL_REST={.40F,-.45F},TAIL_TIGHT={.70F,-.90F};

    final ModelPart body,head,tongue;
    final ModelPart[] legs=new ModelPart[4],tail=new ModelPart[2];
    private final Gait.Foot foot=new Gait.Foot();

    public DwarfChameleonModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        tongue=head.getChild("tongue");
        var at=body;
        for(int i=0;i<2;i++) {at=at.getChild("tail"+i);tail[i]=at;}
        for(int i=0;i<4;i++) legs[i]=body.getChild("leg"+i);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE TRUNK: two across, four tall, four long, the dorsal ridge on top.
        var body=root.addOrReplaceChild("body",CubeListBuilder.create()
                        .texOffs(0,0).addBox(-1,-2.5F,-2,2,4,4)
                        .texOffs(12,0).addBox(-.5F,-3.5F,-1,1,1,3),
                PartPose.offset(0,BODY_Y,0));
        // THE HEAD: a 3x3x3 skull, a one-unit snout set LOW on its front, the casque stepping up and back in two units.
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                        .texOffs(20,0).addBox(-1.5F,-1.5F,-3,3,3,3)
                        .texOffs(46,0).addBox(-1,.5F,-4,2,1,1)
                        .texOffs(32,0).addBox(-1,-2.5F,-2,2,1,2)
                        .texOffs(40,0).addBox(-1,-3.5F,-1,2,1,1),
                PartPose.offsetAndRotation(0,-.5F,-2,.04F,0,0));
        head.addOrReplaceChild("tongue",CubeListBuilder.create().texOffs(18,8).addBox(-.5F,-.5F,-3.5F,1,1,4),
                PartPose.offset(0,1.05F,0));
        // THE TAIL: a base going back and down, and the curl hung from its end.
        var base=body.addOrReplaceChild("tail0",CubeListBuilder.create().texOffs(0,8).addBox(-1,-1,0,2,2,2),
                PartPose.offsetAndRotation(0,-.2F,2,.40F,.03F,0));
        base.addOrReplaceChild("tail1",CubeListBuilder.create().texOffs(8,8).addBox(-1,-.5F,0,2,3,3),
                PartPose.offsetAndRotation(0,0,2,-.45F,-.03F,0));
        // FOUR LEGS: a one-unit shaft and a one-unit foot, hinged inside the flank. Never a mirrored pair.
        for(int i=0;i<4;i++) {
            body.addOrReplaceChild("leg"+i,CubeListBuilder.create()
                            .texOffs(52,0).addBox(-.5F,0,-.5F,1,1,1)
                            .texOffs(56,0).addBox(-.5F,1,-1.5F,1,1,2),
                    PartPose.offset(LEG_X[i],HIP_Y,LEG_Z[i]));
        }
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    @Override public void setupAnim(DwarfChameleonRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float speed=Math.min(1,s.walkAnimationSpeed);
        float perch=Math.clamp(s.perch,0,1),sleep=Math.clamp(s.sleep,0,1),puff=Math.clamp(s.puff,0,1);
        float hide=Math.clamp(s.hide,0,1),out=Math.clamp(s.tongue,0,1),hiss=Math.clamp(s.hiss,0,1);
        float drive=Gait.settle(speed),still=1-drive;
        float breath=MobAnimations.breathe(t,.10F,own);
        float pos=s.walkAnimationPos;
        float sink=Gait.sink(STEP,pos,4,LEG)*drive;
        float lean=Gait.roll(STEP,pos,4)*drive;
        float nose=Gait.pitch(STEP,pos,4,LEG)*drive;
        float gait=pos/STEP.stride();
        // THE ROCK: a chameleon walks like a leaf in a breeze, the whole body pitching fore and aft twice a stride.
        // It is a pitch, never a slide: the solver below takes a pitch back out of every planted foot.
        float rock=drive*.09F*Mth.sin(gait*Mth.TWO_PI*2+.6F);

        // ---- BODY ----
        body.y=BODY_Y+sink+perch*.4F+sleep*.2F-puff*.1F+still*.08F*breath;
        body.xRot=nose*.05F+rock+still*.025F*breath+sleep*.05F-out*.05F;
        body.zRot=lean*.09F+puff*.16F*s.sway+still*.02F*Mth.sin(t*.023F+own*1.7F);
        body.yRot=hide*.55F+still*.03F*Mth.sin(t*.019F+own*2.3F)*(1-sleep);
        body.xScale=1-.25F*puff;
        body.yScale=1+.08F*puff;

        // ---- HEAD ----
        float scan=(Mth.sin(t*.021F+own)*.30F+Mth.sin(t*.0517F+own*2.1F)*.12F)*(1-sleep)*(1-hide)*(1-puff*.6F);
        head.yRot=scan-hide*.95F+puff*.15F*s.sway;
        head.xRot=-rock*.9F-nose*.04F-out*.10F+sleep*.07F-hiss*.12F+hide*.05F;
        head.zRot=sleep*.18F+Mth.sin(t*.017F+own*3.3F)*.04F*(1-sleep);
        tongue.visible=out>.02F;
        tongue.z=-4F*out;
        tongue.zScale=1+out;

        // ---- TAIL: wound loosely when calm, tight on a perch or asleep, each link a beat behind the last ----
        float wind=Math.max(perch,sleep);
        for(int i=0;i<tail.length;i++) {
            float late=MobAnimations.lag(t,2.2F+i*1.6F);
            float share=(i+1F)/tail.length;
            tail[i].xRot=Mth.lerp(wind,TAIL_REST[i],TAIL_TIGHT[i])-rock*.35F*share
                    +still*.05F*share*Mth.sin(late*.030F+own*(1.2F+i*.4F))
                    +drive*.06F*share*Mth.sin((gait-.1F*(i+1))*Mth.TWO_PI);
            tail[i].yRot=(i%2==0?1:-1)*.03F+still*.07F*share*Mth.sin(late*.024F+own*1.9F)
                    +drive*.10F*share*Mth.sin((gait-.14F*(i+1))*Mth.TWO_PI)+puff*.18F*share*s.sway;
        }

        // ---- LEGS: solved onto the ground ----
        for(int leg=0;leg<4;leg++) {
            float side=LEG_X[leg]>0?1:-1;
            float stand=Gait.toGround(body.y,LEG_X[leg],HIP_Y,LEG_Z[leg],body.xRot,body.zRot,0F);
            Gait.path(foot,STEP.phase(pos,leg,4),STEP.duty(),STEP.reach()*drive,stand,CLEAR*drive);
            Gait.intoBody(foot,body.xRot);
            Gait.solveOne(foot,LEG,0F);
            legs[leg].xRot=foot.upper+still*.035F*Mth.sin(t*.0125F+own*3.1F+leg*1.9F);
            legs[leg].zRot=Gait.againstRoll(body.zRot,HIP_Y,LEG)-side*(.04F+ModelShapes.jitter(leg,2)*.015F);
            legs[leg].yRot=ModelShapes.jitter(leg,3)*.05F;
            legs[leg].y=(HIP_Y+foot.slideY)/body.yScale;
            legs[leg].yScale=1/body.yScale;
            legs[leg].z=LEG_Z[leg]+foot.slideZ;
            // The display flattens the body sideways; the legs keep their own thickness and stay on its flanks.
            legs[leg].x=side*(Math.abs(LEG_X[leg])-.5F+.5F/body.xScale);
            legs[leg].xScale=1/body.xScale;
        }
    }
}
