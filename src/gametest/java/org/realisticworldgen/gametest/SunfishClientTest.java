package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.SunfishRenderer;
import org.realisticworldgen.fabric.fauna.Sunfish;
import org.realisticworldgen.fabric.fauna.SunfishContent;
/** Check the encounter and its client animation in open water. */
public final class SunfishClientTest implements FabricClientGameTest {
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
                var a=SunfishContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y+14,z+.5,90,0);
                a.setPersistenceRequired();
                if(!s.overworld().addFreshEntity(a))throw new AssertionError("Fish");
                return a;
            });
            boolean fin=false,roll=false;
            for(int i=0;i<125;i++) {
                context.waitTicks(1);
                int stage=context.computeOnClient(c->{
                    var f=(Sunfish)c.level.getEntity(fish.getId());
                    if(f==null||f.getY()<y+17.49)return 0;
                    float r=((SunfishRenderer)c.getEntityRenderDispatcher().getRenderer(f)).createRenderState(f,.5F).roll;
                    return r<.05?1:r>.95?2:0;
                });
                if(stage==1)fin=true;
                if(stage==2&&fin){roll=true;break;}
            }
            if(!roll)throw new AssertionError("Bask "+fin+" "+fish.position()+" "+fish.display());
            server.runCommand("time set midnight");
            context.waitTicks(50);
            if(!server.computeOnServer(s->fish.display()==0&&fish.getY()<y+16&&fish.isAlive()))
                throw new AssertionError("Dive "+fish.position());
            System.out.println("BASK_SIDE fin=true roll=true night=true");
        }
        System.out.println("BASK_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
