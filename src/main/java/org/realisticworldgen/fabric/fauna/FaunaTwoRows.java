package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.BlockRule;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Pool;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Rules;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Spot;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Species;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.season.FaunaClimate;
import org.realisticworldgen.planet.RiverFlowLaw.SpeedClass;

import java.util.List;

/** SMALL FAUNA 2.0.1 (SF2-1a). The 31 stock rows of programs 2 and 3, appended to program 1's table by the one
 *  {@code SmallFaunaStock.addRows} line. Every row is written in full with NO animal bound (its type slot is null until its
 *  card binds it from its own slot in {@link FaunaTwoContent}, so the stock skips it), and every habitat rule is a named stub of
 *  {@link FaunaTwoDomains} that SF2-1b points at the real rule.
 *
 *  Numbers are the ABUNDANCE ones (the design's appended section: they supersede 2.0.1's table): the shared pool of 80 split water
 *  48 / land 32, the sprite pools (ice worms 24, mole crabs 24, starfish 16), the crawler pool 30, flocks 3 within 64. Every type is
 *  MISC (ABUNDANCE: it retires the vanilla AMBIENT and WATER_AMBIENT rooms for them). A swarm, a cluster or a flock is one body,
 *  so its group is 1 and the count of its members is its own business.
 *
 *  Each row opens with {@code // SLOT <id> (SF2-<n>)}, separated by a blank line, so every animal card changes its own hunk. The
 *  type id of a row is the animal's registry path; the species id is the same. */
public final class FaunaTwoRows {
    private FaunaTwoRows() {}

    private static final MobCategory MC=MobCategory.MISC;

    private static Species row(String id,Pool pool,Spot spot,SmallFaunaStock.Domain domain,BlockRule accepts,BlockRule when,
                               int most,int atOnce,int groupMin,int groupMax) {
        return row(id,pool,spot,domain,accepts,when,most,atOnce,groupMin,groupMax,SmallFaunaStock.NEAREST,SmallFaunaStock.STOCK_RADIUS,0);
    }
    private static Species row(String id,Pool pool,Spot spot,SmallFaunaStock.Domain domain,BlockRule accepts,BlockRule when,
                               int most,int atOnce,int groupMin,int groupMax,int radiusMin,int radiusMax,int reach) {
        return new Species(id,id,MC,pool,spot,domain,accepts,when,most,atOnce,groupMin,groupMax,radiusMin,radiusMax,reach);
    }

    // ---------------------------------------------------------------- the time and season gates rows are written with

    /** The `when` gates: pure helpers a test calls, and the rules built on them. */
    public static final class Gate {
        private Gate() {}
        /** Where the week temperature comes from: the game reads {@link FaunaClimate}; a test hands a fake one. */
        @FunctionalInterface public interface WeekSource {double tWeek(ServerLevel level,BlockPos at);}
        public static final WeekSource CLIMATE=(level,at)->FaunaClimate.at(level,at).tWeek();

        /** Dormancy: the week is warm enough for the animal to be up (design 2.0.1: robin 2, hedgehog 5, snails 4, garter snake and
         *  mole crab 8, hummingbird 10, pond snail 2). */
        public static boolean weekOpen(double tWeek,double floor) {return tWeek>=floor;}
        public static BlockRule weekAtLeast(double floor) {return weekAtLeast(floor,CLIMATE);}
        public static BlockRule weekAtLeast(double floor,WeekSource source) {return (level,at)->weekOpen(source.tWeek(level,at),floor);}

        /** Dusk through dawn: the dark hours plus the half hour either side (clock 10800 to 1000 of the day). */
        public static boolean twilightOrNight(long clock) {long t=Math.floorMod(clock,24000L);return t<1000||t>=10800;}
        /** Day and the dusk that follows it (the burrowing owl): clock 0 to 13000. */
        public static boolean dayOrDusk(long clock) {return Math.floorMod(clock,24000L)<13000;}
        /** Ice worms (2.0.1, 2.18): the sun low or down (day clock 11000 to 23500, {@link IceWorm#dimClock}) or rain or snow, and a surface air of -7 to +5 C. */
        public static boolean iceWormOpen(boolean dim,double surfaceAirC) {return dim&&surfaceAirC>=-7&&surfaceAirC<=5;}

