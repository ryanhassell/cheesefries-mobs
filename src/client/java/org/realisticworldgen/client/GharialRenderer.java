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
import org.realisticworldgen.fabric.fauna.Gharial;

public final class GharialRenderer extends MobRenderer<Gharial,GharialRenderer.State,GharialRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"gharial");
    private static final Identifier STANDARD=ID.withPath("textures/entity/gharial.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,swim,sweep,jaw,bask;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public GharialRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.67F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Gharial e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.swim=Mth.lerp(partial,e.swimO,e.swim);
        s.sweep=Mth.lerp(partial,e.sweepO,e.sweep);
        s.jaw=Mth.lerp(partial,e.jawO,e.jaw);
        s.bask=Mth.lerp(partial,e.baskO,e.bask);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,neck,head,upper,lower,nose,base,tail,end,fin,arm_r,arm_l,leg_r,leg_l,foot_r,foot_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            upper=head.getChild("upper");
            lower=head.getChild("lower");
            nose=upper.getChild("nose");
            base=body.getChild("base");
            tail=base.getChild("tail");
            end=tail.getChild("end");
            fin=end.getChild("fin");
            arm_r=body.getChild("arm_r");
            arm_l=body.getChild("arm_l");
            leg_r=body.getChild("leg_r");
            leg_l=body.getChild("leg_l");
            foot_r=leg_r.getChild("foot_r");
            foot_l=leg_l.getChild("foot_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-4,-3,-8,8,6,16,0,0,20,0);
            var neck=box(body,"neck",94,22,-3,-2.8F,-5.85F,6,5,7,0,0,0,-6.4F);
            var head=box(neck,"head",0,39,-2.5F,-1.99F,-6.25F,5,4,8,0,0,0,-4.25F);
            var upper=box(head,"upper",48,0,-1,-0.67F,-15.04F,2,1,16,0.118F,0,0.3F,-4.65F);
            box(head,"lower",84,0,-1,-0.13F,-15.23F,2,1,16,0,0,0.9F,-4.65F);
            box(upper,"nose",16,51,-1.5F,-1.54F,-1.4F,3,2,3,0,0,-0.3F,-14.3F);
            var base=box(body,"base",0,22,-3,-2.74F,-1.4F,6,5,12,0,0,0,6.4F);
            var tail=box(base,"tail",36,22,-2,-2.37F,-1.3F,4,4,12,0,0,0,8.9F);
            var end=box(tail,"end",68,22,-1,-1.51F,-0.6F,2,3,11,0,0,0,9.1F);
            box(end,"fin",26,39,-0.5F,-1.12F,-1,1,1,9,0,0,-1,1.6F);
            box(body,"arm_r",74,39,-0.85F,-1.12F,-1.35F,3,5,3,0,3.45F,0,-5.65F);
            box(body,"arm_l",86,39,-2.15F,-1.12F,-1.35F,3,5,3,0,-3.45F,0,-5.65F);
            var leg_r=box(body,"leg_r",46,39,-0.65F,-1.05F,-2,3,5,4,0,3.5F,0,5.1F);
            var leg_l=box(body,"leg_l",60,39,-2.35F,-1.05F,-2,3,5,4,0,-3.5F,0,5.1F);
            box(leg_r,"foot_r",98,39,-1.4F,-0.59F,-3.1F,3,2,5,0,0.9F,3.6F,0);
            box(leg_l,"foot_l",0,51,-1.6F,-0.59F,-3.1F,3,2,5,0,-0.9F,3.6F,0);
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
            float swim=s.swim,swipe=s.sweep;
            float stride=Mth.sin(s.walkAnimationPos*.82F)*speed*(1-swim);
            float pulse=t*.29F;
            float travel=swim*(.25F+.75F*speed);
            float bend=travel*Mth.sin(pulse);
            float sun=s.grounded?s.bask*(1-swim)*(1-Math.abs(swipe)):0;
            float look=Math.clamp(s.yRot,-36,36)*(1-Math.abs(swipe))*(1-sun);
            angle(body,0,8*bend+5*stride,1.6F*stride);
            angle(neck,4-3*swim+3*sun,look*.47F+25*swipe-8*bend,0);
            angle(head,2-3*swim+5*sun,look*.53F+24*swipe,0);
            float gape=sun>0?(16+Mth.sin(t*.12F))*sun:0;
            angle(lower,-13*s.jaw-gape,0,0);
            angle(arm_r,-11-61*swim+28*stride,0,28-8*swim);
            angle(arm_l,-11-61*swim-28*stride,0,-28+8*swim);
            angle(leg_r,-25-56*swim-24*stride,0,35-11*swim);
            angle(leg_l,-25-56*swim+24*stride,0,-35+11*swim);
            angle(foot_r,25-117*swim+14*stride,-22*(1-swim),-35+20*swim);
            angle(foot_l,25-117*swim-14*stride,22*(1-swim),35-20*swim);
            angle(base,3-3*swim,travel*18*Mth.sin(pulse-.79F)-swipe*9-8*stride,0);
            angle(tail,2-2*swim,travel*25*Mth.sin(pulse-1.68F)-swipe*12-12*stride,0);
            angle(end,-3+3*swim,travel*33*Mth.sin(pulse-2.59F)-swipe*21-9*stride,0);
            angle(fin,-1,0,0);
            if(s.grounded&&swim<.1F)contact.settle(body);
        }
    }
}
