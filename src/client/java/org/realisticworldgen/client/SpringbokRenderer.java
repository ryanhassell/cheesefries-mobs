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
import org.realisticworldgen.fabric.fauna.Springbok;
import org.realisticworldgen.fabric.fauna.RareCoat;

public final class SpringbokRenderer extends MobRenderer<Springbok,SpringbokRenderer.State,SpringbokRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"springbok");
    private static final Identifier STANDARD=ID.withPath("textures/entity/springbok.png");
    private static final Identifier BLACK=ID.withPath("textures/entity/springbok_black.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public boolean black;
        public float phase,flare;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public SpringbokRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.42F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        if(state.isBaby)pose.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override public Identifier getTextureLocation(State state) {return state.black?BLACK:STANDARD;}
    @Override public void extractRenderState(Springbok e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.black=RareCoat.present(e.getUUID());
        s.flare=Mth.lerp(partial,e.flareO,e.flare);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.65F,15);
        private static final Gait.Cycle TROT=new Gait.Cycle(Gait.Pattern.TROT,.51F,15);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,neck,head,earR,earL,hornR,hornL,tipR,tipL,tail,crest;
        final ModelPart[] legs;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            neck=body.getChild("neck");head=neck.getChild("head");
            earR=head.getChild("ear_r");earL=head.getChild("ear_l");
            hornR=head.getChild("horn_r");hornL=head.getChild("horn_l");
            tipR=hornR.getChild("tip_r");tipL=hornL.getChild("tip_l");
            tail=body.getChild("tail");crest=body.getChild("stripe");
            legs=new ModelPart[]{body.getChild("arm_r"),body.getChild("arm_l"),
                    body.getChild("leg_r"),body.getChild("leg_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3,-4,-7,6,7,14,0,0,12,0);
            box(body,"stripe",0,35,-1,-0.72F,-3.3F,2,3,8,0,0,-3,2);
            var neck=box(body,"neck",0,21,-2,-7.6F,-2.1F,4,9,5,0,0,-1,-5.4F);
            var head=box(neck,"head",34,21,-2.5F,-2.55F,-4.5F,5,5,6,0,0,-6,-1.1F);
            box(head,"nose",20,35,-1.5F,-1.85F,-2.9F,3,3,3,0,0,1,-4.1F);
            box(head,"ear_r",32,35,-0.5F,-3.55F,-0.9F,1,4,2,0,2,-1,-0.15F);
            box(head,"ear_l",38,35,-0.5F,-3.55F,-0.9F,1,4,2,0,-2,-1,-0.15F);
            var horn_r=box(head,"horn_r",50,35,-0.5F,-4.65F,-0.5F,1,5,1,0,1,-2,-1.9F);
            var horn_l=box(head,"horn_l",54,35,-0.5F,-4.65F,-0.5F,1,5,1,0,-1,-2,-1.9F);
            box(horn_r,"tip_r",58,35,-0.5F,-1.7F,-0.5F,1,2,1,0,0,-4.3F,0);
            box(horn_l,"tip_l",0,46,-0.5F,-1.7F,-0.5F,1,2,1,0,0,-4.3F,0);
            box(body,"arm_r",18,21,-1,-1.5F,-1,2,12,2,0,2.16F,1.5F,-4.5F);
            box(body,"arm_l",26,21,-1,-1.5F,-1,2,12,2,0,-2.16F,1.5F,-4.5F);
            box(body,"leg_r",40,0,-1,-2.5F,-1.5F,2,13,3,0,2.18F,1.5F,4.7F);
            box(body,"leg_l",50,0,-1,-2.5F,-1.5F,2,13,3,0,-2.18F,1.5F,4.7F);
            box(body,"tail",44,35,-0.5F,-0.5F,-0.65F,1,4,2,0,0,-2.5F,6.5F);
            return LayerDefinition.create(mesh,64,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,phase=s.phase,leap=s.flare;
            float stride=s.walkAnimationPos*(s.isBaby?Gait.babyGround(s.ageScale):1);
            float move=Gait.settle(s.walkAnimationSpeed)*(1-leap);
            float trot=Math.clamp((s.walkAnimationSpeed-.54F)*4,0,1);
            float bob=move*.3F*Mth.sin(stride*3.35F)+.08F*Mth.cos(.14F*t+phase);
            body.y+=bob;
            hornR.visible=hornL.visible=!s.isBaby;
            if(s.isBaby) {
                head.xScale=head.yScale=head.zScale=1.12F;
                body.zScale=.91F;
            }
            crest.y-=2.05F*leap;
            neck.xRot=.471F+.96F*leap+.08F*move*Mth.cos(stride*1.68F);
            float look=(1-leap)*Math.clamp(s.yRot,-47,47)*Mth.DEG_TO_RAD;
            neck.yRot=look*.37F;
            head.yRot=look*.63F;
            head.xRot=-.122F-.262F*leap+(1-leap)*Math.clamp(s.xRot,-12,22)*Mth.DEG_TO_RAD;
            hornR.xRot=hornL.xRot=-.506F;
            hornR.zRot=.314F;hornL.zRot=-.314F;
            tipR.xRot=tipL.xRot=.401F;
            tipR.zRot=-.681F;tipL.zRot=.681F;
            earR.xRot=earL.xRot=-.297F-.42F*leap;
            earR.zRot=.733F+.22F*Math.max(0,Mth.cos(.236F*t+phase));
            earL.zRot=-.733F-.2F*Math.max(0,Mth.cos(.181F*t+phase));
            tail.xRot=.576F+1.48F*leap+.21F*move;
            tail.zRot=.39F*Math.max(0,Mth.sin(.14F*t+phase))*Mth.sin(.45F*t+phase);
            for(int i=0;i<4;i++) {
                var leg=legs[i];
                Gait.path(step,WALK.phase(stride,i,4),WALK.duty(),WALK.reach(),0,1.55F);
                float back=step.back,lift=step.clearance;
                Gait.path(step,TROT.phase(stride,i,4),TROT.duty(),TROT.reach(),0,2.4F);
                float sweep=move*Mth.lerp(trot,back,step.back);
                float rise=move*Mth.lerp(trot,lift,step.clearance);
                float angle=.09F*sweep;
                leg.xRot=angle+leap*(i<2?.178F:.445F);
                leg.z+=sweep-10.5F*Mth.sin(angle);
                leg.y+=10.5F*(1-Mth.cos(angle))-(i<2?1:1.5F)*Math.abs(Mth.sin(leg.xRot))-rise-bob;
            }
        }
    }
}
