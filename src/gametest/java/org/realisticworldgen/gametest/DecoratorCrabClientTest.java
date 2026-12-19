package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.DecoratorCrabRenderer;
import org.realisticworldgen.fabric.fauna.DecoratorCrab;
import org.realisticworldgen.fabric.fauna.DecoratorCrabContent;
/** Check the encounter and its client animation on a submerged shelf. */
public final class DecoratorCrabClientTest implements FabricClientGameTest {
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
            var site=pos.east();
            var crab=server.computeOnServer(s->{
                var level=s.overworld();
                level.setBlock(site,net.minecraft.world.level.block.Blocks.SEAGRASS.defaultBlockState(),3);
                var a=DecoratorCrabContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y,z+.5,-90,0);
                a.setPersistenceRequired();
                if(!level.addFreshEntity(a))throw new AssertionError("Crab");
                return a;
            });
            int seen=0;
            for(int i=0;i<135&&seen!=7;i++) {
                context.waitTicks(1);
                seen|=context.computeOnClient(c->{
                    var a=(DecoratorCrab)c.level.getEntity(crab.getId());
                    if(a==null)return 0;
                    var state=((DecoratorCrabRenderer)c.getEntityRenderDispatcher().getRenderer(a)).createRenderState(a,.5F);
                    return (state.step>4&&state.step<20&&state.cover==0?1:0)
                            |(state.step>=23&&state.step<45&&state.cover==1?2:0)
                            |(state.step==0&&state.cover==1?4:0);
                });
            }
            if(seen!=7||!server.computeOnServer(s->s.overworld().getBlockState(site).is(net.minecraft.world.level.block.Blocks.WATER)
                    &&s.overworld().getBlockState(site.below()).is(net.minecraft.world.level.block.Blocks.SAND)))
                throw new AssertionError("Cover "+seen+" "+crab.position()+" "+crab.cover());
            System.out.println("DRESS_COVER bare=true snip=true tucked=true intact=true");
        }
        System.out.println("DRESS_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
