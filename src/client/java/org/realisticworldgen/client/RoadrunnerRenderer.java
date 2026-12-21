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
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Roadrunner;

public final class RoadrunnerRenderer extends MobRenderer<Roadrunner,RoadrunnerRenderer.State,RoadrunnerRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"greater_roadrunner");
    private static final Identifier STANDARD=ID.withPath("textures/entity/greater_roadrunner.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,spread,run,brake,glance;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public RoadrunnerRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.19F);
    }
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        pose.scale(.6666667F,.6666667F,.6666667F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Roadrunner e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.spread=Mth.lerp(partial,e.spreadO,e.spread);
        s.run=Mth.lerp(partial,e.runO,e.run);
        s.brake=Mth.lerp(partial,e.brakeO,e.brake);
        s.glance=Mth.lerp(partial,e.glanceO,e.glance);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,neck,head,bill,crest,tail,wing_r,wing_l,fan_r,fan_l,leg_r,leg_l,foot_r,foot_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            bill=head.getChild("bill");
            crest=head.getChild("crest");
            tail=body.getChild("tail");
            wing_r=body.getChild("wing_r");
            wing_l=body.getChild("wing_l");
            fan_r=wing_r.getChild("fan_r");
            fan_l=wing_l.getChild("fan_l");
            leg_r=body.getChild("leg_r");
            leg_l=body.getChild("leg_l");
            foot_r=leg_r.getChild("foot_r");
            foot_l=leg_l.getChild("foot_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2.5F,-2.5F,-5,5,5,10,0,0,16.8F,0);
            var neck=box(body,"neck",0,28,-1.5F,-5.62F,-1.59F,3,7,3,0,0,-0.74F,-4.05F);
            var head=box(neck,"head",12,28,-2,-3.15F,-3.07F,4,4,5,0,0,-4.73F,0);
            box(head,"bill",46,28,-0.5F,-0.5F,-4.54F,1,1,5,0.22F,0,-0.17F,-2.57F);
            box(head,"crest",30,28,-1.5F,-0.79F,-1.2F,3,1,5,0.1F,0,-2.5F,-0.23F);
            box(body,"tail",30,0,-1.5F,-0.5F,-0.63F,3,1,13,0.24F,0,-1.48F,4.18F);
            var wing_r=box(body,"wing_r",0,15,-0.05F,-0.84F,-1.15F,1,4,9,0.21F,2.03F,-1.78F,-2.61F);
            var wing_l=box(body,"wing_l",20,15,-0.95F,-0.84F,-1.15F,1,4,9,0.21F,-2.03F,-1.78F,-2.61F);
            box(wing_r,"fan_r",40,15,-0.01F,-0.62F,-2.37F,1,9,4,0,0.79F,1.87F,1.37F);
            box(wing_l,"fan_l",50,15,-0.99F,-0.62F,-2.37F,1,9,4,0,-0.79F,1.87F,1.37F);
            var leg_r=box(body,"leg_r",58,28,-0.5F,-0.79F,-0.5F,1,5,1,0.1F,1.51F,1.76F,0.89F);
            var leg_l=box(body,"leg_l",0,38,-0.5F,-0.79F,-0.5F,1,5,1,0.1F,-1.51F,1.76F,0.89F);
            box(leg_r,"foot_r",4,38,-1,-0.42F,-2.6F,2,1,4,0,0,4.14F,0);
            box(leg_l,"foot_l",16,38,-1,-0.42F,-2.6F,2,1,4,0,0,4.14F,0);
            return LayerDefinition.create(mesh,64,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=-roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*9;
            float speed=Math.min(1,s.walkAnimationSpeed*1.7F);
            float fly=s.spread,run=s.run*(1-fly),stop=s.brake*(1-fly);
            float beat=t*.76F;
            float swift=Mth.sin(1.04F*t);
            float stride=Mth.sin(1.21F*s.walkAnimationPos)*speed*(1-run)*(1-fly)*25+51*swift*run;
            float pitch=15-12*run-12*fly+9*stop;
            float reach=-45-24*run-29*fly;
            angle(body,pitch,0,2*swift*run);
            float back=s.grounded&&fly==0?s.glance*stop*(1-run):0;
            angle(neck,reach+18*Math.abs(back),38*back,0);
            angle(head,-reach-pitch-s.xRot*.43F*(1-run)+Mth.sin(t*.17F)*2,
                    Mth.lerp(Math.abs(back),Math.clamp(s.yRot,-32,32)*(1-run),Math.signum(back)*73),-8*back);
            angle(bill,-4,0,0);
            angle(crest,-34-24*stop+22*run+23*fly,0,0);
            angle(tail,-28-28*stop+23*run+20*fly,7*swift*run,0);
            float lift=5+fly*(89+51*Mth.sin(beat));
            float lag=-3+fly*27*Mth.sin(beat-.83F);
            angle(wing_r,-6,0,lift);
            angle(wing_l,-6,0,-lift);
            angle(fan_r,-83+77*fly,-10*(1-fly),lag);
            angle(fan_l,-83+77*fly,10*(1-fly),-lag);
            angle(leg_r,-pitch+stride-65*fly,0,0);
            angle(leg_l,-pitch-stride-65*fly,0,0);
            angle(foot_r,-stride-13*run-86*fly,-11,0);
            angle(foot_l,stride-13*run-86*fly,11,0);
            if(s.grounded&&fly<.1F)contact.settle(body);
        }
    }
}
