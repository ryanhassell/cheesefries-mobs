package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.OuterFaunaContent.Species;

import javax.imageio.ImageIO;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class OuterFaunaRigTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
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

    @Test void posesKeepNativeSizeAndFloorContact() {
        var stack = new PoseStack();
        var point = new Vector3f();
        for (var species : Species.values()) {
            var rig = OuterFaunaRenderer.Rig.load(species);
            var root = rig.bake().bakeRoot();
            var model = new OuterFaunaRenderer.Model(root, rig);
            var state = new OuterFaunaRenderer.State();
            for (int i = 0; i < 240; i++) {
                state.time = i * .25F;
                state.charge = Math.min(1, i / 120F);
                state.yRot = i % 60 - 30;
                state.walkAnimationPos = state.time;
                state.walkAnimationSpeed = i == 0 ? 0 : 1;
                model.setupAnim(state);
                var limits = new float[]{Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY};
                root.visit(stack, (pose,path,index,cube) -> {
                    for (var face : cube.polygons) for (var v : face.vertices()) {
                        point.set(v.worldX(), v.worldY(), v.worldZ());
                        float height = 24 - 16 * pose.pose().transformPosition(point).y;
                        limits[0] = Math.min(limits[0], height);
                        limits[1] = Math.max(limits[1], height);
                    }
                });
                String label = species + " frame " + i;
                assertTrue(limits[0] >= -.02F, label + " clipped into the floor by " + -limits[0]);
                if (!species.flying && species != Species.RIFT_BOUND)
                    assertEquals(0, limits[0], .02F, label + " has no foot down");
                assertTrue(limits[1] >= species.height * 14, label + " looks too small");
                for (var part : root.getAllParts()) {
                    assertEquals(1, part.xScale);
                    assertEquals(1, part.yScale);
                    assertEquals(1, part.zScale);
                }
            }
        }
    }
}
