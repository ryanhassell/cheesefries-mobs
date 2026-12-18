package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.SnapperRenderer;
import org.realisticworldgen.fabric.fauna.Snapper;
import org.realisticworldgen.fabric.fauna.SnapperContent;
/** Check the encounter and its client animation in a shallow pool. */
public final class SnapperClientTest implements FabricClientGameTest {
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
            var pool=server.computeOnServer(s->{
                var level=s.overworld();
                var cod=new net.minecraft.world.entity.animal.fish.AbstractFish[3];
                for(int i=0;i<3;i++) {
                    var a=net.minecraft.world.entity.EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
                    a.snapTo(x+4.4+i*.96,y-1.69,z+.5,0,0);
                    if(i<2)a.setNoAi(true);
                    else a.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
                    a.setNoGravity(true);
                    if(i==0)a.setFromBucket(true);
                    if(i==1)a.setCustomName(net.minecraft.network.chat.Component.literal("Ripple"));
                    if(!level.addFreshEntity(a))throw new AssertionError("Fish");
                    cod[i]=a;
                }
                return cod;
            });
            var animal=server.computeOnServer(s->{
                var level=s.overworld();
                var a=SnapperContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                a.snapTo(x+3.5,y-.41,z+.5,-90,0);
                a.setPersistenceRequired();
                if(!level.addFreshEntity(a))throw new AssertionError("Snapper");
                return a;
            });
            int seen=0;
            for(int i=0;i<235;i++) {
                context.waitTicks(1);
                seen|=context.computeOnClient(c->{
                    var a=(Snapper)c.level.getEntity(animal.getId());
                    if(a==null)return 0;
                    var renderer=(SnapperRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.5F);
                    return (state.swim>.69F?1:0)|(state.open>.88F?2:0)|(a.posture()==Snapper.STRIKE&&state.open<.1F?4:0);
                });
                if(seen==7)break;
            }
            if(seen!=7||!server.computeOnServer(s->pool[0].isAlive()&&pool[1].isAlive()&&!pool[2].isAlive()&&animal.onGround()))
                throw new AssertionError("Bed "+seen+" "+animal.position()+" "+pool[2].position());
            System.out.println("SNAPPER_LURE bed=true named=true bucket=true meal=true");
        }
        System.out.println("SNAPPER_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
