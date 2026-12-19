package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TigerRigTests {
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
    private TigerRenderer.Model model(boolean cub) {
        return new TigerRenderer.Model((cub?TigerRenderer.aYoung():TigerRenderer.a()).bakeRoot(),cub);
    }
    @Test void groundContactInWalkingAndRest() {
        for(boolean cub:new boolean[]{true,false}) {
            var m=model(cub);
            var s=new TigerRenderer.State();
            s.grounded=true;
            for(String action:new String[]{"idle","walk","stalk","freeze","rest","sleep","swipe","crouch_tell"}) {
                s.action=action;
                for(int i=0;i<32;i++) {
                    s.phase=i/32F;
                    m.setupAnim(s);
                    assertEquals(24,edge(1,1,m.trunk),.025,action);
                }
            }
        }
    }
    @Test void watchStopsStrideAndWarningLashesTail() {
        var m=model(false);
        var s=new TigerRenderer.State();
        var paw=m.trunk.getChild("leg_fl");
        var tail=m.trunk.getChild("haunch").getChild("tail");
        s.action="freeze";
        m.setupAnim(s);
        float held=paw.xRot;
        s.phase=.625F;
        m.setupAnim(s);
        assertEquals(held,paw.xRot);
        assertEquals(0,tail.yRot,.001);
        s.action="crouch_tell";
        m.setupAnim(s);
        assertTrue(tail.yRot>.7F);
        assertTrue(m.trunk.getChild("neck").getChild("head").getChild("jaw").xRot>.15F);
    }
    @Test void cubAndAdultFoldLegsAndTurnTailForSleep() {
        for(boolean cub:new boolean[]{false,true}) {
            var m=model(cub);
            var s=new TigerRenderer.State();
            s.action="sleep";
            m.setupAnim(s);
            assertTrue(m.trunk.getChild("leg_fr").xRot<-1.5);
            assertTrue(m.trunk.getChild("neck").xRot>0);
            assertTrue((cub?m.trunk:m.trunk.getChild("haunch")).getChild("tail").yRot<-1.5);
            s.action="walk";
            m.setupAnim(s);
            assertEquals(0,m.trunk.getChild("leg_fr").xRot,.001);
            assertEquals(0,m.trunk.getChild("neck").yRot,.001);
        }
    }
}