        public static final BlockRule DUSK_OR_NIGHT=(l,p)->twilightOrNight(l.getDefaultClockTime());
        public static final BlockRule DAY_OR_DUSK=(l,p)->dayOrDusk(l.getDefaultClockTime());
        public static final BlockRule RAINING=(l,p)->l.isRainingAt(p);
        /** Rain now or in the last 1200 ticks (the earthworm's wet-ground rule), or the dark hours. */
        public static final BlockRule WET_OR_NIGHT=(l,p)->WormRain.wet(l,p)||Rules.night(l);
        public static final BlockRule ICE_WORM=(l,p)->iceWormOpen(IceWorm.dim(l.getDefaultClockTime(),l.isRaining()),
                FaunaClimate.at(l,p).surfaceAirC());
        /** One look in {@code oneIn}: the mole's "1 look in 30". */
        public static BlockRule oneIn(int oneIn) {return (l,p)->l.getRandom().nextInt(oneIn)==0;}
        /** "More in rain": wet ground always passes, dry ground one look in {@code dryIn}. */
        public static BlockRule moreInRain(int dryIn) {return (l,p)->WormRain.wet(l,p)||l.getRandom().nextInt(dryIn)==0;}
        public static BlockRule and(BlockRule... rules) {
            return (l,p)->{for(var r:rules) if(!r.accepts(l,p)) return false;return true;};
        }
        public static BlockRule or(BlockRule a,BlockRule b) {return (l,p)->a.accepts(l,p)||b.accepts(l,p);}
    }

    // ---------------------------------------------------------------- the rows, in the order of the design's table

    /** The 31 rows: program 2's fifteen animals then program 3's fifteen (the snail is two types). */
    public static final List<Species> ROWS=List.of(

            // SLOT robin (SF2-10)
            row("robin",Pool.SHARED,Spot.LAND,FaunaTwoDomains::robinColumn,FaunaTwoDomains::inRobin,
                    Gate.and(Rules.DAY,Gate.weekAtLeast(Robin.ACTIVE_FROM),Gate.moreInRain(2)),4,1,1,2),

            // SLOT hedgehog (SF2-11)
            row("hedgehog",Pool.SHARED,Spot.LAND,FaunaTwoDomains::hedgeColumn,FaunaTwoDomains::inHedge,
                    Gate.and(Rules.NIGHT,Gate.weekAtLeast(Hedgehog.ACTIVE_FROM)),3,1,1,1),

            // SLOT mole (SF2-12): the surfacing mole, put where a molehill stands (it comes up out of the nearest); the virtual one that pushes molehills up needs no body
            row("mole",Pool.SHARED,Spot.LAND,FaunaTwoDomains::moleMeadowColumn,MoleWorks::hillNear,
                    Gate.and(Gate.oneIn(30),Gate.or(Rules.NIGHT,Gate.RAINING)),1,1,1,1,SmallFaunaStock.NEAREST,SmallFaunaStock.STOCK_RADIUS,48),

            // SLOT garden_snail (SF2-13)
            row("garden_snail",Pool.CRAWLERS,Spot.LAND,
                    (p,x,z)->FaunaTwoDomains.meadowColumn(p,x,z)||FaunaTwoDomains.hedgeColumn(p,x,z),
                    (l,p)->FaunaTwoDomains.inMeadow(l,p)||FaunaTwoDomains.inHedge(l,p),
                    Gate.and(Gate.WET_OR_NIGHT,Gate.weekAtLeast(4)),SmallFaunaBudget.CRAWLERS,3,1,3),

            // SLOT pond_snail (SF2-13)
            row("pond_snail",Pool.CRAWLERS,Spot.BED,MobSpawns::pondColumn,
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,1,3)&&Rules.flowBelow(l,p,SpeedClass.SLOW),
                    Gate.weekAtLeast(2),SmallFaunaBudget.CRAWLERS,2,1,3),

            // SLOT garter_snake (SF2-14)
            row("garter_snake",Pool.SHARED,Spot.LAND,FaunaTwoDomains::snakePondColumn,FaunaTwoDomains::inSnakePond,
                    Gate.and(Rules.DAY,Gate.weekAtLeast(8)),3,1,1,1),

            // SLOT kingfisher (SF2-15)
            row("kingfisher",Pool.SHARED,Spot.LAND,FaunaTwoDomains::kingfisherColumn,FaunaTwoDomains::inKingfisher,Rules.DAY,3,1,1,1),

