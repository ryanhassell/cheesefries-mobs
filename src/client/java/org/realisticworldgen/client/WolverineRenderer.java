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
import org.realisticworldgen.fabric.fauna.Wolverine;
import org.realisticworldgen.fabric.fauna.RareCoat;

public final class WolverineRenderer extends MobRenderer<Wolverine,WolverineRenderer.State,WolverineRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"wolverine");
    private static final Identifier STANDARD=ID.withPath("textures/entity/wolverine.png");
    private static final Identifier BLOND=ID.withPath("textures/entity/wolverine_blond.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public boolean blond;
        public float phase;
        public Wolverine.Activity activity=Wolverine.Activity.WANDER;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public WolverineRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.45F);
        addLayer(new HeldMeat.Layer<>(this,Model::mouth,new HeldMeat.Mouth(0,1.9F,-4,.93F)));
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.blond?BLOND:STANDARD;}
    @Override public void extractRenderState(Wolverine e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.blond=RareCoat.present(e.getUUID());
        s.activity=e.activity();
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
        HeldMeat.extract(e,s);
    }
    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle PACE=new Gait.Cycle(Gait.Pattern.WALK,.65F,8.8F);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,chest,head,muzzle,earR,earL,tail,tip;
        final ModelPart[] legs;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");chest=body.getChild("chest");
            head=chest.getChild("head");muzzle=head.getChild("muzzle");
            earR=head.getChild("ear_r");earL=head.getChild("ear_l");
            tail=body.getChild("tail");tip=tail.getChild("tip");
            legs=new ModelPart[]{body.getChild("arm_r"),body.getChild("arm_l"),
                    body.getChild("leg_r"),body.getChild("leg_l")};
        }
        ModelPart[] mouth() {return new ModelPart[]{body,chest,head,muzzle};}
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-4.5F,-5,-3,9,9,13,0,0,15.5F,0);
            var chest=box(body,"chest",44,0,-5,-5.2F,-8,10,10,9,0,0,-.5F,-1);
            var head=box(chest,"head",82,0,-4,-3.7F,-5.6F,8,7,7,.12F,0,.4F,-6.4F);
            box(head,"muzzle",0,35,-2.5F,-2,-4.5F,5,4,5,0,0,1,-4.1F);
            box(head,"ear_r",20,35,-.8F,-1.7F,-1,2,2,2,0,3.4F,-3.3F,-2.4F);
            box(head,"ear_l",28,35,-1.2F,-1.7F,-1,2,2,2,0,-3.4F,-3.3F,-2.4F);
            box(body,"arm_r",0,22,-2,-2,-3,4,8,5,0,2.7F,2.5F,-5);
            box(body,"arm_l",18,22,-2,-2,-3,4,8,5,0,-2.7F,2.5F,-5);
            box(body,"leg_r",36,22,-2,-2,-3.1F,4,8,5,0,2.7F,2.5F,6.6F);
            box(body,"leg_l",54,22,-2,-2,-3.1F,4,8,5,0,-2.7F,2.5F,6.6F);
            var tail=box(body,"tail",72,22,-2.5F,-2.5F,-1,5,5,7,0,0,-.9F,8.5F);
            box(tail,"tip",96,22,-2,-2,-1,4,4,6,0,0,0,4.5F);
            return LayerDefinition.create(mesh,128,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,breath=Mth.sin(t*.119F+s.phase);
            boolean track=s.activity==Wolverine.Activity.TRACK;
            boolean lift=s.activity==Wolverine.Activity.LIFT;
            boolean carry=s.activity==Wolverine.Activity.CARRY;
            boolean tear=s.activity==Wolverine.Activity.TEAR;
            float pull=tear?.5F+.5F*Mth.cos(t*.63F):0;
            float gait=s.walkAnimationPos,walk=Gait.settle(s.walkAnimationSpeed);
            float roll=walk*.045F*Gait.roll(PACE,gait,4);
            body.zRot=roll;
            chest.xRot=.105F+.021F*breath+(lift?.12F:track?.065F:0)+.085F*pull;
            head.xRot=switch(s.activity) {
                case TRACK -> .12F+.046F*Mth.sin(t*.68F);
                case LIFT -> .21F;
                case CARRY -> -.17F;
                case TEAR -> -.09F+.34F*pull;
                case WANDER -> .017F+Math.clamp(s.xRot,-28,8)*Mth.DEG_TO_RAD;
            };
            head.yRot=track?.29F*Mth.sin(t*.24F+s.phase):tear?.12F*Mth.sin(t*.63F)
                    :Math.clamp(s.yRot,-25,25)*Mth.DEG_TO_RAD;
            head.z+=.56F*pull;
            muzzle.xRot=.13F*pull;
            earR.zRot=.11F+.18F*Math.max(0,Mth.sin(t*.18F+s.phase));
            earL.zRot=-.125F-.14F*Math.max(0,Mth.cos(t*.13F+s.phase));
            tail.xRot=-.89F+.46F*walk+.05F*breath+(carry?.18F:0);
            tip.xRot=.245F-.1F*walk+.07F*Mth.sin(.12F*t+s.phase-.6F);
            tail.yRot=.17F*breath;
            tip.yRot=.2F*Mth.sin(t*.119F+s.phase-.65F);
            for(int i=0;i<4;i++) {
                var leg=legs[i];
                Gait.path(step,PACE.phase(gait,i,4),PACE.duty(),PACE.reach(),0,1.65F);
                float pitch=.12F*walk*step.back;
                leg.xRot=pitch;
                leg.z+=walk*step.back-6*Mth.sin(pitch);
                leg.zRot=-roll;
                leg.y+=6*(1-Mth.cos(pitch))-walk*step.clearance-roll*leg.x
                        -Math.abs(Mth.sin(pitch))*(pitch>0?(i<2?3:3.1F):2);
                if(tear&&i<2)leg.z-=.62F*pull;
            }
        }
    }
}
