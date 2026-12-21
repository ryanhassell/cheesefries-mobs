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
            // On a complete vanilla box the first two faces are down and up. Two
            // opposite points on the bottom and one on top span all three axes,
            // including any inflation and mirroring applied when the box was baked.
            var sides=cube.polygons;
            if(cube.getClass()==ModelPart.Cube.class&&sides.length==6
                    &&sides[0].normal().y()==-1F&&sides[1].normal().y()==1F) {
                var a=sides[0].vertices()[0];
                var b=sides[0].vertices()[2];
                var c=sides[1].vertices()[0];
                // The maximum world Y is the sum of the maximum contributions of each axis.
                float y=Math.max(p.m01()*a.worldX(),p.m01()*b.worldX())
                        +Math.max(p.m11()*a.worldY(),p.m11()*c.worldY())
                        +Math.max(p.m21()*a.worldZ(),p.m21()*b.worldZ())+p.m31();
                low=Math.max(low,y);
                return;
            }
            // A partial face may omit the extreme corner of its bounding box.
            for(var side:sides)for(var v:side.vertices()) {
                float y=p.m01()*v.worldX()+p.m11()*v.worldY()+p.m21()*v.worldZ()+p.m31();
                low=Math.max(low,y);
            }
        });
        body.y+=24-16*low;
    }
}
