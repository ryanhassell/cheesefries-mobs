package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.Heightmap;

/** R401, R202. The sugar glider: registration, and the two-layer spawn R202 asks for.
 *
 *  The COARSE layer is a biome list, which is all vanilla's spawner can be told, and it is the warm wooded biomes: the
 *  jungles, the cherry grove, the flowering and dark forests, the mangroves and the treed savanna, which between them
 *  are the game's stand-in for eucalypt woodland and subtropical broadleaf. The FINE layer is the real rule and is read
 *  from the planet model at the column --
 *  {@link org.realisticworldgen.fabric.mob.MobSpawns#gliderWoodColumn}: above the sea, not flooded, warm, and wet
 *  enough to carry a closed canopy -- plus the one thing a column cannot answer, which is whether there is actually a
 *  TRUNK here. An animal that spends its whole life off the ground must not be put down in a clearing.
 *
 *  <h2>Why a colony is rolled and not an animal</h2>
 *  R401 says finding one usually means finding a colony, and a spawn group of one would make that false in the only
 *  place it can be made true. So the roll is three to six, which is a den's worth, and the weight is low: they are not
 *  a common animal, they are a LOCAL one -- a wood either has a colony in it or it has none. */
public final class GliderContent {
    private GliderContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** R334. A HAND'S LENGTH OF ANIMAL with as much tail again behind it, and four texels high at the shoulder. The
     *  box is wide for its height because the box has to hold the membrane and the tail, not just the body: a glider
     *  in a glide is nearly all span, and a collision box that fitted the body would let it pass through a trunk it
     *  visibly hit. A CREATURE and not an ambient one -- a colony a player has spent a week taming must not be
     *  despawned out from under them. Cut to .62 of its first size with the model (SugarGliderRenderer.SIZE) after the
     *  user found it "too big to be cute". */
    public static final EntityType<SugarGlider> SUGAR_GLIDER=EntityType.Builder.of(SugarGlider::new,MobCategory.CREATURE)
            .sized(.34F,.25F).eyeHeight(.19F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("sugar_glider")));

    public static final Item SUGAR_GLIDER_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("sugar_glider_spawn_egg"))).spawns(SUGAR_GLIDER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** A colony's worth per roll, and a low weight, because a wood has a colony or it has nothing. */
    static final int WEIGHT=8,LEAST=3,MOST=6;

    /** The coarse filter: the game's warm wooded biomes. The model's own rule narrows this hard. */
    static final java.util.List<ResourceKey<Biome>> GLIDER_WOODS=java.util.List.of(
            Biomes.JUNGLE,Biomes.SPARSE_JUNGLE,Biomes.BAMBOO_JUNGLE,
            Biomes.CHERRY_GROVE,Biomes.FLOWER_FOREST,Biomes.FOREST,Biomes.DARK_FOREST,
            Biomes.MANGROVE_SWAMP,Biomes.SAVANNA,Biomes.WOODED_BADLANDS);

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("sugar_glider"),SUGAR_GLIDER);
        Registry.register(BuiltInRegistries.ITEM,id("sugar_glider_spawn_egg"),SUGAR_GLIDER_SPAWN_EGG);
        // ON_GROUND with the no-leaves heightmap: they are spawned at the foot of a tree and climb it themselves,
        // rather than being placed in a canopy they would then have no reason to have got to.
        SpawnPlacements.register(SUGAR_GLIDER,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                SugarGlider::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(SUGAR_GLIDER_SPAWN_EGG));
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(SUGAR_GLIDER,SugarGlider.createAttributes());
    }
    public static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(GLIDER_WOODS),MobCategory.CREATURE,SUGAR_GLIDER,
                WEIGHT,LEAST,MOST);
    }
    /** Named so a test can hold the spawner entry without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData gliderSpawn() {
        return new MobSpawnSettings.SpawnerData(SUGAR_GLIDER,
                net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
