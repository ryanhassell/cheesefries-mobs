package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import org.realisticworldgen.fabric.Baitballs;
import org.realisticworldgen.fabric.CrayfishStock;
import org.realisticworldgen.fabric.SalmonRun;
import org.realisticworldgen.planet.ColumnCache;
import org.realisticworldgen.planet.PlanetModel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/** ABUNDANCE 2.5 (AB-7). The one place that lists every stocked or event pool near ONE player, with a declared cost class,
 *  and the bounds the sum of them must stay under. Nothing here runs in the game: it is the ledger the cost test
 *  ({@code mob.StockBudgetTests}) adds up, and the place another program registers its own pools in
 *  ({@link #register(Pool)}, from its own budget class).
 *
 *  <p>The bounds sum EVERY pool as if all were next to one player, which never happens: they are a ceiling, not a forecast.
 *  The costs are in units of one full-AI mod animal's server tick and are DECLARED, not profiled (<b>(inference)</b>).
 *
 *  <p>{@link CountingLook} is the pure seam both stocks accept ({@link LandStock.Probe} and {@link CrayfishStock.Probe}):
 *  it answers a look from a fake field and counts the box queries and the column reads the look asks for. */
public final class StockBudget {
    private StockBudget() {}

    /** What one body of a pool costs the server tick, in units of one full-AI mod animal. DECLARED, not profiled. */
    public enum CostClass {
        /** A mod {@code Animal} with a {@code Mind} and 8 to 12 goals. */
        HEAVY(1.0),
        /** BIG FAUNA BF-G1. A wide body (1.4 or more across): the same mind as {@link #HEAVY}
         *  plus a wide-body path search, about half as much again. DECLARED, not profiled. */
        BIG(1.5),
        CRAYFISH(.4),
        SMALL_LAND(.4),
        /** A vanilla {@code AbstractFish} brain. */
        FISH(.25),
        /** One entity per swarm. */
        SWARM(.25),
        /** One entity per flock. */
        FLOCK(.5),
        CRAWLER(.1),
        /** A {@code FlatSprite}: an empty tick. */
        SPRITE(.02);
        public final double unit;
        CostClass(double unit) {this.unit=unit;}
    }

    /** A pool of bodies near one player: its name, the most live bodies it can hold, and what each costs. */
    public record Pool(String name,int bodies,CostClass cost) {
        public Pool {
            if(name==null||name.isBlank()||bodies<0||cost==null) throw new IllegalArgumentException("bad pool "+name);
        }
        public double units() {return bodies*cost.unit;}
    }

    // ---------------------------------------------------------------- the bounds (decision D2)

    /** Bodies of every pool together: 164 main + 9 termites (TermiteNests.PLAYER_CAP) + 250 small fauna = 423 (measured on the joined
     *  Big Fauna + termite + anteater tree, and again on lf2/main with the giraffe, the white rhinoceros, the wildebeest and the ostrich in:
     *  the four rows share the land stock's ceiling of 46 and add no pool), exact on purpose so any new pool has to be looked at. */
    public static final int BODIES_MAX=423;
    /** Cost of every pool together, in {@link CostClass} units: the measured ledger rounded up, no animal cut. Measured on lf2/main with the
     *  giraffe, the white rhinoceros, the wildebeest and the ostrich merged (41 land rows): 135.98, rounded up to 136. The ledger: land stock
     *  11 HEAVY (11.0) + 35 BIG ({@link LandStock#bigMost()}, 52.5) + crayfish 12 (4.8) + salmon run 34 (8.5) + bait ball 72 (18.0) + termites 9
     *  (0.9) = 95.7 for main's 173 bodies; small fauna 250 bodies, 40.28: water 48 (12.0), land 32 (12.8), worms 24 (0.48), sea herring 32
     *  (8.0), lizard tails 6 (0.12), ice worms 24 (0.48), starfish 16 (0.32), mole crabs 24 (0.48), crawlers 30 (3.0), flocks 3 (1.5), mussels
     *  11 (1.1). Only the white rhinoceros is BIG among the four (the seventh BIG row: 3 bodies at 1.5 in place of 1.0, +1.5 on the 134.48 of
     *  the Big Fauna tree); the giraffe, the wildebeest and the ostrich are HEAVY inside the ceiling of 46 and move nothing. History: 120 was
     *  lead decision D2; 134 the BF-M0 ruling (the six BIG rows cost BIG instead of HEAVY); 120 again on the termite tree (118.48); 135 on the
     *  joined Big Fauna tree (134.48). */
    public static final double COST_MAX=136;
    /** Box queries one player causes per second, all stocks together. */
    public static final double BOX_QUERIES_PER_SECOND=1.0;
    /** Steady candidate probes per second. Habitat rules can read several columns per probe. */
    public static final double COLUMN_READS_PER_SECOND=24;

