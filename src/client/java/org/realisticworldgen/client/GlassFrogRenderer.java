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
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.animal.frog.TadpoleModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.GlassFrog;

public final class GlassFrogRenderer extends AgeableMobRenderer<GlassFrog,GlassFrogRenderer.State,EntityModel<? super GlassFrogRenderer.State>> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"glass_frog");
    private static final Identifier STANDARD=ID.withPath("textures/entity/glass_frog.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    private static final Identifier LARVA=Identifier.withDefaultNamespace("textures/entity/tadpole/tadpole.png");
    private static final Identifier EGGS=Identifier.withDefaultNamespace("textures/block/frogspawn.png");
    private final ModelPart cluster;
    public static final class State extends LivingEntityRenderState {
        public float phase,guard,spring;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public GlassFrogRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),new TadpoleModel(context.bakeLayer(ModelLayers.TADPOLE)),.14F);
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("eggs",CubeListBuilder.create().texOffs(-16,0)
                .addBox(-8,0,-8,16,0,16),PartPose.ZERO);
        cluster=LayerDefinition.create(mesh,16,16).bakeRoot();
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.isBaby?LARVA:STANDARD;}
    @Override protected int getModelTint(State state) {return state.isBaby?0xFFFFFFFF:0xCEFFFFFF;}
    @Override public void submit(State s,PoseStack poses,SubmitNodeCollector nodes,CameraRenderState camera) {
        super.submit(s,poses,nodes,camera);
        if(s.isBaby||s.guard<.8F||s.isInvisible)return;
        poses.pushPose();
        poses.translate(0,.26,0);
        poses.scale(.61F,1,.61F);
        nodes.order(1).submitModelPart(cluster,poses,RenderTypes.entityCutout(EGGS),s.lightCoords,
                OverlayTexture.NO_OVERLAY,null);
        poses.popPose();
    }
    @Override public void extractRenderState(GlassFrog e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.guard=Mth.lerp(partial,e.guardO,e.guard);
        s.spring=Mth.lerp(partial,e.springO,e.spring);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,head,arm_r,arm_l,hand_r,hand_l,hind_r,hind_l,toe_r,toe_l;
        Model(ModelPart root) {
            super(root,RenderTypes::entityTranslucent);
            body=root.getChild("body");
            head=body.getChild("head");
            arm_r=body.getChild("arm_r");
            arm_l=body.getChild("arm_l");
            hand_r=arm_r.getChild("hand_r");
            hand_l=arm_l.getChild("hand_l");
            hind_r=body.getChild("hind_r");
            hind_l=body.getChild("hind_l");
            toe_r=hind_r.getChild("toe_r");
            toe_l=hind_l.getChild("toe_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2,-1.93F,-2.03F,4,3,6,0,0,22,0);
            box(body,"head",0,9,-2.5F,-1.73F,-3.02F,5,3,4,0,0,-0.43F,-1.28F);
            var arm_r=box(body,"arm_r",0,28,-0.49F,-0.64F,-0.61F,1,3,1,0,1.74F,-0.32F,-0.94F);
            var arm_l=box(body,"arm_l",4,28,-0.51F,-0.64F,-0.61F,1,3,1,0,-1.74F,-0.32F,-0.94F);
            box(arm_r,"hand_r",12,22,-0.65F,-0.39F,-2.4F,2,1,3,0,0.03F,2,-0.11F);
            box(arm_l,"hand_l",22,22,-1.35F,-0.39F,-2.4F,2,1,3,0,-0.03F,2,-0.11F);
            var hind_r=box(body,"hind_r",14,16,-0.21F,-0.9F,-2.9F,2,2,4,0,1.47F,-0.01F,2.45F);
            var hind_l=box(body,"hind_l",0,22,-1.79F,-0.9F,-2.9F,2,2,4,0,-1.47F,-0.01F,2.45F);
            box(hind_r,"toe_r",18,9,-0.46F,-0.46F,-0.74F,2,1,5,0,0.69F,0.65F,-1.77F);
            box(hind_l,"toe_l",0,16,-1.54F,-0.46F,-0.74F,2,1,5,0,-0.69F,0.65F,-1.77F);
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
            float guard=s.guard,jump=s.spring*(1-guard);
            float pulse=Mth.sin(.21F*t);
            angle(body,6+9*jump,0,180*guard);
            body.y-=.4F*guard;
            angle(head,-9-.43F*s.xRot*(1-guard)+2*pulse,Math.clamp(s.yRot,-21,21)+guard*12*Mth.sin(.13F*t),0);
            angle(arm_r,15+7*jump,0,36+11*jump+7*guard);
            angle(arm_l,15+7*jump,0,-36-11*jump-7*guard);
            angle(hand_r,-20-17*jump,-19+2*jump,-36-6*jump);
            angle(hand_l,-20-17*jump,19-2*jump,36+6*jump);
            angle(hind_r,-16-120*jump,-19+6*jump,0);
            angle(hind_l,-16-120*jump,19-6*jump,0);
            angle(toe_r,11+142*jump,13,0);
            angle(toe_l,11+142*jump,-13,0);
            if(s.grounded&&guard<.04F)contact.settle(body);
        }
    }
}
