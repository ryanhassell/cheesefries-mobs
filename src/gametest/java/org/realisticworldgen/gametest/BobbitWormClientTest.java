package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.BobbitWormRenderer;
import org.realisticworldgen.fabric.fauna.BobbitWorm;
import org.realisticworldgen.fabric.fauna.BobbitWormContent;
/** Check the encounter and its client animation on a submerged shelf. */
public final class BobbitWormClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-11)+" "+(y-2)+" "+(z-11)+" "+(x+11)+" "+(y+18)+" "+(z+11)+" minecraft:glass");
            server.runCommand("fill "+(x-10)+" "+(y-1)+" "+(z-10)+" "+(x+10)+" "+(y+18)+" "+(z+10)+" minecraft:water");
            server.runCommand("tp @a "+(x+.5)+" "+(y+6)+" "+(z-4.5));
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("fill "+(x-10)+" "+(y-1)+" "+(z-10)+" "+(x+10)+" "+(y-1)+" "+(z+10)+" minecraft:sand");
            server.runCommand("tp @a "+(x+.5)+" "+(y+2)+" "+(z-4.5));
            context.waitTicks(12);
            var worm=server.computeOnServer(s->{
                var a=BobbitWormContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y,z+.5,0,0);
                a.setPersistenceRequired();
                if(!s.overworld().addFreshEntity(a))throw new AssertionError("Worm");
                return a;
            });
            var fish=server.computeOnServer(s->{
                var all=new net.minecraft.world.entity.animal.fish.AbstractFish[3];
                for(int i=0;i<3;i++) {
                    var a=net.minecraft.world.entity.EntityTypes.COD.create(s.overworld(),EntitySpawnReason.NATURAL);
                    a.snapTo(x+.24+i*.52,y+.48,z+.5,0,0);
                    if(i<2)a.setNoAi(true);
                    else a.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
                    a.setNoGravity(true);
                    if(i==0)a.setFromBucket(true);
                    if(i==1)a.setCustomName(net.minecraft.network.chat.Component.literal("Silver"));
                    if(!s.overworld().addFreshEntity(a))throw new AssertionError("Cod");
                    all[i]=a;
                }
                return all;
            });
            context.waitTicks(28);
            if(!server.computeOnServer(s->worm.action()==0&&worm.buried()))throw new AssertionError("Ambush started early");
            server.runOnServer(s->fish[2].snapTo(x+.5,y+.75,z+.5,0,0));
            int seen=0;
            for(int i=0;i<70;i++) {
                context.waitTicks(1);
                seen|=context.computeOnClient(c->{
                    var a=(BobbitWorm)c.level.getEntity(worm.getId());
                    if(a==null)return 0;
                    var state=((BobbitWormRenderer)c.getEntityRenderDispatcher().getRenderer(a)).createRenderState(a,.5F);
                    return (state.step>2&&state.step<10?1:0)|(state.step>12?2:0);
                });
            }
            if(seen!=3||!server.computeOnServer(s->fish[0].isAlive()&&fish[1].isAlive()&&!fish[2].isAlive()
                    &&worm.action()==0&&worm.buried()&&s.overworld().getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.SAND)))
                throw new AssertionError("Snap "+seen+" "+fish[2].position()+" "+worm.position());
            System.out.println("AMBUSH_BED hidden=true caught=true safe=2 intact=true");
        }
        System.out.println("AMBUSH_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
