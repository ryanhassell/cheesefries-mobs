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
import org.realisticworldgen.fabric.fauna.Secretarybird;

public final class SecretarybirdRenderer extends MobRenderer<Secretarybird,SecretarybirdRenderer.State,SecretarybirdRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"secretarybird");
    private static final Identifier STANDARD=ID.withPath("textures/entity/secretarybird.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float beat;
        public float phase,focus,spread;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public SecretarybirdRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.27F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Secretarybird e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.focus=Mth.lerp(partial,e.focusO,e.focus);
        s.spread=Mth.lerp(partial,e.spreadO,e.spread);
        s.beat=e.stamping()==0?0:e.stamping()-1+partial;
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        final ModelPart body,neck,head,tail;
        final ModelPart[] legs,shins,feet,arms,hands;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            tail=body.getChild("tail");
            legs=new ModelPart[]{body.getChild("leg_r"),body.getChild("leg_l")};
            shins=new ModelPart[]{legs[0].getChild("shin_r"),legs[1].getChild("shin_l")};
            feet=new ModelPart[]{shins[0].getChild("foot_r"),shins[1].getChild("foot_l")};
            arms=new ModelPart[]{body.getChild("arm_r"),body.getChild("arm_l")};
            hands=new ModelPart[]{arms[0].getChild("hand_r"),arms[1].getChild("hand_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3,-3,-6,6,6,12,0,0,9,0);
            var neck=box(body,"neck",36,0,-2,-8.1F,-2,4,10,4,0,0,-1,-4);
            var head=box(neck,"head",32,30,-2.5F,-2,-3.4F,5,4,5,0,0,-7,-0.6F);
            box(head,"bill",24,56,-1,-0.9F,-2.5F,2,2,3,0,0,0.5F,-2.9F);
            box(head,"crest_r",32,50,-0.5F,-0.4F,-0.5F,1,1,5,0,1.2F,-1,1.1F);
            box(head,"crest_l",44,50,-0.5F,-0.4F,-0.5F,1,1,5,0,-1.2F,-1,1.1F);
            box(head,"quill",16,41,-0.5F,-0.5F,-0.55F,1,1,6,0,0,-1.4F,1);
            var arm_r=box(body,"arm_r",26,18,-0.26F,-0.5F,0,6,1,10,0.13F,3,-2.35F,-4.8F);
            var arm_l=box(body,"arm_l",0,30,-5.74F,-0.5F,0,6,1,10,0.13F,-3,-2.35F,-4.8F);
            box(arm_r,"hand_r",30,41,-0.15F,-0.5F,0.22F,11,1,5,0,5.7F,1.02F,0);
            box(arm_l,"hand_l",0,50,-10.85F,-0.5F,0.22F,11,1,5,0,-5.7F,1.02F,0);
            box(body,"tail",0,18,-1.5F,-0.9F,-0.55F,3,2,10,0,0,-0.5F,4);
            var leg_r=box(body,"leg_r",52,30,-1,-1,-1,2,7,2,0,1.43F,2,0);
            var leg_l=box(body,"leg_l",0,41,-1,-1,-1,2,7,2,0,-1.43F,2,0);
            var shin_r=box(leg_r,"shin_r",8,41,-0.5F,-0.17F,-0.5F,1,7,1,0,0,5.45F,0);
            var shin_l=box(leg_l,"shin_l",12,41,-0.5F,-0.17F,-0.5F,1,7,1,0,0,5.45F,0);
            box(shin_r,"foot_r",0,56,-1,-0.3F,-2.8F,2,1,4,0,0,6.85F,0);
            box(shin_l,"foot_l",12,56,-1,-0.3F,-2.8F,2,1,4,0,0,6.85F,0);
            return LayerDefinition.create(mesh,64,64);
        }
        private static float ramp(float t) {
            t=Math.clamp(t,0,1);
            return t*t*(3-2*t);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float fly=ramp(s.spread),t=s.ageInTicks,p=s.phase;
            float beat=s.beat;
            float brace=ramp(beat/3)*ramp((17-beat)/5);
            float stalk=s.focus*(1-fly);
            float lift=ramp(beat/3)*ramp((5-beat)/2)+ramp((beat-6)/3)*ramp((11-beat)/2);
            float hit=ramp((beat-3)/2)*ramp((8-beat)/2)+ramp((beat-9)/2)*ramp((14-beat)/2);
            float flap=t*.52F+p,stroke=Mth.sin(flap);
            float move=Gait.settle(s.walkAnimationSpeed)*(1-fly)*(1-brace);
            float stride=s.walkAnimationPos*1.12F;
            float bob=.21F*move*Mth.cos(2*stride)+.08F*Mth.cos(.16F*t+p);
            body.y+=Mth.lerp(fly,bob+.21F*hit,.44F*Mth.sin(flap-.65F));
            float look=(1-Math.max(stalk,fly))*Math.clamp(s.yRot,-60,60)*Mth.DEG_TO_RAD;
            neck.xRot=Mth.lerp(fly,.332F+.35F*stalk+.19F*brace+.11F*hit+.082F*move*Mth.sin(2*stride),1.118F+.07F*stroke);
            neck.yRot=look*.28F;
            head.yRot=look*.72F;
            head.xRot=.07F-neck.xRot+.54F*stalk+.18F*brace+.14F*hit
                    +(1-Math.max(fly,stalk))*Math.clamp(s.xRot,-24,29)*Mth.DEG_TO_RAD;
            head.getChild("bill").xRot=.209F;
            var plume=head.getChild("quill");
            plume.xRot=.471F+.065F*move*Mth.cos(2*stride)+.12F*lift;
            head.getChild("crest_r").xRot=-.454F;
            head.getChild("crest_r").yRot=.157F;
            head.getChild("crest_l").xRot=-.052F;
            head.getChild("crest_l").yRot=-.192F;
            tail.xRot=-.192F+.06F*move*Mth.cos(stride*2)+.18F*brace+.104F*fly;
            for(int i=0;i<2;i++) {
                float sign=i==0?1:-1;
                float level=1.553F-.54F*brace-.15F*lift;
                arms[i].zRot=sign*Mth.lerp(fly,level,-.19F-.681F*stroke);
                arms[i].yRot=-sign*fly*.036F*(1+stroke);
                hands[i].y+=-1.02F*fly;
                hands[i].yRot=-sign*Mth.lerp(fly,1.518F-.558F*brace,.156F-.035F*stroke);
                hands[i].zRot=sign*fly*(.135F+.41F*Mth.cos(flap-1.31F));
                float wave=sign*Mth.sin(stride),swing=Math.max(0,-sign*Mth.cos(stride));
                float strike=i==0?lift:0;
                float thigh=.36F*move*wave-1.17F*strike-(i==0?.39F*hit:0);
                float lower=thigh+.48F*move*swing+.925F*strike;
                legs[i].xRot=Mth.lerp(fly,thigh,1.39F+.03F*stroke);
                shins[i].xRot=(1-fly)*(lower-thigh);
                feet[i].xRot=Mth.lerp(fly,-lower+.19F*strike,1.49F);
                float length=5.45F*Mth.cos(thigh)+6.85F*Mth.cos(lower)+.7F;
                legs[i].y+=(1-fly)*(13-length+9-body.y-.77F*move*swing-3.8F*strike);
            }
        }
    }
}
