package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/** Hauls with the shoulders on land. In water the paired hind paddles drive the stroke. */
public final class WalrusModel extends EntityModel<WalrusRenderState> {
    public static final float STRIDE=2.4F;
    private static final float SCALE=1.6F;
    private final ModelPart body,neck,head,pad,rear,armL,armR,finL,finR;
    private final ModelPart toothL,toothR,backToothL,backToothR;
    private final PoseStack ground=new PoseStack();

    public WalrusModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        body=root.getChild("body");
        neck=body.getChild("neck");
        head=neck.getChild("head");
        pad=head.getChild("pad");
        toothL=pad.getChild("toothL");
        toothR=pad.getChild("toothR");
        backToothL=pad.getChild("backToothL");
        backToothR=pad.getChild("backToothR");
        backToothL.visible=backToothR.visible=false;
        rear=body.getChild("rear");
        armL=body.getChild("armL");
        armR=body.getChild("armR");
        finL=rear.getChild("finL");
        finR=rear.getChild("finR");
    }

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-6F,-6F,-8F,12F,11F,14F),PartPose.offset(0F,19F,0F));
        var rear=body.addOrReplaceChild("rear",CubeListBuilder.create()
                .texOffs(0,46).addBox(-5F,-4.5F,-2F,10F,9F,11F),PartPose.offset(0F,0F,4F));
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create()
                .texOffs(0,25).addBox(-5F,-8F,-6F,10F,13F,8F),PartPose.offset(0F,-3F,-5F));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,66).addBox(-4F,-5F,-5F,8F,7F,7F),PartPose.offset(0F,-4F,-4F));
        var pad=head.addOrReplaceChild("pad",CubeListBuilder.create()
                .texOffs(0,90).addBox(-3.5F,-1.5F,-5F,7F,4F,5F),PartPose.offset(0F,-1F,-3F));
        pad.addOrReplaceChild("toothL",CubeListBuilder.create()
                .texOffs(22,99).addBox(-1.32F,-1F,-1F,2F,7F,2F),PartPose.offsetAndRotation(2.5F,2F,-3F,0.139626F,0F,-0.0523599F));
        pad.addOrReplaceChild("toothR",CubeListBuilder.create()
                .texOffs(30,99).addBox(-0.68F,-1F,-1F,2F,7F,2F),PartPose.offsetAndRotation(-2.5F,2F,-3F,0.139626F,0F,0.0523599F));
        // The extra pair shares the ivory panels and follows the same muzzle as the front pair.
        pad.addOrReplaceChild("backToothL",CubeListBuilder.create()
                .texOffs(22,99).addBox(-1.32F,-1F,-1F,2F,7F,2F),PartPose.offsetAndRotation(2.45F,2F,-1.95F,0F,0F,-0.02618F));
        pad.addOrReplaceChild("backToothR",CubeListBuilder.create()
                .texOffs(30,99).addBox(-0.68F,-1F,-1F,2F,7F,2F),PartPose.offsetAndRotation(-2.45F,2F,-1.95F,0F,0F,0.02618F));
        body.addOrReplaceChild("armL",CubeListBuilder.create()
                .texOffs(30,66).addBox(-1F,-0.18F,-7.5F,4F,2F,8F)
                .texOffs(24,80).addBox(-2F,-4F,-5.8F,4F,5F,5F),PartPose.offsetAndRotation(5F,3F,-5F,0F,-0.401426F,0F));
        body.addOrReplaceChild("armR",CubeListBuilder.create()
                .texOffs(0,80).addBox(-3F,-0.18F,-7.5F,4F,2F,8F)
                .texOffs(42,80).addBox(-2F,-4F,-5.8F,4F,5F,5F),PartPose.offsetAndRotation(-5F,3F,-5F,0F,0.401426F,0F));
        rear.addOrReplaceChild("finL",CubeListBuilder.create()
                .texOffs(24,90).addBox(-1.5F,-1F,-1F,4F,2F,7F),PartPose.offsetAndRotation(2F,4F,7F,0F,0.244346F,0F));
        rear.addOrReplaceChild("finR",CubeListBuilder.create()
                .texOffs(0,99).addBox(-2.5F,-1F,-1F,4F,2F,7F),PartPose.offsetAndRotation(-2F,4F,7F,0F,-0.244346F,0F));
        return LayerDefinition.create(mesh,64,128);
    }


    // Equally spaced samples. The gather is slow and the thrust takes one beat.
    private static final float[] PULL={0,.12F,.4F,.83F,1,.42F,.09F,0};
    private static final float[] SWEEP={0,.64F,1,.84F,.30F,-.55F,-1,-.73F};
    private static final float[] JAB={0,.08F,.19F,.14F,0,-1,-.32F,-.05F};

    private static float sample(float[] keys,float t) {
        int frame=Mth.floor(t);
        float f=t-frame;
        return Mth.lerp(f*f*(3-2*f),keys[frame&7],keys[(frame+1)&7]);
    }

    @Override public void setupAnim(WalrusRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks,own=s.individual*8;
        float land=s.hauled,wet=1-land,speed=Math.clamp(s.walkAnimationSpeed,0,1);
        float size=SCALE*s.ageScale;
        float stride=BabyWalk.pos(s.walkAnimationPos,s.isBaby)*8/(STRIDE*s.ageScale),haul=speed*land;
        float pull=haul*sample(PULL,stride);
        float stroke=t*.19F+own;
        float beat=sample(SWEEP,stroke),follow=sample(SWEEP,stroke-.85F);
        float push=s.shove*sample(PULL,t*.34F+own),jab=s.spar*sample(JAB,t*.31F+own);
        float breath=sample(SWEEP,t*.068F+own);
        float nap=s.doze>=0?s.doze:Math.clamp(sample(PULL,t*.011F+own)*1.35F-.22F,0,1);
        nap*=land*(1-speed)*(1-s.shove)*(1-s.spar)*(1-s.bellow);
        float packed=s.heapLean<0?(s.heaped?1:0):s.heapLean;
        float lean=packed*land*(s.individual<.5F?-1:1);
        float scan=sample(SWEEP,t*.052F+own)*(1-nap);
        float search=sample(SWEEP,t*.24F+own)*s.root;
        float raise=s.bellow+.73F*s.threat;
        float swim=wet*(.35F+.65F*speed);

        body.xScale=body.yScale=body.zScale=size;
        body.y=24-5*size;
        body.xRot=.39F*s.dive+.45F*s.root-.12F*pull-.24F*s.lever-.13F*s.spar-.09F*raise;
        body.zRot=.049F*swim*beat+.07F*lean+.025F*haul*sample(SWEEP,stride);
        rear.xRot=.12F*swim*follow-.16F*pull-.14F*s.root;
        rear.yRot=.24F*swim*beat+.07F*haul*sample(SWEEP,stride-1);
        neck.xRot=.012F*breath+.24F*nap-.19F*raise-.16F*s.spar-.08F*push+.08F*s.root;
        neck.yRot=.085F*scan+.14F*search+.07F*lean;
        neck.yScale=1+.008F*breath+.046F*raise;
        head.xRot=.12F*nap-.07F*raise-.13F*push-.24F*jab-.07F*s.dive+.035F*search;
        head.yRot=neck.yRot+.14F*search+.12F*nap+.045F*swim*beat;
        head.zRot=.06F*scan+.10F*lean;
        pad.y+=.09F*s.bellow*sample(SWEEP,t*.61F)+.06F*search;
        armL.yRot+=.29F*pull-.68F*wet+.12F*swim*beat;
        armR.yRot-=.29F*pull-.68F*wet+.12F*swim*follow;
        armL.xRot=.16F*swim*follow-.16F*haul*sample(PULL,stride+1);
        armR.xRot=-.16F*swim*follow-.16F*haul*sample(PULL,stride+.5F);
        armL.zRot=-.26F*wet-.09F*s.lever;
        armR.zRot=-armL.zRot;
        finL.yRot+=.31F*swim*follow+.13F*pull;
        finR.yRot+=.31F*swim*follow-.13F*pull;
        finL.xRot=.19F*swim*beat+.07F*pull;
        finR.xRot=-.19F*swim*beat+.07F*pull;
        finL.zRot=.29F*swim*follow;
        finR.zRot=-finL.zRot;

        backToothL.visible=backToothR.visible=s.pairedExtraTusks;
        if(s.pairedExtraTusks) {
            // Make room along the five-pixel pad, preserving the left and right sockets.
            toothL.z=toothR.z=-4.13F;
            toothL.xRot=toothR.xRot=.025F;
            toothL.zScale=toothR.zScale=.74F;
            backToothL.zScale=backToothR.zScale=.68F;
            backToothL.xScale=backToothR.xScale=.88F;
        }
        if(s.isBaby) {
            shorten(toothL);
            shorten(toothR);
            shorten(backToothL);
            shorten(backToothR);
        }
        if(s.shelter!=0) settle(s,breath);

        // Solve contact once for the entire rig. Rigid teeth stay fixed to the jaw.
        lowest=-Float.MAX_VALUE;
        body.visit(ground,contact);
        body.y+=24-lowest-((1-s.root)*wet*(1.7F+.42F*breath)+s.lever*1.3F)*s.ageScale;
    }

    private static void shorten(ModelPart tooth) {
        tooth.yScale=.22F;
        tooth.xScale*=.6F;
        tooth.zScale*=.6F;
    }

    // Mother shifts her weight toward the calf, keeping her tusks forward.
    // The calf gathers its inside flipper and lays its cheek along her side.
    private void settle(WalrusRenderState s,float breath) {
        float sign=Math.signum(s.shelter);
        float ease=Math.abs(s.shelter)*s.hauled*(1-s.shove)*(1-s.spar)*(1-s.bellow);
        float turn=s.isBaby?.54F:.09F;
        body.zRot=Mth.lerp(ease,body.zRot,sign*(s.isBaby?.05F:.055F));
        neck.yRot=Mth.lerp(ease,neck.yRot,-sign*turn);
        neck.xRot=Mth.lerp(ease,neck.xRot,(s.isBaby?.16F:.055F)+.016F*breath);
        head.yRot=Mth.lerp(ease,head.yRot,-sign*(s.isBaby?.30F:.025F));
        head.xRot=Mth.lerp(ease,head.xRot,(s.isBaby?.10F:-.045F)+.012F*breath);
        head.zRot=Mth.lerp(ease,head.zRot,sign*(s.isBaby?.14F:.04F));
        var inside=sign>0?armL:armR;
        inside.yRot+=sign*ease*(s.isBaby?.32F:.12F);
    }

    /** Furthest corner along world down, in model units. */
    private float lowest;
    private final ModelPart.Visitor contact=this::measureContact;
    private void measureContact(PoseStack.Pose pose,String path,int index,ModelPart.Cube box) {
        // ModelPart.visit also walks hidden parts.
        if(!backToothL.visible&&(path.endsWith("/backToothL")||path.endsWith("/backToothR"))) return;
        var m=pose.pose();
        float h=16*m.m31()+Math.max(m.m01()*box.minX,m.m01()*box.maxX)
                +Math.max(m.m11()*box.minY,m.m11()*box.maxY)
                +Math.max(m.m21()*box.minZ,m.m21()*box.maxZ);
        lowest=Math.max(lowest,h);
    }
}
