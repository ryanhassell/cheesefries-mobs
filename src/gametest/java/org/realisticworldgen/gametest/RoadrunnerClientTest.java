package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.RoadrunnerRenderer;
import org.realisticworldgen.fabric.fauna.Roadrunner;
import org.realisticworldgen.fabric.fauna.RoadrunnerContent;
/** Check the encounter and its client animation on sand. */
public final class RoadrunnerClientTest implements FabricClientGameTest {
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
            server.runCommand("time set noon");
            var player=server.computeOnServer(s->world.getConnection().getServerPlayer());
            var mount=server.computeOnServer(s->{
                var level=s.overworld();
                var pig=net.minecraft.world.entity.EntityTypes.PIG.create(level,EntitySpawnReason.NATURAL);
                pig.snapTo(x-7.5,y,z+.5,-90,0);
                pig.setNoAi(true);
                if(!level.addFreshEntity(pig)||!player.startRiding(pig,true,true))throw new AssertionError("Rider");
                return pig;
            });
            var bird=server.computeOnServer(s->{
                var a=RoadrunnerContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y,z+.5,-90,0);
                a.setPersistenceRequired();
                if(!s.overworld().addFreshEntity(a))throw new AssertionError("Bird");
                return a;
            });
            int previous=-1,seen=0;
            double lead=0;
            for(int i=0;i<94;i++) {
                if(i<24)server.runOnServer(s->{
                    if(player.getVehicle()!=mount)throw new AssertionError("Lost rider");
                    mount.setPos(mount.getX()+.14,y,z+.5);
                });
                if(i==24)server.runOnServer(s->player.stopRiding());
                context.waitTicks(1);
                int action=server.computeOnServer(s->bird.action());
                if(previous!=action) {
                    previous=action;
                    System.out.println("PACE_CHANGE step="+i+" action="+action+" "+server.computeOnServer(s->bird.position()+" ground="+bird.onGround()+" mount="+mount.position()));
                }
                if(i<24)lead=Math.max(lead,server.computeOnServer(s->bird.getX()-x-.5));
                seen|=context.computeOnClient(c->{
                    var a=(Roadrunner)c.level.getEntity(bird.getId());
                    if(a==null)return 0;
                    var renderer=(RoadrunnerRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.5F);
                    return (state.run>.7?1:0)|(state.brake>.7?2:0)|(state.spread>.78?4:0);
                });
                if(i==48) {
                    server.runCommand("gamemode survival @a");
                    server.runOnServer(s->player.snapTo(bird.getX()-2,y,bird.getZ(),-90,0));
                }
            }
            if(seen!=7||lead<2)throw new AssertionError("Pace "+seen+" "+lead+" "+bird.position()+" mount="+mount.position());
            System.out.println("PACE_WASH rider=true brake=true flap=true run="+lead);
        }
        System.out.println("PACE_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
