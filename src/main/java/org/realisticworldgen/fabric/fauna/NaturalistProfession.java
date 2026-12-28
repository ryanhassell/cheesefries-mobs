package org.realisticworldgen.fabric.fauna;

import com.google.common.collect.ImmutableSet;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.TradeSet;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;

/** The Naturalist supplies two new studies per career level. Wild finds use the entire catalogue. */
public final class NaturalistProfession {
    private NaturalistProfession() {}

    private static Identifier id(String name) {return Identifier.fromNamespaceAndPath("realistic_worldgen",name);}
    static final ResourceKey<VillagerProfession> PROFESSION=ResourceKey.create(Registries.VILLAGER_PROFESSION,id("naturalist"));
    static final ResourceKey<PoiType> SITE=ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE,id("naturalist_table"));
    static final Set<ResourceKey<LootTable>> CHESTS=Set.of(
            BuiltInLootTables.UNDERWATER_RUIN_BIG, BuiltInLootTables.UNDERWATER_RUIN_SMALL,
            BuiltInLootTables.RUINED_PORTAL, BuiltInLootTables.SIMPLE_DUNGEON,
            BuiltInLootTables.STRONGHOLD_LIBRARY, BuiltInLootTables.SHIPWRECK_MAP,
            BuiltInLootTables.JUNGLE_TEMPLE, BuiltInLootTables.DESERT_PYRAMID,
            BuiltInLootTables.ABANDONED_MINESHAFT, BuiltInLootTables.ANCIENT_CITY);

    public static void register() {
        PoiTypes.register(SITE,ImmutableSet.copyOf(NaturalistTable.BLOCK.getStateDefinition().getPossibleStates()),1,1);
        var levels=new Int2ObjectOpenHashMap<ResourceKey<TradeSet>>();
        for(int level=1;level<=5;level++)
            levels.put(level,ResourceKey.create(Registries.TRADE_SET,id("naturalist/level_"+level)));
        Registry.register(BuiltInRegistries.VILLAGER_PROFESSION,PROFESSION,new VillagerProfession(
                Component.translatable("entity.realistic_worldgen.villager.naturalist"),
                h->h.is(SITE),h->h.is(SITE),ImmutableSet.of(),ImmutableSet.of(),SoundEvents.VILLAGER_WORK_LIBRARIAN,levels));
        Registry.register(BuiltInRegistries.LOOT_FUNCTION_TYPE,id("field_study"),IssuePage.CODEC);
        LootTableEvents.MODIFY.register((key,builder,source,registries)->{
            if(!source.isBuiltin())return;
            if(CHESTS.contains(key)) {
                builder.withPool(LootPool.lootPool().when(LootItemRandomChanceCondition.randomChance(.04F))
                        .add(LootItem.lootTableItem(NaturalistTable.PAGE).apply(()->new IssuePage(-1))));
            } else if(key.equals(BuiltInLootTables.TRAIL_RUINS_ARCHAEOLOGY_COMMON)) {
                // The brush keeps only the first item. Join the single roll at weight one.
                builder.modifyPools(pool->pool.add(LootItem.lootTableItem(NaturalistTable.PAGE)
                        .apply(()->new IssuePage(-1))));
            }
        });
    }

    private static final int SLOTS=10;
    private static final class Catalogue {
        static final List<String> SPECIES=WildlifeMorphs.forms().keySet().stream().sorted().toList();
    }

    /** The slots partition the roster. No two offers on the same villager can name the
     * same animal, and the normal MerchantOffer retains the chosen page across restocks. */
    static String choose(int slot,RandomSource random) {
        var all=Catalogue.SPECIES;
        int options=1+(all.size()-slot-1)/SLOTS;
        return all.get(slot+SLOTS*random.nextInt(options));
    }

    record IssuePage(int slot) implements LootItemFunction {
        static final MapCodec<IssuePage> CODEC=Codec.intRange(-1,SLOTS-1).fieldOf("slot")
                .xmap(IssuePage::new,IssuePage::slot);
        @Override public MapCodec<IssuePage> codec() {return CODEC;}
        @Override public void validate(ValidationContext context) {}
        @Override public ItemStack apply(ItemStack stack,LootContext context) {
            if(!stack.is(NaturalistTable.PAGE))return stack;
            return slot<0?NaturalistTable.randomPage(context.getRandom())
                    :NaturalistTable.page(choose(slot,context.getRandom()));
        }
    }
}
