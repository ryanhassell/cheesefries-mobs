package org.realisticworldgen.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.animal.parrot.ParrotModel;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.entity.MushroomCowRenderer;
import net.minecraft.client.renderer.entity.SnowGolemRenderer;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.CommonColors;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.equine.Variant;
import net.minecraft.world.entity.animal.fish.Salmon;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.panda.Panda;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;
import org.realisticworldgen.fabric.fauna.FieldMarks;

import java.util.Locale;

/** One per open book. Only render data is created. No client mobs, spawning or world ticks. */
public final class VanillaFaunaPreview {
    static final float OPENING_PITCH = 10;
    private static final float TILT = (float) Math.toRadians(-OPENING_PITCH);
    private static final float COS_TILT = (float) Math.cos(TILT);
    private static final float SIN_TILT = (float) Math.sin(TILT);
    private Selection selected;

    public void clear() {
        selected = null;
    }

    // The skin widget always submits opaque white. The glass frog gets its translucent
    // body tint from its living renderer, independently of the selected coat.
    static boolean usesRenderer(String species) {
        return species != null && (species.startsWith("minecraft_") || species.equals("glass_frog"));
    }

    /** Absolute GUI bounds. Yaw in degrees, with zero facing the reader. */
    public boolean draw(GuiGraphicsExtractor g, String species, String form,
                        int x, int y, int width, int height, float yaw) {
        return draw(g,species,form,x,y,width,height,yaw,Float.NaN);
    }

    boolean draw(GuiGraphicsExtractor g, String species, String form,
                 int x, int y, int width, int height, float yaw, float elevation) {
        var picture = picture(g,species,form,x,y,width,height,yaw,elevation);
        if (picture == null) return false;
        g.guiRenderState.addPicturesInPictureState(picture);
        return true;
    }

    GuiEntityRenderState picture(GuiGraphicsExtractor g, String species, String form,
                                 int x, int y, int width, int height, float yaw, float elevation) {
        if (width < 1 || height < 1 || !Float.isFinite(yaw)) return null;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        var choice = select(species, form);
        if (choice == null) return null;

        // Resolve the current renderer on each draw to follow resource reloads. GUI submission
        // is deferred, so do not share the mutable state with a previous frame or a second view.
        var renderer = mc.getEntityRenderDispatcher().getRenderer(choice.selector);
        if (renderer == null || !(renderer.createRenderState() instanceof LivingEntityRenderState state)) return null;
        if (!populate(state, choice, mc.level.registryAccess())) return null;
        if (state instanceof MushroomCowRenderState cow) {
            new BlockModelResolver(mc.getModelManager()).update(cow.mushroomModel,
                    cow.variant.getBlockState(), MushroomCowRenderer.BLOCK_DISPLAY_CONTEXT);
        } else if (state instanceof SnowGolemRenderState snowman) {
            new BlockModelResolver(mc.getModelManager()).update(snowman.headBlock,
                    Blocks.CARVED_PUMPKIN.defaultBlockState(), SnowGolemRenderer.BLOCK_DISPLAY_CONTEXT);
        }
        MorphTextures.capture(state, choice.palette);

        // The nautilus mouth is on the model's positive Z side.
        float angle = yaw % 360 - (state instanceof NautilusRenderState ? 180 : 0);
        state.bodyRot = 180 + angle;
        float tilt = tilt(elevation);
        var pitch = new Quaternionf().rotationX(tilt);
        var rotation = new Quaternionf().rotationZ((float) Math.PI).mul(pitch);
        var bounds = choice.bounds;
        state.lightCoords = net.minecraft.util.LightCoordsUtil.FULL_BRIGHT;
        return new GuiEntityRenderState(state,bounds.offset(angle,tilt),rotation,pitch,
                x,y,x+width,y+height,bounds.scale(width,height,tilt),g.scissorStack.peek());
    }

    record Selection(String species, String form, EntityRenderState selector,
                     String variant, String enumName, WildlifeMorphs.Palette palette, Bounds bounds) {}

    Selection select(String species, String form) {
        if (selected != null && selected.species.equals(species) && selected.form.equals(form)) return selected;
        selected = null;
        if (!usesRenderer(species) || form == null) return null;
        var forms = WildlifeMorphs.forms().get(species);
        if (forms == null || !forms.contains(form)) return null;
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(WildlifeMorphs.speciesId(species));
        if (type.isEmpty()) return null;
        var selector = new EntityRenderState();
        selector.entityType = type.get();
        var marks = FieldMarks.get(species, form);
        String variant = marks == null ? form : marks.host().equals("*") ? forms.getFirst() : marks.host();
        var enumName = variant.toUpperCase(Locale.ROOT);
        var bounds = bounds(species, enumName);
        if (bounds == null) return null;
        selected = new Selection(species, form, selector, variant, enumName,
                WildlifeMorphs.skinPalette(species, form), bounds);
        return selected;
    }

