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

/** PF-CAN-B. The canary, INSTALLED from the judge-passed look A ("lemon", 15 boxes) and chick A (15 boxes) of PF-CAN-L, on the woodpecker's rig
 *  names with {@link BirdBody}: body 3x3x4, neck0 (buried), head 3x3x3, bill_upper 1x1x2, two lids, two wings (arm 3x1x3, hand 2x1x2, a tip plane),
 *  tail0 3x1x3, two feet 1x2x1. The chick is its own rig ({@code young}), drawn at scale 1 by {@link CanaryRenderer} as the badger cub is.
 *  The boxes, pivots and poses are the frozen source's ({@code CanaryCandidates}, kept in the studio as the picked reference); the skin is
 *  the frozen typed 64 x 64 grid, installed byte for byte.
 *
 *  <p>A young bird's walk position is divided by vanilla's baby scale ({@link BabyWalk#pos}), so its hop runs at the rate the model names. */
public final class CanaryModel extends EntityModel<CanaryRenderState> {
    /** How far the head's sides stand out of the body's side planes. */
    static final float HEAD_SIDE=.12F;
    static final BirdBody.Fold FOLD=new BirdBody.Fold(Mth.HALF_PI,Mth.HALF_PI+.08F,.30F,.6F,.5F);
    /** One hop is this long (model units of walk position per cycle). */
    public static final float WALK_RATE=1.6F;

