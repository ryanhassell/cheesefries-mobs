package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.HerdContent;
import org.realisticworldgen.fabric.mob.DabbleGoal;
import org.realisticworldgen.fabric.mob.Meat;
import org.realisticworldgen.fabric.mob.PackHunt;
import org.realisticworldgen.fabric.mob.PackHuntGoal;
import org.realisticworldgen.fabric.mob.TradeRatGoal;

import java.util.function.Consumer;

/** Carry and interruption cases run from the registered wildlife GameTests. */
final class AnimalCarryChecks {
    private AnimalCarryChecks() {}

    private static Raccoon awakeRaccoon(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        var animal=RaccoonContent.RACCOON.create(level,EntitySpawnReason.NATURAL);
        animal.snapTo(at);
        var food=new ItemEntity(level,at.x,at.y,at.z,new ItemStack(Items.APPLE));
        helper.assertTrue(level.addFreshEntity(food),"food beside sleeper");
        try {animal.serverTick();} finally {food.discard();}
        helper.assertTrue(animal.awake(),"food woke raccoon");
        return animal;
    }

    static void returningOwner(GameTestHelper helper) {
        var level=helper.getLevel();
        var animal=awakeRaccoon(helper);
        var at=animal.position();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(at.add(Meat.OWNER_KEEP+1,0,0));
        var food=new ItemEntity(level,at.x,at.y,at.z,new ItemStack(Items.APPLE,2));
        food.setThrower(owner);
        helper.assertTrue(level.addFreshEntity(food),"apples on ground");
        try {
            var goal=new TradeRatGoal(animal,animal,Raccoon::wantsFood,1);
            helper.assertTrue(goal.canUse(),"distant owner allows selection");
            goal.start();
            owner.snapTo(at);
            goal.tick();
            helper.assertTrue(food.getItem().getCount()==2&&animal.held().isEmpty(),"returned owner keeps both apples");
            goal.stop();
            helper.assertFalse(new TradeRatGoal(animal,animal,Raccoon::wantsFood,1).canUse(),"protected drop skipped on scan");
        } finally {
            food.discard();
        }
        helper.succeed();
    }

    static void namedTrinket(GameTestHelper helper) {
        var level=helper.getLevel();
        var rat=CaveWoodratContent.CAVE_WOODRAT.create(level,EntitySpawnReason.COMMAND);
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        rat.snapTo(at);
        rat.carry(new ItemStack(Items.FLINT));
        var awake=new TradeRatGoal.Trader() {
            public boolean awake() {return true;}
            public ItemStack carried() {return rat.carried();}
            public void carry(ItemStack stack) {rat.carry(stack);}
            public float individual() {return rat.individual();}
            public BlockPos home() {return null;}
        };
        var offer=new ItemEntity(level,at.x,at.y,at.z,new ItemStack(Items.IRON_NUGGET,2));
        helper.assertTrue(level.addFreshEntity(offer),"nuggets on ground");
        try {
            var goal=new TradeRatGoal(rat,awake,s->s.is(CaveWoodratContent.TRINKETS),1);
            helper.assertTrue(goal.canUse(),"ordinary trinket selected");
            goal.start();
            offer.getItem().set(DataComponents.CUSTOM_NAME,Component.literal("Keepsake"));
            goal.tick();
            helper.assertTrue(offer.getItem().getCount()==2&&rat.carried().is(Items.FLINT)&&goal.lastDrop().isEmpty(),
                    "naming the trinket cancels both halves of the exchange");
        } finally {
            offer.discard();
        }
        helper.succeed();
    }

