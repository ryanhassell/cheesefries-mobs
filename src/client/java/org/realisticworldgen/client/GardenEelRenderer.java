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
import org.realisticworldgen.fabric.fauna.GardenEel;

public final class GardenEelRenderer extends MobRenderer<GardenEel,GardenEelRenderer.State,GardenEelRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"spotted_garden_eel");
    private static final Identifier SKIN=ID.withPath("textures/entity/spotted_garden_eel.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");

    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public GardenEelRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0);
    }
    public static final class State extends LivingEntityRenderState {
        public float extension,phase;
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return SKIN;}
    @Override public void extractRenderState(GardenEel e,State state,float partial) {
        super.extractRenderState(e,state,partial);
        state.extension=e.extension(partial);
        state.phase=(e.getUUID().getLeastSignificantBits()&255)*Mth.TWO_PI/256;
    }

    static final class Model extends EntityModel<State> {
        final ModelPart base,middle,neck,head;
        Model(ModelPart root) {
            super(root);
            base=root.getChild("base");
            middle=base.getChild("middle");
            neck=middle.getChild("neck");
            head=neck.getChild("head");
        }
        private static PartDefinition section(PartDefinition parent,String name,int u,int length,
                                              float top,float inflate,PartPose pose) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,0)
                    .addBox(-1.5F,-top,-1.5F,3,length,3,new CubeDeformation(inflate)),pose);
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var base=section(mesh.getRoot(),"base",0,12,12,0,PartPose.offset(0,24,0).withScale(.5F));
            var middle=section(base,"middle",12,11,9.5F,.13F,PartPose.offset(0,-10.5F,0));
            var neck=section(middle,"neck",24,9,7.6F,0,PartPose.offset(0,-7.9F,0));
            section(neck,"head",36,7,5.5F,.15F,PartPose.offset(0,-6.1F,0));
            return LayerDefinition.create(mesh,64,16);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            base.visible=s.extension>0;
            if(!base.visible)return;
            // Slip below the sand at full length. Straighten before the cheek reaches the burrow.
            float h=s.extension, bend=h*h*Mth.DEG_TO_RAD;
            base.y=24+15.25F*(1-h);
            float t=s.ageInTicks*.065F+s.phase;
            middle.xRot=bend*(19+4*Mth.sin(t));
            neck.xRot=bend*(30+5*Mth.sin(t-.7F));
            head.xRot=bend*(23+6*Mth.sin(t-1.4F));
            neck.yRot=bend*10*Mth.sin(t*.6F);
            head.yRot=bend*11*Mth.sin(t*.6F-.4F);
        }
    }
}
