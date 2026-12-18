package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.FlyingFoxRenderer;
import org.realisticworldgen.fabric.fauna.FlyingFox;
import org.realisticworldgen.fabric.fauna.FlyingFoxContent;
/** Exercise the pose and a tree transfer in the same world. */
public final class FlyingFoxClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+x+" "+(y+6)+" "+(z-3)+" "+x+" "+(y+6)+" "+(z+3)+" minecraft:jungle_log");
            server.runCommand("fill "+(x+10)+" "+(y+6)+" "+(z-4)+" "+(x+12)+" "+(y+6)+" "+(z+4)+" minecraft:cherry_leaves[persistent=true]");
            var bats=server.computeOnServer(s->{
                var level=s.overworld();
                var group=new java.util.ArrayList<FlyingFox>();
                for(int i=-2;i<=2;i+=2) {
                    var a=FlyingFoxContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    a.snapTo(x+.5,y+5,z+i+.5,-90,0);
                    a.setHealth(5);
                    if(!level.addFreshEntity(a))throw new AssertionError("Add");
                    group.add(a);
                }
                return group;
            });
            context.waitTicks(36);
            context.runOnClient(c->{
                for(var bat:bats) {
                    var a=(FlyingFox)c.level.getEntity(bat.getId());
                    var renderer=(FlyingFoxRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.5F);
                    if(state.hang<.95F||state.fly>.04F)throw new AssertionError("Day");
                }
            });
            server.runCommand("time set midnight");
            int flight=0,ate=0;
            var ticks=new int[]{-1,-1,-1};
            for(int t=0;t<300;t+=2) {
                context.waitTicks(2);
                int flags=context.computeOnClient(c->{
                    int mask=0;
                    for(int i=0;i<3;i++) {
                        var a=(FlyingFox)c.level.getEntity(bats.get(i).getId());
                        if(a==null)continue;
                        var renderer=(FlyingFoxRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                        var state=renderer.createRenderState(a,.6F);
                        if(state.fly>.95F)mask|=1<<i;
                        if(state.feed>.9F&&a.getX()>x+9.9)mask|=8<<i;
                    }
                    return mask;
                });
                for(int i=0;i<3;i++)if(ticks[i]<0&&(flags&(1<<i))!=0)ticks[i]=t;
                flight|=flags&7;
                ate|=flags>>3;
                if(ate==7&&server.computeOnServer(s->bats.stream().allMatch(a->a.getHealth()==6&&a.posture()==FlyingFox.HANG)))break;
            }
            if(flight!=7||ate!=7||!server.computeOnServer(s->bats.stream().allMatch(a->a.getHealth()==6&&a.posture()==FlyingFox.HANG)))
                throw new AssertionError("Colony "+flight+" "+ate+" "+bats.stream().map(a->a.position()+" "+a.posture()).toList());
            if(server.computeOnServer(s->bats.stream().map(a->a.blockPosition()).distinct().count())!=3)
                throw new AssertionError("Duplicate perch");
            System.out.println("BAT_COLONY launched=3 fed=3 rested=true departures="+java.util.Arrays.toString(ticks));
        }
        System.out.println("FRUIT_BAT_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
