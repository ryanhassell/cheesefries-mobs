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
import org.realisticworldgen.fabric.fauna.Kakapo;

public final class KakapoRenderer extends MobRenderer<Kakapo,KakapoRenderer.State,KakapoRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"kakapo");
    private static final Identifier STANDARD=ID.withPath("textures/entity/kakapo.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float climb,fly,phase;
        public boolean landed;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public KakapoRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.22F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Kakapo e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.climb=Mth.lerp(partial,e.climbO,e.climb);
        s.fly=Mth.lerp(partial,e.spreadO,e.spread);
        s.landed=e.onGround();
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,head,bill,tail,wing_r,wing_l,tip_r,tip_l,leg_r,leg_l,foot_r,foot_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            bill=head.getChild("bill");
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
            var body=box(mesh.getRoot(),"body",0,0,-3,-2.85F,-4.55F,6,6,9,0,0,18.45F,0);
            var head=box(body,"head",20,15,-2.5F,-2.81F,-3.78F,5,5,5,0,0,-0.5F,-3.22F);
            var bill=box(head,"bill",0,35,-1,-0.77F,-1.87F,2,1,2,0,0,0.4F,-3.26F);
            box(bill,"hook",8,35,-0.5F,-0.02F,-1.69F,1,1,1,0,0,0,0);
            box(body,"tail",40,15,-2,-1.2F,-0.35F,4,2,7,0,0,0.2F,3.2F);
            var wing_r=box(body,"wing_r",30,0,-0.43F,-0.45F,-1.3F,2,4,8,0,2.65F,-2.15F,-2.4F);
            var wing_l=box(body,"wing_l",0,15,-1.57F,-0.45F,-1.3F,2,4,8,0,-2.65F,-2.15F,-2.4F);
            box(wing_r,"tip_r",0,27,-0.18F,-0.35F,-0.5F,1,3,5,0,0.47F,3.05F,3.85F);
            box(wing_l,"tip_l",12,27,-0.82F,-0.35F,-0.5F,1,3,5,0,-0.47F,3.05F,3.85F);
            var leg_r=box(body,"leg_r",24,27,-0.9F,-0.65F,-0.8F,2,4,2,0,1.45F,1.55F,0);
            var leg_l=box(body,"leg_l",32,27,-1.1F,-0.65F,-0.8F,2,4,2,0,-1.45F,1.55F,0);
            box(leg_r,"foot_r",40,27,-0.93F,-0.24F,-2.6F,2,1,4,0,0,3.27F,0);
            box(leg_l,"foot_l",52,27,-1.07F,-0.24F,-2.6F,2,1,4,0,0,3.27F,0);
            return LayerDefinition.create(mesh,64,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=-roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*8;
            float glide=s.fly,climb=s.climb*(1-glide),ground=1-glide-climb;
            float step=Mth.sin(s.walkAnimationPos*2.36F)*s.walkAnimationSpeed*ground;
            float pull=Mth.sin(s.ageInTicks*.57F)*climb;
            float beat=Mth.sin(t*.74F);
            float breath=Mth.sin(t*.09F);
            float pitch=12+7*glide+(62+4*pull)*climb+breath*ground;
            angle(body,pitch,0,step*6+pull*4+glide*breath*.6F);
            if(!s.landed)body.y-=1.25F*climb;
            angle(head,-14-31*glide+9*pull+7*step-s.xRot*.44F,Math.clamp(s.yRot,-28,28)*ground,breath*3);
            angle(bill,-22-5*pull,0,0);
            angle(tail,9-30*glide-10*climb+6*step,breath*4,0);
            float fan=6+glide*(85+15*beat)+10*climb;
            float primary=-41+41*glide;
            float fold=6+glide*(9+15*Mth.sin(t*.74F-.4F));
            angle(wing_r,4*ground,0,fan);
            angle(wing_l,4*ground,0,-fan);
            angle(tip_r,primary,0,-fold);
            angle(tip_l,primary,0,fold);
            float reach=39*step+25*pull;
            angle(leg_r,-12+reach-27*glide,0,0);
            angle(leg_l,-12-reach-27*glide,0,0);
            angle(foot_r,-reach*.72F,-9,0);
            angle(foot_l,reach*.72F,9,0);
            if(s.landed)contact.settle(body);
        }
    }
}
