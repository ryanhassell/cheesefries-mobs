package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;
import org.realisticworldgen.fabric.fauna.Hedgehog;

/** The half-scale root keeps the floor at y=24 in local units.
 * Three textured sections cover the body as the hedgehog curls up.
 * The forward section draws back to let the face out when peeking. */
public final class HedgehogModel extends EntityModel<HedgehogRenderState> {
    /** Ground covered a cycle, in WORLD model units (the walk position of the game): as installed. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.66F,3.6F);
    public static final int TEX=64;
    /** Texels. The body pivot is 4 above the ground (24 in the frame of the root). */
    static final float BODY_Y=20F,HIP_Y=1F,CLEAR=1.4F,LEG=3F,SPINE_Y=-3.6F;
    /** Hips relative to the body: fore-right, fore-left, hind-right, hind-left. Never a mirrored pair. */
    static final float[] HIP_X={2.8F,-3.0F,3.0F,-2.8F},HIP_Z={-3.8F,-4.2F,3.9F,4.3F};
    private final ModelPart body,collar,spine,hood,rump,head,snout,earR,earL,tail;
    private final ModelPart[] legs=new ModelPart[4];
    private final ModelPart.Cube domeBox,hoodBox,rumpBox;
    private final ModelPart.Cube[] pawBoxes=new ModelPart.Cube[4];
    private final Matrix3f torso=new Matrix3f(),tilt=new Matrix3f();
    private final Gait.Foot foot=new Gait.Foot();

    public HedgehogModel(ModelPart root) {
        super(root);
        body=root.getChild("r").getChild("body");
        collar=body.getChild("collar");
        spine=body.getChild("spine");
        hood=spine.getChild("hood");
        rump=spine.getChild("rump");
        head=body.getChild("head");
        snout=head.getChild("snout");
        earR=head.getChild("ear_r");
        earL=head.getChild("ear_l");
        tail=body.getChild("tail");
        domeBox=contactBox(spine);
        hoodBox=contactBox(hood);
        rumpBox=contactBox(rump);
        for(int i=0;i<4;i++) {
            legs[i]=body.getChild("leg"+i);
            pawBoxes[i]=contactBox(legs[i]);
        }
    }

    // Cache each supporting box once. The fore and hind toes have different offsets.
    private static ModelPart.Cube contactBox(ModelPart part) {
        var box=new ModelPart.Cube[1];
        part.visit(new PoseStack(),(pose,path,index,cube)->{if(path.isEmpty()) box[0]=cube;});
        return box[0];
    }

    /** Height down from the parent pivot in model units. */
    private static float offsetY(Matrix3f m,ModelPart part) {
        return m.m01()*part.x+m.m11()*part.y+m.m21()*part.z;
    }

    /** Project the lowest corner, including the rotation of the parent. */
    private static float bottom(Matrix3f m,ModelPart.Cube box,float yScale) {
        return m.m01()*(m.m01()<0?box.minX:box.maxX)+m.m11()*box.maxY*yScale
                +m.m21()*(m.m21()<0?box.minZ:box.maxZ);
    }

