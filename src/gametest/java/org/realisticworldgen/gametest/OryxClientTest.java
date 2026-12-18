package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.GemsbokRenderer;
import org.realisticworldgen.fabric.fauna.Gemsbok;
import org.realisticworldgen.fabric.fauna.GemsbokContent;

/** Two southern oryx share a tree, switching sides at different times of day. */
public final class OryxClientTest implements FabricClientGameTest {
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
            server.runCommand("tp @a "+(x-9.5)+" "+y+" "+(z+.5));
            server.runCommand("time set 3000");
            server.runCommand("fill "+x+" "+y+" "+z+" "+x+" "+(y+3)+" "+z+" minecraft:acacia_log");
            server.runCommand("fill "+x+" "+(y+4)+" "+(z-3)+" "+x+" "+(y+4)+" "+(z+3)+" minecraft:acacia_leaves[persistent=true]");
            var herd=server.computeOnServer(s->{
                var level=s.overworld();
                var group=new Gemsbok[2];
                for(int i=0;i<2;i++) {
                    var animal=GemsbokContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                    if(animal==null)throw new AssertionError("No oryx");
                    animal.snapTo(x+.5,y,z+(i==0?-2.5:3.5),90,0);
                    animal.setUUID(new java.util.UUID(1201+i,Long.MIN_VALUE+1000+i));
                    animal.setPersistenceRequired();
                    if(!level.addFreshEntity(animal))throw new AssertionError("Herd");
                    group[i]=animal;
                }
                return group;
            });
            for(int sign:new int[]{-1,1}) {
                if(sign==1)server.runCommand("time set 9000");
                int waited=0;
                while(waited<200&&!server.computeOnServer(s->java.util.Arrays.stream(herd)
                        .allMatch(a->a.shaded()&&(a.getX()-x-.5)*sign>2))) {
                    context.waitTicks(2);
                    waited+=2;
                }
                context.waitTicks(26);
                String positions=server.computeOnServer(s->{
                    for(var animal:herd)if(!animal.shaded()||Math.abs(animal.getX()-x-.5-3*sign)>.62)
                        throw new AssertionError("Shade "+sign+" "+animal.position()+" "+animal.shaded());
                    if(herd[0].distanceToSqr(herd[1])<3)throw new AssertionError("Crowding");
                    return herd[0].position()+" "+herd[1].position();
                });
                context.runOnClient(c->{
                    for(int i=0;i<2;i++) {
                        var g=(Gemsbok)c.level.getEntity(herd[i].getId());
                        var r=(GemsbokRenderer)c.getEntityRenderDispatcher().getRenderer(g);
                        var state=r.createRenderState(g,.5F);
                        String coat=i==0?"/gemsbok_golden.png":"/gemsbok.png";
                        if(!r.getTextureLocation(state).getPath().endsWith(coat)||state.shade<.95F)
                            throw new AssertionError("Shade pose "+state.shade);
                    }
                });
                System.out.println("ORYX_SIDE "+sign+" "+positions+" waited="+waited);
            }
            server.runCommand("time set night");
            context.waitTicks(24);
            if(server.computeOnServer(s->herd[0].shaded()||herd[1].shaded()))throw new AssertionError("Night");
            System.out.println("ORYX_SHADE shifted=true separate=true night=true coats=2");
        }
        System.out.println("ORYX_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
