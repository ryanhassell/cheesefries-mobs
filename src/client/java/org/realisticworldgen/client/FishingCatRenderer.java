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
import org.realisticworldgen.fabric.fauna.FishingCat;

public final class FishingCatRenderer extends MobRenderer<FishingCat,FishingCatRenderer.State,FishingCatRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"fishing_cat");
    private static final Identifier STANDARD=ID.withPath("textures/entity/fishing_cat.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,tap,hook;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public FishingCatRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.27F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(FishingCat e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.tap=Mth.lerp(partial,e.tapO,e.tap);
        s.hook=Mth.lerp(partial,e.hookO,e.hook);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,head,muzzle,ear_r,ear_l,tail,end,fore_r,paw_r,fore_l,paw_l,hind_r,hind_l,heel_r,heel_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            muzzle=head.getChild("muzzle");
            ear_r=head.getChild("ear_r");
            ear_l=head.getChild("ear_l");
            tail=body.getChild("tail");
            end=tail.getChild("end");
            fore_r=body.getChild("fore_r");
            paw_r=fore_r.getChild("paw_r");
            fore_l=body.getChild("fore_l");
            paw_l=fore_l.getChild("paw_l");
            hind_r=body.getChild("hind_r");
            hind_l=body.getChild("hind_l");
            heel_r=hind_r.getChild("heel_r");
            heel_l=hind_l.getChild("heel_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2,-3.08F,-5,4,5,11,0,0,19,0);
            var head=box(body,"head",30,0,-2.5F,-2.13F,-4.21F,5,4,6,0,0,-1.42F,-4.09F);
            box(head,"muzzle",52,16,-1.5F,-0.76F,-1.55F,3,2,2,0.092F,0,0.69F,-3.8F);
            box(head,"ear_r",40,25,-0.96F,-1.7F,-0.59F,2,2,1,0,1.82F,-1.58F,-0.05F);
            box(head,"ear_l",46,25,-1.04F,-1.7F,-0.59F,2,2,1,0,-1.82F,-1.58F,-0.05F);
            var tail=box(body,"tail",10,16,-1,-1.06F,-0.62F,2,2,5,0.14F,0,-1.27F,5.14F);
            box(tail,"end",40,16,-1,-1,-0.31F,2,2,4,0,0,0,3.36F);
            var fore_r=box(body,"fore_r",24,16,-1,-0.7F,-0.96F,2,5,2,0,1.29F,0.19F,-3.46F);
            box(fore_r,"paw_r",0,25,-1,-0.302F,-1.88F,2,1,3,0.132F,0,3.98F,0);
            var fore_l=box(body,"fore_l",32,16,-1,-0.7F,-0.96F,2,5,2,0,-1.29F,0.19F,-3.46F);
            box(fore_l,"paw_l",10,25,-1,-0.302F,-1.88F,2,1,3,0.132F,0,3.98F,0);
            var hind_r=box(body,"hind_r",52,0,-1,-1.53F,-1.65F,2,6,3,0,1.37F,-0.04F,4.17F);
            var hind_l=box(body,"hind_l",0,16,-1,-1.53F,-1.65F,2,6,3,0,-1.37F,-0.04F,4.17F);
            box(hind_r,"heel_r",20,25,-1,-0.302F,-1.87F,2,1,3,0.132F,0,4.21F,-0.13F);
            box(hind_l,"heel_l",30,25,-1,-0.302F,-1.87F,2,1,3,0.132F,0,4.21F,-0.13F);
            return LayerDefinition.create(mesh,64,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=-roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*9;
            float speed=Math.min(1,s.walkAnimationSpeed*1.7F);
            float tap=s.tap,hook=s.hook;
            float wait=1-Math.max(tap,hook);
            float stride=Mth.sin(s.walkAnimationPos*.74F)*speed*wait;
            float breath=Mth.sin(.088F*t);
            float ear=Mth.sin(t*.8F)*Math.max(0,Mth.sin(t*.14F)-.82F)*36;
            angle(body,0,0,2.6F*tap-2*hook);
            angle(head,-5-18*tap-7*hook+breath-.51F*s.xRot*wait,-9*tap+14*hook+Math.clamp(s.yRot,-33,33)*wait,0);
            angle(ear_r,-8+ear,0,-24);
            angle(ear_l,-8,0,24+.4F*ear);
            angle(tail,32-16*tap-28*hook+4*breath,-21*tap+15*hook+13*Mth.sin(.17F*t),0);
            angle(end,-22-15*hook+6*Mth.sin(.138F*t-.4F),16*Mth.sin(.17F*t-.7F),0);
            angle(fore_r,29*stride+49*tap,-12*tap,0);
            angle(fore_l,-29*stride+71*hook,31*hook,0);
            angle(paw_r,-23*stride-61*tap,0,0);
            angle(paw_l,23*stride-94*hook,20*hook,0);
            angle(hind_r,-28*stride,0,0);
            angle(hind_l,28*stride,0,0);
            angle(heel_r,24*stride,0,0);
            angle(heel_l,-24*stride,0,0);
            if(s.grounded)contact.settle(body);
        }
    }
}
