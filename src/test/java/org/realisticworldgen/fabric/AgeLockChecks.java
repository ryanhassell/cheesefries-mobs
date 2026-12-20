package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.FaunaTwoContent;

import java.util.List;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

public final class AgeLockChecks {
    private AgeLockChecks() {}

    public static void companions(GameTestHelper helper,boolean locked) {
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        var pos=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        owner.snapTo(pos);
        guest.snapTo(pos);
        for(var type:List.<EntityType<? extends TamableAnimal>>of(BrownBearContent.BROWN_BEAR,
                BrownBearContent.BLACK_BEAR,FaunaTwoContent.HEDGEHOG,GliderContent.SUGAR_GLIDER)) {
            var pet=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            pet.snapTo(pos);
            pet.setBaby(true);
            pet.tame(owner);
            pet.setAgeLocked(locked);
            int age=pet.getAge();
            guest.setItemInHand(MAIN_HAND,new ItemStack(Items.GOLDEN_DANDELION));
            guest.interactOn(pet,MAIN_HAND,Vec3.ZERO);
            helper.assertTrue(pet.isAgeLocked()==locked&&pet.getAge()==age&&guest.getMainHandItem().getCount()==1,
                    type+" guest cannot change age or spend the flower");

            owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            owner.setItemInHand(OFF_HAND,new ItemStack(Items.GOLDEN_DANDELION,2));
            helper.assertFalse(owner.interactOn(pet,MAIN_HAND,Vec3.ZERO).consumesAction(),type+" offhand has priority");
            owner.interactOn(pet,OFF_HAND,Vec3.ZERO);
            owner.interactOn(pet,OFF_HAND,Vec3.ZERO);
            helper.assertTrue(pet.isAgeLocked()!=locked&&owner.getOffhandItem().getCount()==1&&!pet.isOrderedToSit(),
                    type+" one vanilla toggle through cooldown");
            if(pet instanceof SugarGlider glider) {
                helper.assertTrue(glider.isFood(new ItemStack(Items.DANDELION))&&!glider.isFood(owner.getOffhandItem()),
                        "ordinary blossoms remain food, golden dandelions control age");
            }
        }
        helper.succeed();
    }

    public static void penguins(GameTestHelper helper) {
        var level=helper.getLevel();
        for(var type:List.<EntityType<? extends Penguin>>of(PenguinContent.ADELIE_PENGUIN,PenguinContent.EMPEROR_PENGUIN)) {
            var parent=type.create(level,EntitySpawnReason.COMMAND);
            var chick=type.create(level,EntitySpawnReason.COMMAND);
            var data=new CompoundTag();
            data.putInt("Fed",Penguin.FED);
            parent.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
            chick.setBaby(true);
            chick.setAgeLocked(true);
            int age=chick.getAge();
            helper.assertTrue(!parent.feed(chick)&&chick.getAge()==age&&parent.carryingFood(),type+" locked chick");
            chick.setAgeLocked(false);
            helper.assertTrue(parent.feed(chick)&&chick.getAge()>age&&!parent.carryingFood(),type+" unlocked chick");
        }
        helper.succeed();
    }
}
