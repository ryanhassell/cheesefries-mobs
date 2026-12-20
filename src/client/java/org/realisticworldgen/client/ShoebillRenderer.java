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
import org.realisticworldgen.fabric.fauna.Shoebill;

public final class ShoebillRenderer extends MobRenderer<Shoebill,ShoebillRenderer.State,ShoebillRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"shoebill");
    private static final Identifier STANDARD=ID.withPath("textures/entity/shoebill.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,spread,tilt,gape;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public ShoebillRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.32F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Shoebill e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.spread=Mth.lerp(partial,e.spreadO,e.spread);
        s.tilt=Mth.lerp(partial,e.tiltO,e.tilt);
        s.gape=Mth.lerp(partial,e.gapeO,e.gape);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,neck,head,tuft,upper,hook,lower,tail,wing_r,wing_l,tip_r,tip_l,leg_r,leg_l,foot_r,foot_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            tuft=head.getChild("tuft");
            upper=head.getChild("upper");
            hook=upper.getChild("hook");
            lower=head.getChild("lower");
            tail=body.getChild("tail");
            wing_r=body.getChild("wing_r");
            wing_l=body.getChild("wing_l");
            tip_r=wing_r.getChild("tip_r");
            tip_l=wing_l.getChild("tip_l");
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
            var body=box(mesh.getRoot(),"body",0,0,-3.5F,-4.5F,-5,7,8,12,0,0,11,0);
            var neck=box(body,"neck",44,20,-2.5F,-5.3F,-2.81F,5,7,5,0,0,-2,-3.7F);
            var head=box(neck,"head",18,20,-3,-4.5F,-3.87F,6,6,7,0,0,-4.4F,-0.4F);
            box(head,"tuft",60,39,-1.5F,-0.1F,-1,3,1,4,0,0,-3.5F,2.1F);
            var upper=box(head,"upper",72,20,-2.5F,-2.2F,-7.9F,5,3,8,0,0,-1,-3.2F);
            box(upper,"hook",74,39,-1,-1.05F,-1.45F,2,3,2,0,0,-0.2F,-7.4F);
            box(head,"lower",98,20,-2,0.82F,-7.6F,4,1,8,0.071F,0,-1,-3.2F);
            box(body,"tail",0,39,-3,-2,-1,6,3,6,0,0,0,6);
            var wing_r=box(body,"wing_r",38,0,-0.4F,-0.6F,-1.8F,2,7,12,0,3.05F,-3.5F,-2.6F);
            var wing_l=box(body,"wing_l",66,0,-1.6F,-0.6F,-1.8F,2,7,12,0,-3.05F,-3.5F,-2.6F);
            box(wing_r,"tip_r",94,0,0.02F,-0.8F,-3.75F,1,11,8,0,1.05F,4.8F,3.1F);
            box(wing_l,"tip_l",0,20,-1.02F,-0.8F,-3.75F,1,11,8,0,-1.05F,4.8F,3.1F);
            var leg_r=box(body,"leg_r",64,20,-0.5F,-0.8F,-0.5F,1,11,1,0.23F,1.85F,2.3F,0);
            var leg_l=box(body,"leg_l",68,20,-0.5F,-0.8F,-0.5F,1,11,1,0.23F,-1.85F,2.3F,0);
            box(leg_r,"foot_r",24,39,-1.5F,-0.04F,-4,3,1,6,0,0,9.9F,0);
            box(leg_l,"foot_l",42,39,-1.5F,-0.04F,-4,3,1,6,0,0,9.9F,0);
            return LayerDefinition.create(mesh,128,64);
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
            float fly=s.spread,fall=s.tilt*(1-fly);
            float stride=Mth.sin(s.walkAnimationPos*.69F)*speed*(1-fly)*(1-fall);
            float beat=Mth.sin(.46F*t);
            float breathe=Mth.sin(.094F*t);
            float look=Math.clamp(s.yRot,-38,38)*(1-fall)*(1-fly);
            float pitch=22-17*fly-49*fall;
            angle(body,pitch,0,1.4F*stride);
            angle(neck,-31+5*fly-12*fall+.85F*breathe,look*.55F,0);
            angle(head,-3+16*fly-4*fall-.65F*s.xRot*(1-fall),look*.45F,0);
            angle(tuft,-32-13*fly+3*breathe,0,0);
            angle(upper,-9+7*s.gape,0,0);
            angle(hook,-15,0,0);
            angle(lower,-9-18*s.gape,0,0);
            angle(tail,5-9*fly+5*fall+2*beat,0,0);
            float lift=4+fly*(94+39*beat)+fall*27;
            float hinge=-91+fly*91+fall*21;
            float lag=-4+fly*23*Mth.sin(.46F*t-.87F);
            angle(wing_r,-7*fly,0,lift);
            angle(wing_l,-7*fly,0,-lift);
            angle(tip_r,hinge,0,lag);
            angle(tip_l,hinge,0,-lag);
            angle(leg_r,-pitch+21*stride-74*fly,0,0);
            angle(leg_l,-pitch-21*stride-74*fly,0,0);
            angle(foot_r,-20*stride-90*fly,-9,0);
            angle(foot_l,20*stride-90*fly,9,0);
            body.y+=fall*2.6F;
            if(s.grounded&&fly<.1F)contact.settle(body);
        }
    }
}
