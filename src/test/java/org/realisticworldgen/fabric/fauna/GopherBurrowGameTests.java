package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import org.realisticworldgen.fabric.DuckContent;
import org.realisticworldgen.fabric.mob.GroundForage;
import org.realisticworldgen.fabric.mob.StrikeGoal;

public class GopherBurrowGameTests {
    @GameTest
    public void gopherChipsUseAvailableMinerals(GameTestHelper h) {
        h.assertTrue(GopherChips.of(Blocks.DEEPSLATE_COPPER_ORE.defaultBlockState())==GopherChips.GREEN,"copper in either pack");
        var tin=BuiltInRegistries.BLOCK.getOptional(Identifier.parse("realistic_worldgen:greisen_tin_ore"));
        if(tin.isPresent()) {
            var minerals=java.util.Map.of("greisen_tin_ore",GopherChips.DARK,"serpentinite_jade_ore",GopherChips.GREEN,
                    "calcite_silver_ore",GopherChips.BRIGHT,"skarn_zinc_ore",GopherChips.RUST);
            minerals.forEach((name,colour)->{
                var block=BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("realistic_worldgen",name)).orElseThrow();
                h.assertTrue(GopherChips.of(block.defaultBlockState())==colour,"wrong spoil for "+name);
            });
            h.assertTrue(GopherChips.DARK.clue().getString().contains("tin"),"black chips must not promise only coal");
        } else {
            h.assertFalse(GopherChips.DARK.clue().getString().contains("tin"),"no tin promise in Wildlife alone");
        }
        h.succeed();
    }

    @GameTest
    public void onlyExposedGophersCanBeTaken(GameTestHelper helper) {
        var level=helper.getLevel();
        var cell=helper.absolutePos(new BlockPos(1,2,1));
        var floor=cell.below();
        level.setBlockAndUpdate(floor,Blocks.DIRT.defaultBlockState());
        for(int x=-1;x<=2;x++) level.setBlockAndUpdate(cell.offset(x,0,0),Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(cell.above(),Blocks.AIR.defaultBlockState());
        var badger=BadgerContent.BADGER.create(level,EntitySpawnReason.NATURAL);
        var owl=FaunaTwoContent.BURROWING_OWL.create(level,EntitySpawnReason.NATURAL);
        var duck=DuckContent.DUCK.create(level,EntitySpawnReason.NATURAL);
        badger.snapTo(cell.getX()-.5,cell.getY(),cell.getZ()+.5,0,0);
        owl.snapTo(cell.getX()+2.5,cell.getY(),cell.getZ()+.5,0,0);
        duck.snapTo(badger.getX(),badger.getY(),badger.getZ(),0,0);
        for(boolean interrupt:new boolean[]{true,false}) {
            var gopher=GopherContent.POCKET_GOPHER.create(level,EntitySpawnReason.EVENT);
            gopher.snapTo(cell.getX()+.5,cell.getY(),cell.getZ()+.5,0,0);
            helper.assertTrue(level.addFreshEntity(gopher),"live visit");
            while(gopher.age()<PocketGopher.RISE_TICKS-1) gopher.visitTick(false);
            helper.assertTrue(!StrikeGoal.accepts(badger,gopher)&&!owl.preyOk(gopher),"still emerging");
            gopher.visitTick(false);
            helper.assertTrue(GroundForage.onLand(level,badger).contains(gopher)
                    &&StrikeGoal.accepts(badger,gopher)&&owl.preyOk(gopher),"both hunters see the raised head");
            helper.assertTrue(!gopher.takeableBy(duck)&&gopher.worth()==.20F,"diet and meal value");
            gopher.setCustomName(Component.literal("Pip"));
            helper.assertTrue(!StrikeGoal.accepts(badger,gopher)&&!owl.preyOk(gopher),"kept animal");
            gopher.setCustomName(null);
            level.setBlockAndUpdate(cell.east(),Blocks.STONE.defaultBlockState());
            helper.assertTrue(!owl.preyOk(gopher)&&StrikeGoal.accepts(badger,gopher),"blocked side");
            level.setBlockAndUpdate(cell.east(),Blocks.AIR.defaultBlockState());

            var forage=new GroundForage<PocketGopher>(Badger.SNUFFLES);
            forage.begin(gopher);
            int last=Badger.SNUFFLES*GroundForage.PECK_TICKS;
            for(int tick=1;tick<=last;tick++) {
                if(interrupt&&tick==last) gopher.frighten();
                var act=forage.tick(tick,badger.distanceToSqr(gopher),false,()->StrikeGoal.accepts(badger,gopher));
                var expected=tick<last?GroundForage.Act.PECK:interrupt?GroundForage.Act.ABORT:GroundForage.Act.TAKE;
                helper.assertTrue(act==expected,"last snuffle must still check the visit");
                if(tick<last) gopher.visitTick(false);
            }
            if(interrupt) {
                helper.assertTrue(gopher.surface()==1&&!owl.preyOk(gopher)&&forage.taken()==0,"escape before pose changes");
                gopher.discard();
            } else {
                gopher.taken(badger);
                helper.assertTrue(gopher.isRemoved()&&!owl.preyOk(gopher)&&forage.taken()==1,"one meal only");
            }
            helper.assertTrue(level.getBlockState(floor).is(Blocks.DIRT)&&level.isEmptyBlock(cell),"opening intact");
        }
        helper.succeed();
    }

    @GameTest
    public void playerStepsInBeforeTheGophersNextTick(GameTestHelper helper) {
        var level=helper.getLevel();
        var cell=helper.absolutePos(new BlockPos(2,2,1));
        level.setBlockAndUpdate(cell.below(),Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(cell,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(cell.above(),Blocks.AIR.defaultBlockState());
        var gopher=GopherContent.POCKET_GOPHER.create(level,EntitySpawnReason.EVENT);
        gopher.snapTo(cell.getX()+.5,cell.getY(),cell.getZ()+.5,0,0);
        helper.assertTrue(level.addFreshEntity(gopher),"live visit");
        while(gopher.age()<65) gopher.visitTick(false);
        var landing=gopher.position();
        var owl=FaunaTwoContent.BURROWING_OWL.create(level,EntitySpawnReason.NATURAL);
        owl.snapTo(landing.add(0,.5,0));
        // The GameTest helper's in-level player always reports Creative, even after a mode change.
        var server=level.getServer();
        var profile=new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"GopherVisitor");
        var login=net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false);
        var player=new net.minecraft.server.level.ServerPlayer(server,level,profile,login.clientInformation());
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel=new io.netty.channel.embedded.EmbeddedChannel(connection);
        try {
            server.getPlayerList().placeNewPlayer(connection,player,login);
            try {
                player.setGameMode(GameType.SURVIVAL);
                helper.assertTrue(player.gameMode()==GameType.SURVIVAL,"player starts in survival");
                player.snapTo(landing.add(0,0,PocketGopher.FRIGHT+.1));
                helper.assertTrue(owl.preyOk(gopher),"just outside fright range");

                // The owl lands first. No gopher tick or manual frighten between these checks.
                player.snapTo(landing.add(0,0,PocketGopher.FRIGHT-.1));
                helper.assertTrue(level.getNearestPlayer(landing.x,landing.y,landing.z,PocketGopher.FRIGHT,
                        EntitySelector.NO_SPECTATORS)==player,"survival player visible to the level");
                owl.strikeAtLanding(level,gopher,landing);
                helper.assertTrue(gopher.isAlive()&&!owl.preyOk(gopher)&&gopher.age()==65&&gopher.surface()==1,
                        "arrival cancels the take before the retreat animates");

                player.setGameMode(GameType.SPECTATOR);
                helper.assertTrue(player.isSpectator()&&level.getNearestPlayer(landing.x,landing.y,landing.z,
                        PocketGopher.FRIGHT,EntitySelector.NO_SPECTATORS)==null,"spectators do not cause retreat");
                helper.assertTrue(owl.preyOk(gopher),"spectator alone leaves the shot open");
                owl.strikeAtLanding(level,gopher,landing);
                helper.assertTrue(gopher.isRemoved(),"same landing catches the exposed gopher");
            } finally {server.getPlayerList().remove(player);}
        } finally {channel.finishAndReleaseAll();}
        helper.succeed();
    }

    @GameTest
    public void onlyTheVisitingGopherMovesSoil(GameTestHelper helper) {
        var level=helper.getLevel();
        var rules=level.getGameRules();
        var prior=rules.get(GameRules.MOB_GRIEFING);
        var cell=helper.absolutePos(new BlockPos(2,2,2));
        var floor=cell.below();
        for(String name:new String[]{"gopher_mound","molehill","spent_salmon","den_bedding",
                "fish_bones","scattered_bones","rock_scratches","fur_tufts","berry_stain"}) {
            var key=Identifier.fromNamespaceAndPath("realistic_worldgen",name);
            helper.assertTrue(BuiltInRegistries.BLOCK.getOptional(key).isEmpty(),"obsolete block "+name);
            helper.assertTrue(BuiltInRegistries.ITEM.getOptional(key).isEmpty(),"obsolete item "+name);
        }
        try {
            for(boolean allowed:new boolean[]{false,true}) {
                rules.set(GameRules.MOB_GRIEFING,allowed,level.getServer());
                level.setBlockAndUpdate(cell,Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(floor,Blocks.GRASS_BLOCK.defaultBlockState());
                level.setBlockAndUpdate(floor.east(),Blocks.GRASS_BLOCK.defaultBlockState());
                var gopher=GopherContent.POCKET_GOPHER.create(level,EntitySpawnReason.NATURAL);
                gopher.snapTo(cell.getX()+.5,cell.getY(),cell.getZ()+.5,0,0);
                gopher.visitTick(false);
                helper.assertTrue(level.getBlockState(floor).is(allowed?Blocks.DIRT:Blocks.GRASS_BLOCK),"obey mobGriefing");
                helper.assertTrue(level.getBlockState(cell).isAir(),"no mound");
                helper.assertTrue(level.getBlockState(floor.east()).is(Blocks.GRASS_BLOCK),"no adjacent damage");
                level.setBlockAndUpdate(floor,Blocks.GRASS_BLOCK.defaultBlockState());
                while(gopher.visitTick(false)) {}
                helper.assertTrue(level.getBlockState(floor).is(Blocks.GRASS_BLOCK),"dig only once");
            }
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            level.setBlockAndUpdate(floor,Blocks.GRASS_BLOCK.defaultBlockState());
            var blocked=GopherContent.POCKET_GOPHER.create(level,EntitySpawnReason.NATURAL);
            blocked.snapTo(cell.getX()+.5,cell.getY(),cell.getZ()+.5,0,0);
            level.setBlockAndUpdate(cell.above(),Blocks.OAK_PLANKS.defaultBlockState());
            blocked.visitTick(false);
            helper.assertTrue(level.getBlockState(floor).is(Blocks.GRASS_BLOCK),"invalidated visit changed grass");
            level.setBlockAndUpdate(cell.above(),Blocks.AIR.defaultBlockState());
            while(blocked.visitTick(false))helper.assertTrue(blocked.plug()==0,"aborted opening resumed");
            for(var block:new net.minecraft.world.level.block.Block[]{Blocks.FARMLAND,Blocks.DIRT_PATH,Blocks.GRAVEL,Blocks.MOSS_BLOCK}) {
                level.setBlockAndUpdate(floor,block.defaultBlockState());
                helper.assertTrue(!BurrowSoil.dig(level,cell)&&level.getBlockState(floor).is(block),"protected floor");
            }
        } finally {rules.set(GameRules.MOB_GRIEFING,prior,level.getServer());}
        helper.succeed();
    }
}
