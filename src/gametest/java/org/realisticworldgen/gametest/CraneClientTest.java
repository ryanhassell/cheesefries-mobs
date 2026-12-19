package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.CraneRenderer;
import org.realisticworldgen.fabric.fauna.Crane;
import org.realisticworldgen.fabric.fauna.CraneContent;
/** Check the encounter and its client animation in a shallow pool. */
public final class CraneClientTest implements FabricClientGameTest {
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
            var birds=server.computeOnServer(s->{
                var level=s.overworld();
                Crane[] pair=new Crane[2];
                for(int i=0;i<2;i++) {
                    var a=CraneContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    a.snapTo(x-4.5,y,z-1+3*i,0,0);
                    a.setPersistenceRequired();
                    if(!level.addFreshEntity(a))throw new AssertionError("Crane");
                    pair[i]=a;
                }
                return pair;
            });
            int seen=0;
            double high=0;
            for(int i=0;i<128;i++) {
                context.waitTicks(1);
                seen|=server.computeOnServer(s->{
                    int step=birds[0].step();
                    if(step!=birds[1].step())return 0;
                    return step==Crane.BOW?1:step==Crane.TOSS?2:step==Crane.LEAP?4:0;
                });
                high=Math.max(high,server.computeOnServer(s->Math.min(birds[0].getY(),birds[1].getY())-y));
                seen|=context.computeOnClient(c->{
                    int mask=24;
                    for(var bird:birds) {
                        var a=(Crane)c.level.getEntity(bird.getId());
                        if(a==null)return 0;
                        var model=(CraneRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                        var state=model.createRenderState(a,.5F);
                        if(state.bow<.79)mask&=~8;
                        if(state.lift<.8)mask&=~16;
                    }
                    return mask;
                });
            }
            if(seen!=31||high<1.1||server.computeOnServer(s->birds[0].step()!=Crane.FREE||birds[1].step()!=Crane.FREE))
                throw new AssertionError("Dance "+seen+" height="+high+" "+birds[0].position()+" "+birds[1].position());
            var target=server.computeOnServer(s->birds[0].position());
            server.runCommand("tp @a "+target.x+" "+target.y+" "+(target.z+1));
            server.runCommand("gamemode survival @a");
            context.waitTicks(18);
            if(!context.computeOnClient(c->{
                var bird=(Crane)c.level.getEntity(birds[0].getId());
                return bird!=null&&bird.spread>.76F&&!bird.onGround();
            }))throw new AssertionError("Flight");
            System.out.println("CRANE_DANCE bow=true toss=true flight=true height="+high);
        }
        System.out.println("CRANE_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
