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
import org.realisticworldgen.fabric.fauna.Komodo;

public final class KomodoRenderer extends MobRenderer<Komodo,KomodoRenderer.State,KomodoRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"komodo_dragon");
    private static final Identifier STANDARD=ID.withPath("textures/entity/komodo_dragon.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,gape,snap,trail,bask,sniff;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public KomodoRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.62F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Komodo e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.gape=Mth.lerp(partial,e.gapeO,e.gape);
        s.snap=Mth.lerp(partial,e.snapO,e.snap);
        s.trail=Mth.lerp(partial,e.trailO,e.trail);
        s.bask=Mth.lerp(partial,e.baskO,e.bask);
        s.sniff=Mth.lerp(partial,e.sniffO,e.sniff);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,neck,head,jaw,tongue,tail,mid,tip,arm_r,foot_r,arm_l,foot_l,thigh_r,paw_r,thigh_l,paw_l;
        Model(ModelPart root) {
            super(root,net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
            body=root.getChild("body");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            jaw=head.getChild("jaw");
            tongue=head.getChild("tongue");
            tail=body.getChild("tail");
            mid=tail.getChild("mid");
            tip=mid.getChild("tip");
            arm_r=body.getChild("arm_r");
            foot_r=arm_r.getChild("foot_r");
            arm_l=body.getChild("arm_l");
            foot_l=arm_l.getChild("foot_l");
            thigh_r=body.getChild("thigh_r");
            paw_r=thigh_r.getChild("paw_r");
            thigh_l=body.getChild("thigh_l");
            paw_l=thigh_l.getChild("paw_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-4,-3.5F,-9,8,7,18,0,0,17.5F,0);
            var neck=box(body,"neck",88,0,-3,-2.72F,-8.23F,6,6,10,0.16F,0,-0.5F,-6.77F);
            var head=box(neck,"head",58,25,-2.5F,-3,-7.83F,5,4,9,0.21F,0,0,-6.7F);
            box(head,"jaw",0,40,-2.5F,0.7F,-6.3F,5,2,8,0.047F,0,0.5F,-1.33F);
            box(head,"tongue",0,50,-1.5F,-0.11F,-6.26F,3,0,7,0,0,0.9F,-7.37F);
            var tail=box(body,"tail",52,0,-3,-2.9F,-1.45F,6,6,12,0,0,0.1F,7.45F);
            var mid=box(tail,"mid",0,25,-2,-2.14F,-1.48F,4,4,11,0,0,0.1F,9.03F);
            box(mid,"tip",30,25,-1,-0.84F,-1.44F,2,2,12,0,0,0,7.96F);
            var arm_r=box(body,"arm_r",58,40,-1.68F,-1.5F,-1.9F,3,6,4,0,-3,0,-6.1F);
            var foot_r=box(arm_r,"foot_r",86,40,-1.5F,-0.659F,-2.82F,3,4,4,0.145F,-0.05F,3.5F,-0.3F);
            box(foot_r,"claws",20,50,-1.5F,3.101F,-4.82F,3,1,4,0,0,0,0);
            var arm_l=box(body,"arm_l",72,40,-1.32F,-1.5F,-1.9F,3,6,4,0,3,0,-6.1F);
            var foot_l=box(arm_l,"foot_l",100,40,-1.5F,-0.659F,-2.82F,3,4,4,0.145F,0.05F,3.5F,-0.3F);
            box(foot_l,"claws",34,50,-1.5F,3.101F,-4.82F,3,1,4,0,0,0,0);
            var thigh_r=box(body,"thigh_r",86,25,-2.36F,-1.28F,-2.2F,4,6,5,0,-2.9F,-0.06F,6.25F);
            var paw_r=box(thigh_r,"paw_r",26,40,-1.51F,-1.181F,-2.03F,3,5,5,0.05F,-0.52F,3.64F,-0.1F);
            box(paw_r,"claws",48,50,-1.51F,3.579F,-4.03F,3,1,4,0,0,0,0);
            var thigh_l=box(body,"thigh_l",104,25,-1.64F,-1.28F,-2.2F,4,6,5,0,2.9F,-0.06F,6.25F);
            var paw_l=box(thigh_l,"paw_l",42,40,-1.49F,-1.181F,-2.03F,3,5,5,0.05F,0.52F,3.64F,-0.1F);
            box(paw_l,"claws",62,50,-1.49F,3.579F,-4.03F,3,1,4,0,0,0,0);
            return LayerDefinition.create(mesh,128,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*9;
            float speed=Math.min(1,s.walkAnimationSpeed*1.7F);
            float threat=s.gape;
            float bite=s.snap;
            float walk=Math.max(speed,.18F*s.trail);
            float stride=Mth.sin(s.walkAnimationPos*.51F)*walk;
            float sway=Mth.sin(s.walkAnimationPos*.51F-1.15F)*walk;
            float bask=s.grounded?s.bask*(1-speed)*(1-threat)*(1-bite)*(1-s.trail):0;
            float breath=Mth.sin(t*.095F)*bask;
            float look=Math.clamp(s.yRot,-32,32)*(1-bask);
            float sniff=s.grounded&&speed<.01F&&threat==0&&bite==0&&s.trail==0&&s.bask==0?s.sniff:0;
            float beat=Mth.sin(t*(.15F+.12F*s.trail));
            if(sniff>0)beat=Mth.lerp(sniff,beat,Mth.sin(t*.47F));
            float tongueBeat=Math.max(0,beat);
            float sample=Math.clamp(3*tongueBeat-1.9F,0,1)*(1-threat)*(1-bite);
            float tracking=s.trail*(1-threat);
            body.z-=1.3F*bite;
            angle(body,0,4*stride,1.7F*sway);
            angle(neck,5+16*threat-7*bite-12*tracking+14*bask+1.8F*breath+11*sniff,look*.51F-5*stride,0);
            angle(head,-14-7*threat+10*bite+8*tracking+1.6F*Mth.sin(.14F*t)-6*bask+9*sniff,look*.49F+4*breath,0);
            angle(jaw,-28*threat*(1-bite)-2*sample,0,0);
            tongue.visible=sample>.025F;
            tongue.zScale=Math.max(.025F,sample);
            angle(tongue,-6-10*tracking+4*Mth.sin(.85F*t),6*Mth.sin(.32F*t),0);
            angle(tail,9-2*threat-5.4F*bask,9-26*threat-13*sway+10*bask,0);
            angle(mid,6-2*threat-3.8F*bask,13-31*threat-14*walk*Mth.sin(s.walkAnimationPos*.51F-2)+7*bask,0);
            angle(tip,-14+5*threat+15*bask,-14+14*walk*Mth.sin(s.walkAnimationPos*.51F-3)+4*Mth.sin(.09F*t),0);
            step(arm_r,foot_r,1,stride,true,bask);
            step(arm_l,foot_l,-1,-stride,true,bask);
            step(thigh_r,paw_r,1,-stride,false,bask);
            step(thigh_l,paw_l,-1,stride,false,bask);
            if(s.grounded)contact.settle(body);
        }
        private static void step(ModelPart upper,ModelPart lower,int side,float stride,boolean front,float bask) {
            float leading=Math.max(0,stride);
            float trailing=Math.max(0,-stride);
            if(front) {
                angle(upper,12-21*leading+16*trailing,-side*(-9+11*leading+9*trailing),side*(41+5*leading-3*trailing));
                angle(lower,-15.43F+23.19F*leading-9.75F*trailing,
                        -side*(-14.72F+5.93F*leading-14.89F*trailing),side*(-38.1F-9.59F*leading+9.67F*trailing));
            } else {
                angle(upper,-23-8*leading+16*trailing,0,side*(46-4*leading+4*trailing));
                angle(lower,15.9F+6.63F*leading-11.13F*trailing,
                        -side*(-7.72F+4.86F*leading-11.84F*trailing),side*(-50.56F+2.96F*leading-1.25F*trailing));
            }
            // Open the elbows and knees while keeping the claws under the body.
            upper.zRot+=side*(front?48:44)*Mth.DEG_TO_RAD*bask;
            lower.zRot-=side*(front?27:15)*Mth.DEG_TO_RAD*bask;
            if(!front)lower.xRot+=16*Mth.DEG_TO_RAD*bask;
        }
    }
}
