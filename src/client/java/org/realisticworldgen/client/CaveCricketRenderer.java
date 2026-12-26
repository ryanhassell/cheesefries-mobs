package org.realisticworldgen.client;

import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.CaveCricket;
import org.realisticworldgen.fabric.fauna.CaveCricketContent;
import org.realisticworldgen.fabric.fauna.RareCoat;

public final class CaveCricketRenderer extends MobRenderer<CaveCricket,CaveCricketRenderer.State,CaveCricketRenderer.Model> {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, "cave_cricket");
    private static final Identifier SKIN = ID.withPath("textures/entity/cave_cricket.png");
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(ID, "main");

    static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER, Model::layer);
        EntityRenderers.register(ENTITY_RENDERER, CaveCricketContent.TYPE, CaveCricketRenderer::new);
    }

    private CaveCricketRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(LAYER)), .12F);
    }

    static final class State extends LivingEntityRenderState {
        boolean mahogany;
        float leap;
    }

    @Override public State createRenderState() { return new State(); }
    @Override public Identifier getTextureLocation(State s) { return SKIN; }
    @Override protected int getModelTint(State s) { return s.mahogany ? 0xFF9E797F : 0xFFFFFFFF; }
    @Override public void extractRenderState(CaveCricket e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.mahogany = RareCoat.present(e.getUUID());
        s.leap = e.onGround() || e.isInWater() ? 0 : Math.clamp(.68F + (float)e.getDeltaMovement().y, .22F, 1F);
    }

    static final class Model extends EntityModel<State> {
        private static final float DEG = Mth.DEG_TO_RAD;
        private final ModelPart body, head, left, right, fl, fr, ml, mr, tl, tr, sl, sr;

        Model(ModelPart root) {
            super(root);
            body = root.getChild("body");
            head = body.getChild("head");
            left = head.getChild("feel_l");
            right = head.getChild("feel_r");
            fl = body.getChild("front_l");
            fr = body.getChild("front_r");
            ml = body.getChild("middle_l");
            mr = body.getChild("middle_r");
            tl = body.getChild("thigh_l");
            tr = body.getChild("thigh_r");
            sl = tl.getChild("shin_l");
            sr = tr.getChild("shin_r");
        }

        static LayerDefinition layer() {
            var mesh = new MeshDefinition();
            // The source model uses 32 texels per block. Scale below the pivot, 2 model units off the floor.
            var body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create()
                    .texOffs(0,0).addBox(-2.5F,-2.8F,-3.5F,5,5,6)
                    .texOffs(22,0).addBox(-2,-2,1.75F,4,4,4), PartPose.offset(0,22,0).withScale(.5F));
            var head = body.addOrReplaceChild("head", CubeListBuilder.create()
                    .texOffs(38,0).addBox(-2,-1.55F,-3.2F,4,4,4), PartPose.offset(0,0,-2.8F));
            for (int side : new int[]{-1,1}) {
                String suffix = side < 0 ? "_l" : "_r";
                head.addOrReplaceChild("feel" + suffix, CubeListBuilder.create()
                        .texOffs(side < 0 ? 40 : 0, side < 0 ? 11 : 19).addBox(-.5F,-.5F,-5.55F,1,1,6),
                        PartPose.offsetAndRotation(side * 1.2F,-.7F,-2.9F,-22*DEG,-side*22*DEG,0));
                body.addOrReplaceChild("front" + suffix, CubeListBuilder.create()
                        .texOffs(side < 0 ? 14 : 18,19).addBox(-.5F,-.33F,-.5F,1,4,1),
                        PartPose.offsetAndRotation(side * 2.1F,.9F,-2.55F,-28*DEG,0,-side*35*DEG));
                body.addOrReplaceChild("middle" + suffix, CubeListBuilder.create()
                        .texOffs(side < 0 ? 22 : 26,19).addBox(-.5F,-.15F,-.5F,1,4,1),
                        PartPose.offsetAndRotation(side * 2.15F,.75F,-.7F,6*DEG,0,-side*42*DEG));
                var thigh = body.addOrReplaceChild("thigh" + suffix, CubeListBuilder.create()
                        .texOffs(side < 0 ? 0 : 16,11).addBox(-1,-1,-.35F,2,2,6),
                        PartPose.offsetAndRotation(side * 2.9F,.8F,.55F,42*DEG,0,0));
                thigh.addOrReplaceChild("shin" + suffix, CubeListBuilder.create()
                        .texOffs(side < 0 ? 32 : 36,11).addBox(-.5F,-.05F,-.5F,1,7,1),
                        PartPose.offsetAndRotation(side * .2F,0,5.35F,-26*DEG,0,-side*15*DEG));
            }
            return LayerDefinition.create(mesh,64,32);
        }

        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float step = Mth.sin(s.walkAnimationPos * 2.6F) * Math.min(1, s.walkAnimationSpeed * 3);
            float jump = s.leap;
            head.yRot = Math.clamp(s.yRot,-21F,21F) * DEG;
            head.xRot = Math.clamp(s.xRot,-10F,10F) * DEG;
            left.xRot += .15F * Mth.sin(s.ageInTicks * .31F);
            right.xRot += .13F * Mth.sin(s.ageInTicks * .24F + 2);
            body.xRot -= .16F * jump;
            fl.xRot += .35F * step - .28F * jump;
            fr.xRot -= .35F * step + .28F * jump;
            ml.xRot -= .31F * step;
            mr.xRot += .31F * step;
            tl.xRot += .10F * step - .67F * jump;
            tr.xRot -= .10F * step + .67F * jump;
            sl.xRot += 1.15F * jump - .25F * step;
            sr.xRot += 1.15F * jump + .25F * step;
        }
    }
}
