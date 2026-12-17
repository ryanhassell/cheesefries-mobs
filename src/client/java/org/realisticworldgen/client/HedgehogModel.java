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

public final class HedgehogModel extends EntityModel<HedgehogRenderState> {
    /** Ground covered a cycle, model units: a hedgehog trots in small bustling steps. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.66F,3.6F);
    static final float BODY_Y=22.5F,HIP_Y=-.5F,CLEAR=.7F,LEG=2F;
    /** Hips relative to the body: fore-right, fore-left, hind-right, hind-left. Never a mirrored pair. */
    static final float[] HIP_X={1.4F,-1.5F,1.5F,-1.4F},HIP_Z={-1.2F,-1.4F,1.3F,1.5F};

    private final ModelPart body,spine,head,snout;
    private final ModelPart[] legs=new ModelPart[4];
    private final Gait.Foot foot=new Gait.Foot();

    public HedgehogModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        spine=body.getChild("spine");
        head=body.getChild("head");
        snout=head.getChild("snout");
        for(int i=0;i<4;i++) legs[i]=body.getChild("leg"+i);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        PartDefinition body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create().texOffs(24,0).addBox(-2,-1,-2,4,2,4),
                PartPose.offset(0,BODY_Y,.5F));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(42,0).addBox(-1.5F,-1,-2,3,2,2),
                PartPose.offset(0,-1.3F,-1.8F));
        head.addOrReplaceChild("snout",CubeListBuilder.create().texOffs(0,10).addBox(-.5F,-.5F,-1,1,1,1),
                PartPose.offset(0,.3F,-2));
        for(int i=0;i<4;i++)
            body.addOrReplaceChild("leg"+i,CubeListBuilder.create().texOffs(10+4*i,10).addBox(-.5F,0,-.5F,1,2,1),
                    PartPose.offset(HIP_X[i],HIP_Y,HIP_Z[i]));
        body.addOrReplaceChild("spine",CubeListBuilder.create().texOffs(0,0).addBox(-3,-2,-2.5F,6,4,5),PartPose.offset(0,-2.5F,0));
        return LayerDefinition.create(mesh,64,32);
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
        body.y=BODY_Y+.07F*breath*open-.14F*Math.abs(Mth.sin(gait*Mth.TWO_PI*2))*drive;
        body.zRot=.04F*drive*Mth.sin(gait*Mth.TWO_PI);
        body.xRot=.05F*sn*open+.02F*Mth.sin(gait*Mth.TWO_PI*2)*drive;
        body.yRot=.04F*Mth.sin(t*.05F+own)*(1-speed)*open;

        // ---- THE DOME: swells, tips forward over the face and sinks to the ground as it rolls; trembles in the ball ----
        spine.xRot=.10F+.04F*tuck+.30F*Mth.sin(Mth.PI*b)+.012F*breath+.01F*trem*b;
        spine.zRot=.012F*trem*b+.05F*tuck*Mth.sin(own);
        float shake=.018F*trem*b;
        spine.xScale=1+.1F*tuck+shake;
        spine.yScale=1+.3F*tuck-shake;
        spine.zScale=1+.3F*tuck+shake*.5F;
        // The ball sits on the floor by its lowest corner, whatever the tilt and the swell: the depth of that corner under
        // the hinge is what the hinge is raised by.
        float cx=Mth.cos(spine.xRot)*Mth.cos(spine.zRot),sax=Math.abs(Mth.sin(spine.xRot)),saz=Math.abs(Mth.sin(spine.zRot));
        float depth=2F*spine.yScale*cx+2.5F*spine.zScale*sax+3F*spine.xScale*saz;
        spine.y=Mth.lerp(tuck,-2.5F,24F-depth-body.y);

        // ---- THE HEAD: the nose sweeps and drops (the snuffle); in the ball it slides back under the dome and shrinks ----
        float sweep=Mth.sin(t*.21F+own)*.28F+.18F*Mth.sin(gait*Mth.TWO_PI*2)*drive;
        head.yRot=sweep*(.4F+.6F*sn)*open+.06F*Mth.sin(t*.9F)*peek;
        head.xRot=(.17F*sn+.025F*breath+.02F*Mth.sin(t*.37F+own*2))*open+.30F*tuck*(1-peek);
        float out=tuck*(1-.9F*peek);
        head.z=-1.8F+2.8F*out-1.7F*peek*tuck;
        head.y=-1.3F+.1F*tuck;
        float hs=1-.3F*tuck*(1-.6F*peek);
        head.xScale=head.yScale=head.zScale=hs;
        snout.xRot=.07F*Mth.sin(t*.95F+own)*(.3F+sn)+.05F*peek;
        snout.yRot=.06F*Mth.sin(t*.55F+own*3);

        // ---- THE LEGS: one straight link each, planted exactly; tucked into the dome in the ball ----
        for(int i=0;i<4;i++) {
            var leg=legs[i];
            boolean right=i%2==0,fore=i<2;
            float side=right?1:-1;
            float stand=Gait.toGround(body.y,HIP_X[i],HIP_Y,HIP_Z[i],body.xRot,body.zRot,0);
            // Diagonal pairs: fore-right with hind-left, fore-left with hind-right, each a little off its partner.
            float phase=gait+((i==0||i==3)?0F:.5F)+ModelShapes.jitter(i,1)*.03F;
            Gait.path(foot,phase,WALK.duty(),WALK.reach()*drive,stand,CLEAR*drive);
            float fy=Mth.lerp(tuck,foot.down,.9F);
            float fz=foot.back*(1-tuck)+(fore?.2F:-.2F)*tuck;
            float length=Mth.sqrt(fy*fy+fz*fz);
            leg.yScale=length/LEG*(1-.62F*tuck);
            leg.xRot=(float)Math.atan2(fz,fy);
            leg.zRot=side*(.10F+.05F*ModelShapes.jitter(i,2))+side*.25F*tuck;
        }
    }
}
