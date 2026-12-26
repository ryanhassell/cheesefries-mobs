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
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Oarfish;

public final class OarfishRenderer extends MobRenderer<Oarfish,OarfishRenderer.State,OarfishRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"oarfish");
    private static final Identifier STANDARD=ID.withPath("textures/entity/oarfish.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,hang;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public OarfishRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.39F);
    }
    @Override protected AABB getBoundingBoxForCulling(Oarfish fish,float partial) {
        return visibleBounds(super.getBoundingBoxForCulling(fish,partial),fish.getScale(),
                Mth.lerp(partial,fish.hangO,fish.hang),fish.getBbHeight());
    }

    static AABB visibleBounds(AABB box,float scale,float hang,float bodyHeight) {
        // The rig pivots at mid-body. The tail sweeps 42.13 texels from there,
        // and the crest and oars stay within 17 texels of the nominal spine.
        float pitch=hang*86*Mth.DEG_TO_RAD;
        double c=Mth.cos(pitch),s=Mth.sin(pitch);
        double reach=43*scale/16.0,offset=18*scale/16.0;
        // Project along the hanging angle, allowing any yaw. The pivot radius
        // also caps each projection. EntityRenderer adds .5 after this hook.
        double horizontal=Math.min(reach,reach*c+offset*s);
        double vertical=Math.min(reach,reach*s+offset*c);
        double xz=Math.max(0,horizontal-box.getXsize()*.5-.5);
        // Growth can update the render scale a frame before the physical box.
        // Keep the model pivot half a scaled block above the interpolated feet.
        double pivotY=(box.minY+box.maxY+scale-bodyHeight)*.5;
        return new AABB(box.minX-xz,Math.min(box.minY,pivotY-vertical+.5),box.minZ-xz,
                box.maxX+xz,Math.max(box.maxY,pivotY+vertical-.5),box.maxZ+xz);
    }

    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Oarfish e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.hang=Mth.lerp(partial,e.hangO,e.hang);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        final ModelPart front,head,mid,rear,tail,tip,wave1,wave2,wave3,wave4,wave5,crown,plume,streamer,oar_r,oar_l;
        Model(ModelPart root) {
            // Each zero-thickness fin has a separate painted face on either side.
            super(root,net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
            front=root.getChild("front");
            head=front.getChild("head");
            mid=front.getChild("mid");
            rear=mid.getChild("rear");
            tail=rear.getChild("tail");
            tip=tail.getChild("tip");
            wave1=front.getChild("wave1");
            wave2=mid.getChild("wave2");
            wave3=rear.getChild("wave3");
            wave4=tail.getChild("wave4");
            wave5=tip.getChild("wave5");
            crown=head.getChild("crown");
            plume=head.getChild("plume");
            streamer=head.getChild("streamer");
            oar_r=head.getChild("oar_r");
            oar_l=head.getChild("oar_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var front=box(mesh.getRoot(),"front",0,0,-1,-3,-8,2,6,18,0.29F,0,16,-24);
            var head=box(front,"head",66,45,-1.5F,-3.5F,-9,3,7,10,0,0,0,-7);
            var mid=box(front,"mid",40,0,-1,-3,-1,2,6,18,0,0,0,9);
            var rear=box(mid,"rear",80,0,-1,-2.6F,-1,2,5,17,0.075F,0,0,16);
            var tail=box(rear,"tail",74,24,-0.5F,-2.22F,-1,1,4,16,0.137F,0,0,15);
            var tip=box(tail,"tip",0,64,-0.5F,-1,-1,1,2,13,0,0,0,14);
            box(front,"wave1",0,24,0,-2.67F,-10.1F,0,3,18,0,0,-2.6F,1);
            box(mid,"wave2",38,24,0,-2.83F,-8.9F,0,3,17,0,0,-2.6F,8);
            box(rear,"wave3",0,45,0,-2.53F,-8.5F,0,3,16,0,0,-2.2F,8);
            box(tail,"wave4",34,45,0,-1.97F,-7.4F,0,2,15,0,0,-1.6F,7);
            box(tip,"wave5",28,64,0,-1.74F,-6.4F,0,2,12,0,0,-0.8F,6);
            box(head,"crown",58,64,0,-2.5F,-5.58F,0,3,7,0,0,-2.91F,-2.82F);
            box(head,"plume",100,45,0,-13.36F,-0.91F,0,14,2,0,0,-2.87F,-6.27F);
            box(head,"streamer",54,64,0,-10.44F,-0.5F,0,11,1,0,0,-2.67F,-3.9F);
            box(head,"oar_r",92,45,0,-0.51F,-0.5F,0,16,1,0,1.17F,2.48F,-3.21F);
            box(head,"oar_l",96,45,0,-0.51F,-0.5F,0,16,1,0,-1.17F,2.48F,-3.21F);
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
            float h=s.hang;
            float bend=(1-.61F*h);
            float beat=t*.19F;
            float pitch=h*86+1.2F*Mth.sin(.092F*t);
            angle(front,pitch,0,2*Mth.sin(beat));
            // Rotate about mid-length. The authored joint itself sits 24 pixels forward.
            float lift=24*Mth.sin(pitch*Mth.DEG_TO_RAD);
            front.x+=lift*Mth.sin(front.zRot);
            front.y-=lift*Mth.cos(front.zRot);
            front.z+=24*(1-Mth.cos(pitch*Mth.DEG_TO_RAD));
            angle(head,1.6F*Mth.sin(beat),-3*bend*Mth.sin(beat),0);
            angle(mid,0,5*bend*Mth.sin(beat-.9F),0);
            angle(rear,0,8*bend*Mth.sin(beat-1.9F),0);
            angle(tail,0,11*bend*Mth.sin(beat-3),0);
            angle(tip,0,14*bend*Mth.sin(beat-4),0);
            float crest=t*.42F;
            angle(wave1,0,0,24*Mth.sin(crest));
            angle(wave2,0,0,24*Mth.sin(crest-1.04F));
            angle(wave3,0,0,24*Mth.sin(crest-2.08F));
            angle(wave4,0,0,24*Mth.sin(crest-3.12F));
            angle(wave5,0,0,24*Mth.sin(crest-4.16F));
            angle(crown,0,0,18*Mth.sin(crest+.86F));
            angle(plume,23+6*Mth.sin(beat),0,4*Mth.sin(crest+.73F));
            angle(streamer,42+8*Mth.sin(beat-.7F),0,-4);
            float reach=-74+17*h+4*Mth.sin(beat);
            angle(oar_r,reach,7,6);
            angle(oar_l,reach,-7,-6);
        }
    }
}
