package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.UUID;

public class FormLifecycleGameTests {
    private static Vec3 center(GameTestHelper helper) {
        return Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
    }

    private static Entity reload(GameTestHelper helper,Entity original) {
        var level=helper.getLevel();
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        helper.assertTrue(original.save(out),"entity serialized");
        var restored=original.getType().create(level,EntitySpawnReason.LOAD);
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
        helper.assertTrue(restored.getUUID().equals(original.getUUID()),"same identity after load");
        return restored;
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
            yak.shear(level,SoundSource.PLAYERS,tool);
            var restored=(Yak)reload(helper,yak);
            helper.assertTrue(restored.golden()==(i%2==0)&&restored.shorn(),"coat and shorn state retained");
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
        for(int roll:new int[]{0,1,72,99}) {
            var pet=type.create(level,EntitySpawnReason.COMMAND);
            pet.setUUID(new UUID(0x80000000L,Long.MIN_VALUE+roll));
            var expected=WildlifeJournal.form("squirrel",pet);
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
        helper.assertTrue(forms.equals(java.util.Set.of("base","warm","pale","shiny")),"all four coats "+forms);
        helper.succeed();
    }

    @GameTest
    public void rareAndCommonLandFormsRemainEligibleAfterReload(GameTestHelper helper) {
        var level=helper.getLevel();
        var registry=level.getServer().getAdvancements();
        var rare=registry.get(net.minecraft.resources.Identifier.fromNamespaceAndPath("realistic_worldgen","wildlife/rare_sightings")).value().criteria();
        var common=registry.get(net.minecraft.resources.Identifier.fromNamespaceAndPath("realistic_worldgen","wildlife/field_guide")).value().criteria();
        for(var path:rare.keySet()) {
            if(path.equals("sea_otter")||path.equals("atlantic_puffin")) continue;
            var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath("realistic_worldgen",path)).orElseThrow();
            for(int roll:new int[]{0,1}) {
                var animal=type.create(level,EntitySpawnReason.COMMAND);
                animal.snapTo(center(helper));
                animal.setUUID(new UUID(0x80000000L,Long.MIN_VALUE+roll));
                String before=WildlifeJournal.form(path,animal);
                var restored=reload(helper,animal);
                helper.assertTrue(VanillaWildlife.managed(type)&&WildlifeJournal.observable(restored)
                        &&before.equals(WildlifeJournal.form(path,restored))
                        &&(roll==0?before.equals("shiny"):common.containsKey(path+"."+before)),
                        "observable registered coat "+path+" "+before);
            }
        }
        helper.succeed();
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
}
