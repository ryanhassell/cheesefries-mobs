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
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ItemStackWithSlot;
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
import org.realisticworldgen.fabric.RiverObservation;
import org.realisticworldgen.fabric.WorldgenContent;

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
        var common=registry.get(id("wildlife/field_guide")).value().criteria();
        var rare=registry.get(id("wildlife/rare_sightings")).value().criteria();
        var roster=WildlifeMorphs.forms().keySet();
        helper.assertTrue(roster.containsAll(VanillaHabitats.ids())&&roster.containsAll(OuterFaunaContent.ids()),
                "every original species is still in the book");
        helper.assertTrue(roster.size()==259&&common.size()==824&&rare.size()==256,"full register");
        for(var key:roster) {
            var type=BuiltInRegistries.ENTITY_TYPE.getOptional(WildlifeMorphs.speciesId(key)).orElseThrow();
            var mob=type.create(level,EntitySpawnReason.COMMAND);
            if(mob instanceof net.minecraft.world.entity.animal.equine.SkeletonHorse horse) horse.setTamed(true);
            helper.assertTrue(key.equals(WildlifeMorphs.species(mob)),"wrong species "+key);
            helper.assertTrue(WildlifeJournal.observable(mob),"not visible to observers "+key);
            mob.setUUID(new UUID(1,1));
            String form=WildlifeJournal.form(key,mob);
            helper.assertTrue(common.containsKey(key+"."+form),"missing field entry "+key+"."+form);
            mob.setUUID(new UUID(1,1000));
            helper.assertTrue(rare.containsKey(key)==WildlifeJournal.form(key,mob).equals("shiny"),"rare catalog "+key);
        }
        for(var key:rare.keySet()) helper.assertTrue(roster.contains(key),"unknown rare "+key);
        for(var key:common.keySet()) helper.assertTrue(roster.contains(key.split("\\.")[0]),"unknown "+key);
        helper.succeed();
    }

    private static <T> void checkVariants(GameTestHelper helper,EntityType<?> type,
                                          DataComponentType<T> component,Iterable<? extends T> variants) {
        var mob=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        mob.setUUID(new UUID(1701,1701));
        String name=WildlifeMorphs.species(mob);
        var remaining=new HashSet<>(WildlifeMorphs.forms().get(name));
        remaining.remove("shiny");
        for(T variant:variants) {
            mob.setComponent(component,variant);
            if(variant==Rabbit.Variant.EVIL) {
                helper.assertTrue(WildlifeMorphs.species(mob)==null,"killer rabbit excluded");
                continue;
            }
            var form=WildlifeJournal.form(name,mob);
            helper.assertTrue(remaining.remove(form),name+" duplicate or missing native form "+form);
        }
        helper.assertTrue(remaining.isEmpty(),name+" unreachable forms "+remaining);
    }

    @GameTest
    public void everyNativeVariantHasItsOwnOrdinaryEntry(GameTestHelper h) {
        var registries=h.getLevel().registryAccess();
        checkVariants(h,EntityTypes.CAT,DataComponents.CAT_VARIANT,registries.lookupOrThrow(Registries.CAT_VARIANT).listElements().toList());
        checkVariants(h,EntityTypes.CHICKEN,DataComponents.CHICKEN_VARIANT,registries.lookupOrThrow(Registries.CHICKEN_VARIANT).listElements().toList());
        checkVariants(h,EntityTypes.COW,DataComponents.COW_VARIANT,registries.lookupOrThrow(Registries.COW_VARIANT).listElements().toList());
        checkVariants(h,EntityTypes.FROG,DataComponents.FROG_VARIANT,registries.lookupOrThrow(Registries.FROG_VARIANT).listElements().toList());
        checkVariants(h,EntityTypes.PIG,DataComponents.PIG_VARIANT,registries.lookupOrThrow(Registries.PIG_VARIANT).listElements().toList());
        checkVariants(h,EntityTypes.WOLF,DataComponents.WOLF_VARIANT,registries.lookupOrThrow(Registries.WOLF_VARIANT).listElements().toList());
        checkVariants(h,EntityTypes.AXOLOTL,DataComponents.AXOLOTL_VARIANT,List.of(Axolotl.Variant.values()));
        checkVariants(h,EntityTypes.FOX,DataComponents.FOX_VARIANT,List.of(Fox.Variant.values()));
        checkVariants(h,EntityTypes.HORSE,DataComponents.HORSE_VARIANT,List.of(net.minecraft.world.entity.animal.equine.Variant.values()));
        checkVariants(h,EntityTypes.LLAMA,DataComponents.LLAMA_VARIANT,List.of(Llama.Variant.values()));
        checkVariants(h,EntityTypes.TRADER_LLAMA,DataComponents.LLAMA_VARIANT,List.of(Llama.Variant.values()));
        checkVariants(h,EntityTypes.MOOSHROOM,DataComponents.MOOSHROOM_VARIANT,List.of(MushroomCow.Variant.values()));
        checkVariants(h,EntityTypes.PARROT,DataComponents.PARROT_VARIANT,List.of(Parrot.Variant.values()));
        checkVariants(h,EntityTypes.RABBIT,DataComponents.RABBIT_VARIANT,List.of(Rabbit.Variant.values()));
        checkVariants(h,EntityTypes.SALMON,DataComponents.SALMON_SIZE,List.of(Salmon.Variant.values()));
        checkVariants(h,EntityTypes.TROPICAL_FISH,DataComponents.TROPICAL_FISH_PATTERN,List.of(TropicalFish.Pattern.values()));

        var sheep=EntityTypes.SHEEP.create(h.getLevel(),EntitySpawnReason.COMMAND);
        sheep.setUUID(new UUID(1702,1702));
        var fleece=new HashSet<>(WildlifeMorphs.forms().get("minecraft_sheep"));
        fleece.remove("shiny");
        for(var color:DyeColor.values()) {
            sheep.setColor(color);
            h.assertTrue(fleece.remove(WildlifeJournal.form("minecraft_sheep",sheep)),"sheep color "+color);
        }
        h.assertTrue(fleece.isEmpty(),"sheep colors "+fleece);
        var panda=EntityTypes.PANDA.create(h.getLevel(),EntitySpawnReason.COMMAND);
        panda.setUUID(new UUID(1703,1703));
        var genes=new HashSet<>(WildlifeMorphs.forms().get("minecraft_panda"));
        genes.remove("shiny");
        for(var gene:Panda.Gene.values()) {
            panda.setMainGene(gene);
            panda.setHiddenGene(gene);
            h.assertTrue(genes.remove(WildlifeJournal.form("minecraft_panda",panda)),"panda gene "+gene);
        }
        h.assertTrue(genes.isEmpty(),"panda genes "+genes);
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
        var common=data.getOrStartProgress(registry.get(id("wildlife/field_guide")));
        var rare=data.getOrStartProgress(registry.get(id("wildlife/rare_sightings")));
        var first=data.getOrStartProgress(registry.get(id("wildlife/one_in_a_thousand")));
        var zombie=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
        zombie.snapTo(from.add(0,0,2));
        try {
            helper.assertTrue(level.addFreshEntity(zombie),"place zombie");
            WildlifeJournal.observe(level,player);
            helper.assertTrue(!common.hasProgress()&&!rare.hasProgress()&&!first.hasProgress(),"enemy ignored");
        } finally {zombie.discard();}
        for(int roll:new int[]{0,1}) {
            var fox=EntityTypes.FOX.create(level,EntitySpawnReason.COMMAND);
            fox.setUUID(new UUID(97473,5000+10*roll));
            fox.snapTo(from.add(0,player.getEyeHeight()-.2,2));
            try {
                helper.assertTrue(level.addFreshEntity(fox),"place fox");
                WildlifeJournal.observe(level,player);
                helper.assertTrue(first.isDone()&&rare.getCriterion("minecraft_fox").isDone(),"shiny fox");
                helper.assertTrue(common.getCriterion("minecraft_fox.red").isDone()==(roll==1),
                        "native red counts only on the ordinary fox");
                helper.assertFalse(common.getCriterion("minecraft_fox.snow").isDone(),"snow fox remains hidden");
            } finally {fox.discard();}
        }
        helper.succeed();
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
            var guide=level.getServer().getAdvancements().get(id("wildlife/field_guide"));
            helper.assertTrue(player.getAdvancements().getOrStartProgress(guide)
                    .getCriterion("harvester_ant.base").isDone(),"sighting of ants");
        } finally {ants.discard();}
        helper.succeed();
    }

    @GameTest
    public void twoObserversShareASightingButNeverProgress(GameTestHelper helper) {
        var level=helper.getLevel();
        var registry=level.getServer().getAdvancements();
        var common=registry.get(id("wildlife/field_guide"));
        var rare=registry.get(id("wildlife/rare_sightings"));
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
        var common=registry.get(id("wildlife/field_guide"));
        var first=registry.get(id("wildlife/one_in_a_thousand"));
        var rare=registry.get(id("wildlife/rare_sightings"));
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
        var pika=PikaContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        pika.setUUID(new UUID(813,1000));
        badger.setUUID(new UUID(1501,1501));
        badger.snapTo(from.add(0,watcher.getEyeHeight()-.2,1.5));
        pika.snapTo(from.add(0,watcher.getEyeHeight()-.2,3));
        try {
            helper.assertTrue(level.addFreshEntity(badger)&&level.addFreshEntity(pika),"both animals present");
            var registry=level.getServer().getAdvancements();
            var data=watcher.getAdvancements();
            var common=data.getOrStartProgress(registry.get(id("wildlife/field_guide"))).getCriterion("badger.base");
            var rare=data.getOrStartProgress(registry.get(id("wildlife/rare_sightings"))).getCriterion("american_pika");
            badger.setBurrowing(1F);
            helper.assertTrue(badger.isPickable()&&pika.black(),"normal hitbox and rare coat");
            WildlifeJournal.observe(level,watcher);
            helper.assertTrue(rare.isDone()&&!common.isDone(),"only the visible pika counts");
            badger.setBurrowing(.99F);
            WildlifeJournal.observe(level,watcher);
            helper.assertFalse(common.isDone(),"still hidden at renderer cutoff");
            badger.setBurrowing(.98F);
            WildlifeJournal.observe(level,watcher);
            helper.assertTrue(common.isDone(),"emerging animal counts");
        } finally {
            pika.discard();
            badger.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void lookingThroughAWallDoesNotCount(GameTestHelper helper) {
        var level=helper.getLevel();
        var registry=level.getServer().getAdvancements();
        var common=registry.get(id("wildlife/field_guide"));
        var rare=registry.get(id("wildlife/rare_sightings"));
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
                String last=entry==common?"black_bear.coat_1":"yak";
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
}
