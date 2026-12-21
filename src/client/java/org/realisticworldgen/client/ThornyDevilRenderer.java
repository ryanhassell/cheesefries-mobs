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
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.ThornyDevil;

public final class ThornyDevilRenderer extends MobRenderer<ThornyDevil,ThornyDevilRenderer.State,ThornyDevilRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"thorny_devil");
    private static final Identifier STANDARD=ID.withPath("textures/entity/thorny_devil.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    private final ItemModelResolver items;
    public static final class State extends LivingEntityRenderState {
        public float phase,flow;
        ItemStackRenderState drop;
        void prepareFlow(float flow) {
            this.flow=flow;
            drop=flow>0&&flow<1?new ItemStackRenderState():null;
        }
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public ThornyDevilRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.14F);
        items=context.getItemModelResolver();
        addLayer(new RenderLayer<State,Model>(this) {
            @Override public void submit(PoseStack pose,SubmitNodeCollector collector,int light,State s,float yaw,float pitch) {
                if(s.isInvisible||s.drop==null||s.drop.isEmpty())return;
                var m=getParentModel();
                pose.pushPose();
                m.body.translateAndRotate(pose);
                for(int i=0;i<2;i++) {
                    float t=Math.clamp(s.flow*1.14F-.14F*i,0,1);
                    if(t<=0||t>=1)continue;
                    pose.pushPose();
                    float side=i==0?1:-1;
                    if(t<.62F) {
                        pose.translate(side*1.95F/16,-2.29F/16,backZ(t)/16);
                    } else {
                        m.head.translateAndRotate(pose);
                        pose.translate(side*1.12F/16,-1.83F/16,headZ(t)/16);
                    }
                    float size=.069F*Math.min(1,Math.min(t,1-t)*10);
                    pose.scale(size,size,size);
                    s.drop.submit(pose,collector,light,OverlayTexture.NO_OVERLAY,s.outlineColor);
                    pose.popPose();
                }
                pose.popPose();
            }
        });
    }
    static float backZ(float t) {return Mth.lerp(t/.62F,3.62F,-4.31F);}
    static float headZ(float t) {return Mth.lerp((t-.62F)/.38F,0,-4.1F);}
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        pose.scale(.5F,.5F,.5F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(ThornyDevil e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.prepareFlow(Mth.lerp(partial,e.flowO,e.flow));
        if(s.drop!=null)items.updateForLiving(s.drop,new ItemStack(net.minecraft.world.level.block.Blocks.STAINED_GLASS.lightBlue()),ItemDisplayContext.NONE,e);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,head,crest,spur_r,spur_l,thorn_r,thorn_l,spine,front_r,front_l,hind_r,hind_l,tail,tip;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            crest=body.getChild("crest");
            spur_r=head.getChild("spur_r");
            spur_l=head.getChild("spur_l");
            thorn_r=body.getChild("thorn_r");
            thorn_l=body.getChild("thorn_l");
            spine=body.getChild("spine");
            front_r=body.getChild("front_r");
            front_l=body.getChild("front_l");
            hind_r=body.getChild("hind_r");
            hind_l=body.getChild("hind_l");
            tail=body.getChild("tail");
            tip=tail.getChild("tip");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3,-2,-5,6,4,10,0,0,19,0);
            var head=box(body,"head",32,0,-2.5F,-1.52F,-3.99F,5,3,5,0,0,-0.3F,-4.31F);
            box(body,"crest",8,22,-1.5F,-2.63F,-1.51F,3,3,3,0,0,-1.5F,-3.47F);
            box(head,"spur_r",20,22,-0.5F,-2.52F,-0.5F,1,3,1,0.13F,1.76F,-0.97F,-2.34F);
            box(head,"spur_l",24,22,-0.5F,-2.52F,-0.5F,1,3,1,0.13F,-1.76F,-0.97F,-2.34F);
            box(body,"thorn_r",28,22,-0.5F,-2.46F,-0.5F,1,3,1,0,2.44F,-1.12F,0.15F);
            box(body,"thorn_l",32,22,-0.5F,-2.46F,-0.5F,1,3,1,0,-2.44F,-1.12F,0.15F);
            box(body,"spine",36,22,-0.5F,-2.37F,-0.5F,1,3,1,0,0,-1.42F,2.67F);
            box(body,"front_r",50,14,-1,-0.61F,-1,2,5,2,0,2.39F,0.37F,-3.27F);
            box(body,"front_l",0,22,-1,-0.61F,-1,2,5,2,0,-2.39F,0.37F,-3.27F);
            box(body,"hind_r",16,14,-1,-0.43F,-1.5F,2,5,3,0,2.39F,0.59F,3.51F);
            box(body,"hind_l",26,14,-1,-0.43F,-1.5F,2,5,3,0,-2.39F,0.59F,3.51F);
            var tail=box(body,"tail",0,14,-1,-1,-0.76F,2,2,6,0,0,-0.21F,4.2F);
            box(tail,"tip",36,14,-0.5F,-0.5F,-0.52F,1,1,6,0.19F,0,0,4.67F);
            return LayerDefinition.create(mesh,64,32);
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
            float drink=Math.clamp(Math.min(s.flow*6,(1.18F-s.flow)*6),0,1);
            float stride=Mth.sin(s.walkAnimationPos*2.4F)*speed*(1-drink);
            float rock=5*Mth.sin(t*.23F)*(1-drink);
            angle(body,-4+rock,0,3*stride);
            angle(head,-12-rock-15*drink+4*Mth.sin(t*1.4F)*Math.max(0,s.flow-.74F),
                    Math.clamp(s.yRot,-25,25)*(1-drink),0);
            angle(crest,-15,0,0);
            angle(spur_r,-14,-3,-27);
            angle(spur_l,-14,3,27);
            angle(thorn_r,22,0,-40);
            angle(thorn_l,22,0,40);
            angle(spine,23,0,0);
            angle(front_r,-11+34*stride,-10,30);
            angle(front_l,-11-34*stride,10,-30);
            angle(hind_r,13-32*stride,9,27);
            angle(hind_l,13+32*stride,-9,-27);
            angle(tail,-43+32*drink-rock,8*stride,0);
            angle(tip,-28+12*drink,7*Mth.sin(t*.16F),0);
            if(s.grounded)contact.settle(body);
        }
    }
}
