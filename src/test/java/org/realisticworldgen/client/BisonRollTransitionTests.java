package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Bison;
import org.realisticworldgen.fabric.mob.WallowGoal;

import static org.junit.jupiter.api.Assertions.*;

class BisonRollTransitionTests {
    @Test void partialTicksFollowTheRollAndRetainTheStageBoundaries() {
        var s=new BisonRenderState();
        for(int t=0;t<WallowGoal.TOTAL;t++) {
            s.roll(t,0,0,0);
            assertEquals(t/(float)WallowGoal.TOTAL,s.wallow);
            s.roll(t,0,0,.5F);
            assertEquals((t+.5F)/WallowGoal.TOTAL,s.wallow);
            s.roll(t,0,0,1);
            float end=s.wallow;
            s.roll(t+1,0,0,0);
            assertEquals(end,s.wallow);
        }
    }

    @Test void interruptedRollReturnsToTheCurrentPoseWithoutFlippingOrReplayingKicks() {
        for(boolean calf:new boolean[]{false,true}) {
            var root=(calf?BisonModel.createCalfLayer():BisonModel.createBodyLayer()).bakeRoot();
            var model=new BisonModel(root,calf);
            var s=new BisonRenderState();
            s.isBaby=calf;
            for(int tick:new int[]{12,44,72,95,110,136,150}) {
                float last=tick/(float)WallowGoal.TOTAL;
                s.work=Bison.Work.WALLOW;
                s.roll(tick,last,0,1);
                model.setupAnim(s);
                var previous=leg(root,calf);
                float roll=model.rig().zRot;
                s.work=Bison.Work.IDLE;
                for(int i=1;i<=Bison.RISE_TICKS;i++)for(int j=0;j<=3;j++) {
                    s.roll(-1,last,i,j/3F);
                    model.setupAnim(s);
                    var point=leg(root,calf);
                    assertTrue(model.rig().zRot<=roll+.0001F);
                    assertTrue(previous.distance(point)<(j==0?.0001F:.28F));
                    assertEquals(24F,lowest(root),.015F);
                    roll=model.rig().zRot;
                    previous=point;
                }
                assertEquals(0,s.release);
                assertEquals(0,roll,.0001F);
            }
        }
    }

    @Test void aNewSyncedRollDiscardsThePreviousRise() {
        var s=new BisonRenderState();
        s.roll(-1,.55F,3,.5F);
        assertTrue(s.release>0&&s.release<1);
        s.roll(81,.55F,3,.5F);
        assertEquals(0,s.release);
        assertEquals(81.5F/WallowGoal.TOTAL,s.wallow);
        s.roll(-1,0,0,.5F);
        assertEquals(-1,s.wallow);
    }

    private static float lowest(ModelPart root) {
        float[] bottom={0};
        var point=new Vector3f();
        root.visit(new PoseStack(),(pose,path,index,cube)->{
            for(var face:cube.polygons)for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                bottom[0]=Math.max(bottom[0],point.y*16);
            }
        });
        return bottom[0];
    }

    private static Vector3f leg(ModelPart root,boolean calf) {
        var stack=new PoseStack();
        root.translateAndRotate(stack);
        var rig=root.getChild("rig");
        rig.translateAndRotate(stack);
        rig.getChild(calf?"leg_fl":"foreleg_l").translateAndRotate(stack);
        return stack.last().pose().transformPosition(0,(calf?10F:12F)/16,0,new Vector3f());
    }
}
