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
import org.realisticworldgen.fabric.fauna.Albatross;

public final class AlbatrossRenderer extends MobRenderer<Albatross,AlbatrossRenderer.State,AlbatrossRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"wandering_albatross");
    private static final Identifier STANDARD=ID.withPath("textures/entity/wandering_albatross.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,spread,flap,bank,paddle;
        public boolean grounded;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public AlbatrossRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.38F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Albatross e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.spread=Mth.lerp(partial,e.spreadO,e.spread);
        s.flap=Mth.lerp(partial,e.flapO,e.flap);
        s.bank=Mth.lerp(partial,e.bankO,e.bank);
        s.paddle=Mth.lerp(partial,e.paddleO,e.paddle);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,neck,head,bill,hook,tail,wing_r,tip_r,wing_l,tip_l,foot_r,foot_l;
        Model(ModelPart root) {
            super(root,net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
            body=root.getChild("body");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            bill=head.getChild("bill");
            hook=bill.getChild("hook");
            tail=body.getChild("tail");
            wing_r=body.getChild("wing_r");
            tip_r=wing_r.getChild("tip_r");
            wing_l=body.getChild("wing_l");
            tip_l=wing_l.getChild("tip_l");
            foot_r=body.getChild("foot_r");
            foot_l=body.getChild("foot_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3.5F,-3,-6.5F,7,6,13,0,0,12,0);
            var neck=box(body,"neck",62,0,-2,-3,-5.2F,4,5,6,0,0,0,-4.8F);
            var head=box(neck,"head",40,0,-2.5F,-3.1F,-4.58F,5,5,6,0,0,-0.6F,-3.62F);
            var bill=box(head,"bill",36,19,-1,-0.9F,-7,2,2,7,0,0,0,-3.08F);
            box(bill,"hook",96,28,-1,-0.9F,-1.1F,2,2,2,0.108F,0,0.6F,-6.4F);
            box(body,"tail",40,28,-3,0.2F,-0.4F,6,0,6,0,0,-0.2F,5);
            var wing_r=box(body,"wing_r",82,0,-0.44F,-1.01F,-2.83F,11,2,7,0,2,-1.04F,-2.2F);
            box(wing_r,"tip_r",54,19,-0.67F,0,-2.55F,14,0,6,0,9.77F,0,0);
            var wing_l=box(body,"wing_l",0,19,-10.56F,-1.01F,-2.83F,11,2,7,0,-2,-1.04F,-2.2F);
            box(wing_l,"tip_l",0,28,-13.33F,0,-2.55F,14,0,6,0,-9.77F,0,0);
            box(body,"foot_r",64,28,-1.3F,0,-0.72F,3,0,5,0,1.92F,1.19F,4.4F);
            box(body,"foot_l",80,28,-1.7F,0,-0.72F,3,0,5,0,-1.92F,1.19F,4.4F);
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
            float fly=s.spread;
            float rest=1-fly;
            float beat=.41F*t;
            float power=s.flap*fly;
            float lift=Mth.sin(beat);
            float hand=Mth.sin(beat-1.12F);
            float roll=fly*(s.bank*19+4*Mth.sin(.048F*t));
            float breathe=Mth.sin(.092F*t);
            // The feet push in opposition. Hold the breast low and recover the long
            // primaries above the water until there is room for a full downstroke.
            float run=s.paddle*fly;
            float kick=Mth.sin(.85F*t);
            // Level the folded wrist before extending it. Opening against the steep
            // resting shoulder would drive the primaries through the surface.
            float brace=Math.min(1,s.paddle*4);
            float shoulder=-65*rest*(1-brace);
            body.y+=(s.grounded?9:8)*rest+2.65F*run-2*rest*brace;
            angle(body,1+3*power*lift+1.6F*breathe*rest,0,roll);
            angle(neck,53-38*fly+2*breathe,0,0);
            angle(head,-56+44*fly+1.6F*breathe,12*Mth.sin(.044F*t),-roll*.7F);
            angle(bill,-5,0,0);
            angle(hook,-22,0,0);
            angle(tail,6-12*power*lift,3*s.bank,0);
            float arm=fly*(4+5*s.bank+2*breathe)+power*(11+44*lift);
            arm=Mth.lerp(run,arm,31+24*lift);
            float sweep=87*rest-fly;
            wing_r.x+=1.22F*rest;
            wing_l.x-=1.22F*rest;
            wing_r.z+=1.47F*rest;
            wing_l.z+=1.47F*rest;
            angle(wing_r,shoulder,-sweep,arm);
            angle(wing_l,shoulder,sweep,-arm+9*s.bank*fly);
            tip_r.x+=3*rest;
            tip_l.x-=3*rest;
            tip_r.y-=.93F*rest;
            tip_l.y-=.93F*rest;
            float fold=Mth.lerp(brace,176*rest-11*fly,176-187*Math.clamp((fly-.22F)/.78F,0,1));
            float flex=-7*fly+power*(29*hand-37*lift);
            flex=Mth.lerp(run,flex,6*hand-3);
            angle(tip_r,2*power,fold,flex);
            angle(tip_l,2*power,-fold,-flex+3*s.bank);
            angle(foot_r,Mth.lerp(run,3+rest*(52+18*breathe),55+31*kick),-6*fly,0);
            angle(foot_l,Mth.lerp(run,5+rest*(55-18*breathe),55-31*kick),6*fly,0);
        }
    }
}
