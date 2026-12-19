package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BirdFlock;

public final class OilbirdModel extends net.minecraft.client.model.Model<OilbirdModel.Pose> {
    static final Identifier SKIN=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/oilbird.png");
    static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"oilbird"),"main");
    record Pose(float time,boolean rest) {}
    OilbirdModel(ModelPart root) {
        super(root,net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
    }
    static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                              int width,int height,int depth,float inflate,float px,float py,float pz) {
        return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
    }
    static LayerDefinition layer() {
        var mesh=new MeshDefinition();
        var body=box(mesh.getRoot(),"body",0,0,-2.5F,-1.85F,-3.6F,5,4,7,0,0,20.85F,0);
        var head=box(body,"head",0,11,-2.5F,-2.15F,-3.5F,5,4,5,.08F,0,-.85F,-2.25F);
        var bill=box(head,"bill",52,11,-1,-.5F,-1.75F,2,1,2,0,0,.5F,-3.35F);
        box(bill,"hook",6,20,-.5F,-.17F,-.51F,1,1,1,0,0,.05F,-1.52F);
        box(body,"wing_l",24,0,-1,0,0,1,3,7,0,-2.41F,-1.7F,-2.7F);
        box(body,"wing_r",40,0,0,0,0,1,3,7,0,2.41F,-1.7F,-2.7F);
        var tail=box(body,"tail",20,11,-2,-.5F,.1F,4,1,6,0,0,-.11F,2.35F);
        box(tail,"tip",0,20,-1,-.5F,0,2,1,1,0,0,0,6.1F);
        box(body,"foot_l",40,11,-.5F,-.73F,-.95F,1,2,2,0,-1.4F,1.82F,-1.9F);
        box(body,"foot_r",46,11,-.5F,-.73F,-.95F,1,2,2,0,1.4F,1.82F,-1.9F);
        return LayerDefinition.create(mesh,64,64);
    }
    @Override public void setupAnim(Pose pose) {
        super.setupAnim(pose);
        var body=root.getChild("body");
        var head=body.getChild("head");
        var left=body.getChild("wing_l");
        var right=body.getChild("wing_r");
        var tail=body.getChild("tail");
        var bill=head.getChild("bill");
        float t=pose.time(),deg=Mth.DEG_TO_RAD;
        boolean rest=pose.rest();
        float beat=Mth.sin(.79F*t);
        float tilt=Mth.sin(.088F*t);
        body.xRot=deg*(rest?-1+tilt:2.5F*beat);
        head.xRot=deg*(rest?7+4*tilt:5+2*beat);
        head.yRot=deg*(rest?24*tilt:4*tilt);
        bill.xRot=deg*(rest?12:16);
        bill.getChild("hook").xRot=deg*(rest?14:19);
        left.xRot=right.xRot=rest?-2*deg:-Mth.HALF_PI;
        left.zRot=rest?0:(84-28*beat)*deg;
        right.zRot=-left.zRot;
        if(!rest){left.z+=3;right.z+=3;}
        tail.xRot=deg*(rest?7-3*tilt:-5+3*beat);
        tail.getChild("tip").xRot=deg*(rest?0:4);
        body.getChild("foot_l").xRot=body.getChild("foot_r").xRot=deg*(rest?1:56);
    }
}
