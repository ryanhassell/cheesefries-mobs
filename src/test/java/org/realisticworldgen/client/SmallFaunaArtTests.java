package org.realisticworldgen.client;

import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.joml.Matrix4f;
import net.minecraft.client.model.geom.ModelPart;
import static org.junit.jupiter.api.Assertions.*;

class SmallFaunaArtTests {
    @BeforeAll static void bootstrap() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private BufferedImage skin(String name) throws Exception {
        var resource=getClass().getResource("/assets/realistic_worldgen/textures/entity/"+name+".png");
        assertNotNull(resource);
        return ImageIO.read(resource);
    }

    @Test void solidEyesAndOnlyTheEyelidsChangeForSleep() throws Exception {
        var fox=skin("fennec_fox/fennec_fox");
        var awake=skin("sugar_glider");
        var closed=skin("sugar_glider_sleep");
        for(int y=0;y<2;y++) for(int x=0;x<2;x++) {
            for(int u:new int[]{59,67}) assertEquals(0xff1c1512,fox.getRGB(u+x,13+y));
            for(int u:new int[]{31,36}) {
                assertEquals(0xff19141f,awake.getRGB(u+x,7+y));
                assertEquals(y==1,closed.getRGB(u+x,7+y)==0xff19141f);
            }
        }
        int changed=0;
        for(int y=0;y<awake.getHeight();y++) for(int x=0;x<awake.getWidth();x++) {
            if(awake.getRGB(x,y)==closed.getRGB(x,y)) continue;
            assertEquals(7,y);
            assertTrue((x>=30 && x<=32)||(x>=36 && x<=38));
            changed++;
        }
        assertEquals(6,changed);
    }

    @Test void adultAndKitUseTheirOwnMuzzleDepthEvenWhenSharingARenderer() {
        var root=FennecModel.createBodyLayer().bakeRoot();
        var model=new FennecModel(root);
        var snout=root.getChild("r").getChild("body").getChild("neck").getChild("head").getChild("snout");
        var state=new FennecRenderState();
        for(boolean baby:new boolean[]{false,true,false}) {
            state.isBaby=baby;
            model.setupAnim(state);
            assertEquals(baby?-7F:-5.5F,snout.z);
        }
    }

    @Test void sleepingGliderRestsFlatOnTheBranch() {
        var root=SugarGliderModel.createBodyLayer().bakeRoot();
        var glider=new SugarGliderModel(root);
        var state=new SugarGliderRenderState();
        state.sleep=1;
        for(int i=0;i<220;i+=5) {
            state.ageInTicks=i;
            glider.setupAnim(state);
            var box=FennecInstallBoxTests.reach(root);
            assertTrue(Math.abs(box.bottom())*16<.26,box.toString());
            assertTrue(box.top()*16<9,box.toString());
            assertTrue(SugarGliderModel.eyesShut(state));
        }
    }

    private static Matrix4f joint(Matrix4f m,ModelPart p) {
        return m.translate(p.x,p.y,p.z).rotateZYX(p.zRot,p.yRot,p.xRot).scale(p.xScale,p.yScale,p.zScale);
    }

    @Test void pawsExtendOutwardAcrossBothWingsAndFoldBackWhenPerched() {
        var root=SugarGliderModel.createBodyLayer().bakeRoot();
        var glider=new SugarGliderModel(root);
        var body=root.getChild("body");
        var state=new SugarGliderRenderState();
        state.spread=1;
        for(int i=0;i<40;i++) {
            state.steer=(float)Math.sin(i*.17);
            state.ageInTicks=i;
            glider.setupAnim(state);
            for(int leg=0;leg<4;leg++) {
                var upper=body.getChild("limb"+leg);
                var lower=upper.getChild("shank"+leg);
                var foot=lower.getChild("pad"+leg);
                var wrist=joint(joint(joint(new Matrix4f(),upper),lower),foot);
                assertTrue(wrist.m30()*(leg%2==0?1:-1)>5,"folded limb "+leg);
            }
            float pitch=body.xRot+body.getChild("neck").xRot+body.getChild("neck").getChild("head").xRot;
            assertTrue(Math.abs(pitch)<.2F);
        }
        state.spread=0;
        glider.setupAnim(state);
        for(String wing:new String[]{"wing_right","wing_left"}) {
            var part=body.getChild(wing);
            assertTrue(Math.abs(part.zRot)<.1F);
            assertEquals(1F,part.xScale);
            assertEquals(1F,part.yScale);
        }
    }
}
