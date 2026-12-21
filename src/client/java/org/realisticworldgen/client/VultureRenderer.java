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
import org.realisticworldgen.fabric.fauna.Vulture;

public final class VultureRenderer extends MobRenderer<Vulture,VultureRenderer.State,VultureRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"bearded_vulture");
    private static final Identifier STANDARD=ID.withPath("textures/entity/bearded_vulture.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    private static final Identifier SPECIAL=ID.withPath("textures/entity/bearded_vulture_ochre.png");
    public static final class State extends LivingEntityRenderState {
        public float phase,spread,lift,release,bath,peck;
        public boolean grounded,special;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public VultureRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.38F);
        addLayer(new HeldMeat.Layer<>(this,m->new ModelPart[]{m.body,m.leg_r,m.foot_r},
                new HeldMeat.Mouth(-1.98F,1.18F,-1.49F,1.27F,HeldMeat::otterTurn)));
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.special?SPECIAL:STANDARD;}
    @Override public void extractRenderState(Vulture e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.spread=Mth.lerp(partial,e.spreadO,e.spread);
        s.lift=Mth.lerp(partial,e.liftO,e.lift);
        s.release=Mth.lerp(partial,e.releaseO,e.release);
        s.bath=Mth.lerp(partial,e.bathO,e.bath);
        s.peck=Mth.lerp(partial,e.peckO,e.peck);
        s.special=e.stained();
        HeldMeat.extract(e,s);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,neck,head,beak,hook,beard,tail,wing_r,wing_l,tip_r,tip_l,leg_r,leg_l,foot_r,foot_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            beak=head.getChild("beak");
            hook=beak.getChild("hook");
            beard=head.getChild("beard");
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
            var body=box(mesh.getRoot(),"body",0,0,-4,-4,-7,8,8,14,0,0,15,0);
            var neck=box(body,"neck",32,22,-3,-6.52F,-0.65F,6,9,6,0,0,-1.1F,-4.82F);
            var head=box(neck,"head",90,22,-2.5F,-3.47F,-4.42F,5,5,6,0,0,-4.9F,-0.01F);
            var beak=box(head,"beak",44,43,-1.5F,-1,-3.65F,3,2,4,0,0,-0.58F,-3.54F);
            box(beak,"hook",66,43,-1,-0.79F,-1.8F,2,2,2,0.098F,0,-0.04F,-3.09F);
            box(head,"beard",58,43,-1,-0.61F,-0.87F,2,4,2,0.228F,0,0.35F,-4.42F);
            box(body,"tail",56,22,-3,-0.64F,-0.73F,6,2,11,0,0,0,5.84F);
            var wing_r=box(body,"wing_r",80,0,-0.37F,-1.03F,-2.12F,2,7,14,0,3.65F,-2.65F,-4.43F);
            var wing_l=box(body,"wing_l",0,22,-1.63F,-1.03F,-2.12F,2,7,14,0,-3.65F,-2.65F,-4.43F);
            box(wing_r,"tip_r",44,0,0.06F,-0.74F,-3.18F,1,14,8,0,0.13F,4.19F,-0.34F);
            box(wing_l,"tip_l",62,0,-1.06F,-0.74F,-3.18F,1,14,8,0,-0.13F,4.19F,-0.34F);
            var leg_r=box(body,"leg_r",112,22,-1.5F,-0.75F,-1.5F,3,6,3,0,1.98F,2.35F,1.03F);
            var leg_l=box(body,"leg_l",0,43,-1.5F,-0.75F,-1.5F,3,6,3,0,-1.98F,2.35F,1.03F);
            box(leg_r,"foot_r",12,43,-1.5F,-0.577F,-3.49F,3,2,5,0.112F,0,4.88F,0);
            box(leg_l,"foot_l",28,43,-1.5F,-0.577F,-3.49F,3,2,5,0.112F,0,4.88F,0);
            return LayerDefinition.create(mesh,128,64);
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
            float fly=Math.max(s.spread,s.lift),open=s.release;
            float bath=s.grounded?s.bath*(1-Math.min(1,fly*5)):0;
            float stride=Mth.sin(.68F*s.walkAnimationPos)*speed*(1-fly)*(1-bath);
            float breath=Mth.sin(.074F*t);
            float pitch=23-22*fly+8*open;
            float look=Math.clamp(s.yRot,-38,38)*(1-fly)*(1-bath);
            angle(body,pitch,0,1.7F*stride);
            angle(neck,-38-40*fly+4*open+.73F*breath,look*.39F,0);
            angle(head,6+54*fly-29*open-.52F*s.xRot*(1-fly)*(1-bath),look*.61F,0);
            angle(beard,-21-11*fly+3*Mth.sin(.22F*t),0,0);
            angle(tail,-4+3*breath-7*open,5*Mth.sin(.11F*t)*fly,0);
            float beat=.366F*t;
            float flap=1-Math.clamp(1.8F*Mth.sin(t*.089F)-.58F,0,1)*.96F;
            // Both escape and the return to a bone drop can touch down with the wings still open.
            // Brake on the downstroke and fold the long primaries before lowering the shoulders.
            boolean planted=s.grounded&&fly>0&&open==0;
            float wave=Mth.sin(beat);
            float stroke=5+fly*(98+flap*57*wave)*(1-open)+142*open;
            if(planted)stroke+=fly*Math.max(0,-flap*wave)*(24+32*(1-fly));
            float lag=-2+fly*(-6+flap*31*Mth.sin(beat-.92F))*(1-open)+13*open;
            angle(wing_r,-5-3*fly,0,stroke);
            angle(wing_l,-5-3*fly,0,-stroke);
            float fold=-91+85*(planted?fly*fly:fly);
            angle(tip_r,fold,6*(1-fly),lag);
            angle(tip_l,fold,-6*(1-fly),-lag);
            tip_r.x+=.84F*fly;
            tip_l.x-=.84F*fly;
            tip_r.y-=.79F*fly;
            tip_l.y-=.79F*fly;
            tip_r.z+=2.61F*fly;
            tip_l.z+=2.61F*fly;
            // Counter the body pitch at the hips while the claws are on the rock.
            float hip=planted?-pitch:-23,trail=planted?0:fly;
            angle(leg_r,hip+24*stride-56*trail+86*open,0,0);
            angle(leg_l,hip-24*stride-56*trail+86*open,0,0);
            angle(foot_r,-21*stride-94*trail+41*open,-11+4*fly-6*open,0);
            angle(foot_l,21*stride-94*trail+41*open,11-4*fly+6*open,0);
            if(bath>0)scrub(bath,t);
            else if(s.grounded&&s.peck>0&&fly==0&&open==0&&speed<.05F)peck(s.peck,t);
            if(planted||s.grounded&&fly<.12F)contact.settle(body);
        }

        private void peck(float amount,float t) {
            float b=amount*amount*(3-2*amount);
            float bob=Mth.sin(.43F*t);
            // Lean from the hips, counter-rotating both legs so the claws stay planted.
            float standing=body.xRot;
            float lean=(16+4*bob)*Mth.DEG_TO_RAD*b;
            body.xRot+=lean;
            leg_r.xRot-=lean;
            leg_l.xRot-=lean;
            body.z+=leg_r.y*(Mth.sin(standing)-Mth.sin(body.xRot))+leg_r.z*(Mth.cos(standing)-Mth.cos(body.xRot));
            neck.xRot=Mth.lerp(b,neck.xRot,(102+15*bob)*Mth.DEG_TO_RAD-body.xRot);
            head.xRot=Mth.lerp(b,head.xRot,(51-19*bob)*Mth.DEG_TO_RAD);
            neck.yRot*=1-b;
            head.yRot*=1-b;
        }

        private void scrub(float amount,float t) {
            float b=amount*amount*(3-2*amount);
            float rock=Mth.sin(.32F*t),shake=Mth.sin(.98F*t);
            // Fold the legs under the bird and slide the breast forward over planted toes.
            float fold=(73+4*rock)*Mth.DEG_TO_RAD*b;
            float dip=28*Mth.DEG_TO_RAD*b;
            float standing=body.xRot;
            body.xRot+=dip;
            leg_r.xRot+=fold-dip;
            leg_l.xRot+=fold-dip;
            foot_r.xRot-=fold;
            foot_l.xRot-=fold;
            foot_r.yRot*=1-b;
            foot_l.yRot*=1-b;
            body.z+=leg_r.y*(Mth.sin(standing)-Mth.sin(body.xRot))
                    +leg_r.z*(Mth.cos(standing)-Mth.cos(body.xRot))-foot_r.y*Mth.sin(fold);
            neck.xRot+=(29+4*rock)*Mth.DEG_TO_RAD*b;
            neck.yRot+=.20F*rock*b;
            head.xRot+=(-40+4*rock)*Mth.DEG_TO_RAD*b;
            head.zRot+=.17F*shake*b;
            wing_r.zRot-=(.54F+.17F*shake)*b;
            wing_l.zRot+=(.54F-.17F*shake)*b;
            tip_r.zRot-=.15F*Mth.sin(.98F*t-.86F)*b;
            tip_l.zRot-=.15F*Mth.sin(.98F*t-.86F)*b;
            tail.xRot+=.18F*b;
            tail.yRot-=.14F*rock*b;
        }
    }
}
