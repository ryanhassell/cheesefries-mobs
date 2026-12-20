package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.BirdBody;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;

/** SF2-52 (design 2.9, USER RULE 2026-10-26). THE KINGFISHER, picked look B, built ON the woodpecker: the same part layout and
 *  names ({@code body}, {@code tail0..}, {@code neck0}, {@code head}, {@code bill_upper}/{@code bill_lower}, {@code lid_*},
 *  {@code wing_*>arm_*>hand_*>tip_*}, {@code thigh_*>foot_*}), the same way of posing a wing, a head and a tail; the
 *  woodpecker's {@code grub} becomes the minnow {@code fish}. What changes is what the bird is: a BIG HEAD on a plump little
 *  body, a long black DAGGER of a bill (the female's lower mandible orange), a stub of a tail and legs you hardly see.
 *
 *  Few shapes, vanilla-like: body (core and breast), two tail planes, one neck link, the head, the two mandibles, two lids, two
 *  wings of arm, hand and cut tip, two legs of thigh and foot, and the fish prop (not part of the bird: shown only while it
 *  carries one). Eyes are painted flush on the skull; the lids are flat planes that scale in to blink.
 *
 *  Poses blended from the contract: PERCH (tipped up, the head bobbing and the tail pumping with it, a slow look either side),
 *  BEAT (the fish beaten on the limb: a wind-up and a strike), FLY (fast, low, level, the legs tucked), HOVER (steep, the bill
 *  straight down, the tail fanned up, the wings a blur) and PLUNGE (the wings put away, the body falling bill first). */
public final class KingfisherModel extends EntityModel<KingfisherRenderState> {
    public static final int TEX_W=64,TEX_H=64;
    static final BirdBody.Link[] NECK_LINKS={new BirdBody.Link(1,3,0)};
    public static final int NECK=1,TAIL=2;
    /** Perched: tipped up, the feet under it. */
    static final float PERCH_PITCH=-.55F,PERCH_Y=20.6F;
    /** Flying: level, low. Hovering: steep. Diving: bill first. */
    static final float FLY_PITCH=.04F,FLY_Y=16F,HOVER_PITCH=-.85F,HOVER_Y=15F,DIVE_PITCH=1.30F;
    /** A short, broad, rounded wing. */
    static final BirdBody.Wing WING=new BirdBody.Wing(3,3,4,2,2,2);
    static final BirdBody.Fold FOLD=new BirdBody.Fold(Mth.HALF_PI,Mth.HALF_PI+.08F,.30F,.6F,.5F);
    static final float HIP_Y=.8F,LEG_X=1.3F;

