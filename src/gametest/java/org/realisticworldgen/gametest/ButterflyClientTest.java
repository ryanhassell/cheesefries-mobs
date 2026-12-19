package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.fabric.fauna.*;
import org.realisticworldgen.client.BirdFlockRenderer;
import net.minecraft.world.phys.Vec3;

/** Observe a patch on a natural warm runoff tail and check how the flower display differs. */
public final class ButterflyClientTest implements FabricClientGameTest {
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
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("tp @a 5394 100 -3280");
            context.waitTicks(35);
            var at=server.computeOnServer(s->{
                var level=s.overworld();
                for(int dx=-16;dx<=16;dx++)for(int dz=-16;dz<=16;dz++) {
                    int x=5394+dx,z=-3280+dz;
                    level.getChunk(x>>4,z>>4);
                    int y=level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,x,z);
                    var p=new net.minecraft.core.BlockPos(x,y,z);
                    if(ButterflyCloud.atRunoff(level,p))return p;
                }
                throw new AssertionError("No exposed runoff in group 11");
            });
            server.runCommand("tp @a "+(at.getX()+8)+" "+(at.getY()+7)+" "+at.getZ());
            context.waitTicks(20);
            var patch=server.computeOnServer(s->{
                var level=s.overworld();
                var d=ButterflyContent.PUDDLING_BUTTERFLIES.create(level,EntitySpawnReason.NATURAL);
                d.snapTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
                d.finalizeSpawn(level,level.getCurrentDifficultyAt(at),EntitySpawnReason.NATURAL,null);
                if(!level.addFreshEntity(d)||d.count()<12||d.count()>30)throw new AssertionError("No puddle flock");
                System.out.println("BUTTERFLY_PATCH "+at+" "+level.getBlockState(at.below())+" "+d.count());
                return d;
            });
            var meadow=server.computeOnServer(s->{
                var level=s.overworld();
                var d=ButterflyContent.PUDDLING_BUTTERFLIES.create(level,EntitySpawnReason.SPAWN_ITEM_USE);
                d.snapTo(at.getX()+.5,at.getY()+4,at.getZ()+.5,0,0);
                d.finalizeSpawn(level,level.getCurrentDifficultyAt(at),EntitySpawnReason.SPAWN_ITEM_USE,null);
                if(!level.addFreshEntity(d)||d.count()!=6||d.mode()==BirdFlock.Mode.FEED)throw new AssertionError("False patch");
                return d;
            });
            context.waitTicks(30);
            server.runOnServer(s->System.out.println("BUTTERFLY_PRE "+patch.mode()+" player="+patch.distanceTo(world.getConnection().getServerPlayer())+" removed="+patch.isRemoved()+" rain="+s.overworld().isRaining()));
            context.runOnClient(c->{
                var d=(ButterflyCloud)c.level.getEntity(patch.getId());
                if(d==null||d.mode()!=BirdFlock.Mode.FEED)throw new AssertionError("Not seated "+(d==null?"absent":d.mode()));
                var r=(BirdFlockRenderer<?>)c.getEntityRenderDispatcher().getRenderer(d);
                if(r==null)throw new AssertionError("No renderer");
            });
            server.runCommand("tp @a "+(at.getX()+.5)+" "+(at.getY()+1)+" "+(at.getZ()+.5));
            context.waitTicks(28);
            server.runOnServer(s->{if(patch.mode()!=BirdFlock.Mode.WHEEL)throw new AssertionError("No flush");});
            server.runCommand("tp @a "+(at.getX()+8)+" "+(at.getY()+7)+" "+at.getZ());
            context.waitTicks(228);
            server.runOnServer(s->{
                if(patch.mode()!=BirdFlock.Mode.FEED||meadow.mode()==BirdFlock.Mode.FEED||!patch.isAlive())
                    throw new AssertionError("Resettlement");
            });
            server.runCommand("time set midnight");
            context.waitTicks(32);
            server.runOnServer(s->{
                if(!patch.isRemoved()||!meadow.isRemoved())throw new AssertionError("Night");
            });
        }
        System.out.println("BUTTERFLIES_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
