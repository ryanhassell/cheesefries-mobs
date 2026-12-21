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
import org.realisticworldgen.fabric.fauna.Anaconda;

public final class AnacondaRenderer extends MobRenderer<Anaconda,AnacondaRenderer.State,AnacondaRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"anaconda");
    private static final Identifier STANDARD=ID.withPath("textures/entity/anaconda.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,lift,ring,meal,reach,bask;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public AnacondaRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.46F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Anaconda e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.lift=Mth.lerp(partial,e.liftO,e.lift);
        s.ring=Mth.lerp(partial,e.ringO,e.ring);
        s.meal=Mth.lerp(partial,e.mealO,e.meal);
        s.bask=Mth.lerp(partial,e.baskO,e.bask);
        s.reach=Mth.lerp(partial,e.reachO,e.reach);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,breast,rise,neck,throat,head,waist,flank,rear,tail,end,tip;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            breast=body.getChild("breast");
            rise=breast.getChild("rise");
            neck=rise.getChild("neck");
            throat=neck.getChild("throat");
            head=throat.getChild("head");
            waist=body.getChild("waist");
            flank=waist.getChild("flank");
            rear=flank.getChild("rear");
            tail=rear.getChild("tail");
            end=tail.getChild("end");
            tip=end.getChild("tip");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3,-3,-5,6,6,10,0,0,21,0);
            var breast=box(body,"breast",32,0,-3,-3.2F,-8.5F,6,6,10,0.14F,0,0.2F,-3.5F);
            var rise=box(breast,"rise",0,16,-2.5F,-2.4F,-8.5F,5,5,10,0,0,0.2F,-7);
            var neck=box(rise,"neck",60,16,-2,-1.98F,-8.5F,4,4,10,0,0,0.3F,-7);
            var throat=box(neck,"throat",0,31,-2,-1.9F,-7.5F,4,4,9,0.06F,0,0.2F,-7);
            box(throat,"head",52,31,-2.5F,-2,-6.9F,5,4,8,0.18F,0,0.1F,-6);
            var waist=box(body,"waist",64,0,-3,-3.15F,-1.5F,6,6,10,0.14F,0,0.15F,3.5F);
            var flank=box(waist,"flank",96,0,-3,-3.28F,-1.5F,6,6,10,0,0,0.13F,7);
            var rear=box(flank,"rear",30,16,-2.5F,-2.8F,-1.5F,5,5,10,0,0,0.31F,7);
            var tail=box(rear,"tail",88,16,-2,-1.9F,-1.5F,4,4,10,0,0,0.31F,7);
            var end=box(tail,"end",26,31,-1.5F,-1.51F,-1.5F,3,3,10,0,0,0.4F,7);
            box(end,"tip",78,31,-1,-0.88F,-1.5F,2,2,9,0,0,0.58F,7);
            return LayerDefinition.create(mesh,128,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*9;
            float speed=Math.min(1,s.walkAnimationSpeed*1.7F);
            float coil=s.ring;
            float warn=s.lift*(1-coil);
            float rest=(1-coil)*(1-s.lift);
            float bask=s.grounded?s.bask*s.meal*rest*(1-speed):0;
            float time=t*.074F+s.walkAnimationPos*.27F;
            float wave=rest*(.65F+speed*.35F)*(1-.33F*s.meal)*(1-bask);
            float curl=31*coil;
            // A segment spans seven pixels between hinges. Offset by the apothem of that loop.
            body.x+=12.62F*coil;
            body.z-=16*s.reach*coil;
            body.y-=.14F;
            angle(body,0,0,0);
            angle(breast,0,curl+30*warn+23*wave*Mth.sin(time),0);
            angle(rise,9*warn,curl+29*warn+25*wave*Mth.sin(time+.84F),0);
            angle(neck,3*rest+24*warn+9*coil,curl-33*warn+24*wave*Mth.sin(time+1.68F),0);
            angle(throat,6*rest-9*warn+16*coil,curl-40*warn+23*wave*Mth.sin(time+2.52F),0);
            angle(head,-12*rest-29*warn-27*coil+1.3F*Mth.sin(.12F*t),
                    22*coil+2*warn+16*wave*Mth.sin(time+3.36F),0);
            angle(waist,0,-curl-39*warn-23*wave*Mth.sin(time-.84F),0);
            angle(flank,0,-curl-28*warn-25*wave*Mth.sin(time-1.68F),0);
            angle(rear,0,-curl+9*warn-26*wave*Mth.sin(time-2.52F),0);
            angle(tail,0,-curl+29*warn-26*wave*Mth.sin(time-3.36F),0);
            angle(end,0,-curl+21*warn-27*wave*Mth.sin(time-4.20F),0);
            angle(tip,0,-26*coil+8*warn-26*wave*Mth.sin(time-5.04F),0);
            // Rest in a loose S. Keep the head moving gently and the strike silhouette distinct.
            if(bask>0) {
                float curve=bask*Mth.DEG_TO_RAD;
                breast.yRot+=24*curve;
                rise.yRot+=19*curve;
                neck.yRot-=28*curve;
                throat.yRot-=24*curve;
                waist.yRot-=26*curve;
                flank.yRot-=20*curve;
                rear.yRot+=28*curve;
                tail.yRot+=32*curve;
                end.yRot+=23*curve;
            }
            // Keep the root and spine lengths fixed when the stomach is full.
            waist.xScale=waist.yScale=1+.32F*s.meal;
            flank.xScale=flank.yScale=1/waist.xScale;
        }
    }
}
