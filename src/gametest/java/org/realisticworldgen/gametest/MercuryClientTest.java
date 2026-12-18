package org.realisticworldgen.gametest;

import java.util.Objects;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.PlanetBiomeSource;
import org.realisticworldgen.fabric.PlanetChunkGenerator;
import org.realisticworldgen.fabric.mercury.MercuryContent;
import org.realisticworldgen.fabric.mercury.QuicksilverLurker;
import org.realisticworldgen.planet.MercuryCaves;

/** Run as the sole Fabric client game test in an isolated profile, with and without Biomes. */
public final class MercuryClientTest implements FabricClientGameTest {
    private static boolean eligible(ServerLevel level, BlockPos pos) {
        return SpawnPlacements.isSpawnPositionOk(MercuryContent.LURKER, level, pos)
                && SpawnPlacements.checkSpawnRules(MercuryContent.LURKER, level, EntitySpawnReason.NATURAL,
                        pos, level.getRandom());
    }

    private static boolean listed(ServerLevel level, BlockPos pos) {
        var gen = level.getChunkSource().getGenerator();
        return gen.getMobsAt(level, level.structureManager(), MobCategory.MONSTER, pos)
                .unwrap().stream().anyMatch(e -> e.value().type() == MercuryContent.LURKER);
    }

    private static void encounter(ServerLevel level, BlockPos pos) {
        var mob = Objects.requireNonNull(MercuryContent.LURKER.create(level, EntitySpawnReason.COMMAND));
        var target = Objects.requireNonNull(MercuryContent.LURKER.create(level, EntitySpawnReason.COMMAND));
        // These unattached mobs tick for the effect duration. Their AI must not hunt the nearby test player.
        mob.setNoAi(true);
        target.setNoAi(true);
        target.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        mob.setPos(target.getX() + 1, target.getY(), target.getZ());
        target.hurtServer(level, level.damageSources().magic(), 4);
        if (mob.doHurtTarget(level, target) || target.hasEffect(MercuryContent.POISONING))
            throw new AssertionError("Rejected hit poisoned target");
        for (int tick = 0; tick < 22; tick++) target.tick();
        if (!mob.doHurtTarget(level, target)) throw new AssertionError("No damage");
        var effect = target.getEffect(MercuryContent.POISONING);
        if (effect == null || effect.getDuration() != 160 || effect.getEffect().value().isBeneficial())
            throw new AssertionError("Wrong effect");
        float start = target.getHealth();
        for (int tick = 0; tick < 161; tick++) target.tick();
        if (target.hasEffect(MercuryContent.POISONING) || target.getHealth() != start - 4)
            throw new AssertionError("Poison failed " + start + " -> " + target.getHealth());
        target.setHealth(1.5F);
        for (int tick = 0; tick < 22; tick++) target.tick();
        MercuryContent.POISONING.value().applyEffectTick(level, target, 0);
        if (target.getHealth() != 1) throw new AssertionError("Nonlethal floor failed");
        target.discard();
        mob.discard();
        System.out.println("MERCURY_HIT missed=clean duration=160 damage=4 floor=1");
    }

