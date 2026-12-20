package org.realisticworldgen.fabric.mob;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.realisticworldgen.fabric.BrownBearContent;

public final class ShallowsCatchChecks {
    private ShallowsCatchChecks() {}

    public static void interrupted(GameTestHelper helper) {
        var bear=BrownBearContent.BROWN_BEAR.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        var goal=new FishTheShallowsGoal(bear,bear,1,()->true,fish->{});
        for(var fish:new net.minecraft.world.item.Item[]{Items.COD,Items.SALMON}) {
            var equipped=new ItemStack(fish,7);
            bear.setItemSlot(EquipmentSlot.MAINHAND,equipped);
            goal.showCatch(fish);
            goal.stop();
            helper.assertTrue(bear.getMainHandItem()==equipped&&equipped.getCount()==7,"prior equipment stays");

            bear.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
            goal.showCatch(fish);
            helper.assertTrue(bear.getMainHandItem().is(fish),"catch displayed");
            bear.setItemSlot(EquipmentSlot.MAINHAND,equipped);
            goal.stop();
            helper.assertTrue(bear.getMainHandItem()==equipped&&equipped.getCount()==7,"matching replacement stays");

            bear.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
            goal.showCatch(fish);
            bear.getMainHandItem().grow(3);
            goal.stop();
            goal.stop();
            helper.assertTrue(bear.getMainHandItem().is(fish)&&bear.getMainHandItem().getCount()==3,"remove just the catch");
            bear.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
            goal.showCatch(fish);
            goal.stop();
            helper.assertTrue(bear.getMainHandItem().isEmpty(),"ordinary display cleared");
        }
        bear.discard();
        helper.succeed();
    }
}
