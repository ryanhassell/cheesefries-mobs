package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.ThornyDevilRenderer;
import org.realisticworldgen.fabric.fauna.ThornyDevil;
import org.realisticworldgen.fabric.fauna.ThornyDevilContent;
/** Check the encounter and its client animation on sand. */
public final class ThornyDevilClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-15)+" "+(y-2)+" "+(z-15)+" "+(x+15)+" "+(y-2)+" "+(z+15)+" minecraft:stone");
            server.runCommand("fill "+(x-15)+" "+(y-1)+" "+(z-15)+" "+(x+15)+" "+(y-1)+" "+(z+15)+" minecraft:sand");
            server.runCommand("tp @a "+(x-9.5)+" "+y+" "+(z+.5));
            server.runCommand("time set midnight");
            context.waitTicks(5);
            if(ThornyDevil.coolMorning(6000,10)||ThornyDevil.coolMorning(100,27)
                    ||ThornyDevil.coolMorning(23900,-4)||!ThornyDevil.coolMorning(150,13))
                throw new AssertionError("Dawn bounds");
            server.runCommand("time set 100");
            server.runCommand("fill "+(x-3)+" "+(y+3)+" "+(z-3)+" "+(x+3)+" "+(y+3)+" "+(z+3)+" minecraft:stone");
            var a=server.computeOnServer(s->{
                var level=s.overworld();
                var lizard=ThornyDevilContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                lizard.snapTo(x+.5,y,z+.5,0,0);
                lizard.setHealth(4);
                lizard.setPersistenceRequired();
                if(!level.addFreshEntity(lizard))throw new AssertionError("Lizard");
                return lizard;
            });
            context.waitTicks(36);
            if(!server.computeOnServer(s->a.progress()==0&&a.getHealth()==4))throw new AssertionError("Roof");
            server.runCommand("fill "+(x-3)+" "+(y+3)+" "+(z-3)+" "+(x+3)+" "+(y+3)+" "+(z+3)+" minecraft:air");
            double air=server.computeOnServer(s->org.realisticworldgen.fabric.season.FaunaClimate.at(s.overworld(),pos).surfaceAirC());
            int seen=0;
            for(int i=0;i<145;i++) {
                context.waitTicks(1);
                seen|=context.computeOnClient(c->{
                    var l=(ThornyDevil)c.level.getEntity(a.getId());
                    if(l==null)return 0;
                    var renderer=(ThornyDevilRenderer)c.getEntityRenderDispatcher().getRenderer(l);
                    float f=renderer.createRenderState(l,.5F).flow;
                    return f>=1?4:f>=.62?2:f>.02?1:0;
                });
            }
            if(seen!=7||!server.computeOnServer(s->a.getHealth()==5&&a.progress()==0))
                throw new AssertionError("Sip "+seen+" "+a.getHealth()+" "+air+" "+a.blockPosition());
            System.out.println("DEW_FLOW cool=true covered=false back=true head=true heal=1 air="+air);
        }
        System.out.println("DEW_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
