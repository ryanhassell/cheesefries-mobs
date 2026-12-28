package org.realisticworldgen.fabric.fauna;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ItemCombinerMenuSlotDefinition;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Personal input tray. Vanilla's combiner returns both inputs on close and never returns the preview. */
public final class NaturalistMenu extends ItemCombinerMenu {
    public static final MenuType<NaturalistMenu> TYPE=new MenuType<>(NaturalistMenu::new,FeatureFlags.VANILLA_SET);
    private boolean closed;

    private static boolean validLeaf(ItemStack item) {return !NaturalistTable.species(item).isEmpty();}

    public NaturalistMenu(int id,Inventory inventory) {this(id,inventory,ContainerLevelAccess.NULL);}

    NaturalistMenu(int id,Inventory inventory,ContainerLevelAccess access) {
        super(TYPE,id,inventory,access,ItemCombinerMenuSlotDefinition.create()
                .withSlot(0,24,26,NaturalistTable::isBook,Slot.Section.INPUT)
                .withSlot(1,69,26,NaturalistMenu::validLeaf,Slot.Section.SECOND_INPUT)
                .withResultSlot(2,136,26).build());
    }

    @Override protected boolean canMoveIntoInputSlots(ItemStack stack) {
        return NaturalistTable.isBook(stack)||validLeaf(stack);
    }

    @Override protected boolean isValidBlock(BlockState state) {return state.is(NaturalistTable.BLOCK);}

    @Override public boolean stillValid(Player user) {
        return !closed&&player==user&&user.isAlive()&&!user.isSpectator()
                &&access.evaluate((level,pos)->level==user.level()&&level.isLoaded(pos),true)&&super.stillValid(user);
    }

    private ItemStack preview() {
        return NaturalistTable.bind(inputSlots.getItem(0),inputSlots.getItem(1));
    }

    @Override public void createResult() {
        resultSlots.setItem(0,closed?ItemStack.EMPTY:preview());
    }

    @Override protected boolean mayPickup(Player user,boolean occupied) {
        return occupied&&stillValid(user)&&ItemStack.matches(resultSlots.getItem(0),preview());
    }

    @Override public ItemStack quickMoveStack(Player user,int slot) {
        if(slot<0||slot>=slots.size()||!stillValid(user)
                ||slot==getResultSlot()&&!getSlot(slot).mayPickup(user))return ItemStack.EMPTY;
        return super.quickMoveStack(user,slot);
    }

    @Override protected void onTake(Player user,ItemStack result) {
        // Shift-click can already have moved the complete result stack into the inventory.
        inputSlots.removeItem(0,1);
        inputSlots.removeItem(1,1);
        access.execute((level,pos)->level.playSound(null,pos,SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT,
                SoundSource.BLOCKS,.45F,1.1F));
    }

    @Override public void removed(Player user) {
        if(closed||user!=player)return;
        closed=true;
        resultSlots.clearContent();
        super.removed(user);
    }
}
