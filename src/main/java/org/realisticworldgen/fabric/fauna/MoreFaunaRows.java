package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.BlockRule;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Pool;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Rules;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Spot;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Species;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Predicate;

/** MORE FAUNA MF-G0f. The stock rows of the MORE-FAUNA water animals, joined to the small fauna table by
 *  {@code SmallFaunaStock.TABLE=addRows(addRows(P1_TABLE,FaunaTwoRows.ROWS),MoreFaunaRows.liveRows())}. The land animals' stock
 *  rows are not here: they are {@code LandStock} slots ({@code LandStock.moreFauna()}), which {@code LandStock} keeps dark until
 *  {@link MoreFaunaContent#live(String)}; the slots below are the water ones, written like {@link FaunaTwoRows}' rows.
 *
 *  {@link #ROWS} holds every row a B card has written, live or not; {@link #liveRows()} is the part the table gets: a row whose
 *  animal is not listed in {@link MoreFaunaContent#LIVE} stays out of the table, so the stock never places it. Each B card
 *  fills ONLY its own slot (a statement {@code rows.add(row(...))} under its {@code // SLOT <id> (MF-B<n>)} comment) and gates
 *  nothing itself: the row's {@code typeId} is the animal's id, and that is what {@link #liveRows()} asks
 *  {@link MoreFaunaContent#live(String)}. A B card binds its row's type with {@link #bind}, live or dark. */
public final class MoreFaunaRows {
    private MoreFaunaRows() {}

    private static final MobCategory MC=MobCategory.MISC;

    /** A row with the default ring (nearest 8, to the stock radius) and the pool's own count radius. */
    static Species row(String id,Pool pool,Spot spot,SmallFaunaStock.Domain domain,BlockRule accepts,BlockRule when,
                       int most,int atOnce,int groupMin,int groupMax) {
        return row(id,pool,spot,domain,accepts,when,most,atOnce,groupMin,groupMax,SmallFaunaStock.NEAREST,SmallFaunaStock.STOCK_RADIUS,0);
    }
    /** A row with its own ring and its own count radius ({@code reach}, 0 for the pool's). The species id is the type's registry path. */
    static Species row(String id,Pool pool,Spot spot,SmallFaunaStock.Domain domain,BlockRule accepts,BlockRule when,
                       int most,int atOnce,int groupMin,int groupMax,int radiusMin,int radiusMax,int reach) {
        return new Species(id,id,MC,pool,spot,domain,accepts,when,most,atOnce,groupMin,groupMax,radiusMin,radiusMax,reach);
    }
    /** A second row of an animal (the sturgeon's run is a second row of the sturgeon): the row's own id, the animal's type id. */
    static Species rowOf(String typeId,String id,Pool pool,Spot spot,SmallFaunaStock.Domain domain,BlockRule accepts,BlockRule when,
                         int most,int atOnce,int groupMin,int groupMax,int radiusMin,int radiusMax,int reach) {
        return new Species(id,typeId,MC,pool,spot,domain,accepts,when,most,atOnce,groupMin,groupMax,radiusMin,radiusMax,reach);
    }

    /** Every row the B cards have written, in slot order. EMPTY at MF-G0. */
    public static final List<Species> ROWS=build();

