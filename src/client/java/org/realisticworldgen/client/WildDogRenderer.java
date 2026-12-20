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
import org.realisticworldgen.fabric.fauna.WildDog;

public final class WildDogRenderer extends MobRenderer<WildDog,WildDogRenderer.State,WildDogRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"african_wild_dog");
    private static final Identifier STANDARD=ID.withPath("textures/entity/african_wild_dog.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,sprint,greet;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public WildDogRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.32F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(WildDog e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.sprint=Mth.lerp(partial,e.sprintO,e.sprint);
        s.greet=Mth.lerp(partial,e.greetO,e.greet);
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
            tail=body.getChild("loin").getChild("tail");
            legs=new ModelPart[]{body.getChild("fore_r"),body.getChild("fore_l"),
                    body.getChild("thigh_r"),body.getChild("thigh_l")};
            shins=new ModelPart[]{legs[0].getChild("shin_r"),legs[1].getChild("shin_l"),
                    legs[2].getChild("hock_r"),legs[3].getChild("hock_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3,-2.9F,-7,6,6,10,0,0,14,0);
            var loin=box(body,"loin",60,0,-2.5F,-2.85F,-0.2F,5,5,6,0,0,0,2);
            var neck=box(body,"neck",104,0,-2,-2.6F,-5.6F,4,5,6,0,0,-0.8F,-5.4F);
            var head=box(neck,"head",0,16,-2.5F,-2.6F,-3.7F,5,5,5,0,0,-0.2F,-5);
            box(head,"muzzle",72,16,-1.5F,-0.7F,-4,3,2,4,0,0,1,-3.2F);
            box(head,"ear_r",86,16,-1.55F,-2.4F,-0.6F,3,3,1,0,2,-2,-0.2F);
            box(head,"ear_l",94,16,-1.45F,-2.4F,-0.6F,3,3,1,0,-2,-2,-0.2F);
            box(loin,"tail",82,0,-1,-1,-0.75F,2,2,9,0,0,-0.9F,5.1F);
            var fore_r=box(body,"fore_r",20,16,-0.76F,-1.6F,-1.6F,2,7,3,0,2,0,-5);
            var fore_l=box(body,"fore_l",30,16,-1.24F,-1.6F,-1.6F,2,7,3,0,-2,0,-5);
            box(fore_r,"shin_r",40,16,-0.88F,-0.7F,-1.16F,2,6,2,0,0,4.7F,0);
            box(fore_l,"shin_l",48,16,-1.12F,-0.7F,-1.16F,2,6,2,0,0,4.7F,0);
            var thigh_r=box(body,"thigh_r",32,0,-1.9F,-2.1F,-2.05F,3,8,4,0,2,-0.4F,5.4F);
            var thigh_l=box(body,"thigh_l",46,0,-1.1F,-2.1F,-2.05F,3,8,4,0,-2,-0.4F,5.4F);
            box(thigh_r,"hock_r",56,16,-1.02F,-0.72F,-1.2F,2,6,2,0,0,5.2F,0.05F);
            box(thigh_l,"hock_l",64,16,-0.98F,-0.72F,-1.2F,2,6,2,0,0,5.2F,0.05F);
            return LayerDefinition.create(mesh,128,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,p=s.phase,wag=s.greet;
            float move=Gait.settle(s.walkAnimationSpeed),stride=s.walkAnimationPos;
            float trot=Math.clamp((s.walkAnimationSpeed-.42F)*4,0,1);
            float run=s.sprint*move;
            float hop=Mth.sin(.68F*t+p)*wag;
            body.y+=.14F*move*Mth.cos(3.35F*stride)+.05F*Mth.sin(.14F*t+p)+.18F*hop;
            float look=Math.clamp(s.yRot,-48,48)*Mth.DEG_TO_RAD;
            neck.yRot=.36F*look;
            head.yRot=.64F*look+.11F*hop;
            neck.xRot=-.506F+.41F*run-.19F*wag+.059F*hop+.056F*move*Mth.sin(stride*1.67F);
            head.xRot=.506F-.32F*run+.075F*wag+Math.clamp(s.xRot,-16,18)*Mth.DEG_TO_RAD;
            earR.zRot=.436F+.27F*wag+.13F*hop;
            earL.zRot=-.436F-.22F*wag+.11F*hop;
            earR.xRot=.105F-.61F*run;
            earL.xRot=earR.xRot-.12F*Mth.sin(t*.19F+p);
            earR.yRot=-.244F;
            earL.yRot=.244F;
            tail.xRot=-.768F+.64F*run+1.27F*wag+.13F*hop;
            tail.yRot=.17F*Mth.sin(.21F*t+p)+.73F*hop;
            for(int i=0;i<4;i++) {
                boolean front=i<2;
                Gait.path(step,WALK.phase(stride,i,4),WALK.duty(),WALK.reach(),0,1.16F);
                float back=step.back,lift=step.clearance;
                Gait.path(step,TROT.phase(stride,i,4),TROT.duty(),TROT.reach(),0,1.82F);
                float sweep=move*Mth.lerp(trot,back,step.back);
                float rise=move*Mth.lerp(trot,lift,step.clearance);
                float upper=front?4.7F:5.2F,lower=front?5.3F:5.28F;
                float rest=front?0:.20944F;
                float top=rest+sweep*.106F+(front?-.135F:.121F)*rise;
                float low=(front?0:-.22689F)+sweep*.084F+(front?.175F:-.136F)*rise;
                float hip=body.y+(front?0:-.4F);
                float dz=front?0:.05F,offset=front?-.16F:-.2F;
                float len=upper*Mth.cos(top)-dz*Mth.sin(top)+lower*Mth.cos(low)
                        +Math.abs(Mth.sin(low))-offset*Mth.sin(low);
                float slide=sweep+upper*(Mth.sin(rest)-Mth.sin(top))
                        +lower*((front?0:-.22495F)-Mth.sin(low));
                legs[i].xRot=top;
                shins[i].xRot=low-top;
                legs[i].y+=24-hip-len-rise;
                legs[i].z+=slide;
            }
        }
    }
}
