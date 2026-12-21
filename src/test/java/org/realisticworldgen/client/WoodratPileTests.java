package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WoodratPileTests {
    @Test void floorAnchorSurvivesInterpolationAndTheThreeSpritesFitTheClickableSquare() {
        var floor=new BlockPos(-16,-22,15);
        var state=new CaveWoodratRenderState();
        for(int i=-12;i<=12;i++) {
            state.x=-15.5+i*.25;
            state.y=-21+i*.05;
            state.z=15.5-i*.1;
            var pose=new PoseStack();
            pose.translate(state.x,state.y,state.z);
            WoodratPile.anchor(pose,floor,state);
            float previous=-21;
            for(var part:new WoodratPile.Piece[]{WoodratPile.LOWER,WoodratPile.UPPER,WoodratPile.BONE}) {
                pose.pushPose();
                part.place(pose);
                float top=-21;
                for(int k=0;k<8;k++) {
                    var p=pose.last().pose().transformPosition(new Vector3f((k&1)==0?-.5F:.5F,
                            (k&2)==0?-.5F:.5F,(k&4)==0?-.03125F:.03125F));
                    assertTrue(Math.abs(p.x+15.5)<.36&&Math.abs(p.z-15.5)<.36);
                    assertTrue(p.y>previous&&p.y<-20.96F);
                    top=Math.max(top,p.y);
                }
                previous=top;
                pose.popPose();
            }
        }
    }
}
