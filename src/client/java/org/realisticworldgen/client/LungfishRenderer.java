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
import org.realisticworldgen.fabric.fauna.Lungfish;

public final class LungfishRenderer extends MobRenderer<Lungfish,LungfishRenderer.State,LungfishRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"australian_lungfish");
    private static final Identifier STANDARD=ID.withPath("textures/entity/australian_lungfish.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,pitch,gape;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public LungfishRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.36F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Lungfish e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.pitch=Mth.lerp(partial,e.pitchO,e.pitch);
        s.gape=Mth.lerp(partial,e.gapeO,e.gape);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,head,jaw,tail,fin,crest,paddle_r,paddle_l,pelvic_r,pelvic_l;
        Model(ModelPart root) {
            // Each zero-thickness fin has a separate painted face on either side.
            super(root,net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
            body=root.getChild("body");
            head=body.getChild("head");
            jaw=head.getChild("jaw");
            tail=body.getChild("tail");
            fin=tail.getChild("fin");
            crest=tail.getChild("crest");
            paddle_r=body.getChild("paddle_r");
            paddle_l=body.getChild("paddle_l");
            pelvic_r=body.getChild("pelvic_r");
            pelvic_l=body.getChild("pelvic_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2.5F,-2.5F,-5.7F,5,5,12,0,0,20,0);
            var head=box(body,"head",0,17,-3,-1.95F,-6.05F,6,3,7,0,0,0,-4.9F);
            box(head,"jaw",0,27,-2.5F,0.16F,-5.35F,5,1,6,0.14F,0,0.8F,-0.36F);
            var tail=box(body,"tail",26,17,-1.5F,-2,-0.76F,3,4,6,0,0,0,5.16F);
            box(tail,"fin",34,0,0,-3.31F,0,0,6,5,0,0,0,3.63F);
            box(tail,"crest",22,27,0,-1.86F,-2.51F,0,1,6,0,0,-1,0.14F);
            box(body,"paddle_r",36,27,-0.88F,0.02F,-0.74F,2,0,5,0,2.08F,0.98F,-4.25F);
            box(body,"paddle_l",50,27,-1.12F,0.02F,-0.74F,2,0,5,0,-2.08F,0.98F,-4.25F);
            box(body,"pelvic_r",0,34,-0.99F,0.15F,-0.63F,2,0,4,0,2.03F,1.1F,3.67F);
            box(body,"pelvic_l",12,34,-1.01F,0.15F,-0.63F,2,0,4,0,-2.03F,1.1F,3.67F);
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
            float lift=s.pitch,stroke=Mth.sin(.17F*t),effort=6+speed*12;
            float roll=2*Mth.sin(.12F*t);
            angle(body,18*lift,2*stroke,roll);
            angle(head,17*lift,-4*stroke,0);
            angle(jaw,-21*s.gape,0,0);
            angle(tail,-9*lift,effort*Mth.sin(.17F*t-.78F),0);
            angle(crest,0,0,0);
            angle(fin,-8*lift,(effort+10)*Mth.sin(.17F*t-1.59F),0);
            float fan=54+11*lift;
            angle(paddle_r,10+8*lift+6*stroke,fan+14*stroke,-13-12*lift);
            angle(paddle_l,10+8*lift-6*stroke,-fan+14*stroke,13+12*lift);
            float paddle=17*Mth.sin(.17F*t-1.09F);
            angle(pelvic_r,9,37-paddle,-11);
            angle(pelvic_l,9,-37-paddle,11);
            body.y-=1.25F*lift;
            if(s.grounded)contact.settle(body);
        }
    }
}
