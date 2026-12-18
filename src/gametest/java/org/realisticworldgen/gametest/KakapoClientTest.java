package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.KakapoRenderer;
import org.realisticworldgen.fabric.fauna.Kakapo;
import org.realisticworldgen.fabric.fauna.KakapoContent;
/** Check the encounter and its client animation in a small forest clearing. */
public final class KakapoClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x+3)+" "+y+" "+z+" "+(x+3)+" "+(y+6)+" "+z+" minecraft:oak_log");
            var a=server.computeOnServer(s->{
                var level=s.overworld();
                var bird=KakapoContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                bird.snapTo(x+.5,y,z+.5,-90,0);
                if(!level.addFreshEntity(bird))throw new AssertionError("Add");
                return bird;
            });
            double high=0,last=99;
            int seen=0;
            boolean landed=false;
            for(int t=0;t<283;t+=3) {
                context.waitTicks(3);
                seen|=context.computeOnClient(c->{
                    var k=(Kakapo)c.level.getEntity(a.getId());
                    if(k==null)return 0;
                    var renderer=(KakapoRenderer)c.getEntityRenderDispatcher().getRenderer(k);
                    var state=renderer.createRenderState(k,.75F);
                    return state.fly>.94F?2:state.climb>.94F?1:0;
                });
                var h=server.computeOnServer(s->a.getY()-y);
                high=Math.max(h,high);
                if(seen==3&&h>last+.02)throw new AssertionError("Powered ascent");
                last=h;
                if(seen==3&&server.computeOnServer(s->a.onGround()&&!a.isNoGravity())) {landed=true;break;}
            }
            if(!landed||high<5.7||!server.computeOnServer(s->a.getHealth()==a.getMaxHealth()))
                throw new AssertionError("Landing "+high+" "+seen+" "+landed);
            System.out.println("KAKAPO_DESCENT climb="+high+" brake=true landed=true");
        }
        System.out.println("KAKAPO_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
