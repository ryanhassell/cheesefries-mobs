package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.BlindCaveFish;
import org.realisticworldgen.fabric.BrownBearContent;
import org.realisticworldgen.fabric.FlyingFish;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.PenguinContent;
import org.realisticworldgen.fabric.SpawnRates;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.VanillaLandSpawns;
import org.realisticworldgen.planet.LimnicLakes;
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
            "bat_colony","oilbird","cave_swiftlet","cave_cricket");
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
    private record LastChoices(String biome,boolean generation,boolean planet,WeightedList<SpawnerData> base,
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
        DimensionWildlife.install();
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

    /** Extra stock has its own local ceiling when enabled. Naturally rolled
     * animals always count, including ordinary individuals of stocked species. */
    public static MobCategory recount(Entity body,boolean custom) {
        var a=TYPES.get(body.getType());
        if(a==null)return body.getType().getCategory();
        if(custom&&(body instanceof SmallFauna small&&small.stocked()
                ||body instanceof org.realisticworldgen.fabric.Crayfish crayfish&&crayfish.stocked()
                ||a.site()&&!(body instanceof CaveColony)))return MobCategory.MISC;
        return a.category;
    }
    /** Natural admission uses the same strict radius as the first snail/slug player check.
     * Other light animals keep their category distance, including the boundary. */
    public static boolean lightInRange(Entity body,MobCategory category,double distanceSq) {
        int max=category.getDespawnDistance();
        if(!(distanceSq>24*24&&distanceSq<=max*max))return false;
        return !(body instanceof Snail||body instanceof SeaSlug)
                ||distanceSq<SmallFaunaStock.FAR_GONE*SmallFaunaStock.FAR_GONE;
    }

    /** These non-Mobs count against the natural cap but inherit Entity's empty
     * despawn check. Stagger their player checks. Trails, snails and slugs
     * already check their own ranges. Eggs and extra stock never come here. */
    public static void markNaturalLight(Entity body) {
        if(body instanceof FlatSprite sprite&&!(body instanceof AntTrail))
            sprite.naturalWatch=1+Math.floorMod(body.getId(),FlatSprite.CHECK_EVERY);
        else if(body instanceof FreshwaterMussel mussel)
            mussel.naturalWatch=1+Math.floorMod(body.getId(),Crawler.CHECK_EVERY);
    }

    static void checkLightRange(Entity body) {
        if(!(body.level() instanceof ServerLevel level)||body.isRemoved()||body.hasCustomName()
                ||body.isPassenger()||body.isVehicle())return;
        var player=level.getNearestPlayer(body,-1.0);
        int max=category(body.getType()).getDespawnDistance();
        if(player!=null&&player.distanceToSqr(body)>max*max)body.discard();
    }

    public static boolean light(EntityType<?> type) {
        var animal=TYPES.get(type);
        return animal!=null&&LIGHT.contains(animal.id);
    }
    public static boolean managed(EntityType<?> type) {return TYPES.containsKey(type)||DimensionWildlife.managed(type);}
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
            var known=BiomeResidents.BIOMES.get(id.getPath());
            if(known!=null?known.namespace().equals(id.getNamespace()):id.getNamespace().equals("minecraft"))
                return id.getPath();
        }
        // One cache key for other cold modded biomes, without accepting a warm namespace lookalike.
        return SnowCountry.coldBiome(biome.value().getBaseTemperature())?"@cold":null;
    }

    /** Only ordinary biome lists reach this method. Structure-specific overrides keep priority. */
    public static WeightedList<SpawnerData> choices(ServerLevelAccessor level,BlockPos pos,MobCategory category,
                                                     WeightedList<SpawnerData> existing,boolean generation) {
        var dimension=level.getLevel().dimension();
        if(dimension!=Level.OVERWORLD)
            return generation?existing:DimensionWildlife.choices(dimension,level,pos,category,existing);
        var rows=CHOICES.get(category);
        if(rows==null)return existing;
        var planet=MobSpawns.planet(level);
        existing=biomeChoices(level,pos,category,existing,generation,planet!=null);
        if(planet==null||generation||SpawnRates.custom())return existing;
        if(category==MobCategory.AMBIENT)existing=MoleBankChoices.at(existing,level.getLevel(),pos);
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

    static WeightedList<SpawnerData> biomeChoices(ServerLevelAccessor level,BlockPos pos,MobCategory category,
                                                   WeightedList<SpawnerData> existing,boolean generation,boolean planet) {
        // NoiseBasedChunkGenerator passes the chunk corner at maximum Y. Many planet biomes
        // end just above the terrain. Read the generation region once at the surface for the
        // initial pack, leaving the actual spawn positions to the usual habitat checks.
        if(generation&&planet&&category==MobCategory.CREATURE) {
            var chunk=ChunkPos.containing(pos);
            int x=chunk.getMiddleBlockX(),z=chunk.getMiddleBlockZ();
            pos=new BlockPos(x,Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),z);
        }
        var habitat=biome(level,pos);
        var choices=biomeChoices(habitat,category,existing,generation,planet);
        // Only restore the registered row at a bank. Generation rolls for a whole
        // chunk before picking feet. Keep both decisions outside the biome cache.
        if(!planet&&category==MobCategory.CREATURE&&"savanna".equals(habitat)&&choices!=existing) {
            for(var row:existing.unwrap())if(row.value().type()==CrocodileContent.CROCODILE
                    &&!contains(choices,CrocodileContent.CROCODILE)
                    &&(generation?savannaBankInChunk(level,pos):savannaBank(level,pos,false)))
                return WeightedList.<SpawnerData>builder().addAll(choices).add(row.value(),row.weight()).build();
        }
        return choices;
    }

    public static WeightedList<SpawnerData> biomeChoices(String biome,MobCategory category,
                                                         WeightedList<SpawnerData> existing,boolean generation) {
        return biomeChoices(biome,category,existing,generation,false);
    }

    static WeightedList<SpawnerData> biomeChoices(String biome,MobCategory category,
                                                  WeightedList<SpawnerData> existing,boolean generation,boolean planet) {
        var rows=CHOICES.get(category);
        if(rows==null||biome==null)return existing;
        var recent=LAST.get();
        var last=recent[category.ordinal()];
        if(last!=null&&last.base==existing&&last.generation==generation&&last.planet==planet&&last.biome.equals(biome))
            return last.result;
        var result=buildChoices(biome,category,existing,generation,planet,rows);
        recent[category.ordinal()]=new LastChoices(biome,generation,planet,existing,result);
        return result;
    }

    private static WeightedList<SpawnerData> buildChoices(String biome,MobCategory category,
                                                         WeightedList<SpawnerData> existing,boolean generation,boolean planet,List<Choice> rows) {
        // Some legacy planet registrations cover the entire Overworld. In an ordinary biome
        // an impossible entry would consume the roll before the habitat predicate rejected it.
        if(!planet&&existing.unwrap().stream().anyMatch(e->excluded(e.value().type(),category,biome,generation))) {
            var retained=WeightedList.<SpawnerData>builder();
            for(var entry:existing.unwrap()) {
                if(!excluded(entry.value().type(),category,biome,generation))retained.add(entry.value(),entry.weight());
            }
            existing=retained.build();
        }
        WeightedList.Builder<SpawnerData> builder=null;
        for(var choice:rows) {
            var a=choice.animal;
            if(planet&&!BiomeResidents.includes(biome,a.id))continue;
            if(excluded(a.type,category,biome,generation)||contains(existing,a.type))continue;
            if(builder==null)builder=WeightedList.<SpawnerData>builder().addAll(existing);
            builder.add(choice.data,1);
        }
        return builder==null?existing:builder.build();
    }

    private static boolean excluded(EntityType<?> type,MobCategory category,String biome,boolean generation) {
        var animal=TYPES.get(type);
        return animal!=null&&(category!=animal.category||!VanillaHabitats.accepts(animal.id,biome)
                ||generation&&(animal.water()||animal.site()||HANGING.contains(animal.id)||CAVE.contains(animal.id)));
    }

    static boolean contains(WeightedList<SpawnerData> list,EntityType<?> type) {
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
            case "ptarmigan","bunting_flock","ice_worm","stoat","frostling","emperor_penguin" -> true;
            default -> false;
        };
    }

    private static boolean location(SmallFaunaStock.Species row,ServerLevelAccessor level,BlockPos pos) {
        if(row.landSide())return level.getBlockState(pos).isAir()&&level.getBlockState(pos.below()).isSolid();
        if(!level.getFluidState(pos).is(FluidTags.WATER))return false;
        return row.spot==SmallFaunaStock.Spot.WATER||level.getFluidState(pos.below()).isEmpty();
    }

    /** Named residents use the same physical site checks on both world types. Distance,
     * obstruction, pack size, spawn potential, local and global counts all remain in NaturalSpawner. */
    public static boolean rules(EntityType<?> type,ServerLevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                RandomSource random,java.util.function.BooleanSupplier original) {
        var a=TYPES.get(type);
        // Dedicated Nether and End creatures carry their own dimension-aware placement predicate.
        if(a==null)return original.getAsBoolean();
        var dimension=level.getLevel().dimension();
        if(dimension==Level.NETHER||dimension==Level.END)return false;
        if(dimension!=Level.OVERWORLD)return original.getAsBoolean();
        // Generation tests the sampled column before clamping a wide body into its chunk.
        // Even an exactly one-block-wide animal shifts inward at the minimum edge.
        if(reason==EntitySpawnReason.CHUNK_GENERATION
                &&(a.id.equals("walrus")||a.category==MobCategory.CREATURE&&type.getWidth()>=1F
                    &&SpawnPlacements.getPlacementType(type)==SpawnPlacementTypes.ON_GROUND)
                &&!SpawnPlacements.isSpawnPositionOk(type,level,pos))return false;
        if(a.id.equals("earthworm")&&reason==EntitySpawnReason.NATURAL&&!custom(level.getLevel()))
            return WormRain.natural(level.getLevel(),pos);
        var planet=MobSpawns.planet(level);
        String habitat=biome(level,pos);
        boolean resident=BiomeResidents.includes(habitat,a.id);
        if(planet!=null&&(!resident||a.category==MobCategory.MONSTER&&!habitat.equals("sulfur_caves")
                ||reason!=EntitySpawnReason.NATURAL&&reason!=EntitySpawnReason.CHUNK_GENERATION)) {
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
        if(planet==null&&a.id.equals("crocodile")&&"savanna".equals(habitat))
            return (reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION)
                    &&savannaBank(level,pos,reason==EntitySpawnReason.CHUNK_GENERATION);
        if(!VanillaHabitats.accepts(a.id,habitat))return false;
        // A biome cell at a gas hollow's edge also includes safe ground above the gas.
        if(planet!=null&&habitat.equals("limnic_gas")
                &&pos.getY()<LimnicLakes.of(planet).surface(pos.getX(),pos.getZ()))return false;
        if(a.id.equals("cave_cricket")||a.id.equals("cave_woodrat"))
            return reason==EntitySpawnReason.NATURAL&&!level.canSeeSky(pos)&&original.getAsBoolean();
        if(a.id.equals("bat_colony")||a.id.equals("oilbird"))
            return reason==EntitySpawnReason.NATURAL&&(VanillaSiteSpawns.roost(level,pos)
                    ||planet!=null&&"subterranean_delta".equals(habitat)
                    &&VanillaSiteSpawns.deltaRoost(level,pos,a.id.equals("bat_colony")));
        if(a.id.equals("puddling_butterflies")&&!ButterflySites.sunny(level.getLevel(),pos))return false;
        if(a.id.equals("lava_lizard")) {
            if(!level.getBlockState(pos).isAir())return false;
            // The overworld sulfur biome contains native sulfur in place of the planet's basalt.
            if(habitat.equals("sulfur_caves"))return !level.canSeeSky(pos)&&level.getBlockState(pos.below()).isSolid();
            return original.getAsBoolean();
        }
        if(a.id.equals("stoat"))return SnowCountry.stoatSite(level,pos);
        if(a.id.equals("frostling"))return SnowCountry.frostlingSite(level,pos);
        if(a.id.equals("mole"))return Mole.softTop(level,pos);
        if(a.id.equals("mole_crab"))return level.getBlockState(pos).isAir()&&MobSpawns.wetSand(level,pos.below());
        if(a.id.equals("ice_worm"))return (level.getBlockState(pos).isAir()||snowAtFeet(a.id,level.getBlockState(pos)))
                &&MobSpawns.iceTop(level.getBlockState(pos.below()))
                &&(planet==null||habitat.equals("ice_caves")?IceWorm.dim(level.getLevel().getDefaultClockTime(),level.getLevel().isRaining())
                :FaunaTwoRows.Gate.ICE_WORM.accepts(level.getLevel(),pos));
        if(reason==EntitySpawnReason.NATURAL&&a.land!=null&&!a.land.when().allows(level.getLevel().isDarkOutside()))return false;
        if(a.id.equals("duck")&&(reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION))
            return level.getBlockState(pos).isAir()&&level.getRawBrightness(pos,0)>8&&duckSurface(level,pos,reason);
        if(a.id.equals("vicuna")&&(reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION))
            return VicunaContent.openGround(level,pos)&&level.getRawBrightness(pos,0)>8;
        if(a.id.equals("yeti_crab_cluster"))return reason==EntitySpawnReason.NATURAL
                &&(planet==null?YetiCrabCluster.hasVanillaSite(level,pos)
                :"hydrothermal_vents".equals(habitat)&&YetiCrabCluster.hasVentSite(level,pos));
        if(a.site())return reason==EntitySpawnReason.NATURAL&&VanillaSiteSpawns.accepts(a.id,level.getLevel(),pos,false);
        if(a.category==MobCategory.MONSTER)return monster(type,level,reason,pos,random);
        if(HANGING.contains(a.id)) {
            var above=level.getBlockState(pos.above());
            // Match CanopyMob.perch clearance. A colugo above solid ground cannot start a downhill glide.
            return (above.is(BlockTags.LOGS)||above.is(BlockTags.LEAVES))&&level.getBlockState(pos).isAir()
                    &&(reason!=EntitySpawnReason.NATURAL||level.getBlockState(pos.below()).isAir());
        }
        if(CAVE.contains(a.id)&&level.canSeeSky(pos))return false;
        if(reason==EntitySpawnReason.NATURAL&&a.water()) {
            if(habitat.equals("brine_pool")&&inBrine(a,level,pos))return false;
            if(planet!=null&&!planetWater(a,level,pos,habitat,original))return false;
            return waterSite(a,level,pos);
        }
        if(resident&&!CAVE.contains(a.id)&&!level.canSeeSky(pos)&&level.getBrightness(LightLayer.SKY,pos)==0)
            return false;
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
                if(tundra) {
                    var feet=level.getBlockState(pos);
                    if(feet.is(Blocks.SNOW)||feet.is(org.realisticworldgen.fabric.WorldgenContent.SURFACE_SNOW)) {
                        // Leaves can hold snow, and even a bottom slab reports solid. Require dry ground
                        // that can support this layer without admitting a canopy as a tundra floor.
                        var floor=level.getBlockState(pos.below());
                        return floor.isSolid()&&!floor.is(BlockTags.LEAVES)&&floor.getFluidState().isEmpty()
                                &&MobSpawns.freeCell(level,pos)&&feet.canSurvive(level,pos);
                    }
                }
            }
            for(var row:a.small)if(location(row,level,pos))return true;
            return false;
        }
        if(a.water())return level.getFluidState(pos).is(FluidTags.WATER);
        // The resident path bypasses EmperorPenguin.checkSpawnRules. Powder snow has
        // no standing collision, and only a planet supplies the feeding column.
        if(a.id.equals("emperor_penguin")&&(reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION)) {
            var feet=level.getBlockState(pos);
            if(!feet.getFluidState().isEmpty()||!feet.isAir()&&!snowAtFeet(a.id,feet))return false;
            var floor=level.getBlockState(pos.below());
            return (floor.is(BlockTags.ICE)||floor.is(Blocks.SNOW_BLOCK))&&floor.isSolid()
                    &&level.getRawBrightness(pos,0)>8
                    &&(planet==null||PenguinContent.emperorIceColumn(planet,pos.getX(),pos.getZ()));
        }
        // The vanilla coast replaces the lava-shore climate check. Keep the iguana's footing and free air.
        if(a.id.equals("marine_iguana")&&(reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION)) {
            var floor=level.getBlockState(pos.below());
            return level.getBlockState(pos).isAir()&&floor.isSolid()&&MarineIguanaContent.spawnFloor(floor)
                    &&level.getRawBrightness(pos,0)>8;
        }
        return level.getFluidState(pos).isEmpty()&&level.getBlockState(pos.below()).isSolid()
                &&(CAVE.contains(a.id)||level.getRawBrightness(pos,0)>8);
    }

    // Keep finer planet constraints where the feature spans different waters,
    // such as the two sides of the halocline in an anchialine cave.
    private static boolean planetWater(Animal a,ServerLevelAccessor level,BlockPos pos,String habitat,
                                       java.util.function.BooleanSupplier original) {
        return switch(a.id) {
            case "minnow" -> SmallFaunaStock.Rules.day(level.getLevel());
            case "beluga" -> SchoolingWater.atLeast(level,pos,BelugaContent.ICE_EDGE_LEAST);
            case "blind_cave_fish","cave_olm" -> switch(habitat) {
                case "anchialine_cave","subterranean_river","subterranean_delta","deep_cave_lake",
                        "glowworm_lake","cascade_gorge" -> original.getAsBoolean();
                default -> true;
            };
            case "squat_lobster","upside_down_jellyfish" -> original.getAsBoolean();
            default -> true;
        };
    }

    // Dense brine carries the water fluid tag but suffocates swimmers. Only
    // the seawater above the interface and along the pool edge is safe.
    private static boolean inBrine(Animal animal,ServerLevelAccessor level,BlockPos pos) {
        var box=animal.type.getSpawnAABB(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        for(var cell:BlockPos.betweenClosed(box.deflate(1.0E-7))) {
            if(!level.hasChunkAt(cell)||BuiltInRegistries.BLOCK.getKey(level.getBlockState(cell).getBlock())
                    .getPath().equals("brine"))return true;
        }
        return false;
    }

    /** Use the physical water column even when a biome name says deep ocean. */
    private static boolean waterSite(Animal a,ServerLevelAccessor level,BlockPos pos) {
        switch(a.id) {
            case "herring": return SchoolingWater.herring(level,pos);
            case "minnow": return SchoolingWater.depth(level,pos,1,6);
            case "yellow_perch": return SchoolingWater.depth(level,pos,2,12);
            case "anglerfish": return SchoolingWater.band(level,pos,AnglerfishRules.DARK_BELOW,AnglerfishRules.OFF_BED);
            case "hagfish": return SchoolingWater.band(level,pos,HagfishContent.WATER_OVER-1,0)&&bedBelow(level,pos);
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

    // The generation anchor is the sky over the chunk corner. NaturalSpawner
    // clamps this 1.45-wide animal to local columns 1..14, then rules checks
    // the actual landing again. Never nominate a pack just for an edge cell.
    private static boolean savannaBankInChunk(ServerLevelAccessor level,BlockPos anchor) {
        if(!level.hasChunkAt(anchor))return false;
        var chunk=ChunkPos.containing(anchor);
        int sea=level.getSeaLevel();
        // The SPAWN region already owns its center. No server lookup or terrain cache.
        // In 26.4.1 WorldGenRegion reads the resolved biome from this very section.
        var center=level instanceof WorldGenRegion region&&chunk.equals(region.getCenter())
                ?region.getChunk(chunk.x(),chunk.z()):null;
        var surface=center!=null&&sea-1>=center.getMinY()&&sea-1<=center.getMaxY()
                ?center.getSection(center.getSectionIndex(sea-1)):null;
        if(surface!=null&&!hasRiverColumn(center,surface,sea-1))return false;
        var map=Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        for(int x=chunk.getMinBlockX()+1;x<chunk.getMaxBlockX();x++) {
            for(int z=chunk.getMinBlockZ()+1;z<chunk.getMaxBlockZ();z++) {
                if(surface!=null&&!nextToWater(surface,x&15,(sea-1)&15,z&15))continue;
                int y=center==null?Heights.free(level,map,x,z):Heights.free(center,map,x,z);
                if(y<sea||y>sea+1)continue;
                var feet=new BlockPos(x,y,z);
                if(savannaBank(level,feet,true)&&level.getBiome(feet).is(Biomes.SAVANNA))
                    return true;
            }
        }
        return false;
    }

    // The terminal source must be two deep and in River. A cave aquifer,
    // shallow strip or adjoining pond can share a section with that biome.
    private static boolean hasRiverColumn(ChunkAccess center,LevelChunkSection surface,int y) {
        if(!surface.hasFluid()||!surface.getBiomes().maybeHas(b->b.is(Biomes.RIVER))||y<=center.getMinY())return false;
        var below=center.getSection(center.getSectionIndex(y-1));
        for(int x=0;x<16;x++)for(int z=0;z<16;z++) {
            if((x==0||x==15)&&(z==0||z==15))continue; // unreachable from an interior cardinal line
            if(riverSource(surface.getBlockState(x,y&15,z))&&riverSource(below.getBlockState(x,(y-1)&15,z))
                    &&surface.getBiome(x,y&15,z).is(Biomes.RIVER))return true;
        }
        return false;
    }

    // Every valid path starts with an adjacent source. Feet are interior but
    // that first step can land at local 0 or 15, including for a raised bank.
    private static boolean nextToWater(LevelChunkSection surface,int x,int y,int z) {
        return riverSource(surface.getBlockState(x-1,y,z))||riverSource(surface.getBlockState(x+1,y,z))
                ||riverSource(surface.getBlockState(x,y,z-1))||riverSource(surface.getBlockState(x,y,z+1));
    }

    // A Normal river can put the dry side of the seam in savanna. Follow only
    // contiguous open surface water from the bank to a two-deep river column.
    private static boolean savannaBank(ServerLevelAccessor level,BlockPos pos,boolean generation) {
        int sea=level.getSeaLevel();
        if(pos.getY()<sea||pos.getY()>sea+1||!level.hasChunkAt(pos))return false;
        var bank=level.getBlockState(pos.below());
        if(!(bank.is(BlockTags.SAND)||bank.is(Blocks.GRAVEL))||!level.getBlockState(pos).isAir()
                ||level.getRawBrightness(pos,0)<=8||!level.canSeeSky(pos))return false;
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var edge=pos.atY(sea-1);
            for(int i=0;i<CrocodileContent.DEEP_WITHIN;i++) {
                edge=edge.relative(side);
                // A generation neighbour may report loaded while it is still at FEATURES.
                if(generation&&ChunkPos.pack(edge)!=ChunkPos.pack(pos))break;
                if(!level.hasChunkAt(edge)||!level.getBlockState(edge.above()).isAir()
                        ||!riverSource(level.getBlockState(edge)))break;
                if(riverSource(level.getBlockState(edge.below()))
                        &&level.getBiome(edge).is(Biomes.RIVER))return true;
            }
        }
        return false;
    }

    private static boolean riverSource(BlockState state) {
        return state.is(Blocks.WATER)&&state.getFluidState().isSource();
    }

    // MOTION_BLOCKING puts the duck in air above the pond. A dry bank may be
    // flush with the surface or one block higher. Never fetch a missing neighbour.
    private static boolean duckSurface(ServerLevelAccessor level,BlockPos pos,EntitySpawnReason reason) {
        var floor=pos.below();
        if(swimmable(level,floor))return true;
        var ground=level.getBlockState(floor);
        if(!ground.isSolid()||!ground.getFluidState().isEmpty())return false;
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var edge=floor.relative(side);
            // At SPAWN hasChunkAt also includes FEATURES neighbours. Only the pack's own chunk is safe to read.
            if(reason==EntitySpawnReason.CHUNK_GENERATION&&ChunkPos.pack(edge)!=ChunkPos.pack(pos))continue;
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
        if(a!=null&&a.site()&&(!custom(level)||mob instanceof CaveColony))VanillaSiteSpawns.prepare(mob,level);
        // Only the regular NaturalSpawner insertion comes here. Eggs, cage releases and nestlings
        // can create the same type of bird and must not acquire its distance policy.
        if(a!=null&&a.category==MobCategory.AMBIENT&&mob instanceof PerchBird bird
                &&bird instanceof SmallFauna small&&!small.stocked()&&bird.getAge()==0&&!custom(level))
            bird.setWildAmbient(true);
        if(mob instanceof CanyonWren wren&&!wren.stocked())ShinyCharm.naturalWren(level,wren);
        if(mob instanceof GarterSnake snake&&!snake.stocked())ShinyCharm.naturalGarter(level,snake);
        if(mob instanceof RockDoveFlock flock&&!flock.stocked())ShinyCharm.naturalDove(level,flock);
        if(mob instanceof CaveWoodrat rat&&BirthHabitat.cinnamonWoodrat(level,rat))rat.setVariant(CaveWoodratVariant.CINNAMON);
    }
}
