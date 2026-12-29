package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import org.realisticworldgen.fabric.HedgehogShoulder;
import org.realisticworldgen.fabric.HedgehogShoulder.Pickup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.StrikeGoal;
import org.realisticworldgen.fabric.season.FaunaClimate;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.UUID;

/** SMALL FAUNA 2.5 (SF2-11). The EUROPEAN HEDGEHOG of hedges, gardens and woodland edges. At night it snuffles along with its nose to
 *  the ground, takes an earthworm or a garden snail it reaches, and rolls into a tight spiky ball when anything comes near or
 *  hurts it. In the cold it goes into a leaf nest and is gone (hibernation).
 *
 *  <ul>
 *  <li>SNUFFLE (the wander): slow ({@link #SPEED_SNUFFLE}), the nose down ({@link #snout()}); it turns to a new loose point every
 *      {@link #TURN_MIN} to {@link #TURN_MAX} ticks, a cell of its own picking ({@link Spots}: scan, softmax, claim, jitter), so
 *      eight hedgehogs in one hedge do not walk to one block. By day a stocked one mostly lies up.</li>
 *  <li>{@link SnuffleGoal}: a scan every {@link #SCAN_EVERY} ticks in ONE box of {@link #BOX_W} x {@link #BOX_H} x {@link #BOX_W}
 *      for an earthworm or a garden snail the food web lets it take ({@link StrikeGoal#accepts}); the prey is reserved
 *      ({@link Spots.Claims}) so two hedgehogs never go for one worm, it is walked to, chewed for {@link #CHEW_NODS} nods
 *      ({@code hedgehog.snuffle}), and taken; then it rests {@link #MEAL_REST} ticks.</li>
 *  <li>{@link RollGoal} ({@code hedgehog.huff}): a player or a mob within {@link #ROLL_AT}, or any hurt: {@link #ball()} to 1 over
 *      {@link #CLOSE_TICKS} ticks, still for {@link #HOLD_MIN} to {@link #HOLD_MAX} ticks, then a PEEK ({@link #PEEK}) and an unroll
 *      if nothing is within {@link #CLEAR}. While rolled it takes {@link #SPINE_FACTOR} of the damage and a MELEE attacker takes
 *      {@link #THORNS_DAMAGE} (vanilla's {@code thorns} source). It fights nothing.</li>
 *  <li>{@link HibernateGoal}: a STOCKED hedgehog (the stock put it down; a spawn egg's or a name-tagged one never) in a cold week
 *      ({@link Dormancy#goHome} under {@link #ACTIVE_FROM}) walks to a leaf block or bush within {@link #NEST_REACH}, tucks in
 *      under cover and is discarded there quietly once no player is within {@link #WATCH}.</li>
 *  </ul>
 *  Eaten by: nothing. Drops: nothing. BN-10's {@code EggRaidGoal} (design A6) does not exist on this base: not added here.
 *
 *  THE RENDER CONTRACT (2.3 and 2.5): {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()}, {@link #variant()}
 *  (0), {@link #ball()} (0 open .. 1 a closed ball, eased), {@link #snout()} (0 head up .. 1 nose down, dipping through a chew) and
 *  {@link #walk()} (0..1, how fast it is going). */
