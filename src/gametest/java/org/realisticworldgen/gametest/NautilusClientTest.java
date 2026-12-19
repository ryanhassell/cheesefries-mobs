package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.fabric.fauna.NautilusReef;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.network.chat.Component;
/** Check the encounter and its client animation in open water. */
public final class NautilusClientTest implements FabricClientGameTest {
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
            var pos=server.computeOnServer(s->world.getConnection().getServerPlayer().blockPosition().above(44));
            int x=pos.getX(),y=pos.getY(),z=pos.getZ();
            server.runCommand("fill "+(x-11)+" "+(y-2)+" "+(z-11)+" "+(x+11)+" "+(y+18)+" "+(z+11)+" minecraft:glass");
            server.runCommand("fill "+(x-10)+" "+(y-1)+" "+(z-10)+" "+(x+10)+" "+(y+18)+" "+(z+10)+" minecraft:water");
            server.runCommand("tp @a "+(x+.5)+" "+(y+6)+" "+(z-4.5));
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            context.waitTicks(12);
            server.runCommand("fill "+(x+2)+" "+y+" "+(z-5)+" "+(x+2)+" "+(y+16)+" "+(z+5)+" minecraft:brain_coral_block");
            server.runCommand("time set midnight");
            var shell=server.computeOnServer(s->{
                var n=EntityTypes.NAUTILUS.create(s.overworld(),EntitySpawnReason.NATURAL);
                n.snapTo(x+.5,y+4,z+.5,180,0);
                if(!s.overworld().addFreshEntity(n))throw new AssertionError("Nautilus");
                return n;
            });
            context.waitTicks(56);
            var start=server.computeOnServer(s->shell.position());
            if(start.y<y+6||!server.computeOnServer(s->NautilusReef.wild(shell)))
                throw new AssertionError("Rise "+start+" "+shell.isPersistenceRequired());
            server.runCommand("tp @a "+start.x+" "+start.y+" "+(start.z-2.7));
            server.runCommand("gamemode survival @a");
            context.waitTicks(13);
            var end=server.computeOnServer(s->shell.position());
            if(end.z<start.z+2||end.y>=start.y)throw new AssertionError("Jet "+start+" "+end);
            server.computeOnServer(s->{
                shell.tame(world.getConnection().getServerPlayer());
                if(NautilusReef.wild(shell))throw new AssertionError("Tame");
                var named=EntityTypes.NAUTILUS.create(s.overworld(),EntitySpawnReason.NATURAL);
                named.snapTo(x+.5,y+8,z+.5,0,0);
                named.setCustomName(Component.literal("Spiral"));
                if(!s.overworld().addFreshEntity(named)||NautilusReef.wild(named))throw new AssertionError("Name");
                return true;
            });
            System.out.println("JET_REEF tame=true named=true rise="+(start.y-y-4)+" retreat="+(end.z-start.z));
        }
        System.out.println("JET_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
