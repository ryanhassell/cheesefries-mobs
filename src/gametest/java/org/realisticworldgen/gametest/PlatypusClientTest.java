package org.realisticworldgen.gametest;

import java.util.Objects;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.fabric.Platypus;
import org.realisticworldgen.fabric.PlatypusContent;

/** A dry bank and a five-block-deep pond. Movement is entirely autonomous after placement. */
public final class PlatypusClientTest implements FabricClientGameTest {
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
            var pos = server.computeOnServer(s -> world.getConnection().getServerPlayer().blockPosition().above(18));
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            server.runCommand("tp @a " + x + " " + (y+2) + " " + z);
            server.runCommand("fill "+(x-10)+" "+(y-6)+" "+(z-10)+" "+(x+10)+" "+(y-1)+" "+(z+10)+" minecraft:clay");
            server.runCommand("fill "+(x-6)+" "+(y-5)+" "+(z-6)+" "+(x+6)+" "+(y-1)+" "+(z+6)+" minecraft:water");
            server.runCommand("tp @a " + (x+.5) + " " + y + " " + (z-8.5));
            var id = server.computeOnServer(s -> {
                var level = s.overworld();
                var animal = Objects.requireNonNull(PlatypusContent.PLATYPUS.create(level, EntitySpawnReason.COMMAND));
                animal.setPos(x + 7.5, y, z + .5);
                animal.setHealth(7);
                if (!level.addFreshEntity(animal)) throw new AssertionError("No platypus");
                return animal.getUUID();
            });
            boolean entered = false, probed = false, chewed = false, fed = false;
            double deepest = 0;
            for (int step = 0; step < 320; step++) {
                context.waitTicks(3);
                var info = server.computeOnServer(s -> {
                    var animal = (Platypus) Objects.requireNonNull(s.overworld().getEntity(id));
                    return new double[]{animal.isInWater() ? 1 : 0, animal.isUnderWater() ? 1 : 0, y - animal.getY(),
                            animal.probing() ? 1 : 0, animal.chewing() ? 1 : 0, animal.getHealth(),
                            animal.getAirSupply(), animal.getX() - x, animal.getZ() - z};
                });
                if (step % 20 == 0) System.out.println("POND " + step + " " + java.util.Arrays.toString(info));
                entered |= info[0] == 1;
                deepest = Math.max(deepest, info[2]);
                if (info[3] == 1 && info[1] == 1 && info[2] > 4) probed = true;
                if (probed && info[4] == 1 && info[1] == 0 && info[0] == 1) chewed = true;
                if (info[6] <= 0 || info[5] < 7) throw new AssertionError("Diver hurt");
                if (chewed && info[5] == 8 && info[4] == 0) {
                    fed = true;
                    break;
                }
            }
            System.out.println("POND_RESULT entered=" + entered + " depth=" + deepest + " probe=" + probed
                    + " chew=" + chewed + " fed=" + fed);
            if (!entered || !probed || !chewed || !fed) throw new AssertionError("Foraging cycle incomplete");
        }
        System.out.println("PLATYPUS_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