    private static float rise(float start,float end,float tick) {
        return MobAnimations.ease(Math.clamp((tick-start)/(end-start),0F,1F));
    }

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var r=mesh.getRoot().addOrReplaceChild("r",CubeListBuilder.create(),
                PartPose.offset(0,12,0).withScale(.5F));
        var body=r.addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,17).addBox(-4.5F,-1.75F,-6.2F,9F,4F,12F),PartPose.offset(0F,20F,1F));
        body.addOrReplaceChild("collar",CubeListBuilder.create()
                .texOffs(26,45).addBox(-3.5F,-2.4F,-1.3F,7F,5F,3F),PartPose.offset(0F,-1F,-6F));
        var spine=body.addOrReplaceChild("spine",CubeListBuilder.create()
                .texOffs(0,0).addBox(-5.5F,-3.5F,-5F,11F,7F,10F),PartPose.offset(0F,-3.6F,1F));
        spine.addOrReplaceChild("rump",CubeListBuilder.create()
                .texOffs(0,45).addBox(-5F,-4.85F,-0.75F,10F,5F,3F),PartPose.offset(0F,3.5F,4.35F));
        spine.addOrReplaceChild("hood",CubeListBuilder.create()
                .texOffs(28,33).addBox(-5F,-5.1F,-3.25F,10F,5F,4F),PartPose.offset(0F,3.5F,-4.25F));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,33).addBox(-4F,-3F,-4F,8F,6F,6F),PartPose.offset(0F,-1F,-6F));
        head.addOrReplaceChild("snout",CubeListBuilder.create()
                .texOffs(46,45).addBox(-2F,-0.75F,-2.55F,4F,2F,3F)
                .texOffs(40,53).addBox(-1F,-0.98F,-3.25F,2F,2F,1F),PartPose.offset(0F,1F,-3.55F));
        head.addOrReplaceChild("ear_r",CubeListBuilder.create()
                .texOffs(46,53).addBox(-1F,-1.6F,-0.6F,2F,2F,1F),PartPose.offsetAndRotation(3.55F,-2F,-2F,-0.139626F,-0.314159F,0.261799F));
        head.addOrReplaceChild("ear_l",CubeListBuilder.create()
                .texOffs(52,53).addBox(-1F,-1.6F,-0.6F,2F,2F,1F),PartPose.offsetAndRotation(-3.55F,-2F,-2F,-0.174533F,0.349066F,-0.226893F));
        body.addOrReplaceChild("leg0",CubeListBuilder.create()
                .texOffs(0,53).addBox(-1F,0F,-1.3F,2F,3F,2F),PartPose.offset(2.8F,1F,-3.8F));
        body.addOrReplaceChild("leg1",CubeListBuilder.create()
                .texOffs(8,53).addBox(-0.85F,0F,-1.3F,2F,3F,2F),PartPose.offset(-3F,1F,-4.2F));
        body.addOrReplaceChild("leg2",CubeListBuilder.create()
                .texOffs(16,53).addBox(-1F,0F,-1.25F,2F,3F,2F),PartPose.offset(3F,1F,3.9F));
        body.addOrReplaceChild("leg3",CubeListBuilder.create()
                .texOffs(24,53).addBox(-1F,0F,-1.25F,2F,3F,2F),PartPose.offset(-2.8F,1F,4.3F));
        body.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(32,53).addBox(-1F,-1F,-0.5F,2F,2F,2F),PartPose.offset(0F,0.5F,5.5F));
        return LayerDefinition.create(mesh,64,64);
    }

    @Override public void setupAnim(HedgehogRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float b=Math.clamp(st.ball,0,1),open=1-b,sn=st.snout,peek=st.peek;
        float speed=Math.min(1,st.walkAnimationSpeed),pos=st.walkAnimationPos;
        float drive=Gait.settle(speed)*open*open;
        float gait=pos/WALK.stride();
        float breath=Mth.sin(t*.13F+own);
        float tuck=MobAnimations.ease(b);
        float trem=Mth.sin(t*1.3F+own)*.5F+Mth.sin(t*2.1F+own*2)*.5F;
        float time=st.shellTime;
        float recoil=0,check=0,sniff=0;
        if(time>0) {
            recoil=rise(0,4,time)*(1-rise(6,14,time));
            check=rise(7,14,time)*(1-rise(22,Hedgehog.SHELL_TICKS,time));
            sniff=check*(.5F+.5F*Mth.cos((time-14F)*Mth.TWO_PI/8F));
        }

        // ---- THE BONE: breathes, bobs on the trot, rolls a little with the diagonal steps ----
        body.y=BODY_Y+.14F*breath*open-.28F*Math.abs(Mth.sin(gait*Mth.TWO_PI*2))*drive;
        body.zRot=.04F*drive*Mth.sin(gait*Mth.TWO_PI);
        body.xRot=.05F*sn*open+.02F*Mth.sin(gait*Mth.TWO_PI*2)*drive;
        body.yRot=.04F*Mth.sin(t*.05F+own)*(1-speed)*open;
        body.xRot-=.065F*recoil;
        body.y-=.18F*recoil;
        if(st.onShoulder) {
            // Settle onto the right shoulder and lean a little toward the neck.
            body.y+=.8F;
            body.zRot=.06F;
        }

        // ---- THE SPINE GROUP: swells, tips forward over the face and sinks to the ground as it rolls; trembles in the ball ----
        spine.xRot=.06F*(1-tuck)+.04F*tuck+.30F*Mth.sin(Mth.PI*b)+.012F*breath+.01F*trem*b-.12F*peek*tuck;
        spine.zRot=.012F*trem*b+.05F*tuck*Mth.sin(own);
        float shake=.018F*trem*b;
        spine.xScale=1+.1F*tuck+shake;
        spine.yScale=1+.45F*tuck-shake+.13F*recoil;
        spine.zScale=1+.1F*tuck+shake*.5F;
        // The quills flare up quickly, shiver and settle. Solve the rim afterwards
        // so the feet and face stay tucked and the ball keeps its weight on the ground.
        if(st.bristleTime>0&&b>=Hedgehog.PEEK&&!st.onShoulder) {
            float tick=st.bristleTime;
            float flare=rise(0,2,tick)*(1-rise(3,Hedgehog.BRISTLE_TICKS,tick));
            spine.yScale+=.19F*flare;
            spine.xScale+=.065F*flare;
            spine.zRot+=.065F*flare*Mth.sin(tick*1.35F);
        }
        // a ball is a round, not a loaf: it swells up more than along, and slides half a texel forward to close over the collar
        spine.z=1F-.7F*tuck;
        // THE BALL CLOSES: the hood stands up to the height of the dome and draws back onto its front (a plate, not a bench), and the
        // cheek collar folds flat against the chest, so the ball is as long as it is wide
        hood.yScale=1+.35F*tuck;   // a hair under the dome's top, or the two lids fight
        hood.z=-4.25F+1.05F*tuck;
        // the rump step stands up to the height of the dome (it grows from its rim, which stays on the ground), so the ball's rear is
        // one plate from the lid to the ground and has no notch; it still covers the fur body behind the dome
        rump.yScale=1+.37F*tuck;
        collar.zScale=1-.9F*tuck;
        collar.xScale=collar.yScale=1-.15F*tuck;
        // The hood and rump lift straight up from the tilted spine. Either lip can touch first.
        torso.rotationZYX(body.zRot,body.yRot,body.xRot);
        tilt.set(torso).rotateZYX(spine.zRot,spine.yRot,spine.xRot).scale(spine.xScale,spine.yScale,spine.zScale);
        float rim=Math.max(bottom(tilt,domeBox,1F),Math.max(offsetY(tilt,hood)+bottom(tilt,hoodBox,hood.yScale),
                offsetY(tilt,rump)+bottom(tilt,rumpBox,rump.yScale)));
        float depth=body.y+torso.m21()*spine.z+rim;
        spine.y=Mth.lerp(tuck,SPINE_Y,(Gait.GROUND-depth)/torso.m11());
        float support=depth+torso.m11()*spine.y;

        // ---- THE HEAD: the nose sweeps and drops (the snuffle); in the ball it slides back under the hood and shrinks ----
        float sweep=Mth.sin(t*.21F+own)*.28F+.18F*Mth.sin(gait*Mth.TWO_PI*2)*drive;
        head.yRot=sweep*(.4F+.6F*sn)*open+.06F*Mth.sin(t*.9F)*peek;
        head.xRot=(.17F*sn+.025F*breath+.02F*Mth.sin(t*.37F+own*2))*open+.30F*tuck*(1-peek);
        // Raise the hood before drawing the nose in. The peek leaves room for the next opening step.
        float retreat=Mth.lerp(peek,tuck*tuck,.75F*tuck);
        head.z=-6F+5.4F*retreat;
        head.y=-1F+.2F*tuck;
        float hs=1-.3F*tuck*(1-.6F*peek);
        head.xScale=head.yScale=head.zScale=hs;
        snout.xRot=.07F*Mth.sin(t*.95F+own)*(.3F+sn)+.05F*peek;
        snout.yRot=.06F*Mth.sin(t*.55F+own*3);

        // ---- THE EARS: a slow uneven flick, one a little out of step; nothing in the ball ----
        float flick=Math.max(0,Mth.sin(t*.17F+own*2)),flick2=Math.max(0,Mth.sin(t*.17F+own*2-.9F));
        earR.zRot=.26F+.15F*flick*flick*open;
        earL.zRot=-.23F-.15F*flick2*flick2*open;
        earR.yRot=-.31F+.10F*flick*open;
        earL.yRot=.35F-.10F*flick2*open;

        if(time>0) {
            // Pull back under the brow, flick one ear, then sample the shell twice.
            // The planted feet below still carry the body through the weight shift.
            head.z+=1.25F*recoil;
            head.xRot=Mth.lerp(recoil,head.xRot,-.29F);
            head.xRot=Mth.lerp(check,head.xRot,.05F+.18F*sniff);
            head.yRot=Mth.lerp(check,head.yRot,Math.clamp(st.yRot,-25F,25F)*Mth.DEG_TO_RAD);
            // Level the low cheek as the nose dips, even if the last chew left the chin down.
            head.zRot=.14F*recoil-.18F*check+.12F*sniff;
            snout.xRot=snout.xRot*(1-.75F*check)-.12F*recoil;
            snout.yRot+=.12F*check*Mth.sin((time-14F)*Mth.TWO_PI/8F);
            earL.zRot+=.44F*recoil;
            earR.zRot-=.38F*recoil+.34F*check*Mth.sin(time*1.24F);
        }

        // ---- THE TAIL: lifts with the breath, tucks in the ball ----
        tail.xRot=.3F+.08F*breath*open;
        tail.xScale=tail.yScale=tail.zScale=1-.6F*tuck;

        // ---- THE LEGS: one straight link each, planted exactly; tucked into the dome in the ball ----
        for(int i=0;i<4;i++) {
            var leg=legs[i];
            boolean right=i%2==0,fore=i<2;
            float side=right?1:-1;
            float stand=Gait.toGround(body.y,HIP_X[i],HIP_Y,HIP_Z[i],body.xRot,body.zRot,0);
            // Diagonal pairs: fore-right with hind-left, fore-left with hind-right, each a little off its partner.
            float phase=gait+((i==0||i==3)?0F:.5F)+ModelShapes.jitter(i,1)*.03F;
            Gait.path(foot,phase,WALK.duty(),2*WALK.reach()*drive,stand,CLEAR*drive);
            float fy=Mth.lerp(tuck,foot.down,1.8F);
            float fz=foot.back*(1-tuck)+(fore?.4F:-.4F)*tuck;
            leg.xRot=(float)Math.atan2(fz,fy);
            if(st.onShoulder)leg.xRot+=fore?.26F:-.26F;
            leg.zRot=side*(.10F+.05F*ModelShapes.jitter(i,2))+side*.25F*tuck;
            // Solve to the toe edge, keeping the hip mounted and the gait's swing clearance.
            tilt.set(torso).rotateZYX(leg.zRot,leg.yRot,leg.xRot);
            float edge=body.y+offsetY(torso,leg)+bottom(tilt,pawBoxes[i],0F);
            float reach=tilt.m11()*LEG;
            float planted=(Gait.GROUND-foot.clearance-edge)/reach;
            leg.yScale=Mth.lerp(tuck,planted,.23F);
            support=Math.max(support,edge+reach*leg.yScale);
        }
        // As the paws retract, settle the whole body until the quills take its weight.
        body.y+=Gait.GROUND-support;
    }
}
