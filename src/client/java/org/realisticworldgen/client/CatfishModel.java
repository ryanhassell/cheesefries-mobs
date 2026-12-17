package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

public final class CatfishModel extends EntityModel<CatfishRenderState> {
    public static final int W=64,H=32;
    /** Walk position units per undulation (one full S): a roaming cat moves a metre and a half for each. */
    public static final float STRIDE=6F;

    private final ModelPart front,head,back,tail,dorsal;
    private final ModelPart[] pectorals=new ModelPart[2],barbels=new ModelPart[2];

    public CatfishModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        front=root.getChild("body_front");
        head=front.getChild("head");
        back=front.getChild("body_back");
        tail=back.getChild("tail");
        dorsal=front.getChild("dorsal");
        pectorals[0]=front.getChild("pectoral_right");pectorals[1]=front.getChild("pectoral_left");
        barbels[0]=head.getChild("barbel_right");barbels[1]=head.getChild("barbel_left");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // The model hangs 22 units down, so the belly of the front box (2 under that) is the floor of the collision box.
        var front=root.addOrReplaceChild("body_front",CubeListBuilder.create().texOffs(22,0).addBox(-2.5F,-2,-3,5,4,6),
                PartPose.offset(0,22,-1));
        // The head: broader than the shoulder behind it, and flat: its top is a unit under the back's, its chin level with the belly.
        var head=front.addOrReplaceChild("head",CubeListBuilder.create().texOffs(0,0).addBox(-3,-1,-5,6,3,5),PartPose.offset(0,0,-3));
        var back=front.addOrReplaceChild("body_back",CubeListBuilder.create().texOffs(44,0).addBox(-1.5F,-1.5F,0,3,3,3),PartPose.offset(0,0,3));
        // The forked tail: ONE part, two planes. The upper lobe is a row longer than the lower, as a channel cat's is.
        back.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(0,8).addBox(0,-3,0,0,3,4).texOffs(8,8).addBox(0,0,0,0,2,4),
                PartPose.offset(0,0,3));
        front.addOrReplaceChild("dorsal",CubeListBuilder.create().texOffs(16,8).addBox(0,-2,0,0,2,3),PartPose.offset(0,-2,-1.5F));
        // The pectorals are FOLDED BACK: a 2 x 4 strip laid along the flank from just behind the head, held a few degrees off it.
        front.addOrReplaceChild("pectoral_right",CubeListBuilder.create().texOffs(24,12).addBox(0,0,0,2,0,4),PartPose.offset(2.2F,1F,-2));
        front.addOrReplaceChild("pectoral_left",CubeListBuilder.create().texOffs(34,12).addBox(-2,0,0,2,0,4),PartPose.offset(-2.2F,1F,-2));
        // The barbels are SHORT and FORWARD: a 1 x 3 whisker from each mouth corner, pivoting on its own middle, never a leg off the head.
        head.addOrReplaceChild("barbel_right",CubeListBuilder.create().texOffs(44,8).addBox(-.5F,0,-3,1,0,3),PartPose.offset(2.5F,.5F,-5));
        head.addOrReplaceChild("barbel_left",CubeListBuilder.create().texOffs(52,8).addBox(-.5F,0,-3,1,0,3),PartPose.offset(-2.5F,.5F,-5));
        return LayerDefinition.create(mesh,W,H);
    }

    @Override public void setupAnim(CatfishRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float settled=Mth.clamp(st.settled,0,1);
        float speed=Math.min(1,st.walkAnimationSpeed)*(1-settled);
        float theta=st.walkAnimationPos/STRIDE*Mth.TWO_PI;
        float breath=Mth.sin(t*Mth.TWO_PI/18F+own);
        float drift=Mth.sin(t*Mth.TWO_PI/45F+own);
        float dir=st.individual<.5F?1F:-1F;
        float phi=st.barbels*Mth.TWO_PI+own;
        float amp=Mth.clamp(st.sweep,0,1);

        // ---- THE S: three yaws, each a beat behind the last, and a curl when it has settled ----
        front.yRot=.11F*speed*Mth.sin(theta)+.06F*dir*settled;
        front.xRot=.03F*speed+.05F*speed*Mth.sin(2*theta+.6F);
        // Roaming it rides a quarter-unit off the bed, so the nose it dips to the mud never goes through it.
        front.y=front.getInitialPose().y()-.3F*speed;
        front.zRot=.015F*speed*Mth.sin(theta+1);
        back.yRot=.22F*speed*Mth.sin(theta-.9F)+.16F*dir*settled;
        tail.yRot=.40F*speed*Mth.sin(theta-1.9F)+.30F*dir*settled+.07F*drift*(.3F+settled);
        tail.xRot=.05F*speed*Mth.sin(2*theta-1F);
        // The head takes the S out so the nose keeps its heading, noses down to the bed to taste, and turns toward the barbel that finds something.
        head.yRot=-.7F*front.yRot+.10F*amp*Mth.sin(phi+1);
        head.xRot=.02F+.05F*speed*(.5F+.5F*Mth.sin(2*theta+1F))-.05F*settled;
        head.xScale=1+.025F*breath*(.4F+settled);
        head.zScale=1+.012F*breath*(.4F+settled);

        // ---- THE FINS ----
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float prop=speed*.07F*Mth.sin(theta+s*Mth.PI);
            float droop=.10F+.30F*settled+prop+.02F*breath*settled;
            pectorals[s].zRot=side*droop;
            // FOLDED BACK: a strip along the flank, a few degrees off it (more when swimming, least when it is down on the bed).
            pectorals[s].yRot=side*(.22F-.16F*settled+.06F*speed*Mth.sin(theta+s*Mth.PI+1));
        }
        dorsal.xRot=-.04F-.07F*speed*Mth.sin(2*theta+.8F);
        dorsal.yScale=1-.28F*settled+.04F*breath;
        dorsal.zRot=.03F*Mth.sin(theta+2)*speed;

        // ---- THE BARBELS: out of step with each other, never swept together ----
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float k=.5F+.5F*Mth.sin(phi+s*2.6F);
            // Whiskers point FORWARD (their length runs to -z, so outward is a negative yaw on the right) in a V, never to the side or parallel like legs.
            float yaw=.55F+amp*.30F*k+.04F*Mth.sin(2*phi+s);
            barbels[s].yRot=-side*yaw;
            barbels[s].zRot=side*(.10F+.04F*Mth.sin(2*phi+s));
            barbels[s].xRot=.30F+.08F*amp*Mth.sin(phi*1.5F+s);
        }
    }
}
