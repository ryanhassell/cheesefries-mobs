package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.realisticworldgen.fabric.fauna.OuterFaunaContent.Species;

/** Passive residents. Flyers stay within reach of an island or ledge. */
public final class OuterFauna extends PathfinderMob {
    public final Species species;
    private Vec3 destination;
    private final LandingGoal landing;
    private static final EntityDataAccessor<Boolean> AWAKENED =
            SynchedEntityData.defineId(OuterFauna.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> BASKING =
            SynchedEntityData.defineId(OuterFauna.class, EntityDataSerializers.BOOLEAN);
    // Riftbound never bask. Alternate their second pose bit once per blink, without a new wire field.
    private static final EntityDataAccessor<Boolean> BLINK_PHASE = BASKING;
    private float prevHeat, heat;
    // Baked wing sweep in blocks, including the raised stroke.
    private static final double WEAVER_RADIUS = .92, WEAVER_HEIGHT = 1.12;
    private int nextMove;
    private boolean roosting;
    private int nextRoost;
    private float prevCharge, charge;
    private int nextUpdraft;
    private boolean checkLegacyFit;

    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        // Chunk reads can precede terrain and passenger attachment. Only arm a saved entity.
        checkLegacyFit = firstTick && !input.getBooleanOr("OuterBodyChecked", false)
                && input.read(TAG_UUID, UUIDUtil.CODEC).isPresent();
    }

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (!checkLegacyFit) output.putBoolean("OuterBodyChecked", true);
    }

    @Override public void baseTick() {
        // Vanilla's size-change correction doesn't see growth across a save. Resolve once,
        // before LivingEntity checks the eyes for suffocation, never while being carried.
        if (checkLegacyFit) {
            checkLegacyFit = false;
            if (level() instanceof ServerLevel level && isAlive() && !noPhysics && !isPassenger()
                    && !isVehicle() && getLeashData() == null && getScale() == 1F
                    && getBbWidth() == species.width && getBbHeight() == species.height) {
                Vec3 to = legacyFit(level, this, species, position(), getBoundingBox());
                if (!to.equals(position())) {
                    setPos(to);
                    setOldPosAndRot();
                }
            }
        }
        super.baseTick();
    }

    private static Vec3 legacyFit(LevelReader level, Entity mob, Species species, Vec3 feet, AABB body) {
        BlockPos cell = BlockPos.containing(feet);
        // Include findFreePosition's width expansion and the block collision iterator's margin.
        if (!level.hasChunksAt(cell.offset(-4, 0, -4), cell.offset(4, 0, 4))
                || level.noBlockCollision(mob, body)) return feet;

        // Saves before this marker carry no dimensions. Don't free an animal already
        // embedded at the original size, or let the smaller body cross a wall.
        var old = switch (species) {
            case PYRE_WISP -> EntityDimensions.scalable(.34F, .43F);
            case FURNACE_MAW -> EntityDimensions.scalable(.60F, .41F);
            case GEODE_MIMIC -> EntityDimensions.scalable(.43F, .39F);
            case SOUL_LANTERN -> EntityDimensions.scalable(.39F, .64F);
            case BASALT_SENTINEL -> EntityDimensions.scalable(.51F, .77F);
            case VEILWING -> EntityDimensions.scalable(.98F, .32F);
            case ASTRAL_BELL -> EntityDimensions.scalable(.49F, .66F);
            case CHORUS_ORACLE -> EntityDimensions.scalable(.37F, .55F);
            case RIFT_BOUND -> EntityDimensions.scalable(.51F, .75F);
            case STAR_WEAVER -> EntityDimensions.scalable(.46F, .34F);
        };
        // Only these two fit a single column but now have their eyes above a one-block
        // End stone lintel's lower face. The old body could walk or hover in from the side.
        if ((species == Species.RIFT_BOUND || species == Species.ASTRAL_BELL)
                && feet.y == cell.getY() && level.getBlockState(cell.above()).is(Blocks.END_STONE)
                && level.getBlockState(cell.below()).is(Blocks.END_STONE)) {
            for (var face : Direction.Plane.HORIZONTAL) {
                var next = cell.relative(face);
                var to = Vec3.atBottomCenterOf(next);
                if (feet.distanceToSqr(to) > 1 || !level.getBlockState(next.below()).is(Blocks.END_STONE)) continue;
                var delta = to.subtract(feet);
                var sweep = old.makeBoundingBox(feet).expandTowards(delta);
                var target = body.move(delta);
                if (level.getWorldBorder().isWithinBounds(target) && level.getWorldBorder().isWithinBounds(sweep)
                        && openAir(level, sweep) && openAir(level, target)
                        && level.noCollision(mob, sweep) && level.noCollision(mob, target)) return to;
            }
            return feet;
        }
        // Keep the same column and footing. Flyers can also rise out of a shallow notch.
        var center = body.getCenter();
        var search = new AABB(cell.getX() + .001, center.y, cell.getZ() + .001,
                cell.getX() + .999, center.y + (species.flying ? 2 : .0001), cell.getZ() + .999);
        var free = level.findFreePosition(mob, Shapes.create(search), center,
                species.width, species.height, species.width);
        if (free.isEmpty()) return feet;
        var point = free.get();
        var delta = new Vec3(point.x - center.x, species.flying ? point.y - center.y : 0, point.z - center.z);
        var target = body.move(delta);
        if (!level.getWorldBorder().isWithinBounds(target) || !level.noCollision(mob, target)
                || (!species.flying && level.noBlockCollision(mob, target.move(0, -.001, 0)))) return feet;
        var sweep = old.makeBoundingBox(feet).expandTowards(delta);
        if (!level.noBlockCollision(mob, sweep) || !openAir(level, sweep) || !openAir(level, target)) return feet;
        return feet.add(delta);
    }

    // Collision alone admits fire, portals and fluids.
    private static boolean openAir(LevelReader level, AABB box) {
        for (var at : BlockPos.betweenClosed(box.deflate(1e-7)))
            if (level.isOutsideBuildHeight(at) || !level.isEmptyBlock(at)) return false;
        return true;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(AWAKENED, false);
        builder.define(BASKING, false);
    }

    public float charge(float partial) { return Mth.lerp(partial, prevCharge, charge); }

    public float heat(float partial) { return Mth.lerp(partial, prevHeat, heat); }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (species == Species.RIFT_BOUND && key == BLINK_PHASE && level().isClientSide()) {
            // Vanilla sends the new position before dirty data. Finish just this step, never a later walk.
            var arrival = getInterpolation().target();
            if (arrival != null) {
                getInterpolation().cancel();
                snapTo(arrival.position(), arrival.yRot(), arrival.xRot());
            }
        }
    }

    @Override public void aiStep() {
        if (roosting && (isPassenger() || isVehicle() || isLeashed() || isNoAi() || !isAlive())) leaveRoost();
        super.aiStep();
        if (species == Species.FURNACE_MAW || species == Species.PYRE_WISP || species == Species.SOUL_LANTERN) {
            if (!level().isClientSide() && (isNoAi() || isPassenger() || isVehicle() || isLeashed() || !isAlive())) {
                if (species == Species.FURNACE_MAW || entityData.get(BASKING)) destination = null;
                entityData.set(BASKING, false);
            }
            prevHeat = heat;
            heat = Mth.approach(heat, entityData.get(BASKING) ? 1F : 0, .1F);
        }
        if (landing != null && landing.point != null && isNoAi()) landing.stop();
        prevCharge = charge;
        charge = Mth.approach(charge, entityData.get(AWAKENED) ? 1F : 0, .09F);
        if (level().isClientSide() && (tickCount + getId()) % 12 == 0 && !isInvisible()) {
            var particle = switch (species) {
                case SOUL_LANTERN -> ParticleTypes.SOUL_FIRE_FLAME;
                case PYRE_WISP -> ParticleTypes.SMALL_FLAME;
                case STAR_WEAVER -> ParticleTypes.REVERSE_PORTAL;
                case ASTRAL_BELL -> charge > .5F ? ParticleTypes.END_ROD : null;
                default -> null;
            };
            if (particle != null) level().addParticle(particle, getRandomX(.6), getY(.65), getRandomZ(.6), 0,.012,0);
        }
    }

    OuterFauna(EntityType<? extends OuterFauna> type, Level level, Species species) {
        super(type, level);
        this.species = species;
        landing = species == Species.CHORUS_ORACLE ? new LandingGoal() : null;
        if (species.flying) {
            setNoGravity(true);
        } else {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(1, new PanicGoal(this, 1.45));
            goalSelector.addGoal(2, new TemptGoal(this, 1.12, s -> WildlifeDiet.accepts(species.path, s), false));
            if (species == Species.FURNACE_MAW) goalSelector.addGoal(3, new BaskGoal());
            if (landing != null) goalSelector.addGoal(3, landing);
            goalSelector.addGoal(species == Species.FURNACE_MAW || landing != null ? 4 : 3, new WaterAvoidingRandomStrollGoal(this, .88, 60));
        }
        goalSelector.addGoal(landing != null ? 5 : 4, new RandomLookAroundGoal(this));
    }

    @Override public boolean requiresCustomPersistence() {
        // Despawn and the cap census can precede the first tick that restores a saved lead.
        // Follow the leash data only until vanilla resolves or drops it.
        return mayBeLeashed() || super.requiresCustomPersistence();
    }

    static AttributeSupplier.Builder attributes(Species species) {
        var builder = Mob.createMobAttributes().add(Attributes.MAX_HEALTH, species.health)
                .add(Attributes.MOVEMENT_SPEED, species.speed).add(Attributes.FOLLOW_RANGE, 12)
                .add(Attributes.STEP_HEIGHT, species.flying ? .2 : 1.0)
                .add(Attributes.SAFE_FALL_DISTANCE, species.flying ? 32 : 5);
        // TemptGoal reads this even with no players nearby. Mob lacks Animal's default range.
        if (!species.flying) builder.add(Attributes.TEMPT_RANGE);
        return builder;
    }

    @Override public boolean checkSpawnRules(LevelAccessor level, EntitySpawnReason reason) {
        if (!super.checkSpawnRules(level, reason)) return false;
        if (species.nether || species.flying
                || (reason != EntitySpawnReason.NATURAL && reason != EntitySpawnReason.CHUNK_GENERATION)) return true;
        return hasIslandExit(level, blockPosition(), getMaxFallDistance(), Mth.ceil(getBbHeight()));
    }

    // ON_GROUND checks only the spawning column. An End shelf can have two clear
    // blocks there but only cliffs or void beside it. Neither walker can fly out.
    private static boolean hasIslandExit(LevelAccessor level, BlockPos feet, int maxDrop, int height) {
        for (var face : Direction.Plane.HORIZONTAL) {
            var side = feet.relative(face);
            if (!level.hasChunkAt(side)) continue;
            // Both walkers fit across one column. Check the full height at the side
            // and the extra clearance above the starting block for a step up.
            for (int depth = 0; depth <= maxDrop + 1; depth++) {
                var floor = side.below(depth);
                var state = level.getBlockState(floor);
                if (!state.getFluidState().isEmpty()) break;
                if (state.getCollisionShape(level, floor).isEmpty()) continue;
                if (!state.isFaceSturdy(level, floor, Direction.UP)) break;
                if (depth == 0 && !clear(level, feet.above(height))) break;
                // A drop requires clearance to enter the column before falling.
                int top = Math.max(feet.getY(), floor.getY() + 1) + height;
                boolean open = true;
                for (int y = Math.max(feet.getY() + 1, floor.getY() + 1); y < top; y++) {
                    if (!clear(level, side.atY(y))) {
                        open = false;
                        break;
                    }
                }
                if (open) return true;
                break;
            }
        }
        return false;
    }

    private static boolean clear(LevelAccessor level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }

    @Override protected float getSoundVolume() { return .11F; }
    @Override protected SoundEvent getHurtSound(DamageSource source) {
        return switch (species) {
            case RIFT_BOUND, STAR_WEAVER, CHORUS_ORACLE -> SoundEvents.SHULKER_HURT;
            case BASALT_SENTINEL -> SoundEvents.IRON_GOLEM_HURT;
            case VEILWING, ASTRAL_BELL -> SoundEvents.ALLAY_HURT;
            case PYRE_WISP, SOUL_LANTERN -> SoundEvents.BLAZE_HURT;
            case GEODE_MIMIC -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case FURNACE_MAW -> SoundEvents.MAGMA_CUBE_HURT_SMALL;
        };
    }

    // In addition to feeding, each species investigates local resources without consuming the blocks.
    private boolean interesting(BlockState block) {
        return switch (species) {
            case PYRE_WISP -> block.is(Blocks.SHROOMLIGHT) || block.is(Blocks.GLOWSTONE);
            case FURNACE_MAW -> block.is(Blocks.MAGMA_BLOCK);
            case SOUL_LANTERN -> block.is(Blocks.SOUL_SAND) || block.is(Blocks.SOUL_SOIL);
            case BASALT_SENTINEL -> block.is(Blocks.POLISHED_BASALT) || block.is(Blocks.BLACKSTONE);
            case GEODE_MIMIC -> block.is(Blocks.NETHER_QUARTZ_ORE);
            case CHORUS_ORACLE, RIFT_BOUND -> block.is(Blocks.CHORUS_PLANT);
            case STAR_WEAVER -> block.is(Blocks.CHORUS_FLOWER);
            case ASTRAL_BELL -> block.is(Blocks.END_ROD);
            case VEILWING -> block.is(Blocks.OBSIDIAN);
        };
    }

    private Vec3 investigate(ServerLevel level) {
        var cursor = new BlockPos.MutableBlockPos();
        // Stagger a small search and never cross an unloaded chunk boundary.
        for (int i = 0; i < 20; i++) {
            cursor.setWithOffset(blockPosition(), random.nextInt(9)-4, random.nextInt(species.flying ? 6 : 3)-1,
                    random.nextInt(9)-4);
            if (!level.hasChunkAt(cursor) || !interesting(level.getBlockState(cursor))) continue;
            for (var face : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var beside = cursor.relative(face);
                if (level.hasChunkAt(beside) && level.isEmptyBlock(beside)
                        && (species.flying || level.getBlockState(beside.below()).isSolid())) {
                    var target = Vec3.atBottomCenterOf(beside);
                    if (fitsAt(level, target)) return target;
                }
            }
        }
        return null;
    }

    // Quartz ore underfoot already takes precedence. Elsewhere in the Nether a mimic
    // folds its shards at a miner's pick, unless the other hand offers its usual quartz.
    boolean reactsToVisiblePlayer(Player player) {
        if (species == Species.FURNACE_MAW || species == Species.CHORUS_ORACLE) return true;
        if (species == Species.GEODE_MIMIC) return level().dimension() != Level.NETHER
                || !player.getMainHandItem().is(ItemTags.PICKAXES)
                || WildlifeDiet.accepts(species.path, player.getOffhandItem());
        return player.isHolding(s -> WildlifeDiet.accepts(species.path, s));
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (landing != null && landing.ticks > 0) return;
        if (isPassenger() || isLeashed()) return;
        if (species != Species.VEILWING && species != Species.STAR_WEAVER && (tickCount + getId()) % 15 == 0) {
            boolean wakes = interesting(level.getBlockState(blockPosition().below())) || lure(level, 5) != null;
            if (wakes && !entityData.get(AWAKENED) && species == Species.ASTRAL_BELL)
                playSound(SoundEvents.AMETHYST_BLOCK_CHIME, .15F, .9F);
            entityData.set(AWAKENED, wakes);
        }
        if (species.flying) {
            if (species == Species.PYRE_WISP) rideUpdraft(level);
            fly(level);
        } else if (tickCount >= nextMove && onGround()
                && !(species == Species.FURNACE_MAW && level.dimension() == Level.NETHER)) {
            if (species == Species.RIFT_BOUND && !getNavigation().isDone()) {
                // The Riftbound blinks along its path, never through a wall or into the void.
                var path = getNavigation().getPath();
                if (path != null && !path.isDone() && !isVehicle() && !isInWater() && !mayBeLeashed()
                        && isAlive() && !isSleeping() && hurtTime == 0 && !isPanicking()) {
                    var target = path.getNextEntityPos(this);
                    if (clearBlink(level, target)) {
                        level.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY(.4), getZ(), 4,.12,.15,.12,.01);
                        teleportTo(target.x, target.y, target.z);
                        entityData.set(BLINK_PHASE, !entityData.get(BLINK_PHASE));
                    }
                }
                nextMove = tickCount + 45 + random.nextInt(25);
            } else if ((tickCount + getId()) % 55 == 0 && getNavigation().isDone()) {
                var point = investigate(level);
                if (point != null) getNavigation().moveTo(point.x, point.y, point.z, .9);
            }
        }
    }

    public void noticeChorusLanding(Vec3 feet) {
        if (landing != null && level() instanceof ServerLevel) landing.offer(feet);
    }

    // Remember only the landing, never the player. Normal temptation and panic take priority.
    private final class LandingGoal extends Goal {
        private Vec3 point;
        private long heard = Long.MIN_VALUE;
        private int ticks;

        LandingGoal() { setFlags(java.util.EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        private boolean visible(Vec3 at) {
            if (level().dimension() != Level.END || !onGround() || !isAlive() || isRemoved() || isNoAi()
                    || isPassenger() || isVehicle() || mayBeLeashed() || hurtTime > 0
                    || distanceToSqr(at) > 64 || at.subtract(position()).horizontalDistanceSqr() < 1) return false;
            var eye = getEyePosition();
            var aim = at.add(0, .2, 0);
            var sight = new AABB(eye, aim).inflate(1);
            return level().hasChunksAt(BlockPos.containing(sight.getMinPosition()), BlockPos.containing(sight.getMaxPosition()))
                    && level().clip(new ClipContext(eye, aim, ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE, OuterFauna.this)).getType() == HitResult.Type.MISS;
        }

        void offer(Vec3 at) {
            long now = level().getGameTime();
            if (ticks != 0 || now < heard + 80 || !visible(at)) return;
            heard = now;
            point = at;
        }

        @Override public boolean canUse() {
            if (point == null) return false;
            if (level().getGameTime() <= heard + 4 && visible(point)) return true;
            point = null;
            return false;
        }

        @Override public boolean canContinueToUse() {
            return point != null && ticks < 32 && level().getGameTime() <= heard + 36;
        }

        @Override public void start() { getNavigation().stop(); }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override public void tick() {
            // The selector only checks continuation on alternate ticks. Check the view every beat.
            if (!canContinueToUse() || !visible(point)) { stop(); return; }
            // Dip even an already open crown before unfolding toward the landing.
            getLookControl().setLookAt(point.x, point.y + .2, point.z, 20, 15);
            entityData.set(AWAKENED, ++ticks > 6);
        }

        @Override public void stop() {
            point = null;
            ticks = 0;
            entityData.set(AWAKENED, false);
        }
    }

    // Catch the hot column while passing over fire. Never steer toward a flame.
    private void rideUpdraft(ServerLevel level) {
        boolean rising = entityData.get(BASKING);
        if (!rising && (tickCount < nextUpdraft || destination != null && (tickCount + getId()) % 4 != 0)) return;
        if (level.dimension() == Level.NETHER && !isVehicle() && hurtTime == 0 && getScale() == 1F
                && !horizontalCollision && !verticalCollision && (!rising || tickCount < nextMove)) {
            var fire = rising ? BlockPos.containing(destination).below(2) : blockPosition().below();
            if (openUpdraft(level, fire, !rising || tickCount % 3 == 0)) {
                if (!rising) {
                    destination = Vec3.atCenterOf(fire.above(2));
                    nextMove = tickCount + 18;
                    nextUpdraft = tickCount + 120;
                    entityData.set(BASKING, true);
                }
                return;
            }
        }
        if (rising) {
            entityData.set(BASKING, false);
            destination = null;
        }
    }

    private boolean openUpdraft(ServerLevel level, BlockPos fire, boolean checkVisitors) {
        if (!level.hasChunkAt(fire) || !level.getBlockState(fire).is(Blocks.FIRE)
                || !level.getBlockState(fire.below()).is(Blocks.NETHERRACK)) return false;
        var top = Vec3.atCenterOf(fire.above(2));
        if (position().subtract(top).horizontalDistanceSqr() > .5 || getY() < fire.getY() + 1 || getY() > top.y + .3) return false;
        var air = new AABB(position(), top).setMinY(fire.getY() + 1).inflate(.65, 0, .65).expandTowards(0, 1.2, 0);
        if (!level.hasChunksAt(BlockPos.containing(air.getMinPosition()), BlockPos.containing(air.getMaxPosition()))
                || !openAir(level, air)) return false;
        if (!checkVisitors) return true;
        // Two visitors would otherwise keep steering into the same point despite vanilla pushes.
        if (!level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, air,
                other -> other != this && other.isAlive() && !other.isSpectator()).isEmpty()) return false;
        return lure(level, 8) == null;
    }

    // The old "beside" target was one block below the feet on a flush magma patch.
    // Walk straight onto a nearby warm tile only across a level, fully supported shelf.
    private final class BaskGoal extends Goal {
        private int nextCheck;
        private int deadline;
        private BlockPos floor;

        BaskGoal() { setFlags(java.util.EnumSet.of(Flag.MOVE)); }

        private boolean calm() {
            return level().dimension() == Level.NETHER && onGround() && !isPassenger() && !isVehicle()
                    && !isLeashed() && hurtTime == 0 && isAlive() && !isInLiquid() && getScale() == 1F;
        }

        @Override public boolean canUse() {
            // The client builds the goals before the add-entity packet assigns an ID.
            if (!(level() instanceof ServerLevel server)) return false;
            if (nextCheck == 0) nextCheck = 6 + (getId() & 31);
            if (tickCount < nextCheck || !calm() || !getNavigation().isDone()) return false;
            nextCheck = tickCount + 60;
            if (!isInvulnerableTo(server, damageSources().hotFloor())) return false;
            var here = blockPosition().below();
            for (int i = 0; i < 9; i++) {
                var tile = i == 0 ? here : here.relative(Direction.from2DDataValue((i - 1) % 4), i <= 4 ? 1 : 2);
                if (!level().hasChunkAt(tile) || !interesting(level().getBlockState(tile))) continue;
                var point = Vec3.atBottomCenterOf(tile.above());
                if (!safe(point) || !level().getEntitiesOfClass(OuterFauna.class, AABB.ofSize(point, 10, 4, 10),
                        other -> other != OuterFauna.this && other.species == species && other.isAlive()
                                && (other.distanceToSqr(point) < 5 || other.destination != null
                                && other.destination.distanceToSqr(point) < 5)).isEmpty()) return false;
                floor = tile;
                return true;
            }
            return false;
        }

        private boolean safe(Vec3 point) {
            // Include both moving pincers at any yaw and the open lid above the .88-high hitbox.
            var path = new AABB(position(), point).inflate(1.15, 0, 1.15).expandTowards(0, 1.1, 0);
            if (Math.abs(point.y - getY()) > .001 || distanceToSqr(point) > 7
                    || !level().hasChunksAt(BlockPos.containing(path.getMinPosition()), BlockPos.containing(path.getMaxPosition()))
                    || !level().getWorldBorder().isWithinBounds(path) || !openAir(level(), path)) return false;
            for (var p : BlockPos.betweenClosed(path.setMaxY(path.minY).move(0, -.5, 0))) {
                var state = level().getBlockState(p);
                if (getType().isBlockDangerous(state) || !state.isCollisionShapeFullBlock(level(), p)
                        || !state.getFluidState().isEmpty()) return false;
            }
            return true;
        }

        @Override public void start() {
            destination = Vec3.atBottomCenterOf(floor.above());
            deadline = tickCount + 46;
        }

        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override public boolean canContinueToUse() {
            return destination != null && tickCount < deadline && calm() && getNavigation().isDone();
        }

        @Override public void tick() {
            // A goal may also tick between selector passes. Check support before each step.
            boolean resting = entityData.get(BASKING);
            if (!canContinueToUse() || !level().hasChunkAt(floor) || !interesting(level().getBlockState(floor))
                    || ((!resting || tickCount % 5 == 0) && !safe(destination))) {
                stop();
                return;
            }
            if (resting) {
                if (distanceToSqr(destination) > .16) stop();
            } else if (distanceToSqr(destination) > .0625) {
                getMoveControl().setWantedPosition(destination.x, destination.y, destination.z, .88);
            } else if (getDeltaMovement().horizontalDistanceSqr() < .001) {
                entityData.set(BASKING, true);
                deadline = tickCount + 60;
            }
        }

        @Override public void stop() {
            entityData.set(BASKING, false);
            destination = null;
            nextCheck = tickCount + 360;
        }
    }

    // Only at a flight decision. Weavers also approach from a wingbeat clear of the stem.
    private Vec3 visitTop(ServerLevel level) {
        int columns = species == Species.STAR_WEAVER ? 9 : 5;
        for (int i = 0; i < columns; i++) {
            var column = i == 0 ? blockPosition()
                    : blockPosition().relative(Direction.from2DDataValue((i - 1) % 4), i > 4 ? 2 : 1);
            if (!level.hasChunkAt(column)) continue;
            for (int depth = 1; depth <= 3; depth++) {
                var floor = column.below(depth);
                var state = level.getBlockState(floor);
                if (state.isAir()) continue;
                if (!interesting(state)) break;
                var top = Vec3.atBottomCenterOf(floor.above()).add(0, .125, 0);
                return distanceToSqr(top) <= 12 && clearRoost(level, top, true) ? top : null;
            }
        }
        return null;
    }

    // Ordinary air targets hug the island. Follow a visible stalk in short vertical legs
    // until the crown comes into view, without steering through its branches.
    private Vec3 riseAlongChorus(ServerLevel level) {
        for (var face : Direction.Plane.HORIZONTAL) {
            var stem = blockPosition().relative(face, 2);
            if (!level.hasChunkAt(stem) || !level.isEmptyBlock(blockPosition().relative(face))) continue;
            var block = level.getBlockState(stem);
            if (!block.is(Blocks.CHORUS_PLANT) && !block.is(Blocks.CHORUS_FLOWER)) continue;
            var above = position().add(0, 2.35, 0);
            if (clearWeaverPath(level, above)) return above;
            break;
        }
        return null;
    }

    private boolean clearWeaverPath(ServerLevel level, Vec3 point) {
        var path = new AABB(position(), point).inflate(WEAVER_RADIUS, 0, WEAVER_RADIUS)
                .expandTowards(0, WEAVER_HEIGHT, 0);
        return level.hasChunksAt(BlockPos.containing(path.getMinPosition()), BlockPos.containing(path.getMaxPosition()))
                && openAir(level, path);
    }

    // A cut crown can strand a Weaver above nextAir's shallow search. Step off the
    // stem if necessary and descend in short legs only over a known island surface.
    private Vec3 leaveCanopy(ServerLevel level) {
        Vec3 exit = null;
        for (int i = 0; i < 5; i++) {
            var column = i == 0 ? blockPosition() : blockPosition().relative(Direction.from2DDataValue(i - 1), 2);
            if (!level.hasChunkAt(column)) continue;
            int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, column.getX(), column.getZ());
            if (surface <= level.getMinY() || getY() - surface < 4
                    || !level.getBlockState(column.atY(surface - 1)).is(Blocks.END_STONE)) continue;
            var to = i == 0 ? position().add(0, -2.35, 0) : Vec3.atCenterOf(column).with(Direction.Axis.Y, getY());
            if (clearWeaverPath(level, to)) {
                exit = to;
                break;
            }
            // A branch can already overlap the wing sweep. Once back in ordinary
            // flight, allow the normal collider to escape if no wide route exists.
            if (exit == null && charge == 0) {
                var body = getBoundingBox().expandTowards(to.subtract(position())).deflate(1e-6);
                var margin = body.inflate(1);
                if (level.hasChunksAt(BlockPos.containing(margin.getMinPosition()), BlockPos.containing(margin.getMaxPosition()))
                        && level.noBlockCollision(this, body)) exit = to;
            }
        }
        if (exit == null) return null;
        nextRoost = tickCount + 200;
        return exit;
    }

    private double roostLift() {
        return species == Species.STAR_WEAVER ? .625 : 1.125;
    }

    private boolean clearRoost(ServerLevel level, Vec3 top, boolean inspect) {
        // Reserve the swept wings and the first lift before steering over a drop.
        boolean weaver = species == Species.STAR_WEAVER;
        double radius = weaver ? WEAVER_RADIUS : 1.9;
        var sweep = new AABB(position(), top);
        var air = sweep.setMaxY(Math.max(sweep.maxY, top.y + roostLift()))
                .inflate(radius, 0, radius).expandTowards(0, weaver ? WEAVER_HEIGHT : 1.65, 0);
        if (!level.hasChunksAt(BlockPos.containing(air.getMinPosition()), BlockPos.containing(air.getMaxPosition()))) return false;
        if (!inspect) return true;
        if (!openAir(level, air)) return false;
        if (weaver) {
            // Wild crowns can be fully mature. Check the support, not the growth stage.
            var stem = level.getBlockState(BlockPos.containing(top).below(2));
            if (!stem.is(Blocks.CHORUS_PLANT) && !stem.is(Blocks.END_STONE)) return false;
        }
        // Other approaches count too. No shared reservation survives a chunk unload.
        double spacingSq = weaver ? 4 : 16;
        return level.getEntitiesOfClass(OuterFauna.class, AABB.ofSize(top, 14, 14, 14),
                other -> other != this && other.species == species && other.isAlive()
                        && (other.distanceToSqr(top) < spacingSq || other.roosting && other.destination.distanceToSqr(top) < spacingSq)).isEmpty();
    }

    private void leaveRoost() {
        roosting = false;
        entityData.set(AWAKENED, false);
        destination = null;
        nextRoost = tickCount + 200;
    }

    private boolean loadedSight(ServerLevel level, Player player) {
        var sight = new AABB(getEyePosition(), player.getEyePosition()).inflate(1e-5);
        return level.hasChunksAt(BlockPos.containing(sight.getMinPosition()), BlockPos.containing(sight.getMaxPosition()));
    }

    Player lure(ServerLevel level, int range) {
        // These three react to proximity. A nearer miner can still conceal the Mimic.
        if (species == Species.FURNACE_MAW || species == Species.CHORUS_ORACLE || species == Species.GEODE_MIMIC) {
            var nearest = level.getNearestPlayer(this, range);
            return nearest != null && !nearest.isSpectator() && reactsToVisiblePlayer(nearest)
                    && loadedSight(level, nearest) && getSensing().hasLineOfSight(nearest) ? nearest : null;
        }

        // Same level-local pass and strict radius as getNearestPlayer. Keep two fallbacks
        // without allocating a crowd list or casting a ray for every player in a pen.
        Player first = null, second = null, third = null;
        double d1 = range * range, d2 = d1, d3 = d1;
        for (var player : level.players()) {
            double d = distanceToSqr(player);
            if (d >= d3 || player.isSpectator() || !reactsToVisiblePlayer(player) || !loadedSight(level, player)) continue;
            if (d < d1) {
                third = second; d3 = d2;
                second = first; d2 = d1;
                first = player; d1 = d;
            } else if (d < d2) {
                third = second; d3 = d2;
                second = player; d2 = d;
            } else {
                third = player; d3 = d;
            }
        }
        if (first != null && getSensing().hasLineOfSight(first)) return first;
        if (second != null && getSensing().hasLineOfSight(second)) return second;
        return third != null && getSensing().hasLineOfSight(third) ? third : null;
    }

    // Pause under a passing fossil rib. No search, path ticket or remembered block.
    private boolean hangFromRib(ServerLevel level) {
        boolean hanging = entityData.get(BASKING);
        if (!hanging && (tickCount < nextRoost || tickCount < nextMove && (tickCount + getId()) % 8 != 0)) return false;
        var rib = hanging ? BlockPos.containing(destination).above(2)
                : new BlockPos(getBlockX(), Mth.ceil(getY() + 1.375), getBlockZ());
        var hook = hanging ? destination : Vec3.atBottomCenterOf(rib).add(0, -1.375, 0);
        if (level.dimension() != Level.NETHER || hurtTime > 0 || isVehicle() || getScale() != 1F
                || horizontalCollision || verticalCollision || distanceToSqr(hook) > 1.51 || getY() > hook.y + .001
                || !level.hasChunkAt(rib) || !level.getBlockState(rib).is(Blocks.BONE_BLOCK)
                || !clearHanger(level, hook, !hanging || (tickCount + getId()) % 4 == 0)) {
            if (hanging) {
                entityData.set(BASKING, false);
                destination = null;
            }
            return false;
        }
        if (!hanging) {
            destination = hook;
            nextMove = tickCount + 54;
            nextRoost = tickCount + 360;
            entityData.set(BASKING, true);
        } else if (tickCount >= nextMove) {
            entityData.set(BASKING, false);
            destination = hook.add(0, -.45, 0);
            nextMove = tickCount + 10;
            return false;
        }
        Vec3 delta = hook.subtract(position());
        setDeltaMovement(delta.scale(Math.min(.3, species.speed / Math.max(.001, delta.length()))));
        return true;
    }

    private boolean clearHanger(ServerLevel level, Vec3 hook, boolean inspect) {
        // Include the swinging frame and room to drop away from the rib.
        var air = new AABB(position(), hook).inflate(.55, 0, .55)
                .setMinY(Math.min(getY() - .08, hook.y - .55)).setMaxY(hook.y + 1.375);
        if (!level.getWorldBorder().isWithinBounds(air)
                || !level.hasChunksAt(BlockPos.containing(air.getMinPosition()), BlockPos.containing(air.getMaxPosition()))
                || !openAir(level, air)) return false;
        // A walking player can cross the gap to the lamp before the next lure check.
        if (inspect && lure(level, 8) != null) return false;
        return level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, air,
                other -> other != this && other.isAlive() && !other.isSpectator()).isEmpty();
    }

    private void fly(ServerLevel level) {
        if (species == Species.SOUL_LANTERN && hangFromRib(level)) return;
        // These flyers can hover submerged indefinitely if the floor is out of
        // scouting range. Surface by steering, keeping normal collisions and air loss.
        // Let fireproof flyers finish crossing a lavafall without climbing the stream.
        boolean stranded = species.nether && isInLava() && (destination == null
                || distanceToSqr(destination) < .04 || horizontalCollision || verticalCollision);
        if ((isInWater() || stranded) && !isVehicle() && !mayBeLeashed()) {
            if (roosting) leaveRoost();
            var rise = getBoundingBox().expandTowards(0, species.speed, 0);
            if (level.hasChunksAt(BlockPos.containing(rise.getMinPosition()), BlockPos.containing(rise.getMaxPosition()))
                    && level.noCollision(this, rise)) {
                destination = null;
                setDeltaMovement(getDeltaMovement().lerp(new Vec3(0, species.speed, 0), .47));
                return;
            }
        }
        if (roosting) {
            var floor = BlockPos.containing(destination).below();
            boolean settled = entityData.get(AWAKENED);
            double distance = distanceToSqr(destination);
            boolean arriving = !settled && distance < .02 && getDeltaMovement().lengthSqr() < .0025;
            boolean inspect = arriving || tickCount >= nextMove || tickCount % 5 == 0;
            if (horizontalCollision || verticalCollision || hurtTime > 0 || getScale() != 1F
                    || distance > (settled ? .09 : 12) || level.dimension() != Level.END
                    || !level.hasChunkAt(floor) || !interesting(level.getBlockState(floor))
                    || !clearRoost(level, destination, inspect)
                    || inspect && lure(level, 8) != null) {
                leaveRoost();
            } else if (tickCount >= nextMove) {
                var top = destination;
                leaveRoost();
                if (settled) {
                    // Open the wings in the checked space before steering over a drop.
                    destination = top.add(0, roostLift(), 0);
                    nextMove = tickCount + 12;
                }
            } else if (arriving) {
                entityData.set(AWAKENED, true);
                nextMove = tickCount + (species == Species.STAR_WEAVER ? 40 : 60);
            }
        }
        if (destination == null || tickCount >= nextMove || horizontalCollision || verticalCollision) {
            destination = null;
            var player = lure(level, 8);
            if (player != null) {
                var target = player.getEyePosition().add(player.getViewVector(1).scale(1.45));
                if (fitsAt(level, target)) destination = target;
            }
            boolean seekFlower = species == Species.STAR_WEAVER && !horizontalCollision && !verticalCollision;
            if (player == null && (species == Species.VEILWING || seekFlower)
                    && level.dimension() == Level.END && tickCount >= nextRoost
                    && hurtTime == 0 && !isVehicle() && getScale() == 1F) {
                destination = visitTop(level);
                roosting = destination != null;
                if (!roosting && seekFlower) destination = riseAlongChorus(level);
            }
            // Keep the Weaver's ordinary scouting beside distant flowers between close visits.
            if (destination == null && species != Species.VEILWING
                    && (species != Species.STAR_WEAVER || tickCount >= nextRoost)) destination = investigate(level);
            if (destination == null) destination = nextAir(level);
            // A bump can replan onto the top of the same rib. Keep the hoop below
            // the ceiling until the lantern can steer sideways out from under it.
            if (species == Species.SOUL_LANTERN && tickCount < nextRoost && destination.y > getY()) {
                var crown = getBoundingBox().inflate(.15, 0, .15).move(0, .5, 0);
                if (heat > 0 || !level.hasChunksAt(BlockPos.containing(crown.getMinPosition()),
                        BlockPos.containing(crown.getMaxPosition())) || !openAir(level, crown)) {
                    destination = destination.with(Direction.Axis.Y, getY());
                }
            }
            nextMove = tickCount + (species == Species.VEILWING || roosting ? 48 : 22) + random.nextInt(14);
        }
        Vec3 delta = destination.subtract(position());
        double speed = species.speed;
        if (species == Species.ASTRAL_BELL && (tickCount + getId()) % 32 < 9) speed *= 1.85;
        Vec3 aim = delta.normalize().scale(Math.min(delta.length() * .3, speed));
        Vec3 velocity = getDeltaMovement().lerp(aim, species == Species.VEILWING ? (roosting ? .55 : .25) : .47);
        setDeltaMovement(velocity);
        if (velocity.horizontalDistanceSqr() > .0002) {
            float yaw = (float) (Mth.atan2(velocity.z, velocity.x) * Mth.RAD_TO_DEG) - 90;
            setYRot(Mth.rotLerp(.35F, getYRot(), yaw));
            yBodyRot = getYRot();
            setYHeadRot(yBodyRot);
        }
    }

    private boolean clearBlink(ServerLevel level, Vec3 target) {
        var delta = target.subtract(position());
        if (delta.lengthSqr() <= .55 || delta.lengthSqr() > 4) return false;
        var sweep = getBoundingBox().expandTowards(delta);
        // Block collisions check a one-cell rim and skip missing chunks. Portals and fire have no solid shape.
        var rim = sweep.inflate(1.001);
        return level.getWorldBorder().isWithinBounds(sweep)
                && level.hasChunksAt(BlockPos.containing(rim.getMinPosition()), BlockPos.containing(rim.getMaxPosition()))
                && level.getBlockState(BlockPos.containing(target).below()).is(Blocks.END_STONE)
                && openAir(level, sweep) && level.noCollision(this, sweep);
    }

    // A clear center cell is insufficient for broad flyers and tall walkers.
    private boolean fitsAt(ServerLevel level, Vec3 point) {
        var box = getBoundingBox().move(point.subtract(position()));
        return level.hasChunksAt(BlockPos.containing(box.getMinPosition()), BlockPos.containing(box.getMaxPosition()))
                && level.noCollision(this, box)
                // A submerged offer fits the collider but is not a safe hover target.
                && (!species.flying || !level.containsAnyLiquid(box.deflate(1e-7)));
    }

    // In a low tunnel, the scan starting three cells up can see only the roof.
    // Try one short hover beside us, retaining the ordinary five-block floor limit.
    private Vec3 underCeiling(ServerLevel level) {
        var here = blockPosition();
        if (!level.hasChunkAt(here) || !(level.getBlockState(here.above(3)).isSolid()
                || level.getBlockState(here.above(2)).isSolid())) return null;
        int first = random.nextInt(4);
        for (int i = 0; i < 4; i++) {
            var side = here.relative(Direction.from2DDataValue((first + i) & 3));
            var to = Vec3.atCenterOf(side);
            var path = getBoundingBox().expandTowards(to.subtract(position()));
            var rim = path.inflate(1.001);
            if (!level.hasChunksAt(BlockPos.containing(rim.getMinPosition()), BlockPos.containing(rim.getMaxPosition()))
                    || !level.getWorldBorder().isWithinBounds(path) || !openAir(level, path)) continue;
            for (int depth = 1; depth <= 5; depth++) {
                var floor = side.below(depth);
                var state = level.getBlockState(floor);
                if (state.isAir()) continue;
                if (state.getFluidState().isEmpty() && state.isFaceSturdy(level, floor, Direction.UP)
                        && level.noCollision(this, path)) return to;
                break;
            }
        }
        return null;
    }

    private Vec3 nextAir(ServerLevel level) {
        int reach = species == Species.VEILWING ? 10 : 4;
        int height = species == Species.VEILWING ? 6 : 3;
        for (int trial = 0; trial < 5; trial++) {
            var point = blockPosition().offset(random.nextInt(2*reach+1)-reach, 3, random.nextInt(2*reach+1)-reach);
            if (!level.hasChunkAt(point)) continue;
            for (int y = 0; y < height + 6; y++, point = point.below()) {
                if (!level.getBlockState(point).isSolid()) continue;
                var above = point.above(1 + random.nextInt(height));
                if (level.isEmptyBlock(above) && level.isEmptyBlock(above.above())) {
                    var target = Vec3.atCenterOf(above);
                    if (fitsAt(level, target)) return target;
                }
                break;
            }
        }
        if (species == Species.STAR_WEAVER && level.dimension() == Level.END
                && (!horizontalCollision && !verticalCollision || tickCount % 20 == 0) && getScale() == 1F) {
            var exit = leaveCanopy(level);
            if (exit != null) return exit;
        }
        if (species.nether && level.dimension() == Level.NETHER && getScale() == 1F
                && !isVehicle() && !mayBeLeashed() && !horizontalCollision && !verticalCollision
                && getDeltaMovement().lengthSqr() < .0001) {
            var to = underCeiling(level);
            if (to != null) return to;
        }
        var lift = position().add(0, .75, 0);
        return onGround() && fitsAt(level, lift) ? lift : position();
    }
}
