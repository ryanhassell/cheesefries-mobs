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
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.BrowseHighGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Senses;
import org.realisticworldgen.fabric.mob.SentinelGoal;
import org.realisticworldgen.planet.PlanetModel;

/** LARGE FAUNA 2 LF2-B1 (giraffe.md 3, 4). The giraffe entity type, spawn egg, column rule and the RULES it hands the lookout.
 *
 *  <p>NO {@code addSpawn}: the giraffe is CREATURE and stocked ({@code LandStock}'s {@code giraffe} row is the only spawner: 5 / 5 / 3-5 / FLOCK /
 *  FAR, HEAVY, {@code When.ANY}); its own {@code SpawnPlacements} entry is the level side the stock asks ({@link #onGiraffeGround}: dry solid ground,
 *  {@link #CLEAR_OVERHEAD} clear blocks overhead). The column rule is LF2-G0's {@link MobSpawns#hotSavannaColumn}, wired to the row. */
public final class GiraffeContent {
    private GiraffeContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    public static final String ID="giraffe";

    /** 1.2 x 3.0 (the shoulder, giraffe.md 3); the eyes at 2.9 (the head is above the box: the model is 4.3 to the horn tips). */
    public static final float WIDE=Giraffe.WIDE,TALL=Giraffe.TALL,EYES=2.9F;
    public static final EntityType<Giraffe> GIRAFFE=EntityType.Builder.of(Giraffe::new,MobCategory.CREATURE)
            .sized(WIDE,TALL).eyeHeight(EYES).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
    public static final Item GIRAFFE_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("giraffe_spawn_egg"))).spawns(GIRAFFE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The land stock row: most 5, 5 at once, groups of 3 to 5 within the flock spread of the first, put down far (24 to 40). */
    public static final int STOCK_MOST=5,STOCK_AT_ONCE=5,STOCK_GROUP_MIN=3,STOCK_GROUP_MAX=5;
    /** Blocks of air a giraffe needs over its feet where it is put down (the head stands 4.3 up). */
    public static final int CLEAR_OVERHEAD=5;

    // ---------------------------------------------------------------- the column rule

    /** The hot belt is band 4 of {@code Ecoregions.Zone} (the same read {@code LargeFaunaTwoColumns} makes). */
    public static final int HOT_BAND=4;
    /** Pure half: hot grazed savanna ({@code MobSpawns.hotSavannaColumn}), or a termite-mound savanna in the hot band. */
    public static boolean giraffe(boolean hotSavanna,boolean moundSavanna,int zoneBand) {
        return hotSavanna||(moundSavanna&&zoneBand==HOT_BAND);
    }
    /** The row whole domain, on the planet model: {@link MobSpawns#hotSavannaColumn} or ({@link MobSpawns#moundSavannaColumn} and the hot zone). */
    public static boolean giraffeColumn(PlanetModel planet,int blockX,int blockZ) {
        if(MobSpawns.hotSavannaColumn(planet,blockX,blockZ)) return true;
        if(!MobSpawns.moundSavannaColumn(planet,blockX,blockZ)) return false;
        return planet.ecoregions().at(blockX,blockZ,planet.column(blockX,blockZ)).zone().band==HOT_BAND;
    }
    /** The level side: dry solid ground, {@link #CLEAR_OVERHEAD} clear blocks over it, then the column rule. */
    public static boolean onGiraffeGround(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        for(int i=0;i<CLEAR_OVERHEAD;i++) if(!level.getBlockState(pos.above(i)).isAir()) return false;
        var under=level.getBlockState(pos.below());
        if(!under.isSolid()||under.getFluidState().is(FluidTags.WATER)) return false;
        return giraffeColumn(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- the lookout

    /** The giraffe lookout (giraffe.md 5): the herd one watch ({@code POST}, on the herd grid cell), a grown awake animal that is not busy, NO post
     *  search ({@code look} 0: it watches from where it stands), a shift of 600 to 1200 ticks and a rest of 200, the 32-block view, the call at fear .8, a
     *  pose of 40 ticks, one call per entity per 200 ticks unless it comes 6 nearer. */
    public static SentinelGoal.Rules sentinelRules() {
        return new SentinelGoal.Rules(LooseSpots.POST,m->BrowseHighGoal.anchor(m.blockPosition()),m->m instanceof Giraffe g&&g.mayWatch(),0,
                (m,c)->true,600,1200,0,200,new Senses.Perception(32,300,24,12,false),.8F,40,200,6);
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@code BigFaunaContent.register()}. Returns early when the type is already registered. */
    public static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),GIRAFFE);
        Registry.register(BuiltInRegistries.ITEM,id("giraffe_spawn_egg"),GIRAFFE_SPAWN_EGG);
        SpawnPlacements.register(GIRAFFE,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Giraffe::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(GIRAFFE_SPAWN_EGG));
    }
    /** Called from {@code BigFaunaContent.registerAttributes()}. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(GIRAFFE,Giraffe.createAttributes());
    }
}
