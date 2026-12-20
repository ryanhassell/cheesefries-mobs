package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

/** Carry and interruption cases run from the registered wildlife GameTests. */
final class AnimalCarryChecks {
    private AnimalCarryChecks() {}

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
