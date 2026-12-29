package org.realisticworldgen.fabric.fauna;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.RiverFlow;
import org.realisticworldgen.fabric.RockContent;
import org.realisticworldgen.fabric.SpawnRates;
import org.realisticworldgen.fabric.mob.StockOwners;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.MobSpawns.Pond;
import org.realisticworldgen.fabric.mob.Trees;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.RiverFlowLaw.SpeedClass;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Every {@link #LOOK_EVERY} ticks try underrepresented species first. A player shares local counts with
 *  nearby players and remains responsible for live animals that have wandered outside the box. One
 *  successful group ends the look, even if some of the {@link #TRIES} candidates are still unused.
 *
 *  A species whose animal card has not landed has a null type and is skipped; the card binds it from its own slot in
 *  {@link SmallFaunaContent} with {@link #bind}. */
public final class SmallFaunaStock {
    private SmallFaunaStock() {}

    /** Ticks between looks (5 s); the box the ceilings are counted in; the ring candidates come from. */
    public static final int LOOK_EVERY=100,COUNT_RADIUS=32,STOCK_RADIUS=32,NEAREST=8,TRIES=24;
    /** How far from the player the round robin looks for a species' column rule before it spends a look on it. */
    public static final int PROBE_REACH=24;
    /** The most of a look's shared {@link #TRIES} one species may spend. */
    public static final int TRIES_PER_SPECIES=6;
    /** Beyond this many blocks from the nearest player a stocked body goes at once (WATER_AMBIENT's old distance; MISC's is 128). */
    public static final int FAR_GONE=64;
    /** The shared ceiling of stocked small animals of every species round a player. */
    public static final int CEILING=SmallFaunaBudget.SHARED;
    /** The local WATER_AMBIENT count at which the stock stops placing water animals, leaving the rest of vanilla's cap of 20.
     *  Vanilla's per-player local count is private (javap, 26.3: {@code NaturalSpawner$SpawnState.canSpawnForCategoryLocal},
     *  no accessor), so the count here is every WATER_AMBIENT entity within {@link #COUNT_RADIUS} of the player. */
    public static final int WA_ROOM=14;
    /** Reserve three of vanilla's 15 AMBIENT slots for bats. MISC species use only their stock pools. */
    public static final int AMB_ROOM=12;
    /** The water and land halves of {@link Pool#SHARED} (ABUNDANCE: 48 / 32). */
    public static final int SHARED_WATER=SmallFaunaBudget.SHARED_WATER,SHARED_LAND=SmallFaunaBudget.SHARED_LAND;

    /** Which ceiling a species counts against. */
    public enum Pool {
        SHARED(SmallFaunaBudget.SHARED),WORMS(SmallFaunaBudget.WORMS),SEA_HERRING(SmallFaunaBudget.SEA_HERRING),
        /** SMALL FAUNA 2 (ABUNDANCE): flat sprites with an own ceiling each, crawlers (snails and sea slugs), and bird flocks
         *  (one entity per flock, counted within 64 blocks). */
        ICE_WORMS(SmallFaunaBudget.ICE_WORMS),STARFISH(SmallFaunaBudget.STARFISH),MOLE_CRABS(SmallFaunaBudget.MOLE_CRABS),
        CRAWLERS(SmallFaunaBudget.CRAWLERS),FLOCKS(SmallFaunaBudget.FLOCKS,SmallFaunaBudget.FLOCK_REACH),
        /** MORE FAUNA MF-B19: freshwater mussels (crawlers on a river bed). */
        MUSSELS(SmallFaunaBudget.MUSSELS);
        public final int ceiling;
        /** How far from the player a body of the pool still counts against the ceiling: the box, {@link #COUNT_RADIUS}, but 64 for flocks. */
        public final int radius;
        Pool(int ceiling) {this(ceiling,COUNT_RADIUS);}
        Pool(int ceiling,int radius) {this.ceiling=ceiling;this.radius=radius;}
    }
    /** Where in a column a new animal is put: on the bed, anywhere in the water over it, or on the ground. */
    public enum Spot {BED,WATER,LAND,BURROW}
    /** The column rule: model only, on a planet. */
    @FunctionalInterface public interface Domain {boolean holds(PlanetModel planet,int x,int z);}
    /** A block rule or a time rule at a position. */
    @FunctionalInterface public interface BlockRule {boolean accepts(ServerLevel level,BlockPos pos);}

    /** One row of the table (2.0.1). The animal's type is bound later by its card; until then the row is skipped. */
    public static final class Species {
        public final String id,typeId;
        public final MobCategory category;
        public final Pool pool;
        public final Spot spot;
        public final Domain domain;
        public final BlockRule accepts,when;
        public final int most,atOnce,groupMin,groupMax,radiusMin,radiusMax;
        /** How far from the player this species' own {@code most} is counted (the table's "6 within 48"); 0 means the pool's radius. */
        public final int reach;
        private volatile EntityType<?> type;

        public Species(String id,String typeId,MobCategory category,Pool pool,Spot spot,Domain domain,BlockRule accepts,BlockRule when,
                       int most,int atOnce,int groupMin,int groupMax,int radiusMin,int radiusMax) {
            this(id,typeId,category,pool,spot,domain,accepts,when,most,atOnce,groupMin,groupMax,radiusMin,radiusMax,0);
        }
        public Species(String id,String typeId,MobCategory category,Pool pool,Spot spot,Domain domain,BlockRule accepts,BlockRule when,
                       int most,int atOnce,int groupMin,int groupMax,int radiusMin,int radiusMax,int reach) {
            this.reach=reach;
            this.id=id;this.typeId=typeId;this.category=category;this.pool=pool;this.spot=spot;this.domain=domain;
            this.accepts=accepts;this.when=when;this.most=most;this.atOnce=atOnce;this.groupMin=groupMin;this.groupMax=groupMax;
            this.radiusMin=radiusMin;this.radiusMax=radiusMax;
        }
        public EntityType<?> type() {return type;}
        /** Whether an animal is bound to this row. */
        public boolean filled() {return type!=null;}
        public Species fill(EntityType<?> type) {this.type=type;return this;}
        /** Whether the row is a WATER_AMBIENT one: only those wait on vanilla's cap (the table's category matches the bound type's). */
        public boolean water() {return category==MobCategory.WATER_AMBIENT;}
        /** Which half of the shared ceiling the row counts against. */
        public boolean landSide() {return spot==Spot.LAND;}
        /** Whether the row is an AMBIENT one that waits on {@link #AMB_ROOM}: the table says AMBIENT and the bound type (if any) is. */
        public boolean ambient() {return category==MobCategory.AMBIENT&&(type==null||type.getCategory()==MobCategory.AMBIENT);}
        /** The radius the species' own count is taken in: its {@link #reach}, else its pool's. */
        public int countRadius() {return reach>0?reach:pool.radius;}

        // A shower can end between the player and the ice. Defer this gate to each viable group cell.
        boolean readyNear(ServerLevel level,BlockPos player) {
            return pool==Pool.ICE_WORMS||when.accepts(level,player);
        }
        boolean acceptsAt(ServerLevel level,BlockPos cell,boolean forced) {
            return accepts.accepts(level,cell)&&(forced||pool!=Pool.ICE_WORMS||when.accepts(level,cell));
        }

        /** Land groups and burrows need distinct sites. Leave a cramped site for another
         *  attempt if the available cells cannot hold the minimum group within budget. */
        List<BlockPos> cells(List<BlockPos> placed,int toPut) {
            if(id.equals("gorilla")) {
                var troop=List.copyOf(new LinkedHashSet<>(placed));
                return troop.size()>=groupMin?troop:List.of();
            }
            if(spot!=Spot.LAND&&spot!=Spot.BURROW)return placed;
            var unique=placed.size()<2?placed:List.copyOf(new LinkedHashSet<>(placed));
            return unique.size()<Math.min(toPut,groupMin)?List.of():unique;
        }
    }

    // ---------------------------------------------------------------- the table (2.0.1), one row per stocked species

    private static Species row(String id,String typeId,MobCategory category,Pool pool,Spot spot,Domain domain,BlockRule accepts,
                               BlockRule when,int most,int atOnce,int groupMin,int groupMax) {
        return new Species(id,typeId,category,pool,spot,domain,accepts,when,most,atOnce,groupMin,groupMax,NEAREST,STOCK_RADIUS);
    }
    private static final MobCategory WA=MobCategory.WATER_AMBIENT,AM=MobCategory.AMBIENT,MC=MobCategory.MISC;

    /** Every stocked species in the order of the design's table. The sable is not here: it is the one CREATURE (2.20). */
    private static final List<Species> P1_TABLE=List.of(
            // SLOT flounder (SF-4)
            row("flounder","flounder",MC,Pool.SHARED,Spot.BED,
                    (p,x,z)->MobSpawns.sandySeabedColumn(p,x,z)||MobSpawns.estuaryClause(p.column(x,z),p.config.seaLevel()),
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,2,30)&&Rules.bedIs(l,p,Flounder::softBed),
                    Rules.ANY,6,2,1,1),

            // SLOT minnow (SF-5)
            row("minnow","minnow",MC,Pool.SHARED,Spot.WATER,SmallFaunaStock::freshStockColumn,
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,1,6)&&Rules.flowBelow(l,p,SpeedClass.FAST),
                    Rules.DAY,24,8,6,10),

            // SLOT brook_trout (SF-6)
            row("brook_trout","brook_trout",MC,Pool.SHARED,Spot.WATER,MobSpawns::coldStreamColumn,
                    // 2.6: water 1 to 4 deep with the live flow RUN or faster (it then wanders to its lee)
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,1,4)&&!Rules.flowBelow(l,p,SpeedClass.RUN),
                    Rules.ANY,8,2,1,2),

            // SLOT yellow_perch (SF-7)
            row("yellow_perch","yellow_perch",MC,Pool.SHARED,Spot.WATER,(p,x,z)->MobSpawns.pondColumn(p,x,z,Pond.PERCH),
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,2,12)&&Rules.flowBelow(l,p,SpeedClass.RUN),
                    Rules.ANY,16,6,4,8),

            // SLOT bluegill (SF-8)
            row("bluegill","bluegill",MC,Pool.SHARED,Spot.WATER,(p,x,z)->MobSpawns.pondColumn(p,x,z,Pond.BLUEGILL),
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,1,6)&&Rules.flowBelow(l,p,SpeedClass.RUN),
                    Rules.ANY,12,4,2,4),

            // SLOT catfish (SF-9)
            row("catfish","catfish",MC,Pool.SHARED,Spot.BED,MobSpawns::warmMuddyColumn,
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,2,16)&&Rules.flowBelow(l,p,SpeedClass.RUN)
                            &&Rules.bedIs(l,p,s->s.is(Blocks.MUD)||s.is(Blocks.CLAY)||s.is(Blocks.DIRT)||s.is(Blocks.PACKED_MUD))
                            // by day only in a deep hole: asked at the candidate, not at the player's feet
                            &&(Rules.night(l)||Rules.depthIn(l,p,4,16)),
                    Rules.ANY,4,1,1,1),

            // SLOT herring (SF-10)
            row("herring","herring",MC,Pool.SEA_HERRING,Spot.WATER,MobSpawns::coldSeaColumn,
                    (l,p)->Rules.herringWater(l,p,l.getSeaLevel()),
                    Rules.ANY,SmallFaunaBudget.SEA_HERRING,12,8,12),

            // SLOT mudskipper (SF-11)
            row("mudskipper","mudskipper",MC,Pool.SHARED,Spot.BED,MobSpawns::inMangrove,
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,1,2)&&Math.abs(p.getY()-l.getSeaLevel())<=2
                            &&Rules.bedIs(l,p,s->s.is(Blocks.MUD)||s.is(Blocks.MUDDY_MANGROVE_ROOTS)||s.is(Blocks.MANGROVE_ROOTS)||s.is(net.minecraft.tags.BlockTags.SAND)),
                    Rules.DAY,12,4,2,5),

            // SLOT eel (SF-12)
            row("eel","eel",MC,Pool.SHARED,Spot.BED,SmallFaunaStock::freshStockColumn,
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,2,12)&&Rules.flowBelow(l,p,SpeedClass.RUN),
                    Rules.NIGHT,4,1,1,1),

            // SLOT sculpin (SF-13)
            row("sculpin","sculpin",MC,Pool.SHARED,Spot.BED,MobSpawns::coldStreamColumn,
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,1,5)&&Rules.flowBelow(l,p,SpeedClass.RAPID)
                            &&Rules.bedIs(l,p,s->s.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)||s.is(Blocks.GRAVEL)
                                    ||s.is(Blocks.COBBLESTONE)||s.is(RockContent.GRAVELS_TAG)),
                    Rules.ANY,8,2,1,2),

            // SLOT archerfish (SF-14)
            row("archerfish","archerfish",MC,Pool.SHARED,Spot.WATER,MobSpawns::warmBrackishColumn,
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,1,4)&&Rules.flowBelow(l,p,SpeedClass.RUN)
                            // prefers water under leaves (a bare column one time in four): the fish itself seeks shade after
                            &&Archerfish.prefersSpot(l,p,l.getRandom()),
                    Rules.DAY,6,2,1,3),

            // SLOT shrimp (SF-15)
            row("shrimp","shrimp_swarm",MC,Pool.SHARED,Spot.BED,SmallFaunaStock::freshStockColumn,
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,1,2)&&Rules.flowBelow(l,p,SpeedClass.SLOW),
                    Rules.ANY,8,2,1,1),

            // SLOT newt (SF-16): the adult in a pond, then the eft on the wet forest floor beside one. Both rows are WA: the type
            // is WATER_AMBIENT (design 2.0.1), so an eft counts against and waits on the WA room like the adult.
            row("newt","newt",WA,Pool.SHARED,Spot.BED,(p,x,z)->MobSpawns.pondColumn(p,x,z,Pond.NEWT),
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,1,3)&&Rules.flowBelow(l,p,SpeedClass.SLOW),
                    Rules.ANY,6,2,1,2),
            row("newt_eft","newt",WA,Pool.SHARED,Spot.LAND,MobSpawns::newtWoodColumn,
                    (l,p)->Rules.soil(l,p)&&Trees.trunkNear(l,p,8,6)!=null,
                    (l,p)->Rules.night(l)||l.isRainingAt(p),6,2,1,2),

            // SLOT earthworm (SF-17): its own ceiling of 16, nearer candidates
            new Species("earthworm","earthworm",AM,Pool.WORMS,Spot.LAND,MobSpawns::wormGroundColumn,
                    (l,p)->Rules.soil(l,p)&&l.canSeeSky(p)&&!l.getBlockState(p).is(Blocks.SNOW),
                    WormRain::wet,SmallFaunaBudget.WORMS,Earthworm.AT_ONCE,1,3,6,24),

            // SLOT lizard (SF-18)
            row("lizard","lizard",AM,Pool.SHARED,Spot.LAND,MobSpawns::sunRockColumn,
                    (l,p)->l.getBlockState(p.below()).is(SmallFaunaContent.BASKING_ROCK)&&l.canSeeSky(p),
                    (l,p)->Rules.day(l)&&!l.isRainingAt(p),10,3,1,2),

            // VU-F3: the lava lizard of an active volcano's bare warm ground (rim of a lava lake, fresh pahoehoe flow, a cave's sunlit mouth); at most 4 in 32 x 32
            row("lava_lizard","lava_lizard",AM,Pool.SHARED,Spot.LAND,LavaLizardSpawns::activeColumn,LavaLizardSpawns::site,
                    (l,p)->Rules.day(l)&&!l.isRainingAt(p),4,2,1,3),

            // SLOT painted_turtle (SF-19)
            row("painted_turtle","painted_turtle",WA,Pool.SHARED,Spot.BED,
                    (p,x,z)->MobSpawns.pondColumn(p,x,z,Pond.TURTLE)
                            ||(Pond.TURTLE.holds(MobSpawns.thermal(p,x,z))&&MobSpawns.riverBankClause(p.column(x,z))&&!MobSpawns.runWithin(p,x,z)),
                    (l,p)->Rules.water(l,p)&&Rules.depthIn(l,p,1,3)&&Rules.flowBelow(l,p,SpeedClass.SLOW),
                    Rules.DAY,8,3,3,5)
    );

    /** The program 2 and 3 rows follow the program 1 rows (one line: {@link FaunaTwoRows} holds them). */
    public static final List<Species> TABLE=addRows(addRows(addRows(P1_TABLE,FaunaTwoRows.ROWS),MoreFaunaRows.liveRows()),ProspectingRows.ROWS);
    /** The table of {@code base} followed by {@code more}, immutable. */
    static List<Species> addRows(List<Species> base,List<Species> more) {
        var all=new ArrayList<Species>(base.size()+more.size());
        all.addAll(base);all.addAll(more);
        return List.copyOf(all);
    }

    // The general margin rule includes banks and estuaries. Only exclude actual alkaline lake water.
    private static boolean freshStockColumn(PlanetModel planet,int x,int z) {
        return MobSpawns.freshWaterColumn(planet,x,z)&&!MobSpawns.sodaWaterColumn(planet,x,z);
    }

    /** The row of an id (the table's, e.g. {@code newt_eft}), or null. */
    public static Species byId(String id) {
        for(var s:TABLE) if(s.id.equals(id)) return s;
        return null;
    }
    /** Binds an animal to every row that names it: the card's one line, from its own slot in {@link SmallFaunaContent}. */
    public static void bind(String typeId,EntityType<?> type) {
        boolean any=false;
        for(var s:TABLE) if(s.typeId.equals(typeId)) {s.fill(type);any=true;}
        if(!any) throw new IllegalArgumentException("no stock row for type "+typeId);
    }

    // ---------------------------------------------------------------- the block and time rules rows are written with

    /** Small tests on the world a row's lambda is built from. Every one is a bounded local read. */
    public static final class Rules {
        // Group geometry is independent of the species registry.
        static List<BlockPos> group(BlockPos first,int size,Predicate<BlockPos> accepts) {
            var out=new ArrayList<BlockPos>();
            if(size<=0||!accepts.test(first)) return out;
            var cells=new LinkedHashSet<BlockPos>();
            cells.add(first);
            for(int r=1;r<=2&&cells.size()<size;r++)
                for(int dx=-r;dx<=r&&cells.size()<size;dx++) for(int dz=-r;dz<=r&&cells.size()<size;dz++) {
                    if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                    var next=first.offset(dx,0,dz);
                    if(accepts.test(next)) cells.add(next);
                }
            var list=new ArrayList<>(cells);
            for(int i=0;i<size;i++) out.add(list.get(i%list.size()));
            return out;
        }

        private Rules() {}
        public static final BlockRule ANY=(l,p)->true,DAY=(l,p)->day(l),NIGHT=(l,p)->night(l);
        /** Dark, by the same clock and split the minds use ({@code Mind.awake}): light is 0 to 12300 and 23850 on. */
        public static boolean night(ServerLevel level) {return night(level.getDefaultClockTime());}
        public static boolean night(long clock) {long t=Math.floorMod(clock,24000L);return !(t<12300||t>23850);}
        public static boolean day(ServerLevel level) {return !night(level);}
        // The heightmap puts a swiftlet above the roof. Keep the ring's player Y and
        // require the side-sky probes and the two-block-wide flock to fit here.
        static BlockPos swiftletSpot(LevelReader level,BlockPos sample) {
            int x=sample.getX(),z=sample.getZ(),r=MobSpawns.ROOST_SKY;
            if(!level.hasChunksAt(x-r,z-r,x+r,z+r)) return null;
            for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++)
                if(!level.getBlockState(sample.offset(dx,0,dz)).isAir()) return null;
            return sample;
        }
        public static boolean water(LevelReader level,BlockPos pos) {return level.getFluidState(pos).is(FluidTags.WATER);}
        /** Water cells in the column through {@code pos}, bed to surface, counted to {@code cap}. */
        public static int depth(LevelReader level,BlockPos pos,int cap) {
            int n=0;
            var m=pos.mutable();
            while(n<cap&&water(level,m)) {n++;m.move(Direction.DOWN);}
            m.set(pos).move(Direction.UP);
            while(n<cap&&water(level,m)) {n++;m.move(Direction.UP);}
            return n;
        }
        public static boolean depthIn(LevelReader level,BlockPos pos,int least,int most) {
            int d=depth(level,pos,most+1);
            return d>=least&&d<=most;
        }
        /** Water cells directly above {@code pos} (not counting {@code pos}), counted to {@code cap}. */
        public static int waterAbove(LevelReader level,BlockPos pos,int cap) {
            int n=0;
            var m=pos.mutable().move(Direction.UP);
            while(n<cap&&water(level,m)) {n++;m.move(Direction.UP);}
            return n;
        }
        /** Free shoals (2.10): swim 4 to 20 blocks below the surface ({@link #HERRING_BELOW_LEAST} to {@link #HERRING_BELOW_MOST}
         *  water cells above the candidate), at or under sea level, in a column at least {@code MobSpawns.HERRING_DEEPEST} deep.
         *  There is NO upper bound on the column: herring over a trench still swim in the top twenty. */
        public static boolean herringWater(LevelReader level,BlockPos pos,int seaLevel) {
            if(!water(level,pos)||pos.getY()>seaLevel) return false;
            int above=waterAbove(level,pos,HERRING_BELOW_MOST+1);
            return above>=HERRING_BELOW_LEAST&&above<=HERRING_BELOW_MOST&&depth(level,pos,MobSpawns.HERRING_DEEPEST)>=MobSpawns.HERRING_DEEPEST;
        }
        public static final int HERRING_BELOW_LEAST=4,HERRING_BELOW_MOST=20;
        /** The block the water's bed is (the first non-water block under {@code pos}). */
        public static boolean bedIs(LevelReader level,BlockPos pos,Predicate<BlockState> bed) {
            var m=pos.mutable();
            int guard=0;
            while(water(level,m)&&guard++<80) m.move(Direction.DOWN);
            return bed.test(level.getBlockState(m));
        }
        /** A crawler needs an empty collision shape and the right substrate immediately below it.
         *  Neighbours in a group share the first cell's Y, even on a sloping bed. */
        static boolean onBed(LevelReader level,BlockPos pos,Predicate<BlockState> bed) {
            return bed.test(level.getBlockState(pos.below()))&&level.getBlockState(pos).getCollisionShape(level,pos).isEmpty();
        }
        /** The live river flow at {@code pos} is under a speed class (no river flow there counts as slower). */
        public static boolean flowBelow(LevelReader level,BlockPos pos,SpeedClass limit) {
            var flow=RiverFlow.velocity(level,pos);
            return flow==null||Math.hypot(flow.x,flow.z)<limit.min;
        }
        /** The ground under {@code pos} is a worm-soil block and the cell is free: air, or a plant (grass, fern, flower, snow
         *  layer) that has no collision and can be replaced. */
        public static boolean soil(LevelReader level,BlockPos pos) {
            return level.getBlockState(pos.below()).is(SmallFaunaContent.WORM_SOIL)&&freeCell(level,pos);
        }
        public static boolean freeCell(LevelReader level,BlockPos pos) {
            var state=level.getBlockState(pos);
            return state.isAir()||(state.canBeReplaced()&&state.getFluidState().isEmpty()&&state.getCollisionShape(level,pos).isEmpty());
        }
    }

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    /** Whether a look is due at server tick {@code tick}. */
    public static boolean due(long tick) {return tick%LOOK_EVERY==0;}

    /** How many to put down: the shortfall under the species' own {@code most} and its pool's ceiling, never more than
     *  {@code atOnce}, never negative. {@code sameKind} are the species' animals already in the box, {@code inPool} all
     *  animals of the pool in the box. */
    public static int wanted(Species species,int sameKind,int inPool) {
        return Math.clamp(Math.min(species.most-sameKind,species.pool.ceiling-inPool),0,species.atOnce);
    }
    /** {@link #wanted(Species,int,int)} also under the shared pool's half the species counts against ({@code inSide}: the
     *  stocked animals of that half, water 48 or land 32). Other pools have no halves. */
    public static int wanted(Species species,int sameKind,int inPool,int inSide) {
        int room=species.pool==Pool.SHARED?(species.landSide()?SHARED_LAND:SHARED_WATER)-inSide:Integer.MAX_VALUE;
        return Math.min(wanted(species,sameKind,inPool),Math.max(0,room));
    }
    /** The share of its own {@code most} a species is short of, 0 to 1: how starved it is. */
    public static double shortfall(Species species,int sameKind) {
        return species.most<=0?0:Math.clamp((species.most-sameKind)/(double)species.most,0.0,1.0);
    }
    /** The species a look may try, most starved first: rows {@code cheap} passes, ordered by {@code shortfall} descending, ties
     *  broken by their place in the table rotated by {@code cursor} (so equals take turns). Rows with no animal are left out. */
    public static List<Species> byShortfall(List<Species> table,int cursor,Predicate<Species> cheap,java.util.function.ToDoubleFunction<Species> shortfall) {
        int n=table.size(),start=Math.floorMod(cursor,Math.max(1,n));
        var out=new ArrayList<Species>();
        for(int i=0;i<n;i++) {
            var s=table.get((start+i)%n);
            if(s.filled()&&cheap.test(s)) out.add(s);
        }
        out.sort((a,b)->Double.compare(shortfall.applyAsDouble(b),shortfall.applyAsDouble(a)));
        return out;
    }
    /** Stock keeps its 64-block limit. Natural animals use Mob.checkDespawn unless
     *  their raw MISC type would miss WATER_AMBIENT's shorter range. */
    public static boolean farGone(Mob mob) {
        if(mob instanceof SmallFauna fauna&&!fauna.stocked()) {
            var type=mob.getType();
            if(type.getCategory()!=MobCategory.MISC||VanillaWildlife.category(type)!=MobCategory.WATER_AMBIENT) return false;
        }
        if(mob.level().isClientSide()||persistent(mob)) return false;
        var player=mob.level().getNearestPlayer(mob,-1.0);
        if(player==null) return false;
        double distSq=player.distanceToSqr(mob);
        if(distSq>(double)FAR_GONE*FAR_GONE&&mob.removeWhenFarAway(distSq)) {mob.discard();return true;}
        return false;
    }
    /** The ring only bounds X/Z. Reject water cells that would lose their stock on
     * the first despawn check, including individual members at the edge of a school. */
    static boolean waterInReach(BlockPos cell,Vec3 owner,List<ServerPlayer> players) {
        double x=cell.getX()+.5,y=cell.getY(),z=cell.getZ()+.5;
        if(owner.distanceToSqr(x,y,z)<=FAR_GONE*FAR_GONE)return true;
        for(var player:players) {
            if(player.isAlive()&&!player.isSpectator()&&player.distanceToSqr(x,y,z)<=FAR_GONE*FAR_GONE)return true;
        }
        return false;
    }

    /** A water animal waits while the local WATER_AMBIENT count is {@link #WA_ROOM} or more; land animals never do. */
    public static boolean noRoom(Species species,int waAmbient) {return species.water()&&waAmbient>=WA_ROOM;}
    /** {@link #noRoom(Species,int)} and also: an AMBIENT-typed animal waits while the local AMBIENT count is {@link #AMB_ROOM} or more
     *  (3 of vanilla's 15 stay for bats). A MISC animal never waits on either. */
    public static boolean noRoom(Species species,int waAmbient,int ambient) {
        return noRoom(species,waAmbient)||(species.ambient()&&ambient>=AMB_ROOM);
    }

    /** The most species whose column rule ({@code domain}) one look asks: each ask is {@link #domainNear}, five probes, and a
     *  rule can itself be 17 to 35 model reads, so a look costs at most this many x 5 rule evaluations (2.0.1: a player who
     *  stands in no domain costs a bounded, small number of reads, not one per table row). */
    public static final int ASKS=8;

    /** The result of a pick: the species chosen (null if none) and the cursor to start the player's next look from. */
    public record Pick(Species species,int next) {}

    /** Round robin with a cursor. From {@code cursor} the table is walked in order; a row that is not filled or that {@code cheap}
     *  (the counts, the room, the time rule: no model read) refuses is passed over free; every other row is ASKED
     *  {@code domain}, at most {@link #ASKS} of them. The first that holds is the pick. Either way the returned cursor is the
     *  row after the last one asked, so the next look starts past it and every eligible species gets its turn, whatever
     *  ineligible rows lie between them (a stateless "first eligible from here" gave the row after a long gap most looks).
     *  A walk that asks nothing across the whole table leaves the cursor where it was. */
    public static Pick pick(List<Species> table,int cursor,Predicate<Species> cheap,Predicate<Species> domain) {
        int n=table.size();
        int start=Math.floorMod(cursor,n),asked=0;
        for(int i=0;i<n;i++) {
            int index=(start+i)%n;
            var s=table.get(index);
            if(!s.filled()||!cheap.test(s)) continue;
            asked++;
            boolean holds=domain.test(s);
            if(holds||asked>=ASKS) return new Pick(holds?s:null,(index+1)%n);
        }
        return new Pick(null,start);
    }
    /** A column {@code radiusMin} to {@code radiusMax} blocks from {@code at}, at the player's own Y (the caller finds the
     *  bed or ground); the square is rejected by distance, not clamped, so the choice stays uniform. */
    public static BlockPos ring(BlockPos at,RandomSource random,int radiusMin,int radiusMax) {
        int dx=random.nextInt(radiusMax*2+1)-radiusMax,dz=random.nextInt(radiusMax*2+1)-radiusMax;
        int d=dx*dx+dz*dz;
        return d<radiusMin*radiusMin||d>radiusMax*radiusMax?null:at.offset(dx,0,dz);
    }
    /** The group put down at one place: {@code first} and as many accepted cells within two blocks of it as it takes, nearest
     *  first; if fewer cells are accepted than {@code size}, animals share them (fish do). Empty if {@code first} is refused. */
    public static List<BlockPos> group(BlockPos first,int size,Predicate<BlockPos> accepts) {
        return Rules.group(first,size,accepts);
    }
    /** Picks the places for one look: up to {@link #TRIES} candidates; the first that {@code accepts} gets a group of
     *  {@code groupMin} to {@code groupMax}, at most {@code toPut}. Null candidates count as tries. */
    public static List<BlockPos> choose(Species species,int toPut,RandomSource random,Supplier<BlockPos> candidates,Predicate<BlockPos> accepts) {
        return choose(species,toPut,TRIES,random,candidates,accepts);
    }
    /** {@link #choose(Species,int,RandomSource,Supplier,Predicate)} with at most {@code tries} candidates. */
    public static List<BlockPos> choose(Species species,int toPut,int tries,RandomSource random,Supplier<BlockPos> candidates,Predicate<BlockPos> accepts) {
        if(toPut<=0) return List.of();
        for(int t=0;t<tries;t++) {
            var candidate=candidates.get();
            if(candidate==null) continue;
            int size=Math.min(toPut,species.groupMin+random.nextInt(species.groupMax-species.groupMin+1));
            var placed=group(candidate,size,accepts);
            var cells=species.cells(placed,toPut);
            if(!cells.isEmpty())return cells;
        }
        return List.of();
    }
    // Both paths center these fish in a water cell. Only a large roll can extend into the bank.
    static boolean fitsRolledFish(LevelReader level,Mob fish) {
        if(fish.getBbWidth()<=1F)return true;
        var box=fish.getBoundingBox();
        for(var cell:BlockPos.betweenClosed(box.deflate(1.0E-7)))
            if(!level.hasChunkAt(cell))return false;
        return level.noCollision(box);
    }

    /** Marks a new animal as the stock's and puts it at a place; touches nothing that persists it (a stocked animal must
     *  despawn). Pure over the entity, so a test calls it on a plain level. */
    public static void prepare(Entity entity,double x,double y,double z,float yaw) {
        entity.snapTo(x,y,z,yaw,0);
        if(entity instanceof SmallFauna fauna) fauna.setStocked(true);
    }
    /** Whether a mob would be kept: vanilla's own two persistence asks (a name tag, a bucket). */
    public static boolean persistent(Mob mob) {return mob.isPersistenceRequired()||mob.requiresCustomPersistence();}

    // ---------------------------------------------------------------- the game's half

    private static final DomainCache DOMAINS=new DomainCache();
    /** Each player's domain memo: which species' rules hold round them (server thread only; dropped on disconnect and stop). */
    private static final Map<java.util.UUID,DomainCache.Near> NEAR=new HashMap<>();
    /** The per-player memos, for a test. */
    static Map<java.util.UUID,DomainCache.Near> nears() {return NEAR;}
    /** Where each player's round robin stands (server thread only); dropped when the player leaves and when the server stops,
     *  so it holds at most the players online. */
    private static final Map<java.util.UUID,Integer> CURSORS=new HashMap<>();
    /** The cursors, for a test. */
    static Map<java.util.UUID,Integer> cursors() {return CURSORS;}
    /** The domain memo, for a test or the census. */
    public static DomainCache domains() {return DOMAINS;}

    /** Registered from {@link SmallFaunaContent#register()}. */
    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server->{
            if(!SpawnRates.custom()||!due(server.getTickCount())) return;
            for(var player:server.getPlayerList().getPlayers()) {
                if(!player.isAlive()||player.isSpectator()) continue;
                if(player.level() instanceof ServerLevel level) look(level,player,null);
            }
        });
        STOCK.register();
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{DOMAINS.clear();CURSORS.clear();NEAR.clear();});
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{CURSORS.remove(handler.player.getUUID());NEAR.remove(handler.player.getUUID());});
        CommandRegistrationCallback.EVENT.register((dispatcher,access,environment)->{
            // /rwg fauna census (anyone: it counts round the caller) and /rwg fauna stock <species> (ops). A root of its own:
            // a second /planet registration would have to guess the permission the first one set.
            dispatcher.register(Commands.literal("rwg").then(command()));
        });
    }

    /** Stock counts include the player's live set. Category counts include all nearby members, including table types. */
    public record Counts(Map<EntityType<?>,Integer> byType,Map<Pool,Integer> byPool,int waAmbient,int[] shared,int ambient) {
        public Counts(Map<EntityType<?>,Integer> byType,Map<Pool,Integer> byPool,int waAmbient,int[] shared) {this(byType,byPool,waAmbient,shared,0);}
        public int ofType(Species s) {return s.type()==null?0:byType.getOrDefault(s.type(),0);}
        public int ofPool(Pool p) {return byPool.getOrDefault(p,0);}
        /** The animals in the half of the shared pool the species counts against. */
        public int ofSide(Species s) {return shared[s.landSide()?1:0];}
        /** Clamp the entire group to the remaining local category allowance, including table animals. */
        public int room(Species s,boolean forced) {
            if(s.id.equals("gorilla")&&ofType(s)>0)return 0;
            int n=wanted(s,ofType(s),ofPool(s.pool),ofSide(s));
            if(forced)return n;
            if(s.water())return Math.min(n,Math.max(0,WA_ROOM-waAmbient));
            if(s.ambient())return Math.min(n,Math.max(0,AMB_ROOM-ambient));
            return n;
        }

        /** Check just the incoming cells visible to another player. A deep-water animal charges the
         * species and pool horizontally, but the vanilla category still uses the local cube. */
        static boolean fitsPeer(Species row,List<BlockPos> cells,BlockPos peer,Supplier<Counts> census) {
            int species=0,pool=0,category=0;
            for(var cell:cells) {
                int dx=cell.getX()-peer.getX(),dy=cell.getY()-peer.getY(),dz=cell.getZ()-peer.getZ();
                int height=row.landSide()?dy:0;
                if(inCube(dx,height,dz,row.countRadius())) species++;
                if(inCube(dx,height,dz,row.pool.radius)) pool++;
                if((row.water()||row.ambient())&&inCube(dx,dy,dz,COUNT_RADIUS)) category++;
            }
            if(species+pool+category==0)return true;
            var local=census.get();
            if(species>0&&(local.ofType(row)+species>row.most||row.id.equals("gorilla")&&local.ofType(row)>0))return false;
            if(pool>0) {
                if(local.ofPool(row.pool)+pool>row.pool.ceiling)return false;
                if(row.pool==Pool.SHARED&&local.ofSide(row)+pool>(row.landSide()?SHARED_LAND:SHARED_WATER))return false;
            }
            return category==0||(row.water()?local.waAmbient()+category<=WA_ROOM:local.ambient()+category<=AMB_ROOM);
        }
        private static boolean inCube(double dx,double dy,double dz,int radius) {
            return Math.abs(dx)<=radius&&Math.abs(dy)<=radius&&Math.abs(dz)<=radius;
        }
    }
    static final StockOwners<Entity> STOCK=new StockOwners<>(Entity.class);

    /** Whether a body at {@code (dx, dy, dz)} from the player lies inside a box of half-width {@code radius} (the box the stock
     *  counts in is a cube, not a sphere). */
    public static boolean within(double dx,double dy,double dz,int radius) {
        return Counts.inCube(dx,dy,dz,radius);
    }
    /** The half-width of the one box scan: {@link #COUNT_RADIUS}, or wider while any bound row counts farther (flocks 64, the
     *  flamingo, mole and snow monkey 48). */
    public static int scanRadius(List<Species> table) {
        int r=COUNT_RADIUS;
        for(var s:table) if(s.filled()) r=Math.max(r,Math.max(s.countRadius(),s.pool.radius));
        return r;
    }

    /** ONE box scan: every alive entity within {@link #scanRadius} of {@code at}, and the player's live set {@code live}
     *  (bodies it put down that have wandered past the box and are not yet despawned), each body counted once, sorted into the
     *  table's types, pools and halves. A species counts a body inside its own {@link Species#countRadius}, a pool inside its own
     *  {@link Pool#radius} (a flock is counted within 64, everything else within {@link #COUNT_RADIUS}); the vanilla WATER_AMBIENT
     *  and AMBIENT room counts are taken inside {@link #COUNT_RADIUS}. A pool counts each TYPE once, however many rows name it
     *  (adult and eft newts). */
    public static Counts count(ServerLevel level,BlockPos at,java.util.Collection<? extends Entity> live) {
        var rowOfType=new HashMap<EntityType<?>,Species>();
        for(var s:TABLE) if(s.filled()) rowOfType.putIfAbsent(s.type(),s);
        var byType=new HashMap<EntityType<?>,Integer>();
        var byPool=new EnumMap<Pool,Integer>(Pool.class);
        var shared=new int[2];
        // Charge owned bodies first. A 32-block pool sits inside a 64-block scan. Marking everything
        // in that scan as seen before charging the live set made bodies at 33..64 disappear.
        var owned=new java.util.HashSet<java.util.UUID>();
        for(var e:live) {
            if(e==null||e.isRemoved()||!e.isAlive()||!owned.add(e.getUUID())) continue;
            var row=rowOfType.get(e.getType());
            if(row!=null) tally(row,e,byType,byPool,shared,true,true);
        }
        // Water, bed and seabed burrow candidates can be far below the viewer. Stock in the same
        // column still occupies local places, with separate horizontal limits for species and pool.
        for(var set:STOCK.sets())for(var e:set.values()) {
            if(e.level()!=level||!e.isAlive()||owned.contains(e.getUUID()))continue;
            var row=rowOfType.get(e.getType());
            if(row==null||row.landSide()||e instanceof Newt newt&&newt.eft())continue;
            double dx=e.getX()-(at.getX()+.5),dz=e.getZ()-(at.getZ()+.5);
            boolean species=within(dx,0,dz,row.countRadius()),pool=within(dx,0,dz,row.pool.radius);
            if(!species&&!pool)continue;
            owned.add(e.getUUID());
            tally(row,e,byType,byPool,shared,species,pool);
        }
        int wa=0,amb=0;
        int reach=scanRadius(TABLE);
        for(var e:level.getEntities((Entity)null,new AABB(at).inflate(reach),Entity::isAlive)) {
            var type=e.getType();
            var row=rowOfType.get(type);
            double dx=e.getX()-(at.getX()+.5),dy=e.getY()-at.getY(),dz=e.getZ()-(at.getZ()+.5);
            if(within(dx,dy,dz,COUNT_RADIUS)) {
                if(type.getCategory()==MobCategory.WATER_AMBIENT) wa++;
                else if(type.getCategory()==MobCategory.AMBIENT) amb++;
            }
            if(row==null||owned.contains(e.getUUID())) continue;
            tally(row,e,byType,byPool,shared,within(dx,dy,dz,row.countRadius()),within(dx,dy,dz,row.pool.radius));
        }
        return new Counts(byType,byPool,wa,shared,amb);
    }
    public static Counts count(ServerLevel level,BlockPos at) {return count(level,at,List.<Entity>of());}
    private static void tally(Species row,Entity entity,Map<EntityType<?>,Integer> byType,Map<Pool,Integer> byPool,int[] shared,
                              boolean ofSpecies,boolean ofPool) {
        if(ofSpecies) byType.merge(entity.getType(),1,Integer::sum);
        if(!ofPool) return;
        byPool.merge(row.pool,1,Integer::sum);
        // Both newt stages share an entity type, but efts occupy land slots.
        boolean land=entity instanceof Newt newt?newt.eft():row.landSide();
        if(row.pool==Pool.SHARED) shared[land?1:0]++;
    }

    static boolean domainHolds(PlanetModel planet,Species s,int x,int z) {
        int slot=TABLE.indexOf(s);
        return DOMAINS.holds(planet,x,z,slot,()->s.domain.holds(planet,x,z));
    }
    // Keep the live surface biome out of the planet's immutable column cache.
    private static boolean stockDomain(ServerLevel level,PlanetModel planet,Species s,int x,int z) {
        return domainHolds(planet,s,x,z)||s.id.equals("stoat")&&SnowCountry.stoatSurfaceBiome(level,x,z);
    }
    /** Whether the species' column rule holds at the player's column or four probes {@link #PROBE_REACH} out, on a grid of 8
     *  so a standing (or slowly walking) player asks the same columns again and the memo answers. */
    static boolean domainNear(ServerLevel level,PlanetModel planet,Species s,BlockPos at) {
        int gx=Math.floorDiv(at.getX(),8)*8,gz=Math.floorDiv(at.getZ(),8)*8;
        if(stockDomain(level,planet,s,gx,gz)) return true;
        for(var d:Direction.Plane.HORIZONTAL)
            if(stockDomain(level,planet,s,gx+d.getStepX()*PROBE_REACH,gz+d.getStepZ()*PROBE_REACH)) return true;
        return false;
    }
    private static BlockPos spot(ServerLevel level,Spot spot,int x,int z,RandomSource random) {
        switch(spot) {
            case BURROW:
            case BED: return new BlockPos(x,Heights.top(level,Heightmap.Types.OCEAN_FLOOR,x,z)+1,z);
            case WATER: {
                int floor=Heights.top(level,Heightmap.Types.OCEAN_FLOOR,x,z)+1;
                // the water's own top (leaves excluded: a mangrove canopy is not the surface)
                int top=Heights.top(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
                return new BlockPos(x,floor+random.nextInt(Math.max(1,top-floor+1)),z);
            }
            // the ground, not the grass, ferns, flowers, leaves or snow layers standing on it
            default: return new BlockPos(x,Heights.top(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)+1,z);
        }
    }

    /** One look for one player. Try eligible species until a group succeeds, the most starved first
     *  (ABUNDANCE), sharing {@link #TRIES} candidates, at most {@link #TRIES_PER_SPECIES} each, and at most {@link #ASKS} column
     *  rules asked. {@code forced} (the test command) is the only species tried: it skips the time rule and WATER_AMBIENT room
     *  and keeps the column and block rules and the ceilings. The ceilings count the box AND the player's live set. Returns how
     *  many animals were put down. */
    static int look(ServerLevel level,ServerPlayer player,Species forced) {
        if(forced==null&&(!SpawnRates.custom()||!level.getGameRules().get(GameRules.SPAWN_MOBS)))return 0;
        var planet=MobSpawns.planet(level);
        if(planet==null) return 0;
        var at=player.blockPosition();
        var live=STOCK.live(level,player.getUUID());
        live.dropIf(Entity::isRemoved);
        // SMALL FAUNA 2.0.1: which columns' rules hold round the player is remembered for the cell (16 blocks) and 1200 ticks, never
        // asked again per look.
        var near=NEAR.computeIfAbsent(player.getUUID(),id->new DomainCache.Near());
        near.begin(at.getX(),at.getZ(),level.getGameTime());
        // Optional encounters never place terrain ahead of the animal.
        if(forced==null) {
            GopherWorks.onLook(level,player,planet);
            AntTrail.stock(level,planet,at);
        }
        var counts=count(level,at,live.values());
        List<Species> order;
        if(forced==null) {
            // a new player starts at a row of their own, so two players on one spot do not rotate in step
            int cursor=CURSORS.computeIfAbsent(player.getUUID(),id->Math.floorMod(id.hashCode(),TABLE.size()));
            CURSORS.put(player.getUUID(),cursor+1);
            order=byShortfall(TABLE,cursor,s->counts.room(s,false)>0&&s.readyNear(level,at),s->shortfall(s,counts.ofType(s)));
        } else if(forced.filled()) order=List.of(forced);
        else return 0;
        var random=level.getRandom();
        int tries=TRIES,asks=ASKS;
        // Only an actual group overlapping a peer needs a scan. Reuse it until this look places a group.
        var peers=new HashMap<BlockPos,Counts>();
        candidates:
        for(var chosen:order) {
            if(tries<=0) break;
            if(forced==null) {
                // Empty habitats sort as maximum shortfall. Charging the same eight misses
                // on every look can starve the rest of the table for several minutes.
                int slot=TABLE.indexOf(chosen);
                if(near.excluded(slot))continue;
                if(asks--<=0) break;
                if(!near.holds(slot,()->domainNear(level,planet,chosen,at)))continue;
            }
            int toPut=counts.room(chosen,forced!=null);
            if(toPut<=0) continue;
            int mine=Math.min(tries,forced==null?TRIES_PER_SPECIES:TRIES),used[]={0};
            var places=choose(chosen,toPut,mine,random,()->{
                used[0]++;
                if(used[0]==1&&chosen.id.equals("puddling_butterflies")) {
                    var station=ButterflySites.station(level,planet,at,random);
                    if(station!=null)return station;
                }
                var c=ring(at,random,chosen.radiusMin,chosen.radiusMax);
                if(c==null||!level.hasChunkAt(c.getX(),c.getZ())) return null;
                if(!stockDomain(level,planet,chosen,c.getX(),c.getZ())) return null;
                if(chosen.id.equals("swiftlet_flock")) return Rules.swiftletSpot(level,c);
                return spot(level,chosen.spot,c.getX(),c.getZ(),random);
            },pos->level.hasChunkAt(pos)
                    &&(forced!=null||chosen.spot!=Spot.WATER||waterInReach(pos,player.position(),level.players()))
                    &&chosen.acceptsAt(level,pos,forced!=null));
            tries-=Math.max(1,used[0]);
            if(places.isEmpty())continue;
            if(forced==null)for(var peer:level.players()) {
                var here=peer.blockPosition();
                if(!peer.isAlive()||peer.isSpectator()||here.equals(at))continue;
                if(!Counts.fitsPeer(chosen,places,here,()->peers.computeIfAbsent(here,p->count(level,p))))continue candidates;
            }
            int put=0;
            Opossum parent=null;
            Gorilla silverback=null,mother=null;
            for(var pos:places) {
                var entity=chosen.type().create(level,EntitySpawnReason.NATURAL);
                if(entity==null) break;
                prepare(entity,pos.getX()+.5,pos.getY(),pos.getZ()+.5,random.nextFloat()*360);
                if(entity instanceof Mob mob) {
                    mob.finalizeSpawn(level,level.getCurrentDifficultyAt(pos),EntitySpawnReason.NATURAL,null);
                    // This direct insertion bypasses NaturalSpawner's per-mob check.
                    if((mob instanceof Catfish||mob instanceof Sturgeon)&&!fitsRolledFish(level,mob))continue;
                }
                if(entity instanceof Maleo maleo)maleo.setMale(put==1);
                // A pair of opossums shares the same local cap as two solitary animals.
                if(entity instanceof Opossum possum) {
                    if(parent==null)parent=possum;
                    else {
                        possum.setBaby(true);
                        possum.setParent(parent.getUUID());
                    }
                }
                if(entity instanceof Gorilla ape) {
                    if(silverback==null) {
                        silverback=ape;
                        ape.setSilverback(true);
                    } else {
                        ape.follow(silverback);
                        if(mother==null)mother=ape;
                        else if(put==2) {
                            ape.setBaby(true);
                            ape.setParent(mother.getUUID());
                        }
                    }
                }
                // The stock command also finalizes with NATURAL. Only automated stock gets a local draw.
                if(forced==null&&entity instanceof CanyonWren wren)ShinyCharm.naturalWren(level,wren);
                if(forced==null&&entity instanceof GarterSnake snake)ShinyCharm.naturalGarter(level,snake);
                if(forced==null&&entity instanceof RockDoveFlock flock)ShinyCharm.naturalDove(level,flock);
                if(!level.addFreshEntity(entity))continue;
                STOCK.add(level,player.getUUID(),entity);
                put++;
            }
            if(put>0)return put;
        }
        return 0;
    }

    // ---------------------------------------------------------------- the commands

    private static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("fauna")
                .then(Commands.literal("census").executes(context->{
                    var player=context.getSource().getPlayerOrException();
                    var counts=count(player.level(),player.blockPosition(),STOCK.live(player.level(),player.getUUID()).values());
                    var out=new StringBuilder("SMALL FAUNA within "+COUNT_RADIUS+": ");
                    for(var pool:Pool.values()) out.append(pool.name().toLowerCase(java.util.Locale.ROOT)).append(' ')
                            .append(counts.ofPool(pool)).append('/').append(pool.ceiling).append("  ");
                    out.append("water_ambient ").append(counts.waAmbient()).append('/').append(WA_ROOM).append(" room  ambient ")
                            .append(counts.ambient()).append('/').append(AMB_ROOM).append(" room");
                    context.getSource().sendSuccess(()->Component.literal(out.toString()),false);
                    for(var s:TABLE) {
                        String line=s.id+" "+(s.filled()?counts.ofType(s)+"/"+s.most:"not built");
                        context.getSource().sendSuccess(()->Component.literal(line),false);
                    }
                    return 1;
                }))
                .then(Commands.literal("stock").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("species",StringArgument.word())
                                .suggests(SuggestionProviders.serverOnly((server,context,builder)->
                                        SuggestionContext.suggest(TABLE.stream().map(s->s.id),builder)))
                                .executes(context->{
                                    var species=byId(StringArgument.getString(context,"species"));
                                    if(species==null) {
                                        context.getSource().sendFailure(Component.literal("no such species"));
                                        return 0;
                                    }
                                    var player=context.getSource().getPlayerOrException();
                                    int made=look(player.level(),player,species);
                                    context.getSource().sendSuccess(()->Component.literal(
                                            species.id+(species.filled()?": put down "+made:": not built yet")),false);
                                    return made;
                                })));
    }
}
