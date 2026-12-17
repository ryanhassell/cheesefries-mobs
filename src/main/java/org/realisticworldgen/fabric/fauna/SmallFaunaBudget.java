package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.Baitballs;
import org.realisticworldgen.fabric.mob.StockBudget;

public final class SmallFaunaBudget {
    private SmallFaunaBudget() {}

    /** ABUNDANCE numbers: the shared pool is 80, split water 48 / land 32 (a swarm, cluster or flock counts as one). */
    public static final int SHARED=80,SHARED_WATER=48,SHARED_LAND=32,WORMS=24,SEA_HERRING=32,LIZARD_TAILS=6;
    /** SMALL FAUNA 2 own pools (ABUNDANCE): ice worms, starfish, mole crabs (flat sprites), crawlers (snails and sea slugs together)
     *  and flocks (counted within {@link #FLOCK_REACH} blocks). A swarm, a cluster or a flock is ONE body. */
    public static final int ICE_WORMS=24,STARFISH=16,MOLE_CRABS=24,CRAWLERS=30,FLOCKS=3,FLOCK_REACH=64;
    /** MORE FAUNA MF-B19: the freshwater mussels (crawlers on a river bed, one pool of their own; the design's 24 is 11 here, see
     *  {@link #moreBodies()}). */
    public static final int MUSSELS=11;
    /** A bait ball's fish: the existing ceiling of {@link Baitballs}. */
    public static final int BAIT_BALL=Baitballs.MOST;
    /** The most shrimp a swarm draws and the farthest (blocks) it is drawn at. One renderer for every swarm. */
    public static final int SWARM_MEMBERS=12,SWARM_DRAW=24;
    /** The most small bodies one player can have within the counting radius, worst case, and the bar the sum must stay under
     *  (ABUNDANCE: P1's pools sum to 80+24+32+6+72 = 214, and program 2's own pools add 24+24+16+30+3 = 97, so 311). */
    public static final int LIMIT=330;

    /** The sum of every pool: the worst case of small bodies near one player. */
    public static int bodiesNearOnePlayer() {return SHARED+WORMS+SEA_HERRING+LIZARD_TAILS+BAIT_BALL+twoBodies()+moreBodies();}

    public static int moreBodies() {return MUSSELS;}
    /** Program 2's own pools: ice worms, starfish, mole crabs, crawlers, flocks. */
    public static int twoBodies() {return ICE_WORMS+STARFISH+MOLE_CRABS+CRAWLERS+FLOCKS;}

    /** Costs and bodies the stocks declare to {@link StockBudget} (the bait ball is already a main pool). Idempotent: a name
     *  registers once. Declared, not profiled. */
    public static void registerPools() {
        StockBudget.register(new StockBudget.Pool("small fauna water",SHARED_WATER,StockBudget.CostClass.FISH));
        StockBudget.register(new StockBudget.Pool("small fauna land",SHARED_LAND,StockBudget.CostClass.SMALL_LAND));
        StockBudget.register(new StockBudget.Pool("small fauna worms",WORMS,StockBudget.CostClass.SPRITE));
        StockBudget.register(new StockBudget.Pool("small fauna sea herring",SEA_HERRING,StockBudget.CostClass.FISH));
        StockBudget.register(new StockBudget.Pool("small fauna lizard tails",LIZARD_TAILS,StockBudget.CostClass.SPRITE));
        StockBudget.register(new StockBudget.Pool("small fauna ice worms",ICE_WORMS,StockBudget.CostClass.SPRITE));
        StockBudget.register(new StockBudget.Pool("small fauna starfish",STARFISH,StockBudget.CostClass.SPRITE));
        StockBudget.register(new StockBudget.Pool("small fauna mole crabs",MOLE_CRABS,StockBudget.CostClass.SPRITE));
        StockBudget.register(new StockBudget.Pool("small fauna crawlers",CRAWLERS,StockBudget.CostClass.CRAWLER));
        StockBudget.register(new StockBudget.Pool("small fauna flocks",FLOCKS,StockBudget.CostClass.FLOCK));
        StockBudget.register(new StockBudget.Pool("small fauna mussels",MUSSELS,StockBudget.CostClass.CRAWLER));
    }
}
