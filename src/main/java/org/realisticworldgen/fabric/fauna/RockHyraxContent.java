package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.BaskGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.SentinelGoal;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.planet.PlanetModel;

import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** MORE FAUNA MF-B9 (design/more-fauna/rock_hyrax.md 4 and 5). THE ROCK HYRAX'S CONTENT: the entity type, its egg, where it lives
 *  (the column rule and the block rule), what rock is, what a crevice is, where it runs to, how it basks and how its colony keeps
 *  one watch.
 *
 *  <p><b>Dark until installed.</b> Registered like any animal, but the biome list ({@link #registerSpawns}), the land stock row
 *  ({@code LandStock.moreFauna()} gates it itself) and the egg's creative-tab entry are all behind
 *  {@code MoreFaunaContent.live("rock_hyrax")}, which its install card (MF-I9) turns on once there is a model to draw.
 *
 *  <p><b>Everything that decides is pure</b> over {@link Ground} (a block reader of three questions) or over suppliers, so the
 *  tests run the real rules on a fake field and a fake rock: {@link #hyraxRock} (the column), {@link #outcropNear},
 *  {@link #crevice} (NO, OK or DEEP), {@link #homeUsable} (the way home), {@link #colonyKey} (one watch per 16-block grid cell) and
 *  {@link #singing} (the male's hours). */
public final class RockHyraxContent {
    private RockHyraxContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    private static ResourceKey<Biome> ours(String path) {return ResourceKey.create(Registries.BIOME,id(path));}

    public static final String ID="rock_hyrax";

    /** The hitbox (design 3): a rabbit's length and lower, wider than a rabbit is; the young is half by the game's own age scale. */
    public static final EntityType<RockHyrax> ROCK_HYRAX=EntityType.Builder.of(RockHyrax::new,MobCategory.CREATURE)
            .sized(RockHyrax.WIDE,RockHyrax.TALL).eyeHeight(RockHyrax.EYES).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
    public static final Item ROCK_HYRAX_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("rock_hyrax_spawn_egg"))).spawns(ROCK_HYRAX).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    // ---------------------------------------------------------------- the biome list (design 4, rule S)

    /** The biome spawn: a colony of four to six, fairly common near its rock. Rule S (RUN2 1.1): on the vanilla ids in {@link #BIOMES}
     *  only where {@code SpawnTableTests} keeps vanilla's half; the stock row carries the rest. */
    static final int WEIGHT=8,LEAST=4,MOST=6;
    /** The coarse filter, vanilla ids only (the test mirrors this list). The mod's rock biomes join by key in {@link #registerSpawns}. */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.BADLANDS,Biomes.ERODED_BADLANDS,Biomes.WOODED_BADLANDS,Biomes.SAVANNA,
            Biomes.SAVANNA_PLATEAU,Biomes.WINDSWEPT_SAVANNA,Biomes.STONY_PEAKS);
    /** The mod's own rock country (no vanilla entries: rule S's share does not apply). */
    static final List<ResourceKey<Biome>> MOD_BIOMES=List.of(ours("fynbos"),ours("stone_forest"),ours("tower_karst"),ours("slot_canyon"));

    /** The land stock's row (design 4): most, at once, group, spread (LandStock.FLOCK_SPREAD), ring NEAR, DAY. Asserted in
     *  {@code RockHyraxBehaviourTests}, not in LandStockTests. */
    public static final int STOCK_MOST=10,STOCK_AT_ONCE=8,STOCK_GROUP_MIN=4,STOCK_GROUP_MAX=8;

    // ---------------------------------------------------------------- rock

    /** What the hyrax sits on and shelters in: a block worldgen laid ({@link NaturalSite#natural}), that a pickaxe mines, that is not
     *  ice and does not fall, and that is a whole cube. Never cobblestone, mossy cobblestone, brick or any polished, cut, chiseled or
     *  smooth stone (they are not on that list), so a hyrax never spawns on a player's wall; sand and gravel fall; dirt is no rock. */
    public static boolean rock(BlockState state) {
        if(state.isAir()||!state.is(BlockTags.MINEABLE_WITH_PICKAXE)||state.is(BlockTags.ICE)||state.getBlock() instanceof FallingBlock) return false;
        return NaturalSite.natural(state)&&state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE,BlockPos.ZERO);
    }
    /** {@link #rock} as the predicate the shared goals take. */
    public static final Predicate<BlockState> ROCK=RockHyraxContent::rock;

    /** What the pure rules read of the world: three questions about one block. */
    public interface Ground {
        /** The block is {@link #rock}. */
        boolean rock(int x,int y,int z);
        /** The block is solid (any solid, rock or not). */
        boolean solid(int x,int y,int z);
        /** An animal can be in this block: nothing solid, no fluid. */
        boolean open(int x,int y,int z);
    }
    /** {@link Ground} on a live level; a block in a chunk that is not loaded is neither rock nor solid nor open. */
    public record LevelGround(net.minecraft.world.level.LevelReader level) implements Ground {
        private BlockState at(int x,int y,int z) {return level.getBlockState(new BlockPos(x,y,z));}
        private boolean loaded(int x,int z) {return level.hasChunkAt(new BlockPos(x,level.getMinY(),z));}
        @Override public boolean rock(int x,int y,int z) {return loaded(x,z)&&RockHyraxContent.rock(at(x,y,z));}
        @Override public boolean solid(int x,int y,int z) {return loaded(x,z)&&at(x,y,z).isSolid();}
        @Override public boolean open(int x,int y,int z) {
            if(!loaded(x,z)) return false;
            var state=at(x,y,z);
            return state.getCollisionShape(level,new BlockPos(x,y,z)).isEmpty()&&state.getFluidState().isEmpty();
        }
    }

    // ---------------------------------------------------------------- the column rule (design 4)

    /** Half the ibex's {@code CRAG_RELIEF} (120) and LB's {@code CORE_RELIEF_FULL} (60): broken ground. (inference) */
    public static final double HYRAX_RELIEF=60;

    /** THE COLUMN RULE, pure over suppliers: warm ({@link MobSpawns#WREN_COLDEST}) AND ( a wall landform or a warm dry crag, or the
     *  Cape's fynbos, or warm dry sun rock that is broken ground ({@link #HYRAX_RELIEF}) ). The cheap reads come first and the
     *  suppliers are only asked when the thermal clause holds. */
    public static boolean hyraxRock(double thermal,BooleanSupplier wallColumn,BooleanSupplier fynbosColumn,BooleanSupplier sunRockColumn,
                                    DoubleSupplier relief) {
        if(thermal<MobSpawns.WREN_COLDEST) return false;
        if(wallColumn.getAsBoolean()||fynbosColumn.getAsBoolean()) return true;
        return sunRockColumn.getAsBoolean()&&relief.getAsDouble()>=HYRAX_RELIEF;
    }
    /** The rule on the planet model. */
    public static boolean hyraxRockColumn(PlanetModel planet,int blockX,int blockZ) {
        return hyraxRock(MobSpawns.thermal(planet,blockX,blockZ),()->MobSpawns.wrenWallColumn(planet,blockX,blockZ),
                ()->MobSpawns.fynbosColumn(planet,blockX,blockZ),()->MobSpawns.sunRockColumn(planet,blockX,blockZ),
                ()->planet.relief(planet.grid.cellAt(blockX,blockZ)));
    }

    // ---------------------------------------------------------------- the block rule (design 4)

    /** An outcrop is looked for out to this many blocks (a rock stood 5 off counts; one stood 9 off does not). */
    public static final int OUTCROP_REACH=6;
    /** Samples round each ring: a rock three blocks wide, anywhere on a ring of 3 to 6, is always met. */
    public static final int OUTCROP_SAMPLES=12;

    /** AN OUTCROP NEAR, pure over {@link Ground}: on rings of radius 2 to {@link #OUTCROP_REACH} (each {@link #OUTCROP_SAMPLES}
     *  samples, the phase of each ring random), a rock column that stands at least 2 over the floor (rock at floor+1 and floor+2),
     *  or, on the ring of 3, ground at least 2 under the floor (the animal is ON the outcrop). {@code floor} is the block it stands
     *  on. False on flat stone. */
    public static boolean outcropNear(Ground ground,BlockPos floor,RandomSource random) {
        int fy=floor.getY();
        for(int r=2;r<=OUTCROP_REACH;r++) {
            double phase=random.nextDouble()*Math.PI*2/OUTCROP_SAMPLES;
            for(int k=0;k<OUTCROP_SAMPLES;k++) {
                double a=phase+k*Math.PI*2/OUTCROP_SAMPLES;
                int x=floor.getX()+(int)Math.round(Math.cos(a)*r),z=floor.getZ()+(int)Math.round(Math.sin(a)*r);
                if(ground.rock(x,fy+1,z)&&ground.rock(x,fy+2,z)) return true;
                if(r==3&&!ground.solid(x,fy-1,z)&&!ground.solid(x,fy,z)) return true;
            }
        }
        return false;
    }
    /** The block half of the spawn rule, pure: the cell and the one above are open, the floor is rock, and an outcrop is near.
     *  {@code scanOutcrop} false (a world-generation region, which may not read round the chunk) asks only for the rock floor. */
    public static boolean onHyraxRock(Ground ground,BlockPos pos,boolean scanOutcrop,RandomSource random) {
        if(!ground.open(pos.getX(),pos.getY(),pos.getZ())||!ground.open(pos.getX(),pos.getY()+1,pos.getZ())) return false;
        var floor=pos.below();
        if(!ground.rock(floor.getX(),floor.getY(),floor.getZ())) return false;
        return !scanOutcrop||outcropNear(ground,floor,random);
    }
    /** The level form: the planet's column rule first (one column read), then the block half. */
    public static boolean onHyraxRock(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        var ground=new LevelGround(level);
        // Cheap reads first: the floor, then the column, then the ring scan.
        if(!ground.rock(pos.getX(),pos.getY()-1,pos.getZ())||!hyraxRockColumn(planet,pos.getX(),pos.getZ())) return false;
        return onHyraxRock(ground,pos,!(level instanceof WorldGenRegion),level.getRandom());
    }

    // ---------------------------------------------------------------- crevices (design 5)

    /** HOW GOOD A CELL IS AS A CRACK, pure ({@link LooseSpots#NO}, {@link LooseSpots#OK}, {@link LooseSpots#DEEP}). The cell is open and
     *  its floor is rock. DEEP: rock roof and 3 or 4 rock sides. OK: rock roof and 2 sides; or no roof (open air over it) but rock
     *  on both sides of one axis, at this level and the one above (a crack two deep). A roof of anything but rock (a plank, a
     *  cobblestone) is no roof and no crack: NO. */
    public static int crevice(Ground g,int x,int y,int z) {
        if(!g.open(x,y,z)||!g.rock(x,y-1,z)) return LooseSpots.NO;
        int sides=(g.rock(x-1,y,z)?1:0)+(g.rock(x+1,y,z)?1:0)+(g.rock(x,y,z-1)?1:0)+(g.rock(x,y,z+1)?1:0);
        if(g.rock(x,y+1,z)) return sides>=3?LooseSpots.DEEP:sides>=2?LooseSpots.OK:LooseSpots.NO;
        if(!g.open(x,y+1,z)) return LooseSpots.NO;
        boolean crackX=g.rock(x-1,y,z)&&g.rock(x+1,y,z)&&g.rock(x-1,y+1,z)&&g.rock(x+1,y+1,z);
        boolean crackZ=g.rock(x,y,z-1)&&g.rock(x,y,z+1)&&g.rock(x,y+1,z-1)&&g.rock(x,y+1,z+1);
        return crackX||crackZ?LooseSpots.OK:LooseSpots.NO;
    }
    /** {@link #crevice} as the classifier {@link LooseSpots#refuge} takes. */
    public static ToIntFunction<BlockPos> creviceOf(Ground g) {return c->crevice(g,c.getX(),c.getY(),c.getZ());}

    /** How far the home crevice may be and still be run to. */
    public static final double HOME_REACH=12;
    /** The way home is usable, pure: within {@link #HOME_REACH} and no nearer the threat than the animal is (a crack past the
     *  threat is no way out). */
    public static boolean homeUsable(Vec3 me,BlockPos home,Vec3 threat) {
        if(home==null) return false;
        var at=Vec3.atBottomCenterOf(home);
        return at.distanceTo(me)<=HOME_REACH&&at.distanceTo(threat)>=me.distanceTo(threat)-1;
    }
    /** How long a run to a crack is remembered before the refuge is searched again, in ticks (the search is the dear part). */
    public static final int REFUGE_KEEP=40;

    /** How many times the refuge scan is tried (each on its own random grid phase: a crack one block wide is missed by half of the
     *  step-2 grids) before the animal gives up on a crack and runs uphill. */
    public static final int REFUGE_TRIES=3;
    /** A crack for a fleeing hyrax, claimed and loose: {@link LooseSpots#refuge} over a box of 10 (step 2, 4 up, 3 down), up to
     *  {@link #REFUGE_TRIES} times, each on a new random phase. Null when none is found. */
    public static BlockPos findRefuge(Ground ground,BlockPos from,Vec3 threat,Vec3 me,Spots.Claims claims,UUID who,long now,RandomSource random) {
        var classify=creviceOf(ground);
        for(int attempt=0;attempt<REFUGE_TRIES;attempt++) {
            var cell=LooseSpots.refuge(from,10,2,4,3,random,classify,threat,me,claims,who,now);
            if(cell!=null) return cell;
        }
        return null;
    }

    /** THE ESCAPE: the home crevice when it is usable and still a crack; else a refuge crack found by {@link LooseSpots#refuge}
     *  (claimed, loose); else uphill, away from the threat; else null (the wary goal runs away). */
    public static Vec3 toCrevice(PathfinderMob mob,Vec3 threat) {
        var level=mob.level();
        var ground=new LevelGround(level);
        long now=level.getGameTime();
        var random=mob.getRandom();
        var hyrax=mob instanceof RockHyrax h?h:null;
        if(hyrax!=null) {
            var home=hyrax.home();
            if(homeUsable(mob.position(),home,threat)&&crevice(ground,home.getX(),home.getY(),home.getZ())!=LooseSpots.NO)
                return LooseSpots.point(home,home.getY(),random,LooseSpots.POINT_R);
            var kept=hyrax.keptRefuge(now,threat);
            if(kept!=null) return kept;
        }
        var cell=findRefuge(ground,mob.blockPosition(),threat,mob.position(),Spots.Claims.of(level),mob.getUUID(),now,random);
        if(cell!=null) {
            var point=LooseSpots.point(cell,cell.getY(),random,LooseSpots.POINT_R);
            if(hyrax!=null) hyrax.keepRefuge(point,now);
            return point;
        }
        return Minds.UPHILL.toward(mob,threat);
    }

    // ---------------------------------------------------------------- bask, sentinel, song

    /** The morning bask: on rock with open sky, from sunrise to mid-morning (day ticks 0 to 4000), 600 to 1800 ticks a bout. */
    public static final BaskGoal.Rules BASK=new BaskGoal.Rules(ROCK,false,0,4000,600,1800,1.0);

    /** The colony's one cell: the home snapped to a 16-block grid (the three coordinates), so every hyrax of a rock shares one watch. */
    public static BlockPos colonyKey(BlockPos home) {
        return new BlockPos(Math.floorDiv(home.getX(),16)*16+8,home.getY(),Math.floorDiv(home.getZ(),16)*16+8);
    }
    /** Where a sentinel may sit: open, rock under it and open sky over it. */
    public static boolean standable(Ground ground,Predicate<BlockPos> sky,BlockPos cell) {
        return ground.open(cell.getX(),cell.getY(),cell.getZ())&&ground.open(cell.getX(),cell.getY()+1,cell.getZ())
                &&ground.rock(cell.getX(),cell.getY()-1,cell.getZ())&&sky.test(cell);
    }
    /** THE HYRAX'S SENTINEL RULES (design 5): the watch on the colony's cell ({@code POST}, one animal), any adult out of its rest,
     *  the summit within 8 on rock with sky, a shift of 600 to 1200 ticks and then 2400 ticks of rest, the Mind's own look (no
     *  lookout), the call at fear .8, an alarm pose of 20 ticks and one call per threat per 60 ticks. */
    public static final SentinelGoal.Rules SENTINEL=new SentinelGoal.Rules(LooseSpots.POST,
            m->m instanceof RockHyrax h&&h.home()!=null?colonyKey(h.home()):null,
            m->m instanceof RockHyrax h&&h.canWatch(),8,
            (m,cell)->standable(new LevelGround(m.level()),c->m.level().canSeeSky(c),cell),
            600,1200,0,2400,null,.8F,20,60,0);

    /** The male's song (design 5): at dawn and dusk (shares of the day), when it is out and calm. Pure on the share of the day. */
    public static boolean singing(float withinDay) {
        return withinDay>=.96F||withinDay<.08F||withinDay>=.50F&&withinDay<.58F;
    }
    /** A male sings at most once in this many ticks. */
    public static final int SONG_EVERY=6000,SONG_LENGTH=100;

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. Idempotent: a test that boots the registries and registers again must not hit
     *  the frozen registry. */
    static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),ROCK_HYRAX);
        Registry.register(BuiltInRegistries.ITEM,id("rock_hyrax_spawn_egg"),ROCK_HYRAX_SPAWN_EGG);
        SpawnPlacements.register(ROCK_HYRAX,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,RockHyrax::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(ROCK_HYRAX_SPAWN_EGG);
        });
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(ROCK_HYRAX,RockHyrax.createAttributes());
    }
    /** Called from {@link MoreFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory
     *  form). The only {@code addSpawn} of the animal, behind {@code MoreFaunaContent.live}: a dark animal adds nothing to any list. */
    static void registerSpawns() {
        if(!MoreFaunaContent.live(ID)) return;
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES).or(BiomeSelectors.includeByKey(MOD_BIOMES)),
                MobCategory.CREATURE,ROCK_HYRAX,WEIGHT,LEAST,MOST);
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData spawnerData() {
        return new MobSpawnSettings.SpawnerData(ROCK_HYRAX,net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
