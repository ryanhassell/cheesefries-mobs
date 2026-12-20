package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** Short-backed pup. The half scale on the chest also carries through to the catch. */
final class RiverOtterPupModel extends RiverOtterRig {
    private final ModelPart rump,tail,tip;
    private final ModelPart[] legs,pads;

    RiverOtterPupModel(ModelPart root) {
        super(root);
        rump=body.getChild("rump");
        tail=rump.getChild("tail");
        tip=tail.getChild("tip");
        legs=new ModelPart[]{body.getChild("fore_l"),body.getChild("fore_r"),
                rump.getChild("hind_l"),rump.getChild("hind_r")};
        pads=new ModelPart[]{legs[0].getChild("pad_a"),legs[1].getChild("pad_b"),
                legs[2].getChild("pad_c"),legs[3].getChild("pad_d")};
    }

    private static PartDefinition add(PartDefinition parent,String part,int u,int v,
            float x,float y,float z,int w,int h,int d,PartPose pose) {
        return parent.addOrReplaceChild(part,CubeListBuilder.create().texOffs(u,v).addBox(x,y,z,w,h,d),pose);
    }

    static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var body=add(mesh.getRoot(),"body",0,0,-3,-2.6F,-4.5F,6,5,7,PartPose.offset(0,21.5F,0).withScale(.5F));
        var rump=add(body,"rump",26,0,-2.85F,-2.35F,-.35F,6,5,6,PartPose.offset(0,0,1));
        var tail=add(rump,"tail",44,12,-1.5F,-1.45F,-.4F,3,3,6,PartPose.offset(0,-.1F,4));
        add(tail,"tip",0,22,-1,-1,-.25F,2,2,5,PartPose.offset(0,.1F,4.5F));
        var neck=add(body,"neck",24,12,-2.5F,-2.6F,-4.2F,5,5,5,PartPose.offset(0,-.6F,-2.6F));
        var head=add(neck,"head",0,12,-3.5F,-2.55F,-4.5F,7,5,5,PartPose.offset(0,-.65F,-2.7F));
        add(head,"muzzle",0,29,-2.5F,-1.27F,-2.8F,5,3,3,PartPose.offset(0,.8F,-3.7F));
        add(head,"ear_l",14,35,-.9F,-1.3F,-.55F,2,2,1,
                PartPose.offsetAndRotation(3,-1.75F,-1.05F,0,-12*Mth.DEG_TO_RAD,14*Mth.DEG_TO_RAD));
        add(head,"ear_r",20,35,-1.1F,-1.25F,-.55F,2,2,1,
                PartPose.offsetAndRotation(-3,-1.75F,-1.05F,0,11*Mth.DEG_TO_RAD,-12*Mth.DEG_TO_RAD));
        var a=add(body,"fore_l",14,22,-.85F,-.55F,-1.6F,2,4,3,PartPose.offset(2.1F,.9F,-2.4F));
        var b=add(body,"fore_r",24,22,-1.15F,-.55F,-1.6F,2,4,3,PartPose.offset(-2.1F,.9F,-2.4F));
        var c=add(rump,"hind_l",34,22,-.75F,-.6F,-1.45F,2,4,3,PartPose.offset(2.1F,1,3.6F));
        var d=add(rump,"hind_r",44,22,-1.25F,-.6F,-1.45F,2,4,3,PartPose.offset(-2.1F,1,3.6F));
        add(a,"pad_a",16,29,-1.4F,-.2F,-2.6F,3,1,4,PartPose.offset(.1F,3.3F,-.2F));
        add(b,"pad_b",30,29,-1.6F,-.2F,-2.6F,3,1,4,PartPose.offset(-.1F,3.3F,-.2F));
        add(c,"pad_c",44,29,-1.4F,-.2F,-2.22F,3,1,4,PartPose.offset(.1F,3.2F,0));
        add(d,"pad_d",0,35,-1.6F,-.2F,-2.22F,3,1,4,PartPose.offset(-.1F,3.2F,0));
        return LayerDefinition.create(mesh,64,64);
    }

    @Override public void setupAnim(RiverOtterRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks, offset=s.individual*Mth.TWO_PI;
        float slide=Math.clamp(s.slide,0,1), water=Math.clamp(s.swim,0,1)*(1-slide);
        float land=1-slide-water, drive=land*Gait.settle(s.walkAnimationSpeed);
        float stride=BabyWalk.pos(s.walkAnimationPos,true)*Mth.TWO_PI;
        float wave=t*(.31F+.11F*s.chase)+offset;
        float idle=land-drive, sniff=idle*Mth.square(Math.max(0,Mth.cos(t*.093F+offset)));
        float eat=s.doing==MobBehaviour.Doing.BROWSE?1:0;
        float groom=s.doing==MobBehaviour.Doing.GROOM?1:0;
        float dive=water*(1-s.surfaced)*Math.clamp(s.xRot,-55,55)*.8F*Mth.DEG_TO_RAD;
        float hop=drive*Mth.square(Mth.sin(stride));
        body.y+=1.16F*slide+.72F*water-.29F*hop-Math.abs(Mth.sin(dive))*(dive>0?5.9F:7.1F);
        body.xRot=dive+.055F*water*Mth.sin(wave)+.038F*drive*Mth.cos(stride);
        body.zRot=.046F*water*Mth.sin(wave+.7F)+.022F*slide*Mth.sin(t*.23F+offset);
        rump.xRot=.13F*drive*Mth.sin(stride)+water*.12F*Mth.sin(wave-.65F);
        rump.yRot=.11F*water*Mth.sin(wave-.9F);
        tail.xRot=.13F*land-.065F*slide+.13F*water*Mth.sin(wave-1.2F);
        tip.xRot=.09F*land+.16F*water*Mth.sin(wave-1.8F);
        tail.yRot=.21F*water*Mth.sin(wave-1.2F)+.1F*idle*Mth.sin(t*.081F+offset)
                +.13F*slide*Mth.sin(t*.29F+offset);
        tip.yRot=.34F*water*Mth.sin(wave-1.9F)+.17F*land*Mth.sin(t*.081F+offset-.7F)
                +.21F*slide*Mth.sin(t*.29F+offset-.7F);
        neck.xRot=-.41F*slide-.18F*sniff-.2F*dive-.21F*water*s.surfaced;
        head.xRot=-.11F*slide-.13F*sniff+.049F*idle*Mth.sin(t*.22F+offset)+.12F*eat*Mth.sin(s.phase*12*Mth.PI);
        head.yRot=.17F*idle*Mth.sin(t*.078F+offset)+groom*.52F*Mth.sin(t*.21F);
        head.zRot=.11F*sniff+.13F*groom;
        muzzle.xRot=.11F*eat*Mth.sin(s.phase*12*Mth.PI+.65F)-.055F*sniff*Mth.sin(t*.66F);
        for(int i=0;i<4;i++) {
            boolean fore=i<2;
            float sign=i%2==0?1:-1;
            float beat=stride+(fore?0:Mth.PI)+sign*.21F;
            float swing=drive*.62F*Mth.sin(beat);
            float paddle=Mth.sin(wave+(fore?0:1.55F))*sign;
            legs[i].xRot=swing+slide*1.56F+water*(fore?.65F+.61F*paddle:1.21F+.38F*paddle);
            legs[i].zRot=-sign*(.24F*slide+water*(.27F+.12F*paddle));
            // Lift returning feet. Counter-rotate planted pads, then sweep the webs back on the power stroke.
            legs[i].y-=2.14F*Mth.sin(slide*Mth.PI);
            legs[i].y+=3.2F*(1-Mth.cos(swing))-.85F*drive*Math.max(0,Mth.cos(beat));
            pads[i].xRot=-swing+slide*(3.15F*slide-1.56F)+water*(fore?.46F+.37F*paddle:1.60F+.31F*paddle);
            pads[i].yRot=-sign*water*(.29F+.16F*paddle);
        }

        // A bigger, slightly late imitation on the opposite shoulder.
        float bank=s.playBank();
        body.zRot-=.68F*bank;
        rump.zRot+=.21F*bank;
        neck.zRot+=.30F*bank;
        neck.yRot+=.31F*bank;
        head.yRot+=.19F*bank;
        neck.xRot-=.18F*bank;
        legs[1].zRot+=.50F*bank;
        pads[1].yRot-=.36F*bank;
        tip.yRot+=.32F*bank;
    }
}
