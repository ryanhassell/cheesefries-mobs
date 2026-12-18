package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.LyrebirdRenderer;
import org.realisticworldgen.fabric.fauna.Lyrebird;
import org.realisticworldgen.fabric.fauna.LyrebirdContent;
import org.realisticworldgen.fabric.fauna.BowerbirdContent;

/** Exercise the display and a powered escape in the same world. */
public final class LyrebirdClientTest implements FabricClientGameTest {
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
            var bird=server.computeOnServer(s->{
                var level=s.overworld();
                var male=LyrebirdContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                male.snapTo(x+.5,y,z+.5,0,0);
                if(!level.addFreshEntity(male))throw new AssertionError("Lyrebird");
                var visitor=BowerbirdContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                visitor.setUUID(new java.util.UUID(3063,52));
                visitor.snapTo(x+6.5,y,z+.5,0,0);
                if(!level.addFreshEntity(visitor))throw new AssertionError("Bowerbird");
                var hen=BowerbirdContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                hen.setUUID(new java.util.UUID(3063,53));
                hen.snapTo(x+7.5,y,z+1.5,0,0);
                if(!level.addFreshEntity(hen))throw new AssertionError("Hen");
                return male;
            });
            int ticks=0;
            while(!server.computeOnServer(s->bird.lastEcho()==org.realisticworldgen.fabric.fauna.BigFaunaCall.SATIN_BOWERBIRD_BURR.event())&&ticks<370) {
                context.waitTicks(2);
                ticks+=2;
            }
            if(ticks>=370)throw new AssertionError("No response "+bird.position());
            context.runOnClient(c->{
                var male=(Lyrebird)c.level.getEntity(bird.getId());
                var renderer=(LyrebirdRenderer)c.getEntityRenderDispatcher().getRenderer(male);
                var state=renderer.createRenderState(male,.5F);
                if(state.show<.8F)throw new AssertionError("Fan "+state.show);
            });
            System.out.println("LYRE_ECHO heard=bowerbird fan=true tick="+ticks);
            server.runOnServer(s->bird.snapTo(x+.5,y,z+.5,0,0));
            server.runCommand("gamemode survival @a");
            server.runCommand("tp @a "+(x+1.5)+" "+y+" "+(z+.5));
            context.waitTicks(11);
            context.runOnClient(c->{
                var w=(Lyrebird)c.level.getEntity(bird.getId());
                var r=(LyrebirdRenderer)c.getEntityRenderDispatcher().getRenderer(w);
                var state=r.createRenderState(w,.5F);
                System.out.println("Lyrebird_FLIGHT height="+(w.getY()-y)+" spread="+state.fly);
                if(state.fly<.72F||!w.flyingAway()||w.getY()<y+1)throw new AssertionError("Flight");
            });
            context.waitTicks(60);
            server.runOnServer(s->{
                if(!bird.onGround()||bird.flyingAway()||bird.getHealth()<bird.getMaxHealth())
                    throw new AssertionError("Landing "+bird.position());
            });
        }
        System.out.println("LYRE_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
