package org.realisticworldgen.fabric.fauna;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.fish.Salmon;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.panda.Panda;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.realisticworldgen.fabric.GliderContent;
import org.realisticworldgen.fabric.PlatypusContent;
import org.realisticworldgen.fabric.RiverObservation;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.planet.season.SeasonCoat.Coat;

public class WildlifeJournalGameTests {
    private static Identifier id(String key) {return Identifier.fromNamespaceAndPath("realistic_worldgen",key);}

    @GameTest
    public void anglerfishRecipesOnFirstInventorySync(GameTestHelper h) {
        var level=h.getLevel();
        var server=level.getServer();
        var rules=level.getGameRules();
        boolean limited=rules.get(GameRules.LIMITED_CRAFTING);
        try {
            rules.set(GameRules.LIMITED_CRAFTING,true,server);
            for(boolean upgrade:new boolean[]{false,true}) {
                var profile=new GameProfile(UUID.randomUUID(),upgrade?"FishReturn":"FishStart");
                var login=CommonListenerCookie.createInitial(profile,false);
                var player=new ServerPlayer(server,level,profile,login.clientInformation());
                var connection=new Connection(PacketFlow.SERVERBOUND);
                var channel=new EmbeddedChannel(connection);
                try {
                    // Restore the old stack before placeNewPlayer installs the inventory listener.
                    if(upgrade) {
                        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                        out.list("Inventory",ItemStackWithSlot.CODEC).add(new ItemStackWithSlot(30,
                                new ItemStack(AnglerfishContent.RAW_ANGLERFISH,7)));
                        var in=TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult());
                        player.getInventory().load(in.listOrEmpty("Inventory",ItemStackWithSlot.CODEC));
                    }
                    server.getPlayerList().placeNewPlayer(connection,player,login);
                    var book=player.getRecipeBook();
                    for(String method:List.of("smelting","smoking","campfire_cooking")) {
                        String name="cooked_anglerfish_from_"+method;
                        var adv=server.getAdvancements().get(id("recipes/food/"+name));
                        var key=ResourceKey.create(Registries.RECIPE,id(name));
                        h.assertTrue(adv!=null&&server.getRecipeManager().byKey(key).isPresent(),name);
                        h.assertTrue(player.getAdvancements().getOrStartProgress(adv).isDone()==upgrade
                                &&book.contains(key)==upgrade,"first inventory sync "+name);
                    }
                    if(upgrade) {
                        var stack=player.getInventory().getItem(30);
                        h.assertTrue(stack.is(AnglerfishContent.RAW_ANGLERFISH)&&stack.getCount()==7,"saved fish");
                    }
                    player.setGameMode(GameType.SURVIVAL);
                    var cooked=new ItemStack(AnglerfishContent.COOKED_ANGLERFISH);
                    var salt=new ItemStack(WorldgenContent.SALT);
                    var key=ResourceKey.create(Registries.RECIPE,id("salted_cooked_anglerfish"));
                    var salting=server.getAdvancements().get(id("recipes/food/salted_cooked_anglerfish"));
                    for(boolean known:new boolean[]{false,true}) {
                        if(known) {
                            player.getInventory().setItem(2,cooked.copy());
                            player.inventoryMenu.broadcastChanges();
                        }
                        h.assertTrue(salting!=null&&player.getAdvancements().getOrStartProgress(salting).isDone()==known
                                &&book.contains(key)==known,"salted recipe credit");
                        for(var pair:List.of(List.of(salt,cooked),List.of(cooked,salt))) {
                            var input=CraftingInput.of(2,1,pair);
                            var hit=server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow();
                            h.assertTrue(hit.id().equals(key)&&new ResultContainer().setRecipeUsed(player,hit)==known,
                                    "salted recipe with limited crafting");
                        }
                    }
                } finally {
                    try {
                        if(server.getPlayerList().getPlayer(player.getUUID())==player)server.getPlayerList().remove(player);
                    } finally {channel.finishAndReleaseAll();}
                }
            }
        } finally {rules.set(GameRules.LIMITED_CRAFTING,limited,server);}
        h.succeed();
    }

    @GameTest
    public void journalMatchesLiveRegistry(GameTestHelper helper) {
        var level=helper.getLevel();
        var registry=level.getServer().getAdvancements();
        var common=registry.get(id("wildlife/field_guide_v2")).value().criteria();
        var rare=registry.get(id("wildlife/rare_sightings_v2")).value().criteria();
        var roster=WildlifeMorphs.forms().keySet();
        helper.assertTrue(roster.containsAll(VanillaHabitats.ids())&&roster.containsAll(OuterFaunaContent.ids()),
                "every original species is still in the book");
        helper.assertTrue(roster.size()==259&&WildlifeMigration.matches(WildlifeMorphs.forms(),common.keySet(),rare.keySet()),"full register");
        for(String species:List.of("beaver","river_otter","plains_zebra","minecraft_fox","minecraft_cow","narwhal","starfish","walrus","giraffe")) {
            helper.assertTrue(rare.containsKey(species),"missing approved rare "+species);
        }
        for(String species:List.of("bee","sheep","copper_golem","iron_golem","snow_golem","allay",
                "skeleton_horse","parrot","armadillo")) {
            helper.assertFalse(rare.containsKey("minecraft_"+species),"retired shiny "+species);
        }
        for(var key:roster) {
            var type=BuiltInRegistries.ENTITY_TYPE.getOptional(WildlifeMorphs.speciesId(key)).orElseThrow();
            var mob=type.create(level,EntitySpawnReason.COMMAND);
            if(mob instanceof net.minecraft.world.entity.animal.equine.SkeletonHorse horse) horse.setTamed(true);
            helper.assertTrue(key.equals(WildlifeMorphs.species(mob)),"wrong species "+key);
            helper.assertTrue(WildlifeJournal.observable(mob),"not visible to observers "+key);
            mob.setUUID(new UUID(1,1));
            String form=WildlifeJournal.form(key,mob);
            helper.assertTrue(common.containsKey(key+"."+form),"missing field entry "+key+"."+form);
            var fresh=specimen(helper,key,new UUID(97473,5000));
            ShinyCharm.onSpawn(level,fresh);
            helper.assertTrue(rare.containsKey(key)==WildlifeJournal.form(key,fresh).equals("shiny"),"rare catalog "+key);
            helper.assertTrue(rare.containsKey(key)==RareCoat.present(fresh),"rare appearance "+key);
        }
        for(var key:rare.keySet()) helper.assertTrue(roster.contains(key),"unknown rare "+key);
        for(var key:common.keySet()) helper.assertTrue(roster.contains(key.split("\\.")[0]),"unknown "+key);
        helper.succeed();
    }

    private record Variants<T>(EntityType<?> type,DataComponentType<T> component,Iterable<? extends T> variants) {
        void select(Entity animal,String species,String host) {
            for(T variant:variants) {
                if(variant==Rabbit.Variant.EVIL) continue;
                animal.setComponent(component,variant);
                if(WildlifeJournal.form(species,animal).equals(host)) return;
            }
            throw new AssertionError("Missing native host "+species+"."+host);
        }
    }

    private static List<Variants<?>> nativeVariants(GameTestHelper h) {
        var registries=h.getLevel().registryAccess();
        return List.of(
                new Variants<>(EntityTypes.CAT,DataComponents.CAT_VARIANT,registries.lookupOrThrow(Registries.CAT_VARIANT).listElements().toList()),
                new Variants<>(EntityTypes.CHICKEN,DataComponents.CHICKEN_VARIANT,registries.lookupOrThrow(Registries.CHICKEN_VARIANT).listElements().toList()),
                new Variants<>(EntityTypes.COW,DataComponents.COW_VARIANT,registries.lookupOrThrow(Registries.COW_VARIANT).listElements().toList()),
                new Variants<>(EntityTypes.FROG,DataComponents.FROG_VARIANT,registries.lookupOrThrow(Registries.FROG_VARIANT).listElements().toList()),
                new Variants<>(EntityTypes.PIG,DataComponents.PIG_VARIANT,registries.lookupOrThrow(Registries.PIG_VARIANT).listElements().toList()),
                new Variants<>(EntityTypes.WOLF,DataComponents.WOLF_VARIANT,registries.lookupOrThrow(Registries.WOLF_VARIANT).listElements().toList()),
                new Variants<>(EntityTypes.AXOLOTL,DataComponents.AXOLOTL_VARIANT,List.of(Axolotl.Variant.values())),
                new Variants<>(EntityTypes.FOX,DataComponents.FOX_VARIANT,List.of(Fox.Variant.values())),
                new Variants<>(EntityTypes.HORSE,DataComponents.HORSE_VARIANT,List.of(net.minecraft.world.entity.animal.equine.Variant.values())),
                new Variants<>(EntityTypes.LLAMA,DataComponents.LLAMA_VARIANT,List.of(Llama.Variant.values())),
                new Variants<>(EntityTypes.TRADER_LLAMA,DataComponents.LLAMA_VARIANT,List.of(Llama.Variant.values())),
                new Variants<>(EntityTypes.MOOSHROOM,DataComponents.MOOSHROOM_VARIANT,List.of(MushroomCow.Variant.values())),
                new Variants<>(EntityTypes.PARROT,DataComponents.PARROT_VARIANT,List.of(Parrot.Variant.values())),
                new Variants<>(EntityTypes.RABBIT,DataComponents.RABBIT_VARIANT,List.of(Rabbit.Variant.values())),
                new Variants<>(EntityTypes.SALMON,DataComponents.SALMON_SIZE,List.of(Salmon.Variant.values())),
                new Variants<>(EntityTypes.TROPICAL_FISH,DataComponents.TROPICAL_FISH_PATTERN,List.of(TropicalFish.Pattern.values())));
    }

    // Pick a real native host before the one fresh roll. Never force a coat attachment.
    static Entity specimen(GameTestHelper h,String species,UUID id) {
        var type=BuiltInRegistries.ENTITY_TYPE.getOptional(WildlifeMorphs.speciesId(species)).orElseThrow();
        var animal=type.create(h.getLevel(),EntitySpawnReason.COMMAND);
        if(animal instanceof net.minecraft.world.entity.animal.equine.SkeletonHorse horse) horse.setTamed(true);
        animal.setUUID(id);
        // Select the native host after settlement, so snapTo in the roster tests cannot replace it.
        if (animal instanceof Starfish star) {
            star.settle(Double.NaN, p -> false);
            star.setVariant(Starfish.Variant.OCHRE_PURPLE);
        }
        // Rare split coloration is documented for the calico crayfish only.
        if (animal instanceof org.realisticworldgen.fabric.Crayfish crawfish)
            crawfish.setVariant(org.realisticworldgen.fabric.CrayfishVariant.CALICO);
        var mark=FieldMarks.get(species,"shiny");
        if(mark!=null && species.startsWith("minecraft_") && !mark.host().equals(WildlifeJournal.form(species,animal))) {
            if(animal instanceof Panda panda) {
                var gene=Panda.Gene.valueOf(mark.host().toUpperCase(java.util.Locale.ROOT));
                panda.setMainGene(gene);
                panda.setHiddenGene(gene);
            } else {
                nativeVariants(h).stream().filter(row->row.type()==type).findFirst().orElseThrow()
                        .select(animal,species,mark.host());
            }
        }
        if(mark!=null) h.assertTrue(WildlifeMorphs.eligible(animal),"expected host "+species+" "+mark.host());
        return animal;
    }

    private static <T> void checkVariants(GameTestHelper helper,Variants<T> row) {
        var type=row.type();
        var component=row.component();
        var variants=row.variants();
        var mob=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        mob.setUUID(new UUID(1701,1701));
        String name=WildlifeMorphs.species(mob);
        var remaining=new HashSet<>(WildlifeMorphs.forms().get(name));
        remaining.removeAll(List.of("real_a","real_b","shiny"));
        for(T variant:variants) {
            mob.setComponent(component,variant);
            if(variant==Rabbit.Variant.EVIL) {
                helper.assertTrue(WildlifeMorphs.species(mob)==null,"killer rabbit excluded");
                continue;
            }
            var form=WildlifeJournal.form(name,mob);
            helper.assertTrue(remaining.remove(form),name+" duplicate or missing native form "+form);
            for(String key:List.of("real_a","real_b","shiny")) {
                var mark=FieldMarks.get(name,key);
                if(mark==null && !key.equals("shiny")) continue;
                // Fixed field draws A, B and rare. Use a separate entity for each decision.
                int low=switch(key) {case "real_a" -> 5010; case "real_b" -> 5150; default -> 5000;};
                var fresh=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
                fresh.setComponent(component,variant);
                fresh.setUUID(new UUID(97473,low));
                if (fresh instanceof TropicalFish fish && mark != null) {
                    fish.setComponent(DataComponents.TROPICAL_FISH_BASE_COLOR,DyeColor.ORANGE);
                    fish.setComponent(DataComponents.TROPICAL_FISH_PATTERN_COLOR,DyeColor.WHITE);
                    ShinyCharm.naturalClownfish(fish);
                }
                ShinyCharm.onSpawn(helper.getLevel(),fresh);
                var saved=FormLifecycleGameTests.reload(helper,fresh);
                String expected=mark!=null&&mark.host().equals(form)?key:form;
                if(name.equals("minecraft_wolf")&&form.equals("pale")&&key.equals("shiny")) {
                    helper.assertTrue(expected.equals("pale"),"native pale wolf has no shiny");
                }
                for(var animal:List.of(fresh,saved)) {
                    helper.assertTrue(expected.equals(WildlifeJournal.form(name,animal))
                            &&variant.equals(animal.get(component))
                            &&java.util.Objects.equals(WildlifeMorphs.palette(name,expected),WildlifeMorphs.palette(animal)),
                            name+" native "+form+" draw "+key+" expected "+expected);
                }
            }
        }
        helper.assertTrue(remaining.isEmpty(),name+" unreachable forms "+remaining);
    }

    @GameTest
    public void platypusBillsEarnOnlyTheVisibleOrdinaryEntry(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var book = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var base = book.getCriterion("platypus.base");
        var mottled = book.getCriterion("platypus.field_a");
        var rare = registry.get(id("wildlife/rare_sightings_v2"));
        h.assertTrue(base != null && mottled != null && !rare.value().criteria().containsKey("platypus"),
                "two ordinary platypus entries");
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        for (boolean hit : new boolean[]{true, false}) {
            var animal = PlatypusContent.PLATYPUS.create(level, EntitySpawnReason.NATURAL);
            animal.setUUID(new UUID(0x504c4154, hit ? 14000 : 1000));
            animal.snapTo(origin.add(0, player.getEyeHeight() - .19, 3));
            try {
                h.assertTrue(level.addFreshEntity(animal), "admit platypus");
                level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                WildlifeJournal.observe(level, player);
                h.assertTrue(!base.isDone() && mottled.isDone() == !hit, "no new bill sighting through stone");
                level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                WildlifeJournal.observe(level, player);
                h.assertTrue(mottled.isDone() && base.isDone() == !hit, "only the visible bill earns credit");
            } finally {
                level.setBlockAndUpdate(wall, before);
                animal.discard();
            }
        }
        h.assertFalse(journal.getOrStartProgress(rare).hasProgress()
                || journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand"))).isDone(),
                "neither bill earns rare credit");
        h.succeed();
    }

    @GameTest
    public void reefSharkDiscoveryFollowsTheVisibleFinAndKeepsPiebaldPups(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var guide = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var base = guide.getCriterion("reef_shark.base");
        var cap = guide.getCriterion("reef_shark.field_a");
        var rare = journal.getOrStartProgress(registry.get(id("wildlife/rare_sightings_v2"))).getCriterion("reef_shark");
        var first = journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand")));
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        for (int low : new int[]{37005, 29001}) {
            var shark = ReefSharkContent.type().create(level, EntitySpawnReason.NATURAL);
            shark.setUUID(new UUID(0x152454546L, low));
            shark.setAge(-24000);
            shark.snapTo(origin.add(0, player.getEyeHeight() - .1, 2));
            try {
                h.assertTrue(level.addFreshEntity(shark), "admit pup");
                level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                WildlifeJournal.observe(level, player);
                if (low == 37005) {
                    h.assertTrue(base.isDone() && !cap.isDone() && !rare.isDone(), "pup conceals the adult cap");
                    shark.setAge(0);
                    shark.snapTo(origin.add(0, player.getEyeHeight() - .17, 2));
                    level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                    WildlifeJournal.observe(level, player);
                    h.assertFalse(cap.isDone(), "no cap credit through stone");
                    level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                    WildlifeJournal.observe(level, player);
                    h.assertTrue(cap.isDone() && !rare.isDone() && !first.isDone(), "visible adult cap is ordinary");
                } else {
                    h.assertTrue(rare.isDone() && first.isDone(), "piebald pup keeps rare credit");
                }
            } finally {
                level.setBlockAndUpdate(wall, before);
                shark.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void catfishSpotsCountOnlyWhenVisibleAfterBucketRelease(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var guide = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var base = guide.getCriterion("catfish.base");
        var spots = guide.getCriterion("catfish.field_a");
        var piebald = journal.getOrStartProgress(registry.get(id("wildlife/rare_sightings_v2"))).getCriterion("catfish");
        var first = journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand")));
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var target = origin.add(0, player.getEyeHeight() - .2, 2);
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        for (int low : new int[]{42005, 5, 39001}) {
            var fish = CatfishContent.CATFISH.create(level, EntitySpawnReason.NATURAL);
            fish.setUUID(new UUID(0x143415446L, low));
            fish.setSize(1.1F);
            fish.snapTo(target);
            Catfish released = null;
            try {
                h.assertTrue(level.addFreshEntity(fish), "admit catfish");
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
                player.interactOn(fish, InteractionHand.MAIN_HAND, Vec3.ZERO);
                var bucket = player.getMainHandItem();
                h.assertTrue(fish.isRemoved() && bucket.is(CatfishContent.BUCKET_OF_CATFISH), "caught catfish");
                var at = from.south(2);
                ((net.minecraft.world.item.MobBucketItem) bucket.getItem()).checkExtraContent(player, level, bucket, at);
                var fishHere = level.getEntitiesOfClass(Catfish.class, new net.minecraft.world.phys.AABB(at).inflate(1));
                h.assertTrue(fishHere.size() == 1, "one released catfish");
                released = fishHere.getFirst();
                h.assertTrue(released.fromBucket() && !released.getUUID().equals(fish.getUUID()), "fresh release UUID");
                h.assertTrue(released.scale() == 1.1F, "release keeps size");
                released.snapTo(target);
                level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                WildlifeJournal.observe(level, player);
                var slot = low == 42005 ? spots : low == 5 ? base : piebald;
                h.assertFalse(slot.isDone(), "capture and hidden release grant no credit");
                level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                WildlifeJournal.observe(level, player);
                h.assertTrue(spots.isDone() && base.isDone() == (low != 42005)
                        && piebald.isDone() == (low == 39001) && first.isDone() == (low == 39001),
                        "only the exposed catfish earns its own entry " + low);
            } finally {
                level.setBlockAndUpdate(wall, before);
                if (!fish.isRemoved()) fish.discard();
                if (released != null) released.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void brookTroutSightingsFollowVisibleFishAfterBucketRelease(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var guide = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var base = guide.getCriterion("brook_trout.base");
        var gold = guide.getCriterion("brook_trout.field_a");
        var aurora = journal.getOrStartProgress(registry.get(id("wildlife/rare_sightings_v2"))).getCriterion("brook_trout");
        var first = journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand")));
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var target = origin.add(0, player.getEyeHeight() - .15, 2);
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        for (int low : new int[]{7004, 4, 6000}) {
            var fish = BrookTroutContent.BROOK_TROUT.create(level, EntitySpawnReason.NATURAL);
            fish.setUUID(new UUID(0x42524f4f, low));
            fish.snapTo(target);
            BrookTrout released = null;
            try {
                h.assertTrue(level.addFreshEntity(fish), "admit trout");
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
                player.interactOn(fish, InteractionHand.MAIN_HAND, Vec3.ZERO);
                var bucket = player.getMainHandItem();
                h.assertTrue(fish.isRemoved() && bucket.is(BrookTroutContent.BUCKET_OF_BROOK_TROUT), "caught trout");
                var at = from.south(2);
                ((net.minecraft.world.item.MobBucketItem) bucket.getItem()).checkExtraContent(player, level, bucket, at);
                var fishHere = level.getEntitiesOfClass(BrookTrout.class, new net.minecraft.world.phys.AABB(at).inflate(1));
                h.assertTrue(fishHere.size() == 1, "one released trout");
                released = fishHere.getFirst();
                h.assertTrue(released.fromBucket() && !released.getUUID().equals(fish.getUUID()), "fresh release UUID");
                released.snapTo(target);
                level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                WildlifeJournal.observe(level, player);
                var slot = low == 7004 ? gold : low == 4 ? base : aurora;
                h.assertFalse(slot.isDone(), "capture and hidden release grant no credit");
                level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                WildlifeJournal.observe(level, player);
                h.assertTrue(gold.isDone() && base.isDone() == (low != 7004)
                        && aurora.isDone() == (low == 6000) && first.isDone() == (low == 6000),
                        "only the exposed trout earns its own entry " + low);
            } finally {
                level.setBlockAndUpdate(wall, before);
                if (!fish.isRemoved()) fish.discard();
                if (released != null) released.discard();
            }
        }
        h.succeed();
    }

    @GameTest
    public void bluegillFinRimsCountOnlyOnASightedFishAfterRelease(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var guide = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var base = guide.getCriterion("bluegill.base");
        var rims = guide.getCriterion("bluegill.field_a");
        h.assertTrue(base != null && rims != null, "two ordinary bluegill entries");
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var target = origin.add(0, player.getEyeHeight() - .15, 2);
        var fish = SmallFaunaContent.BLUEGILL.create(level, EntitySpawnReason.NATURAL);
        fish.setUUID(new UUID(0x4247494c, 72000));
        fish.snapTo(target);
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        Bluegill released = null;
        try {
            h.assertTrue(level.addFreshEntity(fish) && !fish.male(), "admit marked female");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            player.interactOn(fish, InteractionHand.MAIN_HAND, Vec3.ZERO);
            var bucket = player.getMainHandItem();
            h.assertTrue(fish.isRemoved() && bucket.is(SmallFaunaContent.BUCKET_OF_BLUEGILL), "caught bluegill");
            WildlifeJournal.observe(level, player);
            h.assertFalse(base.isDone() || rims.isDone(), "capture is not a sighting");
            released = FormLifecycleGameTests.emptyBluegillBucket(h, player, bucket, from.south(2));
            h.assertTrue(!released.getUUID().equals(fish.getUUID()) && !released.male()
                    && "field_a".equals(WildlifeJournal.form("bluegill", released)), "female keeps rims under a new UUID");
            released.snapTo(target);
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            WildlifeJournal.observe(level, player);
            h.assertFalse(base.isDone() || rims.isDone(), "wall hides the fish");
            level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
            WildlifeJournal.observe(level, player);
            h.assertTrue(rims.isDone() && !base.isDone(), "only visible fin rims earn credit");
            h.assertFalse(journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand"))).isDone()
                    || journal.getOrStartProgress(registry.get(id("wildlife/rare_sightings_v2"))).hasProgress(),
                    "pale fin rims grant no rare credit");
        } finally {
            level.setBlockAndUpdate(wall, before);
            if (!fish.isRemoved()) fish.discard();
            if (released != null) released.discard();
        }
        h.succeed();
    }

    @GameTest
    public void snapperHeadMarkingsEarnOnlyTheVisibleOrdinaryEntry(GameTestHelper h) {
        observeOrdinaryMark(h, "alligator_snapping_turtle", SnapperContent.TYPE, .19,
                new UUID(0x534e4150, 23000), new UUID(0x534e4150, 1000));
    }

    @GameTest
    public void shoebillSpotsRequireTheirOwnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "shoebill", ShoebillContent.TYPE, 1.37,
                new UUID(0x53484f45, 41000), new UUID(0x53484f45, 1000));
    }

    @GameTest
    public void basiliskFlankStripeRequiresItsOwnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "common_basilisk", BasiliskContent.TYPE, .34,
                new UUID(0x42415349, 4000), new UUID(0x42415349, 1000));
    }

    @GameTest
    public void komodoBarsRequireTheirOwnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "komodo_dragon", KomodoContent.TYPE, .61,
                new UUID(0x4b4f4d4f, 11000), new UUID(0x4b4f4d4f, 1000));
    }

    @GameTest
    public void onlyAnUnobstructedAdultHenWithTheSaddleGrantsItsEntry(GameTestHelper h) {
        observeOrdinaryMark(h, "duck", org.realisticworldgen.fabric.DuckContent.DUCK, .62,
                new UUID(0x4455434b, 55), new UUID(0x4455434b, 3));
    }

    @GameTest
    public void steppedOilbirdSpotsNeedAnUnobstructedFlockSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "oilbird", CaveColonyContent.OILBIRDS, .5,
                new UUID(0x4f494c42, 55000), new UUID(0x4f494c42, 0));
    }

    @GameTest
    public void whiteTippedAardvarkTailsNeedAnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "aardvark", AardvarkContent.TYPE, .43,
                new UUID(0x41415244, 2000), new UUID(0x41415244, 0));
    }

    @GameTest
    public void darkPorcupineRumpStripeNeedsItsOwnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "crested_porcupine", PorcupineContent.TYPE, .31,
                new UUID(0x504f5243, 33000), new UUID(0x504f5243, 1000));
    }

    @GameTest
    public void slantedOarfishBarsRequireTheirOwnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "oarfish", OarfishContent.TYPE, .65,
                new UUID(0x4f415246, 23000), new UUID(0x4f415246, 1000));
    }

    @GameTest
    public void forkedEarVeinsRequireTheirOwnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "elephant", ElephantContent.ELEPHANT, Elephant.EYES,
                new UUID(0x454c4550, 42000), new UUID(0x454c4550, 1000));
    }

    @GameTest
    public void ibexShoulderPatchesRequireAVisibleAdult(GameTestHelper h) {
        observeOrdinaryMark(h, "ibex", org.realisticworldgen.fabric.CragLife.IBEX, 1.0,
                new UUID(0x49424558, 52000), new UUID(0x49424558, 0));
    }

    @GameTest
    public void broadLeopardSpotsRequireTheirOwnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "peacock_mantis_shrimp", MantisShrimpContent.TYPE, .21,
                new UUID(0x52454546, 22000), new UUID(0x52454546, 1000));
    }

    @GameTest
    public void sevenArmsEarnOnlyTheRarePageOnAClearView(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var ordinary = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var rareId = id("wildlife/rare_sightings_v2");
        var rare = journal.getOrStartProgress(registry.get(rareId)).getCriterion("starfish");
        var first = journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand")));
        var at = h.absolutePos(new BlockPos(2, 2, 1));
        player.snapTo(Vec3.atBottomCenterOf(at), 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = at.south().above();
        var before = level.getBlockState(wall);
        try {
            for (int low : new int[]{66000, 66004}) {
                boolean seven = low == 66000;
                var star = StarfishContent.STARFISH.create(level, EntitySpawnReason.NATURAL);
                star.setUUID(new UUID(0x53544152, low));
                star.settle(Double.NaN, p -> false);
                star.setFace(net.minecraft.core.Direction.NORTH);
                star.setPos(player.getEyePosition().add(0, 0, 3));
                h.assertTrue(level.addFreshEntity(star), "admit purple wall star");
                try {
                    h.assertTrue(star.variant() == Starfish.Variant.OCHRE_PURPLE
                            && RareCoat.present(star) == seven, "settled purple body");
                    if (seven) {
                        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                        WildlifeJournal.observe(level, player);
                        h.assertTrue(!rare.isDone() && !first.isDone()
                                && WildlifeChecklist.missing(player, rareId).contains("starfish"), "blocked star");
                        level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                    }
                    WildlifeJournal.observe(level, player);
                    h.assertTrue(rare.isDone() && first.isDone()
                            && !WildlifeChecklist.missing(player, rareId).contains("starfish"), "rare sighting");
                    for (var key : List.of("red", "blue", "ochre_orange", "ochre_purple"))
                        h.assertTrue(ordinary.getCriterion("starfish." + key).isDone()
                                == (!seven && key.equals("ochre_purple")), "separate ordinary entry " + key);
                } finally {
                    star.discard();
                }
            }
        } finally {
            level.setBlockAndUpdate(wall, before);
        }
        h.succeed();
    }

    @GameTest
    public void twoTusksNeedAClearViewAndNeverFillEitherOrdinaryEntry(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var common = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var rareId = id("wildlife/rare_sightings_v2");
        var rare = journal.getOrStartProgress(registry.get(rareId)).getCriterion("narwhal");
        var first = journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand")));
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        try {
            for (int low : new int[]{18000, 4, 7004}) {
                var whale = org.realisticworldgen.fabric.PackIceLife.NARWHAL.create(level, EntitySpawnReason.NATURAL);
                whale.setUUID(new UUID(0x714752, low));
                whale.snapTo(origin.add(0, player.getEyeHeight() - whale.getEyeHeight(), 3));
                h.assertTrue(level.addFreshEntity(whale), "admit whale " + low);
                try {
                    if (low == 18000) {
                        h.assertTrue(whale.twinTusked(), "natural pair in place of a shoulder mark");
                        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                        WildlifeJournal.observe(level, player);
                        h.assertTrue(!rare.isDone() && !first.isDone()
                                && WildlifeChecklist.missing(player, rareId).contains("narwhal"), "hidden behind stone");
                        level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                    }
                    WildlifeJournal.observe(level, player);
                    h.assertTrue(rare.isDone() && first.isDone() && !WildlifeChecklist.missing(player, rareId).contains("narwhal"),
                            "record the rare and remove it from the missing list");
                    h.assertTrue(common.getCriterion("narwhal.base").isDone() == (low != 18000)
                            && common.getCriterion("narwhal.field_a").isDone() == (low == 7004),
                            "only the visible form earns credit " + low);
                } finally {
                    whale.discard();
                }
            }
        } finally {
            level.setBlockAndUpdate(wall, before);
        }
        h.succeed();
    }

    @GameTest
    public void freckledHippoNeedsAClearViewAndOnlyFillsTheRarePage(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var book = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var rare = journal.getOrStartProgress(registry.get(id("wildlife/rare_sightings_v2")));
        var first = journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand")));
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        var hippo = HippoContent.HIPPO.create(level, EntitySpawnReason.NATURAL);
        hippo.setUUID(new UUID(0x48495050, 0));
        hippo.snapTo(origin.add(0, player.getEyeHeight() - Hippo.EYES, 3));
        try {
            h.assertTrue(level.addFreshEntity(hippo) && RareCoat.present(hippo), "natural rare");
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            WildlifeJournal.observe(level, player);
            h.assertFalse(rare.hasProgress() || first.isDone(), "no sightings through stone");
            level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
            WildlifeJournal.observe(level, player);
            h.assertTrue(rare.getCriterion("hippo").isDone() && first.isDone(), "rare and first rare");
            h.assertFalse(book.getCriterion("hippo.base").isDone() || book.getCriterion("hippo.field_a").isDone(),
                    "a freckled hippo grants neither ordinary appearance");
        } finally {
            level.setBlockAndUpdate(wall, before);
            hippo.discard();
        }
        h.succeed();
    }

    @GameTest
    public void snowMonkeyTuftsRequireTheirOwnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "snow_monkey", FaunaTwoContent.SNOW_MONKEY, .65,
                new UUID(0x52454546, 22000), new UUID(0x52454546, 1000));
    }

    @GameTest
    public void canaryStreaksRequireTheirOwnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "canary", CanaryContent.CANARY, .22,
                new UUID(0x52454546, 22000), new UUID(0x52454546, 1000));
    }

    @GameTest
    public void mudskipperMarksRequireTheirOwnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "mudskipper", SmallFaunaContent.MUDSKIPPER, .22,
                FormLifecycleGameTests.mudskipperId(false, true), FormLifecycleGameTests.mudskipperId(true, false));
    }

    private static void observeOrdinaryMark(GameTestHelper h, String species, EntityType<?> type,
            double eyeHeight, UUID markedId, UUID plainId) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var book = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var base = book.getCriterion(species + ".base");
        var marked = book.getCriterion(species + ".field_a");
        var rare = registry.get(id("wildlife/rare_sightings_v2"));
        h.assertTrue(base != null && marked != null && !rare.value().criteria().containsKey(species),
                "two ordinary entries for " + species);
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        for (boolean hit : new boolean[]{true, false}) {
            var animal = type.create(level, EntitySpawnReason.NATURAL);
            if (animal instanceof org.realisticworldgen.fabric.Duck hen) hen.setMale(false);
            animal.setUUID(hit ? markedId : plainId);
            animal.snapTo(origin.add(0, player.getEyeHeight() - eyeHeight, 3));
            try {
                h.assertTrue(level.addFreshEntity(animal), "admit " + species);
                level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                WildlifeJournal.observe(level, player);
                h.assertTrue(!base.isDone() && marked.isDone() == !hit, "no new ordinary marking sighting through stone");
                level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                WildlifeJournal.observe(level, player);
                h.assertTrue(marked.isDone() && base.isDone() == !hit, "only the visible marking earns credit");
            } finally {
                level.setBlockAndUpdate(wall, before);
                animal.discard();
            }
        }
        h.assertFalse(journal.getOrStartProgress(rare).hasProgress()
                || journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand"))).isDone(),
                "neither ordinary form earns rare credit");
        h.succeed();
    }

    @GameTest
    public void clownfishBucketKeepsTheThreeComponentsAndOnlyTheSeenBarCounts(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        var from = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,2,1)));
        player.snapTo(from,0,0);
        player.setYHeadRot(0);
        String species = "minecraft_tropical_fish";
        var book = player.getAdvancements().getOrStartProgress(
                level.getServer().getAdvancements().get(id("wildlife/field_guide_v2")));
        var marked = book.getCriterion(species + ".real_a");
        var nativeKob = book.getCriterion(species + ".kob");
        var at = h.absolutePos(new BlockPos(2,2,3));
        var fish = EntityTypes.TROPICAL_FISH.create(level,EntitySpawnReason.NATURAL);
        fish.setComponent(DataComponents.TROPICAL_FISH_PATTERN,TropicalFish.Pattern.KOB);
        fish.setComponent(DataComponents.TROPICAL_FISH_BASE_COLOR,DyeColor.ORANGE);
        fish.setComponent(DataComponents.TROPICAL_FISH_PATTERN_COLOR,DyeColor.WHITE);
        fish.setUUID(new UUID(0x46495348L,6));
        fish.snapTo(Vec3.atBottomCenterOf(at));
        var old = (TropicalFish)FormLifecycleGameTests.reload(h,fish);
        ShinyCharm.onSpawn(level,old);
        h.assertTrue("kob".equals(WildlifeJournal.form(species,old)), "untagged resident is still native");
        ShinyCharm.naturalClownfish(fish);
        var saved = (TropicalFish)FormLifecycleGameTests.reload(h,fish);
        var bucket = saved.getBucketItemStack();
        saved.saveToBucketTag(bucket);
        h.assertTrue(Clownfish.components(bucket) && "real_a".equals(WildlifeJournal.form(species,saved)), "saved host");
        for (var dye : List.of(DataComponents.TROPICAL_FISH_PATTERN, DataComponents.TROPICAL_FISH_BASE_COLOR,
                DataComponents.TROPICAL_FISH_PATTERN_COLOR)) {
            var partial = bucket.copy();
            partial.remove(dye);
            ShinyCharm.releaseClownfish(old,partial,partial.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
            h.assertTrue("kob".equals(WildlifeJournal.form(species,old)), "cannot infer missing component " + dye);
        }
        var legacy = bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag();
        legacy.putByte("realistic_worldgen:coat",(byte)5);
        ShinyCharm.releaseClownfish(old,bucket,legacy);
        h.assertTrue("kob".equals(WildlifeJournal.form(species,old)), "generic byte 5 cannot grant a bar");
        h.assertFalse(marked.isDone() || nativeKob.isDone(), "capture is not observation");
        ((net.minecraft.world.item.MobBucketItem)bucket.getItem()).checkExtraContent(player,level,bucket,at);
        var fishHere = level.getEntitiesOfClass(TropicalFish.class,new net.minecraft.world.phys.AABB(at).inflate(1));
        h.assertTrue(fishHere.size()==1,"one fish released");
        var released = fishHere.getFirst();
        try {
            h.assertTrue(released.fromBucket() && Clownfish.host(released)
                    && "real_a".equals(WildlifeJournal.form(species,released)), "release retains the mark");
            released.snapTo(from.add(0,player.getEyeHeight()-.1,2));
            WildlifeJournal.observe(level,player);
            h.assertTrue(marked.isDone() && !nativeKob.isDone(), "broad bar only");
            released.setComponent(DataComponents.TROPICAL_FISH_BASE_COLOR,DyeColor.RED);
            h.assertTrue("kob".equals(WildlifeJournal.form(species,released))
                    && WildlifeMorphs.skinPalette(released)==null, "Tomato Clownfish stays native");
            WildlifeJournal.observe(level,player);
            h.assertTrue(nativeKob.isDone() && marked.isDone(), "independent sightings");
        } finally {
            released.discard();
        }
        h.succeed();
    }

    @GameTest
    public void everyNativeVariantHasItsOwnOrdinaryEntry(GameTestHelper h) {
        for(String key:List.of("real_a","real_b","shiny")) {
            h.assertTrue(FieldMarks.get("minecraft_cow",key).host().equals("temperate"),"temperate cow only "+key);
        }
        h.assertTrue(FieldMarks.get("minecraft_fox","real_a").host().equals("red")
                &&FieldMarks.get("minecraft_fox","shiny").host().equals("red")
                &&FieldMarks.get("minecraft_fox","real_b")==null,"only two field looks on red foxes");
        for(var row:nativeVariants(h)) checkVariants(h,row);

        var fleece=new HashSet<>(WildlifeMorphs.forms().get("minecraft_sheep"));
        h.assertFalse(fleece.contains("shiny"),"no extra shiny for any dyed fleece");
        fleece.removeAll(List.of("real_a","real_b"));
        for(var color:DyeColor.values()) {
            var sheep=EntityTypes.SHEEP.create(h.getLevel(),EntitySpawnReason.COMMAND);
            sheep.setUUID(new UUID(1702,5000));
            sheep.setColor(color);
            ShinyCharm.onSpawn(h.getLevel(),sheep);
            var key=color.name().toLowerCase(java.util.Locale.ROOT);
            h.assertTrue(fleece.remove(key)&&key.equals(WildlifeJournal.form("minecraft_sheep",sheep))
                    && !RareCoat.present(sheep)&&WildlifeMorphs.palette(sheep)==null,"sheep color "+color);
        }
        h.assertTrue(fleece.isEmpty(),"sheep colors "+fleece);
        var panda=EntityTypes.PANDA.create(h.getLevel(),EntitySpawnReason.COMMAND);
        panda.setUUID(new UUID(1703,1703));
        var genes=new HashSet<>(WildlifeMorphs.forms().get("minecraft_panda"));
        genes.removeAll(List.of("real_a","real_b","shiny"));
        for(var gene:Panda.Gene.values()) {
            panda.setMainGene(gene);
            panda.setHiddenGene(gene);
            h.assertTrue(genes.remove(WildlifeJournal.form("minecraft_panda",panda)),"panda gene "+gene);
        }
        h.assertTrue(genes.isEmpty(),"panda genes "+genes);
        h.succeed();
    }

    @GameTest
    public void namedDisguisesCannotRecordHiddenCoatsAfterReload(GameTestHelper h) {
        var level=h.getLevel();
        var player=h.makeMockServerPlayerInLevel();
        var from=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,2,1)));
        player.snapTo(from,0,0);
        player.setYHeadRot(0);
        var common=player.getAdvancements().getOrStartProgress(
                level.getServer().getAdvancements().get(id("wildlife/field_guide_v2")));
        var rabbit=EntityTypes.RABBIT.create(level,EntitySpawnReason.COMMAND);
        rabbit.setComponent(DataComponents.RABBIT_VARIANT,Rabbit.Variant.BROWN);
        rabbit.setUUID(new UUID(97473,55007));
        ShinyCharm.onSpawn(level,rabbit);
        var sheep=EntityTypes.SHEEP.create(level,EntitySpawnReason.LOAD);
        sheep.setColor(DyeColor.WHITE);
        sheep.setUUID(new UUID(97473,55075)); // Would win real_a if wrongly rolled on load.
        h.assertTrue(ShinyCharm.fieldOrdinary("minecraft_sheep",sheep.getUUID())==1,"winning legacy UUID");
        for(Entity original:List.of(rabbit,sheep)) {
            String species=WildlifeMorphs.species(original);
            String mask=original==rabbit?"Toast":"jeb_";
            String expected=original==rabbit?"real_a":"white";
            String other=original==rabbit?"brown":"real_a";
            h.assertTrue(expected.equals(WildlifeJournal.form(species,original)),mask+" starting form");
            original.setCustomName(Component.literal(mask));
            var saved=FormLifecycleGameTests.reload(h,original);
            saved.snapTo(from.add(0,player.getEyeHeight()-.2,2));
            try {
                h.assertTrue(level.addWithUUID(saved),mask+" insert restored animal");
                var seen=common.getCriterion(species+"."+expected);
                var hidden=common.getCriterion(species+"."+other);
                WildlifeJournal.observe(level,player);
                h.assertTrue(!seen.isDone()&&!hidden.isDone()&&WildlifeMorphs.skinPalette(saved)==null
                        &&"unlisted".equals(WildlifeJournal.form(species,saved)),mask+" no disguised credit");
                saved.setCustomName(Component.literal(mask+"!"));
                WildlifeJournal.observe(level,player);
                h.assertTrue(seen.isDone()&&!hidden.isDone()
                        &&expected.equals(WildlifeJournal.form(species,saved)),mask+" exact name only");
                saved.setCustomName(Component.literal(mask));
                WildlifeJournal.observe(level,player);
                h.assertTrue(seen.isDone()&&!hidden.isDone(),mask+" no second entry or lost credit");
            } finally {saved.discard();}
        }
        h.succeed();
    }

    @GameTest
    public void vanillaFormsAreIndependentAndEnemiesEarnNothing(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockServerPlayerInLevel();
        var from=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,2,1)));
        player.snapTo(from,0,0);
        player.setYHeadRot(0);
        var registry=level.getServer().getAdvancements();
        var data=player.getAdvancements();
        var common=data.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var rare=data.getOrStartProgress(registry.get(id("wildlife/rare_sightings_v2")));
        var first=data.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand")));
        var zombie=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
        zombie.snapTo(from.add(0,0,2));
        try {
            helper.assertTrue(level.addFreshEntity(zombie),"place zombie");
            WildlifeJournal.observe(level,player);
            helper.assertTrue(!common.hasProgress()&&!rare.hasProgress()&&!first.hasProgress(),"enemy ignored");
        } finally {zombie.discard();}
        for(int roll:new int[]{0,1,2}) {
            var fox=EntityTypes.FOX.create(level,EntitySpawnReason.COMMAND);
            fox.setComponent(DataComponents.FOX_VARIANT,Fox.Variant.RED);
            fox.setUUID(new UUID(97473,5000+10*roll));
            fox.snapTo(from.add(0,player.getEyeHeight()-.2,2));
            try {
                helper.assertTrue(level.addFreshEntity(fox),"place fox");
                WildlifeJournal.observe(level,player);
                String expected=List.of("shiny","real_a","red").get(roll);
                helper.assertTrue(expected.equals(WildlifeJournal.form("minecraft_fox",fox)),"fresh red fox "+expected);
                helper.assertTrue(first.isDone()&&rare.getCriterion("minecraft_fox").isDone(),"shiny fox");
                helper.assertTrue(common.getCriterion("minecraft_fox.real_a").isDone()==(roll>=1),"field coat owns its slot");
                helper.assertTrue(common.getCriterion("minecraft_fox.red").isDone()==(roll==2),
                        "native red counts only on the ordinary fox");
                helper.assertFalse(common.getCriterion("minecraft_fox.snow").isDone(),"snow fox remains hidden");
            } finally {fox.discard();}
        }
        helper.succeed();
    }

    @GameTest
    public void visibleVultureCollarsEarnTheirOwnEntryEvenInOchre(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var book = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var base = book.getCriterion("bearded_vulture.base");
        var collar = book.getCriterion("bearded_vulture.field_a");
        h.assertTrue(base != null && collar != null, "both vulture entries");
        var from = h.absolutePos(new BlockPos(3, 18, 1));
        player.snapTo(Vec3.atBottomCenterOf(from), 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        for (boolean hit : new boolean[]{false, true}) {
            var bird = VultureContent.TYPE.create(level, EntitySpawnReason.NATURAL);
            bird.setUUID(new UUID(0x56554c54, hit ? 5000 : 1000));
            bird.snapTo(Vec3.atBottomCenterOf(from.south(2).above()), 0, 0);
            try {
                h.assertTrue(level.addFreshEntity(bird), "admit vulture");
                level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                WildlifeJournal.observe(level, player);
                h.assertFalse((hit ? collar : base).isDone(), "wall blocks each new sighting");
                level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                FormLifecycleGameTests.duringOchreBath(h, bird, () -> WildlifeJournal.observe(level, player));
                h.assertTrue(base.isDone() && collar.isDone() == hit, "only a real collar counts through ochre");
            } finally {
                level.setBlockAndUpdate(wall, before);
                bird.discard();
            }
        }
        h.assertFalse(journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand"))).isDone()
                || journal.getOrStartProgress(registry.get(id("wildlife/rare_sightings_v2"))).hasProgress(),
                "neither ochre nor the collar earns rare credit");
        h.succeed();
    }

    @GameTest
    public void streakedRoadrunnerRequiresAClearSighting(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var book = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var base = book.getCriterion("greater_roadrunner.base");
        var streaked = book.getCriterion("greater_roadrunner.field_a");
        h.assertTrue(base != null && streaked != null, "both roadrunner entries in the field guide");
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        var bird = RoadrunnerContent.TYPE.create(level, EntitySpawnReason.NATURAL);
        bird.setUUID(new UUID(0x524f4144, 28000));
        bird.snapTo(origin.add(0, player.getEyeHeight() - .3, 3));
        try {
            h.assertTrue(level.addFreshEntity(bird), "admit streaked roadrunner");
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            WildlifeJournal.observe(level, player);
            h.assertFalse(base.isDone() || streaked.isDone(), "wall blocks both sightings");
            level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
            WildlifeJournal.observe(level, player);
            h.assertTrue(streaked.isDone() && !base.isDone(), "only the observed breast pattern counts");
            h.assertFalse(journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand"))).isDone()
                    || journal.getOrStartProgress(registry.get(id("wildlife/rare_sightings_v2"))).hasProgress(),
                    "streaking grants no rare credit");
        } finally {
            level.setBlockAndUpdate(wall, before);
            bird.discard();
        }
        h.succeed();
    }

    @GameTest
    public void visibleAntTrailsCountWithoutMakingThemAttackable(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockServerPlayerInLevel();
        var pos=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,2,1)));
        player.snapTo(pos,0,0);
        player.setYHeadRot(0);
        var ants=AntContent.TRAIL.create(level,EntitySpawnReason.COMMAND);
        ants.setUUID(new UUID(1521,1521));
        ants.snapTo(pos.add(0,player.getEyeHeight()-.01,2));
        helper.assertTrue(level.addFreshEntity(ants),"ants added");
        helper.assertTrue(VanillaWildlife.managed(ants.getType()),"managed ants");
        helper.assertTrue(WildlifeJournal.observable(ants)&&!ants.isInvisibleTo(player),"ants visible");
        try {
            helper.assertFalse(ants.isPickable(),"leave interaction unchanged");
            WildlifeJournal.observe(level,player);
            var guide=level.getServer().getAdvancements().get(id("wildlife/field_guide_v2"));
            helper.assertTrue(player.getAdvancements().getOrStartProgress(guide)
                    .getCriterion("harvester_ant.base").isDone(),"sighting of ants");
        } finally {ants.discard();}
        helper.succeed();
    }

    @GameTest
    public void twoObserversShareASightingButNeverProgress(GameTestHelper helper) {
        var level=helper.getLevel();
        var registry=level.getServer().getAdvancements();
        var common=registry.get(id("wildlife/field_guide_v2"));
        var rare=registry.get(id("wildlife/rare_sightings_v2"));
        var first=registry.get(id("wildlife/one_in_a_thousand"));
        var a=helper.makeMockServerPlayerInLevel();
        var b=helper.makeMockServerPlayerInLevel();
        var from=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1,2,1)));
        a.snapTo(from,0,0);
        a.setYHeadRot(0);
        b.snapTo(from.add(3,0,3),90,0);
        b.setYHeadRot(90);
        var type=BuiltInRegistries.ENTITY_TYPE.getOptional(id("beaver")).orElseThrow();
        var distant=type.create(level,EntitySpawnReason.COMMAND);
        var near=type.create(level,EntitySpawnReason.COMMAND);
        distant.setUUID(new UUID(8451,1000));
        near.setUUID(new UUID(1194,1194));
        distant.snapTo(from.add(0,a.getEyeHeight()-.2,3));
        near.snapTo(from.add(0,a.getEyeHeight()-.2,1.5));
        try {
            helper.assertTrue(level.addFreshEntity(distant)&&level.addFreshEntity(near),"both beavers placed");
            var pa=a.getAdvancements();
            var pb=b.getAdvancements();
            WildlifeJournal.observe(level,a);
            helper.assertTrue(pa.getOrStartProgress(common).getCriterion("beaver.base").isDone(),"nearest ordinary animal");
            helper.assertFalse(pa.getOrStartProgress(first).isDone(),"nearer animal hides the rare one");
            helper.assertFalse(pb.getOrStartProgress(common).hasProgress(),"no shared ordinary progress");
            WildlifeJournal.observe(level,b);
            helper.assertTrue(pb.getOrStartProgress(first).isDone()
                    &&pb.getOrStartProgress(rare).getCriterion("beaver").isDone(),"second observer sees rare animal from the side");
            helper.assertFalse(pa.getOrStartProgress(rare).hasProgress()||pa.getOrStartProgress(first).isDone(),
                    "no shared rare progress");
            near.discard();
            WildlifeJournal.observe(level,a);
            helper.assertTrue(pa.getOrStartProgress(first).isDone()
                    &&pa.getOrStartProgress(rare).getCriterion("beaver").isDone(),"both can earn credit from one individual");
            helper.assertFalse(pb.getOrStartProgress(common).hasProgress(),"rare never counts as ordinary");
        } finally {
            near.discard();
            distant.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void journalRestoresPartialAndCompleteSightings(GameTestHelper helper) {
        var level=helper.getLevel();
        var registry=level.getServer().getAdvancements();
        var common=registry.get(id("wildlife/field_guide_v2"));
        var first=registry.get(id("wildlife/one_in_a_thousand"));
        var rare=registry.get(id("wildlife/rare_sightings_v2"));
        var watcher=helper.makeMockServerPlayerInLevel();
        var data=watcher.getAdvancements();
        var from=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,2,1)));
        watcher.snapTo(from,0,0);
        watcher.setYHeadRot(0);
        var type=BuiltInRegistries.ENTITY_TYPE.getOptional(id("beaver")).orElseThrow();
        for(int i=1;i>=0;i--) {
            var animal=type.create(level,EntitySpawnReason.COMMAND);
            animal.setUUID(new UUID(1111,1000+111*i));
            animal.snapTo(from.add(0,watcher.getEyeHeight()-.2,3));
            try {
                helper.assertTrue(level.addFreshEntity(animal),"beaver added");
                WildlifeJournal.observe(level,watcher);
            } finally {animal.discard();}
        }
        var todo=WildlifeChecklist.missing(watcher,common.id());
        var unseen=WildlifeChecklist.missing(watcher,rare.id());
        helper.assertTrue(todo.size()==common.value().criteria().size()-1&&!todo.contains("beaver.base"),"one ordinary entry");
        helper.assertTrue(unseen.size()==rare.value().criteria().size()-1&&!unseen.contains("beaver"),"one rare entry");
        helper.assertTrue(data.getOrStartProgress(first).isDone(),"earned first rare");
        data.save();
        // Discard progress in memory so an empty save or a no-op reload cannot pass.
        helper.assertTrue(data.revoke(first,"first")&&data.revoke(common,"beaver.base")&&data.revoke(rare,"beaver"),
                "all three criteria revoked in memory");
        data.reload(registry);
        helper.assertTrue(data.getOrStartProgress(first).isDone(),"first rare reloaded");
        helper.assertTrue(todo.equals(WildlifeChecklist.missing(watcher,common.id()))
                &&unseen.equals(WildlifeChecklist.missing(watcher,rare.id())),"both partial checklists restored");
        var obtained=data.getOrStartProgress(rare).getCriterion("beaver").getObtained();
        var same=type.create(level,EntitySpawnReason.COMMAND);
        same.setUUID(new UUID(1111,1000));
        same.snapTo(from.add(0,watcher.getEyeHeight()-.2,3));
        try {
            helper.assertTrue(level.addFreshEntity(same),"same rare beaver returned");
            WildlifeJournal.observe(level,watcher);
            helper.assertTrue(obtained.equals(data.getOrStartProgress(rare).getCriterion("beaver").getObtained()),
                    "repeat sighting preserves the original date");
        } finally {same.discard();}
        for(var key:todo)data.award(common,key);
        for(var key:unseen)data.award(rare,key);
        data.save();
        data.reload(registry);
        for(var entry:java.util.List.of(common,rare,first)) {
            helper.assertTrue(data.getOrStartProgress(entry).isDone(),"completed advancement reloaded "+entry.id());
            helper.assertTrue(WildlifeChecklist.missing(watcher,entry.id()).isEmpty(),"no missing entries "+entry.id());
        }
        helper.succeed();
    }

    @GameTest
    public void hiddenSettDoesNotMaskARareSighting(GameTestHelper helper) {
        var level=helper.getLevel();
        var watcher=helper.makeMockServerPlayerInLevel();
        var from=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,2,1)));
        watcher.snapTo(from,0,0);
        watcher.setYHeadRot(0);
        var badger=BadgerContent.BADGER.create(level,EntitySpawnReason.COMMAND);
        var otter=org.realisticworldgen.fabric.StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        otter.setUUID(new UUID(813,1000));
        badger.setUUID(new UUID(1501,1501));
        badger.snapTo(from.add(0,watcher.getEyeHeight()-.2,1.5));
        otter.snapTo(from.add(0,watcher.getEyeHeight()-.2,3));
        try {
            helper.assertTrue(level.addFreshEntity(badger)&&level.addFreshEntity(otter),"both animals present");
            var registry=level.getServer().getAdvancements();
            var data=watcher.getAdvancements();
            var common=data.getOrStartProgress(registry.get(id("wildlife/field_guide_v2"))).getCriterion("badger.base");
            var rare=data.getOrStartProgress(registry.get(id("wildlife/rare_sightings_v2"))).getCriterion("river_otter");
            badger.setBurrowing(1F);
            helper.assertTrue(badger.isPickable()&&RareCoat.present(otter),"normal hitbox and rare coat");
            WildlifeJournal.observe(level,watcher);
            helper.assertTrue(rare.isDone()&&!common.isDone(),"only the visible river otter counts");
            badger.setBurrowing(.99F);
            WildlifeJournal.observe(level,watcher);
            helper.assertFalse(common.isDone(),"still hidden at renderer cutoff");
            badger.setBurrowing(.98F);
            WildlifeJournal.observe(level,watcher);
            helper.assertTrue(common.isDone(),"emerging animal counts");
        } finally {
            otter.discard();
            badger.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void saigaStripeNeedsAClearAdultSummerSighting(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var guide = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var base = guide.getCriterion("saiga.base");
        var stripe = guide.getCriterion("saiga.field_a");
        var rare = registry.get(id("wildlife/rare_sightings_v2"));
        h.assertTrue(base != null && stripe != null && !rare.value().criteria().containsKey("saiga"),
                "two ordinary saiga entries and no rare");
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        var lamb = SaigaContent.SAIGA.create(level, EntitySpawnReason.BREEDING);
        lamb.setAge(-24000);
        lamb.setUUID(new UUID(0x53414947, 62000));
        lamb.snapTo(origin.add(0, player.getEyeHeight() - .2, 3));
        lamb.setCoat(SaigaCoat.SUMMER);
        try {
            h.assertTrue(level.addFreshEntity(lamb), "admit summer lamb");
            WildlifeJournal.observe(level, player);
            h.assertTrue(base.isDone() && !stripe.isDone(), "lamb earns only the base entry");
            lamb.setCoat(SaigaCoat.WINTER);
            lamb.setAge(0);
            WildlifeJournal.observe(level, player);
            h.assertFalse(stripe.isDone(), "winter coat hides the adult stripe");
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            lamb.setCoat(SaigaCoat.SUMMER);
            WildlifeJournal.observe(level, player);
            h.assertFalse(stripe.isDone(), "a coat change behind stone is not a sighting");
            level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
            WildlifeJournal.observe(level, player);
            h.assertTrue(stripe.isDone(), "visible adult summer stripe earns its own entry");
            h.assertFalse(journal.getOrStartProgress(rare).hasProgress()
                    || journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand"))).isDone(),
                    "neither saiga appearance counts as rare");
        } finally {
            level.setBlockAndUpdate(wall, before);
            lamb.discard();
        }
        h.succeed();
    }

    @GameTest
    public void mottledPtarmiganNeedAnAdultSummerSighting(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var book = registry.get(id("wildlife/field_guide_v2"));
        var guide = journal.getOrStartProgress(book);
        var base = guide.getCriterion("ptarmigan.base");
        var mottled = guide.getCriterion("ptarmigan.field_a");
        long entries = book.value().criteria().keySet().stream().filter(key -> key.startsWith("ptarmigan.")).count();
        h.assertTrue(entries == 2 && base != null && mottled != null, "only two ordinary ptarmigan entries");
        h.assertFalse(registry.get(id("wildlife/rare_sightings_v2")).value().criteria().containsKey("ptarmigan"),
                "no rare ptarmigan entry");
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        var bird = PerchersContent.PTARMIGAN.create(level, EntitySpawnReason.BREEDING);
        bird.setAge(-24000);
        bird.setUUID(new UUID(0x50544152, 66000));
        bird.snapTo(origin.add(0, player.getEyeHeight() - .12, 3));
        bird.wearCoat(Coat.SUMMER);
        try {
            h.assertTrue(level.addFreshEntity(bird), "admit summer ptarmigan chick");
            WildlifeJournal.observe(level, player);
            h.assertTrue(base.isDone() && !mottled.isDone(), "chick reveals only the base entry");
            bird.setAge(0);
            for (var season : List.of(Coat.WINTER, Coat.MOULT)) {
                bird.wearCoat(season);
                WildlifeJournal.observe(level, player);
                h.assertFalse(mottled.isDone(), "hidden summer plumage in " + season);
            }
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            bird.wearCoat(Coat.SUMMER);
            WildlifeJournal.observe(level, player);
            h.assertFalse(mottled.isDone(), "season changes behind a wall earn nothing");
            level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
            WildlifeJournal.observe(level, player);
            h.assertTrue(base.isDone() && mottled.isDone(), "adult summer plumage adds its field entry");
            h.assertFalse(journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand"))).isDone(),
                    "summer mottling is ordinary");
        } finally {
            level.setBlockAndUpdate(wall, before);
            bird.discard();
        }
        h.succeed();
    }

    @GameTest
    public void snowHidesARareFoxUntilItsSightlineClears(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockServerPlayerInLevel();
        var from=helper.absolutePos(new BlockPos(2,2,1));
        var feet=Vec3.atBottomCenterOf(from);
        player.snapTo(feet,0,0);
        player.setYHeadRot(0);
        player.yHeadRotO=0;
        var registry=level.getServer().getAdvancements();
        var data=player.getAdvancements();
        var first=data.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand")));
        var rare=data.getOrStartProgress(registry.get(id("wildlife/rare_sightings_v2")));
        var fox=EntityTypes.FOX.create(level,EntitySpawnReason.COMMAND);
        fox.setComponent(DataComponents.FOX_VARIANT,Fox.Variant.RED);
        fox.setUUID(new UUID(0x7755,953000));
        fox.snapTo(feet.add(0,player.getEyeHeight()-.2,3));
        var wall=from.south().above();
        var old=level.getBlockState(wall);
        var support=level.getBlockState(wall.below());
        try {
            helper.assertTrue(level.addFreshEntity(fox),"place red fox");
            helper.assertTrue("shiny".equals(WildlifeJournal.form("minecraft_fox",fox)),"rare fox fixture");
            level.setBlockAndUpdate(wall.below(),Blocks.SNOW_BLOCK.defaultBlockState());
            var layers=net.minecraft.world.level.block.SnowLayerBlock.LAYERS;
            for(var snow:List.of(Blocks.POWDER_SNOW.defaultBlockState(),
                    WorldgenContent.POWDER_SNOW_LAYER.defaultBlockState().setValue(layers,6),
                    Blocks.SNOW.defaultBlockState().setValue(layers,5))) {
                level.setBlockAndUpdate(wall,snow);
                helper.assertTrue(level.getBlockState(wall)==snow,"snow fixture "+snow);
                WildlifeJournal.observe(level,player);
                helper.assertFalse(first.isDone()||rare.getCriterion("minecraft_fox").isDone(),"hidden by "+snow);
            }
            var low=WorldgenContent.POWDER_SNOW_LAYER.defaultBlockState().setValue(layers,4);
            level.setBlockAndUpdate(wall,low);
            helper.assertTrue(level.getBlockState(wall)==low,"low bank");
            WildlifeJournal.observe(level,player);
            helper.assertTrue(first.isDone()&&rare.getCriterion("minecraft_fox").isDone(),"fox above snow");
        } finally {
            fox.discard();
            level.setBlockAndUpdate(wall,old);
            level.setBlockAndUpdate(wall.below(),support);
        }
        helper.succeed();
    }

    @GameTest
    public void adultMarkingsNeverDisplaceRareCalvesOrAppearAtMaturity(GameTestHelper h) {
        var level = h.getLevel();
        for (var type : List.of(EntityTypes.CAMEL, EntityTypes.DOLPHIN)) {
            boolean camel = type == EntityTypes.CAMEL;
            String species = camel ? "minecraft_camel" : "minecraft_dolphin";
            // All three UUIDs draw ordinary slot A. The third also wins the existing rare roll.
            for (int trial = 0; trial < 3; trial++) {
                int low = switch (trial) {
                    case 0 -> camel ? 17 : 34;
                    case 1 -> camel ? 24 : 40;
                    default -> camel ? 3000 : 9000;
                };
                var animal = type.create(level, EntitySpawnReason.NATURAL);
                animal.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 2))));
                animal.setAge(trial == 0 ? 0 : -24000);
                var id = new UUID(0x43414dL, low);
                animal.setUUID(id);
                String expected = trial == 0 ? "real_a" : trial == 1 ? "base" : "shiny";
                try {
                    h.assertTrue(ShinyCharm.fieldOrdinary(species, id) == 1, "ordinary control");
                    byte generated = ShinyCharm.generatedChoice(animal);
                    h.assertTrue(expected.equals(WildlifeMorphs.rolledForm(species, generated)),
                            "generated choice " + species + " " + expected);
                    h.assertTrue(level.addFreshEntity(animal), "fresh admission " + species);
                    h.assertTrue(expected.equals(WildlifeJournal.form(species, animal)), "fresh " + expected);
                    var saved = (net.minecraft.world.entity.AgeableMob) FormLifecycleGameTests.reload(h, animal);
                    h.assertTrue(saved.isBaby() == (trial != 0) && expected.equals(WildlifeJournal.form(species, saved)),
                            "saved " + expected);
                    saved.setAge(0);
                    h.assertTrue(expected.equals(WildlifeJournal.form(species, saved)), "growth " + expected);
                    ShinyCharm.onSpawn(level, saved);
                    h.assertTrue(expected.equals(WildlifeJournal.form(species, saved)), "explicit result " + expected);
                } finally {
                    animal.discard();
                }
            }
        }
        h.succeed();
    }

    @GameTest
    public void barredPlumageRequiresItsOwnSighting(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        var registry = level.getServer().getAdvancements();
        var progress = player.getAdvancements().getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var barred = progress.getCriterion("snowy_owl.field_a");
        var original = progress.getCriterion("snowy_owl.base");
        var origin = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 1)));
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        for (boolean hit : new boolean[]{true, false}) {
            var owl = HuntingOwls.SNOWY.create(level, EntitySpawnReason.NATURAL);
            owl.setUUID(new UUID(0x4c4c414d41L, hit ? 21 : 2));
            SmallFaunaStock.prepare(owl, origin.x, origin.y + player.getEyeHeight() - .3, origin.z + 3, 0);
            owl.finalizeSpawn(level, level.getCurrentDifficultyAt(owl.blockPosition()), EntitySpawnReason.NATURAL, null);
            h.assertTrue(level.addFreshEntity(owl), "stocked owl admitted");
            try {
                h.assertFalse(original.isDone(), "no original credit on spawn");
                WildlifeJournal.observe(level, player);
                h.assertTrue(barred.isDone() && original.isDone() == !hit, "only the visible owl earns credit");
                h.assertFalse(owl.shouldBeSaved(), "plumage alone must not retain temporary wildlife");
                owl.setPersistenceRequired();
                var saved = FormLifecycleGameTests.reload(h, owl);
                h.assertTrue((hit ? "field_a" : "base").equals(WildlifeJournal.form("snowy_owl", saved)),
                        "keeping a wild owl preserves its appearance");
            } finally { owl.discard(); }
        }
        h.succeed();
    }

    @GameTest
    public void sweptPandaDiscoveryNeedsASightedNormalAdult(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        var registry = level.getServer().getAdvancements();
        var progress = player.getAdvancements().getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var swept = progress.getCriterion("minecraft_panda.real_a");
        var normal = progress.getCriterion("minecraft_panda.normal");
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        var panda = EntityTypes.PANDA.create(level, EntitySpawnReason.NATURAL);
        var cub = EntityTypes.PANDA.create(level, EntitySpawnReason.BREEDING);
        var target = origin.add(0, player.getEyeHeight() - .2, 3);
        try {
            panda.snapTo(target);
            panda.finalizeSpawn(level, level.getCurrentDifficultyAt(panda.blockPosition()), EntitySpawnReason.NATURAL, null);
            panda.setAge(0);
            panda.setMainGene(Panda.Gene.NORMAL);
            panda.setHiddenGene(Panda.Gene.BROWN);
            panda.setUUID(new UUID(0x50414e4441L, 9));
            h.assertTrue(level.addFreshEntity(panda), "admit adult");
            h.assertTrue("real_a".equals(WildlifeJournal.form("minecraft_panda", panda)), "marked adult");
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            WildlifeJournal.observe(level, player);
            h.assertFalse(swept.isDone() || normal.isDone(), "no credit through a wall");
            level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
            WildlifeJournal.observe(level, player);
            h.assertTrue(swept.isDone() && !normal.isDone(), "only the visible field mark");
            var saved = (Panda) FormLifecycleGameTests.reload(h, panda);
            h.assertTrue(saved.getHiddenGene() == Panda.Gene.BROWN
                    && "real_a".equals(WildlifeJournal.form("minecraft_panda", saved)), "same genes and mark");
            saved.setMainGene(Panda.Gene.WORRIED);
            h.assertTrue("worried".equals(WildlifeJournal.form("minecraft_panda", saved))
                    && WildlifeMorphs.skinPalette(saved) == null, "worried expression keeps the eyelids");
            saved.setMainGene(Panda.Gene.BROWN);
            h.assertTrue("brown".equals(WildlifeJournal.form("minecraft_panda", saved))
                    && WildlifeMorphs.skinPalette(saved) == null, "expressed brown stays native");
            panda.discard();
            cub.snapTo(target);
            cub.setAge(-24000);
            cub.setMainGene(Panda.Gene.NORMAL);
            cub.setHiddenGene(Panda.Gene.NORMAL);
            cub.setUUID(new UUID(0x50414e4441L, 16));
            h.assertTrue(ShinyCharm.fieldOrdinary("minecraft_panda", cub.getUUID()) == 1, "winning cub control");
            h.assertTrue(level.addFreshEntity(cub), "admit cub");
            WildlifeJournal.observe(level, player);
            h.assertTrue(normal.isDone() && WildlifeMorphs.skinPalette(cub) == null, "native cub sighting");
            cub.setAge(0);
            h.assertTrue("normal".equals(WildlifeJournal.form("minecraft_panda", cub)), "no roll on growth");
        } finally {
            level.setBlockAndUpdate(wall, before);
            if (!panda.isRemoved()) panda.discard();
            cub.discard();
        }
        h.succeed();
    }

    @GameTest
    public void burrowingOwlWhiteSpottingNeedsAVisibleAdult(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var guide = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var base = guide.getCriterion("burrowing_owl.base");
        var spots = guide.getCriterion("burrowing_owl.field_a");
        h.assertTrue(base != null && spots != null && !registry.get(id("wildlife/rare_sightings_v2"))
                .value().criteria().containsKey("burrowing_owl"), "two ordinary owl entries");
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        var owl = FaunaTwoContent.BURROWING_OWL.create(level, EntitySpawnReason.BREEDING);
        owl.setAge(-24000);
        owl.setUUID(new UUID(0x42555252, 32000));
        owl.snapTo(origin.add(0, player.getEyeHeight() - .12, 3));
        try {
            h.assertTrue(level.addFreshEntity(owl), "admit spotted chick");
            WildlifeJournal.observe(level, player);
            h.assertTrue(base.isDone() && !spots.isDone(), "the chick reveals only the base entry");
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            owl.setAge(0);
            h.assertTrue("field_a".equals(WildlifeJournal.form("burrowing_owl", owl)), "adult has white spots");
            WildlifeJournal.observe(level, player);
            h.assertFalse(spots.isDone(), "growth behind a wall earns no sighting");
            level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
            WildlifeJournal.observe(level, player);
            h.assertTrue(base.isDone() && spots.isDone(), "seeing the adult adds its own field entry");
            h.assertFalse(journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand"))).isDone(),
                    "white spotting is ordinary");
        } finally {
            level.setBlockAndUpdate(wall, before);
            owl.discard();
        }
        h.succeed();
    }

    @GameTest
    public void lookingThroughAWallDoesNotCount(GameTestHelper helper) {
        var level=helper.getLevel();
        var registry=level.getServer().getAdvancements();
        var common=registry.get(id("wildlife/field_guide_v2"));
        var rare=registry.get(id("wildlife/rare_sightings_v2"));
        var first=registry.get(id("wildlife/one_in_a_thousand"));
        var player=helper.makeMockServerPlayerInLevel();
        var data=player.getAdvancements();
        var from=helper.absolutePos(new BlockPos(2,2,1));
        var eye=Vec3.atBottomCenterOf(from);
        player.snapTo(eye,0,0);
        player.setYHeadRot(0);
        player.yHeadRotO=0;
        var type=BuiltInRegistries.ENTITY_TYPE.getOptional(id("beaver")).orElseThrow();
        var mob=type.create(level,EntitySpawnReason.COMMAND);
        mob.setUUID(new UUID(1234,1000));
        mob.snapTo(eye.add(0,player.getEyeHeight()-.2,3));
        level.addFreshEntity(mob);
        var wall=from.south().above();
        level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        try {
            WildlifeJournal.observe(level,player);
            helper.assertFalse(data.getOrStartProgress(first).isDone(),"solid wall blocks sightings");
            helper.assertFalse(RiverObservation.sees(player,mob),"stone blocks river observations");
            level.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
            WildlifeJournal.observe(level,player);
            WildlifeJournal.observe(level,player);
            helper.assertTrue(RiverObservation.sees(player,mob),"visible dive can have a witness");
            var dive=RiverObservation.id("beaver_dive");
            helper.assertFalse(data.getOrStartProgress(registry.get(dive)).isDone(),"sighting alone is not a dive");
            helper.assertTrue(RiverObservation.award(player,dive),"credit a witnessed action");
            helper.assertFalse(RiverObservation.award(player,dive),"ignore a duplicate event");
            helper.assertTrue(data.getOrStartProgress(first).isDone(),"first rare");
            helper.assertTrue(data.getOrStartProgress(rare).getCriterion("beaver").isDone(),"species credit");
            helper.assertFalse(data.getOrStartProgress(rare).isDone()||data.getOrStartProgress(common).hasProgress(),
                    "repeat and rare sightings do not fill other slots");
            mob.discard();
            var normal=type.create(level,EntitySpawnReason.COMMAND);
            normal.setUUID(new UUID(1525,1525));
            normal.snapTo(eye.add(0,player.getEyeHeight()-.2,3));
            level.addFreshEntity(normal);
            WildlifeJournal.observe(level,player);
            normal.discard();
            helper.assertTrue(data.getOrStartProgress(common).getCriterion("beaver.base").isDone(),"ordinary coat");
            for(var entry:java.util.List.of(common,rare)) {
                var keys=entry.value().criteria().keySet();
                String last=entry==common?"black_bear.coat_1":"plains_zebra";
                for(var key:keys) if(!key.equals(last)) data.award(entry,key);
                helper.assertFalse(data.getOrStartProgress(entry).isDone(),"one missing form blocks completion");
                helper.assertTrue(WildlifeChecklist.missing(player,entry.id()).equals(java.util.List.of(last)),
                        "show the actual last missing variant");
                if(entry==common)helper.assertTrue(WildlifeChecklist.label(last).equals("cinnamon"),"player-facing coat name");
                helper.assertTrue(data.award(entry,last)&&data.getOrStartProgress(entry).isDone(),"last form completes collection");
                helper.assertFalse(data.award(entry,last),"duplicate credit ignored");
                helper.assertTrue(WildlifeChecklist.missing(player,entry.id()).isEmpty(),"completed list is empty");
            }
        } finally {
            mob.discard();
            level.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void importedJournalCannotUndoALaterRevocation(GameTestHelper helper) {
        var registry=helper.getLevel().getServer().getAdvancements();
        var player=helper.makeMockServerPlayerInLevel();
        var data=player.getAdvancements();
        var history=registry.get(id("wildlife/field_guide"));
        var oldRare=registry.get(id("wildlife/rare_sightings"));
        helper.assertTrue(history.value().criteria().size()==824&&oldRare.value().criteria().size()==256,
                "retain both r121 registers for vanilla progress loading");
        var first=registry.get(id("wildlife/one_in_a_thousand"));
        var marker=registry.get(id("wildlife/imported_v2"));
        var ordinary=registry.get(id("wildlife/field_guide_v2"));
        var rare=registry.get(id("wildlife/rare_sightings_v2"));
        helper.assertTrue(data.award(history,"minecraft_wolf.pale")
                &&data.award(history,"minecraft_bee.warm")&&data.award(history,"minecraft_cow.warm")
                &&data.award(oldRare,"beaver")&&data.award(oldRare,"minecraft_sheep")
                &&data.award(ordinary,"minecraft_cat.tabby")&&data.award(first,"first"),"partial history");
        data.save();
        data.reload(registry);
        // Compare dates after the disk round trip, isolating the import from save precision.
        var existing=data.getOrStartProgress(ordinary).getCriterion("minecraft_cat.tabby").getObtained();
        var milestone=data.getOrStartProgress(first).getCriterion("first").getObtained();
        var pin=new WildlifeSightings.Place(helper.getLevel().dimension().identifier(),17,-8);
        var places=WildlifeSightings.Locations.EMPTY.first("minecraft_bee.warm",pin);
        var transferred=WildlifeMigration.transfer(player,ordinary.id(),rare.id(),places);
        helper.assertTrue(data.getOrStartProgress(marker).isDone(),"import recorded");
        var active=data.getOrStartProgress(ordinary);
        helper.assertTrue(active.getCriterion("minecraft_bee.base").isDone()
                &&pin.equals(transferred.positions().get("minecraft_bee.base"))
                &&pin.equals(transferred.positions().get("minecraft_bee.warm")),"retired generic coat keeps its pin");
        helper.assertTrue(active.getCriterion("minecraft_cow.warm").isDone()
                &&!active.getCriterion("minecraft_cow.real_a").isDone()&&!active.getCriterion("minecraft_cow.real_b").isDone(),
                "a native warm cow never grants a new field coat");
        helper.assertTrue(data.getOrStartProgress(rare).getCriterion("beaver").isDone()
                &&!rare.value().criteria().containsKey("minecraft_sheep")
                &&data.getOrStartProgress(oldRare).getCriterion("minecraft_sheep").isDone(),
                "continuous rare imported, retired sheep retained only in history");
        for(DyeColor color:DyeColor.values()) {
            helper.assertFalse(active.getCriterion("minecraft_sheep."+color.name().toLowerCase(java.util.Locale.ROOT)).isDone(),
                    "old rare never invents a fleece color");
        }
        helper.assertTrue(existing.equals(data.getOrStartProgress(ordinary).getCriterion("minecraft_cat.tabby").getObtained())
                &&milestone.equals(data.getOrStartProgress(first).getCriterion("first").getObtained()),
                "existing sighting and first milestone untouched");
        helper.assertTrue(data.revoke(ordinary,"minecraft_wolf.pale"),"transferred criterion was earned");
        data.save();
        data.reload(registry);
        WildlifeMigration.transfer(player,ordinary.id(),rare.id(),WildlifeSightings.Locations.EMPTY);
        helper.assertTrue(data.getOrStartProgress(marker).isDone()
                &&data.getOrStartProgress(history).getCriterion("minecraft_wolf.pale").isDone()
                &&!data.getOrStartProgress(ordinary).getCriterion("minecraft_wolf.pale").isDone()
                &&data.getOrStartProgress(ordinary).getCriterion("minecraft_cat.tabby").isDone()
                &&data.getOrStartProgress(first).isDone(),"history retained and revocation respected");
        helper.succeed();
    }

    @GameTest
    public void onlyVisiblePupMarkingsCanUnlockMantaForms(GameTestHelper helper) {
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(WildlifeMorphs.speciesId("manta_ray")).orElseThrow();
        var ray = (MantaRay) type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        long[] ids = {100,101,14,1000};
        String[] pup = {"unlisted","unlisted","black","shiny"};
        String[] adult = {"base","chevron_b","black","shiny"};
        for (int i=0; i<ids.length; i++) {
            ray.setUUID(new UUID(0x4000L,Long.MIN_VALUE | ids[i]));
            ray.setPup(true);
            helper.assertTrue(pup[i].equals(WildlifeJournal.form("manta_ray",ray)), "pup "+ids[i]);
            ray.setPup(false);
            helper.assertTrue(adult[i].equals(WildlifeJournal.form("manta_ray",ray)), "adult "+ids[i]);
        }
        helper.succeed();
    }

    @GameTest
    public void secretarybirdWristFeathersRequireTheirOwnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "secretarybird", SecretarybirdContent.TYPE, 1.45,
                new UUID(0x57494e47, 5000), new UUID(0x57494e47, 1000));
    }

    @GameTest
    public void aGlidersStripeRequiresItsOwnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "sugar_glider", GliderContent.SUGAR_GLIDER, .19,
                new UUID(0x52454546, 22000), new UUID(0x52454546, 1000));
    }

    @GameTest
    public void glassFrogEyespotsRequireTheirOwnUnobstructedSighting(GameTestHelper h) {
        h.assertTrue("Gold eyespots".equals(WildlifeChecklist.label("glass_frog.field_a")), "guide names the marking");
        observeOrdinaryMark(h, "glass_frog", GlassFrogContent.TYPE, .19,
                new UUID(0x46524f47, 30000), new UUID(0x46524f47, 3000));
    }

    @GameTest
    public void glassFrogTadpolesCannotRevealAdultEyespots(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var guide = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var base = guide.getCriterion("glass_frog.base");
        var eyespots = guide.getCriterion("glass_frog.field_a");
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        var frog = GlassFrogContent.TYPE.create(level, EntitySpawnReason.BREEDING);
        frog.setAge(-12000);
        frog.setUUID(new UUID(0x46524f47, 32000));
        frog.snapTo(origin.add(0, player.getEyeHeight() - .12, 3));
        try {
            h.assertTrue(level.addFreshEntity(frog), "admit tadpole");
            WildlifeJournal.observe(level, player);
            h.assertTrue(base.isDone() && !eyespots.isDone(), "seeing a tadpole reveals only the original entry");
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            frog.setAge(0);
            h.assertTrue("field_a".equals(WildlifeJournal.form("glass_frog", frog)), "adult has gold eyespots");
            WildlifeJournal.observe(level, player);
            h.assertFalse(eyespots.isDone(), "metamorphosis behind stone grants no adult sighting");
            level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
            WildlifeJournal.observe(level, player);
            h.assertTrue(base.isDone() && eyespots.isDone(), "clear view of the adult adds its own entry");
            h.assertFalse(journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand"))).isDone(),
                    "gold eyespots are ordinary");
        } finally {
            level.setBlockAndUpdate(wall, before);
            frog.discard();
        }
        h.succeed();
    }

    @GameTest
    public void gorillaNoseFoldsRequireTheirOwnUnobstructedSighting(GameTestHelper h) {
        observeOrdinaryMark(h, "gorilla", GorillaContent.TYPE, .84,
                new UUID(0x474f5249, 23000), new UUID(0x474f5249, 2000));
    }

    @GameTest
    public void aClearViewRecordsEachNewRareWithoutGivingOrdinaryCredit(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var registry = level.getServer().getAdvancements();
        var journal = player.getAdvancements();
        var common = journal.getOrStartProgress(registry.get(id("wildlife/field_guide_v2")));
        var rareId = id("wildlife/rare_sightings_v2");
        var rare = journal.getOrStartProgress(registry.get(rareId));
        var first = journal.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand")));
        var from = h.absolutePos(new BlockPos(2, 2, 1));
        var origin = Vec3.atBottomCenterOf(from);
        player.snapTo(origin, 0, 0);
        player.setYHeadRot(0);
        player.yHeadRotO = 0;
        var wall = from.south().above();
        var before = level.getBlockState(wall);
        try {
            for (String species : List.of("walrus", "giraffe")) {
                boolean walrus = species.equals("walrus");
                var type = walrus ? org.realisticworldgen.fabric.PackIceLife.WALRUS : GiraffeContent.GIRAFFE;
                var target = rare.getCriterion(species);
                for (int low : walrus ? new int[]{0, 16} : new int[]{0, 16, 4}) {
                    var animal = type.create(level, EntitySpawnReason.NATURAL);
                    animal.setUUID(new UUID(walrus ? 77 : 74, low));
                    animal.snapTo(origin.add(0, player.getEyeHeight() - animal.getBbHeight() * .5, 3));
                    h.assertTrue(level.addFreshEntity(animal), "new " + species);
                    try {
                        String expected = low == 0 ? "shiny" : low == 4 ? "warm" : "base";
                        h.assertTrue(WildlifeJournal.form(species, animal).equals(expected), "visible " + expected);
                        if (low == 0) {
                            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                            WildlifeJournal.observe(level, player);
                            h.assertTrue(!target.isDone() && first.isDone() == !walrus
                                    && WildlifeChecklist.missing(player, rareId).contains(species),
                                    "blocked view cannot reveal " + species);
                            level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                        }
                        WildlifeJournal.observe(level, player);
                        h.assertTrue(target.isDone() && first.isDone()
                                && !WildlifeChecklist.missing(player, rareId).contains(species), "clear view " + species);
                        h.assertTrue(common.getCriterion(species + ".base").isDone() == (low != 0)
                                && common.getCriterion("giraffe.warm").isDone() == (low == 4),
                                "only observed forms count " + species + "." + expected);
                        if (walrus) h.assertFalse(rare.getCriterion("giraffe").isDone(), "independent rare records");
                    } finally {
                        animal.discard();
                    }
                }
            }
        } finally {
            level.setBlockAndUpdate(wall, before);
        }
        h.succeed();
    }
}
