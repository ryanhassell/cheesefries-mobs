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
import org.realisticworldgen.fabric.fauna.Opossum;
import org.realisticworldgen.fabric.fauna.OpossumLitter;
import org.realisticworldgen.fabric.fauna.RareCoat;

public final class OpossumRenderer extends MobRenderer<Opossum,OpossumRenderer.State,OpossumRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"opossum");
    private static final Identifier STANDARD=ID.withPath("textures/entity/opossum.png");
    private static final Identifier CINNAMON=ID.withPath("textures/entity/opossum_cinnamon.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public boolean cinnamon;
        public float phase,roll;
        public float litter=-1;
        public boolean riding;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public OpossumRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.34F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        if(state.isBaby)pose.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override public Identifier getTextureLocation(State state) {return state.cinnamon?CINNAMON:STANDARD;}
    @Override public void extractRenderState(Opossum e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.cinnamon=RareCoat.present(e.getUUID());
        s.riding=e.isPassenger();
        s.roll=Mth.lerp(partial,e.rollO,e.roll);
        s.litter=e.litterTicks(partial);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle PACE=new Gait.Cycle(Gait.Pattern.WALK,.71F,6.6F);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,head,bridge,nose,earR,earL,base,tail,curl;
        final ModelPart[] legs;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");head=body.getChild("head");
            bridge=head.getChild("bridge");nose=bridge.getChild("nose");
            earR=head.getChild("ear_r");earL=head.getChild("ear_l");
            base=body.getChild("base");tail=base.getChild("tail");curl=tail.getChild("curl");
            legs=new ModelPart[]{body.getChild("paw_r"),body.getChild("paw_l"),
                    body.getChild("foot_r"),body.getChild("foot_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-4,-4,-6.5F,8,8,14,0,0,17.5F,0);
            var head=box(body,"head",0,22,-3.5F,-3,-5,7,6,6,0,0,-0.3F,-5);
            var bridge=box(head,"bridge",28,34,-2,-2,-3.5F,4,4,4,0,0,0.8F,-3.5F);
            box(bridge,"nose",20,43,-1.5F,-0.8F,-3,3,2,4,0,0,0.4F,-2.5F);
            box(head,"ear_r",34,43,-0.75F,-2.8F,-0.5F,2,3,1,0,2.9F,-2.2F,-1.2F);
            box(head,"ear_l",40,43,-1.25F,-2.8F,-0.5F,2,3,1,0,-2.9F,-2.2F,-1.2F);
            box(body,"paw_r",0,43,-1,-1.4F,-1.75F,2,5,3,0,2.25F,2.9F,-4.1F);
            box(body,"paw_l",10,43,-1,-1.4F,-1.75F,2,5,3,0,-2.25F,2.9F,-4.1F);
            box(body,"foot_r",0,34,-1.5F,-1.3F,-2.3F,3,5,4,0,2.25F,2.8F,4.75F);
            box(body,"foot_l",14,34,-1.5F,-1.3F,-2.3F,3,5,4,0,-2.25F,2.8F,4.75F);
            var base=box(body,"base",26,22,-1.5F,-1.5F,-0.5F,3,3,6,0,0,-0.2F,5.9F);
            var tail=box(base,"tail",44,22,-1,-1,-0.4F,2,2,7,0,0,0,4);
            box(tail,"curl",44,34,-0.5F,-0.5F,0,1,1,7,0,0,0,5.1F);
            return LayerDefinition.create(mesh,64,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,rest=s.roll,awake=1-rest;
            float seek=s.riding||s.isBaby||rest>0?0:ease(Math.min(s.litter,OpossumLitter.DURATION-s.litter)/9);
            float gait=s.walkAnimationPos,walk=s.riding?0:awake*(1-seek)*Gait.settle(s.walkAnimationSpeed);
            float sniff=awake*Math.max(0,Mth.cos(t*.125F+s.phase));
            float sway=walk*.04F*Gait.roll(PACE,gait,4);
            float angle=rest*Mth.HALF_PI;
            // Raise the lower corner through the turn, then settle on the side.
            body.y+=2.5F*rest-4*(Mth.sin(angle)+Mth.cos(angle)-1);
            body.zRot=angle+sway;
            if(s.isBaby) {
                head.xScale=head.yScale=head.zScale=1.1F;
                bridge.zScale=.85F;
                base.zScale=.83F;
            }
            head.xRot=.15F+awake*Math.clamp(s.xRot,-23,5)*Mth.DEG_TO_RAD+.105F*sniff;
            head.yRot=awake*Math.clamp(s.yRot,-33,33)*Mth.DEG_TO_RAD-.08F*rest;
            bridge.xRot=.12F+.06F*sniff;
            nose.xRot=.09F*sniff*Mth.sin(t*.86F);
            earR.zRot=.08F+.19F*awake*Math.max(0,Mth.sin(t*.21F+s.phase));
            earL.zRot=-.08F-.15F*awake*Math.max(0,Mth.cos(t*.18F+s.phase));
            base.xRot=-.646F+.17F*walk+.3F*rest+(s.riding?.42F:0);
            tail.xRot=.314F+.04F*awake*Mth.sin(t*.15F+s.phase);
            tail.yRot=-.244F+.27F*awake*Mth.cos(t*.105F+s.phase);
            curl.xRot=.367F-.15F*walk;
            curl.yRot=-.506F+.31F*awake*Mth.cos(t*.105F+s.phase-.9F);
            if(seek>0) {
                float beat=(s.litter-OpossumLitter.FIRST)*Mth.PI/(OpossumLitter.SECOND-OpossumLitter.FIRST);
                float dip=.5F+.5F*Mth.cos(2*beat-1.6F);
                head.xRot=Mth.lerp(seek,head.xRot,.345F+.095F*dip);
                head.yRot=Mth.lerp(seek,head.yRot,.19F*Mth.cos(beat+.77F));
                bridge.xRot=Mth.lerp(seek,bridge.xRot,.11F);
                nose.xRot=Mth.lerp(seek,nose.xRot,.026F*Mth.sin(s.litter*1.34F));
                base.xRot+=.17F*seek;
                tail.yRot+=.19F*seek*Mth.sin(beat);
            }
            for(int i=0;i<4;i++) {
                var leg=legs[i];
                float height=i<2?3.6F:3.7F;
                Gait.path(step,PACE.phase(gait,i,4),PACE.duty(),PACE.reach(),0,1.1F);
                float pitch=.16F*walk*step.back;
                leg.xRot=pitch+(i<2?-1:1)*(s.riding?.82F:.46F*rest);
                leg.z+=walk*step.back-height*Mth.sin(pitch);
                leg.zRot=-sway;
                leg.y+=height*(1-Mth.cos(pitch))-walk*step.clearance-sway*leg.x
                        -Math.abs(Mth.sin(pitch))*(i<2?1.75F:2.3F)-(s.riding?1.7F:0);
                if(seek>0&&i<2) {
                    // Reach with the paw off the soil, then pull it back flat as the leaves rustle.
                    float dt=s.litter-(i==0?OpossumLitter.FIRST:OpossumLitter.SECOND);
                    float reach=ease((dt+8)/6);
                    leg.y-=seek*1.24F*4*reach*(1-reach);
                    leg.z-=seek*2.4F*(reach-ease((dt+2)/6));
                }
            }
        }

        private static float ease(float x) {
            x=Math.clamp(x,0,1);
            return x*x*(3-2*x);
        }
    }
}
