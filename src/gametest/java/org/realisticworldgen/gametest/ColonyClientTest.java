package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.*;
import net.minecraft.world.level.block.Blocks;

import org.realisticworldgen.fabric.fauna.*;
import org.realisticworldgen.fabric.mob.MobSpawns;

public final class ColonyClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        context.runOnClient(c -> {
            c.options.renderDistance().set(10);
            // Watch the spiral from loaded chunks outside entity simulation.
            c.options.simulationDistance().set(5);
            if (c.options.simulationDistance().get() != 5) throw new AssertionError("simulation distance");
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
            server.runCommand("gamerule minecraft:spawn_mobs true");
            server.runCommand("gamerule minecraft:mob_griefing true");
            server.runCommand("gamemode creative @a");
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("tp @a 3496 229 -2548 180 48");
            server.runOnServer(s->s.overworld().setBlockAndUpdate(new BlockPos(3496,228,-2548),Blocks.GLASS.defaultBlockState()));
            context.waitTicks(35);
            server.runCommand("gamerule minecraft:advance_time false");
            server.runCommand("time set 12600");
            server.runOnServer(s->{
                var level=s.overworld();
                var routes=ColonyRoutes.plan(MobSpawns.planet(level));
                if(routes.size()!=3)throw new AssertionError("routes "+routes.size());
                for(var route:routes) {
                    System.out.println("COLONY_ROUTE "+route.room().system()+" "+route.home()+" "+route.mouth());
                    var seen=new java.util.LinkedHashSet<BlockPos>();
                    var blocked=new java.util.ArrayList<String>();
                    for(int i=1;i<route.points().size();i++){
                        var a=route.points().get(i-1);
                        var b=route.points().get(i);
                        int steps=(int)Math.ceil(a.distanceTo(b)*3);
                        for(int j=0;j<=steps;j++){
                            var p=BlockPos.containing(a.lerp(b,j/(double)steps));
                            if(!seen.add(p))continue;
                            var state=level.getBlockState(p);
                            if(!state.isAir()){
                                var adjusted=CaveFlight.clear(level,a.lerp(b,j/(double)steps));
                                if(adjusted==null||!level.getBlockState(BlockPos.containing(adjusted)).isAir())
                                    throw new AssertionError("blocked "+p);
                                blocked.add(i+" "+p+" "+state.getBlock());
                            }
                        }
                    }
                    System.out.println("COLONY_PATH "+route.room().system()+" checked="+seen.size()+" adjusted="+blocked.size()+" "+blocked.stream().limit(6).toList());
                }
            });
            context.waitTicks(55);
            server.runOnServer(s->{
                var level=s.overworld();
                var found=level.getEntitiesOfClass(CaveColony.class,new net.minecraft.world.phys.AABB(new BlockPos(3496,167,-2581)).inflate(6));
                if(found.size()!=1||!found.getFirst().bats()||found.getFirst().mode()!=BirdFlock.Mode.FEED)
                    throw new AssertionError("bat spiral "+found+" enabled="+level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS)
                            +" player="+level.players().getFirst().position()+" loaded="+level.hasChunkAt(new BlockPos(3496,167,-2581)));
                System.out.println("COLONY_BATS "+found.getFirst().count());
            });
            server.runCommand("setblock 3496 228 -2548 glass");
            server.runCommand("tp @a 3496.5 229 -2547.5 180 48");
            context.waitTicks(22);
            context.takeScreenshot("spiral-32");
            for(int z:new int[]{-2517,-2485,-2453}) {
                server.runCommand("setblock 3496 228 "+z+" glass");
                server.runCommand("tp @a 3496.5 229 "+(z+.5)+" 180 "+(z==-2517?30:20));
                context.waitTicks(34);
                context.takeScreenshot("spiral-"+(2581+z));
            }
            server.runOnServer(s -> {
                var level = s.overworld();
                if (s.getPlayerList().getSimulationDistance() != 5) throw new AssertionError("server simulation distance");
                for (var e : level.getAllEntities()) {
                    if (!(e instanceof CaveColony colony) || !colony.bats() || !colony.isAlive()) continue;
                    if (level.isPositionEntityTicking(colony.blockPosition())) throw new AssertionError("bat colony still ticking");
                    System.out.println("COLONY_DISTANT simulation=5 active=false");
                    return;
                }
                throw new AssertionError("bat colony missing at distance");
            });
            server.runCommand("time set 14500");
            context.waitTicks(23);
            server.runOnServer(s->{
                for(var e:s.overworld().getAllEntities())if(e instanceof CaveColony c&&c.bats()&&c.isAlive())throw new AssertionError("late bats");
            });
            server.runCommand("time set 6000");
            server.runCommand("effect give @a night_vision 60 0 true");
            server.runCommand("tp @a 2458 111 -1164 180 0");
            context.waitTicks(50);
            server.runOnServer(s->{
                var level=s.overworld();
                var found=level.getEntitiesOfClass(CaveColony.class,new net.minecraft.world.phys.AABB(new BlockPos(2457,111,-1170)).inflate(6));
                if(found.size()!=1||found.getFirst().bats()||found.getFirst().mode()!=BirdFlock.Mode.ROOST)
                    throw new AssertionError("birds "+found+" "+found.stream().map(BirdFlock::mode).toList());
                var home=found.getFirst().blockPosition();
                System.out.println("COLONY_BIRDS "+found.getFirst().count()+" "+home+" breeding="+org.realisticworldgen.fabric.bird.BirdSeason.nesting(level,home));
                var nest=OilbirdNest.tend(level,home);
                System.out.println("COLONY_NEST "+nest);
                if(nest==null)throw new AssertionError("no nest");
                var player=level.players().getFirst();
                var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(nest),Direction.UP,nest,false);
                for(int i=0;i<=OilbirdNest.SPENT;i++) {
                    var state=level.getBlockState(nest);
                    if(state.getValue(OilbirdNest.STAGE)!=i)throw new AssertionError("stage "+state);
                    var action=state.useWithoutItem(level,player,hit);
                    if((action==net.minecraft.world.InteractionResult.SUCCESS)!=(i==OilbirdNest.FLEDGED))
                        throw new AssertionError("scrape "+i);
                    if(i<OilbirdNest.FLEDGED)state.tick(level,nest,level.getRandom());
                }
                System.out.println("COLONY_FLEDGED");
            });
            server.runCommand("tp @a 2457 106 -1165 180 12");
            context.waitTicks(55);
            context.takeScreenshot("oilbird-day");
            server.runCommand("tp @a 2457 111 -1167");
            server.runCommand("item replace entity @a weapon.offhand with torch");
            context.waitTicks(13);
            server.runOnServer(s->{
                for(var e:s.overworld().getAllEntities())if(e instanceof CaveColony c&&!c.bats()&&c.mode()==BirdFlock.Mode.WHEEL)return;
                throw new AssertionError("no alarm");
            });
            server.runCommand("time set 13555");
            context.waitTicks(30);
            server.runOnServer(s->{
                for(var e:s.overworld().getAllEntities())if(e instanceof CaveColony c&&!c.bats()&&c.mode()==BirdFlock.Mode.STREAM)return;
                throw new AssertionError("no flight");
            });
        }
        System.out.println("COLONY_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
