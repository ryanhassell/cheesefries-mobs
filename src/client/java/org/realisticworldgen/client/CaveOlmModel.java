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

/** An olm moves its hips before the tapering tail. The gills keep working even when the animal is still. */
public final class CaveOlmModel extends EntityModel<CaveOlmRenderState> {
    /** Linked tail sections and independently moving gill fans per side. */
    public static final int TAIL=3, GILLS=1;
    private final ModelPart body,head,snout,hip;
    private final ModelPart[] tail=new ModelPart[TAIL],gills=new ModelPart[2*GILLS];
    private final ModelPart[] legs=new ModelPart[4],feet=new ModelPart[4];

    public CaveOlmModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        body=root.getChild("body");
        head=body.getChild("head");
        snout=head.getChild("snout");
        hip=body.getChild("hip");
        var parent=hip;
        for(int i=0;i<tail.length;i++) {
            tail[i]=parent.getChild("tail"+i);
            parent=tail[i];
        }
        for(int i=0;i<2;i++) {
            String side=i==0?"_r":"_l";
            gills[i]=head.getChild("gill"+side);
            legs[i]=body.getChild("front"+side);
            legs[i+2]=hip.getChild("back"+side);
            feet[i]=legs[i].getChild("forefoot"+side);
            feet[i+2]=legs[i+2].getChild("hindfoot"+side);
        }
    }

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-1.5F,-0.99F,-4F,3F,2F,9F),PartPose.offset(0F,22.8F,-3F));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(44,0).addBox(-1.5F,-1.2F,-5.2F,3F,2F,6F,new CubeDeformation(0.07F)),PartPose.offsetAndRotation(0F,-0.09F,-2.8F,0F,-0.139626F,0F));
        head.addOrReplaceChild("snout",CubeListBuilder.create()
                .texOffs(44,11).addBox(-1F,-0.37F,-3.75F,2F,1F,4F,new CubeDeformation(0.1F)),PartPose.offset(0F,-0.06F,-4.2F));
        head.addOrReplaceChild("gill_r",CubeListBuilder.create()
                .texOffs(28,11).addBox(0F,-1.4F,-0.35F,0F,2F,4F),PartPose.offsetAndRotation(-1.32F,-0.16F,-2.15F,0.279253F,-0.331613F,-0.226893F));
        head.addOrReplaceChild("gill_l",CubeListBuilder.create()
                .texOffs(36,11).addBox(0F,-1.4F,-0.35F,0F,2F,4F),PartPose.offsetAndRotation(1.32F,-0.16F,-2.15F,0.226893F,0.366519F,0.226893F));
        var hip=body.addOrReplaceChild("hip",CubeListBuilder.create()
                .texOffs(24,0).addBox(-1F,-0.94F,-1.45F,2F,2F,8F),PartPose.offsetAndRotation(0F,0F,3.65F,0F,0.139626F,0F));
        var tail0=hip.addOrReplaceChild("tail0",CubeListBuilder.create()
                .texOffs(0,11).addBox(-1F,-0.78F,-1F,2F,2F,6F,new CubeDeformation(0.012F)),PartPose.offsetAndRotation(0F,-0.1F,5.25F,0F,0.20944F,0F));
        var tail1=tail0.addOrReplaceChild("tail1",CubeListBuilder.create()
                .texOffs(16,11).addBox(-0.5F,-0.815F,-0.14F,1F,2F,5F),PartPose.offsetAndRotation(0F,0.09F,3.95F,0F,-0.139626F,0F));
        tail1.addOrReplaceChild("tail2",CubeListBuilder.create()
                .texOffs(0,19).addBox(-0.5F,-0.36F,0F,1F,1F,4F),PartPose.offsetAndRotation(0F,0.03F,4.25F,0F,-0.279253F,0F));
        var front_r=body.addOrReplaceChild("front_r",CubeListBuilder.create()
                .texOffs(34,19).addBox(-1.7F,-0.5F,-0.5F,2F,1F,1F),PartPose.offsetAndRotation(-1.1F,0.2F,-1.3F,0F,0.593412F,-0.20944F));
        var front_l=body.addOrReplaceChild("front_l",CubeListBuilder.create()
                .texOffs(40,19).addBox(-0.3F,-0.5F,-0.5F,2F,1F,1F),PartPose.offsetAndRotation(1.1F,0.2F,-1F,0F,-0.523599F,0.20944F));
        var back_r=hip.addOrReplaceChild("back_r",CubeListBuilder.create()
                .texOffs(46,19).addBox(-1.7F,-0.5F,-0.5F,2F,1F,1F),PartPose.offsetAndRotation(-0.7F,0.29F,3.45F,0F,-0.383972F,-0.15708F));
        var back_l=hip.addOrReplaceChild("back_l",CubeListBuilder.create()
                .texOffs(52,19).addBox(-0.3F,-0.5F,-0.5F,2F,1F,1F),PartPose.offsetAndRotation(0.7F,0.29F,3.67F,0F,0.314159F,0.174533F));
        front_r.addOrReplaceChild("forefoot_r",CubeListBuilder.create()
                .texOffs(10,19).addBox(-0.5F,-0.5F,-1.74F,1F,1F,2F),PartPose.offsetAndRotation(-1.35F,0.07F,0F,0F,-0.0698132F,0.191986F));
        front_l.addOrReplaceChild("forefoot_l",CubeListBuilder.create()
                .texOffs(16,19).addBox(-0.5F,-0.5F,-1.74F,1F,1F,2F),PartPose.offsetAndRotation(1.35F,0.07F,0F,0F,0.122173F,-0.191986F));
        back_r.addOrReplaceChild("hindfoot_r",CubeListBuilder.create()
                .texOffs(22,19).addBox(-0.5F,-0.5F,-0.37F,1F,1F,2F),PartPose.offsetAndRotation(-1.3F,0.05F,0F,0F,-0.174533F,0.15708F));
        back_l.addOrReplaceChild("hindfoot_l",CubeListBuilder.create()
                .texOffs(28,19).addBox(-0.5F,-0.5F,-0.37F,1F,1F,2F),PartPose.offsetAndRotation(1.3F,0.05F,0F,0F,0.20944F,-0.174533F));
        return LayerDefinition.create(mesh,64,32);
    }


    @Override public void setupAnim(CaveOlmRenderState state) {
        super.setupAnim(state);
        float swim=Math.clamp(state.stir,0,1);
        float rest=1-swim;
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        // Blend two continuous waves. Changing the frequency of a clock that has run for hours
        // would cause jumps during takeoff and settling.
        float drift=.037F*t+own, wave=.148F*t+own;
        float take=Math.clamp(state.take,0,1);
        float gather=Mth.sin(take*Mth.PI);
        float reach=gather*gather;
        body.y-=1.08F*swim+.32F*reach;
        body.z-=1.9F*reach;
        body.xScale=1+.022F*Mth.sin(t*.144F+own);
        body.yRot=.035F*rest*Mth.sin(drift)+.112F*swim*Mth.sin(wave);
        head.yRot=head.getInitialPose().yRot()*rest+.055F*rest*Mth.sin(drift+.65F)
                +.09F*swim*Mth.sin(wave+.7F);
        head.xRot=-.065F*swim-.24F*gather;
        snout.xRot=-.07F*reach+.016F*Mth.sin(t*.18F+own);
        hip.yRot=rest*(hip.getInitialPose().yRot()+.05F*Mth.sin(drift-.8F))+.195F*swim*Mth.sin(wave-.9F);
        for(int i=0;i<tail.length;i++) {
            var link=tail[i];
            float lag=1.65F+i*.69F;
            float undulate=Mth.sin(wave-lag);
            float flick=reach*Mth.sin(take*Mth.TWO_PI-lag);
            link.yRot=rest*(link.getInitialPose().yRot()+(.064F+.04F*i)*Mth.sin(drift-lag))
                    +swim*(.24F+.07F*i)*undulate+(.08F+.04F*i)*flick;
            link.zRot=swim*.065F*Mth.sin(wave-lag-1.1F);
        }
        for(int i=0;i<2;i++) {
            float side=i==0?1:-1;
            float pulse=t*(.195F+i*.016F)+own+i*.85F;
            var g=gills[i];
            g.yRot+=side*(.145F*swim-.088F*Mth.sin(pulse));
            g.xRot+=.083F*Mth.sin(pulse+.72F);
            g.yScale=1+.13F*Mth.sin(pulse-.48F);
        }
        for(int i=0;i<legs.length;i++) {
            float side=i%2==0?1:-1;
            boolean fore=i<2;
            float shift=Math.max(0,Mth.sin(.051F*t+own+1.64F*i)-.86F)*7F*rest;
            float trail=.09F*swim*Mth.sin(wave-(fore?.7F:1.55F));
            legs[i].yRot+=side*((fore?.54F:1.43F)*swim+shift*.16F)+trail;
            legs[i].zRot+=side*(.19F*swim+.11F*shift+(fore?.024F:0));
            feet[i].yRot+=side*((fore?1.53F:.44F)*swim+.26F*shift)-trail;
        }
    }
}
