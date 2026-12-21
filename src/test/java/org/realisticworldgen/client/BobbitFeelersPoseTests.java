package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BobbitFeelersPoseTests {
    private final BobbitWormRenderer.Model m=new BobbitWormRenderer.Model(BobbitWormRenderer.Model.layer().bakeRoot());
    private final BobbitWormRenderer.State s=new BobbitWormRenderer.State();

    private float[] sample(float age) {
        s.rippleAge=age;
        m.setupAnim(s);
        return new float[]{m.outer_r.zRot,m.inner_r.xRot,m.crown.zRot,m.inner_l.xRot,m.outer_l.zRot,
                m.base.y,m.neck.xRot,m.head.xRot,m.blade_r.zRot,m.blade_l.zRot};
    }

    @Test void theNearPairLeadsTheFarPairThenSettles() {
        s.sand=true;
        for(int side:new int[]{-1,1}) {
            s.rippleSide=side;
            float[] idle=sample(-1);
            assertArrayEquals(idle,sample(0));
            int near=side>0?0:4;
            float[] early=sample(3);
            assertNotEquals(idle[near],early[near]);
            assertEquals(idle[4-near],early[4-near]);
            assertEquals(side*.37F,sample(8)[2]-idle[2],.001);
            float[] late=sample(11);
            assertEquals(idle[near],late[near]);
            assertNotEquals(idle[4-near],late[4-near]);
            assertArrayEquals(idle,sample(16));
        }
    }

    @Test void lossOfSandAndEveryStrikeFrameOverrideTheRipple() {
        s.rippleSide=1;
        assertArrayEquals(sample(-1),sample(7));
        s.sand=true;
        for(int step=1;step<=46;step++) {
            s.step=step*.5F;
            assertArrayEquals(sample(-1),sample(7));
        }
    }

    @Test void onlyTheFiveFeelersShowAndTheirTipsStayInTheWaterBox() {
        s.sand=true;
        for(int side:new int[]{-1,1})for(int start:new int[]{0,17,39})for(int i=0;i<=32;i++) {
            s.rippleSide=side;
            s.ageInTicks=start+i*.5F;
            float[] idle=sample(-1),moving=sample(i*.5F);
            for(int j=5;j<moving.length;j++)assertEquals(idle[j],moving[j]);
            for(var part:new ModelPart[]{m.outer_l,m.inner_l,m.crown,m.inner_r,m.outer_r,m.blade_l,m.blade_r}) {
                var stack=new PoseStack();
                m.base.translateAndRotate(stack);
                m.neck.translateAndRotate(stack);
                m.head.translateAndRotate(stack);
                float[] height={-1};
                part.visit(stack,(pose,path,index,cube)->{
                    for(var face:cube.polygons)for(var vertex:face.vertices()) {
                        var v=pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),new Vector3f());
                        height[0]=Math.max(height[0],(1.5F-v.y)*.85F);
                        if(v.y<1.5F)assertTrue(Math.hypot(v.x,v.z)*.85<.46);
                    }
                });
                if(part==m.blade_l||part==m.blade_r)assertTrue(height[0]<0);
                else assertTrue(height[0]>.02&&height[0]<.45);
            }
        }
    }
}
