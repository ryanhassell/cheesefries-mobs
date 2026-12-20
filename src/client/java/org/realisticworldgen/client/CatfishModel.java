package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/** Channel catfish. The three swimming hinges overlap, with the head free to follow a searching barbel. */
public final class CatfishModel extends EntityModel<CatfishRenderState> {
    public static final int W=32,H=64;
    public static final float STRIDE=6F;
    private final ModelPart front,head,back,tail,dorsal;
    private final ModelPart[] pectorals=new ModelPart[2],barbels=new ModelPart[2],chin=new ModelPart[2];

    public CatfishModel(ModelPart root) {
        super(root,RenderTypes::entityCutoutCull);
        front=root.getChild("body_front");
        head=front.getChild("head");
        back=front.getChild("body_back");
        tail=back.getChild("tail");
        dorsal=front.getChild("dorsal");
        for(int i=0;i<2;i++) {
            String side=i==0?"_right":"_left";
            pectorals[i]=front.getChild("pectoral"+side);
            barbels[i]=head.getChild("barbel"+side);
            chin[i]=head.getChild("chin"+side);
        }
    }

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var body_front=mesh.getRoot().addOrReplaceChild("body_front",CubeListBuilder.create()
                .texOffs(0,0).addBox(-2.5F,-2F,-4F,5F,4F,8F),PartPose.offset(0F,21.45F,-1F));
        var head=body_front.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,23).addBox(-3F,-1.22F,-5.5F,6F,3F,6F),PartPose.offset(0F,0.45F,-2.5F));
        var body_back=body_front.addOrReplaceChild("body_back",CubeListBuilder.create()
                .texOffs(0,32).addBox(-1.5F,-1.48F,-0.5F,3F,3F,6F),PartPose.offset(0F,0.11F,2.5F));
        body_back.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(0,12).addBox(0F,-2.8F,-0.5F,0F,5F,6F),PartPose.offset(0F,0.02F,4F));
        body_front.addOrReplaceChild("dorsal",CubeListBuilder.create()
                .texOffs(18,32).addBox(0F,-2.55F,-0.4F,0F,3F,4F),PartPose.offset(0F,-1.75F,-1.4F));
        body_back.addOrReplaceChild("adipose",CubeListBuilder.create()
                .texOffs(0,52).addBox(0F,-1.01F,-1.06F,0F,1F,2F),PartPose.offset(0F,-1.36F,2.5F));
        body_back.addOrReplaceChild("anal",CubeListBuilder.create()
                .texOffs(12,47).addBox(0F,-0.35F,-2.12F,0F,1F,4F),PartPose.offset(0F,1.44F,1.5F));
        body_front.addOrReplaceChild("pectoral_right",CubeListBuilder.create()
                .texOffs(20,41).addBox(-1.76F,-0.21F,-0.2F,2F,0F,4F),PartPose.offsetAndRotation(-2F,1.1F,-1.6F,0F,-0.366519F,-0.122173F));
        body_front.addOrReplaceChild("pectoral_left",CubeListBuilder.create()
                .texOffs(0,47).addBox(-0.24F,-0.21F,-0.2F,2F,0F,4F),PartPose.offsetAndRotation(2F,1.1F,-1.6F,0F,0.366519F,0.122173F));
        head.addOrReplaceChild("barbel_right",CubeListBuilder.create()
                .texOffs(0,41).addBox(0F,-0.5F,-4.5F,0F,1F,5F),PartPose.offsetAndRotation(-2.6F,0.38F,-4.85F,0.488692F,1.18682F,0.279253F));
        head.addOrReplaceChild("barbel_left",CubeListBuilder.create()
                .texOffs(10,41).addBox(0F,-0.5F,-4.5F,0F,1F,5F),PartPose.offsetAndRotation(2.6F,0.38F,-4.85F,0.471239F,-1.15192F,-0.279253F));
        head.addOrReplaceChild("chin_right",CubeListBuilder.create()
                .texOffs(20,47).addBox(0F,-0.5F,-2.55F,0F,1F,3F),PartPose.offsetAndRotation(-1.14F,1.08F,-5.2F,0.191986F,0.349066F,0.331613F));
        head.addOrReplaceChild("chin_left",CubeListBuilder.create()
                .texOffs(26,47).addBox(0F,-0.5F,-2.55F,0F,1F,3F),PartPose.offsetAndRotation(1.14F,1.08F,-5.2F,0.174533F,-0.349066F,-0.279253F));
        return LayerDefinition.create(mesh,32,64);
    }


    @Override public void setupAnim(CatfishRenderState st) {
        super.setupAnim(st);
        float rest=Math.clamp(st.settled,0,1);
        float flee=Math.clamp(st.flee,0,1)*(1-rest);
        float speed=Math.clamp(st.walkAnimationSpeed,0,1)*(1-rest);
        float drive=Math.max(speed,.75F*flee);
        float t=st.ageInTicks, own=st.individual*Mth.TWO_PI;
        float phase=st.walkAnimationPos/STRIDE*Mth.TWO_PI;
        float breath=Mth.sin(t*.235F+own);
        float drift=Mth.sin(t*.09F+own);
        float scan=st.barbels*Mth.TWO_PI+own;
        float seek=Math.clamp(st.sweep,0,1)*(1-flee)*(1-rest);
        float curl=(st.individual<.5F?1:-1)*rest;
        // Over the bottom the flank is still and the tail lies curled. A startled fish tucks its fins.
        front.y=front.getInitialPose().y()-.38F*drive-.08F*seek;
        front.yRot=.05F*curl+(.10F+.05F*flee)*drive*Mth.sin(phase);
        front.xRot=.026F*drive*Mth.sin(phase*2+.5F);
        front.zRot=.024F*drive*Mth.sin(phase+.8F);
        back.yRot=.17F*curl+(.24F+.09F*flee)*drive*Mth.sin(phase-.96F)+.017F*drift;
        tail.yRot=.29F*curl+(.39F+.19F*flee)*drive*Mth.sin(phase-1.92F)+.054F*drift;
        head.yRot=-.75F*front.yRot+.092F*seek*Mth.sin(scan+.7F);
        head.xRot=.032F*seek*(.5F+.5F*Mth.sin(scan))-.025F*rest;
        head.xScale=1+.021F*breath;
        head.yScale=1+.012F*breath;
        dorsal.xRot=-.04F-.34F*flee-.075F*drive*Mth.sin(phase+.3F);
        dorsal.yScale=1-.23F*rest-.25F*flee+.02F*breath;

        for(int i=0;i<2;i++) {
            float side=i==0?1:-1;
            float probe=scan+i*2.43F;
            float row=Mth.sin(phase+side*1.2F);
            pectorals[i].yRot=-side*(.35F+.29F*rest-.26F*flee+.09F*drive*row);
            pectorals[i].zRot=-side*(.105F+.13F*rest+.048F*drive*row);
            pectorals[i].xRot=.045F*drive*row+.017F*breath;
            // The long pair fans out first. The shorter pair follows at the lip without crossing the bed.
            barbels[i].yRot=side*(1.17F+.11F*flee+(.044F+.11F*seek)*Mth.sin(probe));
            barbels[i].xRot=.434F+.033F*Mth.sin(probe+.9F)-.06F*rest;
            barbels[i].zRot=side*(.32F+.025F*Mth.sin(probe-.45F));
            chin[i].yRot=side*(.31F+.10F*Mth.sin(probe-.88F));
            chin[i].xRot=.14F+.044F*Mth.sin(probe+.2F)-.05F*rest;
            chin[i].zRot=side*.31F;
        }
    }
}
