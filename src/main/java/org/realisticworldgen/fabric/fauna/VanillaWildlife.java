package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.BlindCaveFish;
import org.realisticworldgen.fabric.BrownBearContent;
import org.realisticworldgen.fabric.FlyingFish;
import org.realisticworldgen.fabric.SpawnRates;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.VanillaLandSpawns;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.WhaleRoads;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Extra choices for Minecraft's own rolls. The engine still owns the schedule, number
 * of attempts, distance checks, category limits and positions of candidate groups. */
public final class VanillaWildlife {
    private VanillaWildlife() {}
    private static final Set<String> LIGHT=Set.of("earthworm","ice_worm","mole_crab","starfish",
            "garden_snail","pond_snail","sea_slug","freshwater_mussel","harvester_ant");
    private static final Set<String> SITES=Set.of("bat_colony","oilbird","termite","harvester_ant","pocket_gopher");
    private static final Set<String> HANGING=Set.of("three_toed_sloth","spectacled_flying_fox","malayan_colugo");
    private static final Set<String> CAVE=Set.of("blind_cave_fish","cave_olm","squat_lobster","cave_woodrat",
            "bat_colony","oilbird","cave_swiftlet","lava_lizard");
    private record Animal(String id,EntityType<?> type,MobCategory category,LandStock.Row land,
                          List<SmallFaunaStock.Species> small) {
        boolean site(){return SITES.contains(id);}
        boolean water(){
            return !small.isEmpty()?!small.getFirst().landSide():category==MobCategory.WATER_AMBIENT
                    ||category==MobCategory.WATER_CREATURE||category==MobCategory.UNDERGROUND_WATER_CREATURE
                    ||SpawnPlacements.getPlacementType(type)==SpawnPlacementTypes.IN_WATER;
        }
        boolean stockOnly(){
            return land!=null&&VanillaLandSpawns.isStockOnly(land)||!small.isEmpty()||site()||id.equals("crayfish");
        }
        boolean needsWater(){
            if(land!=null||site())return false;
            if(id.equals("crayfish"))return true;
            return !small.isEmpty()&&small.stream().allMatch(row->!row.landSide()&&!row.id.equals("dipper"));
        }
    }
    private record Choice(Animal animal,SpawnerData data) {}
    private static final Map<EntityType<?>,Animal> TYPES=new IdentityHashMap<>();
    private static final Map<MobCategory,List<Choice>> CHOICES=new EnumMap<>(MobCategory.class);
    private static final Set<MobCategory> WATER_ONLY=EnumSet.noneOf(MobCategory.class);

    // Selection and pack rechecks usually read the same immutable biome table. Keep one entry
    // per category and worker. A new base list (including a data reload) always misses.
    private record LastChoices(String biome,boolean generation,WeightedList<SpawnerData> base,
                               WeightedList<SpawnerData> result) {}
    private static final ThreadLocal<LastChoices[]> LAST=ThreadLocal.withInitial(()->new LastChoices[MobCategory.values().length]);

