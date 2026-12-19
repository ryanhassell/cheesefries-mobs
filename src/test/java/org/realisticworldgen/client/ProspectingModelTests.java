package org.realisticworldgen.client;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class ProspectingModelTests {
    private static void skin(Identifier resource,String expected) throws Exception {
        String path="/assets/"+resource.getNamespace()+"/"+resource.getPath();
        try(var stream=ProspectingModelTests.class.getResourceAsStream(path)) {
            assertNotNull(stream,path);
            assertEquals(expected,HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(stream.readAllBytes())),path);
        }
    }

    @Test void renderersUseTheApprovedAtlases() throws Exception {
        // Art branch tips 5e858dfa3, 037f9ccb0 and 9dfc362fb.
        skin(PocketGopherRenderer.TEXTURE, "5f4111f91a81623a7df139264d5b9432f00b9d558b373ca6b27d081d42c59148");
        skin(DipperRenderer.ADULT, "1c773367a8d0050ad35edb30a3dc31c039b6819aa5935663a5712f01d2fa463b");
        skin(DipperRenderer.CHICK, "03f3792d3170a790f6d86d3dd35a6aecc85622d0c2276caa57381abd1084e832");
        skin(CanaryRenderer.TEXTURE, "d2ced14856de269c2838088a76f6d6425a48b69492145cdf551650dc21d2cb10");
        skin(CanaryRenderer.CHICK_TEXTURE, "5d68c3f77bad112be8682c557966feb3da81eceb7db987dc458f2103eff4c134");
    }

    @Test void gopherSurfacesAlternatesPawsAndReturnsUnderTheMound() {
        var root=PocketGopherModel.createBodyLayer().bakeRoot();
        var model=new PocketGopherModel(root);
        var r=root.getChild("r");
        var body=r.getChild("body");
        var shoulders=body.getChild("shoulders");
        var head=shoulders.getChild("head");
        var left=shoulders.getChild("paw_l");
        var right=shoulders.getChild("paw_r");
        assertEquals(.5F,r.xScale);
        assertEquals(7,PocketGopherModel.ROWS.length);
        assertEquals(64,PocketGopherModel.TEX);
        var state=new PocketGopherRenderState();
        state.surface=0;
        model.setupAnim(state);
        assertEquals(30F,r.y);
        state.surface=1;
        state.push=.25F;
        model.setupAnim(state);
        assertEquals(26.9F,r.y,1e-5);
        assertTrue(left.z<right.z);
        assertTrue(left.xRot<right.xRot);
        assertTrue(head.getChild("pouch").xScale>1F);
        float a=body.z;
        state.push=.75F;
        model.setupAnim(state);
        assertTrue(left.z>right.z);
        assertTrue(left.xRot>right.xRot);
        assertTrue(body.z>a);
        state.surface=0;state.retreat=1;
        for(int i=0;i<12;i++) model.setupAnim(state);
        assertEquals(30F,r.y);
        assertEquals(8F,body.z,1e-5);
        assertEquals(0,body.xRot,1e-5);
    }

    @Test void dipperKneesFoldWithoutFlatteningTheFeet() {
        for(boolean young:new boolean[]{false,true}) {
            var root=(young?DipperModel.createChickLayer():DipperModel.createBodyLayer()).bakeRoot();
            var model=new DipperModel(root,young);
            var body=root.getChild("body");
            assertFalse(body.getChild("neck0").isEmpty());
            var state=new DipperRenderState();
            state.isBaby=young;
            for(int i=0;i<40;i++) {
                state.ageInTicks=i;state.bob=(i%20)/20F;
                model.setupAnim(state);
                if(!young) for(String side:new String[]{"right","left"}) {
                    var leg=body.getChild("thigh_"+side);
                    var foot=leg.getChild("foot_"+side);
                    assertEquals(1F,leg.yScale*foot.yScale,1e-5);
                    assertEquals(0F,body.xRot+leg.xRot+foot.xRot,1e-5);
                }
            }
        }
    }

    @Test void canaryOpensBothBillPartsOnTheNoteAndChickBegs() {
        for(boolean young:new boolean[]{false,true}) {
            var root=(young?CanaryModel.createChickLayer():CanaryModel.createBodyLayer()).bakeRoot();
            var model=new CanaryModel(root,young);
            var r=root.getChild("r");
            assertEquals(.5F,r.yScale);
            var body=r.getChild("body");
            var head=body.getChild("neck0").getChild("head");
            var state=new CanaryRenderState();
            state.isBaby=young;
            state.ageInTicks=1;
            if(young) state.beg=1; else state.sing=1;
            model.setupAnim(state);
            assertTrue(head.getChild("bill_upper").xRot<0);
            if(!young) assertTrue(head.getChild("bill_lower").xRot>0);
            assertTrue(body.xRot<-.4F);
        }
    }
}
