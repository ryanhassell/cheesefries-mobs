package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/** SMALL FAUNA install (SF-25). What vanilla's cod does when it is out of water, for the small fish drawn with their own
 *  models: it lies on its side and flops. In water nothing is added (a fish holding station must not wobble). */
final class FishFlop {
    private FishFlop() {}

    /** Applied after the renderer's own rotations. {@code scale} is the renderer's entity scale. */
    static void apply(boolean inWater,float ageInTicks,PoseStack poseStack,float scale) {
        if(inWater) return;
        poseStack.rotateDegrees(Axis.YP,4.3F*Mth.sin(.6F*ageInTicks));
        poseStack.translate(.1F*scale,.1F*scale,-.1F*scale);
        poseStack.rotateDegrees(Axis.ZP,90F);
    }
}
