package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.SlothRenderer;
import org.realisticworldgen.fabric.fauna.Sloth;
import org.realisticworldgen.fabric.fauna.SlothContent;
/** Exercise the pose and a tree transfer in the same world. */
public final class SlothClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+x+" "+(y+5)+" "+z+" "+(x+3)+" "+(y+5)+" "+z+" minecraft:oak_log");
            var animal=server.computeOnServer(s->{
                var level=s.overworld();
                var a=SlothContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y+4,z+.5,-90,0);
                if(!level.addFreshEntity(a))throw new AssertionError("Add");
                return a;
            });
            int hands=0;
            double high=0;
            for(int t=0;t<320;t+=4) {
                context.waitTicks(4);
                int hand=context.computeOnClient(c->{
                    var a=(Sloth)c.level.getEntity(animal.getId());
                    if(a==null)return 0;
                    var renderer=(SlothRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.75F);
                    return state.hang>.92F&&state.reach>.82F?(state.right?1:2):0;
                });
                hands|=hand;
                double distance=server.computeOnServer(s->{
                    if(!animal.isNoGravity()||animal.getY()<y+3.98||animal.getY()>y+4.14)
                        throw new AssertionError("Grip "+animal.position());
                    return animal.getX()-x-.5;
                });
                high=Math.max(high,distance);
                if(hands==3&&high>1.90)break;
            }
            if(hands!=3||high<1.90)throw new AssertionError("Canopy "+hands+" "+high);
            server.runCommand("fill "+x+" "+(y+5)+" "+z+" "+(x+3)+" "+(y+5)+" "+z+" minecraft:air");
            context.waitTicks(36);
            server.runOnServer(s->{
                if(animal.isNoGravity()||!animal.onGround()||animal.getHealth()!=animal.getMaxHealth())
                    throw new AssertionError("Release "+animal.position());
            });
            System.out.println("SLOTH_CANOPY hands="+hands+" released=true span="+high);
        }
        System.out.println("SLOTH_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