    private final ModelPart body,head,billUpper,billLower,fish,lidRight,lidLeft;
    private final ModelPart[] neck=new ModelPart[NECK],tail=new ModelPart[TAIL];
    private final BirdBody.Feathers[] wings=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2],feet=new ModelPart[2];

    public KingfisherModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        for(int i=0;i<TAIL;i++) tail[i]=body.getChild("tail"+i);
        var at=body;
        for(int i=0;i<NECK;i++) {neck[i]=at.getChild("neck"+i);at=neck[i];}
        head=neck[NECK-1].getChild("head");
        billUpper=head.getChild("bill_upper");
        billLower=head.getChild("bill_lower");
        fish=billUpper.getChild("fish");
        lidRight=head.getChild("lid_right");
        lidLeft=head.getChild("lid_left");
        for(int s=0;s<2;s++) {
            wings[s]=BirdBody.feathers(body,s==0?1:-1);
            thighs[s]=body.getChild(s==0?"thigh_right":"thigh_left");
            feet[s]=thighs[s].getChild(s==0?"foot_right":"foot_left");
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE BODY: a core that carries the back line, a breast hung under and in front of it.
        var shape=BirdBody.slab(0,0,4,-2,3,-3,5);
        BirdBody.slab(shape,22,0,3,-1,3,-3.5F,3);
        var body=root.addOrReplaceChild("body",shape,PartPose.offset(0,PERCH_Y,0));
        // THE TAIL: a stub, two planes off the rump.
        BirdBody.tail(body,48,0,0,-.2F,1.6F,TAIL,3,3,.12F);
        var links=BirdBody.neck(body,0,12,0,-1,-2F,NECK_LINKS);
        // THE BIG HEAD, and the DAGGER: an upper bill of four and a lower of three.
        var head=BirdBody.skull(links[NECK-1],12,12,-1,0,0,4,4,3,0,1);
        var upper=BirdBody.mandible(head,"bill_upper",true,26,12,-1,-3,1,1,1,1,1,3);
        BirdBody.mandible(head,"bill_lower",false,36,12,-1,-3,1,1,1,1,1,2);
        // THE MINNOW, crosswise at the bill tip when there is one (a prop, not a part of the bird).
        upper.addOrReplaceChild("fish",CubeListBuilder.create().texOffs(44,24).addBox(-2,-1,-.5F,4,2,1),
                PartPose.offsetAndRotation(0,.5F,-3.5F,0,.5F,0));
        BirdBody.lids(head,56,24,2F,-1.5F,-1.5F,1);
        BirdBody.wing(body,1,2.55F,-1.6F,-2.2F,WING,0,20,16,20,32,20);
        BirdBody.wing(body,-1,-2.55F,-1.6F,-2.2F,WING,0,24,16,24,32,24);
        // THE LEGS, tiny: a thigh and a flat foot, toes forward.
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            int u=s==0?0:20;
            var thigh=body.addOrReplaceChild(s==0?"thigh_right":"thigh_left",
                    CubeListBuilder.create().texOffs(u,30).addBox(-.5F,0,-.5F,1,1,1),
                    PartPose.offsetAndRotation(side*LEG_X,HIP_Y,.6F,0,0,side>0?-.05F:.06F));
            thigh.addOrReplaceChild(s==0?"foot_right":"foot_left",
                    CubeListBuilder.create().texOffs(u+4,30).addBox(-.5F,0,-1.5F,1,1,2),PartPose.offset(0,1,0));
        }
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    private static float smooth(float x,float a,float b) {
        float k=Math.clamp((x-a)/(b-a),0F,1F);
        return k*k*(3-2*k);
    }
    /** 0 outside a..d, up over a..b, held to c, down over c..d. */
    private static float bump(float x,float a,float b,float c,float d) {return smooth(x,a,b)*(1-smooth(x,c,d));}

    @Override public void setupAnim(KingfisherRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float hover=Math.clamp(state.hover,0,1),dive=MobAnimations.ease(Math.clamp(state.plunge*5F,0,1));
        float fly=Math.max(Math.clamp(state.fly,0,1),Math.max(hover,dive));
        float perch=1-fly;
        float chick=state.chick,beg=Math.clamp(state.beg,0,1)*chick;
        float sit=Math.clamp(state.crouch,0,1)*perch;
        float breath=MobAnimations.breathe(t,.11F,own);
        float carry=Math.clamp(state.carry,0,1);
        float bob=carry>0?0:Math.clamp(state.bob,0,1);
        float dip=bob>0?Math.max(0,Mth.sin(bob*4*Mth.PI)):0;
        float swing=Math.clamp(state.swing,0,1);
        float wind=state.beating*bump(swing,0F,.22F,.34F,.50F),strike=state.beating*bump(swing,.46F,.58F,.66F,.86F);
        float launching=state.launch>0&&state.launch<1?1:0;
        float[] off=BirdAnimations.takeOff(state.launch);
        float crouch=off[0]*launching,spring=off[1]*launching;
        float[] flare=BirdAnimations.flare(state.land);
        float cup=flare[0]*(state.land>0?1:0),brake=flare[1]*(state.land>0?1:0);
        // Keep a full bill closed and aim each blow at the perch, independent of idle calls and glances.
        float pr=state.preen>=0&&carry==0?1:0;
        float[] preen=pr>0?BirdAnimations.preen(state.preen):new float[3];
        float still=perch*(1-pr)*(1-carry);

        // ---- THE BODY: perched, hovering, flying or falling, blended ----
        float airPitch=Mth.lerp(dive,Mth.lerp(hover,FLY_PITCH,HOVER_PITCH),DIVE_PITCH)-.35F*brake;
        float airY=Mth.lerp(hover,FLY_Y,HOVER_Y)-1.2F*spring-2.0F*dive;
        body.xRot=perch*(PERCH_PITCH+.02F*breath+.12F*dip+.10F*strike-.08F*wind+.10F*pr*preen[0])+fly*airPitch;
        body.y=perch*(PERCH_Y+.8F*crouch+1.8F*sit-2.5F*spring)+fly*airY;
        body.yRot=perch*(-.10F*strike+.12F*wind);
        body.zRot=perch*(.03F*Mth.sin(t*.031F+own)+.012F*BirdAnimations.shift(t,own));

        // ---- THE TAIL: pumped with the bob and the blow, fanned up to hover, closed to dive ----
        float fan=Math.clamp(hover*.9F+state.land*.8F+perch*.1F,0,1)*(1-dive);
        for(int i=0;i<TAIL;i++) {
            float side=i==0?-1:1;
            tail[i].xRot=perch*(.12F+.45F*dip+.5F*strike+.03F*breath)
                    +fly*(1-dive)*Mth.lerp(hover,.08F+.05F*Mth.sin(t*.5F+i),.9F);
            tail[i].yRot=side*(.05F+fan*.30F);
            tail[i].zRot=side*.04F;
        }

        // ---- THE NECK AND THE HEAD, as leans in the world ----
        float line=Mth.HALF_PI+body.xRot;
        float lean=perch*(.30F+.25F*dip-.8F*beg-.30F*pr*preen[0])+fly*(line+.10F);
        lean=Mth.lerp(beg,lean,0);
        float jerk=still*BirdAnimations.headTurn(t*.013F+own,1);
        float look=BirdAnimations.look(state.yRot,70)*(1-carry*perch);
        neck[0].xRot=lean-body.xRot+still*.02F*Mth.sin(t*.06F+own);
        neck[0].yRot=perch*(.30F*jerk+pr*preen[1]*.3F+.35F*wind-.30F*strike)+look*.2F;
        float airHead=Mth.lerp(dive,Mth.lerp(hover,body.xRot,.95F),1.38F);
        // At full extension the lower corner of the angled fish meets the top of the perch.
        float pitchWorld=perch*(.16F+.04F*Mth.sin(t*.06F+own)*(1-strike)+.55F*dip-.35F*wind+.65F*strike+.6F*pr*preen[0]
                -beg*(1.0F+.25F*Math.abs(Mth.sin(t*.9F))))+fly*airHead;
        head.xRot=pitchWorld-lean;
        head.yRot=perch*(.40F*jerk+pr*preen[1]*1.0F+.35F*wind-.30F*strike)+look*.6F;
        head.zRot=perch*(pr*preen[1]*.3F-.15F*strike)+still*.10F*ModelShapes.jitter(Mth.floor(t/11F+own*5),9);
        float call=Math.clamp(Mth.sin(t*.07F+own*3)*4-3,0,1)*still;
        billUpper.xRot=-.05F*call-.15F*beg;
        billLower.xRot=.20F*call+.40F*beg*(.6F+.4F*Mth.sin(t*1.3F))+pr*preen[2]*.2F;
        float blink=BirdAnimations.blink(t*.011F+own*1.9F);
        lidRight.yScale=lidLeft.yScale=blink;
        lidRight.zScale=lidLeft.zScale=blink>0?1:0;
        head.xScale=head.yScale=head.zScale=1+.35F*chick;
        fish.xScale=fish.yScale=fish.zScale=Math.max(carry,.0001F);
        fish.visible=carry>0;
        fish.zRot=.12F*Mth.sin(t*.9F)*fly;

        // ---- THE WINGS: put away on the flank, a blur to hover, short quick strokes to fly, swept back to dive ----
        float open=Math.clamp(fly*(1-.92F*dive)+crouch*.3F+spring*.6F,0,1);
        float rate=Mth.lerp(hover,.42F,.55F);
        float cycle=launching>0?Math.max(0F,state.launch-.34F)*2.4F:t*rate+own;
        float swingAmp=launching>0?.9F:Mth.lerp(hover,.95F,1.0F);
        var beat=BirdAnimations.beat(cycle,swingAmp,.85F);
        var handBeat=BirdAnimations.beat(cycle-.06F,swingAmp,.85F);
        float settle=still*BirdAnimations.ruffle(t*.0061F+own*2.4F);
        for(int s=0;s<2;s++) {
            int side=s==0?1:-1;
            BirdAnimations.wing(wings[s],side,FOLD,open,beat,handBeat,cup,
                    settle+.3F*pr*preen[0]*(preen[1]*side>0?1:0));
            wings[s].root().xScale=wings[s].root().yScale=wings[s].root().zScale=1-.55F*chick;
        }

        // ---- THE FEET: standing, hopping, tucked up in the air ----
        float hop=Mth.sin(state.walkAnimationPos*.6662F)*Math.clamp(state.walkAnimationSpeed*2,0,1);
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            thighs[s].xRot=perch*(-PERCH_PITCH*.85F+side*hop*.5F)+fly*1.35F-.35F*crouch;
            thighs[s].zRot=side*-.06F;
            feet[s].xRot=perch*.10F+fly*.90F+.4F*cup;
            thighs[s].xScale=thighs[s].yScale=thighs[s].zScale=sit>.5F?0:1;
        }
    }
}
