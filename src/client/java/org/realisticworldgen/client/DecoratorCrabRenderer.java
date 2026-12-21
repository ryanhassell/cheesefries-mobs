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
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.DecoratorCrab;

public final class DecoratorCrabRenderer extends MobRenderer<DecoratorCrab,DecoratorCrabRenderer.State,DecoratorCrabRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"decorator_crab");
    private static final Identifier STANDARD=ID.withPath("textures/entity/decorator_crab.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    private final ItemModelResolver items;
    public static final class State extends LivingEntityRenderState {
        public float phase,step,lean;
        public boolean grounded;
        public int cover;
        ItemStackRenderState sprig;
        void prepareCover(int cover) {
            this.cover=cover;
            sprig=cover!=DecoratorCrab.BARE?new ItemStackRenderState():null;
        }
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public DecoratorCrabRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.18F);
        items=context.getItemModelResolver();
        addLayer(new RenderLayer<State,Model>(this) {
            @Override public void submit(PoseStack pose,SubmitNodeCollector collector,int light,State s,float yaw,float pitch) {
                if(s.isInvisible||s.sprig==null||s.sprig.isEmpty())return;
                var m=getParentModel();
                pose.pushPose();
                m.shell.translateAndRotate(pose);
                if(s.step>=22&&s.step<48) {
                    m.claw_r.translateAndRotate(pose);
                    m.pincer_r.translateAndRotate(pose);
                    pose.translate(0,-.056F,-.116F);
                } else pose.translate(-.015F,-.204F,.074F);
                pose.rotate(com.mojang.math.Axis.ZP.rotationDegrees(163));
                pose.scale(.36F,.36F,.36F);
                s.sprig.submit(pose,collector,light,OverlayTexture.NO_OVERLAY,s.outlineColor);
                pose.popPose();
            }
        });
    }
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        pose.scale(0.45F,0.45F,0.45F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(DecoratorCrab e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.step=e.step==0?0:Mth.lerp(partial,e.stepO,e.step);
        s.prepareCover(e.cover());
        s.lean=e.lean(partial);
        if(s.sprig!=null)items.updateForLiving(s.sprig,new ItemStack(
                s.cover==DecoratorCrab.KELP?net.minecraft.world.item.Items.KELP:net.minecraft.world.item.Items.SEAGRASS),
                ItemDisplayContext.NONE,e);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart shell,face,claw_r,pincer_r,claw_l,pincer_l,upper_r,toe_r,upper_l,toe_l,mid_r,foot_r,mid_l,foot_l,back_r,rear_r,back_l,rear_l;
        Model(ModelPart root) {
            super(root);
            shell=root.getChild("shell");
            face=shell.getChild("face");
            claw_r=shell.getChild("claw_r");
            pincer_r=claw_r.getChild("pincer_r");
            claw_l=shell.getChild("claw_l");
            pincer_l=claw_l.getChild("pincer_l");
            upper_r=shell.getChild("upper_r");
            toe_r=upper_r.getChild("toe_r");
            upper_l=shell.getChild("upper_l");
            toe_l=upper_l.getChild("toe_l");
            mid_r=shell.getChild("mid_r");
            foot_r=mid_r.getChild("foot_r");
            mid_l=shell.getChild("mid_l");
            foot_l=mid_l.getChild("foot_l");
            back_r=shell.getChild("back_r");
            rear_r=back_r.getChild("rear_r");
            back_l=shell.getChild("back_l");
            rear_l=back_l.getChild("rear_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var shell=box(mesh.getRoot(),"shell",0,0,-3,-2,-2,6,4,6,0,0,20,0);
            box(shell,"face",24,0,-2,-1.54F,-3.55F,4,3,4,0,0,0,-1.45F);
            var claw_r=box(shell,"claw_r",40,0,-0.25F,-0.93F,-4.34F,1,2,5,0.19F,1.84F,0.49F,-1.66F);
            box(claw_r,"pincer_r",88,0,-0.96F,-0.88F,-2.55F,2,2,3,0.056F,0.25F,-0.1F,-3.68F);
            var claw_l=box(shell,"claw_l",52,0,-0.75F,-0.93F,-4.34F,1,2,5,0.19F,-1.84F,0.49F,-1.66F);
            box(claw_l,"pincer_l",98,0,-1.04F,-0.88F,-2.55F,2,2,3,0.056F,-0.25F,-0.1F,-3.68F);
            var upper_r=box(shell,"upper_r",14,10,-0.21F,-0.58F,-0.7F,5,1,1,0.253F,2.34F,-0.04F,-1.17F);
            box(upper_r,"toe_r",64,0,-0.5F,-0.49F,-0.57F,1,6,1,0.11F,4.07F,0.02F,-0.12F);
            var upper_l=box(shell,"upper_l",26,10,-4.79F,-0.58F,-0.7F,5,1,1,0.253F,-2.34F,-0.04F,-1.17F);
            box(upper_l,"toe_l",68,0,-0.5F,-0.49F,-0.57F,1,6,1,0.11F,-4.07F,0.02F,-0.12F);
            var mid_r=box(shell,"mid_r",108,0,-0.23F,-0.7F,-0.51F,6,1,1,0.263F,2.38F,-0.2F,0.74F);
            box(mid_r,"foot_r",72,0,-0.43F,-0.32F,-0.51F,1,6,1,0.105F,5.04F,-0.07F,0);
            var mid_l=box(shell,"mid_l",0,10,-5.77F,-0.7F,-0.51F,6,1,1,0.263F,-2.38F,-0.2F,0.74F);
            box(mid_l,"foot_l",76,0,-0.57F,-0.32F,-0.51F,1,6,1,0.105F,-5.04F,-0.07F,0);
            var back_r=box(shell,"back_r",38,10,-0.13F,-0.63F,-0.47F,5,1,1,0.35F,2.32F,-0.18F,2.73F);
            box(back_r,"rear_r",80,0,-0.5F,-0.66F,-0.49F,1,6,1,0.09F,4.23F,0.02F,0);
            var back_l=box(shell,"back_l",50,10,-4.87F,-0.63F,-0.47F,5,1,1,0.35F,-2.32F,-0.18F,2.73F);
            box(back_l,"rear_l",84,0,-0.5F,-0.66F,-0.49F,1,6,1,0.09F,-4.23F,0.02F,0);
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
            float walk=18*Mth.sin(2*s.walkAnimationPos)*speed;
            float snip=Math.clamp(Math.min(s.step/14,(32-s.step)/10),0,1);
            float tuck=Math.clamp(Math.min((s.step-25)/21,(72-s.step)/15),0,1);
            angle(face,-7-5*snip+15*tuck,-7*snip-12*tuck,0);
            angle(claw_r,-10-11*snip+82*tuck,-18-7*snip-26*tuck,0);
            angle(pincer_r,20-21*snip+57*tuck,38+9*snip-19*tuck,9*snip+5*tuck);
            angle(claw_l,-8+11*tuck+3*Mth.sin(.087F*t),18+10*tuck,0);
            angle(pincer_l,15+3*Mth.sin(t*.13F),-36,0);
            angle(upper_r,0,38+walk,24+Math.max(0,walk)*.5F);
            angle(upper_l,0,-38+walk,-24+Math.min(0,walk)*.5F);
            angle(mid_r,0,3-walk,17-Math.min(0,walk)*.5F);
            angle(mid_l,0,-3-walk,-17-Math.max(0,walk)*.5F);
            angle(back_r,0,-38+walk,18+Math.max(0,walk)*.5F);
            angle(back_l,0,38+walk,-18+Math.min(0,walk)*.5F);
            angle(toe_r,0,0,-46);
            angle(toe_l,0,0,46);
            angle(foot_r,0,0,-34);
            angle(foot_l,0,0,34);
            angle(rear_r,0,0,-39);
            angle(rear_l,0,0,39);
            if(s.step==0&&s.cover!=DecoratorCrab.BARE&&s.lean!=0) {
                float bank=s.lean*(1-speed)*(s.phase<Mth.PI?.15F:-.15F);
                shell.zRot=bank;
                shell.x=2.85F*bank;
                face.zRot=-.55F*bank;
                claw_r.zRot-=bank;
                claw_l.zRot-=bank;
                // Counter-rotate each hip and knee for its segment lengths
                // and yaw. The existing sprig layer inherits the shell tilt.
                brace(upper_r,toe_r,bank,1.42F,.63F);
                brace(upper_l,toe_l,bank,1.42F,.63F);
                brace(mid_r,foot_r,bank,1.49F,.49F);
                brace(mid_l,foot_l,bank,1.49F,.49F);
                brace(back_r,rear_r,bank,1.37F,.58F);
                brace(back_l,rear_l,bank,1.37F,.58F);
            }
            contact.settle(shell);
        }

        private static void brace(ModelPart upper,ModelPart foot,float bank,float hip,float knee) {
            upper.zRot-=hip*bank;
            foot.zRot+=knee*bank;
        }
    }
}
