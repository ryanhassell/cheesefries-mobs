package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.DispenseBehaviorIds;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.fauna.StarMoleContent;
import org.realisticworldgen.fabric.fauna.Newt;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;
import org.realisticworldgen.fabric.fauna.VanillaHabitats;
import org.realisticworldgen.fabric.fauna.VanillaWildlife;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.NectarGoal;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Uses the actual Fabric registry, level entity query and save mixins. Run with stockGameTest. */
public class StockGameTests {
    @GameTest
    public void riverCavesHonorLoadedProtectionTags(GameTestHelper helper) {
        var playerBuilt = net.minecraft.tags.TagKey.create(Registries.BLOCK,
                net.minecraft.resources.Identifier.parse("realistic_worldgen:player_built"));
        boolean paired = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("cheesefries_worldgen");
        for (var block : List.of(Blocks.OAK_PLANKS, Blocks.RAIL, Blocks.IRON_DOOR)) {
            var state = block.defaultBlockState();
            helper.assertTrue(state.is(playerBuilt), "loaded construction tag for " + block);
            if (paired) helper.assertTrue(RiverCaveFeatureBlocks.protectedCell(state), "protect " + block);
        }
        // Standalone wildlife shares this list so a woodpecker can recognize player-built supports.
        for (var block : List.of(Blocks.STONE, Blocks.AIR, Blocks.WATER))
            helper.assertFalse(block.defaultBlockState().is(playerBuilt), "natural cell listed as construction " + block);
        if (paired) {
            for (var block : List.of(Blocks.CHEST, Blocks.BEDROCK, Blocks.BEE_NEST))
                helper.assertTrue(RiverCaveFeatureBlocks.protectedCell(block.defaultBlockState()), "protect " + block);
            for (var block : List.of(Blocks.STONE, Blocks.AIR, Blocks.WATER))
                helper.assertFalse(RiverCaveFeatureBlocks.protectedCell(block.defaultBlockState()), "allow " + block);
        }
        helper.succeed();
    }

    @GameTest
    public void retiredCopperSaveIds(GameTestHelper helper) {
        var old = net.minecraft.resources.Identifier.parse("realistic_worldgen:blackstone_copper_ore");
        boolean paired = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("cheesefries_worldgen");
        var expected = paired ? Blocks.DEEPSLATE_COPPER_ORE : Blocks.AIR;
        helper.assertTrue(BuiltInRegistries.BLOCK.getValue(old) == expected, "retired block lookup");
        helper.assertTrue(BuiltInRegistries.ITEM.getValue(old) == expected.asItem(), "retired stack lookup");
        helper.succeed();
    }

    @GameTest
    public void minnowScatterDuringFollowCleanup(GameTestHelper helper) {
        var type=org.realisticworldgen.fabric.fauna.SmallFaunaContent.MINNOW;
        var level=helper.getLevel();
        var leader=type.create(level,EntitySpawnReason.COMMAND);
        var follower=type.create(level,EntitySpawnReason.COMMAND);
        var other=type.create(level,EntitySpawnReason.COMMAND);
        var follow=follower.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(net.minecraft.world.entity.ai.goal.FollowFlockLeaderGoal.class::isInstance)
                .findFirst().orElseThrow();
        follower.startFollowing(leader);
        other.startFollowing(leader);
        follow.start();
        helper.assertTrue(follow.canContinueToUse()&&leader.hasFollowers(),"active school");
        helper.assertTrue(follower.startle(1,1)&&!follow.canContinueToUse(),"flee before goal cleanup");
        follow.stop();
        helper.assertTrue(leader.hasFollowers()&&!follower.isFollower(),"only one fish left");
        other.stopFollowing();
        helper.assertFalse(leader.hasFollowers(),"last fish left");
        for(int i=0;i<500&&follower.scattering();i++) follower.scatterTick();
        follower.startFollowing(leader);
        helper.assertTrue(leader.hasFollowers()&&follower.isFollower(),"rejoins school");
        leader.discard();
        follow.stop();
        helper.assertFalse(leader.hasFollowers()||follower.isFollower(),"dead leader released");
        helper.succeed();
    }

