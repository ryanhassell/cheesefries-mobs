package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Gerenuk;

public final class GerenukRenderer extends MobRenderer<Gerenuk,GerenukRenderer.State,GerenukRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"gerenuk");
    private static final Identifier STANDARD=ID.withPath("textures/entity/gerenuk.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public boolean horned;
        public float phase,reach,feeding,bark;
        public int aim;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public GerenukRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.42F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        if(state.isBaby)pose.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Gerenuk e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.horned=e.horned();
        s.reach=Mth.lerp(partial,e.reachO,e.reach);
        s.feeding=e.feeding+partial;
        s.bark=s.reach>0?e.barkDistance():0;
        s.aim=e.aim();
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.65F,15);
        private static final Gait.Cycle TROT=new Gait.Cycle(Gait.Pattern.TROT,.51F,15);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,neck,head,earR,earL,hornR,hornL,tipR,tipL,tail;
        final ModelPart[] legs,shins;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            neck=body.getChild("neck");head=neck.getChild("head");
            earR=head.getChild("ear_r");earL=head.getChild("ear_l");
            hornR=head.getChild("horn_r");hornL=head.getChild("horn_l");
            tipR=hornR.getChild("tip_r");tipL=hornL.getChild("tip_l");
            tail=body.getChild("tail");
            legs=new ModelPart[]{body.getChild("arm_r"),body.getChild("arm_l"),
                    body.getChild("leg_r"),body.getChild("leg_l")};
            shins=new ModelPart[]{legs[2].getChild("shin_r"),legs[3].getChild("shin_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3,-3,-7,6,6,14,0,0,10,0);
            var neck=box(body,"neck",40,0,-1.5F,-13.7F,-1.6F,3,15,3,0,0,-1,-5);
            var head=box(neck,"head",28,20,-2.5F,-2.15F,-4.5F,5,4,6,0,0,-12.5F,-0.5F);
            box(head,"nose",30,36,-1.5F,-0.85F,-3.05F,3,2,3,0,0,0.5F,-4.05F);
            box(head,"ear_r",14,36,-0.75F,-4.3F,-1,2,5,2,0,1.85F,-0.9F,-0.95F);
            box(head,"ear_l",22,36,-1.25F,-4.3F,-1,2,5,2,0,-1.85F,-0.9F,-0.95F);
            var horn_r=box(head,"horn_r",42,36,-0.5F,-3.55F,-0.5F,1,4,1,0,1,-1.5F,-2.5F);
            var horn_l=box(head,"horn_l",46,36,-0.5F,-3.55F,-0.5F,1,4,1,0,-1,-1.5F,-2.5F);
            box(horn_r,"tip_r",50,36,-0.5F,-2.55F,-0.5F,1,3,1,0,0,-3.25F,0);
            box(horn_l,"tip_l",54,36,-0.5F,-2.55F,-0.5F,1,3,1,0,0,-3.25F,0);
            box(body,"arm_r",52,0,-1,-2,-1,2,14,2,0,2.14F,2,-4.7F);
            box(body,"arm_l",0,20,-1,-2,-1,2,14,2,0,-2.14F,2,-4.7F);
            var leg_r=box(body,"leg_r",8,20,-1,-2.6F,-1.5F,2,8,3,0.13F,2.18F,2,5);
            var leg_l=box(body,"leg_l",18,20,-1,-2.6F,-1.5F,2,8,3,0.13F,-2.18F,2,5);
            box(leg_r,"shin_r",50,20,-1,-0.47F,-1,2,8,2,0,0,4.6F,0.2F);
            box(leg_l,"shin_l",0,36,-1,-0.47F,-1,2,8,2,0,0,4.6F,0.2F);
            box(body,"tail",8,36,-0.5F,-0.5F,-0.66F,1,7,2,0,0,-1,6.5F);
            return LayerDefinition.create(mesh,64,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,p=s.phase;
            float rear=s.reach*s.reach*(3-2*s.reach);
            float stride=s.walkAnimationPos*(s.isBaby?Gait.babyGround(s.ageScale):1);
            float move=Gait.settle(s.walkAnimationSpeed)*(1-rear);
            float trot=Math.clamp((s.walkAnimationSpeed-.54F)*4,0,1);
            float bob=move*.21F*Mth.sin(stride*3.35F)+(1-rear)*.07F*Mth.cos(.142F*t+p);
            hornR.visible=hornL.visible=s.horned&&!s.isBaby;
            if(s.isBaby) {
                head.xScale=head.yScale=head.zScale=1.1F;
                neck.yScale=.85F;
            }
            float bite=rear*Math.max(0,Mth.cos((s.feeding-22)*Mth.PI/10));
            body.xRot=-.96F*rear;
            // The selected stance is two block centres from the log. Step into the brace as the chest rises.
            float brace=s.bark>0&&!s.isBaby?rear:0;
            float transfer=brace>0&&brace<1?Mth.sin(Mth.TWO_PI*brace):0;
            body.z-=.2F*rear+(s.bark-16.06F)*brace;
            // The rising barrel rotates around the two hind feet. Account for the offset hock and hoof corner.
            float thigh=.244F+.559F*rear,shin=-.192F+.454F*rear;
            float rest=4.6F*Mth.cos(thigh)-.2F*Mth.sin(thigh)+7.53F*Mth.cos(shin)+Math.abs(Mth.sin(shin));
            float cos=Mth.cos(body.xRot),sin=Mth.sin(body.xRot);
            body.y=24-(2*cos-5*sin)-rest+bob;
            neck.xRot=.227F+1.152F*rear+.05F*move*Mth.cos(stride*1.68F)+.025F*bite;
            float look=(1-rear)*Math.clamp(s.yRot,-53,53)*Mth.DEG_TO_RAD;
            neck.yRot=look*.3F;
            head.yRot=look*.7F+.04F*bite;
            head.xRot=.035F-1.089F*rear+.04F*bite+(1-rear)*Math.clamp(s.xRot,-12,21)*Mth.DEG_TO_RAD;
            if(s.aim==Gerenuk.CROWN)neck.xRot+=.135F*bite*brace;
            else if(s.aim!=0) {
                neck.yRot-=s.aim*(.40F+.10F*bite)*brace;
                head.xRot-=.12F*brace;
                head.yRot-=s.aim*.08F*brace;
            }
            hornR.xRot=hornL.xRot=-.628F;
            hornR.zRot=.384F;hornL.zRot=-.384F;
            tipR.xRot=tipL.xRot=1.012F;
            tipR.zRot=-.82F;tipL.zRot=.82F;
            earR.xRot=-.174F+.42F*Math.max(0,Mth.cos(.14F*t+p));
            earL.xRot=-.174F+.56F*Math.max(0,Mth.cos(.17F*t+p));
            earR.zRot=.977F-.25F*rear;
            earL.zRot=-.977F+.25F*rear;
            tail.xRot=.244F-body.xRot+.13F*move;
            tail.zRot=.36F*Math.max(0,Mth.sin(.12F*t+p))*Mth.sin(.39F*t+p);
            for(int i=0;i<4;i++) {
                var leg=legs[i];
                Gait.path(step,WALK.phase(stride,i,4),WALK.duty(),WALK.reach(),0,1.55F);
                float back=step.back,lift=step.clearance;
                Gait.path(step,TROT.phase(stride,i,4),TROT.duty(),TROT.reach(),0,2.35F);
                float sweep=move*Mth.lerp(trot,back,step.back);
                float rise=move*Mth.lerp(trot,lift,step.clearance);
                float angle=.08F*sweep;
                if(i<2) {
                    leg.xRot=angle-(i==0?.209F:.262F)*rear;
                    leg.z+=sweep-12*Mth.sin(angle);
                    leg.y+=(1-rear)*(10-body.y)+12*(1-Mth.cos(angle))-Math.abs(Mth.sin(angle))-rise;
                } else {
                    // One hind hoof advances at a time and both are planted before the first bite.
                    float pass=i==2?transfer:-transfer;
                    angle-=.22F*pass;
                    rise+=1.15F*Math.abs(pass)*(i==(brace<.5F?2:3)?1:0);
                    leg.xRot=thigh-body.xRot+angle;
                    var hoof=shins[i-2];
                    float low=shin+angle-.12F*rise;
                    hoof.xRot=low-thigh-angle;
                    float length=4.6F*Mth.cos(thigh+angle)-.2F*Mth.sin(thigh+angle)
                            +7.53F*Mth.cos(low)+Math.abs(Mth.sin(low));
                    float slide=sweep-2.4F*pass-4.6F*(Mth.sin(thigh+angle)-Mth.sin(thigh))-7.53F*(Mth.sin(low)-Mth.sin(shin));
                    float liftHip=rest-length-rise-bob;
                    leg.y+=liftHip*cos+slide*sin;
                    leg.z+=slide*cos-liftHip*sin;
                }
            }
        }
    }
}
