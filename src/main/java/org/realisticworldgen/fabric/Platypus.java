package org.realisticworldgen.fabric;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.realisticworldgen.fabric.mob.BreathGoal;
import org.realisticworldgen.fabric.mob.DiveRhythm;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.TakeToWaterGoal;

/** A freshwater diver. It searches the bed for small prey, then chews at the surface. */
public final class Platypus extends PathfinderMob implements BreathGoal.Diver, ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    @Override public void readAdditionalSaveData(ValueInput input) {
        // Older residents have no saved marking. Keep their original plain bills.
        freshCoat = false;
        super.readAdditionalSaveData(input);
    }

    private static final EntityDataAccessor<Byte> ACTIVITY =
            SynchedEntityData.defineId(Platypus.class, EntityDataSerializers.BYTE);
    private static final byte IDLE = 0, PROBE = 1, CHEW = 2;
    private int submerged = -1;
    private int chewTicks;
    private int nextDive;
    private boolean holding;

    public Platypus(EntityType<? extends Platypus> type, Level level) {
        super(type, level);
        setPathfindingMalus(PathType.WATER, 0);
        setPathfindingMalus(PathType.WATER_BORDER, 0);
        moveControl = SwimControl.amphibious(this, 75, 12, SwimControl.factor(.095, .2));
        lookControl = new SwimControl.Look(this, 10);
    }

    static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.MOVEMENT_SPEED, .2)
                .add(Attributes.STEP_HEIGHT, 1).add(Attributes.FOLLOW_RANGE, 16);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACTIVITY, IDLE);
    }

    @Override protected PathNavigation createNavigation(Level level) { return new AmphibiousPathNavigation(this, level); }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new BreathGoal(this, this, 1.25));
        goalSelector.addGoal(1, new PanicGoal(this, 1.4));
        goalSelector.addGoal(2, new Forage());
        goalSelector.addGoal(3, new TakeToWaterGoal(this, 1, () -> chewTicks == 0));
        goalSelector.addGoal(4, new RandomSwimmingGoal(this, .85, 35) {
            @Override public boolean canUse() { return isInWater() && chewTicks == 0 && super.canUse(); }
        });
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, .75) {
            @Override public boolean canUse() { return !isInWater() && super.canUse(); }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6));
    }

    @Override public int getMaxAirSupply() { return 1600; }
    @Override protected int increaseAirSupply(int air) { return Math.min(air + 32, getMaxAirSupply()); }
    @Override public int underSince() { return submerged; }
    @Override public int diveBudget() { return chewTicks > 0 ? 0 : 620; }
    @Override public boolean hunting() { return false; }
    @Override public void holdSurface(boolean hold) { holding = hold; }
    public boolean probing() { return entityData.get(ACTIVITY) == PROBE; }
    public boolean chewing() { return entityData.get(ACTIVITY) == CHEW; }

    @Override public void aiStep() {
        super.aiStep();
        if (level().isClientSide()) return;
        if (isUnderWater()) {
            if (submerged < 0) submerged = tickCount;
            if (chewing()) entityData.set(ACTIVITY, IDLE);
        } else {
            submerged = -1;
            if (chewTicks > 0) {
                entityData.set(ACTIVITY, CHEW);
                if (--chewTicks == 0) {
                    entityData.set(ACTIVITY, IDLE);
                    nextDive = tickCount + 100 + random.nextInt(100);
                    heal(1);
                }
            }
        }
    }

    @Override protected void travelInWater(Vec3 input, double gravity, boolean falling, double oldY) {
        SwimControl.swimUnderRoof(this, input, 0);
        if (!holding && !chewing()) return;
        double surface = SwimControl.surfaceAbove(this, 4);
        if (!Double.isFinite(surface)) return;
        var v = getDeltaMovement();
        double correction = Math.clamp((surface - getEyeHeight() + .07 - getY()) * .3, -.08, .08);
        setDeltaMovement(v.x, .5 * v.y + correction, v.z);
    }

    /** Sample only a handful of nearby water columns. Never dig up the bed or force a chunk load. */
    private final class Forage extends Goal {
        private static final int SCAN_DEPTH = 8;
        private BlockPos bed;
        private int deadline;
        private int sweeps;

        Forage() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        private boolean canDive() {
            return isAlive() && !isPassenger() && isInWater() && chewTicks == 0
                    && (submerged < 0 || !DiveRhythm.mustRise(tickCount - submerged, diveBudget(), getAirSupply(), getMaxAirSupply()));
        }

        private boolean openWater(BlockPos cell) {
            var state = level().getBlockState(cell);
            return state.getFluidState().is(FluidTags.WATER) && state.getCollisionShape(level(), cell).isEmpty();
        }

        @Override public boolean canUse() {
            if (tickCount < nextDive || getAirSupply() < 900 || !canDive()) return false;
            nextDive = tickCount + 40;
            var start = blockPosition();
            for (int i = 0; i < 6; i++) {
                var p = start.offset(random.nextInt(7) - 3, 0, random.nextInt(7) - 3);
                if (!level().hasChunkAt(p)) continue;
                if (!level().getFluidState(p).is(FluidTags.WATER)) p = p.below();
                for (int j = 0; j < SCAN_DEPTH && openWater(p); j++, p = p.below()) {
                    if (!level().getBlockState(p.below()).isSolid()) continue;
                    if (!openWater(p.above())) break;
                    bed = p;
                    return true;
                }
            }
            return false;
        }

        @Override public boolean canContinueToUse() {
            return bed != null && tickCount < deadline && canDive()
                    && bed.distChessboard(blockPosition()) <= SCAN_DEPTH && level().hasChunkAt(bed)
                    && openWater(bed) && openWater(bed.above()) && level().getBlockState(bed.below()).isSolid();
        }

        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void start() {
            deadline = tickCount + 160;
            sweeps = 0;
            if (!canContinueToUse()) { bed = null; return; }
            getNavigation().stop();
        }

        @Override public void tick() {
            if (!canContinueToUse()) { stop(); return; }
            double x = bed.getX() + .5, y = bed.getY() + .13, z = bed.getZ() + .5;
            if (distanceToSqr(x, y, z) > .36 || !isUnderWater()) {
                if (probing()) entityData.set(ACTIVITY, IDLE);
                SwimControl.steer(Platypus.this, x, y, z, .8);
                return;
            }
            setDeltaMovement(getDeltaMovement().scale(.52));
            entityData.set(ACTIVITY, PROBE);
            if (++sweeps >= 42) {
                entityData.set(ACTIVITY, IDLE);
                chewTicks = 36;
            }
        }

        @Override public void stop() {
            if (bed == null) return;
            if (!isPassenger()) getMoveControl().setWait();
            if (probing()) entityData.set(ACTIVITY, IDLE);
            nextDive = tickCount + 40;
            bed = null;
        }
    }
}
