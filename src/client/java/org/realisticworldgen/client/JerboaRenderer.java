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
import org.realisticworldgen.fabric.fauna.Jerboa;

public final class JerboaRenderer extends MobRenderer<Jerboa,JerboaRenderer.State,JerboaRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"lesser_egyptian_jerboa");
    private static final Identifier STANDARD=ID.withPath("textures/entity/lesser_egyptian_jerboa.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        final CompanionMotion companion=new CompanionMotion();
        public float phase,spring,bank;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public JerboaRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.13F);
    }
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        pose.scale(.5F,.5F,.5F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public boolean shouldRender(Jerboa entity,net.minecraft.client.renderer.culling.Frustum frustum,
                                          double x,double y,double z,float partial) {
        return !CompanionMotion.hidden(entity)&&super.shouldRender(entity,frustum,x,y,z,partial);
    }
    @Override protected float getShadowRadius(State state) {
        return state.companion.carried?0:super.getShadowRadius(state);
    }
    @Override public void extractRenderState(Jerboa e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.companion.readSeat(e,s,partial);
        s.spring=Mth.lerp(partial,e.springO,e.spring);
        s.bank=Mth.lerp(partial,e.bankO,e.bank);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
        if(s.companion.carried) {
            s.grounded=true;
            s.scale*=.92F;
            s.spring=s.bank=0;
        }
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,head,ear_r,ear_l,paw_r,paw_l,hip_r,hip_l,shin_r,shin_l,foot_r,foot_l,tail,brush;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            ear_r=head.getChild("ear_r");
            ear_l=head.getChild("ear_l");
            paw_r=body.getChild("paw_r");
            paw_l=body.getChild("paw_l");
            hip_r=body.getChild("hip_r");
            hip_l=body.getChild("hip_l");
            shin_r=hip_r.getChild("shin_r");
            shin_l=hip_l.getChild("shin_l");
            foot_r=shin_r.getChild("foot_r");
            foot_l=shin_l.getChild("foot_l");
            tail=body.getChild("tail");
            brush=tail.getChild("brush");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2.5F,-3,-3.5F,5,6,7,0,0,18,0);
            var head=box(body,"head",0,23,-2.5F,-3.32F,-3.72F,5,4,5,0.164F,0,-1.13F,-2.6F);
            box(head,"ear_r",0,55,-1,-2.46F,-0.5F,2,3,1,0,1.52F,-2.81F,-0.03F);
            box(head,"ear_l",6,55,-1,-2.46F,-0.5F,2,3,1,0,-1.52F,-2.81F,-0.03F);
            box(body,"paw_r",12,55,-0.5F,-0.55F,-0.5F,1,3,1,0.11F,1.96F,0.31F,-2.62F);
            box(body,"paw_l",16,55,-0.5F,-0.55F,-0.5F,1,3,1,0.11F,-1.96F,0.31F,-2.62F);
            var hip_r=box(body,"hip_r",0,48,-0.74F,-0.82F,-1.37F,2,4,3,0,2,0.48F,1.47F);
            var hip_l=box(body,"hip_l",10,48,-1.26F,-0.82F,-1.37F,2,4,3,0,-2,0.48F,1.47F);
            var shin_r=box(hip_r,"shin_r",20,48,-0.5F,-0.54F,-0.5F,1,4,1,0.09F,0.31F,2.54F,0);
            var shin_l=box(hip_l,"shin_l",24,48,-0.5F,-0.54F,-0.5F,1,4,1,0.09F,-0.31F,2.54F,0);
            box(shin_r,"foot_r",0,41,-1,-0.5F,-5.08F,2,1,6,0,0,3.16F,0);
            box(shin_l,"foot_l",16,41,-1,-0.5F,-5.08F,2,1,6,0,0,3.16F,0);
            var tail=box(body,"tail",0,13,-0.5F,-0.5F,-0.75F,1,1,9,0,0,0.74F,2.91F);
            box(tail,"brush",0,32,-0.5F,-0.5F,-0.54F,1,1,8,0.23F,0,0,7.81F);
            return LayerDefinition.create(mesh,32,64);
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
            float leap=s.spring;
            float stride=Mth.sin(2.04F*s.walkAnimationPos)*speed*(1-leap);
            float twitch=Math.max(0,Mth.sin(t*.18F)-.79F)*53;
            angle(body,24-16*leap,0,4*s.bank);
            angle(head,-21+14*leap+.9F*Mth.sin(t*.12F)-s.xRot*.4F,
                    Math.clamp(s.yRot,-28,28),0);
            angle(ear_r,29-twitch+13*leap,14,-21);
            angle(ear_l,26+twitch+11*leap,-15,21);
            angle(paw_r,20-16*leap,0,-36+22*leap);
            angle(paw_l,20-16*leap,0,36-22*leap);
            angle(hip_r,33-60*leap+15*stride,0,0);
            angle(hip_l,33-68*leap-15*stride,0,0);
            angle(shin_r,-79+56*leap,0,0);
            angle(shin_l,-79+61*leap,0,0);
            // Seat both heels just below the rounded hock joint.
            foot_r.y+=.06F*(1-leap);
            foot_l.y+=.06F*(1-leap);
            angle(foot_r,22-82*leap-15*stride,-9,0);
            angle(foot_l,22-74*leap+15*stride,9,0);
            angle(tail,-12-6*leap,-18*(1-leap)-23*s.bank,0);
            angle(brush,-18+20*leap,-12*(1-leap)-19*s.bank+6*Mth.sin(t*.21F),0);
            if(s.grounded) {
                companion(s.companion,t);
                contact.settle(body);
            }
        }

        private void companion(CompanionMotion pet,float t) {
            float meal=pet.meal(),rest=pet.rest*(1-meal),hold=meal+rest;
            if(hold<=0)return;
            // Crouch low with the tail tucked to one side. Eat with both paws,
            // then clean the nose with the right paw as the tail brush flicks up.
            float nibble=meal*(pet.beat(.28F,.09F)+pet.beat(.44F,.08F));
            float wipe=meal*pet.beat(.68F,.18F);
            float flick=meal*pet.beat(.81F,.16F);
            body.zRot*=1-hold;
            head.xRot=head.xRot*(1-hold)+.48F*meal+.13F*nibble-.08F*flick+.56F*rest;
            head.y+=.28F*rest+.21F*nibble;
            head.zRot=.22F*wipe-.12F*rest;
            head.yRot=head.yRot*(1-hold)-.35F*wipe+.16F*rest;
            ear_r.xRot+=.68F*rest-.32F*flick;
            ear_l.xRot+=.57F*rest+.42F*wipe;
            paw_r.xRot=paw_r.xRot*(1-hold)-1.41F*meal-.43F*wipe-.86F*rest;
            paw_l.xRot=paw_l.xRot*(1-hold)-1.41F*meal+.46F*wipe-.86F*rest;
            paw_r.x-=.91F*meal;
            paw_l.x+=.91F*meal;
            paw_r.zRot*=1-meal;
            paw_l.zRot*=1-meal;
            // Fold the knees without changing the global angle of the long toes.
            hip_l.xRot-=.32F*rest;
            hip_r.xRot-=.32F*rest;
            shin_l.xRot+=.51F*rest;
            shin_r.xRot+=.51F*rest;
            foot_l.xRot-=.19F*rest;
            foot_r.xRot-=.19F*rest;
            tail.xRot+=.12F*meal+.33F*rest;
            tail.yRot-=.68F*rest+.14F*nibble;
            brush.xRot+=.31F*flick+.07F*rest;
            brush.yRot-=.87F*rest-.44F*flick;
            ear_l.zRot+=rest*.12F*Mth.sin(t*.11F);
        }
    }
}
