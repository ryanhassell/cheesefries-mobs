package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Octopus;

import static org.junit.jupiter.api.Assertions.*;

class OctopusMiddenPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Vector3f tip(ModelPart root,int arm) {
        var stack=new PoseStack();
        var part=root.getChild("arm"+arm);
        part.translateAndRotate(stack);
        part.getChild("tip"+arm).translateAndRotate(stack);
        return stack.last().pose().transformPosition(0,1/16F,5/16F,new Vector3f());
    }

    @Test void oneArmBrushesTheNearQuarterAtShellHeight() {
        var root=OctopusModel.createBodyLayer().bakeRoot();
        var model=new OctopusModel(root);
        var s=new OctopusRenderState();
        s.den=1;
        for(int k=0;k<2;k++) {
            Vector3f previous=null;
            float outside=0,inside=0;
            for(int i=0;i<=46*4;i++) {
                float t=i*.25F;
                s.ageInTicks=t;
                s.brush=0;
                model.setupAnim(s);
                var other=tip(root,1-k);
                s.brush=(k==0?1:-1)*Octopus.brush(t,0);
                s.sweep=Math.clamp((t-14)/16,0,1);
                model.setupAnim(s);
                var now=tip(root,k);
                assertEquals(0,other.distance(tip(root,1-k)),1e-5);
                if(previous!=null)assertTrue(previous.distance(now)<.03,"snap at "+t);
                if(t>=16&&t<=28) {
                    // Door edge is .62 from the den anchor. The shell pile is one texel high.
                    double h=1.5+.02-now.y;
                    assertEquals(1.0/16,h,.012,"tip height "+t);
                    assertTrue(-now.z>.77&&-now.z<.96);
                    assertTrue(now.x*(k==0?1:-1)>.18&&Math.abs(now.x)<.36);
                }
                if(t==16)outside=Math.abs(now.x);
                if(t==28)inside=Math.abs(now.x);
                previous=now;
            }
            assertTrue(outside-inside>.07);
        }
    }

    @Test void interruptedStrokeFoldsWithinFiveTicksAndLeavesOtherPosesAlone() {
        for(int stop=1;stop<46;stop++) {
            float previous=Octopus.brush(stop,0);
            for(int age=1;age<=5;age++) {
                float current=Octopus.brush(stop+age,age);
                assertTrue(current<=previous&&current>=0);
                previous=current;
            }
            assertEquals(0,previous);
        }
        var root=OctopusModel.createBodyLayer().bakeRoot();
        var model=new OctopusModel(root);
        var s=new OctopusRenderState();
        s.pounce=.6F;
        model.setupAnim(s);
        var normal=tip(root,0);
        s.brush=1;
        model.setupAnim(s);
        assertEquals(0,normal.distance(tip(root,0)),1e-5);
    }
}
