package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.AlbatrossRenderer;
import org.realisticworldgen.fabric.fauna.Albatross;
import org.realisticworldgen.fabric.fauna.AlbatrossContent;
/** Check the encounter and its client animation in open water. */
public final class AlbatrossClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-19)+" "+(y-2)+" "+(z-19)+" "+(x+19)+" "+y+" "+(z+19)+" minecraft:glass");
            server.runCommand("fill "+(x-18)+" "+(y-1)+" "+(z-18)+" "+(x+18)+" "+y+" "+(z+18)+" minecraft:water");
            server.runCommand("tp @a "+(x+.5)+" "+(y+6)+" "+(z-4.5));
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("summon minecraft:oak_boat "+(x+.5)+" "+(y+1)+" "+(z+.5));
            context.waitTicks(14);
            var bird=server.computeOnServer(s->{
                var a=AlbatrossContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+12.5,y+.45,z+.5,0,0);
                a.setPersistenceRequired();
                if(!s.overworld().addFreshEntity(a))throw new AssertionError("Bird");
                return a;
            });
            boolean power=false,glide=false;
            double height=0;
            int quadrants=0;
            for(int i=0;i<178;i++) {
                context.waitTicks(1);
                var flightPos=server.computeOnServer(s->bird.position());
                double dx=flightPos.x-x-.5,dz=flightPos.z-z-.5;
                double radius=Math.hypot(dx,dz);
                if(radius>9&&radius<17)quadrants|=1<<((dx>0?1:0)+(dz>0?2:0));
                height=Math.max(height,flightPos.y-y);
                float flap=context.computeOnClient(c->{
                    var a=(Albatross)c.level.getEntity(bird.getId());
                    if(a==null)return -1F;
                    var state=((AlbatrossRenderer)c.getEntityRenderDispatcher().getRenderer(a)).createRenderState(a,.5F);
                    return state.spread>.97F?state.flap:-1F;
                });
                if(flap>.95F)power=true;
                if(power&&flap>=0&&flap<.05F)glide=true;
                if(glide&&height>4&&Integer.bitCount(quadrants)>=3)break;
            }
            if(!power||!glide||height<4||Integer.bitCount(quadrants)<3)
                throw new AssertionError("Flight "+power+" "+glide+" "+height+" "+quadrants+" "+bird.position());
            System.out.println("SOAR_LOOP power=true glide=true arcs="+Integer.bitCount(quadrants)+" height="+height);
        }
        System.out.println("SOAR_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
