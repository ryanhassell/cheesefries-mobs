package org.realisticworldgen.client;

import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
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
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.OuterFauna;
import org.realisticworldgen.fabric.fauna.OuterFaunaContent.Species;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Each creature has its own model and painted skin at 16 units per block.
 * Geometry, pivots and UVs are in the same units as the original Blockbench project.
 */
public final class OuterFaunaRenderer extends MobRenderer<OuterFauna,OuterFaunaRenderer.State,OuterFaunaRenderer.Model> {
    private final Identifier skin;

    static void register() {
        for (var species : Species.values()) {
            var layer = new ModelLayerLocation(species.id, "main");
            var rig = Rig.load(species);
            ModelLayerRegistry.registerModelLayer(layer, rig::bake);
            EntityRenderers.register(ENTITY_RENDERER, species.type(), ctx -> new OuterFaunaRenderer(ctx, layer, rig));
        }
    }

    private OuterFaunaRenderer(EntityRendererProvider.Context context, ModelLayerLocation layer, Rig rig) {
        super(context, new Model(context.bakeLayer(layer), rig), rig.species.type().getWidth() * .35F);
        skin = rig.skin();
        if (rig.species == Species.FURNACE_MAW) addLayer(new Hearth(this));
    }

    @Override protected AABB getBoundingBoxForCulling(OuterFauna mob, float partial) {
        return visualBounds(mob.species, super.getBoundingBoxForCulling(mob, partial), mob.getScale());
    }

    static AABB visualBounds(Species species, AABB box, float scale) {
        // Allow for the swept fin tips and raised guards at any body yaw.
        // EntityRenderer adds another half block on every face after this call.
        double radius = switch (species) {
            case VEILWING -> 30.0 / 16;
            case BASALT_SENTINEL -> 22.0 / 16;
            default -> 0;
        };
        double extra = radius * scale - .5 - box.getXsize() * .5;
        return extra > 0 ? box.inflate(extra, 0, extra) : box;
    }

    static final class State extends LivingEntityRenderState {
        float charge, time, heat;
    }

    @Override public State createRenderState() { return new State(); }
    @Override public Identifier getTextureLocation(State s) { return skin; }
    @Override public void extractRenderState(OuterFauna mob, State s, float partial) {
        super.extractRenderState(mob, s, partial);
        s.charge = mob.charge(partial);
        s.heat = mob.heat(partial);
        s.time = s.ageInTicks + (mob.getId() & 63);
    }

    // Two fixed faces of the crab root. Reuse the painted mouth and lower lip, not the shell.
    static final class Hearth extends RenderLayer<State, Model> {
        private final ModelPart embers = bake();
        private final Identifier texture;

        Hearth(OuterFaunaRenderer parent) { super(parent); texture = parent.skin; }

        static ModelPart bake() {
            var mesh = new MeshDefinition();
            // Mask only heat/flare texels. U increases to the left on both mirrored faces.
            var faces = CubeListBuilder.create().mirror();
            var front = java.util.EnumSet.of(Direction.NORTH);
            for (int[] rect : new int[][]{{80,12,2,1}, {79,13,4,1}, {78,14,6,2}, {79,16,2,1}}) {
                int u = rect[0], v = rect[1], width = rect[2];
                faces.texOffs(u, v).addBox(81 - u - width, 4.5F + v, -5.01F, width, rect[3], 0, front);
            }
            var top = java.util.EnumSet.of(Direction.DOWN);
            for (int[] row : new int[][]{{12,34,1}, {15,34,1}, {17,34,1}, {11,35,8},
                    {11,36,7}, {11,37,2}, {17,37,1}}) {
                int u = row[0], v = row[1], width = row[2];
                faces.texOffs(u - 1, v).addBox(14.5F - u - width, 19.99F, 29 - v, width, 0, 1, top);
            }
            mesh.getRoot().addOrReplaceChild("hearth", faces, PartPose.ZERO);
            return LayerDefinition.create(mesh, 128, 64).bakeRoot();
        }

