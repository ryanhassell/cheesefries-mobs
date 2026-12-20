package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SeaOtterPupCareTests {
    // Model units, with all parent transforms applied. Test separating axes even for the shortened pup torso.
    private record Box(Vector3f c,Vector3f[] edges) {
        static Box of(org.joml.Matrix4f m,ModelPart.Cube b) {
            return new Box(m.transformPosition((b.minX+b.maxX)/32,(b.minY+b.maxY)/32,(b.minZ+b.maxZ)/32,new Vector3f()).mul(16),new Vector3f[]{
                m.transformDirection((b.maxX-b.minX)*.5F,0,0,new Vector3f()),
                m.transformDirection(0,(b.maxY-b.minY)*.5F,0,new Vector3f()),
                m.transformDirection(0,0,(b.maxZ-b.minZ)*.5F,new Vector3f())});
        }
        float half(Vector3f d) {return Math.abs(d.dot(edges[0]))+Math.abs(d.dot(edges[1]))+Math.abs(d.dot(edges[2]));}
        // A negative separation is penetration. Test face normals and all nine edge pairs.
        float gap(Box b) {
            var delta=b.c.sub(c,new Vector3f());
            var d=new Vector3f();
            float best=-100;
            for(int i=0;i<3;i++) for(int j=0;j<5;j++) {
                if(j==3)edges[i].cross(edges[(i+1)%3],d);
                else if(j==4)b.edges[i].cross(b.edges[(i+1)%3],d);
                else edges[i].cross(b.edges[j],d);
                if(d.lengthSquared()<1e-7) continue;
                d.normalize();
                best=Math.max(best,Math.abs(d.dot(delta))-half(d)-b.half(d));
            }
            return best;
        }
    }

    private static final class Rig {
        final ModelPart root;
        final SeaOtterModel model;
        final SeaOtterRenderState state=new SeaOtterRenderState();
        final Map<String,Box> boxes=new HashMap<>();
        Rig(boolean baby) {
            root=(baby?SeaOtterModel.createPupLayer():SeaOtterModel.createBodyLayer()).bakeRoot();
            model=new SeaOtterModel(root);
            state.riding=state.isBaby=baby;
            state.carrying=!baby;
            state.back=baby?0:1;
        }
        void pose(float tick,float phase,float own,float roll,float weight) {
            state.ageInTicks=tick;
            state.individual=own;
            state.rollSide=roll;
            state.pupCare=weight;
            state.carePhase=phase;
            model.setupAnim(state);
            var stack=new PoseStack();
            if(state.riding) {
                // The back-up passenger point and SeaOtterRenderer's pup scale.
                stack.translate(0,-7.4/16,0);
                float s=SeaOtterRenderer.PUP_SCALE;
                stack.scale(s,s,s);
            }
            stack.translate(0,-1.501,0);
            root.visit(stack,(p,name,i,b)->{
                if(name.contains("held")||name.contains("wrap")||name.contains("stone"))return;
                boxes.put(name.substring(name.lastIndexOf('/')+1),Box.of(p.pose(),b));
            });
        }
    }

    private static float closest(Box adult,Rig pup) {
        float gap=Float.POSITIVE_INFINITY;
        for(var box:pup.boxes.values()) gap=Math.min(gap,adult.gap(box));
        return gap;
    }

    @Test void twoLightTouchesWithAPupAcrossTheChest() {
        var adult=new Rig(false);
        var pup=new Rig(true);
        for(int roll:new int[]{-1,1}) for(int seed=0;seed<12;seed++) {
            int length=seed%2==0?70:140;
            Vector3f last=null;
            float first=10,second=10,chin=0;
            for(int i=0;i<=length;i++) {
                float phase=(float)i/length;
                adult.pose(i+seed*43,phase,seed/12F,roll,1);
                pup.pose(i+seed*11,phase,1-seed/12F,1,1);
                var muzzle=adult.boxes.get("muzzle");
                if(last!=null) assertTrue(last.distance(muzzle.c)<.48F,"abrupt chin motion");
                last=muzzle.c;
                float cheek=muzzle.gap(pup.boxes.get("head"));
                if(i<length/2) first=Math.min(first,cheek);
                else second=Math.min(second,cheek);
                if(i==0||i==length/2||i==length) assertTrue(cheek>.1F,"lift between strokes");
                if(i==0) chin=pup.boxes.get("muzzle").c.y;
                if(i==Math.round(length*.285F))
                    assertTrue(pup.boxes.get("muzzle").c.y<chin-.6F,"pup lifted its chin");
                assertTrue(closest(muzzle,pup)>-.38F,"muzzle through pup");
                assertTrue(closest(adult.boxes.get("head"),pup)>0,"head through pup");
                for(String part:List.of("arm_l","arm_r","paw_l","paw_r")) {
                    float gap=closest(adult.boxes.get(part),pup);
                    assertTrue(gap>-.5F,()->part+" pressed in "+gap+" at "+phase);
                }
            }
            assertTrue(first<.08F&&second<.08F,"two cheek touches "+first+" / "+second);
        }
    }

    @Test void anInterruptedStrokeNeverOverridesOtherActions() {
        for(boolean baby:new boolean[]{false,true}) for(var interrupt:List.<Consumer<SeaOtterRenderState>>of(
                s->{s.riding=false;s.carrying=false;},s->s.isBaby=!s.isBaby,s->s.prey=1,s->s.eat=1,
                s->s.crack=1,s->s.groom=1,s->s.wrap=1,s->s.sleep=1,s->s.forage=1,s->s.alarm=1,
                s->s.haul=1,s->s.shake=1,s->s.wrapping=1)) {
            var rig=new Rig(baby);
            rig.pose(50,.25F,.3F,1,1);
            interrupt.accept(rig.state);
            rig.pose(50,.25F,.3F,1,1);
            var nose=rig.boxes.get("muzzle").c;
            var paw=rig.boxes.get("paw_l").c;
            rig.pose(50,.25F,.3F,1,0);
            assertEquals(nose,rig.boxes.get("muzzle").c);
            assertEquals(paw,rig.boxes.get("paw_l").c);
        }
    }
}
