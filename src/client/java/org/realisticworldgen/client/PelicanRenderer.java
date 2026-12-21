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
import org.realisticworldgen.fabric.fauna.Pelican;

public final class PelicanRenderer extends MobRenderer<Pelican,PelicanRenderer.State,PelicanRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"american_white_pelican");
    private static final Identifier STANDARD=ID.withPath("textures/entity/american_white_pelican.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,spread,dip,afloat;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public PelicanRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.44F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Pelican e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.spread=Mth.lerp(partial,e.spreadO,e.spread);
        s.dip=Mth.lerp(partial,e.dipO,e.dip);
        s.afloat=Mth.lerp(partial,e.afloatO,e.afloat);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,breast,neck,head,bill,pouch,sac,tail,wing_r,wing_l,tip_r,tip_l,leg_r,leg_l,foot_r,foot_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            breast=body.getChild("breast");
            neck=breast.getChild("neck");
            head=neck.getChild("head");
            bill=head.getChild("bill");
            pouch=head.getChild("pouch");
            sac=pouch.getChild("sac");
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
            var body=box(mesh.getRoot(),"body",0,0,-4,-4,-7,8,8,15,0,0,16,1);
            var breast=box(body,"breast",90,23,-3,-5,-3.3F,6,7,6,0,0,0,-5);
            var neck=box(breast,"neck",50,44,-2,-5.55F,-1.85F,4,7,4,0,0,-3.45F,-0.35F);
            var head=box(neck,"head",0,44,-2.5F,-3,-4.6F,5,5,7,0,0,-4.25F,0.05F);
            box(head,"bill",54,23,-1.5F,-0.74F,-14.65F,3,1,15,0.17F,0,0.2F,-3);
            var pouch=box(head,"pouch",18,23,-1.5F,-0.27F,-13.94F,3,2,15,0,0,0.7F,-3.1F);
            box(pouch,"sac",24,44,-2,-0.65F,-7.68F,4,2,9,0.138F,0,1.2F,-0.6F);
            box(body,"tail",66,44,-3.5F,-1.8F,-0.45F,7,3,6,0,0,0,6.45F);
            var wing_r=box(body,"wing_r",46,0,-0.43F,-0.75F,-1.7F,2,7,14,0,3.6F,-3,-4.8F);
            var wing_l=box(body,"wing_l",78,0,-1.57F,-0.75F,-1.7F,2,7,14,0,-3.6F,-3,-4.8F);
            box(wing_r,"tip_r",110,0,0.11F,0.56F,-3.94F,1,13,8,0,0.8F,3.64F,4.1F);
            box(wing_l,"tip_l",0,23,-1.11F,0.56F,-3.94F,1,13,8,0,-0.8F,3.64F,4.1F);
            var leg_r=box(body,"leg_r",92,44,-1.05F,-0.44F,-1,2,5,2,0,2.1F,2.6F,1);
            var leg_l=box(body,"leg_l",100,44,-0.95F,-0.44F,-1,2,5,2,0,-2.1F,2.6F,1);
            box(leg_r,"foot_r",108,44,-1.5F,-0.08F,-4.45F,3,1,5,0,0,4.36F,0);
            box(leg_l,"foot_l",0,56,-1.5F,-0.08F,-4.45F,3,1,5,0,0,4.36F,0);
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
            float fly=s.spread,dip=s.dip*(1-fly),water=s.afloat*(1-fly);
            float stride=Mth.sin(s.walkAnimationPos*.63F)*speed*(1-fly);
            float beat=Mth.sin(.329F*t);
            float breath=Mth.sin(.094F*t);
            float look=Math.clamp(s.yRot,-34,34)*(1-dip)*(1-fly);
            angle(body,8-5*fly-21*dip,0,1.8F*stride+1.4F*water*breath);
            angle(breast,-38-22*fly-9*dip,0,0);
            angle(neck,52+45*fly-23*dip+.82F*breath,look*.64F,0);
            angle(head,-24-11*fly+13*dip-.35F*s.xRot*(1-dip),look*.36F,0);
            angle(bill,-9+5*dip,0,0);
            angle(pouch,-9-15*dip,0,0);
            angle(sac,-6-9*dip,0,0);
            angle(tail,-14+10*fly+3*breath,0,0);
            float lift=3+fly*(103+40*beat)+dip*14;
            // Flight spread takes eight ticks to fade after touchdown. Brake above the bank
            // while the wrists fold and put the feet down independently of the wingbeat.
            boolean planted=s.grounded&&s.afloat==0&&fly>0;
            if(planted)lift+=fly*(1-beat)*(4+24*(1-fly));
            float hinge=-96+(planted?fly*fly:fly)*94;
            float lag=-3+fly*(26*Mth.sin(.329F*t-.96F)-9);
            angle(wing_r,-7*fly,0,lift);
            angle(wing_l,-7*fly,0,-lift);
            angle(tip_r,hinge,0,lag);
            angle(tip_l,hinge,0,-lag);
            float kick=stride*21+water*26*Mth.sin(.244F*t);
            float trail=planted?0:fly;
            float leg=planted?-8+5*fly:-8;
            angle(leg_r,leg+kick-64*trail-22*water,0,0);
            angle(leg_l,leg-kick-64*trail-22*water,0,0);
            angle(foot_r,-kick*.76F-97*trail-33*water,-12,0);
            angle(foot_l,kick*.76F-97*trail-33*water,12,0);
            body.y+=water*(.42F*breath+.65F);
            if(planted||s.grounded&&water<.1F&&fly<.1F)contact.settle(body);
        }
    }
}
