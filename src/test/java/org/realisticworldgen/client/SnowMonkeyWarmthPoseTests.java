package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.SnowMonkey;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SnowMonkeyWarmthPoseTests {
    private final ModelPart root=SnowMonkeyModel.createBodyLayer().bakeRoot();
    private final SnowMonkeyModel model=new SnowMonkeyModel(root);

    @Test void pairedArmsAndHeadsResetForTroopGroomingAndSpringPoses() {
        var s=new SnowMonkeyRenderState();
        s.sit=s.warmth=s.snow=1;
        s.huddle=true;
        model.setupAnim(s);
        assertTrue(model.arm[0].xRot>.6F&&model.fore[0].zRot>1.4F);
        assertTrue(model.head.yRot<0);
        assertTrue(model.lid.visible&&model.cap.visible&&model.mantle.visible);
        s.isBaby=true;
        model.setupAnim(s);
        assertTrue(model.head.yRot>0&&model.body.zRot<0);
        assertEquals(SnowMonkeyModel.BABY_HEAD,model.head.xScale);
        assertEquals(0,model.fore[0].zRot);
        assertFalse(model.ball.visible);

        s.isBaby=false;
        SnowMonkeyRenderer.fill(s,1,0,0,0,0,false,true,false,0,0);
        model.setupAnim(s);
        assertEquals(0,s.warmth);
        assertEquals(-1.15F,model.arm[0].xRot,1e-5);
        assertEquals(0,model.fore[0].zRot);
        assertEquals(1,model.head.xScale);
        SnowMonkeyRenderer.fill(s,1,0,0,0,.5F,true,false,false,0,0);
        model.setupAnim(s);
        assertEquals(-.45F,model.arm[0].xRot,1e-5);
        assertFalse(model.lid.visible);
        SnowMonkeyRenderer.fill(s,1,1,0,0,0,false,false,false,0,0);
        model.setupAnim(s);
        assertTrue(model.lid.visible);
        assertEquals(0,model.fore[0].zRot);
        assertFalse(model.cap.visible);
    }

    @Test void nearPawStaysBesideTheYoungsterAndClearOfTheFloor() {
        for(int tick=0;tick<120;tick+=3) {
            var big=bake(false,1,tick);
            var kid=bake(true,1,tick);
            var paw=big.stream().filter(c->c.path.endsWith("fore_l")).findFirst().orElseThrow();
            var side=kid.stream().filter(c->c.path.equals("/body")).findFirst().orElseThrow();
            assertTrue(paw.gap(side)<1.15F,"detached hand");
            assertTrue(paw.aboveFloor()>.6F,"buried hand");
        }
    }

    @Test void bothCoatsStaySeparateDuringTheSitEvenWithATickOfSkew() {
        float nearest=Float.MAX_VALUE;
        String where="";
        for(int frame=0;frame<=20;frame++) for(int tick=0;tick<108;tick+=9) {
            var big=bake(false,frame/20F,tick);
            for(int lag=-1;lag<=1;lag++) {
                var kid=bake(true,Math.clamp(frame/20F+lag*.1F,0F,1F),tick);
                for(var a:big) for(var b:kid) {
                    float gap=a.gap(b);
                    if(gap<nearest) {
                        nearest=gap;
                        where=a.path+" vs "+b.path+" at frame "+frame+" lag "+lag+" tick "+tick;
                    }
                }
            }
        }
        assertTrue(nearest>=SnowMonkey.PAIR_DRIFT*16,where+" clearance "+nearest);
    }

    /** Model-relative boxes in adult texels, scaled about the ground with both snow layers on. */
    private List<Box> bake(boolean young,float phase,float time) {
        var state=new SnowMonkeyRenderState();
        state.isBaby=young;
        state.ageInTicks=time;
        state.individual=young?.45F:.8F;
        state.sit=state.warmth=phase;
        state.huddle=true;
        state.snow=1;
        model.setupAnim(state);
        List<Box> parts=new ArrayList<>();
        root.visit(new PoseStack(),(pose,path,index,cube)->{
            if(path.endsWith("ball")||path.endsWith("lid")||path.endsWith(young?"_l":"_r")) return;
            var min=new Vector3f(Float.POSITIVE_INFINITY);
            var max=new Vector3f(Float.NEGATIVE_INFINITY);
            for(var face:cube.polygons) for(var v:face.vertices()) {
                var point=new Vector3f(v.worldX(),v.worldY(),v.worldZ());
                min.min(point);
                max.max(point);
            }
            float scale=young?SnowMonkey.BABY_SCALE:1;
            var centre=pose.pose().transformPosition(min.lerp(max,.5F,new Vector3f())).mul(16).sub(0,24,0).mul(scale);
            if(young) centre.add((float)SnowMonkey.PAIR_SIDE*16,0,-(float)SnowMonkey.PAIR_FORWARD*16);
            var h=max.sub(min).mul(8*scale);
            var edges=new Vector3f[]{new Vector3f(h.x,0,0),new Vector3f(0,h.y,0),new Vector3f(0,0,h.z)};
            for(var edge:edges) pose.pose().transformDirection(edge);
            parts.add(new Box(path,centre,edges));
        });
        return parts;
    }

    /** Separating axes of two oriented boxes, including edge crosses for the bent arm. */
    private record Box(String path,Vector3f centre,Vector3f[] edges) {
        float radius(Vector3f axis) {
            float r=0;
            for(var e:edges) r+=Math.abs(axis.dot(e));
            return r;
        }
        float aboveFloor() {return -centre.y-radius(new Vector3f(0,1,0));}
        float separation(Box b,Vector3f axis) {
            if(axis.lengthSquared()<1e-6F) return -Float.MAX_VALUE;
            return (Math.abs(centre.dot(axis)-b.centre.dot(axis))-radius(axis)-b.radius(axis))/axis.length();
        }
        float gap(Box b) {
            float best=-Float.MAX_VALUE;
            var cross=new Vector3f();
            for(var a:edges) {
                best=Math.max(best,separation(b,a));
                for(var e:b.edges) best=Math.max(best,separation(b,a.cross(e,cross)));
            }
            for(var e:b.edges) best=Math.max(best,separation(b,e));
            return best;
        }
    }
}
