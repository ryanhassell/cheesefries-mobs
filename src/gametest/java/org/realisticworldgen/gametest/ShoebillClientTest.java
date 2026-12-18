package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.ShoebillRenderer;
import org.realisticworldgen.fabric.fauna.Shoebill;
import org.realisticworldgen.fabric.fauna.ShoebillContent;
/** Check the encounter and its client animation on a riverbank. */
public final class ShoebillClientTest implements FabricClientGameTest {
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
                a.snapTo(x+1.71,y-.58,z+.5,0,0);
                a.setNoAi(true);
                a.setNoGravity(true);
                if(!level.addFreshEntity(a))throw new AssertionError("Fish");
                return a;
            });
            var bird=server.computeOnServer(s->{
                var level=s.overworld();
                var a=ShoebillContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y,z+.5,-90,0);
                a.setHealth(8);
                a.setPersistenceRequired();
                if(!level.addFreshEntity(a))throw new AssertionError("Shoebill");
                return a;
            });
            int states=0,held=0;
            for(int i=0;i<128;i++) {
                context.waitTicks(1);
                if(server.computeOnServer(s->bird.fishing()==Shoebill.STILL&&Math.abs(bird.getX()-x-.5)<.08
                        &&Math.abs(bird.getZ()-z-.5)<.08))held++;
                states|=context.computeOnClient(c->{
                    var a=(Shoebill)c.level.getEntity(bird.getId());
                    if(a==null)return 0;
                    var renderer=(ShoebillRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.5F);
                    return (state.gape>.72F?1:0)|(state.tilt>.8F&&state.gape<.1F?2:0);
                });
                if(states==3)break;
            }
            context.waitTicks(12);
            if(held<24||states!=3||!server.computeOnServer(s->!fish.isAlive()&&bird.getHealth()==10))
                throw new AssertionError("Snap "+held+" "+states+" "+bird.getHealth()+" "+bird.position());
            server.runCommand("tp @a "+(x-2.5)+" "+y+" "+(z+.5));
            server.runCommand("gamemode survival @a");
            context.waitTicks(12);
            if(!server.computeOnServer(s->bird.flyingAway()&&bird.getY()>y+.8))throw new AssertionError("Flight");
            System.out.println("SHOEBILL_STAND gape=true strike=true flight=true ticks="+held);
        }
        System.out.println("SHOEBILL_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