    // These registries are supplied by the server. Never retain holders or a world on the screen.
    private static <T> T variant(HolderLookup.Provider registries, ResourceKey<Registry<T>> registry, String name) {
        var key = ResourceKey.create(registry, Identifier.withDefaultNamespace(name));
        return registries.lookup(registry).flatMap(r -> r.get(key)).map(h -> h.value()).orElse(null);
    }

    static boolean populate(LivingEntityRenderState s, Selection choice, HolderLookup.Provider registries) {
        s.entityType = choice.selector.entityType;
        var dimensions = s.entityType.getDimensions();
        s.boundingBoxWidth = dimensions.width();
        s.boundingBoxHeight = dimensions.height();
        s.eyeHeight = dimensions.eyeHeight();
        s.isInWater = switch (choice.species) {
            case "minecraft_axolotl", "minecraft_cod", "minecraft_dolphin", "minecraft_glow_squid",
                    "minecraft_nautilus", "minecraft_pufferfish", "minecraft_salmon", "minecraft_squid",
                    "minecraft_tadpole", "minecraft_tropical_fish", "minecraft_turtle" -> true;
            default -> false;
        };
        var form = choice.variant;
        var name = choice.enumName;
        switch (s) {
            case AxolotlRenderState axolotl -> {
                axolotl.variant = Axolotl.Variant.valueOf(name);
                axolotl.inWaterFactor = 1;
                axolotl.idleUnderWaterAnimationState.start(0);
            }
            case BatRenderState bat -> {
                bat.ageInTicks = 1.5f;
                bat.flyAnimationState.start(0);
            }
            case BeeRenderState bee -> bee.hasStinger = true;
            case CatRenderState cat -> {
                var catVariant = variant(registries, Registries.CAT_VARIANT, form);
                if (catVariant == null) return false;
                cat.texture = catVariant.assetInfo(false).texturePath();
            }
            case ChickenRenderState chicken -> {
                chicken.variant = variant(registries, Registries.CHICKEN_VARIANT, form);
                return chicken.variant != null;
            }
            case CowRenderState cow -> {
                cow.variant = variant(registries, Registries.COW_VARIANT, form);
                return cow.variant != null;
            }
            case FoxRenderState fox -> fox.variant = Fox.Variant.valueOf(name);
            case FrogRenderState frog -> {
                var frogVariant = variant(registries, Registries.FROG_VARIANT, form);
                if (frogVariant == null) return false;
                frog.texture = frogVariant.assetInfo().texturePath();
            }
            case GlassFrogRenderer.State glass -> {
                glass.grounded = true;
                glass.ageInTicks = 8;
            }
            case GoatRenderState goat -> goat.hasLeftHorn = goat.hasRightHorn = true;
            case HorseRenderState horse -> horse.variant = Variant.valueOf(name);
            case LlamaRenderState llama -> {
                llama.variant = Llama.Variant.valueOf(name);
                llama.isTraderLlama = choice.species.equals("minecraft_trader_llama");
            }
            case MushroomCowRenderState cow -> cow.variant = MushroomCow.Variant.valueOf(name);
            case PandaRenderState panda -> panda.variant = Panda.Gene.valueOf(name);
            case ParrotRenderState parrot -> {
                parrot.variant = Parrot.Variant.valueOf(name);
                parrot.pose = ParrotModel.Pose.STANDING;
            }
            case PigRenderState pig -> {
                pig.variant = variant(registries, Registries.PIG_VARIANT, form);
                return pig.variant != null;
            }
            case PufferfishRenderState fish -> fish.puffState = 2;
            case RabbitRenderState rabbit -> rabbit.variant = Rabbit.Variant.valueOf(name);
            case SalmonRenderState salmon -> salmon.variant = Salmon.Variant.valueOf(name);
            case SheepRenderState sheep -> sheep.woolColor = DyeColor.valueOf(name);
            case SquidRenderState squid -> squid.tentacleAngle = .52f;
            case TropicalFishRenderState fish -> {
                fish.pattern = TropicalFish.Pattern.valueOf(name);
                fishColors(fish);
            }
            case WolfRenderState wolf -> {
                var wolfVariant = variant(registries, Registries.WOLF_VARIANT, form);
                if (wolfVariant == null) return false;
                wolf.texture = wolfVariant.adultInfo().wild().texturePath();
                wolf.tailAngle = .62831855f;
            }
            default -> { /* The normal adult standing pose is already supplied by the renderer. */ }
        }
        return true;
    }

