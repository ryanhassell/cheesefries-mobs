package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class WildlifeRigTests {
    @Test void kitAndAdultKeepTheirOwnGroundPlaneAndFoodAnchors() {
        for (boolean kit : new boolean[]{true, false}) {
            var root = (kit ? RaccoonModel.createKitLayer() : RaccoonModel.createBodyLayer()).bakeRoot();
            float restHeight = root.y;
            var model = new RaccoonModel(root);
            assertEquals(kit, model.isKit());
            assertEquals(kit ? 4 : 2, model.toMouth().length);
            assertEquals(kit ? 2 : 1, model.toHands().length);
            if (kit) assertSame(root, model.toMouth()[0]);
            else assertTrue(root.getChild("head").hasChild("cheek_ruff"));
            var state = new RaccoonRenderState();
            state.isBaby = kit;
            for (var pose : RaccoonRenderState.State.values()) {
                state.state = pose;
                model.setupAnim(state);
                finite(root);
                if (pose == RaccoonRenderState.State.SLEEP) {
                    assertEquals(0, root.zRot, 0.001);
                    assertEquals(24, root.getChild("body").y + (kit ? 3 : 1.5F), 0.001);
                }
            }
            state.state = RaccoonRenderState.State.IDLE;
            model.setupAnim(state);
            assertEquals(restHeight, root.y, 0.001);
            assertEquals(kit ? 0.5F : 1F, root.yScale, 0.001);
            assertEquals(0, root.zRot, 0.001);
        }
    }

    @Test void adultAndCubCanUseEveryBadgerPose() {
        for (boolean cub : new boolean[]{false, true}) {
            var root = (cub ? BadgerModel.createCubLayer() : BadgerModel.createBodyLayer()).bakeRoot();
            var model = new BadgerModel(root, cub);
            var state = new BadgerRenderState();
            state.cub = state.isBaby = cub;
            assertEquals(!cub, root.getChild("body").hasChild("skull"));
            for (var pose : BadgerRenderState.State.values()) {
                state.state = pose;
                state.phase = 0.45F;
                state.walkAnimationSpeed = 0.4F;
                state.walkAnimationPos = 1.2F;
                model.setupAnim(state);
                finite(root);
            }
            float pitch = BadgerModel.skullPitchFor(cub, 1, 0, 0);
            assertEquals(1, BadgerModel.nose(cub, 0, 0, pitch)[1], 0.01);
        }
    }

    @Test void onlyPigletUsesExtraNeck() {
        for (boolean piglet : new boolean[]{false, true}) {
            var root = (piglet ? WildBoarModel.createPigletLayer() : WildBoarModel.createAdultLayer()).bakeRoot();
            var model = new WildBoarModel(root);
            assertEquals(piglet, model.isPiglet());
            assertEquals(piglet, root.getChild("forebody").hasChild("neck"));
            var state = new WildBoarRenderState();
            state.isBaby = piglet;
            for (var pose : WildBoarRenderState.Pose.values()) {
                state.pose = pose;
                state.blend = 1;
                model.setupAnim(state);
                finite(root);
            }
        }
    }

    private static void finite(ModelPart root) {
        for (var p : root.getAllParts()) {
            assertTrue(Float.isFinite(p.x + p.y + p.z + p.xRot + p.yRot + p.zRot));
        }
    }

    @Test void eachAgeUsesItsOwnTextureLayout() throws IOException {
        skin("badger/badger", BadgerModel.TEX_W, BadgerModel.TEX_H);
        skin("badger/badger_cub", BadgerModel.CUB_TEX_W, BadgerModel.CUB_TEX_H);
        skin("raccoon/raccoon", RaccoonModel.TEX_W, RaccoonModel.TEX_H);
        skin("raccoon/raccoon_kit", RaccoonModel.KIT_TEX_W, RaccoonModel.KIT_TEX_H);
        skin("wild_boar/male", WildBoarModel.ADULT_W, WildBoarModel.ADULT_H);
        skin("wild_boar/sow", WildBoarModel.ADULT_W, WildBoarModel.ADULT_H);
        skin("wild_boar/piglet", WildBoarModel.PIGLET_W, WildBoarModel.PIGLET_H);
    }

    private static void skin(String path, int width, int height) throws IOException {
        var url = WildlifeRigTests.class.getResource("/assets/realistic_worldgen/textures/entity/" + path + ".png");
        var skin = ImageIO.read(Objects.requireNonNull(url, path));
        assertEquals(width, skin.getWidth(), path);
        assertEquals(height, skin.getHeight(), path);
    }
}
