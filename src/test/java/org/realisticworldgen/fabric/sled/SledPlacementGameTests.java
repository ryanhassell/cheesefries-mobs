package org.realisticworldgen.fabric.sled;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.WorldgenContent;

public class SledPlacementGameTests {
    @GameTest public void placeOverVanillaDusting(GameTestHelper h) {
        placement(h,Blocks.SNOW,false);
    }
    @GameTest public void placeOverWeatherDusting(GameTestHelper h) {
        placement(h,WorldgenContent.SURFACE_SNOW,true);
    }

    @SuppressWarnings("removal")
    private void placement(GameTestHelper h,Block cover,boolean deer) {
        for(int x=1;x<7;x++) for(int z=1;z<7;z++) h.setBlock(x,1,z,Blocks.SNOW_BLOCK);
        var at=new BlockPos(3,2,3);
        var pos=h.absolutePos(at);
        h.setBlock(at,cover);
        var item=deer?SledContent.REINDEER_SLEIGH_ITEM:SledContent.DOG_SLED_ITEM;
        var type=deer?SledContent.REINDEER_SLEIGH:SledContent.DOG_SLED;
        var level=h.getLevel();
        var player=h.makeMockServerPlayerInLevel();
        try {
            player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
            player.setGameMode(GameType.SURVIVAL);
            player.snapTo(Vec3.atBottomCenterOf(pos.east(2)),90,0);
            var hand=InteractionHand.MAIN_HAND;
            var hit=new BlockHitResult(Vec3.atBottomCenterOf(pos).add(0,.125,0),Direction.UP,pos,false);
            player.setItemInHand(hand,new ItemStack(item));
            player.getItemInHand(hand).useOn(new UseOnContext(player,hand,hit));
            h.assertTrue(h.getEntities(type).size()==1&&player.getItemInHand(hand).isEmpty(),
                    "one item should place one vehicle on "+cover);
            var sled=h.findOneEntity(type);
            h.assertTrue(h.getBlockState(at).is(cover)&&sled.getY()==pos.getY()&&sled.getYRot()==90,
                    "keep dusting, place runners on solid snow facing west");
            h.assertTrue(sled.getPickResult().is(item),"pick block must return the right vehicle");
            player.setItemInHand(hand,new ItemStack(item));
            player.getItemInHand(hand).useOn(new UseOnContext(player,hand,hit));
            h.assertTrue(h.getEntities(type).size()==1&&player.getItemInHand(hand).getCount()==1,
                    "overlapping placement must leave inventory intact");
            sled.hurtServer(level,level.damageSources().playerAttack(player),10);
            var drops=h.getEntities(EntityTypes.ITEM);
            h.assertTrue(!sled.isAlive()&&drops.size()==1&&drops.getFirst().getItem().is(item)
                    &&drops.getFirst().getItem().getCount()==1,"one drop from a broken sled");
            h.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }
}