            // SLOT hummingbird (SF2-16): the BLOOM flower within 8 is the block half of bloomColumn
            row("hummingbird",Pool.SHARED,Spot.LAND,(p,x,z)->FaunaTwoDomains.bloomColumn(p,x,z),FaunaTwoDomains::inBloom,
                    Gate.and(Rules.DAY,Gate.weekAtLeast(10)),4,1,1,1),

            // SLOT canyon_wren (SF2-17)
            row("canyon_wren",Pool.SHARED,Spot.LAND,FaunaTwoDomains::wrenWallColumn,FaunaTwoDomains::inWrenWall,Rules.DAY,3,1,1,1),

            // SLOT burrowing_owl (SF2-18): a colony of 2 to 4 forms from pairs
            row("burrowing_owl",Pool.SHARED,Spot.LAND,FaunaTwoDomains::owlGroundColumn,FaunaTwoDomains::inOwlGround,
                    Gate.DAY_OR_DUSK,6,2,1,2),

            row("barn_owl",Pool.SHARED,Spot.LAND,FaunaTwoDomains::meadowColumn,FaunaTwoDomains::inMeadow,
                    Gate.DUSK_OR_NIGHT,3,1,1,1),
            row("snowy_owl",Pool.SHARED,Spot.LAND,FaunaTwoDomains::ptarmiganColumn,FaunaTwoDomains::inPtarmigan,
                    Rules.ANY,3,1,1,1),

            // SLOT ptarmigan (SF2-19): winter coveys are bigger (4 to 6): the animal's own spawn data
            row("ptarmigan",Pool.SHARED,Spot.LAND,FaunaTwoDomains::ptarmiganColumn,FaunaTwoDomains::inPtarmigan,Rules.ANY,8,3,2,4),

            // SLOT swiftlet_flock (SF2-20): one entity per flock; by day one small roost flock now and then
            row("swiftlet_flock",Pool.FLOCKS,Spot.LAND,FaunaTwoDomains::swiftletCaveColumn,FaunaTwoDomains::inSwiftletCave,
                    Gate.or(Gate.DUSK_OR_NIGHT,Gate.oneIn(8)),SmallFaunaBudget.FLOCKS,1,1,1),

            row("macaw",Pool.FLOCKS,Spot.LAND,MacawSites::jungle,MacawSites::habitat,Rules.DAY,1,1,1,1),
            row("maleo",Pool.SHARED,Spot.LAND,MaleoGround::near,MaleoGround::habitat,Rules.DAY,4,2,2,2),
            row("puddling_butterflies",Pool.FLOCKS,Spot.LAND,ButterflySites::habitat,ButterflySites::accepts,
                    ButterflySites::sunny,1,1,1,1),
            row("rock_dove",Pool.FLOCKS,Spot.LAND,FaunaTwoDomains::wrenWallColumn,FaunaTwoDomains::inWrenWall,Rules.DAY,SmallFaunaBudget.FLOCKS,1,1,1),
            // SLOT bunting_flock (SF2-21)
            row("bunting_flock",Pool.FLOCKS,Spot.LAND,FaunaTwoDomains::buntingColumn,FaunaTwoDomains::inBunting,Rules.DAY,SmallFaunaBudget.FLOCKS,1,1,1),

            // SLOT krill_swarm (SF2-22): a patch is 3 to 6 swarms, put down one at a time
            row("krill_swarm",Pool.SHARED,Spot.WATER,FaunaTwoDomains::krillSeaColumn,FaunaTwoDomains::inKrillSea,Rules.ANY,8,3,1,1),

            // SLOT brine_shrimp_swarm (SF2-23)
            row("brine_shrimp_swarm",Pool.SHARED,Spot.WATER,FaunaTwoDomains::brineWaterColumn,FaunaTwoDomains::inBrineWater,Rules.ANY,8,2,1,1),

            // SLOT ice_worm (SF2-24)
            row("ice_worm",Pool.ICE_WORMS,Spot.LAND,FaunaTwoDomains::iceWormColumn,FaunaTwoDomains::inIceWorm,Gate.ICE_WORM,
                    SmallFaunaBudget.ICE_WORMS,6,3,6),

            // SLOT mole_crab (SF2-25)
            row("mole_crab",Pool.MOLE_CRABS,Spot.LAND,FaunaTwoDomains::swashColumn,FaunaTwoDomains::inSwash,Gate.weekAtLeast(8),
                    SmallFaunaBudget.MOLE_CRABS,6,3,6),

