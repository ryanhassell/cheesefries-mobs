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
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.IceShelves;
import org.realisticworldgen.planet.PlanetModel;

/** R362, pkg/penguin2. THE TWO PENGUINS, and where each lives.
 *
 *  THEY DO NOT SHARE A BEACH. Both take the cold end of the shared seabird band -- the pelican takes the warm end and the
 *  gannet the middle, so a player sailing a meridian meets them in order -- and within the cold they split by GROUND:
 *  <ul>
 *  <li>the ADELIE on ICE-FREE ROCK: a low stony shore or a snowy one, standing on stone or shingle, over a cold
 *      productive sea ({@link #adelieCoastColumn}). A pebble nest has to be made of pebbles.</li>
 *  <li>the EMPEROR on the SEA ICE itself: the frozen sea -- {@link org.realisticworldgen.planet.Freezing}'s own line,
 *      the one that puts a lid on the ocean -- over a shelf shallow enough to be fast ice, with productive water under
 *      it ({@link #emperorIceColumn}). It is the one bird in the world that breeds on the frozen sea in the winter.</li>
 *  </ul>
 *  Both IN A CROWD: an Adelie colony needs somebody to steal a pebble from, and an emperor colony needs somebody to
 *  huddle with. */
public final class PenguinContent {
    private PenguinContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** Upright and knee high on a player: narrow, tall for its bulk. */
    public static final EntityType<AdeliePenguin> ADELIE_PENGUIN=EntityType.Builder.of(AdeliePenguin::new,MobCategory.CREATURE)
            .sized(.55F,.95F).eyeHeight(.82F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("adelie_penguin")));
    /** The biggest penguin there is: waist high on a player and more, a column nineteen units tall. */
    public static final EntityType<EmperorPenguin> EMPEROR_PENGUIN=EntityType.Builder.of(EmperorPenguin::new,MobCategory.CREATURE)
            .sized(.7F,1.25F).eyeHeight(1.1F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("emperor_penguin")));
    public static final Item ADELIE_PENGUIN_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("adelie_penguin_spawn_egg"))).spawns(ADELIE_PENGUIN).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    public static final Item EMPEROR_PENGUIN_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("emperor_penguin_spawn_egg"))).spawns(EMPEROR_PENGUIN).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static final int ADELIE_WEIGHT=12,ADELIE_LEAST=6,ADELIE_MOST=12;
    // Chunk generation can place the full group. Match the ten-bird stock target on ocean ice.
    static final int EMPEROR_WEIGHT=10,EMPEROR_LEAST=8,EMPEROR_MOST=10;
    /** The coarse filters: the cold rocky shores, and the frozen sea. The column rules do the real placing. */
    static final java.util.List<ResourceKey<Biome>> COLD_SHORES=java.util.List.of(Biomes.SNOWY_BEACH,Biomes.STONY_SHORE);
    static final java.util.List<ResourceKey<Biome>> FROZEN_SEA=java.util.List.of(Biomes.FROZEN_OCEAN,Biomes.DEEP_FROZEN_OCEAN);
    /** How deep the sea under an emperor colony on FAST ICE may be: fast ice is one winter's freezing held to the coast
     *  by nothing but itself, and out over the abyss it breaks up and goes to sea with the colony on it. It is asked of
     *  fast ice ONLY -- see {@link #emperorIceColumn}, where the ice of a shelf is not asked it. */
    public static final int FAST_ICE_DEEPEST=MobSpawns.FAST_ICE_DEEPEST;

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("adelie_penguin"),ADELIE_PENGUIN);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("emperor_penguin"),EMPEROR_PENGUIN);
        Registry.register(BuiltInRegistries.ITEM,id("adelie_penguin_spawn_egg"),ADELIE_PENGUIN_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("emperor_penguin_spawn_egg"),EMPEROR_PENGUIN_SPAWN_EGG);
        SpawnPlacements.register(ADELIE_PENGUIN,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                AdeliePenguin::checkSpawnRules);
        // NOT ON_GROUND: vanilla's plain ice lets nothing but a polar bear spawn on it, and plain ice is the lid on the
        // frozen sea -- so the emperor's own rule, which asks for exactly that ice, is the whole test.
        SpawnPlacements.register(EMPEROR_PENGUIN,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                EmperorPenguin::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            entries.accept(ADELIE_PENGUIN_SPAWN_EGG);
            entries.accept(EMPEROR_PENGUIN_SPAWN_EGG);
        });
    }
    public static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(COLD_SHORES),MobCategory.CREATURE,ADELIE_PENGUIN,
                ADELIE_WEIGHT,ADELIE_LEAST,ADELIE_MOST);
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(FROZEN_SEA),MobCategory.CREATURE,EMPEROR_PENGUIN,
                EMPEROR_WEIGHT,EMPEROR_LEAST,EMPEROR_MOST);
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(ADELIE_PENGUIN,AdeliePenguin.createAttributes());
        FabricDefaultAttributeRegistry.register(EMPEROR_PENGUIN,EmperorPenguin.createAttributes());
    }

    /** THE ADELIE'S COAST: the cold seabird strand -- low shore over a productive cold sea -- and a STONY or snowy shore
     *  rather than a sandy one, because an Adelie breeds on bare rock and shingle and builds its nest of it. */
    public static boolean adelieCoastColumn(PlanetModel planet,int blockX,int blockZ) {
        return MobSpawns.adelieCoastColumn(planet,blockX,blockZ);
    }
    /** THE EMPEROR'S ICE: ice over the frozen sea, with a shoal in the cold water under it -- an emperor feeds under the
     *  ice it breeds on -- and the sea under it no deeper than {@link #FAST_ICE_DEEPEST} WHERE THE ICE IS FAST ICE.
     *
     *  TWO KINDS OF ICE AND ONE OF THEM IS NOT ANCHORED TO ANYTHING. Fast ice is a single winter's freezing held to the
     *  coast, and the depth clause is the whole of what keeps a colony off it where it would break out and drift away:
     *  over the abyss there is nothing to hold it. An ICE SHELF is not that. It is the seaward end of the land's own ice
     *  sheet, tens of metres thick, and it is there next winter and the one after whatever the sea beneath it does --
     *  which is exactly why the emperors of the Ross and the Brunt breed on the shelf rather than on the floe. Asking a
     *  shelf column how deep the water under it is asks the wrong question of the wrong ice: a shelf FLOATS, so by
     *  definition the sea under it is deeper than its own draft, and the deeper it is the more securely the shelf is a
     *  shelf rather than a grounded plain. R395's rule holds the shelf to floating over most of itself now, and that one
     *  clause was refusing 1.35 million of MEDIUM's 3.23 million standable shelf columns and all but 6 of 103 of SMALL's
     *  shelf edge for being what a shelf is.
     *
     *  What is still asked of a shelf column is everything that is actually about the bird: that the column is sea and
     *  not land and that its water freezes ({@link MobSpawns#frozenSeaColumn}), and that there is a shoal in the cold
     *  water for it to feed in. Standing on it is the spawn rule's own business ({@link EmperorPenguin#checkSpawnRules}
     *  asks for firn or ice underfoot), and a shelf's plain is firn. */
    public static boolean emperorIceColumn(PlanetModel planet,int blockX,int blockZ) {
        if(!MobSpawns.frozenSeaColumn(planet,blockX,blockZ)) return false;
        if(!MobSpawns.shoalWater(planet,blockX,blockZ,-1.0,MobSpawns.SEA_COLD)) return false;
        // Only deep, productive water needs the floating shelf exception. Looking up
        // a shelf on ordinary fast ice can build a whole shelf layout on the spawn tick.
        boolean deep=planet.config.seaLevel()-planet.column(blockX,blockZ).height()>FAST_ICE_DEEPEST;
        return !deep||shelfIce(planet,blockX,blockZ);
    }
    /** Whether an ice shelf's own plain covers a column: the floating ice, not its apron over the land and not a berg
     *  adrift, neither of which is a place a colony spends a winter. */
    private static boolean shelfIce(PlanetModel planet,int blockX,int blockZ) {
        var a=IceShelves.of(planet).at(blockX,blockZ);
        return a!=null&&a.part()==IceShelves.Part.SHELF;
    }
}
