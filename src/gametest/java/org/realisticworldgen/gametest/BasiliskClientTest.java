package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.BasiliskRenderer;
import org.realisticworldgen.fabric.fauna.Basilisk;
import org.realisticworldgen.fabric.fauna.BasiliskContent;
/** Check the encounter and its client animation on a riverbank. */
public final class BasiliskClientTest implements FabricClientGameTest {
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
            var reptile=server.computeOnServer(s->{
                var level=s.overworld();
                var a=BasiliskContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                a.snapTo(x-.5,y,z+.5,-90,0);
                a.setPersistenceRequired();
                if(!level.addFreshEntity(a))throw new AssertionError("Lizard");
                return a;
            });
            server.runCommand("tp @a "+(x-3.5)+" "+y+" "+(z+.5));
            server.runCommand("gamemode survival @a");
            int wet=0;
            boolean raised=false;
            for(int t=0;t<89;t++) {
                context.waitTicks(1);
                if(server.computeOnServer(s->reptile.stride()>0&&reptile.getX()>x+1&&reptile.getX()<x+13
                        &&Math.abs(reptile.getY()-y)<.27))wet++;
                if(!raised)raised=context.computeOnClient(c->{
                    var a=(Basilisk)c.level.getEntity(reptile.getId());
                    if(a==null)return false;
                    var renderer=(BasiliskRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    return renderer.createRenderState(a,.5F).rear>.88F;
                });
                if(server.computeOnServer(s->reptile.stride()==0&&reptile.onGround()&&reptile.getX()>x+13))break;
            }
            if(wet<19||!raised||!server.computeOnServer(s->reptile.onGround()&&reptile.getX()>x+13))
                throw new AssertionError("Cross "+wet+" "+raised+" "+reptile.position());
            System.out.println("BASILISK_RUN upright=true landed=true surfaceTicks="+wet);
        }
        System.out.println("BASILISK_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
