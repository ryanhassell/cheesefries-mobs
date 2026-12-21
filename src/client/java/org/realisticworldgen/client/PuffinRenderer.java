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
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Puffin;

public final class PuffinRenderer extends MobRenderer<Puffin,PuffinRenderer.State,PuffinRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"atlantic_puffin");
    private static final Identifier STANDARD=ID.withPath("textures/entity/atlantic_puffin.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    private static final Identifier BROWN=ID.withPath("textures/entity/atlantic_puffin_brown.png");
    private final ItemModelResolver items;
    public static final class State extends LivingEntityRenderState {
        public float phase,fly,spread,plunge,bow;
        public boolean grounded,brown;
        public int count;
        ItemStackRenderState meal;
        void prepareMeal(int count) {
            this.count=count;
            meal=count>0?new ItemStackRenderState():null;
        }
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public PuffinRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.22F);
        items=context.getItemModelResolver();
        addLayer(new RenderLayer<State,Model>(this) {
            @Override public void submit(PoseStack pose,SubmitNodeCollector collector,int light,State s,float yaw,float pitch) {
                if(s.isInvisible||s.meal==null||s.meal.isEmpty())return;
                Model m=getParentModel();
                pose.pushPose();
                m.body.translateAndRotate(pose);
                m.head.translateAndRotate(pose);
                m.bill.translateAndRotate(pose);
                for(int i=0;i<s.count;i++) {
                    pose.pushPose();
                    pose.translate(0,(1.22F+.13F*i)/16F,(-1.02F-.79F*i)/16F);
                    pose.rotateDegrees(Axis.YP,18);
                    pose.rotateDegrees(Axis.ZP,133+i*4);
                    pose.scale(.37F,.37F,.37F);
                    s.meal.submit(pose,collector,light,OverlayTexture.NO_OVERLAY,s.outlineColor);
                    pose.popPose();
                }
                pose.popPose();
            }
        });
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.brown?BROWN:STANDARD;}
    @Override public void extractRenderState(Puffin e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.fly=Mth.lerp(partial,e.flyO,e.fly);
        s.spread=Mth.lerp(partial,e.spreadO,e.spread);
        s.plunge=Mth.lerp(partial,e.plungeO,e.plunge);
        s.bow=Mth.lerp(partial,e.bowO,e.bow);
        s.brown=org.realisticworldgen.fabric.fauna.RareCoat.present(e.getUUID());
        s.prepareMeal(e.fish());
        if(s.meal!=null)items.updateForLiving(s.meal,new ItemStack(Items.COD),ItemDisplayContext.NONE,e);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,head,bill,tip,tail,wing_r,wing_l,fan_r,fan_l,leg_r,leg_l,foot_r,foot_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            bill=head.getChild("bill");
            tip=bill.getChild("tip");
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
            var body=box(mesh.getRoot(),"body",0,0,-3,-3.5F,-4.5F,6,7,9,0,0,17.5F,0);
            var head=box(body,"head",38,16,-2.5F,-4.3F,-2.98F,5,5,5,0,0,-1.69F,-3.85F);
            var bill=box(head,"bill",44,29,-1,-1.57F,-1.69F,2,3,2,0.136F,0,-1.23F,-2.67F);
            box(bill,"tip",0,34,-1,-0.96F,-1.7F,2,2,2,0,0,-0.17F,-1.46F);
            box(body,"tail",0,29,-2,-0.35F,-0.54F,4,1,4,0.187F,0,-1.29F,4.01F);
            var wing_r=box(body,"wing_r",30,0,-0.11F,-0.81F,-0.86F,1,5,8,0.25F,2.58F,-2.36F,-2.65F);
            var wing_l=box(body,"wing_l",0,16,-0.89F,-0.81F,-0.86F,1,5,8,0.25F,-2.58F,-2.36F,-2.65F);
            box(wing_r,"fan_r",18,16,-0.03F,-0.45F,-1.57F,1,8,4,0,0.39F,3.27F,1.09F);
            box(wing_l,"fan_l",28,16,-0.97F,-0.45F,-1.57F,1,8,4,0,-0.39F,3.27F,1.09F);
            var leg_r=box(body,"leg_r",52,29,-0.5F,-0.86F,-0.5F,1,4,1,0.221F,1.77F,2.17F,1.61F);
            var leg_l=box(body,"leg_l",56,29,-0.5F,-0.86F,-0.5F,1,4,1,0.221F,-1.77F,2.17F,1.61F);
            box(leg_r,"foot_r",16,29,-1.5F,-0.43F,-3.24F,3,1,4,0,0,3.22F,0);
            box(leg_l,"foot_l",30,29,-1.5F,-0.43F,-3.24F,3,1,4,0,0,3.22F,0);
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
            float fly=Math.max(s.fly,s.spread),dive=s.plunge,bow=s.bow;
            float stride=Mth.sin(s.walkAnimationPos*.88F)*speed*(1-fly);
            float breath=Mth.sin(.086F*t);
            float pitch=37-33*fly-42*dive-27*bow;
            angle(body,pitch,0,3*stride);
            angle(head,-37+30*fly-7*dive+5*bow-.54F*s.xRot*(1-fly)*(1-bow)+1.5F*breath,
                    Math.clamp(s.yRot,-36,36)*(1-fly)*(1-bow),0);
            angle(bill,-7-8*bow,0,0);
            angle(tip,-22,0,0);
            angle(tail,-4+3*breath-8*dive,0,0);
            float beat=.81F*t;
            float stroke=6+fly*(87+54*Mth.sin(beat))-11*dive;
            float lag=-2+fly*(3+24*Mth.sin(beat-.89F));
            angle(wing_r,-4-2*fly,0,stroke);
            angle(wing_l,-4-2*fly,0,-stroke);
            angle(fan_r,-84+77*fly,-13*(1-fly),lag);
            angle(fan_l,-84+77*fly,13*(1-fly),-lag);
            angle(leg_r,-37-38*fly-11*dive+27*stride+27*bow,0,0);
            angle(leg_l,-37-38*fly-11*dive-27*stride+27*bow,0,0);
            angle(foot_r,-85*fly-3*dive-22*stride,-14+6*fly,0);
            angle(foot_l,-85*fly-3*dive+22*stride,14-6*fly,0);
            if(s.grounded&&fly<.08F)contact.settle(body);
        }
    }
}
