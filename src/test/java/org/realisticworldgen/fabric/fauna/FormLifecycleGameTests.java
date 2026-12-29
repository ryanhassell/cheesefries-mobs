package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.equine.Mule;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import org.realisticworldgen.fabric.BeaverForestry;
import org.realisticworldgen.fabric.BeaverForestryLedger;
import org.realisticworldgen.fabric.BeaverLodgeVentBlock;
import org.realisticworldgen.fabric.Duck;
import org.realisticworldgen.fabric.DuckContent;
import org.realisticworldgen.fabric.GnawedStumpBlock;
import org.realisticworldgen.fabric.CaveWaterLife;
import org.realisticworldgen.fabric.CragLife;
import org.realisticworldgen.fabric.Crayfish;
import org.realisticworldgen.fabric.CrayfishContent;
import org.realisticworldgen.fabric.CrayfishVariant;
import org.realisticworldgen.fabric.GliderContent;
import org.realisticworldgen.fabric.HerdContent;
import org.realisticworldgen.fabric.MuskOx;
import org.realisticworldgen.fabric.Narwhal;
import org.realisticworldgen.fabric.PackIceLife;
import org.realisticworldgen.fabric.Ibex;
import org.realisticworldgen.fabric.PlatypusContent;
import org.realisticworldgen.fabric.StreamLife;
import org.realisticworldgen.fabric.SugarGlider;
import org.realisticworldgen.fabric.mob.DigBurrowGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.TortoiseBurrow;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.mob.TradeRatGoal;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.season.SeasonCoat.Coat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.UUID;

public class FormLifecycleGameTests {
    private static Vec3 center(GameTestHelper helper) {
        return Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
    }

    static Entity reload(GameTestHelper helper,Entity original) {
        var level=helper.getLevel();
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        helper.assertTrue(original.save(out),"entity serialized "+original.getType());
        var restored=original.getType().create(level,EntitySpawnReason.LOAD);
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
        helper.assertTrue(restored.getUUID().equals(original.getUUID()),"same identity after load");
        return restored;
    }

    @GameTest
    public void saigaUseRegisteredSaltWithoutMistakingSnowForSalt(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,128,3));
        var feet=at.east();
        var before=level.getBlockState(at);
        var floor=level.getBlockState(at.below());
        var bank=level.getBlockState(feet.below());
        var sites=SaigaRoute.Sites.registered(level);
        var stand=net.minecraft.world.phys.Vec3.atBottomCenterOf(feet);
        var layers=net.minecraft.world.level.block.SnowLayerBlock.LAYERS;
        var low=new SaigaRoute.Site(at,feet,stand,1);
        var flat=new SaigaRoute.Site(at.below(),feet,stand,0);
        try {
            level.setBlock(at.below(),Blocks.STONE.defaultBlockState(),18);
            level.setBlock(feet.below(),Blocks.STONE.defaultBlockState(),18);
            level.setBlock(at,Blocks.SNOW.defaultBlockState(),18);
            helper.assertFalse(sites.valid(low),"snow is never a pile of salt");
            level.setBlock(at,Blocks.AIR.defaultBlockState(),18);
            helper.assertFalse(sites.valid(flat),"ordinary stone is never halite");
            helper.assertTrue(sites.pile()!=null&&sites.halite()!=null,"both profiles register the salt minerals");
            if(sites.pile()!=null) {
                level.setBlock(at,sites.pile().defaultBlockState().setValue(layers,1),18);
                helper.assertTrue(sites.valid(low),"one dry layer");
                level.setBlock(at,sites.pile().defaultBlockState().setValue(layers,4),18);
                helper.assertFalse(sites.valid(low),"pile too high");
                level.setBlock(at,Blocks.AIR.defaultBlockState(),18);
            }
            if(sites.halite()!=null) {
                level.setBlock(at.below(),sites.halite().defaultBlockState(),18);
                helper.assertTrue(sites.valid(flat),"dry halite bank");
            }
        } finally {
            level.setBlock(at,before,18);
            level.setBlock(at.below(),floor,18);
            level.setBlock(feet.below(),bank,18);
        }
        helper.succeed();
    }

    @GameTest
    public void bisonAndRedDeerTakeTurnsAtPlacedSalt(GameTestHelper h) {
        var level=h.getLevel();
        var pile=h.absolutePos(new BlockPos(3,2,3));
        var sites=SaigaRoute.Sites.registered(level);
        for(int x=2;x<=4;x++)for(int z=1;z<=5;z++)h.setBlock(x,1,z,Blocks.STONE);
        h.assertTrue(sites.pile()!=null,"registered salt pile");
        var layer=sites.pile().defaultBlockState();
        h.setBlock(3,2,3,layer);
        var cow=BisonContent.BISON.create(level,EntitySpawnReason.COMMAND);
        var hind=RedDeerContent.RED_DEER.create(level,EntitySpawnReason.COMMAND);
        var book=Spots.Claims.of(level);
        // Isolate the idle pause from wandering and random needs. Body yaw controls muzzle contact.
        cow.getGoalSelector().removeAllGoals(g->true);
        cow.snapTo(Vec3.atBottomCenterOf(pile.north()));
        cow.setYRot(0);cow.setYHeadRot(0);cow.setYBodyRot(0);
        cow.setDeltaMovement(0,-.08,0);
        cow.setNextWallow(level.getGameTime()+800);
        hind.setMale(false);
        hind.snapTo(Vec3.atBottomCenterOf(pile).add(0,0,1.16));
        hind.setYRot(180);hind.setYBodyRot(180);hind.setYHeadRot(180);
        hind.setOnGround(true);
        hind.tickCount=121;
        var visit=hind.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                .filter(RedDeerSalt.class::isInstance).map(RedDeerSalt.class::cast).findFirst().orElseThrow();
        try {
            cow.tickCount=19;
            cow.aiStep();
            h.assertTrue(cow.onGround()&&cow.work()==Bison.Work.IDLE,"grounded before first check");
            for(int i=0;i<BisonSalt.DURATION;i++) {
                cow.tickCount++;
                cow.aiStep();
                h.assertTrue(cow.work()==Bison.Work.LICK_PILE,"raised lick at "+i);
                if(i==0) {
                    h.assertTrue(book.held(pile,LooseSpots.LICK,level.getGameTime()),"pile claimed");
                    h.assertTrue(sites.reserve(hind.position(),book,hind.getUUID(),hind.getRandom(),level.getGameTime())==null,
                            "deer cannot reserve the occupied pile");
                    var copy=(Bison)reload(h,cow);
                    h.assertTrue(copy.work()==Bison.Work.IDLE&&copy.nextWallow()==cow.nextWallow(),"only lasting state saved");
                }
            }
            cow.tickCount++;
            cow.aiStep();
            h.assertTrue(cow.work()==Bison.Work.IDLE&&!book.held(pile,LooseSpots.LICK,level.getGameTime()),"released");
            h.assertTrue(visit.canUse()&&visit.requiresUpdateEveryTick(),"hind can reserve after release");
            visit.start();
            visit.tick();
            h.assertTrue(visit.layers()==1,"hind tastes that same pile");
            visit.stop();
            cow.tickCount=20+BisonSalt.COOLDOWN-1;
            cow.aiStep();
            h.assertTrue(cow.work()==Bison.Work.IDLE,"no early repeat");
            cow.tickCount++;
            cow.aiStep();
            h.assertTrue(cow.work()==Bison.Work.LICK_PILE&&level.getBlockState(pile)==layer,"unchanged pile reusable");
            cow.setAlarm(true);
            cow.tickCount++;
            cow.aiStep();
            h.assertTrue(cow.work()==Bison.Work.IDLE&&!book.held(pile,LooseSpots.LICK,level.getGameTime()),"alarm releases");
        } finally {
            visit.quitSalt();
            book.releaseAll(hind.getUUID());
            book.releaseAll(cow.getUUID());
        }
        h.succeed();
    }

    @GameTest
    public void aardvarkCannotDigThroughAResealedEntrance(GameTestHelper h) {
        var level=h.getLevel();
        var mouth=h.absolutePos(new BlockPos(2,3,3));
        // A one-step rise into a solid bank, reachable from below. Isolate time and daily quotas.
        h.setBlock(1,1,3,Blocks.STONE);
        for(int x=2;x<=5;x++)for(int y=2;y<=5;y++)for(int z=2;z<=4;z++)h.setBlock(x,y,z,Blocks.STONE);
        for(boolean blocked:new boolean[]{false,true}) {
            for(int x=2;x<=4;x++)h.setBlock(x,3,3,Blocks.DIRT);
            var animal=AardvarkContent.TYPE.create(level,EntitySpawnReason.COMMAND);
            animal.snapTo(Vec3.atBottomCenterOf(mouth.west().below()));
            var goal=new DigBurrowGoal(animal,animal,animal,.93,()->true,DesertTortoiseContent::diggable,
                    DigBurrowGoal.Shape.AARDVARK,(world,cells)->true);
            h.assertTrue(goal.canUse()&&mouth.east(2).equals(goal.chamber()),"selected the bank");
            goal.start();
            for(int i=1;i<DigBurrowGoal.DIG_TICKS;i++)goal.tick();
            h.assertTrue(level.getBlockState(mouth).is(Blocks.DIRT),"no early cut");
            goal.tick();
            h.assertTrue(level.getBlockState(mouth).isAir(),"mouth opened");
            if(blocked)h.setBlock(2,3,3,Blocks.STONE);
            for(int i=0;i<=2*DigBurrowGoal.DIG_TICKS&&goal.canContinueToUse();i++)goal.tick();
            h.assertFalse(goal.canContinueToUse(),"dig finished or abandoned");
            goal.stop();
            var saved=(Aardvark)reload(h,animal);
            if(blocked) {
                h.assertTrue(level.getBlockState(mouth).is(Blocks.STONE)&&level.getBlockState(mouth.east()).is(Blocks.DIRT)
                        &&level.getBlockState(mouth.east(2)).is(Blocks.DIRT),"no cutting behind the plug");
                h.assertTrue(animal.kept()==null&&saved.kept()==null,"no unusable shelter");
            } else h.assertTrue(mouth.east(2).equals(saved.kept())&&TortoiseBurrow.isChamber(level::getBlockState,saved.kept()),
                    "open tunnel remains usable");
        }
        h.succeed();
    }

    @GameTest
    public void pouchRiderKeepsOnlyTheUnspentAlarmAfterReload(GameTestHelper helper) {
        var level=helper.getLevel();
        var mother=KangarooContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var young=KangarooContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var threat=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
        var at=center(helper).add(0,32,0);
        mother.snapTo(at);
        young.snapTo(at);
        threat.snapTo(at.add(2,0,0));
        mother.setMale(false);
        young.setAge(-500);
        young.setParent(mother.getUUID());
        try {
            helper.assertTrue(level.addFreshEntity(mother)&&level.addFreshEntity(young),"family loaded");
            helper.assertTrue(mother.hurtServer(level,level.damageSources().mobAttack(threat),1),"family alerted");
            helper.assertTrue(young.startRiding(mother),"mother accepts her joey");
            helper.assertFalse(young.canControlVehicle(),"joey leaves movement to mother");
            mother.tickCount+=90;
            young.tickCount+=90;
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            helper.assertTrue(mother.save(out),"mother and rider serialized");
            var loaded=net.minecraft.world.entity.EntityType.loadEntityRecursive(
                    TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()),
                    level,EntitySpawnReason.LOAD,entity->entity);
            helper.assertTrue(loaded instanceof Kangaroo&&loaded.getPassengers().size()==1,"one restored joey");
            var dam=(Kangaroo)loaded;
            var joey=(Kangaroo)dam.getFirstPassenger();
            helper.assertTrue(young.getUUID().equals(joey.getUUID())&&dam.getUUID().equals(joey.parent()),"family link");
            helper.assertFalse(joey.canControlVehicle(),"rider still leaves navigation to mother");
            dam.tickCount+=59;
            joey.tickCount+=59;
            helper.assertTrue(dam.willCarry(joey),"one tick of alarm remains");
            dam.tickCount++;
            joey.tickCount++;
            helper.assertFalse(dam.willCarry(joey),"loading never restarts the alarm");
        } finally {
            young.stopRiding();
            young.discard();
            mother.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void woodratOffspringUseAllThreeCoats(GameTestHelper helper) {
        var level=helper.getLevel();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        var seen=new HashSet<CaveWoodratVariant>();
        for(int i=0;i<48;i++) {
            var a=CaveWoodratContent.CAVE_WOODRAT.create(level,EntitySpawnReason.COMMAND);
            var b=CaveWoodratContent.CAVE_WOODRAT.create(level,EntitySpawnReason.COMMAND);
            for(var parent:new CaveWoodrat[]{a,b}) {
                parent.snapTo(center(helper));
                owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.SWEET_BERRIES));
                helper.assertTrue(WildlifeCourtship.offer(owner,InteractionHand.MAIN_HAND,parent).consumesAction(),"berry meal");
            }
            helper.assertTrue(WildlifeCourtship.birth(level,a,b),"woodrat born");
            var kids=level.getEntitiesOfClass(CaveWoodrat.class,a.getBoundingBox().inflate(1));
            helper.assertTrue(kids.size()==1,"one offspring");
            var kid=kids.getFirst();
            seen.add(kid.variant());
            var restored=(CaveWoodrat)reload(helper,kid);
            helper.assertTrue(restored.variant()==kid.variant(),"woodrat coat survives reload");
            kid.discard();
        }
        helper.assertTrue(seen.size()==3,"woodrat coats among 48 births "+seen);
        helper.succeed();
    }

    @GameTest
    public void yakFleeceRollsOnceAndSurvivesReload(GameTestHelper helper) {
        var level=helper.getLevel();
        var tool=new ItemStack(Items.SHEARS);
        var seen=new HashSet<Integer>();
        for(int i=0;i<48;i++) {
            var yak=YakContent.TYPE.create(level,EntitySpawnReason.COMMAND);
            yak.setUUID(new UUID(i,Long.MIN_VALUE+(i%2)));
            yak.snapTo(center(helper));
            boolean rare=i%2==0 && WildlifeMorphs.forms().get("yak").contains("shiny");
            helper.assertTrue(yak.golden()==rare,"registered yak coat before shearing");
            yak.shear(level,SoundSource.PLAYERS,tool);
            var restored=(Yak)reload(helper,yak);
            helper.assertTrue(restored.golden()==rare&&restored.shorn()
                    &&WildlifeJournal.form("yak",yak).equals(WildlifeJournal.form("yak",restored)),"coat and shorn state retained");
            restored.shear(level,SoundSource.PLAYERS,tool);
            var drops=level.getEntitiesOfClass(ItemEntity.class,yak.getBoundingBox().inflate(3),
                    e->net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getItem().getItem()).getPath().equals("brown_wool"));
            helper.assertTrue(drops.size()==1,"one fleece stack across reload, got "+drops.size());
            seen.add(drops.getFirst().getItem().getCount());
            drops.getFirst().discard();
        }
        helper.assertTrue(seen.equals(java.util.Set.of(1,2,3)),"fleece stack sizes in 48 shearings "+seen);
        helper.succeed();
    }

    @GameTest
    public void yakDeathDropsRespectConfiguredRanges(GameTestHelper helper) {
        var level=helper.getLevel();
        var meat=new HashSet<Integer>();
        var hide=new HashSet<Integer>();
        for(int i=0;i<48;i++) {
            var yak=YakContent.TYPE.create(level,EntitySpawnReason.COMMAND);
            yak.snapTo(center(helper));
            helper.assertTrue(level.addFreshEntity(yak),"yak added");
            yak.hurtServer(level,level.damageSources().genericKill(),1000);
            int beef=0,leather=0;
            for(var drop:level.getEntitiesOfClass(ItemEntity.class,yak.getBoundingBox().inflate(2))) {
                if(drop.getItem().is(Items.BEEF)) beef+=drop.getItem().getCount();
                if(drop.getItem().is(Items.LEATHER)) leather+=drop.getItem().getCount();
                drop.discard();
            }
            meat.add(beef);
            hide.add(leather);
            yak.discard();
        }
        helper.assertTrue(meat.equals(java.util.Set.of(1,2,3))&&hide.equals(java.util.Set.of(0,1,2)),
                "drops among 48 yaks, beef "+meat+" leather "+hide);
        helper.succeed();
    }

    @GameTest
    public void squirrelCoatsSurviveBoatSaveAndRelease(GameTestHelper helper) {
        var level=helper.getLevel();
        var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("realistic_worldgen","squirrel")).orElseThrow();
        var forms=new HashSet<String>();
        var approved=WildlifeMorphs.forms().get("squirrel");
        for(int roll:new int[]{0,1,72,99}) {
            var pet=type.create(level,EntitySpawnReason.COMMAND);
            pet.setUUID(new UUID(0x80000000L,Long.MIN_VALUE+roll));
            var expected=WildlifeJournal.form("squirrel",pet);
            String slot=switch(roll) {case 0 -> "shiny"; case 72 -> "warm"; case 99 -> "pale"; default -> "base";};
            helper.assertTrue(expected.equals(approved.contains(slot)?slot:"base"),"stored squirrel slot "+slot);
            forms.add(expected);
            var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
            boat.snapTo(center(helper));
            pet.snapTo(boat.position());
            helper.assertTrue(pet.startRiding(boat),"squirrel boarded");
            boat.snapTo(boat.position().add(1,0,0));
            boat.positionRider(pet);
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            helper.assertTrue(boat.save(out),"boat serialized");
            var copy=net.minecraft.world.entity.EntityType.loadEntityRecursive(
                    TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()),level,
                    EntitySpawnReason.LOAD,entity->entity);
            helper.assertTrue(copy!=null&&copy.getPassengers().size()==1,"one restored passenger");
            var rider=copy.getFirstPassenger();
            rider.stopRiding();
            helper.assertTrue(rider.getUUID().equals(pet.getUUID())&&WildlifeJournal.form("squirrel",rider).equals(expected),
                    "squirrel coat retained "+expected);
        }
        helper.assertTrue(forms.equals(new HashSet<>(approved)),"all registered squirrel coats "+forms);
        helper.succeed();
    }

    @GameTest
    public void rareAndCommonLandFormsRemainEligibleAfterReload(GameTestHelper helper) {
        var level=helper.getLevel();
        var registry=level.getServer().getAdvancements();
        var rare=registry.get(net.minecraft.resources.Identifier.fromNamespaceAndPath("realistic_worldgen","wildlife/rare_sightings_v2")).value().criteria();
        var common=registry.get(net.minecraft.resources.Identifier.fromNamespaceAndPath("realistic_worldgen","wildlife/field_guide_v2")).value().criteria();
        for(var path:rare.keySet()) {
            for(int roll:new int[]{0,10}) {
                var animal=WildlifeJournalGameTests.specimen(helper,path,new UUID(97473,5000+roll));
                var type=animal.getType();
                animal.snapTo(center(helper));
                ShinyCharm.onSpawn(level,animal);
                String before=WildlifeJournal.form(path,animal);
                // Stock-only sprites and temporary flocks are registered with noSave().
                // Test both looks on a live entity, and require a real save/reload for
                // every type Minecraft serializes, including all vanilla entries.
                var restored=type.canSerialize()?reload(helper,animal):animal;
                helper.assertTrue(path.equals(WildlifeMorphs.species(restored))&&WildlifeJournal.observable(restored)
                        &&before.equals(WildlifeJournal.form(path,restored))
                        &&RareCoat.present(restored)==(roll==0)
                        &&(roll==0?before.equals("shiny"):common.containsKey(path+"."+before)),
                        "observable registered coat "+path+" "+before);
            }
        }
        helper.succeed();
    }

    private static byte savedTraderCoat(GameTestHelper h, Entity resident) {
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, h.getLevel().registryAccess());
        h.assertTrue(resident.save(out), "serialize trader");
        return out.buildResult().getCompoundOrEmpty(net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY)
                .getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
    }

    @GameTest
    public void brownTraderLlamasKeepTheirOwnMarkThroughGrowthAndGear(GameTestHelper h) {
        var level = h.getLevel();
        var trader = EntityTypes.TRADER_LLAMA.create(level, EntitySpawnReason.EVENT);
        var mate = EntityTypes.TRADER_LLAMA.create(level, EntitySpawnReason.EVENT);
        for (var adult : java.util.List.of(trader, mate)) {
            adult.snapTo(center(h), 0, 0);
            adult.finalizeSpawn(level, level.getCurrentDifficultyAt(adult.blockPosition()), EntitySpawnReason.EVENT, null);
            h.assertFalse(adult.isBaby(), "merchant companion must arrive grown");
            // Fix only the vanilla host after event finalization. Admission still owns the roll.
            adult.setComponent(DataComponents.LLAMA_VARIANT, Llama.Variant.BROWN);
        }
        var species = "minecraft_trader_llama";
        trader.setUUID(new UUID(0x4c4c414d41L, 1));
        h.assertTrue(level.addFreshEntity(trader), "admit event adult");
        try {
            h.assertTrue(WildlifeJournal.form(species, trader).equals("real_a")
                    && !WildlifeMorphs.eligible(trader), "ordinary marked trader");
            for (int old = -1; old <= 10; old++) {
                var resident = reload(h, withOldCoat(h, trader, old));
                resident.setUUID(new UUID(0x4c4c414d41L, 21));
                ShinyCharm.onSpawn(level, resident);
                h.assertTrue(WildlifeJournal.form(species, resident).equals(old == 5 ? "real_a" : "brown")
                        && (WildlifeMorphs.skinPalette(resident) != null) == (old == 5)
                        && savedTraderCoat(h, resident) == old, "unchanged resident " + old);
            }
            boolean spots = WildlifeMorphs.forms().get(species).contains("real_b");
            String second = spots ? "real_b" : "brown";
            mate.setUUID(new UUID(0x4c4c414d41L, 47));
            h.assertTrue(level.addFreshEntity(mate), "admit second event adult");
            h.assertTrue(!mate.isTamed() && WildlifeJournal.form(species, mate).equals(second)
                    && savedTraderCoat(h, mate) == (spots ? 11 : 4), "merchant gear, before taming");
            trader.setTamed(true);
            mate.setTamed(true);
            mate.setChest(true);
            mate.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.CARPET.red()));
            var equipped = (TraderLlama) reload(h, mate);
            h.assertTrue(equipped.isTamed() && equipped.hasChest()
                    && equipped.getItemBySlot(EquipmentSlot.BODY).is(Items.CARPET.red())
                    && WildlifeJournal.form(species, equipped).equals(second), "gear does not replace second draw");
            equipped.setComponent(DataComponents.LLAMA_VARIANT, Llama.Variant.GRAY);
            h.assertTrue(WildlifeJournal.form(species, equipped).equals("gray")
                    && WildlifeMorphs.skinPalette(equipped) == null, "second slot also needs brown");
            for (int low : new int[]{21, 15, 2}) {
                var child = trader.getBreedOffspring(level, mate);
                h.assertTrue(child instanceof TraderLlama && child.isPersistenceRequired(), "persistent trader offspring");
                child.setAge(-24000);
                child.snapTo(center(h), 0, 0);
                child.setUUID(new UUID(0x4c4c414d41L, low));
                h.assertTrue(level.addFreshEntity(child), "admit child");
                try {
                    var expected = low == 21 ? "real_a" : low == 15 ? second : "brown";
                    h.assertTrue(child.isBaby() && WildlifeJournal.form(species, child).equals(expected)
                            && (WildlifeMorphs.skinPalette(child) != null) == !expected.equals("brown"), "independent child draw");
                    var adult = (TraderLlama) reload(h, child);
                    adult.setAge(0);
                    h.assertTrue(WildlifeJournal.form(species, adult).equals(expected)
                            && (WildlifeMorphs.skinPalette(adult) != null) == !expected.equals("brown"), "no growth roll");
                } finally {
                    child.discard();
                }
            }
            trader.setCustomName(net.minecraft.network.chat.Component.literal("Brown"));
            trader.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.CARPET.red()));
            var loaded = (TraderLlama) reload(h, trader);
            h.assertTrue(loaded.isTamed() && loaded.getName().getString().equals("Brown")
                    && loaded.getItemBySlot(EquipmentSlot.BODY).is(Items.CARPET.red())
                    && loaded.getVariant() == Llama.Variant.BROWN
                    && WildlifeJournal.form(species, loaded).equals("real_a")
                    && WildlifeMorphs.skinPalette(loaded).design().equals(species + ".real_a"), "saved coat and gear");
            loaded.setComponent(DataComponents.LLAMA_VARIANT, Llama.Variant.GRAY);
            h.assertTrue(WildlifeJournal.form(species, loaded).equals("gray")
                    && WildlifeMorphs.skinPalette(loaded) == null, "never mark a different native host");
        } finally {
            mate.discard();
            trader.discard();
        }
        h.succeed();
    }

    @GameTest
    public void muleBlanketIsVisibleFromBirthAndPersistsWithEquipment(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(center(h));
        for (int low : new int[]{36, 10}) {
            var id = new UUID(0x6d756c65L, low);
            boolean spotted = low == 36;
            // Fix only the UUID before vanilla sets age and inserts its actual offspring.
            var horse = new Horse(EntityTypes.HORSE, level) {
                @Override public AgeableMob getBreedOffspring(ServerLevel world, AgeableMob mate) {
                    var child = super.getBreedOffspring(world, mate);
                    h.assertTrue(child instanceof Mule, "horse and donkey produce a mule");
                    child.setUUID(id);
                    return child;
                }
            };
            var donkey = EntityTypes.DONKEY.create(level, EntitySpawnReason.COMMAND);
            for (var parent : java.util.List.of(horse, donkey)) {
                parent.snapTo(center(h), 0, 0);
                parent.setTamed(true);
                parent.setHealth(parent.getMaxHealth());
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_CARROT));
                parent.mobInteract(player, InteractionHand.MAIN_HAND);
                h.assertTrue(parent.isInLove() && player.getMainHandItem().isEmpty(), "golden carrot accepted");
            }
            h.assertTrue(horse.canMate(donkey) && donkey.canMate(horse), "compatible parents");
            horse.spawnChildFromBreeding(level, donkey);
            var child = (Mule) level.getEntity(id);
            h.assertTrue(child != null && child.isBaby(), "vanilla inserted a foal");
            try {
                h.assertTrue(WildlifeJournal.observable(child), "visible foal can be recorded");
                checkMule(h, child, spotted);
                var grown = (Mule) reload(h, child);
                grown.setTamed(true);
                h.assertTrue(grown.isBaby() && !grown.canUseSlot(EquipmentSlot.SADDLE), "saved foal");
                checkMule(h, grown, spotted);
                grown.setAge(0);
                checkMule(h, grown, spotted);
                h.assertTrue(grown.canUseSlot(EquipmentSlot.SADDLE), "tame adult accepts saddle");
                grown.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CHEST));
                grown.mobInteract(player, InteractionHand.MAIN_HAND);
                h.assertTrue(grown.hasChest() && player.getMainHandItem().isEmpty(), "chest equipped");
                h.assertTrue(grown.getSlot(500).set(new ItemStack(Items.APPLE, 2)), "first storage slot");
                var loaded = (Mule) reload(h, grown);
                var moved = EntityTypes.MULE.create(level, EntitySpawnReason.DIMENSION_TRAVEL);
                moved.restoreFrom(loaded);
                for (var adult : java.util.List.of(grown, loaded, moved)) {
                    h.assertTrue(id.equals(adult.getUUID()) && !adult.isBaby() && adult.isTamed()
                            && adult.hasChest() && adult.getItemBySlot(EquipmentSlot.SADDLE).is(Items.SADDLE)
                            && adult.getSlot(500).get().is(Items.APPLE) && adult.getSlot(500).get().getCount() == 2,
                            "adult identity, saddle and chest contents");
                    checkMule(h, adult, spotted);
                }
                if (spotted) {
                    for (int old = -1; old <= 3; old++) {
                        checkMule(h, (Mule) reload(h, withOldCoat(h, child, old)), false);
                    }
                    // A stored native decision wins even with a UUID that would now draw A.
                    var nativeMule = (Mule) withOldCoat(h, grown, 4);
                    ShinyCharm.onSpawn(level, nativeMule);
                    checkMule(h, nativeMule, false);
                }
            } finally {
                child.discard();
            }
        }
        h.succeed();
    }

    private static void checkMule(GameTestHelper h, Mule mule, boolean spotted) {
        var palette = WildlifeMorphs.skinPalette(mule);
        h.assertTrue(WildlifeMorphs.canRoll(mule) && !WildlifeMorphs.eligible(mule)
                && !RareCoat.present(mule) && ShinyCharm.coat(mule) == (spotted ? 1 : 0)
                && (spotted ? "real_a" : "base").equals(WildlifeJournal.form("minecraft_mule", mule))
                && (spotted ? palette != null && "minecraft_mule.real_a".equals(palette.design()) : palette == null),
                "mule journal and visible coat agree, baby=" + mule.isBaby() + " spotted=" + spotted);
    }

    private static void checkSaigaSeasons(GameTestHelper h, Saiga animal, int stored) {
        for (var season : new SaigaCoat[]{SaigaCoat.WINTER, SaigaCoat.SUMMER, SaigaCoat.WINTER}) {
            animal.setCoat(season);
            h.assertTrue(animal.coat() == season, "saiga wears the native seasonal coat");
            checkFieldMark(h, "saiga", animal, stored, stored == 9 && !animal.isBaby() && season == SaigaCoat.SUMMER);
        }
    }

    @GameTest
    public void saigaKeepTheirOwnSummerStripeThroughGrowthAndReload(GameTestHelper h) {
        var level = h.getLevel();
        var type = SaigaContent.SAIGA;
        for (boolean hit : new boolean[]{false, true}) {
            var adult = type.create(level, EntitySpawnReason.NATURAL);
            adult.snapTo(center(h));
            adult.addTag(org.realisticworldgen.fabric.mob.LandStock.TAG);
            adult.finalizeSpawn(level, level.getCurrentDifficultyAt(adult.blockPosition()), EntitySpawnReason.NATURAL, null);
            adult.setUUID(new UUID(0x53414947, hit ? 1000 : 0));
            adult.setAge(0);
            adult.setCoat(SaigaCoat.WINTER);
            h.assertTrue(level.addFreshEntity(adult), "admit winter saiga");
            try {
                h.assertFalse(adult.claimFreshCoat(), "winter admission consumed the draw");
                checkSaigaSeasons(h, adult, hit ? 8 : 9);
                for (int raw : new int[]{-1, 0, 1, 2, 3, 4, 5, 6, 7, 10, 11, 12, 13, 14}) {
                    var old = (Saiga) withOldCoat(h, adult, raw);
                    ShinyCharm.onSpawn(level, old);
                    checkSaigaSeasons(h, old, raw);
                }
                // Both parent and lamb have a zero rare residue, with opposite ordinary draws.
                var lamb = (Saiga) adult.getBreedOffspring(level, type.create(level, EntitySpawnReason.NATURAL));
                lamb.snapTo(adult.position());
                lamb.setAge(-24000);
                lamb.setCoat(SaigaCoat.WINTER);
                lamb.setUUID(new UUID(0x53414947, hit ? 30000 : 2000));
                int stored = hit ? 9 : 8;
                h.assertTrue(org.realisticworldgen.fabric.mob.LandStock.stocked(lamb)
                        && ShinyCharm.freshFieldChoice(lamb.getUUID()) == stored, "independent stocked lamb");
                var resident = (Saiga) withOldCoat(h, lamb, -1);
                ShinyCharm.onSpawn(level, resident);
                resident.setAge(0);
                ShinyCharm.onSpawn(level, resident);
                checkSaigaSeasons(h, resident, -1);
                h.assertTrue(level.addFreshEntity(lamb), "admit winter lamb");
                try {
                    checkSaigaSeasons(h, lamb, stored);
                    var grown = (Saiga) reload(h, lamb);
                    h.assertTrue(grown.isBaby() && grown.male() == lamb.male(), "lamb retains age and sex");
                    grown.setUUID(new UUID(0x53414947, hit ? 3000 : 46000));
                    ShinyCharm.onSpawn(level, grown);
                    checkSaigaSeasons(h, grown, stored);
                    grown.setAge(0);
                    checkSaigaSeasons(h, grown, stored);
                    var saved = (Saiga) reload(h, grown);
                    h.assertTrue(!saved.isBaby() && saved.male() == lamb.male(), "adult retains sex after growth");
                    checkSaigaSeasons(h, saved, stored);
                } finally { lamb.discard(); }
            } finally { adult.discard(); }
        }
        h.succeed();
    }

    private static void checkPtarmiganSeasons(GameTestHelper h, Ptarmigan bird, int stored) {
        for (var season : new Coat[]{Coat.WINTER, Coat.MOULT, Coat.SUMMER, Coat.WINTER}) {
            bird.wearCoat(season);
            boolean marked = stored == 9 && !bird.isBaby() && season == Coat.SUMMER;
            var skin = WildlifeMorphs.skinPalette(bird);
            h.assertTrue(bird.coat() == season && !WildlifeMorphs.eligible(bird) && !RareCoat.present(bird)
                    && (marked ? "field_a" : "base").equals(WildlifeJournal.form("ptarmigan", bird))
                    && (marked ? skin != null && "ptarmigan.field_a".equals(skin.design()) : skin == null),
                    "ptarmigan appearance " + stored + " " + season + " at age " + bird.getAge());
        }
        h.assertTrue(savedFieldCoat(h, bird) == stored, "season changes preserve ptarmigan slot " + stored);
    }

    @GameTest
    public void ptarmiganKeepTheirOwnSummerMarkingThroughGrowthAndMoult(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var parent = PerchersContent.PTARMIGAN.create(level, EntitySpawnReason.NATURAL);
            parent.snapTo(center(h));
            parent.setUUID(new UUID(0x50544152, hit ? 0 : 12000));
            parent.wearCoat(Coat.WINTER);
            h.assertTrue(level.addFreshEntity(parent), "admit winter ptarmigan");
            try {
                checkPtarmiganSeasons(h, parent, hit ? 8 : 9);
                for (int raw = -1; raw <= 7; raw++) {
                    var old = (Ptarmigan) withOldCoat(h, parent, raw);
                    old.wearCoat(Coat.SUMMER);
                    ShinyCharm.onSpawn(level, old);
                    checkPtarmiganSeasons(h, old, raw);
                }
                var chick = (Ptarmigan) parent.chick();
                chick.snapTo(center(h));
                chick.setAge(-24000);
                chick.wearCoat(Coat.MOULT);
                chick.setUUID(new UUID(0x50544152, hit ? 26000 : 1000));
                int stored = hit ? 9 : 8;
                h.assertTrue(ShinyCharm.roll(chick.getUUID(), false) == 0
                        && ShinyCharm.freshFieldChoice(chick.getUUID()) == stored, "independent chick draw");
                h.assertTrue(level.addFreshEntity(chick), "admit ptarmigan chick");
                try {
                    checkPtarmiganSeasons(h, chick, stored);
                    var grown = (Ptarmigan) reload(h, chick);
                    h.assertTrue(grown.isBaby(), "winter save retains the chick");
                    grown.setUUID(new UUID(0x50544152, hit ? 2000 : 63000)); // Opposite draw after reload.
                    ShinyCharm.onSpawn(level, grown);
                    checkPtarmiganSeasons(h, grown, stored);
                    grown.setAge(0);
                    checkPtarmiganSeasons(h, grown, stored);
                    checkPtarmiganSeasons(h, (Ptarmigan) reload(h, grown), stored);
                } finally { chick.discard(); }
            } finally { parent.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void onlyFreshAdultNautilusesCanShowShortBands(GameTestHelper h) {
        String species = "minecraft_nautilus";
        var level = h.getLevel();
        var n = EntityTypes.NAUTILUS.create(level, EntitySpawnReason.COMMAND);
        n.snapTo(center(h), 0, 0);
        n.setUUID(new UUID(0x7123, 9));
        h.assertTrue(ShinyCharm.fieldOrdinary(species, n.getUUID()) == 1, "winning draw control");
        n.setBaby(true);
        ShinyCharm.onSpawn(level, n);
        h.assertTrue(ShinyCharm.coat(n) == 0, "birth must not store a hidden adult decision");
        for (var baby : java.util.List.of(reload(h, n), withOldCoat(h, n, 5))) {
            h.assertTrue(!WildlifeMorphs.canRoll(baby) && WildlifeMorphs.skinPalette(baby) == null
                    && "base".equals(WildlifeJournal.form(species, baby)), "no adult shell on a baby");
        }
        n.ageUp(1200, false);
        var grown = reload(h, n);
        h.assertTrue(WildlifeMorphs.canRoll(grown) && ShinyCharm.coat(grown) == 0
                && WildlifeMorphs.skinPalette(grown) == null && "base".equals(WildlifeJournal.form(species, grown)),
                "growth and reload keep the native shell");
        for (int old = -1; old <= 4; old++) {
            var original = withOldCoat(h, grown, old);
            h.assertTrue(WildlifeMorphs.skinPalette(original) == null
                    && "base".equals(WildlifeJournal.form(species, original)), "native or old byte " + old);
        }
        var adult = EntityTypes.NAUTILUS.create(level, EntitySpawnReason.COMMAND);
        adult.snapTo(center(h), 0, 0);
        adult.setUUID(n.getUUID());
        ShinyCharm.onSpawn(level, adult);
        var seen = reload(h, adult);
        h.assertTrue(!WildlifeMorphs.eligible(seen) && ShinyCharm.coat(seen) == 1
                && "real_a".equals(WildlifeJournal.form(species, seen))
                && "minecraft_nautilus.real_a".equals(WildlifeMorphs.skinPalette(seen).design()), "fresh adult shell");
        h.succeed();
    }

    @GameTest
    public void onlyFreshAdultTurtlesRollTheRadiatingShell(GameTestHelper h) {
        var level = h.getLevel();
        String species = "minecraft_turtle";
        var turtle = EntityTypes.TURTLE.create(level, EntitySpawnReason.COMMAND);
        turtle.snapTo(center(h), 0, 0);
        turtle.setUUID(new UUID(0x7123, 9));
        h.assertTrue(ShinyCharm.fieldOrdinary(species, turtle.getUUID()) == 1, "A draw control");
        turtle.setAge(-24000);
        h.assertTrue(!WildlifeMorphs.canRoll(turtle), "hatchling cannot roll");
        ShinyCharm.onSpawn(level, turtle);
        var grown = (net.minecraft.world.entity.animal.turtle.Turtle) reload(h, turtle);
        h.assertTrue(ShinyCharm.coat(grown) == 0 && grown.isBaby(), "no hidden draw on hatch");
        for (var baby : java.util.List.of(grown, withOldCoat(h, turtle, 5))) {
            h.assertTrue(WildlifeMorphs.skinPalette(baby) == null
                    && "base".equals(WildlifeJournal.form(species, baby)), "no hatchling shell credit");
        }
        grown.setAge(0);
        var after = reload(h, grown);
        h.assertTrue(WildlifeMorphs.canRoll(after) && ShinyCharm.coat(after) == 0
                && WildlifeMorphs.skinPalette(after) == null && "base".equals(WildlifeJournal.form(species, after)),
                "growth and reload leave the hatchling native");
        for (int old = -1; old <= 3; old++) {
            var legacy = reload(h, withOldCoat(h, grown, old));
            h.assertTrue(WildlifeMorphs.skinPalette(legacy) == null
                    && "base".equals(WildlifeJournal.form(species, legacy)), "legacy turtle " + old);
        }
        var adult = EntityTypes.TURTLE.create(level, EntitySpawnReason.COMMAND);
        adult.snapTo(center(h), 0, 0);
        adult.setUUID(turtle.getUUID());
        h.assertTrue(!WildlifeMorphs.eligible(adult), "no rare turtle slot");
        ShinyCharm.onSpawn(level, adult);
        var seen = reload(h, adult);
        h.assertTrue(ShinyCharm.coat(seen) == 1 && WildlifeMorphs.skinPalette(seen) != null
                && "real_a".equals(WildlifeJournal.form(species, seen)), "same draw on a fresh adult");
        h.succeed();
    }

    @GameTest
    public void freshFrogMaskKeepsNativeClimateAndNeverImportsOldTints(GameTestHelper h) {
        var level = h.getLevel();
        var registry = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.FROG_VARIANT);
        String species = "minecraft_frog";
        // Three A draws (including a rare-roll zero) and one unused B draw.
        record Case(String climate, int low, boolean mask) {}
        for (var c : java.util.List.of(new Case("temperate", 16000, true), new Case("warm", 1006, false),
                new Case("cold", 1026, false), new Case("temperate", 1031, false))) {
            var climate = registry.getOrThrow(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.FROG_VARIANT,
                    net.minecraft.resources.Identifier.withDefaultNamespace(c.climate())));
            var frog = EntityTypes.FROG.create(level, EntitySpawnReason.COMMAND);
            frog.setComponent(DataComponents.FROG_VARIANT, climate);
            frog.setUUID(new UUID(0xf409, c.low()));
            frog.snapTo(center(h), 0, 0);
            h.assertTrue(WildlifeMorphs.canRoll(frog) == c.climate().equals("temperate"), "host " + c);
            if (c.mask()) {
                for (int old = -1; old <= 3; old++) {
                    var loaded = reload(h, withOldCoat(h, frog, old));
                    h.assertTrue(ShinyCharm.coat(loaded) == 0 && WildlifeMorphs.skinPalette(loaded) == null
                            && "temperate".equals(WildlifeJournal.form(species, loaded)), "old frog " + old);
                }
            } else if (!c.climate().equals("temperate")) {
                var wrongHost = withOldCoat(h, frog, 5);
                h.assertTrue(WildlifeMorphs.skinPalette(wrongHost) == null
                        && c.climate().equals(WildlifeJournal.form(species, wrongHost)), "incompatible A " + c);
            }
            h.assertTrue(level.addFreshEntity(frog), "insert " + c);
            try {
                for (var seen : java.util.List.of(frog, reload(h, frog))) {
                    h.assertTrue(climate.equals(seen.get(DataComponents.FROG_VARIANT))
                            && (c.mask() ? "real_a" : c.climate()).equals(WildlifeJournal.form(species, seen))
                            && (WildlifeMorphs.skinPalette(seen) != null) == c.mask()
                            && !RareCoat.present(seen), "saved frog appearance and froglight climate " + c);
                }
            } finally {
                frog.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void oldMinecraftSavesNeverRollButMobsKeepTheirOriginalCoats(GameTestHelper h) {
        var level=h.getLevel();
        // The four v2 results must be distinct from every r121 Minecraft byte on disk.
        var temperate=level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.COW_VARIANT)
                .getOrThrow(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.COW_VARIANT,
                        net.minecraft.resources.Identifier.withDefaultNamespace("temperate")));
        int[] draws={5020,5010,5150,5000};
        for(int slot=0;slot<draws.length;slot++) {
            var cow=EntityTypes.COW.create(level,EntitySpawnReason.COMMAND);
            cow.setComponent(DataComponents.COW_VARIANT,temperate);
            cow.setUUID(new UUID(97473,draws[slot]));
            ShinyCharm.onSpawn(level,cow);
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            h.assertTrue(cow.save(out),"serialize fresh cow");
            var attachments=out.buildResult().getCompoundOrEmpty(net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY);
            h.assertTrue(attachments.getByteOr(ShinyCharm.COAT_KEY,(byte)-1)==4+slot
                    && ShinyCharm.coat(reload(h,cow))==slot,"encoded and restored field result "+slot);
        }
        // Same winning UUID, first without an attachment and then all four retired r121 values.
        for(int raw=-1;raw<=3;raw++) {
            var fox=EntityTypes.FOX.create(level,EntitySpawnReason.COMMAND);
            fox.setComponent(DataComponents.FOX_VARIANT,net.minecraft.world.entity.animal.fox.Fox.Variant.RED);
            fox.setUUID(new UUID(97473,5000));
            var loaded=withOldCoat(h,fox,raw);
            for(var animal:java.util.List.of(loaded,reload(h,loaded))) {
                h.assertTrue(ShinyCharm.coat(animal)==0 && !RareCoat.present(animal)
                        && WildlifeMorphs.palette(animal)==null && WildlifeJournal.form("minecraft_fox",animal).equals("red"),
                        "native red after loading r121 byte "+raw);
            }
            // A stored r121 beaver promotion beats a losing UUID, and a stored miss beats roll zero.
            var beaver=StreamLife.BEAVER.create(level,EntitySpawnReason.COMMAND);
            beaver.setUUID(new UUID(97473,raw==3?5010:5000));
            var saved=reload(h,withOldCoat(h,beaver,raw));
            boolean rare=raw<0||raw==3;
            h.assertTrue(RareCoat.present(saved)==rare && WildlifeJournal.form("beaver",saved).equals("shiny")==rare
                    && ShinyCharm.coat(saved)==(raw<0?3:raw),"r121 beaver outcome "+raw);
        }
        h.succeed();
    }

    @GameTest
    public void roadrunnersKeepTheirFirstBreastPatternAfterReload(GameTestHelper h) {
        var level = h.getLevel();
        String id = "greater_roadrunner";
        for (boolean hit : new boolean[]{false, true}) {
            var bird = RoadrunnerContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            bird.snapTo(center(h));
            bird.setUUID(new UUID(0x524f4144, hit ? 7000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(bird.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(bird.getUUID()) == stored, "independent ordinary draw");
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, bird, raw);
                ShinyCharm.onSpawn(level, old);
                h.assertTrue(savedFieldCoat(h, old) == raw && "base".equals(WildlifeJournal.form(id, old))
                        && WildlifeMorphs.skinPalette(old) == null && !RareCoat.present(old), "legacy roadrunner " + raw);
            }
            h.assertTrue(level.addFreshEntity(bird), "admit roadrunner");
            try {
                h.assertFalse(bird.claimFreshCoat(), "admission consumed the only draw");
                var copy = reload(h, bird);
                copy.setUUID(new UUID(0x524f4144, hit ? 0 : 7000));
                ShinyCharm.onSpawn(level, copy);
                for (var resident : java.util.List.of(bird, copy)) {
                    var skin = WildlifeMorphs.skinPalette(resident);
                    h.assertTrue(savedFieldCoat(h, resident) == stored && !WildlifeMorphs.eligible(resident)
                            && !RareCoat.present(resident) && (hit ? "field_a" : "base").equals(WildlifeJournal.form(id, resident))
                            && (hit ? skin != null && "greater_roadrunner.field_a".equals(skin.design()) : skin == null),
                            "saved roadrunner slot " + stored);
                }
            } finally { bird.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void retiredLowWordSkinsKeepTheirOrdinarySlotOnUpgrade(GameTestHelper h) {
        for(String species:java.util.List.of("american_pika","capybara","sea_otter","wolverine")) {
            var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                    .getOptional(WildlifeMorphs.speciesId(species)).orElseThrow();
            // Both ordinary hashes are 72. Only the first was rare under the r121 low-word rule.
            for(boolean retired:new boolean[]{true,false}) {
                var animal=type.create(h.getLevel(),EntitySpawnReason.COMMAND);
                var id=UUID.fromString(retired?"12345678-0000-4000-8000-000000001770"
                        :"12345678-0000-4028-8000-0000123451a8");
                animal.setUUID(id);
                var restored=reload(h,withOldCoat(h,animal,-1));
                var expected=retired?"base":"warm";
                h.assertTrue(!RareCoat.present(restored) && WildlifeJournal.form(species,restored).equals(expected)
                        && java.util.Objects.equals(WildlifeMorphs.palette(restored),WildlifeMorphs.palette(species,expected))
                        && ShinyCharm.coat(restored)==(retired?3:1),species+" UUID fallback "+id);
                // Opposite explicit saves always override the fallback, including a retired rare byte.
                var saved=withOldCoat(h,animal,retired?1:3);
                h.assertTrue(WildlifeJournal.form(species,saved).equals(retired?"warm":"base")
                        && !RareCoat.present(saved),species+" saved override "+id);
            }
        }
        h.succeed();
    }

    private static Entity withOldCoat(GameTestHelper h,Entity original,int raw) {
        var level=h.getLevel();
        var output=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        h.assertTrue(original.save(output),"serialize legacy animal");
        var tag=output.buildResult();
        var key=net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY;
        var attachments=tag.getCompoundOrEmpty(key);
        if(raw<0) attachments.remove(ShinyCharm.COAT_KEY);
        else attachments.putByte(ShinyCharm.COAT_KEY,(byte)raw);
        tag.put(key,attachments);
        var restored=original.getType().create(level,EntitySpawnReason.LOAD);
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
        h.assertTrue(restored.getUUID().equals(original.getUUID()),"legacy identity");
        return restored;
    }

    @GameTest
    public void maleoAndKangarooLootCanRollZeroOneOrTwo(GameTestHelper helper) {
        var level=helper.getLevel();
        var feathers=new HashSet<Integer>();
        var hides=new HashSet<Integer>();
        for(int i=0;i<48;i++) for(boolean bird:new boolean[]{true,false}) {
            var mob=bird?MaleoContent.MALEO.create(level,EntitySpawnReason.COMMAND)
                    :KangarooContent.TYPE.create(level,EntitySpawnReason.COMMAND);
            mob.snapTo(center(helper));
            helper.assertTrue(level.addFreshEntity(mob),"animal added");
            mob.hurtServer(level,level.damageSources().genericKill(),1000);
            int count=0;
            for(var drop:level.getEntitiesOfClass(ItemEntity.class,mob.getBoundingBox().inflate(2))) {
                if(drop.getItem().is(bird?Items.FEATHER:Items.LEATHER)) count+=drop.getItem().getCount();
                drop.discard();
            }
            (bird?feathers:hides).add(count);
            mob.discard();
        }
        var range=java.util.Set.of(0,1,2);
        helper.assertTrue(feathers.equals(range)&&hides.equals(range),"maleo feathers "+feathers+" kangaroo leather "+hides);
        helper.succeed();
    }

    private static void fillPack(net.minecraft.world.entity.player.Player player) {
        for(int i=0;i<Inventory.INVENTORY_SIZE;i++) player.getInventory().setItem(i,new ItemStack(Items.STONE,64));
    }

    @GameTest public void oneMusselCannotPayTwoPlayers(GameTestHelper helper) {
        var level=helper.getLevel();
        var a=helper.makeMockPlayer(GameType.SURVIVAL);
        var b=helper.makeMockPlayer(GameType.SURVIVAL);
        a.snapTo(center(helper));
        b.snapTo(center(helper));
        var shell=FreshwaterMusselContent.FRESHWATER_MUSSEL.create(level,EntitySpawnReason.COMMAND);
        shell.snapTo(center(helper));
        helper.assertTrue(level.addFreshEntity(shell),"mussel present");
        shell.skipAttackInteraction(a);
        helper.assertTrue(shell.withdrawn()&&shell.isAlive(),"first hit clamps");
        // Same winning roll on each attempt so a duplicate payout cannot hide behind the odds.
        shell.rng().setSeed(0);
        shell.skipAttackInteraction(a);
        var pearl=FreshwaterMusselContent.FRESHWATER_PEARL;
        helper.assertTrue(!shell.isAlive()&&a.getInventory().countItem(pearl)==1,"second hit opens and pays");
        shell.rng().setSeed(0);
        shell.skipAttackInteraction(b);
        helper.assertTrue(b.getInventory().countItem(pearl)==0,"discarded shell paid another player");
        helper.succeed();
    }

    @GameTest public void musselPaysFullCreativePack(GameTestHelper helper) {
        collectPearl(helper,GameType.CREATIVE);
    }
    @GameTest public void musselPaysFullSurvivalPack(GameTestHelper helper) {
        collectPearl(helper,GameType.SURVIVAL);
    }
    private void collectPearl(GameTestHelper helper,GameType mode) {
        var level=helper.getLevel();
        var player=helper.makeMockServerPlayerInLevel();
        player.setGameMode(mode);
        player.snapTo(center(helper));
        fillPack(player);
        var shell=FreshwaterMusselContent.FRESHWATER_MUSSEL.create(level,EntitySpawnReason.COMMAND);
        shell.snapTo(center(helper));
        helper.assertTrue(level.addFreshEntity(shell),"mussel present");
        shell.withdraw(20);
        shell.rng().setSeed(0);
        shell.skipAttackInteraction(player);
        var pearl=FreshwaterMusselContent.FRESHWATER_PEARL;
        var drops=level.getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(3),e->e.getItem().is(pearl));
        helper.assertTrue(!shell.isAlive()&&drops.size()==1&&drops.getFirst().getItem().getCount()==1,
                "pearls beside player with a full pack="+drops.size());
        helper.succeed();
    }

    @GameTest public void moleCrabPaysFullCreativePack(GameTestHelper helper) {
        collectCrab(helper,GameType.CREATIVE);
    }
    @GameTest public void moleCrabPaysFullSurvivalPack(GameTestHelper helper) {
        collectCrab(helper,GameType.SURVIVAL);
    }
    private void collectCrab(GameTestHelper helper,GameType mode) {
        var level=helper.getLevel();
        var player=helper.makeMockServerPlayerInLevel();
        player.setGameMode(mode);
        player.snapTo(center(helper));
        fillPack(player);
        var crab=MoleCrabContent.MOLE_CRAB.create(level,EntitySpawnReason.COMMAND);
        crab.snapTo(center(helper));
        helper.assertTrue(level.addFreshEntity(crab),"mole crab present");
        helper.assertTrue(player.interactOn(crab,InteractionHand.OFF_HAND,Vec3.ZERO).consumesAction(),"crab picked up");
        var drops=level.getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(3),e->e.getItem().is(MoleCrabContent.MOLE_CRAB_ITEM));
        helper.assertTrue(!crab.isAlive()&&drops.size()==1&&drops.getFirst().getItem().getCount()==1,
                "crabs beside player with a full pack="+drops.size());
        helper.succeed();
    }

    private SugarGlider glider(GameTestHelper helper) {
        var level=helper.getLevel();
        var pet=GliderContent.SUGAR_GLIDER.create(level,EntitySpawnReason.COMMAND);
        pet.snapTo(center(helper));
        helper.assertTrue(level.addFreshEntity(pet),"glider present");
        return pet;
    }

    @GameTest public void vanillaWaterChoicesCanBeReused(GameTestHelper helper) {VanillaWaterChecks.choices(helper);}
    @GameTest public void vanillaWhaleSharksNeedSwimRoom(GameTestHelper helper) {VanillaWaterChecks.shark(helper);}
    @GameTest public void vanillaRiversKeepBottomDwellersOnTheBed(GameTestHelper helper) {VanillaWaterChecks.river(helper);}
    @GameTest public void vanillaOceansRespectBurrows(GameTestHelper helper) {VanillaWaterChecks.burrows(helper);}
    @GameTest public void vanillaOceansSeparateSurfaceAndMidwater(GameTestHelper helper) {VanillaWaterChecks.offshore(helper);}
    @GameTest public void gliderCanRideAndReleaseItsOwner(GameTestHelper helper) {PetTransportChecks.ride(helper);}
    @GameTest public void gliderClimbsAndSavesIndependently(GameTestHelper helper) {PetTransportChecks.reload(helper);}
    @GameTest public void gliderStaysInItsBoatNearOwner(GameTestHelper helper) {PetTransportChecks.boat(helper);}
    @GameTest public void petsLandAcrossOwnerDimensionChanges(GameTestHelper helper) {PetTransportChecks.dimension(helper,false);}
    @GameTest public void petsLandAndRecognizeTheReturningOwner(GameTestHelper helper) {PetTransportChecks.logout(helper,false);}
    @GameTest public void petsLandAndRecognizeARespawnedOwner(GameTestHelper helper) {PetTransportChecks.death(helper,false);}
    @GameTest public void gliderLandsAcrossOwnerDimensionChanges(GameTestHelper helper) {PetTransportChecks.dimension(helper,true);}
    @GameTest public void gliderRecognizesTheReturningOwner(GameTestHelper helper) {PetTransportChecks.logout(helper,true);}
    @GameTest public void gliderRecognizesARespawnedOwner(GameTestHelper helper) {PetTransportChecks.death(helper,true);}
    @GameTest public void gliderDoesNotStackOnOtherPets(GameTestHelper helper) {PetTransportChecks.occupied(helper);}
    @GameTest public void gliderReservesOnlyItsOwnersSide(GameTestHelper helper) {PetTransportChecks.shared(helper);}
    @GameTest(maxTicks=100) public void petsKeepOwnershipThroughPortalTravel(GameTestHelper helper) {PetTransportChecks.transfer(helper);}

    @GameTest public void gliderTamingRespectsAnotherPlayersLead(GameTestHelper helper) {
        var pet=glider(helper);
        var holder=helper.makeMockServerPlayerInLevel();
        holder.setGameMode(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        holder.snapTo(center(helper));
        guest.snapTo(center(helper).add(1,0,0));
        var hand=InteractionHand.MAIN_HAND;
        pet.setLeashedTo(holder,false);
        guest.setItemInHand(hand,new ItemStack(Items.APPLE,6));
        for(int i=0;i<6;i++) guest.interactOn(pet,hand,Vec3.ZERO);
        helper.assertTrue(!pet.isTame()&&pet.trust()==0&&guest.getMainHandItem().getCount()==6&&pet.getLeashHolder()==holder,
                "guest claimed="+pet.isOwnedBy(guest)+" fruit left="+guest.getMainHandItem().getCount());
        holder.interactOn(pet,hand,Vec3.ZERO);
        helper.assertFalse(pet.isLeashed(),"holder released lead");
        holder.setItemInHand(hand,new ItemStack(Items.APPLE,6));
        for(int i=0;i<5;i++) holder.interactOn(pet,hand,Vec3.ZERO);
        helper.assertFalse(pet.isTame(),"five meals still wild");
        holder.interactOn(pet,hand,Vec3.ZERO);
        helper.assertTrue(pet.isTame()&&pet.isOwnedBy(holder)&&holder.getMainHandItem().isEmpty(),"sixth meal tames");
        var restored=(SugarGlider)reload(helper,pet);
        helper.assertTrue(restored.isTame()&&restored.isOwnedBy(holder)&&restored.getOwnerReference().matches(holder),
                "the loaded glider resolves its owner and saved UUID");
        helper.succeed();
    }

    @GameTest public void savedLeadProtectsTheLastGliderOfferingAndPreventsBoarding(GameTestHelper helper) {
        var holder=helper.makeMockServerPlayerInLevel();
        holder.setGameMode(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        holder.snapTo(center(helper));
        guest.snapTo(center(helper).add(1,0,0));
        var wild=glider(helper);
        var hand=InteractionHand.MAIN_HAND;
        holder.setItemInHand(hand,new ItemStack(Items.APPLE,6));
        for(int i=0;i<5;i++) holder.interactOn(wild,hand,Vec3.ZERO);
        wild.setLeashedTo(holder,false);
        var pet=(SugarGlider)reload(helper,wild);
        var pending=pet.getLeashData();
        helper.assertTrue(!pet.isTame()&&pet.trust()==.75F&&pending!=null&&!pet.isLeashed(),"saved before the last meal");
        for(var side:InteractionHand.values()) {
            guest.setItemInHand(side,new ItemStack(Items.LEAD,2));
            helper.assertFalse(guest.interactOn(pet,side,Vec3.ZERO).consumesAction(),"no replacement "+side);
            helper.assertTrue(guest.getItemInHand(side).getCount()==2&&pet.getLeashData()==pending
                    &&!pet.isLeashed(),"keep both leads and the original pending holder");
            guest.setItemInHand(side,ItemStack.EMPTY);
        }
        guest.setItemInHand(hand,new ItemStack(Items.APPLE));
        guest.interactOn(pet,hand,Vec3.ZERO);
        helper.assertTrue(!pet.isTame()&&pet.trust()==.75F&&guest.getMainHandItem().is(Items.APPLE)
                &&pet.getLeashData()==pending,"guest cannot finish taming while the lead is resolving");
        holder.interactOn(pet,hand,Vec3.ZERO);
        helper.assertTrue(pet.isOwnedBy(holder)&&holder.getMainHandItem().isEmpty(),"saved holder can finish taming");
        var ride=pet.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(org.realisticworldgen.fabric.mob.RideShoulderGoal.class::isInstance).findFirst().orElseThrow();
        helper.assertTrue(!ride.canUse()&&!pet.perch(holder)&&!pet.onShoulder()&&pet.getLeashData()==pending,
                "a pending lead still prevents climbing onto the owner");
        pet.setLeashData(null);
        helper.assertTrue(ride.canUse(),"free to ride after release");
        helper.succeed();
    }

    @GameTest public void injuredGliderAcceptsCareFromItsOwnerWhileWaiting(GameTestHelper helper) {
        var pet=glider(helper);
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        guest.snapTo(owner.position());
        pet.tame(owner);
        pet.setHealth(pet.getMaxHealth()-3);
        pet.setOrderedToSit(true);
        pet.setInSittingPose(true);
        var hand=InteractionHand.OFF_HAND;
        guest.setItemInHand(hand,new ItemStack(Items.APPLE,2));
        helper.assertFalse(guest.interactOn(pet,hand,Vec3.ZERO).consumesAction(),"guest cannot feed the pet");
        helper.assertTrue(guest.getOffhandItem().getCount()==2&&pet.getHealth()==pet.getMaxHealth()-3,"guest keeps fruit");
        owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        owner.setItemInHand(hand,new ItemStack(Items.APPLE,2));
        helper.assertFalse(owner.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction(),"yield to food");
        helper.assertTrue(owner.interactOn(pet,hand,Vec3.ZERO).consumesAction()&&owner.getOffhandItem().getCount()==1
                &&pet.getHealth()==pet.getMaxHealth()-1&&pet.isOrderedToSit()&&!pet.isInLove(),"one apple restores one heart");
        var copy=(SugarGlider)reload(helper,pet);
        pet.discard();
        helper.assertTrue(helper.getLevel().addFreshEntity(copy)&&copy.isOwnedBy(owner)&&copy.isOrderedToSit()
                &&copy.getHealth()==copy.getMaxHealth()-1,"health and order survive reload");
        owner.setGameMode(GameType.CREATIVE);
        helper.assertTrue(owner.interactOn(copy,hand,Vec3.ZERO).consumesAction()&&copy.getHealth()==copy.getMaxHealth()
                &&owner.getOffhandItem().getCount()==1&&copy.isOrderedToSit(),"creative keeps fruit and health caps");
        copy.discard();
        helper.succeed();
    }

    @GameTest public void gliderTakesFruitCalmlyAndStillObeys(GameTestHelper helper) {
        helper.setBlock(new BlockPos(3,2,3),Blocks.DIRT);
        var pet=glider(helper);
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        owner.snapTo(center(helper).add(1,0,0));
        owner.setOnGround(true);
        pet.tame(owner);
        pet.setOrderedToSit(true);
        pet.setInSittingPose(true);
        for(int i=0;i<2;i++) {pet.tickCount++;pet.aiStep();}
        helper.assertTrue(pet.onGround(),"glider settled on the dirt before feeding");
        pet.setHealth(pet.getMaxHealth()-3);
        owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.APPLE));
        helper.assertTrue(owner.interactOn(pet,InteractionHand.OFF_HAND,Vec3.ZERO).consumesAction()
                &&owner.getOffhandItem().isEmpty()&&pet.getHealth()==pet.getMaxHealth()-1,"one apple heals once");
        for(int i=0;i<12;i++) {pet.tickCount++;pet.aiStep();}
        helper.assertTrue(pet.doing()==MobBehaviour.Doing.GNAW&&pet.phase()>.3F&&pet.isOrderedToSit()
                &&pet.isInSittingPose()&&!pet.onShoulder(),"stays calm through the proximity check");
        helper.assertTrue(owner.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction()
                &&!pet.isOrderedToSit()&&pet.doing()==MobBehaviour.Doing.IDLE&&pet.phase()==0,
                "an empty hand releases the pet immediately");
        pet.discard();
        helper.succeed();
    }

    @GameTest public void gliderEatsOffhandFruitBeforeStay(GameTestHelper helper) {
        var pet=glider(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        pet.tame(owner);
        owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.APPLE,2));
        if(!owner.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction())
            owner.interactOn(pet,InteractionHand.OFF_HAND,Vec3.ZERO);
        helper.assertTrue(!pet.isOrderedToSit()&&owner.getOffhandItem().getCount()==1,
                "sit="+pet.isOrderedToSit()+" fruit left="+owner.getOffhandItem().getCount());
        owner.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        owner.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(pet.isOrderedToSit(),"empty main hand still orders stay");
        owner.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertFalse(pet.isOrderedToSit(),"second command releases stay");
        helper.succeed();
    }

    @GameTest public void emptyOffhandCannotToggleGliderStay(GameTestHelper helper) {
        var pet=glider(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        pet.tame(owner);
        owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.STICK));
        if(!owner.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction())
            owner.interactOn(pet,InteractionHand.OFF_HAND,Vec3.ZERO);
        helper.assertFalse(pet.isOrderedToSit(),"empty offhand overrode main hand");
        helper.succeed();
    }

    @GameTest public void ownerUsesOffhandLeadOnGlider(GameTestHelper helper) {ownerOffhand(helper,false,false);}
    @GameTest public void ownerUsesOffhandNameTagOnGlider(GameTestHelper helper) {ownerOffhand(helper,false,true);}
    @GameTest public void ownerUsesOffhandLeadOnPackedYak(GameTestHelper helper) {ownerOffhand(helper,true,false);}
    @GameTest public void ownerUsesOffhandNameTagOnPackedYak(GameTestHelper helper) {ownerOffhand(helper,true,true);}

    private void ownerOffhand(GameTestHelper helper,boolean packed,boolean name) {
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        net.minecraft.world.entity.Mob pet;
        if(packed) pet=packedYak(helper,owner);
        else {
            var glider=glider(helper);
            glider.tame(owner);
            pet=glider;
        }
        var item=new ItemStack(name?Items.NAME_TAG:Items.LEAD,2);
        if(name) item.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Juniper"));
        owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        owner.setItemInHand(InteractionHand.OFF_HAND,item);
        var menu=owner.containerMenu;
        boolean blocked=owner.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction();
        if(!blocked) owner.interactOn(pet,InteractionHand.OFF_HAND,Vec3.ZERO);
        boolean worked=name?pet.hasCustomName()&&pet.getCustomName().getString().equals("Juniper"):pet.getLeashHolder()==owner;
        helper.assertTrue(worked&&item.getCount()==1&&menu==owner.containerMenu&&!(pet instanceof SugarGlider g&&g.isOrderedToSit()),
                "main blocked="+blocked+" offhand worked="+worked+" remaining="+item.getCount());
        helper.succeed();
    }

    @GameTest public void guestCannotLeadAwayATameGlider(GameTestHelper helper) {
        gliderLead(helper,false);
    }
    @GameTest public void guestCannotCutTheGliderOwnersLead(GameTestHelper helper) {
        gliderLead(helper,true);
    }
    private void gliderLead(GameTestHelper helper,boolean cut) {
        var pet=glider(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        guest.snapTo(center(helper).add(1,0,0));
        pet.tame(owner);
        var hand=InteractionHand.MAIN_HAND;
        var tool=cut?Items.SHEARS:Items.LEAD;
        if(cut) pet.setLeashedTo(owner,false);
        guest.setItemInHand(hand,new ItemStack(tool));
        guest.interactOn(pet,hand,Vec3.ZERO);
        helper.assertTrue(pet.getLeashHolder()==(cut?owner:null)&&guest.getMainHandItem().is(tool)
                &&guest.getMainHandItem().getDamageValue()==0,
                "guest changed pet's lead, held by guest="+(pet.getLeashHolder()==guest)+" tool="+guest.getMainHandItem());
        owner.setItemInHand(hand,new ItemStack(tool));
        owner.interactOn(pet,hand,Vec3.ZERO);
        helper.assertTrue(pet.getLeashHolder()==(cut?null:owner),"owner can still manage the lead");
        helper.succeed();
    }

    @GameTest public void guestCannotSpendFruitOnAnotherPlayersGlider(GameTestHelper helper) {
        var pet=glider(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        guest.snapTo(center(helper));
        pet.tame(owner);
        var trust=pet.trust();
        guest.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.APPLE,2));
        guest.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(pet.isOwnedBy(owner)&&pet.trust()==trust&&guest.getMainHandItem().getCount()==2,
                "guest fruit left="+guest.getMainHandItem().getCount()+" trust="+pet.trust());
        helper.succeed();
    }

    @GameTest public void gliderReturnsLastHoneyBottle(GameTestHelper helper) {
        gliderHoney(helper,InteractionHand.OFF_HAND,1,GameType.SURVIVAL);
    }
    @GameTest public void gliderReturnsStackedHoneyBottle(GameTestHelper helper) {
        gliderHoney(helper,InteractionHand.MAIN_HAND,2,GameType.SURVIVAL);
    }
    @GameTest public void gliderCreativeHoneyKeepsBottle(GameTestHelper helper) {
        gliderHoney(helper,InteractionHand.MAIN_HAND,2,GameType.CREATIVE);
    }
    private void gliderHoney(GameTestHelper helper,InteractionHand hand,int count,GameType mode) {
        var pet=glider(helper);
        var player=helper.makeMockServerPlayerInLevel();
        player.setGameMode(mode);
        player.snapTo(center(helper));
        fillPack(player);
        player.setItemInHand(hand,new ItemStack(Items.HONEY_BOTTLE,count));
        player.interactOn(pet,hand,Vec3.ZERO);
        int honey=player.getInventory().countItem(Items.HONEY_BOTTLE);
        int glass=player.getInventory().countItem(Items.GLASS_BOTTLE);
        int dropped=helper.getLevel().getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(3)).stream()
                .map(ItemEntity::getItem).filter(s->s.is(Items.GLASS_BOTTLE)).mapToInt(ItemStack::getCount).sum();
        int used=player.hasInfiniteMaterials()?0:1;
        helper.assertTrue(pet.trust()>0&&honey==count-used&&glass+dropped==used
                &&(count!=1||player.getItemInHand(hand).is(Items.GLASS_BOTTLE)),
                "honey="+honey+" glass="+glass+" dropped="+dropped);
        helper.succeed();
    }

    @GameTest public void wormFullCreativePack(GameTestHelper helper) { collectWorm(helper,GameType.CREATIVE); }
    @GameTest public void wormFullSurvivalPack(GameTestHelper helper) { collectWorm(helper,GameType.SURVIVAL); }

    private void collectWorm(GameTestHelper helper,GameType mode) {
        var level=helper.getLevel();
        var player=helper.makeMockServerPlayerInLevel();
        player.setGameMode(mode);
        player.snapTo(center(helper));
        fillPack(player);
        var worm=SmallFaunaContent.EARTHWORM.create(level,EntitySpawnReason.COMMAND);
        worm.snapTo(center(helper));
        helper.assertTrue(level.addFreshEntity(worm),"worm present");
        var hand=InteractionHand.OFF_HAND;
        helper.assertTrue(player.interactOn(worm,hand,Vec3.ZERO).consumesAction(),"worm picked up");
        helper.assertFalse(worm.interact(player,hand,Vec3.ZERO).consumesAction(),"pickup cannot repeat");
        var drops=level.getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(3),
                e->e.getItem().is(SmallFaunaContent.EARTHWORM_ITEM));
        helper.assertTrue(!worm.isAlive()&&drops.size()==1&&drops.getFirst().getItem().getCount()==1,
                "one worm delivered with a full pack, drops="+drops.size());
        helper.succeed();
    }

    @GameTest public void olmStackFullInventory(GameTestHelper helper) {
        collectMucus(helper,InteractionHand.MAIN_HAND,2,true,GameType.SURVIVAL);
    }
    @GameTest public void olmSingleBottleOffhand(GameTestHelper helper) {
        collectMucus(helper,InteractionHand.OFF_HAND,1,true,GameType.SURVIVAL);
    }
    @GameTest public void olmStackFreeSlot(GameTestHelper helper) {
        collectMucus(helper,InteractionHand.MAIN_HAND,2,false,GameType.SURVIVAL);
    }
    @GameTest public void olmCreativeFullInventory(GameTestHelper helper) {
        collectMucus(helper,InteractionHand.MAIN_HAND,2,true,GameType.CREATIVE);
    }

    private void collectMucus(GameTestHelper helper,InteractionHand hand,int count,boolean full,GameType mode) {
        var level=helper.getLevel();
        var player=helper.makeMockServerPlayerInLevel();
        player.setGameMode(mode);
        player.snapTo(center(helper));
        var inv=player.getInventory();
        if(full) fillPack(player);
        player.setItemInHand(hand,new ItemStack(Items.GLASS_BOTTLE,count));
        var olm=CaveWaterLife.CAVE_OLM.create(level,EntitySpawnReason.COMMAND);
        olm.snapTo(center(helper).add(0,0,1));
        helper.assertTrue(level.addFreshEntity(olm),"olm present");
        helper.assertTrue(player.interactOn(olm,hand,Vec3.ZERO).consumesAction(),"first collection succeeds");
        var other=helper.makeMockPlayer(GameType.SURVIVAL);
        other.snapTo(center(helper));
        other.setItemInHand(hand,new ItemStack(Items.GLASS_BOTTLE));
        var restored=reload(helper,olm);
        for(var target:new Entity[]{olm,restored}) {
            helper.assertTrue(!other.interactOn(target,hand,Vec3.ZERO).consumesAction()
                    &&other.getItemInHand(hand).is(Items.GLASS_BOTTLE),"cooldown protects the second player's bottle");
        }
        var mucus=CaveWaterLife.BOTTLE_OF_OLM_MUCUS;
        int empty=inv.countItem(Items.GLASS_BOTTLE),given=inv.countItem(mucus);
        int dropped=level.getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(3)).stream()
                .map(ItemEntity::getItem).filter(s->s.is(mucus)).mapToInt(ItemStack::getCount).sum();
        int expected=count-(player.hasInfiniteMaterials()?0:1);
        helper.assertTrue(empty==expected&&given+dropped==1&&(!full||expected==0||dropped==1)
                &&(expected!=0||player.getItemInHand(hand).is(mucus)),
                "empty bottles="+empty+" expected="+expected+" given="+given+" dropped="+dropped);
        helper.succeed();
    }

    @GameTest public void savedLeadsProtectBothEndsOfAManedWolfPounce(GameTestHelper helper) {
        var level=helper.getLevel();
        var wolf=ManedWolfContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var mouse=GrassMouseContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var at=center(helper);
        wolf.snapTo(at);
        mouse.snapTo(at.add((wolf.getBlockX()&15)<8?1.25:-1.25,0,0));
        var pounce=wolf.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(g->g.getClass().getEnclosingClass()==ManedWolf.class).findFirst().orElseThrow();
        var saved=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        saved.child("leash").store("UUID",net.minecraft.core.UUIDUtil.CODEC,UUID.randomUUID());
        try {
            helper.assertTrue(level.addFreshEntity(wolf)&&level.addFreshEntity(mouse),"wolf and mouse present");
            wolf.setOnGround(true);
            mouse.setOnGround(true);
            wolf.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved.buildResult()));
            helper.assertTrue(wolf.mayBeLeashed()&&!wolf.isLeashed()&&!pounce.canUse(),"pending lead restrains the wolf");
            wolf.setLeashData(null);
            helper.assertTrue(pounce.canUse(),"unrestrained pair can hunt");
            pounce.start();
            for(int i=0;i<34;i++)pounce.tick();
            helper.assertTrue(wolf.work()==ManedWolf.Work.LEAP,"wolf has launched");
            mouse.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved.buildResult()));
            var lead=mouse.getLeashData();
            helper.assertTrue(lead!=null&&!mouse.isLeashed()&&!mouse.exposed(),"pending lead protects the mouse");
            wolf.setOnGround(true);
            for(int i=0;i<3;i++)pounce.tick();
            helper.assertTrue(mouse.getHealth()==mouse.getMaxHealth()&&mouse.getLeashData()==lead,
                    "landing leaves mouse and saved lead intact");
        } finally {
            pounce.stop();
            mouse.discard();
            wolf.discard();
        }
        helper.succeed();
    }

    @GameTest public void guestCannotCageAnotherPlayersLeashedCanary(GameTestHelper helper) {
        var level=helper.getLevel();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        guest.snapTo(center(helper));
        var bird=CanaryContent.CANARY.create(level,EntitySpawnReason.COMMAND);
        bird.snapTo(center(helper).add(1,0,0));
        helper.assertTrue(level.addFreshEntity(bird),"bird present");
        var hand=InteractionHand.MAIN_HAND;
        var saved=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        saved.child("leash").store("UUID",net.minecraft.core.UUIDUtil.CODEC,owner.getUUID());
        bird.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved.buildResult()));
        var pending=bird.getLeashData();
        helper.assertTrue(pending!=null&&!bird.isLeashed(),"lead loaded before its holder");
        guest.setItemInHand(hand,new ItemStack(CanaryContent.CANARY_CAGE));
        guest.interactOn(bird,hand,Vec3.ZERO);
        helper.assertTrue(bird.isAlive()&&bird.getLeashData()==pending&&guest.getMainHandItem().is(CanaryContent.CANARY_CAGE),
                "a guest cannot take the bird during lead restoration");
        helper.assertFalse(org.realisticworldgen.fabric.mob.WildPrey.ok(bird),"pending lead protects prey");
        bird.setLeashData(null);
        helper.assertTrue(org.realisticworldgen.fabric.mob.WildPrey.ok(bird),"no protection after the lead clears");
        owner.setItemInHand(hand,new ItemStack(Items.LEAD));
        owner.interactOn(bird,hand,Vec3.ZERO);
        helper.assertTrue(bird.getLeashHolder()==owner,"vanilla lead attached");
        guest.setItemInHand(hand,new ItemStack(CanaryContent.CANARY_CAGE));
        guest.interactOn(bird,hand,Vec3.ZERO);
        helper.assertTrue(bird.isAlive()&&bird.getLeashHolder()==owner&&guest.getMainHandItem().is(CanaryContent.CANARY_CAGE),
                "bird alive="+bird.isAlive()+" guest hand="+guest.getMainHandItem());
        owner.setItemInHand(hand,new ItemStack(CanaryContent.CANARY_CAGE));
        owner.interactOn(bird,hand,Vec3.ZERO);
        helper.assertTrue(bird.isAlive()&&!bird.isLeashed(),"holder removes lead");
        owner.interactOn(bird,hand,Vec3.ZERO);
        helper.assertTrue(!bird.isAlive()&&owner.getMainHandItem().is(CanaryContent.CAGED_CANARY),"holder can capture");
        helper.succeed();
    }

    @GameTest public void fencedCanaryReturnsOnlyItsOwnLead(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        var pos=center(helper);
        player.snapTo(pos.add(-1,0,0));
        var post=BlockPos.containing(pos).north();
        level.setBlockAndUpdate(post,Blocks.OAK_FENCE.defaultBlockState());
        var bird=CanaryContent.CANARY.create(level,EntitySpawnReason.COMMAND);
        bird.snapTo(pos.add(1,0,0));
        helper.assertTrue(level.addFreshEntity(bird),"canary present");
        var hand=InteractionHand.OFF_HAND;
        fillPack(player);
        player.setItemInHand(hand,new ItemStack(Items.LEAD));
        player.interactOn(bird,hand,Vec3.ZERO);
        helper.assertTrue(bird.getLeashHolder()==player&&player.getItemInHand(hand).isEmpty(),"one lead paid");
        net.minecraft.world.item.LeadItem.bindPlayerMobs(player,level,post);
        helper.assertTrue(bird.getLeashHolder() instanceof net.minecraft.world.entity.decoration.LeashFenceKnotEntity,
                "bird tethered to fence");

        var area=bird.getBoundingBox().inflate(2);
        player.setItemInHand(hand,new ItemStack(CanaryContent.CANARY_CAGE));
        player.interactOn(bird,hand,Vec3.ZERO);
        helper.assertTrue(bird.isRemoved()&&!bird.mayBeLeashed()
                &&player.getItemInHand(hand).is(CanaryContent.CAGED_CANARY),"caged with link cleared");
        var free=CanaryContent.CANARY.create(level,EntitySpawnReason.COMMAND);
        free.snapTo(pos.add(1,0,0));
        helper.assertTrue(level.addFreshEntity(free),"untethered control");
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CanaryContent.CANARY_CAGE));
        player.interactOn(free,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(free.isRemoved()&&player.getMainHandItem().is(CanaryContent.CAGED_CANARY)
                &&player.getOffhandItem().is(CanaryContent.CAGED_CANARY),"both cages retained");
        int leads=level.getEntitiesOfClass(ItemEntity.class,area).stream().map(ItemEntity::getItem)
                .filter(s->s.is(Items.LEAD)).mapToInt(ItemStack::getCount).sum();
        helper.assertTrue(leads==1&&player.getInventory().countItem(Items.LEAD)==0,"only the paid lead fell");
        helper.succeed();
    }

    @GameTest public void staleCageCannotOverwriteAnotherItem(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(center(helper));
        var bird=CanaryContent.CANARY.create(level,EntitySpawnReason.COMMAND);
        bird.snapTo(center(helper).add(1,0,0));
        helper.assertTrue(level.addFreshEntity(bird),"bird present");
        var hand=InteractionHand.MAIN_HAND;
        var cage=new ItemStack(CanaryContent.CANARY_CAGE);
        player.setItemInHand(hand,cage);
        player.setItemInHand(hand,new ItemStack(Items.DIAMOND,7));
        var result=cage.interactLivingEntity(player,bird,hand);
        helper.assertTrue(!result.consumesAction()&&bird.isAlive()&&player.getMainHandItem().is(Items.DIAMOND)
                &&player.getMainHandItem().getCount()==7,"bird alive="+bird.isAlive()+" hand="+player.getMainHandItem());
        helper.succeed();
    }

    @GameTest public void spentCageCannotReleaseTwice(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(center(helper).add(1,0,0));
        var hand=InteractionHand.MAIN_HAND;
        var pos=BlockPos.containing(center(helper));
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        player.setItemInHand(hand,new ItemStack(CanaryContent.CAGED_CANARY));
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        var use=new net.minecraft.world.item.context.UseOnContext(player,hand,hit);
        helper.assertTrue(player.getItemInHand(hand).useOn(use).consumesAction(),"release accepted");
        var retry=CanaryContent.CAGED_CANARY.useOn(use);
        int birds=level.getEntitiesOfClass(Canary.class,player.getBoundingBox().inflate(3)).size();
        helper.assertTrue(!retry.consumesAction()&&birds==1&&player.getItemInHand(hand).is(CanaryContent.CANARY_CAGE),
                "repeated release produced "+birds+" birds");
        helper.succeed();
    }

    @GameTest
    public void cagedCanaryCannotBeReleasedIntoStone(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=BlockPos.containing(center(helper));
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(center(helper).add(1,0,0));
        var hand=InteractionHand.MAIN_HAND;
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos.above(),Blocks.STONE.defaultBlockState());
        player.setItemInHand(hand,new ItemStack(CanaryContent.CAGED_CANARY));
        var result=player.getItemInHand(hand).useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit));
        helper.assertTrue(!result.consumesAction()&&player.getItemInHand(hand).is(CanaryContent.CAGED_CANARY)
                &&level.getEntitiesOfClass(Canary.class,player.getBoundingBox().inflate(3)).isEmpty(),
                "obstructed release must leave bird in hand");
        helper.succeed();
    }

    @GameTest
    public void canaryCaptureKeepsNameHealthAndOneCage(GameTestHelper helper) {
        for(var hand:InteractionHand.values()) {
            captureAndRelease(helper,hand,GameType.SURVIVAL);
            captureAndRelease(helper,hand,GameType.CREATIVE);
        }
        helper.succeed();
    }

    private void captureAndRelease(GameTestHelper helper,InteractionHand hand,GameType mode) {
        var level=helper.getLevel();
        var pos=BlockPos.containing(center(helper));
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        var player=helper.makeMockPlayer(mode);
        player.snapTo(center(helper).add(1,0,0));
        fillPack(player);
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        var bird=CanaryContent.CANARY.create(level,EntitySpawnReason.COMMAND);
        bird.snapTo(center(helper).add(0,1,0));
        bird.setCustomName(net.minecraft.network.chat.Component.literal("Pip"));
        bird.setHealth(bird.getMaxHealth()-1);
        float health=bird.getHealth();
        helper.assertTrue(level.addFreshEntity(bird),"named bird present");
        player.setItemInHand(hand,new ItemStack(CanaryContent.CANARY_CAGE));
        player.interactOn(bird,hand,Vec3.ZERO);
        helper.assertTrue(!bird.isAlive()&&player.getItemInHand(hand).is(CanaryContent.CAGED_CANARY),
                "capture "+hand+" bird alive="+bird.isAlive()+" hand="+player.getItemInHand(hand));
        player.getItemInHand(hand).useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit));
        var birds=level.getEntitiesOfClass(Canary.class,player.getBoundingBox().inflate(3));
        helper.assertTrue(player.getItemInHand(hand).is(CanaryContent.CANARY_CAGE)&&birds.size()==1,"one returned cage and one bird");
        var released=birds.getFirst();
        helper.assertTrue(released.hasCustomName()&&released.getCustomName().getString().equals("Pip")
                &&released.getHealth()==health&&released.shouldBeSaved(),"released name "+released.getName().getString()
                +" health "+released.getHealth()+" expected "+health+" saved "+released.shouldBeSaved());
        var restored=(Canary)reload(helper,released);
        helper.assertTrue(restored.hasCustomName()&&restored.getCustomName().getString().equals("Pip")
                &&restored.getHealth()==health,"released canary survives a save/load");
        released.discard();
    }

    @GameTest
    public void bucketsDoNotRefillHagfishSlimeOrEraseMeals(GameTestHelper helper) {
        var level=helper.getLevel();
        long now=level.getGameTime();
        var fish=HagfishContent.HAGFISH.create(level,EntitySpawnReason.COMMAND);
        fish.setHealth(3F);
        fish.setNoAi(true);
        // Start with a saved strike so the fixture does not drop loot into neighbouring tests.
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        helper.assertTrue(fish.save(out),"hagfish saved");
        var saved=out.buildResult();
        saved.putLong("SlimedAt",now);
        saved.putLong("SlimeReadyAt",now+HagfishRules.SLIME_COOLDOWN);
        saved.putInt("Meals",HagfishRules.MEALS-1);
        fish.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved));
        for(int trip=0;trip<2;trip++) {
            var bucket=fish.getBucketItemStack();
            fish.saveToBucketTag(bucket);
            fish=HagfishContent.HAGFISH.create(level,EntitySpawnReason.BUCKET);
            fish.loadFromBucketTag(bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
            fish.setFromBucket(true);
            helper.assertTrue(fish.isNoAi()&&fish.getHealth()==3F,"vanilla bucket data");
            var strike=Hagfish.strike(fish.slime(),fish.slimedAt(),now+1,true,1F);
            helper.assertTrue(!strike.burst()&&strike.damage()==.5F,"no second reward and coating intact");
            if(trip==0) fish.meals().eat(now);
            helper.assertFalse(fish.hungry(),"last bite and satiety persist");
        }
        long ready=now+HagfishRules.SLIME_COOLDOWN;
        helper.assertFalse(fish.slime().ready(ready-1),"still regrowing");
        helper.assertTrue(Hagfish.strike(fish.slime(),fish.slimedAt(),ready,true,1F).burst(),"original deadline");
        helper.succeed();
    }

    @GameTest public void bucketedGhostCrayfishAwardsItsOwnForm(GameTestHelper helper) { bucketSighting(helper,false); }
    @GameTest public void bucketedEftMaturesWithoutAnotherSighting(GameTestHelper helper) { bucketSighting(helper,true); }

    private void bucketSighting(GameTestHelper helper,boolean eft) {
        var level=helper.getLevel();
        var player=helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var from=helper.absolutePos(new BlockPos(2,2,1));
        var pos=Vec3.atBottomCenterOf(from);
        player.snapTo(pos,0,0);
        player.setYHeadRot(0);
        var hand=InteractionHand.MAIN_HAND;
        var entry=level.getServer().getAdvancements().get(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("realistic_worldgen","wildlife/field_guide_v2"));
        var key=eft?"newt.base":"crayfish.ghost";
        var before=WildlifeChecklist.missing(player,entry.id());
        var type=eft?SmallFaunaContent.NEWT:CrayfishContent.CRAYFISH;
        var animal=type.create(level,EntitySpawnReason.COMMAND);
        animal.setUUID(new UUID(3141,3141));
        if(animal instanceof Newt n) {
            n.setStage(Newt.Stage.EFT);
            n.setGrown(Newt.GROW_TICKS-1);
        } else ((Crayfish)animal).setVariant(CrayfishVariant.GHOST);
        animal.snapTo(pos.add(0,player.getEyeHeight()-.08,2));
        helper.assertTrue(level.addFreshEntity(animal),"animal near bucket");
        player.setItemInHand(hand,new ItemStack(Items.WATER_BUCKET));
        player.interactOn(animal,hand,Vec3.ZERO);
        helper.assertTrue(animal.isRemoved()&&player.getMainHandItem().is(eft?SmallFaunaContent.BUCKET_OF_NEWT:
                CrayfishContent.BUCKET_OF_CRAYFISH),"one occupant in bucket");
        WildlifeJournal.observe(level,player);
        helper.assertTrue(before.equals(WildlifeChecklist.missing(player,entry.id())),"inventory alone earns nothing");
        level.setBlockAndUpdate(from.above().south(3),Blocks.STONE.defaultBlockState());
        var result=player.gameMode.useItem(player,level,player.getMainHandItem(),hand);
        var area=player.getBoundingBox().inflate(4);
        var bodies=level.getEntities(player,area,e->e.getType()==type&&e.isAlive());
        helper.assertTrue(result.consumesAction()&&player.getMainHandItem().is(Items.BUCKET)&&bodies.size()==1,
                "one released animal and bucket, entities="+bodies.size()+" held="+player.getMainHandItem());
        var body=bodies.getFirst();
        helper.assertTrue(body.shouldBeSaved()&&((net.minecraft.world.entity.Bucketable)body).fromBucket(),"release persists");
        body.snapTo(pos.add(0,player.getEyeHeight()-.08,2));
        WildlifeJournal.observe(level,player);
        var criterion=player.getAdvancements().getOrStartProgress(entry).getCriterion(key);
        helper.assertTrue(criterion.isDone(),"released form counted "+key);
        var date=criterion.getObtained();
        if(body instanceof Newt n) {
            helper.assertTrue(n.eft()&&n.grown()==Newt.GROW_TICKS-1,"bucket retained growth");
            n.tickCount=Newt.SCAN_EVERY;
            n.tick();
            helper.assertTrue(n.adult(),"water matures returned eft, in water="+n.isInWater()+" grown="+n.grown());
        }
        var copy=reload(helper,body);
        body.discard();
        helper.assertTrue(level.addFreshEntity(copy),"released animal restored once");
        copy.snapTo(pos.add(0,player.getEyeHeight()-.08,2));
        for(int i=0;i<6;i++) WildlifeJournal.observe(level,player);
        helper.assertTrue(date.equals(criterion.getObtained())&&WildlifeChecklist.missing(player,entry.id()).size()==before.size()-1
                &&level.getEntities(player,area,e->e.getType()==type&&e.isAlive()).size()==1,"one form, one living animal");
        helper.succeed();
    }

    @GameTest public void onlyTheLastFelledMangroveCanRegrow(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=BlockPos.containing(center(helper));
        var ledger=new BeaverForestryLedger();
        long age=BeaverForestry.REGROW_AFTER;
        var species=BeaverForestry.species(Blocks.MANGROVE_LOG.defaultBlockState());
        var old=new BeaverForestryLedger.Felling(at.asLong(),Direction.EAST,3,species,0,0);
        var stump=StreamLife.GNAWED_STUMP.defaultBlockState();
        level.setBlockAndUpdate(at.below(),Blocks.CLAY.defaultBlockState());
        level.setBlockAndUpdate(at,stump);
        ledger.record(1,0,old);
        helper.assertTrue(BeaverForestry.regrow(level,ledger,1,age)==0&&level.getBlockState(at)==stump
                &&ledger.fellings(1).isEmpty(),"default player placement survives the old claim");
        level.setBlockAndUpdate(at,stump.setValue(GnawedStumpBlock.GNAW,GnawedStumpBlock.FELLED));
        ledger.record(1,0,old);
        ledger.record(1,100,new BeaverForestryLedger.Felling(at.asLong(),Direction.WEST,2,species,100,0));
        helper.assertTrue(BeaverForestry.regrow(level,ledger,1,age)==0&&GnawedStumpBlock.felled(level.getBlockState(at)),
                "a second felling must have its own full wait");
        helper.assertTrue(BeaverForestry.regrow(level,ledger,1,age+100)==1
                &&level.getBlockState(at).is(Blocks.MANGROVE_PROPAGULE)&&ledger.fellings(1).isEmpty(),
                "one mature stump becomes one propagule");
        helper.succeed();
    }

    @GameTest public void rescuedPiebaldBeaverKeepsItsSighting(GameTestHelper helper) {
        BeaverSightingChecks.rescue(helper,true);
    }
    @GameTest public void rescuedOrdinaryBeaverKeepsItsSighting(GameTestHelper helper) {
        BeaverSightingChecks.rescue(helper,false);
    }
    @GameTest public void lodgeCannotReadmitADiscardedBeaver(GameTestHelper helper) {
        BeaverSightingChecks.staleEntry(helper);
    }
    @GameTest public void replacedLodgeCannotSwallowAResident(GameTestHelper helper) {
        BeaverSightingChecks.replaced(helper);
    }
    @GameTest public void beaverKitGrowsWithoutAnotherSighting(GameTestHelper helper) {
        BeaverSightingChecks.breed(helper);
    }

    @GameTest
    public void oneFullLodgePaysOnlyOnePairOfShears(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=BlockPos.containing(center(helper));
        var state=StreamLife.BEAVER_LODGE_VENT.defaultBlockState().setValue(BeaverLodgeVentBlock.STORE,5);
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        level.setBlockAndUpdate(pos,state);
        for(int click=0;click<2;click++) {
            var player=helper.makeMockPlayer(GameType.SURVIVAL);
            player.snapTo(center(helper).add(1,0,0));
            var tool=new ItemStack(Items.SHEARS);
            player.setItemInHand(InteractionHand.MAIN_HAND,tool);
            state.useItemOn(tool,level,player,InteractionHand.MAIN_HAND,hit);
            int scent=0;
            for(var drop:level.getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(3))) {
                if(drop.getItem().is(StreamLife.CASTOREUM)) scent+=drop.getItem().getCount();
                drop.discard();
            }
            helper.assertTrue(click==0?scent>0&&tool.getDamageValue()==1:scent==0&&tool.getDamageValue()==0,
                    "harvest "+click+" castoreum "+scent+" tool wear "+tool.getDamageValue());
        }
        helper.assertTrue(level.getBlockState(pos).getValue(BeaverLodgeVentBlock.STORE)==0,"store emptied");
        helper.succeed();
    }

    @GameTest
    public void maleoBrushReturnsOneEggToFullCreativePack(GameTestHelper helper) {
        brushWithFullPack(helper,GameType.CREATIVE);
    }

    @GameTest
    public void maleoBrushReturnsOneEggWithoutBlockDrops(GameTestHelper helper) {
        brushWithFullPack(helper,GameType.SURVIVAL);
    }

    private static void brushWithFullPack(GameTestHelper helper,GameType mode) {
        var level=helper.getLevel();
        var player=helper.makeMockServerPlayerInLevel();
        player.setGameMode(mode);
        player.snapTo(center(helper).add(1,0,0));
        fillPack(player);
        var brush=new ItemStack(Items.BRUSH);
        var hand=InteractionHand.MAIN_HAND;
        player.setItemInHand(hand,brush);
        var pos=BlockPos.containing(center(helper));
        var state=MaleoContent.GROUND.defaultBlockState().setValue(MaleoNestBlock.STAGE,1);
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        level.setBlockAndUpdate(pos,state);
        var rules=level.getGameRules();
        boolean drops=rules.get(GameRules.BLOCK_DROPS);
        try {
            rules.set(GameRules.BLOCK_DROPS,mode==GameType.CREATIVE,level.getServer());
            state.useItemOn(brush,level,player,hand,hit);
            state.useItemOn(brush,level,player,hand,hit);
        } finally {
            rules.set(GameRules.BLOCK_DROPS,drops,level.getServer());
        }
        var egg=BirdEggs.egg(BirdEggs.Species.MALEO);
        var found=level.getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(3),
                e->ItemStack.isSameItemSameComponents(egg,e.getItem()));
        helper.assertTrue(found.size()==1&&found.getFirst().getItem().getCount()==1
                &&player.getInventory().countItem(egg.getItem())==0,"one intact egg beside the player after replay");
        helper.assertTrue(level.getBlockState(pos).getValue(MaleoNestBlock.STAGE)==0
                &&brush.getDamageValue()==(mode==GameType.CREATIVE?0:1),"one harvest and normal tool wear");
        helper.succeed();
    }

    @GameTest
    public void maleoEggNeedsAnEmptyWarmScrape(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=BlockPos.containing(center(helper));
        var empty=MaleoContent.GROUND.defaultBlockState();
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(center(helper).add(1,0,0));
        for(var slot:InteractionHand.values()) {
            var egg=BirdEggs.egg(BirdEggs.Species.MALEO);
            player.setItemInHand(slot,egg);
            for(int n=1;n<=3;n++) {
                var occupied=empty.setValue(MaleoNestBlock.STAGE,n);
                level.setBlockAndUpdate(pos,occupied);
                occupied.useItemOn(egg,level,player,slot,hit);
                empty.useItemOn(egg,level,player,slot,hit);
                helper.assertTrue(egg.getCount()==1&&level.getBlockState(pos)==occupied,"occupied pit "+n);
            }
            level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            empty.useItemOn(egg,level,player,slot,hit);
            helper.assertTrue(egg.getCount()==1&&level.getBlockState(pos).is(Blocks.STONE),"stale scrape");
            level.setBlockAndUpdate(pos,empty);
            level.setBlockAndUpdate(pos.above(),Blocks.STONE.defaultBlockState());
            empty.useItemOn(egg,level,player,slot,hit);
            helper.assertTrue(egg.getCount()==1&&level.getBlockState(pos)==empty,"blocked exit");
            level.setBlockAndUpdate(pos.above(),Blocks.AIR.defaultBlockState());
            if(!MaleoGround.habitat(level,pos.above())) {
                empty.useItemOn(egg,level,player,slot,hit);
                helper.assertTrue(egg.getCount()==1&&level.getBlockState(pos)==empty,"unheated soil");
            }
        }
        helper.succeed();
    }

    @GameTest
    public void staleBrushCannotRecreateAMaleoNest(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=BlockPos.containing(center(helper));
        var state=MaleoContent.GROUND.defaultBlockState().setValue(MaleoNestBlock.STAGE,1);
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(center(helper).add(1,0,0));
        var tool=new ItemStack(Items.BRUSH);
        player.setItemInHand(InteractionHand.MAIN_HAND,tool);
        level.setBlockAndUpdate(pos,state);
        state.useItemOn(tool,level,player,InteractionHand.MAIN_HAND,hit);
        helper.assertTrue(tool.getDamageValue()==1&&level.getBlockState(pos).getValue(MaleoNestBlock.STAGE)==0,"first egg collected");
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        state.useItemOn(tool,level,player,InteractionHand.MAIN_HAND,hit);
        helper.assertTrue(tool.getDamageValue()==1&&level.getBlockState(pos).is(Blocks.STONE),"replacement survives stale brush");
        helper.succeed();
    }

    @GameTest
    public void staleEggClickCannotRecreateAMacawHollow(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=BlockPos.containing(center(helper));
        var state=MacawContent.CLUTCH.defaultBlockState().setValue(MacawNestBlock.STAGE,1);
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(center(helper).add(1,0,0));
        level.setBlockAndUpdate(pos,state);
        state.useWithoutItem(level,player,hit);
        helper.assertTrue(level.getBlockState(pos)==MacawNestBlock.original(state),"first egg collected");
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        state.useWithoutItem(level,player,hit);
        helper.assertTrue(level.getBlockState(pos).is(Blocks.STONE),"replacement survives stale macaw click");
        helper.succeed();
    }

    @GameTest
    public void vicunaFleeceDropsOncePerRegrowth(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(center(helper));
        var tool=new ItemStack(Items.SHEARS);
        player.setItemInHand(InteractionHand.MAIN_HAND,tool);
        var animal=VicunaContent.VICUNA.create(level,EntitySpawnReason.COMMAND);
        animal.snapTo(center(helper));
        for(int pass=1;pass<=2;pass++) {
            helper.assertTrue(animal.readyForShearing(),"fleece ready");
            player.interactOn(animal,InteractionHand.MAIN_HAND,Vec3.ZERO);
            int wool=collectWool(animal);
            helper.assertTrue(animal.shorn()&&tool.getDamageValue()==pass&&wool>=1&&wool<=2,
                    "one shear should produce 1–2 brown wool, got "+wool+" tool wear "+tool.getDamageValue());
            animal=(Vicuna)reload(helper,animal);
            animal.shear(level,SoundSource.PLAYERS,tool);
            helper.assertTrue(collectWool(animal)==0,"shorn animal cannot produce a second fleece");
            for(int bite=0;bite<6;bite++) animal.bite(1);
            helper.assertTrue(animal.regrowIfDue(animal.shornAt()+24000),"six meals and a day regrow fleece");
        }
        animal.setBaby(true);
        animal.shear(level,SoundSource.PLAYERS,tool);
        helper.assertTrue(!animal.shorn()&&collectWool(animal)==0,"young animal stays clothed");
        helper.succeed();
    }

    private static int collectWool(Vicuna animal) {
        int count=0;
        for(var drop:animal.level().getEntitiesOfClass(ItemEntity.class,animal.getBoundingBox().inflate(2))) {
            if(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(drop.getItem().getItem()).getPath().equals("brown_wool")) {
                count+=drop.getItem().getCount();
                drop.discard();
            }
        }
        return count;
    }

    @GameTest
    public void yakLoadsOnlyTheOwnersOreThatFits(GameTestHelper helper) {
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        guest.snapTo(center(helper));
        var yak=packedYak(helper,owner);
        for(int i=1;i<14;i++)yak.getSlot(500+i).set(new ItemStack(Items.STONE,64));
        yak.getSlot(514).set(new ItemStack(Items.RAW_IRON,61));
        guest.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.RAW_IRON,7));
        guest.interactOn(yak,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(guest.getMainHandItem().getCount()==7&&yak.getSlot(514).get().getCount()==61,"guest denied");
        owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.RAW_IRON,7));
        helper.assertFalse(owner.interactOn(yak,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction(),"defer to ore");
        owner.interactOn(yak,InteractionHand.OFF_HAND,Vec3.ZERO);
        helper.assertTrue(owner.getOffhandItem().getCount()==4&&yak.getSlot(514).get().getCount()==64,"three fit");
        owner.interactOn(yak,InteractionHand.OFF_HAND,Vec3.ZERO);
        owner.setGameMode(GameType.CREATIVE);
        owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.RAW_COPPER,9));
        yak.getSlot(501).set(ItemStack.EMPTY);
        owner.interactOn(yak,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(owner.getMainHandItem().isEmpty()&&yak.getSlot(501).get().is(Items.RAW_COPPER)
                &&yak.getSlot(501).get().getCount()==9,"creative moves the stack once");
        var restored=(Yak)reload(helper,yak);
        helper.assertTrue(owner.getOffhandItem().getCount()==4&&restored.getSlot(514).get().getCount()==64
                &&restored.getSlot(500).get().getCount()==7,"full pack keeps remainder and old cargo across reload");
        yak.discard();
        helper.succeed();
    }

    @GameTest
    public void yakPackKeepsContentsAndDropsThemOnce(GameTestHelper helper) {
        var level=helper.getLevel();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        var yak=YakContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        yak.snapTo(center(helper));
        yak.tameWithName(owner);
        owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.CHEST,2));
        owner.interactOn(yak,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(yak.hasChest()&&owner.getMainHandItem().getCount()==1,"one chest attached");
        helper.assertTrue(yak.getSlot(500).set(new ItemStack(Items.DIAMOND,7)),"pack loaded");
        owner.interactOn(yak,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(owner.getMainHandItem().getCount()==1,"spare chest preserved");
        var restored=(Yak)reload(helper,yak);
        helper.assertTrue(restored.hasChest()&&restored.getOwnerReference().matches(owner)
                &&restored.getSlot(500).get().getCount()==7,"pack and owner restored");
        helper.assertTrue(level.addFreshEntity(restored),"restored yak added");
        restored.hurtServer(level,level.damageSources().genericKill(),1000);
        int chests=0,diamonds=0;
        for(var drop:level.getEntitiesOfClass(ItemEntity.class,restored.getBoundingBox().inflate(3))) {
            var stack=drop.getItem();
            if(stack.is(Items.CHEST)) chests+=stack.getCount();
            if(stack.is(Items.DIAMOND)) diamonds+=stack.getCount();
            drop.discard();
        }
        helper.assertTrue(chests==1&&diamonds==7,"chests "+chests+" diamonds "+diamonds);
        restored.discard();
        helper.succeed();
    }

    private Yak packedYak(GameTestHelper helper,net.minecraft.world.entity.player.Player owner) {
        var level=helper.getLevel();
        var yak=YakContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        yak.snapTo(center(helper));
        yak.tameWithName(owner);
        owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.CHEST));
        owner.interactOn(yak,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(yak.hasChest()&&yak.getSlot(500).set(new ItemStack(Items.DIAMOND,7)),"packed yak ready");
        var copy=(Yak)reload(helper,yak);
        helper.assertTrue(level.addFreshEntity(copy),"packed yak restored");
        return copy;
    }

    @GameTest
    public void reloadingAnExistingYakReplacesItsPack(GameTestHelper helper) {
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        var yak=packedYak(helper,owner);
        var registries=helper.getLevel().registryAccess();
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,registries);
        helper.assertTrue(yak.save(out),"packed yak saved");
        var tag=out.buildResult();
        var items=tag.getListOrEmpty("Items");
        helper.assertTrue(items.size()==1,"one original stack");
        items.getCompoundOrEmpty(0).putByte("Slot",(byte)14);
        yak.load(TagValueInput.create(ProblemReporter.DISCARDING,registries,tag));
        var copy=(Yak)reload(helper,yak);
        helper.assertTrue(copy.getSlot(500).get().isEmpty()&&copy.getSlot(514).get().is(Items.DIAMOND)
                &&copy.getSlot(514).get().getCount()==7,"moved stack saved exactly once");
        tag.remove("Items");
        yak.load(TagValueInput.create(ProblemReporter.DISCARDING,registries,tag));
        helper.assertTrue(yak.hasChest()&&yak.getOwnerReference().matches(owner)
                &&yak.getSlot(500).get().isEmpty()&&yak.getSlot(514).get().isEmpty(),"empty pack keeps chest and owner");
        helper.succeed();
    }

    @GameTest public void guestCannotLeadAwayAPackedYak(GameTestHelper helper) {yakLead(helper,false);}
    @GameTest public void guestCannotCutTheYakOwnersLead(GameTestHelper helper) {yakLead(helper,true);}
    private void yakLead(GameTestHelper helper,boolean cut) {
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        guest.snapTo(center(helper).add(1,0,0));
        var yak=packedYak(helper,owner);
        var hand=InteractionHand.MAIN_HAND;
        var tool=cut?Items.SHEARS:Items.LEAD;
        if(cut) yak.setLeashedTo(owner,false);
        guest.setItemInHand(hand,new ItemStack(tool));
        guest.interactOn(yak,hand,Vec3.ZERO);
        helper.assertTrue(yak.getLeashHolder()==(cut?owner:null)&&guest.getMainHandItem().is(tool)
                &&guest.getMainHandItem().getDamageValue()==0&&!yak.shorn(),
                "guest changed yak's lead, held by guest="+(yak.getLeashHolder()==guest)+" tool="+guest.getMainHandItem());
        owner.setItemInHand(hand,new ItemStack(tool));
        owner.interactOn(yak,hand,Vec3.ZERO);
        helper.assertTrue(yak.getLeashHolder()==(cut?null:owner)&&yak.getSlot(500).get().getCount()==7,"owner manages intact pack");
        helper.succeed();
    }

    @GameTest
    public void aGuestCannotTameTheYakOnAnotherPlayersLead(GameTestHelper helper) {
        var level=helper.getLevel();
        var holder=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        holder.snapTo(center(helper));
        guest.snapTo(center(helper).add(1,0,0));
        var hand=InteractionHand.MAIN_HAND;
        var yak=YakContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        yak.snapTo(center(helper));
        helper.assertTrue(level.addFreshEntity(yak),"wild yak present");
        yak.setLeashedTo(holder,false);
        guest.setItemInHand(hand,new ItemStack(Items.WHEAT,2));
        yak.getRandom().setSeed(0);
        guest.interactOn(yak,hand,Vec3.ZERO);
        helper.assertTrue(!yak.isTamed()&&yak.getLeashHolder()==holder&&guest.getMainHandItem().getCount()==2,
                "guest tamed="+yak.isTamed()+" wheat="+guest.getMainHandItem().getCount());
        holder.setItemInHand(hand,new ItemStack(Items.WHEAT,2));
        // Vanilla consumes the holder's first click to undo the lead before mobInteract.
        holder.interactOn(yak,hand,Vec3.ZERO);
        helper.assertTrue(!yak.isLeashed()&&holder.getMainHandItem().getCount()==2,"release preserves wheat");
        yak.getRandom().setSeed(0);
        holder.interactOn(yak,hand,Vec3.ZERO);
        helper.assertTrue(yak.isTamed()&&holder.getMainHandItem().getCount()==1,"holder can tame with one successful roll");
        var restored=(Yak)reload(helper,yak);
        helper.assertTrue(restored.isTamed()&&restored.getOwnerReference().matches(holder),"holder remains owner after reload");
        helper.succeed();
    }

    @GameTest
    public void aSavedYakLeadProtectsTamingCourtshipAndCalfGrowth(GameTestHelper helper) {
        var holder=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        var hand=InteractionHand.MAIN_HAND;
        holder.snapTo(center(helper));
        guest.snapTo(center(helper).add(1,0,0));
        var wild=YakContent.TYPE.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        wild.snapTo(center(helper));
        wild.setLeashedTo(holder,false);
        var yak=(Yak)reload(helper,wild);
        var lead=yak.getLeashData();
        helper.assertTrue(lead!=null&&!yak.isLeashed(),"saved lead awaits the holder");
        guest.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.LEAD,2));
        helper.assertFalse(guest.interactOn(yak,InteractionHand.OFF_HAND,Vec3.ZERO).consumesAction(),
                "a new lead cannot replace the saved holder before taming");
        helper.assertTrue(guest.getOffhandItem().getCount()==2&&!yak.isLeashed()&&yak.getLeashData()==lead,
                "saved tether and both spare leads intact");
        guest.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        guest.setItemInHand(hand,new ItemStack(Items.WHEAT,2));
        guest.setShiftKeyDown(true);
        helper.assertTrue(WildlifeCourtship.offer(guest,hand,yak)==InteractionResult.PASS,"guest cannot start courtship");
        guest.setShiftKeyDown(false);
        yak.getRandom().setSeed(0);
        guest.interactOn(yak,hand,Vec3.ZERO);
        helper.assertTrue(!yak.isTamed()&&guest.getMainHandItem().getCount()==2&&yak.getLeashData()==lead,
                "guest keeps both wheat and cannot claim the yak");
        holder.setItemInHand(hand,new ItemStack(Items.WHEAT));
        yak.getRandom().setSeed(0);
        holder.interactOn(yak,hand,Vec3.ZERO);
        helper.assertTrue(yak.isTamed()&&yak.getOwnerReference().matches(holder)&&holder.getMainHandItem().isEmpty(),
                "saved holder can tame the yak");

        wild.setAge(-6000);
        var calf=(Yak)reload(helper,wild);
        guest.setShiftKeyDown(true);
        helper.assertTrue(WildlifeCourtship.offer(guest,hand,calf)==InteractionResult.PASS
                &&calf.getAge()==-6000&&guest.getMainHandItem().getCount()==2,"guest cannot grow the led calf");
        guest.setShiftKeyDown(false);
        guest.setItemInHand(hand,new ItemStack(Items.GOLDEN_DANDELION));
        guest.interactOn(calf,hand,Vec3.ZERO);
        helper.assertTrue(!calf.isAgeLocked()&&guest.getMainHandItem().is(Items.GOLDEN_DANDELION),
                "guest cannot lock the led calf's age");
        helper.succeed();
    }

    @GameTest
    public void aGuestCannotOpenAnOwnedYakPack(GameTestHelper helper) {
        var level=helper.getLevel();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockServerPlayerInLevel();
        guest.setGameMode(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        guest.snapTo(center(helper));
        var yak=YakContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        yak.snapTo(center(helper));
        yak.tameWithName(owner);
        owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.CHEST));
        owner.interactOn(yak,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(yak.hasChest()&&yak.getSlot(500).set(new ItemStack(Items.DIAMOND,7)),"packed");
        var copy=(Yak)reload(helper,yak);
        helper.assertTrue(level.addFreshEntity(copy),"pack in world");
        guest.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        var original=guest.containerMenu;
        guest.interactOn(copy,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(guest.containerMenu==original,"guest cannot open the saved cargo");
        copy.openCustomInventoryScreen(guest);
        helper.assertTrue(guest.containerMenu==original,"direct open checks ownership");
        copy.setOwner(guest);
        guest.interactOn(copy,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(guest.containerMenu!=original&&copy.getSlot(500).get().getCount()==7,"current owner can open intact pack");
        var menu=guest.containerMenu;
        helper.assertTrue(menu.stillValid(guest),"current owner can use the pack");
        copy.setOwner(owner);
        helper.assertFalse(menu.stillValid(guest),"transferring the yak revokes an already open pack");
        guest.closeContainer();
        helper.assertTrue(copy.getSlot(500).get().getCount()==7,"cargo stays with the yak");
        copy.discard();
        helper.succeed();
    }

    @GameTest
    public void calfAgeLockUsesOneFlowerAndBlocksWheatAfterReload(GameTestHelper helper) {
        var level=helper.getLevel();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        var calf=YakContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        calf.snapTo(center(helper));
        calf.setBaby(true);
        calf.tameWithName(owner);
        owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.GOLDEN_DANDELION,2));
        helper.assertFalse(owner.interactOn(calf,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction(),"empty hand yields");
        owner.interactOn(calf,InteractionHand.OFF_HAND,Vec3.ZERO);
        owner.interactOn(calf,InteractionHand.OFF_HAND,Vec3.ZERO);
        helper.assertTrue(calf.isAgeLocked()&&owner.getOffhandItem().getCount()==1,"vanilla lock and cooldown");

        var restored=(Yak)reload(helper,calf);
        int age=restored.getAge();
        owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WHEAT));
        owner.interactOn(restored,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(restored.isAgeLocked()&&restored.getAge()==age&&owner.getMainHandItem().is(Items.WHEAT),
                "locked calf keeps its age and leaves the last wheat");
        helper.succeed();
    }

    @GameTest
    public void onlyTheOwnerCanUnlockATamedCalfAndResumeGrowth(GameTestHelper helper) {
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        guest.snapTo(center(helper));
        var calf=YakContent.TYPE.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        calf.snapTo(center(helper));
        calf.setBaby(true);
        calf.tameWithName(owner);
        calf.setAgeLocked(true);
        var hand=InteractionHand.MAIN_HAND;
        guest.setItemInHand(hand,new ItemStack(Items.GOLDEN_DANDELION));
        guest.interactOn(calf,hand,Vec3.ZERO);
        helper.assertTrue(calf.isAgeLocked()&&guest.getMainHandItem().is(Items.GOLDEN_DANDELION),"guest cannot unlock");
        owner.setItemInHand(hand,new ItemStack(Items.GOLDEN_DANDELION));
        owner.interactOn(calf,hand,Vec3.ZERO);
        helper.assertTrue(!calf.isAgeLocked()&&owner.getMainHandItem().isEmpty(),"owner can unlock");
        int before=calf.getAge();
        owner.setItemInHand(hand,new ItemStack(Items.WHEAT,2));
        owner.interactOn(calf,hand,Vec3.ZERO);
        helper.assertTrue(calf.getAge()==before+1200&&owner.getMainHandItem().getCount()==1,"ordinary growth restored");
        helper.succeed();
    }

    @GameTest
    public void chestDoesNotBlockTheYaksOffhandMeal(GameTestHelper helper) {
        var level=helper.getLevel();
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        owner.snapTo(center(helper));
        var yak=YakContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        yak.snapTo(center(helper));
        yak.tameWithName(owner);
        owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.CHEST));
        owner.interactOn(yak,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(yak.hasChest(),"pack attached");
        owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.WHEAT,2));
        boolean blocked=owner.interactOn(yak,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction();
        if(!blocked) owner.interactOn(yak,InteractionHand.OFF_HAND,Vec3.ZERO);
        helper.assertTrue(!blocked&&yak.isInLove()&&owner.getOffhandItem().getCount()==1,
                "offhand wheat reaches packed yak, blocked="+blocked+" love="+yak.isInLove()+" left="+owner.getOffhandItem().getCount());
        for(var item:new net.minecraft.world.item.Item[]{Items.SHEARS,Items.BUCKET}) {
            owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(item));
            helper.assertFalse(owner.interactOn(yak,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction(),"offhand available "+item);
            owner.interactOn(yak,InteractionHand.OFF_HAND,Vec3.ZERO);
        }
        helper.assertTrue(yak.shorn()&&owner.getOffhandItem().is(Items.MILK_BUCKET),"wool and milk accessible");
        helper.succeed();
    }

    @GameTest
    public void boardingOnTheLastTickCancelsYakBirth(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(center(helper));
        var first=YakContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var second=YakContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        first.snapTo(center(helper));
        second.snapTo(center(helper).add(1.5,0,0));
        for(var yak:new Yak[]{first,second}) {
            helper.assertTrue(level.addFreshEntity(yak),"parent added");
            yak.tameWithName(player);
            yak.setInLove(player);
        }
        var goal=first.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(net.minecraft.world.entity.ai.goal.BreedGoal.class::isInstance).findFirst().orElseThrow();
        helper.assertTrue(goal.canUse(),"courtship begins");
        goal.start();
        // BreedGoal runs every other tick. Its adjusted 60-tick delay is 30 calls.
        for(int i=0;i<29;i++) goal.tick();
        helper.assertTrue(first.isInLove()&&second.isInLove(),"both still courting before boarding");
        var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
        boat.snapTo(second.position());
        helper.assertTrue(second.startRiding(boat),"one parent boarded");
        goal.tick();
        goal.stop();
        helper.assertTrue(first.isInLove()&&second.isInLove()
                &&level.getEntitiesOfClass(Yak.class,first.getBoundingBox().inflate(3),Yak::isBaby).isEmpty(),
                "boarding prevents a last-tick birth and cooldown");
        second.stopRiding();
        second.snapTo(first.position().add(1.5,0,0));
        helper.assertTrue(goal.canUse(),"courtship can resume on land");
        goal.start();
        for(int i=0;i<30;i++) goal.tick();
        goal.stop();
        helper.assertTrue(level.getEntitiesOfClass(Yak.class,first.getBoundingBox().inflate(3),Yak::isBaby).size()==1,
                "one calf on land");
        helper.succeed();
    }

    @GameTest
    public void boardingABoatInterruptsYakBreeding(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(center(helper));
        var first=YakContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var second=YakContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        for(var yak:new Yak[]{first,second}) {
            yak.snapTo(center(helper));
            yak.tameWithName(player);
            yak.setInLove(player);
        }
        helper.assertTrue(first.canMate(second),"two tamed adults ready");
        var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
        boat.snapTo(center(helper));
        helper.assertTrue(second.startRiding(boat),"adult boarded");
        helper.assertFalse(first.canMate(second)||second.canMate(first),"neither parent can mate during transport");
        helper.succeed();
    }

    @GameTest
    public void naturalFaunaFollowTheirOwnDespawnRanges(GameTestHelper helper) {
        var level=helper.getLevel();
        var watcher=helper.makeMockServerPlayerInLevel();
        watcher.snapTo(center(helper));
        // Vertical separation keeps other nearby test players outside the short range.
        for(var type:java.util.List.of(DragonflyContent.TYPE,RedPandaContent.TYPE,
                WolverineContent.TYPE,SmallFaunaContent.MINNOW)) {
            for(boolean stock:new boolean[]{false,true}) {
                var animal=type.create(level,EntitySpawnReason.NATURAL);
                ((SmallFauna)animal).setStocked(stock);
                animal.snapTo(center(helper).add(0,82,0));
                animal.checkDespawn();
                boolean shortRange=stock||type.equals(SmallFaunaContent.MINNOW);
                helper.assertTrue(animal.isRemoved()==shortRange,
                        "wrong 82-block range for "+type+" with stock="+stock);
                if(!shortRange) {
                    animal.snapTo(center(helper).add(0,160,0));
                    animal.checkDespawn();
                    helper.assertTrue(animal.isRemoved(),"natural animal stayed beyond 128 blocks "+type);
                }
            }
        }
        helper.succeed();
    }

    @GameTest
    public void distantWoodratKeepsItsTrinketUntilReleased(GameTestHelper helper) {
        var level=helper.getLevel();
        var watcher=helper.makeMockServerPlayerInLevel();
        watcher.snapTo(center(helper));
        var far=center(helper).add(0,160,0);
        var empty=CaveWoodratContent.CAVE_WOODRAT.create(level,EntitySpawnReason.COMMAND);
        empty.snapTo(far);
        empty.checkDespawn();
        helper.assertTrue(empty.isRemoved(),"empty wild woodrat is far enough to despawn");
        var carrier=CaveWoodratContent.CAVE_WOODRAT.create(level,EntitySpawnReason.COMMAND);
        carrier.snapTo(far);
        carrier.setVariant(CaveWoodratVariant.CINNAMON);
        carrier.carry(new ItemStack(Items.AMETHYST_SHARD));
        var copy=(CaveWoodrat)reload(helper,carrier);
        copy.checkDespawn();
        helper.assertTrue(copy.isAlive()&&copy.variant()==CaveWoodratVariant.CINNAMON
                &&copy.carried().is(Items.AMETHYST_SHARD),"distance cannot erase a carried trinket");
        copy.carry(ItemStack.EMPTY);
        copy.checkDespawn();
        helper.assertTrue(copy.isRemoved(),"ordinary despawn resumes once empty");
        helper.succeed();
    }

    // Control the wake/sleep transition without changing the clock for other tests.
    private static final class TradingRat implements TradeRatGoal.Trader {
        private final CaveWoodrat rat;
        boolean awake=true;
        TradingRat(GameTestHelper helper) {
            rat=CaveWoodratContent.CAVE_WOODRAT.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            rat.snapTo(center(helper));
            rat.carry(new ItemStack(Items.FLINT));
        }
        TradeRatGoal goal() {return new TradeRatGoal(rat,this,s->s.is(CaveWoodratContent.TRINKETS),1);}
        @Override public boolean awake() {return awake;}
        @Override public ItemStack carried() {return rat.carried();}
        @Override public void carry(ItemStack stack) {rat.carry(stack);}
        @Override public float individual() {return rat.individual();}
        @Override public BlockPos home() {return null;}
        ItemEntity offer(GameTestHelper helper) {
            var item=new ItemEntity(rat.level(),rat.getX(),rat.getY(),rat.getZ(),new ItemStack(Items.IRON_NUGGET,2));
            helper.assertTrue(rat.level().addFreshEntity(item),"two nuggets offered");
            return item;
        }
    }

    @GameTest
    public void woodratHonorsPickupDelayAndTradesOnlyOnce(GameTestHelper helper) {
        var rat=new TradingRat(helper);
        var offer=rat.offer(helper);
        offer.setNeverPickUp();
        helper.assertTrue(!rat.goal().canUse(),"never-pickup stack must be ignored");
        offer.setNoPickUpDelay();
        var goal=rat.goal();
        helper.assertTrue(goal.canUse(),"unlocked trinket selected");
        goal.start();
        offer.setPickUpDelay(10);
        goal.tick();
        helper.assertTrue(rat.carried().is(Items.FLINT)&&offer.getItem().getCount()==2,"late pickup delay protects both stacks");
        goal.stop();
        offer.setNoPickUpDelay();
        goal=rat.goal();
        helper.assertTrue(goal.canUse(),"pickup allowed again");
        goal.start();
        goal.tick();
        goal.tick();
        var drops=helper.getLevel().getEntitiesOfClass(ItemEntity.class,rat.rat.getBoundingBox().inflate(2),e->e.getItem().is(Items.FLINT));
        helper.assertTrue(rat.carried().is(Items.IRON_NUGGET)&&rat.carried().getCount()==1&&offer.getItem().getCount()==1
                &&drops.size()==1&&drops.getFirst().getItem().getCount()==1,"one trade keeps both nuggets and one flint");
        helper.succeed();
    }

    @GameTest
    public void sleepingWoodratCannotFinishATrade(GameTestHelper helper) {
        var rat=new TradingRat(helper);
        var offer=rat.offer(helper);
        var goal=rat.goal();
        helper.assertTrue(goal.canUse(),"trinket selected before sleep");
        goal.start();
        rat.awake=false;
        goal.tick();
        helper.assertTrue(rat.carried().is(Items.FLINT)&&offer.getItem().getCount()==2,"sleep interrupted trade");
        helper.succeed();
    }

    @GameTest
    public void woodratChecksGriefingAtPickup(GameTestHelper helper) {
        var level=helper.getLevel();
        var rules=level.getGameRules();
        var original=rules.get(GameRules.MOB_GRIEFING);
        try {
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            var rat=new TradingRat(helper);
            var offer=rat.offer(helper);
            var goal=rat.goal();
            helper.assertTrue(goal.canUse(),"trade started with permission");
            goal.start();
            rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
            goal.tick();
            helper.assertTrue(rat.carried().is(Items.FLINT)&&offer.getItem().getCount()==2,"disabled mob griefing protects both stacks");
            helper.assertTrue(!rat.goal().canUse(),"no new trade with mob griefing disabled");
        } finally {
            rules.set(GameRules.MOB_GRIEFING,original,level.getServer());
        }
        helper.succeed();
    }

    @GameTest
    public void woodratTrinketDropsOnlyOnce(GameTestHelper helper) {
        var level=helper.getLevel();
        for(var coat:CaveWoodratVariant.values()) {
            var rat=CaveWoodratContent.CAVE_WOODRAT.create(level,EntitySpawnReason.COMMAND);
            rat.snapTo(center(helper));
            rat.setVariant(coat);
            rat.carry(new ItemStack(Items.EMERALD));
            var copy=(CaveWoodrat)reload(helper,rat);
            helper.assertTrue(copy.variant()==coat&&copy.carrying(),"coat and trinket kept");
            helper.assertTrue(level.addFreshEntity(copy),"restored rat added");
            copy.hurtServer(level,level.damageSources().genericKill(),1000);
            int count=0;
            for(var drop:level.getEntitiesOfClass(ItemEntity.class,rat.getBoundingBox().inflate(2))) {
                if(drop.getItem().is(Items.EMERALD)) count+=drop.getItem().getCount();
                drop.discard();
            }
            helper.assertTrue(count==1,"one trinket per death, got "+count);
            copy.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void macawsShareACornerWithoutSharingASeat(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,128,3));
        var bend=at.west().north();
        var bank=java.util.List.of(at,at.east(),at.east(2),at.west(),bend);
        var before=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        for(var p:bank)before.put(p,level.getBlockState(p));
        var ceiling=bend.west().above();
        before.put(ceiling,level.getBlockState(ceiling));
        before.put(bend.north(),level.getBlockState(bend.north()));
        try {
            level.setBlock(bend.north(),Blocks.STONE.defaultBlockState(),18);
            for(var rock:java.util.List.of(Blocks.CLAY,org.realisticworldgen.fabric.LateriteContent.LATERITE)) {
                for(var p:bank)level.setBlock(p,rock.defaultBlockState(),18);
                // The north approach at the centre also faces the bend. Its west side is free.
                var seats=MacawSites.faces(level,at,8,Direction.SOUTH);
                helper.assertTrue(seats.size()==5&&seats.stream().map(MacawSites.Landing::air).distinct().count()==5,
                        "Five distinct perches on "+rock);
                helper.assertTrue(seats.contains(new MacawSites.Landing(bend.west(),Direction.EAST,rock!=Blocks.CLAY)),
                        "Another face of the same mineral");
                level.setBlock(ceiling,Blocks.STONE.defaultBlockState(),18);
                helper.assertTrue(MacawSites.faces(level,at,8,Direction.SOUTH).size()==4,
                        "A one-block gap cannot seat a fifth bird");
                level.setBlock(ceiling,before.get(ceiling),18);
            }
        } finally {
            before.forEach((p,state)->level.setBlock(p,state,18));
        }
        helper.succeed();
    }

    @GameTest
    public void macawsLandOnTheClearSideOfAnOverhungClayCut(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,128,3));
        var limb=at.north().above(4);
        var cut=java.util.List.of(at,at.west(),at.west(2),at.south(),at.south(2));
        var before=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        for(var p:cut)before.put(p,level.getBlockState(p));
        before.put(limb,level.getBlockState(limb));
        before.put(at.east().above(),level.getBlockState(at.east().above()));
        for(var p:cut)level.setBlock(p,Blocks.CLAY.defaultBlockState(),18);
        level.setBlock(limb,Blocks.JUNGLE_LOG.defaultBlockState(),18);
        // Let skylight settle before comparing the two approaches.
        helper.runAfterDelay(10,()->{
            try {
                helper.assertFalse(level.canSeeSky(at.north().above()),"the branch covers the north approach");
                var east=new MacawSites.Landing(at.east(),Direction.WEST);
                helper.assertTrue(east.equals(MacawSites.candidate(level,at,true)),"use the open east face of this same clay");
                var seats=MacawSites.faces(level,at,8,east.face());
                helper.assertTrue(seats.contains(east)&&seats.size()==5,"five seats include the actual touchdown");
                level.setBlock(at.south(2),Blocks.STONE.defaultBlockState(),18);
                helper.assertFalse(MacawSites.holds(level,east),"a second face cannot stand in for missing clay");
                level.setBlock(at.south(2),Blocks.CLAY.defaultBlockState(),18);
                level.setBlock(at.east().above(),Blocks.STONE.defaultBlockState(),18);
                helper.assertTrue(MacawSites.candidate(level,at,true)==null,"a one-block gap is too short");
            } finally {
                before.forEach((p,state)->level.setBlock(p,state,18));
            }
            helper.succeed();
        });
    }

    @GameTest
    public void deerDecideOnceAtBirthAndShowTheStripeOnlyOnTheAdultBody(GameTestHelper h) {
        var level = h.getLevel();
        String id = "red_deer";
        var type = RedDeerContent.RED_DEER;
        var dam = type.create(level, EntitySpawnReason.NATURAL);
        var sire = type.create(level, EntitySpawnReason.NATURAL);
        dam.setMale(false);
        sire.setMale(true);
        record Trial(int low, boolean male, boolean calf, String adult, int saved) {}
        for (var t : java.util.List.of(new Trial(12004, false, true, "field_a", 9),
                new Trial(10005, true, false, "field_a", 9), new Trial(4, true, true, "base", 8),
                new Trial(7000, true, true, "shiny", 3))) {
            var deer = t.calf() ? (RedDeer) dam.getBreedOffspring(level, sire)
                    : type.create(level, EntitySpawnReason.NATURAL);
            deer.setUUID(new UUID(0x44454552, t.low()));
            deer.setMale(t.male());
            deer.setBaby(t.calf());
            deer.snapTo(center(h), 0, 0);
            for (int old = -1; old <= 3; old++) {
                var resident = (RedDeer) withOldCoat(h, deer, old);
                resident.setAge(0);
                ShinyCharm.onSpawn(level, resident);
                boolean rare = old == 3 || old == -1 && t.saved() == 3;
                h.assertTrue(savedFieldCoat(h, resident) == old && RareCoat.present(resident) == rare
                        && WildlifeJournal.form(id, resident).equals(rare ? "shiny" : "base"), "old " + old + t);
            }
            h.assertTrue(level.addFreshEntity(deer), "admit " + t);
            try {
                var now = t.calf() && t.saved() == 9 ? "base" : t.adult();
                var restored = (RedDeer) reload(h, deer);
                for (var sample : java.util.List.of(deer, restored)) {
                    h.assertTrue(savedFieldCoat(h, sample) == t.saved()
                            && WildlifeJournal.form(id, sample).equals(now)
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette(sample),
                                    WildlifeMorphs.skinPalette(id, now)), "saved and visible " + t);
                }
                restored.setAge(0);
                restored.setUUID(new UUID(0x44454552, t.saved() == 9 ? 4 : 12004));
                ShinyCharm.onSpawn(level, restored);
                h.assertTrue(WildlifeJournal.form(id, restored).equals(t.adult())
                        && RareCoat.present(restored) == t.adult().equals("shiny")
                        && java.util.Objects.equals(WildlifeMorphs.skinPalette(restored),
                                WildlifeMorphs.skinPalette(id, t.adult())), "grown " + t);
            } finally {
                deer.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void jungleTigersKeepTheirOwnFieldResultAcrossGrowthAndLoad(GameTestHelper h) {
        var level = h.getLevel();
        for (int low : new int[]{7004, 4, 18000}) {
            var tiger = TigerContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            tiger.snapTo(center(h), 0, 0);
            tiger.setUUID(new UUID(0x714752, low));
            tiger.setAge(-24000);
            int expected = low == 18000 ? 3 : low == 7004 ? 9 : 8;
            String form = expected == 3 ? "shiny" : expected == 9 ? "field_a" : "jungle";
            for (int old = -1; old <= 3; old++) {
                var resident = withOldCoat(h, tiger, old);
                ShinyCharm.onSpawn(level, resident);
                boolean rare = old == 3 || old == -1 && low == 18000;
                h.assertTrue(savedFieldCoat(h, resident) == old && RareCoat.present(resident) == rare
                        && WildlifeJournal.form("tiger", resident).equals(rare ? "shiny" : "jungle"),
                        "legacy tiger " + old + " draw " + low);
            }
            h.assertTrue(level.addFreshEntity(tiger), "jungle cub admission");
            try {
                var adult = (Tiger) reload(h, tiger);
                adult.setAge(0);
                ShinyCharm.onSpawn(level, adult);
                for (var stage : java.util.List.of(tiger, adult, reload(h, adult))) {
                    h.assertTrue(savedFieldCoat(h, stage) == expected && WildlifeJournal.form("tiger", stage).equals(form)
                            && RareCoat.present(stage) == (expected == 3)
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette(stage),
                                    WildlifeMorphs.skinPalette("tiger", form)), "jungle tiger " + form);
                }
                adult.setUUID(new UUID(0x714752, expected == 9 ? 4 : 7004));
                ShinyCharm.onSpawn(level, adult);
                h.assertTrue(savedFieldCoat(h, adult) == expected && WildlifeJournal.form("tiger", adult).equals(form),
                        "stored result precedes a new UUID");
                var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
                h.assertTrue(adult.save(out), "serialize tiger for host control");
                var tag = out.buildResult();
                tag.putBoolean("Taiga", true);
                var cold = TigerContent.TYPE.create(level, EntitySpawnReason.LOAD);
                cold.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
                h.assertTrue(cold.taiga() && !WildlifeMorphs.canRoll(cold) && !RareCoat.present(cold)
                        && WildlifeJournal.form("tiger", cold).equals("taiga") && WildlifeMorphs.skinPalette(cold) == null,
                        "taiga must not show jungle coats");
            } finally {
                tiger.discard();
            }
        }
        h.succeed();
    }

    private static int savedFieldCoat(GameTestHelper h, Entity animal) {
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, h.getLevel().registryAccess());
        h.assertTrue(animal.save(out), "serialize field animal");
        var key = net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY;
        return out.buildResult().getCompoundOrEmpty(key).getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
    }

    @GameTest
    public void tianShanBoarsKeepTheirFirstCoatAndTheirOwner(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var center = ChunkPos.containing(pos);
        var type = WildBoarContent.WILD_BOAR;
        var biomes = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var hill = biomes.getOrThrow(net.minecraft.world.level.biome.Biomes.WINDSWEPT_FOREST);
        var oak = biomes.getOrThrow(net.minecraft.world.level.biome.Biomes.FOREST);
        var chunk = new ProtoChunk(center, UpgradeData.EMPTY, level, PalettedContainerFactory.create(level.registryAccess()), null);
        chunk.fillBiomes((x, y, z) -> hill);
        var holder = new GenerationChunkHolder(center) {
            @Override public ProtoChunk getChunkIfPresentUnchecked(ChunkStatus status) { return chunk; }
            @Override protected void addSaveDependency(java.util.concurrent.CompletableFuture<?> future) {}
            @Override public int getTicketLevel() { return 0; }
            @Override public int getQueueLevel() { return 0; }
        };
        var cache = StaticCache2D.<GenerationChunkHolder>create(center.x(), center.z(), 0, (x, z) -> holder);
        var region = new WorldGenRegion(level, cache, ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.SPAWN), chunk);
        var id = new UUID(77 ^ 4, 77);
        java.util.function.Supplier<WildBoar> fresh = () -> {
            var boar = type.create(level, EntitySpawnReason.CHUNK_GENERATION);
            boar.setUUID(id);
            boar.snapTo(Vec3.atBottomCenterOf(pos));
            return boar;
        };
        h.assertFalse(BirthHabitat.tianShan(fresh.get(), null, chunk), "biome unavailable");
        chunk.setPersistedStatus(ChunkStatus.FEATURES);
        for (boolean planet : new boolean[]{false, true}) for (boolean generation : new boolean[]{false, true}) {
            var list = VanillaWildlife.biomeChoices("windswept_forest", net.minecraft.world.entity.MobCategory.CREATURE,
                    net.minecraft.util.random.WeightedList.of(), generation, planet);
            h.assertTrue(VanillaWildlife.contains(list, type), "existing boar route " + planet + "/" + generation);
        }
        var piglet = fresh.get();
        piglet.setBaby(true);
        h.assertTrue(!WildlifeMorphs.eligible(piglet) && !WildlifeMorphs.legacySlots(piglet)
                && "base".equals(WildlifeJournal.form("wild_boar", piglet)), "native unmarked piglet");
        for (int raw : new int[]{-1, 0, 1, 2, 3}) {
            var old = (WildBoar) withOldCoat(h, piglet, raw);
            ShinyCharm.onSpawn(level, old);
            h.assertFalse(BirthHabitat.tianShan(old, null, chunk), "loaded boar cannot retry");
            String expected = raw == 2 ? "pale" : raw == 1 ? "warm" : "base";
            h.assertTrue(savedFieldCoat(h, old) == raw && expected.equals(WildlifeJournal.form("wild_boar", old))
                    && !RareCoat.present(old), "legacy boar " + raw);
        }
        var first = fresh.get();
        ShinyCharm.onSpawn(level, first);
        h.assertTrue(savedFieldCoat(h, first) == -1 && !BirthHabitat.tianShan(first, null, chunk),
                "moving uphill after a flat-world miss cannot change the coat");
        var owner = new UUID(23, 59);
        var owned = fresh.get();
        WildCompanions.adopt(owned, owner);
        h.assertFalse(BirthHabitat.tianShan(owned, null, chunk), "adopted before admission");
        h.assertTrue(owner.equals(WildCompanions.ownerId(owned)) && savedFieldCoat(h, owned) == -1, "unmodified companion");

        ShinyCharm.insertGenerated(region, piglet, () -> region.addFreshEntityWithPassengers(piglet));
        var row = chunk.getEntities().getFirst();
        h.assertTrue(savedFieldCoat(h, piglet) == -1 && !BirthHabitat.tianShan(piglet, null, chunk),
                "only the new proto record is marked");
        for (boolean male : new boolean[]{false, true}) {
            var copy = row.copy();
            copy.putBoolean("Male", male);
            var born = type.create(level, EntitySpawnReason.LOAD);
            born.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), copy));
            ShinyCharm.onSpawn(level, born);
            h.assertTrue(born.isBaby() && savedFieldCoat(h, born) == 2 && "pale".equals(WildlifeJournal.form("wild_boar", born))
                    && "wild_boar.pale".equals(WildlifeMorphs.skinPalette(born).design()), "marked piglet");
            born.setAge(0);
            born.snapTo(Vec3.atBottomCenterOf(pos.above(6)));
            WildCompanions.adopt(born, owner);
            var adult = (WildBoar) reload(h, born);
            ShinyCharm.onSpawn(level, adult);
            h.assertTrue(!adult.isBaby() && adult.male() == male && id.equals(adult.getUUID())
                    && owner.equals(WildCompanions.ownerId(adult)) && savedFieldCoat(h, adult) == 2
                    && "pale".equals(WildlifeJournal.form("wild_boar", adult)) && !RareCoat.present(adult)
                    && "wild_boar.pale".equals(WildlifeMorphs.skinPalette(adult).design()), "adult after adoption and reload");
        }
        chunk.fillBiomes((x, y, z) -> oak);
        var lowland = fresh.get();
        h.assertFalse(BirthHabitat.tianShan(lowland, null, chunk), "ordinary forest keeps its original mix");
        chunk.fillBiomes((x, y, z) -> hill);
        h.assertFalse(BirthHabitat.tianShan(lowland, null, chunk), "no second draw after a biome change");
        h.succeed();
    }

    @GameTest
    public void yucatanCoatsFollowOnlyFreshNorthernJungleBirths(GameTestHelper h) {
        var level = h.getLevel();
        var config = new org.realisticworldgen.planet.PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63,
                org.realisticworldgen.planet.PlanetConfig.Topology.BOUNDED, true, .4, .5);
        var planet = new org.realisticworldgen.planet.PlanetModel(847, config);
        var type = SpiderMonkeyContent.TYPE;
        var home = new BlockPos(-2432, 110, -1408);
        var id = new UUID(77 ^ 2, 77);
        java.util.function.Supplier<SpiderMonkey> fresh = () -> {
            var monkey = type.create(level, EntitySpawnReason.NATURAL);
            monkey.setUUID(id);
            monkey.snapTo(Vec3.atBottomCenterOf(home));
            return monkey;
        };
        var list = VanillaWildlife.biomeChoices("sparse_jungle", net.minecraft.world.entity.MobCategory.CREATURE,
                net.minecraft.util.random.WeightedList.of(), false, true);
        h.assertTrue(VanillaWildlife.contains(list, type) && BirthHabitat.yucatan(fresh.get(), planet), "natural forest route");
        // Same latitude in savanna and temperate forest, then tropical forest outside the belt.
        for (var pos : java.util.List.of(new BlockPos(-2688,120,-1408), new BlockPos(-4992,93,-1408),
                new BlockPos(-4992,80,-128), new BlockPos(3968,74,-1664))) {
            var visitor = fresh.get();
            visitor.snapTo(Vec3.atBottomCenterOf(pos));
            h.assertFalse(BirthHabitat.yucatan(visitor, planet), "outside range " + pos);
            visitor.snapTo(Vec3.atBottomCenterOf(home));
            h.assertFalse(BirthHabitat.yucatan(visitor, planet), "no second draw after moving");
        }
        var owned = fresh.get();
        WildCompanions.adopt(owned, new UUID(2, 19));
        h.assertFalse(BirthHabitat.yucatan(owned, planet), "pre-existing bond");
        for (int raw : new int[]{-1, 0, 1, 2, 3}) {
            var old = (SpiderMonkey) withOldCoat(h, fresh.get(), raw);
            ShinyCharm.onSpawn(level, old);
            h.assertFalse(BirthHabitat.yucatan(old, planet), "loaded animal cannot retry");
            String form = raw == 1 ? "warm" : raw == 2 ? "pale" : "base";
            h.assertTrue(savedFieldCoat(h, old) == raw && form.equals(WildlifeJournal.form("spider_monkey", old))
                    && !RareCoat.present(old), "old slot " + raw);
        }
        h.succeed();
    }

    @GameTest
    public void wildebeestKeepTheirBirthBeardAcrossMigrationAndGrowth(GameTestHelper h) {
        var level = h.getLevel();
        var config = new org.realisticworldgen.planet.PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63,
                org.realisticworldgen.planet.PlanetConfig.Topology.BOUNDED, true, .4, .5);
        var planet = new org.realisticworldgen.planet.PlanetModel(847, config);
        var south = new BlockPos(-4496, 64, 1328);
        var id = new UUID(77 ^ 3, 77);
        var type = WildebeestContent.WILDEBEEST;
        java.util.function.Supplier<Wildebeest> fresh = () -> {
            var gnu = type.create(level, EntitySpawnReason.NATURAL);
            gnu.setUUID(id);
            gnu.snapTo(Vec3.atBottomCenterOf(south));
            return gnu;
        };
        h.assertTrue(WildebeestContent.wildebeestColumn(planet, south.getX(), south.getZ()), "existing stock route");
        // Northern and equatorial savanna, southern desert, warm scrub and cool steppe.
        for (var pos : java.util.List.of(new BlockPos(-5136, 64, -208), new BlockPos(-5136, 64, 48),
                new BlockPos(304, 64, 1200), new BlockPos(-5008, 64, 1840), new BlockPos(-5008, 64, 2096))) {
            var herd = fresh.get();
            herd.snapTo(Vec3.atBottomCenterOf(pos));
            h.assertFalse(BirthHabitat.blackBeard(herd, planet), "no preference at " + pos);
            herd.snapTo(Vec3.atBottomCenterOf(south));
            h.assertFalse(BirthHabitat.blackBeard(herd, planet), "migration cannot retry a miss");
        }
        var visitor = fresh.get();
        ShinyCharm.onSpawn(level, visitor);
        h.assertTrue(savedFieldCoat(h, visitor) == -1 && !BirthHabitat.blackBeard(visitor, planet),
                "ordinary world keeps the UUID result");
        var owned = fresh.get();
        var owner = new UUID(23, 59);
        WildCompanions.adopt(owned, owner);
        h.assertFalse(BirthHabitat.blackBeard(owned, planet), "pre-existing bond");
        h.assertTrue(owner.equals(WildCompanions.ownerId(owned)) && savedFieldCoat(h, owned) == -1, "owner unchanged");
        var original = fresh.get();
        original.setUUID(new UUID(77 ^ 73, 77));
        h.assertFalse(BirthHabitat.blackBeard(original, planet), "already black-bearded");
        h.assertTrue("warm".equals(WildlifeJournal.form("wildebeest", original)), "old UUID coat");
        var calf = fresh.get();
        calf.setAge(-24000);
        h.assertFalse(WildlifeMorphs.eligible(calf) || WildlifeMorphs.legacySlots(calf), "ordinary only");
        for (int raw : new int[]{-1, 0, 1, 2, 3}) {
            var old = (Wildebeest) withOldCoat(h, calf, raw);
            ShinyCharm.onSpawn(level, old);
            h.assertFalse(BirthHabitat.blackBeard(old, planet), "loaded calf cannot retry");
            h.assertTrue(savedFieldCoat(h, old) == raw && !RareCoat.present(old)
                    && (raw == 1 ? "warm" : "base").equals(WildlifeJournal.form("wildebeest", old)), "legacy slot " + raw);
        }
        h.assertTrue(BirthHabitat.blackBeard(calf, planet), "fresh calf in southern savanna");
        h.assertFalse(BirthHabitat.blackBeard(calf, planet), "only once");
        // Replay the winning draw through the proto writer on the flat test level.
        var rows = new java.util.ArrayList<CompoundTag>();
        var row = ShinyCharm.appendGenerated(rows, id, (byte) 1, () -> {
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            h.assertTrue(calf.save(out), "serialize calf");
            rows.add(out.buildResult());
        });
        var born = type.create(level, EntitySpawnReason.LOAD);
        born.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), row));
        h.assertTrue(born.isBaby() && "warm".equals(WildlifeJournal.form("wildebeest", born))
                && "wildebeest.warm".equals(WildlifeMorphs.skinPalette(born).design()), "existing calf markings");
        born.setAge(0);
        born.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 2, 3))));
        var adult = (Wildebeest) reload(h, born);
        ShinyCharm.onSpawn(level, adult);
        h.assertTrue(!adult.isBaby() && id.equals(adult.getUUID()) && savedFieldCoat(h, adult) == 1
                && "warm".equals(WildlifeJournal.form("wildebeest", adult)) && !RareCoat.present(adult)
                && "wildebeest.warm".equals(WildlifeMorphs.skinPalette(adult).design()), "adult after migration");
        h.succeed();
    }

    @GameTest
    public void onlyFreshOstrichFlocksGainTheSouthernCoat(GameTestHelper h) {
        var level = h.getLevel();
        var config = new org.realisticworldgen.planet.PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63,
                org.realisticworldgen.planet.PlanetConfig.Topology.BOUNDED, true, .4, .5);
        var planet = new org.realisticworldgen.planet.PlanetModel(847, config);
        var dry = new BlockPos(-4448, 67, 1248);
        var wet = new BlockPos(-4384, 81, 1184);
        var id = new UUID(77 ^ 2, 77);
        var type = OstrichContent.OSTRICH;
        var difficulty = level.getCurrentDifficultyAt(h.absolutePos(new BlockPos(3, 2, 3)));
        java.util.function.Function<EntitySpawnReason, Ostrich> fresh = reason -> {
            var bird = type.create(level, reason);
            bird.setUUID(id);
            bird.snapTo(Vec3.atBottomCenterOf(dry));
            bird.finalizeSpawn(level, difficulty, reason, null);
            return bird;
        };
        h.assertTrue(OstrichContent.ostrichColumn(planet, dry.getX(), dry.getZ())
                && OstrichContent.ostrichColumn(planet, wet.getX(), wet.getZ()), "both flock habitats");
        var moved = fresh.apply(EntitySpawnReason.NATURAL);
        moved.snapTo(Vec3.atBottomCenterOf(wet));
        h.assertFalse(BirthHabitat.southernOstrich(moved, planet), "wetter savanna");
        moved.snapTo(Vec3.atBottomCenterOf(dry));
        h.assertFalse(BirthHabitat.southernOstrich(moved, planet), "migration cannot retry");
        var plain = fresh.apply(EntitySpawnReason.NATURAL);
        ShinyCharm.onSpawn(level, plain);
        h.assertTrue(savedFieldCoat(h, plain) == -1 && !BirthHabitat.southernOstrich(plain, planet), "plain world");
        var owned = fresh.apply(EntitySpawnReason.NATURAL);
        var owner = new UUID(17, 84);
        WildCompanions.adopt(owned, owner);
        h.assertTrue(!BirthHabitat.southernOstrich(owned, planet) && owner.equals(WildCompanions.ownerId(owned)), "bond");
        h.assertFalse(BirthHabitat.southernOstrich(fresh.apply(EntitySpawnReason.SPAWN_ITEM_USE), planet), "spawn egg");
        var chick = fresh.apply(EntitySpawnReason.CHUNK_GENERATION);
        chick.setAge(-24000);
        chick.setMale(false);
        h.assertFalse(WildlifeMorphs.eligible(chick) || WildlifeMorphs.legacySlots(chick), "ordinary only");
        for (int raw : new int[]{-1, 0, 1, 2, 3}) {
            var old = (Ostrich) withOldCoat(h, chick, raw);
            h.assertFalse(BirthHabitat.southernOstrich(old, planet), "saved chick");
            ShinyCharm.onSpawn(level, old);
            h.assertTrue(savedFieldCoat(h, old) == raw && !RareCoat.present(old)
                    && (raw == 1 ? "warm" : "base").equals(WildlifeJournal.form("ostrich", old)), "old slot " + raw);
        }
        h.assertTrue(BirthHabitat.southernOstrich(chick, planet), "wild flock chick");
        var rows = new java.util.ArrayList<CompoundTag>();
        var row = ShinyCharm.appendGenerated(rows, id, (byte) 1, () -> {
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            h.assertTrue(chick.save(out), "serialize chick");
            rows.add(out.buildResult());
        });
        var born = type.create(level, EntitySpawnReason.LOAD);
        born.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), row));
        h.assertTrue(born.isBaby() && "ostrich.warm".equals(WildlifeMorphs.skinPalette(born).design()), "chick drawing");
        born.setAge(0);
        born.snapTo(Vec3.atBottomCenterOf(wet));
        var hen = (Ostrich) reload(h, born);
        ShinyCharm.onSpawn(level, hen);
        h.assertTrue(!hen.isBaby() && !hen.male() && id.equals(hen.getUUID()) && savedFieldCoat(h, hen) == 1
                && "warm".equals(WildlifeJournal.form("ostrich", hen)) && !RareCoat.present(hen), "grown hen");
        var cock = type.create(level, EntitySpawnReason.NATURAL);
        cock.addTag(org.realisticworldgen.fabric.mob.LandStock.TAG);
        cock.setUUID(id);
        cock.snapTo(Vec3.atBottomCenterOf(dry));
        cock.finalizeSpawn(level, difficulty, EntitySpawnReason.NATURAL, null);
        h.assertTrue(cock.male() && BirthHabitat.southernOstrich(cock, planet)
                && !BirthHabitat.southernOstrich(cock, planet), "stocked flock leader, once only");
        h.succeed();
    }

    @GameTest
    public void onlyFreshMuskOxenCanGainAWhiteFaceOnNorthernTundra(GameTestHelper h) {
        var level = h.getLevel();
        var config = new org.realisticworldgen.planet.PlanetConfig(12288, 32, 8, .50, 1.35, .25, 63,
                org.realisticworldgen.planet.PlanetConfig.Topology.BOUNDED, true, .4, .5);
        var planet = new org.realisticworldgen.planet.PlanetModel(847, config);
        var north = new BlockPos(-720, 66, -5328);
        var id = new UUID(77 ^ 4, 77);
        // Lower northern tundra, southern tundra and unsuitable far northern land.
        for (var pos : java.util.List.of(new BlockPos(1584, 119, -4560), new BlockPos(-3792, 111, 4656),
                new BlockPos(-1744, 67, -5264))) {
            var ox = HerdContent.MUSK_OX.create(level, EntitySpawnReason.NATURAL);
            ox.setUUID(id);
            ox.snapTo(Vec3.atBottomCenterOf(pos));
            h.assertFalse(ShinyCharm.whiteFace(ox, planet), "outside northern tundra " + pos);
            ox.snapTo(Vec3.atBottomCenterOf(north));
            h.assertFalse(ShinyCharm.whiteFace(ox, planet), "walking north cannot retry a miss");
        }
        var visitor = HerdContent.MUSK_OX.create(level, EntitySpawnReason.NATURAL);
        visitor.setUUID(id);
        visitor.snapTo(Vec3.atBottomCenterOf(north));
        ShinyCharm.onSpawn(level, visitor);
        h.assertTrue(savedFieldCoat(h, visitor) == -1 && !ShinyCharm.whiteFace(visitor, planet),
                "first admission without a planet still closes the draw");
        var calf = HerdContent.MUSK_OX.create(level, EntitySpawnReason.BREEDING);
        calf.snapTo(Vec3.atBottomCenterOf(north));
        calf.setUUID(id);
        calf.setAge(-24000);
        h.assertFalse(WildlifeMorphs.eligible(calf) || WildlifeMorphs.legacySlots(calf), "ordinary mixed UUID profile");
        for (int raw : new int[]{-1, 0, 1, 2, 3}) {
            var old = (MuskOx) withOldCoat(h, calf, raw);
            ShinyCharm.onSpawn(level, old);
            h.assertFalse(ShinyCharm.whiteFace(old, planet), "reload closed the draw");
            h.assertTrue(savedFieldCoat(h, old) == raw && !RareCoat.present(old)
                    && (raw == 1 ? "warm" : "base").equals(WildlifeJournal.form("musk_ox", old)), "legacy slot " + raw);
        }
        h.assertTrue(ShinyCharm.whiteFace(calf, planet), "native slot gains a white face in the High Arctic");
        h.assertFalse(ShinyCharm.whiteFace(calf, planet), "only once");
        // Replay the model's win on the flat test level through the actual proto record writer.
        var rows = new java.util.ArrayList<CompoundTag>();
        var row = ShinyCharm.appendGenerated(rows, id, (byte) 1, () -> {
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            h.assertTrue(calf.save(out), "serialize calf");
            rows.add(out.buildResult());
        });
        var born = HerdContent.MUSK_OX.create(level, EntitySpawnReason.LOAD);
        born.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), row));
        h.assertTrue(born.isBaby() && "warm".equals(WildlifeJournal.form("musk_ox", born))
                && "musk_ox.warm".equals(WildlifeMorphs.skinPalette(born).design()), "visible on calf");
        born.setAge(0);
        born.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 2, 3))));
        var grown = (MuskOx) reload(h, born);
        ShinyCharm.onSpawn(level, grown);
        h.assertTrue(!grown.isBaby() && id.equals(grown.getUUID()) && savedFieldCoat(h, grown) == 1
                && "warm".equals(WildlifeJournal.form("musk_ox", grown))
                && "musk_ox.warm".equals(WildlifeMorphs.skinPalette(grown).design()), "same adult after travel and reload");
        h.succeed();
    }

    @GameTest
    public void southernVicunaKeepsItsBirthCoatThroughGrowthAndShearing(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var center = ChunkPos.containing(pos);
        var mother = VicunaContent.VICUNA.create(level, EntitySpawnReason.NATURAL);
        mother.setMale(false);
        for (String path : java.util.List.of("salar", "rainbow_mountains", "paramo")) {
            // Supply just the named biome, even when the separate biomes pack is absent.
            var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath("realistic_worldgen", path));
            var habitat = net.minecraft.core.Holder.Reference.createStandAlone(
                    new net.minecraft.core.HolderOwner<net.minecraft.world.level.biome.Biome>() {}, key);
            var chunk = new ProtoChunk(center, UpgradeData.EMPTY, level,
                    PalettedContainerFactory.create(level.registryAccess()), null) {
                @Override public net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> getBiome(int x, int y, int z) {
                    return habitat;
                }
            };
            var holder = new GenerationChunkHolder(center) {
                @Override public ProtoChunk getChunkIfPresentUnchecked(ChunkStatus status) { return chunk; }
                @Override protected void addSaveDependency(java.util.concurrent.CompletableFuture<?> future) {}
                @Override public int getTicketLevel() { return 0; }
                @Override public int getQueueLevel() { return 0; }
            };
            var cache = StaticCache2D.<GenerationChunkHolder>create(center.x(), center.z(), 0, (x, z) -> holder);
            var region = new WorldGenRegion(level, cache, ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.SPAWN), chunk);
            var sire = VicunaContent.VICUNA.create(level, EntitySpawnReason.NATURAL);
            sire.setMale(true);
            var cria = (Vicuna) mother.getBreedOffspring(level, sire);
            cria.setBaby(true);
            cria.snapTo(Vec3.atBottomCenterOf(pos));
            cria.setUUID(new UUID(1000 ^ 5, 1000));
            h.assertTrue(ExtraCoats.ordinary(cria.getUUID()) == 0 && !WildlifeMorphs.eligible(cria), "plain control");
            for (int raw : new int[]{-1, 0, 1, 2, 3}) {
                var old = (Vicuna) withOldCoat(h, cria, raw);
                ShinyCharm.onSpawn(level, old);
                h.assertTrue(old.restoredLocalCoat() && savedFieldCoat(h, old) == raw && !RareCoat.present(old)
                        && WildlifeJournal.form("vicuna", old).equals(raw == 1 ? "warm" : "base"), "old coat " + raw);
            }
            ShinyCharm.insertGenerated(region, cria, () -> region.addFreshEntityWithPassengers(cria));
            var row = chunk.getEntities().getFirst();
            h.assertTrue(savedFieldCoat(h, cria) == -1 && mother.getUUID().toString().equals(row.getStringOr("Mother", "")),
                    "only the generated record is marked and the mother is retained");
            var animal = VicunaContent.VICUNA.create(level, EntitySpawnReason.LOAD);
            animal.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), row));
            ShinyCharm.onSpawn(level, animal);
            String expected = path.equals("paramo") ? "base" : "warm";
            h.assertTrue(animal.isBaby() && savedFieldCoat(h, animal) == (path.equals("paramo") ? 0 : 1)
                    && WildlifeJournal.form("vicuna", animal).equals(expected), path + " cria");
            animal.setAge(0);
            animal.snapTo(Vec3.atBottomCenterOf(pos.above(12)));
            animal.shear(level, SoundSource.PLAYERS, new ItemStack(Items.SHEARS));
            collectWool(animal);
            var shorn = (Vicuna) reload(h, animal);
            ShinyCharm.onSpawn(level, shorn);
            h.assertTrue(shorn.shorn() && WildlifeJournal.form("vicuna", shorn).equals(expected), path + " shorn adult");
            for (int i = 0; i < 6; i++) shorn.bite(1);
            h.assertTrue(shorn.regrowIfDue(shorn.shornAt() + 24000)
                    && WildlifeJournal.form("vicuna", reload(h, shorn)).equals(expected), path + " new fleece");
        }
        h.succeed();
    }

    @GameTest
    public void newFieldCoatsPersistBeforeFirstChunkAdmission(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var center = ChunkPos.containing(pos);
        var chunk = new ProtoChunk(center, UpgradeData.EMPTY, level,
                PalettedContainerFactory.create(level.registryAccess()), null);
        var holder = new GenerationChunkHolder(center) {
            @Override public ProtoChunk getChunkIfPresentUnchecked(ChunkStatus status) { return chunk; }
            @Override protected void addSaveDependency(java.util.concurrent.CompletableFuture<?> future) {}
            @Override public int getTicketLevel() { return 0; }
            @Override public int getQueueLevel() { return 0; }
        };
        var cache = StaticCache2D.<GenerationChunkHolder>create(center.x(), center.z(), 0, (x, z) -> holder);
        var region = new WorldGenRegion(level, cache, ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.SPAWN), chunk);
        var rows = chunk.getEntities();
        String key = net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY;
        for (int slot : new int[]{0, 4, 75, 95}) {
            var ox = HerdContent.MUSK_OX.create(level, EntitySpawnReason.CHUNK_GENERATION);
            ox.setUUID(new UUID(77 ^ slot, 77));
            ox.snapTo(Vec3.atBottomCenterOf(pos));
            int index = rows.size();
            ShinyCharm.insertGenerated(region, ox, () -> region.addFreshEntityWithPassengers(ox));
            h.assertTrue(rows.size() == index + 1 && !rows.get(index).getCompoundOrEmpty(key).contains(ShinyCharm.COAT_KEY),
                    "flat level preserves UUID-only musk ox");
            var loaded = HerdContent.MUSK_OX.create(level, EntitySpawnReason.LOAD);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            ShinyCharm.onSpawn(level, loaded);
            h.assertTrue(savedFieldCoat(h, loaded) == -1
                    && (slot == 75 ? "warm" : "base").equals(WildlifeJournal.form("musk_ox", loaded)), "flat herd " + slot);
        }
        var shore = new BlockPos(center.x() * 16 + 8, region.getSeaLevel(), center.z() * 16 + 8);
        chunk.setBlockState(shore.below().east(), Blocks.WATER.defaultBlockState());
        for (var substrate : java.util.List.of(Blocks.MUD, Blocks.STONE)) {
            chunk.setBlockState(shore.below(), substrate.defaultBlockState());
            var crab = org.realisticworldgen.fabric.ShoreLife.CRAB.create(level, EntitySpawnReason.CHUNK_GENERATION);
            crab.snapTo(Vec3.atBottomCenterOf(shore));
            crab.setUUID(new UUID(0x43524142, substrate == Blocks.STONE ? 19 : 25));
            int index = rows.size();
            ShinyCharm.insertGenerated(region, crab, () -> region.addFreshEntityWithPassengers(crab));
            boolean marked = substrate == Blocks.STONE;
            int expected = marked ? 9 : 8;
            h.assertTrue(rows.size() == index + 1 && savedFieldCoat(h, crab) == -1
                    && rows.get(index).getCompoundOrEmpty(key).getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == expected,
                    "only the proto record gets the shore result");
            var loaded = org.realisticworldgen.fabric.ShoreLife.CRAB.create(level, EntitySpawnReason.LOAD);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            ShinyCharm.onSpawn(level, loaded);
            checkFieldMark(h, "crab", loaded, expected, marked);
        }
        chunk.setBlockState(shore.below(), Blocks.AIR.defaultBlockState());
        chunk.setBlockState(shore.below().east(), Blocks.AIR.defaultBlockState());
        for (int low : new int[]{5, 37005, 29001, 0, 13003, 11002}) {
            var shark = ReefSharkContent.type().create(level, EntitySpawnReason.CHUNK_GENERATION);
            shark.snapTo(Vec3.atBottomCenterOf(pos));
            shark.setUUID(new UUID(0x152454546L, low));
            int index = rows.size();
            ShinyCharm.insertGenerated(region, shark, () -> region.addFreshEntityWithPassengers(shark));
            int expected = low == 5 ? 8 : low == 37005 ? 9 : -1;
            h.assertTrue(rows.size() == index + 1 && savedFieldCoat(h, shark) == -1
                    && rows.get(index).getCompoundOrEmpty(key).getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == expected,
                    "shark proto coat respects the original rare and charm window " + low);
            var loaded = ReefSharkContent.type().create(level, EntitySpawnReason.LOAD);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            ShinyCharm.onSpawn(level, loaded);
            checkShark(h, loaded, low == 29001 ? "shiny" : low == 37005 ? "field_a" : "base");
        }
        for (float scale : new float[]{1.2F, 2F}) for (int low : new int[]{5, 42005, 39001, 8000, 8003, 12002}) {
            var fish = CatfishContent.CATFISH.create(level, EntitySpawnReason.CHUNK_GENERATION);
            fish.snapTo(Vec3.atBottomCenterOf(pos));
            fish.setSize(scale);
            fish.setUUID(new UUID(0x143415446L, low));
            int index = rows.size();
            ShinyCharm.insertGenerated(region, fish, () -> region.addFreshEntityWithPassengers(fish));
            int expected = scale == 2F ? -1 : low == 5 ? 8 : low == 42005 ? 9 : -1;
            h.assertTrue(rows.size() == index + 1 && savedFieldCoat(h, fish) == -1
                    && rows.get(index).getCompoundOrEmpty(key).getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == expected,
                    "generated catfish size and piebald path " + low);
            var loaded = CatfishContent.CATFISH.create(level, EntitySpawnReason.LOAD);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            checkCatfish(h, loaded, scale, low == 39001 ? "shiny" : expected == 9 ? "field_a" : "base");
        }
        for (int low : new int[]{4, 7004, 6000, 3001, 7002, 15003}) {
            var fish = BrookTroutContent.BROOK_TROUT.create(level, EntitySpawnReason.CHUNK_GENERATION);
            fish.snapTo(Vec3.atBottomCenterOf(pos));
            fish.setUUID(new UUID(0x42524f4f, low));
            int index = rows.size();
            ShinyCharm.insertGenerated(region, fish, () -> region.addFreshEntityWithPassengers(fish));
            int expected = low == 4 ? 8 : low == 7004 ? 9 : -1;
            h.assertTrue(rows.size() == index + 1 && savedFieldCoat(h, fish) == -1
                    && rows.get(index).getCompoundOrEmpty(key).getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == expected,
                    "trout proto coat or protected Aurora draw " + low);
        }
        for (boolean hit : new boolean[]{false, true}) {
            var saiga = SaigaContent.SAIGA.create(level, EntitySpawnReason.CHUNK_GENERATION);
            saiga.snapTo(Vec3.atBottomCenterOf(pos));
            saiga.setUUID(new UUID(0x53414947, hit ? 51000 : 4000));
            saiga.setCoat(SaigaCoat.WINTER);
            int stored = hit ? 9 : 8;
            int index = rows.size();
            ShinyCharm.insertGenerated(region, saiga, () -> region.addFreshEntityWithPassengers(saiga));
            h.assertTrue(rows.size() == index + 1 && savedFieldCoat(h, saiga) == -1
                    && rows.get(index).getCompoundOrEmpty(key).getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == stored,
                    "winter saiga draw belongs only to the proto record");
            var loaded = SaigaContent.SAIGA.create(level, EntitySpawnReason.LOAD);
            // A stale summer coat must never reveal the stripe before the first local winter tick.
            var local = SaigaCoat.at(Seasons.localPhase(level, pos));
            loaded.setCoat(local == SaigaCoat.WINTER ? SaigaCoat.SUMMER : SaigaCoat.WINTER);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            h.assertTrue(loaded.getUUID().equals(saiga.getUUID()) && loaded.coat() == local,
                    "local month restored before first observation");
            checkFieldMark(h, "saiga", loaded, stored, hit && local == SaigaCoat.SUMMER);
            ShinyCharm.onSpawn(level, loaded);
            checkSaigaSeasons(h, loaded, stored);
            var old = (Saiga) reload(h, saiga);
            ShinyCharm.insertGenerated(region, old, () -> region.addFreshEntityWithPassengers(old));
            h.assertTrue(rows.size() == index + 2 && !rows.get(index + 1).getCompoundOrEmpty(key)
                    .contains(ShinyCharm.COAT_KEY), "a previous resident never draws in generation");
        }
        for (boolean hit : new boolean[]{true, false}) {
            var type = PerchersContent.PTARMIGAN;
            var bird = type.create(level, EntitySpawnReason.CHUNK_GENERATION);
            bird.snapTo(Vec3.atBottomCenterOf(pos));
            bird.wearCoat(Coat.WINTER);
            bird.setUUID(new UUID(0x50544152, hit ? 12000 : 0));
            int index = rows.size();
            ShinyCharm.insertGenerated(region, bird, () -> region.addFreshEntityWithPassengers(bird));
            h.assertTrue(rows.size() == index + 1 && savedFieldCoat(h, bird) == -1, "draw belongs to ptarmigan row");
            var loaded = type.create(level, EntitySpawnReason.LOAD);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            long bits = loaded.getUUID().getLeastSignificantBits();
            loaded.wearCoat(Ptarmigan.coatNow(.9, -12, bits));
            h.assertTrue(loaded.coat() == Coat.WINTER && WildlifeMorphs.skinPalette(loaded) == null,
                    "local winter hides a generated mark");
            loaded.wearCoat(Ptarmigan.coatNow(.9, 6, bits));
            h.assertTrue(loaded.coat() == Coat.SUMMER && (WildlifeMorphs.skinPalette(loaded) != null) == hit,
                    "warm ground at the same phase retains summer plumage");
            checkPtarmiganSeasons(h, loaded, hit ? 9 : 8);
        }
        for (boolean hit : new boolean[]{false, true}) {
            var type = LyrebirdContent.TYPE;
            var bird = type.create(level, EntitySpawnReason.CHUNK_GENERATION);
            bird.snapTo(Vec3.atBottomCenterOf(pos));
            bird.setUUID(new UUID(0x714752, hit ? 18000 : 4));
            int index = rows.size();
            ShinyCharm.insertGenerated(region, bird, () -> region.addFreshEntityWithPassengers(bird));
            h.assertTrue(rows.size() == index + 1 && savedFieldCoat(h, bird) == -1, "tail draw belongs to chunk row");
            var loaded = type.create(level, EntitySpawnReason.LOAD);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            loaded.setUUID(new UUID(0x714752, hit ? 4 : 18000));
            ShinyCharm.onSpawn(level, loaded);
            h.assertTrue(savedFieldCoat(h, loaded) == (hit ? 9 : 8)
                    && WildlifeJournal.form("superb_lyrebird", loaded).equals(hit ? "field_a" : "base"),
                    "first load preserves generated tail");
        }
        for (boolean hit : new boolean[]{false, true}) {
            var type = DesertTortoiseContent.DESERT_TORTOISE;
            var tortoise = type.create(level, EntitySpawnReason.CHUNK_GENERATION);
            tortoise.snapTo(Vec3.atBottomCenterOf(pos));
            tortoise.setUUID(new UUID(0x714752, hit ? 18000 : 4));
            int index = rows.size();
            ShinyCharm.insertGenerated(region, tortoise, () -> region.addFreshEntityWithPassengers(tortoise));
            h.assertTrue(rows.size() == index + 1 && savedFieldCoat(h, tortoise) == -1, "shell draw belongs to chunk row");
            var loaded = type.create(level, EntitySpawnReason.LOAD);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            loaded.setUUID(new UUID(0x714752, hit ? 4 : 18000));
            ShinyCharm.onSpawn(level, loaded);
            h.assertTrue(savedFieldCoat(h, loaded) == (hit ? 9 : 8)
                    && WildlifeJournal.form("desert_tortoise", loaded).equals(hit ? "field_a" : "base"),
                    "first load preserves generated shell");
        }
        // Red deer reserve their existing white blaze even on an ordinary hit.
        for (int low : new int[]{7000, 12004, 4}) {
            var deer = RedDeerContent.RED_DEER.create(level, EntitySpawnReason.CHUNK_GENERATION);
            deer.setUUID(new UUID(0x44454552, low));
            deer.snapTo(Vec3.atBottomCenterOf(pos));
            deer.setBaby(true);
            int index = rows.size();
            ShinyCharm.insertGenerated(region, deer, () -> region.addFreshEntityWithPassengers(deer));
            var restored = RedDeerContent.RED_DEER.create(level, EntitySpawnReason.LOAD);
            restored.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            int expected = low == 7000 ? 3 : low == 12004 ? 9 : 8;
            h.assertTrue(savedFieldCoat(h, deer) == -1 && savedFieldCoat(h, restored) == expected
                    && restored.isBaby() && WildlifeJournal.form("red_deer", restored).equals(
                            expected == 3 ? "shiny" : "base"), "generated calf " + low);
            restored.setAge(0);
            h.assertTrue(WildlifeJournal.form("red_deer", restored).equals(
                    expected == 3 ? "shiny" : expected == 9 ? "field_a" : "base"), "generated adult " + low);
        }
        // The record receives the decision without mutating the worker's entity or looking up players.
        for (int low : new int[]{18000, 11001, 17002, 20003, 4}) {
            var whale = PackIceLife.NARWHAL.create(level, EntitySpawnReason.CHUNK_GENERATION);
            whale.setUUID(new UUID(0x714752, low));
            whale.snapTo(Vec3.atBottomCenterOf(pos));
            int index = rows.size();
            ShinyCharm.insertGenerated(region, whale, () -> region.addFreshEntityWithPassengers(whale));
            int expected = low == 18000 ? 15 : low == 4 ? 8 : 9;
            h.assertTrue(rows.size() == index + 1 && rows.get(index).getCompoundOrEmpty(key)
                    .getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == expected
                    && savedFieldCoat(h, whale) == -1, "narwhal decision belongs only to the proto row " + low);
            var restored = PackIceLife.NARWHAL.create(level, EntitySpawnReason.LOAD);
            restored.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            checkNarwhalCoat(h, restored, expected, false);
            restored.setUUID(new UUID(0x714752, low == 18000 ? 4 : 0));
            ShinyCharm.onSpawn(level, restored);
            checkNarwhalCoat(h, (Narwhal) reload(h, restored), expected, false);
        }
        // These rare decisions use species-specific bytes. A worker writes only the new
        // record, never a live attachment or a nearby player's inventory.
        for (boolean walrus : new boolean[]{true, false}) for (int low : new int[]{0, 1, 2, 3, 4, 16}) {
            var type = walrus ? PackIceLife.WALRUS : GiraffeContent.GIRAFFE;
            var animal = type.create(level, EntitySpawnReason.CHUNK_GENERATION);
            animal.setUUID(new UUID(74, low));
            animal.snapTo(Vec3.atBottomCenterOf(pos));
            animal.setBaby(true);
            int index = rows.size();
            ShinyCharm.insertGenerated(region, animal, () -> region.addFreshEntityWithPassengers(animal));
            int expected = low == 0 ? (walrus ? 17 : 18) : !walrus && low < 16 ? 1 : 0;
            h.assertTrue(rows.size() == index + 1 && rows.get(index).getCompoundOrEmpty(key)
                    .getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == expected && savedFieldCoat(h, animal) == -1,
                    "generated rare decision belongs to the proto row " + animal.getType() + " " + low);
            var restored = type.create(level, EntitySpawnReason.LOAD);
            restored.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            String visible = low == 0 ? "shiny" : expected == 1 ? "warm" : "base";
            h.assertTrue(restored.isBaby(), "generated calf");
            checkWalrusOrGiraffe(h, restored, expected, visible);
            restored.setAge(0);
            restored.setUUID(new UUID(0, low == 0 ? 4 : 0));
            ShinyCharm.onSpawn(level, restored);
            checkWalrusOrGiraffe(h, reload(h, restored), expected, visible);
        }
        // World generation has no carrier. Only residue zero can displace Pink feet here.
        for (int low : new int[]{0, 83001, 50002, 5003, 4}) {
            var hippo = HippoContent.HIPPO.create(level, EntitySpawnReason.CHUNK_GENERATION);
            hippo.setUUID(new UUID(0x48495050, low));
            hippo.snapTo(Vec3.atBottomCenterOf(pos));
            hippo.setBaby(true);
            int index = rows.size();
            ShinyCharm.insertGenerated(region, hippo, () -> region.addFreshEntityWithPassengers(hippo));
            int expected = low == 0 ? 14 : low == 4 ? 8 : 9;
            h.assertTrue(rows.size() == index + 1 && rows.get(index).getCompoundOrEmpty(key)
                    .getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == expected
                    && savedFieldCoat(h, hippo) == -1, "hippo decision belongs only to proto row " + low);
            var restored = HippoContent.HIPPO.create(level, EntitySpawnReason.LOAD);
            restored.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            h.assertTrue(restored.isBaby() && restored.getUUID().equals(hippo.getUUID()), "generated hippo calf");
            checkHippoCoat(h, restored, expected);
            restored.setUUID(new UUID(0x48495050, low == 0 ? 4 : 0));
            ShinyCharm.onSpawn(level, restored);
            restored.setAge(0);
            checkHippoCoat(h, (Hippo) reload(h, restored), expected);
        }
        for (String id : java.util.List.of("aardvark", "alligator_snapping_turtle", "maned_wolf", "sable", "reindeer", "hippo", "narwhal", "lion", "marmot", "canary", "gorilla", "wandering_albatross", "snow_monkey", "red_kangaroo", "secretarybird", "crab", "mole", "snowshoe_hare", "mountain_goat", "ibex", "elephant", "gemsbok", "gharial", "bison", "white_rhinoceros", "duck", "shoebill", "komodo_dragon", "common_basilisk", "crested_porcupine", "oarfish", "peacock_mantis_shrimp", "snowy_owl", "bearded_vulture", "greater_roadrunner", "springbok", "bluegill", "mudskipper", "platypus", "thorny_devil", "stoat")) {
            if (id.equals("stoat")) {
                var snowy = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME)
                        .getOrThrow(net.minecraft.world.level.biome.Biomes.SNOWY_TAIGA);
                chunk.fillBiomes((x, y, z) -> snowy);
                chunk.setPersistedStatus(ChunkStatus.BIOMES);
            }
            for (boolean hit : new boolean[]{false, true}) {
                var type = switch (id) {
                    case "reindeer" -> org.realisticworldgen.fabric.HerdContent.REINDEER;
                    case "aardvark" -> AardvarkContent.TYPE;
                    case "alligator_snapping_turtle" -> SnapperContent.TYPE;
                    case "hippo" -> HippoContent.HIPPO;
                    case "narwhal" -> org.realisticworldgen.fabric.PackIceLife.NARWHAL;
                    case "lion" -> LionContent.LION;
                    case "marmot" -> MarmotContent.MARMOT;
                    case "duck" -> DuckContent.DUCK;
                    case "mountain_goat" -> MountainGoatContent.TYPE;
                    case "ibex" -> CragLife.IBEX;
                    case "red_kangaroo" -> KangarooContent.TYPE;
                    case "wandering_albatross" -> AlbatrossContent.TYPE;
                    case "springbok" -> SpringbokContent.TYPE;
                    case "crab" -> org.realisticworldgen.fabric.ShoreLife.CRAB;
                    case "secretarybird" -> SecretarybirdContent.TYPE;
                    case "sugar_glider" -> GliderContent.SUGAR_GLIDER;
                    case "mole" -> MoleContent.MOLE;
                    case "elephant" -> ElephantContent.ELEPHANT;
                    case "bison" -> BisonContent.BISON;
                    case "white_rhinoceros" -> RhinoContent.WHITE_RHINOCEROS;
                    case "gemsbok" -> GemsbokContent.TYPE;
                    case "shoebill" -> ShoebillContent.TYPE;
                    case "komodo_dragon" -> KomodoContent.TYPE;
                    case "common_basilisk" -> BasiliskContent.TYPE;
                    case "crested_porcupine" -> PorcupineContent.TYPE;
                    case "peacock_mantis_shrimp" -> MantisShrimpContent.TYPE;
                    case "snow_monkey" -> FaunaTwoContent.SNOW_MONKEY;
                    case "gorilla" -> GorillaContent.TYPE;
                    case "canary" -> CanaryContent.CANARY;
                    case "oarfish" -> OarfishContent.TYPE;
                    case "snowshoe_hare" -> SnowshoeHareContent.SNOWSHOE_HARE;
                    case "snowy_owl" -> HuntingOwls.SNOWY;
                    case "greater_roadrunner" -> RoadrunnerContent.TYPE;
                    case "bearded_vulture" -> VultureContent.TYPE;
                    case "bluegill" -> SmallFaunaContent.BLUEGILL;
                    case "mudskipper" -> SmallFaunaContent.MUDSKIPPER;
                    case "thorny_devil" -> ThornyDevilContent.TYPE;
                    case "platypus" -> PlatypusContent.PLATYPUS;
                    case "stoat" -> StoatContent.TYPE;
                    case "sable" -> SmallFaunaContent.SABLE;
                    case "maned_wolf" -> ManedWolfContent.TYPE;
                    default -> GharialContent.TYPE;
                };
                var animal = type.create(level, EntitySpawnReason.CHUNK_GENERATION);
                var uuid = id.equals("maned_wolf") ? new UUID(0x714752, hit ? 29 : 4)
                        : id.equals("duck") ? new UUID(0x4455434b, hit ? 9 : 1)
                        : id.equals("bluegill") ? bluegillId(hit, hit) : new UUID(0x4c4c414d41L, hit ? 21 : 2);
                if (animal instanceof Duck hen) hen.setMale(false);
                animal.setUUID(uuid);
                animal.snapTo(Vec3.atBottomCenterOf(pos));
                if (animal instanceof AgeableMob calf) calf.setAge(-24000);
                int index = rows.size();
                ShinyCharm.insertGenerated(region, animal, () -> region.addFreshEntityWithPassengers(animal));
                h.assertTrue(rows.size() == index + 1 && rows.get(index).getCompoundOrEmpty(key)
                        .getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == (hit ? 9 : 8)
                        && savedFieldCoat(h, animal) == -1, id + " decision belongs only to proto row");
                var loaded = type.create(level, EntitySpawnReason.LOAD);
                loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
                String expected = hit ? "field_a" : "base";
                String firstForm = id.equals("gemsbok") || id.equals("marmot") || id.equals("lion")
                        || id.equals("mountain_goat") || id.equals("ibex") || id.equals("bison") || id.equals("elephant") || id.equals("duck")
                        || id.equals("snow_monkey") || id.equals("gorilla") || id.equals("canary") || id.equals("snowshoe_hare") || id.equals("red_kangaroo") || id.equals("white_rhinoceros") ? "base" : expected;
                h.assertTrue(loaded.getUUID().equals(uuid) && firstForm.equals(WildlifeJournal.form(id, loaded)),
                        id + " before first admission");
                if (loaded instanceof Bluegill fish) checkBluegill(h, fish, Bluegill.maleOf(uuid), hit ? 9 : 8);
                if (loaded instanceof AgeableMob calf) {
                    h.assertTrue(calf.isBaby(), id + " generated calf");
                    calf.setAge(0);
                }
                ShinyCharm.onSpawn(level, loaded);
                h.assertTrue(expected.equals(WildlifeJournal.form(id, reload(h, loaded))), id + " after load and growth");

                var legacy = reload(h, animal);
                ShinyCharm.insertGenerated(region, legacy, () -> region.addFreshEntityWithPassengers(legacy));
                h.assertTrue(rows.size() == index + 2 && !rows.get(index + 1).getCompoundOrEmpty(key)
                        .contains(ShinyCharm.COAT_KEY), id + " old resident remains undecided");
            }
        }
        for (boolean hit : new boolean[]{false, true}) {
            var type = GlassFrogContent.TYPE;
            var larva = type.create(level, EntitySpawnReason.CHUNK_GENERATION);
            larva.snapTo(Vec3.atBottomCenterOf(pos));
            larva.setAge(-12000);
            larva.setUUID(new UUID(0x46524f47, hit ? 47000 : 4000));
            int index = rows.size();
            int stored = hit ? 9 : 8;
            ShinyCharm.insertGenerated(region, larva, () -> region.addFreshEntityWithPassengers(larva));
            h.assertTrue(rows.size() == index + 1 && rows.get(index).getCompoundOrEmpty(key)
                    .getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == stored && savedFieldCoat(h, larva) == -1,
                    "glass frog draw belongs only to proto row");
            var loaded = type.create(level, EntitySpawnReason.LOAD);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            h.assertTrue(loaded.getAge() == -12000 && loaded.getUUID().equals(larva.getUUID()), "generated tadpole");
            ShinyCharm.onSpawn(level, loaded);
            checkFieldMark(h, "glass_frog", loaded, stored, false);
            loaded.setAge(0);
            checkFieldMark(h, "glass_frog", loaded, stored, hit);
            var legacy = reload(h, larva);
            ShinyCharm.insertGenerated(region, legacy, () -> region.addFreshEntityWithPassengers(legacy));
            h.assertTrue(rows.size() == index + 2 && !rows.get(index + 1).getCompoundOrEmpty(key)
                    .contains(ShinyCharm.COAT_KEY), "an existing tadpole gets no new decision in a proto chunk");
        }
        for (boolean hit : new boolean[]{false, true}) {
            var type = FaunaTwoContent.BURROWING_OWL;
            var chick = type.create(level, EntitySpawnReason.CHUNK_GENERATION);
            chick.snapTo(Vec3.atBottomCenterOf(pos));
            chick.setAge(-24000);
            chick.setUUID(new UUID(0x42555252, hit ? 9000 : 0));
            int index = rows.size();
            ShinyCharm.insertGenerated(region, chick, () -> region.addFreshEntityWithPassengers(chick));
            h.assertTrue(rows.size() == index + 1 && savedFieldCoat(h, chick) == -1, "owl draw belongs to proto row");
            var loaded = type.create(level, EntitySpawnReason.LOAD);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
            h.assertTrue(loaded.isBaby() && loaded.getUUID().equals(chick.getUUID()), "generated owl chick");
            checkBurrowingOwl(h, loaded, hit ? 9 : 8);
            loaded.setAge(0);
            checkBurrowingOwl(h, loaded, hit ? 9 : 8);
        }
        var biomes = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
        for (var habitat : java.util.List.of(net.minecraft.world.level.biome.Biomes.MEADOW,
                net.minecraft.world.level.biome.Biomes.PLAINS)) {
            chunk.fillBiomes((x, y, z) -> biomes.getOrThrow(habitat));
            for (int slot : new int[]{3, 4, 75, 95}) {
                var owl = HuntingOwls.BARN.create(level, EntitySpawnReason.CHUNK_GENERATION);
                owl.setUUID(new UUID(77 ^ slot, 77));
                owl.snapTo(Vec3.atBottomCenterOf(pos));
                int index = rows.size();
                ShinyCharm.insertGenerated(region, owl, () -> region.addFreshEntityWithPassengers(owl));
                boolean changed = slot == 3 && habitat == net.minecraft.world.level.biome.Biomes.MEADOW;
                h.assertTrue(rows.size() == index + 1 && savedFieldCoat(h, owl) == -1, "one barn owl proto row");
                var loaded = HuntingOwls.BARN.create(level, EntitySpawnReason.LOAD);
                loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), rows.get(index)));
                ShinyCharm.onSpawn(level, loaded);
                String expected = changed || slot == 75 ? "warm" : slot == 95 ? "pale" : "base";
                h.assertTrue(savedFieldCoat(h, loaded) == (changed ? 1 : -1)
                        && expected.equals(WildlifeJournal.form("barn_owl", loaded)), "barn owl " + habitat + slot);
            }
        }
        h.succeed();
    }

    private static void checkFieldMark(GameTestHelper h, String id, Entity animal, int stored, boolean visible) {
        var skin = WildlifeMorphs.skinPalette(animal);
        h.assertTrue(savedFieldCoat(h, animal) == stored && !WildlifeMorphs.eligible(animal) && !RareCoat.present(animal)
                && (visible ? "field_a" : "base").equals(WildlifeJournal.form(id, animal))
                && (visible ? skin != null && (id + ".field_a").equals(skin.design()) : skin == null),
                id + " coat " + stored + ", visible=" + visible);
    }

    // Cave colonies intentionally skip chunk saves. Exercise the NBT boundary
    // directly so loading an old snapshot still cannot award a new marking.
    private static CompoundTag oilbirdSnapshot(GameTestHelper h, CaveColony flock) {
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, h.getLevel().registryAccess());
        flock.saveWithoutId(out);
        return out.buildResult();
    }

    private static void checkOilbirds(GameTestHelper h, CaveColony flock, int stored) {
        var tag = oilbirdSnapshot(h, flock);
        var key = net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY;
        var skin = WildlifeMorphs.skinPalette(flock);
        h.assertTrue(!flock.shouldBeSaved() && !flock.bats() && !flock.isBaby()
                && tag.getCompoundOrEmpty(key).getByteOr(ShinyCharm.COAT_KEY, (byte) -1) == stored
                && !WildlifeMorphs.eligible(flock) && !RareCoat.present(flock)
                && (stored == 9 ? "field_a" : "base").equals(WildlifeJournal.form("oilbird", flock))
                && (stored == 9 ? skin != null && "oilbird.field_a".equals(skin.design()) : skin == null),
                "oilbird flock appearance " + stored);
    }

    @GameTest
    public void localOilbirdsKeepOneMarkingAcrossRoostsFlightAndSnapshots(GameTestHelper h) {
        var level = h.getLevel();
        var type = CaveColonyContent.OILBIRDS;
        for (boolean hit : new boolean[]{true, false}) {
            var bird = type.create(level, EntitySpawnReason.NATURAL);
            bird.setUUID(new UUID(0x4f494c42, hit ? 55000 : 0));
            bird.snapTo(center(h));
            bird.roostHere();
            int drawn = hit ? 9 : 8;
            h.assertTrue(bird.getUUID().equals(bird.oilbirdCoatKey())
                    && ShinyCharm.freshFieldChoice(bird.getUUID()) == drawn, "local flock draw");
            checkOilbirds(h, bird, -1);
            h.assertTrue(level.addFreshEntity(bird), "admit local flock");
            try {
                h.assertFalse(bird.claimFreshCoat(), "one ordinary choice on admission");
                for (var mode : BirdFlock.Mode.values()) {
                    bird.setMode(mode);
                    ShinyCharm.onSpawn(level, bird);
                    checkOilbirds(h, bird, drawn);
                    h.assertTrue(bird.mode() == mode, "marking preserves flight mode");
                }
                for (int raw = -1; raw <= 14; raw++) {
                    var tag = oilbirdSnapshot(h, bird);
                    var key = net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY;
                    var attachments = tag.getCompoundOrEmpty(key);
                    if (raw < 0) attachments.remove(ShinyCharm.COAT_KEY);
                    else attachments.putByte(ShinyCharm.COAT_KEY, (byte) raw);
                    tag.put(key, attachments);
                    var loaded = type.create(level, EntitySpawnReason.LOAD);
                    loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
                    loaded.setUUID(new UUID(0x4f494c42, hit ? 0 : 55000));
                    ShinyCharm.onSpawn(level, loaded);
                    checkOilbirds(h, loaded, raw);
                    h.assertFalse(loaded.claimFreshCoat(), "snapshot closes the draw");
                }
            } finally { bird.discard(); }
        }
        var bats = CaveColonyContent.BATS.create(level, EntitySpawnReason.NATURAL);
        bats.setUUID(new UUID(0x4f494c42, 55000));
        ShinyCharm.onSpawn(level, bats);
        h.assertTrue(!bats.claimFreshCoat() && !WildlifeMorphs.hasRoll(bats)
                && WildlifeMorphs.skinPalette(bats) == null && "base".equals(WildlifeJournal.form("bat_colony", bats)),
                "shared colony class leaves bats alone");
        h.succeed();
    }

    @GameTest
    public void plannedOilbirdFlocksReturnWithTheSameSpotsAcrossNewEntityIds(GameTestHelper h) {
        var level = h.getLevel();
        var home = center(h);
        var hall = new ColonyRoutes.Hall(1, 2, home, 8, .42, .11, .47, .25, 20, 117, 25);
        var route = new ColonyRoutes.Route(ColonyRoutes.Kind.OILBIRDS, hall, null,
                java.util.List.of(home, home.add(1, 0, 0)));
        for (int salt : new int[]{8, 1}) {
            for (long low : new long[]{0, 55000}) {
                var flock = CaveColonyContent.OILBIRDS.create(level, EntitySpawnReason.NATURAL);
                var id = new UUID(0x4f494c42, low);
                flock.setUUID(id);
                flock.place(new CaveFlight.Path(route), salt);
                h.assertTrue(flock.getUUID().equals(id) && flock.count() == 8 + salt
                        && flock.oilbirdCoatKey().equals(new UUID(salt, 1)), "same home, distinct entity");
                h.assertTrue(level.addFreshEntity(flock), "returning flight");
                try {
                    checkOilbirds(h, flock, salt == 8 ? 9 : 8);
                } finally { flock.discard(); }
            }
        }
        h.succeed();
    }

    @GameTest
    public void aardvarksKeepTheirFirstTailAcrossBurrowVisitsAndReloads(GameTestHelper h) {
        var level = h.getLevel();
        String id = "aardvark";
        for (boolean hit : new boolean[]{false, true}) {
            var animal = AardvarkContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            animal.snapTo(center(h));
            animal.setUUID(new UUID(0x41415244, hit ? 2000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(!animal.isBaby() && ShinyCharm.roll(animal.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(animal.getUUID()) == stored, "single adult model and fixed draw");
            checkFieldMark(h, id, animal, -1, false);
            for (int raw : new int[]{-1, 0, 1, 2, 3, 4, 5, 6, 7, 10, 11, 12, 13, 14}) {
                var old = (Aardvark) withOldCoat(h, animal, raw);
                ShinyCharm.onSpawn(level, old);
                h.assertFalse(old.claimFreshCoat(), "loaded aardvarks never draw a new tail");
                checkFieldMark(h, id, old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(animal), "admit aardvark");
            try {
                h.assertFalse(animal.claimFreshCoat(), "the first admission decides the tail");
                var den = animal.blockPosition().below();
                animal.keep(den);
                for (var pose : java.util.List.of(MobBehaviour.Doing.IDLE, MobBehaviour.Doing.DIG,
                        MobBehaviour.Doing.RAID, MobBehaviour.Doing.DEN)) {
                    animal.setDoing(pose);
                    ShinyCharm.onSpawn(level, animal);
                    checkFieldMark(h, id, animal, stored, hit);
                    h.assertTrue(animal.doing() == pose, "tail preserves action " + pose);
                }
                var saved = (Aardvark) reload(h, animal);
                h.assertTrue(den.equals(saved.kept()), "tail and den persist together");
                saved.setUUID(new UUID(0x41415244, hit ? 0 : 2000));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, id, saved, stored, hit);
                checkFieldMark(h, id, reload(h, saved), stored, hit);
            } finally { animal.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void crestedPorcupinesKeepOneRumpPatternAcrossDisplaysAndReloads(GameTestHelper h) {
        var level = h.getLevel();
        String id = "crested_porcupine";
        for (boolean hit : new boolean[]{false, true}) {
            var animal = PorcupineContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            animal.snapTo(center(h));
            animal.setUUID(new UUID(0x504f5243, hit ? 19000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(animal.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(animal.getUUID()) == stored, "fixed ordinary porcupine draw");
            checkFieldMark(h, id, animal, -1, false);
            for (int raw : new int[]{-1, 0, 1, 2, 3, 4, 5, 6, 7, 10, 11, 12, 13, 14}) {
                var old = (Porcupine) withOldCoat(h, animal, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, id, old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(animal), "admit crested porcupine");
            try {
                h.assertFalse(animal.claimFreshCoat(), "only first admission draws a stripe");
                for (var pose : Porcupine.Work.values()) {
                    animal.show(pose);
                    ShinyCharm.onSpawn(level, animal);
                    checkFieldMark(h, id, animal, stored, hit);
                    h.assertTrue(animal.work() == pose, "coat leaves porcupine behavior unchanged " + pose);
                }
                var saved = (Porcupine) reload(h, animal);
                h.assertTrue(saved.work() == Porcupine.Work.CALM, "transient display is not a saved marking");
                saved.setUUID(new UUID(0x504f5243, hit ? 1 : 8001));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, id, saved, stored, hit);
                checkFieldMark(h, id, reload(h, saved), stored, hit);
            } finally { animal.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void onlyNewKomodosDrawChestBarsOnce(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var dragon = KomodoContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            dragon.snapTo(center(h));
            dragon.setUUID(new UUID(0x4b4f4d4f, hit ? 2000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(dragon.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(dragon.getUUID()) == stored, "ordinary draw at rare UUID");
            checkFieldMark(h, "komodo_dragon", dragon, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, dragon, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "komodo_dragon", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(dragon), "admit Komodo");
            try {
                h.assertFalse(dragon.claimFreshCoat(), "admission consumed the only draw");
                checkFieldMark(h, "komodo_dragon", dragon, stored, hit);
                var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
                h.assertTrue(dragon.save(out), "serialize marked or plain Komodo");
                var tag = out.buildResult();
                long sated = level.getGameTime() + 2000;
                tag.putLong("KomodoSatedUntil", sated);
                var saved = KomodoContent.TYPE.create(level, EntitySpawnReason.LOAD);
                saved.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
                h.assertFalse(saved.claimFreshCoat(), "loading closed the draw");
                var again = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
                h.assertTrue(saved.save(again) && again.buildResult().getLongOr("KomodoSatedUntil", 0) == sated,
                        "retained feeding timer");
                saved.setUUID(new UUID(0x4b4f4d4f, hit ? 0 : 2000));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "komodo_dragon", saved, stored, hit);
            } finally { dragon.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void mallardSaddleSurvivesGrowthAndDoesNotReplaceEitherNativeSex(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var hen = DuckContent.DUCK.create(level, EntitySpawnReason.BREEDING);
            hen.snapTo(center(h));
            hen.setUUID(new UUID(0x4455434b, hit ? 9 : 1));
            hen.setMale(false);
            hen.setAge(-24000);
            var mate = new UUID(0x4455434b, 10);
            hen.setMate(mate);
            int stored = hit ? 9 : 8;
            h.assertTrue(!hen.drakePlumage() && ShinyCharm.freshFieldChoice(hen.getUUID()) == stored, "hen fixture");
            for (int raw = -1; raw <= 7; raw++) {
                var old = (Duck) withOldCoat(h, hen, raw);
                old.setAge(0);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "duck", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(hen), "admit duckling");
            try {
                h.assertFalse(hen.claimFreshCoat(), "admission consumed the draw");
                checkFieldMark(h, "duck", hen, stored, false);
                var saved = (Duck) reload(h, hen);
                h.assertTrue(saved.isBaby() && !saved.male() && mate.equals(saved.mate()), "retained native bird data");
                saved.setUUID(new UUID(0x4455434b, hit ? 1 : 9));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "duck", saved, stored, false);
                saved.setAge(0);
                checkFieldMark(h, "duck", reload(h, saved), stored, hit);
                saved.setUUID(new UUID(0x4455434b, 70));
                checkFieldMark(h, "duck", saved, stored, false);
            } finally { hen.discard(); }
        }
        for (boolean drake : new boolean[]{true, false}) for (boolean male : new boolean[]{true, false}) {
            if (!drake && !male) continue;
            var bird = DuckContent.DUCK.create(level, EntitySpawnReason.NATURAL);
            bird.setUUID(new UUID(0x4455434b, drake ? 70 : 45));
            bird.setMale(male);
            h.assertTrue(ShinyCharm.freshFieldChoice(bird.getUUID()) == 9, "otherwise a marked draw");
            ShinyCharm.onSpawn(level, bird);
            var saved = (Duck) reload(h, bird);
            h.assertTrue(saved.drakePlumage() == drake && saved.male() == male, "both native choices unchanged");
            checkFieldMark(h, "duck", saved, -1, false);
            saved.setMale(false);
            saved.setUUID(new UUID(0x4455434b, 9));
            ShinyCharm.onSpawn(level, saved);
            checkFieldMark(h, "duck", saved, -1, false);
        }
        h.succeed();
    }

    @GameTest
    public void onlyNewShoebillsDrawSpotsOnce(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var bird = ShoebillContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            bird.snapTo(center(h));
            bird.setUUID(new UUID(0x53484f45, hit ? 15000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(bird.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(bird.getUUID()) == stored, "ordinary draw at rare UUID");
            checkFieldMark(h, "shoebill", bird, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, bird, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "shoebill", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(bird), "admit shoebill");
            try {
                h.assertFalse(bird.claimFreshCoat(), "admission consumed the only draw");
                checkFieldMark(h, "shoebill", bird, stored, hit);
                var saved = reload(h, bird);
                saved.setUUID(new UUID(0x53484f45, hit ? 0 : 15000));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "shoebill", saved, stored, hit);
            } finally { bird.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void basiliskFlanksAreChosenOnceOnlyForNewAnimals(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var lizard = BasiliskContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            lizard.snapTo(center(h));
            lizard.setUUID(new UUID(0x42415349, hit ? 3000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(lizard.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(lizard.getUUID()) == stored, "ordinary draw at rare UUID");
            checkFieldMark(h, "common_basilisk", lizard, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, lizard, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "common_basilisk", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(lizard), "admit basilisk");
            try {
                h.assertFalse(lizard.claimFreshCoat(), "admission consumed the only draw");
                checkFieldMark(h, "common_basilisk", lizard, stored, hit);
                var saved = (Basilisk) reload(h, lizard);
                h.assertFalse(saved.claimFreshCoat(), "reload closed the draw");
                saved.setUUID(new UUID(0x42415349, hit ? 0 : 3000));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "common_basilisk", saved, stored, hit);
            } finally { lizard.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void mountainGoatsKeepOneDrawAndKidsShowItOnlyAfterGrowth(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean kid : new boolean[]{false, true}) for (boolean hit : new boolean[]{false, true}) {
            var goat = MountainGoatContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            goat.snapTo(center(h));
            goat.finalizeSpawn(level, level.getCurrentDifficultyAt(goat.blockPosition()), EntitySpawnReason.NATURAL, null);
            if (kid) {
                var mate = MountainGoatContent.TYPE.create(level, EntitySpawnReason.NATURAL);
                goat = (MountainGoat) goat.getBreedOffspring(level, mate);
                goat.snapTo(center(h));
                goat.setAge(-24000);
            }
            goat.setUUID(new UUID(0x474f4154, hit ? 39 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.freshFieldChoice(goat.getUUID()) == stored, "goat field draw");
            checkFieldMark(h, "mountain_goat", goat, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (MountainGoat) withOldCoat(h, goat, raw);
                old.setAge(0);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "mountain_goat", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(goat), "admit mountain goat");
            try {
                h.assertFalse(goat.claimFreshCoat(), "goat admission consumed its draw");
                checkFieldMark(h, "mountain_goat", goat, stored, hit && !kid);
                var saved = (MountainGoat) reload(h, goat);
                saved.setUUID(new UUID(0x474f4154, hit ? 0 : 39));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "mountain_goat", saved, stored, hit && !kid);
                saved.setAge(0);
                checkFieldMark(h, "mountain_goat", reload(h, saved), stored, hit);
            } finally { goat.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void ibexKeepOneShoulderPatternThroughGrowthAndReload(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var sire = CragLife.IBEX.create(level, EntitySpawnReason.NATURAL);
            var dam = CragLife.IBEX.create(level, EntitySpawnReason.NATURAL);
            int stored = hit ? 9 : 8;
            try {
                for (var adult : java.util.List.of(sire, dam)) {
                    boolean male = adult == sire;
                    adult.snapTo(center(h));
                    adult.getRandom().setSeed(male ? 0 : 1);
                    adult.finalizeSpawn(level, level.getCurrentDifficultyAt(adult.blockPosition()), EntitySpawnReason.NATURAL, null);
                    adult.setUUID(new UUID(0x49424558, male ? (hit ? 52000 : 0) : (hit ? 100000 : 1000)));
                    h.assertTrue(adult.male() == male && !adult.isBaby(), "natural ibex sex and age");
                    h.assertTrue(ShinyCharm.roll(adult.getUUID(), false) == 0
                            && ShinyCharm.freshFieldChoice(adult.getUUID()) == stored, "ordinary draw at rare UUID");
                    checkFieldMark(h, "ibex", adult, -1, false);
                    h.assertTrue(level.addFreshEntity(adult), "admit adult ibex");
                    checkFieldMark(h, "ibex", adult, stored, hit);
                    var loaded = (Ibex) reload(h, adult);
                    h.assertTrue(loaded.male() == male && !adult.claimFreshCoat() && !loaded.claimFreshCoat(),
                            "ibex sex and single draw survive reload");
                    checkFieldMark(h, "ibex", loaded, stored, hit);
                }
                // Give the kid the opposite draw from both parents.
                var kid = (Ibex) dam.getBreedOffspring(level, sire);
                kid.setBaby(true);
                kid.snapTo(center(h));
                kid.setUUID(new UUID(0x49424558, hit ? 2000 : 117000));
                checkFieldMark(h, "ibex", kid, -1, false);
                for (int raw = -1; raw <= 7; raw++) {
                    var old = (Ibex) withOldCoat(h, kid, raw);
                    old.setAge(0);
                    ShinyCharm.onSpawn(level, old);
                    checkFieldMark(h, "ibex", old, raw, false);
                }
                h.assertTrue(level.addFreshEntity(kid), "admit ibex kid");
                try {
                    int childCoat = hit ? 8 : 9;
                    checkFieldMark(h, "ibex", kid, childCoat, false);
                    var grown = (Ibex) reload(h, kid);
                    h.assertTrue(grown.isBaby() && !grown.claimFreshCoat(), "saved ibex kid keeps its draw");
                    checkFieldMark(h, "ibex", grown, childCoat, false);
                    grown.setAge(0);
                    grown.setUUID(new UUID(0x49424558, hit ? 117000 : 2000));
                    ShinyCharm.onSpawn(level, grown);
                    checkFieldMark(h, "ibex", reload(h, grown), childCoat, !hit);
                } finally { kid.discard(); }
            } finally {
                sire.discard();
                dam.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void mantisShrimpKeepTheirFirstSpotPatternAcrossStrikesAndReloads(GameTestHelper h) {
        var level = h.getLevel();
        String id = "peacock_mantis_shrimp";
        for (boolean hit : new boolean[]{false, true}) {
            var shrimp = MantisShrimpContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            shrimp.snapTo(center(h));
            shrimp.setUUID(new UUID(0x52454546, hit ? 3000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(shrimp.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(shrimp.getUUID()) == stored, "ordinary draw even at rare UUID");
            checkFieldMark(h, id, shrimp, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, shrimp, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, id, old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(shrimp), "admit mantis shrimp");
            try {
                h.assertFalse(shrimp.claimFreshCoat(), "admission consumed the draw");
                checkFieldMark(h, id, shrimp, stored, hit);
                shrimp.frame(28);
                checkFieldMark(h, id, shrimp, stored, hit);
                var saved = (MantisShrimp) reload(h, shrimp);
                h.assertFalse(saved.claimFreshCoat(), "no draw on reload");
                saved.setUUID(new UUID(0x52454546, hit ? 0 : 3000));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, id, saved, stored, hit);
            } finally { shrimp.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void canariesKeepOnePlumageDrawThroughGrowthAndReloads(GameTestHelper h) {
        var level = h.getLevel();
        String id = "canary";
        for (boolean hit : new boolean[]{false, true}) {
            var bird = CanaryContent.CANARY.create(level, EntitySpawnReason.NATURAL);
            bird.snapTo(center(h));
            bird.setUUID(new UUID(0x52454546, hit ? 3000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(bird.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(bird.getUUID()) == stored, "ordinary draw at rare UUID");
            checkFieldMark(h, id, bird, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, bird, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, id, old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(bird), "admit canary");
            try {
                h.assertFalse(bird.claimFreshCoat(), "admission consumed the roll");
                checkFieldMark(h, id, bird, stored, hit);
                var saved = (Canary) reload(h, bird);
                saved.setUUID(new UUID(0x52454546, hit ? 0 : 3000));
                saved.setMale(!bird.male());
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, id, saved, stored, hit);
                var chick = (Canary) bird.chick();
                chick.setBaby(true);
                chick.snapTo(center(h));
                chick.setUUID(new UUID(0x52454546, hit ? 1000 : 22000));
                h.assertTrue(level.addFreshEntity(chick), "admit hatchling");
                try {
                    int childCoat = hit ? 8 : 9;
                    checkFieldMark(h, id, chick, childCoat, false);
                    var grown = (Canary) reload(h, chick);
                    checkFieldMark(h, id, grown, childCoat, false);
                    grown.setAge(0);
                    ShinyCharm.onSpawn(level, grown);
                    h.assertFalse(grown.claimFreshCoat(), "adult keeps the chick draw");
                    checkFieldMark(h, id, grown, childCoat, !hit);
                    checkFieldMark(h, id, bird, stored, hit);
                } finally { chick.discard(); }
            } finally { bird.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void snowMonkeysKeepOneTuftDrawThroughGrowthAndReloads(GameTestHelper h) {
        var level = h.getLevel();
        String id = "snow_monkey";
        var mate = FaunaTwoContent.SNOW_MONKEY.create(level, EntitySpawnReason.NATURAL);
        for (boolean hit : new boolean[]{false, true}) {
            var monkey = FaunaTwoContent.SNOW_MONKEY.create(level, EntitySpawnReason.NATURAL);
            monkey.snapTo(center(h));
            monkey.setUUID(new UUID(0x52454546, hit ? 3000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(monkey.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(monkey.getUUID()) == stored, "ordinary draw at rare UUID");
            checkFieldMark(h, id, monkey, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, monkey, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, id, old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(monkey), "admit snow monkey");
            try {
                h.assertFalse(monkey.claimFreshCoat(), "admission consumed the roll");
                checkFieldMark(h, id, monkey, stored, hit);
                var saved = (SnowMonkey) reload(h, monkey);
                h.assertFalse(saved.claimFreshCoat(), "adult cannot reroll");
                saved.setUUID(new UUID(0x52454546, hit ? 0 : 3000));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, id, saved, stored, hit);
                var infant = (SnowMonkey) monkey.getBreedOffspring(level, mate);
                infant.setBaby(true);
                infant.snapTo(center(h));
                infant.setUUID(new UUID(0x52454546, hit ? 1000 : 22000));
                h.assertTrue(level.addFreshEntity(infant), "admit infant");
                try {
                    int childCoat = hit ? 8 : 9;
                    checkFieldMark(h, id, infant, childCoat, false);
                    var grown = (SnowMonkey) reload(h, infant);
                    checkFieldMark(h, id, grown, childCoat, false);
                    grown.setAge(0);
                    ShinyCharm.onSpawn(level, grown);
                    h.assertFalse(grown.claimFreshCoat(), "adult keeps the juvenile draw");
                    checkFieldMark(h, id, grown, childCoat, !hit);
                    checkFieldMark(h, id, monkey, stored, hit);
                } finally { infant.discard(); }
            } finally { monkey.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void onlyNewOarfishDrawSlantedBarsOnce(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var fish = OarfishContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            fish.snapTo(center(h));
            fish.setUUID(new UUID(0x4f415246, hit ? 10000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(fish.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(fish.getUUID()) == stored, "ordinary draw at rare UUID");
            checkFieldMark(h, "oarfish", fish, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, fish, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "oarfish", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(fish), "admit oarfish");
            try {
                h.assertFalse(fish.claimFreshCoat(), "admission consumed the only draw");
                checkFieldMark(h, "oarfish", fish, stored, hit);
                var saved = (Oarfish) reload(h, fish);
                h.assertFalse(saved.claimFreshCoat(), "reload closed the draw");
                saved.setUUID(new UUID(0x4f415246, hit ? 0 : 10000));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "oarfish", saved, stored, hit);
            } finally { fish.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void platypusesKeepTheirFirstBillPatternAcrossReloads(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var animal = PlatypusContent.PLATYPUS.create(level, EntitySpawnReason.NATURAL);
            animal.snapTo(center(h));
            animal.setUUID(new UUID(0x504c4154, hit ? 2000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(animal.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(animal.getUUID()) == stored, "independent bill draw");
            checkFieldMark(h, "platypus", animal, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, animal, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "platypus", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(animal), "admit platypus");
            try {
                h.assertFalse(animal.claimFreshCoat(), "admission consumed the only bill draw");
                checkFieldMark(h, "platypus", animal, stored, hit);
                var saved = reload(h, animal);
                saved.setUUID(new UUID(0x504c4154, hit ? 0 : 2000));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "platypus", saved, stored, hit);
            } finally { animal.discard(); }
        }
        h.succeed();
    }

    private static void checkBurrowingOwl(GameTestHelper h, BurrowingOwl owl, int stored) {
        checkFieldMark(h, "burrowing_owl", owl, stored, stored == 9 && !owl.isBaby());
    }

    static void duringOchreBath(GameTestHelper h, Vulture bird, Runnable check) {
        var level = h.getLevel();
        var iron = bird.blockPosition().below();
        var water = iron.south();
        var floor = level.getBlockState(iron);
        var edge = level.getBlockState(water);
        var bath = new VultureBath(bird);
        try {
            level.setBlock(iron, Blocks.IRON_ORE.defaultBlockState(), 18);
            level.setBlock(water, Blocks.WATER.defaultBlockState(), 18);
            bird.setOnGround(true);
            bird.updateStain();
            h.assertTrue(bird.stained() && bath.canUse(), "wet iron offers an ochre bath");
            bath.start();
            bath.tick();
            h.assertTrue(bird.bathing(), "vulture started bathing");
            check.run();
        } finally {
            bath.stop();
            level.setBlock(water, edge, 18);
            level.setBlock(iron, floor, 18);
        }
    }

    @GameTest
    public void vultureCollarsSurviveBathingAndReloadWithoutSavingOchre(GameTestHelper h) {
        var level = h.getLevel();
        String id = "bearded_vulture";
        var feet = h.absolutePos(new BlockPos(3, 19, 3)); // Clear wing room above the chamber.
        for (boolean hit : new boolean[]{false, true}) {
            var bird = VultureContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            bird.snapTo(Vec3.atBottomCenterOf(feet), 0, 0);
            bird.setUUID(new UUID(0x56554c54, hit ? 2000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(bird.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(bird.getUUID()) == stored, "independent vulture draw");
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, bird, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, id, old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(bird), "admit vulture");
            try {
                h.assertFalse(bird.claimFreshCoat(), "admission consumed the draw");
                checkFieldMark(h, id, bird, stored, hit);
                duringOchreBath(h, bird, () -> {
                    checkFieldMark(h, id, bird, stored, hit);
                    var copy = (Vulture) reload(h, bird);
                    copy.setUUID(new UUID(0x56554c54, hit ? 0 : 2000));
                    ShinyCharm.onSpawn(level, copy);
                    h.assertFalse(copy.stained() || copy.bathing(), "ochre and bathing are transient");
                    checkFieldMark(h, id, copy, stored, hit);
                    copy.setOnGround(true);
                    copy.updateStain();
                    h.assertTrue(copy.stained(), "landing samples wet iron again");
                    checkFieldMark(h, id, copy, stored, hit);
                });
                h.assertTrue(bird.stained() && !bird.bathing(), "ochre outlasts the bath");
                bird.setOnGround(false);
                bird.updateStain();
                bird.setOnGround(true);
                bird.updateStain();
                h.assertFalse(bird.stained(), "dry landing clears ochre");
                checkFieldMark(h, id, bird, stored, hit);
            } finally { bird.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void burrowingOwlSpotsAreDecidedAtBirthAndVisibleOnlyAsAdults(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var chick = FaunaTwoContent.BURROWING_OWL.create(level, EntitySpawnReason.BREEDING);
            chick.snapTo(center(h));
            chick.setAge(-24000);
            chick.setUUID(new UUID(0x42555252, hit ? 9000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(chick.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(chick.getUUID()) == stored, "independent owl draw");
            checkBurrowingOwl(h, chick, -1);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (BurrowingOwl) withOldCoat(h, chick, raw);
                ShinyCharm.onSpawn(level, old);
                checkBurrowingOwl(h, old, raw);
                old.setAge(0);
                ShinyCharm.onSpawn(level, old);
                checkBurrowingOwl(h, old, raw);
            }
            h.assertTrue(level.addFreshEntity(chick), "admit burrowing owl chick");
            try {
                checkBurrowingOwl(h, chick, stored);
                h.assertFalse(chick.claimFreshCoat(), "birth consumed the owl draw");
                var saved = (BurrowingOwl) reload(h, chick);
                saved.setUUID(new UUID(0x42555252, hit ? 0 : 9000));
                ShinyCharm.onSpawn(level, saved);
                h.assertTrue(saved.isBaby(), "reload before fledging");
                checkBurrowingOwl(h, saved, stored);
                saved.setAge(0);
                checkBurrowingOwl(h, saved, stored);
                checkBurrowingOwl(h, (BurrowingOwl) reload(h, saved), stored);
            } finally {
                chick.discard();
            }

            var adult = FaunaTwoContent.BURROWING_OWL.create(level, EntitySpawnReason.NATURAL);
            var at = center(h);
            adult.setUUID(new UUID(0x42555252, hit ? 38000 : 2000));
            SmallFaunaStock.prepare(adult, at.x, at.y, at.z, 0);
            adult.finalizeSpawn(level, level.getCurrentDifficultyAt(adult.blockPosition()), EntitySpawnReason.NATURAL, null);
            h.assertTrue(level.addFreshEntity(adult), "admit wild burrowing owl");
            try {
                h.assertTrue(!adult.isBaby() && !adult.shouldBeSaved(), "spots do not retain temporary wildlife");
                adult.setPersistenceRequired();
                checkBurrowingOwl(h, adult, stored);
            } finally {
                adult.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void manedWolfStockingsKeepOlderCoatsAndUseOneFreshDraw(GameTestHelper h) {
        var level = h.getLevel();
        for (int low : new int[]{4, 29, 77, 18000, 11001, 17002, 20003}) {
            var wolf = ManedWolfContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            wolf.snapTo(center(h));
            wolf.setUUID(new UUID(0x714752, low));
            wolf.finalizeSpawn(level, level.getCurrentDifficultyAt(wolf.blockPosition()), EntitySpawnReason.NATURAL, null);
            for (int oldByte = -1; oldByte < 8; oldByte++) {
                var old = withOldCoat(h, wolf, oldByte);
                ShinyCharm.onSpawn(level, old);
                boolean rare = oldByte == 3 || (oldByte < 0 || oldByte > 3) && low == 18000;
                h.assertTrue((rare ? "shiny" : "base").equals(WildlifeJournal.form("maned_wolf", old))
                        && RareCoat.present(old) == rare && WildlifeMorphs.skinPalette(old) == null,
                        "legacy wolf " + low + "/" + oldByte);
            }
            h.assertTrue(level.addFreshEntity(wolf), "new wolf admission");
            try {
                boolean hit = low == 29 || low == 77;
                boolean rare = low == 18000;
                String expected = rare ? "shiny" : hit ? "field_a" : "base";
                if (hit || low == 4)
                    h.assertTrue(savedFieldCoat(h, wolf) == (hit ? 9 : 8), "explicit hit or miss");
                var copy = reload(h, wolf);
                if (hit || low == 4) copy.setUUID(new UUID(0x714752, hit ? 4 : 29));
                for (var resident : java.util.List.of(wolf, copy)) {
                    ShinyCharm.onSpawn(level, resident);
                    h.assertTrue(expected.equals(WildlifeJournal.form("maned_wolf", resident))
                            && RareCoat.present(resident) == rare
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette("maned_wolf", expected),
                                WildlifeMorphs.skinPalette(resident)), "journal and coat " + low);
                }
            } finally {
                wolf.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void sableKitsKeepOrdinaryBirthMarksWithoutRerollingOldSables(GameTestHelper h) {
        var level = h.getLevel();
        for (int low : new int[]{4, 29, 18000, 11001}) {
            var animal = SmallFaunaContent.SABLE.create(level, EntitySpawnReason.BREEDING);
            animal.snapTo(center(h));
            animal.setAge(-24000);
            animal.setUUID(new UUID(0x714752, low));
            for (int raw = -1; raw < 8; raw++) {
                var old = withOldCoat(h, animal, raw);
                ShinyCharm.onSpawn(level, old);
                boolean silver = raw == 3 || (raw < 0 || raw > 3) && low == 18000;
                h.assertTrue((silver ? "shiny" : "base").equals(WildlifeJournal.form("sable", old))
                        && RareCoat.present(old) == silver, "old sable " + low + "/" + raw);
            }
            h.assertTrue(level.addFreshEntity(animal), "new sable");
            try {
                var grown = (Sable) reload(h, animal);
                grown.setAge(0);
                String expected = low == 29 ? "field_a" : low == 18000 ? "shiny" : "base";
                for (var resident : java.util.List.of(animal, grown)) {
                    ShinyCharm.onSpawn(level, resident);
                    h.assertTrue(expected.equals(WildlifeJournal.form("sable", resident))
                            && RareCoat.present(resident) == expected.equals("shiny")
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette("sable", expected),
                                WildlifeMorphs.skinPalette(resident)), "sable journal and skin " + low);
                    if (low == 4 || low == 29) {
                        h.assertTrue(savedFieldCoat(h, resident) == (low == 4 ? 8 : 9), "stored ordinary result");
                    }
                }
            } finally { animal.discard(); }
        }
        h.succeed();
    }

    static void checkHippoCoat(GameTestHelper h, Hippo hippo, int stored) {
        boolean rare = stored == 14;
        String form = rare ? "shiny" : stored == 9 ? "field_a" : "base";
        int decoded = rare ? ShinyCharm.SHINY : stored == 9 ? 9 : 0;
        h.assertTrue(WildlifeMorphs.eligible(hippo) && savedFieldCoat(h, hippo) == stored
                && ShinyCharm.coat(hippo) == decoded && RareCoat.present(hippo) == rare
                && form.equals(WildlifeJournal.form("hippo", hippo))
                && java.util.Objects.equals(WildlifeMorphs.skinPalette("hippo", form), WildlifeMorphs.skinPalette(hippo)),
                "hippo " + hippo.getUUID() + " calf=" + hippo.isBaby() + " stored=" + stored + " form=" + form);
    }

    @GameTest
    public void freckledHipposRequireANewDrawAndKeepItThroughGrowth(GameTestHelper h) {
        var level = h.getLevel();
        var type = HippoContent.HIPPO;
        var dam = type.create(level, EntitySpawnReason.NATURAL);
        var sire = type.create(level, EntitySpawnReason.NATURAL);
        for (boolean calf : new boolean[]{false, true}) {
            var hippo = calf ? (Hippo) dam.getBreedOffspring(level, sire)
                    : type.create(level, EntitySpawnReason.NATURAL);
            // Both win the natural roll. Only the adult would also draw Pink feet.
            hippo.setUUID(new UUID(0x48495050, calf ? 1000 : 0));
            hippo.setBaby(calf);
            if (calf) hippo.setParent(dam.getUUID());
            hippo.snapTo(center(h));
            checkHippoCoat(h, hippo, -1);
            for (int raw = -1; raw <= 13; raw++) {
                var old = (Hippo) withOldCoat(h, hippo, raw);
                ShinyCharm.onSpawn(level, old);
                checkHippoCoat(h, old, raw);
                old.setAge(0);
                checkHippoCoat(h, (Hippo) reload(h, old), raw);
            }
            h.assertTrue(level.addFreshEntity(hippo), "admit new hippo");
            try {
                h.assertFalse(hippo.claimFreshCoat(), "first admission consumed the hippo draw");
                checkHippoCoat(h, hippo, 14);
                var loaded = (Hippo) reload(h, hippo);
                h.assertTrue(loaded.isBaby() == calf && (!calf || dam.getUUID().equals(loaded.parent())),
                        "freckled calf retains age and parent");
                checkHippoCoat(h, loaded, 14);
                loaded.setUUID(new UUID(0x48495050, 4));
                loaded.setAge(0);
                ShinyCharm.onSpawn(level, loaded);
                var grown = (Hippo) reload(h, loaded);
                h.assertTrue(!grown.isBaby() && (!calf || dam.getUUID().equals(grown.parent())),
                        "growing up and changing UUID preserve the parent");
                checkHippoCoat(h, grown, 14);
            } finally { hippo.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void hippoAndReindeerDrawOnlyAtFirstAdmissionIncludingCalves(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        for (boolean hippo : new boolean[]{true, false}) {
            var type = hippo ? HippoContent.HIPPO : org.realisticworldgen.fabric.HerdContent.REINDEER;
            String id = hippo ? "hippo" : "reindeer";
            long high = hippo ? 0x48495050 : 0x5245494E;
            // Keep both ordinary hippo outcomes outside the natural and charm windows.
            var marked = new UUID(high, hippo ? 9004 : 28000);
            var plain = new UUID(high, hippo ? 4 : 0);
            for (boolean hit : new boolean[]{false, true}) {
                var adult = type.create(level, EntitySpawnReason.NATURAL);
                adult.setUUID(hit ? marked : plain);
                adult.snapTo(Vec3.atBottomCenterOf(at));
                adult.addTag(org.realisticworldgen.fabric.mob.LandStock.TAG);
                adult.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.NATURAL, null);
                adult.setAge(0);
                adult.setCustomName(net.minecraft.network.chat.Component.literal(hippo ? "Pink feet" : "White nose"));
                for (int raw : new int[]{-1, 0, 1, 2, 3, 4, 5, 6, 7, 10, 11}) {
                    var old = withOldCoat(h, adult, raw);
                    ShinyCharm.onSpawn(level, old);
                    h.assertTrue(savedFieldCoat(h, old) == raw && "base".equals(WildlifeJournal.form(id, old))
                            && !RareCoat.present(old) && WildlifeMorphs.skinPalette(old) == null, id + " resident " + raw);
                }
                try {
                    admitUngulate(h, adult, id, hit, hit ? plain : marked);
                    var mate = type.create(level, EntitySpawnReason.NATURAL);
                    var calf = adult.getBreedOffspring(level, mate);
                    calf.setUUID(new UUID(high, hippo ? (hit ? 5 : 11005) : (hit ? 1 : 12001)));
                    calf.setAge(-24000);
                    calf.snapTo(adult.position());
                    if (calf instanceof Hippo young) young.setParent(adult.getUUID());
                    try {
                        h.assertTrue(org.realisticworldgen.fabric.mob.LandStock.stocked(calf),
                                id + " offspring keeps stock tag");
                        if (hit) {
                            var oldCalf = (AgeableMob) withOldCoat(h, calf, -1);
                            oldCalf.setUUID(new UUID(high, hippo ? 50002 : 33003));
                            ShinyCharm.onSpawn(level, oldCalf);
                            oldCalf.setAge(0);
                            ShinyCharm.onSpawn(level, oldCalf);
                            h.assertTrue(savedFieldCoat(h, oldCalf) == -1
                                    && "base".equals(WildlifeJournal.form(id, oldCalf)), id + " resident calf");
                        }
                        long opposite = hippo ? (hit ? 0 : 1000) : (hit ? 33003 : 2);
                        admitUngulate(h, calf, id, !hit, new UUID(high, opposite));
                    } finally {
                        calf.discard();
                    }
                } finally {
                    adult.discard();
                }
            }
        }
        h.succeed();
    }

    private static void admitUngulate(GameTestHelper h, AgeableMob animal, String id, boolean hit, UUID opposite) {
        var level = h.getLevel();
        level.addFreshEntityWithPassengers(animal);
        h.assertTrue(level.getEntity(animal.getUUID()) == animal && WildlifeMorphs.eligible(animal) == (animal instanceof Hippo)
                && WildlifeMorphs.canRoll(animal), id + " admitted with expected rare eligibility");
        h.assertTrue(!((ShinyCharm.FreshFieldHost) animal).claimFreshCoat(), id + " consumed first draw");
        var loaded = (AgeableMob) reload(h, animal);
        h.assertTrue(animal.isBaby() == loaded.isBaby(), id + " age retained");
        if (animal instanceof org.realisticworldgen.fabric.Reindeer deer)
            h.assertTrue(deer.antlered() == ((org.realisticworldgen.fabric.Reindeer) loaded).antlered(), "antlers");
        if (animal instanceof Hippo young && animal.isBaby())
            h.assertTrue(young.parent().equals(((Hippo) loaded).parent()), "hippo parent retained");
        loaded.setUUID(opposite);
        loaded.setAge(0);
        for (var resident : java.util.List.of(animal, loaded, reload(h, loaded))) {
            ShinyCharm.onSpawn(level, resident);
            String form = hit ? "field_a" : "base";
            h.assertTrue(savedFieldCoat(h, resident) == (hit ? 9 : 8) && !RareCoat.present(resident)
                    && form.equals(WildlifeJournal.form(id, resident))
                    && java.util.Objects.equals(WildlifeMorphs.skinPalette(id, form), WildlifeMorphs.skinPalette(resident)),
                    id + " kept " + form);
        }
    }

    @GameTest
    public void hedgehogsKeepTheirOwnBrowWhenTamedOrGrown(GameTestHelper h) {
        var level = h.getLevel();
        var at = center(h);
        var owner = h.makeMockPlayer(GameType.SURVIVAL);
        for (boolean kit : new boolean[]{false, true}) for (boolean hit : new boolean[]{false, true}) {
            var hog = FaunaTwoContent.HEDGEHOG.create(level,
                    kit ? EntitySpawnReason.BREEDING : EntitySpawnReason.NATURAL);
            hog.snapTo(at);
            hog.setUUID(new UUID(0x714752, hit ? 18000 : 4));
            if (kit) {
                hog.tame(owner);
                hog.setAge(-24000);
            }
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, hog, raw);
                ShinyCharm.onSpawn(level, old);
                h.assertTrue(savedFieldCoat(h, old) == raw && WildlifeMorphs.skinPalette(old) == null
                        && "base".equals(WildlifeJournal.form("hedgehog", old)), "legacy hedgehog " + raw);
            }
            if (!kit) SmallFaunaStock.prepare(hog, at.x, at.y, at.z, 0);
            h.assertTrue(level.addFreshEntity(hog), "admit hedgehog");
            try {
                String expected = hit ? "field_a" : "base";
                h.assertTrue(!hog.claimFreshCoat() && !WildlifeMorphs.eligible(hog)
                        && expected.equals(WildlifeJournal.form("hedgehog", hog)), "ordinary at admission");
                if (!kit) {
                    h.assertTrue(hog.stocked() && !hog.shouldBeSaved(), "stock lifetime unchanged");
                    hog.tame(owner);
                }
                h.assertTrue(!hog.stocked() && hog.shouldBeSaved(), "persistent pet");
                var loaded = (Hedgehog) reload(h, hog);
                h.assertTrue(loaded.isTame() && loaded.isBaby() == kit, "pet survives save");
                loaded.setAge(0);
                loaded.setUUID(new UUID(0x714752, hit ? 4 : 18000));
                for (var resident : java.util.List.of(hog, loaded, reload(h, loaded))) {
                    ShinyCharm.onSpawn(level, resident);
                    h.assertTrue(savedFieldCoat(h, resident) == (hit ? 9 : 8)
                            && expected.equals(WildlifeJournal.form("hedgehog", resident))
                            && !RareCoat.present(resident)
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette("hedgehog", expected),
                                WildlifeMorphs.skinPalette(resident)), "same coat after taming and growth");
                }
            } finally { hog.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void lyrebirdKeepsOneTailPatternAcrossReloads(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var bird = LyrebirdContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            bird.snapTo(center(h));
            bird.setUUID(new UUID(0x714752, hit ? 18000 : 4));
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, bird, raw);
                ShinyCharm.onSpawn(level, old);
                h.assertTrue(savedFieldCoat(h, old) == raw && WildlifeMorphs.skinPalette(old) == null
                        && "base".equals(WildlifeJournal.form("superb_lyrebird", old)), "legacy train " + raw);
            }
            h.assertTrue(level.addFreshEntity(bird), "admit lyrebird");
            try {
                String expected = hit ? "field_a" : "base";
                h.assertTrue(!bird.claimFreshCoat() && !WildlifeMorphs.eligible(bird)
                        && expected.equals(WildlifeJournal.form("superb_lyrebird", bird)), "one fresh roll");
                var loaded = reload(h, bird);
                loaded.setUUID(new UUID(0x714752, hit ? 4 : 18000));
                for (var resident : java.util.List.of(bird, loaded, reload(h, loaded))) {
                    ShinyCharm.onSpawn(level, resident);
                    h.assertTrue(savedFieldCoat(h, resident) == (hit ? 9 : 8)
                            && expected.equals(WildlifeJournal.form("superb_lyrebird", resident))
                            && !RareCoat.present(resident)
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette("superb_lyrebird", expected),
                                WildlifeMorphs.skinPalette(resident)), "retain pattern on reload");
                }
            } finally { bird.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void desertTortoiseKeepsItsShellOnGrowthAndReload(GameTestHelper h) {
        var level = h.getLevel();
        var at = center(h);
        for (boolean young : new boolean[]{false, true}) for (boolean hit : new boolean[]{false, true}) {
            var tortoise = DesertTortoiseContent.DESERT_TORTOISE.create(level,
                    young ? EntitySpawnReason.BREEDING : EntitySpawnReason.NATURAL);
            tortoise.snapTo(at);
            tortoise.setUUID(new UUID(0x714752, hit ? 18000 : 4));
            if (young) tortoise.setAge(-24000);
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, tortoise, raw);
                ShinyCharm.onSpawn(level, old);
                h.assertTrue(savedFieldCoat(h, old) == raw && WildlifeMorphs.skinPalette(old) == null
                        && "base".equals(WildlifeJournal.form("desert_tortoise", old)), "legacy shell " + raw);
            }
            h.assertTrue(level.addFreshEntity(tortoise), "admit tortoise");
            try {
                String expected = hit ? "field_a" : "base";
                h.assertTrue(!tortoise.claimFreshCoat() && !WildlifeMorphs.eligible(tortoise)
                        && expected.equals(WildlifeJournal.form("desert_tortoise", tortoise)), "once on admission");
                var loaded = (DesertTortoise) reload(h, tortoise);
                h.assertTrue(loaded.isBaby() == young && loaded.male() == tortoise.male(), "preserve body");
                loaded.setAge(0);
                loaded.setUUID(new UUID(0x714752, hit ? 4 : 18000));
                for (var resident : java.util.List.of(tortoise, loaded, reload(h, loaded))) {
                    ShinyCharm.onSpawn(level, resident);
                    h.assertTrue(savedFieldCoat(h, resident) == (hit ? 9 : 8)
                            && expected.equals(WildlifeJournal.form("desert_tortoise", resident))
                            && !RareCoat.present(resident)
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette("desert_tortoise", expected),
                                WildlifeMorphs.skinPalette(resident)), "same shell on growth and reload");
                }
            } finally { tortoise.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void freshChameleonKeepsOneFieldIdentityThroughEveryState(GameTestHelper h) {
        String id = "dwarf_chameleon";
        var level = h.getLevel();
        for (int low : new int[]{9, 11}) {
            var animal = FaunaTwoContent.DWARF_CHAMELEON.create(level, EntitySpawnReason.NATURAL);
            animal.snapTo(center(h), 0, 0);
            animal.setUUID(new UUID(0x7123, low));
            boolean win = low == 9;
            int expected = win ? 9 : 8;
            String form = win ? "field_a" : "base";
            h.assertTrue(ShinyCharm.freshFieldChoice(animal.getUUID()) == expected, "fixed ordinary draw");
            for (int old = -1; old <= 3; old++) {
                var resident = withOldCoat(h, animal, old);
                ShinyCharm.onSpawn(level, resident);
                h.assertTrue(savedFieldCoat(h, resident) == old && !RareCoat.present(resident)
                        && WildlifeMorphs.skinPalette(resident) == null
                        && "base".equals(WildlifeJournal.form(id, resident)), "preserve old value " + old);
            }
            h.assertTrue(level.addFreshEntity(animal), "fresh admission");
            try {
                h.assertTrue(savedFieldCoat(h, animal) == expected, "save hits and misses");
                var loaded = (DwarfChameleon) reload(h, animal);
                ShinyCharm.onSpawn(level, loaded);
                for (var state : DwarfChameleon.Skin.values()) {
                    loaded.setSkin(state);
                    h.assertTrue(loaded.skin() == state && savedFieldCoat(h, loaded) == expected
                            && !RareCoat.present(loaded) && form.equals(WildlifeJournal.form(id, loaded))
                            && java.util.Objects.equals(WildlifeMorphs.palette(id, form), WildlifeMorphs.palette(loaded)),
                            "independent of " + state);
                }
            } finally {
                animal.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void onlyFreshBarnOwlsCanGainARufousBreastInAMeadow(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var chunk = level.getChunkAt(pos);
        var section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
        var original = section.copy();
        var biomes = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var meadow = biomes.getOrThrow(net.minecraft.world.level.biome.Biomes.MEADOW);
        var plains = biomes.getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS);
        h.assertTrue(meadow.value().getBaseTemperature() < plains.value().getBaseTemperature(), "cooler meadow");
        var chick = HuntingOwls.BARN.create(level, EntitySpawnReason.BREEDING);
        chick.snapTo(Vec3.atBottomCenterOf(pos));
        chick.setAge(-24000);
        chick.setUUID(new UUID(77 ^ 3, 77));
        try {
            section.fillBiome((x, y, z) -> plains, 0, 0, 0);
            var visitor = HuntingOwls.BARN.create(level, EntitySpawnReason.NATURAL);
            visitor.snapTo(Vec3.atBottomCenterOf(pos));
            visitor.setUUID(new UUID(77 ^ 2, 77));
            ShinyCharm.onSpawn(level, visitor);
            section.fillBiome((x, y, z) -> meadow, 0, 0, 0);
            ShinyCharm.onSpawn(level, visitor);
            h.assertTrue(savedFieldCoat(h, visitor) == -1 && "base".equals(WildlifeJournal.form("barn_owl", visitor)),
                    "moving into a meadow cannot reroll an unmarked bird");
            for (int raw : new int[]{-1, 0, 1, 2, 3}) {
                var old = withOldCoat(h, chick, raw);
                String prior = WildlifeJournal.form("barn_owl", old);
                ShinyCharm.onSpawn(level, old);
                h.assertTrue(savedFieldCoat(h, old) == raw && prior.equals(WildlifeJournal.form("barn_owl", old)),
                        "old barn owl " + raw);
            }
            h.assertTrue(level.addFreshEntity(chick), "admit barn owl chick");
            h.assertTrue(chick.isBaby() && savedFieldCoat(h, chick) == 1 && !RareCoat.present(chick)
                    && "warm".equals(WildlifeJournal.form("barn_owl", chick)), "local marking visible at birth");
            section.fillBiome((x, y, z) -> plains, 0, 0, 0);
            chick.setAge(0);
            var adult = reload(h, chick);
            ShinyCharm.onSpawn(level, adult);
            h.assertTrue(savedFieldCoat(h, adult) == 1 && !WildlifeMorphs.eligible(adult)
                    && "barn_owl.warm".equals(WildlifeMorphs.skinPalette(adult).design())
                    && "warm".equals(WildlifeJournal.form("barn_owl", adult)), "rufous adult in plains");
        } finally {
            chick.discard();
            section.fillBiome(original::getBiome, 0, 0, 0);
        }
        h.succeed();
    }

    @GameTest
    public void onlyNewSnowyOwlsDrawBarsAndBarnOwlsKeepBothPatterns(GameTestHelper h) {
        var level = h.getLevel();
        String id = "snowy_owl";
        for (boolean hit : new boolean[]{false, true}) {
            var owl = HuntingOwls.SNOWY.create(level, EntitySpawnReason.BREEDING);
            owl.snapTo(center(h));
            owl.setAge(-24000);
            owl.setUUID(new UUID(0x47484152, hit ? 17000 : 0));
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, owl, raw);
                ShinyCharm.onSpawn(level, old);
                h.assertTrue(savedFieldCoat(h, old) == raw && "base".equals(WildlifeJournal.form(id, old))
                        && WildlifeMorphs.skinPalette(old) == null && !RareCoat.present(old), "old owl " + raw);
            }
            h.assertTrue(level.addFreshEntity(owl), "admit chick");
            try {
                String form = hit ? "field_a" : "base";
                var adult = (HuntingOwl) reload(h, owl);
                adult.setAge(0);
                adult.setUUID(new UUID(0x47484152, hit ? 0 : 17000));
                for (var resident : java.util.List.of(owl, adult)) {
                    ShinyCharm.onSpawn(level, resident);
                    h.assertTrue(savedFieldCoat(h, resident) == (hit ? 9 : 8)
                            && form.equals(WildlifeJournal.form(id, resident))
                            && !RareCoat.present(resident) && !WildlifeMorphs.eligible(resident)
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette(id, form),
                                WildlifeMorphs.skinPalette(resident)), "fixed snowy owl " + form);
                }
            } finally { owl.discard(); }
        }
        for (int slot : new int[]{0, 1, 2}) {
            var barn = HuntingOwls.BARN.create(level, EntitySpawnReason.NATURAL);
            barn.setUUID(new UUID(0, new int[]{5, 75, 95}[slot]));
            String form = java.util.List.of("base", "warm", "pale").get(slot);
            ShinyCharm.onSpawn(level, barn);
            h.assertTrue(savedFieldCoat(h, barn) == -1 && form.equals(WildlifeJournal.form("barn_owl", barn))
                    && form.equals(WildlifeJournal.form("barn_owl", reload(h, barn))), "barn owl " + form);
        }
        h.succeed();
    }

    @GameTest
    public void rhinosKeepOneDrawAndCalvesShowItOnlyAfterGrowth(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean calf : new boolean[]{false, true}) for (boolean hit : new boolean[]{false, true}) {
            var rhino = RhinoContent.WHITE_RHINOCEROS.create(level, EntitySpawnReason.NATURAL);
            rhino.snapTo(center(h));
            rhino.finalizeSpawn(level, level.getCurrentDifficultyAt(rhino.blockPosition()), EntitySpawnReason.NATURAL, null);
            if (calf) {
                var mate = RhinoContent.WHITE_RHINOCEROS.create(level, EntitySpawnReason.NATURAL);
                rhino = (WhiteRhinoceros) rhino.getBreedOffspring(level, mate);
                rhino.snapTo(center(h));
                rhino.setAge(-24000);
            }
            rhino.setUUID(new UUID(0x5248494e, hit ? 4 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.freshFieldChoice(rhino.getUUID()) == stored, "rhino field draw");
            checkFieldMark(h, "white_rhinoceros", rhino, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (WhiteRhinoceros) withOldCoat(h, rhino, raw);
                old.setAge(0);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "white_rhinoceros", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(rhino), "admit rhino");
            try {
                h.assertFalse(rhino.claimFreshCoat(), "rhino admission consumed its draw");
                checkFieldMark(h, "white_rhinoceros", rhino, stored, hit && !calf);
                var saved = (WhiteRhinoceros) reload(h, rhino);
                saved.setUUID(new UUID(0x5248494e, hit ? 0 : 4));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "white_rhinoceros", saved, stored, hit && !calf);
                saved.setAge(0);
                checkFieldMark(h, "white_rhinoceros", reload(h, saved), stored, hit);
            } finally { rhino.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void elephantKeepOneDrawAndCalvesShowItOnlyAfterGrowth(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean calf : new boolean[]{false, true}) for (boolean hit : new boolean[]{false, true}) {
            var elephant = ElephantContent.ELEPHANT.create(level, EntitySpawnReason.NATURAL);
            elephant.snapTo(center(h));
            elephant.finalizeSpawn(level, level.getCurrentDifficultyAt(elephant.blockPosition()), EntitySpawnReason.NATURAL, null);
            if (calf) {
                var mate = ElephantContent.ELEPHANT.create(level, EntitySpawnReason.NATURAL);
                elephant = (Elephant) elephant.getBreedOffspring(level, mate);
                elephant.snapTo(center(h));
                elephant.setAge(-24000);
            }
            elephant.setUUID(new UUID(0x454c4550, hit ? 5000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(elephant.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(elephant.getUUID()) == stored, "ordinary elephant draw at rare UUID");
            checkFieldMark(h, "elephant", elephant, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (Elephant) withOldCoat(h, elephant, raw);
                old.setAge(0);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "elephant", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(elephant), "admit elephant");
            try {
                h.assertFalse(elephant.claimFreshCoat(), "elephant admission consumed its draw");
                checkFieldMark(h, "elephant", elephant, stored, hit && !calf);
                var saved = (Elephant) reload(h, elephant);
                h.assertFalse(saved.claimFreshCoat(), "saved elephant cannot draw again");
                h.assertTrue(saved.male() == elephant.male(), "saved elephant sex");
                saved.setUUID(new UUID(0x454c4550, hit ? 0 : 5000));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "elephant", saved, stored, hit && !calf);
                saved.setAge(0);
                checkFieldMark(h, "elephant", reload(h, saved), stored, hit);
            } finally { elephant.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void bisonKeepOneDrawAndCalvesShowItOnlyAfterGrowth(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean calf : new boolean[]{false, true}) for (boolean hit : new boolean[]{false, true}) {
            var bison = BisonContent.BISON.create(level, EntitySpawnReason.NATURAL);
            bison.snapTo(center(h));
            bison.finalizeSpawn(level, level.getCurrentDifficultyAt(bison.blockPosition()), EntitySpawnReason.NATURAL, null);
            if (calf) {
                var mate = BisonContent.BISON.create(level, EntitySpawnReason.NATURAL);
                bison = (Bison) bison.getBreedOffspring(level, mate);
                bison.snapTo(center(h));
                bison.setAge(-24000);
            }
            bison.setUUID(new UUID(0x4249534f, hit ? 15 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.freshFieldChoice(bison.getUUID()) == stored, "bison field draw");
            checkFieldMark(h, "bison", bison, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (Bison) withOldCoat(h, bison, raw);
                old.setAge(0);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "bison", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(bison), "admit bison");
            try {
                h.assertFalse(bison.claimFreshCoat(), "bison admission consumed its draw");
                checkFieldMark(h, "bison", bison, stored, hit && !calf);
                var saved = (Bison) reload(h, bison);
                h.assertTrue(saved.male() == bison.male(), "saved bison sex");
                saved.setUUID(new UUID(0x4249534f, hit ? 0 : 15));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "bison", saved, stored, hit && !calf);
                saved.setAge(0);
                checkFieldMark(h, "bison", reload(h, saved), stored, hit);
            } finally { bison.discard(); }
        }
        h.succeed();
    }


    @GameTest
    public void rhinoJournalFollowsOnlyTheVisibleCoat(GameTestHelper h) {
        var level = h.getLevel();
        var watcher = h.makeMockServerPlayerInLevel();
        watcher.setGameMode(GameType.SURVIVAL);
        var eyeLine = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 1)));
        watcher.snapTo(eyeLine, 0, 0);
        watcher.setYHeadRot(0);
        watcher.yHeadRotO = 0;
        var book = level.getServer().getAdvancements().get(
                net.minecraft.resources.Identifier.parse("realistic_worldgen:wildlife/field_guide_v2"));
        var journal = watcher.getAdvancements();
        var progress = journal.getOrStartProgress(book);
        var base = progress.getCriterion("white_rhinoceros.base");
        var fold = progress.getCriterion("white_rhinoceros.field_a");
        var calf = RhinoContent.WHITE_RHINOCEROS.create(level, EntitySpawnReason.BREEDING);
        calf.setAge(-24000);
        calf.setUUID(new UUID(0x5248494e, 31));
        calf.snapTo(eyeLine.add(0, watcher.getEyeHeight() - .4, 3));
        h.assertTrue(level.addFreshEntity(calf), "admit marked calf");
        try {
            checkFieldMark(h, "white_rhinoceros", calf, 9, false);
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(base.isDone() && !fold.isDone(), "calf earns only the original");
            var first = base.getObtained();
            calf.setAge(0);
            checkFieldMark(h, "white_rhinoceros", calf, 9, true);
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(fold.isDone(), "grown rhino earns its own folds");
            var discovered = fold.getObtained();
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(first.equals(base.getObtained()) && discovered.equals(fold.getObtained())
                    && !journal.award(book, "white_rhinoceros.field_a"), "one award per visible coat");
        } finally { calf.discard(); }
        h.succeed();
    }

    @GameTest
    public void elephantJournalFollowsOnlyTheVisibleCoat(GameTestHelper h) {
        var level = h.getLevel();
        var watcher = h.makeMockServerPlayerInLevel();
        watcher.setGameMode(GameType.SURVIVAL);
        var eyeLine = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 1)));
        watcher.snapTo(eyeLine, 0, 0);
        watcher.setYHeadRot(0);
        watcher.yHeadRotO = 0;
        var book = level.getServer().getAdvancements().get(
                net.minecraft.resources.Identifier.parse("realistic_worldgen:wildlife/field_guide_v2"));
        var journal = watcher.getAdvancements();
        var progress = journal.getOrStartProgress(book);
        var base = progress.getCriterion("elephant.base");
        var veins = progress.getCriterion("elephant.field_a");
        var calf = ElephantContent.ELEPHANT.create(level, EntitySpawnReason.BREEDING);
        calf.setAge(-24000);
        calf.setUUID(new UUID(0x454c4550, 7000));
        calf.snapTo(eyeLine.add(0, watcher.getEyeHeight() - Elephant.EYES * Elephant.CALF_SCALE, 3));
        h.assertTrue(level.addFreshEntity(calf), "admit marked calf");
        try {
            checkFieldMark(h, "elephant", calf, 9, false);
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(base.isDone() && !veins.isDone(), "calf earns only the original");
            var first = base.getObtained();
            calf.setAge(0);
            calf.snapTo(eyeLine.add(0, watcher.getEyeHeight() - calf.getEyeHeight(), 3));
            checkFieldMark(h, "elephant", calf, 9, true);
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(veins.isDone(), "grown elephant earns its own veins");
            var discovered = veins.getObtained();
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(first.equals(base.getObtained()) && discovered.equals(veins.getObtained())
                    && !journal.award(book, "elephant.field_a"), "one award per visible coat");
        } finally { calf.discard(); }
        h.succeed();
    }

    @GameTest
    public void bisonJournalFollowsOnlyTheVisibleCoat(GameTestHelper h) {
        var level = h.getLevel();
        var watcher = h.makeMockServerPlayerInLevel();
        watcher.setGameMode(GameType.SURVIVAL);
        var eyeLine = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 1)));
        watcher.snapTo(eyeLine, 0, 0);
        watcher.setYHeadRot(0);
        watcher.yHeadRotO = 0;
        var book = level.getServer().getAdvancements().get(
                net.minecraft.resources.Identifier.parse("realistic_worldgen:wildlife/field_guide_v2"));
        var journal = watcher.getAdvancements();
        var progress = journal.getOrStartProgress(book);
        var base = progress.getCriterion("bison.base");
        var cape = progress.getCriterion("bison.field_a");
        var calf = BisonContent.BISON.create(level, EntitySpawnReason.BREEDING);
        calf.setAge(-24000);
        calf.setUUID(new UUID(0x4249534f, 55));
        calf.snapTo(eyeLine.add(0, watcher.getEyeHeight() - .4, 3));
        h.assertTrue(level.addFreshEntity(calf), "admit marked calf");
        try {
            checkFieldMark(h, "bison", calf, 9, false);
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(base.isDone() && !cape.isDone(), "calf earns only the original");
            var first = base.getObtained();
            calf.setAge(0);
            checkFieldMark(h, "bison", calf, 9, true);
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(cape.isDone(), "grown bison earns its own cape");
            var discovered = cape.getObtained();
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(first.equals(base.getObtained()) && discovered.equals(cape.getObtained())
                    && !journal.award(book, "bison.field_a"), "one award per visible coat");
        } finally { calf.discard(); }
        h.succeed();
    }

    @GameTest
    public void molesKeepOneDrawWithoutChangingStockLifetime(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var mole = MoleContent.MOLE.create(level, EntitySpawnReason.NATURAL);
            mole.snapTo(center(h));
            mole.finalizeSpawn(level, level.getCurrentDifficultyAt(mole.blockPosition()), EntitySpawnReason.NATURAL, null);
            mole.setUUID(new UUID(0x4d4f4c45, hit ? 8 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.freshFieldChoice(mole.getUUID()) == stored, "mole field draw");
            checkFieldMark(h, "mole", mole, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (Mole) withOldCoat(h, mole, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "mole", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(mole), "admit mole");
            try {
                h.assertFalse(mole.claimFreshCoat(), "mole admission consumed its draw");
                checkFieldMark(h, "mole", mole, stored, hit);
                var saved = (Mole) reload(h, mole);
                saved.setUUID(new UUID(0x4d4f4c45, hit ? 0 : 8));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "mole", saved, stored, hit);
                mole.setStocked(true);
                h.assertFalse(mole.shouldBeSaved(), "a marking never pins temporary stock");
                mole.setPersistenceRequired();
                h.assertTrue(mole.shouldBeSaved(), "persistent mole is saved");
                checkFieldMark(h, "mole", reload(h, mole), stored, hit);
                checkFieldMark(h, "mole", reload(h, saved), stored, hit);
            } finally { mole.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void moleJournalFollowsOnlyTheVisibleCoat(GameTestHelper h) {
        var level = h.getLevel();
        var watcher = h.makeMockServerPlayerInLevel();
        watcher.setGameMode(GameType.SURVIVAL);
        var eyeLine = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 1)));
        watcher.snapTo(eyeLine, 0, 0);
        watcher.setYHeadRot(0);
        watcher.yHeadRotO = 0;
        var book = level.getServer().getAdvancements().get(
                net.minecraft.resources.Identifier.parse("realistic_worldgen:wildlife/field_guide_v2"));
        var journal = watcher.getAdvancements();
        var progress = journal.getOrStartProgress(book);
        var base = progress.getCriterion("mole.base");
        var streak = progress.getCriterion("mole.field_a");
        var mole = MoleContent.MOLE.create(level, EntitySpawnReason.NATURAL);
        mole.setUUID(new UUID(0x4d4f4c45, 19));
        mole.snapTo(eyeLine.add(0, watcher.getEyeHeight() - .10, 4));
        mole.setStocked(true);
        h.assertTrue(level.addFreshEntity(mole), "admit stocked mole");
        try {
            h.assertFalse(mole.shouldBeSaved(), "short-lived mole");
            h.assertTrue("field_a".equals(WildlifeJournal.form("mole", mole)), "stock receives a draw");
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(!base.isDone() && streak.isDone(), "credit only the streak");
            var discovered = streak.getObtained();
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(!base.isDone() && discovered.equals(streak.getObtained())
                    && !journal.award(book, "mole.field_a"), "one award per visible coat");
        } finally { mole.discard(); }
        h.succeed();
    }

    @GameTest
    public void snowshoeHaresKeepOneDrawAcrossGrowthAndSeasonalFur(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var hare = SnowshoeHareContent.SNOWSHOE_HARE.create(level, EntitySpawnReason.NATURAL);
            hare.snapTo(center(h));
            hare.finalizeSpawn(level, level.getCurrentDifficultyAt(hare.blockPosition()), EntitySpawnReason.NATURAL, null);
            hare.setUUID(new UUID(0x48415245, hit ? 6 : 0));
            hare.setAge(0);
            hare.wearCoat(Coat.SUMMER);
            int stored = hit ? 9 : 8;
            checkFieldMark(h, "snowshoe_hare", hare, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (SnowshoeHare) withOldCoat(h, hare, raw);
                ShinyCharm.onSpawn(level, old);
                old.wearCoat(Coat.SUMMER);
                checkFieldMark(h, "snowshoe_hare", old, raw, false);
            }
            hare.setAge(-24000);
            h.assertTrue(level.addFreshEntity(hare), "admit leveret");
            try {
                h.assertFalse(hare.claimFreshCoat(), "no second draw");
                checkFieldMark(h, "snowshoe_hare", hare, stored, false);
                var saved = (SnowshoeHare) reload(h, hare);
                saved.setUUID(new UUID(0x48415245, hit ? 0 : 6));
                ShinyCharm.onSpawn(level, saved);
                h.assertTrue(saved.isBaby(), "restored leveret");
                checkFieldMark(h, "snowshoe_hare", saved, stored, false);
                saved.setAge(0);
                for (var coat : java.util.List.of(Coat.SUMMER, Coat.MOULT, Coat.WINTER, Coat.MOULT, Coat.SUMMER)) {
                    saved.wearCoat(coat);
                    checkFieldMark(h, "snowshoe_hare", saved, stored, hit && coat != Coat.WINTER);
                }
                checkFieldMark(h, "snowshoe_hare", reload(h, saved), stored, hit);
            } finally { hare.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void snowshoeJournalWaitsForTheVisibleBlaze(GameTestHelper h) {
        var level = h.getLevel();
        var watcher = h.makeMockServerPlayerInLevel();
        watcher.setGameMode(GameType.SURVIVAL);
        var eyeLine = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 1)));
        watcher.snapTo(eyeLine, 0, 0);
        watcher.setYHeadRot(0);
        watcher.yHeadRotO = 0;
        var book = level.getServer().getAdvancements().get(
                net.minecraft.resources.Identifier.parse("realistic_worldgen:wildlife/field_guide_v2"));
        var journal = watcher.getAdvancements();
        var progress = journal.getOrStartProgress(book);
        var base = progress.getCriterion("snowshoe_hare.base");
        var blaze = progress.getCriterion("snowshoe_hare.field_a");
        var hare = SnowshoeHareContent.SNOWSHOE_HARE.create(level, EntitySpawnReason.NATURAL);
        hare.setUUID(new UUID(0x48415245, 28));
        hare.snapTo(eyeLine.add(0, watcher.getEyeHeight() - .10, 4));
        hare.wearCoat(Coat.WINTER);
        h.assertTrue(level.addFreshEntity(hare), "admit winter hare");
        try {
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(base.isDone() && !blaze.isDone(), "winter only shows the base");
            hare.wearCoat(Coat.MOULT);
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(blaze.isDone(), "brown head reveals the mark");
            var first = blaze.getObtained();
            hare.wearCoat(Coat.SUMMER);
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(first.equals(blaze.getObtained()) && !journal.award(book, "snowshoe_hare.field_a"),
                    "no duplicate award after moult");
        } finally { hare.discard(); }
        h.succeed();
    }

    @GameTest
    public void kangaroosKeepOneDrawAcrossGrowthOnEitherSkin(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var roo = KangarooContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            roo.snapTo(center(h));
            roo.finalizeSpawn(level, level.getCurrentDifficultyAt(roo.blockPosition()), EntitySpawnReason.NATURAL, null);
            roo.setUUID(new UUID(0x524f4f, hit ? 20 : 0));
            roo.setAge(0);
            roo.setMale(hit);
            int stored = hit ? 9 : 8;
            checkFieldMark(h, "red_kangaroo", roo, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (Kangaroo) withOldCoat(h, roo, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "red_kangaroo", old, raw, false);
            }
            roo.setAge(-24000);
            h.assertTrue(level.addFreshEntity(roo), "admit joey");
            try {
                h.assertFalse(roo.claimFreshCoat(), "no second draw");
                checkFieldMark(h, "red_kangaroo", roo, stored, false);
                var saved = (Kangaroo) reload(h, roo);
                saved.setUUID(new UUID(0x524f4f, hit ? 0 : 20));
                ShinyCharm.onSpawn(level, saved);
                h.assertTrue(saved.isBaby(), "restored joey");
                checkFieldMark(h, "red_kangaroo", saved, stored, false);
                saved.setAge(0);
                h.assertTrue(saved.male() == hit, "saved sex");
                checkFieldMark(h, "red_kangaroo", saved, stored, hit);
                saved.setMale(!hit);
                checkFieldMark(h, "red_kangaroo", reload(h, saved), stored, hit);
            } finally { roo.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void kangarooJournalWaitsForTheAdultTail(GameTestHelper h) {
        var level = h.getLevel();
        var watcher = h.makeMockServerPlayerInLevel();
        watcher.setGameMode(GameType.SURVIVAL);
        var eyeLine = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 1)));
        watcher.snapTo(eyeLine, 0, 0);
        watcher.setYHeadRot(0);
        watcher.yHeadRotO = 0;
        var book = level.getServer().getAdvancements().get(
                net.minecraft.resources.Identifier.parse("realistic_worldgen:wildlife/field_guide_v2"));
        var journal = watcher.getAdvancements();
        var progress = journal.getOrStartProgress(book);
        var base = progress.getCriterion("red_kangaroo.base");
        var bands = progress.getCriterion("red_kangaroo.field_a");
        var roo = KangarooContent.TYPE.create(level, EntitySpawnReason.NATURAL);
        roo.setUUID(new UUID(0x524f4f, 24));
        roo.snapTo(eyeLine.add(0, watcher.getEyeHeight() - .10, 4));
        roo.setAge(-24000);
        h.assertTrue(level.addFreshEntity(roo), "admit joey");
        try {
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(base.isDone() && !bands.isDone(), "joey only shows the base");
            roo.setAge(0);
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(bands.isDone(), "adult shows tail bands");
            var first = bands.getObtained();
            roo.setMale(true);
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(first.equals(bands.getObtained()) && !journal.award(book, "red_kangaroo.field_a"),
                    "one award for the bands on either skin");
        } finally { roo.discard(); }
        h.succeed();
    }

    @GameTest
    public void albatrossWedgesStayWithTheirFirstDraw(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var bird = AlbatrossContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            bird.snapTo(center(h));
            bird.finalizeSpawn(level, level.getCurrentDifficultyAt(bird.blockPosition()), EntitySpawnReason.NATURAL, null);
            bird.setUUID(new UUID(0x4352414e, hit ? 1 : 0));
            int stored = hit ? 9 : 8;
            checkFieldMark(h, "wandering_albatross", bird, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (Albatross) withOldCoat(h, bird, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "wandering_albatross", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(bird), "admit albatross");
            try {
                h.assertFalse(bird.claimFreshCoat(), "already rolled");
                checkFieldMark(h, "wandering_albatross", bird, stored, hit);
                var saved = (Albatross) reload(h, bird);
                saved.setUUID(new UUID(0x4352414e, hit ? 0 : 1));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "wandering_albatross", saved, stored, hit);
            } finally { bird.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void albatrossJournalDistinguishesTheWhiteWedge(GameTestHelper h) {
        var level = h.getLevel();
        var watcher = h.makeMockServerPlayerInLevel();
        watcher.setGameMode(GameType.SURVIVAL);
        var origin = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 1)));
        watcher.snapTo(origin, 0, 0);
        watcher.setYHeadRot(0);
        watcher.yHeadRotO = 0;
        var book = level.getServer().getAdvancements().get(
                net.minecraft.resources.Identifier.parse("realistic_worldgen:wildlife/field_guide_v2"));
        var journal = watcher.getAdvancements();
        var progress = journal.getOrStartProgress(book);
        var base = progress.getCriterion("wandering_albatross.base");
        var wedge = progress.getCriterion("wandering_albatross.field_a");
        for (boolean hit : new boolean[]{false, true}) {
            var bird = AlbatrossContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            bird.setUUID(new UUID(0x4352414e, hit ? 4 : 2));
            bird.snapTo(watcher.getEyePosition().add(0, -bird.getBbHeight() / 2, 4));
            h.assertTrue(level.addFreshEntity(bird), "admit albatross");
            try {
                WildlifeJournal.observe(level, watcher);
                h.assertTrue(base.isDone() && wedge.isDone() == hit, "award the visible coat");
                var first = base.getObtained();
                WildlifeJournal.observe(level, watcher);
                h.assertTrue(first.equals(base.getObtained()), "keep the first time");
                if (hit) h.assertFalse(journal.award(book, "wandering_albatross.field_a"), "no duplicate");
            } finally { bird.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void thornyDevilsDrawSplitSaddlesOnceAndLeaveOldResidentsAlone(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        for (boolean hit : new boolean[]{false, true}) {
            var devil = ThornyDevilContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            devil.setUUID(new UUID(0x714752, hit ? 18000 : 0));
            devil.snapTo(Vec3.atBottomCenterOf(at));
            devil.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.NATURAL, null);
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, devil, raw);
                ShinyCharm.onSpawn(level, old);
                h.assertTrue(savedFieldCoat(h, old) == raw && WildlifeJournal.form("thorny_devil", old).equals("base")
                        && WildlifeMorphs.skinPalette(old) == null && !RareCoat.present(old), "resident " + raw);
            }
            h.assertTrue(level.addFreshEntity(devil), "thorny devil admission");
            try {
                h.assertTrue(!devil.claimFreshCoat() && !WildlifeMorphs.eligible(devil), "single ordinary draw");
                var copy = (ThornyDevil) reload(h, devil);
                copy.setUUID(new UUID(0x714752, hit ? 0 : 18000));
                String form = hit ? "field_a" : "base";
                for (var resident : java.util.List.of(devil, copy)) {
                    ShinyCharm.onSpawn(level, resident);
                    h.assertTrue(!RareCoat.present(resident) && savedFieldCoat(h, resident) == (hit ? 9 : 8)
                            && WildlifeJournal.form("thorny_devil", resident).equals(form)
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette("thorny_devil", form),
                                    WildlifeMorphs.skinPalette(resident)), "persisted thorny devil " + form);
                }
            } finally {
                devil.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void stoatsKeepTheirBirthCoatAndOlderResidentsStayWhite(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        var before = level.getBlockState(at.below());
        try {
            level.setBlock(at.below(), Blocks.SNOW_BLOCK.defaultBlockState(), 2);
            for (boolean chestnut : new boolean[]{false, true}) {
                var animal = StoatContent.TYPE.create(level, EntitySpawnReason.NATURAL);
                animal.snapTo(Vec3.atBottomCenterOf(at));
                animal.setUUID(new UUID(0x4c4c414d41L, chestnut ? 21 : 2));
                for (int raw = -1; raw < 8; raw++) {
                    var old = withOldCoat(h, animal, raw);
                    ShinyCharm.onSpawn(level, old);
                    h.assertTrue(savedFieldCoat(h, old) == raw && WildlifeMorphs.skinPalette(old) == null
                            && WildlifeJournal.form("stoat", old).equals("base"), "legacy stoat " + raw);
                }
                h.assertTrue(level.addFreshEntity(animal), "fresh stoat");
                try {
                    h.assertTrue(!animal.claimFreshCoat() && !WildlifeMorphs.eligible(animal), "ordinary only");
                    var loaded = reload(h, animal);
                    loaded.setUUID(new UUID(0x4c4c414d41L, chestnut ? 2 : 21));
                    loaded.snapTo(Vec3.atBottomCenterOf(at.east()));
                    String form = chestnut ? "field_a" : "base";
                    for (var resident : java.util.List.of(animal, loaded)) {
                        ShinyCharm.onSpawn(level, resident);
                        h.assertTrue(savedFieldCoat(h, resident) == (chestnut ? 9 : 8)
                                && !RareCoat.present(resident) && WildlifeJournal.form("stoat", resident).equals(form)
                                && java.util.Objects.equals(WildlifeMorphs.skinPalette("stoat", form),
                                        WildlifeMorphs.skinPalette(resident)), "saved stoat " + form);
                    }
                } finally {
                    animal.discard();
                }
            }
        } finally {
            level.setBlock(at.below(), before, 2);
        }
        h.succeed();
    }

    @GameTest
    public void springbokKeepTheirFirstBandDecisionThroughGrowthAndReload(GameTestHelper h) {
        var level = h.getLevel();
        var type = SpringbokContent.TYPE;
        var dam = type.create(level, EntitySpawnReason.NATURAL);
        var sire = type.create(level, EntitySpawnReason.NATURAL);
        record Trial(int low, boolean lamb, String form, int saved) {}
        for (var t : java.util.List.of(new Trial(7000, true, "field_a", 9),
                new Trial(4, true, "base", 8), new Trial(0, false, "base", 8),
                new Trial(12004, false, "field_a", 9))) {
            var animal = t.lamb() ? (Springbok) dam.getBreedOffspring(level, sire)
                    : type.create(level, EntitySpawnReason.NATURAL);
            animal.setUUID(new UUID(0x44454552, t.low()));
            animal.setBaby(t.lamb());
            animal.snapTo(center(h), 0, 0);
            for (int raw = -1; raw <= 3; raw++) {
                var old = withOldCoat(h, animal, raw);
                ShinyCharm.onSpawn(level, old);
                h.assertTrue(savedFieldCoat(h, old) == raw && !RareCoat.present(old)
                        && "base".equals(WildlifeJournal.form("springbok", old))
                        && WildlifeMorphs.skinPalette(old) == null, "old springbok " + raw + t);
            }
            h.assertTrue(level.addFreshEntity(animal), "admit " + t);
            try {
                var restored = (Springbok) reload(h, animal);
                h.assertTrue(restored.isBaby() == t.lamb(), "age " + t);
                restored.setAge(0);
                restored.setUUID(new UUID(0x44454552, t.saved() == 9 ? 4 : 12004));
                ShinyCharm.onSpawn(level, restored);
                for (var sample : java.util.List.of(animal, restored)) {
                    h.assertTrue(savedFieldCoat(h, sample) == t.saved() && !RareCoat.present(sample)
                            && t.form().equals(WildlifeJournal.form("springbok", sample))
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette(sample),
                                    WildlifeMorphs.skinPalette("springbok", t.form())), "springbok " + t);
                }
            } finally {
                animal.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void gharialTailBlotchesSurviveReloadWithoutMarkingOldResidents(GameTestHelper h) {
        String id="gharial";
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,2,3));
        for (boolean hit:new boolean[]{false,true}) {
            var animal=GharialContent.TYPE.create(level,EntitySpawnReason.NATURAL);
            animal.setUUID(new UUID(0x47484152,hit?17000:0));
            animal.snapTo(Vec3.atBottomCenterOf(at));
            for (int raw:new int[]{-1,0,1,2,3,4,5,6,7}) {
                var old=withOldCoat(h,animal,raw);
                ShinyCharm.onSpawn(level,old);
                h.assertTrue(savedFieldCoat(h,old)==raw && "base".equals(WildlifeJournal.form(id,old))
                        && WildlifeMorphs.skinPalette(old)==null && !RareCoat.present(old),"old gharial "+raw);
            }
            animal.addTag(org.realisticworldgen.fabric.mob.LandStock.TAG);
            animal.finalizeSpawn(level,level.getCurrentDifficultyAt(at),EntitySpawnReason.NATURAL,null);
            level.addFreshEntityWithPassengers(animal);
            h.assertTrue(level.getEntity(animal.getUUID())==animal,"gharial admission");
            try {
                h.assertTrue(!animal.isBaby() && !animal.claimFreshCoat(),"single adult draw");
                h.assertTrue(!WildlifeMorphs.eligible(animal) && WildlifeMorphs.canRoll(animal),"ordinary only");
                h.assertTrue(!animal.shouldBeSaved(),"unnamed stock remains temporary");
                animal.setCustomName(net.minecraft.network.chat.Component.literal("River"));
                h.assertTrue(animal.shouldBeSaved(),"named stock can be saved");
                var loaded=reload(h,animal);
                loaded.setUUID(new UUID(0x47484152,hit?0:17000));
                for (var resident:java.util.List.of(animal,loaded)) {
                    ShinyCharm.onSpawn(level,resident);
                    String form=hit?"field_a":"base";
                    h.assertTrue(savedFieldCoat(h,resident)==(hit?9:8) && !RareCoat.present(resident)
                            && WildlifeJournal.form(id,resident).equals(form)
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette(id,form),WildlifeMorphs.skinPalette(resident)),
                            "stored gharial "+form);
                }
            } finally {
                animal.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void gemsbokRevealTheirSavedCheekBarsOnlyAfterGrowth(GameTestHelper h) {
        var level = h.getLevel();
        var type = GemsbokContent.TYPE;
        var dam = type.create(level, EntitySpawnReason.NATURAL);
        var sire = type.create(level, EntitySpawnReason.NATURAL);
        record Trial(int low, boolean calf, String form, int saved) {}
        for (var t : java.util.List.of(new Trial(7000, true, "field_a", 9),
                new Trial(4, true, "base", 8), new Trial(0, false, "base", 8),
                new Trial(12004, false, "field_a", 9))) {
            var animal = t.calf() ? (Gemsbok) dam.getBreedOffspring(level, sire)
                    : type.create(level, EntitySpawnReason.NATURAL);
            animal.setUUID(new UUID(0x44454552, t.low()));
            animal.setBaby(t.calf());
            animal.snapTo(center(h), 0, 0);
            for (int raw = -1; raw <= 3; raw++) {
                var old = (Gemsbok) withOldCoat(h, animal, raw);
                old.setAge(0);
                ShinyCharm.onSpawn(level, old);
                h.assertTrue(savedFieldCoat(h, old) == raw && !RareCoat.present(old)
                        && "base".equals(WildlifeJournal.form("gemsbok", old))
                        && WildlifeMorphs.skinPalette(old) == null, "old gemsbok " + raw + t);
            }
            h.assertTrue(level.addFreshEntity(animal), "admit " + t);
            try {
                var restored = (Gemsbok) reload(h, animal);
                String now = t.calf() ? "base" : t.form();
                for (var sample : java.util.List.of(animal, restored)) {
                    h.assertTrue(sample.isBaby() == t.calf() && savedFieldCoat(h, sample) == t.saved()
                            && !RareCoat.present(sample) && now.equals(WildlifeJournal.form("gemsbok", sample))
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette(sample),
                                    WildlifeMorphs.skinPalette("gemsbok", now)), "stored and visible " + t);
                }
                restored.setAge(0);
                restored.setUUID(new UUID(0x44454552, t.saved() == 9 ? 4 : 12004));
                ShinyCharm.onSpawn(level, restored);
                h.assertTrue(savedFieldCoat(h, restored) == t.saved() && !RareCoat.present(restored)
                        && t.form().equals(WildlifeJournal.form("gemsbok", restored))
                        && java.util.Objects.equals(WildlifeMorphs.skinPalette(restored),
                                WildlifeMorphs.skinPalette("gemsbok", t.form())), "grown " + t);
            } finally {
                animal.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void adultLionsOfEitherSexCanKeepSpotsWithoutRerollingCubsOrOldResidents(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var pride = new Lion.Pride(false);
            var male = LionContent.LION.create(level, EntitySpawnReason.NATURAL);
            var female = LionContent.LION.create(level, EntitySpawnReason.NATURAL);
            for (var parent : java.util.List.of(male, female)) {
                parent.snapTo(center(h), 0, 0);
                parent.finalizeSpawn(level, level.getCurrentDifficultyAt(parent.blockPosition()), EntitySpawnReason.NATURAL, pride);
            }
            h.assertTrue(male.male() && !female.male() && !female.isBaby(), "native pride roles");
            var cub = (Lion) female.getBreedOffspring(level, male);
            cub.setBaby(true);
            cub.snapTo(center(h), 0, 0);
            for (var lion : java.util.List.of(male, female, cub)) {
                int low = lion == male ? (hit ? 7000 : 0) : lion == female ? (hit ? 1 : 1001) : (hit ? 12004 : 4);
                lion.setUUID(new UUID(0x44454552, low));
                for (int raw = -1; raw <= 7; raw++) {
                    var old = (Lion) withOldCoat(h, lion, raw);
                    old.setAge(0);
                    ShinyCharm.onSpawn(level, old);
                    h.assertTrue(savedFieldCoat(h, old) == raw && !RareCoat.present(old)
                            && "base".equals(WildlifeJournal.form("lion", old))
                            && WildlifeMorphs.skinPalette(old) == null, "legacy lion " + raw);
                }
                h.assertTrue(level.addFreshEntity(lion), "lion admission " + low);
                try {
                    h.assertTrue(!lion.claimFreshCoat() && !WildlifeMorphs.eligible(lion), "one ordinary draw");
                    var copy = (Lion) reload(h, lion);
                    String visible = lion != cub && hit ? "field_a" : "base";
                    for (var sample : java.util.List.of(lion, copy)) {
                        h.assertTrue(sample.isBaby() == (lion == cub) && sample.male() == (lion == male)
                                && savedFieldCoat(h, sample) == (hit ? 9 : 8) && !RareCoat.present(sample)
                                && visible.equals(WildlifeJournal.form("lion", sample))
                                && java.util.Objects.equals(WildlifeMorphs.skinPalette(sample),
                                        WildlifeMorphs.skinPalette("lion", visible)), "visible lion " + low);
                    }
                    copy.setAge(0);
                    copy.setUUID(new UUID(0x44454552, hit ? 4 : 12004));
                    ShinyCharm.onSpawn(level, copy);
                    String grown = hit ? "field_a" : "base";
                    h.assertTrue(savedFieldCoat(h, copy) == (hit ? 9 : 8) && !RareCoat.present(copy)
                            && grown.equals(WildlifeJournal.form("lion", copy))
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette(copy),
                                    WildlifeMorphs.skinPalette("lion", grown)), "adult lion " + low);
                } finally {
                    lion.discard();
                }
            }
        }
        h.succeed();
    }

    @GameTest
    public void marmotsRevealTheirSavedRustySnoutsOnlyAfterGrowth(GameTestHelper h) {
        var level = h.getLevel();
        var type = MarmotContent.MARMOT;
        var dam = type.create(level, EntitySpawnReason.NATURAL);
        var sire = type.create(level, EntitySpawnReason.NATURAL);
        record Trial(int low, boolean pup, String form, int saved) {}
        for (var t : java.util.List.of(new Trial(7000, true, "field_a", 9),
                new Trial(4, true, "base", 8), new Trial(0, false, "base", 8),
                new Trial(12004, false, "field_a", 9))) {
            var animal = t.pup() ? (Marmot) dam.getBreedOffspring(level, sire)
                    : type.create(level, EntitySpawnReason.NATURAL);
            animal.setUUID(new UUID(0x44454552, t.low()));
            animal.setBaby(t.pup());
            animal.snapTo(center(h), 0, 0);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (Marmot) withOldCoat(h, animal, raw);
                old.setAge(0);
                ShinyCharm.onSpawn(level, old);
                h.assertTrue(savedFieldCoat(h, old) == raw && !RareCoat.present(old)
                        && "base".equals(WildlifeJournal.form("marmot", old))
                        && WildlifeMorphs.skinPalette(old) == null, "old marmot " + raw + t);
            }
            h.assertTrue(level.addFreshEntity(animal), "admit " + t);
            try {
                h.assertTrue(!animal.claimFreshCoat() && !WildlifeMorphs.eligible(animal),
                        "one ordinary draw without rare eligibility " + t);
                var restored = (Marmot) reload(h, animal);
                String now = t.pup() ? "base" : t.form();
                for (var sample : java.util.List.of(animal, restored)) {
                    h.assertTrue(sample.isBaby() == t.pup() && savedFieldCoat(h, sample) == t.saved()
                            && !RareCoat.present(sample) && now.equals(WildlifeJournal.form("marmot", sample))
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette(sample),
                                    WildlifeMorphs.skinPalette("marmot", now)), "stored and visible " + t);
                }
                restored.setAge(0);
                restored.setUUID(new UUID(0x44454552, t.saved() == 9 ? 4 : 12004));
                ShinyCharm.onSpawn(level, restored);
                h.assertTrue(savedFieldCoat(h, restored) == t.saved() && !RareCoat.present(restored)
                        && t.form().equals(WildlifeJournal.form("marmot", restored))
                        && java.util.Objects.equals(WildlifeMorphs.skinPalette(restored),
                                WildlifeMorphs.skinPalette("marmot", t.form())), "grown " + t);
            } finally {
                animal.discard();
            }
        }
        h.succeed();
    }

    static void checkNarwhalCoat(GameTestHelper h, Narwhal whale, int stored, boolean single) {
        boolean twin = stored == 15;
        String form = twin ? "shiny" : stored == 9 ? "field_a" : "base";
        h.assertTrue(savedFieldCoat(h, whale) == stored && whale.twinTusked() == twin
                && whale.tusked() == (single || twin) && RareCoat.present(whale) == twin
                && WildlifeJournal.form("narwhal", whale).equals(form)
                && java.util.Objects.equals(WildlifeMorphs.skinPalette("narwhal", form),
                        WildlifeMorphs.skinPalette(whale)), "narwhal " + whale.getUUID() + " stored=" + stored);
    }

    @GameTest
    public void narwhalShoulderMarkPersistsIndependentlyOfTuskAndLegacyCoats(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        var ordinaryTusks = new HashSet<Boolean>();
        for (int seed : new int[]{0, 1}) for (int low : new int[]{0, 18000, 4, 7004}) {
            var whale = PackIceLife.NARWHAL.create(level, EntitySpawnReason.NATURAL);
            whale.setUUID(new UUID(0x714752, low));
            whale.snapTo(Vec3.atBottomCenterOf(at));
            whale.getRandom().setSeed(seed);
            whale.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.NATURAL, null);
            boolean single = whale.tusked();
            h.assertFalse(whale.twinTusked(), "a rare UUID before admission is not a saved choice");
            // Missing, retired, ordinary, and other species' bytes all survive a load, even at residue zero.
            if (low == 0) for (int raw = -1; raw <= 14; raw++) {
                var old = (Narwhal) withOldCoat(h, whale, raw);
                ShinyCharm.onSpawn(level, old);
                checkNarwhalCoat(h, old, raw, single);
                checkNarwhalCoat(h, (Narwhal) reload(h, old), raw, single);
            }
            h.assertTrue(level.addFreshEntity(whale), "narwhal admission");
            try {
                int expected = low % 1000 == 0 ? 15 : low == 7004 ? 9 : 8;
                h.assertTrue(!whale.claimFreshCoat() && WildlifeMorphs.eligible(whale), "one fresh draw");
                checkNarwhalCoat(h, whale, expected, single);
                if (expected != 15) ordinaryTusks.add(whale.tusked());
                var copy = (Narwhal) reload(h, whale);
                copy.setUUID(new UUID(0x714752, expected == 15 ? 4 : 0));
                ShinyCharm.onSpawn(level, copy);
                checkNarwhalCoat(h, copy, expected, single);
            } finally {
                whale.discard();
            }
        }
        h.assertTrue(ordinaryTusks.size() == 2, "both ordinary tusk states remain possible");
        h.succeed();
    }

    @GameTest
    public void snapperHeadPatternIsAnOrdinaryOneTimeDraw(GameTestHelper h) {
        String id = "alligator_snapping_turtle";
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var turtle = SnapperContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            turtle.snapTo(center(h));
            turtle.setUUID(new UUID(0x534e4150, hit ? 22000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(turtle.getUUID(), false) == 0 && !WildlifeMorphs.eligible(turtle)
                    && ShinyCharm.freshFieldChoice(turtle.getUUID()) == stored, "ordinary draw even at rare UUID");
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, turtle, raw);
                ShinyCharm.onSpawn(level, old);
                h.assertTrue(savedFieldCoat(h, old) == raw && "base".equals(WildlifeJournal.form(id, old))
                        && WildlifeMorphs.skinPalette(old) == null && !RareCoat.present(old), "resident " + raw);
            }
            h.assertTrue(level.addFreshEntity(turtle), "admit snapping turtle");
            try {
                h.assertFalse(turtle.claimFreshCoat(), "admission consumed the draw");
                var saved = reload(h, turtle);
                saved.setUUID(new UUID(0x534e4150, hit ? 0 : 22000));
                for (var resident : java.util.List.of(turtle, saved)) {
                    ShinyCharm.onSpawn(level, resident);
                    String form = hit ? "field_a" : "base";
                    h.assertTrue(savedFieldCoat(h, resident) == stored && !RareCoat.present(resident)
                            && WildlifeJournal.form(id, resident).equals(form)
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette(id, form), WildlifeMorphs.skinPalette(resident)),
                            "retain first head pattern " + form);
                }
            } finally { turtle.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void oceanSunfishOnlyDrawAtFirstAdmission(GameTestHelper h) {
        String id="ocean_sunfish";
        var level=h.getLevel();
        for (boolean hit:new boolean[]{false,true}) {
            var fish=SunfishContent.TYPE.create(level,EntitySpawnReason.NATURAL);
            var at=h.absolutePos(new BlockPos(3,2,3));
            fish.setUUID(new UUID(0x714752,hit?18000:0));
            fish.snapTo(Vec3.atBottomCenterOf(at));
            for (int raw:new int[]{-1,0,1,2,3,4,5,6,7}) {
                var old=withOldCoat(h,fish,raw);
                ShinyCharm.onSpawn(level,old);
                h.assertTrue(savedFieldCoat(h,old)==raw && "base".equals(WildlifeJournal.form(id,old))
                        && WildlifeMorphs.skinPalette(old)==null && !RareCoat.present(old),"resident "+raw);
            }
            SmallFaunaStock.prepare(fish,at.getX()+.5,at.getY(),at.getZ()+.5,0);
            fish.finalizeSpawn(level,level.getCurrentDifficultyAt(at),EntitySpawnReason.NATURAL,null);
            h.assertTrue(level.addFreshEntity(fish),"sunfish admission");
            try {
                h.assertTrue(fish.stocked() && !fish.shouldBeSaved() && !fish.claimFreshCoat(),"one stock decision");
                h.assertTrue(ShinyCharm.roll(fish.getUUID(),false)==0 && !WildlifeMorphs.eligible(fish),"ordinary only");
                fish.setPersistenceRequired();
                var copy=reload(h,fish);
                copy.setUUID(new UUID(0x714752,hit?0:18000));
                for (var resident:java.util.List.of(fish,copy)) {
                    ShinyCharm.onSpawn(level,resident);
                    String form=hit?"field_a":"base";
                    h.assertTrue(savedFieldCoat(h,resident)==(hit?9:8) && !RareCoat.present(resident)
                            && WildlifeJournal.form(id,resident).equals(form)
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette(id,form),WildlifeMorphs.skinPalette(resident)),
                            "one stored sunfish appearance "+form);
                }
            } finally {
                fish.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void gardenEelFieldDrawSurvivesStorageWithoutCreatingABucketOrRareForm(GameTestHelper h) {
        String id="spotted_garden_eel";
        var level=h.getLevel();
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WATER_BUCKET));
        for (boolean hit:new boolean[]{false,true}) {
            var pos=new BlockPos(hit?4:2,2,3);
            h.setBlock(pos.below(2),Blocks.STONE);
            h.setBlock(pos.below(),Blocks.SAND);
            for(int y=0;y<4;y++) h.setBlock(pos.above(y),Blocks.WATER);
            var at=h.absolutePos(pos);
            var eel=GardenEelContent.TYPE.create(level,EntitySpawnReason.NATURAL);
            eel.setUUID(new UUID(0x45454c,hit?8000:1000));
            eel.snapTo(Vec3.atBottomCenterOf(at));
            h.assertTrue(GardenEelContent.onSand(level,at),"real sand and open water column");
            for(int raw:new int[]{-1,0,1,2,3,4,5,6,7}) {
                var old=withOldCoat(h,eel,raw);
                ShinyCharm.onSpawn(level,old);
                h.assertTrue(savedFieldCoat(h,old)==raw && "base".equals(WildlifeJournal.form(id,old))
                        && WildlifeMorphs.skinPalette(old)==null && !RareCoat.present(old),"old eel "+raw);
            }
            SmallFaunaStock.prepare(eel,at.getX()+.5,at.getY(),at.getZ()+.5,0);
            eel.finalizeSpawn(level,level.getCurrentDifficultyAt(at),EntitySpawnReason.NATURAL,null);
            h.assertTrue(level.addFreshEntity(eel),"stock admission");
            try {
                h.assertTrue(ShinyCharm.roll(eel.getUUID(),false)==0 && !WildlifeMorphs.eligible(eel)
                        && eel.stocked() && !eel.shouldBeSaved(),"transient even on a rare draw");
                player.snapTo(eel.position().add(0,0,2));
                var result=player.interactOn(eel,InteractionHand.MAIN_HAND,Vec3.ZERO);
                h.assertTrue(!result.consumesAction() && player.getMainHandItem().is(Items.WATER_BUCKET)
                        && eel.isAlive(),"garden eels are not bucketable");
                eel.setPersistenceRequired();
                h.assertTrue(eel.shouldBeSaved(),"kept resident");
                var copy=reload(h,eel);
                copy.setUUID(new UUID(0x45454c,hit?1000:8000));
                for(var resident:java.util.List.of(eel,copy)) {
                    ShinyCharm.onSpawn(level,resident);
                    String form=hit?"field_a":"base";
                    h.assertTrue(savedFieldCoat(h,resident)==(hit?9:8) && !RareCoat.present(resident)
                            && WildlifeJournal.form(id,resident).equals(form)
                            && java.util.Objects.equals(WildlifeMorphs.skinPalette(id,form),WildlifeMorphs.skinPalette(resident)),
                            "one decision for world and guide "+form);
                }
            } finally {
                eel.discard();
            }
        }
        h.succeed();
    }

    // All four UUIDs roll zero for rarity. Sex and the ordinary draw vary independently.
    private static void checkPupfish(GameTestHelper h, Pupfish fish, boolean male, int stored) {
        var skin = WildlifeMorphs.skinPalette(fish);
        boolean shown = stored == 9 && fish.skin() == PupfishRules.Skin.DULL;
        h.assertTrue(fish.male() == male && savedFieldCoat(h, fish) == stored && !RareCoat.present(fish)
                && (shown ? "field_a" : "base").equals(WildlifeJournal.form("pupfish", fish))
                && (shown ? skin != null && "pupfish.field_a".equals(skin.design()) : skin == null),
                "pupfish male=" + male + " stored=" + stored + " dress=" + fish.skin());
    }

    private static Pupfish releasePupfish(GameTestHelper h, CompoundTag tag, UUID id) {
        var fish = PupfishContent.PUPFISH.create(h.getLevel(), EntitySpawnReason.BUCKET);
        fish.setUUID(id);
        fish.loadFromBucketTag(tag);
        fish.setFromBucket(true);
        ShinyCharm.onSpawn(h.getLevel(), fish);
        h.assertTrue(fish.shouldBeSaved() && !fish.claimFreshCoat(), "release closes the draw");
        return fish;
    }

    @GameTest
    public void pupfishKeepOneDecisionThroughBlueDressBucketAndReload(GameTestHelper h) {
        var level = h.getLevel();
        var at = center(h);
        String key = "realistic_worldgen:coat";
        for (boolean male : new boolean[]{false, true}) for (boolean hit : new boolean[]{false, true}) {
            var fish = PupfishContent.PUPFISH.create(level, EntitySpawnReason.NATURAL);
            var win = male ? new UUID(0x714752, 18000) : new UUID(0x44454552, 7000);
            var miss = new UUID(win.getMostSignificantBits(), 0);
            fish.setUUID(hit ? win : miss);
            fish.snapTo(at);
            fish.setMale(male);
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.freshFieldChoice(fish.getUUID()) == stored, "fixed pupfish draw");
            for (int raw = -1; raw <= 7; raw++) {
                var old = (Pupfish) withOldCoat(h, fish, raw);
                ShinyCharm.onSpawn(level, old);
                checkPupfish(h, old, male, raw);
                var bucket = old.getBucketItemStack();
                old.saveToBucketTag(bucket);
                var tag = bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag();
                h.assertFalse(tag.contains(key), "legacy capture cannot mint bars");
                if (raw >= 0) tag.putByte(key, (byte) raw);
                checkPupfish(h, releasePupfish(h, tag, win), male, -1);
            }
            SmallFaunaStock.prepare(fish, at.x, at.y, at.z, 0);
            fish.finalizeSpawn(level, level.getCurrentDifficultyAt(fish.blockPosition()), EntitySpawnReason.NATURAL, null);
            fish.setMale(male);
            h.assertTrue(level.addFreshEntity(fish), "admit stock");
            try {
                h.assertFalse(fish.shouldBeSaved() || fish.claimFreshCoat(), "stock remains temporary");
                fish.setPersistenceRequired();
                checkPupfish(h, fish, male, stored);
                fish.setSkin(PupfishRules.dress(male, true, true));
                h.assertTrue((fish.skin() == PupfishRules.Skin.BLUE) == male, "territory dress");
                checkPupfish(h, fish, male, stored);
                var bucket = fish.getBucketItemStack();
                fish.saveToBucketTag(bucket);
                var tag = bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag();
                h.assertTrue(tag.getByteOr(key, (byte) -1) == stored, "capture keeps the hidden decision");
                var released = releasePupfish(h, tag, hit ? miss : win);
                checkPupfish(h, released, male, stored);
                var loaded = (Pupfish) reload(h, released);
                h.assertTrue(loaded.fromBucket(), "bucket provenance");
                ShinyCharm.onSpawn(level, loaded);
                checkPupfish(h, loaded, male, stored);
                fish.setSkin(PupfishRules.dress(male, false, true));
                checkPupfish(h, fish, male, stored);
            } finally { fish.discard(); }
        }
        h.succeed();
    }

    // Force both sexes and both field outcomes at UUIDs with a zero rare draw.
    static UUID mudskipperId(boolean male, boolean hit) {
        return male ? new UUID(0x4d554453L, hit ? 46000 : 1000)
                : new UUID(0x14d554453L, hit ? 12001 : 1001);
    }

    private static Mudskipper releaseMudskipper(GameTestHelper h, CompoundTag tag, UUID id) {
        var fish = SmallFaunaContent.MUDSKIPPER.create(h.getLevel(), EntitySpawnReason.BUCKET);
        fish.setUUID(id);
        fish.loadFromBucketTag(tag);
        fish.setFromBucket(true);
        ShinyCharm.onSpawn(h.getLevel(), fish);
        h.assertTrue(fish.fromBucket() && fish.shouldBeSaved() && fish.getUUID().equals(id)
                && !fish.claimFreshCoat(), "bucket keeps its new identity and closes the draw");
        return fish;
    }

    @GameTest
    public void mudskippersKeepTheirMarkSexAndMoistureAcrossBuckets(GameTestHelper h) {
        var level = h.getLevel();
        var at = center(h);
        String key = "realistic_worldgen:coat";
        for (boolean male : new boolean[]{false, true}) for (boolean hit : new boolean[]{false, true}) {
            var fish = SmallFaunaContent.MUDSKIPPER.create(level, EntitySpawnReason.NATURAL);
            fish.setUUID(mudskipperId(male, hit));
            fish.snapTo(at);
            fish.setMoist(.625F, .3F);
            int stored = hit ? 9 : 8;
            h.assertTrue(fish.male() == male && ShinyCharm.roll(fish.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(fish.getUUID()) == stored, "fixed mudskipper draw");
            checkFieldMark(h, "mudskipper", fish, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (Mudskipper) withOldCoat(h, fish, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "mudskipper", old, raw, false);
                var bucket = old.getBucketItemStack();
                old.saveToBucketTag(bucket);
                var tag = bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag();
                h.assertFalse(tag.contains(key), "legacy capture cannot manufacture a marking");
                if (raw >= 0) tag.putByte(key, (byte) raw);
                var released = releaseMudskipper(h, tag, mudskipperId(!male, true));
                h.assertTrue(released.male() == male && released.moist() == .625F, "legacy sex and moisture");
                checkFieldMark(h, "mudskipper", released, -1, false);
            }
            SmallFaunaStock.prepare(fish, at.x, at.y, at.z, 0);
            fish.finalizeSpawn(level, level.getCurrentDifficultyAt(fish.blockPosition()), EntitySpawnReason.NATURAL, null);
            h.assertTrue(level.addFreshEntity(fish), "admit stocked mudskipper");
            try {
                h.assertFalse(fish.shouldBeSaved() || fish.claimFreshCoat(), "draw once without retaining temporary stock");
                fish.setPersistenceRequired();
                checkFieldMark(h, "mudskipper", fish, stored, hit);
                var saved = (Mudskipper) reload(h, fish);
                saved.setUUID(mudskipperId(male, !hit));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "mudskipper", saved, stored, hit);
                var bucket = saved.getBucketItemStack();
                saved.saveToBucketTag(bucket);
                var tag = bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag();
                h.assertTrue(tag.getByteOr(key, (byte) -1) == stored, "bucket holds either field outcome");
                var released = releaseMudskipper(h, tag, mudskipperId(!male, !hit));
                checkFieldMark(h, "mudskipper", released, stored, hit);
                var copy = (Mudskipper) reload(h, released);
                ShinyCharm.onSpawn(level, copy);
                h.assertTrue(copy.fromBucket() && copy.male() == male && copy.moist() == .625F, "bucket state survives reload");
                checkFieldMark(h, "mudskipper", copy, stored, hit);
                tag.putInt(key, 9);
                checkFieldMark(h, "mudskipper", releaseMudskipper(h, tag, mudskipperId(!male, true)), -1, false);
            } finally { fish.discard(); }
        }
        var blank = new ItemStack(SmallFaunaContent.BUCKET_OF_MUDSKIPPER);
        ((net.minecraft.world.item.MobBucketItem) blank.getItem()).checkExtraContent(
                h.makeMockServerPlayerInLevel(), level, blank, BlockPos.containing(at));
        var released = level.getEntitiesOfClass(Mudskipper.class, new net.minecraft.world.phys.AABB(BlockPos.containing(at)).inflate(1));
        try {
            h.assertTrue(released.size() == 1 && released.getFirst().fromBucket(), "one mudskipper from blank bucket");
            checkFieldMark(h, "mudskipper", released.getFirst(), -1, false);
        } finally { released.forEach(Entity::discard); }
        h.succeed();
    }

    private static void checkShark(GameTestHelper h, ReefShark shark, String expected) {
        h.assertTrue(expected.equals(WildlifeJournal.form("reef_shark", shark))
                && RareCoat.present(shark) == expected.equals("shiny")
                && java.util.Objects.equals(WildlifeMorphs.skinPalette("reef_shark", expected),
                        WildlifeMorphs.skinPalette(shark)), "shark appearance " + expected);
    }

    @GameTest
    public void reefSharksKeepTheirFirstChoiceThroughGrowthAndReload(GameTestHelper h) {
        var level = h.getLevel();
        for (int low : new int[]{5, 37005, 29001}) {
            var shark = ReefSharkContent.type().create(level, EntitySpawnReason.NATURAL);
            shark.snapTo(center(h));
            shark.setUUID(new UUID(0x152454546L, low));
            for (int raw = -1; raw < 8; raw++) {
                var resident = (ReefShark) withOldCoat(h, shark, raw);
                ShinyCharm.onSpawn(level, resident);
                boolean rare = raw == 3 || (raw == -1 || raw > 3) && low == 29001;
                checkShark(h, resident, rare ? "shiny" : "base");
                h.assertFalse(resident.claimFreshCoat(), "legacy shark never redraws");
            }
            shark.setStocked(true);
            shark.setAge(-24000);
            h.assertTrue(level.addFreshEntity(shark), "admit nursery shark");
            try {
                String pup = low == 29001 ? "shiny" : "base";
                String adult = low == 37005 ? "field_a" : pup;
                checkShark(h, shark, pup);
                h.assertFalse(shark.claimFreshCoat(), "first admission decides");
                shark.setCustomName(net.minecraft.network.chat.Component.literal("Reef"));
                h.assertTrue(shark.shouldBeSaved(), "named shark persists");
                var saved = (ReefShark) reload(h, shark);
                h.assertTrue(saved.isBaby(), "pup retained");
                checkShark(h, saved, pup);
                if (low != 29001) {
                    h.assertTrue(savedFieldCoat(h, saved) == (low == 37005 ? 9 : 8), "saved adult decision");
                    saved.setUUID(new UUID(0x152454546L, 29001));
                }
                saved.setAge(0);
                ShinyCharm.onSpawn(level, saved);
                checkShark(h, saved, adult);
                checkShark(h, (ReefShark) reload(h, saved), adult);
            } finally { shark.discard(); }
        }
        h.succeed();
    }

    private static void checkCatfish(GameTestHelper h, Catfish fish, float scale, String expected) {
        ShinyCharm.onSpawn(h.getLevel(), fish);
        h.assertTrue(fish.scale() == scale && expected.equals(WildlifeJournal.form("catfish", fish))
                && RareCoat.present(fish) == expected.equals("shiny")
                && java.util.Objects.equals(WildlifeMorphs.skinPalette("catfish", expected),
                        WildlifeMorphs.skinPalette(fish)), "catfish at " + scale + " should be " + expected);
    }

    private static Catfish releaseCatfish(GameTestHelper h, CompoundTag tag, int low) {
        var fish = CatfishContent.CATFISH.create(h.getLevel(), EntitySpawnReason.BUCKET);
        fish.setUUID(new UUID(0x143415446L, low));
        fish.loadFromBucketTag(tag);
        fish.setFromBucket(true);
        h.assertTrue(fish.shouldBeSaved() && !fish.claimFreshCoat(), "released catfish cannot redraw");
        return fish;
    }

    private static void catfishBucket(GameTestHelper h, Catfish fish, int code, String expected) {
        var bucket = fish.getBucketItemStack();
        fish.saveToBucketTag(bucket);
        var tag = bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag();
        h.assertTrue(tag.getByteOr("realistic_worldgen:coat", (byte) -1) == code
                && tag.getFloatOr("CatfishScale", 0F) == fish.scale(), "stored catfish scale and coat " + code);
        var released = releaseCatfish(h, tag, code == 3 ? 42005 : 39001);
        checkCatfish(h, released, fish.scale(), expected);
        h.assertTrue(savedFieldCoat(h, released) == code, "exact catfish release code " + code);
        checkCatfish(h, (Catfish) reload(h, released), fish.scale(), expected);
    }

    @GameTest
    public void catfishPreserveSizePiebaldSpotsAndMissesThroughReloadsAndBuckets(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.snapTo(center(h));
        for (int low : new int[]{5, 42005, 39001}) {
            var fish = CatfishContent.CATFISH.create(level, EntitySpawnReason.NATURAL);
            fish.snapTo(center(h));
            fish.setUUID(new UUID(0x143415446L, low));
            float scale = low == 42005 ? .8F : 1.2F;
            fish.setSize(scale);
            for (int raw = -1; raw < 8; raw++) {
                var old = (Catfish) withOldCoat(h, fish, raw);
                boolean rare = raw == 3 || (raw == -1 || raw > 3) && low == 39001;
                checkCatfish(h, old, scale, rare ? "shiny" : "base");
                if (raw >= 0 && raw <= 3) catfishBucket(h, old, raw, rare ? "shiny" : "base");
            }
            fish.setStocked(true);
            h.assertTrue(level.addFreshEntity(fish), "admit stocked catfish");
            try {
                h.assertFalse(fish.shouldBeSaved(), "stock remains temporary");
                var name = new ItemStack(Items.NAME_TAG);
                name.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("River"));
                player.setItemInHand(InteractionHand.MAIN_HAND, name);
                player.interactOn(fish, InteractionHand.MAIN_HAND, Vec3.ZERO);
                h.assertTrue(fish.hasCustomName() && fish.shouldBeSaved(), "named stock persists");
                String expected = low == 39001 ? "shiny" : low == 42005 ? "field_a" : "base";
                int code = low == 39001 ? 3 : low == 42005 ? 9 : 8;
                checkCatfish(h, fish, scale, expected);
                var copy = (Catfish) reload(h, fish);
                if (code != 3) {
                    h.assertTrue(savedFieldCoat(h, copy) == code, "saved catfish hit or miss");
                    copy.setUUID(new UUID(0x143415446L, 39001));
                }
                checkCatfish(h, copy, scale, expected);
                catfishBucket(h, copy, code, expected);
                if (code == 9) {
                    copy.setSize(2F);
                    checkCatfish(h, copy, 2F, "base");
                    copy.setSize(1.2F);
                    checkCatfish(h, copy, 1.2F, "field_a");
                }
            } finally { fish.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void oversizedCatfishAndInvalidBucketsCannotMintSpots(GameTestHelper h) {
        var water = new ItemStack(Items.WATER_BUCKET);
        for (float scale : new float[]{.7F, 1.3F, 1.6F, 2F, 2.6F}) {
            var fish = CatfishContent.CATFISH.create(h.getLevel(), EntitySpawnReason.NATURAL);
            fish.setSize(scale);
            fish.setUUID(new UUID(0x143415446L, 42005));
            checkCatfish(h, fish, scale, "base");
            if (fish.isGiant()) h.assertFalse(fish.canBePickedUpWithBucket(water), "giants stay free");
            if (scale == 1.3F) h.assertTrue(fish.canBePickedUpWithBucket(water), "bucketable outside normal band");
            fish.setSize(1F);
            checkCatfish(h, fish, 1F, "base");
        }
        var tag = new CompoundTag();
        checkCatfish(h, releaseCatfish(h, tag, 39001), 1F, "base");
        tag.putByte("realistic_worldgen:coat", (byte) 9);
        checkCatfish(h, releaseCatfish(h, tag, 42005), 1F, "base");
        tag.putFloat("CatfishScale", 2F);
        checkCatfish(h, releaseCatfish(h, tag, 39001), 1F, "base");
        tag.putFloat("CatfishScale", 1.3F);
        checkCatfish(h, releaseCatfish(h, tag, 42005), 1.3F, "base");
        tag.putFloat("CatfishScale", 1F);
        tag.putInt("realistic_worldgen:coat", 9);
        checkCatfish(h, releaseCatfish(h, tag, 39001), 1F, "base");
        tag.putByte("realistic_worldgen:coat", (byte) 7);
        checkCatfish(h, releaseCatfish(h, tag, 42005), 1F, "base");
        h.succeed();
    }

    private static void checkTrout(GameTestHelper h, Entity fish, String expected) {
        ShinyCharm.onSpawn(h.getLevel(), fish);
        h.assertTrue(expected.equals(WildlifeJournal.form("brook_trout", fish))
                && RareCoat.present(fish) == expected.equals("shiny")
                && java.util.Objects.equals(WildlifeMorphs.skinPalette("brook_trout", expected),
                        WildlifeMorphs.skinPalette(fish)), "trout appearance " + expected);
    }

    private static BrookTrout releaseTrout(GameTestHelper h, CompoundTag tag, int low) {
        var fish = BrookTroutContent.BROOK_TROUT.create(h.getLevel(), EntitySpawnReason.BUCKET);
        fish.setUUID(new UUID(0x42524f4f, low));
        fish.loadFromBucketTag(tag);
        fish.setFromBucket(true);
        h.assertTrue(fish.shouldBeSaved() && !fish.claimFreshCoat(), "released trout persists without a draw");
        return fish;
    }

    private static void troutBucket(GameTestHelper h, BrookTrout fish, int stored, String expected) {
        var bucket = fish.getBucketItemStack();
        fish.saveToBucketTag(bucket);
        var tag = bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag();
        h.assertTrue(tag.getByteOr("realistic_worldgen:coat", (byte) -1) == stored, "bucket coat " + stored);
        var released = releaseTrout(h, tag, stored == 3 ? 7004 : 6000);
        checkTrout(h, released, expected);
        h.assertTrue(savedFieldCoat(h, released) == stored, "released coat " + stored);
        checkTrout(h, reload(h, released), expected);
    }

    @GameTest
    public void brookTroutKeepMarblingOriginalAndAuroraAcrossReloadsAndBuckets(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.snapTo(center(h));
        for (int low : new int[]{4, 7004, 6000}) {
            var fish = BrookTroutContent.BROOK_TROUT.create(level, EntitySpawnReason.NATURAL);
            fish.snapTo(center(h));
            fish.setUUID(new UUID(0x42524f4f, low));
            for (int raw = -1; raw < 8; raw++) {
                var old = (BrookTrout) withOldCoat(h, fish, raw);
                boolean rare = raw == 3 || (raw == -1 || raw > 3) && low == 6000;
                checkTrout(h, old, rare ? "shiny" : "base");
                if (raw >= 0 && raw <= 3) troutBucket(h, old, raw, rare ? "shiny" : "base");
            }
            fish.setStocked(true);
            h.assertTrue(level.addFreshEntity(fish), "stock brook trout");
            try {
                h.assertFalse(fish.shouldBeSaved(), "ordinary stock remains temporary");
                var name = new ItemStack(Items.NAME_TAG);
                name.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Brook"));
                player.setItemInHand(InteractionHand.MAIN_HAND, name);
                player.interactOn(fish, InteractionHand.MAIN_HAND, Vec3.ZERO);
                h.assertTrue(fish.hasCustomName() && fish.shouldBeSaved(), "name-tagged trout persists");
                String expected = low == 6000 ? "shiny" : low == 7004 ? "field_a" : "base";
                int stored = low == 6000 ? 3 : low == 7004 ? 9 : 8;
                checkTrout(h, fish, expected);
                var copy = (BrookTrout) reload(h, fish);
                if (stored != 3) {
                    h.assertTrue(savedFieldCoat(h, copy) == stored, "saved ordinary hit or miss");
                    copy.setUUID(new UUID(0x42524f4f, 6000));
                }
                checkTrout(h, copy, expected);
                troutBucket(h, copy, stored, expected);
            } finally { fish.discard(); }
        }
        var malformed = new CompoundTag();
        malformed.putInt("realistic_worldgen:coat", 9);
        for (var tag : java.util.List.of(new CompoundTag(), malformed)) {
            checkTrout(h, releaseTrout(h, tag, 6000), "base");
            checkTrout(h, releaseTrout(h, tag, 7004), "base");
        }
        h.succeed();
    }

    private static UUID bluegillId(boolean male, boolean hit) {
        int low = male ? (hit ? 12000 : 0) : (hit ? 41000 : 16000);
        return new UUID(0x4247494c, low);
    }

    private static void checkBluegill(GameTestHelper h, Bluegill fish, boolean male, int stored) {
        boolean marked = stored == 9;
        var skin = WildlifeMorphs.skinPalette(fish);
        h.assertTrue(fish.male() == male && savedFieldCoat(h, fish) == stored
                && !WildlifeMorphs.eligible(fish) && !RareCoat.present(fish)
                && (marked ? "field_a" : "base").equals(WildlifeJournal.form("bluegill", fish))
                && (marked ? skin != null && "bluegill.field_a".equals(skin.design()) : skin == null),
                "bluegill male=" + male + " stored=" + stored);
    }

    private static CompoundTag bluegillBucket(Bluegill fish) {
        var bucket = fish.getBucketItemStack();
        fish.saveToBucketTag(bucket);
        return bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag();
    }

    private static Bluegill releaseBluegill(GameTestHelper h, CompoundTag tag, UUID id) {
        var fish = SmallFaunaContent.BLUEGILL.create(h.getLevel(), EntitySpawnReason.BUCKET);
        fish.setUUID(id);
        fish.loadFromBucketTag(tag);
        fish.setFromBucket(true);
        ShinyCharm.onSpawn(h.getLevel(), fish);
        h.assertTrue(id.equals(fish.getUUID()) && fish.fromBucket() && fish.shouldBeSaved(), "released bluegill persists");
        return fish;
    }

    static Bluegill emptyBluegillBucket(GameTestHelper h, ServerPlayer player, ItemStack bucket, BlockPos at) {
        var level = h.getLevel();
        ((net.minecraft.world.item.MobBucketItem) bucket.getItem()).checkExtraContent(player, level, bucket, at);
        var occupants = level.getEntitiesOfClass(Bluegill.class, new net.minecraft.world.phys.AABB(at).inflate(1));
        h.assertTrue(occupants.size() == 1 && occupants.getFirst().fromBucket(), "one released bluegill");
        return occupants.getFirst();
    }

    @GameTest
    public void localFinRimsOnlyRollAtWildAdmission(GameTestHelper h) {
        var level = h.getLevel();
        var type = SmallFaunaContent.BLUEGILL;
        var id = new UUID(138L ^ Long.rotateLeft(8, 23), 8);
        boolean male = Bluegill.maleOf(id);
        for (var reason : java.util.List.of(EntitySpawnReason.NATURAL, EntitySpawnReason.CHUNK_GENERATION,
                EntitySpawnReason.SPAWN_ITEM_USE, EntitySpawnReason.COMMAND)) {
            var fish = type.create(level, reason);
            fish.setUUID(id);
            fish.snapTo(center(h));
            fish.finalizeSpawn(level, level.getCurrentDifficultyAt(fish.blockPosition()), reason, null);
            boolean wild = reason == EntitySpawnReason.NATURAL || reason == EntitySpawnReason.CHUNK_GENERATION;
            h.assertTrue(fish.claimFreshCoat() && !fish.claimFreshCoat(), "one fin draw");
            byte choice = ShinyCharm.bluegillChoice(id, fish.finOrigin(), () -> true);
            h.assertTrue(choice == (wild ? 9 : 8), "fin draw for " + reason);
            var rows = new java.util.ArrayList<CompoundTag>();
            var row = ShinyCharm.appendGenerated(rows, id, choice, () -> {
                var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
                h.assertTrue(fish.save(out), "serialize fish");
                rows.add(out.buildResult());
            });
            var saved = type.create(level, EntitySpawnReason.LOAD);
            saved.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), row));
            h.assertFalse(saved.claimFreshCoat(), "restored fish");
            ShinyCharm.onSpawn(level, saved);
            checkBluegill(h, saved, male, choice);
            var released = releaseBluegill(h, bluegillBucket(saved), bluegillId(!male, !wild));
            checkBluegill(h, released, male, choice);
            h.assertFalse(released.claimFreshCoat(), "bucket cannot retry");
        }
        checkBluegill(h, releaseBluegill(h, new CompoundTag(), id), male, -1);
        h.succeed();
    }

    @GameTest
    public void bluegillKeepSexAndFinRimsAcrossBucketsAndReloads(GameTestHelper h) {
        var level = h.getLevel();
        var at = center(h);
        String key = "realistic_worldgen:coat";
        for (boolean male : new boolean[]{false, true}) for (boolean hit : new boolean[]{false, true}) {
            var fish = SmallFaunaContent.BLUEGILL.create(level, EntitySpawnReason.NATURAL);
            fish.setUUID(bluegillId(male, hit));
            fish.snapTo(at);
            int stored = hit ? 9 : 8;
            h.assertTrue(fish.male() == male && ShinyCharm.roll(fish.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(fish.getUUID()) == stored, "fixed bluegill draw");
            for (int raw = -1; raw <= 7; raw++) {
                var old = (Bluegill) withOldCoat(h, fish, raw);
                ShinyCharm.onSpawn(level, old);
                checkBluegill(h, old, male, raw);
                var tag = bluegillBucket(old);
                h.assertFalse(tag.contains(key), "legacy capture cannot manufacture a fin decision " + raw);
                if (raw >= 0) tag.putByte(key, (byte) raw);
                checkBluegill(h, releaseBluegill(h, tag, bluegillId(!male, true)), male, -1);
            }
            SmallFaunaStock.prepare(fish, at.x, at.y, at.z, 0);
            fish.finalizeSpawn(level, level.getCurrentDifficultyAt(fish.blockPosition()), EntitySpawnReason.NATURAL, null);
            h.assertTrue(level.addFreshEntity(fish), "admit stocked bluegill");
            try {
                h.assertFalse(fish.shouldBeSaved() || fish.claimFreshCoat(), "one draw without retaining temporary stock");
                fish.setPersistenceRequired();
                checkBluegill(h, fish, male, stored);
                var saved = (Bluegill) reload(h, fish);
                saved.setUUID(bluegillId(male, !hit));
                ShinyCharm.onSpawn(level, saved);
                checkBluegill(h, saved, male, stored);
                var tag = bluegillBucket(saved);
                h.assertTrue(tag.getByteOr(key, (byte) -1) == stored, "bucket carries both hits and misses");
                var released = releaseBluegill(h, tag, bluegillId(!male, !hit));
                checkBluegill(h, released, male, stored);
                var copy = (Bluegill) reload(h, released);
                h.assertTrue(copy.fromBucket(), "bucket provenance survives reload");
                checkBluegill(h, copy, male, stored);
            } finally { fish.discard(); }
        }
        checkBluegill(h, releaseBluegill(h, new CompoundTag(), bluegillId(true, true)), true, -1);
        var blank = new ItemStack(SmallFaunaContent.BUCKET_OF_BLUEGILL);
        var original = emptyBluegillBucket(h, h.makeMockServerPlayerInLevel(), blank, BlockPos.containing(at));
        try {
            checkBluegill(h, original, Bluegill.maleOf(original.getUUID()), -1);
        } finally { original.discard(); }
        h.succeed();
    }

    @GameTest
    public void onlyFreshYellowSeahorsesDrawAndNoBucketCanReroll(GameTestHelper h) {
        var level=h.getLevel();
        var type=SeahorseContent.SEAHORSE;
        var winner=new UUID(0x7123,9);
        var miss=new UUID(0x7123,11);
        // WildlifeCourtship.birth uses the bare BREEDING factory without a native color draw.
        var young=type.create(level,EntitySpawnReason.BREEDING);
        young.setUUID(winner);
        ShinyCharm.onSpawn(level,young);
        h.assertTrue("yellow".equals(WildlifeJournal.form("seahorse",young)), "constructor yellow stays native");
        for (var color:SeahorseRules.Variant.values()) for (boolean hit:new boolean[]{false,true}) {
            var fish=type.create(level,EntitySpawnReason.NATURAL);
            fish.snapTo(center(h));
            fish.finalizeSpawn(level,level.getCurrentDifficultyAt(fish.blockPosition()),EntitySpawnReason.NATURAL,null);
            fish.setVariant(color);
            fish.setMale(hit);
            fish.setUUID(hit?winner:miss);
            var nativeKey=color.name().toLowerCase(java.util.Locale.ROOT);
            var form=hit&&color==SeahorseRules.Variant.YELLOW?"field_a":nativeKey;
            var old=(Seahorse)withOldCoat(h,fish,-1);
            ShinyCharm.onSpawn(level,old);
            h.assertTrue(WildlifeJournal.form("seahorse",old).equals(nativeKey),"old resident "+nativeKey);
            var legacy=old.getBucketItemStack();
            old.saveToBucketTag(legacy);
            var legacyTag=legacy.get(DataComponents.BUCKET_ENTITY_DATA).copyTag();
            h.assertTrue(!legacyTag.contains("realistic_worldgen:coat"),"untagged resident");
            var restored=type.create(level,EntitySpawnReason.BUCKET);
            restored.loadFromBucketTag(legacyTag);
            restored.setFromBucket(true);
            restored.setUUID(winner);
            ShinyCharm.onSpawn(level,restored);
            h.assertTrue(WildlifeJournal.form("seahorse",restored).equals(nativeKey),"old bucket "+nativeKey);
            h.assertTrue(level.addFreshEntity(fish),"admitted fish");
            try {
                var current=(Seahorse)reload(h,fish);
                for (int trip=0;trip<2;trip++) {
                    var bucket=current.getBucketItemStack();
                    current.saveToBucketTag(bucket);
                    current=type.create(level,EntitySpawnReason.BUCKET);
                    current.loadFromBucketTag(bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
                    current.setFromBucket(true);
                    current.setUUID(hit?miss:winner);
                    ShinyCharm.onSpawn(level,current);
                    h.assertTrue(current.variant()==color && current.male()==hit && current.shouldBeSaved()
                            && form.equals(WildlifeJournal.form("seahorse",current))
                            && java.util.Objects.equals(WildlifeMorphs.palette("seahorse",form),WildlifeMorphs.palette(current)),
                            "retained "+form+" after trip "+trip);
                }
            } finally {
                fish.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void shoreCrabsKeepTheirBurrowAndTheirFirstDraw(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var crab = org.realisticworldgen.fabric.ShoreLife.CRAB.create(level, EntitySpawnReason.NATURAL);
            crab.snapTo(center(h));
            crab.finalizeSpawn(level, level.getCurrentDifficultyAt(crab.blockPosition()), EntitySpawnReason.NATURAL, null);
            crab.setUUID(new UUID(0x43524142, hit ? 7 : 0));
            var burrow = crab.blockPosition().below();
            crab.keep(burrow);
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.freshFieldChoice(crab.getUUID()) == stored, "crab field draw");
            checkFieldMark(h, "crab", crab, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (org.realisticworldgen.fabric.Crab) withOldCoat(h, crab, raw);
                h.assertTrue(burrow.equals(old.kept()), "old burrow survives");
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "crab", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(crab), "admit crab");
            try {
                h.assertFalse(crab.claimFreshCoat(), "crab admission consumed its draw");
                checkFieldMark(h, "crab", crab, stored, hit);
                var saved = (org.realisticworldgen.fabric.Crab) reload(h, crab);
                saved.setUUID(new UUID(0x43524142, hit ? 0 : 7));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "crab", saved, stored, hit);
                h.assertTrue(burrow.equals(saved.kept()), "mottling preserves burrow");
                saved.setAlarm(true);
                saved.setBurrowing(.45f);
                checkFieldMark(h, "crab", reload(h, saved), stored, hit);
            } finally { crab.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void aRockPoolAffectsOnlyTheFirstShoreCrabChoice(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(2, 2, 2));
        var at = new BlockPos((origin.getX() & ~15) + 8, level.getSeaLevel(), (origin.getZ() & ~15) + 8);
        var prior = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (var p : java.util.List.of(at, at.east(), at.below(), at.below().east())) prior.put(p, level.getBlockState(p));
        var crab = org.realisticworldgen.fabric.ShoreLife.CRAB.create(level, EntitySpawnReason.NATURAL);
        crab.setUUID(new UUID(0x43524142, 19));
        crab.snapTo(Vec3.atBottomCenterOf(at));
        try {
            level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(at.east(), Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(at.below().east(), Blocks.WATER.defaultBlockState(), 2);
            level.setBlock(at.below(), Blocks.MUD.defaultBlockState(), 2);
            h.assertTrue(ShinyCharm.crabChoice(crab.getUUID(), level, null, at) == ShinyCharm.FRESH_BASE, "mudflat");
            level.setBlock(at.below(), Blocks.STONE.defaultBlockState(), 2);
            for (int raw : new int[]{-1, 0, 3, 8, 9}) {
                var old = withOldCoat(h, crab, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "crab", old, raw, raw == 9);
            }
            h.assertTrue(level.addFreshEntity(crab), "fresh shore crab");
            checkFieldMark(h, "crab", crab, 9, true);
            level.setBlock(at.below(), Blocks.MUD.defaultBlockState(), 2);
            var loaded = reload(h, crab);
            ShinyCharm.onSpawn(level, loaded);
            checkFieldMark(h, "crab", loaded, 9, true);
        } finally {
            crab.discard();
            prior.forEach((p, state) -> level.setBlock(p, state, 2));
        }
        h.succeed();
    }

    @GameTest
    public void crabJournalFollowsOnlyTheVisibleCoat(GameTestHelper h) {
        var level = h.getLevel();
        var watcher = h.makeMockServerPlayerInLevel();
        watcher.setGameMode(GameType.SURVIVAL);
        var eyeLine = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 1)));
        watcher.snapTo(eyeLine, 0, 0);
        watcher.setYHeadRot(0);
        watcher.yHeadRotO = 0;
        var book = level.getServer().getAdvancements().get(
                net.minecraft.resources.Identifier.parse("realistic_worldgen:wildlife/field_guide_v2"));
        var journal = watcher.getAdvancements();
        var progress = journal.getOrStartProgress(book);
        var base = progress.getCriterion("crab.base");
        var mottle = progress.getCriterion("crab.field_a");
        var crab = org.realisticworldgen.fabric.ShoreLife.CRAB.create(level, EntitySpawnReason.NATURAL);
        crab.setUUID(new UUID(0x43524142, 52));
        crab.snapTo(eyeLine.add(0, watcher.getEyeHeight() - .25, 4));
        h.assertTrue(level.addFreshEntity(crab), "admit shore crab");
        try {
            h.assertTrue("field_a".equals(WildlifeJournal.form("crab", crab)), "visible mottled shell");
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(!base.isDone() && mottle.isDone(), "credit only the mottle");
            var discovered = mottle.getObtained();
            WildlifeJournal.observe(level, watcher);
            h.assertTrue(!base.isDone() && discovered.equals(mottle.getObtained())
                    && !journal.award(book, "crab.field_a"), "one award per visible coat");
        } finally { crab.discard(); }
        h.succeed();
    }

    @GameTest
    public void secretarybirdsKeepTheirFirstWristMarkAfterReload(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean hit : new boolean[]{false, true}) {
            var bird = SecretarybirdContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            bird.snapTo(center(h));
            bird.setUUID(new UUID(0x57494e47, hit ? 4000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(bird.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(bird.getUUID()) == stored, "ordinary marking at rare UUID");
            checkFieldMark(h, "secretarybird", bird, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, bird, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "secretarybird", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(bird), "admit secretarybird");
            try {
                h.assertFalse(bird.claimFreshCoat(), "admission consumed its draw");
                checkFieldMark(h, "secretarybird", bird, stored, hit);
                var saved = (Secretarybird) reload(h, bird);
                h.assertFalse(saved.claimFreshCoat(), "no draw on reload");
                saved.setUUID(new UUID(0x57494e47, hit ? 0 : 4000));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, "secretarybird", saved, stored, hit);
            } finally { bird.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void sugarGlidersKeepTheirFirstCoatThroughTamingAndBreeding(GameTestHelper h) {
        var level = h.getLevel();
        var owner = h.makeMockServerPlayerInLevel();
        String id = "sugar_glider";
        var mate = GliderContent.SUGAR_GLIDER.create(level, EntitySpawnReason.NATURAL);
        mate.tame(owner);
        for (boolean hit : new boolean[]{false, true}) {
            var glider = GliderContent.SUGAR_GLIDER.create(level, EntitySpawnReason.NATURAL);
            glider.snapTo(center(h));
            glider.setUUID(new UUID(0x52454546, hit ? 3000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(glider.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(glider.getUUID()) == stored, "ordinary draw at rare UUID");
            checkFieldMark(h, id, glider, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = withOldCoat(h, glider, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, id, old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(glider), "admit glider");
            try {
                h.assertFalse(glider.claimFreshCoat(), "admission consumed the roll");
                checkFieldMark(h, id, glider, stored, hit);
                glider.tame(owner);
                var saved = (SugarGlider) reload(h, glider);
                h.assertTrue(saved.isOwnedBy(owner) && !saved.claimFreshCoat(), "owner and roll survive reload");
                saved.setUUID(new UUID(0x52454546, hit ? 0 : 3000));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, id, saved, stored, hit);
                var pup = (SugarGlider) glider.getBreedOffspring(level, mate);
                pup.setBaby(true);
                pup.snapTo(center(h));
                pup.setUUID(new UUID(0x52454546, hit ? 1000 : 22000));
                h.assertTrue(pup.isOwnedBy(owner) && level.addFreshEntity(pup), "new owned pup");
                try {
                    int childCoat = hit ? 8 : 9;
                    checkFieldMark(h, id, pup, childCoat, !hit);
                    var grown = (SugarGlider) reload(h, pup);
                    grown.setAge(0);
                    ShinyCharm.onSpawn(level, grown);
                    h.assertTrue(grown.isOwnedBy(owner) && !grown.claimFreshCoat(), "adult keeps owner and coat");
                    checkFieldMark(h, id, grown, childCoat, !hit);
                    checkFieldMark(h, id, glider, stored, hit);
                } finally { pup.discard(); }
            } finally { glider.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void glassFrogsKeepTheirFirstEyespotDrawThroughMetamorphosis(GameTestHelper h) {
        var level = h.getLevel();
        String id = "glass_frog";
        for (boolean hit : new boolean[]{false, true}) {
            var adult = GlassFrogContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            adult.snapTo(center(h));
            adult.finalizeSpawn(level, level.getCurrentDifficultyAt(adult.blockPosition()), EntitySpawnReason.NATURAL, null);
            adult.setUUID(new UUID(0x46524f47, hit ? 0 : 1000));
            int stored = hit ? 9 : 8;
            h.assertTrue(!adult.isBaby() && ShinyCharm.roll(adult.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(adult.getUUID()) == stored, "ordinary glass frog at rare UUID");
            checkFieldMark(h, id, adult, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (GlassFrog) withOldCoat(h, adult, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, id, old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(adult), "admit adult glass frog");
            try {
                h.assertFalse(adult.claimFreshCoat(), "adult admission consumed the draw");
                checkFieldMark(h, id, adult, stored, hit);
                var saved = (GlassFrog) reload(h, adult);
                saved.setUUID(new UUID(0x46524f47, hit ? 1000 : 0));
                ShinyCharm.onSpawn(level, saved);
                checkFieldMark(h, id, saved, stored, hit);

                // Clutch.tick passes the guarding adult as both parents and sets the hatchling age.
                var larva = (GlassFrog) adult.getBreedOffspring(level, adult);
                larva.setAge(-12000);
                larva.snapTo(center(h));
                larva.setUUID(new UUID(0x46524f47, hit ? 2000 : 24000));
                int childCoat = hit ? 8 : 9;
                h.assertTrue(ShinyCharm.freshFieldChoice(larva.getUUID()) == childCoat
                        && level.addFreshEntity(larva), "admit a tadpole with its own opposite draw");
                try {
                    checkFieldMark(h, id, larva, childCoat, false);
                    for (int raw = -1; raw <= 7; raw++) {
                        var old = (GlassFrog) withOldCoat(h, larva, raw);
                        ShinyCharm.onSpawn(level, old);
                        checkFieldMark(h, id, old, raw, false);
                        old.setAge(0);
                        checkFieldMark(h, id, old, raw, false);
                    }
                    var grown = (GlassFrog) reload(h, larva);
                    grown.setUUID(new UUID(0x46524f47, hit ? 24000 : 2000));
                    ShinyCharm.onSpawn(level, grown);
                    h.assertTrue(grown.getAge() == -12000 && !grown.claimFreshCoat(), "hatchling age and draw survive");
                    grown.setAge(-1);
                    checkFieldMark(h, id, grown, childCoat, false);
                    grown.setAge(0);
                    checkFieldMark(h, id, grown, childCoat, !hit);
                    checkFieldMark(h, id, reload(h, grown), childCoat, !hit);
                    checkFieldMark(h, id, adult, stored, hit);
                } finally { larva.discard(); }
            } finally { adult.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void gorillasKeepOneNoseFoldDecisionThroughGrowthAndSilverbackChanges(GameTestHelper h) {
        var level = h.getLevel();
        var sire = GorillaContent.TYPE.create(level, EntitySpawnReason.NATURAL);
        sire.setSilverback(true);
        for (boolean hit : new boolean[]{false, true}) {
            var dam = GorillaContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            dam.snapTo(center(h));
            dam.setUUID(new UUID(0x474f5249, hit ? 9000 : 0));
            int stored = hit ? 9 : 8;
            h.assertTrue(ShinyCharm.roll(dam.getUUID(), false) == 0
                    && ShinyCharm.freshFieldChoice(dam.getUUID()) == stored, "ordinary draw at rare UUID");
            checkFieldMark(h, "gorilla", dam, -1, false);
            for (int raw = -1; raw <= 7; raw++) {
                var old = (Gorilla) withOldCoat(h, dam, raw);
                ShinyCharm.onSpawn(level, old);
                checkFieldMark(h, "gorilla", old, raw, false);
                old.setSilverback(true);
                checkFieldMark(h, "gorilla", old, raw, false);
            }
            h.assertTrue(level.addFreshEntity(dam), "admit adult gorilla");
            try {
                h.assertFalse(dam.claimFreshCoat(), "admission consumed the roll");
                checkFieldMark(h, "gorilla", dam, stored, hit);
                var infant = (Gorilla) dam.getBreedOffspring(level, sire);
                infant.setBaby(true);
                infant.snapTo(center(h));
                infant.setUUID(new UUID(0x474f5249, hit ? 1000 : 17000));
                h.assertTrue(level.addFreshEntity(infant), "admit infant gorilla");
                try {
                    int childCoat = hit ? 8 : 9;
                    checkFieldMark(h, "gorilla", infant, childCoat, false);
                    var grown = (Gorilla) reload(h, infant);
                    h.assertTrue(grown.isBaby() && dam.getUUID().equals(grown.parent())
                            && grown.sameTroop(sire) && !grown.claimFreshCoat(), "infant keeps family and draw");
                    checkFieldMark(h, "gorilla", grown, childCoat, false);
                    grown.setAge(0);
                    grown.setUUID(new UUID(0x474f5249, hit ? 17000 : 1000));
                    ShinyCharm.onSpawn(level, grown);
                    checkFieldMark(h, "gorilla", grown, childCoat, !hit);
                    grown.setSilverback(true);
                    checkFieldMark(h, "gorilla", grown, childCoat, !hit);
                    var saved = (Gorilla) reload(h, grown);
                    h.assertTrue(saved.silverback(), "silverback survives reload");
                    checkFieldMark(h, "gorilla", saved, childCoat, !hit);
                    saved.setSilverback(false);
                    checkFieldMark(h, "gorilla", saved, childCoat, !hit);
                    checkFieldMark(h, "gorilla", dam, stored, hit);
                } finally { infant.discard(); }
            } finally { dam.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void canaryCagesKeepSexAndPlumageWithoutRerolling(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.MAIN_HAND;
        var pos = BlockPos.containing(center(h));
        var face = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        player.snapTo(center(h).add(1, 0, 0));
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        String key = "realistic_worldgen:coat";
        for (boolean marked : new boolean[]{false, true}) {
            var bird = CanaryContent.CANARY.create(level, EntitySpawnReason.COMMAND);
            bird.snapTo(center(h).add(0, 1, 0));
            bird.setUUID(new UUID(0x474f5249, marked ? 9000 : 0));
            bird.setMale(!marked);
            int stored = marked ? 9 : 8;
            h.assertTrue(level.addFreshEntity(bird), "admit canary before capture");
            checkFieldMark(h, "canary", bird, stored, marked);
            player.setItemInHand(hand, new ItemStack(CanaryContent.CANARY_CAGE));
            player.interactOn(bird, hand, Vec3.ZERO);
            var cage = player.getItemInHand(hand);
            h.assertTrue(!bird.isAlive() && cage.is(CanaryContent.CAGED_CANARY), "one captured canary");
            var tag = cage.get(DataComponents.BUCKET_ENTITY_DATA).copyTag();
            h.assertTrue(tag.getByteOr(key, (byte) -1) == stored && tag.getBooleanOr("CanaryMale", marked) == !marked,
                    "cage preserves both ordinary outcomes and sex");
            checkCanaryRelease(h, player, face, stored, !marked);
        }
        player.setItemInHand(hand, new ItemStack(CanaryContent.CAGED_CANARY));
        checkCanaryRelease(h, player, face, -1, null);
        // Sex only, a retired coat byte, or the right number under the wrong tag type.
        for (var old : new net.minecraft.nbt.Tag[]{null, net.minecraft.nbt.ByteTag.valueOf((byte) 3),
                net.minecraft.nbt.IntTag.valueOf(9)}) {
            var cage = new ItemStack(CanaryContent.CAGED_CANARY);
            net.minecraft.world.item.component.CustomData.update(DataComponents.BUCKET_ENTITY_DATA, cage, tag -> {
                tag.putBoolean("CanaryMale", true);
                if (old != null) tag.put(key, old);
            });
            player.setItemInHand(hand, cage);
            checkCanaryRelease(h, player, face, -1, true);
        }
        h.succeed();
    }

    private static void checkCanaryRelease(GameTestHelper h, net.minecraft.world.entity.player.Player player,
                                           BlockHitResult face, int stored, Boolean male) {
        var hand = InteractionHand.MAIN_HAND;
        var use = new net.minecraft.world.item.context.UseOnContext(player, hand, face);
        h.assertTrue(player.getItemInHand(hand).useOn(use).consumesAction(), "release canary");
        var birds = h.getLevel().getEntitiesOfClass(Canary.class, player.getBoundingBox().inflate(3));
        h.assertTrue(player.getItemInHand(hand).is(CanaryContent.CANARY_CAGE) && birds.size() == 1,
                "one empty cage and one bird");
        var released = birds.getFirst();
        try {
            h.assertTrue(!released.claimFreshCoat() && (male == null || released.male() == male),
                    "release closes the draw and restores saved sex");
            checkFieldMark(h, "canary", released, stored, stored == 9);
            var restored = (Canary) reload(h, released);
            restored.setUUID(new UUID(0x474f5249, stored == 9 ? 0 : 9000));
            ShinyCharm.onSpawn(h.getLevel(), restored);
            h.assertTrue(restored.male() == released.male(), "released sex persists through reload");
            checkFieldMark(h, "canary", restored, stored, stored == 9);
        } finally { released.discard(); }
    }

    static void checkWalrusOrGiraffe(GameTestHelper h, Entity animal, int raw, String visible) {
        String species = animal instanceof Giraffe ? "giraffe" : "walrus";
        boolean rare = visible.equals("shiny");
        h.assertTrue(WildlifeMorphs.eligible(animal) && savedFieldCoat(h, animal) == raw
                && RareCoat.present(animal) == rare && visible.equals(WildlifeJournal.form(species, animal))
                && java.util.Objects.equals(WildlifeMorphs.skinPalette(species, visible), WildlifeMorphs.skinPalette(animal)),
                species + " " + animal.getUUID() + " stored=" + raw + " expected=" + visible);
        if (animal instanceof org.realisticworldgen.fabric.Walrus seal)
            h.assertTrue(seal.pairedExtraTusks() == rare && seal.bull() == (!seal.isBaby()
                    && (seal.getUUID().getLeastSignificantBits() & 1) == 0), "tusk state independent of sex");
    }

    @GameTest
    public void walrusAndGiraffeBirthsKeepTheirOwnRareDrawThroughGrowthAndReload(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean walrus : new boolean[]{true, false}) for (boolean calf : new boolean[]{false, true}) {
            var type = walrus ? PackIceLife.WALRUS : GiraffeContent.GIRAFFE;
            var dam = type.create(level, EntitySpawnReason.NATURAL);
            var sire = type.create(level, EntitySpawnReason.NATURAL);
            var animal = calf ? dam.getBreedOffspring(level, sire) : dam;
            // Both sexes are possible on the natural winning residue.
            animal.setUUID(calf ? new UUID((1L << 32) | 75, 1) : new UUID(75, 0));
            animal.setBaby(calf);
            animal.snapTo(center(h));
            checkWalrusOrGiraffe(h, animal, -1, "base");
            for (int raw : new int[]{-1, 0, 1, 2, 3, 8, 9, 14, 15, 16, walrus ? 18 : 17}) {
                var old = withOldCoat(h, animal, raw);
                String prior = !walrus && raw == 1 ? "warm" : "base";
                ShinyCharm.onSpawn(level, old);
                checkWalrusOrGiraffe(h, old, raw, prior);
                checkWalrusOrGiraffe(h, reload(h, old), raw, prior);
            }
            h.assertTrue(level.addFreshEntity(animal), "admit new " + animal.getType());
            try {
                int award = walrus ? 17 : 18;
                checkWalrusOrGiraffe(h, animal, award, "shiny");
                var restored = (net.minecraft.world.entity.AgeableMob) reload(h, animal);
                h.assertTrue(restored.isBaby() == calf, "the first decision keeps its age");
                checkWalrusOrGiraffe(h, restored, award, "shiny");
                restored.setUUID(new UUID(0, 4));
                restored.setAge(0);
                ShinyCharm.onSpawn(level, restored);
                checkWalrusOrGiraffe(h, reload(h, restored), award, "shiny");
            } finally {
                animal.discard();
            }
        }
        var netted = GiraffeContent.GIRAFFE.create(level, EntitySpawnReason.NATURAL);
        netted.setUUID(new UUID(74, 1));
        netted.snapTo(center(h));
        var old = withOldCoat(h, netted, -1);
        ShinyCharm.onSpawn(level, old);
        checkWalrusOrGiraffe(h, reload(h, old), -1, "warm");
        h.succeed();
    }
}
