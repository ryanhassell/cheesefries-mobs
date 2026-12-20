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
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Gemsbok;
import org.realisticworldgen.fabric.fauna.RareCoat;

public final class GemsbokRenderer extends MobRenderer<Gemsbok,GemsbokRenderer.State,GemsbokRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"gemsbok");
    private static final Identifier STANDARD=ID.withPath("textures/entity/gemsbok.png");
    private static final Identifier GOLDEN=ID.withPath("textures/entity/gemsbok_golden.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public boolean golden;
        public float phase,shade;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public GemsbokRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.52F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        if(state.isBaby)pose.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override public Identifier getTextureLocation(State state) {return state.golden?GOLDEN:STANDARD;}
    @Override public void extractRenderState(Gemsbok e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.golden=RareCoat.present(e.getUUID());
        s.shade=Mth.lerp(partial,e.settleO,e.settle);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.65F,17);
        private static final Gait.Cycle TROT=new Gait.Cycle(Gait.Pattern.TROT,.51F,17);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,neck,head,earR,earL,hornR,hornL,tail,brush;
        final ModelPart[] legs;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            neck=body.getChild("neck");head=neck.getChild("head");
            earR=head.getChild("ear_r");earL=head.getChild("ear_l");
            hornR=head.getChild("horn_r");hornL=head.getChild("horn_l");
            tail=body.getChild("tail");brush=tail.getChild("brush");
            legs=new ModelPart[]{body.getChild("arm_r"),body.getChild("arm_l"),
                    body.getChild("leg_r"),body.getChild("leg_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-4,-5,-9,8,9,18,0,0,10,0);
            var neck=box(body,"neck",80,0,-3,-8.9F,-3.45F,6,11,7,0,0,-1,-7);
            box(neck,"mane",46,27,-0.5F,-5.6F,-0.5F,1,9,2,0,0,-4,3.3F);
            var head=box(neck,"head",20,27,-3,-3,-5.5F,6,6,7,0.13F,0,-7,-1.25F);
            box(head,"nose",66,27,-2,-2.25F,-4,4,4,5,0,0,1,-4.75F);
            box(head,"ear_r",84,27,-0.9F,-3.3F,-0.9F,2,4,2,0,2.55F,-1.3F,0.05F);
            box(head,"ear_l",92,27,-1.1F,-3.3F,-0.9F,2,4,2,0,-2.55F,-1.3F,0.05F);
            box(head,"horn_r",12,27,-0.5F,-16.55F,-0.5F,1,17,1,0,1.35F,-2.3F,-2.15F);
            box(head,"horn_l",16,27,-0.5F,-16.55F,-0.5F,1,17,1,0,-1.35F,-2.3F,-2.15F);
            box(body,"arm_r",106,0,-1.5F,-3,-1.5F,3,15,3,0,2.65F,2,-6);
            box(body,"arm_l",0,27,-1.5F,-3,-1.5F,3,15,3,0,-2.65F,2,-6);
            box(body,"leg_r",52,0,-1.5F,-3,-1.95F,3,15,4,0,2.7F,2,6.2F);
            box(body,"leg_l",66,0,-1.5F,-3,-1.95F,3,15,4,0,-2.7F,2,6.2F);
            var tail=box(body,"tail",60,27,-0.5F,-0.4F,-0.6F,1,8,2,0,0,-2.6F,8.3F);
            box(tail,"brush",52,27,-1,-0.5F,-1,2,8,2,0,0,7.1F,0.4F);
            return LayerDefinition.create(mesh,128,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,p=s.phase,rest=s.shade;
            float stride=s.walkAnimationPos*(s.isBaby?Gait.babyGround(s.ageScale):1);
            float move=Gait.settle(s.walkAnimationSpeed);
            float trot=Math.clamp((s.walkAnimationSpeed-.54F)*4,0,1);
            float bob=move*.24F*Mth.sin(stride*2.96F)+.09F*Mth.cos(.092F*t+p);
            body.y+=bob;
            if(s.isBaby) {
                head.xScale=head.yScale=head.zScale=1.09F;
                hornL.yScale=hornR.yScale=.26F;
                neck.yScale=.9F;
            }
            float twitch=(float)Math.pow(Math.max(0,Mth.cos(.155F*t+p)),14);
            neck.xRot=.925F+.244F*rest+.058F*move*Mth.cos(stride*1.48F);
            float look=Math.clamp(s.yRot,-43,43)*Mth.DEG_TO_RAD;
            neck.yRot=look*.35F;
            head.yRot=look*.65F+.11F*rest*Mth.sin(.073F*t+p);
            head.xRot=-.367F-.104F*rest+Math.clamp(s.xRot,-13,15)*Mth.DEG_TO_RAD+.021F*rest*Mth.sin(.12F*t);
            hornR.xRot=hornL.xRot=-1.152F;
            hornR.zRot=.105F;hornL.zRot=-.105F;
            earR.xRot=-.559F-.58F*rest+.28F*twitch;
            earL.xRot=-.559F+.34F*Math.max(0,Mth.cos(.17F*t+p));
            earR.zRot=.855F-.12F*rest;
            earL.zRot=-.855F+.11F*twitch;
            tail.xRot=.419F+.12F*rest+.16F*move;
            tail.zRot=(.12F+.41F*twitch+.25F*rest)*Mth.sin(.26F*t+p);
            brush.xRot=-.227F+.07F*Mth.sin(.19F*t+p);
            brush.zRot=(.1F+.3F*twitch+.15F*rest)*Mth.sin(.26F*t+p-.82F);
            for(int i=0;i<4;i++) {
                var leg=legs[i];
                Gait.path(step,WALK.phase(stride,i,4),WALK.duty(),WALK.reach(),0,1.8F);
                float back=step.back,lift=step.clearance;
                Gait.path(step,TROT.phase(stride,i,4),TROT.duty(),TROT.reach(),0,2.45F);
                float sweep=move*Mth.lerp(trot,back,step.back);
                float rise=move*Mth.lerp(trot,lift,step.clearance);
                float angle=.078F*sweep;
                leg.xRot=angle;
                leg.z+=sweep-12*Mth.sin(angle);
                float end=i<2?1.5F:(angle>0?1.95F:2.05F);
                leg.y+=12*(1-Mth.cos(angle))-end*Math.abs(Mth.sin(angle))-rise-bob;
            }
        }
    }
}
