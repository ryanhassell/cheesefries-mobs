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
import org.realisticworldgen.fabric.fauna.Dragonfly;

public final class DragonflyRenderer extends MobRenderer<Dragonfly,DragonflyRenderer.State,DragonflyRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"dragonfly");
    private static final Identifier SKIN=ID.withPath("textures/entity/dragonfly.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float air,phase;
        public Dragonfly.Flight flight=Dragonfly.Flight.HOVER;
    }

    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public DragonflyRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.085F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return SKIN;}
    @Override public void extractRenderState(Dragonfly e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.flight=e.flight();
        s.air=Mth.lerp(partial,e.airO,e.air);
        s.phase=(e.getUUID().getLeastSignificantBits()&255)*Mth.TWO_PI/256;
    }

    static final class Model extends EntityModel<State> {
        final ModelPart body,head,tail,foreR,foreL,hindR,hindL,legsR,legsL;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("thorax");
            head=body.getChild("head");
            tail=body.getChild("abdomen");
            foreR=body.getChild("fore_r");foreL=body.getChild("fore_l");
            hindR=body.getChild("hind_r");hindL=body.getChild("hind_l");
            legsR=body.getChild("legs_r");legsL=body.getChild("legs_l");
        }
        private static void plane(PartDefinition root,String name,int u,int v,float x,float y,float z,
                                  int w,int h,int d,PartPose pivot) {
            root.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v).addBox(x,y,z,w,h,d,
                    new CubeDeformation(w==0?.018F:0,h==0?.018F:0,0)),pivot);
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=mesh.getRoot().addOrReplaceChild("thorax",CubeListBuilder.create().texOffs(34,0)
                    .addBox(-2,-2,-3.5F,4,4,7),PartPose.offset(0,22.8F,0).withScale(1F/3));
            body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(28,17)
                    .addBox(-2.5F,-2.15F,-4,5,4,5),PartPose.offset(0,0,-2));
            body.addOrReplaceChild("abdomen",CubeListBuilder.create().texOffs(0,0)
                    .addBox(-1,-1,-.2F,2,2,15),PartPose.offset(0,0,2));
            plane(body,"fore_r",0,37,-.25F,0,-2,14,0,4,PartPose.offset(1.55F,-1.3F,-1.05F));
            plane(body,"fore_l",0,41,-13.75F,0,-2,14,0,4,PartPose.offset(-1.55F,-1.3F,-1.05F));
            plane(body,"hind_r",0,27,-.25F,0,-2,13,0,5,PartPose.offset(1.55F,-.8F,1.65F));
            plane(body,"hind_l",0,32,-12.75F,0,-2,13,0,5,PartPose.offset(-1.55F,-.8F,1.65F));
            plane(body,"legs_r",0,17,0,-.25F,-3.5F,0,3,7,PartPose.offset(1.6F,.85F,0));
            plane(body,"legs_l",14,17,0,-.25F,-3.5F,0,3,7,PartPose.offset(-1.6F,.85F,0));
            return LayerDefinition.create(mesh,64,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float air=s.air,beat=s.ageInTicks*1.85F+s.phase;
            float front=Mth.sin(beat),back=Mth.sin(beat-1.31F);
            float tilt=switch(s.flight) {
                case STARTLE -> -.24F;
                case DART -> .16F;
                case LAND -> -.1F;
                default -> 0;
            };
            body.xRot=tilt*air;
            body.y-=air*.23F*Mth.sin(.24F*s.ageInTicks+s.phase);
            head.yRot=.31F*Mth.sin(.088F*s.ageInTicks+s.phase)*(1-air*.74F);
            tail.xRot=air*(.1F*Mth.sin(.25F*s.ageInTicks+s.phase)-tilt*.6F);
            foreR.yRot=10*Mth.DEG_TO_RAD;foreL.yRot=-foreR.yRot;
            hindR.yRot=-15*Mth.DEG_TO_RAD;hindL.yRot=-hindR.yRot;
            foreR.xRot=foreL.xRot=Mth.lerp(air,25F,12*Mth.cos(beat))*Mth.DEG_TO_RAD;
            hindR.xRot=hindL.xRot=Mth.lerp(air,25F,12*Mth.cos(beat-1.31F))*Mth.DEG_TO_RAD;
            foreR.zRot=-Mth.lerp(air,15F,3+36*front)*Mth.DEG_TO_RAD;foreL.zRot=-foreR.zRot;
            hindR.zRot=-Mth.lerp(air,-12F,4+34*back)*Mth.DEG_TO_RAD;hindL.zRot=-hindR.zRot;
            legsR.xRot=legsL.xRot=15*air*Mth.DEG_TO_RAD;
            legsR.zRot=24*air*Mth.DEG_TO_RAD;legsL.zRot=-legsR.zRot;
            legsR.y=legsL.y=.85F-air;
        }
    }
}
