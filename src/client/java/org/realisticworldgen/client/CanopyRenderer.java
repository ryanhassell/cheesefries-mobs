package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;

/** A grounded animal can settle on a folded wrist, a hind claw or the breast as its balance changes. */
final class CanopyRenderer {
    private final PoseStack transforms=new PoseStack();
    private float low;
    void settle(ModelPart body) {
        low=Float.NEGATIVE_INFINITY;
        body.visit(transforms,(pose,path,i,cube)->{
            var p=pose.pose();
            for(var side:cube.polygons)for(var v:side.vertices()) {
                float y=p.m01()*v.worldX()+p.m11()*v.worldY()+p.m21()*v.worldZ()+p.m31();
                low=Math.max(low,y);
            }
        });
        body.y+=24-16*low;
    }
}
