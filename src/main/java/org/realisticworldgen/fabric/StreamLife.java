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
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** R301, R365, R225, R302, R202. THE TWO ANIMALS OF A WOODED STREAM, and everything they leave in it.
 *
 *  They are registered together because they are one place: R301's beaver dams the headwaters and R365's otter works
 *  the whole drainage, and a player who finds a beaver pond finds otters sliding into it. Nothing is shared between
 *  the animals themselves -- different models, different gaits, different goals -- but the country, the blocks and
 *  the census are one thing and belong in one class, the way {@link PackIceLife} and {@link CragLife} do.
 *
 *  <h2>The spawn is in two layers, as R202 asks</h2>
 *  The coarse layer is a biome list, which is all vanilla's spawner machinery can be told. The FINE layer is the real
 *  rule and is read from the planet model at the column:
 *  {@link org.realisticworldgen.fabric.mob.MobSpawns#beaverValleyColumn} -- unfrozen, boreal-to-temperate, wooded
 *  valley floor ON A SMALL STREAM, where "small" is the reach's own discharge -- and
 *  {@link org.realisticworldgen.fabric.mob.MobSpawns#otterBankColumn}, which is the fresh margin a heron feeds on with
 *  a wood on it. The census measures the second, because the first is a list of names and the second is the world.
 *
 *  <h2>What the blocks are for</h2>
 *  Every one of them is something an animal DID, left at block scale as R302 asks:
 *  <ul>
 *  <li>{@link #GNAWED_STUMP} -- a trunk half cut through, and then the pointed stump;</li>
 *  <li>{@link WorldgenContent#WOOD_CHIPS} -- the litter under it, which burn;</li>
 *  <li>{@link #BEAVER_DAM} -- the wall, which holds a real pond up and drains it when it is broken;</li>
 *  <li>{@link #BEAVER_LODGE} -- the mound with the doorway under water, and {@link #BEAVER_LODGE_VENT} its crown, where
 *      the colony lives as bees live in a hive;</li>
 *  <li>{@link #BRANCH_RAFT} -- the winter store moored beside it;</li>
 *  <li>{@link #DROWNED_WOOD} -- the grey dead timber standing in the pond, which outlasts the colony;</li>
 *  <li>{@link #MUD_CHUTE} -- the otter's worn slide, which a player can use;</li>
 *  <li>{@link #OTTER_HOLT} -- the hole under the bank they live in.</li>
 *  </ul> */
public final class StreamLife {
    private StreamLife() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    // ---------------------------------------------------------------- the animals

    /** R301, R334. A metre nose to rump with the paddle again behind it, and eleven texels high: heavy, low and long.
     *  A CREATURE, not an ambient one -- a colony must not be despawned out from under a player who has come back the
     *  next day to see how far the dam has got, which is the whole of what R301 promises. */
    public static final EntityType<Beaver> BEAVER=EntityType.Builder.of(Beaver::new,MobCategory.CREATURE)
            .sized(.95F,.72F).eyeHeight(.5F).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("beaver")));
    /** R365, R334. Longer and far lighter than the beaver, and lower: a metre and a bit of animal, four hands high. */
    public static final EntityType<RiverOtter> RIVER_OTTER=EntityType.Builder.of(RiverOtter::new,MobCategory.CREATURE)
            .sized(.8F,.55F).eyeHeight(.42F).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("river_otter")));

    public static final Item BEAVER_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("beaver_spawn_egg"))).spawns(BEAVER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    public static final Item RIVER_OTTER_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("river_otter_spawn_egg"))).spawns(RIVER_OTTER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    // ---------------------------------------------------------------- what they leave in the world

    /** R301. The gnawed trunk and the pointed stump. Wood's own strength and sound: it is a tree, half cut. */
    public static final GnawedStumpBlock GNAWED_STUMP=new GnawedStumpBlock(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK,id("gnawed_stump")))
            .mapColor(MapColor.WOOD).strength(1.6F).sound(BlockSoundSets.WOOD).noOcclusion());
    /** R301. The dam. Harder than the wood it is made of, because it is packed with mud, and NOT so hard that a
     *  player cannot open it: the whole repair behaviour depends on a player being able to knock a hole in it. */
    public static final BeaverDamBlock BEAVER_DAM=new BeaverDamBlock(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK,id("beaver_dam")))
            .mapColor(MapColor.DIRT).strength(2.0F).sound(BlockSoundSets.WOOD).randomTicks());
    /** BV-3. The cap: a bundle of sticks on the crest (BeaverDamCapBlock), decoration and never a course. Sticks' strength. */
    public static final BeaverDamCapBlock BEAVER_DAM_CAP=new BeaverDamCapBlock(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK,id("beaver_dam_cap")))
            .mapColor(MapColor.WOOD).strength(1.0F).sound(BlockSoundSets.WOOD).noOcclusion());
    /** R301. The lodge: the same material, a little tougher, because it is a metre of packed stick and mud. */
    public static final BeaverLodgeBlock BEAVER_LODGE=new BeaverLodgeBlock(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK,id("beaver_lodge")))
            .mapColor(MapColor.DIRT).strength(2.6F).sound(BlockSoundSets.WOOD));
    /** RL-19a. The lodge's doorway: the lodge's own stuff, always under water, nothing places it yet (RL-19b does). */
    public static final BeaverLodgeEntranceBlock BEAVER_LODGE_ENTRANCE=new BeaverLodgeEntranceBlock(BeaverLodgeEntranceBlock.lodgeProperties()
            .setId(ResourceKey.create(Registries.BLOCK,id("beaver_lodge_entrance"))));
    /** R301, from play: "beaver dams should behave like beehives". The lodge's crown, where the colony lives and what a
     *  player harvests. The wall's own strength: it is the same sticks, left loose. */
    public static final BeaverLodgeVentBlock BEAVER_LODGE_VENT=new BeaverLodgeVentBlock(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK,id("beaver_lodge_vent")))
            .mapColor(MapColor.WOOD).strength(2.0F).sound(BlockSoundSets.WOOD));
    /** The beavers kept in a lodge, as bees are kept in a hive. */
    public static final net.minecraft.world.level.block.entity.BlockEntityType<BeaverLodgeBlockEntity> LODGE_ENTITY=
            new net.minecraft.world.level.block.entity.BlockEntityType<>(BeaverLodgeBlockEntity::new,java.util.Set.of(BEAVER_LODGE_VENT));
    /** R301. The winter store, floating beside the lodge. */
    public static final BranchRaftBlock BRANCH_RAFT=new BranchRaftBlock(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK,id("branch_raft")))
            .mapColor(MapColor.WOOD).strength(.6F).sound(BlockSoundSets.WOOD).noOcclusion());
    /** R301. The grey dead timber. Brittle: it has been standing in water for years. */
    public static final DrownedWoodBlock DROWNED_WOOD=new DrownedWoodBlock(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK,id("drowned_wood")))
            .mapColor(MapColor.STONE).strength(1.4F).sound(BlockSoundSets.WOOD));
    /** R365. The otter's slide. Ice's own friction, mud's own sound. */
    public static final MudChuteBlock MUD_CHUTE=new MudChuteBlock(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK,id("mud_chute")))
            .mapColor(MapColor.TERRACOTTA_BROWN).strength(.6F).sound(BlockSoundSets.MUD)
            .friction(MudChuteBlock.SLIP));
    /** R365. The hole in the bank. */
    public static final OtterHoltBlock OTTER_HOLT=new OtterHoltBlock(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK,id("otter_holt")))
            .mapColor(MapColor.DIRT).strength(.7F).sound(BlockSoundSets.ROOTED_DIRT).noOcclusion());
    /** R365, from play: "the river otters should do the same beehive like behavior". The holt keeps its family, on the
     *  same housing the beavers' lodge uses ({@link org.realisticworldgen.fabric.mob.Lodging}). */
    public static final net.minecraft.world.level.block.entity.BlockEntityType<OtterHoltBlockEntity> HOLT_ENTITY=
            new net.minecraft.world.level.block.entity.BlockEntityType<>(OtterHoltBlockEntity::new,java.util.Set.of(OTTER_HOLT));

    /** R301, R302. Castoreum: the scent mark, and the one way a player tells an animal in this mod where to work. */
    public static final Item CASTOREUM=new CastoreumItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("castoreum"))).stacksTo(16));

    // ---------------------------------------------------------------- how many, and where

    /** BEAVERS ARE FEW AND THEY COME IN COLONIES. One roll puts two or three on a stream, which is a colony; the
     *  weight is low because the fine rule already narrows them to the valley floors of small streams and a second
     *  filter on top of that would produce a world with beavers in the code and none in it. */
    static final int BEAVER_WEIGHT=8,BEAVER_LEAST=2,BEAVER_MOST=3;
    /** OTTERS TRAVEL IN FAMILIES: R365 says they fish in family groups, so they are rolled in twos and threes too,
     *  and they are commoner than beavers because their water is every bank rather than the headwaters. */
    static final int OTTER_WEIGHT=12,OTTER_LEAST=2,OTTER_MOST=4;

    /** The coarse filter for the beaver: the wooded biomes with streams in them, boreal to temperate broadleaf. */
    static final java.util.List<ResourceKey<Biome>> WOODED_VALLEYS=java.util.List.of(
            Biomes.TAIGA,Biomes.OLD_GROWTH_PINE_TAIGA,Biomes.OLD_GROWTH_SPRUCE_TAIGA,
            Biomes.FOREST,Biomes.BIRCH_FOREST,Biomes.OLD_GROWTH_BIRCH_FOREST,Biomes.DARK_FOREST,
            Biomes.FLOWER_FOREST,Biomes.WINDSWEPT_FOREST,Biomes.GROVE,Biomes.SWAMP);
    /** The coarse filter for the otter: the same wooded country plus the wetlands and rivers through it. */
    static final java.util.List<ResourceKey<Biome>> OTTER_WATERS=RiverWaterClasses.withClasses(java.util.List.of(
            Biomes.RIVER,Biomes.SWAMP,Biomes.MANGROVE_SWAMP,Biomes.TAIGA,Biomes.OLD_GROWTH_PINE_TAIGA,
            Biomes.OLD_GROWTH_SPRUCE_TAIGA,Biomes.FOREST,Biomes.BIRCH_FOREST,Biomes.OLD_GROWTH_BIRCH_FOREST,
            Biomes.DARK_FOREST,Biomes.FLOWER_FOREST,Biomes.MEADOW,Biomes.PLAINS));

    // ---------------------------------------------------------------- registration

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("beaver"),BEAVER);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("river_otter"),RIVER_OTTER);
        Registry.register(BuiltInRegistries.ITEM,id("beaver_spawn_egg"),BEAVER_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("river_otter_spawn_egg"),RIVER_OTTER_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("castoreum"),CASTOREUM);
        SpawnPlacements.register(BEAVER,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Beaver::checkSpawnRules);
        SpawnPlacements.register(RIVER_OTTER,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                RiverOtter::checkSpawnRules);
        var stump=block("gnawed_stump",GNAWED_STUMP);
        var dam=block("beaver_dam",BEAVER_DAM);
        var cap=block("beaver_dam_cap",BEAVER_DAM_CAP);
        var lodge=block("beaver_lodge",BEAVER_LODGE);
        var vent=block("beaver_lodge_vent",BEAVER_LODGE_VENT);
        var entrance=block("beaver_lodge_entrance",BEAVER_LODGE_ENTRANCE);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id("beaver_lodge"),LODGE_ENTITY);
        var raft=block("branch_raft",BRANCH_RAFT);
        var drowned=block("drowned_wood",DROWNED_WOOD);
        var chute=block("mud_chute",MUD_CHUTE);
        var holt=block("otter_holt",OTTER_HOLT);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id("otter_holt"),HOLT_ENTITY);
        org.realisticworldgen.fabric.mob.Lodging.register();
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            entries.accept(BEAVER_SPAWN_EGG);entries.accept(RIVER_OTTER_SPAWN_EGG);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(entries->{
            entries.accept(stump);entries.accept(drowned);
            entries.accept(chute);entries.accept(holt);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(entries->{
            entries.accept(dam);entries.accept(cap);entries.accept(lodge);entries.accept(vent);entries.accept(raft);entries.accept(entrance);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(entries->entries.accept(CASTOREUM));
    }
    /** Attributes and biome spawner lists reach vanilla's own tables, so they are the initializer's and never
     *  {@link WorldgenContent}'s, which the in-memory tests call without mixins. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(BEAVER,Beaver.createAttributes());
        FabricDefaultAttributeRegistry.register(RIVER_OTTER,RiverOtter.createAttributes());
    }
    public static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(WOODED_VALLEYS),MobCategory.CREATURE,BEAVER,
                BEAVER_WEIGHT,BEAVER_LEAST,BEAVER_MOST);
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(OTTER_WATERS),MobCategory.CREATURE,RIVER_OTTER,
                OTTER_WEIGHT,OTTER_LEAST,OTTER_MOST);
    }
    /** Named so a test can hold the spawner entries the biome lists give without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData beaverSpawn() {
        return new MobSpawnSettings.SpawnerData(BEAVER,net.minecraft.util.valueproviders.UniformInt.of(BEAVER_LEAST,BEAVER_MOST));
    }
    public static MobSpawnSettings.SpawnerData otterSpawn() {
        return new MobSpawnSettings.SpawnerData(RIVER_OTTER,net.minecraft.util.valueproviders.UniformInt.of(OTTER_LEAST,OTTER_MOST));
    }
    private static BlockItem block(String name,Block block) {
        Registry.register(BuiltInRegistries.BLOCK,id(name),block);
        var item=new BlockItem(block,new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id(name)))
                .useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM,id(name),item);item.registerBlocks(Item.BY_BLOCK,item);
        return item;
    }
}
