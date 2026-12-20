package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.MeshTransformer;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** Webbed forefeet sweep through the water. The hind feet and paddle steer. */
public final class PlatypusModel extends EntityModel<PlatypusRenderer.State> {
    private final ModelPart body, head, bill, tail, foreL, foreR, hindL, hindR;

    public PlatypusModel(ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        bill = head.getChild("bill");
        tail = body.getChild("tail");
        foreL = body.getChild("fore_l");
        foreR = body.getChild("fore_r");
        hindL = body.getChild("hind_l");
        hindR = body.getChild("hind_r");
    }

    private static PartDefinition box(PartDefinition parent, String name, int u, int v,
            float x, float y, float z, int w, int h, int d, float px, float py, float pz, float yaw) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d),
                PartPose.offsetAndRotation(px, py, pz, 0, yaw * Mth.DEG_TO_RAD, 0));
    }

    public static LayerDefinition createBodyLayer() {
        var mesh = new MeshDefinition();
        var body = box(mesh.getRoot(), "body", 0, 0, -3.5F, -2.95F, -5, 7, 6, 12, 0, 20, 0, 0);
        var head = box(body, "head", 28, 18, -3, -2.3F, -5.5F, 6, 5, 6, 0, -.5F, -3.5F, 0);
        box(head, "bill", 0, 29, -2.5F, -.9F, -4.25F, 5, 2, 5, 0, 1.3F, -5, 0);
        box(body, "tail", 0, 18, -2.5F, -.8F, -.25F, 5, 2, 9, 0, .2F, 5.5F, 0);
        box(body, "fore_l", 20, 29, -.5F, 0, -2.5F, 3, 2, 4, 2.75F, 2, -3, -18);
        box(body, "fore_r", 34, 29, -2.5F, 0, -2.5F, 3, 2, 4, -2.75F, 2, -3, 18);
        box(body, "hind_l", 48, 29, -.65F, 0, -1.25F, 3, 2, 4, 2.75F, 2, 4.75F, 16);
        box(body, "hind_r", 0, 36, -2.35F, 0, -1.25F, 3, 2, 4, -2.75F, 2, 4.75F, -16);
        return LayerDefinition.create(mesh, 64, 64).apply(MeshTransformer.scaling(16F / 24));
    }

    @Override public void setupAnim(PlatypusRenderer.State state) {
        super.setupAnim(state);
        float t = state.ageInTicks, phase = state.phase;
        float speed = Math.clamp(state.walkAnimationSpeed * 2.6F, 0, 1);
        head.yRot = state.steering;
        head.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD, -.23F, .18F);
        tail.yRot = -.58F * state.steering;
        if (state.swimming) {
            float stroke = t * .38F + phase;
            float effort = state.chewing || state.probing ? .15F : .38F + .62F * speed;
            float sweep = Mth.sin(stroke) * effort;
            float recovery = Mth.cos(stroke) * effort;
            foreL.yRot -= .38F * effort + .67F * sweep;
            foreR.yRot += .38F * effort - .67F * sweep;
            foreL.xRot = .48F * recovery;
            foreR.xRot = -.48F * recovery;
            foreL.z += .7F * sweep;
            foreR.z -= .7F * sweep;
            hindL.yRot += .44F * state.steering - .12F * sweep;
            hindR.yRot += .44F * state.steering + .12F * sweep;
            tail.xRot = .1F + .09F * Mth.sin(stroke - .8F);
            tail.yRot -= .15F * sweep;
            body.zRot = .06F * recovery;
            if (!state.probing && !state.chewing) body.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD, -.45F, .45F);
        } else {
            float step = Mth.sin(state.walkAnimationPos * 1.35F) * speed;
            float lift = Mth.cos(state.walkAnimationPos * 1.35F) * speed;
            foreL.z += .83F * step;
            hindR.z += .83F * step;
            foreR.z -= .83F * step;
            hindL.z -= .83F * step;
            foreL.y -= .55F * Math.max(lift, 0);
            hindR.y -= .55F * Math.max(lift, 0);
            foreR.y += .55F * Math.min(lift, 0);
            hindL.y += .55F * Math.min(lift, 0);
            tail.yRot += .19F * step;
            head.xRot += .025F * Mth.sin(t * .11F + phase);
        }
        if (state.probing) {
            head.xRot = .17F + .04F * Mth.sin(t * .56F);
            head.yRot = .32F * Mth.sin(t * .24F + phase);
            tail.xRot = .22F;
        } else if (state.chewing) {
            head.xRot = -.12F;
            bill.xRot = .075F * Mth.sin(t * .96F);
            head.y -= .11F * Mth.sin(t * .48F);
        }
    }
}