        @Override public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, State s, float yaw, float pitch) {
            if (s.heat <= 0 || s.isInvisible) return;
            int lit = LightCoordsUtil.lightCoordsWithEmission(light, Math.round(14 * s.heat));
            if (lit != light) nodes.order(1).submitModelPart(embers, pose, RenderTypes.entityCutoutCull(MorphTextures.skin(s, texture)),
                    lit, getOverlayCoords(s, 0), null, 0xffffffff, s.outlineColor);
        }
    }

    record Rig(Species species, Sheet sheet) {
        // These bundled definitions are also used in Fauna. Bake a fresh mutable pose per view.
        private static final Map<Species, Rig> RIGS = new EnumMap<>(Species.class);

        static synchronized Rig load(Species species) {
            return RIGS.computeIfAbsent(species, Rig::read);
        }

        private static Rig read(Species species) {
            var path = "/cheesefries-mobs/outer_fauna/" + species.path + ".model.json";
            try (var stream = OuterFaunaRenderer.class.getResourceAsStream(path)) {
                if (stream == null) throw new IllegalStateException("Missing " + path);
                var sheet = new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), Sheet.class);
                if (!species.path.equals(sheet.name) || sheet.units_per_block != 16 || sheet.parts.isEmpty()) {
                    throw new IllegalStateException("Invalid native rig for " + species.path);
                }
                return new Rig(species, sheet);
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read " + path, e);
            }
        }

        Identifier skin() {
            return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, "textures/entity/outer_fauna/" + species.path + ".png");
        }

        LayerDefinition bake() { return sheet.bake(); }
    }

    record Box(float[] from, int[] size, int[] uv, float inflate) {}
    record Node(String name, String parent, float[] pivot, float[] rotation, List<Box> boxes) {}
    record Texture(int width, int height) {}
    record Sheet(String name, int units_per_block, Texture texture, List<Node> parts) {
        LayerDefinition bake() {
            var mesh = new MeshDefinition();
            Map<String, PartDefinition> children = new HashMap<>();
            Map<String, float[]> pivots = new HashMap<>();
            // The source uses absolute Y-up pivots from the feet. ModelPart is relative and Y-down.
            float[] origin = {0, 24, 0};
            for (var part : parts) {
                boolean root = part.parent == null;
                if (root != children.isEmpty() || children.containsKey(part.name) || (!root && !children.containsKey(part.parent))) {
                    throw new IllegalStateException("Bad part hierarchy in " + name + " at " + part.name);
                }
                var parent = root ? mesh.getRoot() : children.get(part.parent);
                var center = part.pivot;
                var above = root ? origin : pivots.get(part.parent);
                var angles = part.rotation == null ? new float[3] : part.rotation;
                var pose = PartPose.offsetAndRotation(center[0] - above[0], above[1] - center[1],
                        center[2] - above[2], -angles[0]*Mth.DEG_TO_RAD, angles[1]*Mth.DEG_TO_RAD, -angles[2]*Mth.DEG_TO_RAD);
                // The skin starts at the creature's +X edge. Match that winding even on
                // flat cutouts, or asymmetric wing tips paint the hinge at the wrong end.
                var cubes = CubeListBuilder.create().mirror();
                for (var box : part.boxes) {
                    cubes.texOffs(box.uv[0], box.uv[1]).addBox(box.from[0] - center[0],
                            center[1] - box.from[1] - box.size[1], box.from[2] - center[2],
                            box.size[0], box.size[1], box.size[2], new CubeDeformation(box.inflate));
                }
                children.put(part.name, parent.addOrReplaceChild(part.name, cubes, pose));
                pivots.put(part.name, center);
            }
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
        private static final float[] MARCH = {-28,-18,-6,6,18,28,18,6,-6,-18};
        private static final float[] WALK = {-19,-14,-6,7,15,19,13,5,-8,-16};

        Model(ModelPart root, Rig rig) {
            // Opposite faces of the zero-thickness membranes have separate paintings.
            super(root, net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
            this.body = root.getChild(rig.sheet.parts.getFirst().name);
            this.species = rig.species;
        }

        private static float key(float time, float[] track) {
            int index = Mth.floor(time);
            int start = Math.floorMod(index, track.length);
            return Mth.lerp(time-index, track[start], track[(start+1) % track.length]);
        }

        // Roll each solid boot onto its toe or heel. The roots also have a shorter raised toe.
        private static void plant(ModelPart foot, float turn, float lift, boolean root) {
            float sine = (float) Math.sin(turn);
            float cosine = (float) Math.cos(turn);
            float drop = root
                    ? Math.max(5.65F * cosine + 2 * Math.abs(sine), 5.45F * cosine + 3.65F * sine) - 5.65F
                    : 11.5F * cosine + (sine > 0 ? 4.75F : -3.25F) * sine - 11.5F;
            foot.xRot += turn;
            foot.y -= drop + lift;
        }

        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float time = s.time;
            float drift = key(time*.25F,FLOAT);
            float gait = s.walkAnimationPos*.98F;
            float stride = Math.min(1,s.walkAnimationSpeed*3);
            float step = key(gait,WALK)*stride*Mth.DEG_TO_RAD;
            float lift = key(gait+2.5F,WALK)*stride/19F;
            float yaw = Math.clamp(s.yRot,-24F,24F)*Mth.DEG_TO_RAD;
            if (species.flying) body.y += drift - 1;
            switch (species) {
                case PYRE_WISP -> {
                    body.zRot += .20F * drift;
                    // The updraft straightens the central flame and sweeps the side sparks up.
                    float liftSparks = s.heat * (.72F + drift * .16F);
                    var flare = body.getChild("flare");
                    flare.xRot = Mth.lerp(s.heat, flare.xRot - .19F * key(time*.72F,SNAP), .12F * drift);
                    body.getChild("coal").zRot += .21F * key(time*.65F,FLOAT) + s.heat * .23F;
                    body.getChild("sparkL").zRot += .39F * key(time*.53F,FLOAT) + liftSparks;
                    body.getChild("sparkR").zRot -= .39F * key(time*.51F+3,FLOAT) + liftSparks;
                }
                case FURNACE_MAW -> {
                    float open = (.39F + .08F * drift) * s.charge;
                    body.getChild("lid").xRot -= Mth.lerp(s.heat, open, .26F + .32F * drift);
                    var left = body.getChild("armL");
                    var right = body.getChild("armR");
                    left.xRot -= Mth.lerp(s.heat, step * .56F + s.charge * .14F, -.11F);
                    right.xRot -= Mth.lerp(s.heat, -step * .56F + s.charge * .14F, -.11F);
                    left.yRot += .16F * s.heat;
                    right.yRot -= .16F * s.heat;
                }
                case GEODE_MIMIC -> {
                    float open = s.charge * .37F + .08F * Math.abs(step);
                    body.getChild("spire").y -= open * 4;
                    body.getChild("shardL").zRot -= open;
                    body.getChild("shardR").zRot += open;
                    body.getChild("bud").xRot += .32F * open;
                }
                case SOUL_LANTERN -> {
                    // The pivot is at the crown of the hoop. Seat it against the rib while the lamp swings.
                    float hung = s.heat;
                    body.y -= hung * (1.84F + drift);
                    body.zRot += drift * Mth.lerp(hung, .13F, .052F);
                    body.getChild("hoop").yRot += Mth.lerp(hung, yaw, .53F);
                    body.getChild("soul").xRot += key(time*.47F,FLOAT) * Mth.lerp(hung, .53F, .15F);
                    body.getChild("soul2").xRot -= key(time*.43F+2,FLOAT) * Mth.lerp(hung, .55F, .15F);
                }
                case BASALT_SENTINEL -> {
                    body.getChild("rune").yRot += yaw;
                    // Vanilla advances the walk clock by the filtered speed (weight .4).
                    // Adding .6/.4 of that speed recovers the distance phase, even as we stop.
                    // Five keys per step at four clock units per block gives a 14.8-unit step.
                    // Start with level soles and reach full pitch near 0.038 blocks per tick.
                    float march = 2.5F + 1.35F * (s.walkAnimationPos + 1.5F * s.walkAnimationSpeed);
                    float pitch = key(march,MARCH) * Mth.DEG_TO_RAD;
                    float roll = pitch * Math.min(1, 6.5F * s.walkAnimationSpeed);
                    float rise = key(march+2.5F,MARCH) * stride / 28F;
                    float swing = pitch * (19F/28F) * stride;
                    plant(body.getChild("bootL"), roll, Math.max(0, -rise), false);
                    plant(body.getChild("bootR"), -roll, Math.max(0, rise), false);
                    body.getChild("guardL").xRot -= swing + .62F * s.charge;
                    body.getChild("guardR").xRot += swing - .62F * s.charge;
                }
                case VEILWING -> {
                    float arc = key(time*.34F,SOAR) * Mth.DEG_TO_RAD;
                    float tip = key(time*.34F-1.4F,SOAR) * .007F;
                    // Mantle over the obsidian. Lift the shoulders, curl the tips and trail the tail up.
                    float rest = s.charge;
                    arc = Mth.lerp(rest, arc, .60F + .05F * drift);
                    tip = Mth.lerp(rest, tip, -.34F);
                    body.y += rest * (.85F - .8F * drift);
                    body.getChild("rayL").zRot += arc;
                    body.getChild("rayR").zRot -= arc;
                    body.getChild("rayL").getChild("tipL").zRot += tip;
                    body.getChild("rayR").getChild("tipR").zRot -= tip;
                    body.getChild("tail").xRot += key(time*.34F+2,SOAR) * .011F + .32F * rest;
                    body.getChild("halo").yRot += .39F * drift + .65F * rest;
                }
                case ASTRAL_BELL -> {
                    // The cap rises first, then the two banks of ribbons fan apart and trail behind.
                    float pulse = key(time*.3125F,SNAP);
                    body.y -= 1.12F * pulse;
                    body.xRot += drift * .1F;
                    body.getChild("veil").xRot += drift * .17F + .12F * pulse;
                    body.getChild("veil2").xRot -= drift * .18F + .12F * key(time*.3125F-1,SNAP);
                }
                case CHORUS_ORACLE -> {
                    body.yRot += yaw * .6F;
                    body.getChild("bud").y -= s.charge * .5F;
                    body.getChild("petal_r").zRot -= s.charge * .12F;
                    body.getChild("petal_l").zRot += s.charge * .12F;
                    plant(body.getChild("roots"), step, Math.max(0, lift)*.55F, true);
                    plant(body.getChild("roots2"), -step, Math.max(0, -lift)*.55F, true);
                }
                case RIFT_BOUND -> {
                    body.y += drift - .7F;
                    body.getChild("mask").yRot += yaw;
                    body.getChild("gripL").xRot += step - s.charge * .4F;
                    body.getChild("gripR").xRot -= step + s.charge * .4F;
                }
                case STAR_WEAVER -> {
                    float beat = key(time*.91F,FLUTTER) * .0115F;
                    // Bow over the crown, keeping a shallow raised wingbeat and curling the needle up.
                    float bow = s.charge;
                    body.xRot += bow * .27F;
                    body.y -= bow * .8F;
                    float stroke = Mth.lerp(bow, beat, .39F + beat * .34F);
                    body.getChild("riftL").zRot += stroke;
                    body.getChild("riftR").zRot -= stroke;
                    body.getChild("needle").xRot += drift * .48F + bow * .31F;
                    body.getChild("plumeL").yRot += drift * .22F + bow * .32F;
                    body.getChild("plumeR").yRot -= drift * .22F + bow * .32F;
                }
            }
        }
    }
}
