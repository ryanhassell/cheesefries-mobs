package org.realisticworldgen.client;

import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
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
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Items;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Crane;

public final class CraneRenderer extends MobRenderer<Crane,CraneRenderer.State,CraneRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"red_crowned_crane");
    private static final Identifier STANDARD=ID.withPath("textures/entity/red_crowned_crane.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    private final ItemModelResolver items;
    public static final class State extends LivingEntityRenderState {
        public float phase,spread,bow,lift,dip;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public CraneRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.38F);
        items=context.getItemModelResolver();
        addLayer(new HeldMeat.Layer<>(this,m->new ModelPart[]{m.body,m.base,m.neck,m.head,m.bill},Model.TUFT));
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Crane e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.spread=Mth.lerp(partial,e.spreadO,e.spread);
        s.bow=Mth.lerp(partial,e.bowO,e.bow);
        s.lift=Mth.lerp(partial,e.liftO,e.lift);
        s.dip=Mth.lerp(partial,e.dipO,e.dip);
        ItemStackRenderState tuft=null;
        if(e.holdsGrass()&&s.grounded&&s.spread==0) {
            tuft=new ItemStackRenderState();
            items.updateForLiving(tuft,Items.SHORT_GRASS.getDefaultInstance(),ItemDisplayContext.NONE,e);
        }
        ((FabricRenderState)s).setData(HeldMeat.KEY,tuft);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        // Nearly flat against the sod at full reach, broadside as the bill rises.
        static final HeldMeat.Mouth TUFT=new HeldMeat.Mouth(0,0,-6.05F,.30F,pose->{
            pose.rotateDegrees(Axis.ZP,180);
            pose.rotateDegrees(Axis.XP,-21);
            pose.rotateDegrees(Axis.YP,11);
        });
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,base,neck,head,bill,tail,wing_r,wing_l,tip_r,tip_l,leg_r,leg_l,foot_r,foot_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            base=body.getChild("base");
            neck=base.getChild("neck");
            head=neck.getChild("head");
            bill=head.getChild("bill");
            tail=body.getChild("tail");
            wing_r=body.getChild("wing_r");
            wing_l=body.getChild("wing_l");
            tip_r=wing_r.getChild("tip_r");
            tip_l=wing_l.getChild("tip_l");
            leg_r=body.getChild("leg_r");
            leg_l=body.getChild("leg_l");
            foot_r=leg_r.getChild("foot_r");
            foot_l=leg_l.getChild("foot_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3,-3.5F,-5.5F,6,7,12,0,0,11,0);
            var base=box(body,"base",0,36,-1.5F,-4.55F,-1.59F,3,6,3,0,0,-1,-3.7F);
            var neck=box(base,"neck",12,36,-1,-6.01F,-1.05F,2,7,2,0,0,-3.5F,0.04F);
            var head=box(neck,"head",40,36,-1.5F,-1.9F,-3.15F,3,3,5,0,0,-4.9F,0);
            box(head,"bill",0,45,-0.5F,-0.5F,-6.37F,1,1,7,0.17F,0,-0.13F,-2.55F);
            box(body,"tail",20,36,-2,-0.9F,-0.82F,4,2,6,0,0,0,5.3F);
            var wing_r=box(body,"wing_r",36,0,-0.39F,-0.14F,-0.94F,2,6,11,0,2.52F,-2.3F,-3.67F);
            var wing_l=box(body,"wing_l",0,19,-1.61F,-0.14F,-0.94F,2,6,11,0,-2.52F,-2.3F,-3.67F);
            box(wing_r,"tip_r",26,19,0.09F,-0.83F,-2.86F,1,10,6,0,0.92F,3.68F,5.37F);
            box(wing_l,"tip_l",40,19,-1.09F,-0.83F,-2.86F,1,10,6,0,-0.92F,3.68F,5.37F);
            var leg_r=box(body,"leg_r",54,19,-0.5F,-1.31F,-0.5F,1,12,1,0.09F,1.59F,1.62F,1.55F);
            var leg_l=box(body,"leg_l",58,19,-0.5F,-1.31F,-0.5F,1,12,1,0.09F,-1.59F,1.62F,1.55F);
            box(leg_r,"foot_r",16,45,-1.03F,-0.32F,-2.97F,2,1,4,0,0,10.26F,0);
            box(leg_l,"foot_l",28,45,-0.97F,-0.32F,-2.97F,2,1,4,0,0,10.26F,0);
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
            float fly=s.spread,bow=s.bow*(1-fly),leap=s.lift*(1-fly);
            float stride=Mth.sin(s.walkAnimationPos*.54F)*speed*(1-fly)*(1-leap)*(1-bow);
            float breathe=Mth.sin(.083F*t);
            float look=Math.clamp(s.yRot,-37,37)*(1-bow)*(1-fly);
            float pitch=20-17*fly-33*bow+6*leap-15*bow*s.dip;
            angle(body,pitch,0,1.28F*stride);
            angle(base,-47-57*fly-21*bow+8*leap,0,0);
            angle(neck,34-15*fly-47*bow+.92F*breathe,look*.61F,0);
            angle(head,-12+97*fly+60*bow-.37F*s.xRot*(1-bow)*(1-fly),look*.39F,0);
            angle(bill,-4,0,0);
            angle(tail,-6-11*bow+4*breathe,0,0);
            float open=fly+leap;
            float stroke=4+fly*(90+60*Mth.sin(.35F*t))+leap*(98+33*Mth.sin(.42F*s.ageInTicks))+19*bow;
            float lag=open*(-6+29*Mth.sin(.35F*t-.91F));
            angle(wing_r,-3-2*open,0,stroke);
            angle(wing_l,-3-2*open,0,-stroke);
            angle(tip_r,-78+77*open,0,lag);
            angle(tip_l,-78+77*open,0,-lag);
            angle(leg_r,-pitch+19*stride-90*fly-12*leap,0,0);
            angle(leg_l,-pitch-19*stride-90*fly+19*leap,0,0);
            angle(foot_r,-16*stride-87*fly-44*leap,-16+11*fly,0);
            angle(foot_l,16*stride-87*fly-38*leap,16-11*fly,0);
            if(s.grounded&&fly<.12F)contact.settle(body);
        }
    }
}
