package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;

/** GOLD STANDARD PASS (2026-11-10), the hedgehog remodel of harness design/gold-pass/hedgehog-detail.md, installed over SMALL FAUNA 2.5's
 *  look A (SF2-50). The judge passed it as the studio candidate {@code HedgehogGoldModel}; this class is that model, unchanged, under the
 *  installed name, reading the installed {@link HedgehogRenderState} (the entity's render contract did not change).
 *
 *  A low teardrop mound at DOUBLE texel density: every number below is in TEXELS (half an old model unit) under a root scaled .5 (as
 *  the v2 pocket gopher and the vanilla rabbit), on a 64 x 64 skin. 21 long, 13 tall, 12 wide (10.5 x 6.5 x 6 units). 14 ModelParts
 *  under the root, 16 boxes; the spines are typed texture on four boxes, never spike boxes.
 *
 *  <pre>
 *   r           the .5 root (ground at y 24 inside it, so {@link Gait#toGround} speaks texels)
 *    body       10 x 4 x 12 fur skirt and belly
 *     collar    the cheek collar 8 x 6 x 2 the head turns inside; rigid when open, folded flat against the chest in the ball
 *     spine     the group hinged at the dome centre: dome 12 x 7 x 10, crown 8 x 1 x 6
 *      rump      11 x 4 x 1 behind the dome; rigid when open, in the ball it stands up to the dome height
 *      hood     11 x 5 x 3 over the brow; rigid when open, in the ball it stands up to the dome height and draws back onto it
 *     head      6 x 5 x 5, inside the collar and under the hood
 *      snout    4 x 3 x 3 + the rigid nose 2 x 2 x 1 (the face tapers 8, 6, 4, 2)
 *      ear_r, ear_l   1 x 2 x 2, lying on the sides of the head
 *     leg0..3   2 x 3 x 2, uneven hips
 *     tail      2 x 2 x 2 under the rump
 *  </pre>
 *  Every installed animation is kept (lengths doubled, angles and scales as installed): the breath, the trot bob and roll, the
 *  snuffle, the nose sweep, the planted gait, the ROLL-UP (the spine group swells, tips and sinks until its lowest corner is on the
 *  ground, the head slides back and shrinks into it, the legs shorten, the spines tremble) and the PEEK. New: an ear flick, a tail
 *  that lifts with the breath and tucks in the ball, and the hood lifting a little over the pushed-out face on the peek. The skin is
 *  {@code textures/entity/hedgehog/hedgehog.png} (64 x 64, typed). */
public final class HedgehogModel extends EntityModel<HedgehogRenderState> {
    /** Ground covered a cycle, in WORLD model units (the walk position of the game): as installed. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.66F,3.6F);
    public static final int TEX=64;
    /** Texels. The body pivot is 4 above the ground (24 in the frame of the root). */
    static final float BODY_Y=20F,HIP_Y=1F,CLEAR=1.4F,LEG=3F,SPINE_Y=-4.5F;
    /** Hips relative to the body: fore-right, fore-left, hind-right, hind-left. Never a mirrored pair. */
    static final float[] HIP_X={2.8F,-3.0F,3.0F,-2.8F},HIP_Z={-3.8F,-4.2F,3.9F,4.3F};
    /** The lowest corners of the spine group about its hinge (x half-width, z), all 3.5 under it: dome, hood, rump. */
    private static final float[][] RIM={{6,-5},{6,5},{5.5F,-8},{5.5F,6}};