    static void drainedBank(GameTestHelper helper) {
        var level=helper.getLevel();
        var animal=awakeRaccoon(helper);
        var floor=animal.blockPosition().below();
        var water=floor.east();
        level.setBlockAndUpdate(floor,Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(water.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(water,Blocks.WATER.defaultBlockState());
        var apple=new ItemStack(Items.APPLE);
        animal.carry(apple);
        var wash=new DabbleGoal(animal,animal,.9);
        helper.assertTrue(wash.canUse(),"ready to wash");
        wash.start();
        try {
            helper.assertTrue(floor.above().equals(wash.lip()),"animal picked the bank");
            animal.snapTo(wash.target());
            animal.setOnGround(true);
            for(int i=0;i<5&&wash.phase()==DabbleGoal.Phase.APPROACH;i++)wash.tick();
            helper.assertTrue(wash.phase()==DabbleGoal.Phase.DOUSE,"washing started");
            level.setBlockAndUpdate(water,Blocks.AIR.defaultBlockState());
            wash.tick();
            helper.assertFalse(wash.canContinueToUse(),"washing cancelled when bank drained");
        } finally {wash.stop();}
        helper.assertTrue(animal.held()==apple&&animal.meals().count()==0,"apple kept before eating");
        var registries=level.registryAccess();
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,registries);
        helper.assertTrue(animal.save(out),"interrupted meal saved");
        var input=TagValueInput.create(ProblemReporter.DISCARDING,registries,out.buildResult());
        var copy=(Raccoon)EntityType.loadEntityRecursive(input,level,EntitySpawnReason.LOAD,EntityProcessor.NOP);
        helper.assertTrue(copy.held().is(Items.APPLE)&&copy.held().getCount()==1&&copy.meals().count()==0,
                "one uneaten apple after reload");

        // Exercise a pending grab when the same animal loads the saved hand before impact.
        animal.carry(ItemStack.EMPTY);
        var strike=new Raccoon.BankStrike(animal);
        var prey=org.realisticworldgen.fabric.CrayfishContent.CRAYFISH.create(level,EntitySpawnReason.COMMAND);
        prey.snapTo(animal.position());
        helper.assertTrue(animal.canStrike()&&animal.fairPrey(prey),"empty paws before reload");
        animal.load(TagValueInput.create(ProblemReporter.DISCARDING,registries,out.buildResult()));
        var restored=animal.held();
        strike.take(prey);
        helper.assertTrue(prey.isAlive()&&animal.held()==restored&&restored.is(Items.APPLE)&&restored.getCount()==1,
                "late grab leaves restored food and live prey intact");
        helper.succeed();
    }

    static void raccoonMeal(GameTestHelper helper,String change) {
        var animal=awakeRaccoon(helper);
        var apple=new ItemStack(Items.APPLE,change.equals("stack")?2:1);
        animal.carry(apple);
        var eat=new DabbleGoal(animal,animal,.9);
        helper.assertTrue(eat.canUse(),"raccoon has food");
        eat.start();
        helper.assertTrue(eat.phase()==DabbleGoal.Phase.EAT,"dry meal started");
        for(int i=1;i<DabbleGoal.eatTicks(apple);i++)eat.tick();
        switch(change) {
            case "swap"->animal.carry(new ItemStack(Items.DIAMOND));
            case "gone"->animal.carry(ItemStack.EMPTY);
            case "name"->apple.set(DataComponents.CUSTOM_NAME,Component.literal("Keepsake"));
            case "eat","stack"->{}
            default->throw new IllegalArgumentException(change);
        }
        var held=animal.held();
        eat.tick();
        eat.stop();
        if(change.equals("eat")||change.equals("stack")) {
            helper.assertTrue(animal.meals().count()==1,"one meal");
            helper.assertTrue(animal.held().getCount()==(change.equals("stack")?1:0),"ate exactly one apple");
        } else {
            helper.assertTrue(animal.held()==held&&animal.meals().count()==0,"no meal from invalidated food");
            if(!held.isEmpty())helper.assertFalse(eat.canUse(),"no new meal from a protected item");
        }
        helper.succeed();
    }

    static void wolverineMeal(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var animal=WolverineContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        animal.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3))));
        animal.setHealth(5);
        animal.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BEEF));
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        helper.assertTrue(animal.save(out),"carried meat saved");
        var input=TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult());
        var copy=(Wolverine)EntityType.loadEntityRecursive(input,level,EntitySpawnReason.LOAD,EntityProcessor.NOP);
        var eat=copy.getGoalSelector().getAvailableGoals().stream().filter(g->g.getPriority()==2)
                .findFirst().orElseThrow().getGoal();
        helper.assertTrue(copy.getMainHandItem().is(Items.BEEF)&&eat.canUse(),"resumed carrying after reload");
        eat.start();
        copy.getNavigation().stop();
        for(int i=0;i<100&&copy.activity()==Wolverine.Activity.CARRY;i++)eat.tick();
        helper.assertTrue(copy.activity()==Wolverine.Activity.TEAR,"began eating carried beef");
        for(int i=1;i<Meat.EAT_TICKS;i++)eat.tick();
        if(change.equals("swap"))copy.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.CHICKEN));
        if(change.equals("threat"))copy.setTarget(EntityTypes.WOLF.create(level,EntitySpawnReason.NATURAL));
        var held=copy.getMainHandItem();
        eat.tick();
        eat.stop();
        if(change.equals("eat"))helper.assertTrue(copy.getMainHandItem().isEmpty()&&copy.getHealth()==9,"one real meal");
        else helper.assertTrue(copy.getMainHandItem()==held&&copy.getHealth()==5,"interruption left food untouched");
        helper.succeed();
    }

    static void packHunt(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3));
        var wolf=EntityTypes.WOLF.create(level,EntitySpawnReason.NATURAL);
        var second=EntityTypes.WOLF.create(level,EntitySpawnReason.NATURAL);
        var target=HerdContent.REINDEER.create(level,EntitySpawnReason.NATURAL);
        var other=HerdContent.REINDEER.create(level,EntitySpawnReason.NATURAL);
        wolf.snapTo(Vec3.atBottomCenterOf(at));
        second.snapTo(Vec3.atBottomCenterOf(at.west()));
        target.snapTo(Vec3.atBottomCenterOf(at.east()));
        other.snapTo(Vec3.atBottomCenterOf(at.north()));
        target.setHealth(1);
        var hunt=new PackHuntGoal(wolf,1,1.3,m->m instanceof Wolf w&&w.isAlive()&&!w.isLeashed()&&!w.isTame());
        try {
            helper.assertTrue(level.addFreshEntity(second)&&level.addFreshEntity(target)&&level.addFreshEntity(other),"pack and herd");
            helper.assertTrue(hunt.canUse(),"wild pack found herd");
            hunt.start();
            for(int i=0;i<=PackHunt.GATHER_TICKS+PackHunt.TEST_TICKS;i++)hunt.tick();
            helper.assertTrue(hunt.quarry()==target&&hunt.phase()==PackHunt.Phase.RUN,"pack singled out injured adult");
            for(int i=1;i<PackHunt.MIN_RUN;i++) {
                // Hold the random loss roll constant, so the sole change comes at the handoff.
                wolf.getRandom().setSeed(43);
                hunt.tick();
            }
            helper.assertTrue(hunt.phase()==PackHunt.Phase.RUN&&wolf.getTarget()==null,"one tick before catch");
            switch(change) {
                case "named"->target.setCustomName(Component.literal("Fern"));
                case "leashed"->target.setLeashedTo(helper.makeMockPlayer(GameType.SURVIVAL),false);
                case "distant"->target.snapTo(Vec3.atBottomCenterOf(at.above(60)));
                case "tamed"->wolf.tame(helper.makeMockPlayer(GameType.SURVIVAL));
                case "replacement"->wolf.setTarget(other);
                case "wild","handoff"->{}
                default->throw new IllegalArgumentException(change);
            }
            wolf.getRandom().setSeed(43);
            hunt.tick();
            if(change.equals("handoff")) {
                helper.assertTrue(wolf.getTarget()==target,"melee started");
                hunt.stop();
                target.setCustomName(Component.literal("Fern"));
                hunt.canUse();
                helper.assertTrue(wolf.getTarget()==null,"name tag cancels the pack's melee target");
            } else if(change.equals("wild"))helper.assertTrue(wolf.getTarget()==target,"ordinary catch handed to melee");
            else if(change.equals("replacement"))helper.assertTrue(wolf.getTarget()==other,"new target kept");
            else helper.assertTrue(wolf.getTarget()==null&&!hunt.canContinueToUse(),"pack stopped after "+change);
        } finally {
            hunt.stop();
            second.discard();target.discard();other.discard();
        }
        helper.succeed();
    }

    private static BlockPos stone(GameTestHelper helper) {
        // The GameTest chamber has a low barrier ceiling. The flight needs 15 clear blocks above the stone.
        return helper.absolutePos(new BlockPos(3,18,3));
    }

    static void withStone(GameTestHelper helper,Consumer<GameTestHelper> check) {
        var level=helper.getLevel();
        var stone=stone(helper);
        var previous=level.getBlockState(stone);
        helper.assertTrue(previous.isAir(),"clear test space over the chamber");
        level.setBlockAndUpdate(stone,Blocks.STONE.defaultBlockState());
        try {check.accept(helper);} finally {level.setBlockAndUpdate(stone,previous);}
    }

    private static Vulture carryingBone(GameTestHelper helper) {
        var level=helper.getLevel();
        var bird=VultureContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        bird.snapTo(Vec3.atBottomCenterOf(stone(helper).above()));
        bird.setOnGround(true);
        bird.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BONE));
        return bird;
    }

    private static Goal takeOff(GameTestHelper helper,Vulture bird) {
        var flight=bird.displayGoal();
        helper.assertTrue(flight.canUse(),"vulture found a clear stone");
        flight.start();
        flight.tick();
        helper.assertTrue(bird.action()==Vulture.LIFT,"carrying the bone up");
        bird.snapTo(Vec3.atBottomCenterOf(bird.stone().above(11)));
        bird.setOnGround(false);
        return flight;
    }

    static void missingStone(GameTestHelper helper) {
        var bird=carryingBone(helper);
        var flight=takeOff(helper,bird);
        var registries=helper.getLevel().registryAccess();
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,registries);
        helper.assertTrue(bird.save(out),"saved in flight");
        var data=out.buildResult();
        data.remove("Ossuary");
        bird.load(TagValueInput.create(ProblemReporter.DISCARDING,registries,data));
        helper.assertTrue(bird.stone()==null,"saved position removed");
        flight.tick();
        helper.assertFalse(flight.canContinueToUse(),"no flight without a stone");
        flight.stop();
        helper.assertTrue(bird.action()==Vulture.REST&&bird.getMainHandItem().is(Items.BONE),"still holds the bone");
        helper.succeed();
    }

    static void replacedBone(GameTestHelper helper) {
        for(var stack:new ItemStack[]{new ItemStack(Items.DIAMOND,2),ItemStack.EMPTY,new ItemStack(Items.BONE)}) {
            var bird=carryingBone(helper);
            var flight=takeOff(helper,bird);
            bird.setItemSlot(EquipmentSlot.MAINHAND,stack);
            flight.tick();
            helper.assertTrue(bird.getMainHandItem()==stack,"flight leaves the new hand alone");
            helper.assertFalse(flight.canContinueToUse(),"lost bone ends flight");
            flight.stop();
        }
        helper.succeed();
    }

    static void droppedBone(GameTestHelper helper) {
        var level=helper.getLevel();
        for(boolean collect:new boolean[]{true,false}) {
            var bird=carryingBone(helper);
            if(!collect) {
                var registries=level.registryAccess();
                var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,registries);
                helper.assertTrue(bird.save(out),"bone saved in beak");
                bird=(Vulture)EntityType.loadEntityRecursive(TagValueInput.create(ProblemReporter.DISCARDING,
                        registries,out.buildResult()),level,EntitySpawnReason.LOAD,EntityProcessor.NOP);
                bird.setOnGround(true);
            }
            var flight=takeOff(helper,bird);
            bird.setHealth(5);
            flight.tick();
            var drops=level.getEntitiesOfClass(ItemEntity.class,bird.getBoundingBox().inflate(2),e->e.getItem().is(Items.BONE));
            helper.assertTrue(drops.size()==1&&bird.getMainHandItem().isEmpty(),"one bone released");
            var bone=drops.getFirst();
            bone.snapTo(Vec3.atBottomCenterOf(bird.stone().above()));
            bone.setOnGround(true);
            bone.setNoPickUpDelay();
            if(collect) {
                var player=helper.makeMockPlayer(GameType.SURVIVAL);
                player.snapTo(bone.position());
                bone.playerTouch(player);
                helper.assertTrue(bone.isRemoved(),"player picked up bone");
            }
            flight.tick();
            if(collect)helper.assertTrue(bird.getHealth()==5,"collected bone gave no healing");
            else helper.assertTrue(bone.getItem().is(Items.BONE_MEAL)&&bone.getItem().getCount()==3&&bird.getHealth()==8,
                    "bone hit the stone and broke once");
            flight.stop();
            if(!bone.isRemoved())bone.discard();
        }
        helper.succeed();
    }
}
