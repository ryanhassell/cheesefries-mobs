package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.SecretarybirdRenderer;
import org.realisticworldgen.fabric.fauna.Secretarybird;
import org.realisticworldgen.fabric.fauna.SecretarybirdContent;

/** Stalk a wild snake, spare a named one, then take flight when rushed. */
public final class SecretarybirdClientTest implements FabricClientGameTest {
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
                var b=SecretarybirdContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                b.snapTo(x+.5,y,z+5.5,180,0);
                b.setHealth(10);
                b.setPersistenceRequired();
                if(!level.addFreshEntity(b))throw new AssertionError("Add bird");
                for(int i=0;i<2;i++) {
                    var snake=org.realisticworldgen.fabric.fauna.FaunaTwoContent.GARTER_SNAKE.create(level,EntitySpawnReason.NATURAL);
                    snake.snapTo(x+.5+i*1.5,y,z+.5+i*3,0,0);
                    snake.setNoAi(true);
                    if(i==1)snake.setCustomName(net.minecraft.network.chat.Component.literal("Ribbon"));
                    if(!level.addFreshEntity(snake))throw new AssertionError("Add snake");
                }
                return b;
            });
            int waited=0;
            while(!server.computeOnServer(s->bird.stamping()>0)&&waited<145) {
                context.waitTicks(1);
                waited++;
            }
            if(!server.computeOnServer(s->bird.hunting()&&bird.stamping()>0))
                throw new AssertionError("No stamp "+bird.position()+" after "+waited);
            context.waitTicks(4);
            context.runOnClient(c->{
                var b=(Secretarybird)c.level.getEntity(bird.getId());
                var r=(SecretarybirdRenderer)c.getEntityRenderDispatcher().getRenderer(b);
                var state=r.createRenderState(b,.5F);
                if(!r.getTextureLocation(state).getPath().endsWith("/secretarybird.png")||state.focus<.5F
                        ||state.beat<=0)throw new AssertionError("Stamp "+state.focus+" "+state.beat);
            });
            context.waitTicks(30);
            server.runOnServer(s->{
                var snakes=s.overworld().getEntitiesOfClass(org.realisticworldgen.fabric.fauna.GarterSnake.class,
                        bird.getBoundingBox().inflate(12),e->e.isAlive());
                if(snakes.size()!=1||!snakes.get(0).hasCustomName()||bird.getHealth()!=12||bird.hunting())
                    throw new AssertionError("Strike "+snakes+" "+bird.getHealth());
                bird.snapTo(x+.5,y,z+.5,0,0);
            });
            server.runCommand("tp @a "+(x-2.5)+" "+y+" "+(z+.5));
            server.runCommand("gamemode survival @a");
            context.waitTicks(13);
            double height=server.computeOnServer(s->bird.getY()-y);
            context.runOnClient(c->{
                var b=(Secretarybird)c.level.getEntity(bird.getId());
                if(b.spread<.9F||height<1.4)throw new AssertionError("Flight "+b.spread+" "+height);
            });
            context.waitTicks(61);
            server.runOnServer(s->{
                if(!bird.onGround()||bird.flyingAway()||bird.getHealth()!=12)throw new AssertionError("Landing "+bird.position());
            });
            System.out.println("SECRETARY_HUNT named=safe strike=true waited="+waited+" flight="+height+" landed=true");
        }
        System.out.println("SECRETARY_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
