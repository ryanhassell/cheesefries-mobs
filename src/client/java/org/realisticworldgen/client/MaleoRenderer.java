package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.fauna.Maleo;
import org.realisticworldgen.fabric.fauna.MaleoContent;

public final class MaleoRenderer extends MobRenderer<Maleo,MaleoRenderer.State,MaleoRenderer.Model> {
    static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"maleo");
    static final ModelLayerLocation LAYER=new ModelLayerLocation(ID,"main");
    static final Identifier SKIN=ID.withPath("textures/entity/maleo.png");
    public static final class State extends LivingEntityRenderState {
        public Maleo.Task activity;
        public boolean flight;
        public float peck,phase;
        public float emergence=-1;
    }
    static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,Model::layer);
        EntityRenderers.register(ENTITY_RENDERER,MaleoContent.MALEO,MaleoRenderer::new);
    }
    public MaleoRenderer(EntityRendererProvider.Context context) {super(context,new Model(context.bakeLayer(LAYER)),.19F);}
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State s) {return SKIN;}
    @Override public void extractRenderState(Maleo bird,State s,float partial) {
        super.extractRenderState(bird,s,partial);
        s.activity=bird.task();
        s.flight=bird.flightPhase()!=BirdFlight.Phase.GROUNDED;
        s.peck=bird.peck(partial);
        s.phase=(bird.getId()&63)*.73F;
        s.emergence=bird.emergence(partial);
    }

    static final class Model extends EntityModel<State> {
        private final ModelPart rig,body,neck,head,tail,left,right,legL,legR;
        Model(ModelPart root) {
            super(root);
            rig=root.getChild("rig");
            body=rig.getChild("body");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            tail=body.getChild("tail");
            left=body.getChild("wing_l");
            right=body.getChild("wing_r");
            legL=body.getChild("leg_l");
            legR=body.getChild("leg_r");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var rig=mesh.getRoot().addOrReplaceChild("rig",CubeListBuilder.create(),PartPose.offset(0,24,0));
            var body=box(rig,"body",0,0,-2.5F,-3.1F,-4,5,6,8,0,0,-6.4F,0);
            var neck=box(body,"neck",0,14,-1.5F,-3.26F,-1.36F,3,5,3,0,0,-1.32F,-2.5F);
            var head=box(neck,"head",28,14,-1.5F,-2.3F,-1.98F,3,3,3,.18F,0,-3.02F,-.22F);
            box(head,"casque",10,22,-1,-2,-1,2,2,2,0,0,-1.71F,-.08F);
            box(head,"bill",18,22,-1,-.5F,-2,2,1,2,0,0,-.56F,-1.9F);
            box(body,"tail",12,14,-2,-1,0,4,2,4,0,0,-.99F,3.3F);
            box(body,"wing_l",26,0,-1,0,0,1,4,8,0,-2.38F,-2.6F,-2.95F);
            box(body,"wing_r",44,0,0,0,0,1,4,8,0,2.38F,-2.6F,-2.95F);
            var l=box(body,"leg_l",40,14,-.5F,0,-.5F,1,4,1,0,-1.38F,2.11F,0);
            var r=box(body,"leg_r",44,14,-.5F,0,-.5F,1,4,1,0,1.38F,2.11F,0);
            box(l,"toes_l",48,14,-1,-.32F,-2.2F,2,1,3,0,0,3.61F,0);
            box(r,"toes_r",0,22,-1,-.32F,-2.2F,2,1,3,0,0,3.61F,0);
            return LayerDefinition.create(mesh,64,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,phase=t+s.phase;
            float unit=Mth.DEG_TO_RAD;
            boolean watch=s.activity==Maleo.Task.WATCH;
            boolean scrape=s.activity==Maleo.Task.DIG||s.activity==Maleo.Task.COVER;
            float work=scrape?(float)Math.sin(phase*(s.activity==Maleo.Task.DIG?.4F:.26F)):0;
            float tip=s.flight?0:scrape?.9F+.1F*(float)Math.cos(phase*.8F):s.peck;
            float stride=(float)Math.cos(s.walkAnimationPos*1.5F)*Math.min(.55F,s.walkAnimationSpeed*1.5F);
            rig.xScale=rig.yScale=rig.zScale=.63F*(s.isBaby?.62F:1);
            body.xRot=unit*(s.flight?6:24*tip);
            body.y-=.134F*tip;
            neck.xRot=unit*(s.flight?46:19+46*tip+(watch?-6:2)*(float)Math.sin(phase*.16F));
            head.xRot=unit*(s.flight?-49:-19+2*tip+Math.clamp(s.xRot,-15,15)*(1-tip));
            head.yRot=unit*Math.clamp(s.yRot+(watch?18*(float)Math.sin(phase*.13F):0),-29,29)*(1-tip);
            head.getChild("bill").xRot=16*unit;
            head.getChild("casque").visible=!s.isBaby;
            tail.xRot=unit*(s.flight?6:40-23*tip+3*(float)Math.sin(.16F*phase));
            left.xRot=right.xRot=s.flight?Mth.HALF_PI:5*unit;
            left.zRot=s.flight?-(90-49*(float)Math.sin(phase*1.25F))*unit:0;
            right.zRot=-left.zRot;
            float liftL=Math.max(0,-work),liftR=Math.max(0,work);
            legL.xRot=s.flight?67*unit:-body.xRot+(scrape?unit*(10-42*liftL):stride);
            legR.xRot=s.flight?67*unit:-body.xRot+(scrape?unit*(10-42*liftR):-stride);
            legL.getChild("toes_l").xRot=s.flight?63*unit:-(legL.xRot+body.xRot)*.85F;
            legR.getChild("toes_r").xRot=s.flight?63*unit:-(legR.xRot+body.xRot)*.85F;
            if(s.isBaby&&!s.flight&&s.activity==Maleo.Task.FORAGE&&s.emergence>=0&&s.emergence<Maleo.EMERGE_TICKS)
                digOut(s.emergence);
        }

        private void digOut(float t) {
            // Four alternating scrapes. The head comes up before the legs extend, then a wing shake.
            float kick=t<20?(float)Math.sin(t*Mth.PI/5):0;
            float push=kick*kick;
            float crouch=1-ease((t-12)/13);
            float brace=1-ease((t-8)/11);
            float shake=t<17||t>29?0:(float)Math.sin((t-17)*Mth.PI/4);
            float blend=1-ease((t-25)/(Maleo.EMERGE_TICKS-25));
            float dip=1.8F*crouch-.32F*push;
            float unit=Mth.DEG_TO_RAD;
            body.y=Mth.lerp(blend,body.y,-6.4F+dip);
            body.xRot=Mth.lerp(blend,body.xRot,(17*crouch+5*push)*unit);
            neck.xRot=Mth.lerp(blend,neck.xRot,(16+30*brace-7*push)*unit);
            head.xRot=Mth.lerp(blend,head.xRot,(-20-14*brace)*unit);
            head.yRot=Mth.lerp(blend,head.yRot,7*kick*unit);
            tail.xRot=Mth.lerp(blend,tail.xRot,(43+17*crouch+8*push)*unit);
            left.zRot=(7*crouch+6*push+32*shake*shake)*unit;
            right.zRot=-left.zRot;
            // Lower the hips inside the crouch. The supporting foot stays flat at ground height.
            float hip=(2.11F-dip)/(float)Math.cos(body.xRot);
            legL.y=legR.y=Mth.lerp(blend,legL.y,hip);
            scratch(legL,"toes_l",kick>0?push:0,blend);
            scratch(legR,"toes_r",kick<0?push:0,blend);
        }
        private void scratch(ModelPart leg,String name,float push,float blend) {
            float sweep=push*46*Mth.DEG_TO_RAD;
            leg.xRot=Mth.lerp(blend,leg.xRot,sweep-body.xRot);
            var toes=leg.getChild(name);
            toes.xRot=Mth.lerp(blend,toes.xRot,-sweep);
        }
        private static float ease(float t) {
            t=Math.clamp(t,0,1);
            return t*t*(3-2*t);
        }
    }
}
