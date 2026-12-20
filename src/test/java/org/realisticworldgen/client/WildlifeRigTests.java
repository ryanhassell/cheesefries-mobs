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
            var body = root.getChild("body");
            assertTrue(body.hasChild("skull"));
            assertTrue(body.getChild("leg_fl").hasChild("foot_l"));
            assertTrue(body.getChild("leg_fr").hasChild("foot_r"));
            for (var pose : BadgerRenderState.State.values()) {
                state.state = pose;
                state.phase = 0.45F;
                state.walkAnimationSpeed = 0.4F;
                state.walkAnimationPos = 1.2F;
                model.setupAnim(state);
                finite(root);
                assertEquals(cub ? BadgerModel.CUB_HEAD : 1F, body.getChild("skull").xScale, 0.001);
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

    @Test void squirrelReturnsToAllFoursAfterEatingClimbingAndDenning() {
        var root = SquirrelModel.createBodyLayer().bakeRoot();
        var model = new SquirrelModel(root);
        var body = root.getChild("body");
        var tail = body.getChild("rump").getChild("tail");
        var arm = body.getChild("arm_l");
        float adult = root.yScale;
        assertSame(body.getChild("head").getChild("muzzle"), model.mouth()[3]);

        for (boolean kit : new boolean[]{true, false}) {
            var state = new SquirrelRenderState();
            state.isBaby = kit;
            state.sit = 1;
            model.setupAnim(state);
            assertEquals(adult * (kit ? .66F : 1F), root.yScale, .001);
            assertEquals(24, root.y + 24 * root.yScale, .02);
            assertEquals(kit ? 1.12F : 1F, body.getChild("head").xScale, .001);
            assertTrue(Math.abs(body.xRot) < .1F);
            float pitch = tail.xRot;
            float y = arm.y;
            float ear = body.getChild("head").getChild("ear_l").xRot;
            state.chew = 1;
            model.setupAnim(state);
            assertTrue(body.xRot < -.6F);
            assertTrue(arm.xRot < -.3F && arm.xRot > -.7F);
            state.sit = state.chew = 0;
            state.climb = state.bark = 1;
            for (int i = 0; i <= 10; i++) {
                state.headDown = i / 10F;
                state.ageInTicks = i;
                model.setupAnim(state);
                finite(root);
                assertTrue(arm.zRot > 0);
            }
            state.bark = state.climb = state.headDown = 0;
            state.den = 1;
            model.setupAnim(state);
            assertFalse(tail.visible || arm.visible);
            state.den = state.ageInTicks = 0;
            state.sit = 1;
            model.setupAnim(state);
            assertTrue(tail.visible && arm.visible);
            assertEquals(pitch, tail.xRot, .001);
            assertEquals(y, arm.y, .001);
            assertEquals(ear, body.getChild("head").getChild("ear_l").xRot, .001);
        }
    }

    @Test void otterHeadStaysInContactThroughoutTheRoll() {
        for (boolean pup : new boolean[]{false, true}) {
            var root = (pup ? SeaOtterModel.createPupLayer() : SeaOtterModel.createBodyLayer()).bakeRoot();
            var model = new SeaOtterModel(root);
            var head = root.getChild("body").getChild("head");
            var s = new SeaOtterRenderState();
            s.isBaby = pup;
            for (int pose = 0; pose < 6; pose++) {
                s.sleep = pose == 1 ? 1 : 0;
                s.eat = pose == 2 ? 1 : 0;
                s.crack = s.strike = pose == 3 ? 1 : 0;
                s.groom = pose == 4 ? 1 : 0;
                s.alarm = pose == 5 ? 1 : 0;
                for (int frame = 0; frame <= 40; frame++) {
                    s.back = s.groomPhase = frame / 40F;
                    s.ageInTicks = frame * 5;
                    model.setupAnim(s);
                    finite(root);
                    assertTrue(overlap(head), "pose " + pose + " frame " + frame + " pup " + pup);
                }
            }
        }
    }

    // Sample the chest just inside its front surface, in the head's local coordinates.
    private static boolean overlap(ModelPart head) {
        var inverse = new org.joml.Quaternionf().rotationZYX(head.zRot, head.yRot, head.xRot).conjugate();
        var point = new org.joml.Vector3f();
        for (float z = -7.9F; z < -3; z += .25F) {
            for (float y = -3.4F; y < 3.5F; y += .25F) {
                point.set(-head.x, y - head.y, z - head.z).rotate(inverse)
                        .div(head.xScale, head.yScale, head.zScale);
                if (Math.abs(point.x) < 4.5F && point.y > -4.7F && point.y < 2.3F
                        && point.z > -6.75F && point.z < .25F) return true;
            }
        }
        return false;
    }

    @Test void otterPupAndPreyStayInTheirOwnPoses() {
        var root = SeaOtterModel.createBodyLayer().bakeRoot();
        var model = new SeaOtterModel(root);
        var s = new SeaOtterRenderState();
        var body = root.getChild("body");
        var held = body.getChild("held");
        String[] prey = {"clam", "urchin", "crab"};
        for (int i = 1; i <= 3; i++) {
            s.prey = i;
            s.eat = s.back = 1;
            model.setupAnim(s);
            assertTrue(held.visible);
            for (int j = 0; j < prey.length; j++)
                assertEquals(i == j + 1, held.getChild(prey[j]).visible);
        }
        s.prey = 0;
        s.eat = 0;
        s.isBaby = s.riding = true;
        model.setupAnim(s);
        assertFalse(held.visible);
        assertEquals(0, body.zRot, .001);
        assertTrue(body.yRot > 1);
        model.setupAnim(new SeaOtterRenderState());
        assertEquals(0, body.z, .001);
        assertEquals(1, body.getChild("head").xScale, .001);
    }

    private static void finite(ModelPart root) {
        for (var p : root.getAllParts()) {
            assertTrue(Float.isFinite(p.x + p.y + p.z + p.xRot + p.yRot + p.zRot));
        }
    }

    @Test void eachAgeUsesItsOwnTextureLayout() throws IOException {
        skin("sea_otter", 128, 64);
        skin("sea_otter_pup", 128, 64);
        skin("squirrel", SquirrelModel.TEX_W, SquirrelModel.TEX_H);
        skin("squirrel_baby", SquirrelModel.TEX_W, SquirrelModel.TEX_H);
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