    private final boolean young;
    private final ModelPart body,neck,head,upper,lidR,lidL,tail;
    private final BirdBody.Feathers[] wings=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2];

    public CanaryModel(ModelPart root,boolean young) {
        super(root);
        this.young=young;
        body=root.getChild("body");
        neck=body.getChild("neck0");
        head=neck.getChild("head");
        upper=head.getChild("bill_upper");
        lidR=head.getChild("lid_right");
        lidL=head.getChild("lid_left");
        tail=body.getChild("tail0");
        wings[0]=BirdBody.feathers(body,1);
        wings[1]=BirdBody.feathers(body,-1);
        thighs[0]=body.getChild("thigh_right");
        thighs[1]=body.getChild("thigh_left");
    }

    /** The body's pivot height above the ground and its rest pitch (negative is the nose UP), by age. */
    static float standY(boolean young) {return 24F-(young?1.8F:2.8F);}
    static float standPitch(boolean young) {return young?-.17F:-.35F;}

    public static LayerDefinition createBodyLayer() {return layer(false);}
    public static LayerDefinition createChickLayer() {return layer(true);}

    static LayerDefinition layer(boolean young) {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        int bh=young?2:3,bl=young?3:4;
        var shape=BirdBody.slab(0,0,3,-bh/2F,bh,-bl/2F,bl);
        var body=root.addOrReplaceChild("body",shape,PartPose.offsetAndRotation(0,standY(young),0,standPitch(young),0,0));
        int tl=young?1:3;
        float hz=bl/2F-.5F,hy=-bh/2F+.5F;
        int tw=young?2:3;
        // The adult's tail is a real 3x1x3 box (a plane was a hairline in profile), shrunk .02 so its sides do not lie in the body's own
        // side planes where it is buried. The chick keeps its 2x0x1 plane.
        body.addOrReplaceChild("tail0",young?ModelShapes.plane(0,17,ModelShapes.Axis.Y,-tw/2F,0,0,tw,tl)
                        :CubeListBuilder.create().texOffs(0,17).addBox(-1.5F,0,0,3,1,3,new CubeDeformation(-.02F)),
                PartPose.offsetAndRotation(0,hy,hz,.2F,0,0));
        var links=BirdBody.neck(body,0,8,0,.5F,-bl/2F+.5F,new BirdBody.Link(1,2,0));
        // The head is as wide as the body, so its sides would lie in the body's side planes and z-fight: the same box as BirdBody.skull
        // with its SIDES offset .12 (still 3 wide in texels).
        var head=links[0].addOrReplaceChild("head",CubeListBuilder.create().texOffs(14,0)
                .addBox(-1.5F,-2,-2,3,3,3,new CubeDeformation(HEAD_SIDE,0,0)),PartPose.ZERO);
        BirdBody.mandible(head,"bill_upper",true,26,0,0,-1,1,1,2,0,0,0);
        BirdBody.lids(head,36,0,1.5F+HEAD_SIDE+.09F,-.5F,-.5F,1);
        var wing=young?new BirdBody.Wing(2,2,1,1,1,1):new BirdBody.Wing(3,3,2,2,1,2);
        // The shoulders sit 1 further back along the body (the chick's 1 lower as well) so that the folded arm lies on the flank only,
        // under the head, and never cuts the painted eye.
        float wz=-bl/2F+1.5F,wy=-bh/2F+(young?1:0);
        BirdBody.wing(body,1,2.0F,wy,wz,wing,0,12,24,12,40,12);
        BirdBody.wing(body,-1,-2.0F,wy,wz,wing,12,12,32,12,48,12);
        int footH=young?1:2;
        for(int s=0;s<2;s++) {
            String n=s==0?"right":"left";
            int side=s==0?1:-1;
            var thigh=body.addOrReplaceChild("thigh_"+n,CubeListBuilder.create(),PartPose.offset(side*1F,.8F,0));
            var shank=thigh.addOrReplaceChild("shank_"+n,CubeListBuilder.create(),PartPose.ZERO);
            // The foot's sides are drawn in .02 so its outer side does not z-fight the body's side plane where its top is buried.
            shank.addOrReplaceChild("foot_"+n,CubeListBuilder.create().texOffs(s==0?40:44,16)
                    .addBox(-.5F,0,-.5F,1,footH,1,new CubeDeformation(-.02F,0,-.02F)),PartPose.ZERO);
        }
        return LayerDefinition.create(mesh,64,64);
    }

    @Override public void setupAnim(CanaryRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float fly=Mth.clamp(state.fly,0,1),perch=1-fly;
        float sing=Mth.clamp(state.sing,0,1)*perch,peck=Mth.clamp(state.peck,0,1)*perch;
        float beg=Mth.clamp(state.beg,0,1)*(young?1:0)*perch;
        float standPitch=standPitch(young),standY=standY(young);
        float breath=MobAnimations.breathe(t,.11F,own);
        // The hop: a young bird's walk position has vanilla's baby scale taken out first.
        float walk=BabyWalk.pos(state.walkAnimationPos,state.isBaby)/WALK_RATE;
        float moving=perch*Mth.clamp(state.walkAnimationSpeed/.35F,0,1);
        float hop=moving*Math.abs(Mth.sin(walk*Mth.PI));
        float cyc=(t/15F)%1F;
        // ---- body
        float pitch=standPitch;
        pitch=Mth.lerp(sing,pitch,-.52F);
        pitch=Mth.lerp(beg,pitch,-.50F);
        pitch+=.62F*peck;
        pitch=Mth.lerp(fly,pitch+.02F*breath,.04F);
        body.xRot=pitch;
        body.y=Mth.lerp(fly,standY+.45F*peck-.9F*hop,17F+1.2F*Mth.sin(cyc*Mth.TWO_PI));
        body.zRot=perch*.03F*Mth.sin(t*.031F+own);
        // ---- tail: a little under the body's line on a perch with a flick now and then; level in the air
        float flick=Math.max(0,Mth.sin(t*.083F+own*3F)-.88F)*5F*perch;
        float tailWorld=Mth.lerp(fly,-.10F+.30F*flick+.10F*sing-.10F*peck,.04F);
        tail.xRot=tailWorld-body.xRot;
        // ---- neck and head: level on a perch; thrown up to sing (the head bobs on the beat), dipped to peck, thrown up begging
        neck.xRot=0;
        float headWorld=-.61F*sing*.6F-.10F*sing*Mth.sin(cyc*Mth.TWO_PI*3F);
        headWorld+=.75F*peck;
        headWorld+=-.9F*beg-.15F*beg*Mth.sin(cyc*Mth.TWO_PI*3F);
        head.xRot=Mth.lerp(fly,headWorld,0)-body.xRot;
        float look=perch*BirdAnimations.headTurn(t*.013F+own,1);
        head.yRot=.45F*look*(1-sing);
        head.zRot=0;
        float note=sing>0?Mth.clamp(Mth.sin(cyc*Mth.TWO_PI*3F)*3F,0,1):0;
        upper.xRot=-.10F*note-.30F*beg;
        float blink=BirdAnimations.blink(t*.011F+own*1.9F);
        lidR.yScale=lidL.yScale=blink;
        lidR.zScale=lidL.zScale=blink>0?1:0;
        // ---- wings: folded on the flank; in the air fast beats
        var beat=BirdAnimations.flapGlide(cyc,.80F,4,1.1F,.8F,t,own);
        var hand=BirdAnimations.flapGlide(cyc-.03F,.80F,4,1.1F,.8F,t,own);
        float shrug=BirdAnimations.ruffle(t*.0061F+own*2.4F)*perch+.5F*sing*Math.max(0,Mth.sin(cyc*Mth.TWO_PI*3F));
        boolean air=fly>.5F;
        for(int s=0;s<2;s++) {
            int sd=s==0?1:-1;
            BirdAnimations.wing(wings[s],sd,FOLD,air?1:0,air?beat:BirdAnimations.Beat.HELD,air?hand:BirdAnimations.Beat.HELD,0,shrug);
        }
        // ---- legs: pegs counter-rotated to stand straight (a hop swings them a little); tucked back in flight
        for(int s=0;s<2;s++) {
            float swing=moving*.5F*Mth.sin(walk*Mth.TWO_PI+s*Mth.PI);
            thighs[s].xRot=Mth.lerp(fly,-body.xRot+swing,1.45F);
        }
    }
}
