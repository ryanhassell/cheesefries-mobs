package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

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
import org.realisticworldgen.fabric.fauna.Hornbill;

public final class HornbillRenderer extends MobRenderer<Hornbill,HornbillRenderer.State,HornbillRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"rhinoceros_hornbill");
    private static final Identifier STANDARD=ID.withPath("textures/entity/rhinoceros_hornbill.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    private final ItemModelResolver items;
    private final ModelPart chick=receiver();
    public static final class State extends LivingEntityRenderState {
        ItemStackRenderState fruit,mud,shade;
        public float phase,fly,offer,receive;
        public boolean landed,carrying,hollow;
        public BlockPos tree;
        public Direction opening;
        public int action;

        void prepareNest(BlockPos nest,boolean carrying) {
            tree=nest;
            this.carrying=carrying;
            mud=tree!=null?new ItemStackRenderState():null;
            shade=tree!=null&&!hollow?new ItemStackRenderState():null;
            fruit=tree!=null&&(carrying||taking())?new ItemStackRenderState():null;
        }
        boolean taking() {return hollow&&receive>0&&action==Hornbill.EMPTY;}
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public HornbillRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.28F);
        items=context.getItemModelResolver();
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Hornbill e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.offer=Mth.lerp(partial,e.offerO,e.offer);
        s.fly=Mth.lerp(partial,e.spreadO,e.spread);
        s.landed=e.onGround();
        s.opening=e.opening();
        s.action=e.stage();
        s.hollow=e.atHollow();
        s.receive=s.hollow?Mth.lerp(partial,e.receiveO,e.receive):0;
        s.prepareNest(e.nest(),e.carrying());
        if(s.tree!=null) {
            items.updateForLiving(s.mud,new ItemStack(Items.PACKED_MUD),ItemDisplayContext.NONE,e);
            if(s.shade!=null)items.updateForLiving(s.shade,new ItemStack(Items.COAL_BLOCK),ItemDisplayContext.NONE,e);
            if(s.fruit!=null)items.updateForLiving(s.fruit,new ItemStack(Items.SWEET_BERRIES),ItemDisplayContext.NONE,e);
        }
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    @Override public void submit(State s,PoseStack pose,SubmitNodeCollector collector,CameraRenderState camera) {
        super.submit(s,pose,collector,camera);
        if(s.isInvisible||s.tree==null||s.mud==null)return;
        int dx=s.opening.getStepX(),dz=s.opening.getStepZ();
        double x=s.tree.getX()+.5-s.x,z=s.tree.getZ()+.5-s.z,y=s.tree.getY()+.5-s.y;
        pose.pushPose();
        pose.translate(x+dx*.53,y,z+dz*.53);
        if(dx!=0)pose.rotate(Axis.YP.rotationDegrees(90));
        if(s.shade!=null)prop(s.shade,pose,collector,s,0,0,.49F,.39F,.09F);
        for(int sign:new int[]{-1,1}) {
            prop(s.mud,pose,collector,s,sign*.266,0,.192F,.46F,.14F);
            prop(s.mud,pose,collector,s,0,sign*.24,.61F,.205F,.156F);
        }
        pose.popPose();
        if(s.hollow&&s.receive>0) {
            for(int i=0;i<2;i++) {
                pose.pushPose();
                pose.translate(x,y,z);
                reach(pose,s.opening,s.receive,s.taking(),i==1);
                collector.order(1).submitModelPart(chick.getChild(i==0?"upper":"lower"),pose,
                        RenderTypes.entityCutout(STANDARD),s.lightCoords,OverlayTexture.NO_OVERLAY,null);
                pose.popPose();
            }
        }
        if(s.fruit!=null) {
            float yaw=s.bodyRot*Mth.DEG_TO_RAD;
            float through=s.taking()?1:s.action==Hornbill.PASS?s.offer:0;
            double depth=s.taking()?fruitDepth(s.receive):.58;
            float size=.239F*(s.taking()?s.receive:1);
            pose.pushPose();
            pose.translate(Mth.lerp(through,-Mth.sin(yaw)*1.08,x+dx*depth),Mth.lerp(through,.682,y),
                    Mth.lerp(through,Mth.cos(yaw)*1.08,z+dz*depth));
            pose.rotate(Axis.YP.rotationDegrees(90-s.bodyRot));
            pose.scale(size,size,size);
            s.fruit.submit(pose,collector,s.lightCoords,OverlayTexture.NO_OVERLAY,0);
            pose.popPose();
        }
    }
    // A small bill uses the adult texture, independently posed at the actual hollow mouth.
    static ModelPart receiver() {
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("upper",CubeListBuilder.create().texOffs(34,18)
                .addBox(-1.5F,-1.5F,-8.1F,3,2,9),PartPose.ZERO);
        mesh.getRoot().addOrReplaceChild("lower",CubeListBuilder.create().texOffs(98,18)
                .addBox(-1,.46F,-7.74F,2,1,8,new CubeDeformation(.083F)),PartPose.ZERO);
        return LayerDefinition.create(mesh,128,64).bakeRoot();
    }
    static double fruitDepth(float reach) {return .39+.19*reach;}
    static void reach(PoseStack pose,Direction face,float reach,boolean taking,boolean lower) {
        double distance=.17+.16*reach;
        pose.translate(face.getStepX()*distance,0,face.getStepZ()*distance);
        pose.rotate(Axis.YP.rotationDegrees(180-face.toYRot()));
        pose.scale(-.64F,-.64F,.64F);
        float gape=taking?3:11;
        pose.rotate(Axis.XP.rotationDegrees((lower?gape:-gape)*reach));
    }
    private static void prop(ItemStackRenderState item,PoseStack pose,SubmitNodeCollector collector,State s,
            double x,double y,float width,float height,float depth) {
        pose.pushPose();
        pose.translate(x,y,0);
        pose.scale(width,height,depth);
        item.submit(pose,collector,s.lightCoords,OverlayTexture.NO_OVERLAY,0);
        pose.popPose();
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,neck,head,upper,lower,casque,horn,tail,wing_r,wing_l,tip_r,tip_l,leg_r,leg_l,foot_r,foot_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            upper=head.getChild("upper");
            lower=head.getChild("lower");
            casque=head.getChild("casque");
            horn=casque.getChild("horn");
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
            var body=box(mesh.getRoot(),"body",0,0,-3,-3.8F,-5,6,7,11,0,0,16,0);
            var neck=box(body,"neck",80,18,-2,-4.8F,-2.1F,4,6,5,0,0,-2.3F,-3.7F);
            var head=box(neck,"head",58,18,-2.5F,-2.7F,-3.9F,5,5,6,0,0,-3.7F,-0.4F);
            box(head,"upper",34,18,-1.5F,-1.5F,-8.1F,3,2,9,0,0,0,-3.1F);
            box(head,"lower",98,18,-1,-0.14F,-7.74F,2,1,8,0.083F,0,0.6F,-3.2F);
            var casque=box(head,"casque",0,32,-1.5F,-1.4F,-4.2F,3,2,6,0.11F,0,-1.55F,-3.5F);
            box(casque,"horn",62,32,-1,-1.25F,-3.05F,2,2,4,0,0,-0.75F,-3.2F);
            box(body,"tail",0,18,-2.5F,-1,-0.7F,5,2,12,0,0,0,4.9F);
            var wing_r=box(body,"wing_r",34,0,-0.42F,-0.6F,-1.55F,2,6,11,0,2.6F,-2.7F,-3.1F);
            var wing_l=box(body,"wing_l",60,0,-1.58F,-0.6F,-1.55F,2,6,11,0,-2.6F,-2.7F,-3.1F);
            box(wing_r,"tip_r",86,0,-0.24F,-0.75F,-2.85F,1,9,7,0,1.05F,4.35F,3.2F);
            box(wing_l,"tip_l",102,0,-0.76F,-0.75F,-2.85F,1,9,7,0,-1.05F,4.35F,3.2F);
            var leg_r=box(body,"leg_r",18,32,-0.95F,-0.65F,-1,2,6,2,0,1.55F,2,0);
            var leg_l=box(body,"leg_l",26,32,-1.05F,-0.65F,-1,2,6,2,0,-1.55F,2,0);
            box(leg_r,"foot_r",34,32,-1.1F,0.02F,-2.8F,2,1,5,0,0,5.1F,0);
            box(leg_l,"foot_l",48,32,-0.9F,0.02F,-2.8F,2,1,5,0,0,5.1F,0);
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
            float f=s.fly,ground=1-f;
            float beat=Mth.sin(t*.48F);
            float step=Mth.sin(s.walkAnimationPos*1.6F)*s.walkAnimationSpeed*ground;
            float breath=Mth.sin(t*.11F);
            float look=Math.clamp(s.yRot,-39,39)*ground;
            float lift=s.action==Hornbill.PICK?1:0;
            angle(body,18-14*f+breath*ground,0,4*step);
            angle(neck,-37-24*f+2*breath*ground+lift*23,look*.66F,0);
            angle(head,19+37*f-ground*s.xRot*.48F+lift*16+4*s.offer,look*.34F,0);
            angle(casque,12,0,0);
            angle(horn,98,0,0);
            angle(upper,-6,0,0);
            angle(lower,-5-(s.carrying?12:0)-10*s.offer-18*lift,0,0);
            angle(tail,10-8*f+5*step+f*beat*3,breath*3,0);
            float flap=4+f*(88+48*beat);
            float wrist=5+f*(10+17*Mth.sin(t*.48F-.68F));
            angle(wing_r,-6*f,0,flap);
            angle(wing_l,-6*f,0,-flap);
            angle(tip_r,-96*ground,0,-wrist);
            angle(tip_l,-96*ground,0,wrist);
            angle(leg_r,-18-54*f+36*step,0,0);
            angle(leg_l,-18-54*f-36*step,0,0);
            angle(foot_r,-24*step,-7,0);
            angle(foot_l,24*step,7,0);
            if(s.landed)contact.settle(body);
        }
    }
}