    // The guide records tropical fish by pattern. Show a representative native dye pair for each.
    private static void fishColors(TropicalFishRenderState fish) {
        switch (fish.pattern) {
            case KOB -> dyes(fish, DyeColor.ORANGE, DyeColor.WHITE);
            case SUNSTREAK -> dyes(fish, DyeColor.BLUE, DyeColor.GRAY);
            case SNOOPER -> dyes(fish, DyeColor.GRAY, DyeColor.RED);
            case DASHER -> dyes(fish, DyeColor.CYAN, DyeColor.YELLOW);
            case BRINELY -> dyes(fish, DyeColor.LIME, DyeColor.LIGHT_BLUE);
            case SPOTTY -> dyes(fish, DyeColor.PINK, DyeColor.LIGHT_BLUE);
            case FLOPPER -> dyes(fish, DyeColor.GRAY, DyeColor.BLUE);
            case STRIPEY -> dyes(fish, DyeColor.ORANGE, DyeColor.GRAY);
            case GLITTER -> dyes(fish, DyeColor.WHITE, DyeColor.GRAY);
            case BLOCKFISH -> dyes(fish, DyeColor.PURPLE, DyeColor.YELLOW);
            case BETTY -> dyes(fish, DyeColor.RED, DyeColor.WHITE);
            case CLAYFISH -> dyes(fish, DyeColor.WHITE, DyeColor.RED);
        }
    }

    private static void dyes(TropicalFishRenderState fish, DyeColor base, DyeColor accent) {
        fish.baseColor = CommonColors.TEXTURE_TINT_COLORS.pick(base);
        fish.patternColor = CommonColors.TEXTURE_TINT_COLORS.pick(accent);
    }

    static float tilt(float degrees) {
        return Float.isFinite(degrees) ? (float)Math.toRadians(-FaunaStudyView.limitPitch(degrees)) : TILT;
    }

    // Projected bounds measured from the visible adult meshes in 26.4.1. Use the maximum
    // span over a full turn, including the camera tilt, so long tails and wings stay in view
    // without changing magnification. Shift the rotation axis to the midpoint of the mesh.
    record Bounds(float width, float height, float centerY, float centerZ) {
        float scale(int w, int h) {
            return .92f * Math.min(w / width, h / height);
        }

        float scale(int w, int h, float tilt) {
            if (tilt == TILT) return scale(w,h);
            // At 10 degrees each vertex is bounded by y*cos(10) +/- radius*sin(10).
            // Project that interval at the requested tilt. Only depth beyond the measured
            // allowance needs more room. The full-turn width bounds twice every radius.
            float ratio = (float)Math.cos(tilt) / COS_TILT;
            float extra = Math.max(0f,Math.abs((float)Math.sin(tilt)) + ratio*SIN_TILT);
            return .92f * Math.min(w/width,h/(height*ratio + width*extra));
        }

        Vector3f offset(float angle) { return offset(angle,TILT); }

        Vector3f offset(float angle, float tilt) {
            double radians = Math.toRadians(angle);
            float middle = tilt == TILT ? centerY : centerY * ((float)Math.cos(tilt)/COS_TILT);
            float sin = tilt == TILT ? SIN_TILT : (float)Math.sin(tilt);
            return new Vector3f(-centerZ * (float) Math.sin(radians),
                    middle - sin * centerZ * (float) Math.cos(radians), 0);
        }
    }

