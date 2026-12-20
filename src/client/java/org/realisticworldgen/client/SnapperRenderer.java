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
import org.realisticworldgen.fabric.fauna.Snapper;

public final class SnapperRenderer extends MobRenderer<Snapper,SnapperRenderer.State,SnapperRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"alligator_snapping_turtle");
    private static final Identifier STANDARD=ID.withPath("textures/entity/alligator_snapping_turtle.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,open,swim;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public SnapperRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.47F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Snapper e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.open=Mth.lerp(partial,e.openO,e.open);
        s.swim=Mth.lerp(partial,e.swimO,e.swim);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,shell,ridge,mid,rear,ridge_l,mid_l,rear_l,ridge_r,mid_r,rear_r,head,beak,jaw,lure,worm,tail,end,arm_r,arm_l,leg_r,leg_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            shell=body.getChild("shell");
            ridge=shell.getChild("ridge");
            mid=shell.getChild("mid");
            rear=shell.getChild("rear");
            ridge_l=shell.getChild("ridge_l");
            mid_l=shell.getChild("mid_l");
            rear_l=shell.getChild("rear_l");
            ridge_r=shell.getChild("ridge_r");
            mid_r=shell.getChild("mid_r");
            rear_r=shell.getChild("rear_r");
            head=body.getChild("head");
            beak=head.getChild("beak");
            jaw=head.getChild("jaw");
            lure=jaw.getChild("lure");
            worm=lure.getChild("worm");
            tail=body.getChild("tail");
            end=tail.getChild("end");
            arm_r=body.getChild("arm_r");
            arm_l=body.getChild("arm_l");
            leg_r=body.getChild("leg_r");
            leg_l=body.getChild("leg_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-5,-2.7F,-6,10,5,13,0,0,20,0);
            var shell=box(body,"shell",46,0,-6,-2.55F,-5.44F,12,4,13,0,0,-1,0);
            box(shell,"ridge",44,29,-1.5F,-1.87F,-1.98F,3,2,4,0,0,-2,-3.35F);
            box(shell,"mid",0,29,-1.63F,-2.05F,-2.46F,3,2,5,0,0,-2,0.84F);
            box(shell,"rear",58,29,-1.5F,-1.74F,-1.77F,3,2,4,0,0,-2,4.76F);
            box(shell,"ridge_l",108,29,-1,-1.58F,-1.43F,2,2,3,0,-3.8F,-2,-2.9F);
            box(shell,"mid_l",72,29,-1,-1.74F,-2.14F,2,2,4,0,-3.95F,-2,0.54F);
            box(shell,"rear_l",16,29,-1,-1.49F,-2.46F,2,2,5,0,-3.6F,-2,4.5F);
            box(shell,"ridge_r",118,29,-1,-1.58F,-1.43F,2,2,3,0,3.8F,-2,-2.9F);
            box(shell,"mid_r",84,29,-1,-1.74F,-2.14F,2,2,4,0,3.95F,-2,0.54F);
            box(shell,"rear_r",30,29,-1,-1.49F,-2.46F,2,2,5,0,3.6F,-2,4.5F);
            var head=box(body,"head",96,0,-3.5F,-2.31F,-6.88F,7,3,8,0,0,0,-4.92F);
            box(head,"beak",96,29,-1.5F,-0.55F,-1.73F,3,3,3,0,0,-0.9F,-6.08F);
            var jaw=box(head,"jaw",22,18,-3,0.29F,-4.91F,6,2,6,0,0,0.3F,-1.58F);
            var lure=box(jaw,"lure",0,36,-0.5F,-0.75F,-0.82F,1,1,2,0,0,0.27F,-3.3F);
            box(lure,"worm",6,36,0.05F,-0.86F,-0.61F,1,1,1,0,0,-0.57F,-0.3F);
            var tail=box(body,"tail",0,18,-1.5F,-1.74F,-0.5F,3,3,8,0,0,1,5.4F);
            box(tail,"end",46,18,-1,-1.32F,-0.3F,2,2,6,0,0,0,6.14F);
            box(body,"arm_r",62,18,-0.72F,-1.05F,-1.9F,3,4,4,0,4.03F,0.65F,-4.1F);
            box(body,"arm_l",76,18,-2.28F,-1.05F,-1.9F,3,4,4,0,-4.03F,0.65F,-4.1F);
            box(body,"leg_r",90,18,-0.85F,-1.45F,-1.94F,3,4,4,0,4.15F,0.77F,4.44F);
            box(body,"leg_l",104,18,-2.15F,-1.45F,-1.94F,3,4,4,0,-4.15F,0.77F,4.44F);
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
            float wait=s.open,move=Math.max(s.swim,speed*(1-wait));
            float flick=Mth.sin(t*.78F)*wait;
            float reach=Mth.sin(t*.187F)*move;
            angle(ridge,-14,0,0);
            angle(mid,-13,0,0);
            angle(rear,-12,0,0);
            angle(ridge_l,-15,0,13);
            angle(mid_l,-14,0,15);
            angle(rear_l,-11,0,14);
            angle(ridge_r,-15,0,-13);
            angle(mid_r,-14,0,-15);
            angle(rear_r,-11,0,-14);
            angle(body,2*reach,0,2*reach);
            angle(head,1+31*wait+Mth.sin(.076F*t),Math.clamp(s.yRot,-23,23),0);
            angle(beak,-22,0,0);
            angle(jaw,-2-38*wait,0,0);
            lure.visible=wait>.34F;
            angle(lure,20*wait,0,-29*wait+23*flick);
            angle(worm,-21-23*wait,0,28*wait+31*Mth.sin(t*.78F-.91F));
            angle(tail,9-10*move,24*reach,0);
            angle(end,-13+12*move,18*Mth.sin(.187F*t-.93F)*move,0);
            angle(arm_r,12+29*reach-17*move,0,24+26*move);
            angle(arm_l,12-29*reach-17*move,0,-24-26*move);
            angle(leg_r,-17-13*move-19*reach,0,21+16*move);
            angle(leg_l,-17-13*move+19*reach,0,-21-16*move);
            if(s.grounded)contact.settle(body);
        }
    }
}
