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
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

/** SF2-58 (design 2.26, USER RULE 2026-10-26). THE FLAMINGO, the picked look D (sf2/look-flamingo-r2, head c680cae24: the r3 D head, the round-4
 *  pig-calibrated colour and the r5 fix pass), built on the woodpecker's {@link BirdBody} with the same part names and way of posing a wing,
 *  a head and a tail, and the few extra boxes the species needs (a three-link S neck, long jointed legs, a bill bent down in two boxes).
 *
 *  <p>Boxes: body (three slabs laid over one another), tail0 (one box), neck0..2, head (one skull box; the eye is one PAINTED texel each side),
 *  bill and bill_tip, two wings (wing>arm>hand>tip), two legs (thigh>shank>foot). The skins are typed: lesser, james and the grey chick.
 *
 *  <p>States (the render contract of {@link FlamingoRenderState}): STAND, WADE (the long stalk on the shared gait), FEED (the neck bent right
 *  down, the head upside down at the water, the bill sweeping, the bent tip working), REST (one leg up, the neck coiled, the head laid on the
 *  back), MARCH (the neck drawn up straight, the head flagging), the running take-off, and outstretched flight. A CHICK (precocial, grey) is the
 *  same body drawn at the baby scale with a bigger head, small wings and a bill hardly bent yet. */
public final class FlamingoModel extends EntityModel<FlamingoRenderState> {
    /** The wade: a long slow stalk, the foot brought well up and put down. */
    public static final Gait.Cycle WADE=new Gait.Cycle(Gait.Pattern.WALK,Gait.STALK_DUTY,14);
    static final float HIP_Y=1F,UPPER=5F,LOWER=6F,TOE=3F,CLEAR=4F,SOLE=1F,STAND_Y=11.4F,STAND_PITCH=-.12F;
    static final float[] LEG_X={1.5F,-1.5F},LEG_Z={.8F,.4F};
    static final BirdBody.Wing WING=new BirdBody.Wing(7,6,6,4,3,4);
    static final BirdBody.Fold FOLD=new BirdBody.Fold(Mth.HALF_PI,Mth.HALF_PI+.07F,.30F,.75F);
    static final float SWING=.95F,FOLD_AT=.5F;
    /** How far the outer half of the bill is bent DOWN off the pale base, hinged on the base's TOP front edge so the
     *  ridge of the bill runs on unbroken round the bend (r3 hung a black plank off the base's LOWER edge and it read as a
     *  stick detached from the face). The base is lifted a little off the head's pitch so it runs forward first. */
    static final float BEND=.70F,BILL_LIFT=-.12F;
    /** A chick's bill is nearly straight: the bend a fledgling has not grown yet. */
    static final float BEND_CHICK=.18F;
    public static final int TEX_W=128,TEX_H=64;
    static final BirdBody.Link[] LINKS={new BirdBody.Link(4,2,0),new BirdBody.Link(3,2,0),new BirdBody.Link(4,2,0)};
    /** Each link's lean off the vertical in the WORLD, toward the bill: STAND, TALL, FEED, TUCK, FLY. */
    static final float[][] POSE={{.70F,-.32F,.28F},{.12F,.04F,-.02F},{1.7F,2.5F,2.95F},{-.80F,-1.2F,-1.5F},{1.35F,1.5F,1.55F}};

