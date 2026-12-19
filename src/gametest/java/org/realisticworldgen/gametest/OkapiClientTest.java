package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.OkapiRenderer;
import org.realisticworldgen.fabric.fauna.Okapi;
import org.realisticworldgen.fabric.fauna.OkapiContent;
/** Check the encounter and its client animation in a clearing. */
public final class OkapiClientTest implements FabricClientGameTest {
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
            server.runCommand("tp @a "+(x-8.5)+" "+y+" "+(z+.5));
            var actor=server.computeOnServer(s->world.getConnection().getServerPlayer());
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z+.5));
            server.runCommand("fill "+(x+4)+" "+y+" "+(z+8)+" "+(x+4)+" "+(y+5)+" "+(z+8)+" minecraft:oak_log");
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z+.5)+" 0 0");
            server.runCommand("gamemode survival @a");
            var animal=server.computeOnServer(s->{
                var a=OkapiContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y,z+6.5,180,0);
                s.overworld().addFreshEntity(a);
                return a;
            });
            int freeze=0,slip=0;
            boolean render=false,cover=false;
            var start=animal.position();
            for(int i=0;i<230;i++) {
                context.waitTicks(1);
                var act=server.computeOnServer(s->animal.act());
                if(i%24==0)System.out.println("SLIP_STEP "+i+" "+act+" "+animal.position());
                if(act==Okapi.FREEZE) {
                    freeze++;
                    if(animal.position().distanceTo(start)>.2)throw new AssertionError("Moved while frozen");
                    if(!render&&freeze>14)render=context.computeOnClient(c->{
                        var a=(Okapi)c.level.getEntity(animal.getId());
                        if(a==null)return false;
                        var renderer=(OkapiRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                        return renderer.createRenderState(a,.5F).still==1;
                    });
                }
                if(act==Okapi.SLIP)slip++;
                if(slip>0&&server.computeOnServer(s->animal.getZ()>z+8.75&&!actor.hasLineOfSight(animal))) {
                    cover=true;
                    break;
                }
            }
            if(freeze<40||!render||!cover||slip<10||actor.getHealth()!=actor.getMaxHealth())
                throw new AssertionError("Vanishing "+freeze+" "+render+" "+cover+" "+slip);
            System.out.println("SLIP_TRIP freeze=true rendered=true walk=true hidden=true calm=true");
            server.runCommand("gamemode creative @a");
        }
        System.out.println("SLIP_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