public final class Hedgehog extends TamableAnimal implements Mind.Holder,SmallFauna,MobBehaviour.Withdraws,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    private static final EntityDataAccessor<Byte> BALL=SynchedEntityData.defineId(Hedgehog.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SNOUT=SynchedEntityData.defineId(Hedgehog.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> SHOULDER=SynchedEntityData.defineId(Hedgehog.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> SHELL_TICK=SynchedEntityData.defineId(Hedgehog.class,EntityDataSerializers.BYTE);

    // ---------------------------------------------------------------- the numbers of section 2.5
    public static final double MAX_HEALTH=8,MOVEMENT_SPEED=.22;
    /** Speed modifiers: the snuffling wander, a walk to food, a walk to the nest. */
    public static final double SPEED_SNUFFLE=.5,SPEED_FOOD=.8,SPEED_NEST=.9;
    /** The wander turns to a new point every this many ticks (min, max). By day a stocked one lies up this much longer. */
    public static final int TURN_MIN=40,TURN_MAX=120,DAY_EXTRA=160;
    /** The snuffle scan: every this many ticks, in a box this wide and this high. */
    public static final int SCAN_EVERY=20,MAX_CANDIDATES=8,WANDER_SAMPLES=10;
    /** A wander stretch is this many blocks long (min, max). */
    public static final double WANDER_MIN=2,WANDER_MAX=5;
    public static final double BOX_W=6,BOX_H=2;
    /** The chew: this many nods of this many ticks, a rest after a meal, how near it must be to chew, how long a trip may last. */
    public static final int CHEW_NODS=3,NOD_TICKS=8,MEAL_REST=200,FOOD_GIVE_UP=240;
    public static final double CHEW_REACH=.9;
    /** A quick recoil and two cautious sniffs if a garden snail closes under its nose. */
    public static final int SHELL_TICKS=28;
    /** A player or a mob this near makes it roll; it unrolls only if nothing is within {@link #CLEAR}. */
    public static final double ROLL_AT=2,CLEAR=4;
    /** The roll closes in this many ticks, opens in {@link #OPEN_TICKS}; it stays still {@link #HOLD_MIN}..{@link #HOLD_MAX} ticks, then
     *  peeks ({@link #PEEK}) for {@link #PEEK_TICKS}. */
    public static final int CLOSE_TICKS=6,OPEN_TICKS=10,HOLD_MIN=100,HOLD_MAX=300,PEEK_TICKS=20,ROLL_LOOK_EVERY=5;
    public static final float PEEK=.7F;
    public static final int BRISTLE_TICKS=12;
    private static final int BRISTLE_REST=20;
    /** While rolled it takes this share of a blow; a melee attacker takes this much (a vanilla {@code thorns} hit). */
    public static final float SPINE_FACTOR=.5F,THORNS_DAMAGE=1F;
    /** The week temperature (C) under which it is dormant: no stock, and a stocked one goes to its nest. */
    public static final double ACTIVE_FROM=5;
    /** A nest (a leaf block or a bush) within this many blocks, the player-free distance it is discarded at, and when it is far. */
    public static final int NEST_REACH=12;
    public static final double WATCH=24,FAR=64;
    /** Claim kinds on {@link Spots.Claims} (the hedgehog's own: a wander point 1, a prey 1, a nest cell 2). */
    public static final byte CLAIM_WANDER=51,CLAIM_PREY=52,CLAIM_NEST=53;

    private boolean stocked,struck,needsLanding;
    // A respawn can reuse both owner UUID and entity ID before the next carry tick.
    private WeakReference<Player> shoulderCarrier;
    private final StepContacts contacts=new StepContacts();
    private int lastBristle=-BRISTLE_REST;
    private Mind mind;
    private float ballTarget,ball,snoutEased,snoutTarget;
    private int nextCold;
    private boolean cold;
    private BlockPos curledAt;
    private long mealAt=Long.MIN_VALUE;
    private int chewLeft,handChewLeft,baitTick,litterTick,offerSniff;
    private boolean napping;
    private int greetingTick;

    public Hedgehog(EntityType<? extends Hedgehog> type,Level level) {
        super(type,level);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE,10);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.HEDGEHOG,random);return mind;}
    @Override public boolean canBreatheUnderwater() {return false;}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** Whether something at {@code distance} makes it roll (inclusive at the edge). */
    public static boolean rollsAt(double distance) {return distance<=ROLL_AT;}
    /** Whether the threat is gone far enough for it to open ({@code distance} > {@link #CLEAR}; nothing near is infinite). */
    public static boolean clear(double nearestThreat) {return nearestThreat>CLEAR;}
    /** How long a roll holds, in [{@link #HOLD_MIN}, {@link #HOLD_MAX}] ticks. */
    public static int rollHold(RandomSource random) {return HOLD_MIN+random.nextInt(HOLD_MAX-HOLD_MIN+1);}
    /** The next turn of the wander, in [{@link #TURN_MIN}, {@link #TURN_MAX}] ticks (plus {@link #DAY_EXTRA} by day). */
    public static int rollTurn(RandomSource random,boolean day) {return TURN_MIN+random.nextInt(TURN_MAX-TURN_MIN+1)+(day?DAY_EXTRA:0);}
    /** The ball after one tick toward {@code target}: closing takes {@link #CLOSE_TICKS}, opening {@link #OPEN_TICKS}. */
    public static float easeBall(float ball,float target) {
        float step=target>ball?1F/CLOSE_TICKS:1F/OPEN_TICKS;
        return ball+Math.clamp(target-ball,-step,step);
    }
    /** The damage it takes: half while rolled. */
    public static float damageTaken(boolean rolled,float amount) {return rolled?amount*SPINE_FACTOR:amount;}
    /** Whether the spines hit the attacker: it is rolled and the blow was melee. */
    public static boolean spinesHit(boolean rolled,boolean melee) {return rolled&&melee;}
    /** A blow is melee when a living thing struck it with its own body or a held weapon: not a projectile, not an explosion, not
     *  the spines of another animal. */
    public static boolean melee(DamageSource source) {
        var attacker=source.getEntity();
        return attacker instanceof LivingEntity&&source.getDirectEntity()==attacker&&!source.is(DamageTypeTags.IS_PROJECTILE)
                &&!source.is(DamageTypeTags.IS_EXPLOSION)&&!source.is(DamageTypes.THORNS);
    }
    /** The nose during a chew: down at 1, dipping to .4 and back on each of the {@link #CHEW_NODS} nods ({@code left} ticks to go). */
    public static float chewSnout(int left) {
        if(left<=0) return 1F;
        int into=CHEW_NODS*NOD_TICKS-left;
        float phase=(into%NOD_TICKS)/(float)NOD_TICKS;
        return 1F-.6F*(1F-Math.abs(2F*phase-1F));
    }
    /** Whether a stocked hedgehog goes to its nest: the stock put it down, nobody asked it to stay, and the week has turned cold. */
    public static boolean hibernates(boolean stocked,boolean persistent,double tWeek) {
        return stocked&&!persistent&&Dormancy.goHome(tWeek,ACTIVE_FROM);
    }
    /** Whether a hibernating hedgehog at its nest is discarded now: nobody is within {@link #WATCH}. */
    public static boolean discardsAtNest(double nearestPlayer) {return nearestPlayer>WATCH;}
    /** A stocked hedgehog that nobody is near goes at once, beyond {@link #FAR} blocks. */
    public static boolean goesWhenFar(boolean stocked,boolean persistent,boolean playerWithin64) {return stocked&&!persistent&&!playerWithin64;}

    // ---------------------------------------------------------------- synced state and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(BALL,(byte)0);
        data.define(SNOUT,(byte)30);
        data.define(SHOULDER,false);
        data.define(SHELL_TICK,(byte)0);
    }
    private static byte pct(float v) {return (byte)Math.clamp(Math.round(v*100F),0,100);}
    private void sync(EntityDataAccessor<Byte> key,float value) {
        byte b=pct(value);
        if(entityData.get(key)!=b) entityData.set(key,b);
    }
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    public float swim() {return walk();}
    public float flee() {return rolled()?1F:0F;}
    public int variant() {return 0;}
    /** 0 open .. 1 a closed ball. */
    public float ball() {return entityData.get(BALL)/100F;}
    /** 0 head up .. 1 nose to the ground. */
    public float snout() {return entityData.get(SNOUT)/100F;}
    /** 0..1: how fast it is going. */
    public float walk() {return Math.clamp((float)getDeltaMovement().horizontalDistance()/.1F,0F,1F);}

    /** Server: the spines are up (it has rolled or is rolling; a peek keeps them). */
    public boolean rolled() {return ballTarget>=PEEK;}
    public float ballTarget() {return ballTarget;}
    public void setBallTarget(float target) {ballTarget=Math.clamp(target,0F,1F);}
    @Override public void setWithdrawn(boolean withdrawn) {setBallTarget(withdrawn?1F:0F);}
    @Override public boolean withdrawn() {return rolled();}
    /** Something hit it (or a test says so): the roll goal picks this up on its next test. */
    public void struck() {struck=true;}
    boolean takeStruck() {boolean was=struck;struck=false;return was;}
    public boolean eating() {return chewLeft>0||handChewLeft>0;}
    public int shellTick() {return entityData.get(SHELL_TICK);}

    // ---------------------------------------------------------------- what it senses

    /** An owner and their calm pets can share a home. Even a familiar pet in combat is a threat. */
    public static boolean threat(Entity entity,Entity self) {
        if(entity==self||!entity.isAlive()) return false;
        if(entity instanceof Player player) return !player.isSpectator()&&!(self instanceof Hedgehog hedgehog&&hedgehog.isOwnedBy(player));
        if(entity instanceof TamableAnimal pet&&pet.isTame()&&self instanceof Hedgehog hog&&hog.isTame()
                &&hog.getOwnerReference()!=null&&hog.getOwnerReference().equals(pet.getOwnerReference())
                &&!pet.isAggressive()&&pet.getTarget()==null) return false;
        return entity instanceof Mob mob&&!(mob instanceof Hedgehog)&&mob.getType().getCategory()!=MobCategory.AMBIENT;
    }
    /** The distance to the nearest threat within {@code radius}, or infinity. One small box query. */
    public double nearestThreat(double radius) {
        var found=MobBehaviour.nearest(this,radius,e->threat(e,this));
        return found==null?Double.POSITIVE_INFINITY:Math.sqrt(distanceToSqr(found));
    }

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(0,new FloatGoal(this));
        // A curl holds off ordinary movement, but floating and emergency escape must still preempt it.
        goalSelector.addGoal(1,new RollGoal());
        goalSelector.addGoal(2,new HibernateGoal());
        goalSelector.addGoal(2,new FollowOwnerGoal(this,1.15,5,2) {
            private LivingEntity following;
            private boolean available(LivingEntity owner) {
                return isTame()&&!rolled()&&!onShoulder()&&!needsLanding&&owner!=null&&owner.isAlive()
                        &&owner.level()==level()&&!owner.isSpectator();
            }
            @Override public boolean canUse() {
                var owner=getOwner();
                if(!available(owner)||!super.canUse()) return false;
                following=owner;
                return true;
            }
            @Override public boolean canContinueToUse() {
                return available(following)&&following==getOwner()&&super.canContinueToUse();
            }
            @Override public void stop() {following=null;super.stop();}
        });
        goalSelector.addGoal(3,new SnuffleGoal());
        goalSelector.addGoal(3,new NestNapGoal());
        goalSelector.addGoal(3,new LitterGoal());
        goalSelector.addGoal(3,new WormOfferGoal());
        goalSelector.addGoal(4,new WanderGoal());
        goalSelector.addGoal(5,new RandomLookAroundGoal(this));
    }
    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    void buildGoalsForTest() {registerGoals();}
    Goal goalOf(Class<?> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return wrapped.getGoal();
        return null;
    }
    java.util.List<String> goalNames() {
        var out=new ArrayList<String>();
        for(var wrapped:goalSelector.getAvailableGoals()) out.add(wrapped.getGoal().getClass().getSimpleName());
        return out;
    }
    private Spots.Env env() {return new Spots.LevelEnv(level());}

    /** A dry cell to stand in: nothing solid in it, no fluid, a sturdy dry floor. */
    static boolean standable(LevelReader level,BlockPos cell) {
        if(!level.getFluidState(cell).isEmpty()||!level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()) return false;
        var below=cell.below();
        return level.getBlockState(below).isFaceSturdy(level,below,net.minecraft.core.Direction.UP)&&level.getFluidState(below).isEmpty();
    }
    private static boolean leafy(BlockState state) {return state.is(BlockTags.LEAVES)||state.is(Blocks.SWEET_BERRY_BUSH);}
    /** A cell it may go to to sleep the winter: standable, with a leaf block or a bush over it or at its side. */
    static boolean nest(LevelReader level,BlockPos cell) {
        if(!standable(level,cell)) return false;
        if(leafy(level.getBlockState(cell.above()))||leafy(level.getBlockState(cell.above(2)))) return true;
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var next=cell.relative(side);
            if(!level.hasChunkAt(next)) continue;
            if(leafy(level.getBlockState(next))||leafy(level.getBlockState(next.above()))) return true;
        }
        return false;
    }
    private boolean night() {long t=Math.floorMod(level().getDefaultClockTime(),24000L);return t>=12800||t<1000;}

    /** THE BALL. A player or a mob within {@link #ROLL_AT}, or any hurt, rolls it; it holds still, peeks, unrolls. */
    public final class RollGoal extends Goal {
        private int held,peekLeft,look,quiet;
        private boolean peeking;
        private float offerYaw=Float.NaN;
        public RollGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            if(isPassenger()||onShoulder()) return false;
            if(struck) return true;
            if(--look>0) return false;
            look=ROLL_LOOK_EVERY;
            return rollsAt(nearestThreat(ROLL_AT));
        }
        @Override public boolean canContinueToUse() {return held>0||peeking;}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            struck=false;peeking=false;peekLeft=quiet=0;offerYaw=Float.NaN;
            held=rollHold(random);
            getNavigation().stop();
            boolean was=rolled();
            setBallTarget(1F);
            if(!was) huff();
        }
        @Override public void tick() {
            // requiresUpdateEveryTick: on an odd tick this runs without the canContinueToUse check, so a roll that
            // ended on the tick before must not start a new peek or hold.
            if(held<=0&&!peeking) return;
            getNavigation().stop();
            setDeltaMovement(getDeltaMovement().multiply(.2,1,.2));
            if(struck) {struck=false;quiet=0;if(peeking) {peeking=false;setBallTarget(1F);}held=rollHold(random);}
            quiet++;
            if(--look<=0) {
                look=ROLL_LOOK_EVERY;
                double near=nearestThreat(CLEAR);
                if(!clear(near)) quiet=0;
                if(rollsAt(near)||peeking&&!clear(near)) {   // someone close again: shut tight and hold afresh
                    if(peeking) {peeking=false;setBallTarget(1F);}
                    held=Math.max(held,rollHold(random));
                } else if(isTame()&&quiet>=HOLD_MIN&&(!peeking||!Float.isNaN(offerYaw))) {
                    offerYaw=ownerOffering();
                    if(!peeking&&!Float.isNaN(offerYaw)) {peek();return;}
                }
            }
            if(peeking) {
                if(!Float.isNaN(offerYaw)) {
                    float yaw=Mth.approachDegrees(getYRot(),offerYaw,12F);
                    setYRot(yaw);
                    yBodyRot=yHeadRot=yaw;
                }
                if(--peekLeft<=0) {peeking=false;held=0;setBallTarget(0F);}
                return;
            }
            if(--held>0) return;
            if(clear(nearestThreat(CLEAR))) {offerYaw=Float.NaN;peek();}
            else held=rollHold(random);
        }
        private void peek() {peeking=true;peekLeft=PEEK_TICKS;setBallTarget(PEEK);held=0;}

        // Reuse the threat check cadence. Showing food never spends it, moves the pet or changes stay.
        private float ownerOffering() {
            if(!onGround()||isPassenger()||onShoulder()||isVehicle()||mayBeLeashed()
                    ||isInWater()||isOnFire()||isInLava()||hurtTime>0||!(getOwner() instanceof Player owner)
                    ||!owner.isAlive()||owner.isSpectator()||owner.level()!=level()||!owner.isShiftKeyDown()
                    ||!owner.onGround()||owner.isPassenger()||owner.isSleeping()
                    ||(!isFood(owner.getMainHandItem())&&!isFood(owner.getOffhandItem()))) return Float.NaN;
            double d=distanceToSqr(owner);
            if(d<1||d>9||!hasLineOfSight(owner)) return Float.NaN;
            return (float)Math.toDegrees(Math.atan2(owner.getZ()-getZ(),owner.getX()-getX()))-90F;
        }
        @Override public void stop() {
            held=0;peeking=false;
            setBallTarget(0F);
        }
        public int held() {return held;}
        public boolean peeking() {return peeking;}
    }

    private boolean freeToRoam() {
        return isAlive()&&!isPassenger()&&!isOrderedToSit()&&!needsLanding&&!rolled();
    }

    // Two short sweeps, drawing the nose back up between them. This is never a defensive curl.
    static float sweep(int tick) {
        return Math.clamp(1F-Math.abs(tick%24-12)/10F,0F,1F);
    }
    static boolean bedding(BlockState state) {
        return state.is(Blocks.LEAF_LITTER)&&state.getValue(BlockStateProperties.SEGMENT_AMOUNT)>=3;
    }
    /** Only on the bed the owner chose. A nap borrows the winter pose, never the discard or spine defence. */
    final class NestNapGoal extends Goal {
        private BlockPos bed;
        private int next;
        NestNapGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private boolean settled() {
            return isTame()&&getOwnerReference()!=null&&isOrderedToSit()&&isInSittingPose()&&isAlive()
                    &&!onShoulder()&&!needsLanding&&!mayBeLeashed()&&!isPassenger()&&!isVehicle()
                    &&onGround()&&!isInWater()&&!isInLava()&&!isOnFire()&&!isInPowderSnow&&!isNoAi()
                    &&!struck&&hurtTime==0&&ballTarget==0&&!eating()&&!isInLove()&&!night()
                    &&getDeltaMovement().horizontalDistanceSqr()<.0025;
        }
        @Override public boolean canUse() {
            if(!isOrderedToSit()||tickCount<next||level().isClientSide()) return false;
            next=tickCount+20;
            var at=blockPosition();
            if(ball!=0||!settled()||!level().hasChunkAt(at)||!bedding(level().getBlockState(at))) return false;
            var owner=getOwner();
            return (owner==null||distanceToSqr(owner)>=16)&&nest(level(),at);
        }
        @Override public void start() {
            navigation.stop();
            bed=blockPosition();
            napping=true;
        }
        @Override public boolean canContinueToUse() {
            return bed!=null&&greetingTick<OPEN_TICKS+24&&settled()&&bed.equals(blockPosition())
                    &&level().hasChunkAt(bed)&&bedding(level().getBlockState(bed))
                    &&(tickCount%10!=0||nest(level(),bed));
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            if(napping&&tickCount%5!=0) return;
            var owner=getOwner();
            if(!(owner instanceof Player)||!owner.isAlive()||owner.isSpectator()||owner.isSleeping()
                    ||owner.level()!=level()||distanceToSqr(owner)>9||!hasLineOfSight(owner)) {
                if(!napping) stop();
                return;
            }
            napping=false;
            greetingTick++;
            float yaw=(float)Math.toDegrees(Math.atan2(owner.getZ()-getZ(),owner.getX()-getX()))-90F;
            setYRot(Mth.approachDegrees(getYRot(),yaw,15F));
            yBodyRot=yHeadRot=getYRot();
        }
        @Override public void stop() {
            bed=null;
            napping=false;
            greetingTick=0;
            next=tickCount+80;
        }
    }
    /** A daytime pause in fallen leaves already under a hedge. No travel, block edits or hibernation. */
    private final class LitterGoal extends Goal {
        private int next;
        private BlockPos spot;
        private BlockState leaves;
        private float facing;
        LitterGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private boolean calm() {
            return freeToRoam()&&!isInSittingPose()&&getLeashData()==null&&!isVehicle()&&onGround()
                    &&!isBaby()&&!isInLove()&&!isNoAi()&&!isInWater()&&!isOnFire()&&!isInLava()
                    &&!struck&&hurtTime==0&&ball==0&&!eating()&&baitTick==0&&!cold&&!night()
                    &&getDeltaMovement().horizontalDistanceSqr()<.0025;
        }
        @Override public boolean canUse() {
            if(tickCount<next||!(level() instanceof ServerLevel))return false;
            next=tickCount+20;
            var at=blockPosition();
            if(!calm()||!level().hasChunkAt(at))return false;
            var state=level().getBlockState(at);
            if(!bedding(state)||!nest(level(),at))return false;
            spot=at;
            leaves=state;
            return true;
        }
        @Override public void start() {
            navigation.stop();
            facing=getYRot();
            litterTick=0;
        }
        @Override public boolean canContinueToUse() {
            return spot!=null&&litterTick<48&&calm()&&spot.equals(blockPosition())&&level().hasChunkAt(spot)
                    &&level().getBlockState(spot)==leaves&&nest(level(),spot);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            litterTick++;
            setYRot(facing+(litterTick<=24?-24:24)*sweep(litterTick));
            yBodyRot=yHeadRot=getYRot();
            if((litterTick==12||litterTick==36)&&level() instanceof ServerLevel server) {
                var nose=position().add(Vec3.directionFromRotation(0,getYRot()).scale(.2));
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,leaves),
                        nose.x,getY()+.08,nose.z,2,.06,.025,.06,.012);
            }
        }
        @Override public void stop() {
            if(spot==null)return;
            next=tickCount+(litterTick>=48?600:100);
            spot=null;
            leaves=null;
            litterTick=0;
        }
    }

    /** A wild adult can nose up to a still hand. Taming and spending the worm stay in mobInteract. */
    final class WormOfferGoal extends Goal {
        private static final double RANGE=4.5, STOP=2.5;
        private static final int PAUSE=12, APPROACH_LIMIT=100, SNIFF_TICKS=48;
        private Player visitor;
        private Vec3 offeredAt,end;
        private int next,elapsed;
        private boolean walking;

        WormOfferGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}

        private boolean curious() {
            return !isTame()&&!isBaby()&&freeToRoam()&&!isInSittingPose()&&!mayBeLeashed()&&!isVehicle()
                    &&!isNoAi()&&!cold&&!struck&&hurtTime==0&&ball==0&&!isInLove()&&!eating()
                    &&onGround()&&!isInWater()&&!isInLava()&&!isOnFire()&&!isInPowderSnow
                    &&level().getGameTime()>=mealAt+MEAL_REST;
        }
        private boolean offering(Player p) {
            return p.isAlive()&&!p.isRemoved()&&!p.isSpectator()&&p.level()==level()&&p.isShiftKeyDown()&&p.onGround()
                    &&!p.isPassenger()&&!p.isSleeping()&&!p.isInWater()&&!p.isOnFire()
                    &&p.isHolding(SmallFaunaContent.EARTHWORM_ITEM)
                    &&p.getDeltaMovement().horizontalDistanceSqr()<.001;
        }
        // A short, level walk only. The destination is outside the defensive radius but in feeding range.
        static Vec3 destination(Vec3 feet,Vec3 player) {
            Vec3 gap=player.subtract(feet).multiply(1,0,1);
            double d=gap.length();
            if(rollsAt(d)||d>RANGE||Math.abs(player.y-feet.y)>=.1) return null;
            return d<=STOP?feet:feet.add(gap.scale((d-STOP)/d));
        }
        private boolean findApproach(Player p) {
            var stop=destination(position(),p.position());
            int x=getBlockX(),z=getBlockZ();
            if(stop==null||!level().hasChunksAt(x-5,z-5,x+5,z+5))return false;
            var route=getBoundingBox().expandTowards(stop.subtract(position()));
            if(!level().getWorldBorder().isWithinBounds(route))return false;
            for(var cell:BlockPos.betweenClosed(route)) {
                var state=level().getBlockState(cell);
                if(!(state.isAir()||state.is(Blocks.SHORT_GRASS)||state.is(Blocks.LEAF_LITTER))
                        ||!level().getBlockState(cell.below()).is(SmallFaunaContent.WORM_SOIL)
                        ||!standable(level(),cell))return false;
            }
            if(!hasLineOfSight(p))return false;
            end=stop;
            return true;
        }
        @Override public boolean canUse() {
            if(isTame()||tickCount<next||level().isClientSide())return false;
            next=tickCount+SCAN_EVERY;
            if(!curious())return false;
            visitor=null;
            for(var p:level().getEntitiesOfClass(Player.class,getBoundingBox().inflate(RANGE,.1,RANGE),this::offering)) {
                if(visitor!=null&&distanceToSqr(p)>=distanceToSqr(visitor))continue;
                if(findApproach(p))visitor=p;
            }
            return visitor!=null;
        }
        @Override public void start() {
            navigation.stop();
            offeredAt=visitor.position();
            elapsed=offerSniff=0;
        }
        @Override public boolean canContinueToUse() {
            return visitor!=null&&(offerSniff==0?elapsed<APPROACH_LIMIT:offerSniff<SNIFF_TICKS)&&curious()&&offering(visitor)
                    &&visitor.distanceToSqr(offeredAt)<.01&&findApproach(visitor);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            float yaw=(float)Math.toDegrees(Math.atan2(visitor.getZ()-getZ(),visitor.getX()-getX()))-90F;
            setYRot(Mth.approachDegrees(getYRot(),yaw,16F));
            yBodyRot=yHeadRot=getYRot();
            getLookControl().setLookAt(visitor,20,15);
            if(++elapsed<=PAUSE)return; // Give the visitor time to hold still before taking a step.
            if(offerSniff==0&&distanceToSqr(end)>.15*.15) {
                walking=true;
                getMoveControl().setWantedPosition(end.x,end.y,end.z,SPEED_SNUFFLE);
            } else {
                halt();
                offerSniff++;
            }
        }
        private void halt() {
            if(!walking)return;
            walking=false;
            getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
            setZza(0);
        }
        @Override public void stop() {
            halt();
            next=tickCount+MEAL_REST;
            offerSniff=0;
            visitor=null;
            offeredAt=end=null;
        }
    }

    /** A new loose point every {@link #TURN_MIN}..{@link #TURN_MAX} ticks, nose down. */
    public final class WanderGoal extends Goal {
        private int next=20;private BlockPos cell;private Spots.Approach approach;
        public WanderGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(tickCount<next||!freeToRoam()) return false;
            boolean day=!night();
            next=tickCount+rollTurn(random,day&&stocked);
            if(day&&stocked&&random.nextInt(3)!=0) return false;   // a stocked one lies up by day, mostly
            cell=pickTurn();
            if(cell==null) return false;
            var point=Spots.jitter(env(),cell,random,.4);
            if(point==null) point=Vec3.atBottomCenterOf(cell);
            approach=Spots.approach(Hedgehog.this,point,SPEED_SNUFFLE);
            return true;
        }
        @Override public boolean canContinueToUse() {return approach!=null&&approach.state()==Spots.State.MOVING&&freeToRoam();}
        @Override public void tick() {
            if(approach==null) return;
            if(!freeToRoam()) {stop();return;}
            approach.tick();
        }
        @Override public void stop() {
            getNavigation().stop();approach=null;
            if(cell!=null) {Spots.Claims.of(level()).release(cell,CLAIM_WANDER,getUUID());cell=null;}
        }
        public BlockPos cell() {return cell;}
    }

    /** A point of the next stretch: {@link #WANDER_SAMPLES} random cells {@link #WANDER_MIN} to {@link #WANDER_MAX} blocks off in a
     *  random direction (Spots.scan only returns the nearest ring, which would make every turn one block), a softmax pick of the free
     *  ones and a claim of 1, so eight hedgehogs in one hedge do not walk to one block. Null when nothing is free. */
    BlockPos pickTurn() {
        var claims=Spots.Claims.of(level());long now=level().getGameTime();
        var cells=new ArrayList<BlockPos>();
        for(int i=0;i<WANDER_SAMPLES;i++) {
            double angle=random.nextDouble()*Math.PI*2,dist=WANDER_MIN+random.nextDouble()*(WANDER_MAX-WANDER_MIN);
            int dx=(int)Math.round(Math.cos(angle)*dist),dz=(int)Math.round(Math.sin(angle)*dist);
            for(int dy=0;dy>=-1||dy==1;dy=dy==0?1:dy==1?-1:-2) {   // level, then one up, then one down
                var c=blockPosition().offset(dx,dy,dz);
                if(standable(level(),c)) {cells.add(c);break;}
            }
        }
        var got=Spots.pick(random,cells,c->0.0,1.5,c->claims.free(c,CLAIM_WANDER,getUUID(),1,now));
        return got!=null&&claims.claim(got,CLAIM_WANDER,getUUID(),1,now)?got:null;
    }

    /** Takes an earthworm or a garden snail it reaches: a scan every 20 ticks in one 6 x 2 x 6 box, a reserved prey, three nods. */
    public final class SnuffleGoal extends Goal {
        private long nextScan;private boolean staggered;private Entity prey;private BlockPos reserved;
        private GardenSnail shell;
        private Player angler;
        private Spots.Approach approach;private int trip;
        private int scans;
        public SnuffleGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        boolean scanDue() {
            long now=level().getGameTime();
            if(!staggered) {staggered=true;nextScan=now+1+random.nextInt(SCAN_EVERY);}
            if(now<mealAt+MEAL_REST||now<nextScan) return false;
            nextScan=now+SCAN_EVERY;
            return true;
        }
        public static AABB scanBox(Vec3 feet) {
            return new AABB(feet.x-BOX_W/2,feet.y-BOX_H/2,feet.z-BOX_W/2,feet.x+BOX_W/2,feet.y+BOX_H/2,feet.z+BOX_W/2);
        }
        public int scans() {return scans;}
        public Entity prey() {return prey;}
        private boolean canForage() {
            return freeToRoam()&&!isInWater();
        }
        @Override public boolean canUse() {
            if(level().isClientSide()||!canForage()||!scanDue()) return false;
            scans++;
            Entity best=null;double closest=Double.MAX_VALUE;int seen=0;
            var owner=nearbyAngler();
            Earthworm bait=null;double nearestBait=Double.MAX_VALUE;
            var claims=Spots.Claims.of(level());
            for(var candidate:level().getEntities(Hedgehog.this,scanBox(position()),e->e.isAlive()&&!e.isPassenger())) {
                if(++seen>MAX_CANDIDATES) break;
                if(!StrikeGoal.accepts(Hedgehog.this,candidate)||candidate.isInWater()) continue;
                if(!claims.free(candidate.blockPosition(),CLAIM_PREY,getUUID(),1,level().getGameTime())) continue;
                double d=candidate.distanceToSqr(Hedgehog.this);
                // A closer snack can cost the whole feeding break. Prefer bait both can see
                // in this same bounded search, before committing to an approach or a claim.
                if(owner!=null&&candidate instanceof Earthworm worm) {
                    if(d<nearestBait&&visibleBait(owner,worm)) {nearestBait=d;bait=worm;}
                } else if(d<closest) {closest=d;best=candidate;}
            }
            if(bait!=null) best=bait;
            if(best==null||!claims.claim(best.blockPosition(),CLAIM_PREY,getUUID(),1,level().getGameTime())) return false;
            prey=best;reserved=best.blockPosition();
            return true;
        }
        @Override public boolean canContinueToUse() {
            if(!canForage()) return false;
            if(angler!=null) return baitTick>0&&baitTick<40&&angler==nearbyAngler()&&canShowWorm(angler);
            if(shell!=null) return shellTick()>0&&shellTick()<SHELL_TICKS&&canInspect(shell);
            return prey!=null&&prey.isAlive()&&trip<FOOD_GIVE_UP;
        }
        private Player nearbyAngler() {
            return isTame()&&getOwner() instanceof Player owner&&owner.isAlive()&&!owner.isSpectator()
                    &&owner.level()==level()&&distanceToSqr(owner)<=25&&owner.isHolding(Items.FISHING_ROD)?owner:null;
        }
        private boolean visibleBait(Player owner,Earthworm worm) {
            return worm.isPickable()&&hasLineOfSight(worm)&&owner.hasLineOfSight(worm);
        }
        private boolean canShowWorm(Player owner) {
            return onGround()&&!struck&&hurtTime==0&&ball==0&&!isLeashed()&&!isVehicle()&&!isInLove()
                    &&!isOnFire()&&!isInLava()&&prey instanceof Earthworm worm
                    &&worm.level()==level()&&!worm.isPassenger()&&!worm.isInWater()
                    &&distanceToSqr(worm)<=CHEW_REACH*CHEW_REACH&&Math.abs(getY()-worm.getY())<=.3
                    &&visibleBait(owner,worm);
        }
        /** The pet can cover the worm's tiny hitbox. Only relay a click on the live worm being pointed out. */
        private boolean collectBait(Player player,InteractionHand hand) {
            if(angler!=player||!canContinueToUse()||!(prey instanceof Earthworm worm)
                    ||!player.isWithinEntityInteractionRange(worm,0)||!player.hasLineOfSight(Hedgehog.this)
                    ||!level().getWorldBorder().isWithinBounds(worm.blockPosition())) return false;
            // Release the claim before the pickup callback. Earthworm alone awards the item and discards itself.
            stop();
            return player.interactOn(worm,hand,Vec3.ZERO).consumesAction();
        }
        /** Nod at the live bait, look back at the owner, then point again. */
        private void showWorm() {
            getNavigation().stop();
            baitTick++;
            getLookControl().setLookAt(lookingBack()?angler:prey,60,30);
            if(baitTick==6&&level() instanceof ServerLevel server)
                server.sendParticles(ParticleTypes.HAPPY_VILLAGER,prey.getX(),prey.getY()+.16,prey.getZ(),4,.09,.04,.09,0);
        }
        private boolean canInspect(GardenSnail snail) {
            return onGround()&&!struck&&hurtTime==0&&ball==0&&!isLeashed()&&!isVehicle()&&!isOnFire()&&!isInLava()
                    &&getDeltaMovement().horizontalDistanceSqr()<.04*.04
                    &&snail.isAlive()&&snail.level()==level()&&snail.withdrawn()&&!snail.isPassenger()&&!snail.isInWater()
                    &&distanceToSqr(snail)<=CHEW_REACH*CHEW_REACH&&Math.abs(getY()-snail.getY())<=.3&&hasLineOfSight(snail);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            trip=0;chewLeft=0;
            approach=Spots.approach(Hedgehog.this,prey.position(),SPEED_FOOD);
        }
        @Override public void tick() {
            if(prey==null&&shell==null) return;
            // The selector can tick between continuation checks, even on the last chew.
            if(!canContinueToUse()) {stop();return;}
            if(shell!=null) {
                inspect();
                return;
            }
            if(prey instanceof GardenSnail snail&&snail.withdrawn()) {
                // A shell is no longer a meal, even if the snail opens again during the reaction.
                boolean startled=chewLeft>0&&canInspect(snail);
                restAfterMiss();
                releasePrey();
                if(startled) {
                    shell=snail;
                    inspect();
                } else getNavigation().stop();
                return;
            }
            if(angler!=null) {showWorm();return;}
            // Use the existing hunt and claim. A rod raised during the final chew can still save the worm.
            if(prey instanceof Earthworm&&(chewLeft>0||distanceToSqr(prey)<=CHEW_REACH*CHEW_REACH)) {
                var owner=nearbyAngler();
                if(owner!=null) {
                    if(!canShowWorm(owner)) {restAfterMiss();stop();return;}
                    nextScan=level().getGameTime()+MEAL_REST;
                    angler=owner;
                    if(chewLeft==0) snuffle();
                    chewLeft=0;
                    showWorm();
                    return;
                }
            }
            getLookControl().setLookAt(prey,60,30);
            trip++;
            if(chewLeft>0) {
                getNavigation().stop();
                if(--chewLeft==0) bite();
                return;
            }
            if(distanceToSqr(prey)<=CHEW_REACH*CHEW_REACH) {
                getNavigation().stop();
                chewLeft=CHEW_NODS*NOD_TICKS;
                snuffle();
                return;
            }
            if(approach!=null&&approach.tick()==Spots.State.GAVE_UP) prey=null;
        }
        private void bite() {
            // The prey agrees one more time as it is taken (a snail that has withdrawn, a worm that has left, is not food).
            if(prey!=null&&prey.isAlive()&&!prey.isPassenger()&&!prey.isInWater()&&!isInWater()
                    &&distanceToSqr(prey)<=(CHEW_REACH+.4)*(CHEW_REACH+.4)
                    &&hasLineOfSight(prey)&&StrikeGoal.accepts(Hedgehog.this,prey)) {
                FoodWeb.ate(Hedgehog.this,prey);
                if(prey instanceof MobBehaviour.Prey eaten) eaten.taken(Hedgehog.this);
                else prey.discard();
                heal(1F);
                mealAt=level().getGameTime();
            } else restAfterMiss();
            prey=null;
        }
        private void inspect() {
            getNavigation().stop();
            getLookControl().setLookAt(shell,60,30);
            entityData.set(SHELL_TICK,(byte)(shellTick()+1));
        }
        private void restAfterMiss() {mealAt=level().getGameTime()-MEAL_REST+SCAN_EVERY*3;}
        private void releasePrey() {
            approach=null;chewLeft=0;prey=null;trip=0;
            if(reserved!=null) {Spots.Claims.of(level()).release(reserved,CLAIM_PREY,getUUID());reserved=null;}
        }
        @Override public void stop() {
            getNavigation().stop();
            releasePrey();
            shell=null;
            angler=null;baitTick=0;
            entityData.set(SHELL_TICK,(byte)0);
        }
    }

    // The approach can give up beside a hedge, or a visitor can nudge the sleeper into the open.
    static boolean sheltered(LevelReader level,BlockPos cell,BlockPos feet) {
        return cell!=null&&feet.distSqr(cell)<=6&&level.hasChunkAt(cell)&&level.hasChunkAt(feet)
                &&nest(level,cell)&&(cell.equals(feet)||nest(level,feet));
    }

    /** A slow tuck in 29 steps. Neither closing nor opening crosses the renderer's exact 70% peek. */
    static float easeRest(float curl) {return Math.min(.87F,curl+.03F);}

    /** A cold week: walk to a leaf nest and settle while watched. */
    public final class HibernateGoal extends Goal {
        private BlockPos cell;private Spots.Approach approach;private int trip,waited;
        public HibernateGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        private boolean eligible() {
            return cold&&stocked&&!isTame()&&freeToRoam()&&!isVehicle()&&getLeashData()==null
                    &&!struck&&hurtTime==0&&!isNoAi()&&!isOnFire()&&!isInWater()&&!isInLava()
                    &&!SmallFaunaStock.persistent(Hedgehog.this);
        }
        @Override public boolean canUse() {
            if(ball!=0||!eligible()) return false;
            cell=Spots.choose(env(),Spots.Claims.of(level()),CLAIM_NEST,2,getUUID(),blockPosition(),NEST_REACH,3,random,
                    c->nest(level(),c),c->-Math.sqrt(c.distSqr(blockPosition()))*.2,1.5,level().getGameTime());
            if(cell==null) return false;
            // Leave room for the approach's quarter-block arrival tolerance inside the sheltered cell.
            var point=Spots.jitter(env(),cell,random,.2);
            if(point==null) point=Vec3.atBottomCenterOf(cell);
            approach=Spots.approach(Hedgehog.this,point,SPEED_NEST);
            return true;
        }
        @Override public boolean canContinueToUse() {
            return trip<600&&waited<600&&eligible();
        }
        @Override public void start() {trip=0;waited=0;}
        @Override public void tick() {
            if(!canContinueToUse()) return;
            trip++;
            if(approach!=null&&approach.state()==Spots.State.MOVING) {approach.tick();return;}
            getNavigation().stop();
            var feet=blockPosition();
            if(!onGround()||curledAt!=null&&!curledAt.equals(feet)
                    ||(curledAt==null||trip%20==0)&&!sheltered(level(),cell,feet)) {
                curledAt=null;
                trip=600;
                return;
            }
            curledAt=feet;
            if(trip%20!=0) return;
            waited+=20;
            // The nearest-player query has an exclusive radius. A watcher exactly at WATCH still counts.
            var near=level().getNearestPlayer(Hedgehog.this,Math.nextUp(WATCH));
            if(discardsAtNest(near==null?Double.POSITIVE_INFINITY:near.distanceTo(Hedgehog.this))) {
                stop();
                discard();
            }
        }
        @Override public void stop() {
            curledAt=null;
            getNavigation().stop();approach=null;
            if(cell!=null) {Spots.Claims.of(level()).release(cell,CLAIM_NEST,getUUID());cell=null;}
        }
        public BlockPos cell() {return cell;}
    }

    // ---------------------------------------------------------------- one owner, one saved animal

    /** Match both hand-fed foods in the wildlife diet. A garden snail is live prey only. */
    @Override public boolean isFood(ItemStack stack) {
        return stack.is(Items.COOKED_CHICKEN)||stack.is(SmallFaunaContent.EARTHWORM_ITEM);
    }
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {return null;}
    @Override public void setTame(boolean tame,boolean updateAttributes) {
        super.setTame(tame,updateAttributes);
        if(tame) {
            stocked=false;
            cold=false;
            setPersistenceRequired();
        }
    }

    @Override public InteractionResult interact(Player player,InteractionHand hand,Vec3 location) {
        // Vanilla handles leads, leash transfers and shears before mobInteract sees the click.
        if(HedgehogShoulder.restoringLead(this)&&player.getItemInHand(hand).is(Items.LEAD)) return InteractionResult.PASS;
        if(isTame()&&!isOwnedBy(player)) {
            var stack=player.getItemInHand(hand);
            if(stack.is(Items.LEAD)||stack.is(Items.SHEARS)||player.isSecondaryUseActive()) return InteractionResult.PASS;
        }
        return super.interact(player,hand,location);
    }

    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if(!isAlive()||!player.isAlive()||player.isSpectator()||onShoulder()||needsLanding) return InteractionResult.PASS;
        var held=player.getItemInHand(hand);
        // Crouch with a rod to ask for the marked bait. Stand to cast or pick the pet up as usual.
        if(player.isShiftKeyDown()&&isTame()&&isOwnedBy(player)) {
            if(hand==InteractionHand.MAIN_HAND&&held.isEmpty()
                    &&(player.getOffhandItem().is(Items.FISHING_ROD)||player.getOffhandItem().is(Items.STICK)))
                return InteractionResult.PASS;
            if(held.is(Items.STICK)) return toggleStay(player);
            if(held.is(Items.FISHING_ROD)) {
                if(level().isClientSide()) return InteractionResult.SUCCESS;
                if(goalOf(SnuffleGoal.class) instanceof SnuffleGoal goal&&goal.collectBait(player,hand))
                    return InteractionResult.SUCCESS;
                if(tickCount>=nextBaitHint) {
                    player.sendOverlayMessage(net.minecraft.network.chat.Component.translatableWithFallback(
                            "message.realistic_worldgen.hedgehog.bait","Stay close and wait for your hedgehog to point at a worm."));
                    nextBaitHint=tickCount+40;
                }
                return InteractionResult.SUCCESS;
            }
        }
        if(held.is(Items.GOLDEN_DANDELION)&&isTame()&&!isOwnedBy(player)) return InteractionResult.PASS;
        if(isFood(held)) {
            if(isTame()&&(!isOwnedBy(player)||getHealth()>=getMaxHealth())) return InteractionResult.PASS;
            if(!isTame()&&(HedgehogShoulder.restoringLead(this)
                    ||getLeashHolder() instanceof Player holder&&holder!=player)) return InteractionResult.PASS;
            if(!level().isClientSide()) {
                usePlayerItem(player,hand,held);
                if(!isTame()) {
                    stopGroundActivity();
                    tame(player);
                    level().broadcastEntityEvent(this,(byte)7);
                    player.sendOverlayMessage(net.minecraft.network.chat.Component.translatableWithFallback(
                            "message.realistic_worldgen.hedgehog.command","Crouch and use a stick to tell your hedgehog to stay or follow."));
                } else heal(2F);
                handMeal();
            }
            return InteractionResult.SUCCESS;
        }
        if(!held.isEmpty()||hand!=InteractionHand.MAIN_HAND) return super.mobInteract(player,hand);
        var status=pickupStatus(player);
        if(status!=Pickup.READY) {
            if(!level().isClientSide()&&status!=Pickup.UNAVAILABLE&&(status!=lastHint||tickCount-hintTick>=40)) {
                player.sendOverlayMessage(status.hint());
                lastHint=status;
                hintTick=tickCount;
            }
            return InteractionResult.PASS;
        }
        if(!level().isClientSide()) {
            lastHint=null;
            stopGroundActivity();
            // A successful pickup supersedes the saved ground order. A blocked pickup keeps it.
            setOrderedToSit(false);
            setInSittingPose(false);
            shoulderCarrier=HedgehogShoulder.claim(player,false);
            entityData.set(SHOULDER,true);
            carryTick();
        }
        return InteractionResult.SUCCESS;
    }

    /** The food already paid for the heal or tame. Release a live meal even on the
     *  last chew, without cancelling a defensive roll or changing the stay order. */
    private void handMeal() {
        boolean chewing=eating();
        if(goalOf(SnuffleGoal.class) instanceof SnuffleGoal hunt
                &&(hunt.reserved!=null||hunt.prey!=null||hunt.shell!=null)) hunt.stop();
        mealAt=level().getGameTime();
        // A returning owner can feed a sleepy pet before it finishes opening.
        handChewLeft=(ball==0||napping||greetingTick>0)&&canChewByHand()?CHEW_NODS*NOD_TICKS:0;
        if(handChewLeft>0&&!chewing) snuffle();
    }

    private boolean canChewByHand() {
        return isTame()&&isAlive()&&onGround()&&!onShoulder()&&!isPassenger()&&!isVehicle()
                &&!isInWater()&&!isInLava()&&!isOnFire()&&!isInPowderSnow
                &&!struck&&hurtTime==0&&!rolled();
    }

    private InteractionResult toggleStay(Player owner) {
        if(owner.level()!=level()||owner.isRemoved()||owner.isSleeping()||isPassenger()||isVehicle()||mayBeLeashed())
            return InteractionResult.PASS;
        if(level().isClientSide()) return InteractionResult.SUCCESS;
        boolean stay=!isOrderedToSit();
        if(stay&&(!onGround()||isInWater()||isInLava()||isOnFire()||isInPowderSnow)) {
            owner.sendOverlayMessage(net.minecraft.network.chat.Component.translatableWithFallback(
                    "message.realistic_worldgen.hedgehog.ground","Move your hedgehog to dry ground first."));
            return InteractionResult.SUCCESS;
        }
        groundOrder(owner,stay);
        return InteractionResult.SUCCESS;
    }

    private void groundOrder(Player owner,boolean stay) {
        setOrderedToSit(stay);
        setInSittingPose(stay);
        // Release claims before the next bite or step, without interrupting a defensive curl or escape.
        if(stay) for(var wrapped:goalSelector.getAvailableGoals()) {
            var goal=wrapped.getGoal();
            if(wrapped.isRunning()&&(goal instanceof SnuffleGoal||goal instanceof LitterGoal
                    ||goal instanceof WanderGoal||goal instanceof FollowOwnerGoal))
                wrapped.stop();
        }
        owner.sendOverlayMessage(net.minecraft.network.chat.Component.translatableWithFallback(
                "message.realistic_worldgen.hedgehog."+(stay?"stay":"follow"),
                stay?"Your hedgehog will wait here.":"Your hedgehog will follow you."));
    }

    private Pickup lastHint;
    private int hintTick,nextBaitHint;

    // Only an empty main-hand request can give hints. Never scan for other pets during carry ticks.
    Pickup pickupStatus(Player player) {
        var status=HedgehogShoulder.carryStatus(this,player);
        if(status==Pickup.UNAVAILABLE) return status;
        var off=player.getOffhandItem();
        if(isFood(off)) return getHealth()>=getMaxHealth()?Pickup.FOOD:Pickup.UNAVAILABLE;
        if(isBaby()&&off.is(Items.GOLDEN_DANDELION)||off.is(Items.LEAD)&&canBeLeashed()
                ||off.is(Items.NAME_TAG)&&off.has(DataComponents.CUSTOM_NAME)) return Pickup.UNAVAILABLE;
        // A late click can still reach the hitbox after the owner has left carry range.
        if(status==Pickup.READY&&!HedgehogShoulder.inRange(distanceToSqr(player))) return Pickup.UNAVAILABLE;
        if(status==Pickup.READY&&!level().isClientSide()&&HedgehogShoulder.occupied(player,false)) return Pickup.OCCUPIED;
        return status;
    }

    private void stopGroundActivity() {
        // stop() also releases the prey, nest and wander reservations, including a noninterruptible curl.
        for(var goal:goalSelector.getAvailableGoals()) if(goal.isRunning()) goal.stop();
        getNavigation().stop();
        struck=false;
        handChewLeft=0;
        ball=ballTarget=snoutEased=snoutTarget=0;
        sync(BALL,0);
        sync(SNOUT,0);
        entityData.set(SHELL_TICK,(byte)0);
        contacts.clear();
        lastBristle=-BRISTLE_REST;
    }

    public boolean onShoulder() {return entityData.get(SHOULDER);}
    /** A perched pet is sitting for AI and courtship, without saving a permanent sit command. */
    @Override public boolean isOrderedToSit() {return onShoulder()||super.isOrderedToSit();}
    public static Vec3 shoulderOf(Player player,float partialTicks) {
        return HedgehogShoulder.position(player,partialTicks);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(SHOULDER.equals(key)) noPhysics=onShoulder();
        if(BALL.equals(key)&&ball()<PEEK&&level().isClientSide()) lastBristle=-BRISTLE_REST;
    }
    @Override public boolean isPickable() {return !onShoulder()&&super.isPickable();}
    @Override public boolean canBeLeashed() {return !onShoulder()&&super.canBeLeashed();}
    @Override public boolean canUsePortal(boolean allowPassengers) {
        return !onShoulder()&&super.canUsePortal(allowPassengers);
    }
    private void carryTick() {
        if(!(getOwner() instanceof Player player)||shoulderCarrier==null||!shoulderCarrier.refersTo(player)
                ||!HedgehogShoulder.inRange(distanceToSqr(player))) {
            leaveShoulder(null);
            return;
        }
        var status=HedgehogShoulder.carryStatus(this,player);
        if(status!=Pickup.READY) {
            // Match a cub on the other shoulder. A forced exit or emergency landing never orders a stay.
            boolean settle=status==Pickup.CROUCHING&&player.onGround()&&!player.isOnFire()
                    &&!player.isFallFlying()&&!player.getAbilities().flying
                    &&!player.isInWater()&&!player.isInLava()&&!player.isInPowderSnow
                    &&!struck&&hurtTime==0&&!isOnFire()&&!isInWater()&&!isInLava()&&!isInPowderSnow
                    &&player.isHolding(stack->stack.is(ItemTags.BEDS)||stack.is(Items.STRAW_BED));
            if(leaveShoulder(settle?player:null)&&settle&&level().getEntitiesOfClass(Player.class,getBoundingBox(),
                    other->other.isAlive()&&!other.isSpectator()).isEmpty()) groundOrder(player,true);
            return;
        }
        setPos(shoulderOf(player,1));
        setYRot(player.yBodyRot);
        yBodyRot=yHeadRot=player.yBodyRot;
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
    }
    // A deliberate bed release can put the pet in the very spot that NestNapGoal recognizes.
    // Check one sight line from the keeper and one from the offset shoulder, only on release.
    private @Nullable Vec3 pointedNest(Player owner) {
        var origin=owner.blockPosition();
        if(distanceToSqr(owner)>4||!level().hasChunksAt(origin.offset(-3,0,-3),origin.offset(3,0,3))
                ||!(owner.pick(Math.min(3,owner.blockInteractionRange()),1,false) instanceof BlockHitResult hit)
                ||hit.getType()!=HitResult.Type.BLOCK) return null;
        var at=hit.getBlockPos();
        // The ray can pass between leaves and hit the top of the supporting block.
        if(hit.getDirection()==Direction.UP&&at.getY()==origin.getY()-1) at=at.above();
        if(at.getY()!=origin.getY()||!at.closerThan(origin,2.5)
                ||!bedding(level().getBlockState(at))||!nest(level(),at)) return null;
        var floor=level().getBlockState(at.below());
        // A pointed bed bypasses landingSite. Apply the same support and hull checks here.
        if(floor.is(Blocks.MAGMA_BLOCK)||getType().isBlockDangerous(floor)
                ||WildCompanions.unsafeSupport(this,at,floor)) return null;
        var feet=DismountHelper.findSafeDismountLocation(getType(),level(),at,true);
        if(feet==null||!feet.equals(Vec3.atBottomCenterOf(at))) return null;
        var box=getDimensions(getPose()).makeBoundingBox(feet);
        if(box.intersects(owner.getBoundingBox())||!DismountHelper.canDismountTo(level(),this,box)
                ||!level().noEntityCollision(this,box)
                ||level().clip(new ClipContext(getEyePosition(),feet.add(0,.15,0),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this)).getType()!=HitResult.Type.MISS
                ||!level().getEntitiesOfClass(LivingEntity.class,box,
                        other->other!=this&&other.isAlive()&&!other.isSpectator()).isEmpty()) return null;
        return feet;
    }

    private boolean leaveShoulder(@Nullable Player settling) {
        entityData.set(SHOULDER,false);
        shoulderCarrier=null;
        if(isPassenger()) return false;
        var nest=settling==null?null:pointedNest(settling);
        var site=nest==null?HedgehogShoulder.landingSite(this):new HedgehogShoulder.Landing(nest,true);
        setPos(site.feet());
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
        return site.separateFloor();
    }

    // ---------------------------------------------------------------- one tick of its own

    @Override public void tick() {
        // A saved shoulder position can be next to a wall. Wait until the chunk ticks to check nearby floors.
        if(needsLanding) {
            needsLanding=false;
            leaveShoulder(null);
        }
        super.tick();
    }

    @Override public void aiStep() {
        if(onShoulder()) {
            if(!level().isClientSide()) carryTick();
            return;
        }
        super.aiStep();
        if(level().isClientSide()) return;
        tickOwn();
    }
    private boolean lookingBack() {return baitTick>12&&baitTick<=24;}
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void tickOwn() {
        ball=(curledAt!=null||napping)&&ballTarget==0&&!isNoAi()?easeRest(ball):easeBall(ball,ballTarget);
        sync(BALL,ball);
        if(rolled()||ball>0F) setDeltaMovement(getDeltaMovement().multiply(.3,1,.3));
        // The nose: down while it works, dipping through a chew, up in a ball.
        if(handChewLeft>0&&!canChewByHand()) handChewLeft=0;
        if(handChewLeft>0&&ball==0) snoutTarget=chewSnout(handChewLeft--);
        else if(chewLeft>0) snoutTarget=chewSnout(chewLeft);
        else if(ball>.05F) snoutTarget=0F;
        else if(greetingTick>0) snoutTarget=sweep(2*Math.max(0,greetingTick-OPEN_TICKS));
        else if(baitTick>0) snoutTarget=lookingBack()?0F:1F;
        else if(offerSniff>0) snoutTarget=.1F+.9F*sweep(offerSniff);
        else if(litterTick>0) snoutTarget=.35F+.65F*sweep(litterTick);
        else snoutTarget=getDeltaMovement().horizontalDistanceSqr()>1e-5?1F:.35F;
        snoutEased+=Math.clamp(snoutTarget-snoutEased,-.15F,.15F);
        sync(SNOUT,snoutEased);
        // A stocked hedgehog reads the week every 200 ticks (a cell read, cached per cell), spread by id.
        if(stocked&&(tickCount+getId())%200==0&&level() instanceof ServerLevel server) {
            double week=FaunaClimate.at(server,blockPosition()).tWeek();
            cold=hibernates(stocked,SmallFaunaStock.persistent(this),week);
        }
    }
    // ---------------------------------------------------------------- hurt: the spines

    /** Player touch checks a much larger area than the feet. Only a visibly closed, grounded
     * ball can prick a player walking on it. The owner is safe nearby, but still has to watch their step. */
    static boolean touchesSpines(boolean rolled,float curl,boolean carried,boolean grounded,AABB body,AABB feet) {
        return rolled&&curl>=PEEK&&!carried&&grounded
                &&feet.minY>=body.minY-.0625&&feet.minY<=body.maxY+.03125
                &&feet.maxX>body.minX&&feet.minX<body.maxX&&feet.maxZ>body.minZ&&feet.minZ<body.maxZ;
    }

    /** One hit per player per contact. A full second clear of the spines re-arms the next step. */
    static final class StepContacts {
        private final HashMap<UUID,Integer> last=new HashMap<>();
        boolean touch(UUID id,int now) {
            var previous=last.put(id,now);
            if(previous!=null&&now-previous<20) return false;
            last.values().removeIf(tick->now-tick>=20);
            return true;
        }
        void clear() {last.clear();}
    }

    @Override public void playerTouch(Player player) {
        super.playerTouch(player);
        if(level() instanceof ServerLevel server&&feelStep(player))
            player.hurtServer(server,server.damageSources().thorns(this),THORNS_DAMAGE);
    }

    /** A close footfall lifts the quills. Only a foot actually on them spends the walker's contact. */
    boolean feelStep(Player player) {
        if(!rolled()||!isAlive()||isPassenger()||!player.isAlive()||player.isSpectator()||player.isCreative()
                ||player.isPassenger()||player.getAbilities().flying||player.level()!=level()) return false;
        boolean grounded=onGround()&&player.onGround();
        var body=getBoundingBox();
        var feet=player.getBoundingBox();
        boolean touch=touchesSpines(rolled(),ball(),onShoulder(),grounded,body,feet);
        if(touch&&!contacts.touch(player.getUUID(),tickCount)) return false;
        // A single pulse serves every observer, even when several players arrive together.
        if(tickCount-lastBristle>=BRISTLE_REST&&(touch
                ||grounded&&ball()>=PEEK&&!onShoulder()&&approaching(player,body,feet))) {
            lastBristle=tickCount;
            level().broadcastEntityEvent(this,EntityEvent.SHAKE);
        }
        return touch;
    }

    private boolean approaching(Player player,AABB body,AABB feet) {
        if(player.isShiftKeyDown()||player.isInWater()||isInWater()||feet.minY<body.minY-.0625
                ||feet.minY>body.minY+.0625) return false;
        double dx=Math.max(0,Math.max(feet.minX-body.maxX,body.minX-feet.maxX));
        double dz=Math.max(0,Math.max(feet.minZ-body.maxZ,body.minZ-feet.maxZ));
        if(dx*dx+dz*dz>.45*.45) return false;
        var step=player.getKnownMovement();
        return step.horizontalDistanceSqr()>.04*.04
                &&step.x*(getX()-player.getX())+step.z*(getZ()-player.getZ())>0;
    }

    @Override public void handleEntityEvent(byte event) {
        if(event==EntityEvent.SHAKE) lastBristle=tickCount;
        else super.handleEntityEvent(event);
    }

    public float bristleTime(float partialTick) {
        int elapsed=tickCount-lastBristle;
        return elapsed>=0&&elapsed<BRISTLE_TICKS&&ball()>=PEEK&&!onShoulder()&&!isPassenger()&&isAlive()
                ?elapsed+partialTick:0F;
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        if(onShoulder()&&source.is(DamageTypes.IN_WALL)) return false;
        boolean rolledBefore=rolled();
        boolean hurt=super.hurtServer(level,source,damageTaken(rolledBefore,damage));
        if(hurt) {
            struck=true;
            if(spinesHit(rolledBefore,melee(source))) {
                var attacker=source.getEntity();
                if(attacker!=null) attacker.hurtServer(level,level.damageSources().thorns(this),THORNS_DAMAGE);
            }
        }
        return hurt;
    }

    // ---------------------------------------------------------------- where it lives

    /** The stock puts it down on a hedge edge at night; an egg or a command may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<Hedgehog> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        // Becoming tamable must not add random babies to the existing spawn groups.
        return super.finalizeSpawn(level,difficulty,reason,group==null?new AgeableMobGroupData(false):group);
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked&&!isTame();}
    @Override public boolean removeWhenFarAway(double distance) {return !isTame();}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&goesWhenFar(stocked,SmallFaunaStock.persistent(this),server.getNearestPlayer(this,FAR)!=null)) {
            discard();
            return;
        }
        super.checkDespawn();
    }
    @Override public boolean isPushable() {return !onShoulder()&&!rolled()&&super.isPushable();}

    // ---------------------------------------------------------------- the voices (2.0.6): hooks; the voices come with SF2-41a

    /** The mod's {@code mob.hedgehog.<part>} sound, or {@code fallback} while SF2-41a has not registered it (the soundscape task
     *  cross-checks the names, so this card does not add them). */
    static SoundEvent voice(String part,SoundEvent fallback) {
        try {return AtmosphereContent.voice("hedgehog",part);}
        catch(IllegalArgumentException notYet) {return fallback;}
    }
    static SoundEvent huffSound() {return AtmosphereContent.voice("hedgehog","huff");}
    static SoundEvent snuffleSound() {return AtmosphereContent.voice("hedgehog","snuffle");}
    /** HOOK ({@code hedgehog.huff}): the short breath as it rolls up. */
    private void huff() {
        if(!level().isClientSide()) playSound(huffSound(),.5F,1.1F+random.nextFloat()*.2F);
    }
    /** HOOK ({@code hedgehog.snuffle}): the wet snuffle as it chews. */
    private void snuffle() {
        if(!level().isClientSide()) playSound(snuffleSound(),.4F,.9F+random.nextFloat()*.2F);
    }
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.HEDGEHOG_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.HEDGEHOG_DEATH;}
    @Override protected float getSoundVolume() {return .4F;}

    // ---------------------------------------------------------------- saved

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(!isPassenger()&&(onShoulder()||needsLanding)) output.putBoolean("WasCarried",true);
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        // Older pets without a coat attachment retain their original appearance.
        freshCoat=false;
        super.readAdditionalSaveData(input);
        entityData.set(SHOULDER,false);
        shoulderCarrier=null;
        needsLanding=isTame()&&input.getBooleanOr("WasCarried",false);
        mind().load(input);
    }

    /** Test seam: the ball as the server holds it (unsynced, exact). */
    float ballExact() {return ball;}
    /** Test seam: the cold week the nest goal reads (the server sets it from {@link #hibernates} every 200 ticks). */
    void setCold(boolean cold) {this.cold=cold;}
}
