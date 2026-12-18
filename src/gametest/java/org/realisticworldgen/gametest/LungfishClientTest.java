package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.LungfishRenderer;
import org.realisticworldgen.fabric.fauna.Lungfish;
import org.realisticworldgen.fabric.fauna.LungfishContent;
/** Check the encounter and its client animation in a shallow pool. */
public final class LungfishClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x+7)+" "+y+" "+(z-4)+" "+(x+12)+" "+y+" "+(z+4)+" minecraft:stone");
            server.runCommand("fill "+(x+6)+" "+(y-2)+" "+(z-4)+" "+(x+6)+" "+y+" "+(z+4)+" minecraft:stone");
            var pair=server.computeOnServer(s->{
                var level=s.overworld();
                var group=new Lungfish[2];
                for(int i=0;i<2;i++) {
                    var a=LungfishContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    a.snapTo(x+3.5+i*6,y-1.74,z+.5,-90,0);
                    a.setPersistenceRequired();
                    if(!level.addFreshEntity(a))throw new AssertionError("Lungfish");
                    group[i]=a;
                }
                return group;
            });
            int seen=0,gulps=0,last=-1;
            double high=-5,low=0;
            for(int i=0;i<210;i++) {
                context.waitTicks(1);
                int state=server.computeOnServer(s->{
                    if(pair[1].phase()!=Lungfish.CRUISE)throw new AssertionError("Covered pool");
                    return pair[0].phase();
                });
                double h=server.computeOnServer(s->pair[0].getY()-y);
                if(state==Lungfish.GULP) {
                    high=Math.max(high,h);
                    if(last!=state)gulps++;
                }
                if(state==Lungfish.DIVE)low=Math.min(low,h);
                last=state;
                seen|=context.computeOnClient(c->{
                    var a=(Lungfish)c.level.getEntity(pair[0].getId());
                    if(a==null)return 0;
                    var renderer=(LungfishRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var model=renderer.createRenderState(a,.5F);
                    return (model.pitch>.7F?1:0)|(model.gape>.85F?2:0)|(model.pitch<-.46F?4:0);
                });
            }
            if(seen!=7||gulps!=1||high<-.58||low>-1.41||!server.computeOnServer(s->pair[0].phase()==Lungfish.CRUISE))
                throw new AssertionError("Breath "+seen+" "+gulps+" high="+high+" low="+low+" "+pair[0].position());
            System.out.println("LUNGFISH_BREATH covered=false gulps=1 high="+high+" low="+low);
        }
        System.out.println("LUNGFISH_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
