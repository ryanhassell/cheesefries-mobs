package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** The pool stays on the floor as the shoulders pour forward. One model unit per texture pixel. */
public final class LurkerModel extends EntityModel<LurkerRenderer.State> {
    private final ModelPart pool, core, head, bead, left, right, spill;

    public LurkerModel(ModelPart root) {
        super(root);
        pool = root.getChild("pool");
        core = pool.getChild("core");
        head = core.getChild("head");
        bead = head.getChild("bead");
        left = core.getChild("left");
        right = core.getChild("right");
        spill = pool.getChild("spill");
    }

    private static PartDefinition box(PartDefinition parent, String name, int u, int v,
            float x, float y, float z, int w, int h, int d, float px, float py, float pz) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d),
                PartPose.offset(px, py, pz));
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        var pool = box(mesh.getRoot(), "pool", 0, 14, -6, -2, -5, 12, 2, 10, 0, 24, 0);
        var core = box(pool, "core", 0, 0, -4.5F, -5.5F, -3.75F, 9, 6, 8, 0, -1.5F, 0);
        var head = box(core, "head", 0, 26, -3.75F, -4.5F, -4.75F, 7, 5, 6, 0, -4, -1.5F);
        box(head, "bead", 20, 37, -.25F, -1.75F, -.5F, 3, 3, 3, 1.5F, -4, .5F);
        box(core, "left", 26, 26, -.75F, -2.5F, -4.25F, 3, 4, 7, 4, -2.5F, 0);
        box(core, "right", 0, 37, -2.5F, -1.2F, -6.5F, 3, 4, 7, -4, -2.5F, 0);
        box(pool, "spill", 32, 37, -2, -.06F, -.5F, 6, 1, 4, -2, -1, 4);
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override public void setupAnim(LurkerRenderer.State state) {
        super.setupAnim(state);
        float flow = Math.clamp(state.walkAnimationSpeed, 0, 1);
        float ripple = state.ageInTicks * .14F + state.phase;
        float wave = Mth.sin(ripple + state.walkAnimationPos * .85F);
        float strike = Mth.sin(Mth.PI * Math.clamp(state.swing, 0, 1));
        float lift = (.04F + .07F * flow) * wave;
        pool.xScale = 1 - lift * .5F - .08F * strike;
        pool.zScale = 1 + lift * .5F + .1F * strike;
        core.yScale = 1 + lift + .1F * strike;
        core.z -= .55F * flow + 1.1F * strike;
        head.yRot = Math.clamp(Mth.wrapDegrees(state.yRot - state.bodyRot), -24F, 24F) * Mth.DEG_TO_RAD;
        head.xRot = Math.clamp(state.xRot, -13F, 13F) * Mth.DEG_TO_RAD + .18F * strike;
        head.y += .17F * Mth.sin(ripple - .45F);
        bead.y += .24F * Mth.sin(ripple - .95F);
        left.z -= flow * wave + .75F * strike;
        right.z += flow * wave - .65F * strike;
        left.xRot = -.28F * strike - .06F * wave;
        right.xRot = -.21F * strike + .06F * wave;
        left.yRot = -.17F * strike;
        right.yRot = .16F * strike;
        spill.yRot = .19F * wave * flow;
        spill.zScale = 1 + flow * .33F - .15F * strike;
    }
}
