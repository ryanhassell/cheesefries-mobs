package org.realisticworldgen.gametest;

import java.util.EnumSet;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.DragonflyRenderer;
import org.realisticworldgen.fabric.fauna.Dragonfly;
import org.realisticworldgen.fabric.fauna.DragonflyContent;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;

/** Watch a dragonfly patrol, land, fold its legs on takeoff and flee a player at a test pond. */
public final class DragonflyClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-4)+" "+(y-2)+" "+(z-4)+" "+(x+4)+" "+(y-2)+" "+(z+4)+" minecraft:stone");
            server.runCommand("fill "+(x-4)+" "+(y-1)+" "+(z-4)+" "+(x+4)+" "+(y-1)+" "+(z+4)+" minecraft:water");
            server.runCommand("tp @a "+(x+13)+" "+y+" "+z);
            server.runCommand("time set noon");
            var fly=server.computeOnServer(s->{
                var level=s.overworld();
                var row=SmallFaunaStock.byId("dragonfly");
                if(row==null||row.type()!=DragonflyContent.TYPE||!row.accepts.accepts(level,pos)
                        ||row.accepts.accepts(level,pos.east(11)))throw new AssertionError("Habitat");
                var insect=DragonflyContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                if(insect==null)throw new AssertionError("No dragonfly");
                insect.snapTo(x+.5,y+.6,z+.5,0,0);
                if(!level.addFreshEntity(insect))throw new AssertionError("Not added");
                return insect;
            });
            var modes=EnumSet.noneOf(Dragonfly.Flight.class);
            for(int tick=0;tick<620;tick+=2) {
                context.waitTicks(2);
                var phase=server.computeOnServer(s->fly.flight());
                if(modes.add(phase))System.out.println("DARNER_POSE "+phase+" tick="+tick);
                if(phase==Dragonfly.Flight.PERCH)break;
            }
            if(!modes.containsAll(EnumSet.of(Dragonfly.Flight.DART,Dragonfly.Flight.HOVER,
                    Dragonfly.Flight.LAND,Dragonfly.Flight.PERCH)))throw new AssertionError("Flight "+modes);
            context.waitTicks(12);
            var rest=server.computeOnServer(s->fly.position());
            if(Math.abs(rest.y-y)>.01||Math.max(Math.abs(rest.x-x-.5),Math.abs(rest.z-z-.5))<4.9)
                throw new AssertionError("Perched above water "+rest);
            context.runOnClient(c->{
                var insect=(Dragonfly)c.level.getEntity(fly.getId());
                var renderer=(DragonflyRenderer)c.getEntityRenderDispatcher().getRenderer(insect);
                var state=renderer.createRenderState(insect,.5F);
                if(state.air>.01||!renderer.getTextureLocation(state).getPath().endsWith("dragonfly.png"))
                    throw new AssertionError("Wings at rest");
            });
            server.runCommand("tp @a "+(rest.x+1.2)+" "+rest.y+" "+rest.z);
            context.waitTicks(12);
            var escaped=server.computeOnServer(s->fly.isAlive()&&fly.flight()==Dragonfly.Flight.STARTLE
                    &&fly.position().distanceTo(rest)>1.5&&fly.getY()>rest.y+.6);
            if(!escaped)throw new AssertionError("No takeoff");
            System.out.println("DARNER_ESCAPE startled=true");
        }
        System.out.println("DARNER_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
