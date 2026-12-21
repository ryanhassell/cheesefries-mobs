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
import org.realisticworldgen.fabric.fauna.Sloth;

public final class SlothRenderer extends MobRenderer<Sloth,SlothRenderer.State,SlothRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"three_toed_sloth");
    private static final Identifier STANDARD=ID.withPath("textures/entity/three_toed_sloth.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float hang,fly,reach,feed,phase,stretch;
        public boolean right,landed;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public SlothRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.18F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        if(state.isBaby)pose.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Sloth e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.hang=Mth.lerp(partial,e.hangingO,e.hanging);
        s.fly=Mth.lerp(partial,e.spreadO,e.spread);
        s.reach=Mth.lerp(partial,e.reachO,e.reach);
        s.feed=Mth.lerp(partial,e.feedO,e.feed);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
        s.right=e.rightHand();
        s.stretch=Mth.lerp(partial,e.stretchO,e.stretch);
        s.landed=e.onGround();
    }
    static final class Model extends EntityModel<State> {
        final ModelPart body,head,arm_r,arm_l,wrist_r,wrist_l,hand_r,hand_l,hip_r,hip_l,foot_r,foot_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            arm_r=body.getChild("arm_r");
            arm_l=body.getChild("arm_l");
            wrist_r=arm_r.getChild("wrist_r");
            wrist_l=arm_l.getChild("wrist_l");
            hand_r=wrist_r.getChild("hand_r");
            hand_l=wrist_l.getChild("hand_l");
            hip_r=body.getChild("hip_r");
            hip_l=body.getChild("hip_l");
            foot_r=hip_r.getChild("foot_r");
            foot_l=hip_l.getChild("foot_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3,-3,-5,6,6,11,0,0,21,0);
            box(body,"head",34,0,-3,-2.6F,-4.9F,6,5,6,0.085F,0,0,-4.2F);
            var arm_r=box(body,"arm_r",28,17,-1,-5.1F,-1.5F,3,6,3,0,2.15F,-0.5F,-3);
            var arm_l=box(body,"arm_l",40,17,-2,-5.1F,-1.5F,3,6,3,0,-2.15F,-0.5F,-3);
            var wrist_r=box(arm_r,"wrist_r",12,28,-1.38F,-5.7F,-1.35F,2,6,3,0,0.75F,-4.2F,0);
            var wrist_l=box(arm_l,"wrist_l",22,28,-0.62F,-5.7F,-1.35F,2,6,3,0,-0.75F,-4.2F,0);
            box(wrist_r,"hand_r",32,28,-2.65F,-1.7F,-3.3F,3,2,5,0,0,-4.85F,0);
            box(wrist_l,"hand_l",48,28,-0.35F,-1.7F,-1.7F,3,2,5,0,0,-4.85F,0);
            var hip_r=box(body,"hip_r",0,17,-1,-6,-2,3,7,4,0,2.05F,-0.5F,4.2F);
            var hip_l=box(body,"hip_l",14,17,-2,-6,-2,3,7,4,0,-2.05F,-0.5F,4.2F);
            box(hip_r,"foot_r",52,17,-1.95F,-5.75F,-1.45F,3,6,3,0,0.6F,-5.2F,0.05F);
            box(hip_l,"foot_l",0,28,-1.05F,-5.75F,-1.45F,3,6,3,0,-0.6F,-5.2F,0.05F);
            return LayerDefinition.create(mesh,64,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=-roll*Mth.DEG_TO_RAD;
        }
        private static void fold(ModelPart part,float pitch,float weight) {
            part.xRot=Mth.lerp(weight,part.xRot,-pitch*Mth.DEG_TO_RAD);
            part.zRot*=1-weight;
        }
        private void span(boolean right,float weight) {
            // Lift the belly and plant the trailing feet on the near edge. Keep the other arm tucked.
            body.y=Mth.lerp(weight,body.y,18.5F)+.92F*weight*(1-weight);
            body.zRot*=1-weight;
            fold(arm_r,right?-50:-72,weight);
            fold(arm_l,right?-72:-50,weight);
            fold(wrist_r,right?21:82,weight);
            fold(wrist_l,right?82:21,weight);
            fold(hand_r,right?29:-10,weight);
            fold(hand_l,right?-10:29,weight);
            fold(hip_r,54,weight);
            fold(hip_l,54,weight);
            fold(foot_r,-22,weight);
            fold(foot_l,-22,weight);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*17;
            float rest=1-s.hang;
            float sway=Mth.sin(t*.063F),walk=Mth.sin(s.walkAnimationPos*.72F)*s.walkAnimationSpeed*rest;
            float right=s.right?s.reach:0,left=s.right?0:s.reach;
            body.zRot=rest*Mth.PI+.033F*sway;
            body.y=20.7F-7.5F*rest+.21F*Mth.sin(t*.11F);
            angle(head,5+5*sway+11*s.reach,(left-right)*24+14*Mth.sin(t*.047F),180*rest);
            angle(arm_r,-24-16*right+19*walk,0,-6-3*right);
            angle(arm_l,-24-16*left-19*walk,0,6+3*left);
            angle(wrist_r,16+2*right,0,8+2*right);
            angle(wrist_l,37-19*left,0,-8-2*left);
            angle(hand_r,6-14*right,0,22+12*right);
            angle(hand_l,-12+7*left,0,-20-12*left);
            angle(hip_r,15-12*walk+4*left,0,-3);
            angle(hip_l,15+12*walk+4*right,0,3);
            angle(foot_r,-35+11*left,0,18);
            angle(foot_l,-35+11*right,0,-18);
            if(!s.landed&&s.stretch>0)span(s.right,s.stretch*s.hang);
            if(s.landed)contact.settle(body);
        }
        private final CanopyRenderer contact=new CanopyRenderer();
    }
}