    /** Called after all registrations. SpawnerData rejects raw MISC types, so build the category index first. */
    public static synchronized void install() {
        if(!CHOICES.isEmpty())return;
        var roster=new ArrayList<Animal>();
        for(String id:VanillaHabitats.ids()) {
            var type=BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.fromNamespaceAndPath("realistic_worldgen",id)).orElseThrow();
            var land=VanillaLandSpawns.rows().stream().filter(r->r.type().get()==type).findFirst().orElse(null);
            var small=SmallFaunaStock.TABLE.stream().filter(s->s.type()==type).toList();
            var category=type.getCategory();
            if(category==MobCategory.MISC) {
                if(id.equals("crayfish")||!small.isEmpty()&&!small.getFirst().landSide())category=MobCategory.WATER_AMBIENT;
                else if(Set.of("gorilla","chimpanzee","red_panda","wolverine","stoat","frostling","snow_monkey","spider_monkey",
                        "ring_tailed_lemur","opossum","fennec","flamingo").contains(id))category=MobCategory.CREATURE;
                else category=MobCategory.AMBIENT;
            }
            var animal=new Animal(id,type,category,land,small);
            roster.add(animal);
            TYPES.put(type,animal);
        }
        for(var a:roster) {
            int min=1,max=1;
            if(a.land!=null) {
                min=Math.min(4,a.land.groupMin());
                max=Math.min(4,a.land.groupMax());
            } else if(!a.small.isEmpty()) {
                min=Math.min(4,a.small.getFirst().groupMin);
                max=Math.min(4,a.small.getFirst().groupMax);
            }
            // Extra habitats such as dappled forests use the same family size as registered bear biomes.
            var data=new SpawnerData(a.type,a.type==BrownBearContent.BROWN_BEAR||a.type==BrownBearContent.BLACK_BEAR
                    ?BrownBearContent.NATURAL_GROUP:min==max?ConstantInt.of(min):UniformInt.of(min,max));
            if(data.type()!=a.type)throw new IllegalStateException("Invalid natural spawn type "+a.id);
            CHOICES.computeIfAbsent(a.category,c->new ArrayList<>()).add(new Choice(a,data));
        }
        indexWaterChoices();
    }

    // Classify the installed rows, not a hardcoded category. Mixed lists must keep
    // testing individual locations (including dippers in the air above a stream).
    private static void indexWaterChoices() {
        WATER_ONLY.clear();
        CHOICES.forEach((category,rows)->{
            var stock=rows.stream().map(Choice::animal).filter(Animal::stockOnly).toList();
            if(!stock.isEmpty()&&stock.stream().allMatch(Animal::needsWater))WATER_ONLY.add(category);
        });
    }

    enum WaterSite {
        DRY,OPEN,BED;

        static WaterSite at(BlockGetter level,BlockPos pos) {
            if(!level.getFluidState(pos).is(FluidTags.WATER))return DRY;
            return level.getFluidState(pos.below()).isEmpty()?BED:OPEN;
        }

        boolean allows(SmallFaunaStock.Spot spot) {
            return switch(spot) {
                case LAND -> false;
                case WATER -> this!=DRY;
                case BED,BURROW -> this==BED;
            };
        }
    }

    public static MobCategory category(EntityType<?> type) {
        var animal=TYPES.get(type);
        return animal==null?type.getCategory():animal.category;
    }
    /** Natural admission uses the same strict radius as the first snail/slug player check.
     * Other light animals keep their category distance, including the boundary. */
    public static boolean lightInRange(Entity body,MobCategory category,double distanceSq) {
        int max=category.getDespawnDistance();
        if(!(distanceSq>24*24&&distanceSq<=max*max))return false;
        return !(body instanceof Snail||body instanceof SeaSlug)
                ||distanceSq<SmallFaunaStock.FAR_GONE*SmallFaunaStock.FAR_GONE;
    }

    public static boolean light(EntityType<?> type) {
        var animal=TYPES.get(type);
        return animal!=null&&LIGHT.contains(animal.id);
    }
    public static boolean managed(EntityType<?> type) {return TYPES.containsKey(type);}
    public static boolean water(EntityType<?> type) {
        var animal=TYPES.get(type);
        return animal!=null&&animal.water();
    }
    public static boolean custom(ServerLevel level) {return SpawnRates.custom()&&MobSpawns.planet(level)!=null;}

    static String biome(ServerLevelAccessor level,BlockPos pos) {
        var biome=level.getBiome(pos);
        var key=biome.unwrapKey().orElse(null);
        if(key!=null) {
            var id=key.identifier();
            if(id.getNamespace().equals("minecraft"))return id.getPath();
            if(id.getNamespace().equals("realistic_worldgen")&&SnowCountry.polar(id.getPath()))return id.getPath();
        }
        // One cache key for other cold modded biomes, without accepting a warm namespace lookalike.
        return SnowCountry.coldBiome(biome.value().getBaseTemperature())?"@cold":null;
    }

    /** Only ordinary biome lists reach this method. Structure-specific overrides keep priority. */
    public static WeightedList<SpawnerData> choices(ServerLevelAccessor level,BlockPos pos,MobCategory category,
                                                     WeightedList<SpawnerData> existing,boolean generation) {
        var rows=CHOICES.get(category);
        if(rows==null||level.getLevel().dimension()!=Level.OVERWORLD)return existing;
        var planet=MobSpawns.planet(level);
        if(planet!=null&&(generation||SpawnRates.custom()))return existing;
        if(planet==null)return biomeChoices(biome(level,pos),category,existing,generation);
        // Share the two fluid checks within this call only. The next roll, even
        // a pack recheck at the same coordinates, observes the current blocks.
        var server=level.getLevel();
        boolean waterOnly=WATER_ONLY.contains(category);
        WaterSite water=null;
        WeightedList.Builder<SpawnerData> builder=null;
        for(var choice:rows) {
            var a=choice.animal;
            if(!a.stockOnly()||contains(existing,a.type))continue;
            if(waterOnly&&water==null) {
                water=WaterSite.at(server,pos);
                if(water==WaterSite.DRY)return existing;
            }
            if(!planetSite(a,server,planet,pos,water))continue;
            if(builder==null)builder=WeightedList.<SpawnerData>builder().addAll(existing);
            builder.add(choice.data,1);
        }
        return builder==null?existing:builder.build();
    }

    public static WeightedList<SpawnerData> biomeChoices(String biome,MobCategory category,
                                                         WeightedList<SpawnerData> existing,boolean generation) {
        var rows=CHOICES.get(category);
        if(rows==null||biome==null)return existing;
        var recent=LAST.get();
        var last=recent[category.ordinal()];
        if(last!=null&&last.base==existing&&last.generation==generation&&last.biome.equals(biome))return last.result;
        var result=buildChoices(biome,category,existing,generation,rows);
        recent[category.ordinal()]=new LastChoices(biome,generation,existing,result);
        return result;
    }

    private static WeightedList<SpawnerData> buildChoices(String biome,MobCategory category,
                                                         WeightedList<SpawnerData> existing,boolean generation,List<Choice> rows) {
        // Some legacy planet registrations cover the entire Overworld. In an ordinary biome
        // an impossible entry would consume the roll before the habitat predicate rejected it.
        if(existing.unwrap().stream().anyMatch(e->excluded(e.value().type(),category,biome,generation))) {
            var retained=WeightedList.<SpawnerData>builder();
            for(var entry:existing.unwrap()) {
                if(!excluded(entry.value().type(),category,biome,generation))retained.add(entry.value(),entry.weight());
            }
            existing=retained.build();
        }
        WeightedList.Builder<SpawnerData> builder=null;
        for(var choice:rows) {
            var a=choice.animal;
            if(excluded(a.type,category,biome,generation)||contains(existing,a.type))continue;
            if(builder==null)builder=WeightedList.<SpawnerData>builder().addAll(existing);
            builder.add(choice.data,1);
        }
        return builder==null?existing:builder.build();
    }

    private static boolean excluded(EntityType<?> type,MobCategory category,String biome,boolean generation) {
        var animal=TYPES.get(type);
        return animal!=null&&(category!=animal.category||!VanillaHabitats.accepts(animal.id,biome)
                ||generation&&(animal.water()||animal.site()||HANGING.contains(animal.id)));
    }

    private static boolean contains(WeightedList<SpawnerData> list,EntityType<?> type) {
        for(var entry:list.unwrap())if(entry.value().type()==type)return true;
        return false;
    }

    private static boolean planetSite(Animal a,ServerLevel level,PlanetModel planet,BlockPos pos,WaterSite water) {
        if(a.land!=null)return VanillaLandSpawns.accepts(a.land,level,planet,pos);
        if(a.site())return VanillaSiteSpawns.accepts(a.id,level,pos,true);
        if(a.id.equals("crayfish"))return (water==null?WaterSite.at(level,pos):water)==WaterSite.BED;
        for(var row:a.small) {
            boolean suitable=water==null?planetLocation(row,level,pos):water.allows(row.spot);
            if(!suitable)continue;
            if(planetDomain(row,level,planet,pos))return true;
        }
        return false;
    }

    private static boolean planetDomain(SmallFaunaStock.Species row,ServerLevel level,PlanetModel planet,BlockPos pos) {
        if(SmallFaunaStock.domainHolds(planet,row,pos.getX(),pos.getZ()))return true;
        // Narrow valley and forest biomes can be colder than the broader planet climate cell.
        return row.id.equals("stoat")&&VanillaHabitats.accepts(row.id,biome(level,pos));
    }

    static boolean planetLocation(SmallFaunaStock.Species row,ServerLevel level,BlockPos pos) {
        // Dippers use the land pool, but stand in the air above a shallow, flowing riffle.
        if(row.id.equals("dipper"))return level.getBlockState(pos).isAir()&&level.getFluidState(pos.below()).is(FluidTags.WATER);
        if(row.landSide()) {
            var feet=level.getBlockState(pos);
            return (feet.isAir()||snowAtFeet(row.id,feet))&&level.getBlockState(pos.below()).isSolid();
        }
        return location(row,level,pos);
    }

    // One snow layer has no collision at foot level. The species' normal sky,
    // climate and substrate checks still apply to the solid block beneath it.
    static boolean snowAtFeet(String rowId,BlockState state) {
        return state.getBlock() instanceof SnowLayerBlock&&state.getValue(SnowLayerBlock.LAYERS)==1&&switch(rowId) {
            case "ptarmigan","bunting_flock","ice_worm","stoat","frostling" -> true;
            default -> false;
        };
    }

    private static boolean location(SmallFaunaStock.Species row,ServerLevelAccessor level,BlockPos pos) {
        if(row.landSide())return level.getBlockState(pos).isAir()&&level.getBlockState(pos.below()).isSolid();
        if(!level.getFluidState(pos).is(FluidTags.WATER))return false;
        return row.spot==SmallFaunaStock.Spot.WATER||level.getFluidState(pos.below()).isEmpty();
    }

    /** Only the registered world-specific predicate is replaced in ordinary worlds. Distance,
     * obstruction, pack size, spawn potential, local and global counts all remain in NaturalSpawner. */
    public static boolean rules(EntityType<?> type,ServerLevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                RandomSource random,java.util.function.BooleanSupplier original) {
        var a=TYPES.get(type);
        if(a==null||level.getLevel().dimension()!=Level.OVERWORLD)return original.getAsBoolean();
        if(a.id.equals("earthworm")&&reason==EntitySpawnReason.NATURAL&&!custom(level.getLevel()))
            return WormRain.natural(level.getLevel(),pos);
        var planet=MobSpawns.planet(level);
        if(planet!=null) {
            if(SpawnRates.custom()||reason!=EntitySpawnReason.NATURAL||!a.stockOnly())return original.getAsBoolean();
            if(a.site())return VanillaSiteSpawns.accepts(a.id,level.getLevel(),pos,true);
            if(a.small.isEmpty())return original.getAsBoolean();
            for(var row:a.small) {
                if(!planetLocation(row,level.getLevel(),pos)||!planetDomain(row,level.getLevel(),planet,pos)
                        ||!row.when.accepts(level.getLevel(),pos))continue;
                if(row.accepts.accepts(level.getLevel(),pos))return true;
            }
            return false;
        }
        if(!VanillaHabitats.accepts(a.id,biome(level,pos)))return false;
        if(a.id.equals("stoat"))return SnowCountry.stoatSite(level,pos);
        if(a.id.equals("frostling"))return SnowCountry.frostlingSite(level,pos);
        // The woodrat's registered hall limit and lava clearance also work without a planet.
        if(reason==EntitySpawnReason.NATURAL&&a.id.equals("cave_woodrat"))return original.getAsBoolean();
        if(a.id.equals("mole"))return Mole.softTop(level,pos);
        if(a.id.equals("mole_crab"))return level.getBlockState(pos).isAir()&&MobSpawns.wetSand(level.getLevel(),pos.below());
        if(a.id.equals("ice_worm"))return level.getBlockState(pos).isAir()&&MobSpawns.iceTop(level.getBlockState(pos.below()))
                &&IceWorm.dim(level.getLevel().getDefaultClockTime(),level.getLevel().isRaining());
        if(reason==EntitySpawnReason.NATURAL&&a.land!=null&&!a.land.when().allows(level.getLevel().isDarkOutside()))return false;
        if(a.id.equals("duck")&&(reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION))
            return level.getBlockState(pos).isAir()&&level.getRawBrightness(pos,0)>8&&duckSurface(level,pos);
        if(a.id.equals("vicuna")&&(reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION))
            return VicunaContent.openGround(level,pos)&&level.getRawBrightness(pos,0)>8;
        if(a.id.equals("yeti_crab_cluster"))return reason==EntitySpawnReason.NATURAL&&YetiCrabCluster.hasVanillaSite(level.getLevel(),pos);
        if(a.site())return reason==EntitySpawnReason.NATURAL&&VanillaSiteSpawns.accepts(a.id,level.getLevel(),pos,false);
        if(a.category==MobCategory.MONSTER)return monster(type,level,reason,pos,random);
        if(HANGING.contains(a.id)) {
            var above=level.getBlockState(pos.above());
            return (above.is(BlockTags.LOGS)||above.is(BlockTags.LEAVES))&&level.getBlockState(pos).isAir();
        }
        if(CAVE.contains(a.id)&&level.canSeeSky(pos))return false;
        if(reason==EntitySpawnReason.NATURAL&&a.water())return vanillaWater(a,level,pos);
        if(!a.small.isEmpty()) {
            // The vanilla biome replaces the climate column. Keep the lizard's registered
            // rock and sky checks and the same dry daylight window as the stock row.
            if(reason==EntitySpawnReason.NATURAL&&a.id.equals("lizard")) {
                var row=a.small.getFirst();
                return location(row,level,pos)&&original.getAsBoolean()&&row.when.accepts(level.getLevel(),pos);
            }
            // Open-country birds keep their own hours and need sky on vanilla terrain.
            boolean tundra=a.id.equals("snowy_owl")||a.id.equals("ptarmigan")||a.id.equals("snow_bunting");
            if(reason==EntitySpawnReason.NATURAL&&(tundra||a.id.equals("barn_owl")||a.id.equals("burrowing_owl"))) {
                if(!a.small.getFirst().when.accepts(level.getLevel(),pos)||!level.canSeeSky(pos))return false;
                // A single snow layer leaves room at foot level but cannot support a bird above it.
                if(tundra&&level.getBlockState(pos).is(Blocks.SNOW))
                    return MobSpawns.freeCell(level,pos)&&level.getBlockState(pos.below()).isSolid();
            }
            for(var row:a.small)if(location(row,level,pos))return true;
            return false;
        }
        if(a.water())return level.getFluidState(pos).is(FluidTags.WATER);
        // The vanilla coast replaces the lava-shore climate check. Keep the iguana's footing and free air.
        if(a.id.equals("marine_iguana")&&(reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION)) {
            var floor=level.getBlockState(pos.below());
            return level.getBlockState(pos).isAir()&&floor.isSolid()&&MarineIguanaContent.spawnFloor(floor)
                    &&level.getRawBrightness(pos,0)>8;
        }
        return level.getFluidState(pos).isEmpty()&&level.getBlockState(pos.below()).isSolid()
                &&(CAVE.contains(a.id)||level.getRawBrightness(pos,0)>8);
    }

    /** Vanilla biomes stand in for planet climate and currents. Keep the physical checks
     * that depend only on the blocks at the chosen site. */
    private static boolean vanillaWater(Animal a,ServerLevelAccessor level,BlockPos pos) {
        switch(a.id) {
            case "blind_cave_fish","cave_olm": {
                // Covered caves can still be lit. Only the fish takes running water.
                var fluid=level.getFluidState(pos);
                return fluid.is(FluidTags.WATER)&&(fluid.isSource()||a.id.equals("blind_cave_fish"))
                        &&level.getBrightness(LightLayer.BLOCK,pos)<=BlindCaveFish.LIGHT;
            }
            case "hippo": {
                // Hippos walk the bed. Count open water up to the first cell beyond their pool depth.
                if(!bedBelow(level,pos))return false;
                var cursor=pos.mutable();
                int depth=0;
                while(depth<=HippoContent.DEPTH_MAX&&swimmable(level,cursor)) {
                    depth++;
                    cursor.move(net.minecraft.core.Direction.UP);
                }
                return HippoContent.depthInRange(depth);
            }
            case "american_white_pelican": return PoolLife.vanillaSite(level,pos,PoolLife.BAY);
            case "alligator_snapping_turtle": return PoolLife.vanillaSite(level,pos,PoolLife.RIVER);
            case "australian_lungfish": return PoolLife.vanillaSite(level,pos,PoolLife.STILL);
            case "whale": return deepWater(level,pos,WhaleRoads.ROAD_DEEP);
            case "orca": return deepWater(level,pos,WhaleRoads.ORCA_DEEP);
            case "narwhal": return deepWater(level,pos,MobSpawns.NARWHAL_DEEP);
            case "whale_shark": return WhaleSharkContent.clearWater(level,pos);
            case "wandering_albatross": return Albatross.water(level,pos);
            case "marine_hatchetfish": return Hatchetfish.water(level,pos);
            case "oarfish": return Oarfish.water(level,pos);
            case "flying_fish": return FlyingFish.surfaceWater(level,pos);
            case "sailfish": return Sailfish.water(level,pos);
            case "ocean_sunfish": return Sunfish.water(level,pos);
            case "spotted_garden_eel": return GardenEelContent.onSand(level,pos);
            case "bobbit_worm": return BobbitWorm.water(level,pos);
            case "giant_isopod": return level.getFluidState(pos).is(FluidTags.WATER)&&level.getBlockState(pos.below()).isSolid();
            case "starfish": return level.getFluidState(pos).is(FluidTags.WATER)&&Starfish.bedHolds(level,pos);
            case "decorator_crab","peacock_mantis_shrimp": return ReefAnimal.water(level,pos);
            case "pond_snail","sea_slug": {
                // Crawlers treat a climbable stem as support. Starting inside it fails their first footing check.
                var cell=level.getBlockState(pos);
                return cell.getFluidState().is(FluidTags.WATER)&&cell.getCollisionShape(level,pos).isEmpty()
                        &&!(a.id.equals("sea_slug")?SeaSlug.climbablePlant(cell):PondSnail.climbablePlant(cell))
                        &&bedBelow(level,pos);
            }
            case "manatee": return level.getFluidState(pos).is(FluidTags.WATER)
                    &&SmallFaunaStock.Rules.depthIn(level,pos,ManateeContent.LEAST,ManateeContent.MOST)
                    &&ManateeContent.seagrassNear(level,pos);
            case "freshwater_mussel": return level.getFluidState(pos).is(FluidTags.WATER)
                    &&FreshwaterMusselContent.bedBlock(level.getBlockState(pos.below()))
                    &&SmallFaunaStock.Rules.depthIn(level,pos,FreshwaterMusselContent.DEPTH_LEAST,FreshwaterMusselContent.DEPTH_MOST);
            case "squat_lobster": return SquatLobster.spawnPool(level,pos);
            case "crayfish": return level.getFluidState(pos).is(FluidTags.WATER)&&bedBelow(level,pos);
        }
        if(a.small.isEmpty())return level.getFluidState(pos).is(FluidTags.WATER);
        for(var row:a.small) {
            if(row.spot==SmallFaunaStock.Spot.BED) {
                if(level.getFluidState(pos).is(FluidTags.WATER)&&bedBelow(level,pos))return true;
            } else if(location(row,level,pos))return true;
        }
        return false;
    }

    // MOTION_BLOCKING puts the duck in air above the pond. A dry bank may be
    // flush with the surface or one block higher. Never fetch a missing neighbour.
    private static boolean duckSurface(ServerLevelAccessor level,BlockPos pos) {
        var floor=pos.below();
        if(swimmable(level,floor))return true;
        var ground=level.getBlockState(floor);
        if(!ground.isSolid()||!ground.getFluidState().isEmpty())return false;
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var edge=floor.relative(side);
            if(!level.hasChunkAt(edge))continue;
            if(swimmable(level,edge)&&level.getBlockState(edge.above()).isAir()
                    ||level.getBlockState(edge).isAir()&&swimmable(level,edge.below()))return true;
        }
        return false;
    }

    private static boolean bedBelow(ServerLevelAccessor level,BlockPos pos) {
        var below=pos.below();
        var state=level.getBlockState(below);
        return state.getFluidState().isEmpty()&&!state.getCollisionShape(level,below).isEmpty();
    }

    // In a vanilla ocean there is no model column. Count contiguous, swimmable
    // water on both sides of the candidate, stopping as soon as the animal fits.
    // Only a single vertical column is read. The surface is a valid swim depth.
    private static boolean deepWater(ServerLevelAccessor level,BlockPos pos,double minimum) {
        var cursor=pos.mutable();
        if(!swimmable(level,cursor)) return false;
        int depth=1;
        while(depth<minimum&&swimmable(level,cursor.move(net.minecraft.core.Direction.UP))) depth++;
        cursor.set(pos);
        while(depth<minimum&&swimmable(level,cursor.move(net.minecraft.core.Direction.DOWN))) depth++;
        return depth>=minimum;
    }

    private static boolean swimmable(ServerLevelAccessor level,BlockPos pos) {
        var state=level.getBlockState(pos);
        return state.getFluidState().is(FluidTags.WATER)&&state.getCollisionShape(level,pos).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static boolean monster(EntityType<?> type,ServerLevelAccessor level,EntitySpawnReason reason,
                                   BlockPos pos,RandomSource random) {
        return Monster.checkMonsterSpawnRules((EntityType<? extends Mob>)type,level,reason,pos,random);
    }

    public static void prepare(Mob mob,ServerLevel level) {
        var a=TYPES.get(mob.getType());
        if(a!=null&&a.site()&&!custom(level))VanillaSiteSpawns.prepare(mob,level);
    }
}
