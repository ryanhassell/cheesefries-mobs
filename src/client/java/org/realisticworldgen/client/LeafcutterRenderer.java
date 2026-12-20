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
import org.realisticworldgen.fabric.fauna.Leafcutter;

public final class LeafcutterRenderer extends MobRenderer<Leafcutter,LeafcutterRenderer.State,LeafcutterRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"leafcutter_ant");
    private static final Identifier STANDARD=ID.withPath("textures/entity/leafcutter_ant.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public boolean loaded;
        public float phase,snip;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public LeafcutterRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.09F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        pose.scale(1/3F,1/3F,1/3F);
    }
    @Override public void extractRenderState(Leafcutter e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.loaded=e.laden();
        s.snip=Mth.lerp(partial,e.snipO,e.snip);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,waist,gaster,head,bite,leaf,feel_r,feel_l,front_r,front_l,mid_r,mid_l,back_r,back_l,hand_r,hand_l,knee_r,knee_l,foot_r,foot_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            waist=body.getChild("waist");
            gaster=waist.getChild("gaster");
            head=body.getChild("head");
            bite=head.getChild("bite");
            leaf=bite.getChild("leaf");
            feel_r=head.getChild("feel_r");
            feel_l=head.getChild("feel_l");
            front_r=body.getChild("front_r");
            front_l=body.getChild("front_l");
            mid_r=body.getChild("mid_r");
            mid_l=body.getChild("mid_l");
            back_r=body.getChild("back_r");
            back_l=body.getChild("back_l");
            hand_r=front_r.getChild("hand_r");
            hand_l=front_l.getChild("hand_l");
            knee_r=mid_r.getChild("knee_r");
            knee_l=mid_l.getChild("knee_l");
            foot_r=back_r.getChild("foot_r");
            foot_l=back_l.getChild("foot_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,29,-1.5F,-1.55F,-3,3,3,6,0,0,20.55F,0);
            var waist=box(body,"waist",4,53,-1,-0.95F,-0.33F,2,2,3,0,0,-0.05F,2);
            box(waist,"gaster",0,38,-2,-1.99F,-0.47F,4,4,5,0,0,0.05F,2.16F);
            var head=box(body,"head",0,20,-2.5F,-2.21F,-3.99F,5,4,5,0,0,-0.15F,-2.27F);
            var bite=box(head,"bite",14,53,-1.5F,-0.93F,-2.03F,3,2,2,0,0,0,-3.53F);
            box(bite,"leaf",0,0,0,-9.68F,-1.4F,0,10,10,0,0,-0.4F,-1.5F);
            box(head,"feel_r",18,38,-0.5F,-0.55F,-4.4F,1,1,5,0,1.32F,-1.18F,-3.43F);
            box(head,"feel_l",0,47,-0.5F,-0.55F,-4.4F,1,1,5,0,-1.32F,-1.18F,-3.43F);
            var front_r=box(body,"front_r",0,59,-0.45F,-0.5F,-0.5F,4,1,1,0,1,-0.05F,-1.79F);
            var front_l=box(body,"front_l",10,59,-3.55F,-0.5F,-0.5F,4,1,1,0,-1,-0.05F,-1.79F);
            var mid_r=box(body,"mid_r",20,59,-0.45F,-0.5F,-0.5F,4,1,1,0,1,-0.05F,0);
            var mid_l=box(body,"mid_l",0,61,-3.55F,-0.5F,-0.5F,4,1,1,0,-1,-0.05F,0);
            var back_r=box(body,"back_r",10,61,-0.45F,-0.5F,-0.5F,4,1,1,0,1,-0.05F,1.79F);
            var back_l=box(body,"back_l",20,61,-3.55F,-0.5F,-0.5F,4,1,1,0,-1,-0.05F,1.79F);
            box(front_r,"hand_r",12,47,-0.48F,-0.94F,-0.5F,1,5,1,0.13F,3.1F,0,0);
            box(front_l,"hand_l",16,47,-0.52F,-0.94F,-0.5F,1,5,1,0.13F,-3.1F,0,0);
            box(mid_r,"knee_r",20,47,-0.48F,-0.74F,-0.5F,1,5,1,0.13F,3.1F,0,0);
            box(mid_l,"knee_l",24,47,-0.52F,-0.74F,-0.5F,1,5,1,0.13F,-3.1F,0,0);
            box(back_r,"foot_r",28,47,-0.48F,-1,-0.5F,1,5,1,0.13F,3.1F,0,0);
            box(back_l,"foot_l",0,53,-0.52F,-1,-0.5F,1,5,1,0.13F,-3.1F,0,0);
            return LayerDefinition.create(mesh,32,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=-roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*3;
            float speed=Math.min(1,s.walkAnimationSpeed*3);
            float cycle=s.walkAnimationPos*4.1F;
            float stride=Mth.sin(cycle)*speed,up=Mth.cos(cycle)*speed;
            float wag=Mth.sin(t*.43F);
            leaf.visible=s.loaded;
            angle(head,9+13*s.snip+stride*2,Math.clamp(s.yRot,-24,24),0);
            angle(bite,Math.abs(s.snip)*9*Mth.sin(t*1.4F),0,0);
            angle(gaster,-8-19*Math.max(s.snip,0)+stride*5,wag*4,0);
            angle(leaf,-24-14*s.snip+stride*4,18+wag*5,-3+stride*7);
            angle(feel_r,22+8*wag,-33+7*Mth.sin(t*.34F),0);
            angle(feel_l,18-7*Mth.cos(t*.36F),38-8*Mth.sin(t*.287F),0);
            // Front and rear on one side share a beat with the opposite middle foot.
            leg(front_r,hand_r,1,32,stride,up);
            leg(mid_l,knee_l,-1,0,stride,up);
            leg(back_r,foot_r,1,-39,stride,up);
            leg(front_l,hand_l,-1,32,-stride,-up);
            leg(mid_r,knee_r,1,0,-stride,-up);
            leg(back_l,foot_l,-1,-39,-stride,-up);
            contact.settle(body);
        }
        private static void leg(ModelPart root,ModelPart toe,int side,float yaw,float stride,float up) {
            float lift=Math.max(0,up);
            angle(root,0,side*(yaw+stride*17),side*(15+lift*13));
            angle(toe,0,0,side*(5-9*lift));
        }
    }
}
