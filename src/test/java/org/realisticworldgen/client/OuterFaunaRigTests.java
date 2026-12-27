package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.OuterFaunaContent.Species;

import javax.imageio.ImageIO;
import java.lang.classfile.ClassFile;
import java.lang.classfile.instruction.InvokeInstruction;
import java.util.HashSet;
import org.realisticworldgen.fabric.fauna.OuterFauna;

import static org.junit.jupiter.api.Assertions.*;

class OuterFaunaRigTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void soulLanternCrownSteadiesAndReleasesWithoutCrossingTheRib() {
        var rig = OuterFaunaRenderer.Rig.load(Species.SOUL_LANTERN);
        var root = rig.bake().bakeRoot();
        var model = new OuterFaunaRenderer.Model(root, rig);
        var state = new OuterFaunaRenderer.State();
        var lamp = root.getChild("lamp");
        var hoop = lamp.getChild("hoop");
        for (int i = 0; i < 128; i++) {
            state.time = i * .5F;
            state.yRot = i % 2 == 0 ? -24 : 24;
            state.heat = 0;
            model.setupAnim(state);
            float y = lamp.y, angle = hoop.yRot, flame = lamp.getChild("soul").xRot;
            state.heat = 1;
            model.setupAnim(state);
            assertEquals(.53F, hoop.yRot, 1e-5F);
            assertTrue(lamp.y < y && Math.abs(lamp.getChild("soul").xRot) <= Math.abs(flame));
            var tip = new Vector3f();
            float[] crown = {0};
            root.visit(new PoseStack(), (pose, path, index, cube) -> {
                for (var face : cube.polygons) for (var v : face.vertices()) {
                    pose.pose().transformPosition(tip.set(v.worldX(), v.worldY(), v.worldZ()));
                    float height = 1.501F - tip.y;
                    assertTrue(height < 1.375F && height > -.08F && Math.hypot(tip.x, tip.z) < .55);
                    if (path.endsWith("/hoop")) crown[0] = Math.max(height, crown[0]);
                }
            });
            assertTrue(crown[0] > 1.36F);
            state.heat = 0;
            model.setupAnim(state);
            assertEquals(y, lamp.y);
            assertEquals(angle, hoop.yRot);
            assertEquals(flame, lamp.getChild("soul").xRot);
        }
    }

    @Test void goalsDoNotReadAnUnassignedEntityIdDuringConstruction() throws Exception {
        // ClientPacketListener sets the ID after create(), including the goals built by that call.
        var classes = new HashSet<Class<?>>();
        classes.add(OuterFauna.class);
        java.util.Collections.addAll(classes, OuterFauna.class.getDeclaredClasses());
        for (var type : classes) {
            try (var in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
                assertNotNull(in);
                for (var method : ClassFile.of().parse(in.readAllBytes()).methods()) {
                    if (!method.methodName().equalsString("<init>")) continue;
                    for (var op : method.code().orElseThrow()) {
                        if (op instanceof InvokeInstruction call)
                            assertFalse(call.name().equalsString("getId") && call.type().equalsString("()I"),
                                    type.getName() + " reads the entity ID during construction");
                    }
                }
            }
        }
    }

    @Test void bothSidesOfEveryThinWingOrFlameHaveTheSameSilhouette() throws Exception {
        for (var species : Species.values()) {
            var rig = OuterFaunaRenderer.Rig.load(species);
            var id = rig.skin();
            var skin = ImageIO.read(getClass().getResource("/assets/" + id.getNamespace() + "/" + id.getPath()));
            for (var part : rig.sheet().parts()) for (var box : part.boxes()) {
                int w = box.size()[0], h = box.size()[1], d = box.size()[2];
                if (w != 0 && h != 0 && d != 0) continue;
                // Horizontal sheets share orientation. On a vertical sheet the rear winds backwards.
                int u = box.uv()[0] + (h == 0 ? d : 0);
                int v = box.uv()[1] + (w == 0 ? d : 0);
                int width = w == 0 ? d : w, height = h == 0 ? d : h;
                for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                    int back = u + width + (h == 0 ? x : width - 1 - x);
                    assertEquals(skin.getRGB(u + x, v + y) >>> 24, skin.getRGB(back, v + y) >>> 24,
                            species + " " + part.name() + " at " + (u + x) + ", " + (v + y));
                }
            }
        }
    }

    @Test void journalReusesTheRegisteredRigButNeverItsPose() {
        for (var species : Species.values()) {
            var rig = OuterFaunaRenderer.Rig.load(species);
            var name = rig.sheet().parts().getFirst().name();
            var live = rig.bake().bakeRoot().getChild(name);
            var page = FaunaStudies.build(species.path, "base").getChild(name);
            assertTrue(rig == OuterFaunaRenderer.Rig.load(species), species.path);
            assertEquals(rig.skin(), FaunaStudies.body(species.path, "base").texture());
            page.visible = false;
            assertTrue(live.visible, species.path);
            assertTrue(FaunaStudies.build(species.path, "base").getChild(name).visible, species.path);
        }
    }

    @Test void everyCreatureOwnsItsNativeSkinAndUVs() throws Exception {
        var seen = new HashSet<>();
        for (var species : Species.values()) {
            var rig = OuterFaunaRenderer.Rig.load(species);
            var id = rig.skin();
            assertTrue(seen.add(id));
            var image = ImageIO.read(getClass().getResource("/assets/" + id.getNamespace() + "/" + id.getPath()));
            var sheet = rig.sheet();
            assertEquals(16, sheet.units_per_block());
            assertEquals(image.getWidth(), sheet.texture().width());
            assertEquals(image.getHeight(), sheet.texture().height());
            var root = rig.bake().bakeRoot().getChild(sheet.parts().getFirst().name());
            assertEquals(24 - sheet.parts().getFirst().pivot()[1], root.y, .0001F);
            int opaque = 0;
            for (int y = 0; y < image.getHeight(); y++)
                for (int x = 0; x < image.getWidth(); x++)
                    if ((image.getRGB(x,y) >>> 24) != 0) opaque++;
            assertTrue(opaque >= 350, species + " skin went back to miniature detail");
            for (var part : sheet.parts()) for (var box : part.boxes()) {
                var extent = box.size();
                var origin = box.uv();
                assertTrue(origin[0] >= 0 && origin[1] >= 0);
                assertTrue(origin[0] + 2 * (extent[0] + extent[2]) <= image.getWidth(), species + " " + part.name());
                assertTrue(origin[1] + extent[1] + extent[2] <= image.getHeight(), species + " " + part.name());
            }
        }
        assertEquals(10, seen.size());
    }

    @Test void sentinelCarriesTheFreeBootForward() {
        var rig = OuterFaunaRenderer.Rig.load(Species.BASALT_SENTINEL);
        var root = rig.bake().bakeRoot();
        var model = new OuterFaunaRenderer.Model(root, rig);
        var state = new OuterFaunaRenderer.State();
        var stack = new PoseStack();
        var point = new Vector3f();
        state.walkAnimationSpeed = .5F;
        for (String side : new String[]{"L", "R"}) {
            // Measure the bottom of the painted boot, after its roll and height correction.
            float[] total = new float[2];
            float previous = 0;
            for (int frame = 0; frame <= 80; frame++) {
                state.walkAnimationPos = frame * .125F;
                model.setupAnim(state);
                float[] sole = {Float.NEGATIVE_INFINITY, 0};
                root.visit(stack, (pose, path, index, cube) -> {
                    if (!path.endsWith("/boot" + side) || index != 1) return;
                    pose.pose().transformPosition((cube.minX + cube.maxX) / 32, cube.maxY / 16,
                            (cube.minZ + cube.maxZ) / 32, point);
                    sole[1] = point.z * 16;
                    for (float z : new float[]{cube.minZ, cube.maxZ}) {
                        pose.pose().transformPosition(0, cube.maxY / 16, z / 16, point);
                        sole[0] = Math.max(sole[0], point.y * 16);
                    }
                });
                assertTrue(Float.isFinite(sole[0]) && sole[0] <= 24.001F);
                if (frame > 0) total[sole[0] > 23.99F ? 0 : 1] += sole[1] - previous;
                previous = sole[1];
            }
            // Local -Z is forward. On the ground the sole must travel back relative to the body.
            assertTrue(total[0] > 5 && total[1] < -5,
                    side + " planted Z " + total[0] + ", lifted Z " + total[1]);
        }
    }

    @Test void sentinelRollLimitsSlipAtWalkingSpeeds() {
        var rig = OuterFaunaRenderer.Rig.load(Species.BASALT_SENTINEL);
        var root = rig.bake().bakeRoot();
        var model = new OuterFaunaRenderer.Model(root, rig);
        var state = new OuterFaunaRenderer.State();
        var stack = new PoseStack();
        var point = new Vector3f();
        for (float speed : new float[]{.038F, .062F, .104F, .168F, .2175F}) {
            var walk = new WalkAnimationState();
            float[] previous = new float[4];
            java.util.Arrays.fill(previous, Float.NaN);
            float slip = 0;
            int samples = 0;
            for (int tick = -24; tick < 100; tick++) {
                walk.update(speed * 4, .4F, 1);
                if (tick < 0) continue;
                state.walkAnimationPos = walk.position(1);
                state.walkAnimationSpeed = walk.speed(1);
                model.setupAnim(state);
                var current = new float[4];
                root.visit(stack, (pose, path, index, cube) -> {
                    if (index != 1 || !(path.endsWith("/bootL") || path.endsWith("/bootR"))) return;
                    int i = path.endsWith("/bootL") ? 0 : 2;
                    for (float z : new float[]{cube.minZ, cube.maxZ}) {
                        pose.pose().transformPosition(0, cube.maxY / 16, z / 16, point);
                        current[i++] = point.y * 16 > 23.999F ? point.z * 16 : Float.NaN;
                    }
                });
                // Compare the same toe or heel edge only while it bears weight on both ticks.
                for (int i = 0; i < 4; i++) {
                    if (Float.isFinite(current[i]) && Float.isFinite(previous[i])) {
                        slip += Math.abs(speed * 16 - (current[i] - previous[i]));
                        samples++;
                    }
                }
                previous = current;
            }
            assertTrue(samples > 20 && slip < .40F * samples * speed * 16, "sliding at " + speed);
        }
    }

    @Test void upperWingPaintStartsAtThePositiveXRearCorner() {
        // Reversing either UV axis can leave a gap between two perfectly joined wing bones.
        for (var species : new Species[]{Species.VEILWING, Species.STAR_WEAVER}) {
            var rig = OuterFaunaRenderer.Rig.load(species);
            int[] membranes = {0};
            rig.bake().bakeRoot().visit(new PoseStack(), (pose,path,index,cube) -> {
                if (cube.minY != cube.maxY) return;
                membranes[0]++;
                var part = path.substring(path.lastIndexOf('/') + 1);
                var box = rig.sheet().parts().stream().filter(n -> n.name().equals(part))
                        .findFirst().orElseThrow().boxes().get(index);
                for (var face : cube.polygons) {
                    if (face.normal().y() >= 0) continue;
                    for (var v : face.vertices()) {
                        assertEquals(box.uv()[0] + box.size()[2] + cube.maxX - v.x(),
                                v.u() * rig.sheet().texture().width(), .001F, path);
                        assertEquals(box.uv()[1] + cube.maxZ - v.z(),
                                v.v() * rig.sheet().texture().height(), .001F, path);
                    }
                }
            });
            assertTrue(membranes[0] >= 4, species + " needs flat fore and hind sections");
        }
    }

    @Test void starWeaverBowsWithBeatingWingsAndResets() {
        var rig = OuterFaunaRenderer.Rig.load(Species.STAR_WEAVER);
        var root = rig.bake().bakeRoot();
        var model = new OuterFaunaRenderer.Model(root, rig);
        var state = new OuterFaunaRenderer.State();
        var body = root.getChild("rift");
        var left = body.getChild("riftL");
        var tail = body.getChild("needle");
        float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 80; i++) {
            state.time = i * .5F;
            model.setupAnim(state);
            float flight = left.zRot;
            float pitch = body.xRot;
            float needle = tail.xRot;
            state.charge = 1;
            model.setupAnim(state);
            assertTrue(body.xRot > pitch + .2F && tail.xRot > needle + .25F);
            assertEquals(-left.zRot, body.getChild("riftR").zRot, .0001F);
            min = Math.min(min, left.zRot);
            max = Math.max(max, left.zRot);
            state.charge = 0;
            model.setupAnim(state);
            assertEquals(flight, left.zRot);
            assertEquals(pitch, body.xRot);
            assertEquals(needle, tail.xRot);
        }
        assertTrue(min > .4F && max - min > .3F, "the raised wings must still beat throughout the bow");
    }

    @Test void veilwingFoldsBothWingsInsideItsRoostAndResumesFlight() {
        var rig = OuterFaunaRenderer.Rig.load(Species.VEILWING);
        var root = rig.bake().bakeRoot();
        var model = new OuterFaunaRenderer.Model(root, rig);
        var state = new OuterFaunaRenderer.State();
        var body = root.getChild("ray");
        var stack = new PoseStack();
        var point = new Vector3f();
        for (int frame = 0; frame < 72; frame++) {
            state.time = frame * .5F;
            state.charge = 0;
            model.setupAnim(state);
            float flight = body.getChild("rayL").zRot;
            float tail = body.getChild("tail").xRot;
            for (int tick = 1; tick <= 12; tick++) {
                state.charge = Math.min(1, tick * .09F);
                model.setupAnim(state);
                root.visit(stack, (pose,path,index,cube) -> {
                    for (var face : cube.polygons) for (var v : face.vertices()) {
                        point.set(v.worldX(), v.worldY(), v.worldZ());
                        pose.pose().transformPosition(point);
                        assertTrue(Math.hypot(point.x, point.z) < 1.9, path);
                        assertTrue(point.y <= 1.5F && point.y >= 1.5F - 1.65F, path);
                    }
                });
            }
            assertTrue(body.getChild("rayL").zRot > flight + .24F);
            assertEquals(-body.getChild("rayL").zRot, body.getChild("rayR").zRot, .0001F);
            assertTrue(body.getChild("tail").xRot > tail + .30F);
            state.charge = 0;
            model.setupAnim(state);
            assertEquals(flight, body.getChild("rayL").zRot);
            assertEquals(tail, body.getChild("tail").xRot);
        }
    }

    @Test void pyreWispSweepsItsSparksUpAndReturnsToIdle() {
        var rig = OuterFaunaRenderer.Rig.load(Species.PYRE_WISP);
        var root = rig.bake().bakeRoot();
        var model = new OuterFaunaRenderer.Model(root, rig);
        var s = new OuterFaunaRenderer.State();
        var ember = root.getChild("ember");
        var left = ember.getChild("sparkL");
        var right = ember.getChild("sparkR");
        var flare = ember.getChild("flare");
        var stack = new PoseStack();
        var point = new Vector3f();
        for (int frame = 0; frame < 80; frame++) {
            s.time = frame * .5F;
            model.setupAnim(s);
            float l = left.zRot, r = right.zRot, tip = flare.xRot;
            for (int i = 1; i <= 10; i++) {
                s.heat = i / 10F;
                model.setupAnim(s);
                root.visit(stack, (pose, path, index, cube) -> {
                    for (var face : cube.polygons) for (var v : face.vertices()) {
                        point.set(v.worldX(), v.worldY(), v.worldZ());
                        pose.pose().transformPosition(point);
                        assertTrue(Math.hypot(point.x, point.z) < .65, path);
                        assertTrue(point.y <= 1.5F && point.y >= 1.5F - 1.2F, path);
                    }
                });
            }
            assertTrue(left.zRot > l + .6F && right.zRot < r - .6F);
            assertTrue(Math.abs(flare.xRot) < .07F);
            s.heat = 0;
            model.setupAnim(s);
            assertEquals(l, left.zRot);
            assertEquals(r, right.zRot);
            assertEquals(tip, flare.xRot);
        }
    }

    @Test void furnaceMawOpensTheHearthWithoutLeavingItsShelf() {
        var rig = OuterFaunaRenderer.Rig.load(Species.FURNACE_MAW);
        var root = rig.bake().bakeRoot();
        var model = new OuterFaunaRenderer.Model(root, rig);
        var s = new OuterFaunaRenderer.State();
        var crab = root.getChild("crab");
        var stack = new PoseStack();
        var point = new Vector3f();
        s.charge = 1;
        for (int frame = 0; frame < 80; frame++) {
            s.time = frame * .5F;
            s.heat = 0;
            model.setupAnim(s);
            float alert = crab.getChild("lid").xRot;
            for (int i = 1; i <= 10; i++) {
                s.heat = i / 10F;
                model.setupAnim(s);
                root.visit(stack, (pose, path, index, cube) -> {
                    for (var face : cube.polygons) for (var v : face.vertices()) {
                        point.set(v.worldX(), v.worldY(), v.worldZ());
                        pose.pose().transformPosition(point);
                        assertTrue(Math.hypot(point.x, point.z) < 1.15, path);
                        assertTrue(point.y <= 1.5F && point.y >= 1.5F - 1.1F, path);
                    }
                });
            }
            assertTrue(crab.getChild("armL").yRot > .15F && crab.getChild("armR").yRot < -.15F);
            assertTrue(crab.getChild("armL").xRot > .10F);
            if (frame == 24) assertTrue(crab.getChild("lid").xRot < -.41F);
            if (frame == 56) assertTrue(crab.getChild("lid").xRot > alert + .18F);
            s.heat = 0;
            model.setupAnim(s);
            assertEquals(alert, crab.getChild("lid").xRot, .0001F);
            assertEquals(0, crab.getChild("armL").yRot, .0001F);
        }
    }

    @Test void furnaceMawOnlyLightsPaintedHeatOnBothMirroredFaces() throws Exception {
        var id = OuterFaunaRenderer.Rig.load(Species.FURNACE_MAW).skin();
        var skin = ImageIO.read(getClass().getResource("/assets/" + id.getNamespace() + "/" + id.getPath()));
        var heat = java.util.Set.of(0xffc957, 0xffb13a, 0xff962c, 0xff7c20, 0xfff19e);
        var expected = new HashSet<Integer>();
        for (int[] rect : new int[][]{{74,12,14,6}, {7,32,15,7}}) {
            for (int u = rect[0]; u < rect[0] + rect[2]; u++)
                for (int v = rect[1]; v < rect[1] + rect[3]; v++)
                    if (heat.contains(skin.getRGB(u, v) & 0xffffff)) expected.add(v * 128 + u);
        }
        var actual = new HashSet<Integer>();
        OuterFaunaRenderer.Hearth.bake().visit(new PoseStack(), (pose, path, index, cube) -> {
            assertEquals(1, cube.polygons.length);
            var face = cube.polygons[0];
            boolean front = face.normal().z() < 0;
            assertTrue(front || face.normal().y() < 0);
            int left = 128, right = 0, top = 64, bottom = 0;
            for (var vertex : face.vertices()) {
                int u = Math.round(vertex.u() * 128), v = Math.round(vertex.v() * 64);
                left = Math.min(left, u);
                right = Math.max(right, u);
                top = Math.min(top, v);
                bottom = Math.max(bottom, v);
                var p = pose.pose().transformPosition(new Vector3f(vertex.worldX(), vertex.worldY(), vertex.worldZ())).mul(16);
                assertEquals((front ? 81 : 14.5F) - u, p.x, .0001F);
                assertEquals(front ? 4.5F + v : 19.99F, p.y, .0001F);
                assertEquals(front ? -5.01F : 30 - v, p.z, .0001F);
            }
            for (int v = top; v < bottom; v++)
                for (int u = left; u < right; u++) assertTrue(actual.add(v * 128 + u), "overlapping glow");
        });
        assertEquals(41, expected.size());
        assertEquals(expected, actual);
    }

    @Test void posesKeepNativeSizeAndFloorContact() {
        var stack = new PoseStack();
        var point = new Vector3f();
        for (var species : Species.values()) {
            var rig = OuterFaunaRenderer.Rig.load(species);
            var root = rig.bake().bakeRoot();
            var model = new OuterFaunaRenderer.Model(root, rig);
            var state = new OuterFaunaRenderer.State();
            var body = new AABB(-species.width / 2, 0, -species.width / 2,
                    species.width / 2, species.height, species.width / 2);
            var visual = OuterFaunaRenderer.visualBounds(species, body, 1);
            if (species != Species.VEILWING && species != Species.BASALT_SENTINEL)
                assertSame(body, visual, species + " expanded without an overhang");
            assertEquals(visual.getXsize(), visual.getZsize());
            assertEquals(body.getYsize(), visual.getYsize());
            // EntityRenderer adds half a block on each side. Cover the swept radius at all yaw angles.
            double radius = visual.getXsize() * .5 + .5;
            assertTrue(radius <= 1.875, species + " exceeded the longest wing reach");
            for (int i = 0; i < 240; i++) {
                state.time = i * .25F;
                state.charge = Math.min(1, i / 120F);
                state.yRot = i % 60 - 30;
                state.walkAnimationPos = state.time;
                state.walkAnimationSpeed = i == 0 ? 0 : 1;
                model.setupAnim(state);
                var limits = new float[]{Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 0};
                root.visit(stack, (pose,path,index,cube) -> {
                    for (var face : cube.polygons) for (var v : face.vertices()) {
                        point.set(v.worldX(), v.worldY(), v.worldZ());
                        float height = 24 - 16 * pose.pose().transformPosition(point).y;
                        limits[0] = Math.min(limits[0], height);
                        limits[1] = Math.max(limits[1], height);
                        limits[2] = Math.max(limits[2], point.x*point.x + point.z*point.z);
                    }
                });
                String label = species + " frame " + i;
                assertTrue(limits[0] >= -.02F, label + " clipped into the floor by " + -limits[0]);
                if (!species.flying && species != Species.RIFT_BOUND)
                    assertEquals(0, limits[0], .02F, label + " has no foot down");
                assertTrue(limits[1] >= species.height * 14, label + " looks too small");
                assertTrue(limits[1] <= (visual.maxY + .5) * 16, label + " escaped above the visible box");
                assertTrue(limits[2] <= radius*radius, label + " reached " + Math.sqrt(limits[2]) + " beyond " + radius);
                for (var part : root.getAllParts()) {
                    assertEquals(1, part.xScale);
                    assertEquals(1, part.yScale);
                    assertEquals(1, part.zScale);
                }
            }
        }
    }
}
