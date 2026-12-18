package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.PorcupineRenderer;
import org.realisticworldgen.fabric.fauna.Porcupine;
import org.realisticworldgen.fabric.fauna.PorcupineContent;

/** A rattle is fair warning before a short reverse strike. Retreat cancels it. */
public final class PorcupineClientTest implements FabricClientGameTest {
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
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z+.5));
            server.runCommand("fill "+(x-15)+" "+(y-1)+" "+(z-15)+" "+(x+15)+" "+(y-1)+" "+(z+15)+" minecraft:grass_block");
            server.runCommand("difficulty normal");
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("tp @a "+(x-1.7)+" "+y+" "+(z+.5));
            server.runCommand("gamemode survival @a");
            for(boolean retreat:new boolean[]{true,false}) {
                var animal=server.computeOnServer(s->{
                    var level=s.overworld();
                    var a=PorcupineContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                    a.snapTo(x+.5,y,z+.5,0,0);
                    a.setPersistenceRequired();
                    if(!level.addFreshEntity(a))throw new AssertionError("Add");
                    return a;
                });
                context.waitTicks(20);
                context.runOnClient(c->{
                    var a=(Porcupine)c.level.getEntity(animal.getId());
                    var r=(PorcupineRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=r.createRenderState(a,.5F);
                    if(!r.getTextureLocation(state).getPath().endsWith("/crested_porcupine.png")||state.fan<.85F
                            ||state.rattle<.8F||a.work()!=Porcupine.Work.RATTLE)
                        throw new AssertionError("Rattle "+a.work()+" "+state.fan+" "+state.rattle);
                });
                var player=server.computeOnServer(s->world.getConnection().getServerPlayer());
                if(server.computeOnServer(s->player.getHealth())!=20)throw new AssertionError("Hit before warning");
                if(retreat)server.runCommand("tp @a "+(x-7.5)+" "+y+" "+(z+.5));
                context.waitTicks(24);
                server.runOnServer(s->{
                    float hp=player.getHealth();
                    if(retreat) {
                        if(hp!=20||animal.work()!=Porcupine.Work.CALM)throw new AssertionError("Did not relax");
                    } else if(hp>18||hp<17||animal.work()!=Porcupine.Work.ESCAPE)
                        throw new AssertionError("No counter "+hp+" "+animal.work()+" "+animal.position());
                    System.out.println("QUILL_WARNING retreat="+retreat+" work="+animal.work()+" hp="+hp);
                    animal.discard();
                });
                if(retreat)server.runCommand("tp @a "+(x-1.7)+" "+y+" "+(z+.5));
            }
        }
        System.out.println("QUILL_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
