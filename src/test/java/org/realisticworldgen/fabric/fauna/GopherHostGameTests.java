package org.realisticworldgen.fabric.fauna;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/** Watch the two puffs at one live opening through a Survival player's connection. */
public class GopherHostGameTests {
    @GameTest(skyAccess=true)
    public void firstRockOnArrivalAndOreOnlyAtThePlug(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,24,3));
        for(int i=-1;i<=9;i++)h.assertTrue(level.getBlockState(at.below(i)).isAir(),"empty column");
        var rules=level.getGameRules();
        boolean prior=rules.get(GameRules.MOB_GRIEFING);
        var server=level.getServer();
        var players=server.getPlayerList();
        var profile=new GameProfile(UUID.randomUUID(),"SpoilWitness");
        var cookie=CommonListenerCookie.createInitial(profile,false);
        var player=new ServerPlayer(server,level,profile,cookie.clientInformation());
        var connection=new Connection(PacketFlow.SERVERBOUND);
        var channel=new EmbeddedChannel(connection);
        try {
            players.placeNewPlayer(connection,player,cookie);
            player.setGameMode(GameType.SURVIVAL);
            player.snapTo(Vec3.atBottomCenterOf(at.south(6)),180,0);
            h.assertTrue(player.gameMode()==GameType.SURVIVAL&&level.players().contains(player)
                    &&player.distanceToSqr(Vec3.atBottomCenterOf(at))==36,"Survival observer outside fright range");
            rules.set(GameRules.MOB_GRIEFING,true,server);
            for(int i=1;i<=9;i++)level.setBlock(at.below(i),Blocks.DIRT.defaultBlockState(),18);
            level.setBlock(at.below(4),Blocks.CALCITE.defaultBlockState(),18);
            visit(h,channel,at,Blocks.CALCITE,null,"shallow control");
            level.setBlock(at.below(4),Blocks.DIRT.defaultBlockState(),18);
            level.setBlock(at.below(9),Blocks.GRANITE.defaultBlockState(),18);
            visit(h,channel,at,null,null,"ninth layer");
            level.setBlock(at.below(8),Blocks.RED_SANDSTONE.defaultBlockState(),18);
            visit(h,channel,at,Blocks.RED_SANDSTONE,null,"eighth layer");
            level.setBlock(at.below(5),Blocks.GLASS.defaultBlockState(),18);
            visit(h,channel,at,null,null,"blocked column");
            level.setBlock(at.below(5),Blocks.DIRT.defaultBlockState(),18);
            rules.set(GameRules.MOB_GRIEFING,false,server);
            visit(h,channel,at,null,null,"deep clues disabled");
            rules.set(GameRules.MOB_GRIEFING,true,server);
            var blocks=BuiltInRegistries.BLOCK;
            var host=blocks.getOptional(Identifier.parse("realistic_worldgen:greisen")).orElse(Blocks.GRANITE);
            var ore=blocks.getOptional(Identifier.parse("realistic_worldgen:greisen_tin_ore")).orElse(Blocks.COAL_ORE);
            level.setBlock(at.below(6),host.defaultBlockState(),18);
            level.setBlock(at.below(8),ore.defaultBlockState(),18);
            visit(h,channel,at,host,Blocks.COAL_BLOCK,"host then dark chips");
            h.assertTrue(level.getBlockState(at.below(6)).is(host)&&level.getBlockState(at.below(8)).is(ore)
                    &&level.getBlockState(at.below()).is(Blocks.DIRT)&&level.isEmptyBlock(at),"no excavation");
        } finally {
            rules.set(GameRules.MOB_GRIEFING,prior,server);
            for(int i=1;i<=9;i++)level.setBlock(at.below(i),Blocks.AIR.defaultBlockState(),18);
            try {if(players.getPlayer(player.getUUID())==player)players.remove(player);}
            finally {channel.finishAndReleaseAll();}
        }
        h.succeed();
    }

    private record Dust(Block block,int count) {}

    private static List<Dust> dust(EmbeddedChannel channel,BlockPos at) {
        channel.runPendingTasks();
        channel.flushOutbound();
        return channel.outboundMessages().stream()
                .filter(o->o instanceof ClientboundLevelParticlesPacket)
                .map(o->(ClientboundLevelParticlesPacket)o)
                .filter(p->BlockPos.containing(p.x(),p.y(),p.z()).equals(at)
                        &&p.particle() instanceof BlockParticleOption&&!p.overrideLimiter()&&!p.alwaysShow())
                .map(p->new Dust(((BlockParticleOption)p.particle()).getState().getBlock(),p.count())).toList();
    }

    private static void visit(GameTestHelper h,EmbeddedChannel channel,BlockPos at,Block rock,Block chips,String test) {
        var level=h.getLevel();
        var gopher=GopherContent.POCKET_GOPHER.create(level,EntitySpawnReason.EVENT);
        gopher.snapTo(Vec3.atBottomCenterOf(at),0,0);
        try {
            h.assertTrue(GopherContent.digSite(level,at)&&level.addFreshEntity(gopher),"admitted visit");
            int before=dust(channel,at).size();
            gopher.visitTick(false);
            var open=dust(channel,at);
            var expected=rock==null?List.of(new Dust(Blocks.DIRT,6)):List.of(new Dust(Blocks.DIRT,3),new Dust(rock,3));
            h.assertTrue(open.subList(before,open.size()).equals(expected),test+" opening "+open.subList(before,open.size()));
            while(gopher.age()<PocketGopher.PRESS-1)gopher.visitTick(false);
            h.assertTrue(dust(channel,at).equals(open),"no extra puff");
            gopher.visitTick(false);
            var close=dust(channel,at);
            var end=chips==null?List.of(new Dust(Blocks.DIRT,6)):List.of(new Dust(Blocks.DIRT,2),new Dust(chips,4));
            h.assertTrue(close.subList(open.size(),close.size()).equals(end),test+" plug "+close.subList(open.size(),close.size()));
            while(gopher.visitTick(false)) {}
            h.assertTrue(dust(channel,at).equals(close),"no duplicate on retreat");
        } finally {gopher.discard();}
    }
}
