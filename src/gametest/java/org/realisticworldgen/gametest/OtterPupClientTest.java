package org.realisticworldgen.gametest;

import java.util.Objects;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.AgeableMob;
import org.realisticworldgen.client.RiverOtterRenderState;
import org.realisticworldgen.client.RiverOtterRenderer;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.StreamLife;

/** A family on an isolated bank, followed by a controlled swim and growth check. */
public final class OtterPupClientTest implements FabricClientGameTest {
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
            server.runCommand("tp @a " + (x+.5) + " " + y + " " + (z-7.5));
            var pair = server.computeOnServer(s -> {
                var level = s.overworld();
                var type = StreamLife.RIVER_OTTER;
                var adult = Objects.requireNonNull(type.create(level, EntitySpawnReason.NATURAL));
                var pup = Objects.requireNonNull(type.create(level, EntitySpawnReason.NATURAL));
                adult.setPos(x+3.5, y, z+.5);
                pup.setPos(x-3.5, y, z+.5);
                var difficulty = level.getCurrentDifficultyAt(pos);
                // LandStock passes each successful member's group data to the next.
                // Fix the baby roll to test both ages on every seed.
                var data = adult.finalizeSpawn(level, difficulty, EntitySpawnReason.NATURAL,
                        new AgeableMob.AgeableMobGroupData(1F));
                pup.finalizeSpawn(level, difficulty, EntitySpawnReason.NATURAL, data);
                adult.setNoAi(true);
                if (adult.isBaby() || !pup.isBaby()) throw new AssertionError("Group ages");
                if (!level.addFreshEntity(adult) || !level.addFreshEntity(pup)) throw new AssertionError("Spawn");
                return java.util.List.of(adult.getUUID(), pup.getUUID());
            });
            var young = pair.get(1);
            double distance = 7;
            for (int i=0; i<60 && distance>2.95; i++) {
                context.waitTicks(3);
                distance = server.computeOnServer(s -> {
                    var level = s.overworld();
                    return (double)Objects.requireNonNull(level.getEntity(young))
                            .distanceTo(Objects.requireNonNull(level.getEntity(pair.get(0))));
                });
            }
            System.out.println("PUP_FOLLOW start=7 end=" + distance);
            if (distance>2.95) throw new AssertionError("Pup did not catch up");
            server.runCommand("fill "+(x-6)+" "+(y-5)+" "+(z-6)+" "+(x-1)+" "+(y-1)+" "+(z+6)+" minecraft:water");
            server.runOnServer(s -> {
                var pup = (RiverOtter)Objects.requireNonNull(s.overworld().getEntity(young));
                pup.setNoAi(true);
                pup.setPos(x-3.5, y-2, z+.5);
                pup.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                pup.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COD));
            });
            for (boolean baby : new boolean[]{true,false}) {
                if (!baby) server.runOnServer(s -> {
                    var pup = (RiverOtter)Objects.requireNonNull(s.overworld().getEntity(young));
                    pup.setAge(0);
                });
                context.waitTicks(28);
                context.runOnClient(client -> {
                    for (var e : client.level.entitiesForRendering()) {
                        if (!(e instanceof RiverOtter animal) || !e.getUUID().equals(young)) continue;
                        var renderer = (RiverOtterRenderer)client.getEntityRenderDispatcher().getRenderer(animal);
                        RiverOtterRenderState state = renderer.createRenderState(animal, .5F);
                        String skin = renderer.getTextureLocation(state).getPath();
                        System.out.println("PUP_SKIN " + skin + " swim=" + state.swim + " young=" + state.isBaby);
                        if (state.isBaby != baby || !skin.endsWith(baby ? "/river_otter_pup.png" : "/river_otter.png")
                                || state.swim < .8F || animal.getMainHandItem().isEmpty()) {
                            throw new AssertionError("Swim, held fish or age transition");
                        }
                        return;
                    }
                    throw new AssertionError("Lost otter");
                });
            }
            server.runOnServer(s -> {
                var level = s.overworld();
                for (int i=0; i<2; i++) {
                    var adult = (RiverOtter)Objects.requireNonNull(level.getEntity(pair.get(i)));
                    adult.setPos(x+3.5+i, y, z+.5);
                    adult.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                    adult.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                    adult.setNoAi(false);
                    adult.setInLove(null);
                }
            });
            boolean born = false;
            for (int i=0; i<50 && !born; i++) {
                context.waitTicks(4);
                born = server.computeOnServer(s -> !s.overworld().getEntitiesOfClass(RiverOtter.class,
                        new net.minecraft.world.phys.AABB(pos).inflate(12, 4, 12), RiverOtter::isBaby).isEmpty());
            }
            if (!born) throw new AssertionError("Pair never bred");
            System.out.println("PUP_BORN");
        }
        System.out.println("PUP_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
