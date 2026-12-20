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
import org.realisticworldgen.fabric.fauna.Okapi;

public final class OkapiRenderer extends MobRenderer<Okapi,OkapiRenderer.State,OkapiRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"okapi");
    private static final Identifier STANDARD=ID.withPath("textures/entity/okapi.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,still,reach;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public OkapiRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.52F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Okapi e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.still=Mth.lerp(partial,e.stillO,e.still);
        s.reach=Mth.lerp(partial,e.reachO,e.reach);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,rump,neck,head,muzzle,ear_r,ear_l,horn_r,horn_l,near,far,haunch,hind,tail;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            rump=body.getChild("rump");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            muzzle=head.getChild("muzzle");
            ear_r=head.getChild("ear_r");
            ear_l=head.getChild("ear_l");
            horn_r=head.getChild("horn_r");
            horn_l=head.getChild("horn_l");
            near=body.getChild("near");
            far=body.getChild("far");
            haunch=rump.getChild("haunch");
            hind=rump.getChild("hind");
            tail=rump.getChild("tail");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-5,-5.6F,-10,10,11,16,0,0,6.6F,0);
            var rump=box(body,"rump",52,0,-5.5F,-5.15F,-2.05F,11,10,10,0,0,0.4F,4);
            var neck=box(body,"neck",94,0,-2.5F,-10.56F,-3.78F,5,13,7,0,0,-2.7F,-6.6F);
            var head=box(neck,"head",64,27,-3,-3.78F,-5.66F,6,6,8,0,0,-9.02F,-0.74F);
            box(head,"muzzle",100,27,-2,-1.25F,-4.98F,4,4,6,0,0,-0.61F,-4.06F);
            box(head,"ear_r",120,27,-0.9F,-4.46F,-0.55F,2,5,1,0,-2.1F,-3.27F,0.94F);
            box(head,"ear_l",0,47,-1.1F,-4.46F,-0.55F,2,5,1,0,2.1F,-3.27F,0.94F);
            box(head,"horn_r",6,47,-0.5F,-2.33F,-0.5F,1,3,1,0,-1.38F,-3.55F,-2.01F);
            box(head,"horn_l",10,47,-0.5F,-2.33F,-0.5F,1,3,1,0,1.38F,-3.55F,-2.01F);
            box(body,"near",36,27,-1.35F,-0.74F,-2.06F,3,16,4,0,-3.33F,2.69F,-6.45F);
            box(body,"far",50,27,-1.65F,-0.74F,-2.06F,3,16,4,0,3.33F,2.69F,-6.45F);
            box(rump,"haunch",0,27,-1.88F,-0.82F,-2.52F,4,15,5,0,-3.31F,2.27F,3.49F);
            box(rump,"hind",18,27,-2.12F,-0.82F,-2.52F,4,15,5,0,3.31F,2.27F,3.49F);
            box(rump,"tail",92,27,-1,-0.44F,-0.68F,2,12,2,0,0,-3.84F,7.4F);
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
            float motion=1-s.still;
            float eat=s.reach*motion;
            float stride=Mth.sin(.62F*s.walkAnimationPos)*speed*motion;
            float look=Math.clamp(s.yRot,-29,29)*motion*(1-eat);
            float listen=Math.clamp(4*Mth.sin(.094F*t)-2.94F,0,1)*motion;
            float chew=eat*Mth.sin(t*.41F);
            float breath=Mth.sin(.093F*t)*motion;
            angle(body,5+stride,0,1.2F*stride);
            angle(rump,-3,1.6F*stride,0);
            angle(neck,-49+21*eat+breath-7*speed*motion,look*.35F,0);
            angle(head,22+10*eat+3*chew-.62F*breath+6*speed*motion,look*.65F,0);
            angle(muzzle,-8+7*chew,0,0);
            angle(ear_r,12+18*listen,-18-27*listen,-39-7*listen);
            angle(ear_l,18+6*breath,14-6*breath,39-3*breath);
            angle(horn_r,23,0,-7);
            angle(horn_l,23,0,7);
            angle(near,-5+22*stride,0,0);
            angle(far,-5-22*stride,0,0);
            angle(haunch,-2-20*stride,0,0);
            angle(hind,-2+20*stride,0,0);
            angle(tail,-12-9*speed*motion,0,19*motion*Mth.sin(t*.18F));
            if(s.grounded)contact.settle(body);
        }
    }
}