    private static Bounds bounds(String species, String variant) {
        return switch (species) {
            case "glass_frog" -> new Bounds(0.804f, 0.386f, 0.128f, 0.039f);
            case "minecraft_allay" -> new Bounds(0.892f, 0.730f, 0.277f, 0.232f);
            case "minecraft_armadillo" -> new Bounds(1.158f, 0.786f, 0.328f, -0.020f);
            case "minecraft_axolotl" -> new Bounds(1.760f, 0.909f, 0.342f, 0.242f);
            case "minecraft_bat" -> new Bounds(1.209f, 0.772f, 0.538f, 0.141f);
            case "minecraft_bee" -> new Bounds(1.267f, 0.990f, 0.498f, -0.057f);
            case "minecraft_camel" -> new Bounds(2.905f, 3.190f, 1.354f, -0.563f);
            case "minecraft_cat" -> new Bounds(1.750f, 0.798f, 0.311f, 0.222f);
            case "minecraft_chicken" -> variant.equals("COLD")
                    ? new Bounds(0.910f, 1.087f, 0.505f, -0.063f)
                    : new Bounds(0.839f, 1.018f, 0.464f, -0.125f);
            case "minecraft_cod" -> new Bounds(0.946f, 0.438f, 0.139f, 0.219f);
            case "minecraft_copper_golem" -> new Bounds(0.929f, 1.562f, 0.731f, -0.031f);
            case "minecraft_cow" -> switch (variant) {
                case "WARM" -> new Bounds(1.733f, 1.823f, 0.772f, -0.156f);
                case "COLD" -> new Bounds(1.845f, 1.778f, 0.747f, -0.172f);
                default -> new Bounds(1.733f, 1.806f, 0.763f, -0.156f);
            };
            case "minecraft_dolphin" -> new Bounds(2.333f, 0.966f, 0.351f, 0.187f);
            case "minecraft_donkey" -> new Bounds(2.241f, 2.218f, 0.978f, -0.166f);
            case "minecraft_fox" -> new Bounds(1.842f, 0.890f, 0.387f, 0.225f);
            case "minecraft_frog" -> new Bounds(1.532f, 0.678f, 0.206f, 0.016f);
            case "minecraft_glow_squid", "minecraft_squid" -> new Bounds(1.856f, 2.151f, -0.193f, 0.000f);
            case "minecraft_goat" -> new Bounds(1.675f, 1.800f, 0.780f, -0.214f);
            case "minecraft_happy_ghast" -> new Bounds(6.005f, 6.477f, 1.226f, 0.239f);
            case "minecraft_horse" -> new Bounds(2.834f, 2.588f, 1.129f, -0.210f);
            case "minecraft_iron_golem" -> new Bounds(1.752f, 2.812f, 1.313f, -0.141f);
            case "minecraft_llama", "minecraft_trader_llama" -> new Bounds(1.790f, 2.437f, 1.086f, -0.188f);
            case "minecraft_mooshroom" -> new Bounds(2.615f, 2.764f, 1.259f, -0.043f);
            case "minecraft_mule" -> new Bounds(2.370f, 2.345f, 1.034f, -0.175f);
            case "minecraft_nautilus" -> new Bounds(1.807f, 1.422f, 0.555f, 0.291f);
            case "minecraft_ocelot" -> new Bounds(2.188f, 0.997f, 0.388f, 0.278f);
            case "minecraft_panda" -> new Bounds(2.544f, 1.689f, 0.639f, -0.313f);
            case "minecraft_parrot" -> new Bounds(0.621f, 0.958f, 0.462f, -0.064f);
            case "minecraft_pig" -> new Bounds(1.625f, 1.253f, 0.486f, -0.188f);
            case "minecraft_polar_bear" -> new Bounds(2.827f, 1.880f, 0.710f, -0.338f);
            case "minecraft_pufferfish" -> new Bounds(0.834f, 0.714f, 0.449f, 0.000f);
            case "minecraft_rabbit" -> new Bounds(1.034f, 1.131f, 0.499f, 0.122f);
            // Keep all three lengths on the same scale.
            case "minecraft_salmon" -> switch (variant) {
                case "SMALL" -> new Bounds(2.351f, 0.923f, 0.133f, 0.072f);
                case "LARGE" -> new Bounds(2.351f, 0.923f, 0.398f, 0.216f);
                default -> new Bounds(2.351f, 0.923f, 0.265f, 0.144f);
            };
            case "minecraft_sheep" -> new Bounds(1.649f, 1.644f, 0.690f, -0.133f);
            case "minecraft_skeleton_horse" -> new Bounds(2.576f, 2.353f, 1.026f, -0.191f);
            case "minecraft_sniffer" -> new Bounds(4.114f, 2.753f, 1.044f, -0.609f);
            case "minecraft_snow_golem" -> new Bounds(1.283f, 2.008f, 0.951f, 0.000f);
            case "minecraft_strider" -> new Bounds(2.204f, 1.915f, 0.890f, 0.000f);
            case "minecraft_sulfur_cube" -> new Bounds(0.795f, 0.691f, 0.286f, 0.000f);
            case "minecraft_tadpole" -> new Bounds(0.652f, 0.236f, 0.124f, 0.125f);
            case "minecraft_tropical_fish" -> TropicalFish.Pattern.valueOf(variant).base() == TropicalFish.Base.SMALL
                    ? new Bounds(0.761f, 0.502f, 0.216f, 0.188f)
                    : new Bounds(0.700f, 0.982f, 0.309f, 0.156f);
            case "minecraft_turtle" -> new Bounds(2.574f, 0.845f, 0.290f, 0.250f);
            case "minecraft_wolf" -> new Bounds(1.605f, 1.127f, 0.481f, 0.047f);
            default -> null;
        };
    }
}
