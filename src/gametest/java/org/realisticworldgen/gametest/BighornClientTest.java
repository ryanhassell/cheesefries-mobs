package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.*;
import net.minecraft.world.level.block.Blocks;

import org.realisticworldgen.fabric.fauna.Bighorn;
import org.realisticworldgen.fabric.fauna.BighornContent;
import org.realisticworldgen.fabric.WorldgenContent;
import net.minecraft.world.entity.EntitySpawnReason;
import java.util.*;

public final class BighornClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        context.runOnClient(c -> {
            c.options.renderDistance().set(4);
            c.options.simulationDistance().set(5);
        });
        try (var world = context.worldBuilder().adjustSettings(state -> {
            state.setSeed("42");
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
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("tp @a 3780 86 -2866");
            context.waitTicks(35);
            server.runCommand("time set 1000");
            server.runCommand("gamerule minecraft:advance_time false");
            var flock=new ArrayList<Bighorn>();
            var sites=new ArrayList<BlockPos>();
            var rounds=new HashSet<UUID>();
            var started=new HashSet<UUID>();
            var anchor=new BlockPos(3808,69,-2840);
            server.runOnServer(s->{
                var level=s.overworld();
                for(int x=-6;x<=6;x++) for(int y=-1;y<=1;y++) for(int z=-6;z<=6;z++) {
                    var pos=anchor.offset(x,y,z);
                    if(pos.distSqr(anchor)<=36&&level.getBlockState(pos).is(WorldgenContent.HALITE)&&level.isEmptyBlock(pos.above()))
                        sites.add(pos);
                }
                System.out.println("RAM_NATURAL "+sites);
                if(sites.size()<6) throw new AssertionError("halite "+sites);
                // Two waiting animals need their own footing. Stacking them on the others
                // ejects them over the edge before they can take a turn.
                var feet=new ArrayList<BlockPos>();
                for(var site:sites)feet.add(site.above());
                // This diagonal seam has no shoulder. Give the queue two stone steps
                // in this disposable world without adding any salt.
                for(int i:new int[]{1,4}) {
                    var step=sites.get(i).east();
                    if(sites.contains(step))throw new AssertionError("step overlaps salt");
                    System.out.println("RAM_STEP "+step+" "+level.getBlockState(step)+" "+level.getBlockState(step.above()));
                    level.setBlockAndUpdate(step,Blocks.STONE.defaultBlockState());
                    for(int j=1;j<=2;j++) level.setBlockAndUpdate(step.above(j),Blocks.AIR.defaultBlockState());
                    feet.add(step.above());
                }
                System.out.println("RAM_FOOTING "+feet);
                for(int i=0;i<8;i++) {
                    var animal=BighornContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                    var pos=feet.get(i);
                    animal.snapTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
                    animal.finalizeSpawn(level,level.getCurrentDifficultyAt(pos),EntitySpawnReason.COMMAND,null);
                    animal.setBaby(false);
                    animal.setPersistenceRequired();
                    level.addFreshEntity(animal);
                    flock.add(animal);
                }
            });
            for(int t=0;t<610;t+=10) {
                context.waitTicks(10);
                server.runOnServer(s->{
                    var held=new HashSet<BlockPos>();
                    for(var animal:flock) {
                        var p=animal.lickAt();
                        if(p!=null) {
                            if(!held.add(p))throw new AssertionError("double claim "+p);
                            if(!sites.contains(p))throw new AssertionError("unknown face "+p);
                            started.add(animal.getUUID());
                        }
                        if(animal.licking())rounds.add(animal.getUUID());
                    }
                });
                if(t%100==0)server.runOnServer(s->{
                    for(var a:flock)System.out.println("RAM_MEMBER "+flock.indexOf(a)+" "+a.working()+" "+a.blockPosition()+" "+a.lickAt()+" "+rounds.contains(a.getUUID()));
                });
                if(rounds.size()>=8)break;
            }
            server.runOnServer(s->{
                System.out.println("RAM_TURNS started="+started.size()+" tasted="+rounds.size());
                if(started.size()!=8||rounds.size()!=8)throw new AssertionError("queue");
                for(var p:sites)s.overworld().setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
            });
            context.waitTicks(20);
            server.runCommand("time set 7000");
            context.waitTicks(50);
            server.runOnServer(s->{
                for(var animal:flock)if(animal.lickAt()!=null||animal.licking())throw new AssertionError("empty");
                var level=s.overworld();
                var pos=anchor.above();
                if(!level.setBlockAndUpdate(pos,WorldgenContent.SALT_PILE.defaultBlockState()))throw new AssertionError("pile");
                var lamb=BighornContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                lamb.snapTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,0,0);
                lamb.setBaby(true);
                level.addFreshEntity(lamb);
            });
            server.runCommand("time set 25000");
            context.waitTicks(45);
            server.runOnServer(s->{
                int count=0;
                for(var animal:flock)if(animal.lickAt()!=null) {
                    if(!animal.lickAt().equals(anchor.above()))throw new AssertionError("pile target");
                    count++;
                }
                if(count!=1)throw new AssertionError("pile capacity "+count);
                System.out.println("RAM_PILE claimed=1");
            });
        }
        System.out.println("RAM_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
