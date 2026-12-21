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
import org.realisticworldgen.fabric.fauna.Porcupine;

public final class PorcupineRenderer extends MobRenderer<Porcupine,PorcupineRenderer.State,PorcupineRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"crested_porcupine");
    private static final Identifier STANDARD=ID.withPath("textures/entity/crested_porcupine.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,fan,rattle,tuck,doze;
        public boolean backing;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public PorcupineRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.3F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Porcupine e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.fan=Mth.lerp(partial,e.fanO,e.fan);
        s.rattle=Mth.lerp(partial,e.rattleO,e.rattle);
        s.backing=e.work()==Porcupine.Work.BACK||e.work()==Porcupine.Work.REVERSE;
        s.tuck=Mth.lerp(partial,e.tuckO,e.tuck);
        s.doze=Mth.lerp(partial,e.dozeO,e.doze);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.65F,15);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,head,mane,cape,tail;
        final ModelPart[] legs,flanks,barbs,spikes;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            mane=head.getChild("mane");
            cape=body.getChild("cape");
            tail=body.getChild("tail");
            legs=new ModelPart[]{body.getChild("arm_r"),body.getChild("arm_l"),
                    body.getChild("leg_r"),body.getChild("leg_l")};
            flanks=new ModelPart[]{body.getChild("flank_r"),body.getChild("flank_l")};
            barbs=new ModelPart[]{flanks[0].getChild("barb_r"),flanks[1].getChild("barb_l")};
            spikes=new ModelPart[]{cape.getChild("spike_r"),cape.getChild("spike_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3.5F,-2.3F,-5,7,6,10,0,0,18,0);
            var head=box(body,"head",90,16,-2.5F,-2.3F,-4,5,5,5,0,0,-0.2F,-4);
            box(head,"nose",80,28,-1.5F,-1.62F,-2.65F,3,3,3,0,0,1.1F,-3);
            box(head,"mane",0,28,-2,-1.6F,-0.8F,4,2,7,0,0,-1.8F,-2);
            var cape=box(body,"cape",82,0,-3,-1.5F,-0.7F,6,2,11,0,0,-1.7F,-2);
            var flank_r=box(body,"flank_r",34,0,-0.56F,-2.6F,-1.05F,2,5,10,0,2.96F,0,-1.2F);
            var flank_l=box(body,"flank_l",58,0,-1.44F,-2.6F,-1.05F,2,5,10,0,-2.96F,0,-1.2F);
            box(body,"tail",22,28,-1.5F,-0.75F,-0.7F,3,2,6,0,0,1.55F,4);
            box(cape,"spike_r",0,16,-0.55F,-0.92F,-0.5F,1,1,11,0,1.4F,-0.89F,2);
            box(cape,"spike_l",24,16,-0.56F,-0.92F,-0.5F,1,1,10,0,-1.7F,-0.89F,2);
            box(flank_r,"barb_r",46,16,-0.38F,-0.43F,-0.24F,1,1,10,0,0.54F,0.6F,1.44F);
            box(flank_l,"barb_l",68,16,-0.62F,-0.43F,-0.24F,1,1,10,0,-0.54F,0.6F,1.44F);
            box(body,"arm_r",40,28,-1,-0.7F,-1.94F,2,4,3,0,2,2.7F,-3.3F);
            box(body,"arm_l",50,28,-1,-0.7F,-1.94F,2,4,3,0,-2,2.7F,-3.3F);
            box(body,"leg_r",60,28,-1,-0.7F,-1.9F,2,4,3,0,2,2.7F,3);
            box(body,"leg_l",70,28,-1,-0.7F,-1.9F,2,4,3,0,-2,2.7F,3);
            return LayerDefinition.create(mesh,128,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,p=s.phase,fan=s.fan*s.fan*(3-2*s.fan);
            float buzz=s.rattle*Mth.sin(2.29F*t+p);
            float fold=s.fan>0||s.rattle>0?0:s.tuck*s.tuck*(3-2*s.tuck);
            float rest=fold*s.doze*s.doze*(3-2*s.doze);
            float move=Gait.settle(s.walkAnimationSpeed)*(1-rest);
            float stride=s.walkAnimationPos*(s.backing?-1.67F:1.67F);
            float bob=.09F*move*Mth.sin(stride*3.35F)+.04F*Mth.sin(t*.23F+p);
            bob+=rest*(1.52F+.068F*Mth.sin(t*.12F+p));
            body.y+=bob;
            head.xRot=.227F-.296F*fan+(1-fan)*Math.clamp(s.xRot,-16,15)*Mth.DEG_TO_RAD;
            head.yRot=(1-fan)*Math.clamp(s.yRot,-28,28)*Mth.DEG_TO_RAD+.06F*fan*Mth.sin(t*.19F+p);
            head.xRot=Mth.lerp(fold,head.xRot,.21F+.15F*rest);
            head.yRot=Mth.lerp(fold,head.yRot,.045F*Mth.sin(t*.083F+p));
            mane.xRot=.105F+.192F*fan;
            cape.xRot=.105F+.611F*fan+.043F*buzz;
            tail.xRot=-.14F+.315F*fan+.11F*buzz;
            tail.yRot=.28F*buzz+.18F*Mth.sin(t*.31F+p)*move;
            cape.xRot-=.09F*fold;
            tail.xRot+=.12F*fold;
            for(int i=0;i<2;i++) {
                float sign=i==0?1:-1;
                flanks[i].xRot=.489F*fan+.035F*buzz;
                flanks[i].yRot=sign*(.087F+.192F*fan)+.03F*buzz;
                spikes[i].xRot=(i==0?.087F:.157F)+.027F*sign*buzz;
                spikes[i].yRot=sign*(i==0?.157F:.14F);
                barbs[i].xRot=i==0?-.105F:-.07F;
                barbs[i].yRot=sign*(.105F+.139F*fan)+.088F*buzz;
                flanks[i].yRot-=sign*.077F*fold;
                spikes[i].yRot*=1-.78F*fold;
                barbs[i].yRot*=1-.90F*fold;
            }
            for(int i=0;i<4;i++) {
                Gait.path(step,WALK.phase(stride,i,4),WALK.duty(),WALK.reach(),0,.67F);
                float sweep=step.back*.41F*move;
                float tilt=.225F*sweep+(i<2?-.31F:.31F)*rest;
                float reach=i<2?1.94F:1.9F;
                float sole=3.3F*Mth.cos(tilt)+Math.max(reach*Mth.sin(tilt),(reach-3)*Mth.sin(tilt));
                legs[i].xRot=tilt;
                legs[i].y+=3.3F-sole-bob-step.clearance*move;
                legs[i].z+=sweep-3.3F*Mth.sin(tilt);
            }
        }
    }
}