            // SLOT starfish (SF2-26)
            row("starfish",Pool.STARFISH,Spot.BED,
                    (p,x,z)->FaunaTwoDomains.tidePoolColumn(p,x,z)||FaunaTwoDomains.rockySeabedColumn(p,x,z),
                    (l,p)->FaunaTwoDomains.inTidePool(l,p)||FaunaTwoDomains.inRockySeabed(l,p),Rules.ANY,SmallFaunaBudget.STARFISH,4,1,2),

            // SLOT seahorse (SF2-27)
            row("seahorse",Pool.SHARED,Spot.WATER,FaunaTwoDomains::seagrassColumn,FaunaTwoDomains::inSeagrass,Rules.ANY,6,2,1,2),

            // SLOT sea_slug (SF2-28)
            row("sea_slug",Pool.CRAWLERS,Spot.BED,FaunaTwoDomains::reefKelpColumn,FaunaTwoDomains::inReefKelp,Rules.ANY,SmallFaunaBudget.CRAWLERS,2,1,2),

            // SLOT octopus (SF2-29)
            row("octopus",Pool.SHARED,Spot.BED,FaunaTwoDomains::rockySeabedColumn,FaunaTwoDomains::inRockySeabed,Rules.ANY,2,1,1,1),

            row("yeti_crab_cluster",Pool.SHARED,Spot.BED,FaunaTwoDomains::ventChimneyColumn,YetiCrabCluster::hasSite,Rules.ANY,6,2,1,1),

            // SLOT comb_jelly (SF2-31)
            row("comb_jelly",Pool.SHARED,Spot.WATER,FaunaTwoDomains::bioBayColumn,FaunaTwoDomains::inBioBay,Rules.ANY,12,3,2,4),

            // SLOT flamingo (SF2-32): the count is taken within 48
            row("flamingo",Pool.SHARED,Spot.LAND,FaunaTwoDomains::flamingoColumn,FaunaTwoDomains::inFlamingo,Rules.DAY,14,6,4,8,
                    SmallFaunaStock.NEAREST,SmallFaunaStock.STOCK_RADIUS,48),

            // SLOT pupfish (SF2-33)
            row("pupfish",Pool.SHARED,Spot.WATER,FaunaTwoDomains::pupfishColumn,FaunaTwoDomains::inPupfish,Rules.ANY,14,4,3,6),

            // SLOT fennec (SF2-34): extends vanilla Fox
            row("fennec",Pool.SHARED,Spot.LAND,FaunaTwoDomains::fennecColumn,FaunaTwoDomains::inFennec,Rules.NIGHT,3,1,1,2),

            // SLOT sidewinder (SF2-35)
            row("sidewinder",Pool.SHARED,Spot.LAND,FaunaTwoDomains::duneColumn,FaunaTwoDomains::inDune,Gate.DUSK_OR_NIGHT,3,1,1,1),

            // SLOT dart_frog (SF2-36): more in rain
            row("dart_frog",Pool.SHARED,Spot.LAND,FaunaTwoDomains::rainforestColumn,FaunaTwoDomains::inRainforest,
                    Gate.and(Rules.DAY,Gate.moreInRain(3)),9,3,1,3),

            // SLOT pebble_toad (SF2-37): more in rain or fog
            row("pebble_toad",Pool.SHARED,Spot.LAND,FaunaTwoDomains::tepuiSummitColumn,FaunaTwoDomains::inTepuiSummit,
                    Gate.and(Rules.DAY,Gate.moreInRain(3)),6,2,1,2),

            // SLOT dwarf_chameleon (SF2-38)
            row("dwarf_chameleon",Pool.SHARED,Spot.LAND,FaunaTwoDomains::fynbosColumn,FaunaTwoDomains::inFynbos,Rules.DAY,4,1,1,1),

            // SLOT snow_monkey (SF2-39): the count is taken within 48
            row("snow_monkey",Pool.SHARED,Spot.LAND,FaunaTwoDomains::snowMonkeyColumn,FaunaTwoDomains::inSnowMonkey,Rules.DAY,8,4,3,6,
                    SmallFaunaStock.NEAREST,SmallFaunaStock.STOCK_RADIUS,48)
    );
}
