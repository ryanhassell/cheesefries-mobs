package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class WildlifeJournalGameTests {
    private static Identifier id(String key) {return Identifier.fromNamespaceAndPath("realistic_worldgen",key);}

    @GameTest
    public void journalMatchesLiveRegistry(GameTestHelper helper) {
        var level=helper.getLevel();
        var registry=level.getServer().getAdvancements();
        var common=registry.get(id("wildlife/field_guide")).value().criteria();
        var rare=registry.get(id("wildlife/rare_sightings")).value().criteria();
        for(var key:VanillaHabitats.ids()) {
            var type=BuiltInRegistries.ENTITY_TYPE.getOptional(id(key)).orElseThrow();
            var mob=type.create(level,EntitySpawnReason.COMMAND);
            helper.assertTrue(WildlifeJournal.observable(mob),"not visible to observers "+key);
            mob.setUUID(new UUID(1,1));
            String form=WildlifeJournal.form(key,mob);
            helper.assertTrue(common.containsKey(key+"."+form),"missing field entry "+key+"."+form);
            mob.setUUID(new UUID(1,1000));
            helper.assertTrue(rare.containsKey(key)==WildlifeJournal.form(key,mob).equals("shiny"),"rare catalog "+key);
        }
        for(var key:rare.keySet()) helper.assertTrue(VanillaHabitats.ids().contains(key),"unknown rare "+key);
        for(var key:common.keySet()) helper.assertTrue(VanillaHabitats.ids().contains(key.split("\\.")[0]),"unknown "+key);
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
            level.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
            WildlifeJournal.observe(level,player);
            WildlifeJournal.observe(level,player);
            helper.assertTrue(data.getOrStartProgress(first).isDone(),"first rare");
            helper.assertTrue(data.getOrStartProgress(rare).getCriterion("beaver").isDone(),"species credit");
            helper.assertFalse(data.getOrStartProgress(rare).isDone()||data.getOrStartProgress(common).hasProgress(),
                    "repeat and rare sightings do not fill other slots");
            mob.discard();
            var normal=type.create(level,EntitySpawnReason.COMMAND);
            normal.setUUID(new UUID(1234,1001));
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
