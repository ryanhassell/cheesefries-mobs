package org.realisticworldgen.fabric.mob;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.HerdContent;
import org.realisticworldgen.fabric.fauna.RedDeerContent;
import org.realisticworldgen.fabric.fauna.VicunaContent;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

public class HeldSaltGameTests {
    private static HeldSaltGoal goal(Animal animal) {
        return animal.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                .filter(HeldSaltGoal.class::isInstance).map(HeldSaltGoal.class::cast).findFirst().orElse(null);
    }

    @GameTest public void sameSideArrivalsReserveSeparateLoadedCells(GameTestHelper h) {
        var claims=new Spots.Claims();
        var centre=new BlockPos(15,64,15);
        var from=centre.west(9);
        Function<Set<BlockPos>,BlockPos> nearest=sites->sites.stream()
                .min(Comparator.comparingDouble(from::distSqr)).orElseThrow();
        var cells=new HashSet<BlockPos>();
        for(int i=0;i<8;i++) {
            var id=new UUID(1,i);
            var at=HeldSaltGoal.reserve(claims,id,centre,10,p->true,nearest);
            h.assertTrue(at!=null&&cells.add(at)&&at.distSqr(centre)>=8,"distinct standoff "+i);
            h.assertTrue(at.equals(HeldSaltGoal.reserve(claims,id,centre,20,p->true,nearest)),"stable claim");
        }
        var last=new UUID(2,0);
        h.assertTrue(HeldSaltGoal.reserve(claims,last,centre,20,p->true,nearest)==null,"full ring");
        claims.releaseAll(new UUID(1,0));
        h.assertTrue(HeldSaltGoal.reserve(claims,last,centre,21,p->false,nearest)==null,"unloaded");
        h.assertTrue(centre.west(3).equals(HeldSaltGoal.reserve(claims,last,centre,21,p->true,nearest)),"slot reused");
        for(int dy:new int[]{-1,1}) {
            var slope=centre.offset(-2,dy,2);
            var at=HeldSaltGoal.reserve(new Spots.Claims(),last,centre,22,slope::equals,nearest);
            h.assertTrue(slope.equals(at),"skip blocked nearest and stand one step up or down");
        }
        h.succeed();
    }

