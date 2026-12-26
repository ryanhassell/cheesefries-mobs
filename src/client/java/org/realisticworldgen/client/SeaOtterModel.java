package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;
import org.realisticworldgen.fabric.SeaOtter.Look;

/** A compact sea otter. Model space points down the belly, so a roll lifts both paws together. */
public final class SeaOtterModel extends EntityModel<SeaOtterRenderState> {
    public static final Gait.Cycle BOUND=new Gait.Cycle(Gait.Pattern.BOUND,Gait.BOUND_DUTY,10),
            SHAMBLE=new Gait.Cycle(Gait.Pattern.WALK,.66F,6);
    private final ModelPart body,hips,head,muzzle,tail,tip,stone,wrap,held,clam,urchin,crab;
    private final ModelPart[] frond=new ModelPart[2],limbs=new ModelPart[4],feet=new ModelPart[4];
    private final Gait.Foot step=new Gait.Foot();

    public SeaOtterModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        hips=body.getChild("hips");
        head=body.getChild("head");
        muzzle=head.getChild("muzzle");
        tail=hips.getChild("tail");
        tip=tail.getChild("tip");
        for(int i=0;i<4;i++) {
            String side=i%2==0?"_l":"_r";
            limbs[i]=(i<2?body:hips).getChild((i<2?"arm":"leg")+side);
            feet[i]=limbs[i].getChild((i<2?"paw":"web")+side);
        }
        stone=body.getChild("stone");
        wrap=body.getChild("wrap");
        frond[0]=wrap.getChild("frond0");
        frond[1]=frond[0].getChild("frond1");
        held=body.getChild("held");
        clam=held.getChild("clam");
        urchin=held.getChild("urchin");
        crab=held.getChild("crab");
    }

    public static LayerDefinition createPupLayer() {return createBodyLayer();}
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0)
                .addBox(-4F,-3.5F,-8F,8,7,10),PartPose.offset(0F,18F,0F));
        var hips=body.addOrReplaceChild("hips",CubeListBuilder.create().texOffs(36,0)
                .addBox(-3.5F,-3F,0F,7,6,9),PartPose.offset(0F,0F,0F));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(68,0)
                .addBox(-4.5F,-4.7F,-6.75F,9,7,7),PartPose.offset(0F,-1F,-6.4F));
        var muzzle=head.addOrReplaceChild("muzzle",CubeListBuilder.create().texOffs(88,17)
                .addBox(-2.5F,-1.6F,-3.45F,5,3,3),PartPose.offset(0F,0F,-5.1F));
        var ear_l=head.addOrReplaceChild("ear_l",CubeListBuilder.create().texOffs(24,25)
                .addBox(-1.05F,-1.4F,-1F,1,2,2),PartPose.offset(-4F,-2F,-2.6F));
        var ear_r=head.addOrReplaceChild("ear_r",CubeListBuilder.create().texOffs(30,25)
                .addBox(0.05F,-1.4F,-1F,1,2,2),PartPose.offset(4F,-2F,-2.6F));
        var arm_l=body.addOrReplaceChild("arm_l",CubeListBuilder.create().texOffs(28,17)
                .addBox(-1.65F,-0.7F,-1.5F,3,4,3),PartPose.offset(-3.45F,1.7F,-5.2F));
        var arm_r=body.addOrReplaceChild("arm_r",CubeListBuilder.create().texOffs(40,17)
                .addBox(-1.35F,-0.7F,-1.5F,3,4,3),PartPose.offset(3.45F,1.7F,-5.2F));
        var paw_l=arm_l.addOrReplaceChild("paw_l",CubeListBuilder.create().texOffs(0,25)
                .addBox(-1.41F,-0.55F,-2.05F,3,2,3),PartPose.offset(0F,2.85F,0F));
        var paw_r=arm_r.addOrReplaceChild("paw_r",CubeListBuilder.create().texOffs(12,25)
                .addBox(-1.59F,-0.55F,-2.05F,3,2,3),PartPose.offset(0F,2.85F,0F));
        var leg_l=hips.addOrReplaceChild("leg_l",CubeListBuilder.create().texOffs(0,17)
                .addBox(-1.9F,-0.4F,-2.05F,3,4,4),PartPose.offset(-2.65F,1.8F,6.15F));
        var leg_r=hips.addOrReplaceChild("leg_r",CubeListBuilder.create().texOffs(14,17)
                .addBox(-1.1F,-0.4F,-2.05F,3,4,4),PartPose.offset(2.65F,1.8F,6.15F));
        var web_l=leg_l.addOrReplaceChild("web_l",CubeListBuilder.create().texOffs(52,17)
                .addBox(-2.2F,0F,-3.95F,4,1,5),PartPose.offset(0F,3.2F,0F));
        var web_r=leg_r.addOrReplaceChild("web_r",CubeListBuilder.create().texOffs(70,17)
                .addBox(-1.8F,0F,-3.95F,4,1,5),PartPose.offset(0F,3.2F,0F));
        var tail=hips.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(100,0)
                .addBox(-2F,-1.5F,-0.25F,4,3,5),PartPose.offset(0F,-0.3F,7.5F));
        var tip=tail.addOrReplaceChild("tip",CubeListBuilder.create().texOffs(104,17)
                .addBox(-1.5F,-0.95F,0.2F,3,2,4),PartPose.offset(0F,0F,3.2F));
        held(body);
        // ITS OWN STONE, carried in the loose skin under its left arm and laid on its chest to crack a shell on.
        body.addOrReplaceChild("stone",CubeListBuilder.create().texOffs(116,27).addBox(-1.5F,-.5F,-1,3,1,2),
                PartPose.offset(-3.4F,2.6F,-4));
        // THE FROND it wraps itself in to sleep: a band round the chest and the frond trailing off to the stipe.
        var wrap=body.addOrReplaceChild("wrap",CubeListBuilder.create().texOffs(0,41).addBox(-4.5F,-4,-1.5F,9,8,3),
                PartPose.offset(0,0,-3.5F));
        var f0=wrap.addOrReplaceChild("frond0",ModelShapes.plane(24,41,ModelShapes.Axis.Y,0,0,-1.5F,6,3),
                PartPose.offset(4.5F,.5F,0));
        f0.addOrReplaceChild("frond1",ModelShapes.plane(24,45,ModelShapes.Axis.Y,0,0,-1.5F,6,3),
                PartPose.offset(6,0,0));
        return LayerDefinition.create(mesh,128,64);
    }
    /** What it brings up in its paws: a clam, a purple urchin with its spines, a crab. One at a time, and only while it
     *  holds one. */
    private static void held(PartDefinition body) {
        var held=body.addOrReplaceChild("held",CubeListBuilder.create(),PartPose.offset(0,5,-5));
        held.addOrReplaceChild("clam",CubeListBuilder.create().texOffs(58,34).addBox(-1.5F,-.5F,-1,3,1,2),
                PartPose.offsetAndRotation(0,0,0,0,.3F,0));
        var urchin=held.addOrReplaceChild("urchin",CubeListBuilder.create().texOffs(82,31).addBox(-1.5F,-1.5F,-1.5F,3,3,3)
                        .texOffs(94,31).addBox(-2.5F,-2.5F,0,5,5,0)
                        .texOffs(94,36).addBox(-2.5F,0,-2.5F,5,0,5),
                PartPose.offsetAndRotation(0,-.8F,0,.4F,.6F,.2F));
        held.addOrReplaceChild("crab",CubeListBuilder.create().texOffs(68,34).addBox(-1.5F,-.5F,-1,3,1,2)
                        .texOffs(58,37).addBox(-2.5F,0,-1.5F,5,0,3),
                PartPose.offsetAndRotation(0,0,0,0,-.4F,0));
    }


    private static float raftReach(SeaOtterRenderState s,float back) {
        if(s.raftSide==0||s.isBaby||s.carrying||s.riding||s.prey!=0) return 0;
        // Let any previous action and the roll onto the back finish before the paws meet.
        float busy=s.alarm+s.forage+s.groom+s.eat+s.crack+s.wrapping+s.wrap+s.sleep+s.haul+s.shake;
        float ready=Math.clamp((back-.8F)*5F-busy,0F,1F);
        return Math.copySign(MobAnimations.ease(Math.abs(s.raftSide)*ready),s.raftSide);
    }

    private static float care(SeaOtterRenderState s) {
        if(s.pupCare<=0||s.prey!=0||s.riding==s.carrying||s.riding!=s.isBaby) return 0;
        float ready=s.riding?1:Math.clamp((s.back-.8F)*5,0F,1F)*(1-s.land);
        float busy=s.alarm+s.forage+s.groom+s.eat+s.crack+s.wrapping+s.wrap+s.sleep+s.haul+s.shake;
        return MobAnimations.ease(s.pupCare*ready-busy);
    }

    @Override public void setupAnim(SeaOtterRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float land=state.riding?1:state.land,lie=state.riding?1:land*state.haul,stand=land-lie;
        float wet=1-land,back=state.back*wet,wS=wet-back;
        float raft=raftReach(state,back);
        float sleep=state.sleep,alarm=state.alarm,shake=state.shake*land;
        float wrapping=state.wrapping,crack=state.crack,eat=state.eat,strike=state.strike;
        float groom=state.groom,gp=state.groomPhase;
        // Two slow passes over the pup's cheek. The pup lifts its chin a beat later.
        float care=care(state);
        float attend=0,nuzzle=0;
        if(care>0) {
            float phase=state.carePhase-(state.riding?.035F:0);
            attend=care*MobAnimations.ease(phase*5)*MobAnimations.ease((1-phase)*5);
            nuzzle=attend*(.5F-.5F*Mth.cos(phase*2*Mth.TWO_PI));
        }
        float breath=MobAnimations.breathe(t,.072F-.03F*sleep,own);
        float paddle=state.effort,wave=state.stroke;
        float dive=Math.clamp(state.pitch+.36F*state.forage,-.95F,1.25F);
        float roll=state.rollSide*(Mth.PI*state.back+2*Mth.TWO_PI*MobAnimations.ease(wrapping));
        // Fade the paw strokes, never the angle of a whole turn. An interrupted roll
        // settles to its nearer endpoint even while the animal is coming ashore.
        float turn=state.carrying||state.riding?0:state.rollSide*Mth.TWO_PI*
                MobAnimations.ease((gp-Look.ROLL_START)/(Look.ROLL_END-Look.ROLL_START));
        float tuck=wet*Math.abs(Mth.sin(roll+turn));
        float walk=Gait.settle(state.walkAnimationSpeed)*stand*(1-shake);
        var cycle=Gait.Cycle.between(Math.clamp((state.walkAnimationSpeed-.07F)/.05F,0,1),SHAMBLE,BOUND);
        float pos=BabyWalk.pos(state.walkAnimationPos,state.isBaby);
        float phase=pos/cycle.stride()*Mth.TWO_PI;

        body.zRot=wet*roll+turn+.16F*wS*state.turn+.26F*shake*Mth.sin(t*1.9F);
        body.xRot=wS*(dive-.34F*alarm+.05F*paddle*Mth.sin(wave))
                +back*(.02F*breath-.04F)+.06F*walk*Mth.sin(phase+.4F);
        float clearance=15*Math.abs(Mth.sin(dive));
        body.y=20.5F*lie+18*stand+wet*(20.3F-.65F*tuck)-wS*clearance
                +.11F*breath*(back+lie)-.25F*walk*(1+Mth.sin(phase));
        body.yRot=.06F*wS*Mth.sin(wave-.6F)+.2F*shake*Mth.sin(t*1.9F+.4F);
        if(state.riding) {
            // Lie across the mother. A lengthwise pup hides its nose inside her chin.
            body.yRot=1.33F;
            body.z+=2F;
            body.y-=.4F;
        }
        if(state.isBaby) {
            body.zScale=.87F;
            head.xScale=head.yScale=head.zScale=1.1F;
            tail.xScale=tail.yScale=tail.zScale=.84F;
        }
        hips.xRot=.17F*walk*Mth.sin(phase-1)+.14F*wS*paddle*Mth.sin(wave-1)-.08F*back;
        hips.yRot=.12F*wS*state.turn+.18F*shake*Mth.sin(t*1.9F-1);
        tail.xRot=.13F*stand+.14F*wS*paddle*Mth.sin(wave-1.6F)-.19F*back;
        tip.xRot=.12F*wS*paddle*Mth.sin(wave-2.3F)-.07F*back;
        tail.yRot=.18F*state.turn+.16F*wet*Mth.sin(wave*.5F+own)+.15F*shake*Mth.sin(t*1.9F-2);
        tip.yRot=.18F*wet*Mth.sin(wave*.5F+own-.65F)+.1F*lie*Mth.sin(t*.07F+own);

        // The chin folds toward the chest while the nape stays seated against the shoulders.
        float curl=back*(1-.8F*tuck);
        head.y+=(3.98F+.12F*eat-.72F*sleep)*curl;
        head.z-=(4.21F-.94F*sleep)*curl;
        head.xRot=curl*(2.56F+.06F*breath+.23F*eat+.18F*crack+.07F*strike-.35F*sleep)
                +wS*(-.24F*dive-.12F*alarm)+lie*(.08F+.14F*sleep)-.04F*stand;
        head.yRot=(.17F*Mth.sin(t*.037F+own)+.33F*alarm*Mth.sin(t*.14F))*(1-sleep)*(1-eat);
        head.zRot=.06F*Mth.sin(t*.053F+own)+.28F*shake*Mth.sin(t*1.9F-1.2F);
        muzzle.xRot=.1F*eat*Mth.sin(t*.9F)+.04F*state.forage*Mth.sin(t*.53F);
        if(state.carrying) {
            head.xRot=Mth.lerp(nuzzle,head.xRot,2.83F);
            head.yRot=Mth.lerp(attend,head.yRot,.12F);
            head.zRot*=1-attend;
            head.z+=.45F*nuzzle;
            muzzle.xRot+=.08F*nuzzle;
        } else if(state.riding) {
            head.xRot-=.26F*nuzzle;
            head.yRot=Mth.lerp(attend,head.yRot,-.16F);
            head.zRot+=.12F*nuzzle;
        }
        for(int i=0;i<4;i++) {
            var limb=limbs[i];
            var foot=feet[i];
            float side=i%2==0?-1:1;
            boolean fore=i<2;
            float pitch=body.xRot+(fore?0:hips.xRot);
            float height=fore?1.45F:1;
            float reach=Gait.toGround(body.y,limb.x,limb.y,limb.z,pitch,0,height);
            Gait.path(step,cycle.phase(pos,i,4),cycle.duty(),cycle.reach()*walk,reach,1.5F*walk);
            Gait.intoBody(step,pitch);
            Gait.solveOne(step,fore?2.85F:3.2F,0);
            limb.y+=stand*step.slideY;
            limb.z+=stand*step.slideZ;
            limb.xRot=stand*step.upper;
            foot.xRot=-stand*(step.upper+pitch);
            if(fore) {
                float rub=groom*Mth.sin(t*.52F)*side;
                float reachOut=state.forage*(2.45F+.28F*side*Mth.sin(t*.6F));
                limb.xRot+=lie*-1.4F+wS*(1.34F-reachOut)+back*(1.08F+.06F*breath
                        -.65F*eat-.33F*crack-.88F*groom+.28F*rub-.3F*sleep);
                limb.zRot=side*(back*(.43F+.19F*strike+.18F*sleep-.19F*eat-(state.carrying?.43F:0))
                        +wS*(.36F-.45F*state.forage)+lie*.15F);
                limb.z+=back*(2.28F-1.8F*groom-.7F*eat);
                limb.y-=back*(.55F-.42F*groom);
                foot.xRot=lie*1.4F+wS*.45F+back*(.8F-.65F*eat-.2F*groom+.2F*strike);
                foot.zRot=side*back*(.45F+.17F*rub);
                if(state.carrying) {
                    // Cup underneath the crosswise pup. One paw steadies it while the other follows the muzzle.
                    float stroke=side<0?nuzzle:attend;
                    limb.xRot+=back*(.25F-.14F*stroke);
                    limb.y-=back*(.14F+.27F*stroke);
                    limb.zRot-=side*back*(.36F+.5F*stroke);
                    limb.z-=.65F*stroke;
                    foot.xRot+=back*(.46F+.08F*stroke);
                } else if(state.riding) {
                    limb.xRot+=.22F*nuzzle;
                    foot.xRot-=.28F*nuzzle;
                }
                // Either direction of the belly-up roll puts the left arm on +X at yaw zero.
                // Turn the paw out at the wrist so its broad end meets its partner at 0.97 blocks.
                float clasp=-side*raft;
                if(clasp>0) {
                    float spread=-side*.98F;
                    limb.xRot*=1-clasp;
                    limb.zRot=Mth.lerp(clasp,limb.zRot,spread);
                    foot.xRot*=1-clasp;
                    foot.yRot=-side*Mth.PI*.5F*clasp;
                    foot.zRot=Mth.lerp(clasp,foot.zRot,-spread);
                }
            } else {
                float scull=side*Mth.sin(wave)*paddle;
                limb.xRot+=lie*1.46F+wS*(1.52F+.21F*paddle*Mth.sin(wave))
                        +back*(1.15F+.24F*scull+.045F*breath);
                limb.zRot=-side*(.13F*back+.08F*wS+.18F*lie);
                foot.xRot+=lie*1.66F+wS*(1.61F+.25F*paddle*Mth.sin(wave-.7F))
                        +back*(1.45F+.16F*scull+.25F*sleep);
                foot.yRot=side*(-.31F*back-.14F*lie-.36F*wS-.16F*stand);
            }
        }
        clam.visible=state.prey==1;urchin.visible=state.prey==2;crab.visible=state.prey==3;
        held.visible=state.prey!=0;
        // Between the paws, wherever the paws are: under its mouth while it eats, raised and struck down onto the stone
        // while it cracks, held to its chest on the way up. Body frame, so +y is toward the belly -- up, on its back.
        float heldW=Math.max(.001F,eat+crack+wS);
        held.x=0;
        held.y=(eat*6.1F+crack*Mth.lerp(strike,6.1F,5.0F)+wS*4.4F)/heldW;
        held.z=(eat*-1.55F+crack*-1.95F+wS*-4.6F)/heldW;
        held.yRot=.2F*Mth.sin(state.blows*1.3F)+.3F*eat*Mth.sin(t*.12F+own);
        held.xRot=.25F*eat*Mth.sin(t*.09F+own)+crack*.15F;
        // The stone: in the pouch under the left arm, and out on the chest to crack a shell on it.
        stone.visible=state.stone;
        float out=MobAnimations.ease(state.stoneOut);
        stone.x=Mth.lerp(out,-3.4F,-.4F);
        stone.y=Mth.lerp(out,2.6F,4.0F)+.25F*strike*out;
        stone.z=Mth.lerp(out,-4F,-2.1F);
        stone.yRot=Mth.lerp(out,.3F,-.2F);
        stone.zRot=Mth.lerp(out,.5F,0);
        // The frond: round the chest while it is wrapped, trailing out to the stipe and lifting on the swell.
        float wound=Math.max(state.wrap,wrapping);
        wrap.visible=wound>.02F;
        wrap.xScale=wrap.yScale=.85F+.15F*wound;
        wrap.zScale=wound;
        frond[0].visible=state.wrap>.6F&&wrapping>.98F||state.wrap>.6F&&state.wrapping<.02F;
        frond[0].yRot=-.3F+.15F*Mth.sin(t*.03F+own);
        frond[0].zRot=.1F*Mth.sin(t*.05F+own);
        frond[1].yRot=.25F*Mth.sin(t*.03F+own-1.1F);
        frond[1].zRot=.12F*Mth.sin(t*.05F+own-1.3F);
    }


}
