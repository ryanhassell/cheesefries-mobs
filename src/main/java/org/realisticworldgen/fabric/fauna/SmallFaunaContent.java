package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.FoodRules;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import org.realisticworldgen.fabric.RiverEntityCurrent;
import org.realisticworldgen.fabric.mob.OtterPrey;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SMALL FAUNA (SF-1). The one place the program's animals are registered from. {@link #register()} and
 *  {@link #registerAttributes()} are called from {@code WorldgenContent} and {@code RealisticWorldgen} beside the crayfish, so
 *  the in-memory tests see the entities too.
 *
 *  SF-1 wrote every animal's SLOT in advance: one empty method for its registry lines and one for its attribute lines, each
 *  opened by a {@code // SLOT <id> (SF-<n>)} comment and separated from the next by a blank line, so the sixteen animal cards
 *  that land after it each change their own hunk and never the same lines. An animal's card fills ONLY its two methods
 *  (it ends its register method with {@code SmallFaunaStock.bind(typeId, TYPE)}, which hands the stock its animal). */
public final class SmallFaunaContent {
    private SmallFaunaContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** Where a lizard basks: stone, granite, andesite, diorite, sandstone, red sandstone, terracotta, tuff, cobble, gravel. */
    public static final TagKey<Block> BASKING_ROCK=TagKey.create(Registries.BLOCK,id("basking_rock"));
    /** Where a worm comes up in the rain, and an eft walks: grass, dirt, coarse dirt, rooted dirt, podzol, mud, moss. */
    public static final TagKey<Block> WORM_SOIL=TagKey.create(Registries.BLOCK,id("worm_soil"));
    /** What a painted turtle hauls out on: logs lying sideways, stripped logs, mud, stone, mangrove roots. */
    public static final TagKey<Block> TURTLE_BASK=TagKey.create(Registries.BLOCK,id("turtle_bask"));

    /** Called from {@code WorldgenContent} beside {@code CrayfishContent.register()}. */
    public static void register() {
        flounder();
        minnow();
        brookTrout();
        yellowPerch();
        bluegill();
        catfish();
        herring();
        mudskipper();
        eel();
        sculpin();
        archerfish();
        shrimp();
        newt();
        earthworm();
        lizard();
        paintedTurtle();
        HollowLogBlock.register();
        sable();
        // Programs 2 and 3 (SMALL FAUNA 2): their slots, before the stock that puts them down.
        FaunaTwoContent.register();
        CanaryContent.register();
        // The stock that puts them down (a species with no animal bound yet is skipped).
        SmallFaunaBudget.registerPools();
        SmallFaunaStock.register();
    }
    /** Called from {@code RealisticWorldgen} beside {@code CrayfishContent.registerAttributes()}. */
    public static void registerAttributes() {
        flounderAttributes();
        minnowAttributes();
        brookTroutAttributes();
        yellowPerchAttributes();
        bluegillAttributes();
        catfishAttributes();
        herringAttributes();
        mudskipperAttributes();
        eelAttributes();
        sculpinAttributes();
        archerfishAttributes();
        shrimpAttributes();
        newtAttributes();
        earthwormAttributes();
        lizardAttributes();
        paintedTurtleAttributes();
        sableAttributes();
        FaunaTwoContent.registerAttributes();
        CanaryContent.registerAttributes();
    }

    // SLOT flounder (SF-4)
    /** A flatfish: .7 long and .15 thick (2.1), so a hitbox that lies on the bed. Water ambient: the stock puts it down (2.0.1). */
    public static final net.minecraft.world.entity.EntityType<Flounder> FLOUNDER=net.minecraft.world.entity.EntityType.Builder
            .of(Flounder::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.7F,.15F).eyeHeight(.08F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(Registries.ENTITY_TYPE,id("flounder")));
    public static final net.minecraft.world.item.Item FLOUNDER_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(new net.minecraft.world.item.Item.Properties()
            .setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id("flounder_spawn_egg"))).spawns(FLOUNDER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Food (2.0.6): raw 2 and .1, cooked 5 and .6; both fishes (and so meat, which includes {@code #minecraft:fishes}). */
    public static final net.minecraft.world.item.Item RAW_FLOUNDER=new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()
            .setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id("raw_flounder")))
            .food(FoodRules.plain(2, .1F)));
    public static final net.minecraft.world.item.Item COOKED_FLOUNDER=new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()
            .setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id("cooked_flounder")))
            .food(FoodRules.plain(5, .6F)));
    public static final net.minecraft.world.item.Item BUCKET_OF_FLOUNDER=new net.minecraft.world.item.MobBucketItem(FLOUNDER,
            net.minecraft.world.level.material.Fluids.WATER,net.minecraft.sounds.SoundEvents.BUCKET_EMPTY_FISH,
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id("bucket_of_flounder"))).stacksTo(1));
    /** Ticks an otter takes over a flounder in its jaws (a cod's). */
    static final int FLOUNDER_EAT_TICKS=80;

    static void flounder() {
        var items=net.minecraft.core.registries.BuiltInRegistries.ITEM;
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,id("flounder"),FLOUNDER);
        net.minecraft.core.Registry.register(items,id("flounder_spawn_egg"),FLOUNDER_SPAWN_EGG);
        net.minecraft.core.Registry.register(items,id("raw_flounder"),RAW_FLOUNDER);
        net.minecraft.core.Registry.register(items,id("cooked_flounder"),COOKED_FLOUNDER);
        net.minecraft.core.Registry.register(items,id("bucket_of_flounder"),BUCKET_OF_FLOUNDER);
        net.minecraft.world.entity.SpawnPlacements.register(FLOUNDER,net.minecraft.world.entity.SpawnPlacementTypes.IN_WATER,
                net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR,Flounder::checkSpawnRules);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(FLOUNDER_SPAWN_EGG));
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries->entries.accept(BUCKET_OF_FLOUNDER));
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.FOOD_AND_DRINKS)
                .register(entries->{entries.accept(RAW_FLOUNDER);entries.accept(COOKED_FLOUNDER);});
        // The stock hands it to the sea floor round a player.
        SmallFaunaStock.bind("flounder",FLOUNDER);
        // An otter that does take one (it holds the fish, not a cod) carries a raw flounder; what it feeds is the food web's.
        org.realisticworldgen.fabric.mob.OtterPrey.registerRaw("realistic_worldgen:flounder",RAW_FLOUNDER,FLOUNDER_EAT_TICKS);
        // The river barely moves one lying on the bed (.05, a bed animal) and moves one gliding like any swimmer (.35).
        org.realisticworldgen.fabric.RiverEntityCurrent.registerCoupling(entity->entity instanceof Flounder f?(f.bottomBound()?.05:.35):Double.NaN);
    }
    static void flounderAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(FLOUNDER,Flounder.createAttributes());
    }

    // SLOT minnow (SF-5)
    /** 2.1: a hitbox of .3 by .2, .45 of a cod. */
    public static final EntityType<Minnow> MINNOW=EntityType.Builder.of(Minnow::new,MobCategory.MISC)
            .sized(.3F,.2F).eyeHeight(.1F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("minnow")));
    public static final Item MINNOW_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("minnow_spawn_egg"))).spawns(MINNOW).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** 2.0.6: raw 1 and .1, no cooked one. It is bait (the tags {@code fishing_bait} and {@code crayfish_bait}) and a fish, so meat. */
    public static final Item RAW_MINNOW=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("minnow")))
            .food(FoodRules.plain(1, .1F)));
    /** The bait bucket: vanilla's mob bucket, the school member comes back as it left (and stays, a bucketed fish is persistent). */
    public static final Item BUCKET_OF_MINNOW=new MobBucketItem(MINNOW,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_minnow"))).stacksTo(1));
    /** What lures fish and what a hook is baited with (the bait card, SF-21, adds the rest of its list to this tag). */
    public static final TagKey<Item> FISHING_BAIT=org.realisticworldgen.fabric.Roe.FISHING_BAIT;
    static void minnow() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("minnow"),MINNOW);
        Registry.register(BuiltInRegistries.ITEM,id("minnow_spawn_egg"),MINNOW_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("minnow"),RAW_MINNOW);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_minnow"),BUCKET_OF_MINNOW);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(MINNOW_SPAWN_EGG));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->entries.accept(RAW_MINNOW));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->entries.accept(BUCKET_OF_MINNOW));
        // Placed in water by the stock; a spawn egg or a bucket may put it in any.
        SpawnPlacements.register(MINNOW,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Minnow::checkSpawnRules);
        SmallFaunaStock.bind("minnow",MINNOW);
        // An otter that takes one holds a raw minnow in its jaws; what the meal feeds is the food web's number.
        OtterPrey.registerRaw(FoodWeb.MINNOW,RAW_MINNOW,40);
        // The river takes a fish along at .35 of the water's push, like the tagged swimmers.
        RiverEntityCurrent.registerCoupling(entity->entity instanceof Minnow?.35:Double.NaN);
    }
    static void minnowAttributes() {FabricDefaultAttributeRegistry.register(MINNOW,Minnow.createAttributes());}

    // SLOT brook_trout (SF-6)
    static void brookTrout() {BrookTroutContent.register();}
    static void brookTroutAttributes() {BrookTroutContent.registerAttributes();}

    // SLOT yellow_perch (SF-7)
    /** 2.7: .45 by .3, a little under a cod's .5 by .3 (the size table). A water ambient animal the stock puts down. */
    public static final EntityType<YellowPerch> YELLOW_PERCH=EntityType.Builder.of(YellowPerch::new,MobCategory.MISC)
            .sized(.45F,.3F).eyeHeight(.15F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("yellow_perch")));
    public static final Item YELLOW_PERCH_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("yellow_perch_spawn_egg"))).spawns(YELLOW_PERCH).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** 2.0.6: raw 2 and .1, cooked 5 and .6 (cooked by smelting, smoking and campfire). */
    public static final Item RAW_YELLOW_PERCH=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("raw_yellow_perch")))
            .food(FoodRules.plain(2, .1F)));
    public static final Item COOKED_YELLOW_PERCH=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("cooked_yellow_perch")))
            .food(FoodRules.plain(5, .6F)));
    public static final Item BUCKET_OF_YELLOW_PERCH=new MobBucketItem(YELLOW_PERCH,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_yellow_perch"))).stacksTo(1));
    /** Ticks an otter takes to eat one in its jaws (a perch is smaller than a cod's 80). */
    static final int PERCH_EAT_TICKS=60;

    static void yellowPerch() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("yellow_perch"),YELLOW_PERCH);
        Registry.register(BuiltInRegistries.ITEM,id("yellow_perch_spawn_egg"),YELLOW_PERCH_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("raw_yellow_perch"),RAW_YELLOW_PERCH);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_yellow_perch"),COOKED_YELLOW_PERCH);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_yellow_perch"),BUCKET_OF_YELLOW_PERCH);
        SpawnPlacements.register(YELLOW_PERCH,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,YellowPerch::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(YELLOW_PERCH_SPAWN_EGG));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->entries.accept(BUCKET_OF_YELLOW_PERCH));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            entries.accept(RAW_YELLOW_PERCH);entries.accept(COOKED_YELLOW_PERCH);
        });
        // The stock puts it down; an otter that catches one holds THIS fish (its worth is the food web's).
        SmallFaunaStock.bind("yellow_perch",YELLOW_PERCH);
        OtterPrey.registerRaw(FoodWeb.PERCH,RAW_YELLOW_PERCH,PERCH_EAT_TICKS);
        // The river carries it as it carries the tagged swimmers (.35).
        RiverEntityCurrent.registerCoupling(entity->entity instanceof YellowPerch?.35D:Double.NaN);
    }
    static void yellowPerchAttributes() {
        FabricDefaultAttributeRegistry.register(YELLOW_PERCH,YellowPerch.createAttributes());
    }

    // SLOT bluegill (SF-8)
    /** 2.8: .4 by .35, deep-bodied (the size table). A water ambient animal the stock puts down. */
    public static final EntityType<Bluegill> BLUEGILL=EntityType.Builder.of(Bluegill::new,MobCategory.MISC)
            .sized(.4F,.35F).eyeHeight(.17F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("bluegill")));
    public static final Item BLUEGILL_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("bluegill_spawn_egg"))).spawns(BLUEGILL).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** 2.0.6: raw 1 and .1, cooked 4 and .5 (cooked by smelting, smoking and campfire). */
    public static final Item RAW_BLUEGILL=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("raw_bluegill")))
            .food(FoodRules.plain(1, .1F)));
    public static final Item COOKED_BLUEGILL=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("cooked_bluegill")))
            .food(FoodRules.plain(4, .5F)));
    public static final Item BUCKET_OF_BLUEGILL=new MobBucketItem(BLUEGILL,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_bluegill"))).stacksTo(1));
    /** Ticks an otter takes to eat one in its jaws (a bluegill is a small mouthful). */
    static final int BLUEGILL_EAT_TICKS=50;

    static void bluegill() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("bluegill"),BLUEGILL);
        Registry.register(BuiltInRegistries.ITEM,id("bluegill_spawn_egg"),BLUEGILL_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("raw_bluegill"),RAW_BLUEGILL);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_bluegill"),COOKED_BLUEGILL);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_bluegill"),BUCKET_OF_BLUEGILL);
        SpawnPlacements.register(BLUEGILL,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Bluegill::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(BLUEGILL_SPAWN_EGG));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->entries.accept(BUCKET_OF_BLUEGILL));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            entries.accept(RAW_BLUEGILL);entries.accept(COOKED_BLUEGILL);
        });
        // The stock puts it down; an otter that catches one holds THIS fish (its worth is the food web's).
        SmallFaunaStock.bind("bluegill",BLUEGILL);
        OtterPrey.registerRaw(FoodWeb.BLUEGILL,RAW_BLUEGILL,BLUEGILL_EAT_TICKS);
        // The river carries it as it carries the tagged swimmers (.35).
        RiverEntityCurrent.registerCoupling(entity->entity instanceof Bluegill?.35D:Double.NaN);
    }
    static void bluegillAttributes() {
        FabricDefaultAttributeRegistry.register(BLUEGILL,Bluegill.createAttributes());
    }

    // SLOT catfish (SF-9)
    static void catfish() {CatfishContent.register();}
    static void catfishAttributes() {CatfishContent.registerAttributes();}

    // SLOT herring (SF-10)
    static void herring() {HerringContent.register();}
    static void herringAttributes() {HerringContent.registerAttributes();}

    // SLOT mudskipper (SF-11)
    /** 2.11: .35 by .3 (the size table). A water ambient animal the stock puts down; it walks the mud as well as the shallows. */
    public static final EntityType<Mudskipper> MUDSKIPPER=EntityType.Builder.of(Mudskipper::new,MobCategory.MISC)
            .sized(.35F,.3F).eyeHeight(.22F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("mudskipper")));
    public static final Item MUDSKIPPER_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("mudskipper_spawn_egg"))).spawns(MUDSKIPPER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** 2.0.6: a bucket and nothing to eat (no raw, no cooked). */
    public static final Item BUCKET_OF_MUDSKIPPER=new MobBucketItem(MUDSKIPPER,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_mudskipper"))).stacksTo(1));

    static void mudskipper() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("mudskipper"),MUDSKIPPER);
        Registry.register(BuiltInRegistries.ITEM,id("mudskipper_spawn_egg"),MUDSKIPPER_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_mudskipper"),BUCKET_OF_MUDSKIPPER);
        SpawnPlacements.register(MUDSKIPPER,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Mudskipper::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(MUDSKIPPER_SPAWN_EGG));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->entries.accept(BUCKET_OF_MUDSKIPPER));
        // The stock puts it down. No OtterPrey line: the otter does not eat a mudskipper (the food web's otter row), and it has
        // no raw item to hold.
        SmallFaunaStock.bind("mudskipper",MUDSKIPPER);
        // A bed animal: the river carries it barely (.05, the crayfish's order).
        RiverEntityCurrent.registerCoupling(entity->entity instanceof Mudskipper?.05D:Double.NaN);
    }
    static void mudskipperAttributes() {
        FabricDefaultAttributeRegistry.register(MUDSKIPPER,Mudskipper.createAttributes());
    }

    // SLOT eel (SF-12)
    static void eel() {EelContent.register();}
    static void eelAttributes() {EelContent.registerAttributes();}

    // SLOT sculpin (SF-13)
    static void sculpin() {SculpinContent.register();}
    static void sculpinAttributes() {SculpinContent.registerAttributes();}

    // SLOT archerfish (SF-14)
    /** 2.14: .45 by .3 (the size table, 10 texels long). A water ambient animal the stock puts down in mangroves and warm estuaries. */
    public static final net.minecraft.world.entity.EntityType<Archerfish> ARCHERFISH=net.minecraft.world.entity.EntityType.Builder
            .of(Archerfish::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(Archerfish.WIDTH,Archerfish.HEIGHT).eyeHeight(.15F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(Registries.ENTITY_TYPE,id("archerfish")));
    public static final net.minecraft.world.item.Item ARCHERFISH_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id("archerfish_spawn_egg")))
                    .spawns(ARCHERFISH).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** 2.0.6: raw 2 and .1, cooked 5 and .6 (cooked by smelting, smoking and campfire). */
    public static final net.minecraft.world.item.Item RAW_ARCHERFISH=new net.minecraft.world.item.Item(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id("raw_archerfish")))
                    .food(FoodRules.plain(2, .1F)));
    public static final net.minecraft.world.item.Item COOKED_ARCHERFISH=new net.minecraft.world.item.Item(
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id("cooked_archerfish")))
                    .food(FoodRules.plain(5, .6F)));
    public static final net.minecraft.world.item.Item BUCKET_OF_ARCHERFISH=new net.minecraft.world.item.MobBucketItem(ARCHERFISH,
            net.minecraft.world.level.material.Fluids.WATER,net.minecraft.sounds.SoundEvents.BUCKET_EMPTY_FISH,
            new net.minecraft.world.item.Item.Properties().setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id("bucket_of_archerfish"))).stacksTo(1));

    static void archerfish() {
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,id("archerfish"),ARCHERFISH);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,id("archerfish_spawn_egg"),ARCHERFISH_SPAWN_EGG);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,id("raw_archerfish"),RAW_ARCHERFISH);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,id("cooked_archerfish"),COOKED_ARCHERFISH);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,id("bucket_of_archerfish"),BUCKET_OF_ARCHERFISH);
        net.minecraft.world.entity.SpawnPlacements.register(ARCHERFISH,net.minecraft.world.entity.SpawnPlacementTypes.IN_WATER,
                net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR,Archerfish::checkSpawnRules);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(ARCHERFISH_SPAWN_EGG));
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries->entries.accept(BUCKET_OF_ARCHERFISH));
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.FOOD_AND_DRINKS)
                .register(entries->{entries.accept(RAW_ARCHERFISH);entries.accept(COOKED_ARCHERFISH);});
        // The stock puts it down; an otter that catches one holds THIS fish (its worth is the food web's, which is 0 while the
        // otter row does not list the archerfish: the line is here so the day it does, the otter holds the right fish).
        SmallFaunaStock.bind("archerfish",ARCHERFISH);
        org.realisticworldgen.fabric.mob.OtterPrey.registerRaw(FoodWeb.ARCHERFISH,RAW_ARCHERFISH,Archerfish.EAT_TICKS);
        // The river carries it as it carries the tagged swimmers (.35).
        org.realisticworldgen.fabric.RiverEntityCurrent.registerCoupling(entity->entity instanceof Archerfish?.35D:Double.NaN);
    }
    static void archerfishAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(ARCHERFISH,Archerfish.createAttributes());
    }

    // SLOT shrimp (SF-15). Names are spelled out in full so this hunk adds no import line (the sixteen cards merge into one file).
    /** 2.15 and 2.1: ONE hitbox of .8 by .25 for a whole swarm; the client draws the members, so it is tracked 2 chunks out (the
     *  draw is culled at {@link SmallFaunaBudget#SWARM_DRAW} blocks anyway). */
    public static final net.minecraft.world.entity.EntityType<ShrimpSwarm> SHRIMP_SWARM=net.minecraft.world.entity.EntityType.Builder
            .of(ShrimpSwarm::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.8F,.25F).eyeHeight(.1F).clientTrackingRange(2)
            .build(net.minecraft.resources.ResourceKey.create(Registries.ENTITY_TYPE,id("shrimp_swarm")));
    public static final net.minecraft.world.item.Item SHRIMP_SWARM_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties()
                    .setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id("shrimp_swarm_spawn_egg"))).spawns(SHRIMP_SWARM).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** 2.0.6: no raw or cooked item; the bucket holds the whole swarm, its count kept. */
    public static final net.minecraft.world.item.Item BUCKET_OF_SHRIMP=new net.minecraft.world.item.MobBucketItem(SHRIMP_SWARM,
            net.minecraft.world.level.material.Fluids.WATER,net.minecraft.sounds.SoundEvents.BUCKET_EMPTY_FISH,
            new net.minecraft.world.item.Item.Properties()
                    .setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id("bucket_of_shrimp"))).stacksTo(1));
    static void shrimp() {
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,id("shrimp_swarm"),SHRIMP_SWARM);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,id("shrimp_swarm_spawn_egg"),SHRIMP_SWARM_SPAWN_EGG);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,id("bucket_of_shrimp"),BUCKET_OF_SHRIMP);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(SHRIMP_SWARM_SPAWN_EGG));
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries->entries.accept(BUCKET_OF_SHRIMP));
        // Placed in water by the stock; a spawn egg, a command or a bucket may put it in any.
        net.minecraft.world.entity.SpawnPlacements.register(SHRIMP_SWARM,net.minecraft.world.entity.SpawnPlacementTypes.IN_WATER,
                net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR,ShrimpSwarm::checkSpawnRules);
        SmallFaunaStock.bind("shrimp_swarm",SHRIMP_SWARM);
        // The river takes a bed animal along barely (.05 of the water's push, like the crayfish). No OtterPrey line: the otter
        // does not chase shrimp (too small), and a swarm is not an AbstractFish.
        org.realisticworldgen.fabric.RiverEntityCurrent.registerCoupling(entity->entity instanceof ShrimpSwarm?.05:Double.NaN);
    }
    static void shrimpAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(SHRIMP_SWARM,ShrimpSwarm.createAttributes());
    }

    // SLOT newt (SF-16)
    /** 2.16: .35 by .15 (the size table). WATER_AMBIENT like the rest of the water animals the stock puts down (2.0.1); the eft is
     *  the same type walking on land. */
    public static final EntityType<Newt> NEWT=EntityType.Builder.of(Newt::new,MobCategory.WATER_AMBIENT)
            .sized(.35F,.15F).eyeHeight(.1F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("newt")));
    public static final Item NEWT_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("newt_spawn_egg"))).spawns(NEWT).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** 2.0.6: a bucket (the stage kept) and nothing to eat (no raw, no cooked). */
    public static final Item BUCKET_OF_NEWT=new MobBucketItem(NEWT,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_newt"))).stacksTo(1));

    static void newt() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("newt"),NEWT);
        Registry.register(BuiltInRegistries.ITEM,id("newt_spawn_egg"),NEWT_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_newt"),BUCKET_OF_NEWT);
        // A spawn egg, a command and a bucket may put one anywhere; the stock does the placing (no biome spawn entry).
        SpawnPlacements.register(NEWT,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,(type,level,reason,pos,random)->true);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(NEWT_SPAWN_EGG));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->entries.accept(BUCKET_OF_NEWT));
        // The stock puts it down (both rows: the adult in a pond, the eft on the forest floor). No OtterPrey line: an otter does not
        // eat a newt (toxic, the food web's otter row), and it has no raw item to hold.
        SmallFaunaStock.bind("newt",NEWT);
        // A bed animal: the river carries it barely (.05, the crayfish's order).
        RiverEntityCurrent.registerCoupling(entity->entity instanceof Newt?.05D:Double.NaN);
    }
    static void newtAttributes() {
        FabricDefaultAttributeRegistry.register(NEWT,Newt.createAttributes());
    }

    // SLOT earthworm (SF-17)
    /** 2.1, 2.17: a flat picture with a thin pick box (.4 by .05), tracked 32 blocks, updated every 100 ticks, never saved or summoned. */
    public static final net.minecraft.world.entity.EntityType<Earthworm> EARTHWORM=net.minecraft.world.entity.EntityType.Builder
            .<Earthworm>of(Earthworm::new,net.minecraft.world.entity.MobCategory.MISC)
            .sized(.4F,.05F).clientTrackingRange(2).updateInterval(100).noSave().noSummon()
            .build(net.minecraft.resources.ResourceKey.create(Registries.ENTITY_TYPE,id("earthworm")));
    /** 2.0.6: the {@code earthworm} item, bait on a hook and for crayfish, not food. Picked up from the ground. */
    public static final net.minecraft.world.item.Item EARTHWORM_ITEM=new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()
            .setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id("earthworm"))));
    static void earthworm() {
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,id("earthworm"),EARTHWORM);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,id("earthworm"),EARTHWORM_ITEM);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.INGREDIENTS)
                .register(entries->entries.accept(EARTHWORM_ITEM));
        // The stock puts worms down in the rain; the rain clock is WormRain's.
        SmallFaunaStock.bind("earthworm",EARTHWORM);
        WormRain.register();
    }
    static void earthwormAttributes() {}

    // SLOT lizard (SF-18)
    /** 2.1: a hitbox of .35 by .15, .85 of a cod. AMBIENT, as the stock row says; the stock puts it down, never vanilla's spawner. */
    public static final EntityType<Lizard> LIZARD=EntityType.Builder.of(Lizard::new,MobCategory.AMBIENT)
            .sized(.35F,.15F).eyeHeight(.1F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("lizard")));
    public static final Item LIZARD_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("lizard_spawn_egg"))).spawns(LIZARD).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void lizard() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("lizard"),LIZARD);
        Registry.register(BuiltInRegistries.ITEM,id("lizard_spawn_egg"),LIZARD_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(LIZARD_SPAWN_EGG));
        // Put down by the stock on a basking rock; an egg or a command may put it anywhere.
        SpawnPlacements.register(LIZARD,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Lizard::checkSpawnRules);
        SmallFaunaStock.bind("lizard",LIZARD);
    }
    static void lizardAttributes() {FabricDefaultAttributeRegistry.register(LIZARD,Lizard.createAttributes());}

    // SLOT painted_turtle (SF-19). Names are spelled out in full so this hunk adds no import line (the sixteen cards merge into one file).
    /** 2.1: a hitbox of .6 by .3 (vanilla's turtle is about 1.2 wide). */
    public static final net.minecraft.world.entity.EntityType<PaintedTurtle> PAINTED_TURTLE=net.minecraft.world.entity.EntityType.Builder
            .of(PaintedTurtle::new,net.minecraft.world.entity.MobCategory.WATER_AMBIENT)
            .sized(.6F,.3F).eyeHeight(.2F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(Registries.ENTITY_TYPE,id("painted_turtle")));
    /** 2.0.6: a spawn egg and nothing else. A turtle has no raw item, no cooked one, no bucket and no drops. */
    public static final net.minecraft.world.item.Item PAINTED_TURTLE_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties()
                    .setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id("painted_turtle_spawn_egg"))).spawns(PAINTED_TURTLE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    static void paintedTurtle() {
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,id("painted_turtle"),PAINTED_TURTLE);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,id("painted_turtle_spawn_egg"),PAINTED_TURTLE_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(PAINTED_TURTLE_SPAWN_EGG));
        // Placed in water by the stock; a spawn egg or a command may put it anywhere (it walks to the water).
        net.minecraft.world.entity.SpawnPlacements.register(PAINTED_TURTLE,net.minecraft.world.entity.SpawnPlacementTypes.IN_WATER,
                net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR,PaintedTurtle::checkSpawnRules);
        SmallFaunaStock.bind("painted_turtle",PAINTED_TURTLE);
        // The river takes a bed animal along barely (.05 of the water's push, like the crayfish). No OtterPrey line: the otter
        // does not take a turtle (FoodWeb), and a turtle is not an AbstractFish.
        org.realisticworldgen.fabric.RiverEntityCurrent.registerCoupling(entity->entity instanceof PaintedTurtle?.05:Double.NaN);
    }
    static void paintedTurtleAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(PAINTED_TURTLE,PaintedTurtle.createAttributes());
    }

    // SLOT sable (SF-20). Names are spelled out in full so this hunk adds no import line (the sixteen cards merge into one file).
    /** 2.1: a hitbox of .5 by .45, about a vanilla fox but slimmer. The ONE CREATURE of the program: persistent, a real biome spawn. */
    public static final net.minecraft.world.entity.EntityType<Sable> SABLE=net.minecraft.world.entity.EntityType.Builder
            .of(Sable::new,net.minecraft.world.entity.MobCategory.CREATURE)
            .sized(.5F,.45F).eyeHeight(.38F).clientTrackingRange(8)
            .build(net.minecraft.resources.ResourceKey.create(Registries.ENTITY_TYPE,id("sable")));
    /** 2.0.6: a spawn egg and nothing else (no raw item, no cooked one, no bucket, no drops beyond the vanilla ones of any animal). */
    public static final net.minecraft.world.item.Item SABLE_SPAWN_EGG=new net.minecraft.world.item.SpawnEggItem(
            new net.minecraft.world.item.Item.Properties()
                    .setId(net.minecraft.resources.ResourceKey.create(Registries.ITEM,id("sable_spawn_egg"))).spawns(SABLE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** The boreal selector (vanilla's taiga family and the grove): the coarse filter; the fine rule is {@code Sable.checkSpawnRules}. */
    static final java.util.List<net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>> SABLE_BIOMES=java.util.List.of(
            net.minecraft.world.level.biome.Biomes.TAIGA,net.minecraft.world.level.biome.Biomes.SNOWY_TAIGA,
            net.minecraft.world.level.biome.Biomes.OLD_GROWTH_PINE_TAIGA,net.minecraft.world.level.biome.Biomes.OLD_GROWTH_SPRUCE_TAIGA,
            net.minecraft.world.level.biome.Biomes.GROVE);
    /** Weight 3, a group of one (2.20). */
    static final int SABLE_WEIGHT=3,SABLE_LEAST=1,SABLE_MOST=1;
    static void sable() {
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE,id("sable"),SABLE);
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,id("sable_spawn_egg"),SABLE_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(SABLE_SPAWN_EGG));
        // Written here rather than left to Fabric's mob builder so the in-memory tests register the way the game does (the reindeer's).
        net.minecraft.world.entity.SpawnPlacements.register(SABLE,net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Sable::checkSpawnRules);
        // No SmallFaunaStock.bind: the sable is not stocked (it is the one biome spawn), and no OtterPrey line (it is not a fish).
    }
    static void sableAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(SABLE,Sable.createAttributes());
        // The biome half goes through Fabric's biome modification, which reaches vanilla's biomes at data load and so belongs to the
        // initializer (this method is called from it), as HerdContent.registerSpawns does for the reindeer.
        net.fabricmc.fabric.api.biome.v1.BiomeModifications.addSpawn(net.fabricmc.fabric.api.biome.v1.BiomeSelectors.includeByKey(SABLE_BIOMES),
                net.minecraft.world.entity.MobCategory.CREATURE,SABLE,SABLE_WEIGHT,SABLE_LEAST,SABLE_MOST);
    }
    /** Named so a test can hold the entry the biome list gives without loading the biome registry. */
    public static net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData sableSpawnerData() {
        return new net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData(SABLE,
                net.minecraft.util.valueproviders.UniformInt.of(SABLE_LEAST,SABLE_MOST));
    }

}
