package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Hornbill;
import static org.junit.jupiter.api.Assertions.*;

class HornbillHollowTests {
    @Test void openAndClosingBillFitInsideTheSealOnEachFace() {
        var bill=HornbillRenderer.receiver();
        var pt=new Vector3f();
        for(var face:Direction.Plane.HORIZONTAL)for(boolean taking:new boolean[]{false,true}) {
            for(boolean lower:new boolean[]{false,true})for(int i=0;i<=20;i++) {
                float reach=i/20F;
                var pose=new PoseStack();
                HornbillRenderer.reach(pose,face,reach,taking,lower);
                float[] tip={0};
                bill.getChild(lower?"lower":"upper").visit(pose,(stack,path,j,cube)->{
                    for(var side:cube.polygons)for(var v:side.vertices()) {
                        stack.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),pt);
                        float depth=pt.x*face.getStepX()+pt.z*face.getStepZ();
                        float across=pt.x*face.getStepZ()-pt.z*face.getStepX();
                        // Half extents of the slit between the mud props, narrower than the block cavity.
                        assertTrue(Math.abs(across)<.17F&&Math.abs(pt.y)<.1375F);
                        assertTrue(depth>0&&depth<.68F);
                        tip[0]=Math.max(tip[0],depth);
                    }
                });
                if(i==20)assertTrue(tip[0]>HornbillRenderer.fruitDepth(reach));
                if(i==0)assertTrue(tip[0]<.5F);
            }
        }
    }

    @Test void fruitWithdrawsIntoTheCavityAndClearsOnReuse() {
        var s=new HornbillRenderer.State();
        s.hollow=true;
        s.action=Hornbill.EMPTY;
        s.receive=1;
        s.prepareNest(BlockPos.ZERO,false);
        assertNotNull(s.fruit);
        assertNotNull(s.mud);
        assertNull(s.shade);
        assertEquals(.58,HornbillRenderer.fruitDepth(1),1e-5);
        assertTrue(HornbillRenderer.fruitDepth(.5F)<.5);
        s.receive=0;
        s.prepareNest(BlockPos.ZERO,false);
        assertNull(s.fruit);
        s.hollow=false;
        s.receive=.8F;
        s.prepareNest(BlockPos.ZERO,false);
        assertNull(s.fruit);
        assertNotNull(s.shade);
        s.prepareNest(null,false);
        assertNull(s.shade);
        assertNull(s.mud);
    }
}
