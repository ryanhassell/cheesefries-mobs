package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.RingTailedLemurRenderer;
import org.realisticworldgen.fabric.fauna.RingTailedLemur;
import org.realisticworldgen.fabric.fauna.RingTailedLemurContent;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;

/** Watch a troop bask. Disturb one end of the group and check that everyone gets up. */
public final class LemurClientTest implements FabricClientGameTest {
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
            server.runCommand("time set day");
            server.runCommand("weather clear");
            server.runCommand("tp @a "+(x+11)+" "+y+" "+z);
            var group=server.computeOnServer(s->{
                var level=s.overworld();
                var row=SmallFaunaStock.byId("ring_tailed_lemur");
                if(row==null||row.type()!=RingTailedLemurContent.TYPE)throw new AssertionError("Registration");
                var troop=new RingTailedLemur[2];
                for(int j=0;j<2;j++) {
                    var lemur=RingTailedLemurContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                    if(lemur==null)throw new AssertionError("No lemur");
                    lemur.setPersistenceRequired();
                    lemur.snapTo(x+.5-6*j,y,z+.5,0,0);
                    if(!level.addFreshEntity(lemur))throw new AssertionError("No troop");
                    troop[j]=lemur;
                }
                return troop;
            });
            context.waitTicks(70);
            if(!server.computeOnServer(s->group[0].basking()&&group[1].basking()))
                throw new AssertionError("No bask");
            context.runOnClient(c->{
                for(var animal:group) {
                    var lemur=(RingTailedLemur)c.level.getEntity(animal.getId());
                    var renderer=(RingTailedLemurRenderer)c.getEntityRenderDispatcher().getRenderer(lemur);
                    var state=renderer.createRenderState(lemur,.5F);
                    if(state.sit<.99F||!renderer.getTextureLocation(state).getPath().endsWith("ring_tailed_lemur.png"))
                        throw new AssertionError("Sit "+state.sit);
                }
            });
            server.runCommand("tp @a "+(x+1.5)+" "+y+" "+(z+.5));
            context.waitTicks(23);
            if(!server.computeOnServer(s->!group[0].basking()&&!group[1].basking()))
                throw new AssertionError("Alarm");
            server.runCommand("time set night");
            server.runCommand("tp @a "+(x+11)+" "+y+" "+z);
            server.runOnServer(s->{
                group[0].getNavigation().stop();
                group[0].snapTo(x+.5,y,z+.5,0,0);
                group[1].snapTo(x-12.5,y,z+.5,0,0);
            });
            double best=13;
            for(int i=0;i<35;i++) {
                context.waitTicks(5);
                best=Math.min(best,server.computeOnServer(s->(double)group[1].distanceTo(group[0])));
                if(best<4)break;
            }
            if(best>=4)throw new AssertionError("Regroup "+best);
            System.out.println("LEMUR_TROOP bask=true alert=true distance="+best);
        }
        System.out.println("LEMUR_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
