package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.BaskGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Senses;
import org.realisticworldgen.fabric.mob.SentinelGoal;
import org.realisticworldgen.fabric.mob.Sett;
import org.realisticworldgen.fabric.mob.SettGoal;
import org.realisticworldgen.planet.Ecoregions;
import org.realisticworldgen.planet.PlanetModel;

import java.util.function.Predicate;

/** MORE FAUNA MF-B8 (design/more-fauna/meerkat.md 3 to 5). The meerkat's entity type, spawn egg, registration, column rule and the
 *  RULES it hands to the shared goals ({@link SentinelGoal.Rules}, {@link SettGoal.Rules}, {@link Sett.Params}, {@link BaskGoal.Rules}).
 *  Called from {@link MoreFaunaContent} (one line under the {@code meerkat} slot in each of its three methods).
 *
 *  <p>NO {@code addSpawn}: a meerkat is CREATURE (every LandStock row is: LandStockTests pins it; the page said MISC) and stocked ({@code LandStock}'s {@code meerkat} row is the only spawner), the fennec's way, so
 *  {@link #registerSpawns()} adds to no biome list and no {@code SpawnTableTests} row is owed. The animal stays DARK until its install
 *  card lists {@code meerkat} in {@link MoreFaunaContent#LIVE}: the stock row is gated by {@code LandStock} itself and the egg is
 *  offered in the creative tab only while {@link MoreFaunaContent#live} says so. */
public final class MeerkatContent {
    private MeerkatContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    public static final String ID="meerkat";

    /** 3: .2 wide, .25 tall (D-MF2-5, the run's floor of .2); health 4, speed .3; eyes at .2. */
    public static final float WIDE=.2F,TALL=.25F,EYES=.2F;
    public static final EntityType<Meerkat> MEERKAT=EntityType.Builder.of(Meerkat::new,MobCategory.CREATURE)
            .sized(WIDE,TALL).eyeHeight(EYES).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
    public static final Item MEERKAT_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("meerkat_spawn_egg"))).spawns(MEERKAT).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The land stock's row (4): most 8, all at once, groups of 4 to 8 within 3 blocks of the first, put down 24 to 40 away. */
    public static final int STOCK_MOST=8,STOCK_AT_ONCE=8,STOCK_GROUP_MIN=4,STOCK_GROUP_MAX=8,STOCK_SPREAD=3;

    // ---------------------------------------------------------------- the ground and the column rule

    /** Where a warren's holes are and a meerkat digs: vanilla sand, red sand, coarse dirt, dirt, grass block, rooted dirt. */
    public static final Predicate<BlockState> WARREN_GROUND=s->s.is(Blocks.SAND)||s.is(Blocks.RED_SAND)||s.is(Blocks.COARSE_DIRT)
            ||s.is(Blocks.DIRT)||s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.ROOTED_DIRT);

    /** Pure half of the column rule: grazed thornveld ground ({@code MobSpawns.grazedGrasslandColumn}) in the HOT_THORN or WARM_SCRUB zone. */
    public static boolean meerkat(boolean grazed,Ecoregions.Zone zone) {
        return grazed&&(zone==Ecoregions.Zone.HOT_THORN||zone==Ecoregions.Zone.WARM_SCRUB);
    }
    /** The column rule on the planet model: between the desert edge and closed canopy, warm, dry, in Thornland or Scrubland. */
    public static boolean meerkatColumn(PlanetModel planet,int blockX,int blockZ) {
        if(!MobSpawns.grazedGrasslandColumn(planet,blockX,blockZ)) return false;
        var zone=planet.ecoregions().at(blockX,blockZ,planet.column(blockX,blockZ)).zone();
        return meerkat(true,zone);
    }
    /** The block half: air at the cell and above, a warren-ground top block, no fluid, then the column rule. */
    public static boolean inMeerkatCountry(LevelAccessor level,BlockPos pos) {
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()) return false;
        if(!WARREN_GROUND.test(level.getBlockState(pos.below()))) return false;
        if(!level.getFluidState(pos).isEmpty()||!level.getFluidState(pos.below()).isEmpty()) return false;
        var planet=MobSpawns.planet(level);
        return planet!=null&&meerkatColumn(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- the warren (5.1 item 3)

    /** The warren's site rule (the shared {@link Sett} with the meerkat's parameters): ground holes only, a level 7 x 7 (the eight rim points
     *  within 1 block), no water within 2, NO OTHER MOUTH WITHIN 20, and 4 to 6 holes 2 to 4 blocks from the centre, at least 2 apart. */
    public static Sett.Params warrenParams() {
        return new Sett.Params().faces(Sett.FaceKind.GROUND).reach(24,4).waterClear(2).spacing(20).mouths(4,6).ring(2,4,2).flat(true,3,1);
    }
    /** Finds a warren near {@code from}, or null (run once and kept). */
    public static Sett.Site warrenSite(Sett.Ground ground,BlockPos from,RandomSource random) {
        return Sett.find(ground,warrenParams(),from,random);
    }

    // ---------------------------------------------------------------- the rules it hands the shared goals

    /** The post (5.1 item 1): one per warren on the warren centre ({@code POST}), a fed adult by day, the highest standable top within 6, a
     *  shift of 400 to 900 ticks and no rest, the 28-block lookout, the call at fear .8, an alarm pose of 24 ticks, one call per entity per
     *  200 ticks unless it comes 4 nearer. */
    public static SentinelGoal.Rules sentinelRules() {
        return new SentinelGoal.Rules(LooseSpots.POST,m->m instanceof Meerkat k?k.warrenCentre():null,
                m->m instanceof Meerkat k&&k.mayStandWatch(),6,Meerkat::standable,400,900,0,0,
                new Senses.Perception(28,330,20,8,false),.8F,24,200,4);
    }
    /** The go-under (5.1 item 2): holes are HIDE claims at 2 each; under on fear .6 or told within 40 ticks, at night and in rain; sinks in 6
     *  ticks; under at least 100 ticks and until fear is below .25; then a PEEK of 40 to 80 ticks at sink .6. */
    public static SettGoal.Rules settRules() {
        return new SettGoal.Rules(LooseSpots.HIDE,LooseSpots.HIDE_CAPACITY).fear(.6F,.25F,40).sink(6,6,20).peek(40,80,.6F)
                .minUnder(100).rain(true).speeds(1.0,1.7);
    }
    /** The morning sun row: warren ground, the first 2500 ticks of the day, 300 to 900 ticks. */
    public static BaskGoal.Rules baskRules() {
        return new BaskGoal.Rules(WARREN_GROUND,false,0,2500,300,900,1.0);
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. Returns early when the type is already registered (a content class is registered
     *  twice in some tests). */
    public static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),MEERKAT);
        Registry.register(BuiltInRegistries.ITEM,id("meerkat_spawn_egg"),MEERKAT_SPAWN_EGG);
        SpawnPlacements.register(MEERKAT,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Meerkat::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(MEERKAT_SPAWN_EGG);
        });
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(MEERKAT,Meerkat.createAttributes());
    }
    /** Called from {@link MoreFaunaContent#registerSpawns()}: nothing. A meerkat is put down by the land stock only (the fennec's way). */
    public static void registerSpawns() {}
}