    /** One refresh step. A complete sweep can take five domain calls per live land row across several looks. */
    public static final int DOMAIN_CALLS_PER_LOOK=215;
    /** @deprecated This was always a callback bound, including for multi-column ring rules. */
    @Deprecated public static final int CELL_READS_MAX=DOMAIN_CALLS_PER_LOOK;

    /** Vanilla's despawn rule for a body that is not persistent ({@code Mob.checkDespawn}): gone at once beyond the
     *  category's far distance, and beyond {@link #NEAR_DISTANCE} after {@link #IDLE_TICKS} idle ticks at 1 in
     *  {@link #ONE_IN} a tick. The crayfish keeps 64 ({@code Crayfish.FAR_GONE}), the land animals' CREATURE is 128. */
    public static final int FAR_LAND=128,NEAR_DISTANCE=32,IDLE_TICKS=600,ONE_IN=800;

    // ---------------------------------------------------------------- the pools

    private static final List<Pool> MAIN=List.of(
        new Pool("land stock",LandStock.CEILING-LandStock.bigMost(),CostClass.HEAVY),
        new Pool("land stock big",LandStock.bigMost(),CostClass.BIG),
        new Pool("crayfish stock",CrayfishStock.MOST,CostClass.CRAYFISH),
        new Pool("salmon run",SalmonRun.MOST,CostClass.FISH),
        new Pool("bait ball",Baitballs.MOST,CostClass.FISH),
        // TM-M1: the termite bodies one player can have out (TermiteNests.PLAYER_CAP). CRAWLER (.1), not SPRITE (.02): a body runs
        // living-entity physics and a MoveControl, with no pathfinder. Declared, not profiled.
        new Pool("termites",org.realisticworldgen.fabric.fauna.TermiteNests.PLAYER_CAP,CostClass.CRAWLER));
    private static final List<Pool> EXTRA=new ArrayList<>();

    /** Adds a pool (another program's, from its own budget class). A name already registered is replaced, so a class
     *  that registers twice does not count twice. */
    public static synchronized void register(Pool pool) {
        EXTRA.removeIf(p->p.name().equals(pool.name()));
        EXTRA.add(pool);
    }
    /** Removes the pools {@link #register} added (tests). */
    public static synchronized void clearRegistered() {EXTRA.clear();}
    /** The pools on main: the land stock's live ceiling, the crayfish stock's {@code MOST}, the salmon run and the bait ball. */
    public static List<Pool> mainPools() {return MAIN;}
    /** Main's pools and every registered one. */
    public static synchronized List<Pool> pools() {
        var all=new ArrayList<>(MAIN);
        all.addAll(EXTRA);
        return Collections.unmodifiableList(all);
    }
    public static int totalBodies(List<Pool> pools) {
        int sum=0;
        for(var p:pools) sum+=p.bodies();
        return sum;
    }
    public static double totalUnits(List<Pool> pools) {
        double sum=0;
        for(var p:pools) sum+=p.units();
        return sum;
    }
    public static boolean registered(List<Pool> pools,String name) {
        for(var p:pools) if(p.name().equals(name)) return true;
        return false;
    }

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    /** What is wrong with a set of pools against the body and cost bounds; empty when it is within them. */
    public static List<String> violations(List<Pool> pools) {
        var out=new ArrayList<String>();
        int bodies=totalBodies(pools);
        double units=totalUnits(pools);
        if(bodies>BODIES_MAX) out.add("bodies "+bodies+" > "+BODIES_MAX);
        if(units>COST_MAX) out.add("cost "+units+" > "+COST_MAX);
        return out;
    }

    /** Whether vanilla's {@code Mob.checkDespawn} removes a non-persistent body this tick: beyond {@code farDistance} at
     *  once; beyond {@link #NEAR_DISTANCE} once idle for more than {@link #IDLE_TICKS} and when the 1-in-{@link #ONE_IN}
     *  roll ({@code roll}, a number in [0,{@link #ONE_IN})) is 0. Within {@link #NEAR_DISTANCE} the idle time resets
     *  (the caller's). */
    public static boolean despawns(double distSq,int farDistance,int idleTicks,int roll) {
        if(distSq>(double)farDistance*farDistance) return true;
        return idleTicks>IDLE_TICKS&&roll==0&&distSq>(double)NEAR_DISTANCE*NEAR_DISTANCE;
    }

