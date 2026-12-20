package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** MORE FAUNA MF-B16 (design/more-fauna/cuttlefish.md 4). The common cuttlefish's entity type and spawn egg, its column rules and the
 *  lines that put it in the game, all behind {@link MoreFaunaContent#live(String)}: the registry entry and the spawn placement are
 *  always there (a dark animal is still a registered type), but its stock row ({@link MoreFaunaRows}) and its egg's tab entry only
 *  exist once its install card lists it.
 *
 *  <p>The type is MISC like the octopus and every stocked small animal: vanilla's spawner never rolls for it (no biome lists it; the
 *  stock does, so there is no {@code addSpawn} and {@code registerSpawns} has nothing to do). No bucket, no food, no new item: it drops
 *  an ink sac and, rarely, bone meal (its cuttlebone). */
public final class CuttlefishContent {
    private CuttlefishContent() {}
    private static final String ID="cuttlefish";
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .45 by .2: cod-sized (the swimmer rule: a body under a block long takes a width about its length; Z3: a low body takes the .2 floor). */
    public static final EntityType<Cuttlefish> CUTTLEFISH=EntityType.Builder.of(Cuttlefish::new,MobCategory.MISC)
            .sized(.45F,.2F).eyeHeight(.12F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
    public static final Item CUTTLEFISH_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id(ID+"_spawn_egg"))).spawns(CUTTLEFISH).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    // ---------------------------------------------------------------- the column rule (the pure form is CuttlefishRules.cuttleBed)

    /** The column rule on the planet model: sea 2 to 24 deep, thermal .05 to .40, over a sand, silt, clay, organic or gravel bed. */
    public static boolean cuttleBedColumn(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        double depth=planet.config.seaLevel()-column.height();
        if(depth<CuttlefishRules.CUTTLE_LEAST||depth>CuttlefishRules.CUTTLE_MOST) return false;
        return CuttlefishRules.cuttleBed(depth,MobSpawns.thermal(planet,blockX,blockZ),column.sediment());
    }
    /** The block half: water here, the column rule, and a bed at most eight down that is soft (sand, red sand, mud, clay, gravel), rock, or
     *  grown with seagrass or kelp. */
    public static boolean inCuttleBed(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null||!level.getFluidState(pos).is(FluidTags.WATER)) return false;
        if(!cuttleBedColumn(planet,pos.getX(),pos.getZ())) return false;
        var bed=CuttlefishRules.readBed(level,pos,CuttlefishRules.READ_DOWN);
        if(bed==null) return false;
        var state=bed.state();
        return Flounder.softBed(state)||MobSpawns.rockBlock(state)||state.is(Blocks.MUD)||state.is(Blocks.CLAY)||bed.weed()
                ||MobSpawns.inSeagrass(level,pos);
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. Returns early when the type is already registered (some tests register twice). */
    public static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),CUTTLEFISH);
        Registry.register(BuiltInRegistries.ITEM,id(ID+"_spawn_egg"),CUTTLEFISH_SPAWN_EGG);
        if(MoreFaunaContent.live(ID))
            CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(CUTTLEFISH_SPAWN_EGG));
        // Put on a bed by the stock (Spot.BED); an egg may put it in any water.
        SpawnPlacements.register(CUTTLEFISH,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Cuttlefish::checkSpawnRules);
        MoreFaunaRows.bind(ID,CUTTLEFISH);
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}. */
    public static void registerAttributes() {FabricDefaultAttributeRegistry.register(CUTTLEFISH,Cuttlefish.createAttributes());}
}