    @GameTest
    public void savannaRiverBankKeepsItsRegisteredCrocodile(GameTestHelper helper) {
        var level=helper.getLevel();
        var spawns=EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var savanna=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.SAVANNA);
        var settings=savanna.value().getAttributes().applyModifier(spawns,spawns.defaultValue());
        checkSavannaBank(level,settings.getMobsToSpawn(MobCategory.CREATURE));
        helper.succeed();
    }

    private static void checkSavannaBank(net.minecraft.server.level.ServerLevel level,
                                         WeightedList<MobSpawnSettings.SpawnerData> base) {
        var type=org.realisticworldgen.fabric.fauna.CrocodileContent.CROCODILE;
        var entry=base.unwrap().stream().filter(e->e.value().type()==type).findFirst().orElseThrow();
        var at=new BlockPos(12,63,7);
        var deep=at.below().east(4);
        var cells=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.Block>();
        cells.put(at.below(),Blocks.SAND);
        for(int i=1;i<=4;i++)cells.put(at.below().east(i),Blocks.WATER);
        var loaded=new java.util.concurrent.atomic.AtomicBoolean(true);
        var access=net.minecraft.world.level.ServerLevelAccessor.class;
        var view=(net.minecraft.world.level.ServerLevelAccessor)java.lang.reflect.Proxy.newProxyInstance(
                access.getClassLoader(),new Class<?>[]{access},(proxy,method,args)->switch(method.getName()) {
                    case "getLevel" -> level;
                    case "getSeaLevel" -> 63;
                    case "getRawBrightness" -> 15;
                    case "canSeeSky" -> true;
                    case "hasChunkAt" -> loaded.get()||((BlockPos)args[0]).getX()<16;
                    case "getBiome","getBlockState" -> {
                        var p=(BlockPos)args[0];
                        check(loaded.get()||p.getX()<16,"unloaded channel read");
                        if(method.getName().equals("getBiome"))yield net.minecraft.core.Holder.Reference.createStandAlone(
                                new net.minecraft.core.HolderOwner<net.minecraft.world.level.biome.Biome>(){},
                                p.equals(deep)?Biomes.RIVER:Biomes.SAVANNA);
                        yield cells.getOrDefault(p,Blocks.AIR).defaultBlockState();
                    }
                    default -> throw new AssertionError(method);
                });
        java.util.function.Consumer<Boolean> expect=wet->{
            var rolls=VanillaWildlife.choices(view,at,MobCategory.CREATURE,base,false);
            var rows=rolls.unwrap().stream().filter(e->e.value().type()==type).toList();
            check(wet?rows.size()==1&&rows.getFirst().value()==entry.value()
                    &&rows.getFirst().weight()==entry.weight():rows.isEmpty(),"bank picker wet="+wet);
            check(VanillaWildlife.rules(type,view,EntitySpawnReason.NATURAL,at,level.getRandom(),()->false)==wet,
                    "bank placement wet="+wet);
        };
        expect.accept(false);
        cells.put(deep.below(),Blocks.WATER);
        expect.accept(true);
        loaded.set(false);
        expect.accept(false);
        loaded.set(true);
        cells.put(at.below().east(),Blocks.STONE);
        expect.accept(false);
    }

    @GameTest
    public void generatedSavannaCrocodilesNeedAnAccessibleRiverBank(GameTestHelper helper) {
        var level=helper.getLevel();
        var biomes=level.registryAccess().lookupOrThrow(Registries.BIOME);
        var savanna=biomes.getOrThrow(Biomes.SAVANNA);
        var river=biomes.getOrThrow(Biomes.RIVER);
        var spawns=EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var settings=savanna.value().getAttributes().applyModifier(spawns,spawns.defaultValue());
        var base=settings.getMobsToSpawn(MobCategory.CREATURE);
        var type=org.realisticworldgen.fabric.fauna.CrocodileContent.CROCODILE;
        var entry=base.unwrap().stream().filter(e->e.value().type()==type).findFirst().orElseThrow();
        var corner=new BlockPos(-32,level.getMaxY(),16);
        var chunk=net.minecraft.world.level.ChunkPos.containing(corner);
        int sea=65; // surface and second source fall in different sections
        var bank=new BlockPos(-21,sea,23);
        var edge=bank.below().east(4); // local 15 is reachable by water, not by feet
        var center=new ProtoChunk(chunk,UpgradeData.EMPTY,level,PalettedContainerFactory.create(level.registryAccess()),null) {
            int heights;
            @Override public int getHeight(Heightmap.Types type,int x,int z) {
                heights++;
                return super.getHeight(type,x,z);
            }
        };
        center.setPersistedStatus(ChunkStatus.FEATURES); // maintain heightmaps during edits
        center.fillBiomes((x,y,z)->x==edge.getX()&&z==edge.getZ()&&y==sea-1?river:savanna);
        var holder=new GenerationChunkHolder(chunk) {
            @Override public ProtoChunk getChunkIfPresentUnchecked(ChunkStatus status) {return center;}
            @Override protected void addSaveDependency(java.util.concurrent.CompletableFuture<?> future) {}
            @Override public int getTicketLevel() {return 0;}
            @Override public int getQueueLevel() {return 0;}
        };
        var cache=StaticCache2D.<GenerationChunkHolder>create(chunk.x(),chunk.z(),0,(x,z)->holder);
        var view=new WorldGenRegion(level,cache,ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.SPAWN),center) {
            @Override public int getSeaLevel() {return sea;}
            @Override public int getRawBrightness(BlockPos pos,int darken) {return 15;}
            @Override public boolean canSeeSky(BlockPos pos) {return true;}
            @Override public boolean hasChunk(int x,int z) {return true;} // neighbours may report loaded
            @Override public ChunkAccess getChunk(int x,int z,ChunkStatus status,boolean create) {
                check(x==chunk.x()&&z==chunk.z(),"generation must stay in center");
                return super.getChunk(x,z,status,create);
            }
        };
        java.util.function.BiConsumer<BlockPos,Boolean> expect=(at,allowed)->{
            var rolls=VanillaWildlife.choices(view,corner,MobCategory.CREATURE,base,true);
            var rows=rolls.unwrap().stream().filter(e->e.value().type()==type).toList();
            boolean site=VanillaWildlife.rules(type,view,EntitySpawnReason.CHUNK_GENERATION,at,level.getRandom(),()->false);
            check(allowed?rows.size()==1&&rows.getFirst().value()==entry.value()
                    &&rows.getFirst().weight()==entry.weight():rows.isEmpty(),"generated bank "+at+" expected="+allowed
                    +" rows="+rows.size()+" placement="+site);
            check(site==allowed,"generated placement "+at+" "+allowed);
        };
        center.setBlockState(bank.below(),Blocks.SAND.defaultBlockState());
        var dry=VanillaWildlife.biomeChoices("savanna",MobCategory.CREATURE,base,true);
        center.heights=0;
        check(VanillaWildlife.choices(view,corner,MobCategory.CREATURE,base,true)==dry&&center.heights==0,
                "dry center reuses the normal list without a height scan");
        for(int i=1;i<=4;i++)center.setBlockState(bank.below().east(i),Blocks.WATER.defaultBlockState());
        center.heights=0;
        expect.accept(bank,false);
        check(center.heights==0,"shallow border must not cause a height scan");
        center.setBlockState(edge.below(),Blocks.WATER.defaultBlockState());
        expect.accept(bank,true);
        var empty=WeightedList.<MobSpawnSettings.SpawnerData>of();
        check(VanillaWildlife.choices(view,corner,MobCategory.CREATURE,empty,true).unwrap().stream()
                .noneMatch(e->e.value().type()==type),"no registration means no bank entry");
        center.setBlockState(bank.below().north(),Blocks.SAND.defaultBlockState());
        check(!VanillaWildlife.rules(type,view,EntitySpawnReason.CHUNK_GENERATION,bank.north(),
                level.getRandom(),()->true),"a wet chunk does not qualify a dry pack member");
        center.setBlockState(bank,Blocks.GRAVEL.defaultBlockState());
        expect.accept(bank.above(),true);
        center.setBlockState(edge.above(),Blocks.STONE.defaultBlockState());
        expect.accept(bank.above(),false);
        center.setBlockState(edge.above(),Blocks.AIR.defaultBlockState());
        center.setBlockState(bank.below().east(),Blocks.STONE.defaultBlockState());
        expect.accept(bank.above(),false);
        center.setBlockState(edge.west(),Blocks.SAND.defaultBlockState());
        center.setBlockState(edge.below(),Blocks.AIR.defaultBlockState());
        expect.accept(edge.west().above(),false); // cannot continue into the neighbouring chunk
        helper.succeed();
    }

    @GameTest
    public void vanillaDuckRaftsUseWaterAndWetBanks(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=new BlockPos(15,63,7);
        var river=net.minecraft.core.Holder.Reference.createStandAlone(
                new net.minecraft.core.HolderOwner<net.minecraft.world.level.biome.Biome>(){},Biomes.RIVER);
        var cells=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.Block>();
        var access=net.minecraft.world.level.ServerLevelAccessor.class;
        var view=(net.minecraft.world.level.ServerLevelAccessor)java.lang.reflect.Proxy.newProxyInstance(
                access.getClassLoader(),new Class<?>[]{access},(proxy,method,args)->switch(method.getName()) {
                    case "getBiome" -> river;
                    case "getRawBrightness" -> 15;
                    case "hasChunkAt" -> ((BlockPos)args[0]).getX()<16;
                    case "getBlockState" -> {
                        var p=(BlockPos)args[0];
                        check(p.getX()<16,"duck read unloaded bank");
                        yield cells.getOrDefault(p,Blocks.AIR).defaultBlockState();
                    }
                    default -> method.invoke(level,args);
                });
        for(var reason:List.of(EntitySpawnReason.NATURAL,EntitySpawnReason.CHUNK_GENERATION)) {
            java.util.function.BooleanSupplier allowed=()->VanillaWildlife.rules(DuckContent.DUCK,view,
                    reason,at,level.getRandom(),()->false);
            cells.clear();
            cells.put(at.below(),Blocks.WATER);
            check(allowed.getAsBoolean(),"duck on open river");
            cells.put(at,Blocks.WATER);
            check(!allowed.getAsBoolean(),"duck underwater");
            cells.remove(at);
            cells.put(at.below(),Blocks.GRASS_BLOCK);
            check(!allowed.getAsBoolean(),"inland meadow");
            cells.put(at.below().west(),Blocks.WATER);
            check(allowed.getAsBoolean(),"wet bank");
            cells.remove(at.below().west());
            cells.put(at.below(2).west(),Blocks.WATER);
            check(allowed.getAsBoolean(),"raised bank");
            cells.put(at.below().west(),Blocks.STONE);
            check(!allowed.getAsBoolean(),"buried water");
        }
        helper.succeed();
    }

    @GameTest
    public void generatedDuckBanksStayInTheSpawnChunk(GameTestHelper helper) {
        var level=helper.getLevel();
        var river=net.minecraft.core.Holder.Reference.createStandAlone(
                new net.minecraft.core.HolderOwner<net.minecraft.world.level.biome.Biome>(){},Biomes.RIVER);
        var access=net.minecraft.world.level.ServerLevelAccessor.class;
        for(var at:List.of(new BlockPos(-32,64,-6648),new BlockPos(48,64,-6264),
                new BlockPos(-1,64,-1),new BlockPos(0,64,0))) {
            var chunk=net.minecraft.world.level.ChunkPos.containing(at);
            for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var water=at.below().relative(side);
                if(chunk.contains(water))continue;
                var cells=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.Block>();
                cells.put(at.below(),Blocks.GRASS_BLOCK);
                cells.put(water,Blocks.WATER);
                for(var reason:List.of(EntitySpawnReason.CHUNK_GENERATION,EntitySpawnReason.NATURAL)) {
                    boolean live=reason==EntitySpawnReason.NATURAL;
                    var view=(net.minecraft.world.level.ServerLevelAccessor)java.lang.reflect.Proxy.newProxyInstance(
                            access.getClassLoader(),new Class<?>[]{access},(proxy,method,args)->switch(method.getName()) {
                                case "getBiome" -> river;
                                case "getRawBrightness" -> 15;
                                case "hasChunkAt" -> true; // The adjacent dependency is present in WorldGenRegion.
                                case "getBlockState" -> {
                                    var p=(BlockPos)args[0];
                                    check(live||chunk.contains(p),"generation read outside "+chunk+" at "+p);
                                    yield cells.getOrDefault(p,Blocks.AIR).defaultBlockState();
                                }
                                default -> method.invoke(level,args);
                            });
                    java.util.function.BooleanSupplier allowed=()->VanillaWildlife.rules(DuckContent.DUCK,view,
                            reason,at,level.getRandom(),()->false);
                    check(allowed.getAsBoolean()==live,"only a live spawn may rely on neighbouring water");
                    var local=at.below().relative(side.getOpposite());
                    cells.put(local,Blocks.WATER);
                    check(allowed.getAsBoolean(),"keep checking for a safe local bank");
                    cells.remove(local);
                }
            }
        }
        helper.succeed();
    }

    @GameTest
    public void ordinaryBiomeListsKeepVanillaWeightsAndDropIneligiblePlanetRows(GameTestHelper helper) {
        var registry=helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var spawns=EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        int removed=0;
        for(var key:registry.registryKeySet()) {
            if(!key.identifier().getNamespace().equals("minecraft"))continue;
            var settings=registry.getOrThrow(key).value().getAttributes().applyModifier(spawns,spawns.defaultValue());
            String biome=key.identifier().getPath();
            for(var category:MobCategory.values()) {
                var base=settings.getMobsToSpawn(category);
                var result=VanillaWildlife.biomeChoices(biome,category,base,false);
                var before=base.unwrap().stream().filter(e->!VanillaWildlife.managed(e.value().type())).toList();
                var after=result.unwrap().stream().filter(e->!VanillaWildlife.managed(e.value().type())).toList();
                check(before.equals(after),"changed non-wildlife entries in "+biome);
                for(var entry:base.unwrap())if(!result.contains(entry.value()))removed++;
                for(var entry:result.unwrap()) {
                    var type=entry.value().type();
                    String id=BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
                    if(VanillaWildlife.managed(type))check(VanillaHabitats.accepts(id,biome),id+" in "+biome);
                }
                if(category==MobCategory.AMBIENT&&(biome.equals("forest")||biome.equals("swamp"))) {
                    boolean mole=result.unwrap().stream().anyMatch(e->BuiltInRegistries.ENTITY_TYPE
                            .getKey(e.value().type()).getPath().equals("star_nosed_mole"));
                    check(mole==biome.equals("swamp"),"star-nosed mole in "+biome);
                }
            }
        }
        System.out.println("Ineligible legacy biome entries filtered "+removed);
        helper.succeed();
    }

    @GameTest
    public void lightSpawnsRespectTheFirstPlayerCheck(GameTestHelper helper) {
        for(String id:List.of("garden_snail","pond_snail","sea_slug","earthworm","freshwater_mussel")) {
            var type=SmallFaunaStock.byId(id).type();
            var category=VanillaWildlife.category(type);
            var body=type.create(helper.getLevel(),EntitySpawnReason.NATURAL);
            check(body!=null&&VanillaWildlife.light(type),id+" light type");
            check(!VanillaWildlife.lightInRange(body,category,24*24),id+" player buffer");
            check(VanillaWildlife.lightInRange(body,category,63*63),id+" nearby");
            boolean watched=id.endsWith("_snail")||id.equals("sea_slug");
            check(VanillaWildlife.lightInRange(body,category,64*64)!=watched,id+" watch boundary");
            check(VanillaWildlife.lightInRange(body,category,96*96)==id.equals("earthworm"),id+" distant");
            check(!VanillaWildlife.lightInRange(body,category,129*129),id+" category limit");
        }
        helper.succeed();
    }

    @GameTest
    public void naturalLightsReleaseDistantSlotsAtTheirCategoryBoundary(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=(net.minecraft.server.level.ServerPlayer)helper.makeMockServerPlayer(GameType.SURVIVAL);
        // This mock has no connection. Position it locally in an isolated column.
        var point=net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,240,2)));
        level.players().add(player);
        try {
            for(String id:List.of("freshwater_mussel","starfish","earthworm","ice_worm","mole_crab")) {
                var type=SmallFaunaStock.byId(id).type();
                var category=VanillaWildlife.category(type);
                int range=id.equals("freshwater_mussel")||id.equals("starfish")?64:128;
                check(category.getDespawnDistance()==range,id+" effective category");
                var wild=type.create(level,EntitySpawnReason.NATURAL);
                var egg=type.create(level,EntitySpawnReason.SPAWN_ITEM_USE);
                wild.setPos(point);
                egg.setPos(point);
                VanillaWildlife.markNaturalLight(wild);
                player.setPos(point.add(0,-range,0));
                for(int i=0;i<40;i++)wild.checkDespawn();
                check(!wild.isRemoved(),id+" inclusive boundary");
                player.setPos(point.add(0,-range-1,0));
                for(int i=0;i<40;i++) {
                    wild.checkDespawn();
                    egg.checkDespawn();
                }
                check(wild.isRemoved()&&!egg.isRemoved(),id+" distant natural only");
            }
        } finally {
            level.players().remove(player);
        }
        helper.succeed();
    }

    @GameTest
    public void chargePreviouslyUncappedAnimalsToTheNaturalSpawnState(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(1,2,1));
        var chunk=level.getChunk(at.getX()>>4,at.getZ()>>4);
        var animals=new ArrayList<Entity>();
        var before=NaturalSpawner.createState(289,level,(key,consumer)->consumer.accept(chunk),
                new LocalMobCapCalculator(level.getChunkSource().chunkMap)).getMobCategoryCounts();
        for(String id:List.of("earthworm","garden_snail","minnow","gorilla")) {
            var type=SmallFaunaStock.byId(id).type();
            check(type.getCategory()==MobCategory.MISC,id+" original category");
            var mob=type.create(level,EntitySpawnReason.NATURAL);
            mob.snapTo(at,0,0);
            check(level.addFreshEntity(mob),id+" placement");
            animals.add(mob);
        }
        var after=NaturalSpawner.createState(289,level,(key,consumer)->consumer.accept(chunk),
                new LocalMobCapCalculator(level.getChunkSource().chunkMap)).getMobCategoryCounts();
        check(after.getInt(MobCategory.AMBIENT)-before.getInt(MobCategory.AMBIENT)==2,"sprite and crawler");
        check(after.getInt(MobCategory.WATER_AMBIENT)-before.getInt(MobCategory.WATER_AMBIENT)==1,"fish");
        check(after.getInt(MobCategory.CREATURE)-before.getInt(MobCategory.CREATURE)==1,"gorilla");
        animals.forEach(Entity::discard);
        helper.succeed();
    }

    @GameTest
    public void everyOverworldWildlifeTypeHasAVanillaBiomeAndCappedCategory(GameTestHelper helper) {
        var expected=new HashSet<String>();
        for(var type:BuiltInRegistries.ENTITY_TYPE) {
            var key=BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if(!key.getNamespace().equals("realistic_worldgen"))continue;
            if(org.realisticworldgen.fabric.fauna.OuterFaunaContent.ids().contains(key.getPath()))continue;
            // Effects, projectiles and crafted vehicles also use the wildlife namespace.
            if(switch(key.getPath()) {
                case "dog_sled","reindeer_sleigh" -> true;
                case "lizard_tail","burrow_mouth","bottled_bioluminescence","volcanic_bomb","silver_arrow" -> true;
                default -> false;
            })continue;
            expected.add(key.getPath());
        }
        var actual=new HashSet<String>();
        int pairs=0;
        var biomes=helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        for(var key:biomes.keySet()) {
            if(!key.getNamespace().equals("minecraft"))continue;
            for(var category:MobCategory.values()) {
                var empty=WeightedList.<MobSpawnSettings.SpawnerData>of();
                var choices=VanillaWildlife.biomeChoices(key.getPath(),category,empty,false);
                var seen=new HashSet<String>();
                for(var entry:choices.unwrap()) {
                    var type=entry.value().type();
                    var id=BuiltInRegistries.ENTITY_TYPE.getKey(type);
                    check(id.getNamespace().equals("realistic_worldgen"),"unexpected substitute "+id);
                    check(category!=MobCategory.MISC&&VanillaWildlife.category(type)==category,"uncapped "+id);
                    check(seen.add(id.getPath()),"duplicate in "+key+" "+id);
                    check(entry.value().count().maxInclusive()<=4,"pack "+id);
                    actual.add(id.getPath());
                    pairs++;
                }
                check(VanillaWildlife.biomeChoices(key.getPath(),category,choices,false)==choices,"duplicate additions");
            }
        }
        var missing=new HashSet<>(expected);
        missing.removeAll(actual);
        check(actual.equals(expected)&&actual.equals(VanillaHabitats.ids()),"missing "+missing+" extra "+actual.size()+"/"+expected.size());
        check(actual.size()==205,"roster changed");
        System.out.println("Natural wildlife roster "+actual.size()+" types / "+pairs+" biome pairs");
        helper.succeed();
    }

    @GameTest
    public void keepVanillaIceCaveSpawns(GameTestHelper helper) {
        var level=helper.getLevel();
        var caves=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.ICE_CAVES).value();
        var spawns=EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var settings=caves.getAttributes().applyModifier(spawns,spawns.defaultValue());
        var monsters=settings.getMobsToSpawn(MobCategory.MONSTER).unwrap();
        for(var type:List.of(EntityTypes.STRAY,EntityTypes.FROSTBITE)) {
            check(monsters.stream().anyMatch(entry->entry.value().type()==type),"missing ice cave monster "+type);
        }
        // A broad Overworld selector may include this biome. A cave floor must not act as a wet bank.
        var at=helper.absolutePos(new BlockPos(1,2,1));
        level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        for(var floor:List.of(Blocks.PACKED_ICE,Blocks.CALCITE)) {
            level.setBlockAndUpdate(at.below(),floor.defaultBlockState());
            check(!SpawnPlacements.checkSpawnRules(StarMoleContent.TYPE,level,EntitySpawnReason.NATURAL,
                    at,level.getRandom()),"star-nosed mole on "+floor);
        }
        helper.succeed();
    }

    @GameTest
    public void spawnEggsHaveEntityAndDispenserBehavior(GameTestHelper helper) {
        int count=0;
        for(var item:BuiltInRegistries.ITEM) {
            if(!(item instanceof SpawnEggItem))continue;
            var id=BuiltInRegistries.ITEM.getKey(item);
            if(!RealisticWorldgen.ID.equals(id.getNamespace()))continue;
            var egg=item.getDefaultInstance();
            var data=egg.get(DataComponents.ENTITY_DATA);
            check(data!=null&&BuiltInRegistries.ENTITY_TYPE.getKey(data.type()).getNamespace().equals(RealisticWorldgen.ID),
                    "missing wildlife entity for "+id);
            var behavior=egg.get(DataComponents.DISPENSE_BEHAVIOR);
            check(behavior!=null&&behavior.is(DispenseBehaviorIds.SPAWN_EGG),"missing egg dispenser behavior for "+id);
            count++;
        }
        check(count>0,"no wildlife eggs registered");
        check(SpawnEggItem.spawnsEntity(BrownBearContent.BLACK_BEAR_SPAWN_EGG.getDefaultInstance(),BrownBearContent.BLACK_BEAR),
                "black bear egg");
        check(SpawnEggItem.spawnsEntity(BrownBearContent.BROWN_BEAR_SPAWN_EGG.getDefaultInstance(),BrownBearContent.BROWN_BEAR),
                "brown bear egg");
        helper.succeed();
    }

    @GameTest
    public void emperorLosesEggEvenOnHatchTick(GameTestHelper helper) {
        var level=helper.getLevel();
        var feet=helper.absolutePos(new BlockPos(1,2,1));
        var floor=level.getBlockState(feet.below());
        var before=level.getBlockState(feet);
        var head=level.getBlockState(feet.above());
        var water=Blocks.WATER.defaultBlockState();
        try {
            level.setBlock(feet.below(),Blocks.PACKED_ICE.defaultBlockState(),18);
            level.setBlock(feet.above(),Blocks.AIR.defaultBlockState(),18);
            level.setBlock(feet,Blocks.AIR.defaultBlockState(),18);
            checkEmperorEgg(helper,feet,1,false);
            level.setBlock(feet,water.setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,5),18);
            checkEmperorEgg(helper,feet,1,false);
            level.setBlock(feet,water,18);
            checkEmperorEgg(helper,feet,2,true);
            checkEmperorEgg(helper,feet,1,true);
        } finally {
            level.setBlock(feet.above(),head,18);
            level.setBlock(feet,before,18);
            level.setBlock(feet.below(),floor,18);
        }
        helper.succeed();
    }

    private static void checkEmperorEgg(GameTestHelper helper,BlockPos feet,int ticksLeft,boolean swimming) {
        var level=helper.getLevel();
        var bird=PenguinContent.EMPEROR_PENGUIN.create(level,EntitySpawnReason.COMMAND);
        var saved=new net.minecraft.nbt.CompoundTag();
        saved.putBoolean("Egg",true);
        saved.putInt("Carried",Penguin.CARRY-ticksLeft);
        bird.readAdditionalSaveData(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING,level.registryAccess(),saved));
        bird.snapTo(feet.getX()+.5,feet.getY(),feet.getZ()+.5,0,0);
        bird.setNoAi(true);
        bird.setSilent(true);
        bird.tickCount=1;
        bird.baseTick();
        check(bird.egg()&&bird.swimming()==swimming,"loaded carrier at expected water depth");
        var area=bird.getBoundingBox().inflate(1);
        try {
            bird.aiStep();
            check(!bird.egg(),"egg hatched or washed away");
            var young=level.getEntitiesOfClass(EmperorPenguin.class,area,bird::parentOf);
            check(swimming?young.isEmpty():young.size()==1&&young.getFirst().isBaby(),
                    "emperor swimming="+swimming+" ticks left="+ticksLeft+" chicks="+young.size());
        } finally {
            level.getEntitiesOfClass(EmperorPenguin.class,area,bird::parentOf).forEach(Entity::discard);
        }
    }

    @GameTest
    public void emperorResistsPowderAfterPlacement(GameTestHelper helper) {
        var bird=PenguinContent.EMPEROR_PENGUIN.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        var powder=net.minecraft.world.entity.InsideBlockEffectType.FREEZE.effect();
        check(bird.canFreeze(),"outside powder the emperor retains ordinary freezing");
        bird.setTicksFrozen(bird.getTicksRequiredToFreeze()-1);
        powder.accept(bird);
        check(bird.isInPowderSnow&&!bird.canFreeze()&&!bird.isFullyFrozen(),"powder cannot finish freezing an emperor");
        bird.setTicksFrozen(bird.getTicksRequiredToFreeze());
        powder.accept(bird);
        check(!bird.canFreeze(),"a loaded frozen emperor must not take another powder hit");
        bird.setIsInPowderSnow(false);
        check(bird.canFreeze(),"leaving powder restores normal susceptibility");
        bird.setTicksFrozen(0);
        bird.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FREEZING,80));
        powder.accept(bird);
        check(bird.canFreeze()&&bird.getTicksFrozen()>0,"explicit Freezing still works in powder");
        helper.succeed();
    }

    @GameTest
    public void emperorNeedsClearIceAtFinalPlacement(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=new BlockPos(-2615,64,4877);
        var sea=net.minecraft.core.Holder.Reference.createStandAlone(
                new net.minecraft.core.HolderOwner<net.minecraft.world.level.biome.Biome>(){},Biomes.FROZEN_OCEAN);
        var cells=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.Block>();
        var access=net.minecraft.world.level.ServerLevelAccessor.class;
        var view=(net.minecraft.world.level.ServerLevelAccessor)java.lang.reflect.Proxy.newProxyInstance(
                access.getClassLoader(),new Class<?>[]{access},(proxy,method,args)->switch(method.getName()) {
                    case "getLevel" -> level;
                    case "getBiome" -> sea;
                    case "getRawBrightness" -> 15;
                    case "canSeeSky" -> true;
                    case "getBlockState" -> cells.getOrDefault(args[0],Blocks.AIR).defaultBlockState();
                    case "getFluidState" -> cells.getOrDefault(args[0],Blocks.AIR).defaultBlockState().getFluidState();
                    default -> throw new AssertionError("unexpected emperor lookup "+method);
                });
        var planet=org.realisticworldgen.fabric.mob.MobSpawns.planet(view);
        boolean productive=planet==null||PenguinContent.emperorIceColumn(planet,at.getX(),at.getZ());
        for(var reason:List.of(EntitySpawnReason.NATURAL,EntitySpawnReason.CHUNK_GENERATION)) {
            java.util.function.BooleanSupplier allowed=()->VanillaWildlife.rules(PenguinContent.EMPEROR_PENGUIN,view,
                    reason,at,level.getRandom(),()->EmperorPenguin.checkSpawnRules(
                            PenguinContent.EMPEROR_PENGUIN,view,reason,at,level.getRandom()));
            cells.clear();
            cells.put(at.below(),Blocks.ICE);
            check(allowed.getAsBoolean()==productive,"emperor on fast ice "+reason);
            cells.put(at.below(),Blocks.SNOW_BLOCK);
            cells.put(at,Blocks.SNOW);
            check(allowed.getAsBoolean()==productive,"emperor on thin snow over firn "+reason);
            cells.put(at,Blocks.POWDER_SNOW);
            check(!allowed.getAsBoolean(),"emperor inside powder above firn "+reason);
            cells.remove(at);
            cells.put(at.below(),Blocks.STONE);
            check(!allowed.getAsBoolean(),"emperor on exposed rock "+reason);
        }
        helper.succeed();
    }

    @GameTest
    public void emperorGroupsOnOceanIce(GameTestHelper helper) {
        var registry=helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var spawns=EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        for(var key:List.of(Biomes.FROZEN_OCEAN,Biomes.DEEP_FROZEN_OCEAN)) {
            var settings=registry.getOrThrow(key).value().getAttributes().applyModifier(spawns,spawns.defaultValue());
            var entries=settings.getMobsToSpawn(MobCategory.CREATURE).unwrap().stream()
                    .filter(entry->entry.value().type()==PenguinContent.EMPEROR_PENGUIN).toList();
            check(entries.size()==1,"one emperor entry in "+key);
            var entry=entries.getFirst();
            var group=entry.value().count();
            check(entry.weight()==10&&group.minInclusive()==8&&group.maxInclusive()==10,"emperor group in "+key);
        }
        helper.succeed();
    }

    @GameTest
    public void chargeLiveAnimalsOnceAcrossScanBoundaries(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(1,2,1));
        for(String id:List.of("minnow","flamingo","herring","canary","dipper")) {
            var row=SmallFaunaStock.byId(id);
            var owned=new ArrayList<Entity>();
            for(int n=0;n<row.most;n++) {
                var animal=row.type().create(level,EntitySpawnReason.NATURAL);
                SmallFaunaStock.prepare(animal,at.getX()+.5,at.getY(),at.getZ()+.5,0);
                check(level.addFreshEntity(animal),id+" placement");
                owned.add(animal);
            }
            for(int distance:new int[]{0,32,33,40,48,49,63,66}) {
                var here=at.offset(distance,0,0);
                var counts=SmallFaunaStock.count(level,here,owned);
                check(counts.ofType(row)==row.most&&counts.ofPool(row.pool)==row.most,id+" at "+distance);
                var stranger=SmallFaunaStock.count(level,here);
                check(stranger.ofType(row)==(distance<=row.countRadius()?row.most:0),id+" species radius");
                check(stranger.ofPool(row.pool)==(distance<=row.pool.radius?row.most:0),id+" pool radius");
            }
            owned.getFirst().discard();
            check(SmallFaunaStock.count(level,at,owned).ofType(row)==row.most-1,id+" removal");
            owned.forEach(Entity::discard);
        }
        helper.succeed();
    }

    @GameTest
    public void countNewtsOnceButChargeTheRightSide(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(1,2,1));
        var row=SmallFaunaStock.byId("newt");
        var eft=SmallFaunaStock.byId("newt_eft");
        var animal=(Newt)row.type().create(level,EntitySpawnReason.NATURAL);
        SmallFaunaStock.prepare(animal,at.getX()+.5,at.getY(),at.getZ()+.5,0);
        animal.setStage(Newt.Stage.EFT);
        check(level.addFreshEntity(animal),"newt placement");
        var counts=SmallFaunaStock.count(level,at,List.of(animal));
        check(counts.ofSide(eft)==1&&counts.ofSide(row)==0&&counts.waAmbient()==1,"eft budget");
        animal.setStage(Newt.Stage.ADULT);
        counts=SmallFaunaStock.count(level,at,List.of(animal));
        check(counts.ofSide(eft)==0&&counts.ofSide(row)==1&&counts.ofType(eft)==1,"adult budget");
        animal.discard();
        helper.succeed();
    }

    @GameTest
    public void leaveCategoryRoomForVanilla(GameTestHelper helper) {
        var counts=new SmallFaunaStock.Counts(Map.of(),Map.of(),13,new int[2],11);
        var turtle=SmallFaunaStock.byId("painted_turtle");
        var lizard=SmallFaunaStock.byId("lizard");
        check(counts.room(turtle,false)==1,"13 water ambient only leave one opening");
        check(counts.room(lizard,false)==1,"11 ambient only leave one opening");
        check(counts.room(turtle,true)==turtle.atOnce,"explicit stock command");
        var full=new SmallFaunaStock.Counts(Map.of(),Map.of(),14,new int[2],12);
        check(full.room(turtle,false)==0&&full.room(lizard,false)==0,"category full");
        check(full.room(SmallFaunaStock.byId("canary"),false)==1,"MISC still has room");
        helper.succeed();
    }

    @GameTest
    public void onlyTemporaryAnimalsSkipSaving(GameTestHelper helper) {
        var level=helper.getLevel();
        for(var row:LandStock.rows()) {
            if(!LandStock.live(row))continue;
            var e=row.type().get().create(level,EntitySpawnReason.NATURAL);
            e.addTag(LandStock.TAG);
            check(!e.shouldBeSaved(),row.name()+" stocked");
        }
        for(var row:SmallFaunaStock.TABLE) {
            if(!row.filled())continue;
            var e=row.type().create(level,EntitySpawnReason.NATURAL);
            SmallFaunaStock.prepare(e,0,0,0,0);
            check(!e.shouldBeSaved(),row.id+" stocked");
        }
        var shark=SmallFaunaStock.byId("reef_shark").type();
        for(var reason:List.of(EntitySpawnReason.SPAWN_ITEM_USE,EntitySpawnReason.BREEDING,EntitySpawnReason.LOAD)) {
            check(shark.create(level,reason).shouldBeSaved(),"shark "+reason);
            check(CrayfishContent.CRAYFISH.create(level,reason).shouldBeSaved(),"crayfish "+reason);
        }
        var named=(Mob)shark.create(level,EntitySpawnReason.NATURAL);
        SmallFaunaStock.prepare(named,0,0,0,0);
        named.setCustomName(Component.literal("Fin"));
        check(named.shouldBeSaved(),"named shark");
        var cray=CrayfishContent.CRAYFISH.create(level,EntitySpawnReason.NATURAL);
        cray.markStocked();
        check(!cray.shouldBeSaved(),"stocked crayfish");
        cray.setFromBucket(true);
        check(cray.shouldBeSaved(),"bucketed crayfish");
        helper.succeed();
    }

    @GameTest
    public void gliderTurnsToTheSecondBlossomAndMustFinishItsVisit(GameTestHelper helper) {
        var level=helper.getLevel();
        var first=new BlockPos(3,2,3);
        var next=first.east();
        for(var flower:List.of(first,next)) helper.setBlock(flower.below(),Blocks.DIRT);
        helper.setBlock(first,Blocks.POPPY);
        helper.setBlock(next,Blocks.DANDELION);
        for(boolean interrupted:List.of(false,true)) {
            var glider=GliderContent.SUGAR_GLIDER.create(level,EntitySpawnReason.COMMAND);
            glider.tame(helper.makeMockPlayer(GameType.SURVIVAL));
            glider.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(next)));
            glider.carryPollen(helper.absolutePos(first));
            // Drive the actual feeding goal without advancing the world's clock to night.
            var visit=new NectarGoal(glider,glider,glider,1.1,()->true);
            check(visit.canUse(),"two flowers in reach");
            visit.start();
            for(int i=1;i<NectarGoal.FEED_FOR;i++) visit.tick();
            check(glider.doing()==MobBehaviour.Doing.BROWSE&&glider.pollinations()==0,"no early transfer");
            if(interrupted) helper.setBlock(next,Blocks.AIR);
            visit.tick();
            visit.tick();
            check(glider.pollinations()==(interrupted?0:1),"one transfer on completion only");
            check(helper.absolutePos(interrupted?first:next).equals(glider.pollenFrom()),"pollen source matches visit");
            check(glider.doing()==MobBehaviour.Doing.IDLE,"visit released the pose");
        }
        helper.succeed();
    }

    @GameTest
    public void tamedStockGlidersAndTheirPupsAreSaved(GameTestHelper helper) {
        var level=helper.getLevel();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var adult=GliderContent.SUGAR_GLIDER.create(level,EntitySpawnReason.NATURAL);
        var mate=GliderContent.SUGAR_GLIDER.create(level,EntitySpawnReason.NATURAL);
        adult.addTag(LandStock.TAG);
        mate.addTag(LandStock.TAG);
        adult.tame(owner);
        var pup=(SugarGlider)adult.getBreedOffspring(level,mate);
        for(var pet:List.of(adult,pup)) {
            check(pet.isTame()&&pet.isOwnedBy(owner),"glider ownership");
            check(!LandStock.stocked(pet)&&pet.isPersistenceRequired()&&pet.shouldBeSaved(),"pet must survive a restart");
        }
        check(!mate.shouldBeSaved(),"wild mate remains temporary");
        check(GliderContent.SUGAR_GLIDER.create(level,EntitySpawnReason.SPAWN_ITEM_USE).shouldBeSaved(),"spawn egg glider");
        helper.succeed();
    }

    private static void check(boolean passed,String detail) {
        if(!passed)throw new AssertionError(detail);
    }
}
