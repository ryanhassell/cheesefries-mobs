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
import org.realisticworldgen.fabric.fauna.Basilisk;

public final class BasiliskRenderer extends MobRenderer<Basilisk,BasiliskRenderer.State,BasiliskRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"common_basilisk");
    private static final Identifier STANDARD=ID.withPath("textures/entity/common_basilisk.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,rear;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public BasiliskRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.19F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Basilisk e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.rear=Mth.lerp(partial,e.rearO,e.rear);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,head,crest,sail,tail,end,arm_r,arm_l,hand_r,hand_l,leg_r,leg_l,foot_r,foot_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            crest=head.getChild("crest");
            sail=body.getChild("sail");
            tail=body.getChild("tail");
            end=tail.getChild("end");
            arm_r=body.getChild("arm_r");
            arm_l=body.getChild("arm_l");
            hand_r=arm_r.getChild("hand_r");
            hand_l=arm_l.getChild("hand_l");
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
            var body=box(mesh.getRoot(),"body",0,0,-1.5F,-1.5F,-5,3,3,7,0,0,21,2);
            var head=box(body,"head",38,0,-1.5F,-1.92F,-4.05F,3,3,5,0.126F,0,-0.68F,-4.3F);
            box(head,"crest",54,10,-1,-1.6F,-1.2F,2,2,3,0,0,-1.32F,-0.5F);
            box(body,"sail",16,10,-0.5F,-2.26F,-2.77F,1,2,6,0,0,-1,-1.4F);
            var tail=box(body,"tail",20,0,-1,-1,-0.25F,2,2,7,0,0,0,1);
            box(tail,"end",0,10,-0.5F,-0.5F,-0.2F,1,1,7,0,0,0,6);
            var arm_r=box(body,"arm_r",16,18,-0.25F,-0.75F,-0.55F,1,4,1,0.064F,1.25F,-0.45F,-3.8F);
            var arm_l=box(body,"arm_l",20,18,-0.75F,-0.75F,-0.55F,1,4,1,0.064F,-1.25F,-0.45F,-3.8F);
            box(arm_r,"hand_r",24,18,-0.5F,0.06F,-1.55F,1,1,2,0,0.25F,3,0);
            box(arm_l,"hand_l",30,18,-0.5F,0.06F,-1.55F,1,1,2,0,-0.25F,3,0);
            var leg_r=box(body,"leg_r",0,18,-0.35F,-0.32F,-1.05F,2,3,2,0,1.3F,-0.2F,1.4F);
            var leg_l=box(body,"leg_l",8,18,-1.65F,-0.32F,-1.05F,2,3,2,0,-1.3F,-0.2F,1.4F);
            box(leg_r,"foot_r",30,10,-0.75F,0.02F,-3.18F,2,1,4,0,1,2.42F,-0.05F);
            box(leg_l,"foot_l",42,10,-1.25F,0.02F,-3.18F,2,1,4,0,-1,2.42F,-0.05F);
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
            float run=s.rear;
            float cycle=s.walkAnimationPos*2.8F;
            float slow=Mth.sin(cycle)*speed;
            float sprint=Mth.sin(s.ageInTicks*1.0472F);
            float sidle=slow*(1-run);
            float wave=14*sidle+run*7*sprint;
            float right=run*(.5F-.5F*sprint),left=run-right;
            angle(body,9+28*run,wave*.37F,run*4*sprint);
            angle(head,5-35*run+Mth.sin(t*.15F)*2,Math.clamp(s.yRot,-34,34)-wave*.4F,0);
            angle(crest,-25,0,0);
            angle(arm_r,-26-75*run-29*sidle,0,9+15*run);
            angle(arm_l,-26-69*run+29*sidle,0,-9-15*run);
            angle(hand_r,17+18*sidle,-9,-9);
            angle(hand_l,17-18*sidle,9,9);
            angle(leg_r,20-12*run-104*right+27*sidle,24*right,19+3*run-30*right);
            angle(leg_l,20-12*run-104*left-27*sidle,-24*left,-19-3*run+30*left);
            angle(foot_r,-29-9*run-53*right-21*sidle,-15+7*run+8*right,-18+8*run+10*right);
            angle(foot_l,-29-9*run-53*left+21*sidle,15-7*run-8*left,18-8*run-10*left);
            float recover=Mth.cos(s.ageInTicks*1.0472F)*run;
            leg_l.y-=Math.max(0,-recover)*1.1F;
            leg_r.y-=Math.max(0,recover)*1.1F;
            angle(tail,1-34*run,-wave+4*Mth.sin(.14F*t),0);
            angle(end,-8+5*run,6*Mth.sin(.14F*t-.98F)-sidle*14,0);
            if(s.grounded||run>.1F)contact.settle(body);
        }
    }
}
