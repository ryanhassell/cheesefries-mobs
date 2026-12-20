package org.realisticworldgen.fabric.mob;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class OtterMealTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void aLostOrReplacedCatchCannotFeedOrClearTheNewSlot() {
        // Direct holders let us test real stacks before a world's data packs bind item components.
        var original=new ItemStack(Holder.direct(Items.SALMON));
        var renamed=original.copy();
        renamed.set(DataComponents.CUSTOM_NAME,Component.literal("Pond salmon"));
        for(var hand:new ItemStack[]{ItemStack.EMPTY,new ItemStack(Holder.direct(Items.COD)),new ItemStack(Holder.direct(Items.STICK)),renamed}) {
            assertFalse(ChaseFishGoal.sameMeal(hand,original));
            assertFalse(ChaseFishGoal.swallow(hand,original,remaining->fail("replacement cleared")));
        }
    }

    @Test void aResumedMealConsumesOneServingAndPreservesComponents() {
        var catchStack=new ItemStack(Holder.direct(Items.COD),3);
        catchStack.set(DataComponents.CUSTOM_NAME,Component.literal("Catch"));
        var serving=catchStack.copyWithCount(1);
        var slot=new AtomicReference<>(catchStack);
        assertTrue(ChaseFishGoal.swallow(slot.get(),serving,slot::set));
        assertEquals(2,slot.get().getCount());
        assertTrue(ItemStack.isSameItemSameComponents(catchStack,slot.get()));
        assertEquals(1,serving.getCount());
    }

    @Test void aSingleCatchOnlyFeedsOnce() {
        var slot=new AtomicReference<>(new ItemStack(Holder.direct(Items.SALMON)));
        var serving=slot.get().copy();
        assertTrue(ChaseFishGoal.swallow(slot.get(),serving,slot::set));
        assertTrue(slot.get().isEmpty());
        assertFalse(ChaseFishGoal.swallow(slot.get(),serving,slot::set));
    }
}
