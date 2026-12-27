package org.realisticworldgen.fabric.fauna;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.SiteLedger;

/** Real Survival inventory with controlled ore and deterministic natural claims. */
public class WoodratMiddenGameTests {
    @GameTest
    public void mineralFindsMergeOnceWithoutSurveyCredit(GameTestHelper h) {
        var level=h.getLevel();
        var server=level.getServer();
        var profile=new GameProfile(UUID.randomUUID(),"DenVisitor");
        var login=CommonListenerCookie.createInitial(profile,false);
        var views=new ArrayList<Component>();
        var lines=new ArrayList<Component>();
        var player=new ServerPlayer(server,level,profile,login.clientInformation()) {
            @Override public void sendOverlayMessage(Component message) {
                if(message.getContents() instanceof TranslatableContents t
                        &&t.getKey().equals("message.realistic_worldgen.cave_woodrat.find"))lines.add(message);
                views.add(message);
                super.sendOverlayMessage(message);
            }
        };
        var connection=new Connection(PacketFlow.SERVERBOUND);
        var channel=new EmbeddedChannel(connection);
        try {
            server.getPlayerList().placeNewPlayer(connection,player,login);
            try {
                player.setGameMode(GameType.SURVIVAL);
                var floor=h.absolutePos(new BlockPos(2,2,2));
                level.setBlockAndUpdate(floor,Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(floor.above(),Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(floor.above(2),Blocks.AIR.defaultBlockState());
                player.snapTo(Vec3.atBottomCenterOf(floor.above()),0,90);
                player.setShiftKeyDown(true);
                player.getInventory().clearContent();
                h.assertTrue(player.gameMode()==GameType.SURVIVAL&&player.mayBuild()&&player.level()==level,"Survival");
                imitation(h,player,floor);
                h.assertTrue(lines.isEmpty(),"imitated pile gave a cue");
                int xp=player.totalExperience;
                trial(h,player,lines,floor,Blocks.COPPER_ORE,Items.COPPER_NUGGET);
                trial(h,player,lines,floor,Blocks.DEEPSLATE_IRON_ORE,Items.IRON_NUGGET);
                trial(h,player,lines,floor,Blocks.GOLD_ORE,Items.GOLD_NUGGET);
                trial(h,player,lines,floor,Blocks.AMETHYST_CLUSTER,Items.AMETHYST_SHARD);
                lens(h,player,views,floor);
                h.assertTrue(xp==player.totalExperience,"unearned experience");
            } finally {server.getPlayerList().remove(player);}
        } finally {channel.finishAndReleaseAll();}
        h.succeed();
    }

    static void lens(GameTestHelper h,ServerPlayer player,List<Component> views,BlockPos floor) {
        var level=player.level();
        views.clear();
        var rat=CaveWoodratContent.CAVE_WOODRAT.create(level,EntitySpawnReason.COMMAND);
        rat.snapTo(Vec3.atBottomCenterOf(floor.above()));
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.SPYGLASS));
        rat.carry(new ItemStack(Items.GOLD_NUGGET));
        h.assertTrue(rat.mobInteract(player,InteractionHand.MAIN_HAND)==InteractionResult.PASS&&views.isEmpty(),"plain spyglass");
        if(!FabricLoader.getInstance().isModLoaded("cheesefries_worldgen"))return;
        var lens=net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.parse("realistic_worldgen:hand_lens"));
        h.assertTrue(lens!=null&&lens!=Items.AIR,"registered hand lens");
        var glass=new ItemStack(lens);
        player.setItemInHand(InteractionHand.MAIN_HAND,glass);
        var feet=Vec3.atBottomCenterOf(floor.above());
        player.setShiftKeyDown(false);
        rat.snapTo(feet.add(0,0,2));
        h.assertTrue(level.addFreshEntity(rat),"pickable rat");
        try {
            var pitch=(float)Math.toDegrees(Math.atan2(player.getEyeY()-rat.getBoundingBox().getCenter().y,2));
            player.snapTo(feet,180,pitch);
            player.setYHeadRot(180);
            h.assertTrue(rat.mobInteract(player,InteractionHand.MAIN_HAND)==InteractionResult.PASS&&views.isEmpty(),"off aim");
            player.snapTo(feet,0,pitch);
            player.setYHeadRot(0);
            for(var item:List.of(Items.GOLD_NUGGET,Items.IRON_NUGGET,Items.AMETHYST_SHARD)) {
                rat.carry(new ItemStack(item));
                var held=rat.carried();
                h.assertTrue(rat.mobInteract(player,InteractionHand.OFF_HAND)==InteractionResult.PASS&&views.isEmpty(),"offhand");
                h.assertTrue(rat.mobInteract(player,InteractionHand.MAIN_HAND)==InteractionResult.SUCCESS&&views.isEmpty(),
                        "a visible trinket gives no text");
                h.assertTrue(ItemStack.matches(player.getMainHandItem(),glass)&&rat.carried()==held&&held.getCount()==1
                        &&player.getInventory().countItem(item)==0,"no exchange");
            }
        } finally {rat.discard();}
        noDiscovery(h,player);
    }

    static void imitation(GameTestHelper h,ServerPlayer player,BlockPos floor) {
        var level=player.level();
        var pos=Vec3.atBottomCenterOf(floor.above());
        var stick=new ItemEntity(level,pos.x,pos.y,pos.z,new ItemStack(Items.STICK));
        var bone=new ItemEntity(level,pos.x,pos.y,pos.z,new ItemStack(Items.BONE));
        try {
            h.assertTrue(level.addFreshEntity(stick)&&level.addFreshEntity(bone),"visible player pile");
            var hit=(BlockHitResult)player.pick(player.blockInteractionRange(),1,false);
            h.assertTrue(WoodratMidden.clear(level,floor)&&hit.getBlockPos().equals(floor)
                    &&WoodratMidden.aimed(hit),"unobstructed empty-hand click");
            h.assertTrue(WoodratMidden.use(player,level,InteractionHand.MAIN_HAND,hit)==InteractionResult.PASS
                    &&player.getInventory().isEmpty()&&stick.isAlive()&&bone.isAlive(),"no den from stick and bone drops");
        } finally {stick.discard();bone.discard();}
    }

    static void trial(GameTestHelper h,ServerPlayer player,List<Component> lines,BlockPos floor,Block block,Item item) {
        var level=player.level();
        var source=floor.east();
        level.setBlockAndUpdate(source.below(),Blocks.STONE.defaultBlockState());
        var state=block.defaultBlockState();
        if(block==Blocks.AMETHYST_CLUSTER)state=state.setValue(BlockStateProperties.FACING,Direction.UP);
        level.setBlockAndUpdate(source,state);
        // A deterministic three-item roll with a mineral at distance one.
        long seed=0x9E3779B97F4A7C15L^floor.asLong();
        var loot=WoodratMidden.finds(level,floor,seed);
        h.assertTrue(loot.size()==3&&loot.getFirst()==item,"controlled source "+block);
        var book=new SiteLedger();
        var den=new WoodratMidden();
        den.spawned(EntitySpawnReason.NATURAL);
        den.update(floor,true);
        lines.clear();
        var inv=player.getInventory();
        inv.clearContent();
        inv.setSelectedSlot(0);
        for(int slot=1;slot<36;slot++)inv.setItem(slot,new ItemStack(Items.COBBLESTONE,64));
        inv.setItem(1,new ItemStack(item,63));
        inv.setItem(2,new ItemStack(Items.BONE,3));
        inv.setItem(3,new ItemStack(item==Items.IRON_NUGGET?Items.GOLD_NUGGET:Items.IRON_NUGGET,5));
        var unrelated=inv.getItem(3).copy();
        h.assertTrue(!den.rummage(player,floor,book,10,seed)&&lines.isEmpty()&&inv.countItem(item)==63
                &&book.usedOnDay("woodrat_midden",0)==0,"one free slot must not spend a three-item pile");
        inv.setItem(34,ItemStack.EMPTY);
        inv.setItem(35,ItemStack.EMPTY);
        int before=inv.getNonEquipmentItems().stream().mapToInt(ItemStack::getCount).sum();
        h.assertTrue(den.rummage(player,floor,book,11,seed),"retry with enough space");
        h.assertTrue(!den.rummage(player,floor,book,12,seed)&&!den.rummage(player,floor,new SiteLedger(),13,seed),
                "same den cannot be searched twice");
        h.assertTrue(inv.getItem(1).getCount()==64&&inv.countItem(item)==64&&ItemStack.matches(inv.getItem(3),unrelated)
                &&inv.getNonEquipmentItems().stream().mapToInt(ItemStack::getCount).sum()==before+3,"mixed inventory");
        h.assertTrue(lines.equals(List.of(WoodratMidden.hint(item)))&&book.usedOnDay("woodrat_midden",0)==1
                &&level.getBlockState(source)==state,"one matching clue, no extraction");
        player.inventoryMenu.broadcastChanges();
        noDiscovery(h,player);
    }

    // Wildlife has no prospecting history. Keep the test free of a Worldgen class dependency.
    static void noDiscovery(GameTestHelper h,ServerPlayer player) {
        if(!FabricLoader.getInstance().isModLoaded("cheesefries_worldgen"))return;
        try {
            var method=Class.forName("org.realisticworldgen.fabric.MineralDiscoveries")
                    .getDeclaredMethod("history",ServerPlayer.class);
            method.setAccessible(true);
            var log=method.invoke(null,player);
            h.assertTrue(((List<?>)log.getClass().getMethod("sites").invoke(log)).isEmpty(),"unearned mineral site");
        } catch(ReflectiveOperationException ex) {throw new AssertionError(ex);}
        for(String id:List.of("float","survey_copper","survey_iron","survey_gold")) {
            var entry=player.level().getServer().getAdvancements().get(Identifier.parse("realistic_worldgen:prospecting/"+id));
            h.assertTrue(entry!=null&&!player.getAdvancements().getOrStartProgress(entry).isDone(),"unexpected "+id);
        }
    }
}
