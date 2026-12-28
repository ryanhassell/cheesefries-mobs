package org.realisticworldgen.fabric.fauna;

import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class NaturalistTableGameTests {
    private static ItemStack book() {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.parse("realistic_worldgen:fauna_minecraftia")).orElseThrow());
    }

    private static NaturalistMenu place(GameTestHelper h,Player player) {
        var at=new BlockPos(3,3,3);
        h.setBlock(at,NaturalistTable.BLOCK);
        player.snapTo(Vec3.atBottomCenterOf(h.absolutePos(at.above())));
        return new NaturalistMenu(22,player.getInventory(),ContainerLevelAccess.create(h.getLevel(),h.absolutePos(at)));
    }

    @GameTest public void eachSpeciesBindsOncePreservingThePreviousBook(GameTestHelper h) {
        var original=book();
        original.set(DataComponents.CUSTOM_NAME,Component.literal("Cedar Hollow"));
        CustomData.update(DataComponents.CUSTOM_DATA,original,n->n.putInt("edition",5));
        var current=original;
        for(String id:WildlifeMorphs.forms().keySet()) {
            var page=NaturalistTable.page(id);
            h.assertTrue(id.equals(NaturalistTable.species(page))&&page.has(DataComponents.ITEM_NAME),"named "+id);
            var result=NaturalistTable.bind(current,page);
            h.assertTrue(id.equals(NaturalistTable.latest(result))&&!NaturalistTable.pages(current).contains(id),"only result gains "+id);
            h.assertTrue(NaturalistTable.bind(result,page).isEmpty(),"duplicate "+id);
            current=result;
        }
        h.assertTrue(NaturalistTable.pages(current).equals(WildlifeMorphs.forms().keySet()),"whole catalogue");
        h.assertTrue(NaturalistTable.pages(original).isEmpty()&&original.getHoverName().equals(current.getHoverName())
                &&current.get(DataComponents.CUSTOM_DATA).copyTag().getIntOr("edition",0)==5,"preserves custom components");
        h.assertTrue(NaturalistTable.page("missing_species").isEmpty()
                &&NaturalistTable.bind(original,new ItemStack(NaturalistTable.PAGE)).isEmpty()
                &&NaturalistTable.bind(new ItemStack(Items.BOOK),NaturalistTable.page("sable")).isEmpty(),"reject unknown inputs");
        h.succeed();
    }

    @GameTest public void shiftClickConsumesOneAndCloseReturnsTheSpare(GameTestHelper h) {
        var player=h.makeMockServerPlayerInLevel();
        var menu=place(h,player);
        var inventory=player.getInventory();
        var original=book();
        inventory.setItem(9,original.copy());
        inventory.setItem(10,NaturalistTable.page("barn_owl").copyWithCount(2));
        menu.clicked(3,0,ContainerInput.QUICK_MOVE,player);
        menu.clicked(4,0,ContainerInput.QUICK_MOVE,player);
        var preview=menu.getSlot(2).getItem().copy();
        h.assertTrue(NaturalistTable.pages(preview).equals(Set.of("barn_owl")),"result preview");
        menu.clicked(2,0,ContainerInput.QUICK_MOVE,player);
        menu.clicked(2,0,ContainerInput.QUICK_MOVE,player);
        h.assertTrue(inventory.findSlotMatchingItem(preview)>=0&&inventory.countItem(original.getItem())==1
                &&menu.getSlot(1).getItem().getCount()==1&&!menu.getSlot(0).hasItem()&&!menu.getSlot(2).hasItem(),"one payout");
        menu.removed(player);
        menu.removed(player);
        h.assertTrue(inventory.countItem(NaturalistTable.PAGE)==1&&!menu.stillValid(player),"spare returned once");
        h.succeed();
    }

    @GameTest public void pickupAndDuplicateRejectionLeaveNoPhantomBook(GameTestHelper h) {
        var player=h.makeMockServerPlayerInLevel();
        var menu=place(h,player);
        menu.getSlot(0).set(book());
        menu.getSlot(1).set(NaturalistTable.page("sable").copyWithCount(2));
        menu.clicked(2,0,ContainerInput.PICKUP,player);
        h.assertTrue(NaturalistTable.latest(menu.getCarried()).equals("sable"),"picked up");
        menu.clicked(0,0,ContainerInput.PICKUP,player);
        h.assertTrue(menu.getCarried().isEmpty()&&menu.getSlot(0).hasItem()&&!menu.getSlot(2).hasItem()
                &&menu.getSlot(1).getItem().getCount()==1,"duplicate leaves both inputs in place");
        h.setBlock(new BlockPos(3,3,3),Blocks.AIR);
        h.assertFalse(menu.stillValid(player),"broken table closes");
        menu.removed(player);
        h.assertTrue(player.getInventory().countItem(book().getItem())==1&&player.getInventory().countItem(NaturalistTable.PAGE)==1,
                "broken table returns both inputs");
        h.succeed();
    }

    @GameTest public void fullInventoryDoesNotSpendTheInputs(GameTestHelper h) {
        var player=h.makeMockServerPlayerInLevel();
        var menu=place(h,player);
        menu.getSlot(0).set(book());
        menu.getSlot(1).set(NaturalistTable.page("sable"));
        for(int i=0;i<36;i++)player.getInventory().setItem(i,new ItemStack(Items.STONE,64));
        menu.clicked(2,0,ContainerInput.QUICK_MOVE,player);
        h.assertTrue(menu.getSlot(0).hasItem()&&menu.getSlot(1).hasItem()&&menu.getSlot(2).hasItem(),"full inventory");
        player.getInventory().clearContent();
        menu.removed(player);
        h.assertTrue(player.getInventory().findSlotMatchingItem(book())>=0
                &&player.getInventory().countItem(book().getItem())==1&&player.getInventory().countItem(NaturalistTable.PAGE)==1,
                "unclaimed preview never paid out");
        h.succeed();
    }
}
