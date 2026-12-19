package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.OarfishRenderer;
import org.realisticworldgen.fabric.fauna.Oarfish;
import org.realisticworldgen.fabric.fauna.OarfishContent;
/** Check the encounter and its client animation in open water. */
public final class OarfishClientTest implements FabricClientGameTest {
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
            var fish=server.computeOnServer(s->{
                var a=OarfishContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y+8,z+.5,90,0);
                a.setPersistenceRequired();
                if(!s.overworld().addFreshEntity(a))throw new AssertionError("Fish");
                return a;
            });
            context.waitTicks(52);
            if(!context.computeOnClient(c->{
                var f=(Oarfish)c.level.getEntity(fish.getId());
                return f!=null&&((OarfishRenderer)c.getEntityRenderDispatcher().getRenderer(f)).createRenderState(f,.5F).hang>.97;
            }))throw new AssertionError("No hover "+fish.display()+" "+fish.position());
            var anchor=server.computeOnServer(s->fish.position());
            server.runCommand("tp @a "+anchor.x+" "+anchor.y+" "+(anchor.z-2));
            server.runCommand("gamemode survival @a");
            context.waitTicks(41);
            double run=server.computeOnServer(s->fish.position().distanceTo(anchor));
            if(!server.computeOnServer(s->fish.display()==0&&fish.isAlive())||run<2
                    ||!context.computeOnClient(c->((Oarfish)c.level.getEntity(fish.getId())).hang<.05))
                throw new AssertionError("No dive "+fish.display()+" "+run);
            server.runCommand("gamemode creative @a");
            System.out.println("OAR_SUSPEND vertical=true dive=true distance="+run);
        }
        System.out.println("OAR_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
