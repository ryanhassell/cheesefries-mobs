package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.HornedLizardRenderer;
import org.realisticworldgen.fabric.fauna.HornedLizard;
import org.realisticworldgen.fabric.fauna.HornedLizardContent;
/** Check the encounter and its client animation on sand. */
public final class HornedLizardClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-15)+" "+(y-2)+" "+(z-15)+" "+(x+15)+" "+(y-2)+" "+(z+15)+" minecraft:stone");
            server.runCommand("fill "+(x-15)+" "+(y-1)+" "+(z-15)+" "+(x+15)+" "+(y-1)+" "+(z+15)+" minecraft:sand");
            server.runCommand("tp @a "+(x-9.5)+" "+y+" "+(z+.5));
            server.runCommand("time set midnight");
            context.waitTicks(5);
            var lizard=server.computeOnServer(s->{
                var a=HornedLizardContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y,z+.5,0,0);
                a.setPersistenceRequired();
                if(!s.overworld().addFreshEntity(a))throw new AssertionError("Spawn");
                return a;
            });
            int seen=0;
            for(int i=0;i<65;i++) {
                context.waitTicks(1);
                seen|=context.computeOnClient(c->{
                    var a=(HornedLizard)c.level.getEntity(lizard.getId());
                    if(a==null)return 0;
                    var renderer=(HornedLizardRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    float f=renderer.createRenderState(a,.5F).buried;
                    return f>.98?2:f>.05?1:0;
                });
            }
            if(seen!=3||!server.computeOnServer(s->lizard.depth()==1&&lizard.blockPosition().equals(pos)
                    &&s.overworld().getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.SAND)))
                throw new AssertionError("Depth "+seen+" "+lizard.depth());
            server.runCommand("fill "+(x-3)+" "+(y-1)+" "+(z-3)+" "+(x+3)+" "+(y-1)+" "+(z+3)+" minecraft:stone");
            context.waitTicks(30);
            if(!server.computeOnServer(s->lizard.depth()==0)
                    ||!context.computeOnClient(c->((HornedLizard)c.level.getEntity(lizard.getId())).buried==0))
                throw new AssertionError("Should emerge on stone");
            System.out.println("HORN_HIDE shuffle=true covered=true intact=true emerge=true");
        }
        System.out.println("HORN_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
