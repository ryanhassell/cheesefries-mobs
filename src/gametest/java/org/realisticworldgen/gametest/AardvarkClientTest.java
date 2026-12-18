package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.AardvarkRenderer;
import org.realisticworldgen.fabric.fauna.Aardvark;
import org.realisticworldgen.fabric.fauna.AardvarkContent;

/** A night dig leaves a three-cell tunnel usable by a lizard during the day. */
public final class AardvarkClientTest implements FabricClientGameTest {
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
            server.runCommand("time set midnight");
            server.runCommand("fill "+(x-1)+" "+y+" "+(z-5)+" "+(x+1)+" "+(y+2)+" "+(z-2)+" minecraft:dirt");
            var animal=server.computeOnServer(s->{
                var level=s.overworld();
                var a=AardvarkContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                a.snapTo(x+.5,y,z+.5,180,0);
                a.setPersistenceRequired();
                if(!level.addFreshEntity(a))throw new AssertionError("Add");
                return a;
            });
            int waited=0;
            while(!server.computeOnServer(s->animal.workPhase()>.15F)&&waited<150) {
                context.waitTicks(3);
                waited+=3;
            }
            context.waitTicks(12);
            context.runOnClient(c->{
                var a=(Aardvark)c.level.getEntity(animal.getId());
                var r=(AardvarkRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                var state=r.createRenderState(a,.5F);
                if(!r.getTextureLocation(state).getPath().endsWith("/aardvark.png")||state.shovel<.8F)
                    throw new AssertionError("Dig "+a.doing()+" "+a.workPhase()+" "+a.position());
            });
            context.waitTicks(150);
            var chamber=server.computeOnServer(s->{
                if(animal.kept()==null)throw new AssertionError("No tunnel "+animal.position()+" "+animal.doing());
                return animal.kept();
            });
            server.runCommand("time set noon");
            // Allow for the 40-tick decision interval and the approach from
            // wherever the animal walked after digging its tunnel.
            for(int approach=0;approach<440;approach+=5) {
                context.waitTicks(5);
                if(server.computeOnServer(s->animal.doing()==org.realisticworldgen.fabric.mob.MobBehaviour.Doing.DEN))break;
            }
            server.runOnServer(s->{
                if(animal.doing()!=org.realisticworldgen.fabric.mob.MobBehaviour.Doing.DEN)
                    throw new AssertionError("Day rest "+animal.doing());
                animal.discard();
            });
            context.waitTicks(4);
            server.runOnServer(s->{
                var level=s.overworld();
                var den=org.realisticworldgen.fabric.mob.TortoiseBurrow.layout(level::getBlockState,chamber);
                if(den==null||den.cells().size()!=3)throw new AssertionError("Tunnel "+den);
                for(var cell:den.cells())if(!org.realisticworldgen.fabric.fauna.LizardMoves.isCover(
                        new org.realisticworldgen.fabric.mob.BaskGoal.LiveEnv(level),state->false,cell))
                    throw new AssertionError("Not cover "+cell);
            });
            System.out.println("AARDVARK_BURROW dark=true rested=true lizardCover=3 waited="+waited);
        }
        System.out.println("AARDVARK_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
