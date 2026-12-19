package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.fabric.fauna.*;
import org.realisticworldgen.client.BirdFlockRenderer;
import net.minecraft.world.phys.Vec3;

/** Observe the full dawn flight, a pickup at the ledge and the return trip. */
public final class DoveClientTest implements FabricClientGameTest {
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
            server.runCommand("time set midnight");
            server.runCommand("weather clear");
            server.runOnServer(s->{
                // The large platform crosses the spawn loading boundary. The fill command rejects unloaded corners.
                for(int cx=(x-54)>>4;cx<=((x+54)>>4);cx++)for(int cz=(z-54)>>4;cz<=((z+54)>>4);cz++)
                    s.overworld().getChunk(cx,cz);
            });
            server.runCommand("fill "+(x-54)+" "+(y-1)+" "+(z-54)+" "+(x+54)+" "+(y-1)+" "+(z+54)+" minecraft:stone");
            server.runCommand("fill "+(x-6)+" "+y+" "+(z+1)+" "+(x+6)+" "+(y+4)+" "+(z+1)+" minecraft:stone");
            server.runCommand("tp @a "+(x+.5)+" "+(y+2)+" "+(z-6.5));
            context.waitTicks(10);
            var flock=server.computeOnServer(s->{
                var level=s.overworld();
                if(!level.getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.STONE))
                    throw new AssertionError("Missing test platform");
                var d=RockDoveContent.ROCK_DOVE.create(level,EntitySpawnReason.NATURAL);
                d.getRandom().setSeed(847);
                d.snapTo(x+.5,y,z+.5,0,0);
                d.finalizeSpawn(level,level.getCurrentDifficultyAt(pos),EntitySpawnReason.NATURAL,null);
                d.setPersistenceRequired();
                if(!level.addFreshEntity(d)||d.count()<8||d.count()>20)throw new AssertionError("Flock placement");
                int before=d.count();
                org.realisticworldgen.fabric.bird.LevelClock.FLEDGER.fledge(level,pos,
                        org.realisticworldgen.fabric.bird.BirdEggs.Species.ROCK_DOVE,2);
                if(d.count()!=before+2)throw new AssertionError("Fledge");
                return d;
            });
            context.waitTicks(21);
            server.runOnServer(s->{
                if(flock.mode()!=BirdFlock.Mode.ROOST)throw new AssertionError("No roost");
                System.out.println("DOVE_FLOCK count="+flock.count()+" facing="+flock.roostFace());
            });
            server.runCommand("time set day");
            for(int i=0;i<30&&!server.computeOnServer(s->flock.mode()==BirdFlock.Mode.STREAM);i++)context.waitTicks(8);
            context.waitTicks(12);
            context.runOnClient(c->{
                var d=(RockDoveFlock)c.level.getEntity(flock.getId());
                if(d==null||d.mode()!=BirdFlock.Mode.STREAM)throw new AssertionError("No flight "+d);
                if(!(c.getEntityRenderDispatcher().getRenderer(d) instanceof BirdFlockRenderer<?>))throw new AssertionError("No renderer");
            });
            server.runOnServer(s->System.out.println("DOVE_PLAN "+flock.stream()));
            for(int i=0;i<55&&!server.computeOnServer(s->flock.mode()==BirdFlock.Mode.FEED);i++){
                context.waitTicks(10);
                if(i%5==0)server.runOnServer(s->System.out.println("DOVE_OUT "+flock.tickCount+" "+flock.mode()+" "+flock.position()+" fall="+flock.fallDistance+" wall="+flock.horizontalCollision));
            }
            context.waitTicks(30);
            server.runOnServer(s->{
                double distance=flock.position().distanceTo(Vec3.atBottomCenterOf(pos));
                System.out.println("DOVE_FIELD "+flock.mode()+" "+flock.position()+" distance="+distance);
                if(flock.mode()!=BirdFlock.Mode.FEED||distance<34||distance>54)throw new AssertionError("No landing");
            });
            server.runCommand("time set midnight");
            for(int i=0;i<68&&!server.computeOnServer(s->flock.mode()==BirdFlock.Mode.ROOST);i++){
                context.waitTicks(10);
                if(i%3==0) server.runOnServer(s->System.out.println("DOVE_TICK "+flock.tickCount+" "+flock.mode()+" waypoint="+flock.waypoint()+" "+flock.position()+" "+flock.getDeltaMovement()+" collided="+flock.horizontalCollision+" returning="+flock.returning()));
            }
            server.runOnServer(s->{
                System.out.println("DOVE_BACK "+flock.mode()+" "+flock.position());
                if(flock.mode()!=BirdFlock.Mode.ROOST||!flock.blockPosition().equals(pos))throw new AssertionError("No return");
            });
        }
        System.out.println("DOVE_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
