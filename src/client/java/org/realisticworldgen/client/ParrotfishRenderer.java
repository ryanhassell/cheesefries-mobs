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
import org.realisticworldgen.fabric.fauna.Parrotfish;

public final class ParrotfishRenderer extends MobRenderer<Parrotfish,ParrotfishRenderer.State,ParrotfishRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"midnight_parrotfish");
    private static final Identifier STANDARD=ID.withPath("textures/entity/midnight_parrotfish.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,bite,glide,press;
        public boolean rest;
    }
    static void registerLayers() {
        ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);
    }
    public ParrotfishRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.24F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Parrotfish e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.bite=Mth.lerp(partial,e.tiltO,e.tilt);
        s.press=e.scrape(partial);
        s.rest=e.asleep();
        s.glide=Mth.lerp(partial,e.glideO,e.glide);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }

    static final class Model extends EntityModel<State> {
        final ModelPart body,face,port,starboard,wrist,fork;
        Model(ModelPart root) {
            // Each zero-thickness fin has a separate painted face on either side.
            super(root,net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
            body=root.getChild("body");
            face=body.getChild("face");
            port=body.getChild("port");
            starboard=body.getChild("starboard");
            wrist=body.getChild("wrist");
            fork=wrist.getChild("fork");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2,-3,-4,4,6,7,0,0,21,0);
            box(body,"face",30,0,-1.5F,-2.55F,-2.7F,3,5,3,0.14F,0,0,-3.8F);
            var wrist=box(body,"wrist",0,13,-1.5F,-2,-0.14F,3,4,3,0,0,-0.2F,2.52F);
            box(wrist,"fork",22,0,0,-2.5F,0,0,5,4,0,0,0,2.52F);
            box(body,"dorsal",42,0,0,-1.38F,0,0,2,6,0,0,-2.95F,-2);
            box(body,"anal",12,13,0,-0.76F,0,0,2,4,0,0,2.86F,0.1F);
            box(body,"port",20,13,0,-1,0,0,2,4,0,-1.92F,0.33F,-3.6F);
            box(body,"starboard",28,13,0,-1,0,0,2,4,0,1.92F,0.33F,-3.6F);
            return LayerDefinition.create(mesh,64,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=-roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*8;
            float sweep=Mth.sin(.34F*t);
            float stride=s.rest?.12F:1-.55F*s.bite;
            float scrape=Math.min(s.bite,s.press);
            float paddle=21+stride*(13+13*sweep)+15*scrape;
            float dip=16*s.glide;
            angle(body,(s.rest?-7:-17*s.bite-16*scrape)-dip,0,stride*2*Mth.sin(t*.17F));
            angle(face,-8-10*scrape,0,0);
            angle(port,16-7*sweep*stride,-paddle,0);
            angle(starboard,16-7*sweep*stride,paddle,0);
            angle(wrist,-2+9*s.bite+.4F*dip,16*stride*sweep,0);
            angle(fork,3*s.bite,28*stride*Mth.sin(.34F*t-.83F),0);
        }
    }
}
