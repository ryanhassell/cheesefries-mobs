package org.realisticworldgen.fabric.sled;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Reindeer;
import org.realisticworldgen.fabric.PowderSnowLayerBlock;
import org.realisticworldgen.fabric.SnowloggedVegetationBlock;
import org.realisticworldgen.fabric.mob.ScatterGoal;

/** The resolved lead and the sled's current roster must agree. Never retain the holder or its slot. */
final class TowGoal extends Goal {
    private static final double MAX_SPEED = .48;
    private static final double EPS = 1e-6;
    private final Mob mob;

    private TowGoal(Mob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    static void install(Mob mob) {
        if (!(mob instanceof Wolf || mob instanceof Reindeer) || mob.level().isClientSide()) return;
        var selector = mob.getGoalSelector();
        for (var existing : selector.getAvailableGoals()) {
            if (existing.getGoal() instanceof TowGoal) return;
        }
        TowGoal tow = new TowGoal(mob);
        if (mob instanceof Reindeer) guardScatter(selector, tow::canUse);
        selector.addGoal(0, tow);
    }

    // Scatter is non-interruptible and sees a Survival driver as a threat. Priority alone
    // cannot take MOVE from it. Keep its exact position, instance and existing run while
    // waiting for a saved link. Only a resolved, working hitch supersedes it.
    static void guardScatter(GoalSelector selector, BooleanSupplier pulling) {
        var goals = selector.getAvailableGoals();
        var order = new ArrayList<>(goals);
        for (int i = 0; i < order.size(); i++) {
            var old = order.get(i);
            if (!(old.getGoal() instanceof ScatterGoal)) continue;
            var guarded = new WrappedGoal(old.getPriority(), old) {
                @Override public Goal getGoal() { return old.getGoal(); }
                @Override public boolean canUse() { return !pulling.getAsBoolean() && old.canUse(); }
                @Override public boolean canContinueToUse() {
                    return !pulling.getAsBoolean() && old.canContinueToUse();
                }
            };
            if (old.isRunning()) guarded.start(); // WrappedGoal.start is idempotent.
            order.set(i, guarded);
            goals.clear();
            goals.addAll(order);
            return;
        }
    }

    private Sled holder() {
        var lead = mob.getLeashData();
        if (lead == null || !(lead.leashHolder instanceof Sled sled) || !sled.isAlive()
                || sled.level() != mob.level() || !mob.isAlive() || mob.isBaby() || mob.isNoAi()
                || mob.isPassenger() || mob.isVehicle() || mob.isInLiquid()) return null;
        if (mob instanceof Wolf wolf && (!wolf.isTame() || wolf.getOwnerReference() == null
                || wolf.isOrderedToSit() || wolf.isInSittingPose())) return null;
        return mob.level() instanceof ServerLevel level && level.isPositionEntityTicking(sled.blockPosition())
                && level.isPositionEntityTicking(mob.blockPosition()) ? sled : null;
    }

    @Override public boolean canUse() {
        Sled sled = holder();
        return sled != null && sled.towPoint(mob) != null;
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void tick() {
        // Running goals can tick between selector passes, including just after a detach.
        Sled sled = holder();
        if (sled == null) return;
        Vec3 slot = sled.towPoint(mob);
        if (slot == null) return;

        // Vanilla closeRangeLeashBehaviour can already have ordered a walk *back* to the sled.
        // Cancel it before navigation and MoveControl tick. Leave no route or throttle on release.
        mob.getNavigation().stop();
        mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0);
        mob.setXxa(0);
        mob.setZza(0);
        float yaw = sled.getYRot();
        if (Float.isFinite(yaw)) {
            float facing = Mth.approachDegrees(mob.getYRot(), yaw, 30);
            mob.setYRot(facing);
            mob.setYBodyRot(facing);
            mob.setYHeadRot(facing);
        }

        Vec3 v = steer(slot.x - mob.getX(), slot.z - mob.getZ(), yaw, sled.travelSpeed());
        if (v != Vec3.ZERO) {
            Passage way = passage(mob.level(), mob.getBoundingBox(), v, mob.maxUpStep(), mob.onGround());
            if (way == Passage.BLOCKED) v = Vec3.ZERO;
            else if (way == Passage.JUMP) mob.getJumpControl().jump();
        }
        // Horizontal velocity, not additive acceleration on ice. Vanilla still moves the box,
        // applies gravity, jumps and resolves clipping during travel.
        mob.setDeltaMovement(v.x, mob.getDeltaMovement().y, v.z);
    }

    static Vec3 steer(double dx, double dz, float yaw, double speed) {
        if (!Double.isFinite(dx) || !Double.isFinite(dz) || !Float.isFinite(yaw)
                || !Double.isFinite(speed)) return Vec3.ZERO;
        if (speed == 0 && dx * dx + dz * dz < .03 * .03) return Vec3.ZERO;
        double angle = Math.toRadians(yaw);
        double x = .3 * dx - Math.sin(angle) * speed;
        double z = .3 * dz + Math.cos(angle) * speed;
        double length = Math.hypot(x, z);
        if (!Double.isFinite(length) || length < EPS) return Vec3.ZERO;
        double scale = Math.min(1, (speed == 0 ? .24 : MAX_SPEED) / length);
        return new Vec3(x * scale, 0, z * scale);
    }

    enum Passage { WALK, JUMP, BLOCKED }

    /** Only the swept footprint for this tick. Check the whole width and reserve room for a
     * normal jump even where the rear of the animal is still under a low roof. */
    @SuppressWarnings("deprecation") // Check chunk presence without acquiring a chunk.
    static Passage passage(LevelReader level, AABB body, Vec3 v, double step, boolean grounded) {
        AABB sweep = body.expandTowards(v.x, 0, v.z);
        int x0 = Mth.floor(sweep.minX + EPS), x1 = Mth.floor(sweep.maxX - EPS);
        int z0 = Mth.floor(sweep.minZ + EPS), z1 = Mth.floor(sweep.maxZ - EPS);
        double feet = body.minY;
        double lowest = feet - (grounded ? 1 : 1.3);
        int bottom = Mth.floor(lowest - EPS), top = Mth.floor(body.maxY + 1.26 - EPS);
        double rise = 0, roof = Double.POSITIVE_INFINITY;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            if (!level.hasChunk(x >> 4, z >> 4)) return Passage.BLOCKED;
            boolean supported = false;
            for (int y = top; y >= bottom; y--) {
                var state = level.getBlockState(pos.set(x, y, z));
                if (state.isAir()) continue;
                if (!state.getFluidState().isEmpty() || state.is(Blocks.POWDER_SNOW)
                        || PowderSnowLayerBlock.freezes(state) || SnowloggedVegetationBlock.powderFreezes(state)
                        || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS)
                        || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)
                        || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)) {
                    if (!retreating(body, v, x, z)) roof = Math.min(roof, y);
                    continue;
                }
                var shape = state.getCollisionShape(level, pos);
                if (shape.isEmpty()) continue;
                double surface = y + shape.max(Axis.Y);
                if (surface > feet + 1 + EPS) {
                    roof = Math.min(roof, y + shape.min(Axis.Y));
                    continue;
                }
                if (surface < lowest - EPS) break;
                if (shape.max(Axis.Y, .5, .5) < shape.max(Axis.Y) - EPS) return Passage.BLOCKED;
                rise = Math.max(rise, surface - feet);
                supported = true;
                break;
            }
            // A paw may already overhang a drop when hitched. Allow retreat only if
            // this old, unsupported column is behind us and its overlap is shrinking.
            if (!supported && !retreating(body, v, x, z)) return Passage.BLOCKED;
        }
        boolean jump = grounded && rise > step + EPS;
        if (roof + EPS < body.maxY + (jump ? 1.26 : rise)) return Passage.BLOCKED;
        return jump ? Passage.JUMP : Passage.WALK;
    }

    private static boolean retreating(AABB b, Vec3 v, int x, int z) {
        if (x >= b.maxX || x + 1 <= b.minX || z >= b.maxZ || z + 1 <= b.minZ) return false;
        double cx = (b.minX + b.maxX) * .5, cz = (b.minZ + b.maxZ) * .5;
        double awayX = v.x * (cx - Math.clamp(cx, x, x + 1));
        double awayZ = v.z * (cz - Math.clamp(cz, z, z + 1));
        return awayX >= 0 && awayZ >= 0 && awayX + awayZ > 0;
    }
}
