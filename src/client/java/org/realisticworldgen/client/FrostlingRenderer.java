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
import org.realisticworldgen.fabric.fauna.Frostling;

public final class FrostlingRenderer extends MobRenderer<Frostling,FrostlingRenderer.State,FrostlingRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"frostling");
    private static final Identifier STANDARD=ID.withPath("textures/entity/frostling.png");
    private static final Identifier ROSE=ID.withPath("textures/entity/frostling_rose.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        boolean rose;
        float burrow;
        Frostling.Activity activity=Frostling.Activity.WANDER;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public FrostlingRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.28F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State s) {return s.rose?ROSE:STANDARD;}
    @Override public void extractRenderState(Frostling e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.rose=RareCoat.present(e.getUUID());
        s.activity=e.activity();
        s.burrow=e.burrow(partial);
    }

    static final class Model extends GlacierCritterModel<State> {
        Model(ModelPart root) {super(root);}
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=mesh.getRoot().addOrReplaceChild("body",box(0,0,-3.5F,-2.55F,-3.5F,7,5,8),PartPose.offset(0,20.75F,0));
            body.addOrReplaceChild("head",box(30,0,-3,-2.02F,-4.35F,6,4,5)
                    .texOffs(22,13).addBox(-1,-.47F,-5.75F,2,2,2)
                    .texOffs(46,13).addBox(-2.15F,-4.46F,-2.28F,1,3,1)
                    .texOffs(50,13).addBox(.65F,-4.46F,-2.28F,1,3,1),PartPose.offset(0,0,-1.9F));
            limb(body,"leg_fr",52,0,2.95F,1.61F,-2.48F,-1.15F,-.36F,-2.36F,3,2,3);
            limb(body,"leg_fl",0,13,-2.95F,1.61F,-2.48F,-1.85F,-.36F,-2.36F,3,2,3);
            limb(body,"leg_br",30,13,2.22F,1.67F,3.24F,-1,-.42F,-1,2,2,2);
            limb(body,"leg_bl",38,13,-2.22F,1.67F,3.24F,-1,-.42F,-1,2,2,2);
            limb(body,"tail",12,13,0,1.05F,3.35F,-.5F,-.5F,-.29F,1,1,4);
            return LayerDefinition.create(mesh,64,32);
        }
        private static final Step[] WADDLE={
            new Step(-13,9,10,-12, 0,.12F,.19F,0, .09F,2,8),
            new Step(-7,3,5,-5, 0,.45F,.32F,0, .21F,4,13),
            new Step(0,-9,-6,4, 0,.52F,.18F,0, .18F,3,9),
            new Step(6,-14,-10,8, .06F,.23F,0,.07F, .08F,1,2),
            new Step(9,-12,-12,11, .15F,0,0,.16F, .08F,-2,-7),
            new Step(3,-6,-5,5, .43F,0,0,.36F, .2F,-4,-12),
            new Step(-8,0,4,-7, .54F,0,0,.17F, .18F,-3,-9),
            new Step(-15,5,8,-11, .24F,.07F,.07F,0, .07F,-1,-3)
        };
        private static final float[] RAKE_R={-31,-19,4,16,11,3,-12,-25};
        private static final float[] RAKE_L={13,5,-11,-24,-32,-18,3,16};
        private static final float[] SCOOP_R={-.52F,-.46F,-.12F,.59F,.76F,.58F,.16F,-.25F};
        private static final float[] SCOOP_L={.71F,.6F,.18F,-.2F,-.49F,-.38F,-.09F,.62F};
        private static final float[] NOSE={6,10,13,9,6,9,12,8};
        private static final float[] IDLE={0,2,3,1,0,-2,-1,0};
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float hidden=s.burrow,visible=1-hidden;
            float amount=Math.clamp(s.walkAnimationSpeed*2.4F,0F,1F);
            head.yRot=DEG*visible*Math.clamp(s.yRot,-22F,22F);
            switch(s.activity) {
                case WANDER -> {
                    walk(WADDLE,s.walkAnimationPos*1.08F,amount*visible);
                    if(amount*visible>0) plantPaws();
                    head.xRot=DEG*visible*(Math.clamp(s.xRot,-14F,9F)+key(s.ageInTicks*.17F,IDLE));
                    tail.xRot=DEG*(5+key(s.ageInTicks*.21F,IDLE));
                }
                case DIG,BURROW -> {
                    float frame=s.ageInTicks*.72F;
                    head.xRot=DEG*visible*key(frame,NOSE);
                    fr.xRot=DEG*visible*key(frame,RAKE_R);
                    fl.xRot=DEG*visible*key(frame,RAKE_L);
                    fr.z+=visible*key(frame,SCOOP_R);
                    fl.z+=visible*key(frame,SCOOP_L);
                    br.xRot=8*DEG*visible;
                    bl.xRot=-8*DEG*visible;
                    tail.xRot=23*DEG*visible;
                }
                case EMERGE -> {
                    head.xRot=-14*DEG*visible;
                    fr.xRot=-19*DEG*visible;
                    fl.xRot=-15*DEG*visible;
                    tail.xRot=18*DEG*visible;
                }
            }
            body.y+=6.06F*hidden;
        }
    }
}
