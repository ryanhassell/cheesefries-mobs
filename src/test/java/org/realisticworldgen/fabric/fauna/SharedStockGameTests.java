package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.bird.DefendNestGoal;
import org.realisticworldgen.planet.season.SeasonCoat.Coat;

import java.util.List;
import java.util.UUID;

public class SharedStockGameTests {
    @GameTest
    public void wildlifeGoalsHaveTheirRuntimeAttributes(GameTestHelper helper) {
        var roster=new java.util.TreeSet<>(VanillaHabitats.ids());
        roster.addAll(OuterFaunaContent.ids());
        // These crawlers and sprites tick as entities without a Mob attribute map.
        var nonMobs=java.util.Set.of("earthworm","freshwater_mussel","garden_snail","harvester_ant",
                "ice_worm","mole_crab","pond_snail","sea_slug","starfish");
        // Direct bites, rushes, nest raids and counterattacks can call Mob.doHurtTarget
        // without installing a vanilla melee goal.
        var strikes=java.util.Set.of("anaconda","badger","crayfish","crocodile","elephant","embered","fennec",
                "giant_anteater","giraffe","gorilla","hippo","komodo_dragon","lion","lynx","moose","red_kangaroo",
                "sable","smoldered","snow_leopard","stoat","termite","tiger","white_rhinoceros","wild_boar");
        check(roster.containsAll(nonMobs)&&roster.containsAll(strikes),"wildlife attribute coverage drift");
        int checked=0;
        for(String id:roster) {
            var key=net.minecraft.resources.Identifier.fromNamespaceAndPath("realistic_worldgen",id);
            var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElseThrow();
            var entity=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            check(entity!=null,"cannot construct "+id);
            if(!(entity instanceof Mob mob)) {
                check(nonMobs.contains(id),"missing AI body for "+id);
                continue;
            }
            // Pocket gophers and garden eels deliberately have zero movement speed.
            check(mob.getAttributeValue(Attributes.MOVEMENT_SPEED)>=0&&mob.getAttributeValue(Attributes.SCALE)>0
                    &&mob.getAttributeValue(Attributes.FOLLOW_RANGE)>0,"invalid movement or tracking for "+id);
            if(mob.getMoveControl() instanceof FlyingMoveControl)
                check(mob.getAttributeValue(Attributes.FLYING_SPEED)>0,"missing air speed for "+id);
            boolean attacks=strikes.contains(id);
            for(var wrapped:mob.getGoalSelector().getAvailableGoals()) {
                var goal=wrapped.getGoal();
                if(goal instanceof MeleeAttackGoal||goal instanceof DefendNestGoal)attacks=true;
            }
            if(attacks)check(mob.getAttribute(Attributes.ATTACK_DAMAGE)!=null
                    &&mob.getAttributeValue(Attributes.ATTACK_DAMAGE)>0,"missing strike damage for "+id);
            checked++;
        }
        check(checked==roster.size()-nonMobs.size(),"incomplete wildlife attribute audit");
        helper.succeed();
    }

    @GameTest
    public void waterStockUsesTheFinalSchoolPositions(GameTestHelper helper) {
        var at=new BlockPos(0,80,0);
        var player=net.minecraft.world.phys.Vec3.atBottomCenterOf(at);
        java.util.function.Predicate<BlockPos> near=p->SmallFaunaStock.waterInReach(p,player,List.of());
        check(near.test(at.below(64))&&!near.test(at.above(65)),"inclusive despawn boundary");
        var edge=at.below(60).east(22);
        check(near.test(edge)&&!near.test(edge.east()),"horizontal ring misses vertical distance");
        var row=SmallFaunaStock.byId("herring");
        var attempts=List.of(at.below(80).east(12),edge).iterator();
        var cells=SmallFaunaStock.choose(row,8,2,RandomSource.create(847),attempts::next,near);
        check(!attempts.hasNext()&&cells.size()==8&&cells.getFirst().equals(edge),"retry in range");
        check(cells.stream().allMatch(p->player.distanceToSqr(p.getX()+.5,p.getY(),p.getZ()+.5)<=64*64),
                "no group members outside the despawn sphere");
        helper.succeed();
    }

