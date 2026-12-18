package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.ColugoRenderer;
import org.realisticworldgen.fabric.fauna.Colugo;
import org.realisticworldgen.fabric.fauna.ColugoContent;
/** Exercise the pose and a tree transfer in the same world. */
public final class ColugoClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-1)+" "+y+" "+z+" "+(x-1)+" "+(y+7)+" "+z+" minecraft:jungle_log");
            server.runCommand("fill "+(x+12)+" "+y+" "+z+" "+(x+12)+" "+(y+8)+" "+z+" minecraft:jungle_log");
            var animal=server.computeOnServer(s->{
                var level=s.overworld();
                var a=ColugoContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y+7,z+.5,90,0);
                if(!level.addFreshEntity(a))throw new AssertionError("Add");
                return a;
            });
            boolean open=false,braked=false,latched=false,climbed=false;
            double distance=0,low=Double.MAX_VALUE;
            for(int t=0;t<345;t+=2) {
                context.waitTicks(2);
                if(!open)open=context.computeOnClient(c->{
                    var a=(Colugo)c.level.getEntity(animal.getId());
                    if(a==null)return false;
                    var renderer=(ColugoRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.75F);
                    return state.fly>.94F&&a.getY()>y+4&&a.getX()>x+2;
                });
                var v=server.computeOnServer(s->new double[]{animal.getX()-x,animal.getY()-y,animal.posture()});
                if(v[2]==Colugo.LAND)braked=true;
                if(v[2]==Colugo.CLING&&v[0]>11.55) {
                    low=Math.min(low,v[1]);
                    latched=true;
                    if(v[1]-low>1.62) {climbed=true;break;}
                }
                distance=Math.max(distance,v[0]-.5);
            }
            if(!open||!latched||!braked||!climbed||distance<11||low>5)throw new AssertionError("Glide "
                    +open+" "+latched+" "+braked+" "+climbed+" "+distance+" "+low+" "+animal.position());
            System.out.println("COLUGO_GLIDE brake=true climb=true distance="+distance+" drop="+(7-low));
        }
        System.out.println("COLUGO_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