    private final BirdBody.Link[] links;
    private final float[][] poses;
    private final Gait.Foot foot=new Gait.Foot();
    private final ModelPart body,head,billTip,tail;
    private final ModelPart[] neck;
    private final BirdBody.Feathers[] wings=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2],shanks=new ModelPart[2],feet=new ModelPart[2];

    public FlamingoModel(ModelPart root) {
        super(root);
        links=LINKS;
        poses=POSE;
        body=root.getChild("body");
        tail=body.getChild("tail0");
        neck=new ModelPart[links.length];
        var at=body;
        for(int i=0;i<links.length;i++) {neck[i]=at.getChild("neck"+i);at=neck[i];}
        head=neck[links.length-1].getChild("head");
        billTip=head.getChild("bill").getChild("bill_tip");
        for(int s=0;s<2;s++) {
            wings[s]=BirdBody.feathers(body,s==0?1:-1);
            thighs[s]=body.getChild(s==0?"thigh_right":"thigh_left");
            shanks[s]=thighs[s].getChild(s==0?"shank_right":"shank_left");
            feet[s]=shanks[s].getChild(s==0?"foot_right":"foot_left");
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE BODY: a narrow egg. A core that carries the back, a deep breast hung below and in front, a rump running on
        // behind to the tail -- laid OVER one another.
        var shape=BirdBody.slab(0,0,5,-3F,5,-4F,9);
        BirdBody.slab(shape,32,0,4,-2F,7,-6F,5);
        BirdBody.slab(shape,54,0,3,-3F,2,4F,4);
        var body=root.addOrReplaceChild("body",shape,PartPose.offsetAndRotation(0,STAND_Y,0,STAND_PITCH,0,0));
        // THE TAIL: one small box (a plane seen edge-on from the side is an antenna).
        body.addOrReplaceChild("tail0",CubeListBuilder.create().texOffs(70,18).addBox(-1.5F,-.5F,0,3,1,3),
                PartPose.offsetAndRotation(0,-1F,7F,.10F,0,0));
        var chain=LINKS;
        var links=BirdBody.neck(body,84,0,0,-2F,-5F,chain);
        var last=chain[chain.length-1];
        // THE HEAD: one skull box, 3 wide, 3 tall, 4 long. The eye is PAINTED on each side of it (the skin script): ONE
        // warm near-black texel, as vanilla's chicken and parrot paint theirs, with bare skin in front of it.
        var head=BirdBody.skull(links[links.length-1],96,0,-last.length(),0,0,3,3,4,1,1);
        // THE BILL (r5): a pale base running forward out of the face (2x2x4), and a short outer part (2x1x2, thinner, so the
        // bill tapers) hinged on the base's TOP front edge and bent sharply DOWN: the ridge runs on round the bend, and the
        // skin paints ONLY the tip's last unit and its end face black (r4's 2x1x3 tip was black for two units and read as the
        // biggest block on the head; the bend now sits two thirds along the bill, one pale unit before the black).
        var bill=head.addOrReplaceChild("bill",CubeListBuilder.create().texOffs(96,8).addBox(-1,-1,-4,2,2,4),
                PartPose.offsetAndRotation(0,-.5F,-3F,BILL_LIFT,0,0));
        bill.addOrReplaceChild("bill_tip",CubeListBuilder.create().texOffs(110,8).addBox(-1,0,-2,2,1,2),
                PartPose.offsetAndRotation(0,-1F,-4F,BEND,0,0));
        BirdBody.wing(body,1,3.05F,-2.3F,-3.5F,WING,0,20,0,27,0,33);
        BirdBody.wing(body,-1,-3.05F,-2.3F,-3.5F,WING,27,20,27,27,27,33);
        BirdBody.leg(body,1,LEG_X[0],HIP_Y,LEG_Z[0],UPPER,LOWER,TOE,2,.8F,false,0,40,10,40,16,40,26,40);
        BirdBody.leg(body,-1,LEG_X[1],HIP_Y,LEG_Z[1],UPPER,LOWER,TOE,2,.8F,false,32,40,42,40,48,40,58,40);
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    @Override public void setupAnim(FlamingoRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI,cyc=s.cycle;
        float chick=s.chick;
        float fly=s.fly,run=s.run*(1-fly),feed=s.feed,one=s.oneLeg,tuck=s.tuck,flag=s.flagging;
        float speed=Math.min(1,s.walkAnimationSpeed),pos=s.walkAnimationPos;
        float drive=Gait.settle(speed);
        float lift=Math.clamp((run-.55F)/.45F,0,1);
        float air=Math.max(fly,lift);
        float still=(1-air)*(1-drive)*(1-feed)*(1-one*.5F);
        float breath=MobAnimations.breathe(t,.055F,own);
        float turn=BirdAnimations.look(s.yRot,60);
        float sweep=Mth.sin(cyc*Mth.TWO_PI*2);

        // ---- THE BODY ----
        float sink=Gait.sink(WADE,pos,2,UPPER+LOWER)*drive*(1-air);
        body.y=STAND_Y+sink+2.4F*feed-2.5F*fly-3F*MobAnimations.ease(lift)-2.5F*Mth.sin(lift*Mth.PI)+.25F*breath;
        body.x=-1.2F*one;
        body.xRot=Mth.lerp(air,STAND_PITCH,.05F)+.28F*feed+.20F*run*(1-lift)+.03F*breath;
        body.zRot=Gait.roll(WADE,pos,2)*drive*.06F+still*.015F*BirdAnimations.shift(t,own);
        body.yRot=still*.03F*Mth.sin(t*.031F+own*1.7F);

        // ---- THE TAIL ----
        tail.xRot=.10F-.12F*air+.06F*Mth.sin(t*.06F+own)*still;
        tail.yRot=.05F*Mth.sin(t*.05F+own*1.3F)*still+.08F*flag*Math.max(0,sweep);

        // ---- THE NECK ---- every lean in the world, so the body's own pitch is taken out
        float stretch=Math.max(fly,s.run*.8F);
        float prev=body.xRot,column=0;
        for(int i=0;i<neck.length;i++) {
            float lean=Mth.lerp(flag,poses[0][i],poses[1][i]);
            lean=Mth.lerp(feed,lean,poses[2][i]);
            lean=Mth.lerp(tuck,lean,poses[3][i]);
            lean=Mth.lerp(stretch,lean,poses[4][i]);
            lean+=drive*BirdAnimations.bob(pos/WADE.stride()+i*.05F,.08F)*(1-flag)*(i>=neck.length-2?1:.4F);
            lean+=still*.025F*MobAnimations.breathe(MobAnimations.lag(t,3F*i),.055F,own);
            neck[i].xRot=lean-prev;
            prev=lean;column=lean;
            neck[i].yRot=still*.05F*Mth.sin(t*.037F+own+i*.7F)+feed*.20F*Mth.sin(cyc*Mth.TWO_PI*2+i*.6F)
                    +flag*.10F*Mth.sin(cyc*Mth.TWO_PI*2+i*.9F)+turn*.07F;
            neck[i].zRot=feed*.07F*Mth.sin(cyc*Mth.TWO_PI*2+i*1.1F);
            if(i>0) neck[i].y=-links[i-1].length()*(1-tuck*.45F);
        }

        // ---- THE HEAD ---- level in the world; inverted and sweeping to feed; flagging; laid on the back to rest
        float pitch=Mth.lerp(flag,.45F,.10F);
        pitch=Mth.lerp(tuck,pitch,.45F);
        pitch=Mth.lerp(stretch,pitch,.05F);
        float normal=pitch-column;
        float inverted=column-.45F;
        float curled=pitch+column;
        head.xRot=Mth.lerp(feed,Mth.lerp(tuck,normal,curled),inverted);
        head.zRot=Mth.PI*feed;
        head.yRot=feed*.85F*sweep+flag*.9F*Mth.sin(cyc*Mth.TWO_PI*2+own)+turn*.65F
                +still*(1-tuck)*BirdAnimations.headTurn(t*.0043F+own,.45F)+tuck*Mth.PI;
        head.xScale=head.yScale=head.zScale=1+.30F*chick;
        // the bent tip works a little as it sieves
        billTip.xRot=Mth.lerp(chick,BEND,BEND_CHICK)+.09F*feed*Mth.sin(t*.9F+own)+.03F*breath;

        // ---- THE WINGS ----
        // Keep the wings spread across the water-to-air handoff, including the legs' launch delay.
        float open=s.run>0?Mth.lerp(fly,MobAnimations.ease(Math.clamp(s.run*1.6F,0,1)),1F):fly;
        float ph=s.beat;
        BirdAnimations.Beat armBeat,handBeat;
        if(fly>0) {
            armBeat=BirdAnimations.flapGlide(ph,.8F,3,SWING,FOLD_AT,t,own);
            handBeat=BirdAnimations.flapGlide(ph-.035F,.8F,3,SWING,FOLD_AT,t,own);
            if(s.run>0) {
                armBeat=BirdAnimations.mix(BirdAnimations.beat(ph,SWING,FOLD_AT),armBeat,fly);
                handBeat=BirdAnimations.mix(BirdAnimations.beat(ph-.06F,SWING,FOLD_AT),handBeat,fly);
            }
        } else {
            armBeat=BirdAnimations.beat(ph,SWING,FOLD_AT);
            handBeat=BirdAnimations.beat(ph-.06F,SWING,FOLD_AT);
        }
        float settle=still*BirdAnimations.ruffle(t*.0037F+own*2.2F);
        // The folded arm rests outside the flank. As it opens, ease its hinge
        // just inside the trunk (half-width 2.5) as the wrist swings out.
        float wingScale=1-.5F*chick;
        float shoulder=2.45F+.5F*wingScale*(1-MobAnimations.ease(2*open));
        for(int s2=0;s2<2;s2++) {
            int side=s2==0?1:-1;
            BirdAnimations.wing(wings[s2],side,FOLD,open,armBeat,handBeat,0,settle+.3F*flag*Math.max(0,sweep));
            wings[s2].root().xScale=wings[s2].root().yScale=wings[s2].root().zScale=wingScale;
            if(open>0)wings[s2].root().x=side*shoulder;
        }

        // ---- THE LEGS ----
        float trail=Math.clamp(fly+MobAnimations.ease(Math.clamp(lift*1.5F-.3F,0,1)),0,1);
        for(int s2=0;s2<2;s2++) {
            float side=s2==0?1:-1;
            float stand=Gait.toGround(body.y,LEG_X[s2],HIP_Y,LEG_Z[s2],body.xRot,body.zRot,SOLE);
            Gait.path(foot,WADE.phase(pos,s2,2),WADE.duty(),WADE.reach()*drive,stand,CLEAR*drive);
            Gait.intoBody(foot,body.xRot);
            Gait.solve(foot,UPPER,LOWER,false);
            float up=one*(s2==0?1F:0F);
            thighs[s2].xRot=Mth.lerp(up,Mth.lerp(trail,foot.upper,1.45F-body.xRot),-.6F);
            thighs[s2].yRot=side*(.03F+.06F*foot.clearance/CLEAR);
            thighs[s2].zRot=side*(s2==0?-.05F:.06F)+side*up*.15F+Gait.againstRoll(body.zRot,HIP_Y,UPPER+LOWER)
                    -(s2==1?.11F*one:0F);
            shanks[s2].xRot=Mth.lerp(up,Mth.lerp(trail,foot.lower,.05F),2.9F);
            feet[s2].xRot=Mth.lerp(up,Mth.lerp(trail,foot.ankle-body.xRot-foot.clearance*.10F,1.2F),-1.1F);
            feet[s2].yRot=side*(s2==0?.10F:-.13F);
            float shift=still*.04F*BirdAnimations.shift(t+s2*47,own+s2*2.4F);
            thighs[s2].xRot+=shift;shanks[s2].xRot-=shift*1.4F;
        }
    }
}
