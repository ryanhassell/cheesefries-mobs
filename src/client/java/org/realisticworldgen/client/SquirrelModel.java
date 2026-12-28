package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.Squirrel;

/** The low woodland squirrel. Dimensions and pivots are in 32 skin units per block. */
public final class SquirrelModel extends EntityModel<SquirrelRenderState> {
    public static final int TEX_W=128, TEX_H=32;
    public static final Gait.Cycle BOUND=new Gait.Cycle(Gait.Pattern.BOUND,.4F,12F);
    public static final float STRIDE=BOUND.stride();
    public static final float BARK=-(float)(Squirrel.HALF*16+.16);
    private final ModelPart body,head,muzzle,earL,earR,tail,brush,tip;
    private final ModelPart[] limbs;
    private final Gait.Foot foot=new Gait.Foot();
    private final CanopyRenderer contact=new CanopyRenderer();

    public SquirrelModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        muzzle=head.getChild("muzzle");
        earL=head.getChild("ear_l");
        earR=head.getChild("ear_r");
        tail=body.getChild("rump").getChild("tail");
        brush=tail.getChild("brush");
        tip=brush.getChild("tip");
        limbs=new ModelPart[]{body.getChild("arm_l"),body.getChild("arm_r"),
                body.getChild("leg_l"),body.getChild("leg_r")};
    }

    private static PartDefinition box(PartDefinition parent,String name,int u,int v,
            float x,float y,float z,int width,int height,int depth,
            float px,float py,float pz,float pitch,float yaw,float roll) {
        return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v).addBox(x,y,z,width,height,depth),
                PartPose.offsetAndRotation(px,py,pz,pitch*Mth.DEG_TO_RAD,yaw*Mth.DEG_TO_RAD,roll*Mth.DEG_TO_RAD));
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var body=box(mesh.getRoot(),"body",0,0,-3,-3,-10,6,6,12,0,19,4,0,0,0);
        var rump=box(body,"rump",66,0,-3.5F,-4.5F,-2.7F,7,7,7,0,0,-1,0,0,0);
        var head=box(body,"head",94,0,-3.5F,-3.5F,-5,7,6,6,0,-1,-8.5F,0,0,0);
        box(head,"muzzle",116,18,-1.5F,-.8F,-2.5F,3,2,2,0,1,-4,0,0,0);
        box(head,"ear_l",100,18,-1,-2.6F,-1,2,3,2,-2.02F,-3,-.8F,-14,0,-8);
        box(head,"ear_r",108,18,-1,-2.6F,-1,2,3,2,2.02F,-3,-.8F,-11,0,10);
        box(body,"arm_l",80,18,-1.25F,-1.2F,-1.65F,2,5,3,-2,1.2F,-8,0,0,0);
        box(body,"arm_r",90,18,-.75F,-1.2F,-1.65F,2,5,3,2,1.2F,-8,0,0,0);
        box(body,"leg_l",48,18,-1.3F,-2,-3.1F,3,7,5,-2.8F,0,-.2F,0,0,0);
        box(body,"leg_r",64,18,-1.7F,-2,-3.1F,3,7,5,2.8F,0,-.2F,0,0,0);
        var tail=box(rump,"tail",0,18,-2,-2,-1.3F,4,4,8,0,-1.3F,2.3F,47,19,0);
        var brush=box(tail,"brush",36,0,-3,-3,-1.8F,6,6,9,0,0,5.1F,62,0,0);
        box(brush,"tip",24,18,-2.5F,-2.5F,-1.6F,5,5,7,0,0,5.5F,85,0,0);
        return LayerDefinition.create(mesh,TEX_W,TEX_H).apply(MeshTransformer.scaling(.5F));
    }

    /** Keep the carried seed under the muzzle through sniffs, meals and changes of direction. */
    ModelPart[] mouth() {return new ModelPart[]{root(),body,head,muzzle};}

    @Override public void setupAnim(SquirrelRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float bark=Math.clamp(s.bark,0,1),den=Math.clamp(s.den,0,1);
        float leap=Math.clamp(s.leaping,0,1);
        float ground=Math.max(0,1-bark-den-leap);
        var pet=s.companion;
        float meal=pet.meal()*ground,stay=pet.rest*ground*(1-meal);
        float quiet=1-stay-meal;
        float chew=s.chew*ground*quiet+meal,dig=s.dig*ground*quiet;
        // The first sniff lifts the nose above the tucked paws. The second is shorter.
        float lift=0,sniff=0;
        if(quiet==1&&s.offer>0&&s.offer<1&&s.carry==0&&ground==1&&chew==0&&dig==0) {
            lift=MobAnimations.ease(Math.min(1,Math.min(s.offer/.30F,(1-s.offer)/.30F)));
            sniff=Math.max(0,1-Math.abs(s.offer-.36F)/.13F)+.8F*Math.max(0,1-Math.abs(s.offer-.64F)/.11F);
        }
        float alert=s.sit*ground*(1-chew)*quiet+stay;
        lift+=.8F*stay;
        float drive=Gait.settle(s.walkAnimationSpeed)*ground*(1-s.sit)*(1-s.dig)*quiet;
        float pos=s.walkAnimationPos/(s.isBaby?1.5F:1F);
        float phase=pos/BOUND.stride()*Mth.TWO_PI;
        float still=ground*(1-drive)*(1-chew);
        float breath=MobAnimations.breathe(t,.16F,own);
        float down=s.headDown;
        body.xRot=-.77F*chew-.53F*lift+.17F*dig-.06F*alert+.065F*drive*Mth.sin(phase+.6F)
                -bark*Mth.HALF_PI+leap*Mth.lerp(s.leap,-.33F,.33F)-.25F*den;
        body.zRot=bark*Mth.PI*down+s.scold*.04F*MobAnimations.tremble(t,1.9F);
        body.y+=.8F*chew+.44F*lift-.45F*drive*(1+Mth.sin(phase))-.6F*leap;
        // The pivot sits near the hind feet. Move it around the centre during a head-first descent.
        body.y=Mth.lerp(bark,body.y,23F-16F*down);
        body.z=Mth.lerp(bark,body.z,2*BARK+5F);
        body.z+=7F*den;
        body.yScale+=.012F*still*breath;

        if(s.isBaby) {
            // Scale around the soles so a kit stands on the same block as its parent.
            float scale=.66F;
            root().y=24-(24-root().y)*scale;
            root().xScale*=scale;
            root().yScale*=scale;
            root().zScale*=scale;
            body.z+=2*BARK*bark*(1/scale-1);
            head.xScale=head.yScale=head.zScale=1.12F;
            tail.xScale=tail.yScale=tail.zScale=.85F;
        }
        head.xRot=.92F*chew-.19F*alert+.22F*dig+.24F*bark+.1F*den
                +.055F*chew*Mth.sin(t*1.7F)+.045F*still*breath-.5F*drive*body.xRot;
        head.yRot=.36F*still*Mth.sin(t*.075F+own)+.16F*s.scold*Mth.sin(t*.9F);
        head.zRot=.07F*still*Mth.sin(t*.055F+own);
        muzzle.y+=.09F*still*Mth.sin(t*1.1F+own);
        muzzle.xRot=.12F*chew*Mth.sin(t*2.3F);
        earL.xRot+=.09F*still*Mth.sin(t*.11F+own)-.21F*s.scold;
        earR.xRot+=.08F*still*Mth.sin(t*.13F+own+1.8F)-.25F*s.flick;
        if(lift>0) {
            head.xRot+=.42F*lift-.16F*sniff;
            head.yRot=Mth.lerp(lift,head.yRot,Math.clamp(s.yRot*Mth.DEG_TO_RAD,-.62F,.62F));
            muzzle.xRot-=.12F*sniff;
            earL.xRot-=.16F*sniff;
        }

        // Roll the morsel between the forepaws. A second, slower brush flick follows the last bite.
        float roll=meal*(pet.beat(.27F,.12F)-pet.beat(.47F,.13F)+pet.beat(.65F,.12F));
        float flick=meal*pet.beat(.79F,.13F);
        head.zRot+=.135F*roll;
        head.xRot-=.14F*flick;
        earR.xRot-=.26F*flick;
        earL.zRot-=.2F*stay*Math.max(0,Mth.sin(t*.18F+own)-.8F)*5;

        // Follow the spine with a delay along the brush. Stream it behind the animal in flight.
        float jerk=Math.max(s.flick,s.scold*Math.max(0,Mth.sin(t*1.25F)));
        float curl=1-.8F*leap-.69F*bark;
        tail.xRot=tail.xRot*curl+.73F*chew+.48F*lift+.1F*drive*Mth.sin(phase-.6F)+.17F*jerk;
        tail.yRot=tail.yRot*curl+.075F*still*Mth.sin(t*.08F+own);
        brush.xRot=brush.xRot*curl+.09F*drive*Mth.sin(phase-1.4F)-.11F*jerk;
        tip.xRot=tip.xRot*curl+.1F*drive*Mth.sin(phase-2F)+.07F*still*Mth.sin(t*.08F+own-.9F);
        tail.yRot+=.23F*stay+.34F*flick;
        brush.yRot+=.19F*meal*pet.beat(.84F,.13F);
        tip.yRot+=.2F*meal*pet.beat(.89F,.11F);
        tail.visible=den<.5F;
        for(int i=0;i<limbs.length;i++) {
            var limb=limbs[i];
            limb.visible=den<.5F;
            boolean fore=i<2;
            float sign=i%2==0?1:-1;
            float length=fore?3.8F:5F;
            float reach=Gait.toGround(body.y,limb.x,limb.y,limb.z,body.xRot,0,0);
            Gait.path(foot,BOUND.phase(pos,i,4),BOUND.duty(),2*BOUND.reach()*drive,reach,2.8F*drive);
            Gait.intoBody(foot,body.xRot);
            Gait.solveOne(foot,length,0);
            float plant=ground*(fore?1-chew-lift:1);
            float climb=.43F*s.climb*Mth.sin(t*.9F+i*1.6F);
            limb.xRot=plant*foot.upper+bark*(climb+(fore?-.3F:.3F))+leap*(fore?-1.3F:1.2F);
            limb.y+=plant*foot.slideY;
            limb.z+=plant*foot.slideZ;
            limb.zRot=sign*bark*(fore?.5F:.36F);
            if(fore) {
                limb.xRot+=dig*.49F*sign*Mth.sin(t*1.6F)-.48F*chew-.32F*lift;
                limb.zRot-=sign*(.27F*chew+.19F*lift);
                limb.y+=.62F*chew+.4F*lift;
                limb.z-=.34F*chew;
                limb.xRot+=.17F*roll*sign-.13F*stay;
                limb.y+=.28F*roll*sign;
            }
        }
        if(meal>0||stay>0)contact.settle(body);
    }
}
