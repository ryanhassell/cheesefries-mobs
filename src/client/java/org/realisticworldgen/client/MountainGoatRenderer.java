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
import org.realisticworldgen.fabric.fauna.MountainGoat;

public final class MountainGoatRenderer extends AgeableMobRenderer<MountainGoat,MountainGoatRenderer.State,MountainGoatRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"mountain_goat");
    private static final Identifier STANDARD=ID.withPath("textures/entity/mountain_goat.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    private static final Identifier KID=ID.withPath("textures/entity/mountain_goat_kid.png");
    private static final ModelLayerLocation YOUNG=new ModelLayerLocation(ID,"kid");
    public static final class State extends LivingEntityRenderState {
        public float phase,lean,spring;
        public boolean grounded;
    }
    static void registerLayers() {
        ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);
        ModelLayerRegistry.registerModelLayer(YOUNG,Model::kid);
    }
    public MountainGoatRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),new Model(context.bakeLayer(YOUNG)),.39F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.isBaby?KID:STANDARD;}
    @Override public void extractRenderState(MountainGoat e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.lean=Mth.lerp(partial,e.leanO,e.lean);
        s.spring=Mth.lerp(partial,e.springO,e.spring);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final boolean young;
        final ModelPart body,shoulder,neck,head,jaw,beard,ear_r,ear_l,horn_r,horn_l,tail,fore_r,fore_l,hind_r,hind_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            young=!body.hasChild("shoulder");
            shoulder=young?null:body.getChild("shoulder");
            neck=(young?body:shoulder).getChild("neck");
            head=neck.getChild("head");
            jaw=head.getChild("jaw");
            beard=young?null:head.getChild("beard");
            ear_r=head.getChild("ear_r");
            ear_l=head.getChild("ear_l");
            horn_r=young?null:head.getChild("horn_r");
            horn_l=young?null:head.getChild("horn_l");
            tail=body.getChild("tail");
            fore_r=body.getChild("fore_r");
            fore_l=body.getChild("fore_l");
            hind_r=body.getChild("hind_r");
            hind_l=body.getChild("hind_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-4.5F,-5,-7.5F,9,10,16,0,0,11,0);
            var shoulder=box(body,"shoulder",50,0,-5,-5.65F,-5.34F,10,10,9,0,0,-1,-4);
            var neck=box(shoulder,"neck",0,26,-3.5F,-6.52F,-3.4F,7,9,7,0,0,-1.18F,-3.43F);
            var head=box(neck,"head",28,26,-3,-3.3F,-6.5F,6,7,8,0,0,-4.66F,-0.43F);
            box(head,"jaw",80,26,-2,-1.32F,-4.07F,4,4,5,0,0,1.54F,-5.29F);
            box(head,"beard",98,26,-1.5F,-0.75F,-1.17F,3,5,3,0,0,3.11F,-5.48F);
            box(head,"ear_r",14,42,-0.5F,-3.41F,-1,1,4,2,0.1F,2.47F,-1.71F,-1.9F);
            box(head,"ear_l",20,42,-0.5F,-3.41F,-1,1,4,2,0.1F,-2.47F,-1.71F,-1.9F);
            box(head,"horn_r",110,26,-0.5F,-5.39F,-0.5F,1,6,1,0.18F,1.64F,-2.66F,-2.58F);
            box(head,"horn_l",114,26,-0.5F,-5.39F,-0.5F,1,6,1,0.18F,-1.64F,-2.66F,-2.58F);
            box(body,"tail",0,42,-1.5F,-1,-0.6F,3,2,4,0,0,-2.51F,7.63F);
            box(body,"fore_r",56,26,-1.5F,-1.64F,-1.5F,3,12,3,0,2.78F,2.64F,-5.11F);
            box(body,"fore_l",68,26,-1.5F,-1.64F,-1.5F,3,12,3,0,-2.78F,2.64F,-5.11F);
            box(body,"hind_r",88,0,-2,-2.3F,-2,4,13,4,0,2.36F,2.3F,5.84F);
            box(body,"hind_l",104,0,-2,-2.3F,-2,4,13,4,0,-2.36F,2.3F,5.84F);
            return LayerDefinition.create(mesh,128,64);
        }
        static LayerDefinition kid() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2.5F,-3,-5,5,6,10,0,0,16,0);
            var neck=box(body,"neck",0,16,-2,-3.93F,-2.23F,4,6,4,0,0,-1.16F,-3.68F);
            var head=box(neck,"head",32,16,-2,-1.96F,-3.59F,4,4,5,0.19F,0,-2.24F,-0.37F);
            box(head,"jaw",50,16,-1.5F,-0.37F,-2.8F,3,2,3,0,0,0.66F,-2.75F);
            box(head,"ear_r",10,26,-0.5F,-2.16F,-0.96F,1,3,2,0.1F,1.85F,-1.7F,-0.95F);
            box(head,"ear_l",16,26,-0.5F,-2.16F,-0.96F,1,3,2,0.1F,-1.85F,-1.7F,-0.95F);
            box(body,"tail",0,26,-1,-1,-0.38F,2,2,3,0,0,-1.82F,4.34F);
            box(body,"fore_r",16,16,-1,-1.33F,-1,2,8,2,0,1.32F,1.33F,-3.16F);
            box(body,"fore_l",24,16,-1,-1.33F,-1,2,8,2,0,-1.32F,1.33F,-3.16F);
            box(body,"hind_r",30,0,-1,-1.28F,-1.5F,2,8,3,0,1.3F,1.28F,3.23F);
            box(body,"hind_l",40,0,-1,-1.28F,-1.5F,2,8,3,0,-1.3F,1.28F,3.23F);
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
            float rise=s.spring,side=s.lean,edge=Math.abs(side);
            float beat=Mth.sin(s.walkAnimationPos*(young?.97F:.71F));
            float stride=beat*speed*(1-edge)*(1-rise);
            float cross=side*beat*(1-rise);
            float twitch=Mth.sin(t*.79F)*Math.max(0,Mth.sin(.113F*t)-.79F)*43;
            angle(body,17*rise,0,4*side);
            if(!young) {
                angle(shoulder,14+.42F*Mth.sin(.14F*t),0,0);
                angle(beard,21-14*rise+5*stride+3*Mth.sin(.29F*t),0,2*cross);
            }
            angle(neck,(young?-32:-51)-(young?23:25)*rise+.83F*Mth.sin(.082F*t),0,0);
            angle(head,(young?19:17)+(young?11:17)*rise-19*edge-.56F*s.xRot*(1-edge),
                    Math.clamp(s.yRot,-34,34)*(1-edge)-24*side,-5*side);
            angle(ear_r,0,young?4:-18,(young?-20:-63)+twitch);
            angle(ear_l,0,young?-4:18,(young?24:63)-.36F*twitch);
            angle(tail,(young?-16:-27)-28*rise+4*Mth.sin(.14F*t),6*stride,0);
            angle(fore_r,29*stride+(young?35:28)*rise+8*Math.max(0,-cross),0,-5*side-7*cross);
            angle(fore_l,-29*stride+(young?18:14)*rise+16*Math.max(0,cross),0,5*side+11*cross);
            angle(hind_r,-27*stride-57*rise-6*cross,0,3*side+9*cross);
            angle(hind_l,27*stride-46*rise+8*cross,0,3*side-9*cross);
            if(s.grounded)contact.settle(body);
        }
    }
}
