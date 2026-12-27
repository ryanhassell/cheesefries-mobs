package org.realisticworldgen.client;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.sled.Sled;

/** Only the local rider's interpolated travel. Neither speed nor team is client state. */
final class SledTravel {
    enum Track { NONE, SNOW, ICE }
    private UUID ride;
    private Vec3 previous;
    private int tick, moving, beat;
    private double distance;

    void tick(Minecraft game) {
        var player = game.player;
        var level = game.level;
        if (player == null || level == null || game.isPaused() || !level.tickRateManager().runsNormally()
                || !(player.getVehicle() instanceof Sled sled) || sled.level() != level || sled.isRemoved()
                || game.getCameraEntity() != player || player.isSpectator() || !player.isAlive()
                || !sled.onGround() || sled.isInLiquid() || sled.isInPowderSnow || sled.isInvisible()) {
            ride = null;
            return;
        }
        Vec3 from = previous;
        Vec3 to = sled.position();
        if (!advance(sled.getUUID(), sled.tickCount, to)) return;

        var particles = game.options.particles().get();
        boolean audio = soundDue() && !sled.isSilent() && game.options.getFinalSoundSourceVolume(SoundSource.NEUTRAL) > 0;
        if (!audio && !wispDue(particles)) return;
        double dx = to.x - from.x, dz = to.z - from.z;
        double speed = Math.sqrt(dx * dx + dz * dz);
        // Runners lie at +/- 8 texels. Probe behind the axle in the direction actually travelled.
        double side = ((particles == ParticleStatus.DECREASED ? beat / 2 : beat) & 1) == 0 ? .5 : -.5;
        double x = to.x + (side * dz - .30 * dx) / speed;
        double z = to.z - (side * dx + .30 * dz) / speed;
        Track track = contact(level, x, to.y, z);
        if (track == Track.NONE) return;
        if (audio) {
            // Pack the snow softly, or let the wooden runner knock on hard ice. No glass cracks.
            var hit = (track == Track.SNOW ? SoundEvents.SNOW : SoundEvents.WOOD).hitSound();
            if (hit.isPresent()) level.playLocalSound(x, to.y, z, hit.get().value(), SoundSource.NEUTRAL,
                    gain(track, speed), .73F + ThreadLocalRandom.current().nextFloat() * .11F, false);
        }
        if (track == Track.SNOW && wispDue(particles)) {
            var flake = game.particleEngine.createParticle(ParticleTypes.SNOWFLAKE, x, to.y + .15, z, 0, 0, 0);
            if (flake != null) {
                flake.scale(.62F);
                flake.setLifetime(7);
                flake.setParticleSpeed(side * dz * .15 - dx * .07, .038, -side * dx * .15 - dz * .07);
            }
        }
    }

    boolean advance(UUID id, int now, Vec3 pos) {
        if (id.equals(ride) && now == tick) return false;
        boolean continuous = id.equals(ride) && now == tick + 1;
        Vec3 from = previous;
        previous = pos;
        tick = now;
        ride = id;
        double speed = continuous ? Math.hypot(pos.x - from.x, pos.z - from.z) : 0;
        if (!continuous || !(speed >= .08 && speed <= .55 && Math.abs(pos.y - from.y) < .04)) {
            distance = 0;
            moving = beat = 0;
            return false;
        }
        distance += speed;
        if (++moving < 7 || distance < 2.8 + .15 * (beat % 5)) return false;
        moving = 0;
        distance = 0;
        beat = (beat + 1) % 60;
        return true;
    }

    boolean soundDue() { return beat % 3 == 0; }

    boolean wispDue(ParticleStatus status) {
        return status == ParticleStatus.ALL || status == ParticleStatus.DECREASED && (beat & 1) == 0;
    }

    static float gain(Track track, double speed) {
        return (track == Track.SNOW ? .065F : .045F) * (float) Math.min(1, speed / .42);
    }

    private static Track contact(ClientLevel level, double x, double y, double z) {
        BlockPos pos = BlockPos.containing(x, y - .001, z);
        if (!level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return Track.NONE;
        var floor = level.getBlockState(pos);
        if (!floor.getFluidState().isEmpty()) return Track.NONE;
        int layers = layers(floor);
        if (layers > 0) return layered(y - pos.getY(), layers);
        if (Math.abs(y - pos.getY() - 1) > .001) return Track.NONE;
        var above = level.getBlockState(pos.above());
        if (!above.isAir()) {
            int cover = layers(above);
            return cover == 1 && floor.isCollisionShapeFullBlock(level, pos) ? Track.SNOW : Track.NONE;
        }
        if (floor.is(Blocks.SNOW_BLOCK)) return Track.SNOW;
        return floor.is(BlockTags.ICE) ? Track.ICE : Track.NONE;
    }

    private static int layers(BlockState state) {
        return state.getBlock() instanceof SnowLayerBlock ? state.getValue(SnowLayerBlock.LAYERS) : 0;
    }

    // Vanilla and SurfaceSnowBlock collide one layer below their outline.
    static Track layered(double localY, int layers) {
        return Math.abs(localY - (layers - 1) / 8.0) <= .001 ? Track.SNOW : Track.NONE;
    }
}
