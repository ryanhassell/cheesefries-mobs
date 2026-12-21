package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SunfishScullPoseTests {
    private final SunfishRenderer.Model m=new SunfishRenderer.Model(SunfishRenderer.Model.layer().bakeRoot());
    private final SunfishRenderer.State s=new SunfishRenderer.State();

    private float[] angles(float t) {
        s.scullAge=t;
        m.setupAnim(s);
        return new float[]{m.body.xRot,m.body.yRot,m.dorsal.zRot,m.sail.zRot,m.anal.zRot,m.point.zRot,
                m.fin_l.yRot,m.fin_r.yRot,m.clavus.yRot};
    }

    private Vector3f nose() {
        var stack=new PoseStack();
        m.body.translateAndRotate(stack);
        m.face.translateAndRotate(stack);
        m.lip.translateAndRotate(stack);
        return stack.last().pose().transformPosition(0,0,-.1F,new Vector3f());
    }

    @Test void snoutDipsTowardEitherObserverWithUpperFinFolded() {
        s.roll=1;
        for(int side:new int[]{-1,1}) {
            s.side=side;
            var rest=angles(-1);
            var before=nose();
            var active=angles(10);
            var after=nose();
            assertTrue(after.y-before.y>.1);
            assertTrue((after.x-before.x)*side>.07);
            assertEquals(rest[7],active[7]);
            assertTrue(active[6]<rest[6]-.35);
        }
    }

    @Test void pairedStrokesLeadTheirTips() {
        s.roll=1;
        var rest=angles(-1);
        var beat=angles(11.5F);
        assertEquals(rest[2],beat[2],.001);
        assertTrue(beat[3]<rest[3]-.07);
        for(int i=0;i<=52;i++) {
            var a=angles(i*.5F);
            assertEquals(rest[2]-a[2],a[4]-rest[4],.001);
            assertEquals(rest[3]-a[3],a[5]-rest[5],.001);
        }
    }

    @Test void noChangeToTravelOrUnrollingAndAQuietRelease() {
        for(float roll:new float[]{0,.4F,.85F}) {
            s.roll=roll;
            assertArrayEquals(angles(-1),angles(11));
        }
        s.roll=1;
        s.side=1;
        var normal=angles(-1);
        assertArrayEquals(normal,angles(0));
        assertArrayEquals(normal,angles(26));
        for(int tick=1;tick<26;tick++) {
            float[] last=angles(tick);
            for(int r=1;r<=5;r++) {
                s.release=r;
                var now=angles(tick+r);
                for(int i=0;i<now.length;i++)assertTrue(Math.abs(now[i]-normal[i])<=Math.abs(last[i]-normal[i])+.0001);
                last=now;
            }
            assertArrayEquals(normal,last,0F);
            s.release=0;
        }
    }

    @Test void finsStayInsideTheCheckedSurfaceVolume() {
        for(int side:new int[]{-1,1})for(int start:new int[]{0,23,65})for(int step=0;step<=52;step++) {
            s.roll=1;
            s.side=side;
            s.ageInTicks=start+step*.5F;
            angles(step*.5F);
            m.body.visit(new PoseStack(),(matrix,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    assertTrue(Math.hypot(p.x,p.z)<1.6,path);
                    double height=1.501-p.y;
                    assertTrue(height>-.76&&height<1.88,path);
                }
            });
        }
    }
}
