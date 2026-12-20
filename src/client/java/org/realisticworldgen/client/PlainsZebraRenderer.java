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
import org.realisticworldgen.fabric.fauna.PlainsZebra;
import org.realisticworldgen.fabric.fauna.RareCoat;

public final class PlainsZebraRenderer extends MobRenderer<PlainsZebra,PlainsZebraRenderer.State,PlainsZebraRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"plains_zebra");
    private static final Identifier STANDARD=ID.withPath("textures/entity/plains_zebra.png");
    private static final Identifier SPOTTED=ID.withPath("textures/entity/plains_zebra_spotted.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public boolean spotted;
        public float phase,guard,graze,stamp;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public PlainsZebraRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.56F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        if(state.isBaby)pose.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override public Identifier getTextureLocation(State state) {return state.spotted?SPOTTED:STANDARD;}
    @Override public void extractRenderState(PlainsZebra e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.spotted=RareCoat.present(e.getUUID());
        s.guard=Mth.lerp(partial,e.guardO,e.guard);
        s.graze=Mth.lerp(partial,e.grazeO,e.graze);
        s.stamp=e.stamp+partial;
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.65F,18);
        private static final Gait.Cycle TROT=new Gait.Cycle(Gait.Pattern.TROT,.51F,18);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,neck,head,earR,earL,tail,tuft;
        final ModelPart[] legs;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            neck=body.getChild("neck");head=neck.getChild("head");
            earR=head.getChild("ear_r");earL=head.getChild("ear_l");
            tail=body.getChild("tail");tuft=tail.getChild("tuft");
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
            var body=box(mesh.getRoot(),"body",0,0,-5,-6,-10.5F,10,11,21,0,0,8,0);
            var neck=box(body,"neck",62,0,-3.5F,-10.5F,-3.8F,7,13,8,0,0,-1,-7.6F);
            box(neck,"mane",60,32,-1,-6,-0.5F,2,9,4,0,0,-6,3.5F);
            var head=box(neck,"head",28,32,-3.5F,-3.8F,-7.1F,7,7,9,0.15F,0,-8,-2.1F);
            box(head,"nose",82,32,-2.5F,-2.98F,-6.5F,5,5,7,0,0,1,-5.4F);
            box(head,"ear_r",118,32,-0.8F,-4.4F,-1.1F,2,5,2,0,2.3F,-3,-0.5F);
            box(head,"ear_l",0,51,-1.2F,-4.4F,-1.1F,2,5,2,0,-2.3F,-3,-0.5F);
            box(body,"arm_r",0,32,-1.3F,-2,-2.2F,3,15,4,0,3.45F,3,-7);
            box(body,"arm_l",14,32,-1.7F,-2,-2.2F,3,15,4,0,-3.45F,3,-7);
            box(body,"leg_r",92,0,-1.85F,-3,-2.55F,4,16,5,0,3.3F,3,7);
            box(body,"leg_l",110,0,-2.15F,-3,-2.55F,4,16,5,0,-3.3F,3,7);
            var tail=box(body,"tail",72,32,-1,-1.5F,-0.25F,2,10,3,0,0,-3,8.9F);
            box(tail,"tuft",106,32,-1.5F,-0.3F,-1.2F,3,7,3,0,0,7,1.1F);
            return LayerDefinition.create(mesh,128,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,phase=s.phase;
            // The foal's proportionally larger head reaches the turf sooner.
            // Suppress look and stride fully even at the shorter reach.
            float low=s.graze*(s.isBaby?.84F:1F),guard=s.guard,free=(1-s.graze)*(1-guard);
            float stride=s.walkAnimationPos*(s.isBaby?Gait.babyGround(s.ageScale):1);
            float move=Gait.settle(s.walkAnimationSpeed)*free;
            float trot=Math.clamp((s.walkAnimationSpeed-.55F)*4,0,1);
            float bob=move*.25F*Mth.sin(stride*2.18F)+.075F*Mth.cos(.094F*t+phase);
            float stamp=guard*Mth.sin(Mth.PI*Math.clamp((s.stamp-11)/12,0,1));
            body.y+=bob;
            if(s.isBaby) {
                head.xScale=head.yScale=head.zScale=1.13F;
                body.zScale=.93F;
                tail.yScale=.8F;
            }
            neck.xRot=.454F+1.434F*low-.215F*guard+.064F*move*Mth.cos(stride*1.19F);
            neck.yRot=free*.3F*Math.clamp(s.yRot,-38,38)*Mth.DEG_TO_RAD;
            head.xRot=.087F-.64F*low+.08F*guard+.047F*low*Mth.sin(.55F*t)
                    +free*Math.clamp(s.xRot,-13,17)*Mth.DEG_TO_RAD;
            head.yRot=free*.7F*Math.clamp(s.yRot,-38,38)*Mth.DEG_TO_RAD+.47F*guard+.09F*low*Mth.sin(.12F*t+phase);
            earR.xRot=earL.xRot=-.506F+.65F*low-.83F*guard;
            earR.zRot=.21F+.28F*guard+.34F*(float)Math.pow(Math.max(0,Mth.cos(.21F*t+phase)),16);
            earL.zRot=-.21F-.28F*guard-.31F*(float)Math.pow(Math.max(0,Mth.sin(.17F*t+phase)),18);
            float swish=.5F+.5F*Mth.sin(.077F*t+phase);
            tail.xRot=.349F+.18F*move+.2F*guard+.1F*swish;
            tail.zRot=swish*.45F*Mth.cos(.29F*t+phase);
            tuft.xRot=-.314F+.09F*Mth.sin(.28F*t+phase);
            tuft.zRot=swish*.39F*Mth.cos(.29F*t+phase-.8F);
            for(int i=0;i<4;i++) {
                var leg=legs[i];
                Gait.path(step,WALK.phase(stride,i,4),WALK.duty(),WALK.reach(),0,1.8F);
                float back=step.back,lift=step.clearance;
                Gait.path(step,TROT.phase(stride,i,4),TROT.duty(),TROT.reach(),0,2.65F);
                float sweep=move*Mth.lerp(trot,back,step.back);
                float rise=move*Mth.lerp(trot,lift,step.clearance);
                if(i==2) {sweep+=3.8F*stamp;rise+=2.8F*stamp;}
                float angle=.071F*sweep;
                leg.xRot=angle;
                leg.z+=sweep-13*Mth.sin(angle);
                float end=i<2?(angle>0?2.2F:1.8F):(angle>0?2.55F:2.45F);
                leg.y+=13*(1-Mth.cos(angle))-end*Math.abs(Mth.sin(angle))-rise-bob;
            }
        }
    }
}
