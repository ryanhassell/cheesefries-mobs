package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.SpiderMonkeyRenderer;
import org.realisticworldgen.fabric.fauna.SpiderMonkey;
import org.realisticworldgen.fabric.fauna.SpiderMonkeyContent;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;

/** Verify a climb, a tail suspension and a controlled descent after the support is removed. */
public final class SpiderMonkeyClientTest implements FabricClientGameTest {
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
            server.runCommand("tp @a "+(x+10.5)+" "+y+" "+(z+.5));
            server.runCommand("fill "+x+" "+y+" "+(z-1)+" "+x+" "+(y+4)+" "+(z-1)+" minecraft:jungle_log");
            server.runCommand("setblock "+x+" "+(y+4)+" "+z+" minecraft:jungle_leaves[persistent=true]");
            var ape=server.computeOnServer(s->{
                var level=s.overworld();
                var row=SmallFaunaStock.byId("spider_monkey");
                if(row==null||row.type()!=SpiderMonkeyContent.TYPE)throw new AssertionError("Registration");
                var animal=SpiderMonkeyContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                if(animal==null)throw new AssertionError("No monkey");
                animal.snapTo(x+.5,y,z+.5,180,0);
                animal.setPersistenceRequired();
                if(!level.addFreshEntity(animal))throw new AssertionError("Spawn");
                return animal;
            });
            var seen=java.util.EnumSet.noneOf(SpiderMonkey.Action.class);
            int grip=0;
            for(int i=0;i<150;i++) {
                context.waitTicks(1);
                var action=server.computeOnServer(s->ape.action());
                if(seen.add(action))System.out.println("SPIDER_MOVE "+action+" height="+server.computeOnServer(s->ape.getY()-y));
                if(action==SpiderMonkey.Action.HANG&&++grip==20) {
                    if(!server.computeOnServer(s->Math.abs(ape.getY()-y-2.62)<.05&&ape.isNoGravity()))
                        throw new AssertionError("Tail height");
                    context.runOnClient(c->{
                        var animal=(SpiderMonkey)c.level.getEntity(ape.getId());
                        var renderer=(SpiderMonkeyRenderer)c.getEntityRenderDispatcher().getRenderer(animal);
                        var state=renderer.createRenderState(animal,.5F);
                        if(!renderer.getTextureLocation(state).getPath().endsWith("spider_monkey.png")||state.hang<.99F)
                            throw new AssertionError("Canopy pose "+state.hang);
                    });
                    server.runCommand("setblock "+x+" "+(y+4)+" "+z+" minecraft:air");
                }
                if(grip>=20&&action==SpiderMonkey.Action.WALK&&server.computeOnServer(s->ape.onGround()))break;
            }
            if(seen.size()!=SpiderMonkey.Action.values().length||grip<20
                    ||!server.computeOnServer(s->ape.onGround()&&!ape.isNoGravity()&&ape.getHealth()==ape.getMaxHealth()))
                throw new AssertionError("Lost grip "+seen+" hold="+grip);
            System.out.println("SPIDER_GRIP supported=true released=true safe=true");
        }
        System.out.println("SPIDER_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
