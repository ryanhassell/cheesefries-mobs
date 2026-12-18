package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.CassowaryRenderer;
import org.realisticworldgen.fabric.fauna.Cassowary;
import org.realisticworldgen.fabric.fauna.CassowaryContent;
/** Check the encounter and its client animation in a small forest clearing. */
public final class CassowaryClientTest implements FabricClientGameTest {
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
            var observer=server.computeOnServer(s->world.getConnection().getServerPlayer());
            var family=server.computeOnServer(s->{
                var level=s.overworld();
                var group=new Cassowary[3];
                net.minecraft.world.entity.SpawnGroupData data=null;
                for(int i=0;i<3;i++) {
                    var bird=CassowaryContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    bird.snapTo(x+.5,y,z+(i==0?2.5:i==1?.5:-.5),90,0);
                    data=bird.finalizeSpawn(level,level.getCurrentDifficultyAt(pos),EntitySpawnReason.NATURAL,data);
                    if(bird.isBaby()!=(i>0))throw new AssertionError("Age "+i);
                    bird.setPersistenceRequired();
                    if(!level.addFreshEntity(bird))throw new AssertionError("Family");
                    group[i]=bird;
                }
                return group;
            });
            server.runOnServer(s->observer.setShiftKeyDown(true));
            server.runCommand("gamemode survival @a");
            for(int i=0;i<10;i++) {
                server.runOnServer(s->observer.setShiftKeyDown(true));
                context.waitTicks(1);
                if(server.computeOnServer(s->family[0].guarding()))throw new AssertionError("Crouch");
            }
            server.runOnServer(s->observer.setShiftKeyDown(false));
            boolean call=false;
            double gap=99;
            for(int i=0;i<30;i++) {
                context.waitTicks(2);
                call|=server.computeOnServer(s->family[0].justBoomed());
                gap=server.computeOnServer(s->{
                    var dad=family[0];
                    if(!dad.guarding()||family[1].guarding()||family[2].guarding())return 99.0;
                    double best=99;
                    for(int k=1;k<3;k++) {
                        var p=family[k].position();
                        var delta=observer.position().subtract(p).normalize();
                        var offset=dad.position().subtract(p);
                        if(delta.dot(offset)>.72&&delta.dot(offset)<3.1)
                            best=Math.min(best,offset.cross(delta).length());
                    }
                    return best;
                });
                if(i>9&&gap<.9)break;
            }
            if(gap>=.9||!call)throw new AssertionError("Shield "+gap+" "+call);
            context.runOnClient(c->{
                for(int k=0;k<3;k++) {
                    var a=(Cassowary)c.level.getEntity(family[k].getId());
                    var renderer=(CassowaryRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.5F);
                    boolean striped=renderer.getTextureLocation(state).getPath().endsWith("_chick.png");
                    if(striped!=(k>0)||state.isBaby!=striped||(!striped&&state.guard<.91F))
                        throw new AssertionError("Family render "+k+" "+state.guard);
                }
            });
            server.runCommand("tp @a "+(x-14.5)+" "+y+" "+(z+.5));
            context.waitTicks(17);
            if(server.computeOnServer(s->family[0].guarding()))throw new AssertionError("No release");
            System.out.println("CASS_GUARD brood=2 crouch=true clear=true offset="+gap);
        }
        System.out.println("CASS_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
