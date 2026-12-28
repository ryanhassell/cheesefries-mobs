package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.BirdBody;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.fauna.PerchBird;

public final class HuntingOwlModel extends EntityModel<HuntingOwlModel.State> {
    public static final class State extends LivingEntityRenderState {
        public float fly,launch,land,individual,progress;
        public float listening,heardYaw;
        public float treat,rest;
        public boolean carried;
        public PerchBird.Act act=PerchBird.Act.NONE;
    }

    private final boolean snowy;
    private final BirdBody.Fold fold;
    private final ModelPart body,head,tail;
    private final BirdBody.Feathers[] wings=new BirdBody.Feathers[2];
    private final ModelPart[] legs=new ModelPart[2],feet=new ModelPart[2];

    public HuntingOwlModel(ModelPart root,boolean snowy) {
        super(root);
        this.snowy=snowy;
        fold=new BirdBody.Fold(1.51844F,snowy?1.71042F:Mth.HALF_PI,.20944F,1,1,.76F);
        body=root.getChild("body");
        head=body.getChild("head");
        tail=body.getChild("tail");
        for(int i=0;i<2;i++) {
            String side=i==0?"right":"left";
            wings[i]=BirdBody.feathers(body,i==0?1:-1);
            legs[i]=body.getChild("leg_"+side);
            feet[i]=legs[i].getChild("foot_"+side);
        }
    }

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition barn() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-2.5F,-2.96F,-3.48F,5F,6F,7F,new CubeDeformation(0.04F)),PartPose.offsetAndRotation(0F,18.6F,0F,-0.314159F,0F,0F));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(24,0).addBox(-3.5F,-4.32F,-2.95F,7F,5F,6F,new CubeDeformation(0.025F)),PartPose.offsetAndRotation(0F,-1.9F,-1.7F,0.314159F,0F,0F));
        head.addOrReplaceChild("bill",CubeListBuilder.create()
                .texOffs(42,25).addBox(-0.5F,-0.85F,-0.9F,1F,2F,1F,new CubeDeformation(0.02F)),PartPose.offsetAndRotation(0F,-1.56F,-2.76F,-0.261799F,0F,0F));
        body.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(44,13).addBox(-2F,-0.54F,-0.35F,4F,1F,5F),PartPose.offsetAndRotation(0F,0.08F,2.4F,-0.174533F,0F,0F));
        var wing_right=body.addOrReplaceChild("wing_right",CubeListBuilder.create(),PartPose.offset(2.93F,-2.1F,-2.65F));
        var arm_right=wing_right.addOrReplaceChild("arm_right",CubeListBuilder.create()
                .texOffs(0,13).addBox(0F,-0.5F,0F,5F,1F,6F,new CubeDeformation(0.12F)),PartPose.offsetAndRotation(0F,0F,0F,0F,0F,1.51844F));
        var hand_right=arm_right.addOrReplaceChild("hand_right",CubeListBuilder.create()
                .texOffs(0,20).addBox(0F,-0.5F,0.11F,6F,1F,4F),PartPose.offsetAndRotation(5F,0.76F,-0.35F,0F,-1.5708F,0F));
        hand_right.addOrReplaceChild("tip_right",CubeListBuilder.create()
                .texOffs(40,20).addBox(0F,0F,0.11F,3F,0F,4F),PartPose.offsetAndRotation(6F,0F,0F,0F,0F,0.20944F));
        var leg_right=body.addOrReplaceChild("leg_right",CubeListBuilder.create()
                .texOffs(34,25).addBox(-0.5F,-0.9F,-0.5F,1F,3F,1F,new CubeDeformation(0.14F)),PartPose.offsetAndRotation(1.27F,2.16F,1.15F,0.314159F,0F,0F));
        leg_right.addOrReplaceChild("foot_right",CubeListBuilder.create()
                .texOffs(14,25).addBox(-1F,-0.01F,-2.23F,2F,1F,3F),PartPose.offset(0F,2F,0F));
        var wing_left=body.addOrReplaceChild("wing_left",CubeListBuilder.create(),PartPose.offset(-2.93F,-2.1F,-2.65F));
        var arm_left=wing_left.addOrReplaceChild("arm_left",CubeListBuilder.create()
                .texOffs(22,13).addBox(-5F,-0.5F,0F,5F,1F,6F,new CubeDeformation(0.12F)),PartPose.offsetAndRotation(0F,0F,0F,0F,0F,-1.51844F));
        var hand_left=arm_left.addOrReplaceChild("hand_left",CubeListBuilder.create()
                .texOffs(20,20).addBox(-6F,-0.5F,0.11F,6F,1F,4F),PartPose.offsetAndRotation(-5F,0.76F,-0.35F,0F,1.5708F,0F));
        hand_left.addOrReplaceChild("tip_left",CubeListBuilder.create()
                .texOffs(0,25).addBox(-3F,0F,0.11F,3F,0F,4F),PartPose.offsetAndRotation(-6F,0F,0F,0F,0F,-0.20944F));
        var leg_left=body.addOrReplaceChild("leg_left",CubeListBuilder.create()
                .texOffs(38,25).addBox(-0.5F,-0.9F,-0.5F,1F,3F,1F,new CubeDeformation(0.14F)),PartPose.offsetAndRotation(-1.27F,2.16F,1.15F,0.314159F,0F,0F));
        leg_left.addOrReplaceChild("foot_left",CubeListBuilder.create()
                .texOffs(24,25).addBox(-1F,-0.01F,-2.23F,2F,1F,3F),PartPose.offset(0F,2F,0F));
        return LayerDefinition.create(mesh,64,64);
    }

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition snowy() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-2.5F,-2.96F,-3.48F,5F,6F,7F,new CubeDeformation(0.32F)),PartPose.offsetAndRotation(0F,18.6F,0F,-0.314159F,0F,0F));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(24,0).addBox(-3.5F,-4.32F,-2.95F,7F,5F,6F,new CubeDeformation(0.18F)),PartPose.offsetAndRotation(0F,-1.9F,-1.7F,0.314159F,0F,0F));
        head.addOrReplaceChild("bill",CubeListBuilder.create()
                .texOffs(42,25).addBox(-0.5F,-0.85F,-0.9F,1F,2F,1F,new CubeDeformation(0.02F)),PartPose.offsetAndRotation(0F,-1.56F,-2.76F,-0.261799F,0F,0F));
        body.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(44,13).addBox(-2F,-0.54F,-0.35F,4F,1F,5F),PartPose.offsetAndRotation(0F,0.08F,2.4F,-0.174533F,0F,0F));
        var wing_right=body.addOrReplaceChild("wing_right",CubeListBuilder.create(),PartPose.offset(3.14F,-2.1F,-2.65F));
        var arm_right=wing_right.addOrReplaceChild("arm_right",CubeListBuilder.create()
                .texOffs(0,13).addBox(0F,-0.5F,0F,5F,1F,6F,new CubeDeformation(0.12F)),PartPose.offsetAndRotation(0F,0F,0F,0F,0F,1.51844F));
        var hand_right=arm_right.addOrReplaceChild("hand_right",CubeListBuilder.create()
                .texOffs(0,20).addBox(0F,-0.5F,0.11F,6F,1F,4F),PartPose.offsetAndRotation(5F,0.76F,0F,0F,-1.71042F,0F));
        hand_right.addOrReplaceChild("tip_right",CubeListBuilder.create()
                .texOffs(40,20).addBox(0F,0F,0.11F,3F,0F,4F),PartPose.offsetAndRotation(6F,0F,0F,0F,0F,0.20944F));
        var leg_right=body.addOrReplaceChild("leg_right",CubeListBuilder.create()
                .texOffs(34,25).addBox(-0.5F,-0.9F,-0.5F,1F,3F,1F,new CubeDeformation(0.42F)),PartPose.offsetAndRotation(1.27F,2.16F,1.15F,0.314159F,0F,0F));
        leg_right.addOrReplaceChild("foot_right",CubeListBuilder.create()
                .texOffs(14,25).addBox(-1F,-0.01F,-2.23F,2F,1F,3F),PartPose.offset(0F,2F,0F));
        var wing_left=body.addOrReplaceChild("wing_left",CubeListBuilder.create(),PartPose.offset(-3.14F,-2.1F,-2.65F));
        var arm_left=wing_left.addOrReplaceChild("arm_left",CubeListBuilder.create()
                .texOffs(22,13).addBox(-5F,-0.5F,0F,5F,1F,6F,new CubeDeformation(0.12F)),PartPose.offsetAndRotation(0F,0F,0F,0F,0F,-1.51844F));
        var hand_left=arm_left.addOrReplaceChild("hand_left",CubeListBuilder.create()
                .texOffs(20,20).addBox(-6F,-0.5F,0.11F,6F,1F,4F),PartPose.offsetAndRotation(-5F,0.76F,0F,0F,1.71042F,0F));
        hand_left.addOrReplaceChild("tip_left",CubeListBuilder.create()
                .texOffs(0,25).addBox(-3F,0F,0.11F,3F,0F,4F),PartPose.offsetAndRotation(-6F,0F,0F,0F,0F,-0.20944F));
        var leg_left=body.addOrReplaceChild("leg_left",CubeListBuilder.create()
                .texOffs(38,25).addBox(-0.5F,-0.9F,-0.5F,1F,3F,1F,new CubeDeformation(0.42F)),PartPose.offsetAndRotation(-1.27F,2.16F,1.15F,0.314159F,0F,0F));
        leg_left.addOrReplaceChild("foot_left",CubeListBuilder.create()
                .texOffs(24,25).addBox(-1F,-0.01F,-2.23F,2F,1F,3F),PartPose.offset(0F,2F,0F));
        return LayerDefinition.create(mesh,64,64);
    }


    @Override public void setupAnim(State s) {
        super.setupAnim(s);
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float fly=s.fly,perch=1-fly;
        float wave=Mth.sin(Mth.PI*s.progress)*perch;
        float preen=s.act==PerchBird.Act.PREEN?wave*wave:0;
        float bob=s.act==PerchBird.Act.BOB?wave:0;
        float stretch=s.act==PerchBird.Act.STRETCH?wave:0;
        float turn=BirdAnimations.headTurn(t*(snowy?.0036F:.0051F)+s.individual,1.1F);
        float crouch=s.launch>0&&s.launch<1?BirdAnimations.takeOff(s.launch)[0]:0;
        float cup=BirdAnimations.flare(s.land)[0]*fly;
        float cycle=t*(snowy?.034F:.052F)+s.individual;
        float share=snowy?.60F:.81F;
        float sweep=snowy?1.5F:1.79F;
        var arm=BirdAnimations.flapGlide(cycle,share,2,sweep,.58F,t,own);
        var wrist=BirdAnimations.flapGlide(cycle-(snowy?.035F:.052F),share,2,sweep,.58F,t,own);
        // Reach over the back for the first stroke and open the primaries before touchdown.
        if(s.launch>0&&s.launch<1) {
            // The first power stroke belongs to the jump, even for a short hop during the glide phase.
            float first=Math.clamp((s.launch-.41F)/.55F,0,1)*.66F;
            float join=MobAnimations.ease((s.launch-.78F)/.22F);
            arm=BirdAnimations.mix(BirdAnimations.beat(first,1.74F,.46F),arm,join);
            wrist=BirdAnimations.mix(BirdAnimations.beat(first-.09F,1.74F,.46F),wrist,join);
        }
        var brake=new BirdAnimations.Beat(-.37F,.06F,.18F,1,.04F,0);
        arm=BirdAnimations.mix(arm,brake,cup);
        wrist=BirdAnimations.mix(wrist,brake,cup);
        float lift=fly*arm.elevation();
        body.y+=crouch*.74F+preen*.28F-2.4F*fly-.53F*lift;
        body.xRot=Mth.lerp(fly,-.31416F,.07F)+.11F*crouch-.29F*cup-.038F*lift;
        head.y+=fly*1.1F+.28F*lift+.57F*bob+.085F*perch*Mth.sin(t*.086F+own);
        head.z-=1.45F*fly+.32F*bob;
        head.xRot=-body.xRot+.12F*fly+.14F*bob+preen*(.51F+.15F*Mth.sin(t*.85F));
        head.yRot=Mth.lerp(preen,BirdAnimations.look(s.yRot,75)*.65F+turn*perch,1.63F);
        head.zRot=perch*turn*(snowy?.08F:.22F)+bob*(snowy?-.18F:.33F);
        if(!snowy&&s.listening>0&&!s.isBaby&&fly==0&&s.launch==0&&s.land==0
                &&s.act==PerchBird.Act.NONE&&s.walkAnimationSpeed<.02F) {
            // Raise the facial disc clear of the shoulder and cant it toward the last sound.
            float focus=MobAnimations.ease(s.listening);
            head.y-=.35F*focus;
            head.yRot=Mth.lerp(focus,head.yRot,BirdAnimations.look(s.heardYaw,98));
            head.xRot+=.13F*focus;
            head.zRot=Mth.lerp(focus,head.zRot,Math.copySign(.4F,s.heardYaw));
        }
        tail.xRot=-.175F*perch-.48F*cup+.08F*lift;
        tail.xScale=1+.25F*fly+.31F*cup;
        float walk=Math.clamp(s.walkAnimationSpeed*2,0,1)*perch;
        for(int i=0;i<2;i++) {
            int side=i==0?1:-1;
            var wing=wings[i];
            float open=Math.max(fly,Math.max(.59F*crouch,.37F*stretch));
            BirdAnimations.wing(wing,side,fold,open,arm,wrist,cup,i==0?preen:0);
            if(!snowy)wing.hand().z=-.35F*(1-open);
            float stride=walk*Mth.sin(s.walkAnimationPos*1.6F)*side;
            float trail=fly*(1-cup);
            legs[i].xRot=Mth.lerp(trail,-body.xRot+.51F*stride-.58F*cup,1.065F);
            legs[i].yScale=1-.36F*crouch-.14F*preen-.28F*Math.max(0,stride);
            feet[i].xRot=Mth.lerp(trail,.58F*cup-.51F*stride,1.73F);
        }
        if((s.treat>0||s.rest>0)&&fly==0&&s.launch==0&&s.land==0&&s.walkAnimationSpeed<.03F
                &&s.act==PerchBird.Act.NONE)companion(s,t,own);
        if(s.carried) {
            float glance=Mth.sin(t*.045F+own)*.24F;
            head.yRot=glance;
            head.zRot=.075F*Mth.sin(t*.069F+own);
        }
    }

    private static float pulse(float phase,float centre,float width) {
        return MobAnimations.ease(1-Math.abs(phase-centre)/width);
    }

    /** Settle down over the feet and nod off against one shoulder. An offered morsel
     * brings the head upright, then a dip, a smaller second bite, and a gulp. */
    private void companion(State s,float t,float own) {
        float p=s.treat,side=s.individual<.5F?1:-1;
        float eating=MobAnimations.ease(p/.13F)*MobAnimations.ease((1-p)/.19F);
        float tuck=s.rest*(1-eating);
        float breath=Mth.sin(t*.095F+own);
        float dip=pulse(p,.27F,.14F)+.65F*pulse(p,.48F,.10F);
        float gulp=pulse(p,.66F,.16F);
        float fluff=pulse(p,.81F,.17F);
        float settle=s.rest*(.92F+.07F*breath)+.27F*dip;
        body.y+=settle;
        head.y+=.36F*tuck+.37F*dip-.37F*gulp;
        head.z-=.43F*dip;
        head.yRot=Mth.lerp(tuck,head.yRot,side*(snowy?.68F:1.06F));
        head.yRot=Mth.lerp(eating,head.yRot,BirdAnimations.look(s.yRot,45)*.6F);
        head.xRot+=tuck*(.27F+.035F*breath)+.48F*dip-.38F*gulp;
        head.zRot=Mth.lerp(tuck,head.zRot*(1-eating),side*.23F)
                +side*(snowy?.22F:.46F)*(pulse(p,.14F,.14F)-.65F*fluff);
        tail.yRot+=side*fluff*.31F;
        for(int i=0;i<2;i++) {
            // Translate the hip up in body space so the talons stay planted throughout.
            legs[i].y-=Mth.cos(body.xRot)*settle;
            legs[i].z+=Mth.sin(body.xRot)*settle;
            wings[i].root().y-=.47F*settle;
            wings[i].arm().zRot+=(i==0?-1:1)*((snowy?.34F:.20F)*fluff+.07F*s.rest);
        }
    }
}