    private final ModelPart body,collar,spine,hood,rump,head,snout,earR,earL,tail;
    private final ModelPart[] legs=new ModelPart[4];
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
        for(int i=0;i<4;i++) legs[i]=body.getChild("leg"+i);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        PartDefinition r=mesh.getRoot().addOrReplaceChild("r",CubeListBuilder.create(),PartPose.offset(0,12,0).withScale(.5F));
        PartDefinition body=r.addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,32).addBox(-5,-2,-6,10,4,12),PartPose.offset(0,BODY_Y,1));
        body.addOrReplaceChild("collar",CubeListBuilder.create().texOffs(0,48).addBox(-4,-3,-2,8,6,2),PartPose.offset(0,-1,-6));
        var spine=body.addOrReplaceChild("spine",CubeListBuilder.create()
                .texOffs(0,0).addBox(-6,-3.5F,-5,12,7,10)
                .texOffs(0,17).addBox(-4,-4.5F,-3,8,1,6),PartPose.offset(0,SPINE_Y,1));
        spine.addOrReplaceChild("rump",CubeListBuilder.create().texOffs(28,17).addBox(-5.5F,-4,0,11,4,1),PartPose.offset(0,3.5F,5));
        spine.addOrReplaceChild("hood",CubeListBuilder.create().texOffs(0,24).addBox(-5.5F,-5,-3,11,5,3),PartPose.offset(0,3.5F,-5));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(20,48).addBox(-3,-3,-4,6,5,5),PartPose.offset(0,-1,-7));
        head.addOrReplaceChild("snout",CubeListBuilder.create()
                .texOffs(42,48).addBox(-2,-1.5F,-2,4,3,3)
                .texOffs(56,48).addBox(-1,-1.5F,-3,2,2,1),PartPose.offset(0,.5F,-4));
        head.addOrReplaceChild("ear_r",CubeListBuilder.create().texOffs(44,0).addBox(0,-2,-2,1,2,2),PartPose.offset(3,-1,-1));
        head.addOrReplaceChild("ear_l",CubeListBuilder.create().texOffs(50,0).addBox(-1,-2,-2,1,2,2),PartPose.offset(-3,-1,-1));
        for(int i=0;i<4;i++)
            body.addOrReplaceChild("leg"+i,CubeListBuilder.create().texOffs(44+8*(i%2),4+5*(i/2)).addBox(-1,0,-1,2,3,2),
                    PartPose.offset(HIP_X[i],HIP_Y,HIP_Z[i]));
        body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(52,14).addBox(-1,-1,-1,2,2,2),PartPose.offset(0,0,6));
        return LayerDefinition.create(mesh,TEX,TEX);
    }

    @Override public void setupAnim(HedgehogRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float b=Mth.clamp(st.ball,0,1),open=1-b,sn=st.snout,peek=st.peek;
        float speed=Math.min(1,st.walkAnimationSpeed),pos=st.walkAnimationPos;
        float drive=Gait.settle(speed)*open*open;
        float gait=pos/WALK.stride();
        float breath=Mth.sin(t*.13F+own);
        float tuck=MobAnimations.ease(b);
        float trem=Mth.sin(t*1.3F+own)*.5F+Mth.sin(t*2.1F+own*2)*.5F;

        // ---- THE BONE: breathes, bobs on the trot, rolls a little with the diagonal steps ----
        body.y=BODY_Y+.14F*breath*open-.28F*Math.abs(Mth.sin(gait*Mth.TWO_PI*2))*drive;
        body.zRot=.04F*drive*Mth.sin(gait*Mth.TWO_PI);
        body.xRot=.05F*sn*open+.02F*Mth.sin(gait*Mth.TWO_PI*2)*drive;
        body.yRot=.04F*Mth.sin(t*.05F+own)*(1-speed)*open;

        // ---- THE SPINE GROUP: swells, tips forward over the face and sinks to the ground as it rolls; trembles in the ball ----
        spine.xRot=.06F*(1-tuck)+.04F*tuck+.30F*Mth.sin(Mth.PI*b)+.012F*breath+.01F*trem*b-.12F*peek*tuck;
        spine.zRot=.012F*trem*b+.05F*tuck*Mth.sin(own);
        float shake=.018F*trem*b;
        spine.xScale=1+.1F*tuck+shake;
        spine.yScale=1+.45F*tuck-shake;
        spine.zScale=1+.1F*tuck+shake*.5F;
        // a ball is a round, not a loaf: it swells up more than along, and slides half a texel forward to close over the collar
        spine.z=1F-.7F*tuck;
        // THE BALL CLOSES: the hood stands up to the height of the dome and draws back onto its front (a plate, not a bench), and the
        // cheek collar folds flat against the chest, so the ball is as long as it is wide
        hood.yScale=1+.37F*tuck;   // a hair under the dome's top, or the two lids fight
        hood.z=-5F+1.5F*tuck;
        // the rump step stands up to the height of the dome (it grows from its rim, which stays on the ground), so the ball's rear is
        // one plate from the lid to the ground and has no notch; it still covers the fur body behind the dome
        rump.yScale=1+.75F*tuck;
        collar.zScale=1-.9F*tuck;
        collar.xScale=collar.yScale=1-.15F*tuck;
        // The ball sits on the floor by its lowest corner, whatever the tilt and the swell. The group is four boxes, so the corner is
        // looked for among the rims of the dome, the hood and the rump (all 3.5 under the hinge): scaled, pitched, then rolled.
        float cx=Mth.cos(spine.xRot),sx=Mth.sin(spine.xRot),cz=Mth.cos(spine.zRot),sz=Mth.sin(spine.zRot);
        float depth=0;
        for(int k=0;k<RIM.length;k++) {
            float[] c=RIM[k];
            float rz=k==2?c[1]+1.5F*tuck:c[1];
            float y1=3.5F*spine.yScale*cx-rz*spine.zScale*sx;
            depth=Math.max(depth,y1*cz+c[0]*spine.xScale*Math.abs(sz));
        }
        spine.y=Mth.lerp(tuck,SPINE_Y,24F-depth-body.y);

        // ---- THE HEAD: the nose sweeps and drops (the snuffle); in the ball it slides back under the hood and shrinks ----
        float sweep=Mth.sin(t*.21F+own)*.28F+.18F*Mth.sin(gait*Mth.TWO_PI*2)*drive;
        head.yRot=sweep*(.4F+.6F*sn)*open+.06F*Mth.sin(t*.9F)*peek;
        head.xRot=(.17F*sn+.025F*breath+.02F*Mth.sin(t*.37F+own*2))*open+.30F*tuck*(1-peek);
        float out=tuck*(1-.9F*peek);
        head.z=-7F+5.6F*out+1F*peek*tuck;   // the ball is shorter than the installed one: the peek only has to clear its front plate
        head.y=-1F+.2F*tuck;
        float hs=1-.3F*tuck*(1-.6F*peek);
        head.xScale=head.yScale=head.zScale=hs;
        snout.xRot=.07F*Mth.sin(t*.95F+own)*(.3F+sn)+.05F*peek;
        snout.yRot=.06F*Mth.sin(t*.55F+own*3);

        // ---- THE EARS: a slow uneven flick, one a little out of step; nothing in the ball ----
        float flick=Math.max(0,Mth.sin(t*.17F+own*2)),flick2=Math.max(0,Mth.sin(t*.17F+own*2-.9F));
        earR.zRot=.15F*flick*flick*open;
        earL.zRot=-.15F*flick2*flick2*open;
        earR.yRot=.10F*flick*open;
        earL.yRot=-.10F*flick2*open;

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
            float length=Mth.sqrt(fy*fy+fz*fz);
            leg.yScale=length/LEG*(1-.62F*tuck);
            leg.xRot=(float)Math.atan2(fz,fy);
            leg.zRot=side*(.10F+.05F*ModelShapes.jitter(i,2))+side*.25F*tuck;
        }
    }
}