    @GameTest
    public void neighbouringPlayersCannotOverfillOneAnothersStock(GameTestHelper helper) {
        var origin=helper.absolutePos(new BlockPos(1,2,1));
        var peer=origin.east(8);
        var owl=SmallFaunaStock.byId("burrowing_owl");
        var level=helper.getLevel();
        var flock=new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        // Positions are relative to the peer. Keep the fixture inside the loaded test chunk.
        var occupied=origin.east(1);
        for(int i=0;i<owl.most;i++) {
            var e=owl.type().create(level,EntitySpawnReason.NATURAL);
            e.snapTo(occupied,0,0);
            check(level.addFreshEntity(e),"owl added");
            flock.add(e);
        }
        var census=SmallFaunaStock.count(level,peer);
        check(!SmallFaunaStock.Counts.fitsPeer(owl,List.of(origin),peer,()->census),"peer species full");
        check(SmallFaunaStock.Counts.fitsPeer(owl,List.of(peer.east(33)),peer,()->{throw new AssertionError("distant scan");}),
                "outside both radii");
        flock.removeLast().discard();
        var one=SmallFaunaStock.count(level,peer);
        check(!SmallFaunaStock.Counts.fitsPeer(owl,List.of(origin,origin.east()),peer,()->one),"pair would overflow");
        check(SmallFaunaStock.Counts.fitsPeer(owl,List.of(peer.east(32),peer.east(33)),peer,()->one),"only one overlaps");
        flock.forEach(e->e.discard());
        helper.succeed();
    }

