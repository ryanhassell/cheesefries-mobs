package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.RareCoat;
import org.realisticworldgen.fabric.fauna.Stoat;

public final class StoatRenderer extends MobRenderer<Stoat,StoatRenderer.State,StoatRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"stoat");
    private static final Identifier WHITE=ID.withPath("textures/entity/stoat.png");
    private static final Identifier BROWN=ID.withPath("textures/entity/stoat_brown.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        final CompanionMotion companion=new CompanionMotion();
        boolean brown;
        float alert,pounce;
        Stoat.Activity activity=Stoat.Activity.FORAGE;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public StoatRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.24F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State s) {return s.brown?BROWN:WHITE;}
    @Override public boolean shouldRender(Stoat entity,net.minecraft.client.renderer.culling.Frustum frustum,
                                          double x,double y,double z,float partial) {
        return !CompanionMotion.hidden(entity)&&super.shouldRender(entity,frustum,x,y,z,partial);
    }
    @Override protected float getShadowRadius(State state) {
        return state.companion.carried?0:super.getShadowRadius(state);
    }
    @Override public void extractRenderState(Stoat e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.companion.readSeat(e,s,partial);
        s.brown=RareCoat.present(e);
        s.activity=e.activity();
        s.alert=e.alert(partial);
        s.pounce=Math.clamp(1.5F-(float)e.getDeltaMovement().y*4F,0F,3F);
        if(s.companion.carried) {
            s.scale*=.81F;
            s.companion.rest=.26F;
            s.activity=Stoat.Activity.FORAGE;
            s.alert=s.pounce=0;
        }
    }

    static final class Model extends GlacierCritterModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        Model(ModelPart root) {super(root);}
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=mesh.getRoot().addOrReplaceChild("body",box(0,0,-2,-2,-5,4,4,11),PartPose.offset(0,20.75F,0));
            body.addOrReplaceChild("head",box(0,15,-2.5F,-2.5F,-4.55F,5,4,5)
                    .texOffs(48,15).addBox(-1.5F,-.8F,-5.8F,3,2,2)
                    .texOffs(58,15).addBox(-2.22F,-3.55F,-1.95F,1,2,1)
                    .texOffs(0,24).addBox(1.22F,-3.55F,-1.95F,1,2,1),PartPose.offset(0,-.4F,-3.45F));
            limb(body,"leg_fr",36,15,1.3F,.9F,-2.48F,-.5F,-.65F,-1,1,3,2);
            limb(body,"leg_fl",42,15,-1.3F,.9F,-2.48F,-.5F,-.65F,-1,1,3,2);
            limb(body,"leg_br",20,15,1.18F,.9F,4.12F,-1,-.65F,-1,2,3,2);
            limb(body,"leg_bl",28,15,-1.18F,.9F,4.12F,-1,-.65F,-1,2,3,2);
            body.addOrReplaceChild("tail",box(30,0,-1,-1,-.45F,2,2,8),
                    PartPose.offsetAndRotation(0,.1F,4.45F,-9*DEG,0,0));
            return LayerDefinition.create(mesh,64,32);
        }
        private static final Step[] WALK={
            new Step(-19,13,10,-15, 0,0,0,.18F, 0,-1,-7),
            new Step(-8,19,16,-20, 0,.1F,.06F,0, .05F,-2,-9),
            new Step(2,5,4,-9, 0,.55F,.43F,0, .12F,-2,-4),
            new Step(11,-8,-8,1, 0,.4F,.25F,0, .04F,-1,1),
            new Step(18,-19,-16,11, .05F,0,0,0, 0,1,7),
            new Step(7,-9,-20,16, .43F,0,0,.08F, .05F,2,9),
            new Step(-6,1,-9,3, .58F,0,0,.49F, .12F,2,4),
            new Step(-16,10,1,-9, .3F,0,0,.38F, .04F,1,-1)
        };
        private static final float[] SNIFF={1,2,4,16,10,19,14,4,1,1,0,0};
        private static final float[] SCAN={0,-5,-17,-18,-8,4,20,15,3,0};
        private static final float[] SPRING={-8,-3,4,11,-8};
        private static final float[] REACH={20,-14,-31,-22,20};
        private static final float[] PUSH={21,39,32,-3,21};

        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            boolean stalk=s.activity==Stoat.Activity.STALK;
            float a=s.alert;
            head.yRot=DEG*Math.clamp(s.yRot,-24F,24F);
            head.xRot=DEG*Math.clamp(s.xRot,-18F,15F);
            if(s.activity==Stoat.Activity.POUNCE) {
                body.xRot=DEG*key(s.pounce,SPRING);
                fr.xRot=fl.xRot=DEG*key(s.pounce,REACH);
                br.xRot=bl.xRot=DEG*key(s.pounce,PUSH);
                tail.xRot=22*DEG;
                return;
            }
            float weight=Math.clamp(s.walkAnimationSpeed*2.1F,0F,1F)*(1-a);
            walk(WALK,s.walkAnimationPos*.94F,weight*(stalk?.66F:1F));
            if(stalk) {
                body.y+=.38F;
                head.xRot+=6*DEG;
                tail.xRot=3*DEG;
                fr.y-=.32F;fl.y-=.32F;br.y-=.34F;bl.y-=.34F;
            } else if(s.activity==Stoat.Activity.FORAGE) {
                head.xRot+=DEG*(1-weight)*key(s.ageInTicks*.24F,SNIFF);
            }
            if(weight>0||stalk) plantPaws();
            body.xRot-=20*DEG*a;
            body.y-=1.33F*a;
            fr.xRot+=38*DEG*a;fl.xRot+=31*DEG*a;
            br.xRot+=19*DEG*a;bl.xRot+=19*DEG*a;
            head.xRot+=11*DEG*a;
            head.yRot+=DEG*a*key(s.ageInTicks*.12F,SCAN);
            tail.xRot+=DEG*(15*a+11*weight);
            var pet=s.companion;
            float meal=pet.meal(),rest=pet.rest*(1-meal),hold=meal+rest;
            if(hold<=0)return;
            // Chin on extended paws while waiting. Spring up to take a bite, dip twice and peek sideways.
            float dip=meal*(pet.beat(.31F,.10F)+pet.beat(.52F,.12F));
            float peek=meal*pet.beat(.78F,.16F);
            float breath=Mth.sin(s.ageInTicks*.12F);
            body.xRot=body.xRot*(1-hold)-.54F*meal+.026F*rest*breath;
            head.xRot=head.xRot*(1-hold)+.31F*meal+.24F*dip-.14F*peek+.06F*rest;
            head.yRot=head.yRot*(1-hold)+.34F*peek+.14F*rest;
            head.zRot=.29F*peek+.09F*rest;
            head.y+=.74F*rest;
            fr.xRot=fr.xRot*(1-hold)-.81F*meal-1.35F*rest+.15F*dip;
            fl.xRot=fl.xRot*(1-hold)-.71F*meal-1.35F*rest-.22F*peek;
            br.xRot=br.xRot*(1-hold)+.47F*meal+1.42F*rest;
            bl.xRot=bl.xRot*(1-hold)+.47F*meal+1.42F*rest;
            tail.xRot=tail.xRot*(1-hold)+.51F*meal-.055F*rest;
            tail.yRot=tail.yRot*(1-hold)+1.30F*rest+.35F*meal-.51F*peek;
            contact.settle(body);
        }
    }
}
