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
import org.realisticworldgen.fabric.fauna.BobbitWorm;

public final class BobbitWormRenderer extends MobRenderer<BobbitWorm,BobbitWormRenderer.State,BobbitWormRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"bobbit_worm");
    private static final Identifier STANDARD=ID.withPath("textures/entity/bobbit_worm.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,step;
        public boolean grounded,sand;
        public float rippleAge=-1;
        public int rippleSide;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public BobbitWormRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.07F);
    }
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        pose.scale(0.85F,0.85F,0.85F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(BobbitWorm e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.step=e.step==0?0:Mth.lerp(partial,e.stepO,e.step);
        s.sand=e.buried();
        s.rippleAge=e.rippleAge(partial);
        s.rippleSide=e.rippleSide();
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        final ModelPart base,neck,head,blade_r,blade_l,crown,inner_r,inner_l,outer_r,outer_l;
        Model(ModelPart root) {
            super(root);
            base=root.getChild("base");
            neck=base.getChild("neck");
            head=neck.getChild("head");
            blade_r=head.getChild("blade_r");
            blade_l=head.getChild("blade_l");
            crown=head.getChild("crown");
            inner_r=head.getChild("inner_r");
            inner_l=head.getChild("inner_l");
            outer_r=head.getChild("outer_r");
            outer_l=head.getChild("outer_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var base=box(mesh.getRoot(),"base",0,0,-1.5F,-7,-1.5F,3,7,3,0,0,24,0);
            var neck=box(base,"neck",36,0,-1.5F,-5.76F,-1.5F,3,6,3,0.19F,0,-6.12F,0);
            var head=box(neck,"head",16,0,-2.5F,-3.62F,-2.5F,5,4,5,0,0,-4.67F,0);
            box(head,"blade_r",64,0,-0.44F,-4.43F,-1.31F,1,5,2,0.083F,1.36F,-2.94F,-1.57F);
            box(head,"blade_l",70,0,-0.56F,-4.43F,-1.31F,1,5,2,0.083F,-1.36F,-2.94F,-1.57F);
            box(head,"crown",12,0,-0.5F,-8.55F,-0.5F,1,9,1,0,0,-3.08F,0.14F);
            box(head,"inner_r",48,0,-0.51F,-7.47F,-0.5F,1,8,1,0,1.08F,-3.11F,1.51F);
            box(head,"inner_l",52,0,-0.49F,-7.47F,-0.5F,1,8,1,0,-1.08F,-3.11F,1.51F);
            box(head,"outer_r",56,0,-0.51F,-6.42F,-0.5F,1,7,1,0,1.93F,-3.11F,0.11F);
            box(head,"outer_l",60,0,-0.49F,-6.42F,-0.5F,1,7,1,0,-1.93F,-3.11F,0.11F);
            return LayerDefinition.create(mesh,128,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=-roll*Mth.DEG_TO_RAD;
        }
        // The near pair lifts first. The central feeler bends toward
        // the passing fish, then the far pair follows and settles.
        private static float pulse(float age) {
            if(age<=0||age>=10)return 0;
            float wave=Mth.sin(age*Mth.PI/10);
            return wave*wave;
        }

        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*9;
            float speed=Math.min(1,s.walkAnimationSpeed*1.7F);
            float rise=Math.clamp(Math.min(s.step/3,(23-s.step)/13),0,1);
            float snap=Math.clamp(Math.min((s.step-3)/2,(13-s.step)/6),0,1);
            float wave=Mth.sin(t*.11F);
            base.y+=s.sand?16.1F*(1-rise):0;
            angle(neck,-4-9*snap,4*wave,1.2F*wave);
            angle(head,-3-7*rise-16*snap,-3*wave,0);
            float gape=73-12*rise-70*snap;
            angle(blade_r,-3,-12*(1-snap),-gape);
            angle(blade_l,-3,12*(1-snap),gape);
            angle(crown,7+4*wave,0,1.7F*wave);
            angle(inner_r,10+24*snap,0,-26+2*Mth.sin(t*.16F));
            angle(inner_l,12+26*snap,0,26+3*Mth.sin(t*.12F));
            angle(outer_r,-8+7*Mth.sin(t*.17F),0,-49-3*wave);
            angle(outer_l,-11+8*Mth.sin(t*.10F),0,49-4*wave);
            if(s.sand&&s.step==0&&s.rippleAge>0&&s.rippleAge<15.5F) {
                float age=s.rippleAge,side=s.rippleSide;
                float right=side>0?0:4,left=side>0?4:0;
                outer_r.zRot-=.27F*pulse(age-right);
                outer_l.zRot+=.27F*pulse(age-left);
                inner_r.xRot-=.31F*pulse(age-right-1.5F);
                inner_l.xRot-=.31F*pulse(age-left-1.5F);
                crown.zRot+=side*.37F*pulse(age-3);
            }
        }
    }
}