    /** A fake field that answers a look and counts what it is asked: the one seam both stocks accept. The field is a
     *  rule over columns ({@code habitat}, per row; {@code water}) and a player position the test moves. */
    public static final class CountingLook implements LandStock.Probe,CrayfishStock.Probe {
        /** Synthetic fields default to one read per callback. A measured field charges every model cache access. */
        public int boxQueries,candidateCalls,cacheCalls,candidateReads,cacheReads,surfaceReads,blockReads;
        private final LongSupplier accesses;
        public CountingLook() {this(null);}
        CountingLook(LongSupplier accesses) {this.accesses=accesses;}

        /** For isolated profiling. Core's counters include all users of this planet, including generation threads. */
        public static CountingLook onPlanet(PlanetModel planet) {
            if(!ColumnCache.statsEnabled())
                throw new IllegalStateException("Start with -D"+ColumnCache.STATS_PROPERTY+"=true");
            var columns=planet.columnCache();
            var look=new CountingLook(()->columns.hits()+columns.misses());
            look.habitat=(row,pos)->row.domain().at(planet,pos.getX(),pos.getZ());
            look.column=pos->MobSpawns.crayfishWaterColumn(planet,pos.getX(),pos.getZ());
            return look;
        }
        /** Where the player is (the {@link LandStock#KEEP_OFF} rule reads it). */
        public double playerX,playerZ;
        /** Whether a row's habitat covers a column. Default: everywhere. */
        public BiPredicate<LandStock.Row,BlockPos> habitat=(row,pos)->true;
        /** Whether the crayfish model covers a column (the column read), and whether a cell is water (the fine rule).
         *  Default: everywhere. */
        public Predicate<BlockPos> column=pos->true,water=pos->true;
        /** Whether the land rows' fine rule accepts a cell. Default: yes. */
        public Predicate<BlockPos> fine=pos->true;

        public void reset() {boxQueries=candidateCalls=cacheCalls=candidateReads=cacheReads=surfaceReads=blockReads=0;}
        /** One box query counted; call it from the {@code count} supplier of a look. */
        public void box() {boxQueries++;}
        /** The domain cache's column test: counted apart from the candidates'. */
        public boolean cacheDomain(LandStock.Row row,int x,int z) {
            cacheCalls++;
            long before=accesses==null?0:accesses.getAsLong();
            boolean result=habitat.test(row,new BlockPos(x,64,z));
            cacheReads+=accesses==null?1:Math.toIntExact(accesses.getAsLong()-before);
            return result;
        }

        // land
        @Override public boolean loaded(int x,int z) {return true;}
        @Override public boolean domain(LandStock.Row row,int x,int z) {
            candidateCalls++;
            long before=accesses==null?0:accesses.getAsLong();
            boolean result=habitat.test(row,new BlockPos(x,64,z));
            candidateReads+=accesses==null?1:Math.toIntExact(accesses.getAsLong()-before);
            return result;
        }
        @Override public int surface(LandStock.Row row,int x,int z) {surfaceReads++;return 64;}
        @Override public boolean block(LandStock.Row row,int x,int y,int z) {
            blockReads++;
            return fine.test(new BlockPos(x,y,z));
        }
        @Override public boolean nearPlayer(int x,int z) {
            double dx=playerX-x,dz=playerZ-z;
            return dx*dx+dz*dz<LandStock.KEEP_OFF*LandStock.KEEP_OFF;
        }
        // crayfish
        @Override public boolean domain(int x,int z) {
            candidateCalls++;
            long before=accesses==null?0:accesses.getAsLong();
            boolean result=column.test(new BlockPos(x,64,z));
            candidateReads+=accesses==null?1:Math.toIntExact(accesses.getAsLong()-before);
            return result;
        }
        @Override public BlockPos bed(int x,int z) {surfaceReads++;return new BlockPos(x,64,z);}
        @Override public boolean water(BlockPos pos) {blockReads++;return water.test(pos);}
        @Override public boolean caveWater(BlockPos pos) {blockReads++;return water.test(pos);}
        @Override public boolean underground(BlockPos at) {return false;}
    }
}
