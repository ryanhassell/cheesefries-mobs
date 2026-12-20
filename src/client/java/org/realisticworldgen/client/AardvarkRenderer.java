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
import org.realisticworldgen.fabric.fauna.Aardvark;

public final class AardvarkRenderer extends MobRenderer<Aardvark,AardvarkRenderer.State,AardvarkRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"aardvark");
    private static final Identifier STANDARD=ID.withPath("textures/entity/aardvark.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,shovel,feed,rest;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public AardvarkRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.32F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Aardvark e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.shovel=Mth.lerp(partial,e.shovelO,e.shovel);
        s.feed=Mth.lerp(partial,e.feedO,e.feed);
        s.rest=Mth.lerp(partial,e.restO,e.rest);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.65F,15);
        private static final Gait.Cycle TROT=new Gait.Cycle(Gait.Pattern.TROT,.51F,15);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,head,nose,earR,earL,tail,tip;
        final ModelPart[] legs,shins;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            nose=head.getChild("nose");
            earR=head.getChild("ear_r");earL=head.getChild("ear_l");
            tail=body.getChild("tail");
            tip=tail.getChild("tip");
            legs=new ModelPart[]{body.getChild("arm_r"),body.getChild("arm_l"),
                    body.getChild("thigh_r"),body.getChild("thigh_l")};
            shins=new ModelPart[]{legs[0].getChild("claw_r"),legs[1].getChild("claw_l"),
                    legs[2].getChild("leg_r"),legs[3].getChild("leg_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3.5F,-4,-5.5F,7,7,12,0,0,17,0);
            var head=box(body,"head",0,33,-2.5F,-2.4F,-5,5,5,6,0,0,-0.9F,-4.5F);
            box(head,"nose",22,33,-1.5F,-1.55F,-5.8F,3,3,7,0,0,0.9F,-3.8F);
            box(head,"ear_r",42,44,-1.03F,-5.5F,-0.9F,2,6,2,0,1.33F,-1.8F,-1.1F);
            box(head,"ear_l",50,44,-0.97F,-5.5F,-0.9F,2,6,2,0,-1.33F,-1.8F,-1.1F);
            var tail=box(body,"tail",42,33,-1.5F,-1.6F,-0.8F,3,3,7,0,0,-0.6F,5);
            box(tail,"tip",0,44,-1,-0.98F,-1,2,2,7,0,0,0.2F,5.4F);
            var arm_r=box(body,"arm_r",18,19,-1.49F,-2.15F,-2.28F,3,8,4,0,2.35F,0.4F,-3.8F);
            var arm_l=box(body,"arm_l",32,19,-1.51F,-2.15F,-2.28F,3,8,4,0,-2.35F,0.4F,-3.8F);
            var thigh_r=box(body,"thigh_r",38,0,-1.56F,-2.75F,-2.8F,3,8,6,0,2.5F,-0.4F,3.8F);
            var thigh_l=box(body,"thigh_l",0,19,-1.44F,-2.75F,-2.8F,3,8,6,0,-2.5F,-0.4F,3.8F);
            box(thigh_r,"leg_r",18,44,-1.16F,-1.283F,-2,2,5,4,0,0,4.1F,0);
            box(thigh_l,"leg_l",30,44,-0.84F,-1.283F,-2,2,5,4,0,0,4.1F,0);
            box(arm_r,"claw_r",0,53,-1.43F,-0.28F,-2.07F,3,1,3,0.01F,0,5.35F,-1.65F);
            box(arm_l,"claw_l",12,53,-1.57F,-0.28F,-2.07F,3,1,3,0.01F,0,5.35F,-1.65F);
            return LayerDefinition.create(mesh,64,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,p=s.phase,dig=s.shovel,feed=s.feed;
            float rest=s.rest*s.rest*(3-2*s.rest);
            float free=1-Math.max(rest,Math.max(feed,dig));
            float move=Gait.settle(s.walkAnimationSpeed)*free;
            float stride=s.walkAnimationPos;
            float trot=Math.clamp((s.walkAnimationSpeed-.47F)*4,0,1);
            float sniff=free*(1-move)*Math.max(0,Mth.sin(.076F*t+p));
            float breath=Mth.sin(.14F*t+p);
            body.xRot=.1396F;
            body.y+=.13F*move*Mth.cos(3.35F*stride)+.045F*breath+1.26F*rest;
            float look=Math.clamp(s.yRot,-34,34)*Mth.DEG_TO_RAD*free;
            head.yRot=look+.068F*feed*Mth.sin(.71F*t+p);
            head.xRot=.244F-.46F*sniff+.109F*dig+.069F*feed-.21F*rest
                    +.075F*move*Mth.sin(stride*1.68F)+free*Math.clamp(s.xRot,-15,4)*Mth.DEG_TO_RAD;
            nose.xRot=.087F+.038F*feed*Mth.sin(.95F*t+p)+.018F*breath;
            float back=.62F*rest+.41F*dig;
            earR.zRot=.349F+.21F*dig+.15F*sniff;
            earL.zRot=-.436F-.19F*dig-.12F*sniff;
            earR.xRot=.017F-back+.09F*free*Mth.cos(.31F*t+p);
            earL.xRot=-.017F-back+.15F*free*Mth.sin(.37F*t+p);
            earR.yRot=.139F;
            earL.yRot=-.157F-.2F*sniff;
            tail.xRot=-.803F+.107F*move+.28F*rest;
            tail.yRot=.19F*move*Mth.sin(.33F*t+p)+.35F*rest;
            tip.xRot=.436F+.13F*dig+.06F*move+.04F*breath;
            tip.yRot=.22F*move*Mth.sin(.33F*t+p-.68F)+.45F*rest;
            float cos=Mth.cos(body.xRot),sin=Mth.sin(body.xRot);
            for(int i=0;i<4;i++) {
                boolean front=i<2;
                float sign=i%2==0?1:-1;
                Gait.path(step,WALK.phase(stride,i,4),WALK.duty(),WALK.reach(),0,.93F);
                float rear=step.back,lift=step.clearance;
                Gait.path(step,TROT.phase(stride,i,4),TROT.duty(),TROT.reach(),0,1.21F);
                float sweep=move*Mth.lerp(trot,rear,step.back)*.62F;
                float rise=move*Mth.lerp(trot,lift,step.clearance);
                float reach=front?dig*Math.max(0,sign*Mth.sin(.51F*t+p)):0;
                float top=(front?-.382F*reach+.41F*rest:.244F+.39F*rest)+sweep*.122F;
                legs[i].xRot=top-body.xRot;
                if(front) {
                    legs[i].zRot=-sign*.139F*reach;
                    legs[i].x+=sign*.85F*reach;
                }
                float low=front?top*(.24F+.76F*reach):-.122F-.77F*rest+.09F*sweep;
                shins[i].xRot=low-top;
                float hip=body.y+(front?.4F*cos+3.8F*sin:-.4F*cos-3.8F*sin);
                float length,slide;
                if(front) {
                    length=5.35F*Mth.cos(top)+1.65F*Mth.sin(top)+.73F*Mth.cos(low)
                            +Math.max(2.08F*Mth.sin(low),-.94F*Mth.sin(low));
                    slide=sweep-5.35F*Mth.sin(top)-1.65F*(1-Mth.cos(top))-.73F*Mth.sin(low);
                } else {
                    length=4.1F*Mth.cos(top)+3.717F*Mth.cos(low)+2*Math.abs(Mth.sin(low));
                    slide=sweep-4.1F*Mth.sin(top)-3.717F*Mth.sin(low)+.54F;
                }
                float adjust=24-hip-length-rise;
                if(front) {
                    adjust=Mth.lerp(reach,adjust,-.83F);
                    slide*=1-Math.max(reach,rest);
                } else slide*=1-rest;
                legs[i].y+=adjust*cos+slide*sin;
                legs[i].z+=slide*cos-adjust*sin;
            }
        }
    }
}
