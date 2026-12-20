package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OctopusPouncePoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private Vector3f point(ModelPart root,int arm) {
        var stack=new PoseStack();
        var branch=root.getChild("arm"+arm);
        branch.translateAndRotate(stack);
        branch.getChild("tip"+arm).translateAndRotate(stack);
        return stack.last().pose().transformPosition(0,1/16F,5/16F,new Vector3f());
    }

    @Test void movingWebSpansTheCrabWithoutPlantingTheWalkingFeet() {
        var root=OctopusModel.createBodyLayer().bakeRoot();
        var model=new OctopusModel(root);
        var s=new OctopusRenderState();
        for(int i=0;i<32;i++) {
            s.crawl=i/32F;
            s.ageInTicks=i*5;
            s.individual=i/32F;
            s.pounce=.5F+i%3*.1F;
            s.walk=0;
            model.setupAnim(s);
            var a=point(root,0);
            var b=point(root,1);
            s.walk=1;
            model.setupAnim(s);
            assertEquals(0,a.distance(point(root,0)),.0001);
            assertEquals(0,b.distance(point(root,1)),.0001);
            assertTrue(a.x>.38&&b.x<-.38,"front arms flank the body");
            assertTrue(-a.z>.74&&-b.z>.74,"tips clear the strike center");
        }
        s.pounce=0;
        s.walk=0;
        model.setupAnim(s);
        var rest=point(root,0);
        s.walk=1;
        model.setupAnim(s);
        assertTrue(rest.distance(point(root,0))>.05,"ordinary crawl preserved");
    }
}
