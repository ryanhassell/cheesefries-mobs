package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.PelicanRenderer;
import org.realisticworldgen.fabric.fauna.Pelican;
import org.realisticworldgen.fabric.fauna.PelicanContent;
/** Check the encounter and its client animation in a shallow pool. */
public final class PelicanClientTest implements FabricClientGameTest {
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
                a.snapTo(x+6.5,y-.6,z+.5,0,0);
                a.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
                a.setNoGravity(true);
                if(!level.addFreshEntity(a))throw new AssertionError("Fish");
                return a;
            });
            var trio=server.computeOnServer(s->{
                var level=s.overworld();
                var birds=new Pelican[3];
                for(int i=0;i<3;i++) {
                    var a=PelicanContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    a.snapTo(x+5.5+i,y-.4,z+2.5,0,0);
                    a.setPersistenceRequired();
                    if(!level.addFreshEntity(a))throw new AssertionError("Bird");
                    birds[i]=a;
                }
                return birds;
            });
            int seen=0;
            double moved=0;
            for(int i=0;i<235;i++) {
                context.waitTicks(1);
                seen|=server.computeOnServer(s->{
                    int state=trio[0].task();
                    for(var bird:trio)if(bird.task()!=state)return 0;
                    return state==Pelican.FORM?1:state==Pelican.DRIVE?2:state==Pelican.SCOOP?4:0;
                });
                moved=Math.max(moved,server.computeOnServer(s->Math.hypot(fish.getX()-x-6.5,fish.getZ()-z-.5)));
                seen|=context.computeOnClient(c->{
                    for(var bird:trio) {
                        var a=(Pelican)c.level.getEntity(bird.getId());
                        if(a==null)return 0;
                        var model=(PelicanRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                        if(model.createRenderState(a,.5F).dip<.7F)return 0;
                    }
                    return 8;
                });
                if(seen==15&&!server.computeOnServer(s->fish.isAlive()))break;
            }
            if(seen!=15||moved<1.9||server.computeOnServer(s->fish.isAlive()))
                throw new AssertionError("Bay "+seen+" moved="+moved+" fish="+fish.position()+" "+trio[0].position()+" "+trio[1].position()+" "+trio[2].position());
            var target=server.computeOnServer(s->trio[0].position());
            server.runCommand("tp @a "+target.x+" "+target.y+" "+(target.z+1));
            server.runCommand("gamemode survival @a");
            context.waitTicks(19);
            if(!context.computeOnClient(c->{
                var bird=(Pelican)c.level.getEntity(trio[0].getId());
                return bird!=null&&bird.spread>.7F&&!bird.isInWater();
            }))throw new AssertionError("Escape");
            System.out.println("PELICAN_DRIVE three=true scoop=true flight=true moved="+moved);
        }
        System.out.println("PELICAN_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
