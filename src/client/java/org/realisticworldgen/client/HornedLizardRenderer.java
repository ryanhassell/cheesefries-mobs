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
import org.realisticworldgen.fabric.fauna.HornedLizard;

public final class HornedLizardRenderer extends MobRenderer<HornedLizard,HornedLizardRenderer.State,HornedLizardRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"texas_horned_lizard");
    private static final Identifier STANDARD=ID.withPath("textures/entity/texas_horned_lizard.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,buried;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public HornedLizardRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.14F);
    }
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        pose.scale(.5F,.5F,.5F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(HornedLizard e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.buried=Mth.lerp(partial,e.buriedO,e.buried);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,head,horn_r,horn_l,rim_r,rim_l,fore_r,fore_l,rear_r,rear_l,tail,tip;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            horn_r=head.getChild("horn_r");
            horn_l=head.getChild("horn_l");
            rim_r=head.getChild("rim_r");
            rim_l=head.getChild("rim_l");
            fore_r=body.getChild("fore_r");
            fore_l=body.getChild("fore_l");
            rear_r=body.getChild("rear_r");
            rear_l=body.getChild("rear_l");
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
            var body=box(mesh.getRoot(),"body",0,0,-4.5F,-1.72F,-5.5F,9,3,11,0,0,22,0);
            var head=box(body,"head",40,0,-3.5F,-2.19F,-3.95F,7,4,5,0,0,-1.02F,-5.09F);
            box(head,"horn_r",52,14,-0.5F,-3.31F,-0.48F,1,4,1,0.104F,1.72F,-1.57F,-0.62F);
            box(head,"horn_l",56,14,-0.5F,-3.31F,-0.48F,1,4,1,0.104F,-1.72F,-1.57F,-0.62F);
            box(head,"rim_r",24,20,-0.5F,-2.5F,-0.5F,1,3,1,0,3.09F,-0.89F,-0.79F);
            box(head,"rim_l",28,20,-0.5F,-2.5F,-0.5F,1,3,1,0,-3.09F,-0.89F,-0.79F);
            box(body,"fore_r",0,20,-0.33F,-0.36F,-1.62F,3,1,3,0,3.89F,0.18F,-4.12F);
            box(body,"fore_l",12,20,-2.67F,-0.36F,-1.62F,3,1,3,0,-3.89F,0.18F,-4.12F);
            box(body,"rear_r",0,14,-0.51F,-0.98F,-1.9F,3,2,4,0,3.87F,0.03F,4.19F);
            box(body,"rear_l",14,14,-2.49F,-0.98F,-1.9F,3,2,4,0,-3.87F,0.03F,4.19F);
            var tail=box(body,"tail",28,14,-1.5F,-1,-0.4F,3,2,4,0,0,-0.23F,4.82F);
            box(tail,"tip",42,14,-0.5F,-0.5F,-0.53F,1,1,4,0.08F,0,0,3.12F);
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
            float depth=s.buried;
            float shuffle=Mth.sin(t*1.2F)*4*depth*(1-depth);
            float stride=Mth.sin(2*s.walkAnimationPos)*speed*(1-depth);
            float sweep=19*stride+32*shuffle;
            angle(body,0,5*shuffle,4*shuffle);
            angle(head,4+7*depth-3*shuffle+1.4F*Mth.sin(t*.09F),Math.clamp(s.yRot,-24,24)*(1-depth),0);
            angle(horn_r,39,12,-14);
            angle(horn_l,39,-12,14);
            angle(rim_r,52,21,-27);
            angle(rim_l,52,-21,27);
            angle(fore_r,7,-18+sweep,-26);
            angle(fore_l,7,18+sweep,26);
            angle(rear_r,3,-10-sweep,-21);
            angle(rear_l,3,10-sweep,21);
            angle(tail,6,9+3*Mth.sin(t*.11F)+sweep*.5F,0);
            angle(tip,3,11+sweep*.41F,0);
            if(s.grounded)contact.settle(body);
            body.y+=3.88F*depth;
        }
    }
}
