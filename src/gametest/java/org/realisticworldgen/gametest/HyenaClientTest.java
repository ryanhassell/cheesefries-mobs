package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.HyenaRenderer;
import org.realisticworldgen.fabric.fauna.Hyena;
import org.realisticworldgen.fabric.fauna.HyenaContent;

/** Watch a kill, rush in for scraps, retreat from an adult and return when clear. */
public final class HyenaClientTest implements FabricClientGameTest {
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
            var lion=server.computeOnServer(s->{
                var level=s.overworld();
                var adult=org.realisticworldgen.fabric.fauna.LionContent.LION.create(level,EntitySpawnReason.COMMAND);
                adult.setNoAi(true);
                adult.setBaby(false);
                adult.snapTo(x+.5,y,z+.5,0,0);
                if(!level.addFreshEntity(adult))throw new AssertionError("Add lion");
                return adult;
            });
            var clan=server.computeOnServer(s->{
                var level=s.overworld();
                var animals=new java.util.ArrayList<Hyena>();
                for(int i:new int[]{-1,1}) {
                    var h=HyenaContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    h.snapTo(x+.5+8*i,y,z+.5,0,0);
                    h.setHealth(13);
                    if(!level.addFreshEntity(h))throw new AssertionError("Add");
                    animals.add(h);
                }
                Hyena.lionKill(level,pos);
                return animals;
            });
            var scout=clan.getFirst();
            context.waitTicks(22);
            server.runOnServer(s->{
                for(var h:clan)if(h.work()!=Hyena.Work.WATCH)throw new AssertionError("Watch "+h.work());
                lion.snapTo(x+.5,y,z+12.5,0,0);
            });
            int waited=0;
            while(!server.computeOnServer(s->scout.work()==Hyena.Work.BITE)&&waited<110) {
                context.waitTicks(2);
                waited+=2;
            }
            context.waitTicks(10);
            context.runOnClient(c->{
                var h=(Hyena)c.level.getEntity(scout.getId());
                var r=(HyenaRenderer)c.getEntityRenderDispatcher().getRenderer(h);
                var state=r.createRenderState(h,.5F);
                if(!r.getTextureLocation(state).getPath().endsWith("/spotted_hyena.png")||state.lower<.7F)
                    throw new AssertionError("Bite "+h.work()+" "+state.lower+" "+h.position());
            });
            server.runOnServer(s->lion.snapTo(x+.5,y,z+.5,0,0));
            context.waitTicks(13);
            server.runOnServer(s->{
                for(var h:clan)if(h.work()!=Hyena.Work.FLEE||h.getHealth()!=13||h.distanceToSqr(lion)<9)
                    throw new AssertionError("Retreat "+h.work()+" "+h.position()+" "+h.distanceToSqr(lion));
            });
            context.waitTicks(21);
            server.runOnServer(s->lion.snapTo(x+.5,y,z+12.5,0,0));
            context.waitTicks(123);
            server.runOnServer(s->{
                for(var h:clan)if(h.getHealth()!=17||h.work()!=Hyena.Work.ROAM)
                    throw new AssertionError("Feed "+h.work()+" "+h.getHealth()+" "+h.position());
            });
            System.out.println("HYENA_CLAN size=2 guarded=true rush="+waited+" interrupted=true fed=2");
        }
        System.out.println("HYENA_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
