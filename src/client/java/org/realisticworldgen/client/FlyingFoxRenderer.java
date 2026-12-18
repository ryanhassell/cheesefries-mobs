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
import org.realisticworldgen.fabric.fauna.FlyingFox;

public final class FlyingFoxRenderer extends MobRenderer<FlyingFox,FlyingFoxRenderer.State,FlyingFoxRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"spectacled_flying_fox");
    private static final Identifier STANDARD=ID.withPath("textures/entity/spectacled_flying_fox.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float hang,fly,reach,feed,phase;
        public boolean landed;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public FlyingFoxRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.18F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        if(state.isBaby)pose.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(FlyingFox e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.hang=Mth.lerp(partial,e.hangingO,e.hanging);
        s.fly=Mth.lerp(partial,e.spreadO,e.spread);
        s.reach=Mth.lerp(partial,e.reachO,e.reach);
        s.feed=Mth.lerp(partial,e.feedO,e.feed);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
        s.landed=e.onGround();
    }
    static final class Model extends EntityModel<State> {
        final ModelPart body,head,muzzle,ear_r,ear_l,leg_r,leg_l,arm_r,arm_l,wing_r,wing_l,tip_r,tip_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            muzzle=head.getChild("muzzle");
            ear_r=head.getChild("ear_r");
            ear_l=head.getChild("ear_l");
            leg_r=body.getChild("leg_r");
            leg_l=body.getChild("leg_l");
            arm_r=body.getChild("arm_r");
            arm_l=body.getChild("arm_l");
            wing_r=arm_r.getChild("wing_r");
            wing_l=arm_l.getChild("wing_l");
            tip_r=wing_r.getChild("tip_r");
            tip_l=wing_l.getChild("tip_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2,-2,-4,4,4,8,0,0,17,0);
            var head=box(body,"head",24,12,-2.5F,-2.65F,-3.4F,5,5,4,0,0,0,-3.5F);
            box(head,"muzzle",36,29,-1.5F,-0.9F,-2.8F,3,2,3,0,0,0.6F,-2.6F);
            box(head,"ear_r",10,34,-0.95F,-2.3F,-0.5F,2,3,1,0,1.9F,-2,-1);
            box(head,"ear_l",16,34,-1.05F,-2.3F,-0.5F,2,3,1,0,-1.9F,-2,-1);
            box(body,"leg_r",48,29,-0.65F,-0.38F,-0.35F,1,1,4,0,1.3F,0.3F,3.15F);
            box(body,"leg_l",0,34,-0.35F,-0.38F,-0.35F,1,1,4,0,-1.3F,0.3F,3.15F);
            var arm_r=box(body,"arm_r",24,0,-0.39F,-0.55F,-1.1F,4,1,8,0.065F,1.65F,-0.2F,-2.8F);
            var arm_l=box(body,"arm_l",0,12,-3.61F,-0.55F,-1.1F,4,1,8,0.065F,-1.65F,-0.2F,-2.8F);
            var wing_r=box(arm_r,"wing_r",0,21,-0.26F,-0.5F,-1.05F,5,1,7,0,3.33F,0,0);
            var wing_l=box(arm_l,"wing_l",24,21,-4.74F,-0.5F,-1.05F,5,1,7,0,-3.33F,0,0);
            box(wing_r,"tip_r",0,29,-0.5F,-0.5F,-1.15F,5,1,4,0.04F,4.37F,0,0);
            box(wing_l,"tip_l",18,29,-4.5F,-0.5F,-1.15F,5,1,4,0.04F,-4.37F,0,0);
            return LayerDefinition.create(mesh,64,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=-roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*17;
            float open=s.fly,fold=1-open,beat=Mth.sin(t*.59F);
            float hang=s.hang,land=s.landed?1:0;
            body.y=17-.25F*hang+3.5F*land+.27F*beat*open;
            angle(body,-90*hang+5*open,0,4*Mth.sin(.088F*t));
            angle(head,-7-54*hang+9*s.feed*Mth.sin(t*.61F),15*Mth.sin(t*.09F),0);
            angle(muzzle,-7+6*s.feed*Mth.cos(t*.61F),0,0);
            angle(ear_r,-21,0,-25+6*Mth.sin(t*.21F));
            angle(ear_l,-21,0,25+5*Mth.cos(t*.18F));
            angle(leg_r,8*open,2+12*open,0);
            angle(leg_l,8*open,-2-12*open,0);
            float shoulder=-65*fold+(12+42*beat)*open;
            float elbow=149*fold+(-22+14*Mth.sin(t*.59F-.68F))*open;
            float finger=-160*fold+(-12+18*Mth.sin(t*.59F-1.21F))*open;
            angle(arm_r,0,2-open,shoulder);
            angle(arm_l,0,open-2,-shoulder);
            angle(wing_r,0,-6+24*open,elbow);
            angle(wing_l,0,6-24*open,-elbow);
            angle(tip_r,0,-14-21*open,finger);
            angle(tip_l,0,14+21*open,-finger);
            if(s.landed)contact.settle(body);
        }
        private final CanopyRenderer contact=new CanopyRenderer();
    }
}
