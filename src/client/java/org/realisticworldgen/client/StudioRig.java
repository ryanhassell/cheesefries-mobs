package org.realisticworldgen.client;

import com.google.gson.Gson;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Bake the same packed box nets and pivots used for the art proofs. No per-frame JSON work. */
final class StudioRig {
    record Texture(int width, int height) {}
    record Box(float[] from, int[] size, int[] uv) {}
    record Part(String name, String parent, float[] pivot, float[] rotation, Box[] boxes) {}
    record Pose(float[] rotation, float[] offset) {}
    record Rig(Texture texture, Part[] parts, Map<String, Map<String, Pose>> poses) {
        Rig {
            if (poses == null) poses = Map.of();
        }
    }
    private record Joint(float[] pivot, PartDefinition node) {}
    private static final float[] ORIGIN = {0, 24, 0};
    private static final float[] ZERO = {0, 0, 0};

    private StudioRig() {}

    static Rig read(String name) {
        String path = "/assets/realistic_worldgen/rigs/" + name + ".model.json";
        try (var in = StudioRig.class.getResourceAsStream(path)) {
            if (in == null) throw new IOException("Missing rig " + path);
            return new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), Rig.class);
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Cannot load " + path, e);
        }
    }

    static LayerDefinition bake(Rig rig) {
        var mesh = new MeshDefinition();
        var joints = new HashMap<String, Joint>();
        joints.put(null, new Joint(ORIGIN, mesh.getRoot()));
        for (Part part : rig.parts) {
            Joint parent = joints.get(part.parent);
            if (parent == null || joints.containsKey(part.name))
                throw new IllegalStateException("Invalid parent or duplicate joint at " + part.name);
            float[] p = part.pivot, up = parent.pivot, r = part.rotation == null ? ZERO : part.rotation;
            // Studio uses +Y up, +X to the animal's right. Flip both about the Z axis.
            var pose = PartPose.offsetAndRotation(up[0]-p[0], up[1]-p[1], p[2]-up[2],
                    -r[0]*Mth.DEG_TO_RAD, -r[1]*Mth.DEG_TO_RAD, r[2]*Mth.DEG_TO_RAD);
            var cubes = CubeListBuilder.create();
            for (Box box : part.boxes) {
                var f = box.from;
                var d = box.size;
                cubes.texOffs(box.uv[0], box.uv[1]).addBox(
                        p[0]-f[0]-d[0], p[1]-f[1]-d[1], f[2]-p[2], d[0], d[1], d[2]);
            }
            var node = parent.node.addOrReplaceChild(part.name, cubes, pose);
            joints.put(part.name, new Joint(p, node));
        }
        return LayerDefinition.create(mesh, rig.texture.width, rig.texture.height);
    }
}
