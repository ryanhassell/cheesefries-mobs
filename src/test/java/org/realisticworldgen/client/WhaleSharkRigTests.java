package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WhaleSharkRigTests {
    @Test void headHingesAndTailTrailsAtBothSizes() {
        for(boolean pup:new boolean[]{false,true}) {
            var root=WhaleSharkModel.layer(pup).bakeRoot();
            var model=new WhaleSharkModel(root);
            var s=new WhaleSharkRenderer.State();
            var body=root.getChild("body");
            var jaw=body.getChild("head").getChild("jaw");
            var stock=body.getChild("stock");
            var fork=stock.getChild("caudal");
            model.setupAnim(s);
            assertEquals(16F/6,body.xScale,.001);
            assertEquals(pup?18.56F:12F,body.y,.001);
            assertNotNull(body.getChild("port"));
            assertNotNull(body.getChild("starboard"));
            assertNotNull(body.getChild("dorsal"));
            assertTrue(fork.yRot<stock.yRot);
            s.beat=1.23F;
            model.setupAnim(s);
            assertTrue(stock.yRot>0&&fork.yRot<0);
            s.feeding=100;
            model.setupAnim(s);
            assertTrue(body.xRot<-.88F&&jaw.xRot>.35F);
            s.feeding=140;
            model.setupAnim(s);
            assertTrue(jaw.xRot<.18F);
            s.feeding=0;
            s.dive=1;
            model.setupAnim(s);
            assertTrue(body.xRot>0&&jaw.xRot<.04F);
        }
    }
}
