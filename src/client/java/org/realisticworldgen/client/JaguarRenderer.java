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
import org.realisticworldgen.fabric.fauna.Jaguar;

public final class JaguarRenderer extends MobRenderer<Jaguar,JaguarRenderer.State,JaguarRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"jaguar");
    private static final Identifier STANDARD=ID.withPath("textures/entity/jaguar.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    private static final Identifier BLACK=ID.withPath("textures/entity/jaguar_black.png");
    public static final class State extends LivingEntityRenderState {
        public boolean black,grounded;
        public float phase,crouch,stretch,paddle;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public JaguarRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.48F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.black?BLACK:STANDARD;}
    @Override public void extractRenderState(Jaguar e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.black=org.realisticworldgen.fabric.fauna.RareCoat.present(e.getUUID());
        s.crouch=Mth.lerp(partial,e.crouchO,e.crouch);
        s.stretch=Mth.lerp(partial,e.stretchO,e.stretch);
        s.paddle=Mth.lerp(partial,e.paddleO,e.paddle);
        s.grounded=e.onGround();
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,neck,head,muzzle,ear_r,ear_l,fore_r,fore_l,paw_r,paw_l,hip_r,hip_l,shin_r,shin_l,foot_r,foot_l,tail,curl,tip;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            muzzle=head.getChild("muzzle");
            ear_r=head.getChild("ear_r");
            ear_l=head.getChild("ear_l");
            fore_r=body.getChild("fore_r");
            fore_l=body.getChild("fore_l");
            paw_r=fore_r.getChild("paw_r");
            paw_l=fore_l.getChild("paw_l");
            hip_r=body.getChild("hip_r");
            hip_l=body.getChild("hip_l");
            shin_r=hip_r.getChild("shin_r");
            shin_l=hip_l.getChild("shin_l");
            foot_r=shin_r.getChild("foot_r");
            foot_l=shin_l.getChild("foot_l");
            tail=body.getChild("tail");
            curl=tail.getChild("curl");
            tip=curl.getChild("tip");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-4,-3.9F,-8.5F,8,8,17,0,0,13.6F,0);
            var neck=box(body,"neck",0,25,-3,-2.71F,-5.8F,6,7,7,0,0,-0.5F,-6.2F);
            var head=box(neck,"head",32,39,-3.5F,-2.9F,-4.7F,7,6,6,0,0,-0.3F,-4);
            box(head,"muzzle",50,52,-2,-1.04F,-3.34F,4,3,3,0.08F,0,1.2F,-3.4F);
            box(head,"ear_r",12,67,-0.78F,-2.11F,-1,2,2,2,0,2.3F,-2.1F,-0.4F);
            box(head,"ear_l",20,67,-1.22F,-2.11F,-1,2,2,2,0,-2.3F,-2.1F,-0.4F);
            var fore_r=box(body,"fore_r",26,25,-1.46F,-1.2F,-1.7F,3,11,3,0,3.1F,-0.6F,-6.2F);
            var fore_l=box(body,"fore_l",38,25,-1.54F,-1.2F,-1.7F,3,11,3,0,-3.1F,-0.6F,-6.2F);
            box(fore_r,"paw_r",0,61,-1.5F,-0.54F,-2.33F,3,2,4,0.14F,0.04F,9.4F,-0.25F);
            box(fore_l,"paw_l",14,61,-1.5F,-0.54F,-2.33F,3,2,4,0.14F,-0.04F,9.4F,-0.25F);
            var hip_r=box(body,"hip_r",0,39,-1.51F,-1.4F,-2.38F,3,8,5,0,3.05F,-0.9F,5.64F);
            var hip_l=box(body,"hip_l",16,39,-1.49F,-1.4F,-2.38F,3,8,5,0,-3.05F,-0.9F,5.64F);
            var shin_r=box(hip_r,"shin_r",0,52,-1.16F,-1.26F,-1.08F,2,6,3,0,-0.05F,5.3F,0.58F);
            var shin_l=box(hip_l,"shin_l",10,52,-0.84F,-1.26F,-1.08F,2,6,3,0,0.05F,5.3F,0.58F);
            box(shin_r,"foot_r",28,61,-1.5F,-0.1F,-2.49F,3,2,4,0,0,4.41F,0.35F);
            box(shin_l,"foot_l",42,61,-1.5F,-0.1F,-2.49F,3,2,4,0,0,4.41F,0.35F);
            var tail=box(body,"tail",20,52,-1,-1,-0.47F,2,2,6,0.16F,0,-1.2F,7.02F);
            var curl=box(tail,"curl",36,52,-1,-1,-0.44F,2,2,5,0,0,0,4.78F);
            box(curl,"tip",0,67,-1,-1,-0.41F,2,2,4,0.135F,0,0,3.72F);
            return LayerDefinition.create(mesh,64,128);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=-roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*11;
            float swim=s.paddle,leap=s.stretch*(1-swim),low=s.crouch*(1-swim)*(1-leap);
            float walk=(1-low)*(1-swim)*(1-leap);
            float stride=s.walkAnimationPos*.94F;
            float speed=Math.min(1,s.walkAnimationSpeed*1.65F)*walk;
            float step=Mth.sin(stride)*speed;
            float hind=Mth.sin(stride-.58F)*speed;
            float lift=Mth.cos(stride)*speed;
            float stroke=Mth.sin(t*.54F)*swim;
            float breath=Mth.sin(t*.106F);
            float flick=Mth.sin(t*.237F);
            float look=Math.clamp(s.yRot,-38,38);
            angle(body,-18*leap-4*low+5*swim+step*1.4F,0,1.8F*step+stroke*3);
            angle(neck,-8+5*swim-12*low+3*step+breath,look*.44F,0);
            angle(head,8+15*leap-11*low-s.xRot*.6F-2*step,look*.56F,breath*1.4F);
            angle(ear_r,-9-31*leap+6*flick,0,-12);
            angle(ear_l,-7-32*leap+8*Mth.sin(t*.21F),0,14);
            angle(tail,32-8*leap-22*swim+6*breath,16*Mth.sin(t*.081F),0);
            angle(curl,4-8*swim,13*Mth.sin(t*.081F-.69F),0);
            angle(tip,-55+42*leap+23*swim+14*flick,17*Mth.sin(t*.081F-1.4F)+low*24*flick,0);
            float reach=30*step+42*stroke;
            angle(fore_r,58*leap+reach+33*low+24*swim,0,0);
            angle(fore_l,49*leap-reach+33*low+24*swim,0,0);
            angle(paw_r,-21*leap-30*low-reach*.78F,0,0);
            angle(paw_l,-24*leap-30*low+reach*.78F,0,0);
            paw_r.y-=Math.max(lift,0)*.91F;
            paw_l.y-=Math.max(-lift,0)*.91F;
            float drive=27*hind-29*stroke;
            angle(hip_r,14-63*leap+drive+24*low-17*swim,0,0);
            angle(hip_l,14-53*leap-drive+24*low-17*swim,0,0);
            angle(shin_r,-30-31*low-10*hind,0,0);
            angle(shin_l,-30-31*low+10*hind,0,0);
            angle(foot_r,16+7*low-drive*.68F+29*leap,0,0);
            angle(foot_l,16+7*low+drive*.68F+29*leap,0,0);
            if(s.grounded&&swim<.2F)contact.settle(body);
        }
    }
}
