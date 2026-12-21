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
import org.realisticworldgen.fabric.fauna.MantisShrimp;

public final class MantisShrimpRenderer extends MobRenderer<MantisShrimp,MantisShrimpRenderer.State,MantisShrimpRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"peacock_mantis_shrimp");
    private static final Identifier STANDARD=ID.withPath("textures/entity/peacock_mantis_shrimp.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,step,right,left,spread;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public MantisShrimpRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.14F);
    }
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        pose.scale(0.42F,0.42F,0.42F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(MantisShrimp e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.spread=e.spread(partial);
        s.step=e.step==0?0:Mth.lerp(partial,e.stepO,e.step);
        s.right=Mth.lerp(partial,e.rightO,e.right);
        s.left=Mth.lerp(partial,e.leftO,e.left);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart shield,stalk_r,stalk_l,arm_r,hammer_r,arm_l,hammer_l,abdomen,fan,leg_r,leg_l,swimmer_r,swimmer_l;
        Model(ModelPart root) {
            super(root);
            shield=root.getChild("shield");
            stalk_r=shield.getChild("stalk_r");
            stalk_l=shield.getChild("stalk_l");
            arm_r=shield.getChild("arm_r");
            hammer_r=arm_r.getChild("hammer_r");
            arm_l=shield.getChild("arm_l");
            hammer_l=arm_l.getChild("hammer_l");
            abdomen=shield.getChild("abdomen");
            fan=abdomen.getChild("fan");
            leg_r=shield.getChild("leg_r");
            leg_l=shield.getChild("leg_l");
            swimmer_r=abdomen.getChild("swimmer_r");
            swimmer_l=abdomen.getChild("swimmer_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var shield=box(mesh.getRoot(),"shield",0,0,-2.5F,-2,-4,5,4,8,0,0,19,-3);
            box(shield,"stalk_r",28,12,-0.87F,-2.1F,-1.24F,2,3,2,0.14F,1.44F,-1.77F,-3.67F);
            box(shield,"stalk_l",36,12,-1.13F,-2.1F,-1.24F,2,3,2,0.14F,-1.44F,-1.77F,-3.67F);
            var arm_r=box(shield,"arm_r",50,0,-0.41F,-1.26F,-4.2F,2,3,5,0.086F,2.13F,0.39F,0.34F);
            box(arm_r,"hammer_r",100,0,-1.07F,-0.91F,-0.69F,2,2,4,0.274F,0.62F,1.48F,-3.52F);
            var arm_l=box(shield,"arm_l",64,0,-1.59F,-1.26F,-4.2F,2,3,5,0.086F,-2.13F,0.39F,0.34F);
            box(arm_l,"hammer_l",112,0,-0.93F,-0.91F,-0.69F,2,2,4,0.274F,-0.62F,1.48F,-3.52F);
            var abdomen=box(shield,"abdomen",26,0,-2,-1.9F,-1.04F,4,4,8,0.124F,0,0,3);
            box(abdomen,"fan",78,0,-3,-0.76F,-0.8F,6,2,5,0,0,0.71F,6.25F);
            box(shield,"leg_r",16,12,-0.54F,-0.81F,-0.78F,1,4,2,0.142F,1.68F,1.39F,2.1F);
            box(shield,"leg_l",22,12,-0.46F,-0.81F,-0.78F,1,4,2,0.142F,-1.68F,1.39F,2.1F);
            box(abdomen,"swimmer_r",0,12,-0.55F,-0.46F,-0.89F,1,3,3,0.164F,1.36F,1.5F,2.7F);
            box(abdomen,"swimmer_l",8,12,-0.45F,-0.46F,-0.89F,1,3,3,0.164F,-1.36F,1.5F,2.7F);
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
            float lock=Math.clamp(Math.min((s.step-13)/7,(41-s.step)/8),0,1);
            float hit=Math.clamp(Math.min((s.step-25)/3,(40-s.step)/10),0,1);
            float walk=Mth.sin(3*s.walkAnimationPos)*speed;
            angle(shield,5+2*hit,0,0);
            angle(stalk_r,6-22*lock+6*Mth.sin(t*.118F),Mth.lerp(lock,s.right+4*Mth.sin(t*.21F),8),-8);
            angle(stalk_l,1-16*lock+4*Mth.sin(t*.074F),Mth.lerp(lock,s.left-4*Mth.sin(t*.14F),-9),14);
            angle(arm_r,-14+23*hit+4*lock,2*hit,7-3*hit);
            angle(arm_l,-14+3*Mth.sin(t*.091F),0,-7);
            angle(hammer_r,3+146*hit-5*lock*(1-hit),0,0);
            angle(hammer_l,3+4*Mth.sin(t*.105F),0,0);
            angle(abdomen,3-2*hit,4*Mth.sin(t*.075F)+3*walk,0);
            angle(fan,22-8*hit,8*Mth.sin(t*.081F)-8*walk,0);
            angle(leg_r,-7+18*walk,0,14);
            angle(leg_l,-7-18*walk,0,-14);
            angle(swimmer_r,-12-18*walk,0,10);
            angle(swimmer_l,-12+18*walk,0,-10);
            // A two-sided warning with folded clubs. The shell strike
            // still owns the entire right arm from its first frame.
            if(s.step==0&&s.spread>0) {
                float open=s.spread*(1-speed);
                arm_r.yRot-=.95F*open;
                arm_l.yRot+=.95F*open;
                arm_r.xRot-=.56F*open;
                arm_l.xRot-=.56F*open;
                hammer_r.yRot+=.72F*open;
                hammer_l.yRot-=.72F*open;
                hammer_r.xRot+=1.27F*open;
                hammer_l.xRot+=1.27F*open;
                fan.xRot-=.14F*open;
            }
            contact.settle(shield);
        }
    }
}
