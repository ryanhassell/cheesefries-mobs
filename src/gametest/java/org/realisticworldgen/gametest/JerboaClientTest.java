package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.JerboaRenderer;
import org.realisticworldgen.fabric.fauna.Jerboa;
import org.realisticworldgen.fabric.fauna.JerboaContent;
/** Check the encounter and its client animation on sand. */
public final class JerboaClientTest implements FabricClientGameTest {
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
            server.runCommand("setblock "+(x+9)+" "+(y+1)+" "+z+" minecraft:sandstone");
            server.runCommand("setblock "+(x-1)+" "+(y+1)+" "+z+" minecraft:sandstone");
            var a=server.computeOnServer(s->{
                var j=JerboaContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                j.snapTo(x+.5,y,z+.5,-90,0);
                j.setPersistenceRequired();
                if(!s.overworld().addFreshEntity(j))throw new AssertionError("Jerboa");
                return j;
            });
            int seen=0,changes=0,prev=0;
            double high=0,travel=0;
            for(int i=0;i<99;i++) {
                context.waitTicks(1);
                int turn=server.computeOnServer(s->a.lean());
                if(turn!=0&&turn!=prev) {changes++;prev=turn;}
                high=Math.max(high,server.computeOnServer(s->a.getY()-y));
                travel=Math.max(travel,server.computeOnServer(s->a.getX()-x-.5));
                seen|=context.computeOnClient(c->{
                    var j=(Jerboa)c.level.getEntity(a.getId());
                    if(j==null)return 0;
                    var renderer=(JerboaRenderer)c.getEntityRenderDispatcher().getRenderer(j);
                    var state=renderer.createRenderState(j,.5F);
                    return state.spring<.75?0:state.bank<-.68?1:state.bank>.68?2:0;
                });
            }
            if(seen!=3||changes<3||travel<7.55||high<1||!server.computeOnServer(s->a.onGround()&&a.lean()==0))
                throw new AssertionError("Zigzag "+seen+" "+changes+" "+high+" "+travel+" "+a.position());
            System.out.println("ZIG_LEAP both=true landed=true turns="+changes+" height="+high+" travel="+travel);
        }
        System.out.println("ZIG_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
