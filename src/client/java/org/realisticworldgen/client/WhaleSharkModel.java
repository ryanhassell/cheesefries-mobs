package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.fauna.WhaleShark;

/** Both authored meshes use six texels per block. The pivot sits halfway up the trunk. */
final class WhaleSharkModel extends EntityModel<WhaleSharkRenderer.State> {
    private final ModelPart body,head,jaw,stock,tail,port,starboard;

    WhaleSharkModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        jaw=head.getChild("jaw");
        stock=body.getChild("stock");
        tail=stock.getChild("caudal");
        port=body.getChild("port");
        starboard=body.getChild("starboard");
    }

    private static PartDefinition part(PartDefinition parent,String name,int u,int v,
            float x,float y,float z,int w,int h,int d,float inflate,PartPose pose) {
        // Separate the two faces of thin fins while keeping the zero-width UV net.
        var skin=new CubeDeformation(w==0?.025F:inflate,h==0?.025F:inflate,inflate);
        return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                .addBox(x,y,z,w,h,d,skin),pose);
    }

    static LayerDefinition layer(boolean pup) {
        var mesh=new MeshDefinition();
        if(pup) {
            var body=part(mesh.getRoot(),"body",0,0,-2.5F,-2,-4,5,4,9,0.28F,PartPose.offset(0,18.56F,0).withScale(16F/6));
            var head=part(body,"head",38,0,-2.5F,-2,-6,5,3,7,0.14F,PartPose.offset(0,0,-3));
            part(head,"jaw",18,13,-2.5F,0.1F,-4.63F,5,1,6,0,PartPose.offset(0,0.75F,-1.25F));
            var stock=part(body,"stock",0,13,-1.5F,-1.3F,-0.25F,3,2,6,0,PartPose.offset(0,0,3.75F));
            part(stock,"caudal",28,0,0,-5,-0.5F,0,8,5,0,PartPose.offset(0,0,4.75F));
            part(body,"dorsal",40,13,0,-2.9F,-2,0,3,4,0,PartPose.offset(0,-1.8F,2.5F));
            part(body,"port",48,13,-0.25F,0,-1.5F,4,0,4,0,PartPose.offsetAndRotation(2.25F,1,-2,0,0,12*Mth.DEG_TO_RAD));
            part(body,"starboard",0,21,-3.75F,0,-1.5F,4,0,4,0,PartPose.offsetAndRotation(-2.25F,1,-2,0,0,-12*Mth.DEG_TO_RAD));
        } else {
            var body=part(mesh.getRoot(),"body",24,0,-5.5F,-4.5F,-10,11,9,20,0.13F,PartPose.offset(0,12,0).withScale(16F/6));
            var head=part(body,"head",44,30,-5.5F,-3.95F,-12.55F,11,6,13,0,PartPose.offset(0,0,-8.45F));
            part(head,"jaw",0,51,-5,0.13F,-10.63F,10,2,12,0,PartPose.offset(0,1.75F,-1.8F));
            var stock=part(body,"stock",0,30,-3,-3.35F,-0.4F,6,5,16,0,PartPose.offset(0,-0.5F,8.5F));
            part(stock,"caudal",0,0,0,-10,-1,0,18,12,0,PartPose.offset(0,-0.5F,13.5F));
            part(body,"dorsal",44,51,0,-6,-4,0,6,8,0,PartPose.offset(0,-4,5.5F));
            part(body,"port",60,51,-0.5F,0,-2,9,0,9,0,PartPose.offsetAndRotation(5,2,-6,0,0,13*Mth.DEG_TO_RAD));
            part(body,"starboard",0,65,-8.5F,0,-2,9,0,9,0,PartPose.offsetAndRotation(-5,2,-6,0,0,-13*Mth.DEG_TO_RAD));

        }
        return LayerDefinition.create(mesh,pup?64:128,pup?64:128);
    }

    @Override public void setupAnim(WhaleSharkRenderer.State s) {
        super.setupAnim(s);
        float feed=WhaleShark.pose(s.feeding);
        float power=1+.38F*s.dive-.56F*feed;
        float beat=s.beat;
        body.xRot=-WhaleShark.pitch(s.feeding)*Mth.DEG_TO_RAD+.19F*s.dive;
        body.yRot=.055F*Mth.sin(beat)*power;
        body.zRot=.095F*s.bend+.018F*Mth.sin(beat*.5F);
        head.yRot=-.044F*Mth.sin(beat)*power;
        stock.yRot=.21F*Mth.sin(beat-.8F)*power+.17F*s.bend;
        tail.yRot=.42F*Mth.sin(beat-1.9F)*power+.12F*s.bend;
        stock.xRot=.075F*feed;
        float gulp=(1-Mth.cos((s.feeding-60)*Mth.TWO_PI/80))*.5F;
        jaw.xRot=.012F+.015F*Mth.sin(beat*.53F)+feed*(.12F+.26F*gulp);
        port.zRot+=.05F*s.bend-.08F*feed;
        starboard.zRot+=.05F*s.bend+.08F*feed;
    }
}
