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
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.SpiderMonkey;

public final class SpiderMonkeyRenderer extends MobRenderer<SpiderMonkey,SpiderMonkeyRenderer.State,SpiderMonkeyRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"spider_monkey");
    private static final Identifier STANDARD=ID.withPath("textures/entity/spider_monkey.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,step,climb,hang;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public SpiderMonkeyRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.34F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(SpiderMonkey e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.hang=Mth.lerp(partial,e.hangO,e.hang);
        s.climb=Mth.lerp(partial,e.climbO,e.climb);
        s.step=Mth.lerp(partial,e.stepO,e.step);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle PACE=new Gait.Cycle(Gait.Pattern.WALK,.62F,6.5F);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,head,tail,curl,hook;
        final ModelPart[] limbs;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            tail=body.getChild("tail");
            curl=tail.getChild("curl");
            hook=curl.getChild("hook");
            limbs=new ModelPart[]{body.getChild("arm_r"),body.getChild("arm_l"),
                    body.getChild("leg_r"),body.getChild("leg_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2.5F,-4,-6,5,6,8,0,0,16,2);
            var head=box(body,"head",10,14,-2.5F,-3.75F,-5,5,5,5,0.12F,0,-2,-4.3F);
            box(head,"muzzle",14,26,-1.5F,0.03F,-3.2F,3,2,3,0,0,-0.45F,-3.4F);
            box(body,"arm_r",26,0,-0.7F,-1,-2.2F,2,11,3,0,2.4F,-2,-4.25F);
            box(body,"arm_l",36,0,-1.3F,-1,-2.2F,2,11,3,0,-2.4F,-2,-4.25F);
            box(body,"leg_r",46,0,-0.7F,-1,-1.5F,2,9,3,0,1.8F,0,0.15F);
            box(body,"leg_l",0,14,-1.3F,-1,-1.5F,2,9,3,0,-1.8F,0,0.15F);
            var tail=box(body,"tail",30,14,-1,-1.25F,0,2,2,7,0,0,-2,0.45F);
            var curl=box(tail,"curl",48,14,-1,-6.5F,-1.05F,2,7,2,0.11F,0,-0.4F,6.1F);
            box(curl,"hook",0,26,-1,-1.88F,-4,2,2,5,0,0,-4.92F,-0.05F);
            return LayerDefinition.create(mesh,64,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks;
            float hang=s.hang,climb=s.climb*(1-hang),free=(1-s.climb)*(1-hang);
            float walk=Gait.settle(s.walkAnimationSpeed)*free;
            float swing=Mth.sin(t*.101F+s.phase);
            head.yRot=Math.clamp(s.yRot,-19,19)*Mth.DEG_TO_RAD*(1-climb);
            head.xRot=.035F*swing+Math.clamp(s.xRot,-18,18)*Mth.DEG_TO_RAD*free+1.06F*climb-.56F*hang;
            body.xRot=-1.22F*climb+(.733F+.135F*swing)*hang;
            body.z+=climb*1.26F;
            tail.xRot=(.2F+.075F*swing)*free+1.56F*climb+(.751F-.135F*swing)*hang;
            tail.yRot=.22F*Mth.sin(t*.073F+s.phase)*free;
            curl.xRot=-.37F*free-.51F*climb-1.466F*hang;
            hook.xRot=.16F*free;
            // The contact patch at the bend stays fixed to the underside of the canopy.
            if(hang>0) {
                float pitch=body.xRot,base=pitch+tail.xRot,tip=base+curl.xRot;
                float y=-2*Mth.cos(pitch)-.45F*Mth.sin(pitch)-.4F*Mth.cos(base)-6.1F*Mth.sin(base)
                        -4.92F*Mth.cos(tip)+.05F*Mth.sin(tip)-1.88F*Mth.cos(tip);
                float z=-2*Mth.sin(pitch)+.45F*Mth.cos(pitch)-.4F*Mth.sin(base)+6.1F*Mth.cos(base)
                        -6.8F*Mth.sin(tip)-.05F*Mth.cos(tip);
                body.y+=hang*(24-1.38F*16-body.y-y);
                body.z+=hang*(.7F-body.z-z);
            }
            for(int i=0;i<4;i++) {
                boolean arm=i<2;
                float sign=(i==0||i==3)?1:-1;
                var limb=limbs[i];
                Gait.path(step,PACE.phase(s.walkAnimationPos,i,4),PACE.duty(),PACE.reach(),0,1.6F);
                float reach=arm?10:8;
                float rest=i==0?-.15708F:i==2?.36652F:0;
                float pitch=rest*(free-walk)+step.back*walk/reach;
                float edge=arm?(pitch>0?2.2F:.8F):1.5F;
                limb.y+=reach*(1-Mth.cos(pitch))-edge*Math.abs(Mth.sin(pitch))-step.clearance*walk;
                float stride=sign*Mth.sin(s.step);
                float grab=arm?-.54F+.48F*stride:.38F+.39F*stride;
                float dangle=(arm?-.93F:-.77F)+sign*(.22F+.13F*swing);
                limb.xRot=pitch+climb*grab+hang*dangle;
                limb.zRot=(i%2==0?-1:1)*(.24F*hang+.11F*climb);
            }
        }
    }
}
