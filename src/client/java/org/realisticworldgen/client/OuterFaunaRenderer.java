package org.realisticworldgen.client;

import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import com.google.gson.Gson;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.OuterFauna;
import org.realisticworldgen.fabric.fauna.OuterFaunaContent.Species;
import org.realisticworldgen.fabric.fauna.RareCoat;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One hand-painted sheet, ten independently baked rigs. No resource lookups during animation. */
public final class OuterFaunaRenderer extends MobRenderer<OuterFauna,OuterFaunaRenderer.State,OuterFaunaRenderer.Model> {
    private static final Identifier SKIN = Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, "textures/entity/outer_fauna.png");

    static void register() {
        Sheet sheet;
        try (var stream = OuterFaunaRenderer.class.getResourceAsStream("/cheesefries-mobs/outer_fauna.model.json")) {
            if (stream == null) throw new IllegalStateException("Missing outer fauna models");
            sheet = new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), Sheet.class);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        for (var species : Species.values()) {
            var layer = new ModelLayerLocation(species.id, "main");
            var rig = Rig.of(species);
            ModelLayerRegistry.registerModelLayer(layer, () -> sheet.bake(rig));
            EntityRenderers.register(ENTITY_RENDERER, species.type, ctx -> new OuterFaunaRenderer(ctx, layer, rig));
        }
    }

    private OuterFaunaRenderer(EntityRendererProvider.Context context, ModelLayerLocation layer, Rig rig) {
        super(context, new Model(context.bakeLayer(layer), rig), rig.species.type.getWidth() * .35F);
    }

    static final class State extends LivingEntityRenderState {
        float charge, time;
        int tint;
    }

    @Override public State createRenderState() { return new State(); }
    @Override public Identifier getTextureLocation(State s) { return SKIN; }
    @Override protected int getModelTint(State s) { return s.tint; }
    @Override public void extractRenderState(OuterFauna mob, State s, float partial) {
        super.extractRenderState(mob, s, partial);
        s.charge = mob.charge(partial);
        s.time = s.ageInTicks + (mob.getId() & 63);
        s.tint = !RareCoat.present(mob.getUUID()) ? 0xFFFFFFFF
                : mob.species.nether ? 0xFFC181FF : 0xFFF791AA;
    }

    // Y of each pivot above its own floor. The offsets between groups on the printed sheet
    // have no effect on the game-space positions of their parts.
    private record Rig(Species species, String name, float height) {
        static Rig of(Species species) {
            return switch (species) {
                case PYRE_WISP -> new Rig(species,"ember",3);
                case FURNACE_MAW -> new Rig(species,"crab",3.2F);
                case GEODE_MIMIC -> new Rig(species,"gem",2);
                case SOUL_LANTERN -> new Rig(species,"lamp",6);
                case BASALT_SENTINEL -> new Rig(species,"stone",5);
                case VEILWING -> new Rig(species,"ray",2);
                case ASTRAL_BELL -> new Rig(species,"jelly",6);
                case CHORUS_ORACLE -> new Rig(species,"oracle",4.5F);
                case RIFT_BOUND -> new Rig(species,"riftbound",4);
                case STAR_WEAVER -> new Rig(species,"rift",2);
            };
        }
    }

    private record Box(float[] from, int[] size, int[] uv, float inflate) {}
    private record Node(String name, String parent, float[] pivot, float[] rotation, List<Box> boxes) {}
    private record Texture(int width, int height) {}
    private record Sheet(Texture texture, List<Node> parts) {
        LayerDefinition bake(Rig rig) {
            var mesh = new MeshDefinition();
            Map<String, PartDefinition> children = new HashMap<>();
            Map<String, float[]> pivots = new HashMap<>();
            for (var part : parts) {
                boolean root = part.parent == null;
                if (root ? !part.name.equals(rig.name) : !children.containsKey(part.parent)) continue;
                var parent = root ? mesh.getRoot() : children.get(part.parent);
                var center = part.pivot;
                var above = root ? center : pivots.get(part.parent);
                var angles = part.rotation;
                var pose = PartPose.offsetAndRotation(center[0] - above[0], root ? 24 - rig.height : above[1] - center[1],
                        center[2] - above[2], -angles[0]*Mth.DEG_TO_RAD, angles[1]*Mth.DEG_TO_RAD, -angles[2]*Mth.DEG_TO_RAD);
                var cubes = CubeListBuilder.create();
                for (var box : part.boxes) {
                    cubes.texOffs(box.uv[0], box.uv[1]).addBox(box.from[0] - center[0],
                            center[1] - box.from[1] - box.size[1], box.from[2] - center[2],
                            box.size[0], box.size[1], box.size[2], new CubeDeformation(box.inflate));
                }
                children.put(part.name, parent.addOrReplaceChild(part.name, cubes, pose));
                pivots.put(part.name, center);
            }
            if (!children.containsKey(rig.name)) throw new IllegalStateException("Missing rig " + rig.name);
            return LayerDefinition.create(mesh, texture.width, texture.height);
        }
    }

    static final class Model extends EntityModel<State> {
        private final ModelPart body;
        private final Species species;
        private static final float[] FLOAT = {0,.23F,.44F,.51F,.37F,.11F,-.18F,-.34F,-.29F,-.16F};
        private static final float[] SNAP = {0,.88F,1,.70F,.37F,.14F,.04F,0,0,0};
        private static final float[] FLUTTER = {-46,-14,24,46,32,8,-34,-53};
        private static final float[] SOAR = {-14,-6,3,13,18,17,11,2,-7,-15,-19,-18};
        private static final float[] WALK = {-19,-14,-6,7,15,19,13,5,-8,-16};

        Model(ModelPart root, Rig rig) {
            super(root);
            this.body = root.getChild(rig.name);
            this.species = rig.species;
        }

        private static float key(float time, float[] track) {
            int index = Mth.floor(time);
            return Mth.lerp(time-index, track[index % track.length], track[(index+1) % track.length]);
        }

        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float time = s.time;
            float drift = key(time*.25F,FLOAT);
            float step = key(s.walkAnimationPos*.98F,WALK)*Math.min(1,s.walkAnimationSpeed*3)*Mth.DEG_TO_RAD;
            float yaw = Math.clamp(s.yRot,-24F,24F)*Mth.DEG_TO_RAD;
            if (species.flying) body.y += drift;
            switch (species) {
                case PYRE_WISP -> {
                    body.zRot += .23F * drift;
                    body.getChild("flare").yScale += .36F * key(time*.72F,SNAP);
                    body.getChild("sparkL").zRot += .36F * key(time*.53F,FLOAT);
                    body.getChild("sparkR").zRot -= .38F * key(time*.51F+3,FLOAT);
                }
                case FURNACE_MAW -> {
                    body.getChild("lid").xRot -= (.53F + .12F * drift) * s.charge;
                    body.getChild("armL").xRot -= step + s.charge * .23F;
                    body.getChild("armR").xRot += step - s.charge * .23F;
                }
                case GEODE_MIMIC -> {
                    float open = s.charge * .48F + .08F * Math.abs(step);
                    body.getChild("spire").y -= open;
                    body.getChild("shardL").zRot -= open;
                    body.getChild("shardR").zRot += open;
                }
                case SOUL_LANTERN -> {
                    body.zRot += drift * .21F;
                    body.getChild("hoop").yRot = yaw;
                    body.getChild("soul").xRot = key(time*.47F,FLOAT) * .45F;
                    body.getChild("soul2").zRot = key(time*.43F+2,FLOAT) * .51F;
                }
                case BASALT_SENTINEL -> {
                    body.getChild("rune").yRot = yaw;
                    body.getChild("bootL").xRot += step;
                    body.getChild("bootR").xRot -= step;
                    body.getChild("guardL").xRot -= step + s.charge;
                    body.getChild("guardR").xRot += step - s.charge;
                }
                case VEILWING -> {
                    float arc = key(time*.34F,SOAR) * Mth.DEG_TO_RAD;
                    body.getChild("rayL").zRot += arc;
                    body.getChild("rayR").zRot -= arc;
                    body.getChild("tail").xRot += key(time*.34F+2,SOAR) * .012F;
                    body.getChild("halo").yRot += .45F * drift;
                }
                case ASTRAL_BELL -> {
                    float pulse = key(time*.3125F,SNAP);
                    body.xScale = body.zScale = 1 + .11F*pulse;
                    body.yScale = 1 - .15F*pulse;
                    body.getChild("veil").xRot += drift * .55F;
                    body.getChild("veil2").zRot -= drift * .55F;
                }
                case CHORUS_ORACLE -> {
                    body.yRot += yaw * .6F;
                    body.getChild("bud").yScale = .55F + s.charge * .45F;
                    body.getChild("roots").xRot += step;
                    body.getChild("roots2").zRot -= step;
                }
                case RIFT_BOUND -> {
                    body.y += drift - .7F;
                    body.getChild("mask").yRot = yaw;
                    body.getChild("gripL").xRot += step - s.charge;
                    body.getChild("gripR").xRot -= step + s.charge;
                }
                case STAR_WEAVER -> {
                    float beat = key(time*.91F,FLUTTER) * Mth.DEG_TO_RAD;
                    body.getChild("riftL").zRot = beat;
                    body.getChild("riftR").zRot = -beat;
                    body.getChild("needle").xRot += drift * .48F;
                }
            }
        }
    }
}
