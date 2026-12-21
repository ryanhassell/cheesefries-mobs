package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.MantisShrimp;
import static org.junit.jupiter.api.Assertions.*;

class MantisWarningPoseTests {
    private final MantisShrimpRenderer.Model m=new MantisShrimpRenderer.Model(MantisShrimpRenderer.Model.layer().bakeRoot());
    private final MantisShrimpRenderer.State s=new MantisShrimpRenderer.State();

    private float[] pose(float spread) {
        s.spread=spread;
        m.setupAnim(s);
        return new float[]{m.arm_r.yRot,m.arm_l.yRot,m.hammer_r.xRot,m.hammer_l.xRot,m.arm_r.xRot,
                m.arm_l.xRot,m.hammer_l.yRot,m.hammer_r.yRot,m.fan.xRot,m.shield.y,m.stalk_l.yRot,m.stalk_r.yRot};
    }

    @Test void bothArmsRiseAndTheEyesRemainIndependent() {
        s.right=32;
        s.left=-14;
        var rest=pose(0);
        var shown=pose(1);
        assertTrue(shown[0]<-.9&&shown[1]>.9);
        assertTrue(shown[2]>1.1&&shown[3]>1.1);
        assertEquals(rest[10],shown[10]);
        assertEquals(rest[11],shown[11]);
        assertEquals(0,MantisShrimp.spread(0,0));
        assertEquals(1,MantisShrimp.spread(10,0));
        assertEquals(.5F,MantisShrimp.spread(10,2));
        assertEquals(0,MantisShrimp.spread(10,4));
        assertEquals(0,MantisShrimp.spread(24,0));
    }

    @Test void earlyInterruptionsOnlyFoldTheClubs() {
        for(int tick=1;tick<24;tick++) {
            float last=MantisShrimp.spread(tick,0);
            for(int half=1;half<=8;half++) {
                float release=half*.5F;
                float now=MantisShrimp.spread(tick+release,release);
                assertTrue(now<=last);
                last=now;
            }
            assertEquals(0,last);
        }
    }

    @Test void shellStrikeAndWalkingTakePriority() {
        for(int half=1;half<=92;half++) {
            s.step=half*.5F;
            assertArrayEquals(pose(0),pose(1));
        }
        s.step=0;
        s.walkAnimationSpeed=.8F;
        assertArrayEquals(pose(0),pose(1),0F);
    }

    @Test void spreadFitsInClearWaterWithFeetOnTheShelf() {
        for(int start:new int[]{0,25,48})for(int half=0;half<=48;half++) {
            float age=half*.5F;
            s.ageInTicks=start+age;
            pose(MantisShrimp.spread(age,0));
            float[] low={0},inner={100};
            m.shield.visit(new PoseStack(),(matrix,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    assertTrue(.42*Math.hypot(p.x,p.z)<.36,path);
                    assertTrue((1.5-p.y)*.42<.4,path);
                    low[0]=Math.max(low[0],p.y*16);
                    if(path.contains("hammer"))inner[0]=Math.min(inner[0],Math.abs(p.x*16));
                }
            });
            assertEquals(24,low[0],.01);
            if(s.spread==1)assertTrue(inner[0]>2.5&&inner[0]<100,()->"Club clears shield, got "+inner[0]);
        }
    }
}
