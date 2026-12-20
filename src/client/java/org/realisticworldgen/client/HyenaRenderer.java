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
import org.realisticworldgen.fabric.fauna.Hyena;

public final class HyenaRenderer extends MobRenderer<Hyena,HyenaRenderer.State,HyenaRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"spotted_hyena");
    private static final Identifier STANDARD=ID.withPath("textures/entity/spotted_hyena.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,lower,ears,alert;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public HyenaRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.39F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Hyena e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.lower=Mth.lerp(partial,e.lowerO,e.lower);
        s.ears=Mth.lerp(partial,e.earsO,e.ears);
        s.alert=Mth.lerp(partial,e.alertO,e.alert);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.65F,15);
        private static final Gait.Cycle TROT=new Gait.Cycle(Gait.Pattern.TROT,.51F,15);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,neck,head,earR,earL,tail;
        final ModelPart[] legs,shins;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            earR=head.getChild("ear_r");earL=head.getChild("ear_l");
            tail=body.getChild("tail");
            legs=new ModelPart[]{body.getChild("arm_r"),body.getChild("arm_l"),
                    body.getChild("thigh_r"),body.getChild("thigh_l")};
            shins=new ModelPart[]{legs[0].getChild("paw_r"),legs[1].getChild("paw_l"),
                    legs[2].getChild("hock_r"),legs[3].getChild("hock_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3.5F,-4.5F,-8,7,8,16,0,0,14,0);
            var neck=box(body,"neck",82,0,-3,-3.14F,-6.5F,6,6,8,0,0,-1.3F,-6.5F);
            var head=box(neck,"head",16,24,-3.5F,-3,-4.8F,7,6,6,0,0,0.3F,-5.4F);
            box(head,"ear_r",0,37,-1.45F,-2.4F,-1.1F,3,3,2,0,2.4F,-2.6F,-0.7F);
            box(head,"ear_l",10,37,-1.55F,-2.4F,-1.1F,3,3,2,0,-2.4F,-2.6F,-0.7F);
            box(head,"muzzle",104,24,-2,-0.78F,-4.3F,4,3,5,0,0,1,-3.6F);
            box(body,"tail",42,24,-1.5F,-1.5F,-0.5F,3,3,8,0,0,-2,6.8F);
            var arm_r=box(body,"arm_r",110,0,-1.46F,-2.9F,-2.45F,3,8,5,0,2.36F,-1,-5.15F);
            var arm_l=box(body,"arm_l",0,24,-1.54F,-2.9F,-2.45F,3,8,5,0,-2.36F,-1,-5.15F);
            box(arm_r,"paw_r",64,24,-1.06F,-0.61F,-1.75F,2,8,3,0,0,4.4F,0);
            box(arm_l,"paw_l",74,24,-0.94F,-0.61F,-1.75F,2,8,3,0,0,4.4F,0);
            var thigh_r=box(body,"thigh_r",46,0,-1.5F,-3.45F,-2.9F,3,9,6,0,2.3F,0,5.3F);
            var thigh_l=box(body,"thigh_l",64,0,-1.5F,-3.45F,-2.9F,3,9,6,0,-2.3F,0,5.3F);
            box(thigh_r,"hock_r",84,24,-0.97F,-1.204F,-1.47F,2,6,3,0,0,4.4F,0);
            box(thigh_l,"hock_l",94,24,-1.03F,-1.204F,-1.47F,2,6,3,0,0,4.4F,0);
            return LayerDefinition.create(mesh,128,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,p=s.phase,chew=s.lower*s.lower*(3-2*s.lower);
            float move=Gait.settle(s.walkAnimationSpeed)*(1-chew);
            float stride=s.walkAnimationPos;
            float trot=Math.clamp((s.walkAnimationSpeed-.48F)*4,0,1);
            float bite=Mth.sin(.73F*t+p)*chew;
            body.xRot=-.1571F;
            body.y+=.19F*move*Mth.cos(3.35F*stride)+.05F*Mth.sin(.14F*t+p);
            float look=Math.clamp(s.yRot,-50,50)*Mth.DEG_TO_RAD*(1-chew);
            neck.yRot=.36F*look;
            head.yRot=.64F*look+.04F*bite;
            neck.xRot=.035F+.778F*chew-.38F*s.alert+.029F*bite+.05F*move*Mth.sin(stride*1.67F);
            head.xRot=.332F-.10F*chew+.09F*s.alert+.041F*bite
                    +(1-Math.max(chew,s.alert))*Math.clamp(s.xRot,-18,19)*Mth.DEG_TO_RAD;
            earR.zRot=.401F+.42F*s.ears+.25F*s.alert;
            earL.zRot=-.454F-.42F*s.ears;
            earR.xRot=-.14F-.72F*s.ears;
            earL.xRot=-.122F-.72F*s.ears;
            earR.yRot=.087F+.4F*s.alert;
            earL.yRot=-.122F-.23F*Math.max(0,Mth.sin(t*.24F+p));
            tail.xRot=-.978F+.45F*move-.55F*s.ears+.24F*chew;
            tail.yRot=(.16F+.18F*move)*Mth.sin(.32F*t+p);
            float cos=Mth.cos(body.xRot),sin=Mth.sin(body.xRot);
            for(int i=0;i<4;i++) {
                boolean front=i<2;
                Gait.path(step,WALK.phase(stride,i,4),WALK.duty(),WALK.reach(),0,1.25F);
                float back=step.back,lift=step.clearance;
                Gait.path(step,TROT.phase(stride,i,4),TROT.duty(),TROT.reach(),0,1.83F);
                float sweep=move*Mth.lerp(trot,back,step.back);
                float rise=move*Mth.lerp(trot,lift,step.clearance);
                float top=(front?0:-.2094F)+sweep*(front?.08F:.096F);
                float low=(front?0:.05236F)+sweep*.069F+(front?.2F:-.16F)*rise;
                legs[i].xRot=top-body.xRot;
                shins[i].xRot=low-top;
                float hip=body.y+(front?-cos+5.15F*sin:-5.3F*sin);
                float length=4.4F*Mth.cos(top)+(front?7.39F:4.796F)*Mth.cos(low)
                        +Math.abs(Mth.sin(low))*1.5F+(front?.25F:-.03F)*Mth.sin(low);
                float slide=sweep-4.4F*Mth.sin(top)-(front?7.39F:4.796F)*Mth.sin(low)-(front?0:.664F);
                float adjust=24-hip-length-rise;
                legs[i].y+=adjust*cos+slide*sin;
                legs[i].z+=slide*cos-adjust*sin;
            }
        }
    }
}
