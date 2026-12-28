package org.realisticworldgen.fabric.fauna;

import java.util.HashSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

public final class NaturalistProfessionGameTests {
    @GameTest public void worksiteAndFiveRanksOfSavedOffers(GameTestHelper h) {
        var level=h.getLevel();
        var site=PoiTypes.forState(NaturalistTable.BLOCK.defaultBlockState()).orElseThrow();
        h.assertTrue(site.is(NaturalistProfession.SITE)&&site.is(PoiTypeTags.ACQUIRABLE_JOB_SITE)
                &&VillagerProfession.ALL_ACQUIRABLE_JOBS.test(site),"table can be claimed");
        var pages=new HashSet<String>();
        boolean book=false;
        for(int rank=1;rank<=5;rank++) {
            var worker=EntityTypes.VILLAGER.create(level,EntitySpawnReason.COMMAND);
            worker.setVillagerData(worker.getVillagerData().withProfession(level.registryAccess(),NaturalistProfession.PROFESSION)
                    .withLevel(rank));
            var profession=worker.getVillagerData().profession().value();
            h.assertTrue(profession.heldJobSite().test(site)&&profession.acquirableJobSite().test(site),"Naturalist table match");
            for(var sale:worker.getOffers()) {
                var purchase=sale.assemble();
                if(purchase.getItem() instanceof FaunaMinecraftia)book=true;
                if(!purchase.is(NaturalistTable.PAGE))continue;
                var species=NaturalistTable.species(purchase);
                h.assertTrue(!species.isEmpty()&&pages.add(species),"unique named species per offer at level "+rank);
                sale.increaseUses();
                sale.resetUses();
                h.assertTrue(ItemStack.isSameItemSameComponents(purchase,sale.assemble()),"restock keeps the study");
            }
            h.assertTrue(pages.size()==rank*2,"two new notes per level at rank "+rank);
        }
        h.assertTrue(book,"a blank journal is available");
        h.succeed();
    }

    @GameTest public void oldChestsAndSuspiciousGravelHaveRareReadablePages(GameTestHelper h) {
        var level=h.getLevel();
        var tables=level.getServer().reloadableRegistries();
        var origin=Vec3.atCenterOf(h.absolutePos(net.minecraft.core.BlockPos.ZERO));
        var chest=new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN,origin)
                .create(LootContextParamSets.CHEST);
        var dig=new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN,origin)
                .withParameter(LootContextParams.THIS_ENTITY,h.makeMockPlayer(GameType.SURVIVAL))
                .withParameter(LootContextParams.TOOL,new ItemStack(Items.BRUSH))
                .create(LootContextParamSets.ARCHAEOLOGY);
        for(var key:java.util.List.of(BuiltInLootTables.UNDERWATER_RUIN_SMALL,
                BuiltInLootTables.SIMPLE_DUNGEON,BuiltInLootTables.TRAIL_RUINS_ARCHAEOLOGY_COMMON)) {
            boolean gravel=key.equals(BuiltInLootTables.TRAIL_RUINS_ARCHAEOLOGY_COMMON);
            var table=tables.getLootTable(key);
            var species=new HashSet<String>();
            int finds=0;
            for(long seed=1;seed<=512;seed++) {
                var loot=table.getRandomItems(gravel?dig:chest,seed);
                if(gravel)h.assertTrue(loot.size()==1,"a brush recovers precisely one object");
                for(var stack:loot)if(stack.is(NaturalistTable.PAGE)) {
                    String name=NaturalistTable.species(stack);
                    h.assertTrue(!name.isEmpty()&&stack.getCount()==1,"a single named study");
                    species.add(name);
                    finds++;
                }
            }
            h.assertTrue(species.size()>1&&finds<60,"rare and varied finds in "+key+" counted "+finds);
        }
        h.succeed();
    }
}
