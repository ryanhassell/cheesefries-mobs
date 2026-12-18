package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.ChimpanzeeRenderer;
import org.realisticworldgen.fabric.fauna.Chimpanzee;
import org.realisticworldgen.fabric.fauna.ChimpanzeeContent;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;

/** A short drum phrase calls another chimpanzee from across the clearing. */
public final class ChimpanzeeClientTest implements FabricClientGameTest {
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
            var group=server.computeOnServer(s->{
                var level=s.overworld();
                var row=SmallFaunaStock.byId("chimpanzee");
                if(row==null||row.type()!=ChimpanzeeContent.TYPE)throw new AssertionError("Registration");
                var first=ChimpanzeeContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                var second=ChimpanzeeContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                if(first==null||second==null)throw new AssertionError("No animals");
                first.snapTo(x+.5,y,z+.5,180,0);
                second.snapTo(x+.5,y,z+11.5,180,0);
                for(var ape:new Chimpanzee[]{first,second}) {
                    ape.setPersistenceRequired();
                    if(!level.addFreshEntity(ape))throw new AssertionError("Group");
                }
                return new Chimpanzee[]{first,second};
            });
            boolean drummed=false,replied=false,watched=false;
            int duration=0;
            for(int i=0;i<170;i++) {
                context.waitTicks(1);
                var display=server.computeOnServer(s->(group[0].drumming()?1:0)+(group[1].answering()?2:0));
                if((display&1)!=0) {
                    drummed=true;
                    if(++duration==15) {
                        context.runOnClient(c->{
                            var entity=(Chimpanzee)c.level.getEntity(group[0].getId());
                            var r=(ChimpanzeeRenderer)c.getEntityRenderDispatcher().getRenderer(entity);
                            var state=r.createRenderState(entity,.5F);
                            if(!r.getTextureLocation(state).getPath().endsWith("/chimpanzee.png")||state.rise<.92F||state.beat<=0)
                                throw new AssertionError("Drum pose "+state.rise+" "+state.beat);
                        });
                        watched=true;
                    }
                }
                if((display&2)!=0)replied=true;
                if(watched&&replied&&display==0&&server.computeOnServer(s->group[0].distanceToSqr(group[1])<12))break;
            }
            double distance=server.computeOnServer(s->group[0].distanceTo(group[1]));
            if(!drummed||!replied||!watched||distance>=4||!server.computeOnServer(s->s.overworld().getBlockState(
                    new net.minecraft.core.BlockPos(x,y,z-1)).is(net.minecraft.world.level.block.Blocks.JUNGLE_LOG)))
                throw new AssertionError("Drum "+duration+" answer "+replied+" gap "+distance);
            System.out.println("CHIMP_DRUM reply=true intact=true ticks="+duration+" distance="+distance);
        }
        System.out.println("CHIMP_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
