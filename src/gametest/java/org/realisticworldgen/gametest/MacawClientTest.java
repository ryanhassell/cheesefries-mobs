package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.*;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.fabric.fauna.*;
import org.realisticworldgen.fabric.bird.*;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import net.minecraft.world.level.block.Blocks;

public final class MacawClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        context.runOnClient(c -> {
            c.options.renderDistance().set(4);
            c.options.simulationDistance().set(5);
        });
        try (var world = context.worldBuilder().adjustSettings(state -> {
            state.setSeed("847");
            state.setWorldType(state.getNormalPresetList().stream().filter(e -> e.preset() != null
                    && e.preset().unwrapKey().orElseThrow().identifier().toString().equals("realistic_worldgen:small"))
                    .findFirst().orElseThrow());
        }).create()) {
            var server = world.getServer();
            context.waitFor(c -> c.gui.screen() instanceof org.realisticworldgen.client.PlanetSpawnScreen);
            context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_R);
            context.waitFor(c -> c.gui.screen() == null);
            context.waitTicks(15);
            server.runCommand("difficulty normal");
            server.runCommand("gamemode creative @a");
            server.runCommand("time set 500");
            server.runCommand("weather clear");
            server.runCommand("tp @a 1756 110 170");
            context.waitTicks(35);
            var site=server.computeOnServer(s->{
                var level=s.overworld();
                for(int x=1700;x<1780;x+=16)for(int z=142;z<222;z+=16)level.getChunk(x>>4,z>>4);
                var wall=new BlockPos(1739,93,179);
                var landing=MacawSites.bank(level,wall);
                System.out.println("MACAW_BANK "+landing+" faces="+MacawSites.faces(level,wall).size());
                if(landing==null||!MacawSites.holds(level,landing))throw new AssertionError("Unusable clay");
                return landing;
            });
            var flock=server.computeOnServer(s->{
                var level=s.overworld();
                var centre=site.air();
                var at=centre.offset(-6,9,0);
                var group=MacawContent.MACAW.create(level,EntitySpawnReason.NATURAL);
                group.snapTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
                group.finalizeSpawn(level,level.getCurrentDifficultyAt(at),EntitySpawnReason.NATURAL,null);
                group.setPersistenceRequired();
                if(group.count()<8||group.count()>20||!level.addFreshEntity(group))throw new AssertionError("Flock");
                System.out.println("MACAW_START "+group.blockPosition()+" count="+group.count());
                return group;
            });
            for(int i=0;i<45;i++) {
                context.waitTicks(8);
                if(server.computeOnServer(s->flock.onBank()))break;
            }
            server.runOnServer(s->{
                if(!flock.onBank())throw new AssertionError("No bank landing "+flock.mode()+" "+flock.blockPosition());
                System.out.println("MACAW_LANDED "+flock.blockPosition()+" seats="+flock.perches().size());
            });
            context.waitTicks(10);
            context.runOnClient(c->{
                var f=(MacawFlock)c.level.getEntity(flock.getId());
                if(f==null||f.perches().size()<MacawSites.MIN_CLAY||c.getEntityRenderDispatcher().getRenderer(f)==null)
                    throw new AssertionError("Missing bank flock");
            });
            server.runOnServer(s->{
                var level=s.overworld();
                var nest=site.air().above(14);
                var hollow=TreeHollowBlock.of(Blocks.JUNGLE_LOG.defaultBlockState(),Direction.WEST,TreeHollowBlock.Held.EMPTY);
                level.setBlock(nest,hollow,3);
                var before=flock.count();
                if(before==20)flock.setCount(--before);
                if(!MacawNestBlock.lay(level,nest))throw new AssertionError("No clutch");
                int stages=0;
                for(int k=0;k<1250&&level.getBlockState(nest).is(MacawContent.CLUTCH);k++) {
                    var state=level.getBlockState(nest);
                    stages|=1<<state.getValue(MacawNestBlock.STAGE);
                    state.randomTick(level,nest,level.getRandom());
                }
                if(stages!=15||flock.count()!=before+1||level.getBlockState(nest)!=hollow)
                    throw new AssertionError("Fledge "+stages+" "+flock.count()+" "+level.getBlockState(nest));
                System.out.println("MACAW_FLEDGE hollow=true stages="+stages+" count="+flock.count());
                for(var p:BlockPos.betweenClosed(site.air().offset(-8,-4,-8),site.air().offset(8,4,8))) {
                    if(level.getBlockState(p).is(Blocks.CLAY))level.setBlock(p,Blocks.DIRT.defaultBlockState(),3);
                }
                if(MacawSites.holds(level,site))throw new AssertionError("False clay");
            });
            context.waitTicks(25);
            server.runOnServer(s->{
                if(flock.onBank())throw new AssertionError("Stayed on dirt");
                System.out.println("MACAW_LEFT "+flock.mode());
            });
            for(int t=0;t<48;t++) {
                if(t%8==0)server.runOnServer(s->System.out.println("MACAW_RETURN "+flock.mode()+" "+flock.blockPosition()+" "+flock.waypoint()));
                context.waitTicks(6);
                if(server.computeOnServer(s->flock.mode()==BirdFlock.Mode.ROOST))break;
            }
            var home=server.computeOnServer(s->{
                if(flock.mode()!=BirdFlock.Mode.ROOST||flock.onBank())throw new AssertionError("No return "+flock.mode()+" "+flock.blockPosition()+" "+flock.waypoint());
                return flock.blockPosition();
            });
            server.runCommand("tp @a "+home.getX()+" "+(home.getY()+1)+" "+home.getZ());
            context.waitTicks(12);
            server.runOnServer(s->{if(flock.mode()!=BirdFlock.Mode.WHEEL)throw new AssertionError("No flush");});
        }
        System.out.println("MACAW_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
