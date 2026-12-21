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
import org.realisticworldgen.fabric.fauna.Sunfish;

public final class SunfishRenderer extends MobRenderer<Sunfish,SunfishRenderer.State,SunfishRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"ocean_sunfish");
    private static final Identifier STANDARD=ID.withPath("textures/entity/ocean_sunfish.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,roll;
        public float scullAge=-1,release;
        public int side;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public SunfishRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.53F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Sunfish e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.roll=Mth.lerp(partial,e.rollO,e.roll);
        s.scullAge=e.glanceAge(partial);
        s.release=e.glanceRelease(partial);
        s.side=e.glanceSide();
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        final ModelPart body,face,lip,dorsal,sail,anal,point,clavus,rim,fin_r,fin_l;
        Model(ModelPart root) {
            // Each zero-thickness fin has a separate painted face on either side.
            super(root,net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
            body=root.getChild("body");
            face=body.getChild("face");
            lip=face.getChild("lip");
            dorsal=body.getChild("dorsal");
            sail=dorsal.getChild("sail");
            anal=body.getChild("anal");
            point=anal.getChild("point");
            clavus=body.getChild("clavus");
            rim=clavus.getChild("rim");
            fin_r=body.getChild("fin_r");
            fin_l=body.getChild("fin_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-4,-9,-8,8,18,16,0,0,2,0);
            var face=box(body,"face",48,0,-3.5F,-7,-6.21F,7,14,8,0,0,0,-6.26F);
            box(face,"lip",78,34,-2,-2,-1.73F,4,4,2,0,0,-0.48F,-5.78F);
            var dorsal=box(body,"dorsal",0,34,0,-7.89F,-3.82F,0,9,8,0,0,-7.46F,3.75F);
            box(dorsal,"sail",30,34,0,-7,-1.81F,0,7,4,0,0,-7.89F,0.39F);
            var anal=box(body,"anal",100,0,0,-1.68F,-3.69F,0,10,8,0,0,7.47F,3.52F);
            box(anal,"point",40,34,0,0,-1.5F,0,7,4,0,0,8.32F,0.59F);
            var clavus=box(body,"clavus",78,0,-2.5F,-8,-0.52F,5,16,6,0,0,0,6.74F);
            box(clavus,"rim",20,34,0,-6,-0.46F,0,12,3,0,0,0,4.76F);
            box(body,"fin_r",50,34,-0.05F,-2.43F,-0.58F,0,4,6,0,3.65F,-0.67F,-4.55F);
            box(body,"fin_l",64,34,0.05F,-2.43F,-0.58F,0,4,6,0,-3.65F,-0.67F,-4.55F);
            return LayerDefinition.create(mesh,128,128);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=-roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*9;
            float r=s.roll;
            float beat=t*.21F,force=1-.85F*r;
            float power=Mth.sin(beat)*force,tip=Mth.sin(beat-.81F)*force;
            // Centre the disc on the collision body, keeping the exposed fin high on approach.
            body.y+=11;
            angle(body,2*Mth.sin(t*.067F),3*power,87*r+1.4F*Mth.sin(t*.09F));
            angle(face,0,0,0);
            angle(lip,3*Mth.sin(t*.117F),0,0);
            angle(dorsal,12+9*r,0,27*power);
            angle(sail,0,0,19*tip);
            angle(anal,-14-8*r,0,-27*power);
            angle(point,0,0,-19*tip);
            angle(clavus,0,11*tip,0);
            angle(rim,0,8*Mth.sin(beat-1.3F)*force,0);
            angle(fin_r,8,25-16*r+7*tip,8);
            angle(fin_l,8,-25-7*r-7*power,-8);
            if(s.scullAge>0&&s.scullAge<Sunfish.SCULL_TICKS&&s.release<5&&r>.85F) {
                float age=s.scullAge-s.release;
                float edge=Math.clamp(Math.min(age/7,(Sunfish.SCULL_TICKS-s.scullAge)/8),0,1);
                float weight=edge*edge*(3-2*edge)*(1-s.release/5)*Math.clamp((r-.85F)/.15F,0,1);
                // At full roll the model's yaw dips the nose and pitch
                // turns it toward the watcher. Keep the upper fin folded.
                body.yRot+=.16F*weight;
                body.xRot+=.12F*s.side*weight;
                fin_l.yRot-=.4F*weight;
                float sweep=.16F*weight*Mth.sin(age*Mth.TWO_PI/23);
                float lag=.12F*weight*Mth.sin((age-3)*Mth.TWO_PI/23);
                dorsal.zRot-=sweep;
                anal.zRot+=sweep;
                sail.zRot-=lag;
                point.zRot+=lag;
                clavus.yRot+=lag*.6F;
            }
        }
    }
}
