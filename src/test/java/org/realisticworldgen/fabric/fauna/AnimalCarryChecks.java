package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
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
import org.realisticworldgen.fabric.mob.PackHunt;
import org.realisticworldgen.fabric.mob.PackHuntGoal;

/** Carry and interruption cases run from the registered wildlife GameTests. */
final class AnimalCarryChecks {
    private AnimalCarryChecks() {}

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

    private static Vulture carryingBone(GameTestHelper helper) {
        var level=helper.getLevel();
        // The GameTest chamber has a low barrier ceiling. The flight needs 15 clear blocks above the stone.
        var stone=helper.absolutePos(new BlockPos(3,18,3));
        level.setBlockAndUpdate(stone,Blocks.STONE.defaultBlockState());
        var bird=VultureContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        bird.snapTo(Vec3.atBottomCenterOf(stone.above()));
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