    @GameTest public void onlyTheCalmHolderCanLeadAdults(GameTestHelper h) {
        var level=h.getLevel();
        var deer=RedDeerContent.RED_DEER.create(level,EntitySpawnReason.COMMAND);
        var vicuna=VicunaContent.VICUNA.create(level,EntitySpawnReason.COMMAND);
        var reindeer=HerdContent.REINDEER.create(level,EntitySpawnReason.COMMAND);
        var salt=BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("realistic_worldgen","salt"));
        boolean present=salt!=null&&salt!=Items.AIR;
        boolean paired=net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("cheesefries_worldgen");
        h.assertTrue(!paired||present,"paired Worldgen must register the salt item");
        var start=new BlockPos(1,3,3);
        for(int i=0;i<=5;i++) h.setBlock(start.east(i).below(),Blocks.GRASS_BLOCK);
        for(Animal adult:List.of(deer,vicuna,reindeer)) {
            adult.snapTo(Vec3.atBottomCenterOf(h.absolutePos(start)));
            adult.setOnGround(true);
            h.assertTrue((goal(adult)!=null)==present,"goal follows registry availability");
        }
        // In-level GameTest mocks always report Creative. Use two independent Survival connections.
        try(var left=new Visitor(h,"SaltLeft");var right=new Visitor(h,"SaltRight")) {
            var first=left.player;
            var second=right.player;
            h.assertTrue(first.gameMode()==GameType.SURVIVAL&&second.gameMode()==GameType.SURVIVAL,
                    "both handlers are in Survival");
            first.snapTo(Vec3.atBottomCenterOf(h.absolutePos(start.east(5))));
            first.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.SUGAR));
            h.assertTrue(deer.mind().threatening(deer,first)&&vicuna.mind().threatening(vicuna,first)
                    &&!HeldSaltGoal.offered(reindeer,first),"ordinary Survival threat");
            if(!present) {
                first.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
                h.assertFalse(HeldSaltGoal.offered(deer,first),"empty hands are never salt");
                h.succeed();
                return;
            }
            second.snapTo(Vec3.atBottomCenterOf(h.absolutePos(start.offset(5,0,3))));
            var stack=new ItemStack(salt,3);
            h.assertTrue(!deer.isFood(stack)&&!vicuna.isFood(stack)&&!reindeer.isFood(stack),"salt is not breeding food");
            first.setItemInHand(InteractionHand.OFF_HAND,stack);
            h.assertTrue(!deer.mind().threatening(deer,first)&&!vicuna.mind().threatening(vicuna,first)
                    &&deer.mind().threatening(deer,second),"only the handler is exempt");
            second.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(salt));
            var walk=goal(deer);
            h.assertTrue(walk.canUse(),"offhand offer");
            // The nearest west slot is loaded but unsafe. Leave a dry way around it to the diagonal.
            for(int x=0;x<=3;x++) for(int z=1;z<=2;z++)
                h.setBlock(start.offset(x,-1,z),Blocks.GRASS_BLOCK);
            var pit=start.east(2);
            h.setBlock(pit,Blocks.LAVA);
            try {
                walk.start();
                walk.tick();
                h.assertTrue(walk.canContinueToUse()&&!deer.getNavigation().isDone(),"approach starts");
                var route=deer.getNavigation().getPath();
                h.assertTrue(route!=null&&route.canReach()&&h.absolutePos(start.offset(3,0,2)).equals(route.getTarget()),
                        "skip loaded lava and reach the dry diagonal");
            } finally {h.setBlock(pit,Blocks.AIR);}
            second.snapTo(Vec3.atBottomCenterOf(h.absolutePos(start.south(2))));
            h.assertTrue(walk.canContinueToUse(),"a closer handler does not interrupt");
            first.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            walk.tick();
            h.assertTrue(!walk.canContinueToUse()&&deer.getNavigation().isDone(),"switch releases the original path");
            h.assertTrue(stack.getCount()==3&&!deer.isInLove(),"no feeding");
            first.setItemInHand(InteractionHand.OFF_HAND,stack);
            var snow=goal(reindeer);
            h.assertTrue(snow.canUse(),"main hand");
            snow.start();
            second.setSprinting(true);
            h.assertTrue(!snow.canContinueToUse()&&vicuna.mind().threatening(vicuna,second),"sprinting");
            snow.stop();
            second.setSprinting(false);
            second.setShiftKeyDown(true);
            second.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.SHEARS));
            h.assertTrue(vicuna.mind().threatening(vicuna,second),"preserve the shearing cue");
            deer.mind().faces.grudge(second.getUUID(),level.getGameTime()+200);
            h.assertTrue(deer.mind().threatening(deer,second),"an attacker cannot buy trust");
            second.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            second.setShiftKeyDown(false);
            var young=RedDeerContent.RED_DEER.create(level,EntitySpawnReason.COMMAND);
            young.snapTo(deer.position());
            young.setBaby(true);
            h.assertFalse(goal(young).canUse(),"calf stays with its mother");
            var alarmed=HerdContent.REINDEER.create(level,EntitySpawnReason.COMMAND);
            alarmed.snapTo(deer.position());
            alarmed.setAlarm(true);
            h.assertFalse(goal(alarmed).canUse(),"alarm takes priority");
        }
        h.succeed();
    }

    private static final class Visitor implements AutoCloseable {
        final net.minecraft.server.level.ServerPlayer player;
        final io.netty.channel.embedded.EmbeddedChannel channel;
        final net.minecraft.server.MinecraftServer server;
        Visitor(GameTestHelper h,String name) {
            server=h.getLevel().getServer();
            var profile=new com.mojang.authlib.GameProfile(UUID.randomUUID(),name);
            var login=net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false);
            player=new net.minecraft.server.level.ServerPlayer(server,h.getLevel(),profile,login.clientInformation());
            var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            channel=new io.netty.channel.embedded.EmbeddedChannel(connection);
            try {
                server.getPlayerList().placeNewPlayer(connection,player,login);
                player.setGameMode(GameType.SURVIVAL);
            } catch(RuntimeException|Error ex) {
                close();
                throw ex;
            }
        }
        @Override public void close() {
            try {
                if(server.getPlayerList().getPlayer(player.getUUID())==player) server.getPlayerList().remove(player);
            } finally {channel.finishAndReleaseAll();}
        }
    }
}