    @GameTest
    public void vanillaLizardsNeedSunnyBaskingRock(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(1,2,1));
        var biome=net.minecraft.core.Holder.Reference.createStandAlone(
                new net.minecraft.core.HolderOwner<net.minecraft.world.level.biome.Biome>(){},Biomes.BADLANDS);
        var floor=new net.minecraft.world.level.block.Block[]{Blocks.RED_SANDSTONE};
        var sky=new boolean[]{true};
        var view=(ServerLevelAccessor)java.lang.reflect.Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->switch(method.getName()) {
                    case "getBiome" -> biome;
                    case "canSeeSky" -> sky[0];
                    case "getBlockState" -> (at.below().equals(args[0])?floor[0]:Blocks.AIR).defaultBlockState();
                    default -> method.invoke(level,args);
                });
        var type=SmallFaunaContent.LIZARD;
        var reason=EntitySpawnReason.NATURAL;
        java.util.function.BooleanSupplier allowed=()->VanillaWildlife.rules(type,view,reason,at,level.getRandom(),
                ()->SpawnPlacements.checkSpawnRules(type,view,reason,at,level.getRandom()));
        check(Lizard.basking.test(floor[0].defaultBlockState()),"standalone rock must support basking");
        check(allowed.getAsBoolean()==(SmallFaunaStock.Rules.day(level)&&!level.isRainingAt(at)),"dry daylight");
        sky[0]=false;
        check(!allowed.getAsBoolean(),"covered rock");
        sky[0]=true;
        floor[0]=Blocks.GRASS_BLOCK;
        check(!allowed.getAsBoolean(),"unrelated solid floor");
        helper.succeed();
    }

    @GameTest
    public void hareCamouflageFollowsSeasonalSnowAndThaw(GameTestHelper helper) {
        var feet=new BlockPos(-17,68,15);
        var column=new BlockState[]{Blocks.AIR.defaultBlockState(),Blocks.GRASS_BLOCK.defaultBlockState()};
        var loaded=new boolean[]{true};
        var view=(LevelReader)java.lang.reflect.Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                    case "hasChunkAt" -> loaded[0]&&feet.equals(args[0]);
                    case "getBlockState" -> {
                        check(loaded[0]&&(feet.equals(args[0])||feet.below().equals(args[0])),"read outside loaded column");
                        yield column[feet.equals(args[0])?0:1];
                    }
                    default -> throw new AssertionError(method);
                });
        CoatCamo.Wearer white=()->Coat.WINTER,brown=()->Coat.SUMMER;
        for(var cover:List.of(WorldgenContent.SURFACE_SNOW,WorldgenContent.SNOWLOGGED_VEGETATION,
                WorldgenContent.POWDER_SNOW_LAYER,Blocks.SNOW,Blocks.SNOW_BLOCK,Blocks.POWDER_SNOW)) {
            for(int i=0;i<2;i++) {
                var previous=column[i];
                column[i]=cover.defaultBlockState();
                boolean snow=SnowshoeHare.onSnow(view,feet);
                check(!HareHuntGoal.spotted(white,snow,false,6)&&HareHuntGoal.spotted(brown,snow,false,6),"coat mismatch "+cover);
                check(HareHuntGoal.spotted(white,snow,true,6)&&HareHuntGoal.spotted(white,snow,false,4),"close or moving");
                column[i]=previous;
            }
        }
        boolean thawed=SnowshoeHare.onSnow(view,feet);
        check(HareHuntGoal.spotted(white,thawed,false,6)&&!HareHuntGoal.spotted(brown,thawed,false,6),"thaw");
        loaded[0]=false;
        check(!SnowshoeHare.onSnow(view,feet),"unloaded column");
        helper.succeed();
    }

    @GameTest
    public void tundraBirdsUseThinSnowAtFootLevel(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=new BlockPos(7,75,7);
        var biome=net.minecraft.core.Holder.Reference.createStandAlone(
                new net.minecraft.core.HolderOwner<net.minecraft.world.level.biome.Biome>(){},Biomes.SNOWY_PLAINS);
        var cell=new BlockState[]{Blocks.SNOW.defaultBlockState()};
        var floor=new BlockState[]{Blocks.GRASS_BLOCK.defaultBlockState()};
        var slab=Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP);
        var sky=new boolean[]{true};
        var view=(ServerLevelAccessor)java.lang.reflect.Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->switch(method.getName()) {
                    case "getBiome" -> biome;
                    case "canSeeSky" -> sky[0];
                    case "getBlockState" -> at.equals(args[0])?cell[0]:at.below().equals(args[0])
                            ?floor[0]:Blocks.AIR.defaultBlockState();
                    default -> method.invoke(level,args);
                });
        for(var type:List.of(PerchersContent.PTARMIGAN,BuntingContent.SNOW_BUNTING,HuntingOwls.SNOWY)) {
            java.util.function.Predicate<BlockPos> allowed=p->VanillaWildlife.rules(type,view,
                    EntitySpawnReason.NATURAL,p,level.getRandom(),()->false);
            boolean awake=type!=BuntingContent.SNOW_BUNTING||SmallFaunaStock.Rules.day(level);
            for(var snow:List.of(Blocks.SNOW,org.realisticworldgen.fabric.WorldgenContent.SURFACE_SNOW)) {
                sky[0]=true;
                cell[0]=snow.defaultBlockState();
                check(allowed.test(at)==awake,"thin snow and activity hours "+snow+" "+type);
                check(!allowed.test(at.above()),"thin snow is not a floor");
                for(var invalid:List.of(Blocks.AIR.defaultBlockState(),Blocks.OAK_LEAVES.defaultBlockState(),
                        Blocks.OAK_SLAB.defaultBlockState(),slab.setValue(SlabBlock.WATERLOGGED,true))) {
                    floor[0]=invalid;
                    check(!allowed.test(at),"invalid support "+invalid);
                }
                floor[0]=slab;
                check(allowed.test(at)==awake,"dry upper slab supports the layer");
                floor[0]=Blocks.GRASS_BLOCK.defaultBlockState();
                sky[0]=false;
                check(!allowed.test(at),"covered snow");
                sky[0]=true;
                cell[0]=cell[0].setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS,2);
                check(!allowed.test(at),"collision at foot level");
            }
            cell[0]=Blocks.AIR.defaultBlockState();
            check(allowed.test(at)==awake,"bare ground and activity hours");
            sky[0]=false;
            check(!allowed.test(at),"covered spot");
        }
        helper.succeed();
    }

    @GameTest
    public void vanillaCaveWoodratsRespectTheHallLimit(GameTestHelper helper) {
        var level=helper.getLevel();
        var type=CaveWoodratContent.CAVE_WOODRAT;
        var cave=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.DRIPSTONE_CAVES);
        var site=helper.absolutePos(new BlockPos(2,64,2));
        var sky=new int[]{0};
        var view=(ServerLevelAccessor)java.lang.reflect.Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->switch(method.getName()) {
                    case "getBiome" -> cave;
                    case "canSeeSky" -> false;
                    case "getBrightness" -> args[0]==LightLayer.SKY?sky[0]:14;
                    default -> method.invoke(level,args);
                });
        var random=level.getRandom();
        java.util.function.BooleanSupplier allowed=()->VanillaWildlife.rules(type,view,EntitySpawnReason.NATURAL,site,random,
                ()->SpawnPlacements.checkSpawnRules(type,view,EntitySpawnReason.NATURAL,site,random));
        var floor=level.getBlockState(site.below());
        var rats=new java.util.ArrayList<CaveWoodrat>();
        try {
            level.setBlock(site.below(),Blocks.STONE.defaultBlockState(),2);
            check(allowed.getAsBoolean(),"safe cave with block light");
            sky[0]=1;
            check(!allowed.getAsBoolean(),"indirect skylight");
            sky[0]=0;
            for(int i=0;i<CaveWoodrat.MOST_PER_HALL;i++) {
                check(allowed.getAsBoolean(),"space for rat "+i);
                var rat=type.create(level,EntitySpawnReason.COMMAND);
                rat.snapTo(site.east(i+1),0,0);
                check(level.addFreshEntity(rat),"woodrat added");
                rats.add(rat);
            }
            check(!allowed.getAsBoolean(),"full woodrat hall");
            rats.removeLast().discard();
            check(allowed.getAsBoolean(),"hall slot reopened");
        } finally {
            rats.forEach(CaveWoodrat::discard);
            level.setBlock(site.below(),floor,2);
        }
        helper.succeed();
    }

    @GameTest
    public void vanillaVicunaFamiliesNeedOpenGround(GameTestHelper helper) {
        var level=helper.getLevel();
        var site=helper.absolutePos(new BlockPos(2,64,2));
        var meadow=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.MEADOW);
        var slopes=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.SNOWY_SLOPES);
        var snowy=new boolean[1];
        var sky=new boolean[]{true};
        var view=(ServerLevelAccessor)java.lang.reflect.Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->switch(method.getName()) {
                    case "getBiome" -> snowy[0]?slopes:meadow;
                    case "canSeeSky" -> sky[0];
                    case "getRawBrightness" -> 15;
                    default -> method.invoke(level,args);
                });
        var feet=level.getBlockState(site);
        var floor=level.getBlockState(site.below());
        var head=level.getBlockState(site.above());
        try {
            for(var reason:List.of(EntitySpawnReason.CHUNK_GENERATION,EntitySpawnReason.NATURAL)) {
                java.util.function.BooleanSupplier allowed=()->VanillaWildlife.rules(VicunaContent.VICUNA,view,reason,
                        site,level.getRandom(),()->false);
                level.setBlock(site.below(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
                check(allowed.getAsBoolean()==(reason==EntitySpawnReason.CHUNK_GENERATION||!level.isDarkOutside()),
                        "open meadow "+reason);
                sky[0]=false;
                check(!allowed.getAsBoolean(),"sheltered meadow "+reason);
                sky[0]=true;
                level.setBlock(site.above(),Blocks.STONE.defaultBlockState(),2);
                check(!allowed.getAsBoolean(),"occupied upper cell "+reason);
                level.setBlock(site.above(),head,2);
                level.setBlock(site.below(),Blocks.OAK_PLANKS.defaultBlockState(),2);
                check(!allowed.getAsBoolean(),"wooden platform "+reason);

                level.setBlock(site.below(),Blocks.SNOW_BLOCK.defaultBlockState(),2);
                level.setBlock(site,Blocks.SNOW.defaultBlockState(),2);
                check(!allowed.getAsBoolean(),"snow exception outside slopes "+reason);
                snowy[0]=true;
                check(SpawnPlacements.isSpawnPositionOk(VicunaContent.VICUNA,view,site),"registered snow position");
                check(allowed.getAsBoolean()==(reason==EntitySpawnReason.CHUNK_GENERATION||!level.isDarkOutside()),
                        "snow dusting on open slope "+reason);
                sky[0]=false;
                check(!allowed.getAsBoolean(),"covered slope "+reason);
                sky[0]=true;
                level.setBlock(site,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,2),2);
                check(!allowed.getAsBoolean(),"snow collision "+reason);
                level.setBlock(site,Blocks.POWDER_SNOW.defaultBlockState(),2);
                check(!allowed.getAsBoolean(),"powder "+reason);
                level.setBlock(site,feet,2);
                snowy[0]=false;
            }
        } finally {
            level.setBlock(site,feet,2);
            level.setBlock(site.above(),head,2);
            level.setBlock(site.below(),floor,2);
        }
        helper.succeed();
    }

    @GameTest
    public void dipperCandidateNeedsAirOverWaterBeforeFlowAndClimateChecks(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=helper.absolutePos(new BlockPos(1,2,1));
        var dipper=SmallFaunaStock.byId("dipper");
        level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.below(),Blocks.DIRT.defaultBlockState());
        check(!VanillaWildlife.planetLocation(dipper,level,pos),"dry bank");
        level.setBlockAndUpdate(pos.below(),Blocks.WATER.defaultBlockState());
        check(VanillaWildlife.planetLocation(dipper,level,pos),"air over water passes the surface check");
        check(!DipperContent.inStream(level,pos),"a still pool lacks the required current");
        level.setBlockAndUpdate(pos,Blocks.WATER.defaultBlockState());
        check(!VanillaWildlife.planetLocation(dipper,level,pos),"submerged");
        helper.succeed();
    }

    @GameTest
    public void deepStockCountsOnceAtEachHorizontalBoundary(GameTestHelper helper) {
        for(String id:List.of("oarfish","flounder","decorator_crab"))checkDepth(helper,id);
        helper.succeed();
    }

    private static void checkDepth(GameTestHelper helper,String id) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(1,2,1));
        var row=SmallFaunaStock.byId(id);
        var fish=row.type().create(level,EntitySpawnReason.NATURAL);
        SmallFaunaStock.prepare(fish,at.getX()+.5,at.getY(),at.getZ()+.5,0);
        check(level.addFreshEntity(fish),id+" placement");
        check(SmallFaunaStock.count(level,at.above(75)).ofType(row)==0,"untracked fish outside box");
        SmallFaunaStock.STOCK.add(level,UUID.randomUUID(),fish);
        for(int height:new int[]{0,75})for(int distance:new int[]{0,32,33,row.countRadius(),row.countRadius()+1}) {
            var here=at.offset(distance,height,0);
            var peer=SmallFaunaStock.count(level,here);
            check(peer.ofType(row)==(distance<=row.countRadius()?1:0),id+" radius");
            check(peer.ofPool(row.pool)==(distance<=32?1:0),"water pool radius");
            var own=SmallFaunaStock.count(level,here,List.of(fish));
            check(own.ofType(row)==1&&own.ofPool(row.pool)==1,"one owner charge");
        }
        fish.discard();
        check(SmallFaunaStock.count(level,at).ofType(row)==0,"removed fish");
    }

    @GameTest
    public void peerSeesTroopAtTheOuterRing(GameTestHelper helper) {
        var level=helper.getLevel();
        var row=SmallFaunaStock.byId("gorilla");
        var first=helper.absolutePos(new BlockPos(1,2,1));
        var at=first.offset(-row.radiusMax,0,0);
        var cells=SmallFaunaStock.choose(row,6,1,RandomSource.create(243),()->first,p->true);
        check(cells.size()>=row.groupMin,"troop placement");
        var troop=cells.stream().map(cell->{
            var body=row.type().create(level,EntitySpawnReason.NATURAL);
            SmallFaunaStock.prepare(body,cell.getX()+.5,cell.getY(),cell.getZ()+.5,0);
            check(level.addFreshEntity(body),"gorilla placement");
            return body;
        }).toList();
        var peer=SmallFaunaStock.count(level,at);
        check(peer.ofType(row)==troop.size(),"all troop members visible to a second player");
        check(peer.room(row,false)==0,"a second troop must wait");
        check(peer.ofPool(row.pool)==0,"pool retains its own radius");
        troop.forEach(body->body.discard());
        helper.succeed();
    }

    @GameTest
    @SuppressWarnings("removal")
    public void disconnectAndTrackingAreIndependent(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockServerPlayerInLevel();
        var owner=player.getUUID();
        var stock=SmallFaunaStock.STOCK;
        for(String id:List.of("earthworm","minnow","freshwater_mussel")) {
            var body=SmallFaunaStock.byId(id).type().create(level,EntitySpawnReason.NATURAL);
            var at=helper.absolutePos(new BlockPos(1,2,1));
            SmallFaunaStock.prepare(body,at.getX()+.5,at.getY(),at.getZ()+.5,0);
            check(level.addFreshEntity(body),id+" placement");
            stock.add(level,owner,body);
            ServerPlayConnectionEvents.DISCONNECT.invoker().onPlayDisconnect(player.connection,level.getServer());
            check(stock.live(level,owner).size()==1,id+" disconnect");
            ServerEntityEvents.ENTITY_UNLOAD.invoker().onUnload(body,level);
            check(stock.live(level,owner).size()==0,id+" hidden");
            ServerEntityEvents.ENTITY_LOAD.invoker().onLoad(body,level);
            check(stock.live(level,owner).size()==1,id+" returned");
            body.discard();
            check(stock.live(level,owner).size()==0,id+" removed");
        }
        helper.succeed();
    }

    @GameTest
    public void vanillaMarineIguanasNeedClearShoreGround(GameTestHelper helper) {
        var level=helper.getLevel();
        var site=helper.absolutePos(new BlockPos(2,2,2));
        var beach=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.BEACH);
        var cells=new net.minecraft.world.level.block.state.BlockState[]{Blocks.SAND.defaultBlockState(),Blocks.AIR.defaultBlockState()};
        var view=(ServerLevelAccessor)java.lang.reflect.Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->switch(method.getName()) {
                    case "getBiome" -> beach;
                    case "getRawBrightness" -> 15;
                    case "getBlockState" -> cells[site.equals(args[0])?1:0];
                    case "getFluidState" -> cells[site.equals(args[0])?1:0].getFluidState();
                    default -> method.invoke(level,args);
                });
        for(var reason:List.of(EntitySpawnReason.CHUNK_GENERATION,EntitySpawnReason.NATURAL)) {
            java.util.function.BooleanSupplier allowed=()->VanillaWildlife.rules(MarineIguanaContent.MARINE_IGUANA,
                    view,reason,site,level.getRandom(),()->false);
            cells[0]=Blocks.SAND.defaultBlockState();
            cells[1]=Blocks.AIR.defaultBlockState();
            check(allowed.getAsBoolean()==(reason==EntitySpawnReason.CHUNK_GENERATION||!level.isDarkOutside()),
                    "open sand "+reason);
            cells[1]=Blocks.DEAD_BUSH.defaultBlockState();
            check(!allowed.getAsBoolean(),"occupied sand "+reason);
            cells[1]=Blocks.AIR.defaultBlockState();
            cells[0]=Blocks.OAK_PLANKS.defaultBlockState();
            check(!allowed.getAsBoolean(),"wooden platform "+reason);
        }
        helper.succeed();
    }

    @GameTest
    public void riverAnimalsStartInTheirSurfaceWater(GameTestHelper helper) {
        var level=helper.getLevel();
        var river=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.RIVER);
        var top=helper.absolutePos(new BlockPos(2,2,2));
        var depth=new int[]{3};
        var view=(ServerLevelAccessor)java.lang.reflect.Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->switch(method.getName()) {
                    case "getBiome" -> river;
                    case "hasChunkAt","hasChunksAt" -> true;
                    case "getBlockState","getFluidState" -> {
                        int down=top.getY()-((BlockPos)args[0]).getY();
                        var state=(down<0?Blocks.AIR:down<depth[0]?Blocks.WATER:Blocks.GRAVEL).defaultBlockState();
                        yield method.getName().equals("getBlockState")?state:state.getFluidState();
                    }
                    default -> method.invoke(level,args);
                });
        java.util.function.BiPredicate<net.minecraft.world.entity.EntityType<?>,BlockPos> allowed=(type,pos)->
                VanillaWildlife.rules(type,view,EntitySpawnReason.NATURAL,pos,level.getRandom(),()->false);
        for(var type:List.of(PelicanContent.TYPE,SnapperContent.TYPE,LungfishContent.TYPE)) {
            check(allowed.test(type,top),"three-deep surface "+type);
            check(!allowed.test(type,top.below()),"submerged "+type);
        }
        depth[0]=1;
        check(allowed.test(PelicanContent.TYPE,top),"shallow bay");
        check(!allowed.test(SnapperContent.TYPE,top)&&!allowed.test(LungfishContent.TYPE,top),"too shallow");
        depth[0]=6;
        check(!allowed.test(PelicanContent.TYPE,top)&&allowed.test(SnapperContent.TYPE,top),"channel depth");
        depth[0]=9;
        check(!allowed.test(SnapperContent.TYPE,top),"too deep for snapper");

        // The hippo shares this river but starts on the bed of a shallow pool.
        for(int d=1;d<=4;d++) {
            depth[0]=d;
            check(allowed.test(HippoContent.HIPPO,top.below(d-1))==(d==2||d==3),"hippo bed depth "+d);
            if(d>1)check(!allowed.test(HippoContent.HIPPO,top.below(d-2)),"hippo above bed "+d);
        }
        helper.succeed();
    }

    private static void check(boolean passed,String detail) {
        if(!passed)throw new AssertionError(detail);
    }
}