    private static List<Species> build() {
        var rows=new ArrayList<Species>();

        // SLOT manta_ray (MF-B12)
        rows.add(row("manta_ray",Pool.SHARED,Spot.WATER,MantaRayContent::warmReefColumn,MantaRayContent::inWarmReef,Rules.ANY,
                4,2,1,3,12,32,0));

        // SLOT reef_shark (MF-B13)
        rows.add(ReefSharkContent.row());
        rows.add(row("whale_shark",Pool.SHARED,Spot.WATER,WhaleSharkHabitat::reefEdgeColumn,
                WhaleSharkContent::clearWater,FaunaTwoRows.Gate.DAY_OR_DUSK,1,1,1,1,24,48,64));

        rows.add(row("spotted_garden_eel",Pool.SHARED,Spot.BURROW,GardenEelContent::warm,
                GardenEelContent::onSand,Rules.ANY,12,6,4,6,8,24,0));

        rows.add(row("dragonfly",Pool.SHARED,Spot.LAND,org.realisticworldgen.fabric.mob.MobSpawns::freshWaterColumn,
                Dragonfly::openBank,Rules.DAY,5,2,1,2,8,22,0));

        rows.add(row("red_panda",Pool.SHARED,Spot.LAND,RedPandaContent::upland,
                RedPandaContent::shelter,Rules.ANY,3,1,1,1,10,28,0));

        rows.add(row("stoat",Pool.SHARED,Spot.LAND,SnowCountry::stoatColumn,
                SnowCountry::stoatSite,Rules.ANY,2,1,1,1,14,32,0));
        rows.add(row("frostling",Pool.SHARED,Spot.LAND,SnowCountry::frostlingColumn,
                SnowCountry::frostlingSite,Rules.ANY,3,2,1,2,12,32,0));

        rows.add(row("wolverine",Pool.SHARED,Spot.LAND,org.realisticworldgen.fabric.mob.MobSpawns::coldRangeColumn,
                org.realisticworldgen.fabric.mob.MobSpawns::inColdRange,Rules.ANY,2,1,1,1,15,30,0));

        rows.add(row("opossum",Pool.SHARED,Spot.LAND,org.realisticworldgen.fabric.mob.MobSpawns::hedgeColumn,
                org.realisticworldgen.fabric.mob.MobSpawns::inHedge,FaunaTwoRows.Gate.DUSK_OR_NIGHT,4,2,1,2,9,26,0));

        rows.add(row("ring_tailed_lemur",Pool.SHARED,Spot.LAND,RingTailedLemurContent::range,
                RingTailedLemurContent::shelter,Rules.DAY,6,3,2,3,10,26,0));

        // Even a troop at the outer ring (35 plus two blocks of spread) must be visible to a second player.
        rows.add(row("gorilla",Pool.SHARED,Spot.LAND,GorillaContent::range,
                GorillaContent::shelter,Rules.DAY,6,6,4,6,18,35,37));

        rows.add(row("chimpanzee",Pool.SHARED,Spot.LAND,ChimpanzeeContent::range,
                ChimpanzeeContent::shelter,Rules.DAY,7,4,2,4,14,31,0));

        rows.add(row("spider_monkey",Pool.SHARED,Spot.LAND,SpiderMonkeyContent::range,
                SpiderMonkeyContent::shelter,Rules.DAY,6,3,2,3,14,31,0));

        rows.add(row("oarfish",Pool.SHARED,Spot.WATER,Oarfish::range,
                Oarfish::water,Rules.ANY,1,1,1,1,17,35,60));

        rows.add(row("ocean_sunfish",Pool.SHARED,Spot.WATER,Sunfish::range,
                Sunfish::water,Rules.ANY,2,1,1,1,16,36,56));

        rows.add(row("midnight_parrotfish",Pool.SHARED,Spot.WATER,ReefSharkContent::reefSharkColumn,
                ParrotfishContent::canSpawn,Rules.DAY,10,6,3,6,10,27,48));

        rows.add(row("marine_hatchetfish",Pool.SHARED,Spot.WATER,Hatchetfish::range,
                Hatchetfish::water,Rules.ANY,12,6,4,6,10,27,48));

        rows.add(row("peacock_mantis_shrimp",Pool.SHARED,Spot.BURROW,MantisShrimp::range,
                MantisShrimp::water,Rules.ANY,3,2,1,2,9,24,36));

        rows.add(row("decorator_crab",Pool.SHARED,Spot.BURROW,DecoratorCrab::range,
                DecoratorCrab::water,Rules.ANY,5,2,1,2,9,24,36));

        rows.add(row("bobbit_worm",Pool.SHARED,Spot.BURROW,BobbitWorm::range,
                BobbitWorm::water,Rules.ANY,2,1,1,1,11,26,36));

        rows.add(row("sailfish",Pool.SHARED,Spot.WATER,Sailfish::range,
                Sailfish::water,Rules.ANY,1,1,1,1,18,40,58));

        rows.add(row("wandering_albatross",Pool.SHARED,Spot.WATER,Albatross::range,
                Albatross::water,Rules.ANY,2,1,1,2,21,38,58));

        // SLOT hagfish (MF-B14)
        rows.add(row("hagfish",Pool.SHARED,Spot.BED,HagfishContent::deepMudColumn,HagfishContent::onDeepMud,SmallFaunaStock.Rules.ANY,8,3,2,4));

        // SLOT anglerfish (MF-B15)
        rows.add(row("anglerfish",Pool.SHARED,Spot.WATER,AnglerfishContent::darkSeaColumn,AnglerfishContent::inDarkWater,
                SmallFaunaStock.Rules.ANY,6,2,1,1));

        // SLOT cuttlefish (MF-B16)
        rows.add(row("cuttlefish",Pool.SHARED,Spot.BED,CuttlefishContent::cuttleBedColumn,CuttlefishContent::inCuttleBed,
                SmallFaunaStock.Rules.ANY,6,2,1,2));

        // SLOT sturgeon (MF-B17)
        rows.add(row("sturgeon",Pool.SHARED,Spot.BED,SturgeonContent::sturgeonWaterColumn,
                // water 3 to 24 deep, a current under RAPID; by day only in water 4 or deeper (the catfish's day clause)
                (l,p)->SmallFaunaStock.Rules.water(l,p)&&SmallFaunaStock.Rules.depthIn(l,p,3,24)
                        &&SmallFaunaStock.Rules.flowBelow(l,p,org.realisticworldgen.planet.RiverFlowLaw.SpeedClass.RAPID)
                        &&(SmallFaunaStock.Rules.night(l)||SmallFaunaStock.Rules.depthIn(l,p,4,24)),
                SmallFaunaStock.Rules.ANY,3,1,1,2));

        // SLOT sturgeon_run (MF-B17)
        rows.add(rowOf("sturgeon","sturgeon_run",Pool.SHARED,Spot.BED,SturgeonContent::sturgeonRunColumn,
                // water 1 to 6 deep with a current of RUN or faster (riffles and rapids), in the LOCAL spring only
                (l,p)->SmallFaunaStock.Rules.water(l,p)&&SmallFaunaStock.Rules.depthIn(l,p,1,6)
                        &&!SmallFaunaStock.Rules.flowBelow(l,p,org.realisticworldgen.planet.RiverFlowLaw.SpeedClass.RUN),
                (l,p)->SturgeonRules.springOpen(org.realisticworldgen.fabric.season.Seasons.localPhase(l,p)),
                6,2,2,3,SmallFaunaStock.NEAREST,SmallFaunaStock.STOCK_RADIUS,0));

        // SLOT pike (MF-B18)
        rows.add(row(PikeContent.ID,Pool.SHARED,Spot.WATER,PikeContent::pikeColumn,
                // slack, slow or still water 1 to 6 deep (pike.md 4); the hours are the animal's (it hunts by day, rests at night)
                (l,p)->SmallFaunaStock.Rules.water(l,p)&&SmallFaunaStock.Rules.depthIn(l,p,1,6)
                        &&SmallFaunaStock.Rules.flowBelow(l,p,org.realisticworldgen.planet.RiverFlowLaw.SpeedClass.RUN),
                SmallFaunaStock.Rules.ANY,5,1,1,1));

        // SLOT freshwater_mussel (MF-B19)
        // FreshwaterMusselContent.MOST at most within 32 blocks (the design says 24, see SmallFaunaBudget.MUSSELS), 8 at a look,
        // groups of 4 to 8 on the bed, at any hour. The rules delegate (lazily) to
        // FreshwaterMusselContent, so building this table loads no item or entity class.
        rows.add(row("freshwater_mussel",Pool.MUSSELS,Spot.BED,
                (p,x,z)->FreshwaterMusselContent.musselColumn(p,x,z),
                (l,p)->FreshwaterMusselContent.musselBlock(l,p),
                SmallFaunaStock.Rules.ANY,FreshwaterMusselContent.MOST,FreshwaterMusselContent.AT_ONCE,
                FreshwaterMusselContent.GROUP_MIN,FreshwaterMusselContent.GROUP_MAX));

        rows.add(rowOf("krill_swarm","krill_swarm_reef",Pool.SHARED,Spot.WATER,MantaRayContent::warmReefColumn,MantaRayContent::inWarmReef,
                FaunaTwoRows.Gate.DUSK_OR_NIGHT,8,3,1,1,SmallFaunaStock.NEAREST,SmallFaunaStock.STOCK_RADIUS,0));

        return List.copyOf(rows);
    }

