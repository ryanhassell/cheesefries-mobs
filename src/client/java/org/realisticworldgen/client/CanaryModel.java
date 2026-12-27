package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.BirdBody;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;

/** Canary A. The half-scale root keeps the doubled texture density
 * and the separate bill opens on a song note. */
public final class CanaryModel extends EntityModel<CanaryRenderState> {
    static final BirdBody.Fold FOLD=new BirdBody.Fold(Mth.HALF_PI,Mth.HALF_PI+.08F,.30F,1F,.5F);
    public static final float WALK_RATE=1.6F;

    private final boolean young;
    private final ModelPart body,neck,head,upper,lower,lidR,lidL,tail;
    private final BirdBody.Feathers[] wings=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2];

    public CanaryModel(ModelPart root,boolean young) {
        super(root);
        this.young=young;
        body=root.getChild("r").getChild("body");
        neck=body.getChild("neck0");
        head=neck.getChild("head");
        upper=head.getChild("bill_upper");
        lower=young?null:head.getChild("bill_lower");
        lidR=head.getChild("lid_right");
        lidL=head.getChild("lid_left");
        tail=body.getChild("tail0");
        wings[0]=BirdBody.feathers(body,1);
        wings[1]=BirdBody.feathers(body,-1);
        thighs[0]=body.getChild("thigh_right");
        thighs[1]=body.getChild("thigh_left");
    }

    /** The body's pivot height above the ground and its rest pitch (negative is the nose UP), by age. */
    static float standY(boolean young) {return young?-3.6F:-5.6F;}
    static float standPitch(boolean young) {return 0F;}

    public static LayerDefinition createBodyLayer() {return layer(false);}
    public static LayerDefinition createChickLayer() {return layer(true);}

    static LayerDefinition layer(boolean young) {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot().addOrReplaceChild("r",CubeListBuilder.create(),PartPose.offset(0,24,0).withScale(.5F));
        int bh=young?4:6,bl=young?6:8;
        var body=root.addOrReplaceChild("body",BirdBody.slab(0,0,8,-bh/2F,bh,-bl/2F,bl),
                PartPose.offsetAndRotation(0,standY(young),0,standPitch(young),0,0));
        // THE BREAST (adult): 2 inside the body's front and 2 ahead of it, .5 below its bottom, 1 inside its sides.
        if(!young) body.addOrReplaceChild("breast",CubeListBuilder.create().texOffs(0,14).addBox(-3F,-2.5F,-6F,6,6,4),PartPose.ZERO);
        // THE TAIL: a box hinged inside the rump, drawn in .04 so its sides do not lie in the planes it is buried in.
        float hz=bl/2F-1F,hy=-bh/2F+1F;
        if(young) body.addOrReplaceChild("tail0",CubeListBuilder.create().texOffs(36,14).addBox(-2F,0,0,4,2,2,new CubeDeformation(-.04F)),
                PartPose.offsetAndRotation(0,hy-.5F,hz,0,0,0));
        else body.addOrReplaceChild("tail0",CubeListBuilder.create().texOffs(36,14).addBox(-3F,0,0,6,2,8,new CubeDeformation(-.04F)),
                PartPose.offsetAndRotation(0,hy,hz,0,0,0));
        // THE NECK: a 4x4x4 plug, buried at rest; it is the flesh seen under the chin when the head lifts.
        var neck=young
                ?body.addOrReplaceChild("neck0",CubeListBuilder.create().texOffs(20,14).addBox(-2,-2.5F,-2,4,4,4),PartPose.offset(0,-1F,-2F))
                :body.addOrReplaceChild("neck0",CubeListBuilder.create().texOffs(20,14).addBox(-2,-3F,-2,4,4,4),PartPose.offset(0,-1.5F,-3.5F));
        // THE HEAD: its bottom 1.5 sunk in the breast and its rear 2 inside the body (adult); half inside the body (chick).
        float hy0=young?-3.5F:-4F;
        var head=neck.addOrReplaceChild("head",young
                ?CubeListBuilder.create().texOffs(32,0).addBox(-3F,hy0,hy0,6,6,6)
                :CubeListBuilder.create().texOffs(32,0).addBox(-2.5F,-3F,-4F,5,5,6),PartPose.offset(0,young?-.5F:-1.5F,-.5F));
        // THE BILL (round 4): a small CONE: a 2x2x2 root and a 1x1x1 tip at its lower front, over a thin lower mandible (adult).
        // The chick's root shows .4 of a texel, then the tip.
        head.addOrReplaceChild("bill_upper",CubeListBuilder.create().texOffs(56,0).addBox(-1F,-2,-2,2,2,2)
                .texOffs(0,48).addBox(-.5F,-1,-3,1,1,1),PartPose.offset(0,.5F,young?hy0+1.6F:-4F));   // the chick's root shows .4 of a texel (at .9 with the tip it was a duck's bill)
        if(!young) head.addOrReplaceChild("bill_lower",CubeListBuilder.create().texOffs(56,4)
                .addBox(-1F,0,-2,2,1,2,new CubeDeformation(-.15F,-.15F,-.25F)),PartPose.offset(0,.35F,-4F));
        // The eye is ONE texel on the head's side: row 2, the second column from the front. The lid lies over exactly that texel.
        if(young) BirdBody.lids(head,56,8,3F+.12F,hy0+2.5F,hy0+1.5F,1);
        else BirdBody.lids(head,56,8,2.5F+.12F,-.5F,-2.5F,1);
        var wing=young?new BirdBody.Wing(3,4,2,2,2,2):new BirdBody.Wing(5,7,4,4,2,4);
        // The shoulders: ON the flank's plane, so the folded plate (1 texel thick) stands half a texel, a quarter of a unit, proud.
        float wz=young?-1F:-3F,wy=-bh/2F+.2F,wx=young?3.9F:4F;
        BirdBody.wing(body,1,wx,wy,wz,wing,0,24,0,34,32,34);
        BirdBody.wing(body,-1,-wx,wy,wz,wing,28,24,16,34,40,34);
        int footH=young?2:4;
        for(int s=0;s<2;s++) {
            String n=s==0?"right":"left";
            int side=s==0?1:-1;
            var thigh=body.addOrReplaceChild("thigh_"+n,CubeListBuilder.create(),PartPose.offset(side*2F,1.6F,0));
            var shank=thigh.addOrReplaceChild("shank_"+n,CubeListBuilder.create(),PartPose.ZERO);
            var foot=shank.addOrReplaceChild("foot_"+n,CubeListBuilder.create().texOffs(s==0?0:8,40)
                    .addBox(-.5F,0,-.5F,1,footH,1),PartPose.ZERO);
            foot.addOrReplaceChild("toes_"+n,ModelShapes.plane(s==0?16:36,40,ModelShapes.Axis.Y,-2.5F,footH-.1F-s*.02F,-3.5F,5,young?4:5),
                    PartPose.ZERO);
        }
        return LayerDefinition.create(mesh,64,64);
    }

    @Override public void setupAnim(CanaryRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float fly=Math.clamp(state.fly,0,1),perch=1-fly;
        float duck=young?Math.clamp(state.duck,0,1)*perch:0;
        float sing=Math.clamp(state.sing,0,1)*perch*(1-duck),peck=Math.clamp(state.peck,0,1)*perch*(1-duck);
        float beg=Math.clamp(state.beg,0,1)*(young?1:0)*perch*(1-duck);
        float standPitch=standPitch(young),standY=standY(young);
        float breath=MobAnimations.breathe(t,.11F,own);
        // The hop: a young bird's walk position has vanilla's baby scale taken out first.
        float walk=BabyWalk.pos(state.walkAnimationPos,state.isBaby)/WALK_RATE;
        float moving=perch*Math.clamp(state.walkAnimationSpeed/.35F,0,1)*(1-duck);
        float hop=moving*Math.abs(Mth.sin(walk*Mth.PI));
        float cyc=(t/15F)%1F;
        // ---- body
        float pitch=standPitch;
        pitch=Mth.lerp(sing,pitch,-.52F);
        pitch=Mth.lerp(beg,pitch,-.50F);
        // Pivot at the feet. The chick's deeper chin needs a flatter body and
        // a steeper bill, otherwise the face reaches the ground before the seed.
        pitch+=(young?.16F:.34F)*peck;
        pitch=Mth.lerp(fly,pitch+.02F*breath*(1-peck),.04F);
        body.xRot=pitch;
        body.y=Mth.lerp(fly,standY-1.8F*hop,-14F+2.4F*Mth.sin(cyc*Mth.TWO_PI));
        if(peck>0) {
            body.y+=1.6F*(1-Mth.cos(pitch))*peck;
            body.z-=1.6F*Mth.sin(pitch)*peck;
        }
        // Keep the chick's feet planted as its 1.6-unit hip offset rotates up for the reply.
        if(young&&sing>0) body.y+=1.6F*(1-Mth.cos(pitch))*sing;
        float fold=1.1F*duck;
        body.y+=fold;
        body.zRot=perch*.03F*Mth.sin(t*.031F+own)*(1-duck)*(1-peck);
        // ---- tail: a little under the body's line on a perch with a flick now and then; level in the air
        float flick=Math.max(0,Mth.sin(t*.083F+own*3F)-.88F)*5F*perch;
        float tailWorld=Mth.lerp(fly,.30F*flick*(1-duck)+.10F*sing-.10F*peck,.04F);
        tail.xRot=tailWorld-body.xRot;
        float bob=Mth.sin(cyc*Mth.TWO_PI*3F);
        neck.y+=.45F*duck;
        neck.z+=.65F*duck;
        float rel=-body.xRot*(1-sing)*(1-beg)+sing*(.12F-.04F*bob)+(young?1.01F:1.15F)*peck+beg*(.08F-.10F*bob)+.21F*duck;
        neck.xRot=Math.clamp(.4F*rel,-.26F,.35F);
        head.xRot=Math.clamp(rel-neck.xRot,-.38F,.52F);
        float yaw=-.35F*perch*BirdAnimations.headTurn(t*.013F+own,1)*(1-sing)*(1-beg)*(1-peck)*(1-duck);
        neck.yRot=Math.clamp(.4F*yaw,-.21F,.21F);
        head.yRot=Math.clamp(yaw-neck.yRot,-.31F,.31F);
        head.zRot=0;
        float note=sing*Math.clamp(bob*3F,0,1);
        if(lower!=null) lower.xRot=.52F*note;
        upper.xRot=-.10F*note-.30F*beg;
        float blink=BirdAnimations.blink(t*.011F+own*1.9F);
        lidR.yScale=lidL.yScale=blink;
        lidR.zScale=lidL.zScale=blink>0?1:0;
        // ---- wings: folded on the flank; in the air fast beats
        var beat=BirdAnimations.flapGlide(cyc,.80F,4,1.1F,.8F,t,own);
        var hand=BirdAnimations.flapGlide(cyc-.03F,.80F,4,1.1F,.8F,t,own);
        float shrug=BirdAnimations.ruffle(t*.0061F+own*2.4F)*perch+.5F*sing*Math.max(0,Mth.sin(cyc*Mth.TWO_PI*3F));

        for(int s=0;s<2;s++) {
            int sd=s==0?1:-1;
            BirdAnimations.wing(wings[s],sd,FOLD,fly,beat,hand,0,shrug*(1-duck));
        }
        // ---- legs: pegs counter-rotated to stand straight (a hop swings them a little); tucked back in flight
        for(int s=0;s<2;s++) {
            float swing=moving*.5F*Mth.sin(walk*Mth.TWO_PI+s*Mth.PI);
            thighs[s].y-=fold;
            thighs[s].xRot=Mth.lerp(fly,-body.xRot+swing,1.45F);
        }
    }
}
