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
import org.realisticworldgen.fabric.fauna.Capybara;
import org.realisticworldgen.fabric.fauna.ExtraCoats;

public final class CapybaraRenderer extends MobRenderer<Capybara,CapybaraRenderer.State,CapybaraRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"capybara");
    private static final ExtraCoatTextures COATS=new ExtraCoatTextures(ID.getPath(),"");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        String coat="base";
        public float phase,wet,soak,greeting,graze;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public CapybaraRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.39F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return COATS.get(state.coat,state.isBaby);}
    @Override public void extractRenderState(Capybara e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.coat=ExtraCoats.variant(ID.getPath(),e.getUUID());
        s.grounded=e.onGround();
        s.graze=Mth.lerp(partial,e.grazeO,e.graze);
        s.wet=Mth.lerp(partial,e.wetO,e.wet);
        s.soak=Mth.lerp(partial,e.soakO,e.soak);
        int tick=e.greeting();
        s.greeting=tick==0?0:Math.copySign(Math.abs(tick)-1+partial,tick);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,rump,chest,head,muzzle,ear_r,ear_l,near,far,haunch,hind;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            rump=body.getChild("rump");
            chest=body.getChild("chest");
            head=chest.getChild("head");
            muzzle=head.getChild("muzzle");
            ear_r=head.getChild("ear_r");
            ear_l=head.getChild("ear_l");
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
            var body=box(mesh.getRoot(),"body",0,0,-4,-4.4F,-6,8,8,12,0,0,17.4F,0);
            box(body,"rump",40,0,-4.5F,-4.93F,-0.83F,9,9,6,0,0,0.06F,3.44F);
            var chest=box(body,"chest",70,0,-3,-4.33F,-4.45F,6,8,6,0,0,-1.12F,-3.55F);
            var head=box(chest,"head",94,0,-3,-4.37F,-5.27F,6,6,7,0.11F,0,-2.28F,-2.55F);
            box(head,"muzzle",28,20,-2.5F,-2.75F,-4.9F,5,5,5,0,0,-0.87F,-3.76F);
            box(head,"ear_r",72,20,-0.48F,-1.85F,-0.9F,1,2,2,0,-2.24F,-3.69F,-0.64F);
            box(head,"ear_l",78,20,-0.52F,-1.85F,-0.9F,1,2,2,0,2.24F,-3.69F,-0.64F);
            box(body,"near",48,20,-1.56F,-0.68F,-1.66F,3,6,3,0,-2.23F,1.28F,-4.78F);
            box(body,"far",60,20,-1.44F,-0.68F,-1.66F,3,6,3,0,2.23F,1.28F,-4.78F);
            box(body,"haunch",0,20,-1.63F,-1.18F,-2.14F,3,7,4,0,-2.69F,0.78F,5.26F);
            box(body,"hind",14,20,-1.37F,-1.18F,-2.14F,3,7,4,0,2.69F,0.78F,5.26F);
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
            float swim=s.wet;
            float feed=s.grounded?(1-swim)*(1-speed)*s.graze:0;
            float stride=Mth.sin(.79F*s.walkAnimationPos)*speed*(1-swim);
            float paddle=swim*Mth.sin(.36F*t)*(1-.75F*s.soak);
            float flick=13*Math.max(0,8*Mth.sin(.16F*t)-7);
            float look=Math.clamp(s.yRot,-26,26)*(1-.71F*feed);
            // Both turn an ear. The first muzzle lifts on the purr and the other replies a beat later.
            float elapsed=Math.abs(s.greeting);
            float attend=0,voice=0;
            if(elapsed>0) {
                float cue=s.greeting<0?Capybara.ANSWER:Capybara.CALL;
                attend=s.soak*swim*Mth.sin(Mth.PI*Math.clamp(elapsed/Capybara.GREET_TICKS,0F,1F));
                float lift=Math.clamp(1-Math.abs(elapsed-cue)/7F,0F,1F);
                voice=s.soak*swim*lift*lift*(3-2*lift);
            }
            body.y+=.32F*swim*Mth.sin(.15F*t);
            angle(body,1.1F*stride,0,1.6F*stride+2*paddle);
            angle(rump,-2,-2*stride,0);
            angle(chest,1-37*feed-10*swim+6*voice,look*.36F,0);
            angle(head,-2-6*feed+22*swim-8*s.soak-4*feed*Mth.sin(.7F*t)
                    -Math.clamp(s.xRot,-12,12)*.5F*(1-feed)+9*voice,look*.64F,3*feed+(s.greeting<0?-6:6)*attend);
            angle(muzzle,-7+2*Mth.sin(.23F*t)+3*voice*Mth.sin(elapsed*1.7F),0,0);
            angle(ear_r,13+flick-13*attend,0,-22+13*voice);
            angle(ear_l,15+flick*.4F+14*s.soak-19*attend,0,22+9*s.soak-15*attend);
            angle(near,21*stride-37*swim+19*paddle,0,0);
            angle(far,-21*stride-37*swim-19*paddle,0,0);
            angle(haunch,-17*stride-49*swim-17*paddle,0,0);
            angle(hind,17*stride-49*swim+17*paddle,0,0);
            if(s.grounded&&swim<.15F)contact.settle(body);
        }
    }
}
