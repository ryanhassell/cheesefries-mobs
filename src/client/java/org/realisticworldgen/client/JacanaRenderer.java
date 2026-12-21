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
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Jacana;

public final class JacanaRenderer extends AgeableMobRenderer<Jacana,JacanaRenderer.State,JacanaRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"african_jacana");
    private static final Identifier STANDARD=ID.withPath("textures/entity/african_jacana.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    private static final Identifier STRIPES=ID.withPath("textures/entity/african_jacana_chick.png");
    private static final ModelLayerLocation YOUNG=new ModelLayerLocation(ID,"chick");
    public static final class State extends LivingEntityRenderState {
        public float phase,shelter,spread,splay;
        public boolean grounded,carried;
    }
    static void registerLayers() {
        ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);
        ModelLayerRegistry.registerModelLayer(YOUNG,Model::chick);
    }
    public JacanaRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),new Model(context.bakeLayer(YOUNG)),.19F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.isBaby?STRIPES:STANDARD;}
    @Override public void extractRenderState(Jacana e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.shelter=Mth.lerp(partial,e.shelterO,e.shelter);
        s.spread=Mth.lerp(partial,e.spreadO,e.spread);
        s.splay=Mth.lerp(partial,e.splayO,e.splay);
        s.carried=e.getVehicle() instanceof Jacana;
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final boolean young;
        final ModelPart body,neck,head,bill,tail,wing_r,wing_l,tip_r,tip_l,leg_r,leg_l,foot_r,foot_l,outer_r,outer_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            young=!body.hasChild("neck");
            neck=young?null:body.getChild("neck");
            head=(young?body:neck).getChild("head");
            bill=head.getChild("bill");
            tail=young?null:body.getChild("tail");
            wing_r=young?null:body.getChild("wing_r");
            wing_l=young?null:body.getChild("wing_l");
            tip_r=young?null:wing_r.getChild("tip_r");
            tip_l=young?null:wing_l.getChild("tip_l");
            leg_r=body.getChild("leg_r");
            leg_l=body.getChild("leg_l");
            foot_r=leg_r.getChild("foot_r");
            foot_l=leg_l.getChild("foot_l");
            outer_r=foot_r.getChild("outer_r");
            outer_l=foot_l.getChild("outer_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2,-2,-4,4,4,8,0,0,17,0);
            var neck=box(body,"neck",52,12,-1.5F,-3.65F,-1.51F,3,5,3,0,0,-0.88F,-2.73F);
            var head=box(neck,"head",8,22,-1.5F,-2.22F,-2.25F,3,3,4,0.129F,0,-2.52F,-0.03F);
            box(head,"bill",36,22,-0.5F,-0.5F,-3.86F,1,1,4,0,0,-0.44F,-1.83F);
            box(body,"tail",22,22,-1.5F,-0.29F,-0.54F,3,1,4,0.15F,0,-0.2F,3.21F);
            var wing_r=box(body,"wing_r",24,0,-0.21F,-0.94F,-0.72F,1,4,7,0,1.73F,-1.47F,-2.44F);
            var wing_l=box(body,"wing_l",40,0,-0.79F,-0.94F,-0.72F,1,4,7,0,-1.73F,-1.47F,-2.44F);
            box(wing_r,"tip_r",0,12,-0.24F,-0.9F,-0.83F,1,6,4,0,0.42F,2.43F,3.07F);
            box(wing_l,"tip_l",10,12,-0.76F,-0.9F,-0.83F,1,6,4,0,-0.42F,2.43F,3.07F);
            var leg_r=box(body,"leg_r",0,22,-0.5F,-1.77F,-0.5F,1,7,1,0,1.16F,0.74F,0.66F);
            var leg_l=box(body,"leg_l",4,22,-0.5F,-1.77F,-0.5F,1,7,1,0,-1.16F,0.74F,0.66F);
            var foot_r=box(leg_r,"foot_r",20,12,-0.5F,-0.55F,-4.44F,1,1,7,0.047F,0,5.39F,0);
            var foot_l=box(leg_l,"foot_l",36,12,-0.5F,-0.55F,-4.44F,1,1,7,0.047F,0,5.39F,0);
            box(foot_r,"outer_r",46,22,-0.5F,-0.72F,-3.57F,1,1,4,0,0,0,0);
            box(foot_l,"outer_l",0,30,-0.5F,-0.72F,-3.57F,1,1,4,0,0,0,0);
            return LayerDefinition.create(mesh,64,64);
        }
        static LayerDefinition chick() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-1.5F,-1.5F,-2.5F,3,3,5,0,0,18.49F,0);
            var head=box(body,"head",16,0,-1.5F,-1.58F,-1.45F,3,3,3,0.106F,0,-0.44F,-3.13F);
            box(head,"bill",16,14,-0.5F,-0.62F,-1.98F,1,1,2,0,0,0.44F,-0.93F);
            var leg_r=box(body,"leg_r",24,8,-0.5F,-0.55F,-0.5F,1,5,1,0,0.84F,0.85F,-0.31F);
            var leg_l=box(body,"leg_l",28,8,-0.5F,-0.45F,-0.5F,1,5,1,0,-0.84F,0.85F,1.19F);
            var foot_r=box(leg_r,"foot_r",0,8,-0.5F,-0.5F,-2.88F,1,1,5,0.038F,0,4.14F,0);
            var foot_l=box(leg_l,"foot_l",12,8,-0.5F,-0.5F,-2.88F,1,1,5,0.038F,0,4.24F,0);
            box(foot_r,"outer_r",0,14,-0.5F,-0.595F,-2.32F,1,1,3,0.004F,0,0,0);
            box(foot_l,"outer_l",8,14,-0.5F,-0.595F,-2.32F,1,1,3,0.004F,0,0,0);
            return LayerDefinition.create(mesh,32,32);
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
            float stride=Mth.sin(s.walkAnimationPos*.91F)*speed;
            float look=Math.clamp(s.yRot,-32,32);
            float breath=Mth.sin(t*.15F);
            float pad=s.grounded&&!s.carried?s.splay*(1-s.spread)*(1-s.shelter):0;
            body.skipDraw=false;
            head.visible=true;
            if(young) {
                float kick=s.carried?Mth.sin(t*.31F)*13:stride*24;
                float fold=s.carried?1:0;
                angle(body,-4-5*fold,0,2*stride);
                angle(head,-8-9*fold+(1-fold)*breath,look*.68F+17*fold,0);
                angle(bill,-9,0,0);
                angle(leg_r,4+kick-23*fold,0,8);
                angle(leg_l,4-kick+13*fold,0,-8);
                angle(foot_r,-kick*.82F-27*fold,-13-4*fold-13*pad,-8);
                angle(foot_l,kick*.82F-51*fold,13+6*fold+13*pad,8);
                angle(outer_r,0,-53-6*pad,0);
                angle(outer_l,0,53+6*pad,0);
                if(s.carried) {
                    body.skipDraw=true;
                    head.visible=false;
                } else if(s.grounded)contact.settle(body);
                return;
            }
            float fly=s.spread,hold=s.shelter*(1-fly);
            float beat=Mth.sin(.62F*t);
            float step=24*stride*(1-fly);
            angle(body,16-13*fly,0,2.1F*stride);
            angle(neck,-33-35*fly+1.2F*breath,look*.31F,0);
            angle(head,13+55*fly-17*hold-s.xRot*.39F,look*.66F,0);
            angle(bill,-8,0,0);
            angle(tail,-22+3*breath,0,0);
            float open=6+fly*(94+55*beat)+hold*(29+2*breath)+12*pad;
            float hinge=-93+93*fly+14*hold;
            float lag=4+fly*(-10+31*Mth.sin(.62F*t-.84F))-26*hold;
            angle(wing_r,-5-7*fly-3*hold,0,open);
            angle(wing_l,-5-7*fly-3*hold,0,-open);
            angle(tip_r,hinge,0,lag);
            angle(tip_l,hinge,0,-lag);
            angle(leg_r,-16-65*fly+step,0,8-3*fly);
            angle(leg_l,-16-65*fly-step,0,-8+3*fly);
            angle(foot_r,-101*fly-step*.89F,-14+10*fly-13*pad,-8+8*fly);
            angle(foot_l,-101*fly+step*.89F,14-10*fly+13*pad,8-8*fly);
            angle(outer_r,0,-49+32*fly-8*pad,0);
            angle(outer_l,0,49-32*fly+8*pad,0);
            if(s.grounded&&fly<.1F)contact.settle(body);
        }
    }
}
