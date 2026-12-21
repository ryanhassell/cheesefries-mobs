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
import org.realisticworldgen.fabric.fauna.Tapir;

public final class TapirRenderer extends MobRenderer<Tapir,TapirRenderer.State,TapirRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"tapir");
    private static final Identifier STANDARD=ID.withPath("textures/entity/tapir.png");
    private static final Identifier PIEBALD=ID.withPath("textures/entity/tapir_piebald.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,wet,ford,browse,rest,drink;
        public boolean grounded,pied;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public TapirRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.56F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.pied?PIEBALD:STANDARD;}
    @Override public void extractRenderState(Tapir e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.wet=Mth.lerp(partial,e.wetO,e.wet);
        s.ford=Mth.lerp(partial,e.fordO,e.ford);
        s.browse=Mth.lerp(partial,e.browseO,e.browse);
        s.rest=Mth.lerp(partial,e.restO,e.rest);
        s.drink=Mth.lerp(partial,e.drinkO,e.drink);
        s.pied=org.realisticworldgen.fabric.fauna.RareCoat.present(e.getUUID());
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,rump,tail,neck,crest,head,ear_r,ear_l,bridge,lip,near,far,haunch,hind;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            rump=body.getChild("rump");
            tail=rump.getChild("tail");
            neck=body.getChild("neck");
            crest=neck.getChild("crest");
            head=neck.getChild("head");
            ear_r=head.getChild("ear_r");
            ear_l=head.getChild("ear_l");
            bridge=head.getChild("bridge");
            lip=bridge.getChild("lip");
            near=body.getChild("near");
            far=body.getChild("far");
            haunch=body.getChild("haunch");
            hind=body.getChild("hind");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-5,-5.6F,-9,10,11,17,0,0,13.6F,0);
            var rump=box(body,"rump",54,0,-5.5F,-6.6F,-2.4F,11,12,9,0,0,-0.1F,5.8F);
            box(rump,"tail",80,48,-1,-0.9F,-0.38F,2,4,2,0,0,-3.2F,6.03F);
            var neck=box(body,"neck",0,28,-4,-4.41F,-7.39F,8,10,10,0.07F,0,-1.54F,-6.71F);
            box(neck,"crest",18,48,-1,-2.5F,-4.37F,2,3,10,0,0,-4.11F,-3.74F);
            var head=box(neck,"head",36,28,-3.5F,-4.47F,-6.07F,7,8,8,0,0,-1.86F,-5.64F);
            box(head,"ear_r",88,48,-1,-3.57F,-0.57F,2,4,1,0,-2.55F,-3.53F,-0.68F);
            box(head,"ear_l",94,48,-1,-3.57F,-0.57F,2,4,1,0,2.55F,-3.53F,-0.68F);
            var bridge=box(head,"bridge",42,48,-2.5F,-3.3F,-5.65F,5,6,6,0,0,-0.25F,-4.47F);
            box(bridge,"lip",64,48,-1.5F,-2.27F,-4.2F,3,4,5,0,0,-0.26F,-4.67F);
            box(body,"near",102,28,-1.69F,-1.05F,-2.51F,4,10,5,0,-3.14F,1.45F,-6.2F);
            box(body,"far",0,48,-2.31F,-1.05F,-2.51F,4,10,5,0,3.14F,1.45F,-6.2F);
            box(body,"haunch",66,28,-1.95F,-1.45F,-2.55F,4,11,5,0,-3.26F,0.85F,7.8F);
            box(body,"hind",84,28,-2.05F,-1.45F,-2.55F,4,11,5,0,3.26F,0.85F,7.8F);
            return LayerDefinition.create(mesh,128,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=roll*Mth.DEG_TO_RAD;
        }
        // The rig has a single box per leg. Tuck the exposed length inward and keep each
        // lowest corner on the same plane as the belly comes down.
        private void settle(float rest,float t) {
            float pitch=78*Mth.DEG_TO_RAD*rest;
            float length=1-.30F*rest;
            float bottom=10.4F-4.5F*rest;
            float c=length*Mth.cos(pitch),s=Mth.sin(pitch);
            near.xRot=far.xRot=pitch;
            haunch.xRot=hind.xRot=-pitch;
            near.yScale=far.yScale=haunch.yScale=hind.yScale=length;
            near.z=far.z=-6.2F-rest;
            haunch.z=hind.z=7.8F+rest;
            near.y=far.y=bottom-8.95F*c-2.51F*s;
            haunch.y=hind.y=bottom-9.55F*c-2.45F*s;
            neck.xRot=Mth.lerp(rest,neck.xRot,(2+Mth.sin(.08F*t))*Mth.DEG_TO_RAD);
            head.xRot=Mth.lerp(rest,head.xRot,18*Mth.DEG_TO_RAD);
            neck.yRot*=1-rest;
            head.yRot*=1-rest;
            bridge.xRot=Mth.lerp(rest,bridge.xRot,4*Mth.DEG_TO_RAD);
            lip.xRot*=1-rest;
            lip.yRot*=1-rest;
            ear_r.zRot-=rest*.31F;
            ear_l.zRot+=rest*.31F;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*9;
            float speed=Math.min(1,s.walkAnimationSpeed*1.7F);
            float lift=s.wet*(1-.59F*s.ford);
            float browse=(1-speed)*(1-s.wet)*s.browse;
            float curl=.5F+.5F*Mth.sin(.34F*t);
            float stride=Mth.lerp(s.ford,Mth.sin(.64F*s.walkAnimationPos)*speed,Mth.sin(.37F*t));
            float look=Math.clamp(s.yRot,-24,24)*(1-browse);
            float scent=Mth.sin(.24F*t);
            float shake=Math.max(0,9*Mth.sin(.11F*t)-8);
            angle(body,1.2F*stride,0,1.8F*stride);
            angle(rump,-3,-1.6F*stride,0);
            angle(tail,-15-16*shake,0,21*Mth.sin(.14F*t)*shake);
            // Straighten the gaze over the chosen plant and lift the neck as the lip curls in.
            angle(neck,3+9*lift-(23-4*curl)*browse,look*.47F,0);
            angle(crest,6,0,0);
            angle(head,-20+6*lift-4*browse-.41F*Math.clamp(s.xRot,-14,14)*(1-browse),look*.53F,2*browse);
            angle(ear_r,6+17*shake-11*browse*curl,23,-29);
            angle(ear_l,6+3*scent,-23,29+shake*6);
            angle(bridge,-9+18*lift+2*scent+5*browse*curl,0,0);
            angle(lip,-16+37*lift-(6+22*curl)*browse+6*scent,7*Mth.sin(.11F*t),0);
            angle(near,21*stride,0,0);
            angle(far,-21*stride,0,0);
            angle(haunch,-18*stride,0,0);
            angle(hind,18*stride,0,0);
            if(s.grounded&&s.rest>0&&s.browse==0&&s.wet==0&&s.ford==0&&speed<.01F)settle(s.rest,t);
            if(s.grounded)contact.settle(body);
            // Keep the feet planted while the end of the trunk dips below the rim.
            if(s.grounded&&s.drink>0&&s.browse==0&&s.rest==0&&s.wet==0&&s.ford==0&&speed<.01F) {
                float dip=s.drink;
                float sip=Mth.sin(t*.31F);
                neck.xRot=Mth.lerp(dip,neck.xRot,(35+1.1F*sip)*Mth.DEG_TO_RAD);
                head.xRot=Mth.lerp(dip,head.xRot,24*Mth.DEG_TO_RAD);
                bridge.xRot=Mth.lerp(dip,bridge.xRot,10*Mth.DEG_TO_RAD);
                lip.xRot=Mth.lerp(dip,lip.xRot,(12-5*sip)*Mth.DEG_TO_RAD);
                neck.yRot*=1-dip;
                head.yRot*=1-dip;
                lip.yRot*=1-dip;
            }
        }
    }
}
