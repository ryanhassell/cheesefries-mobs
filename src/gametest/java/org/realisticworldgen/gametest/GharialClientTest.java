package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.GharialRenderer;
import org.realisticworldgen.fabric.fauna.Gharial;
import org.realisticworldgen.fabric.fauna.GharialContent;
/** Check the encounter and its client animation on a riverbank. */
public final class GharialClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-1)+" "+(y-4)+" "+(z-5)+" "+(x+13)+" "+(y-2)+" "+(z+5)+" minecraft:dirt");
            server.runCommand("fill "+(x+1)+" "+(y-2)+" "+(z-4)+" "+(x+12)+" "+(y-1)+" "+(z+4)+" minecraft:water");
            var fish=server.computeOnServer(s->{
                var level=s.overworld();
                var a=net.minecraft.world.entity.EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
                a.snapTo(x+6.81,y-.57,z+.5,0,0);
                a.setNoAi(true);
                a.setNoGravity(true);
                if(!level.addFreshEntity(a))throw new AssertionError("Fish");
                return a;
            });
            var animal=server.computeOnServer(s->{
                var level=s.overworld();
                var a=GharialContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                a.snapTo(x+5,y-.61,z+.5,-90,0);
                a.setPersistenceRequired();
                a.setHealth(14);
                if(!level.addFreshEntity(a))throw new AssertionError("Gharial");
                return a;
            });
            int seen=0;
            for(int i=0;i<100;i++) {
                context.waitTicks(1);
                seen|=context.computeOnClient(c->{
                    var a=(Gharial)c.level.getEntity(animal.getId());
                    if(a==null)return 0;
                    var renderer=(GharialRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.5F);
                    return (state.swim>.69F?1:0)|(state.sweep>.67F?2:0)|(state.sweep<-.67F?4:0)|(state.jaw>.8F?8:0);
                });
                if(seen==15)break;
            }
            if(seen!=15||!server.computeOnServer(s->!fish.isAlive()&&animal.getHealth()==16))
                throw new AssertionError("Sweep "+seen+" "+animal.getHealth()+" "+animal.position());
            var observer=server.computeOnServer(s->world.getConnection().getServerPlayer());
            server.runCommand("gamemode survival @a");
            server.runCommand("tp @a "+(x+6.7)+" "+(y-.6)+" "+(z+.5));
            context.waitTicks(44);
            if(!server.computeOnServer(s->animal.getTarget()==null&&observer.getHealth()==20))
                throw new AssertionError("Swimmer");
            System.out.println("GHARIAL_SWEEP bothSides=true meal=true swimmer=true");
        }
        System.out.println("GHARIAL_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
