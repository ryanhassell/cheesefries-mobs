package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.BeaverMeal;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** The chest can rise independently while the beaver braces on its broad rump and paddle.
 *  The short paws translate under the coat during stance and retract on the return stroke. */
public final class BeaverModel extends EntityModel<BeaverRenderState> {
    public static final Gait.Cycle WADDLE=new Gait.Cycle(Gait.Pattern.WALK,.68F,5.8F),
            HAULING=new Gait.Cycle(Gait.Pattern.WALK,.76F,4.5F);
    public static final float STRIDE=WADDLE.stride();
    final ModelPart body,chest,head,muzzle,earR,earL,tail,paddle;
    final ModelPart[] paws;
    // A transform on the existing jaw layer. No extra mesh or item submission.
    private final ModelPart twig=new ModelPart(java.util.List.of(),java.util.Map.of());
    private boolean browsing;
    ModelPart[] woodGrip() {return browsing?new ModelPart[]{body,chest,head,muzzle,twig}:snout();}
    private final Gait.Foot step=new Gait.Foot();

    public BeaverModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        chest=body.getChild("chest");
        head=chest.getChild("head");
        muzzle=head.getChild("muzzle");
        earR=head.getChild("ear_r");
        earL=head.getChild("ear_l");
        tail=body.getChild("tail");
        paddle=tail.getChild("paddle");
        paws=new ModelPart[]{chest.getChild("paw_r"),chest.getChild("paw_l"),
                body.getChild("foot_r"),body.getChild("foot_l")};
    }
    ModelPart[] snout() {return new ModelPart[]{body,chest,head,muzzle};}
    private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
            int w,int h,int d,float expand,float px,float py,float pz) {
        return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                .addBox(x,y,z,w,h,d,new CubeDeformation(expand)),PartPose.offset(px,py,pz));
    }
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var body=box(mesh.getRoot(),"body",0,0,-5,-5,-2,10,10,10,0,0,17,0);
        var chest=box(body,"chest",0,20,-4.5F,-4.47F,-7.5F,9,9,8,0,0,0,0);
        var head=box(chest,"head",34,20,-4,-3.5F,-6,8,7,7,.14F,0,-.5F,-6);
        box(head,"muzzle",0,47,-2.5F,-2,-3.5F,5,4,4,0,0,1.2F,-4.5F);
        box(head,"ear_r",12,55,-.8F,-1.8F,-.5F,2,2,1,0,3.2F,-3.2F,-2.6F);
        box(head,"ear_l",18,55,-1.2F,-1.8F,-.5F,2,2,1,0,-3.2F,-3.2F,-2.6F);
        box(chest,"paw_r",50,47,-1.5F,-1,-2,3,4,3,0,2.38F,4,-4.6F);
        box(chest,"paw_l",0,55,-1.5F,-1,-2,3,4,3,0,-2.38F,4,-4.6F);
        box(body,"foot_r",18,47,-1.5F,-.5F,-3.1F,3,3,5,0,3.3F,4.5F,4.6F);
        box(body,"foot_l",34,47,-1.5F,-.5F,-3.1F,3,3,5,0,-3.3F,4.5F,4.6F);
        var tail=box(body,"tail",28,37,-3.5F,-1,0,7,2,7,.06F,0,3,6.5F);
        box(tail,"paddle",0,37,-3,-1,-.5F,6,2,8,0,0,0,6.2F);
        return LayerDefinition.create(mesh,64,64);
    }
    @Override public void setupAnim(BeaverRenderState s) {
        super.setupAnim(s);
        float time=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float haul=s.haul,swim=s.stroke<0?s.swim:s.stroke,slap=s.slap;
        browsing=s.twig();
        if(browsing) {
            // Narrow the carried oak and shorten it toward the last bite.
            // Compensate the log layer's mouth offset so the wood stays against the lip.
            twig.xScale=.83F-.41F*s.phase;
            twig.yScale=twig.zScale=.40F;
            twig.y=1.76F-2*twig.yScale;
            twig.z=-3.56F+3.85F*twig.zScale;
        }
        float sit=s.doing==MobBehaviour.Doing.GNAW||browsing?s.work:0;
        float meal=s.sharingTime(),reach=BeaverMeal.reach(meal);
        float taste=s.isBaby?BeaverMeal.sit(meal):0;
        // Bend to the kit. It stretches up, closes both paws and chews
        // twice as the adult draws away. No forestry bite or carried log.
        sit=Mth.lerp(reach,sit,.16F);
        if(s.isBaby&&meal>=0)sit=taste;
        float chew=meal<=BeaverMeal.PASS?0:taste*.5F*(1-Mth.cos((meal-BeaverMeal.PASS)*1.52F));
        float build=s.doing==MobBehaviour.Doing.BUILD?s.work:0;
        float bite=sit*MobAnimations.stroke(s.phase*6%1,.3F);
        float pack=build*MobAnimations.stroke(s.phase*4%1,.35F);
        float breath=Mth.sin(time*.09F+own);
        var cycle=Gait.Cycle.between(haul,WADDLE,HAULING);
        float walk=Gait.settle(s.walkAnimationSpeed)*(1-swim)*(1-sit);
        float lean=walk*Gait.roll(cycle,s.walkAnimationPos,4);
        float scull=time*.25F+own;
        float lift=walk*.21F*Math.abs(lean)+.08F*breath;
        // Settle on the bank with the position update, even while the kick finishes.
        float depth=swim*(1-s.bank);
        body.y+=depth*3.8F-lift;
        body.zRot=.062F*lean;
        body.yRot=swim*.065F*Mth.sin(scull);
        chest.xRot=-sit*.69F+swim*-.085F+pack*.054F;
        chest.y-=sit*.64F;
        head.xRot=sit*.51F+bite*.23F+haul*.055F+pack*.11F-.08F*swim+.023F*breath;
        head.xRot+=reach*(s.isBaby?-.10F:.14F)+chew*.10F;
        head.yRot=(1-s.work)*(1-haul)*(1-taste)*(1-reach)*Math.clamp(s.yRot,-26,26)*Mth.DEG_TO_RAD;
        head.z-=bite*.7F+pack*.4F;
        muzzle.xRot=.23F*bite+.12F*pack+.16F*chew;
        muzzle.y+=.36F*bite;
        earR.zRot=.09F+.16F*Math.max(0,(Mth.cos(time*.18F+own)-.88F)*8);
        earL.zRot=-.1F-.15F*Math.max(0,Mth.sin(time*.155F+own));
        if(s.isBaby) {
            head.xScale=head.yScale=head.zScale=1.11F;
            tail.zScale=.86F;
            paddle.zScale=.86F;
        }

        // Keep the paddle just above the ground, including at the bottom of the breathing cycle.
        tail.xRot=-.303F+.022F*breath+.36F*swim+.8F*slap;
        paddle.xRot=.225F-.23F*swim+.17F*slap+.02F*Mth.sin(scull-.8F);
        tail.yRot=.04F*breath+swim*.32F*Mth.sin(scull);
        paddle.yRot=.05F*Mth.sin(time*.09F+own-.45F)+swim*.29F*Mth.sin(scull-.88F);
        tail.zRot=-body.zRot;
        for(int i=0;i<4;i++) {
            boolean front=i<2;
            float side=(i%2==0)?1:-1;
            var foot=paws[i];
            Gait.path(step,cycle.phase(s.walkAnimationPos,i,4),cycle.duty(),cycle.reach(),0,.95F);
            foot.z+=walk*step.back;
            // The sole stays level while the shoulders rock from side to side.
            foot.y+=(lift-body.zRot*foot.x-step.clearance*walk)*(1-depth)*(front?1-Math.max(taste,s.work):1);
            foot.zRot=-body.zRot;
            if(front) {
                foot.xRot=-1.09F*sit-.32F*pack+.98F*swim*(browsing?1-sit:1);
                foot.z-=sit*1.25F+pack*.9F;
                foot.y-=sit*.72F+build*.7F;
                foot.x-=side*.38F*taste;
                foot.y-=chew*.35F;
            } else {
                float kick=side*Mth.sin(time*.46F+own);
                foot.xRot=swim*(1.27F+.46F*kick);
                foot.z+=swim*(1.35F+kick);
                foot.y-=swim*1.08F;
                foot.yRot=side*swim*(.29F+.19F*kick);
            }
            if(s.bank>0&&swim>0&&foot.xRot>0) {
                // A rotating paw reaches below its flat sole. Lift by the projecting toe
                // using the existing pivot-to-sole and pivot-to-tip distances.
                float extra=(front?3:2.5F)*(Mth.cos(foot.xRot)-1)+(front?2:3.1F)*Mth.sin(foot.xRot);
                foot.y-=s.bank*Math.max(0,extra-(front?0:swim*1.08F));
            }
        }
    }
}
