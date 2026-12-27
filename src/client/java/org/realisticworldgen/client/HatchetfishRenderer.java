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
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.core.Direction;
import java.util.EnumSet;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Hatchetfish;

public final class HatchetfishRenderer extends MobRenderer<Hatchetfish,HatchetfishRenderer.State,HatchetfishRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"marine_hatchetfish");
    private static final Identifier STANDARD=ID.withPath("textures/entity/marine_hatchetfish.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,glow,pitch;
    }
    private static final ModelLayerLocation LIGHTS=new ModelLayerLocation(ID,"lights");
    static void registerLayers() {
        ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);
        ModelLayerRegistry.registerModelLayer(LIGHTS,Lamps::layer);
    }
    public HatchetfishRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.12F);
        addLayer(new Counterlight(this,new Lamps(context.bakeLayer(LIGHTS))));
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Hatchetfish e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.glow=Mth.lerp(partial,e.glowO,e.glow);
        s.pitch=e.isInWater()?pitch(e.getY()-e.yo):0;
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static float pitch(double lift) {
        return (float)Math.clamp(lift*500,-16,16);
    }
    private static void drift(ModelPart body,State s) {
        float t=s.ageInTicks+s.phase*9;
        Model.angle(body,s.pitch+4*Mth.sin(t*.12F),4*Mth.sin(t*.47F),3*Mth.sin(t*.16F));
    }

    // Reuse just the underside and last row of each flank from the original skin.
    static final class Lamps extends EntityModel<State> {
        final ModelPart body;
        Lamps(ModelPart root) {
            super(root);
            body=root.getChild("body");
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var faces=CubeListBuilder.create().texOffs(0,0)
                    .addBox(-1.5F,-2.984F,-2.5F,3,6,5,EnumSet.of(Direction.DOWN))
                    .texOffs(0,5).addBox(-1.516F,2,-2.5F,3,1,5,EnumSet.of(Direction.WEST))
                    .texOffs(0,5).addBox(-1.484F,2,-2.5F,3,1,5,EnumSet.of(Direction.EAST));
            mesh.getRoot().addOrReplaceChild("body",faces,PartPose.offset(0,21,0));
            return LayerDefinition.create(mesh,64,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            drift(body,s);
        }
    }
    private static final class Counterlight extends RenderLayer<State,Model> {
        private final Lamps lamps;
        Counterlight(HatchetfishRenderer parent,Lamps lamps) {super(parent);this.lamps=lamps;}
        @Override public void submit(PoseStack pose,SubmitNodeCollector collector,int light,State s,float yaw,float pitch) {
            if(s.isInvisible||s.glow<=0)return;
            int lit=LightCoordsUtil.lightCoordsWithEmission(light,Math.round(15*s.glow));
            collector.order(1).submitModel(lamps,s,pose,RenderTypes.entityCutout(MorphTextures.skin(s,STANDARD)),lit,
                    OverlayTexture.NO_OVERLAY,s.outlineColor);
        }
    }
    static final class Model extends EntityModel<State> {
        final ModelPart body,face,jaw,wrist,fork,lower;
        Model(ModelPart root) {
            // Each zero-thickness fin has a separate painted face on either side.
            super(root,net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
            body=root.getChild("body");
            face=body.getChild("face");
            jaw=face.getChild("jaw");
            wrist=body.getChild("wrist");
            fork=wrist.getChild("fork");
            lower=wrist.getChild("lower");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-1.5F,-3,-2.5F,3,6,5,0,0,21,0);
            var face=box(body,"face",16,0,-1,-2.51F,-2.87F,2,5,3,0.17F,0,0,-2);
            box(face,"jaw",54,0,-1,-0.44F,-1.83F,2,1,2,0.035F,0,1.32F,-2.28F);
            var wrist=box(body,"wrist",26,0,-1,-1.56F,-0.64F,2,3,4,0,0,-0.84F,1.96F);
            box(wrist,"fork",38,0,0,-1,0,0,1,3,0,0,-0.28F,2.77F);
            box(wrist,"lower",46,0,0,0,0,0,1,3,0,0,-0.28F,2.77F);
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
            float beat=t*.47F;
            drift(body,s);
            angle(face,-6,0,0);
            angle(jaw,20+3*Mth.sin(t*.19F),0,0);
            angle(wrist,-7,18*Mth.sin(beat),0);
            float fan=24*Mth.sin(beat-.94F);
            angle(fork,-25,fan,0);
            angle(lower,25,fan,0);
        }
    }
}
