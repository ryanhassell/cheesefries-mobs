package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;

/** Both ages carry the catch through the same joints, with an offset for each muzzle. */
abstract class RiverOtterRig extends EntityModel<RiverOtterRenderState> {
    final ModelPart body,neck,head,muzzle;

    RiverOtterRig(ModelPart root) {
        super(root);
        body=root.getChild("body");
        neck=body.getChild("neck");
        head=neck.getChild("head");
        muzzle=head.getChild("muzzle");
    }

    public final ModelPart[] toMouth() {return new ModelPart[]{body,neck,head,muzzle};}
}