    /** The rows of {@link #ROWS} whose animal is on: the part of them the stock table is joined with. */
    public static List<Species> liveRows() {
        return liveRows(ROWS,MoreFaunaContent::live);
    }
    /** The rows of {@code rows} whose animal ({@code typeId}) {@code live} accepts, in order. Pure. */
    static List<Species> liveRows(List<Species> rows,Predicate<String> live) {
        var out=new ArrayList<Species>();
        for(var s:rows) if(live.test(gate(s))) out.add(s);
        return List.copyOf(out);
    }
    /** A row that is a second row of ANOTHER animal's type but follows its own animal: row id to the animal whose being live puts it in
     *  the table (the krill swarm's reef row follows the manta ray, MF-B12). Every other row follows its own {@code typeId}. */
    private static final java.util.Map<String,String> GATED_BY=java.util.Map.of("krill_swarm_reef","manta_ray");
    /** The animal id whose being live turns this row on. */
    public static String gate(Species s) {return GATED_BY.getOrDefault(s.id,s.typeId);}

    /** Binds an animal to every row of {@link #ROWS} that names it, live or dark (a live row is the very object in the stock
     *  table, so it sees the type). Throws when no row names it, as {@code SmallFaunaStock.bind} does. */
    public static void bind(String typeId,EntityType<?> type) {bind(ROWS,typeId,type);}
    static void bind(List<Species> rows,String typeId,EntityType<?> type) {
        boolean any=false;
        for(var s:rows) if(s.typeId.equals(typeId)) {s.fill(type);any=true;}
        if(!any) throw new IllegalArgumentException("no MORE-FAUNA stock row for type "+typeId);
    }

