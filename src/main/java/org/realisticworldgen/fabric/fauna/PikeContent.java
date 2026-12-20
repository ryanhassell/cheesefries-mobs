package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import org.realisticworldgen.fabric.FoodRules;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.RiverEntityCurrent;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.OtterPrey;
import org.realisticworldgen.planet.PlanetModel;

/** MORE FAUNA MF-B18 (design/more-fauna/pike.md 4 and 7). The pike's entity type, its spawn egg, its two foods and its bucket, and
 *  the lines that put it in the game: the registry, the river's push on it, the otter's meal and the stock's row. {@link
 *  MoreFaunaContent}'s pike slot calls {@link #register()} and {@link #registerAttributes()}, one line each.
 *
 *  The type is MISC (the stock puts it down; vanilla's spawner never rolls for it: no biome lists it, so it has no {@code
 *  registerSpawns}). It stays dark until its install card lists it in {@link MoreFaunaContent#LIVE}: the stock row is joined to the
 *  table by {@link MoreFaunaRows#liveRows()}, and its egg and foods are in no creative tab until then. Until MF-A18 draws its own
 *  sprites the item models are vanilla's salmon ones (stand-ins; nothing new is drawn here). */
public final class PikeContent {
    private PikeContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .75 by .3 at scale 1 (pike.md 3); the SCALE attribute (rolled .70 to 1.30) grows or shrinks both. */
    public static final EntityType<Pike> PIKE=EntityType.Builder.of(Pike::new,MobCategory.MISC)
            .sized(PikeRules.WIDTH,PikeRules.HEIGHT).eyeHeight(.15F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("pike")));
    public static final Item PIKE_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("pike_spawn_egg"))).spawns(PIKE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Food (pike.md 7): raw 2 and .1 as a raw salmon, cooked 6 and .8 as a cooked salmon. */
    public static final Item RAW_PIKE=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("raw_pike")))
            .food(FoodRules.plain(2, .1F)));
    public static final Item COOKED_PIKE=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("cooked_pike")))
            .food(FoodRules.plain(6, .8F)));
    /** Vanilla's own mob bucket: the fish comes back as it left (its SCALE too), and a bucketed one stays. */
    public static final Item BUCKET_OF_PIKE=new MobBucketItem(PIKE,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_pike"))).stacksTo(1));

    /** The stock row's id and the animal's id (they are one: {@code MoreFaunaContent.live("pike")}). */
    public static final String ID="pike";

    /** The column rule (pike.md 4), built from existing helpers only: thermal {@link PikeRules#COLDEST} to {@link PikeRules#WARMEST}
     *  and (a pond column, or a river bank with no RUN current within reach), the painted turtle's construction. */
    public static boolean pikeColumn(PlanetModel planet,int x,int z) {
        double thermal=MobSpawns.thermal(planet,x,z);
        if(thermal<PikeRules.COLDEST||thermal>PikeRules.WARMEST) return false;
        boolean pond=MobSpawns.pondColumn(planet,x,z);
        boolean bank=!pond&&MobSpawns.riverBankClause(planet.column(x,z));
        return PikeRules.column(thermal,pond,bank,bank&&MobSpawns.runWithin(planet,x,z));
    }

    /** Called from the pike slot of {@code MoreFaunaContent.register()}. */
    static void register() {
        // Idempotent: a test that boots the registries and then calls MoreFaunaContent.register() again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("pike"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("pike"),PIKE);
        Registry.register(BuiltInRegistries.ITEM,id("pike_spawn_egg"),PIKE_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("raw_pike"),RAW_PIKE);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_pike"),COOKED_PIKE);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_pike"),BUCKET_OF_PIKE);
        // Dark until the install card lists it: nothing of it shows in a creative tab before.
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(PIKE_SPAWN_EGG);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(BUCKET_OF_PIKE);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            if(MoreFaunaContent.live(ID)) {entries.accept(RAW_PIKE);entries.accept(COOKED_PIKE);}
        });
        // An egg or a bucket puts it in any water; the stock has its own rules (the row).
        SpawnPlacements.register(PIKE,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Pike::checkSpawnRules);
        // Open-water fish: the river carries it at the perch's coupling.
        RiverEntityCurrent.registerCoupling(entity->entity instanceof Pike?PikeRules.COUPLING:Double.NaN);
        // An otter that catches one holds THIS raw pike in its jaws; what it feeds is the food web's number.
        OtterPrey.registerRaw(FoodWeb.PIKE,RAW_PIKE,PikeRules.OTTER_EAT_TICKS);
        // The stock row (live or dark) sees the type.
        MoreFaunaRows.bind(ID,PIKE);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(PIKE,Pike.createAttributes());
    }
}
