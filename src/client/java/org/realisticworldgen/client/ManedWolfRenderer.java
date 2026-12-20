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
import org.realisticworldgen.fabric.fauna.ManedWolf;

public final class ManedWolfRenderer extends MobRenderer<ManedWolf,ManedWolfRenderer.State,ManedWolfRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"maned_wolf");
    private static final Identifier STANDARD=ID.withPath("textures/entity/maned_wolf.png");
    private static final Identifier BLACK=ID.withPath("textures/entity/maned_wolf_black.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,crouch,tap,air,land;
        public boolean black;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public ManedWolfRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.39F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.black?BLACK:STANDARD;}
    @Override public void extractRenderState(ManedWolf e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.black=org.realisticworldgen.fabric.fauna.RareCoat.present(e.getUUID());
        s.air=Mth.lerp(partial,e.airO,e.air);
        s.land=Mth.lerp(partial,e.landO,e.land);
        s.crouch=Mth.lerp(partial,e.crouchO,e.crouch);
        s.tap=Mth.lerp(partial,e.tapO,e.tap);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.65F,15);
        private static final Gait.Cycle TROT=new Gait.Cycle(Gait.Pattern.TROT,.51F,15);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,neck,head,muzzle,earR,earL,tail;
        final ModelPart[] legs,shins;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            muzzle=head.getChild("muzzle");
            earR=head.getChild("ear_r");earL=head.getChild("ear_l");
            tail=body.getChild("tail");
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
            var body=box(mesh.getRoot(),"body",0,0,-3,-3.7F,-8,6,7,16,0,0,10,0);
            var neck=box(body,"neck",72,0,-2.5F,-3,-7,5,6,8,0.09F,0,-1,-6);
            box(neck,"ruff",72,23,-1.5F,-1.7F,-5.3F,3,2,7,0,0,-2,-1);
            var head=box(neck,"head",52,23,-2.5F,-2.4F,-3.8F,5,5,5,0,0,-0.2F,-6.2F);
            box(head,"muzzle",92,23,-1.5F,-0.9F,-4.1F,3,2,4,0,0,1.2F,-3);
            box(head,"ear_r",106,23,-1.5F,-4.8F,-0.5F,3,5,1,0,1.8F,-1.8F,-0.1F);
            box(head,"ear_l",114,23,-1.5F,-4.8F,-0.5F,3,5,1,0,-1.8F,-1.8F,-0.1F);
            box(body,"tail",44,0,-1.5F,-1.5F,-0.6F,3,3,11,0,0,-1.9F,7.1F);
            var fore_r=box(body,"fore_r",0,23,-0.75F,-2.4F,-1.65F,2,9,3,0,2,0,-5.75F);
            var fore_l=box(body,"fore_l",10,23,-1.25F,-2.4F,-1.65F,2,9,3,0,-2,0,-5.75F);
            box(fore_r,"shin_r",20,23,-0.86F,-1,-1.18F,2,9,2,0,0,6,0);
            box(fore_l,"shin_l",28,23,-1.14F,-1,-1.18F,2,9,2,0,0,6,0);
            var thigh_r=box(body,"thigh_r",98,0,-1.79F,-2.3F,-1.85F,3,10,4,0,2,-0.3F,5.7F);
            var thigh_l=box(body,"thigh_l",112,0,-1.21F,-2.3F,-1.85F,3,10,4,0,-2,-0.3F,5.7F);
            box(thigh_r,"hock_r",36,23,-0.92F,-1.37F,-0.96F,2,9,2,0,0,6.8F,0);
            box(thigh_l,"hock_l",44,23,-1.08F,-1.37F,-0.96F,2,9,2,0,0,6.8F,0);
            return LayerDefinition.create(mesh,128,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,p=s.phase,air=s.air;
            float bend=Math.max(s.crouch,.74F*s.land)*(1-air);
            float move=Gait.settle(s.walkAnimationSpeed)*(1-Math.max(air,bend)),stride=s.walkAnimationPos;
            float trot=Math.clamp((s.walkAnimationSpeed-.45F)*4,0,1);
            float tap=s.tap*(1-air);
            float scan=Mth.sin(.31F*t+p)*s.crouch;
            body.y+=.13F*move*Mth.cos(3.35F*stride)+.07F*Mth.sin(.14F*t+p)+2.04F*bend;
            float look=Math.clamp(s.yRot,-52,52)*Mth.DEG_TO_RAD;
            neck.yRot=.4F*look;
            head.yRot=.6F*look+.067F*scan;
            neck.xRot=-.4014F+.55F*s.crouch+.26F*air+.81F*s.land+.039F*move*Mth.sin(stride*1.67F);
            head.xRot=.4014F-.23F*s.crouch+.29F*air-.18F*s.land
                    +(1-Math.max(air,bend))*Math.clamp(s.xRot,-15,16)*Mth.DEG_TO_RAD;
            muzzle.xRot=.20944F;
            neck.getChild("ruff").xRot=.01745F;
            earR.zRot=.227F+.12F*scan+.14F*air;
            earL.zRot=-.227F+.12F*scan-.15F*air;
            earR.xRot=.087F-.42F*air;
            earL.xRot=earR.xRot-.09F*Mth.sin(t*.13F+p);
            earR.yRot=-.244F+.45F*scan;
            earL.yRot=.244F+.32F*scan;
            tail.xRot=-1.117F+.38F*move+.87F*air-.12F*bend;
            tail.yRot=.15F*Mth.sin(.18F*t+p);
            for(int i=0;i<4;i++) {
                boolean front=i<2;
                Gait.path(step,WALK.phase(stride,i,4),WALK.duty(),WALK.reach(),0,1.2F);
                float back=step.back,lift=step.clearance;
                Gait.path(step,TROT.phase(stride,i,4),TROT.duty(),TROT.reach(),0,1.82F);
                float sweep=move*Mth.lerp(trot,back,step.back);
                float rise=move*Mth.lerp(trot,lift,step.clearance);
                float upper=front?6:6.8F,lower=front?8:7.63F;
                float rest=front?0:.22689F;
                float fold=Mth.sqrt(bend);
                float paw=i==0?tap:0;
                float top=rest+sweep*.078F+(front?-.085F:.091F)*rise+(front?.71F:.445F)*fold-.13F*paw;
                float low=(front?0:-.20944F)+sweep*.063F+(front?.119F:-.103F)*rise
                        -(front?.54F:.38F)*fold-.24F*paw;
                float hip=body.y+(front?0:-.3F);
                float offset=front?-.18F:.04F;
                float len=upper*Mth.cos(top)+lower*Mth.cos(low)+Math.abs(Mth.sin(low))-offset*Mth.sin(low);
                float slide=sweep+upper*(Mth.sin(rest)-Mth.sin(top))
                        +lower*((front?0:-.20791F)-Mth.sin(low))-1.95F*paw;
                legs[i].xRot=Mth.lerp(air,top,front?.48F+.1F*i:.38F-.1F*i);
                shins[i].xRot=Mth.lerp(air,low-top,front?-1.03F:.65F);
                legs[i].y+=(1-air)*(24-hip-len-rise-1.53F*paw);
                legs[i].z+=(1-air)*slide;
            }
        }
    }
}