    /** What is wrong with these rows as stock rows, empty when all is well: an empty or duplicated id, a count over its pool's
     *  ceiling (for the shared pool, over its water or land half), an {@code atOnce} over {@code most} or under 1, a group that
     *  is empty or inverted, a ring outside the stock radius. The budget test runs it on every row taken live. Pure. */
    public static List<String> problems(List<Species> rows) {
        var out=new ArrayList<String>();
        var ids=new HashSet<String>();
        for(var s:rows) {
            if(s.id==null||s.id.isEmpty()) {out.add("a row has no id");continue;}
            if(!ids.add(s.id)) out.add(s.id+": duplicate row id");
            int ceiling=s.pool==Pool.SHARED?(s.landSide()?SmallFaunaStock.SHARED_LAND:SmallFaunaStock.SHARED_WATER):s.pool.ceiling;
            if(s.most<1||s.most>ceiling) out.add(s.id+": most "+s.most+" is outside 1.."+ceiling+" ("+s.pool+")");
            if(s.atOnce<1||s.atOnce>s.most) out.add(s.id+": atOnce "+s.atOnce+" is outside 1.."+s.most);
            if(s.groupMin<1||s.groupMax<s.groupMin) out.add(s.id+": group "+s.groupMin+".."+s.groupMax+" is empty or inverted");
            // An extended ring must stay inside both the species count and the immediate despawn boundary.
            int limit=Math.max(SmallFaunaStock.STOCK_RADIUS,Math.min(s.reach,SmallFaunaStock.FAR_GONE));
            if(s.radiusMin<0||s.radiusMax<=s.radiusMin||s.radiusMax>limit) out.add(s.id+": ring "+s.radiusMin+".."+s.radiusMax);
        }
        return out;
    }
}
