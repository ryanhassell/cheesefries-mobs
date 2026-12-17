package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class AdelieModelTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static int boxes(ModelPart part) {
        int[] n={0};
        part.visit(new com.mojang.blaze3d.vertex.PoseStack(),(pose,path,index,cube)->n[0]++);
        return n[0];
    }

    @Test void eightBoxesPlusBlinkPlanesAndPebble() throws Exception {
        for(var design:new PenguinModel.Design[]{PenguinModel.Design.ADELIE,PenguinModel.Design.ADELIE_CHICK}) {
            var root=PenguinModel.createBodyLayer(design).bakeRoot();
            var body=root.getChild("body");
            assertEquals(11,boxes(root));
            for(String side:new String[]{"left","right"}) {
                assertEquals(1,boxes(body.getChild("wing_"+side)));
                assertEquals(1,boxes(body.getChild("thigh_"+side)));
            }
            var skin=ImageIO.read(Path.of("src/main/resources/assets/realistic_worldgen/textures/entity",
                    design.skin+".png").toFile());
            assertEquals(64,skin.getWidth());
            assertEquals(64,skin.getHeight());
            for(int x=0;x<8;x++)for(int y=31;y<33;y++)assertEquals(255,skin.getRGB(x,y)>>>24);
        }
    }

    @Test void paddlesAndJawStillMoveAndTheStoneDoesNotStick() {
        for(var design:PenguinModel.Design.values()) {
            var root=PenguinModel.createBodyLayer(design).bakeRoot();
            var model=new PenguinModel(root,design);
            var body=root.getChild("body");
            var head=body.getChild("head");
            var jaw=head.getChild("bill_lower");
            var wing=body.getChild("wing_right").getChild("arm_right");
            var state=new PenguinRenderState();
            state.upright=1;
            state.isBaby=design.chick;
            model.setupAnim(state);
            float closed=jaw.xRot,folded=wing.zRot;
            float jawSpan=0,stroke=0;
            for(int i=0;i<=60;i++) {
                state.ageInTicks=i;
                state.call=design.chick?0:1;
                state.callPhase=i/60F;
                state.beg=design.chick?1:0;
                model.setupAnim(state);
                jawSpan=Math.max(jawSpan,Math.abs(jaw.xRot-closed));
                stroke=Math.max(stroke,Math.abs(wing.zRot-folded));
            }
            assertTrue(jawSpan>.15F,design.toString());
            assertTrue(stroke>.15F,design.toString());
            if(design==PenguinModel.Design.ADELIE) {
                var stone=head.getChild("bill_upper").getChild("pebble");
                state.call=0;
                state.pebble=1;
                model.setupAnim(state);
                assertEquals(1F,stone.xScale);
                state.pebble=0;
                model.setupAnim(state);
                assertEquals(0F,stone.xScale);
            }
        }
    }
}