    @Override public void runTest(ClientGameTestContext context) {
        boolean biomes = FabricLoader.getInstance().isModLoaded("cheesefries_biomes");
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
            var site = server.computeOnServer(s -> {
                var level = s.overworld();
                var gen = (PlanetChunkGenerator) level.getChunkSource().getGenerator();
                if (((PlanetBiomeSource) gen.getBiomeSource()).hasMercuryCaves() != biomes)
                    throw new AssertionError("Unexpected biome configuration");
                var origin = world.getConnection().getServerPlayer().blockPosition();
                if (listed(level, origin) || eligible(level, origin)) throw new AssertionError("Surface spawn leak");
                encounter(level, origin);
                if (world.getConnection().getServerPlayer().hasEffect(MercuryContent.POISONING))
                    throw new AssertionError("Damage fixture leaked into pursuit");
                return MercuryCaves.of(gen.model()).chambers().stream().map(MercuryCaves.Chamber::locateCell)
                        .filter(Objects::nonNull).map(c -> new BlockPos(c.x(), c.y(), c.z()))
                        .findFirst().orElseThrow();
            });
            // An isolated platform keeps the player in sight over the entire approach.
            var floor = server.computeOnServer(s -> world.getConnection().getServerPlayer().blockPosition().above(18));
            int x = floor.getX(), y = floor.getY(), z = floor.getZ();
            server.runCommand("gamemode spectator @a");
            server.runCommand("fill " + (x-6)+" "+(y-1)+" "+(z-6)+" "+(x+6)+" "+(y-1)+" "+(z+6)+" minecraft:stone");
            server.runCommand("tp @a " + (x + .5) + " " + y + " " + (z + .5) + " 0 0");
            server.runCommand("gamemode survival @a");
            context.waitTicks(80);
            var id = server.computeOnServer(s -> {
                var level = s.overworld();
                var mob = Objects.requireNonNull(MercuryContent.LURKER.create(level, EntitySpawnReason.COMMAND));
                mob.setPos(x + .5, y, z + 4.5);
                if (!level.addFreshEntity(mob)) throw new AssertionError("No attacker");
                return mob.getUUID();
            });
            boolean hit = false;
            double advance = 0;
            for (int t = 0; t < 80; t++) {
                context.waitTicks(1);
                var info = server.computeOnServer(s -> {
                    var player = world.getConnection().getServerPlayer();
                    var mob = (QuicksilverLurker) Objects.requireNonNull(s.overworld().getEntity(id));
                    boolean infected = player.hasEffect(MercuryContent.POISONING);
                    return new double[]{infected ? 1 : 0, player.getHealth(), mob.getZ(), mob.getTarget() == player ? 1 : 0};
                });
                advance = Math.max(advance, z + 4.5 - info[2]);
                if (info[0] > 0) {
                    System.out.println("MERCURY_CONTACT " + java.util.Arrays.toString(info));
                    if (info[1] >= 20 || advance < 1.5 || info[3] != 1) throw new AssertionError("No pursuit " + java.util.Arrays.toString(info) + " advance=" + advance);
                    hit = true;
                    break;
                }
            }
            if (!hit) throw new AssertionError("Lurker failed to hunt player, advance=" + advance);
            server.computeOnServer(s -> {
                Objects.requireNonNull(s.overworld().getEntity(id)).discard();
                world.getConnection().getServerPlayer().removeEffect(MercuryContent.POISONING);
                return true;
            });
            System.out.println("MERCURY_HUNT poisoned=true advance=" + advance);
            System.out.println("MERCURY_SITE " + site);
            server.runCommand("gamemode spectator @a");
            server.runCommand("tp @a " + (site.getX() + 32.5) + " " + site.getY() + " " + (site.getZ() + .5));
            for (int i = 0; !server.computeOnServer(s -> s.overworld().hasChunkAt(site)); i++) {
                if (i > 120) throw new AssertionError("Unloaded chamber");
                context.waitTicks(6);
            }
            context.waitTicks(20);
            server.runCommand("gamemode creative @a");
            server.computeOnServer(s -> {
                var level = s.overworld();
                var spots = new java.util.ArrayList<BlockPos>();
                int rows = 0;
                for (var p : BlockPos.betweenClosed(site.offset(-7, -3, -7), site.offset(7, 3, 7))) {
                    if (!level.isEmptyBlock(p) || !level.getBlockState(p.below()).isSolid()) continue;
                    if (listed(level, p)) rows++;
                    if (eligible(level, p)) spots.add(p.immutable());
                }
                System.out.println("MERCURY_FLOOR " + site + " listed=" + rows + " eligible=" + spots.size());
                if (biomes != (rows > 0) || biomes != !spots.isEmpty()) throw new AssertionError("Cave spawn rules");
                if (biomes) {
                    var bounds = new AABB(site).inflate(24);
                    for (int i = 0; i < 240 && level.getEntitiesOfClass(QuicksilverLurker.class, bounds).isEmpty(); i++)
                        NaturalSpawner.spawnCategoryForPosition(MobCategory.MONSTER, level, spots.get(i % spots.size()));
                    var mobs = level.getEntitiesOfClass(QuicksilverLurker.class, bounds);
                    if (mobs.isEmpty()) throw new AssertionError("No natural spawn");
                    System.out.println("MERCURY_SPAWN " + mobs.size() + " at " + mobs.getFirst().blockPosition());
                }
                return true;
            });
            context.waitTicks(12);
        }
        System.out.println("LURKER_OK biomes=" + biomes);
        System.out.println("RELEASE_CLIENT_OK");
    }
}
