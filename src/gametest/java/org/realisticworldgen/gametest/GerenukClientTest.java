package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.GerenukRenderer;
import org.realisticworldgen.fabric.fauna.Gerenuk;
import org.realisticworldgen.fabric.fauna.GerenukContent;

/** An adult feeds on low acacia leaves and lowers itself if its branch disappears. */
public final class GerenukClientTest implements FabricClientGameTest {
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
            var leaf=pos.offset(0,2,-1);
            var brace=pos.offset(0,0,-2);
            server.runCommand("tp @a "+(x-7.5)+" "+y+" "+(z+.5));
            server.runCommand("fill "+x+" "+y+" "+(z-2)+" "+x+" "+(y+3)+" "+(z-2)+" minecraft:acacia_log");
            server.runCommand("setblock "+x+" "+(y+2)+" "+(z-1)+" minecraft:acacia_leaves[persistent=true]");
            var animal=server.computeOnServer(s->{
                var level=s.overworld();
                var g=GerenukContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                if(g==null)throw new AssertionError("No gerenuk");
                g.setUUID(new java.util.UUID(1000,Long.MIN_VALUE+1051));
                g.snapTo(x+.5,y,z+4.5,180,0);
                g.setPersistenceRequired();
                g.setHealth(g.getMaxHealth()-2);
                if(!level.addFreshEntity(g))throw new AssertionError("Add");
                if(!g.isFood(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ACACIA_LEAVES))
                        ||g.isFood(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WHEAT)))
                    throw new AssertionError("Diet");
                return g;
            });
            int waited=0;
            while(!server.computeOnServer(s->animal.browsing())&&waited<100) {
                context.waitTicks(2);
                waited+=2;
            }
            context.waitTicks(48);
            double offset=server.computeOnServer(s->{
                double gap=animal.distanceToSqr(x+.5,y,z+.5);
                if(!animal.browsing()||gap>.08||animal.getHealth()!=animal.getMaxHealth()-1)
                    throw new AssertionError("Browse "+animal.position()+" "+gap+" "+animal.getHealth());
                if(!s.overworld().getBlockState(leaf).is(net.minecraft.world.level.block.Blocks.ACACIA_LEAVES)
                        ||!s.overworld().getBlockState(brace).is(net.minecraft.world.level.block.Blocks.ACACIA_LOG))
                    throw new AssertionError("Tree damage");
                return Math.sqrt(gap);
            });
            context.runOnClient(c->{
                var g=(Gerenuk)c.level.getEntity(animal.getId());
                var r=(GerenukRenderer)c.getEntityRenderDispatcher().getRenderer(g);
                var state=r.createRenderState(g,.5F);
                if(!r.getTextureLocation(state).getPath().endsWith("/gerenuk.png")||!state.horned
                        ||state.reach<.99F||state.feeding<28)throw new AssertionError("Feeding pose");
            });
            server.runCommand("setblock "+x+" "+(y+2)+" "+(z-1)+" minecraft:air");
            context.waitTicks(22);
            if(server.computeOnServer(s->animal.browsing()))throw new AssertionError("Unsupported");
            context.runOnClient(c->{
                var g=(Gerenuk)c.level.getEntity(animal.getId());
                if(g.reach>.01F)throw new AssertionError("Recover");
            });
            System.out.println("GERENUK_REACH diet=true intact=true recovered=true offset="+offset+" waited="+waited);
        }
        System.out.println("GERENUK_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
