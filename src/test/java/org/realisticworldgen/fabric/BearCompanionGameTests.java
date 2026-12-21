package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.VanillaWildlife;
import org.realisticworldgen.fabric.mob.DenGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.PlayFightGoal;
import org.realisticworldgen.fabric.mob.RaidNestGoal;
import org.realisticworldgen.fabric.season.Seasons;

import java.util.List;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Server-side interactions use the actual item components, vanilla ownership and stock save filter. */
public class BearCompanionGameTests {
    private static final List<EntityType<BrownBear>> SPECIES=List.of(BrownBearContent.BROWN_BEAR,BrownBearContent.BLACK_BEAR);
    private static final BlockPos CENTER=new BlockPos(3,3,3);

    @GameTest
    public void aFishingCompanionPractisesOnceWithoutTakingTheCatch(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=floor(helper);
        var feet=BlockPos.containing(at);
        level.setBlockAndUpdate(feet.south().below(),Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(feet.south(2).below(),Blocks.WATER.defaultBlockState());
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(at.add(2,0,0));
        owner.setOnGround(true);
        var fish=EntityTypes.SALMON.create(level,EntitySpawnReason.COMMAND);
        fish.snapTo(at.add(.3,-.56,1));
        fish.setDeltaMovement(.06,0,0);
        helper.assertTrue(level.addFreshEntity(fish),"swimming salmon");
        try {
            for(var type:SPECIES)for(boolean cub:new boolean[]{false,true}) {
                var bear=type.create(level,EntitySpawnReason.COMMAND);
                bear.setBaby(cub);
                bear.tame(owner);
                bear.snapTo(at);
                for(int i=0;i<2;i++) {bear.tickCount++;bear.aiStep();}
                var rod=new ItemStack(Items.FISHING_ROD);
                owner.setItemInHand(OFF_HAND,rod);
                var watch=bear.getGoalSelector().getAvailableGoals().stream()
                        .filter(w->w.getGoal() instanceof BrownBear.FishAlongsideGoal).findFirst().orElseThrow();
                bear.tickCount+=10;
                helper.assertFalse(watch.canUse(),"holding a rod alone does nothing");
                var hook=new net.minecraft.world.entity.projectile.FishingHook(owner,level,0,0);
                try {
                    hook.snapTo(at.add(0,-.12,2));
                    hook.setDeltaMovement(Vec3.ZERO);
                    bear.tickCount+=10;
                    helper.assertTrue(watch.canUse(),"watch the keeper's cast");
                    watch.start();
                    for(int i=0;i<9;i++)watch.tick();
                    helper.assertTrue(bear.doing()==MobBehaviour.Doing.FISH,"look at the float first");
                    watch.tick();
                    helper.assertTrue(bear.doing()==MobBehaviour.Doing.SWIPE&&bear.phase()>0,"paw stroke");
                    bear.setOrderedToSit(true);
                    helper.assertTrue(!watch.isRunning()&&bear.asleep()&&bear.phase()==0,"stay interrupts the stroke");
                    helper.assertTrue(fish.isAlive()&&fish.getHealth()==fish.getMaxHealth()&&bear.fishLanded()==0
                            &&owner.fishing==hook&&hook.getHookedIn()==null&&rod.getDamageValue()==0,"fish and cast intact");
                    bear.setOrderedToSit(false);
                    bear.tickCount+=200;
                    helper.assertFalse(watch.canUse(),"no replay on the same cast");
                } finally {hook.discard();}
            }
        } finally {fish.discard();}
        helper.succeed();
    }

    @GameTest
    public void keeperCanPointOutAReturningBeeWithoutSendingTheBearAfterIt(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=floor(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(at.add(2,0,0));
        owner.setOnGround(true);
        owner.setItemInHand(OFF_HAND,new ItemStack(Items.GLASS_BOTTLE,3));
        var bee=EntityTypes.BEE.create(level,EntitySpawnReason.COMMAND);
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        bee.saveWithoutId(out);
        var data=out.buildResult();
        data.putBoolean("HasNectar",true);
        bee.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        bee.snapTo(at.add(-2,1.5,0));
        bee.setHivePos(helper.absolutePos(CENTER.west(2)));
        helper.assertTrue(level.addFreshEntity(bee),"test bee");
        try {
            for(var type:SPECIES) {
                var bear=type.create(level,EntitySpawnReason.COMMAND);
                bear.tame(owner);
                bear.snapTo(at);
                for(int i=0;i<2;i++) {bear.tickCount++;bear.aiStep();}
                bear.setYRot(0);
                var watch=bear.getGoalSelector().getAvailableGoals().stream()
                        .filter(w->w.getGoal() instanceof BrownBear.BeeWatchGoal).findFirst().orElseThrow();
                helper.assertFalse(watch.canUse(),"a held bottle alone does nothing");
                helper.assertTrue(use(bear,owner,OFF_HAND)&&watch.canUse(),"explicit request");
                watch.start();
                for(int i=0;i<10;i++)watch.tick();
                helper.assertTrue(bear.reared()&&Math.abs(bear.getYRot()-90)<1,"point west");
                bee.setPos(at.add(0,1.5,2));
                for(int i=0;i<10;i++)watch.tick();
                helper.assertTrue(Math.abs(bear.getYRot())<1&&bear.getNavigation().isDone()
                        &&!bear.isTreeClimbing()&&bear.getTarget()==null,"turn south in place");
                bear.setOrderedToSit(true);
                helper.assertTrue(!watch.isRunning()&&!bear.reared()&&bear.asleep(),"stay wins immediately");
                helper.assertTrue(save(bear).getIntOr("HoneyRest",0)==1800&&bee.hasNectar()
                        &&owner.getOffhandItem().getCount()==3,"honey reserved and bottle and nectar untouched");
                bee.setPos(at.add(-2,1.5,0));
                bear.setOrderedToSit(false);
                helper.assertTrue(use(bear,owner,OFF_HAND)&&!watch.canUse(),"cooldown after interruption");
                bear.tickCount+=100;
                bee.setOnGround(true);
                helper.assertTrue(use(bear,owner,OFF_HAND)&&!watch.canUse(),"ignore a grounded bee");
                bee.setOnGround(false);
                helper.assertFalse(watch.canUse(),"one lookup per request");
            }
        } finally {bee.discard();}
        helper.succeed();
    }

    @GameTest
    public void aBawlOrTamingStopsEvenTheNextPlayShove(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=floor(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        for(var type:SPECIES)for(int change=0;change<5;change++) {
            var cub=type.create(level,EntitySpawnReason.COMMAND);
            var sibling=type.create(level,EntitySpawnReason.COMMAND);
            cub.setBaby(true);sibling.setBaby(true);
            cub.snapTo(at);sibling.snapTo(at.add(1,0,0));
            cub.getRandom().setSeed(173);
            level.addFreshEntity(sibling);
            try {
                var game=cub.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                        .filter(PlayFightGoal.class::isInstance).map(PlayFightGoal.class::cast).findFirst().orElseThrow();
                boolean start=false;
                for(int i=0;i<150&&!start;i++)start=game.canUse();
                helper.assertTrue(start,"healthy playmates");
                game.start();
                for(int i=0;i<22;i++)game.tick();
                helper.assertTrue(cub.doing()==MobBehaviour.Doing.PLAY,"wrestling");
                if(change==1)sibling.hurtTime=9;
                if(change==2)cub.hurtTime=9;
                if(change==3)sibling.tame(owner);
                if(change==4)sibling.setBaby(false);
                helper.assertTrue(game.canContinueToUse()==(change==0),"recheck both cubs");
                game.tick();
                helper.assertTrue((sibling.getDeltaMovement().horizontalDistance()>.01)==(change==0),"shove tick");
                if(change!=0) {
                    helper.assertTrue(cub.doing()==MobBehaviour.Doing.IDLE,"release the play pose");
                    cub.hurtTime=sibling.hurtTime=0;
                    for(int i=0;i<150;i++)helper.assertFalse(game.canUse(),"cooldown");
                }
                game.stop();
            } finally {sibling.discard();cub.discard();}
        }
        helper.succeed();
    }

    private static Vec3 floor(GameTestHelper helper) {
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++)
            helper.setBlock(CENTER.offset(x,-1,z),Blocks.STONE);
        return Vec3.atBottomCenterOf(helper.absolutePos(CENTER));
    }

    private static boolean use(BrownBear bear,Player player,InteractionHand hand) {
        return bear.interact(player,hand,Vec3.ZERO).consumesAction();
    }

    private static CompoundTag save(BrownBear bear) {
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,bear.level().registryAccess());
        if(!bear.shouldBeSaved()||!bear.save(out)) throw new AssertionError("unsavable bear");
        return out.buildResult();
    }

    private static BrownBear load(GameTestHelper helper,EntityType<BrownBear> type,CompoundTag data) {
        var level=helper.getLevel();
        var copy=type.create(level,EntitySpawnReason.LOAD);
        copy.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        return copy;
    }

    @GameTest
    public void naturalFamilyWeights(GameTestHelper helper) {
        var registry=helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var spawns=EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var forest=registry.getOrThrow(Biomes.FOREST).value().getAttributes().applyModifier(spawns,spawns.defaultValue())
                .getMobsToSpawn(MobCategory.CREATURE);
        var extra=VanillaWildlife.biomeChoices("dappled_forest",MobCategory.CREATURE,WeightedList.of(),true);
        for(var type:SPECIES) for(var entries:List.of(forest,extra)) {
            var matches=entries.unwrap().stream().filter(entry->entry.value().type()==type).toList();
            helper.assertTrue(matches.size()==1,"one spawn entry per species");
            var entry=matches.getFirst();
            int weight=entries==extra?1:type==BrownBearContent.BROWN_BEAR?3:2;
            helper.assertTrue(entry.weight()==weight,"unchanged species weight");
            var random=RandomSource.create(87341L);
            int[] sizes=new int[4];
            for(int i=0;i<10000;i++) sizes[entry.value().count().sample(random)]++;
            helper.assertTrue(sizes[0]==0&&Math.abs(sizes[1]-4000)<150&&Math.abs(sizes[2]-4000)<150
                    &&Math.abs(sizes[3]-2000)<150,"solo / single cub / twins "+java.util.Arrays.toString(sizes));
        }
        helper.succeed();
    }

    private static int creatures(GameTestHelper helper) {
        var level=helper.getLevel();
        var chunk=level.getChunkAt(helper.absolutePos(CENTER));
        return NaturalSpawner.createState(289,level,(key,consumer)->consumer.accept(chunk),
                new LocalMobCapCalculator(level.getChunkSource().chunkMap)).getMobCategoryCounts().getInt(MobCategory.CREATURE);
    }

    @GameTest
    public void wildPacksCountAndRememberTheirMother(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=floor(helper);
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(at);
        for(var type:SPECIES) for(var reason:List.of(EntitySpawnReason.NATURAL,EntitySpawnReason.CHUNK_GENERATION)) {
            int before=creatures(helper);
            var sow=type.create(level,reason);
            sow.snapTo(at);
            var difficulty=level.getCurrentDifficultyAt(sow.blockPosition());
            boolean generation=reason==EntitySpawnReason.CHUNK_GENERATION;
            if(generation) helper.assertTrue(sow.prepareGeneratedFamily(null,3),"generated adult");
            var group=sow.finalizeSpawn(level,difficulty,reason,null);
            if(generation) helper.assertTrue(load(helper,type,save(sow)).isFemale(),"mother saved before cubs");
            helper.assertTrue(!sow.isBaby()&&!sow.isTame()&&level.addFreshEntity(sow),"wild adult");
            var first=type.create(level,reason);
            var second=type.create(level,reason);
            for(var cub:List.of(first,second)) {
                if(generation) {
                    cub.snapTo(cub==first?at:first.position());
                    helper.assertFalse(cub.prepareGeneratedFamily(group,3),"retry occupied family position");
                    cub.snapTo(at.add(1,5,0));
                    helper.assertFalse(cub.prepareGeneratedFamily(group,3),"retry steep drop");
                }
                cub.snapTo(at.add(cub==first?-1:1,0,0));
                helper.assertTrue(cub.checkSpawnObstruction(level)&&(!generation||cub.prepareGeneratedFamily(group,3)),"clear spot");
                group=cub.finalizeSpawn(level,difficulty,reason,group);
                helper.assertTrue(cub.isBaby()&&!cub.isTame()&&cub.getAge()==BrownBear.cubSpawnAge(
                        Seasons.localPhase(level,cub.blockPosition()))&&level.addFreshEntity(cub),"seasonal wild cub");
                var data=save(cub);
                helper.assertTrue(data.getStringOr("Mother","").equals(sow.getUUID().toString()),"saved family bond");
                var restored=load(helper,type,data);
                restored.snapTo(at.add(8,0,0));
                helper.assertTrue(restored.getGoalSelector().getAvailableGoals().stream()
                        .anyMatch(goal->goal.getGoal() instanceof FollowMotherGoal follow&&follow.canUse()),"find mother on reload");
            }
            helper.assertTrue(creatures(helper)==before+3,"one creature charge per bear, no extra litter");
            helper.assertTrue(sow.isFemale()&&sow.provoked(player)==BrownBear.Provocation.CUB,"mother guards cubs");
            first.discard();second.discard();sow.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void tamingOneTwinLeavesOnlyWildCubsGuarded(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=floor(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(at.add(8,0,0));
        for(var type:SPECIES) {
            var sow=type.create(level,EntitySpawnReason.NATURAL);
            var first=type.create(level,EntitySpawnReason.NATURAL);
            var second=type.create(level,EntitySpawnReason.NATURAL);
            var difficulty=level.getCurrentDifficultyAt(helper.absolutePos(CENTER));
            sow.snapTo(at);
            first.snapTo(at.add(7,0,0));
            second.snapTo(at.add(2,0,0));
            var group=sow.finalizeSpawn(level,difficulty,EntitySpawnReason.NATURAL,null);
            group=first.finalizeSpawn(level,difficulty,EntitySpawnReason.NATURAL,group);
            second.finalizeSpawn(level,difficulty,EntitySpawnReason.NATURAL,group);
            helper.assertTrue(level.addFreshEntity(sow)&&level.addFreshEntity(first)&&level.addFreshEntity(second),"wild family");
            helper.assertTrue(sow.provoked(owner)==BrownBear.Provocation.CUB,"guard both cubs");
            owner.setItemInHand(MAIN_HAND,new ItemStack(Items.SALMON));
            helper.assertTrue(use(first,owner,MAIN_HAND)&&first.isOwnedBy(owner),"tame one twin");
            helper.assertTrue(sow.provoked(owner)==BrownBear.Provocation.CUB,"keep guarding the wild twin");
            second.setAge(0);
            helper.assertTrue(sow.provoked(owner)==null,"grown sibling and pet no longer trigger cub defense");
            helper.assertTrue(use(first,owner,MAIN_HAND)&&first.onShoulder(),"pick up pet");
            helper.assertTrue(sow.provoked(owner)==null,"carried cub does not provoke wild adults");
            second.setBaby(true);
            helper.assertTrue(sow.provoked(owner)==BrownBear.Provocation.CUB,"still protects an unrelated wild cub");
            first.discard();second.discard();sow.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void onlyWildNaturalGroupsHaveCubs(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=floor(helper);
        var difficulty=level.getCurrentDifficultyAt(helper.absolutePos(CENTER));
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        int before=creatures(helper);
        for(var type:SPECIES) {
            for(var reason:List.of(EntitySpawnReason.SPAWN_ITEM_USE,EntitySpawnReason.COMMAND,EntitySpawnReason.BREEDING,
                    EntitySpawnReason.LOAD,EntitySpawnReason.NATURAL)) {
                var sow=type.create(level,EntitySpawnReason.NATURAL);
                sow.snapTo(at);
                var group=sow.finalizeSpawn(level,difficulty,EntitySpawnReason.NATURAL,null);
                var bear=type.create(level,reason);
                bear.snapTo(at);
                if(reason==EntitySpawnReason.NATURAL) bear.tame(owner);
                if(reason==EntitySpawnReason.BREEDING) bear.setBaby(true);
                bear.finalizeSpawn(level,difficulty,reason,group);
                helper.assertTrue(bear.isBaby()==(reason==EntitySpawnReason.BREEDING)
                        &&!save(bear).contains("Mother"),"no wild adoption for "+reason);
            }
        }
        helper.assertTrue(creatures(helper)==before,"finalizeSpawn never inserts extra bears");
        helper.succeed();
    }

    @GameTest
    public void tameBothAgesKeepOwnershipAndSleep(GameTestHelper helper) {
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var stranger=helper.makeMockPlayer(GameType.SURVIVAL);
        var at=floor(helper);
        owner.snapTo(at);
        stranger.snapTo(at);
        for(var type:SPECIES) for(boolean cub:new boolean[]{false,true})
            for(var food:List.of(Items.SALMON,Items.COOKED_SALMON,Items.HONEYCOMB,Items.SWEET_BERRIES,Items.GLOW_BERRIES)) {
                var bear=type.create(helper.getLevel(),EntitySpawnReason.NATURAL);
                bear.setBaby(cub);
                bear.snapTo(at);
                bear.addTag(LandStock.TAG);
                helper.assertFalse(bear.shouldBeSaved(),"temporary wild stock");
                if(!cub) {
                    helper.assertTrue(bear.provoked(owner)==BrownBear.Provocation.SURPRISE,"wild surprise");
                    bear.hurtServer(helper.getLevel(),owner.damageSources().playerAttack(owner),1);
                    helper.assertTrue(bear.blackBear()?bear.retreating():bear.angry(),"wild response to hit");
                }
                owner.setItemInHand(MAIN_HAND,new ItemStack(food,2));
                helper.assertTrue(use(bear,owner,MAIN_HAND)&&owner.getMainHandItem().getCount()==1,"one "+food);
                helper.assertTrue(bear.isTame()&&bear.isOwnedBy(owner)&&bear.isPersistenceRequired()&&!LandStock.stocked(bear),"persistent owner");
                helper.assertFalse(bear.isInLove()||bear.angry()||bear.retreating()||bear.canAttack(owner)
                        ||bear.provoked(owner)!=null||bear.getTarget()!=null,"no lingering wild behavior");
                helper.assertTrue(bear.getGoalSelector().getAvailableGoals().stream()
                        .filter(goal->goal.getGoal() instanceof RaidNestGoal).count()==1,"one companion hive goal");
                stranger.setItemInHand(MAIN_HAND,new ItemStack(food));
                helper.assertFalse(use(bear,stranger,MAIN_HAND)||stranger.getMainHandItem().isEmpty(),"no retaming");
                stranger.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                stranger.setShiftKeyDown(true);
                helper.assertFalse(use(bear,stranger,MAIN_HAND)||bear.isOrderedToSit(),"owner-only commands");
                stranger.setShiftKeyDown(false);
                helper.assertFalse(use(bear,stranger,MAIN_HAND)||bear.isVehicle()||bear.onShoulder(),"owner-only rides");
                owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                owner.setShiftKeyDown(true);
                helper.assertTrue(use(bear,owner,MAIN_HAND)&&bear.asleep()&&bear.doing()==MobBehaviour.Doing.SLEEP,"sleep on stay");
                var restored=load(helper,type,save(bear));
                helper.assertTrue(restored.isTame()&&restored.getOwnerReference().matches(owner)&&restored.isBaby()==cub
                        &&restored.isOrderedToSit()&&restored.asleep()&&restored.getUUID().equals(bear.getUUID()),"save and reload");
                helper.assertTrue(use(bear,owner,MAIN_HAND)&&!bear.isOrderedToSit()&&!bear.asleep()
                        &&bear.doing()==MobBehaviour.Doing.IDLE,"wake");
                owner.setShiftKeyDown(false);
            }
        helper.succeed();
    }

    private static DenGoal denGoal(BrownBear bear) {
        return bear.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                .filter(DenGoal.class::isInstance).map(DenGoal.class::cast).findFirst().orElseThrow();
    }

    @GameTest
    public void twinsWaitForTheSowAndRememberHerDen(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=floor(helper);
        for(var type:SPECIES) {
            var mum=type.create(level,EntitySpawnReason.COMMAND);
            var first=type.create(level,EntitySpawnReason.COMMAND);
            var second=type.create(level,EntitySpawnReason.COMMAND);
            mum.snapTo(at);
            mum.adoptDen(mum.blockPosition(),true);
            helper.assertTrue(denGoal(mum).canUse(),"family den armed");
            mum.setDoing(MobBehaviour.Doing.DEN);
            var twins=List.of(first,second);
            for(var cub:twins) {
                cub.setBaby(true);
                cub.snapTo(at.add(2,0,0));
                mum.adopt(cub);
                var walk=denGoal(cub);
                helper.assertTrue(walk.canUse(),"a space by the sow");
                walk.start();
                cub.snapTo(Vec3.atBottomCenterOf(walk.den()));
                cub.setOnGround(true);
                walk.tick();
                helper.assertFalse(cub.asleep(),"mother still arriving");
            }
            helper.assertFalse(denGoal(first).den().equals(denGoal(second).den()),"different sleeping places");
            denGoal(mum).start();
            for(var cub:twins) {
                denGoal(cub).tick();
                helper.assertTrue(cub.asleep()&&cub.ownsDen(),"asleep beside mother");
                var copy=load(helper,type,save(cub));
                helper.assertTrue(mum.den().equals(copy.den())&&denGoal(copy).armed(),"family den on reload");
                copy.discard();
            }
            denGoal(mum).stop();
            for(var cub:twins) {
                helper.assertFalse(denGoal(cub).canContinueToUse(),"wake with mother");
                denGoal(cub).stop();
                cub.discard();
            }
            mum.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void denSleeperBecomesCompanionAndWashesInWater(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(at);
        for(var type:SPECIES) {
            var bear=type.create(helper.getLevel(),EntitySpawnReason.NATURAL);
            bear.snapTo(at);
            bear.adoptDen(bear.blockPosition(),true);
            bear.aiStep();
            helper.assertTrue(bear.asleep(),"wild den sleep");
            owner.setItemInHand(MAIN_HAND,new ItemStack(Items.HONEYCOMB));
            helper.assertTrue(use(bear,owner,MAIN_HAND)&&bear.isOwnedBy(owner)&&!bear.asleep()
                    &&bear.den()==null&&!bear.ownsDen(),"tamed in the den");
            owner.setItemInHand(MAIN_HAND,new ItemStack(Items.HONEY_BOTTLE));
            helper.assertTrue(use(bear,owner,MAIN_HAND)&&bear.honeyed(),"coated");
            helper.setBlock(CENTER,Blocks.WATER);
            bear.tick();
            helper.assertTrue(!bear.honeyed()&&bear.isOwnedBy(owner),"washed clean");
            helper.setBlock(CENTER,Blocks.AIR);
        }
        helper.succeed();
    }

    @GameTest
    public void bottledHoneyAndRemainders(GameTestHelper helper) {
        var at=floor(helper);
        for(var type:SPECIES) for(boolean cub:new boolean[]{false,true}) {
            var bear=type.create(helper.getLevel(),EntitySpawnReason.SPAWN_ITEM_USE);
            // Only ServerPlayer implements the extra remainder callback used by stacked bottles.
            var player=helper.makeMockServerPlayer(GameType.SURVIVAL);
            bear.setBaby(cub);
            bear.snapTo(at);
            player.setPos(at);
            player.setItemInHand(MAIN_HAND,new ItemStack(Items.HONEY_BOTTLE));
            helper.assertTrue(use(bear,player,MAIN_HAND)&&bear.honeyed()&&!bear.isTame(),"bottle coats wild muzzle");
            helper.assertTrue(player.getMainHandItem().is(Items.GLASS_BOTTLE),"last bottle in hand");
            player.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            bear.tame(player);
            player.setItemInHand(OFF_HAND,new ItemStack(Items.HONEY_BOTTLE,2));
            helper.assertTrue(!use(bear,player,MAIN_HAND)&&use(bear,player,OFF_HAND),"offhand takes priority over mounting");
            helper.assertTrue(player.getOffhandItem().getCount()==1&&player.getInventory().countItem(Items.GLASS_BOTTLE)==1,
                    "one consumed, one remainder");
            var tag=save(bear);
            var copy=load(helper,type,tag);
            helper.assertTrue(copy.honeyed()&&copy.getOwnerReference().matches(player),"honey preserved");
            tag.putInt("HoneyTicks",1);
            copy=load(helper,type,tag);
            copy.aiStep();
            helper.assertFalse(copy.honeyed(),"honey expires");
            var creative=helper.makeMockServerPlayer(GameType.CREATIVE);
            creative.setItemInHand(MAIN_HAND,new ItemStack(Items.HONEY_BOTTLE));
            helper.assertFalse(use(copy,creative,MAIN_HAND)||copy.honeyed(),"creative guest cannot feed another player's pet");
            var pet=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            pet.setBaby(cub);
            pet.snapTo(at);
            creative.setPos(at);
            pet.tame(creative);
            helper.assertTrue(use(pet,creative,MAIN_HAND)&&pet.honeyed()&&creative.getMainHandItem().is(Items.HONEY_BOTTLE)
                    &&creative.getInventory().countItem(Items.GLASS_BOTTLE)==0,"creative leaves stack intact");
            helper.assertTrue(copy.getOwnerReference().matches(player),"bottles cannot transfer ownership");
        }
        helper.succeed();
    }

    @GameTest
    public void freshRaidResidueLastsTheFullNinetySeconds(GameTestHelper helper) {
        var at=floor(helper);
        var level=helper.getLevel();
        var nest=CENTER.east(2).above();
        var full=Blocks.BEE_NEST.defaultBlockState().setValue(net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL,5);
        for(var type:SPECIES) {
            helper.setBlock(nest,full);
            var bear=type.create(level,EntitySpawnReason.COMMAND);
            bear.snapTo(at);
            bear.setOnGround(true);
            for(int tick=1;tick<=200&&!bear.honeyed();tick++) {
                bear.tickCount=tick;
                bear.aiStep();
            }
            helper.assertTrue(bear.hasHoneyPaws()&&bear.honeyed(),"honey collected during AI step");
            var tag=save(bear);
            for(var key:List.of("HoneyTicks","HoneyPawsTicks"))
                helper.assertTrue(tag.getIntOr(key,0)==20*90,key+" on the harvest tick was "+tag.getIntOr(key,0));
            var copy=load(helper,type,tag);
            copy.setNoAi(true);
            for(int i=1;i<20*90;i++) copy.aiStep();
            helper.assertTrue(copy.hasHoneyPaws()&&copy.honeyed(),"residue still visible one tick before expiry");
            copy.aiStep();
            helper.assertFalse(copy.hasHoneyPaws()||copy.honeyed(),"dry residue expires on tick 1800");
            helper.setBlock(nest,Blocks.AIR);
        }
        helper.succeed();
    }

    @GameTest
    public void berryStainedCompanionsPointWithoutPicking(GameTestHelper helper) {
        var level=helper.getLevel();
        var feet=helper.absolutePos(CENTER);
        var fruit=feet.east(2);
        var full=Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,3);
        var partial=full.setValue(SweetBerryBushBlock.AGE,2);
        for(var pos:List.of(feet,feet.west(),fruit))level.setBlockAndUpdate(pos.below(),Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(feet.west(),partial);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(feet.north()));
        for(var type:SPECIES)for(boolean cub:new boolean[]{false,true}) {
            level.setBlockAndUpdate(fruit,full);
            var bear=type.create(level,EntitySpawnReason.COMMAND);
            bear.setBaby(cub);
            bear.snapTo(Vec3.atBottomCenterOf(feet));
            bear.setOnGround(true);
            bear.setYRot(90);
            bear.tame(owner);
            var hand=cub?OFF_HAND:MAIN_HAND;
            owner.setItemInHand(hand,new ItemStack(Items.BOWL,2));
            owner.setShiftKeyDown(true);
            var goal=bear.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                    .filter(BrownBear.BerryScentGoal.class::isInstance).findFirst().orElseThrow();
            helper.assertFalse(goal.canUse(),"no berry scent yet");
            bear.makeStuckInBlock(full,Vec3.ZERO);
            helper.assertTrue(goal.canUse(),"scent on the paws and a bowl");
            goal.start();
            for(int tick=1;tick<=44;tick++) {
                goal.tick();
                bear.getLookControl().tick();
                if(tick==14||tick==22)helper.assertTrue(bear.getXRot()>20,"nose dips twice");
                if(tick==18)helper.assertTrue(Math.abs(bear.getXRot())<1,"head lifts between sniffs");
            }
            helper.assertTrue(!goal.canContinueToUse()&&Math.abs(bear.getYRot()+90)<.01
                    &&bear.getNavigation().isDone()&&bear.hasBerryPaws(),"points east and stays put");
            helper.assertTrue(level.getBlockState(fruit)==full&&level.getBlockState(feet.west())==partial
                    &&owner.getItemInHand(hand).getCount()==2,"leaves the berries and bowls for the player");
            goal.stop();
            owner.setShiftKeyDown(false);
            helper.assertFalse(goal.canUse(),"release");
            owner.setShiftKeyDown(true);
            bear.tickCount=99;
            helper.assertFalse(goal.canUse(),"cooldown");
            bear.tickCount=100;
            helper.assertTrue(goal.canUse(),"new request");
            goal.start();
            level.setBlockAndUpdate(fruit,partial);
            goal.tick();
            helper.assertFalse(goal.canContinueToUse(),"player picked the bush");
            goal.stop();
            bear.tickCount=300;
            level.setBlockAndUpdate(fruit,full);
            helper.assertFalse(goal.canUse(),"one search per presentation");
            owner.setItemInHand(hand,ItemStack.EMPTY);
        }
        helper.succeed();
    }

    @GameTest
    public void onlyTheOwnerBrushesASittingBearsMuzzle(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        owner.snapTo(at);
        var guest=helper.makeMockPlayer(GameType.CREATIVE);
        guest.snapTo(at);
        guest.setItemInHand(MAIN_HAND,new ItemStack(Items.BRUSH));
        for(var type:SPECIES) for(boolean cub:new boolean[]{false,true}) {
            var bear=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            bear.snapTo(at);
            bear.setBaby(cub);
            bear.tame(owner);
            bear.setOrderedToSit(true);
            var tag=save(bear);
            tag.putInt("HoneyTicks",400);
            tag.putInt("BerryFaceTicks",300);
            tag.putInt("HoneyPawsTicks",200);
            tag.putInt("BerryPawsTicks",100);
            bear=load(helper,type,tag);
            helper.assertTrue(!use(bear,guest,MAIN_HAND)&&bear.honeyed()&&bear.hasBerryFace(),"guest cannot brush");
            owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            owner.setItemInHand(OFF_HAND,new ItemStack(Items.BRUSH));
            helper.assertTrue(!use(bear,owner,MAIN_HAND)&&use(bear,owner,OFF_HAND),"brush before wake");
            helper.assertFalse(use(bear,owner,MAIN_HAND)||use(bear,owner,OFF_HAND),"repeat stroke stays quiet");
            var clean=save(bear);
            var restored=load(helper,type,clean);
            helper.assertTrue(!restored.honeyed()&&!restored.hasBerryFace()&&restored.isOwnedBy(owner)
                    &&restored.isOrderedToSit()&&restored.asleep(),"clean muzzle and stay persist");
            helper.assertTrue(clean.getIntOr("HoneyPawsTicks",0)==200&&clean.getIntOr("BerryPawsTicks",0)==100
                    &&owner.getOffhandItem().is(Items.BRUSH)&&owner.getOffhandItem().getDamageValue()==0,
                    "paw timers and brush unchanged");
            owner.setShiftKeyDown(true);
            helper.assertTrue(use(restored,owner,MAIN_HAND)&&!restored.isOrderedToSit()&&!restored.asleep(),
                    "explicit wake with brush still in offhand");
            helper.assertTrue(use(restored,owner,MAIN_HAND)&&restored.isOrderedToSit()&&restored.asleep(),
                    "explicit sit with brush still in offhand");
            owner.setShiftKeyDown(false);
        }
        helper.succeed();
    }

    @GameTest
    public void onlyTheOwnerRinsesWaitingPaws(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockServerPlayerInLevel();
        owner.snapTo(at);
        var guest=helper.makeMockPlayer(GameType.CREATIVE);
        guest.snapTo(at);
        guest.setItemInHand(MAIN_HAND,PotionContents.createItemStack(Items.POTION,Potions.WATER));
        for(var type:SPECIES) for(boolean cub:new boolean[]{false,true}) {
            owner.setGameMode(cub?GameType.CREATIVE:GameType.SURVIVAL);
            owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var bear=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            bear.snapTo(at.add(1,0,0));
            bear.setBaby(cub);
            bear.tame(owner);
            bear.setOrderedToSit(true);
            var tag=save(bear);
            tag.putInt("HoneyTicks",400);
            tag.putInt("HoneyPawsTicks",200);
            tag.putInt("BerryPawsTicks",100);
            bear=load(helper,type,tag);
            owner.setItemInHand(OFF_HAND,PotionContents.createItemStack(Items.POTION,Potions.HEALING));
            helper.assertTrue(!use(bear,guest,MAIN_HAND)&&!use(bear,owner,OFF_HAND)
                    &&bear.hasHoneyPaws()&&bear.hasBerryPaws(),"guest and healing potion leave the paws sticky");
            owner.setItemInHand(OFF_HAND,PotionContents.createItemStack(Items.POTION,Potions.WATER));
            helper.assertTrue(!use(bear,owner,MAIN_HAND)&&bear.asleep()&&use(bear,owner,OFF_HAND)
                    &&owner.getOffhandItem().is(cub?Items.POTION:Items.GLASS_BOTTLE),"one rinse, correct bottle");
            var clean=load(helper,type,save(bear));
            owner.setItemInHand(OFF_HAND,ItemStack.EMPTY);
            owner.setItemInHand(MAIN_HAND,PotionContents.createItemStack(Items.POTION,Potions.WATER));
            helper.assertTrue(clean.asleep()&&clean.isOwnedBy(owner)&&clean.honeyed()
                    &&!clean.hasHoneyPaws()&&!clean.hasBerryPaws()&&!use(clean,owner,MAIN_HAND)
                    &&owner.getMainHandItem().is(Items.POTION),"clean paws persist without a second charge");
        }
        helper.succeed();
    }

    @GameTest
    public void mixedResiduesAgeIndependentlyAndWashOff(GameTestHelper helper) {
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var at=floor(helper);
        owner.snapTo(at);
        for(var type:SPECIES) for(boolean cub:new boolean[]{false,true}) {
            var bear=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            bear.snapTo(at);
            bear.setBaby(cub);
            bear.setOnGround(true);
            owner.setItemInHand(MAIN_HAND,new ItemStack(cub?Items.GLOW_BERRIES:Items.SWEET_BERRIES));
            helper.assertTrue(use(bear,owner,MAIN_HAND)&&bear.hasBerryFace()&&!bear.hasBerryPaws(),"hand-fed berries");
            owner.setItemInHand(MAIN_HAND,new ItemStack(Items.HONEYCOMB));
            helper.assertTrue(use(bear,owner,MAIN_HAND)&&bear.honeyed()&&bear.hasHoneyPaws()&&bear.hasBerryFace()
                    &&bear.isEatingComb()&&bear.combProgress(0)==0&&bear.combProgress(.5F)>0,"grounded comb meal");
            bear.makeStuckInBlock(Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(
                    net.minecraft.world.level.block.SweetBerryBushBlock.AGE,3),Vec3.ZERO);
            var data=save(bear);
            for(var key:List.of("HoneyTicks","HoneyPawsTicks","BerryFaceTicks","BerryPawsTicks"))
                helper.assertTrue(data.getIntOr(key,0)==20*90,"fresh "+key);
            bear.setOrderedToSit(true);
            helper.assertTrue(!bear.isEatingComb()&&bear.asleep(),"stay ends eating immediately");
            data.putInt("HoneyPawsTicks",1);
            data.putInt("BerryFaceTicks",1);
            var restored=load(helper,type,data);
            helper.assertTrue(restored.hasBerryPaws()&&restored.hasBerryFace()&&restored.honeyed()
                    &&restored.hasHoneyPaws()&&!restored.isEatingComb(),"residues persist independently of pose");
            restored.aiStep();
            helper.assertTrue(restored.honeyed()&&!restored.hasHoneyPaws()&&!restored.hasBerryFace()
                    &&restored.hasBerryPaws(),"two marks expire independently");
            helper.setBlock(CENTER,Blocks.WATER);
            restored.tick();
            helper.assertTrue(!restored.honeyed()&&!restored.hasBerryPaws(),"water cleans both kinds");
            helper.setBlock(CENTER,Blocks.AIR);
        }
        helper.succeed();
    }

    @GameTest
    public void aWashedCompanionShakesOnlyOnTheBankAndStopsForStay(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        owner.snapTo(at.add(2,0,0));
        var bush=Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,3);
        for(var type:SPECIES) for(boolean cub:new boolean[]{false,true}) {
            var bear=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            bear.setBaby(cub);
            bear.snapTo(at);
            for(int i=0;i<2;i++) {bear.tickCount++;bear.aiStep();}
            helper.assertTrue(bear.onGround(),"dry footing before washing");
            bear.tame(owner);
            bear.makeStuckInBlock(bush,Vec3.ZERO);
            helper.assertTrue(bear.hasBerryPaws()&&bear.shoreShake(.5F)==0,"sticky paws");
            helper.setBlock(CENTER,Blocks.WATER);
            bear.tick();
            helper.assertTrue(!bear.hasBerryPaws()&&bear.shoreShake(.5F)==0,"washed in the water");
            helper.setBlock(CENTER,Blocks.AIR);
            bear.snapTo(at);
            bear.setDeltaMovement(Vec3.ZERO);
            for(int i=0;i<2;i++) bear.tick();
            helper.assertTrue(bear.onGround()&&bear.shoreShake(.5F)>0,"shake on the dry bank");
            owner.setShiftKeyDown(true);
            helper.assertTrue(use(bear,owner,MAIN_HAND)&&bear.isOrderedToSit()&&bear.shoreShake(.5F)==0,
                    "stay interrupts immediately");
            owner.setShiftKeyDown(false);
            bear.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void onlyTheKeeperCanInviteAStandingCubToPlay(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        guest.setUUID(java.util.UUID.randomUUID());
        for(var player:List.of(owner,guest)) {
            player.snapTo(at.add(2,0,0));
            player.setOnGround(true);
        }
        for(var type:SPECIES) for(var hand:InteractionHand.values()) {
            var cub=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            cub.setBaby(true);
            cub.snapTo(at);
            // Let gravity establish floor contact before the invitation. A freshly
            // spawned cub starts with zero downward motion on its first step.
            for(int i=0;i<2;i++) {
                cub.tickCount++;
                cub.aiStep();
            }
            helper.assertTrue(cub.onGround(),"cub settled on the stone floor");
            cub.tame(owner);
            owner.setShiftKeyDown(false);
            guest.setItemInHand(hand,new ItemStack(Items.STICK));
            owner.setItemInHand(hand,new ItemStack(Items.STICK,3));
            helper.assertFalse(use(cub,guest,hand),"another keeper cannot invite it");
            if(hand==OFF_HAND) helper.assertFalse(use(cub,owner,MAIN_HAND)||cub.onShoulder(),"defer to offhand stick");
            helper.assertTrue(use(cub,owner,hand)&&cub.doing()==MobBehaviour.Doing.PLAY,"invitation accepted");
            for(int tick=1;tick<=20;tick++) {
                cub.tickCount++;
                cub.aiStep();
            }
            helper.assertTrue(cub.doing()==MobBehaviour.Doing.PLAY&&cub.phase()>.39F&&cub.phase()<.45F
                    &&cub.onGround()&&cub.getMainHandItem().isEmpty()&&owner.getItemInHand(hand).getCount()==3,
                    "reach without taking a stick");
            owner.setItemInHand(hand,ItemStack.EMPTY);
            owner.setShiftKeyDown(true);
            helper.assertTrue(use(cub,owner,MAIN_HAND)&&cub.asleep()&&cub.isOrderedToSit(),"stay interrupts");
            owner.setShiftKeyDown(false);
            owner.setItemInHand(hand,new ItemStack(Items.STICK));
            cub.tickCount+=200;
            helper.assertFalse(use(cub,owner,hand)||!cub.asleep(),"the invitation cannot wake a cub");
            owner.setItemInHand(hand,ItemStack.EMPTY);
            helper.assertTrue(use(cub,owner,MAIN_HAND)&&!cub.asleep(),"empty hand still wakes it");
        }
        helper.succeed();
    }

    @GameTest
    public void salmonFromEitherHandNeverBecomesBearEquipment(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        owner.snapTo(at.add(2,0,0));
        for(var type:SPECIES) for(boolean cub:new boolean[]{true,false}) for(var hand:InteractionHand.values()) {
            var bear=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            bear.snapTo(at);
            bear.setOnGround(true);
            bear.setBaby(cub);
            bear.tame(owner);
            var food=hand==MAIN_HAND?Items.SALMON:Items.COOKED_SALMON;
            owner.setShiftKeyDown(false);
            owner.setItemInHand(hand,new ItemStack(food,2));
            helper.assertTrue(use(bear,owner,hand)&&bear.isEatingSalmon(),"accept a salmon");
            helper.assertTrue(owner.getItemInHand(hand).getCount()==1&&bear.getMainHandItem().isEmpty()
                    &&bear.getOffhandItem().isEmpty(),"one paid meal without a second fish");
            var copy=load(helper,type,save(bear));
            helper.assertTrue(copy.isOwnedBy(owner)&&!copy.isEatingSalmon()&&copy.getMainHandItem().isEmpty(),
                    "reload cannot replay or drop the meal");
            owner.setItemInHand(hand,ItemStack.EMPTY);
            owner.setShiftKeyDown(true);
            helper.assertTrue(use(bear,owner,MAIN_HAND)&&bear.isOrderedToSit()&&!bear.isEatingSalmon()
                    &&bear.asleep(),"stay interrupts without waiting for the last bite");
        }
        helper.succeed();
    }

    @GameTest(maxTicks=BrownBear.COMB_TICKS+10)
    public void handFedCombEndsWithoutChangingStay(GameTestHelper helper) {
        var at=floor(helper);
        var level=helper.getLevel();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(at.add(1,0,0));
        var bear=BrownBearContent.BLACK_BEAR.create(level,EntitySpawnReason.COMMAND);
        bear.snapTo(at);
        bear.setOnGround(true);
        helper.assertTrue(level.addFreshEntity(bear),"bear added");
        owner.setItemInHand(MAIN_HAND,new ItemStack(Items.HONEYCOMB));
        helper.assertTrue(use(bear,owner,MAIN_HAND)&&bear.isEatingComb()&&!bear.isOrderedToSit(),"sit for food");
        helper.runAfterDelay(BrownBear.COMB_TICKS/2,()->{
            float progress=bear.combProgress(0);
            helper.assertTrue(bear.isEatingComb()&&progress>.4F&&progress<.6F
                    &&bear.position().distanceTo(at)<.1,"eat in place at the halfway point");
        });
        helper.runAfterDelay(BrownBear.COMB_TICKS+3,()->{
            helper.assertTrue(!bear.isEatingComb()&&!bear.asleep()&&!bear.isOrderedToSit()&&bear.hasHoneyPaws(),
                    "meal ends before honey washes away");
            bear.discard();
            helper.succeed();
        });
    }

    @GameTest(maxTicks=BrownBear.COMB_RISE+BrownBear.COMB_TICKS+10)
    public void aWaitingBearSitsUpForCombThenCurlsBackDown(GameTestHelper helper) {
        var at=floor(helper);
        var level=helper.getLevel();
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        owner.snapTo(at);
        var bears=new java.util.ArrayList<BrownBear>();
        for(var type:SPECIES) for(boolean cub:new boolean[]{false,true}) {
            var bear=type.create(level,EntitySpawnReason.COMMAND);
            bear.snapTo(at.add(cub?-1:1,0,bear.blackBear()?-1:1));
            bear.setBaby(cub);
            bear.setOnGround(true);
            bear.tame(owner);
            bear.setOrderedToSit(true);
            helper.assertTrue(level.addFreshEntity(bear)&&bear.asleep(),"waiting on dry ground");
            var hand=cub?OFF_HAND:MAIN_HAND;
            owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            owner.setItemInHand(OFF_HAND,ItemStack.EMPTY);
            owner.setItemInHand(hand,new ItemStack(Items.HONEYCOMB,2));
            if(cub) helper.assertFalse(use(bear,owner,MAIN_HAND),"let offhand feed before waking");
            helper.assertTrue(use(bear,owner,hand)&&owner.getItemInHand(hand).getCount()==1
                    &&bear.isOrderedToSit()&&!bear.asleep()&&!bear.isEatingComb()&&!bear.isInLove(),
                    "uncurl in place before eating");
            bears.add(bear);
        }
        helper.runAfterDelay(BrownBear.COMB_RISE+BrownBear.COMB_TICKS/2,()->{
            for(var bear:bears) {
                helper.assertTrue(bear.isEatingComb()&&Math.abs(bear.combProgress(0)-.5F)<.06F
                        &&bear.isOrderedToSit()&&bear.isInSittingPose()&&bear.honeyed()&&bear.hasHoneyPaws()
                        &&bear.getNavigation().isDone()&&!bear.isInLove(),"four bites without following or courting");
                var restored=load(helper,bear.blackBear()?BrownBearContent.BLACK_BEAR:BrownBearContent.BROWN_BEAR,save(bear));
                helper.assertTrue(restored.getUUID().equals(bear.getUUID())&&restored.isOwnedBy(owner)
                        &&restored.isOrderedToSit()&&restored.asleep()&&!restored.isEatingComb(),
                        "reload keeps the command without replaying the meal");
            }
        });
        helper.runAfterDelay(BrownBear.COMB_RISE+BrownBear.COMB_TICKS+3,()->{
            for(var bear:bears) {
                helper.assertTrue(!bear.isEatingComb()&&bear.asleep()&&bear.isOrderedToSit()&&bear.isOwnedBy(owner)
                        &&bear.position().distanceTo(at.add(bear.isBaby()?-1:1,0,bear.blackBear()?-1:1))<.1,
                        "back to sleep in the same spot");
                bear.discard();
            }
            helper.succeed();
        });
    }

    @GameTest
    public void coatPersistsThroughGrowthAndReload(GameTestHelper helper) {
        var counts=new int[3];
        for(int i=1;i<=10000;i++) counts[BrownBear.rolledCoat(new java.util.UUID(17,i))]++;
        helper.assertTrue(counts[0]>5500&&counts[1]>1500&&counts[2]>1500
                &&BrownBear.rolledCoat(new java.util.UUID(17,1000))==0,"three coats, original most frequent, rare protected");
        for(var type:SPECIES) {
            var bear=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            helper.assertTrue(bear.coatVariant()==BrownBear.rolledCoat(bear.getUUID()),"stable coat roll");
            bear.setBaby(true);
            var data=save(bear);
            for(int variant=0;variant<3;variant++) {
                data.putInt("CoatVariant",variant);
                var cub=load(helper,type,data);
                helper.assertTrue(cub.coatVariant()==variant,"cub coat");
                cub.setAge(0);
                helper.assertTrue(load(helper,type,save(cub)).coatVariant()==variant,"adult coat");
            }
            data.remove("CoatVariant");
            helper.assertTrue(load(helper,type,data).coatVariant()==0,"legacy bears keep original fur");
        }
        helper.succeed();
    }

    private static List<TamableAnimal> pets(GameTestHelper helper) {
        var level=helper.getLevel();
        return List.of(BrownBearContent.BROWN_BEAR.create(level,EntitySpawnReason.COMMAND),
                BrownBearContent.BLACK_BEAR.create(level,EntitySpawnReason.COMMAND),
                org.realisticworldgen.fabric.fauna.FaunaTwoContent.HEDGEHOG.create(level,EntitySpawnReason.COMMAND));
    }

    @GameTest
    public void tamingCannotStrandAPetOnAnotherPlayersLead(GameTestHelper helper) {
        var at=floor(helper);
        var keeper=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        keeper.snapTo(at);guest.snapTo(at);
        for(var pet:pets(helper)) {
            pet.snapTo(at.add(1,0,0));
            keeper.setItemInHand(MAIN_HAND,new ItemStack(Items.LEAD));
            keeper.interactOn(pet,MAIN_HAND,Vec3.ZERO);
            helper.assertTrue(pet.getLeashHolder()==keeper,"wild animal on lead");
            var meal=pet instanceof BrownBear?Items.SALMON:Items.COOKED_CHICKEN;
            guest.setItemInHand(MAIN_HAND,new ItemStack(meal));
            guest.interactOn(pet,MAIN_HAND,Vec3.ZERO);
            helper.assertTrue(!pet.isTame()&&pet.getLeashHolder()==keeper&&guest.getMainHandItem().is(meal),
                    "guest cannot take ownership while another player leads "+pet.getType());
            keeper.interactOn(pet,MAIN_HAND,Vec3.ZERO);
            helper.assertFalse(pet.isLeashed(),"holder can still release the animal");
            guest.interactOn(pet,MAIN_HAND,Vec3.ZERO);
            helper.assertTrue(pet.isOwnedBy(guest)&&guest.getMainHandItem().isEmpty(),"normal taming after release");
        }
        helper.succeed();
    }

    @GameTest
    public void anotherPlayerCannotLeadOrUnleashAPet(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(at);guest.snapTo(at);
        for(var pet:pets(helper)) {
            pet.snapTo(at.add(1,0,0));
            pet.tame(owner);
            guest.setItemInHand(MAIN_HAND,new ItemStack(Items.LEAD));
            guest.interactOn(pet,MAIN_HAND,Vec3.ZERO);
            helper.assertTrue(!pet.isLeashed()&&guest.getMainHandItem().getCount()==1,"guest cannot lead "+pet.getType());
            owner.setItemInHand(MAIN_HAND,new ItemStack(Items.LEAD));
            owner.interactOn(pet,MAIN_HAND,Vec3.ZERO);
            helper.assertTrue(pet.getLeashHolder()==owner&&owner.getMainHandItem().isEmpty(),"owner can lead pet");
            guest.setItemInHand(MAIN_HAND,new ItemStack(Items.SHEARS));
            guest.interactOn(pet,MAIN_HAND,Vec3.ZERO);
            helper.assertTrue(pet.getLeashHolder()==owner&&guest.getMainHandItem().getDamageValue()==0,
                    "guest cannot cut owner's lead");
            owner.interactOn(pet,MAIN_HAND,Vec3.ZERO);
            helper.assertFalse(pet.isLeashed(),"owner can release pet");
        }
        helper.succeed();
    }

    @GameTest
    public void onlyOwnerCanSpendHoneyOnABear(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockServerPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockServerPlayer(GameType.SURVIVAL);
        helper.assertFalse(owner.getUUID().equals(guest.getUUID()),"different players");
        for(var player:List.of(owner,guest)) {
            player.setPos(at);
            for(int slot=0;slot<Inventory.INVENTORY_SIZE;slot++)
                player.getInventory().setItem(slot,new ItemStack(Items.STONE,64));
        }
        for(var type:SPECIES) for(var hand:List.of(MAIN_HAND,OFF_HAND)) {
            var bear=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            bear.snapTo(at);
            bear.tame(owner);
            for(var player:List.of(owner,guest)) player.setItemInHand(hand,new ItemStack(Items.HONEY_BOTTLE,2));
            boolean accepted=use(bear,guest,hand);
            boolean coated=bear.honeyed();
            helper.assertTrue(use(bear,owner,hand)&&bear.honeyed()&&bear.isInLove(),"owner meal");
            var glass=helper.getLevel().getEntitiesOfClass(ItemEntity.class,owner.getBoundingBox().inflate(3),
                    item->item.getItem().is(Items.GLASS_BOTTLE));
            int count=glass.stream().mapToInt(item->item.getItem().getCount()).sum();
            helper.assertTrue(!accepted&&!coated&&bear.isOwnedBy(owner)&&guest.getItemInHand(hand).getCount()==2
                    &&owner.getItemInHand(hand).getCount()==1&&count==1,
                    "only the owner spends honey and receives glass, dropped "+count);
            glass.forEach(ItemEntity::discard);
        }
        helper.succeed();
    }

    @GameTest
    public void carriedCubRejectsLateFoodClick(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(at);
        var cub=BrownBearContent.BROWN_BEAR.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        cub.snapTo(at);
        cub.setBaby(true);
        cub.tame(owner);
        helper.assertTrue(use(cub,owner,MAIN_HAND)&&cub.onShoulder(),"cub already picked up");
        owner.setItemInHand(MAIN_HAND,new ItemStack(Items.HONEYCOMB));
        helper.assertFalse(use(cub,owner,MAIN_HAND)||owner.getMainHandItem().isEmpty()||cub.honeyed(),
                "late click on a carried cub cannot consume food");
        helper.succeed();
    }

    @GameTest
    public void fullInventoryReturnsBottle(GameTestHelper helper) {
        var player=helper.makeMockServerPlayer(GameType.SURVIVAL);
        var bear=BrownBearContent.BLACK_BEAR.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        var at=floor(helper);
        player.setPos(at);
        bear.snapTo(at);
        for(int i=0;i<Inventory.INVENTORY_SIZE;i++) player.getInventory().setItem(i,new ItemStack(Items.STONE,64));
        player.setItemInHand(MAIN_HAND,new ItemStack(Items.HONEY_BOTTLE,2));
        helper.assertTrue(use(bear,player,MAIN_HAND)&&player.getMainHandItem().getCount()==1,"one honey consumed");
        var drops=helper.getLevel().getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(2),
                item->item.getItem().is(Items.GLASS_BOTTLE));
        helper.assertTrue(drops.size()==1&&drops.getFirst().getItem().getCount()==1,"one empty bottle dropped");
        drops.getFirst().discard();
        helper.succeed();
    }

    @GameTest
    public void ownerMovementCannotStackTwoCubs(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var level=helper.getLevel();
        for(int step:new int[]{4,10}) {
            owner.snapTo(at.add(-2,0,0),0,0);
            var first=BrownBearContent.BLACK_BEAR.create(level,EntitySpawnReason.COMMAND);
            var next=BrownBearContent.BROWN_BEAR.create(level,EntitySpawnReason.COMMAND);
            for(var cub:List.of(first,next)) {
                cub.setBaby(true);
                cub.tame(owner);
                cub.snapTo(owner.position());
                helper.assertTrue(level.addFreshEntity(cub),"cub added");
            }
            helper.assertTrue(use(first,owner,MAIN_HAND)&&first.onShoulder(),"first cub riding");
            owner.snapTo(owner.position().add(step,0,0));
            next.snapTo(owner.position());
            boolean secondPicked=use(next,owner,MAIN_HAND);
            first.aiStep();
            helper.assertTrue(first.onShoulder()!=next.onShoulder(),"exactly one rider after moving "+step);
            helper.assertTrue(secondPicked==(step>8),"nearby rider keeps priority, distant rider releases");
            if(step>8) helper.assertTrue(first.distanceToSqr(owner)>16&&!first.noPhysics,"first cub lands locally");
            first.discard();next.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void aBedOnSetDownGivesTheCubAStayOrder(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        guest.snapTo(at.add(-2,0,0));
        guest.setShiftKeyDown(true);
        guest.setItemInHand(OFF_HAND,new ItemStack(Items.BED.red()));
        for(var type:SPECIES) for(var hand:InteractionHand.values()) {
            owner.snapTo(at,0,0);
            owner.setOnGround(true);
            owner.setShiftKeyDown(false);
            var cub=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            cub.snapTo(at.add(1,0,0));
            cub.setBaby(true);
            cub.tame(owner);
            helper.assertTrue(helper.getLevel().addFreshEntity(cub)&&use(cub,owner,MAIN_HAND),"pick up cub");
            cub.aiStep();
            helper.assertTrue(cub.onShoulder()&&!cub.isOrderedToSit(),"guest cannot settle cub");
            var bed=hand==MAIN_HAND?Items.BED.blue():Items.STRAW_BED;
            owner.setItemInHand(hand,new ItemStack(bed));
            owner.setShiftKeyDown(true);
            cub.aiStep();
            helper.assertTrue(!cub.onShoulder()&&!cub.noPhysics&&cub.asleep()&&cub.isOrderedToSit()
                    &&cub.getY()==at.y&&owner.getItemInHand(hand).is(bed),"settle safely, keep bed");
            var restored=load(helper,type,save(cub));
            cub.discard();
            helper.assertTrue(!use(restored,guest,MAIN_HAND)&&restored.asleep(),"guest cannot wake cub");
            owner.setItemInHand(hand,ItemStack.EMPTY);
            owner.setShiftKeyDown(false);
            helper.assertTrue(restored.asleep()&&restored.isOwnedBy(owner)&&use(restored,owner,MAIN_HAND)
                    &&!restored.isOrderedToSit()&&!restored.asleep(),"normal wake after reload");
        }
        helper.succeed();
    }

    @GameTest
    public void shoulderReleaseGrowthAndOwnerLoss(GameTestHelper helper) {
        var at=floor(helper);
        for(var type:SPECIES) {
            var owner=helper.makeMockPlayer(GameType.SURVIVAL);
            owner.snapTo(at,0,0);
            var cub=type.create(helper.getLevel(),EntitySpawnReason.SPAWN_ITEM_USE);
            cub.snapTo(at.add(1,0,0));
            cub.setBaby(true);
            cub.tame(owner);
            helper.assertTrue(helper.getLevel().addFreshEntity(cub),"cub added");
            helper.assertTrue(use(cub,owner,MAIN_HAND)&&cub.onShoulder()&&!cub.isPickable(),"cub perches");
            owner.snapTo(at.add(0,0,1));
            owner.yBodyRot=90;
            cub.aiStep();
            helper.assertTrue(cub.position().distanceTo(BearMount.shoulderOf(owner,1))<.001,"follows turning owner");
            helper.setBlock(CENTER.south(2).above(),Blocks.STONE);
            var saved=load(helper,type,save(cub));
            helper.assertTrue(saved.isBaby()&&saved.getOwnerReference().matches(owner)&&!saved.noPhysics
                    &&!saved.onShoulder()&&saved.getUUID().equals(cub.getUUID()),"live cub survives reload normally");
            saved.tick();
            helper.assertTrue(saved.getY()==at.y&&saved.level().noCollision(saved),"reload clears the wall");
            helper.setBlock(CENTER.south(2).above(),Blocks.AIR);
            var other=type.create(helper.getLevel(),EntitySpawnReason.SPAWN_ITEM_USE);
            other.setBaby(true);
            other.tame(owner);
            helper.assertFalse(use(other,owner,MAIN_HAND)||other.onShoulder(),"one cub per player");
            owner.setShiftKeyDown(true);
            cub.aiStep();
            helper.assertTrue(!cub.onShoulder()&&cub.isPickable()&&!cub.noPhysics&&cub.getY()==at.y,"sneak to set down");
            owner.setShiftKeyDown(false);
            cub.setAge(-1);
            helper.assertTrue(use(cub,owner,MAIN_HAND)&&cub.onShoulder(),"remount");
            cub.aiStep();
            helper.assertTrue(!cub.isBaby()&&!cub.onShoulder()&&cub.isOwnedBy(owner)&&cub.getY()==at.y,"grows onto ground");
            helper.assertTrue(use(cub,owner,MAIN_HAND)&&cub.getControllingPassenger()==owner,"now rideable");
            cub.setBaby(true);
            helper.assertTrue(!owner.isPassenger()&&!cub.isVehicle(),"cub cannot carry rider");
            helper.assertTrue(use(cub,owner,MAIN_HAND)&&cub.onShoulder(),"shoulder again");
            owner.discard();
            cub.aiStep();
            helper.assertTrue(!cub.onShoulder()&&!cub.noPhysics&&cub.shouldBeSaved(),"owner left level");
            cub.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void companionStopsTargetingAMountWhenItsOwnerTamesIt(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(at);
        for(var type:SPECIES) {
            var bear=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            bear.snapTo(at);
            bear.tame(owner);
            var horse=EntityTypes.HORSE.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            horse.snapTo(at.add(1,0,0));
            bear.setTarget(horse);
            helper.assertTrue(bear.getTarget()==horse,"unowned horse is eligible");
            horse.setOwner(owner);
            horse.setTamed(true);
            helper.assertTrue(bear.getTarget()==null&&!bear.canAttack(horse),"owner's horse breaks the chase");
            bear.setTarget(horse);
            helper.assertTrue(bear.getTargetUnchecked()==null,"cannot reacquire owner's horse");
        }
        helper.succeed();
    }

    @GameTest
    public void followAndRespectSpeciesCombatRolesUnlessStaying(GameTestHelper helper) {
        var at=floor(helper);
        for(var type:SPECIES) for(boolean cub:new boolean[]{false,true}) {
            var owner=helper.makeMockPlayer(GameType.SURVIVAL);
            var bear=type.create(helper.getLevel(),EntitySpawnReason.SPAWN_ITEM_USE);
            var attacker=EntityTypes.ZOMBIE.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            owner.snapTo(at.add(7,0,0));
            bear.snapTo(at);
            bear.setBaby(cub);
            bear.tame(owner);
            var follow=bear.getGoalSelector().getAvailableGoals().stream().map(goal->goal.getGoal())
                    .filter(FollowOwnerGoal.class::isInstance).findFirst().orElseThrow();
            helper.assertTrue(follow.canUse(),"far owner starts follow");
            bear.setOrderedToSit(true);
            helper.assertFalse(follow.canUse(),"stay overrides follow");
            owner.snapTo(at);
            attacker.snapTo(at.add(1,0,0));
            owner.tickCount=5;
            helper.assertTrue(owner.hurtServer(helper.getLevel(),attacker.damageSources().mobAttack(attacker),1),
                    "owner took a real hit");
            bear.aiStep();
            helper.assertTrue(bear.getTarget()==null&&bear.asleep(),"stay overrides defense");
            bear.setOrderedToSit(false);
            bear.aiStep();
            helper.assertTrue(bear.getTarget()==(bear.blackBear()?null:attacker),"only brown defends owner");
            var victim=EntityTypes.ZOMBIE.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            victim.snapTo(at.add(-1,0,0));
            owner.tickCount++;
            owner.setLastHurtMob(victim);
            bear.aiStep();
            helper.assertTrue(bear.getTarget()==(bear.blackBear()?victim:attacker),"black follows the owner's attack");
            var friend=type.create(helper.getLevel(),EntitySpawnReason.SPAWN_ITEM_USE);
            friend.tame(owner);
            helper.assertFalse(bear.canAttack(owner)||bear.canAttack(friend),"owner and pets are safe");
            owner.snapTo(at.add(14,0,0));
            helper.assertTrue(!bear.canAttack(attacker)&&follow.canUse(),"distant owner breaks the chase");
            bear.setOrderedToSit(true);
            helper.assertTrue(bear.getTarget()==null&&bear.getNavigation().isDone(),"stay interrupts a chase");
        }
        helper.succeed();
    }
}
