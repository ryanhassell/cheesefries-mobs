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
import org.realisticworldgen.fabric.fauna.Sailfish;

public final class SailfishRenderer extends MobRenderer<Sailfish,SailfishRenderer.State,SailfishRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"sailfish");
    private static final Identifier STANDARD=ID.withPath("textures/entity/sailfish.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,fan,bank;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public SailfishRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.44F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Sailfish e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.fan=Mth.lerp(partial,e.fanO,e.fan);
        s.bank=Mth.lerp(partial,e.bankO,e.bank);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,face,nose,bill,aft,wrist,upper,lower,sail,canvas,sheet,fin_r,fin_l,keel;
        Model(ModelPart root) {
            super(root,net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
            body=root.getChild("body");
            face=body.getChild("face");
            nose=face.getChild("nose");
            bill=nose.getChild("bill");
            aft=body.getChild("aft");
            wrist=aft.getChild("wrist");
            upper=wrist.getChild("upper");
            lower=wrist.getChild("lower");
            sail=body.getChild("sail");
            canvas=body.getChild("canvas");
            sheet=aft.getChild("sheet");
            fin_r=body.getChild("fin_r");
            fin_l=body.getChild("fin_l");
            keel=aft.getChild("keel");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2.5F,-4,-10,5,8,15,0,0,15,0);
            var face=box(body,"face",28,23,-2,-3.42F,-6.33F,4,6,7,0,0,0,-8.67F);
            var nose=box(face,"nose",16,37,-1.5F,-1.38F,-3.75F,3,3,4,0,0,-0.64F,-5.63F);
            box(nose,"bill",0,23,-0.5F,-0.58F,-12.75F,1,1,13,0.062F,0,-0.63F,-2.95F);
            var aft=box(body,"aft",66,0,-2,-3,-1.65F,4,6,10,0,0,0,4.65F);
            var wrist=box(aft,"wrist",90,23,-1,-1.58F,-0.76F,2,3,8,0.104F,0,0,7.41F);
            box(wrist,"upper",0,51,0,-4,0,0,4,10,0,0,0,5.96F);
            box(wrist,"lower",20,51,0,0,0,0,4,10,0,0,0,5.96F);
            box(body,"sail",40,0,0,-11.25F,-3.05F,0,12,6,0,0,-3.19F,-5.3F);
            box(body,"canvas",52,0,0,-9.09F,-3.32F,0,10,7,0,0,-3.19F,0.97F);
            box(aft,"sheet",94,0,0,-7,-2.95F,0,8,7,0,0,-2.45F,2.95F);
            box(body,"fin_r",110,23,0.06F,-1.19F,-0.7F,0,2,8,0,2.22F,0.51F,-7.24F);
            box(body,"fin_l",0,37,-0.06F,-1.19F,-0.7F,0,2,8,0,-2.22F,0.51F,-7.24F);
            box(aft,"keel",30,37,0,-1.17F,-0.98F,0,2,5,0,0,2.44F,5.13F);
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
            float speed=Math.min(1,s.walkAnimationSpeed*1.7F);
            float spread=s.fan;
            float rhythm=.27F*t;
            float beat=Mth.sin(rhythm);
            float power=1-.47F*spread;
            float roll=23*s.bank+2*Mth.sin(t*.096F);
            angle(body,1.3F*beat,-4*s.bank,roll);
            angle(face,-3,-2*beat,0);
            angle(nose,-2,0,0);
            angle(bill,3,0,0);
            angle(aft,0,8*beat*power-7*s.bank,0);
            angle(wrist,0,14*Mth.sin(rhythm-1.1F)*power-9*s.bank,0);
            float fork=21*Mth.sin(rhythm-2.14F)*power;
            angle(upper,-44,fork,0);
            angle(lower,45,fork,0);
            // All three roots stay inside the spine. The trailing panel turns at the same seam as the rear body.
            sail.yScale=canvas.yScale=sheet.yScale=.12F+.88F*spread;
            angle(fin_r,6+17*spread,8+23*spread-12*s.bank,3+9*spread);
            angle(fin_l,6+17*spread,-8-23*spread-12*s.bank,-3-9*spread);
            angle(keel,47,0,0);
        }
    }
}
