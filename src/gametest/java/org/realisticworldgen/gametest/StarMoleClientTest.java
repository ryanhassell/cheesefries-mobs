package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.StarMoleRenderer;
import org.realisticworldgen.fabric.fauna.StarMole;
import org.realisticworldgen.fabric.fauna.StarMoleContent;
/** Check the encounter and its client animation on the water. */
public final class StarMoleClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-4)+" "+(y-2)+" "+(z-4)+" "+(x+5)+" "+(y-2)+" "+(z+4)+" minecraft:stone");
            server.runCommand("setblock "+x+" "+(y-1)+" "+z+" minecraft:mud");
            for(int pass=0;pass<2;pass++) {
                server.runCommand("setblock "+(x+1)+" "+(y-1)+" "+z+" minecraft:water");
                var mole=server.computeOnServer(s->{
                    var level=s.overworld();
                    var a=StarMoleContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    a.snapTo(x+.5,y,z+.5,-90,0);
                    a.setHealth(3);
                    a.setPersistenceRequired();
                    if(!level.addFreshEntity(a))throw new AssertionError("Mole");
                    return a;
                });
                int seen=0;
                for(int i=0;i<86;i++) {
                    context.waitTicks(1);
                    seen|=context.computeOnClient(c->{
                        var a=(StarMole)c.level.getEntity(mole.getId());
                        if(a==null)return 0;
                        var renderer=(StarMoleRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                        var state=renderer.createRenderState(a,.5F);
                        return (state.feel>.72?1:0)|(state.dig>.72?2:0)|(state.chew?4:0);
                    });
                    if(i==16&&pass==0)server.runCommand("setblock "+(x+1)+" "+(y-1)+" "+z+" minecraft:stone");
                }
                boolean full=pass==1;
                if(seen!=(full?7:1)||!server.computeOnServer(s->mole.getHealth()==(full?5:3)
                        &&s.overworld().getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.MUD)))
                    throw new AssertionError("Soil "+seen+" "+mole.position()+" "+mole.getHealth()+" "+mole.action());
                server.runOnServer(s->mole.discard());
            }
            System.out.println("MOLE_BANK feel=true rake=true worm=true dry=true soil=true");
        }
        System.out.println("MOLE_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
