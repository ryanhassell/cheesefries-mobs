package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SlothRigTests {
    private static float edge(int axis,float sign,ModelPart... parts) {
        var stack=new PoseStack();
        for(int i=0;i<parts.length-1;i++)parts[i].translateAndRotate(stack);
        float[] max={-100};
        parts[parts.length-1].visit(stack,(pose,path,i,cube)->{
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                max[0]=Math.max(max[0],sign*p.get(axis));
            }
        });
        return max[0];
    }
    @Test void handsTakeTurnsReachingBeyondTheRestingGrip() {
        var m=new SlothRenderer.Model(SlothRenderer.Model.layer().bakeRoot());
        var s=new SlothRenderer.State();
        s.hang=1;
        m.setupAnim(s);
        float r=edge(2,-1,m.body,m.arm_r),l=edge(2,-1,m.body,m.arm_l);
        s.right=true;s.reach=1;
        m.setupAnim(s);
        assertTrue(edge(2,-1,m.body,m.arm_r)>r+1.5);
        assertEquals(l,edge(2,-1,m.body,m.arm_l),.02);
        s.right=false;
        m.setupAnim(s);
        assertTrue(edge(2,-1,m.body,m.arm_l)>l+1.5);
        assertEquals(r,edge(2,-1,m.body,m.arm_r),.02);
    }
    @Test void anchoredFeetStayAtTheCeiling() {
        var m=new SlothRenderer.Model(SlothRenderer.Model.layer().bakeRoot());
        var s=new SlothRenderer.State();
        s.hang=1;
        for(int i=0;i<150;i++) {
            s.ageInTicks=i;
            s.right=i<75;
            s.reach=(i%75)/74F;
            m.setupAnim(s);
            assertEquals(9.44F,-edge(1,-1,m.body),.64);
        }
    }
    @Test void groundedClawsMeetFloor() {
        var m=new SlothRenderer.Model(SlothRenderer.Model.layer().bakeRoot());
        var s=new SlothRenderer.State();
        for(int i=0;i<90;i++) {
            s.landed=true;
            s.walkAnimationSpeed=.8F;
            s.walkAnimationPos=i*.13F;
            s.ageInTicks=i;
            m.setupAnim(s);
            assertEquals(24,edge(1,1,m.body),.25);
        }
    }
}
