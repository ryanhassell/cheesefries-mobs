package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.fish.Salmon;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.RareCoat;
import org.realisticworldgen.fabric.mob.DenDisturbance;
import org.realisticworldgen.fabric.mob.DenGoal;
import org.realisticworldgen.fabric.mob.FishTheShallowsGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.GrazeGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.PlayFightGoal;
import org.realisticworldgen.fabric.mob.RaidNestGoal;
import org.realisticworldgen.fabric.mob.RestGoal;
import org.realisticworldgen.fabric.mob.RoamGoal;
import org.realisticworldgen.fabric.mob.RubTreeGoal;
import org.realisticworldgen.fabric.mob.SniffAirGoal;
import org.realisticworldgen.fabric.mob.StripBerriesGoal;
import org.realisticworldgen.fabric.season.FaunaClimate;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.season.SeasonLaws;
import org.realisticworldgen.planet.Year;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** R304. THE BROWN BEAR of the boreal and temperate forest, the mountain valleys and the river country.
 *
 *  <h2>A day, not a job</h2>
 *  Reported from play: "it also only digs? get rid of the digging and let it scratch trees (dont change the block and
 *  dont have it only do this)". Measured on a dedicated server ({@link BehaviourSmoke}, {@code -Psmoke=bear_time}) the
 *  old bear spent 99.5% of spring and of summer DIGGING, four of five adults in ONE unbroken dig for the whole ten-minute
 *  watch, having walked one to five blocks. Three faults, and every one of them is fixed here rather than tuned round:
 *  <ol>
 *  <li>THE DIG NEVER GAVE UP. It chose a patch, walked at it, and if the patch could not be reached it walked at it for
 *      ever; nothing lower could run, and the synced work said DIG the whole time. Every shared goal this bear uses now
 *      gives up a walk it cannot finish.</li>
 *  <li>HUNGER WAS THE FAT RESERVE. Every food goal asked whether {@link #condition} -- the year's fat, which moves over
 *      days -- was under its bar, and a spring or summer bear is under every bar for weeks. A root was worth .006, so
 *      digging never lifted it clear. Hunger is now a BELLY ({@link #belly}): it fills with a meal and empties over a
 *      few minutes, and a bear forages from {@link #HUNGRY} until it is {@link #FULL} and then does something else. The
 *      fat still comes from what it eats, at the season's rate, and still draws the animal.</li>
 *  <li>THE BODY COULD NOT GET BETWEEN THE TREES. A block and a half wide needs a two-block gap in every wood it walks
 *      through; it is under a block now, as a cow is, and the model is longer than its box as a cow's is.</li>
 *  </ol>
 *
 *  What it does instead is a set, and none of it owns the animal:
 *  <ul>
 *  <li>FORAGES while it is hungry, taking the easy food first: FISH at a rapid and GORGE when the salmon are running
 *      ({@link FishTheShallowsGoal}); MEAT left lying, a kill's remains ({@link org.realisticworldgen.fabric.mob.ScavengeGoal},
 *      which finds it for every scavenger); BERRIES in late
 *      season ({@link StripBerriesGoal}); a BEE NEST, stung the whole time ({@link RaidNestGoal}); and otherwise it
 *      GRAZES -- grass, sedge, ferns, forbs and the roots in soft ground, head down and drifting over a meadow
 *      ({@link GrazeGoal}), with the ground left as it was. No digging and no churned earth.</li>
 *  <li>SCRATCHES A TREE, now and then, and the same tree: rears with its back to the trunk and works itself up and
 *      down it, or stands to it and rakes it with its claws ({@link RubTreeGoal}). Both leave the tree unchanged.</li>
 *  <li>STANDS UP TO SCENT THE AIR when it catches something it cannot place, or just to check the wind
 *      ({@link SniffAirGoal}); once it has placed a player it is no longer surprised by them, and walks away.</li>
 *  <li>LIES UP in a day bed it keeps under cover, in the heat of the day and through part of the night
 *      ({@link RestGoal}).</li>
 *  <li>ROAMS its ground in long unhurried walks ({@link RoamGoal}), and strolls.</li>
 *  <li>DENS in autumn and sleeps the winter through, coming out thin ({@link DenGoal}).</li>
 *  <li>A SOW WITH CUBS: she keeps to their pace and will not walk off from a straggler; they follow her
 *      ({@link FollowMotherGoal}), wrestle each other when she is lying up or feeding ({@link PlayFightGoal}), lie down
 *      beside her, and crop the ground near her while she feeds.</li>
 *  </ul>
 *
 *  <h2>Condition is the spine of the year</h2>
 *  {@link #condition} is how fat the bear is, 0 to 1. What it eats puts condition on at the season's rate -- several
 *  times as much in autumn, which is hyperphagia -- it burns slowly awake and steadily asleep, and it comes out of the
 *  den at {@link #THIN}. The client narrows the barrel with it and the fat it drops scales with it.
 *
 *  <h2>Dangerous in exactly three cases</h2>
 *  R304: "dangerous when surprised, with a cub, or at a kill, and otherwise wants nothing to do with a player"
 *  ({@link #provoked}): a player inside {@link #SURPRISE} it had not seen coming, a player inside {@link #CUB_GUARD} of
 *  a sow with a cub, a player inside {@link #KILL_GUARD} of a bear at its food. Otherwise it walks away at
 *  {@link #AVOID}.
 *
 *  <h2>What it leaves and what it is worth (R302)</h2>
 *  Hide and fat; the fat renders to {@link BearDenContent#RENDERED_BEAR_FAT}, the longest-burning animal fuel. */
public final class BrownBear extends BearMount implements MobBehaviour.Busy,MobBehaviour.Keeps,MobBehaviour.Activity,
        org.realisticworldgen.fabric.mob.Meat.Eater {
    // ---------------------------------------------------------------- what the client is told

    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(BrownBear.class,EntityDataSerializers.BYTE);
    /** How far through the current piece of work it is, 0 to 100, so a swipe lands on the same tick on both sides. */
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(BrownBear.class,EntityDataSerializers.BYTE);
    /** Condition as a byte, 0 to 100: the client narrows the animal with it, so a spring bear is visibly a thin one. */
    private static final EntityDataAccessor<Byte> CONDITION=SynchedEntityData.defineId(BrownBear.class,EntityDataSerializers.BYTE);
    /** Whether it is reared up on its hind legs -- the threat, the reach for a nest, and the stand to scent the air. */
    private static final EntityDataAccessor<Boolean> REARED=SynchedEntityData.defineId(BrownBear.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> RESIDUE=SynchedEntityData.defineId(BrownBear.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> SHOULDER=SynchedEntityData.defineId(BrownBear.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> COAT=SynchedEntityData.defineId(BrownBear.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> CLIMBING=SynchedEntityData.defineId(BrownBear.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> COMB_START=SynchedEntityData.defineId(BrownBear.class,EntityDataSerializers.LONG);
    private static final int HONEY_FACE=1,HONEY_PAWS=2,BERRY_FACE=4,BERRY_PAWS=8;
    static final int HONEY_TICKS=20*90;
    static final int COMB_TICKS=20*4;
    // Uncurl at the existing .06 per tick before the seated meal takes over.
    static final int COMB_RISE=18;
    private int stickyTicks,honeyPawsTicks,berryFaceTicks,berryPawsTicks,waitingForGround;
    private boolean needsLanding;

    // ---------------------------------------------------------------- the numbers

    /** The three guard distances, in blocks, and the one avoidance. R304's three dangers, as three numbers. */
    public static final double SURPRISE=5,CUB_GUARD=11,KILL_GUARD=7,AVOID=13;
    /** How long a player has to have been in sight for the bear not to be surprised by them, in ticks. */
    public static final int SEEN_FOR=60;
    /** How long it stays angry once it has been provoked. Long: a bear does not forget in three seconds. */
    public static final int ANGRY_FOR=500;
    /** Condition it comes out of the den at, and the condition it will not den below. */
    public static final float THIN=.18F,DEN_AT=.55F;
    /** Condition burnt a tick awake and a tick asleep. Awake is about a twenty-fifth a day, which what a summer bear
     *  eats more than covers; asleep is what turns a fat autumn bear into a thin spring one. SN-13: asleep is a tenth of a day
     *  (it was .6 a day, which left a bear woken by a midwinter warm spell below the den threshold after two days); a fat
     *  .95 bear reaches {@link #THIN} after about eight den days, a winter of the 32-day year. */
    public static final float BURN_AWAKE=.0000015F,BURN_ASLEEP=.0000040F;
    /** THE BELLY: under {@link #HUNGRY} it starts foraging and it keeps on until {@link #FULL}. The gap between the two
     *  is what makes a meal a meal -- a bear that stopped the moment it was no longer hungry would feed a mouthful at a
     *  time all day, which is the old bear again by a different road. */
    public static final float HUNGRY=.40F,FULL=.92F;
    /** How fast the belly empties, a tick: full to empty in four minutes in summer. Faster in autumn --
     *  hyperphagia is appetite as well as worth -- and a little faster in spring, when it comes out empty. */
    public static final float EMPTIES=1/5000F,AUTUMN_APPETITE=1.4F,SPRING_APPETITE=1.15F;
    /** What a mouthful fills the belly by. */
    public static final float BELLY_FISH=.20F,BELLY_BERRY=.045F,BELLY_COMB=.12F,BELLY_CARRION=.09F,BELLY_GRAZE=.05F,
            BELLY_ROE=.05F;
    /** How much of what fills the belly goes on as condition, before the season multiplies it. */
    public static final float CONDITION_SHARE=.012F;
    /** How much more a mouthful is worth in autumn than at any other time: hyperphagia. */
    public static final float AUTUMN_WORTH=3.4F;
    /** How far a bear walks its ground, from where it was first met. */
    public static final double RANGE=64;

    private float condition=.55F,belly=.6F;
    /** The fishing goal, kept so a test and a report can read how many fish it landed. */
    private FishTheShallowsGoal fishing;
    /** How many fish the fishing goal has landed since this bear spawned (a report, not saved). */
    public int fishLanded() {return fishing==null?0:fishing.landed();}
    private boolean foraging;
    private int honeyRest;
    private static final int BERRY_REST=20*90;
    private int berryRest;
    private CompanionDenGoal winterDen;
    private BeeWatchGoal beeWatch;
    private FishAlongsideGoal fishAlongside;
    private static final int HONEY_REST=20*90;
    private int angry,seen,near=Integer.MAX_VALUE;
    private int warning,retreat,afterHit;
    private UUID frightenedBy;
    private final BearEncounter encounter=new BearEncounter();

    public boolean blackBear() {return getType()==BrownBearContent.BLACK_BEAR;}
    private EntityType<BrownBear> familyType() {return blackBear()?BrownBearContent.BLACK_BEAR:BrownBearContent.BROWN_BEAR;}
    public boolean retreating() {return retreat>0;}
    boolean pursuing() {return warning==0&&!retreating()&&getTarget()!=null&&canAttack(getTarget());}

    private void backDown() {
        angry=warning=denCharge=0;
        setTarget(null);
        getNavigation().stop();
    }

    private void flee(Player player) {
        if(retreat==0) backDown();
        frightenedBy=player.getUUID();
        retreat=120;
        if(asleep()) {disturbedWake=true;disturbance.reset();calm=0;}
    }

    private void confront(Player player,boolean hit) {
        if(isTame()) return;
        if(blackBear()&&hit) {flee(player);return;}
        if(retreat>0) return;
        if(hit) {afterHit=60;warning=0;}
        if(getTarget()!=player&&afterHit==0) {
            warning=16;
            playSound(AtmosphereContent.voice("bear","jawpop"),.7F,.92F+random.nextFloat()*.14F);
        }
        angry=ANGRY_FOR;
        setTarget(player);
    }
    /** Server only: whether the swipe now running has already been spoken for, so one swipe makes one splash. */
    private boolean swiped;
    private BlockPos tree,den,bed,home;
    /** A cub's mother, by UUID so it survives a save; null for a grown bear. */
    private UUID mother;
    private BrownBear motherSeen;
    private final List<BrownBear> cubsSeen=new ArrayList<>();
    private int familyLook,motherLook;
    private DenGoal denGoal;
    /** SN-13: game days of warmth the sleeper has had (saved); whether the wake now under way is a warmth wake; whether the cell
     *  is one a bear never dens in (read once a minute while it sleeps). */
    private float warmDays;
    private boolean wokeWarm,noDenHere;
    /** BD-2 (BEAR-DENS 5.1): the sex (assigned at the first tick from the UUID unless a spawn sets it; saved), a pregnant sow, and the local year
     *  the pregnancy was last decided in. */
    private boolean female,sexed,expecting;
    /** BD-7 (BEAR-DENS 5.4): the den in {@code den} is this bear's own (placed in it, or chose it and slept in it): a failed walk does not forget it, and the
     *  summer range is {@link #DEN_RANGE} round it. Saved as {@code OwnDen}. No initialiser: the goals are made inside the Mob constructor. */
    private boolean ownDen;
    private int decidedYear=Integer.MIN_VALUE;
    /** BD-2 (5.5): the den disturbance state; whether the wake now under way is a disturbance wake, and whether it was a sow's (angry) rather than a
     *  lone bear's (groggy); whether the wake keeps its condition; ticks (in fours) with no player near since the wake; ticks left in the groggy stretch;
     *  ticks left keeping near the den after emerging with cubs. */
    private final DenDisturbance disturbance=new DenDisturbance();
    private boolean disturbedWake,sowWake,keepCondition;
    private int calm,groggy,nearDen,denCharge;
    // One short server clock. Negative ticks count down a lone bear's wake,
    // positive ticks the warning from a mother. Normal threats never set it.
    public static final int GROGGY_TICKS=100, DEN_CHARGE_TICKS=32;
    private static final EntityDataAccessor<Byte> WAKE=SynchedEntityData.defineId(BrownBear.class,EntityDataSerializers.BYTE);
    // Only a clock travels to observers. The fish was consumed by the hand interaction.
    private static final EntityDataAccessor<Long> SALMON_START=SynchedEntityData.defineId(BrownBear.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> SHAKE_START=SynchedEntityData.defineId(BrownBear.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Byte> TREAT=SynchedEntityData.defineId(BrownBear.class,EntityDataSerializers.BYTE);
    static final int SHAKE_TICKS=28;
    private int rinseDeadline;
    static final int SALMON_TICKS=32;
    public int wakeTicks() {return entityData.get(WAKE);}
    public float denStep,denStepO;
    /** Client only: the eased pieces of every state, so nothing switches on. */
    public float work,workO,reared,rearedO,fat,fatO,swipe,swipeO,sleep,sleepO,rest,restO;

    public BrownBear(EntityType<? extends BrownBear> type,Level level) {
        super(type,level);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,0);
        if(!level.isClientSide()) entityData.set(COAT,rolledCoat(getUUID()));
    }

    /** The original coat gets 60% of ordinary rolls. Special UUID coats keep visual priority. */
    static byte rolledCoat(UUID id) {
        long roll=mix(id,0xC0A7L)%5;
        return (byte)(RareCoat.present(id)||roll<3?0:roll-2);
    }
    public int coatVariant() {return entityData.get(COAT);}
    public boolean isTreeClimbing() {return entityData.get(CLIMBING);}
    void setTreeClimbing(boolean active) {entityData.set(CLIMBING,active);}

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,34.0)
                .add(Attributes.MOVEMENT_SPEED,.24)
                .add(Attributes.ATTACK_DAMAGE,7.0)
                .add(Attributes.ATTACK_KNOCKBACK,1.2)
                .add(Attributes.FOLLOW_RANGE,24)
                .add(Attributes.STEP_HEIGHT,1.1);
    }

    // ---------------------------------------------------------------- the goal list

    /** Goals are made for every bear, and a cub is made a cub after it is built, so each goal asks which it is. */
    @Override protected void registerGoals() {
        denGoal=new DenGoal(this,this,kept(()->den,p->{den=p;if(p==null) ownDen=false;}),.9,this::denning,this::rousing,this::slept).owned(()->ownDen).companion(new DenGoal.Companion() {
            @Override public boolean follows() {return isBaby()&&motherOf()!=null;}
            @Override public BlockPos spot(ServerLevel level) {
                var mum=motherOf();
                return mum==null||mum.den==null?null:DenGoal.reserveCubSpot(level,mum.den,BrownBear.this);
            }
            @Override public boolean readyToSleep(BlockPos bed) {
                var mum=motherOf();
                if(mum==null||mum.den==null||mum.den.distSqr(bed)>4) return false;
                if(mum.asleep()) return true;
                getLookControl().setLookAt(mum,25,20);
                return false;
            }
            @Override public int range(int normal) {return isBaby()?Math.min(normal,20):normal;}
        });
        goalSelector.addGoal(0,new FloatGoal(this));
        // Winter first: a denned bear does nothing else, and the goal holds MOVE, LOOK and JUMP so nothing can start.
        goalSelector.addGoal(1,denGoal);
        goalSelector.addGoal(1,new BearClimbing(this));
        goalSelector.addGoal(1,new AvoidEntityGoal<>(this,Player.class,24F,1.5,1.65,
                living->retreat>0&&living.getUUID().equals(frightenedBy)));
        goalSelector.addGoal(2,new MeleeAttackGoal(this,1.35,true) {
            @Override public boolean canUse() {return warning==0&&retreat==0&&super.canUse();}
            @Override public boolean canContinueToUse() {
                return warning==0&&retreat==0&&super.canContinueToUse();
            }
        });
        // A CUB keeps up with its mother before anything else.
        goalSelector.addGoal(2,new FollowMotherGoal(this,this::motherOf,7,3.5,1.0,1.35));
        goalSelector.addGoal(2,new BearTreatGoal(this));
        registerTreeGoals(false);
        // THE FOOD, while it is hungry, the easiest first.
        fishing=new FishTheShallowsGoal(this,this,1.0,()->grown()&&(hungry()||gorging()),this::tookFish,this::tookRoe);
        goalSelector.addGoal(3,fishing);
        goalSelector.addGoal(4,new org.realisticworldgen.fabric.mob.ScavengeGoal(this,1.0,32,true,
                ()->grown()&&hungry(),()->ate(BELLY_CARRION)));
        goalSelector.addGoal(4,new StripBerriesGoal(this,this,1.0,()->grown()&&hungry()&&berrySeason(),this::ateBerries));
        goalSelector.addGoal(5,new CubHoneyGoal());
        goalSelector.addGoal(5,new CubBerryGoal());
        goalSelector.addGoal(6,new GrazeGoal(this,this,.7,()->grown()?hungry():motherFeeding(),GrazeGoal::forage,this::grazed));
        // "Otherwise wants nothing to do with a player": it walks away, and only while it has no reason to stand.
        goalSelector.addGoal(7,new AvoidEntityGoal<>(this,Player.class,(float)AVOID,1.0,1.3,
                living->grown()&&living instanceof Player player&&!player.isSpectator()&&!player.isCreative()
                        &&angry<=0&&!guarding()));
        // Up on the hind legs to place a scent: a player, a wolf, another bear -- or nothing, now and then.
        goalSelector.addGoal(8,new SniffAirGoal(this,this,BrownBear::worthScenting,SURPRISE+2,24,70,500,120,
                ()->grown()&&!foraging&&!resting(),this::placed));
        goalSelector.addGoal(8,new PlayFightGoal(this,this,1.1,this::playful)
                .whileSafe(other->other instanceof BrownBear cub&&cub.readyToPlay()));
        goalSelector.addGoal(10,new RestGoal(this,this,kept(()->bed,p->bed=p),.8,this::drowsy,this::disturbed,
                this::spell,900));
        goalSelector.addGoal(11,new RoamGoal(this,.8,12,28,()->roamRange(ownDen&&den!=null),()->home,500,this::free));
        goalSelector.addGoal(12,new WaterAvoidingRandomStrollGoal(this,.7) {
            @Override public boolean canUse() {return (grown()?free():true)&&super.canUse();}
        });
        goalSelector.addGoal(13,new LookAtPlayerGoal(this,Player.class,10F));
        goalSelector.addGoal(14,new RandomLookAroundGoal(this));
        targetSelector.addGoal(1,new HurtByTargetGoal(this,Player.class,Bee.class));
    }
    /** R399. One stroke of the claw sharpening: the dull bark scratch, on the tick the paw goes down the trunk (the goal
     *  calls this on the animation's five strikes), quiet. */
    private void scratch(int strike) {
        playSound(AtmosphereContent.voice("bear","rake"),.5F,.9F+random.nextFloat()*.2F);
    }
    /** A place the animal keeps, as a pair of accessors: the bear keeps its tree, its den and its bed. */
    private static MobBehaviour.Keeps kept(java.util.function.Supplier<BlockPos> get,java.util.function.Consumer<BlockPos> set) {
        return new MobBehaviour.Keeps() {
            @Override public BlockPos kept() {return get.get();}
            @Override public void keep(BlockPos pos) {set.accept(pos);}
        };
    }
    /** The bear itself keeps its tree: the one a bare {@link MobBehaviour.Keeps} caller means. */
    @Override public BlockPos kept() {return tree;}
    @Override public void keep(BlockPos pos) {tree=pos;}
    /** R311. First at any meat on the ground. */
    @Override public int carrionRank() {return org.realisticworldgen.fabric.mob.Meat.RANK_BEAR;}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DOING,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,(byte)0);
        data.define(CONDITION,(byte)55);
        data.define(REARED,false);
        data.define(WAKE,(byte)0);
        data.define(RESIDUE,(byte)0);
        data.define(SHOULDER,false);
        data.define(COAT,(byte)0);
        data.define(CLIMBING,false);
        data.define(COMB_START,-1L);
        data.define(SALMON_START,-1L);
        data.define(SHAKE_START,-1L);
        data.define(TREAT,(byte)0);
    }
    @Override public MobBehaviour.Doing doing() {
        return MobBehaviour.Doing.values()[Math.clamp(entityData.get(DOING),(byte)0,
                (byte)(MobBehaviour.Doing.values().length-1))];
    }
    @Override public void setDoing(MobBehaviour.Doing doing) {
        if(doing()!=doing) entityData.set(DOING,(byte)doing.ordinal());
    }
    @Override public void setDoingPhase(float phase) {entityData.set(PHASE,(byte)Math.clamp((int)(phase*100),0,100));}
    /** How far through the current piece of work it is, 0 to 1. */
    public float phase() {return Math.clamp(entityData.get(PHASE)/100F,0,1);}
    /** How fat it is, 0 to 1: the client narrows the animal with it. */
    public float condition() {return Math.clamp(entityData.get(CONDITION)/100F,0,1);}
    public boolean reared() {
        // A cub's sniff ends with a short settling phase in the same pose.
        if(isBaby()&&doing()==MobBehaviour.Doing.SNIFF)return !isTame()&&!isNoAi()&&phase()<1;
        // Companions skip the wild threat/scent update. Their hive reach uses
        // the same synced pass clock, with no extra flag or second AI pass.
        if(!isTame())return entityData.get(REARED);
        if(doing()==MobBehaviour.Doing.SNIFF)return phase()<1&&!isNoAi()&&!isInSittingPose()&&!isVehicle()&&!isPassenger();
        return phase()>.5F&&doing()==MobBehaviour.Doing.RAID&&!isBaby()&&!isTreeClimbing()
                &&!isEatingComb()&&!isInSittingPose()&&!isVehicle()&&!isPassenger();
    }
    /** Whether it is in its den and under. A client reads the synced work, which the den goal holds at SLEEP for exactly
     *  as long as the animal is under; goals are made on the server only. */
    public boolean asleep() {
        if(isTame()) return (isInSittingPose()||doing()==MobBehaviour.Doing.SLEEP)&&!hasCombMeal();
        if(level().isClientSide()) return doing()==MobBehaviour.Doing.SLEEP;
        return denGoal!=null&&denGoal.asleep();
    }
    /** Whether it is lying up in its bed: the synced work, on either side. */
    public boolean resting() {return doing()==MobBehaviour.Doing.REST;}
    private boolean grown() {return !isBaby();}

    // ---------------------------------------------------------------- the year, the belly, and what food is worth

    /** Where this bear's place is in the year: the calendar's local phase (the far side of the equator is half a year out). */
    private float season() {return Seasons.localPhase(level(),blockPosition());}
    /** R304: berries "in late season". */
    public boolean berrySeason() {
        float at=season();
        return Year.summer(at)>.35F||Year.autumn(at)>.05F;
    }
    /** How much a mouthful is worth to the year's fat right now: three and a half times as much in autumn. */
    public float worth() {return 1+(AUTUMN_WORTH-1)*Year.autumn(season());}
    /** The den season (SN-13, SEASONS 4.8): the window of the year in which a bear may be denned, on the LOCAL phase (never in
     *  summer, whatever the cold), the hard wake, and the cold the cell asks for. {@link Year#weight} overlaps its neighbours by
     *  design, so the windows are phases and not season weights. In autumn ({@code DEN_FROM} to {@code WINTER_FROM}) only a fat
     *  bear dens, and only in a cold snap; in winter any bear above {@code DEN_AT * .7} does. */
    public static final float DEN_FROM=.55F,DEN_UNTIL=.05F,WINTER_FROM=.75F,HARD_WAKE=.25F;
    /** BD-2 (BEAR-DENS 5.1). Where in the local year a sow is mated and becomes {@code Expecting} (from this phase to {@link #DEN_FROM}), where the cubs are
     *  born in the den, and the phase before which a sow with newborn cubs cannot wake of her own accord. */
    public static final float EXPECT_FROM=.40F,BIRTH_AT=.90F,LATE_WAKE=.15F;
    /** Bears within {@link #BIRTH_RANGE} blocks (others than this one) at or over which no sow becomes {@code Expecting}; days a family keeps within
     *  {@link #NEAR_DEN} blocks of the den after emerging; ticks of calm a lone bear needs before it sleeps again after a disturbance. */
    public static final int BIRTH_CAP=5,NEAR_DEN_DAYS=2,LONE_CALM=600;
    public static final double BIRTH_RANGE=96,NEAR_DEN=24;
    /** A cub's ticks left to grow up at its birth ({@code Year.TICKS * 1.35}, the second spring) over which it is under half a year old. */
    public static final int NEWBORN_REMAINING=(int)Math.round(Year.TICKS*(1.35-.5));
    /** Game days of warmth that wake a bear in spring (local phase under {@link #HARD_WAKE}) and at other times. */
    public static final float WARM_DAYS_SPRING=1F,WARM_DAYS_OTHER=2F;
    /** The cold a bear dens at: a degree above freezing at most, four under the cell's annual mean (SEASONS 3.7). */
    public static double denTemp(double annualMeanC) {return Math.min(1,annualMeanC-4);}
    /** The warmth that wakes it: the annual mean, and never within four degrees of the den cold. */
    public static double wakeTemp(double annualMeanC) {return Math.max(denTemp(annualMeanC)+4,annualMeanC);}
    /** Time to go in: the den window, the cell's cold, and the condition. */
    private boolean denning() {
        if(level().isClientSide()||!(level() instanceof ServerLevel server)) return false;
        // A cub follows its mother (BEAR-DENS 5.2): it dens when she is in her den, or on her way to it, near enough to follow.
        if(isBaby()) {
            var mum=motherOf();
            if(mum!=null) {
                double d=mum.distanceToSqr(this);
                return mum.asleep()&&d<16*16||mum.doing()==MobBehaviour.Doing.DEN&&d<24*24;
            }
        }
        var air=FaunaClimate.at(server,blockPosition());
        if(!denningAt(air.localPhase(),condition,air.tWeek(),air.annualMean(),air.mode(),expecting)) return false;
        // Woken by a player (5.5): not back to bed while it is still angry or a player is still about.
        return !disturbedWake||mayReturnToDen(sowWake,calm,angry);
    }
    /** BD-2 (5.5): whether a bear woken by a disturbance may go back to its bed: a sow once she has stopped being angry and no player is within
     *  {@link #CUB_GUARD}; a lone bear once no player has been within 12 blocks for {@link #LONE_CALM} ticks. {@code calm} counts the ticks. */
    public static boolean mayReturnToDen(boolean sow,int calm,int angry) {
        return angry<=0&&calm>=(sow?1:LONE_CALM);
    }
    /** The den rule on a LOCAL year phase, a condition and the cell's week temperature, annual mean and climate mode: the pure
     *  form of {@link #denning}. A tropical or aseasonal cell never has a bear in a den. */
    public static boolean denningAt(float at,float condition,double tWeek,double annualMean,byte mode) {
        return denningAt(at,condition,tWeek,annualMean,mode,false);
    }
    /** BD-2 (5.1): as above, and a pregnant sow in the condition of {@link #DEN_AT} dens without the cold snap, in autumn or winter. */
    public static boolean denningAt(float at,float condition,double tWeek,double annualMean,byte mode,boolean expecting) {
        if(mode==SeasonLaws.TROPICAL||mode==SeasonLaws.ASEASONAL) return false;
        boolean winter=at>=WINTER_FROM||at<DEN_UNTIL,autumn=at>=DEN_FROM&&at<WINTER_FROM;
        if(!winter&&!autumn) return false;
        if(!(expecting&&condition>=DEN_AT)&&tWeek>denTemp(annualMean)) return false;
        return (winter||condition>=DEN_AT)&&condition>=DEN_AT*.7F;
    }
    /** BD-2 (5.5): the disturbance wake itself. The flag stays set until the bear is back in its bed (it is cleared by the settling sleep), so
     *  it may rouse only a bear that is under: asked while the bear walks back, it must be false or the den goal ends before it arrives. */
    public static boolean rouseForDisturbance(boolean disturbedWake,boolean asleep) {return disturbedWake&&asleep;}
    /** BD-2 (5.1): the two-day family leash after a spring wake, one tick on: counts down to zero and stays there. */
    public static int nearDenLeft(int ticks) {return ticks>0?ticks-1:0;}
    /** The leash timer as loaded: a damaged or missing value is no leash. The vanilla home the save restores is cleared when this is 0. */
    public static int nearDenLoaded(int saved) {return Math.max(0,saved);}
    /** Time to come out: summer, a warm spell, or trouble. */
    private boolean rousing() {
        boolean hurt=getLastHurtByMob()!=null;
        // A cub wakes when its mother does (BEAR-DENS 5.2), and on its own trouble; one on its way in waits for her to settle.
        if(isBaby()) {
            var mum=motherOf();
            if(mum!=null) {
                wokeWarm=false;keepCondition=false;
                if(hurt) return true;
                return !(mum.asleep()||!asleep()&&mum.doing()==MobBehaviour.Doing.DEN);
            }
        }
        boolean upset=angry>0&&!disturbedWake;
        float at=season();
        if(hurt||upset||noDenHere||outOfSeasonAt(at)) {wokeWarm=false;keepCondition=false;return true;}
        // A disturbance wake (5.5) keeps the condition it had: it is not the hard wake, and it may sleep again that winter.
        if(rouseForDisturbance(disturbedWake,asleep())) {wokeWarm=false;keepCondition=true;return true;}
        wokeWarm=warmWakeDue(warmDays,at)&&!holdsInDen(at,hasNewbornCubs(),expecting);
        return wokeWarm;
    }
    /** BD-2 (5.1): a sow with cubs under half a year old cannot wake of her own accord before {@link #LATE_WAKE} (day 5 of the spring), nor a
     *  pregnant sow before she has given birth. Trouble still wakes her. */
    public static boolean holdsInDen(float at,boolean newbornCubs,boolean expecting) {
        return newbornCubs&&(at>=BIRTH_AT||at<LATE_WAKE)||expecting&&at>=WINTER_FROM;
    }
    /** Whether a cub with that age (negative while it is a cub, in ticks) is under half a year old. */
    public static boolean newbornAge(int age) {return -age>NEWBORN_REMAINING;}
    private boolean hasNewbornCubs() {
        for(var cub:cubs()) if(newbornAge(cub.getAge())) return true;
        return false;
    }
    /** Summer and the autumn before the den window, on a LOCAL year phase, from the hard wake at {@link #HARD_WAKE}: the pure form
     *  of the calendar's part of {@link #rousing}. */
    public static boolean outOfSeasonAt(float at) {return at>=HARD_WAKE&&at<DEN_FROM;}
    /** The days of warmth a bear needs before it wakes: one in spring, two at other times. */
    public static float warmDaysNeeded(float at) {return at<HARD_WAKE?WARM_DAYS_SPRING:WARM_DAYS_OTHER;}
    /** Whether the saved warm days have reached what a wake needs (a little under, so 60 steps of 400 ticks make one day). */
    public static boolean warmWakeDue(float warmDays,float at) {return warmDays+1e-3F>=warmDaysNeeded(at);}
    /** The warm-day counter after one {@link DenGoal#THINK_EVERY} step: grows while the week is at or above the wake warmth. */
    public static float advanceWarmDays(float warmDays,double tWeek,double annualMean) {
        return tWeek>=wakeTemp(annualMean)?warmDays+DenGoal.THINK_EVERY/(float)Year.TICKS_A_DAY:0F;
    }
    /** The condition a bear carries out of its den. A normal wake comes out {@link #THIN}; a WARMTH wake keeps what is left,
     *  because {@link #THIN} is under {@code DEN_AT * .7} and a bear clamped to it could never den again at the next cold. */
    public static float conditionAfterWake(float condition,boolean warmWake) {return warmWake?condition:Math.min(condition,THIN);}
    private void slept(boolean settling) {
        if(isTame()) return;
        if(settling) {
            warmDays=0F;disturbedWake=false;sowWake=false;calm=0;disturbance.reset();
            // A returning cub keeps the family den across a save just like a cub born there.
            var mum=motherOf();
            if(mum!=null&&mum.asleep()&&mum.den!=null) den=mum.den;
            // Slept in it: the den is this bear's own now, and its home (BD-7, 5.4).
            if(den!=null) {ownDen=true;home=den;}
            return;
        }
        if(!isBaby()) {
            condition=conditionAfterWake(condition,wokeWarm||keepCondition);
            belly=.1F;
            entityData.set(CONDITION,(byte)Math.round(condition*100));
        }
        wokeWarm=false;keepCondition=false;warmDays=0F;
        // The family stays near its den for two days after it comes out in spring (5.1).
        if(den!=null&&(isBaby()||!cubs().isEmpty())&&season()<HARD_WAKE) {
            setHomeTo(den,(int)NEAR_DEN);
            nearDen=NEAR_DEN_DAYS*(int)Year.TICKS_A_DAY;
        }
    }

    // ---------------------------------------------------------------- the pure rules of the year of a family (BD-2, BEAR-DENS 5.1)

    /** The ticks a cub has left to grow up after its most recent birth point at local year phase {@code p}: to the second spring's hard wake
     *  ({@link #HARD_WAKE}). A cub born at {@link #BIRTH_AT} has {@code 1.35} years; one met in summer has under a year. */
    public static int cubAgeTicks(float p) {
        return (int)Math.round(Year.TICKS*(p>=BIRTH_AT?2.25-p:1.25-p));
    }
    /** The {@code Age} a cub gets at phase {@code p}: negative, vanilla's own ageing then runs it up to zero at the second spring. */
    public static int cubSpawnAge(float p) {return -cubAgeTicks(p);}
    /** The sex from the UUID, half and half. */
    public static boolean femaleByUuid(UUID id) {
        return (mix(id,0x51ED27L)&1L)==0L;
    }
    /** The pregnancy roll for a year, two in three, from the UUID and the local year index. */
    public static boolean expectingRoll(UUID id,int yearIndex) {
        return Math.floorMod(mix(id,yearIndex*0x9E3779B97F4A7C15L+17L),3L)<2L;
    }
    private static long mix(UUID id,long salt) {
        long h=id.getMostSignificantBits()*0xBF58476D1CE4E5B9L^id.getLeastSignificantBits()*0x94D049BB133111EBL^salt*0xD6E8FEB86659FD93L;
        h^=h>>>31;h*=0x7FB5D329728EA185L;h^=h>>>27;h*=0x81DADEF4BC2DD44DL;h^=h>>>33;
        return h&Long.MAX_VALUE;
    }
    /** The local year a season tick is in (the far side of the equator is half a year out). */
    public static int yearIndex(long seasonTick,boolean southern) {
        return (int)Math.floorDiv(seasonTick+(southern?Year.TICKS/2:0L),Year.TICKS);
    }
    /** Whether a bear becomes {@code Expecting} at the mating decision: a grown female, no cubs of the year with her, the roll, and under
     *  {@link #BIRTH_CAP} other bears within {@link #BIRTH_RANGE} blocks. */
    public static boolean becomesExpecting(boolean grown,boolean female,boolean cubsWithHer,boolean roll,int otherBearsNear) {
        return grown&&female&&!cubsWithHer&&roll&&otherBearsNear<BIRTH_CAP;
    }
    /** Whether the cubs are born now: an {@code Expecting} sow, asleep in her den, from {@link #BIRTH_AT} to the end of the year. */
    public static boolean birthDue(boolean expecting,boolean asleep,float at) {return expecting&&asleep&&at>=BIRTH_AT;}
    /** The litter from a roll of 0 to 19: one cub in 5 of 20, three in 3 of 20, two in the other 12. */
    public static int litterOf(int roll) {return switch(roll) {case 0,1,2,3,4->1;case 5,6,7->3;default->2;};}

    // ---------------------------------------------------------------- sexes, pregnancy and birth (BD-2)

    public boolean isFemale() {return female;}
    public boolean isExpecting() {return expecting;}
    public void setExpecting(boolean expecting) {this.expecting=expecting;}
    /** The stock of a den (BD-7) sets the sex it wants. */
    public void setFemale(boolean female) {this.female=female;sexed=true;}
    public BlockPos den() {return den;}

    /** Every {@link DenGoal#THINK_EVERY} ticks: the sex if there is none, the mating decision once a year, the birth. */
    private void yearOfTheFamily(ServerLevel level,boolean under) {
        if(!sexed) {female=femaleByUuid(getUUID());sexed=true;}
        float at=season();
        if(grown()&&female&&at>=EXPECT_FROM&&at<DEN_FROM) {
            int year=yearIndex(Seasons.tick(level),Seasons.seasonLatitude(level,blockPosition())<0);
            if(decidedYear!=year) {
                decidedYear=year;
                int near=level.getEntitiesOfClass(BrownBear.class,getBoundingBox().inflate(BIRTH_RANGE),b->b!=this&&b.getType()==getType()).size();
                expecting=becomesExpecting(true,true,!cubs().isEmpty(),expectingRoll(getUUID(),year),near);
            }
        } else if(expecting&&at>=HARD_WAKE&&at<EXPECT_FROM) expecting=false;
        if(birthDue(expecting,under,at)) giveBirth(level,at);
    }
    /** The litter, born asleep beside her in the den (5.1, 5.2). */
    private void giveBirth(ServerLevel level,float at) {
        expecting=false;
        int litter=litterOf(random.nextInt(20));
        for(int i=0;i<litter;i++) {
            var cub=familyType().create(level,EntitySpawnReason.BREEDING);
            if(cub==null) continue;
            cub.setBaby(true);
            cub.setAge(cubSpawnAge(at));
            var spot=den!=null?DenGoal.cubSpot(level,den,i):null;
            if(spot==null) spot=blockPosition();
            cub.snapTo(spot.getX()+.5,spot.getY(),spot.getZ()+.5,getYRot(),0);
            adopt(cub);
            // The same record the generator's cubs come from: persistent, the mother's den its own, asleep beside her (5.4).
            cub.settle(BearDenFamilies.bornCub(spot.getX(),spot.getY(),spot.getZ(),at),den!=null?den:spot);
            level.addFreshEntity(cub);
        }
    }
    /** BD-2 (5.3). The den adopts the bear: {@code bed} becomes its den and its home, and with {@code asleepNow} the den goal starts it asleep on the
     *  next goal tick, with no think wait (a stocked family released in the den season; a cub born beside its mother). */
    public void adoptDen(BlockPos bed,boolean asleepNow) {
        den=bed;home=bed;
        if(asleepNow&&denGoal!=null) denGoal.armDenned();
    }

    // ---------------------------------------------------------------- the family at home (BD-7, BEAR-DENS 5.4: real entities, no den block)

    /** The summer range of a bear that owns a den: it forages within this of the den so the autumn walk back stays inside path-finding reach (R3). */
    public static final double DEN_RANGE=48;
    /** How far a bear roams from its home: {@link #DEN_RANGE} round an owned den, {@link #RANGE} otherwise. */
    public static double roamRange(boolean ownedDen) {return ownedDen?DEN_RANGE:RANGE;}
    /** Whether a loaded bear starts asleep again on its first goal tick: it was asleep (or armed to be) when saved, and it still has a den. */
    public static boolean rearmOnLoad(boolean denAsleep,boolean hasDen) {return denAsleep&&hasDen;}
    /** What is saved as {@code DenAsleep}: asleep now, or armed to be on the next goal tick (a bear saved straight after it was placed). */
    public static boolean denAsleepToSave(boolean asleep,boolean armed) {return asleep||armed;}
    public boolean ownsDen() {return ownDen;}

    /** Settles a planned member (a generated family bear, or a cub born in the den) into the den at {@code bed}: persistent, the den its own, asleep
     *  at the next goal tick when planned asleep. The one code path both the generator and {@code giveBirth} use. */
    public void settle(BearDenFamilies.Member m,BlockPos bed) {
        if(m.sex()!=BearDenFamilies.Sex.ANY) setFemale(m.sex()==BearDenFamilies.Sex.FEMALE);
        expecting=m.expecting();
        if(m.condition()>=0F) {
            condition=Math.clamp(m.condition(),0,1);
            entityData.set(CONDITION,(byte)Math.round(condition*100));
        }
        if(m.baby()) setBaby(true);
        setAge(m.age());
        if(m.persistent()) setPersistenceRequired();
        den=bed;home=bed;ownDen=m.ownDen();
        if(m.asleep()&&denGoal!=null) denGoal.armDenned();
    }

    // ---------------------------------------------------------------- disturbance (BD-2, BEAR-DENS 5.5)

    /** Asked every {@link DenDisturbance#CHECK_EVERY} ticks while asleep in a den. */
    private void watchTheDen(ServerLevel level) {
        var who=level.getNearestPlayer(getX(),getY(),getZ(),DenDisturbance.WATCH,e->!e.isSpectator()&&!(e instanceof Player p&&p.isCreative()));
        boolean close=who!=null&&DenDisturbance.near(who.distanceToSqr(this),who.isCrouching(),getSensing().hasLineOfSight(who));
        boolean lit=level.getBrightness(LightLayer.BLOCK,blockPosition())>DenDisturbance.DARK;
        if(disturbance.check(close,lit)==DenDisturbance.Wake.NONE) return;
        disturb(who instanceof Player p&&close?p:null);
    }
    /** It is woken by a player or a light: a sow with cubs wakes angry (jaw-pop, the charge), a lone bear groggy. */
    private void disturb(Player who) {
        disturbedWake=true;disturbance.reset();calm=0;
        sowWake=!cubs().isEmpty()||withCub();
        if(retreat>0) return;
        if(sowWake) {
            denCharge=DEN_CHARGE_TICKS;
            if(who!=null) warning=16;
            angry=ANGRY_FOR;
            if(who!=null) setTarget(who);
            playSound(AtmosphereContent.voice("bear","jawpop"),.7F,.92F+random.nextFloat()*.14F);
        } else {
            addEffect(new MobEffectInstance(MobEffects.SLOWNESS,200,0));
            groggy=GROGGY_TICKS;
        }
    }

    /** Whether it is out foraging: set when the belly falls under {@link #HUNGRY}, cleared when it passes {@link #FULL}. */
    private boolean hungry() {return foraging&&!asleep();}
    /** R304, R310: "gorges when the salmon are running". On a run reach a bear fishes past hunger -- that is what an
     *  opportunity is -- but not past a full belly, so even a gorging bear lies up between bouts. */
    private boolean gorging() {return !asleep()&&belly<.8F&&running();}
    /** Whether the salmon are running in the river this bear is standing by: R304's one link to R310. */
    public boolean running() {
        return runWatch.noticed(level().getGameTime(),SalmonRun.onRunReach(level(),blockPosition()),this::runInSight);
    }
    private final org.realisticworldgen.fabric.mob.RunWatch runWatch=new org.realisticworldgen.fabric.mob.RunWatch();
    /** A running salmon within sight: a bear on the bank above the water it fishes still knows the run is on. This is an
     *  entity box query, so it is only asked through {@link #runWatch}, at most once per its interval, never every call. */
    private boolean runInSight() {
        if(level().isClientSide()) return false;
        for(var salmon:level().getEntitiesOfClass(net.minecraft.world.entity.animal.fish.Salmon.class,
                getBoundingBox().inflate(org.realisticworldgen.fabric.mob.RunWatch.LOOK)))
            if(SalmonRun.running(salmon)) return true;
        return false;
    }

    /** A mouthful: into the belly, and a share of it onto the year's fat at the season's rate. */
    private void ate(float amount) {
        belly=Math.min(1,belly+amount);
        condition=Math.clamp(condition+amount*CONDITION_SHARE*worth(),0,1);
        entityData.set(CONDITION,(byte)Math.round(condition*100));
        if(belly>=FULL) foraging=false;
    }
    private void tookFish(AbstractFish fish) {
        if(!(level() instanceof ServerLevel server)) return;
        // R397. WHAT IS LEFT OF IT IS LEFT ON THE BANK: a bear at a run takes the best of a fish and drops the rest, and
        // the rest is the fish's own drop, lying where it was killed -- dropped meat, which is what every scavenger in
        // this mod goes to (ScavengeGoal), so a fox at a falls eats after the bear the way it does in life.
        fish.hurtServer(server,damageSources().mobAttack(this),20);
        ate(BELLY_FISH*(running()?1.35F:1));
        playSound(SoundEvents.GENERIC_EAT.value(),.5F,.7F+random.nextFloat()*.1F);
    }
    /** R397. It has turned a redd over and eaten the eggs out of it. */
    private void tookRoe(BlockPos nest) {
        ate(BELLY_ROE);
        playSound(SoundEvents.GENERIC_EAT.value(),.4F,.65F+random.nextFloat()*.1F);
    }
    private void ateBerries(int age) {
        ate(BELLY_BERRY*age);
        if(isTame()) berryRest=BERRY_REST;
        berryFaceTicks=berryPawsTicks=HONEY_TICKS;
        syncResidue();
    }
    // A tame bear has no wild hunger clock. Ripe fruit is a treat within a short walk of its owner.
    private boolean companionBerries() {
        return berryRest==0&&isTame()&&isAlive()&&!isNoAi()&&freeToFollow()&&!mayBeLeashed()
                &&!isInSittingPose()&&!asleep()&&!needsLanding&&!isInLove()&&!isTreeClimbing()
                &&!isInWater()&&!isInLava()&&!isInPowderSnow&&!isOnFire()&&hurtTime==0&&getTarget()==null
                &&waitingForGround==0&&!hasCombMeal()&&!isEatingSalmon()&&playKeeper==null
                &&getOwner() instanceof Player owner&&distanceToSqr(owner)<100
                &&!owner.isSleeping()&&!(owner.isShiftKeyDown()&&owner.isHolding(Items.BOWL));
    }
    // A full hive is a treat even after a meal. Keep an owned bear near its player and let
    // sitting, breeding and combat interrupt. A change of ownership cancels the old goal.
    private void registerTreeGoals(boolean companion) {
        var climb=new BearClimbing(this);
        goalSelector.addGoal(3,new RaidNestGoal(this,this,1.0,
                ()->isTame()==companion&&grown()&&honeyRest==0&&waitingForGround==0&&climb.canSeekHoney(),
                this::ateComb).climbing(climb));
        goalSelector.addGoal(companion?5:9,new RubTreeGoal(this,this,this,.85,
                ()->(companion?distanceToSqr(getOwner())<16:belly>.3F)&&random.nextInt(8)==0,2400)
                .whileSafe(()->isTame()==companion&&grown()&&climb.canSeekHoney()).onRake(this::scratch));
    }

    private void ateComb(ItemStack comb) {
        honeyRest=HONEY_REST;
        ate(BELLY_COMB*comb.getCount());
        takeComb();
    }
    /** A patch grazed: a cub crops beside its mother for the practice and is fed by her, so only a grown bear eats. */
    private void grazed(int worth) {if(grown()) ate(BELLY_GRAZE*worth);}

    // ---------------------------------------------------------------- the rest of the day

    /** Whether it would lie up now. A bear beds in the heat of the day and for part of the night, and seldom otherwise;
     *  a cub lies down when its mother does. */
    private boolean drowsy() {
        if(asleep()) return false;
        if(isBaby()) {var mum=motherOf();return mum!=null&&mum.resting()&&mum.distanceToSqr(this)<14*14;}
        // Not on a belly it would have to get up and fill: it lies up after a meal, so hunger does not wake it at once.
        if(foraging||belly<.6F) return false;
        return random.nextInt(bedtime()?6:45)==0;
    }
    /** Midday and the dark hours: the two times a brown bear lies up. */
    private boolean bedtime() {
        float within=Year.withinDay(level().getDefaultClockTime());
        return within>.14F&&within<.38F||within>.58F&&within<.94F;
    }
    /** How long a spell lasts: longer at night than at noon, and short at any other time. */
    private int spell() {
        if(isBaby()) return 1500+random.nextInt(1000);
        float within=Year.withinDay(level().getDefaultClockTime());
        if(within>.58F&&within<.94F) return 900+random.nextInt(900);
        if(within>.14F&&within<.38F) return 600+random.nextInt(600);
        return 300+random.nextInt(300);
    }
    /** What gets a resting bear up: a fight, a player close, or -- for a grown one -- hunger. A cub gets up with her. */
    private boolean disturbed() {
        if(angry>0||getTarget()!=null) return true;
        if(near<6*6) return true;
        if(isBaby()) {var mum=motherOf();return mum==null||!mum.resting();}
        return belly<.2F;
    }
    /** Whether it is free to walk off: a sow is not while a cub of hers is straggling. */
    private boolean free() {
        if(isBaby()) return motherOf()==null;
        for(var cub:cubs()) if(cub.distanceToSqr(this)>12*12) return false;
        return true;
    }
    /** What a bear stands up to scent: a player, a wolf, a polar bear, another grown bear. */
    private static boolean worthScenting(LivingEntity e) {
        if(e instanceof Player player) return !player.isSpectator()&&!player.isCreative();
        if(e instanceof BrownBear bear) return !bear.isBaby();
        return e instanceof net.minecraft.world.entity.animal.wolf.Wolf
                ||e instanceof net.minecraft.world.entity.animal.polarbear.PolarBear;
    }
    /** It has placed what it scented: a player it has scented is no longer a surprise to it. */
    private void placed(LivingEntity what) {
        if(what instanceof Player) seen=SEEN_FOR;
    }

    // ---------------------------------------------------------------- the family

    /** Makes this bear the mother of that cub. */
    public void adopt(BrownBear cub) {
        cub.mother=getUUID();cub.motherSeen=this;cub.condition=condition;cub.home=home;
        cubsSeen.add(cub);
    }
    /** A cub's mother, if she is alive and near; looked up by UUID at most once a second. */
    private BrownBear motherOf() {
        if(!isBaby()||mother==null) return null;
        if(motherSeen!=null&&motherSeen.isAlive()&&!motherSeen.isRemoved()) return motherSeen;
        // A countdown, not tickCount % 20: this is asked from goals, which run on every other tick only.
        if(--motherLook>0||!(level() instanceof ServerLevel server)) return null;
        motherLook=20;
        motherSeen=server.getEntity(mother) instanceof BrownBear sow&&sow.getType()==getType()?sow:null;
        return motherSeen;
    }
    private boolean wildCub() {return isBaby()&&!isTame()&&isAlive()&&!isRemoved();}

    /** Both cubs must still be free to wrestle. A bawl ends the bout even on the shove tick. */
    private boolean readyToPlay() {
        if(!wildCub()||hurtTime>0||retreating()||getTarget()!=null||asleep()||isLeashed()||isPassenger()
                ||isVehicle()||isOnFire()||isInWater()||isInLava()||isInPowderSnow||isTreeClimbing()
                ||hasCombMeal()||onShoulder()||needsLanding)return false;
        var activity=doing();
        return activity==MobBehaviour.Doing.IDLE||activity==MobBehaviour.Doing.PLAY;
    }

    /** Recheck cached cubs immediately when a player tames one or it grows up between searches. */
    private List<BrownBear> cubs() {
        if(isBaby()) return List.of();
        if(--familyLook<=0) {
            familyLook=20;
            cubsSeen.clear();
            for(var other:level().getEntitiesOfClass(BrownBear.class,getBoundingBox().inflate(32),
                    b->b.wildCub()&&b.getType()==getType()&&getUUID().equals(b.mother))) cubsSeen.add(other);
        } else cubsSeen.removeIf(cub->!cub.wildCub()||!getUUID().equals(cub.mother));
        return cubsSeen;
    }
    /** A cub plays when its mother is lying up or feeding, and when it is fed and awake. */
    private boolean playful() {
        if(!isBaby()) return false;
        var mum=motherOf();
        if(mum==null) return true;
        var doing=mum.doing();
        return doing==MobBehaviour.Doing.REST||doing==MobBehaviour.Doing.GRAZE||doing==MobBehaviour.Doing.BROWSE
                ||doing==MobBehaviour.Doing.FISH||doing==MobBehaviour.Doing.IDLE&&random.nextInt(4)==0;
    }
    private static boolean calmForLesson(BrownBear b) {
        return b.isAlive()&&!b.isTame()&&!b.isNoAi()&&b.onGround()&&!b.isTreeClimbing()
                &&b.hasPose(Pose.STANDING)&&!b.isSleeping()
                &&!b.isOrderedToSit()&&!b.isInSittingPose()&&!b.isPassenger()&&!b.isVehicle()&&!b.mayBeLeashed()
                &&!b.isInWater()&&!b.isInLava()&&!b.isInPowderSnow&&!b.isOnFire()&&!b.asleep()
                &&b.hurtTime==0&&!b.angry()&&!b.retreating()&&b.getTarget()==null;
    }
    private boolean canWatchMother(BrownBear mum) {
        if(!mum.grown()||mum.level()!=level()||mum.getType()!=getType()||!mum.getUUID().equals(mother)
                ||!wildCub()||hasCombMeal()||needsLanding||onShoulder()||!calmForLesson(mum)||!calmForLesson(this))return false;
        double distance=distanceToSqr(mum);
        if(distance<4||distance>36||Math.abs(getY()-mum.getY())>1)return false;
        // Both the short sight line and the cub's reach must stay in loaded chunks.
        for(int x=Math.min(getBlockX()-2,mum.getBlockX())>>4;x<=Math.max(getBlockX()+2,mum.getBlockX())>>4;x++)
            for(int z=Math.min(getBlockZ()-2,mum.getBlockZ())>>4;z<=Math.max(getBlockZ()+2,mum.getBlockZ())>>4;z++)
                if(level().getChunkSource().getChunkNow(x,z)==null)return false;
        return hasLineOfSight(mum);
    }

    /** Copy a feeding sow at a low spray of berries. Only the muzzle touches the fruit. */
    final class CubBerryGoal extends Goal {
        static final int TURN=10,CONTACT=20,DURATION=30;
        private BlockPos bush;
        private BrownBear sow;
        private int time,next;
        CubBerryGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}

        private boolean learning() {
            var mum=motherSeen;
            return mum!=null&&mum.doing()==MobBehaviour.Doing.BROWSE&&mum.phase()>0&&!mum.hasCombMeal()
                    &&mum.getNavigation().isDone()&&mum.getDeltaMovement().horizontalDistanceSqr()<.0025
                    &&getDeltaMovement().horizontalDistanceSqr()<.0025
                    &&canWatchMother(mum);
        }
        private boolean reachable(BlockPos at) {
            double dx=at.getX()+.5-getX(),dz=at.getZ()+.5-getZ(),d=dx*dx+dz*dz;
            var floor=blockPosition().below();
            // The lowered cub muzzle projects about .83 blocks. Keep the four feet planted.
            return d>=.36&&d<=1.21&&Math.abs(getY()-at.getY())<.05&&level().hasChunkAt(at)
                    &&StripBerriesGoal.ripe(level().getBlockState(at))
                    &&level().getBlockState(floor).isFaceSturdy(level(),floor,Direction.UP)
                    &&level().noBlockCollision(BrownBear.this,getBoundingBox().inflate(.55,0,.55));
        }
        @Override public boolean canUse() {
            if(!isBaby()||tickCount<next||motherSeen==null||doing()!=MobBehaviour.Doing.IDLE
                    ||hasBerryFace()||motherSeen.phase()>.4F||!learning())return false;
            next=tickCount+10;
            for(var side:Direction.Plane.HORIZONTAL) {
                var at=blockPosition().relative(side);
                if(reachable(at)) {bush=at;sow=motherSeen;return true;}
            }
            return false;
        }
        @Override public void start() {
            time=0;
            next=tickCount+StripBerriesGoal.LOOK_EVERY;
            getNavigation().stop();
            setDoingPhase(0);
            setDoing(MobBehaviour.Doing.BROWSE);
        }
        @Override public boolean canContinueToUse() {
            return bush!=null&&time<DURATION&&doing()==MobBehaviour.Doing.BROWSE
                    &&motherSeen==sow&&learning()&&reachable(bush);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            double x=bush.getX()+.5,z=bush.getZ()+.5;
            float aim=(float)Math.toDegrees(Math.atan2(z-getZ(),x-getX()))-90;
            float yaw=Mth.approachDegrees(getYRot(),aim,18);
            setYRot(yaw);
            yBodyRot=yHeadRot=yaw;
            getLookControl().setLookAt(x,getEyeY(),z,18,15);
            // For the cub, phase tracks the dip of the nose, including the return to idle.
            time++;
            setDoingPhase(Math.max(0,Math.min(time-TURN,DURATION-time))/(float)(CONTACT-TURN));
            if(time==CONTACT) {
                if(Math.abs(Mth.wrapDegrees(aim-yaw))>8) {stop();return;}
                berryFaceTicks=HONEY_TICKS;
                syncResidue();
            }
        }
        @Override public void stop() {
            if(bush==null)return;
            bush=null;sow=null;
            if(doing()==MobBehaviour.Doing.BROWSE) {
                setDoing(MobBehaviour.Doing.IDLE);
                setDoingPhase(0);
            }
        }
    }

    /** Watch from the ground once the sow has brought the comb down. No approach or second harvest. */
    final class CubHoneyGoal extends Goal {
        // The client lowers the forepaws by .09 each tick, needing twelve ticks after the sniff.
        private static final int SNIFF_TICKS=26,SETTLE_TICKS=12;
        private BrownBear sow;
        private int time,next;

        CubHoneyGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}

        private boolean watching(BrownBear mum) {
            return mum!=null&&mum.isEatingComb()&&mum.doing()==MobBehaviour.Doing.STUNG&&mum.hasHoneyPaws()
                    &&canWatchMother(mum)&&level().noBlockCollision(BrownBear.this,
                    getBoundingBox().inflate(.48,0,.48).expandTowards(0,.72,0));
        }
        @Override public boolean canUse() {
            if(!isBaby()||tickCount<next||motherSeen==null||doing()!=MobBehaviour.Doing.IDLE)return false;
            var mum=motherSeen; // FollowMotherGoal already resolves this link.
            if(!watching(mum)||mum.combProgress(0)>.5F)return false;
            sow=mum;
            return true;
        }
        @Override public void start() {
            time=0;
            next=tickCount+RaidNestGoal.FEED_TICKS;
            getNavigation().stop();
            setDoingPhase(0);
            setDoing(MobBehaviour.Doing.SNIFF);
        }
        @Override public boolean canContinueToUse() {
            return time<SNIFF_TICKS+SETTLE_TICKS&&doing()==MobBehaviour.Doing.SNIFF&&watching(sow);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            float aim=(float)Math.toDegrees(Math.atan2(sow.getZ()-getZ(),sow.getX()-getX()))-90;
            float yaw=Mth.approachDegrees(getYRot(),aim,18);
            setYRot(yaw);
            yBodyRot=yHeadRot=yaw;
            getLookControl().setLookAt(sow,18,16);
            if(++time==SNIFF_TICKS)setDoingPhase(1);
        }
        @Override public void stop() {
            if(sow==null)return;
            sow=null;
            if(doing()==MobBehaviour.Doing.SNIFF) {
                setDoing(MobBehaviour.Doing.IDLE);
                setDoingPhase(0);
            }
        }
    }
    /** A cub crops the ground while its mother feeds, which is how a cub learns what to eat. */
    private boolean motherFeeding() {
        var mum=motherOf();
        if(mum==null||mum.distanceToSqr(this)>10*10) return false;
        var doing=mum.doing();
        return doing==MobBehaviour.Doing.GRAZE||doing==MobBehaviour.Doing.BROWSE||doing==MobBehaviour.Doing.FISH
                ||doing==MobBehaviour.Doing.SCAVENGE;
    }
    @Override protected void ageBoundaryReached() {
        super.ageBoundaryReached();
        if(!level().isClientSide()) {
            if(!isBaby()) endStickPlay();
            if(isBaby()&&isVehicle()) ejectPassengers();
            if(!isBaby()&&onShoulder()) leaveShoulder();
        }
        if(!isBaby()) {mother=null;motherSeen=null;}
    }

    /** What the behaviour harness hears it doing when its synced work says nothing: which walking goal has it. */
    @Override public String activity() {
        if(level().isClientSide()||doing()!=MobBehaviour.Doing.IDLE) return null;
        for(WrappedGoal goal:goalSelector.getAvailableGoals()) {
            if(!goal.isRunning()) continue;
            var inner=goal.getGoal();
            if(inner instanceof RoamGoal) return "roam";
            if(inner instanceof FollowMotherGoal) return "follow";
            if(inner instanceof AvoidEntityGoal<?>) return "avoid";
            if(inner instanceof MeleeAttackGoal) return "fight";
            if(inner instanceof GrazeGoal) return "graze (walking)";
            if(inner instanceof RubTreeGoal) return "rub (walking to the tree)";
            if(inner instanceof RestGoal) return "rest (walking to the bed)";
            if(inner instanceof PlayFightGoal) return "play (closing)";
            if(inner instanceof DenGoal) return "den (walking)";
            if(inner instanceof FishTheShallowsGoal||inner instanceof StripBerriesGoal||inner instanceof RaidNestGoal
                    ||inner instanceof org.realisticworldgen.fabric.mob.ScavengeGoal) return "walk to food";
            if(inner instanceof WaterAvoidingRandomStrollGoal) return "wander";
        }
        return null;
    }

    // ---------------------------------------------------------------- the three dangers

    @Override protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if(isTame()) return;
        if(warning>0) warning--;
        if(afterHit>0) afterHit--;
        if(retreat>0&&--retreat==0) frightenedBy=null;
        if(angry>0&&--angry==0) setTarget(null);
        boolean under=asleep();
        if(groggy>0) groggy--;
        if(denCharge>0) denCharge--;
        if(nearDen>0) {nearDen=nearDenLeft(nearDen);if(nearDen==0) clearHome();}
        if(under&&grown()&&(tickCount+getId())%DenDisturbance.CHECK_EVERY==0) watchTheDen(level);
        if((tickCount+getId())%DenGoal.THINK_EVERY==0) {
            yearOfTheFamily(level,under);
            if(outOfSeasonAt(season())) disturbedWake=false;
            if(under) {
                var air=FaunaClimate.at(level,blockPosition());
                warmDays=advanceWarmDays(warmDays,air.tWeek(),air.annualMean());
                noDenHere=air.noWinter();
            } else {warmDays=0F;noDenHere=false;}
        }
        entityData.set(WAKE,(byte)(denCharge>0?denCharge:-groggy));
        condition=Math.clamp(condition-(under?BURN_ASLEEP:BURN_AWAKE),0,1);
        if(!under) {
            float at=season();
            float appetite=1+(AUTUMN_APPETITE-1)*Year.autumn(at)+(SPRING_APPETITE-1)*Year.spring(at);
            belly=Math.max(0,belly-EMPTIES*appetite*(resting()?.6F:1));
            if(belly<HUNGRY) foraging=true;
        }
        if(tickCount%20==0) entityData.set(CONDITION,(byte)Math.round(condition*100));
        // Reared: standing on the hind legs, which a bear does to threaten, to reach a nest and to scent the air.
        var doing=doing();
        boolean threat=angry>0&&getTarget()!=null&&distanceToSqr(getTarget())<SURPRISE*SURPRISE;
        // R399. Rearing to threaten is the one time an adult growls unprovoked by a blow; short and low, once per rise.
        if(threat&&!reared()&&grown()) playSound(AtmosphereContent.voice("bear","roar"),.7F,.9F+random.nextFloat()*.12F);
        entityData.set(REARED,threat||doing==MobBehaviour.Doing.RAID&&phase()>.5F||grown()&&doing==MobBehaviour.Doing.SNIFF);
        // R398. THE SWIPE, on the tick the paw goes through the water.
        boolean swiping=doing==MobBehaviour.Doing.SWIPE;
        if(swiping&&!swiped) playSound(AtmosphereContent.voice("bear","swipe"),.6F,.92F+random.nextFloat()*.16F);
        swiped=swiping;
        if(home==null) home=blockPosition();
        if(under) return;
        // Follow the threatened player through the warning, including short stops between AI looks.
        Player close=getTarget() instanceof Player target&&target.isAlive()&&!target.isSpectator()&&!target.isCreative()
                &&distanceToSqr(target)<400?target:level.getNearestPlayer(this,CUB_GUARD+6);
        if(close==null||close.isSpectator()||close.isCreative()) {
            encounter.reset();seen=0;near=Integer.MAX_VALUE;calm++;return;
        }
        near=(int)Math.min(Integer.MAX_VALUE,close.distanceToSqr(this));
        double calmFrom=sowWake?CUB_GUARD:12;
        calm=near>calmFrom*calmFrom?calm+1:0;
        boolean visible=getSensing().hasLineOfSight(close);
        var response=encounter.observe(close.getUUID(),blackBear(),visible,close.isSprinting(),
                close.isShiftKeyDown(),close.getX(),close.getY(),close.getZ(),getX(),getZ());
        if(response==BearEncounter.Response.RETREAT) {flee(close);return;}
        if(retreat>0) return;
        if(response==BearEncounter.Response.SETTLE&&afterHit==0) {
            if(getTarget()==close) backDown();
            return;
        }
        if(tickCount%4!=0) return;
        if(visible) seen++; else seen=Math.max(0,seen-1);
        if(provoked(close)!=null) confront(close,false);
    }

    /** WHY this bear would go for this player, or null. The three rules of R304, in the order a bear applies them. */
    public Provocation provoked(Player player) {
        if(isTame()) return null;
        double d=player.distanceToSqr(this);
        if(isBaby()) return null;
        if(d<CUB_GUARD*CUB_GUARD&&withCub()) return Provocation.CUB;
        if(d<KILL_GUARD*KILL_GUARD&&feeding()) return Provocation.KILL;
        if(d<SURPRISE*SURPRISE&&seen<SEEN_FOR/4) return Provocation.SURPRISE;
        return null;
    }
    public enum Provocation {SURPRISE,CUB,KILL}
    /** A sow also protects stray wild cubs nearby. A player's companion is outside that group. */
    public boolean withCub() {
        for(var cub:cubs()) if(cub.distanceToSqr(this)<CUB_GUARD*CUB_GUARD) return true;
        for(var other:level().getEntitiesOfClass(BrownBear.class,getBoundingBox().inflate(9)))
            if(other!=this&&other.getType()==getType()&&other.wildCub()) return true;
        return false;
    }
    /** Standing over food: at its fishing station in a run, working a nest, eating meat, or standing over meat or fish
     *  lying on the ground. Grazing and berries are not food a bear defends. Asked only with a player close. */
    public boolean feeding() {
        var doing=doing();
        if(doing==MobBehaviour.Doing.RAID||doing==MobBehaviour.Doing.STUNG||doing==MobBehaviour.Doing.SWIPE
                ||doing==MobBehaviour.Doing.SCAVENGE) return true;
        if(doing==MobBehaviour.Doing.FISH&&running()) return true;
        return !level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,getBoundingBox().inflate(1.5),
                item->org.realisticworldgen.fabric.mob.Meat.is(item.getItem())&&!BearTreatGoal.offered(item)).isEmpty();
    }
    private boolean guarding() {return withCub()||feeding();}
    /** Whether it is angry at anything, for a renderer and for a test. */
    public boolean angry() {return angry>0;}

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        boolean hurt=super.hurtServer(level,source,amount);
        if(isTame()) return hurt;
        // Ignore stings without cancelling a confrontation with somebody else.
        if(hurt&&source.getEntity() instanceof Bee&&getTarget() instanceof Bee) {
            angry=0;setTarget(null);
        } else if(hurt&&source.getEntity() instanceof Player player) {
            // A cub that is hurt squalls and its mother comes: the cub itself runs to her.
            var mum=isBaby()?motherOf():this;
            if(blackBear()&&isBaby()) flee(player);
            if(mum!=null) mum.confront(player,true);
        }
        return hurt;
    }
    @Override protected float getDamageAfterMagicAbsorb(DamageSource source,float amount) {
        if(source.getEntity() instanceof Bee) return amount*.2F;
        return super.getDamageAfterMagicAbsorb(source,amount);
    }

    // ---------------------------------------------------------------- the client's easing

    @Override public void aiStep() {
        // Age only marks that existed before this step. A raid or berry harvest during AI
        // starts with the same full lifetime as food handed to the bear between steps.
        if(!level().isClientSide()&&entityData.get(RESIDUE)!=0) {
            if(stickyTicks>0) stickyTicks--;
            if(honeyPawsTicks>0) honeyPawsTicks--;
            if(berryFaceTicks>0) berryFaceTicks--;
            if(berryPawsTicks>0) berryPawsTicks--;
        }
        super.aiStep();
        if(!level().isClientSide()) {
            if(honeyRest>0) honeyRest--;
            if(berryRest>0) berryRest--;
            if(entityData.get(RESIDUE)!=0) {
                if(isInWater()) {
                    if(isTame()&&(stickyTicks|honeyPawsTicks|berryFaceTicks|berryPawsTicks)!=0)
                        rinseDeadline=tickCount+200;
                    stickyTicks=honeyPawsTicks=berryFaceTicks=berryPawsTicks=0;
                }
                syncResidue();
            }
            if(waitingForGround>0||hasCombMeal()) updateComb();
            if(entityData.get(SALMON_START)>=0) updateSalmon();
            if(playKeeper!=null) tickStickPlay();
            if(rinseDeadline!=0) updateShoreShake();
            if(onShoulder()) carryTick();
            return;
        }
        workO=work;rearedO=reared;fatO=fat;swipeO=swipe;sleepO=sleep;restO=rest;
        var doing=doing();float p=phase();
        work=approach(work,doing==MobBehaviour.Doing.IDLE?0:1,.10F);
        reared=approach(reared,reared()?1:0,.09F);
        fat=approach(fat,condition(),.01F);
        denStepO=denStep;
        denStep=approach(denStep,doing==MobBehaviour.Doing.DEN?1:0,.12F);
        if(tickCount<=1&&asleep()) sleepO=sleep=1;
        float rate=isTame()?.06F:wakeTicks()>0?.13F:wakeTicks()<0?.04F:.02F;
        sleep=approach(sleep,asleep()?1:0,rate);
        // Lying down takes a second and a half and getting up a second: a heavy animal settles and heaves itself up.
        rest=approach(rest,resting()?1:0,resting()?.035F:.05F);
        // The swipe is NOT eased: it is the fast thing, and smoothing it is what would kill it.
        swipe=doing==MobBehaviour.Doing.SWIPE?p:Math.max(0,swipe-.12F);
    }
    private static float approach(float value,float target,float rate) {
        return Math.clamp(value+Math.clamp(target-value,-rate,rate),Math.min(value,target),Math.max(value,target));
    }

    // ---------------------------------------------------------------- companions

    /** A bottle can start courtship for a companion but never tames a wild bear. */
    private static float portion(ItemStack stack) {
        if(stack.is(Items.SALMON)||stack.is(Items.COOKED_SALMON)) return BELLY_FISH;
        if(stack.is(Items.HONEYCOMB)) return BELLY_COMB;
        if(stack.is(Items.SWEET_BERRIES)||stack.is(Items.GLOW_BERRIES)) return BELLY_BERRY;
        return 0;
    }

    public boolean honeyed() {return (entityData.get(RESIDUE)&HONEY_FACE)!=0;}
    public boolean hasHoneyPaws() {return (entityData.get(RESIDUE)&HONEY_PAWS)!=0;}
    public boolean hasBerryFace() {return (entityData.get(RESIDUE)&BERRY_FACE)!=0;}
    public boolean hasBerryPaws() {return (entityData.get(RESIDUE)&BERRY_PAWS)!=0;}
    private void syncResidue() {
        entityData.set(RESIDUE,(byte)((stickyTicks>0?HONEY_FACE:0)|(honeyPawsTicks>0?HONEY_PAWS:0)
                |(berryFaceTicks>0?BERRY_FACE:0)|(berryPawsTicks>0?BERRY_PAWS:0)));
    }
    private boolean settledCompanion() {
        return isTame()&&isAlive()&&onGround()&&!isInWater()&&!isInLava()&&!isOnFire()&&!isLeashed()
                &&hurtTime==0&&!isTreeClimbing()&&!isEatingComb()&&!isInLove()&&!asleep()&&!needsLanding
                &&freeToFollow()&&distanceToSqr(getOwner())<25&&getTarget()==null
                &&getNavigation().isDone()&&getDeltaMovement().horizontalDistanceSqr()<.04*.04;
    }

    // A full rinse can lead to one shake on the bank. No goal or navigation lock, and no wet state in saves.
    public float shoreShake(float partialTick) {
        long start=entityData.get(SHAKE_START);
        if(start<0) return 0;
        float age=level().getGameTime()-start+partialTick;
        return age>=0&&age<SHAKE_TICKS?age/SHAKE_TICKS:0;
    }
    private void endShoreShake() {
        if(rinseDeadline==0) return;
        rinseDeadline=0;
        entityData.set(SHAKE_START,-1L);
    }
    private void updateShoreShake() {
        long start=entityData.get(SHAKE_START);
        if(!isTame()||!isAlive()||isNoAi()||!freeToFollow()||mayBeLeashed()||isInSittingPose()
                ||hurtTime>0||getTarget()!=null||isOnFire()||isInLava()||isInPowderSnow||isInLove()
                ||isTreeClimbing()||hasCombMeal()||waitingForGround>0||isEatingSalmon()
                ||doing()!=MobBehaviour.Doing.IDLE||entityData.get(RESIDUE)!=0) {
            endShoreShake();
            return;
        }
        if(start>=0) {
            if(level().getGameTime()-start>=SHAKE_TICKS||!settledCompanion()) endShoreShake();
        } else if(tickCount>=rinseDeadline) rinseDeadline=0;
        else if(settledCompanion()) entityData.set(SHAKE_START,level().getGameTime());
    }

    /** When the keeper reserves the honey, watch one returning bee from the ground.
     *  Follow the bee's flight, never read its hive coordinates or send the bear after it. */
    final class BeeWatchGoal extends Goal {
        private static final int RANGE=6, WATCH=48, LOWER=12;
        private WeakReference<Player> keeper;
        private InteractionHand hand;
        private Bee bee;
        private int requestedUntil=-1,next,time;

        BeeWatchGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean requiresUpdateEveryTick() {return true;}

        void request(Player player,InteractionHand bottle) {
            if(tickCount<next||isNoAi()||doing()!=MobBehaviour.Doing.IDLE||!settledCompanion())return;
            keeper=new WeakReference<>(player);
            hand=bottle;
            requestedUntil=tickCount+5; // Allow the next selector pass, never queue a later search.
            next=tickCount+100;
        }
        private boolean ready() {
            var owner=keeper==null?null:keeper.get();
            if(owner==null||owner!=getOwner()||owner.isRemoved()||owner.isPassenger()||owner.isSleeping()
                    ||!owner.getItemInHand(hand).is(Items.GLASS_BOTTLE)||!grown()||isNoAi()||mayBeLeashed()
                    ||isInPowderSnow||isInSittingPose()||waitingForGround>0||isEatingSalmon()||!settledCompanion())return false;
            int x=getBlockX(),z=getBlockZ();
            return level().hasChunksAt(x-RANGE,z-RANGE,x+RANGE,z+RANGE)&&hasLineOfSight(owner)
                    &&level().getBlockState(blockPosition().below()).isFaceSturdy(level(),blockPosition().below(),Direction.UP)
                    &&level().noBlockCollision(BrownBear.this,getBoundingBox().inflate(.75,0,.75).expandTowards(0,1.55,0));
        }
        private boolean returning(Bee b) {
            return b.isAlive()&&b.level()==level()&&b.hasNectar()&&b.hasHive()&&!b.hasStung()&&!b.isAngry()
                    &&b.getTarget()==null&&!b.isInvisible()&&!b.isNoAi()&&!b.mayBeLeashed()&&!b.isPassenger()
                    &&!b.isVehicle()&&!b.onGround()&&!b.isInWater()&&!b.isOnFire()
                    &&distanceToSqr(b)<=RANGE*RANGE&&hasLineOfSight(b);
        }
        @Override public boolean canUse() {
            if(tickCount>requestedUntil)return false;
            requestedUntil=-1;
            if(doing()!=MobBehaviour.Doing.IDLE||!ready())return false;
            bee=null;
            for(var candidate:level().getEntitiesOfClass(Bee.class,getBoundingBox().inflate(RANGE))) {
                if((bee==null||distanceToSqr(candidate)<distanceToSqr(bee))&&returning(candidate))bee=candidate;
            }
            return bee!=null;
        }
        @Override public void start() {
            time=0;
            endShoreShake();
            setDoingPhase(0);
            setDoing(MobBehaviour.Doing.SNIFF);
        }
        @Override public boolean canContinueToUse() {
            return bee!=null&&time<WATCH+LOWER&&doing()==MobBehaviour.Doing.SNIFF&&ready()&&returning(bee);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            float aim=(float)Math.toDegrees(Math.atan2(bee.getZ()-getZ(),bee.getX()-getX()))-90;
            float yaw=Mth.approachDegrees(getYRot(),aim,12);
            setYRot(yaw);
            yBodyRot=yHeadRot=yaw;
            getLookControl().setLookAt(bee,18,15);
            if(++time==WATCH)setDoingPhase(1); // Lower the paws before switching out of the sniff pose.
        }
        @Override public void stop() {
            requestedUntil=-1;
            keeper=null;
            bee=null;
            if(doing()==MobBehaviour.Doing.SNIFF) {
                setDoing(MobBehaviour.Doing.IDLE);
                setDoingPhase(0);
            }
        }
    }

    /** Show a berry-stained bear an empty bowl. It scents a full bush and leaves the fruit for its owner. */
    final class BerryScentGoal extends Goal {
        private static final int RANGE=4,TURN=10,DURATION=44,COOLDOWN=100;
        private BlockPos bush;
        private Player keeper;
        private boolean shown;
        private int time,nextLook;

        BerryScentGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}

        private boolean offering(Player player) {
            return player.isShiftKeyDown()&&player.isHolding(Items.BOWL);
        }
        private boolean ready(Player player) {
            if(!settledCompanion()||getY()-getBlockY()>.1||player.isPassenger()||player.isSleeping())return false;
            // Guard both short sight lines, including diagonal chunk crossings.
            int x=getBlockX(),z=getBlockZ();
            for(int cx=(x-6)>>4;cx<=(x+6)>>4;cx++)for(int cz=(z-6)>>4;cz<=(z+6)>>4;cz++)
                if(level().getChunkSource().getChunkNow(cx,cz)==null)return false;
            var ground=blockPosition().below();
            return level().getBlockState(ground).isFaceSturdy(level(),ground,Direction.UP)&&hasLineOfSight(player);
        }
        private boolean fullBush(BlockPos at) {
            var state=level().getBlockState(at);
            return state.is(Blocks.SWEET_BERRY_BUSH)&&state.getValue(SweetBerryBushBlock.AGE)==3
                    &&level().getWorldBorder().isWithinBounds(at)
                    &&level().clip(new ClipContext(getEyePosition(),Vec3.atCenterOf(at),ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE,BrownBear.this)).getType()==HitResult.Type.MISS;
        }
        @Override public boolean canUse() {
            if(berryFaceTicks<=0&&berryPawsTicks<=0) {shown=false;return false;}
            if(!(getOwner() instanceof Player owner)||!offering(owner)) {shown=false;return false;}
            if(shown||tickCount<nextLook)return false;
            if(!ready(owner)) {nextLook=tickCount+10;return false;}
            // One search per presentation, even on a miss. Never walk to or harvest the bush.
            shown=true;
            nextLook=tickCount+COOLDOWN;
            var from=blockPosition();
            double best=RANGE*RANGE+1;
            bush=null;
            for(var at:BlockPos.betweenClosed(from.offset(-RANGE,0,-RANGE),from.offset(RANGE,0,RANGE))) {
                double d=at.distSqr(from);
                if(d==0||d>=best||!fullBush(at))continue;
                best=d;
                bush=at.immutable();
            }
            if(bush==null)return false;
            keeper=owner;
            return true;
        }
        @Override public void start() {time=0;}
        @Override public boolean canContinueToUse() {
            return bush!=null&&time<DURATION&&(berryFaceTicks>0||berryPawsTicks>0)&&keeper==getOwner()
                    &&offering(keeper)&&ready(keeper)&&bush.getY()==getBlockY()
                    &&!bush.equals(blockPosition())&&bush.distSqr(blockPosition())<=RANGE*RANGE&&fullBush(bush);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            double x=bush.getX()+.5,z=bush.getZ()+.5;
            float aim=(float)Math.toDegrees(Math.atan2(z-getZ(),x-getX()))-90;
            float yaw=Mth.approachDegrees(getYRot(),aim,180F/TURN);
            setYRot(yaw);
            yBodyRot=yHeadRot=yaw;
            // Turn on all fours, dip the nose twice, then hold the direction of the fruit.
            int sniff=++time-TURN;
            if(sniff>=0&&sniff<16) {
                float dip=Mth.sin((sniff%8)*Mth.PI/8);
                double angle=Math.toRadians(yaw);
                double depth=isBaby()?.5:.8;
                getLookControl().setLookAt(getX()-Math.sin(angle),getEyeY()-depth*dip,getZ()+Math.cos(angle),18,40);
                if(sniff==3||sniff==11)playSound(SoundEvents.FOX_SNIFF,.45F,isBaby()?1.1F:.75F);
            } else getLookControl().setLookAt(x,bush.getY()+.65,z,18,30);
        }
        @Override public void stop() {bush=null;keeper=null;}
    }

    private boolean onBank() {
        var feet=blockPosition();
        return level().hasChunkAt(feet)&&level().getBlockState(feet).isAir()
                &&level().getBlockState(feet.below()).isFaceSturdy(level(),feet.below(),Direction.UP);
    }
    private boolean openWater(BlockPos pos) {
        if(!level().hasChunkAt(pos)||Math.abs(getY()-pos.getY()-1)>.15
                ||pos.above().distToCenterSqr(position())>2.5) return false;
        var state=level().getBlockState(pos);
        return state.is(Blocks.WATER)&&state.getFluidState().isSource()&&level().getBlockState(pos.above()).isAir();
    }

    /** Watch the keeper's float from the bank. A passing wild salmon prompts one practice stroke.
     *  No prey claim, navigation, hook update or fishing reward. */
    final class FishAlongsideGoal extends Goal {
        private static final int WATCH=80, LOOK_EVERY=10;
        private Player keeper;
        private FishingHook line;
        private UUID lastCast;
        private BlockPos edge;
        private int next,time,stroke;

        FishAlongsideGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}

        private boolean watching(Player owner,FishingHook hook,BlockPos water) {
            if(owner!=getOwner()||owner.isRemoved()||owner.isSleeping()||owner.isPassenger()
                    ||!owner.isHolding(Items.FISHING_ROD)||owner.fishing!=hook||!hook.isAlive()||hook.level()!=level()
                    ||hook.getPlayerOwner()!=owner||hook.getHookedIn()!=null||hook.onGround()
                    ||distanceToSqr(hook)>16*16||Math.abs(hook.getY()-getY())>.5
                    ||hook.getDeltaMovement().horizontalDistanceSqr()>.04||Math.abs(hook.getDeltaMovement().y)>.3
                    ||!settledCompanion()||isNoAi()||isInPowderSnow||mayBeLeashed()||isInSittingPose()
                    ||waitingForGround>0||hasCombMeal()||isEatingSalmon()||playKeeper!=null
                    ||!onBank()||!openWater(water))return false;
            var surface=BlockPos.containing(hook.getX(),getY()-.5,hook.getZ());
            int x=getBlockX(),z=getBlockZ();
            return level().hasChunksAt(Math.min(x-5,surface.getX()),Math.min(z-5,surface.getZ()),
                    Math.max(x+5,surface.getX()),Math.max(z+5,surface.getZ()))
                    &&level().getBlockState(surface).is(Blocks.WATER)&&level().getBlockState(surface.above()).isAir()
                    &&hasLineOfSight(owner)&&hasLineOfSight(hook);
        }
        @Override public boolean canUse() {
            if(tickCount<next||doing()!=MobBehaviour.Doing.IDLE)return false;
            next=tickCount+LOOK_EVERY;
            if(!(getOwner() instanceof Player owner)||owner.fishing==null)return false;
            var hook=owner.fishing;
            if(hook.getUUID().equals(lastCast))return false;
            double dx=hook.getX()-getX(),dz=hook.getZ()-getZ();
            var side=Math.abs(dx)>Math.abs(dz)?(dx>0?Direction.EAST:Direction.WEST):(dz>0?Direction.SOUTH:Direction.NORTH);
            var water=blockPosition().below().relative(side);
            if(!watching(owner,hook,water))return false;
            edge=water;
            keeper=owner;
            line=hook;
            return true;
        }
        @Override public void start() {
            lastCast=line.getUUID();
            time=stroke=0;
            endShoreShake();
            setDoingPhase(0);
            setDoing(MobBehaviour.Doing.FISH);
        }
        @Override public boolean canContinueToUse() {
            return line!=null&&(stroke==0?time<WATCH&&doing()==MobBehaviour.Doing.FISH
                    :stroke<FishTheShallowsGoal.SWIPE_TICKS&&doing()==MobBehaviour.Doing.SWIPE)
                    &&watching(keeper,line,edge);
        }
        private boolean passingSalmon() {
            for(var fish:level().getEntitiesOfClass(Salmon.class,new AABB(edge))) {
                if(edge.equals(fish.blockPosition())&&!fish.isInvisible()&&!fish.onGround()&&!fish.isOnFire()
                        &&fish.getY()<edge.getY()+level().getFluidState(edge).getHeight(level(),edge)
                        &&fish.getDeltaMovement().horizontalDistanceSqr()>.0001
                        &&FishTheShallowsGoal.takeable(fish)&&hasLineOfSight(fish))return true;
            }
            return false;
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            time++;
            boolean swipe=stroke>0||time%LOOK_EVERY==0&&passingSalmon();
            double x=swipe?edge.getX()+.5:line.getX(),z=swipe?edge.getZ()+.5:line.getZ();
            float aim=(float)Math.toDegrees(Math.atan2(z-getZ(),x-getX()))-90;
            setYRot(Mth.approachDegrees(getYRot(),aim,20));
            yBodyRot=yHeadRot=getYRot();
            getLookControl().setLookAt(x,swipe?edge.getY()+.8:line.getY(),z);
            if(swipe) {
                setDoing(MobBehaviour.Doing.SWIPE);
                setDoingPhase(++stroke/(float)FishTheShallowsGoal.SWIPE_TICKS);
            }
        }
        @Override public void stop() {
            if(line==null)return;
            line=null;keeper=null;edge=null;
            next=tickCount+100;
            if(doing()==MobBehaviour.Doing.FISH||doing()==MobBehaviour.Doing.SWIPE) {
                setDoing(MobBehaviour.Doing.IDLE);
                setDoingPhase(0);
            }
        }
    }

    /** A stationary companion can rinse its paws from the bank. Immersion still washes the whole coat. */
    final class RinsePawsGoal extends Goal {
        static final int TURN=10,CONTACT=TURN+6;
        private BlockPos water;
        private LivingEntity keeper;
        private int time,nextLook;

        RinsePawsGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}

        @Override public boolean canUse() {
            if(tickCount<nextLook||!(hasHoneyPaws()||hasBerryPaws())) return false;
            nextLook=tickCount+20;
            if(!settledCompanion()||!onBank()) return false;
            for(var side:Direction.Plane.HORIZONTAL) {
                var edge=blockPosition().below().relative(side);
                if(openWater(edge)) {water=edge;keeper=getOwner();return true;}
            }
            return false;
        }
        @Override public void start() {time=0;}
        @Override public boolean canContinueToUse() {
            return water!=null&&time<TURN+FishTheShallowsGoal.SWIPE_TICKS&&keeper==getOwner()&&settledCompanion()
                    &&(time>=CONTACT||hasHoneyPaws()||hasBerryPaws())&&onBank()&&openWater(water);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            double x=water.getX()+.5,z=water.getZ()+.5;
            float aim=(float)Math.toDegrees(Math.atan2(z-getZ(),x-getX()))-90;
            float yaw=Mth.approachDegrees(getYRot(),aim,20);
            setYRot(yaw);
            yBodyRot=yHeadRot=yaw;
            getLookControl().setLookAt(x,water.getY()+.9,z);
            // Reuse the bank pose and paw stroke without starting a hunt or reserving a fish.
            int stroke=++time-TURN;
            setDoing(stroke<=0?MobBehaviour.Doing.FISH:MobBehaviour.Doing.SWIPE);
            setDoingPhase(Math.max(0,stroke)/(float)FishTheShallowsGoal.SWIPE_TICKS);
            if(time==CONTACT) {
                honeyPawsTicks=berryPawsTicks=0;
                syncResidue();
                level().playSound(null,water,SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,.35F,1.1F);
            }
        }
        @Override public void stop() {
            if(water==null) return;
            water=null;keeper=null;
            nextLook=tickCount+100;
            setDoing(MobBehaviour.Doing.IDLE);
            setDoingPhase(0);
        }
    }

    @Override public void makeStuckInBlock(BlockState state,Vec3 motion) {
        if(!state.is(Blocks.SWEET_BERRY_BUSH)) {super.makeStuckInBlock(state,motion);return;}
        if(level() instanceof ServerLevel&&!onShoulder()&&StripBerriesGoal.ripe(state)) {
            berryPawsTicks=HONEY_TICKS;
            syncResidue();
        }
    }
    @Override public boolean isInvulnerableTo(ServerLevel level,DamageSource source) {
        return source.is(DamageTypes.SWEET_BERRY_BUSH)||super.isInvulnerableTo(level,source);
    }

    // Do not equip or save a second fish. Keep the short pause interruptible by the same
    // commands as the comb, and leave any real prey held by a newly tamed bear alone.
    private boolean canChewSalmon() {
        return isTame()&&isAlive()&&!isInWater()&&!isInLava()&&!isInPowderSnow&&!isOnFire()
                &&hurtTime==0&&getTarget()==null&&!isTreeClimbing()&&!hasCombMeal()&&waitingForGround==0
                &&!needsLanding&&!mayBeLeashed()&&getMainHandItem().isEmpty()&&doing()==MobBehaviour.Doing.IDLE
                &&!isInSittingPose()&&freeToFollow()&&distanceToSqr(getOwner())<36
                &&(onGround()||getAvailableSpaceBelow(.05)<.01);
    }
    public boolean isEatingSalmon() {
        long start=entityData.get(SALMON_START);
        return start>=0&&level().getGameTime()-start<SALMON_TICKS;
    }
    public float salmonBite(float partialTick) {
        long start=entityData.get(SALMON_START);
        if(start<0) return 0;
        float age=level().getGameTime()-start+partialTick;
        return Math.clamp(Math.min(age,SALMON_TICKS-age)/6F,0,1);
    }
    private void updateSalmon() {
        if(!isEatingSalmon()||!canChewSalmon()) entityData.set(SALMON_START,-1L);
    }

    // Wild cubs wrestle. A companion bats at a stick held by its keeper without taking it.
    static final int PLAY_TICKS=48;
    private WeakReference<Player> playKeeper;
    private InteractionHand playHand;
    private int playStart,nextPlay;

    private boolean canReachStick(Player owner,InteractionHand hand) {
        return isBaby()&&isOwnedBy(owner)&&!isNoAi()&&!isInSittingPose()&&!mayBeLeashed()
                &&!isInPowderSnow&&!hasCombMeal()&&waitingForGround==0&&!isEatingSalmon()&&settledCompanion()
                &&owner.getItemInHand(hand).is(Items.STICK)
                &&!owner.isSecondaryUseActive()&&owner.onGround()&&!owner.isSleeping()
                &&!owner.isPassenger()&&!owner.isVehicle()&&!owner.isOnFire()&&!owner.isInWater()
                &&Math.abs(owner.getY()-getY())<.4&&distanceToSqr(owner)>=1&&distanceToSqr(owner)<=2.5*2.5
                &&level().hasChunksAt(blockPosition().offset(-1,0,-1),blockPosition().offset(1,1,1))
                &&level().noBlockCollision(this,getBoundingBox().inflate(.55,0,.55).expandTowards(0,.8,0))
                &&hasLineOfSight(owner);
    }
    private void tickStickPlay() {
        var keeper=playKeeper.get();
        int age=tickCount-playStart;
        if(age>=PLAY_TICKS||doing()!=MobBehaviour.Doing.PLAY||keeper==null||!canReachStick(keeper,playHand)) {
            endStickPlay();
            return;
        }
        float aim=(float)Math.toDegrees(Math.atan2(keeper.getZ()-getZ(),keeper.getX()-getX()))-90;
        float yaw=Mth.approachDegrees(getYRot(),aim,20);
        setYRot(yaw);
        yBodyRot=yHeadRot=yaw;
        getLookControl().setLookAt(keeper.getX(),keeper.getY()+.9,keeper.getZ(),20,15);
        setDoingPhase(age/(float)PLAY_TICKS);
    }
    private void endStickPlay() {
        if(playKeeper==null)return;
        playKeeper=null;
        if(doing()==MobBehaviour.Doing.PLAY) {
            setDoing(MobBehaviour.Doing.IDLE);
            setDoingPhase(0);
        }
    }

    /** A future start lets a sleeping companion uncurl without spending any of its four bites.
     * Keep the stay order throughout, including when a client starts watching halfway through. */
    private boolean hasCombMeal() {return entityData.get(COMB_START)>=0;}
    public boolean isEatingComb() {
        long start=entityData.get(COMB_START);
        return start>=0&&level().getGameTime()>=start;
    }
    public float combProgress(float partialTick) {
        long start=entityData.get(COMB_START);
        return start<0?0:Math.clamp((level().getGameTime()-start+partialTick)/COMB_TICKS,0F,1F);
    }
    public ItemStack seatedFood() {
        return isEatingComb()?BearTreatGoal.display(entityData.get(TREAT)):ItemStack.EMPTY;
    }
    boolean eatingTreat() {return entityData.get(TREAT)!=0;}
    boolean readyForTreat() {
        boolean staying=isTame()&&isOrderedToSit()&&isInSittingPose();
        return isAlive()&&!isNoAi()&&!mayBeLeashed()&&!isVehicle()&&!isPassenger()&&!onShoulder()&&!needsLanding
                &&!isInLove()&&!isTreeClimbing()&&!isInLiquid()&&!isInPowderSnow&&!isOnFire()&&hurtTime==0
                &&getTarget()==null&&!angry()&&!retreating()&&warning==0&&wakeTicks()==0&&playKeeper==null
                &&!isEatingSalmon()&&waitingForGround==0&&(!hasCombMeal()||eatingTreat())&&getMainHandItem().isEmpty()
                &&(staying?doing()==MobBehaviour.Doing.SLEEP:!isOrderedToSit()&&!isInSittingPose()&&!asleep()
                    &&doing()==MobBehaviour.Doing.IDLE&&(isTame()||denGoal==null||!denGoal.armed()));
    }
    void eatTreat(ItemStack stack) {
        ate(portion(stack));
        if(stack.is(Items.HONEYCOMB))stickyTicks=honeyPawsTicks=HONEY_TICKS;
        if(stack.is(Items.SWEET_BERRIES)||stack.is(Items.GLOW_BERRIES))berryFaceTicks=berryPawsTicks=HONEY_TICKS;
        syncResidue();
        entityData.set(TREAT,BearTreatGoal.kind(stack));
        entityData.set(COMB_START,level().getGameTime()+(isOrderedToSit()?COMB_RISE:0));
        playSound(SoundEvents.GENERIC_EAT.value(),.28F,isBaby()?1.2F:.8F);
    }
    void endTreat() {if(eatingTreat())putDownComb();}
    private void takeComb() {
        stickyTicks=honeyPawsTicks=HONEY_TICKS;
        syncResidue();
        if(eatingTreat())return;
        waitingForGround=RaidNestGoal.FEED_TICKS;
        updateComb();
    }
    private void putDownComb() {
        waitingForGround=0;
        entityData.set(COMB_START,-1L);
        entityData.set(TREAT,(byte)0);
    }
    private void updateComb() {
        if(eatingTreat()&&!readyForTreat()) {putDownComb();return;}
        boolean staying=isTame()&&isOrderedToSit()&&isInSittingPose();
        if((!staying&&asleep())||onShoulder()||isVehicle()||isPassenger()||isInWater()||isOnFire()
                ||getTarget()!=null||retreating()) {putDownComb();return;}
        // A motionless bear can briefly lose onGround before gravity's first downward step.
        boolean grounded=!isTreeClimbing()&&(onGround()||getAvailableSpaceBelow(.05)<.01);
        if(staying&&(!grounded||hurtTime>0||isInLava()||isInPowderSnow)) {putDownComb();return;}
        if(waitingForGround>0) {
            waitingForGround--;
            if(!grounded) return;
            waitingForGround=0;
            getNavigation().stop();
            // A second offering during the rise or a bite must not restart the animation.
            if(!staying||!hasCombMeal()) entityData.set(COMB_START,level().getGameTime()+(staying?COMB_RISE:0));
        } else if(!grounded||combProgress(0)>=1) putDownComb();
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

    private static boolean waterBottle(ItemStack stack) {
        if(!stack.is(Items.POTION)) return false;
        var contents=stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        return contents!=null&&contents.is(Potions.WATER);
    }

    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if(!isAlive()||!player.isAlive()||player.isSpectator()||onShoulder()||needsLanding) return InteractionResult.PASS;
        ItemStack held=player.getItemInHand(hand);
        if(isTame()&&isOwnedBy(player)&&!isOrderedToSit()&&doing()==MobBehaviour.Doing.SLEEP
                &&(isFood(held)||held.isEmpty()&&hand==InteractionHand.MAIN_HAND)) {
            if(!level().isClientSide()) {
                if(winterDen!=null)winterDen.wake();
                setOrderedToSit(false);
            }
            if(held.isEmpty())return InteractionResult.SUCCESS;
        }
        if(isBaby()&&isTame()&&isOwnedBy(player)&&!player.isSecondaryUseActive()
                &&!isInSittingPose()&&!isPassenger()&&!isVehicle()) {
            if(hand==InteractionHand.MAIN_HAND&&held.isEmpty()&&player.getOffhandItem().is(Items.STICK))
                return InteractionResult.PASS;
            if(held.is(Items.STICK)) {
                var off=player.getOffhandItem();
                if(hand==InteractionHand.MAIN_HAND&&(isFood(off)||off.is(Items.GOLDEN_DANDELION)
                        ||off.is(Items.LEAD)||off.is(Items.NAME_TAG))) return InteractionResult.PASS;
                if(!level().isClientSide()) {
                    if(tickCount<nextPlay||doing()!=MobBehaviour.Doing.IDLE||!canReachStick(player,hand))
                        return InteractionResult.PASS;
                    endShoreShake();
                    playKeeper=new WeakReference<>(player);
                    playHand=hand;
                    playStart=tickCount;
                    nextPlay=tickCount+PLAY_TICKS+100;
                    setDoingPhase(0);
                    setDoing(MobBehaviour.Doing.PLAY);
                }
                return InteractionResult.SUCCESS;
            }
        }
        // Reserve the honey for the keeper. Crouching still gives the normal sit or wake order.
        if(isTame()&&grown()&&!isPassenger()&&!isVehicle()&&!player.isSecondaryUseActive()&&isOwnedBy(player)) {
            if(hand==InteractionHand.MAIN_HAND&&held.isEmpty()&&player.getOffhandItem().is(Items.GLASS_BOTTLE))
                return InteractionResult.PASS;
            if(held.is(Items.GLASS_BOTTLE)) {
                if(player.isRemoved()||player.level()!=level())return InteractionResult.PASS;
                if(!level().isClientSide()) {
                    if(!player.isWithinEntityInteractionRange(this,0)||!player.hasLineOfSight(this))return InteractionResult.PASS;
                    // RaidNestGoal rechecks this before each strike. A comb already taken stays taken.
                    honeyRest=HONEY_REST;
                    if(beeWatch!=null)beeWatch.request(player,hand);
                    player.sendOverlayMessage(net.minecraft.network.chat.Component.translatableWithFallback(
                            "message.realistic_worldgen.bear.leave_honey","Your bear will leave hives alone for %s seconds.",HONEY_REST/20));
                }
                return InteractionResult.SUCCESS;
            }
        }
        if(held.is(Items.GOLDEN_DANDELION)&&isTame()&&!isOwnedBy(player)) return InteractionResult.PASS;
        // An owner can rinse the paws of a waiting bear away from the river. Leave the muzzle for the brush.
        if(waterBottle(held)) {
            if(!isTame()||!isOwnedBy(player)||!isInSittingPose()||isPassenger()||isVehicle()||hasCombMeal()
                    ||(!hasHoneyPaws()&&!hasBerryPaws())||player.isRemoved()||player.level()!=level())
                return InteractionResult.PASS;
            if(!level().isClientSide()) {
                if(!isOrderedToSit()||!player.isWithinEntityInteractionRange(this,0)||!player.hasLineOfSight(this))
                    return InteractionResult.PASS;
                honeyPawsTicks=berryPawsTicks=0;
                syncResidue();
                if(!player.hasInfiniteMaterials())
                    player.setItemInHand(hand,ItemUtils.createFilledResult(held,player,new ItemStack(Items.GLASS_BOTTLE)));
                level().playSound(null,blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,.35F,1.1F);
            }
            return InteractionResult.SUCCESS;
        }
        if(held.is(Items.BRUSH)) {
            if(!isTame()||!isOwnedBy(player)||!isInSittingPose()||isPassenger()||isVehicle()
                    ||(!honeyed()&&!hasBerryFace())) return InteractionResult.PASS;
            if(!level().isClientSide()) {
                if(!isOrderedToSit()) return InteractionResult.PASS;
                // Groom the muzzle only. The paws still need a rinse or time to dry.
                stickyTicks=berryFaceTicks=0;
                syncResidue();
                playSound(SoundEvents.BRUSH_GENERIC,.35F,1F);
            }
            return InteractionResult.SUCCESS;
        }
        boolean bottle=held.is(Items.HONEY_BOTTLE);
        float food=portion(held);
        if(bottle||food>0) {
            if(isTame()&&!isOwnedBy(player)) return InteractionResult.PASS;
            if(!isTame()&&!bottle&&(HedgehogShoulder.restoringLead(this)
                    ||getLeashHolder() instanceof Player holder&&holder!=player)) return InteractionResult.PASS;
            if(!level().isClientSide()) {
                boolean comb=held.is(Items.HONEYCOMB);
                boolean salmon=held.is(Items.SALMON)||held.is(Items.COOKED_SALMON);
                boolean berries=held.is(Items.SWEET_BERRIES)||held.is(Items.GLOW_BERRIES);
                boolean court=isOwnedBy(player)&&availableToBreed()&&canFallInLove();
                // Vanilla use remainders cover both hands, stacks, creative and a full inventory.
                usePlayerItem(player,hand,held);
                endShoreShake();
                endStickPlay();
                if(fishAlongside!=null)fishAlongside.stop();
                if(bottle) {
                    stickyTicks=HONEY_TICKS;
                    syncResidue();
                    playSound(SoundEvents.BEEHIVE_DRIP,.8F,.85F);
                } else if(!isTame()) {
                    tame(player);
                    level().broadcastEntityEvent(this,(byte)7);
                } else heal(3);
                if(comb) takeComb();
                if(!salmon) entityData.set(SALMON_START,-1L);
                else if(!isEatingSalmon()&&canChewSalmon()) {
                    entityData.set(SALMON_START,level().getGameTime());
                    getNavigation().stop();
                    getLookControl().setLookAt(player,30,25);
                }
                if(berries) {
                    berryFaceTicks=HONEY_TICKS;
                    syncResidue();
                }
                if(court) setInLove(player);
                ate(bottle?BELLY_COMB:food);
                playSound(SoundEvents.GENERIC_EAT.value(),.5F,isBaby()?1.2F:.8F);
            }
            return InteractionResult.SUCCESS;
        }
        if(!held.isEmpty()||hand!=InteractionHand.MAIN_HAND||!isTame()||!isOwnedBy(player)
                ||isVehicle()||isPassenger()||onShoulder()) return super.mobInteract(player,hand);
        // An empty hand normally detaches the owner's lead before reaching these commands.
        if(HedgehogShoulder.restoringLead(this)) return InteractionResult.PASS;
        var off=player.getOffhandItem();
        // Repeated grooming leaves the bear asleep. Sneak with an empty main hand to explicitly sit or wake it.
        if((isInSittingPose()&&!player.isSecondaryUseActive()&&(off.is(Items.BRUSH)||waterBottle(off)))
                ||isFood(off)||isBaby()&&off.is(Items.GOLDEN_DANDELION)
                ||off.is(Items.LEAD)&&!(getLeashHolder() instanceof Player)&&canHaveALeashAttachedTo(player)
                ||off.is(Items.NAME_TAG)&&off.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME))
            return InteractionResult.PASS;
        if(player.isSecondaryUseActive()||isInSittingPose()) {
            if(!level().isClientSide()) setOrderedToSit(!isOrderedToSit());
            return InteractionResult.SUCCESS;
        }
        if(isTreeClimbing()) return InteractionResult.PASS;
        if(level().isClientSide()) return InteractionResult.SUCCESS;
        if(isBaby()) {
            if(!canCarry(player)||isLeashed()||HedgehogShoulder.occupied(player,true))
                return InteractionResult.PASS;
            stopCompanionGoals();
            shoulderCarrier=HedgehogShoulder.claim(player,true);
            entityData.set(SHOULDER,true);
            carryTick();
        } else {
            if(!canMount(player)||!player.startRiding(this)) return InteractionResult.PASS;
            stopCompanionGoals();
        }
        return InteractionResult.SUCCESS;
    }

    /** A wild bear may already be charging, guarding a den, or halfway through opening a hive.
     * Stop those goals (including their claim cleanup) once, when ownership changes. */
    @Override public void setTame(boolean tame,boolean updateAttributes) {
        boolean changed=tame!=isTame();
        super.setTame(tame,updateAttributes);
        if(level().isClientSide()) return;
        if(tame) {
            removeTag(LandStock.TAG);
            setPersistenceRequired();
        }
        if(!changed) return;
        goalSelector.removeAllGoals(goal->true);
        targetSelector.removeAllGoals(goal->true);
        clearWildState();
        setOrderedToSit(false);
        if(!tame) {
            if(onShoulder()) leaveShoulder();
            ejectPassengers();
            registerGoals();
            return;
        }
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new BearClimbing(this));
        goalSelector.addGoal(2,new MeleeAttackGoal(this,1.35,true) {
            @Override public void tick() {
                // A running melee goal can tick once before the selectors reconsider the chase.
                if(getTarget()==null) {setTarget(null);super.stop();return;}
                super.tick();
            }
        });
        // A companion pauses for a hand-fed meal or a game until called to fight.
        goalSelector.addGoal(2,new Goal() {
            {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
            @Override public boolean canUse() {return getTarget()==null&&(hasCombMeal()||isEatingSalmon()||playKeeper!=null);}
            @Override public void start() {getNavigation().stop();}
        });
        winterDen=new CompanionDenGoal(this);
        goalSelector.addGoal(2,winterDen);
        goalSelector.addGoal(2,new BearTreatGoal(this));
        goalSelector.addGoal(3,new BreedGoal(this,1) {
            @Override public boolean canContinueToUse() {
                return partner!=null&&canMate(partner)&&super.canContinueToUse();
            }
            @Override protected void breed() {
                // The search can see through a pen divider. Recheck contact before spending either parent's cooldown.
                if(partner!=null&&canMate(partner)&&hasLineOfSight(partner)) super.breed();
            }
        });
        goalSelector.addGoal(4,new FollowOwnerGoal(this,1.2,6,2.5F) {
            // Vanilla stores the actual player at selection. A respawn can retain the UUID but replace that player.
            private LivingEntity following;
            @Override public boolean canUse() {
                if(!freeToFollow()||!super.canUse()) return false;
                following=getOwner();
                return true;
            }
            @Override public boolean canContinueToUse() {
                return freeToFollow()&&following==getOwner()&&super.canContinueToUse();
            }
            @Override public void stop() {following=null;super.stop();}
        });
        beeWatch=new BeeWatchGoal();
        goalSelector.addGoal(5,beeWatch);
        goalSelector.addGoal(5,new BerryScentGoal());
        goalSelector.addGoal(5,new RinsePawsGoal());
        fishAlongside=new FishAlongsideGoal();
        goalSelector.addGoal(5,fishAlongside);
        registerTreeGoals(true);
        var patch=new StripBerriesGoal(this,this,1,this::companionBerries,this::ateBerries)
                .nearKeeper(new BearClimbing(this)::withinOwnerRange);
        goalSelector.addGoal(3,patch);
        goalSelector.addGoal(6,new LookAtPlayerGoal(this,Player.class,8) {
            @Override public boolean canUse() {return freeToFollow()&&super.canUse();}
        });
        if(blackBear()) targetSelector.addGoal(1,new OwnerHurtTargetGoal(this) {
            @Override public boolean canUse() {return freeToFollow()&&super.canUse();}
            @Override public void start() {combatOwner=getOwner();super.start();}
            @Override public void stop() {super.stop();combatOwner=null;}
            @Override public boolean canContinueToUse() {return freeToFollow()&&super.canContinueToUse();}
        });
        else targetSelector.addGoal(1,new OwnerHurtByTargetGoal(this) {
            @Override public boolean canUse() {return freeToFollow()&&super.canUse();}
            @Override public void start() {combatOwner=getOwner();super.start();}
            @Override public void stop() {super.stop();combatOwner=null;}
            @Override public boolean canContinueToUse() {return freeToFollow()&&super.canContinueToUse();}
        });
    }

    private void clearWildState() {
        beeWatch=null;
        fishAlongside=null;
        endShoreShake();
        endStickPlay();
        setTreeClimbing(false);
        denGoal=null;
        ownDen=expecting=foraging=false;
        mother=null;motherSeen=null;
        cubsSeen.clear();familyLook=0;
        tree=bed=home=den=null;
        nearDen=denCharge=groggy=warning=afterHit=angry=retreat=0;
        clearHome();
        encounter.reset();
        entityData.set(WAKE,(byte)0);
        entityData.set(REARED,false);
        setDoingPhase(0);
    }

    boolean readyForWinterRest() {
        return isTame()&&isAlive()&&!isNoAi()&&!isOrderedToSit()&&!isInSittingPose()
                &&!mayBeLeashed()&&!onShoulder()&&!isPassenger()&&!isVehicle()&&!needsLanding
                &&!isTreeClimbing()&&!isInLove()&&!hasCombMeal()&&waitingForGround==0
                &&!isEatingSalmon()&&playKeeper==null&&getTarget()==null&&hurtTime==0
                &&!isOnFire()&&!isInLava()&&!isInPowderSnow&&!isInWater();
    }

    private boolean freeToFollow() {
        return !isOrderedToSit()&&!isPassenger()&&!isVehicle()&&!onShoulder()&&getOwner() instanceof Player owner
                &&owner.level()==level()&&owner.isAlive()&&!owner.isSpectator();
    }

    // The engagement belongs to the player who triggered it, never a replacement owner.
    private LivingEntity combatOwner;
    @Override public boolean canAttack(LivingEntity target) {
        if(isTame()) {
            // Do not chase an attacker past the distance at which vanilla would call a pet back.
            if(!freeToFollow()||target.level()!=level()||shouldTryTeleportToOwner()
                    ||!(getOwner() instanceof Player owner)||(combatOwner!=null&&combatOwner!=owner)
                    ||owner.isAlliedTo(target)) return false;
            if(target instanceof Player other&&!owner.canHarmPlayer(other)) return false;
            // Equines have an owner but do not inherit the owner's team like TamableAnimal pets.
            if(target instanceof OwnableEntity pet) {
                var keeper=pet.getOwnerReference();
                if(keeper!=null&&(keeper.matches(owner)||owner.isAlliedTo(pet.getOwner()))) return false;
            }
        }
        return super.canAttack(target);
    }

    private void stopCompanionGoals() {
        if(beeWatch!=null)beeWatch.stop();
        endShoreShake();
        endStickPlay();
        putDownComb();
        entityData.set(SALMON_START,-1L);
        for(var goal:targetSelector.getAvailableGoals()) if(goal.isRunning()) goal.stop();
        for(var goal:goalSelector.getAvailableGoals()) if(goal.isRunning()) goal.stop();
        setTarget(null);
        getNavigation().stop();
    }

    @Override public void setOrderedToSit(boolean stay) {
        super.setOrderedToSit(stay);
        setInSittingPose(stay);
        if(!level().isClientSide()) {
            stopCompanionGoals();
            setDoing(stay?MobBehaviour.Doing.SLEEP:MobBehaviour.Doing.IDLE);
        }
    }

    /** A player is a non-serializable vehicle in 26.3. A carried cub stays in the level and
     * saves independently. Only its transient pose and the vanilla owner reference travel over the wire. */
    public boolean onShoulder() {return entityData.get(SHOULDER);}
    @Override public void tick() {
        // A shoulder can be alongside a wall. Resolve a normal-sized landing only once the
        // saved chunk is ticking, without querying neighbours during serialization or load.
        if(needsLanding) {
            needsLanding=false;
            landAfterCarry(this);
        }
        super.tick();
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(SHOULDER.equals(key)) {
            noPhysics=onShoulder();
            refreshDimensions();
        }
    }
    @Override public boolean isPickable() {return !onShoulder()&&super.isPickable();}
    @Override public boolean isPushable() {return !onShoulder()&&super.isPushable();}
    @Override public boolean canBeLeashed() {return !onShoulder()&&super.canBeLeashed();}
    @Override public boolean canUsePortal(boolean allowPassengers) {
        return !onShoulder()&&super.canUsePortal(allowPassengers);
    }

    // The old rider may still be at the owner's previous position until its next AI step.
    // Use the same range for reserving the shoulder and following the owner.
    private static final int CARRY_RANGE=8;
    // A respawn can reuse both owner UUID and entity ID before the next carry tick.
    private WeakReference<Player> shoulderCarrier;
    private boolean withinCarryRange(Player player) {return distanceToSqr(player)<=CARRY_RANGE*CARRY_RANGE;}
    private boolean canCarry(Player player) {
        return !player.isShiftKeyDown()&&canTravelWith(player);
    }
    private boolean canTravelWith(Player player) {
        return player.isAlive()&&player.level()==level()&&withinCarryRange(player)&&!player.isSpectator()&&!player.isPassenger()
                &&!player.isVehicle()&&!player.isSleeping()&&!player.isFallFlying()
                &&!player.getAbilities().flying&&!player.isInWater()&&!player.isInLava()&&!player.isInPowderSnow
                &&player.getShoulderParrotLeft().isEmpty()&&!isOrderedToSit()&&!isPassenger();
    }
    private void carryTick() {
        if(!isBaby()||!isAlive()||!(getOwner() instanceof Player owner)
                ||shoulderCarrier==null||!shoulderCarrier.refersTo(owner)||!canTravelWith(owner)) {
            leaveShoulder();
            return;
        }
        if(owner.isShiftKeyDown()) {
            // Show a bed while setting down a cub to give the normal stay order in one action.
            // A forced landing, replacement owner or last-resort shared space must never pin a cub there.
            boolean settle=isTame()&&owner.onGround()&&!owner.isOnFire()
                    &&!isOnFire()&&!isInWater()&&!isInLava()&&hurtTime==0&&getTarget()==null
                    &&owner.isHolding(stack->stack.is(net.minecraft.tags.ItemTags.BEDS)||stack.is(Items.STRAW_BED));
            boolean landed=leaveShoulder();
            if(landed&&settle&&!getBoundingBox().intersects(owner.getBoundingBox())
                    &&!HedgehogShoulder.otherPetAt(this,getBoundingBox())) setOrderedToSit(true);
            return;
        }
        setPos(shoulderOf(owner,1));
        setYRot(owner.yBodyRot);
        yBodyRot=yHeadRot=owner.yBodyRot;
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
    }
    private boolean leaveShoulder() {
        entityData.set(SHOULDER,false);
        shoulderCarrier=null;
        var owner=getOwner();
        var anchor=owner!=null&&owner.level()==level()&&distanceToSqr(owner)<16?owner:this;
        return landAfterCarry(anchor)&&anchor==owner;
    }
    private boolean landAfterCarry(LivingEntity anchor) {
        // A real vehicle positions its own passengers, including on the first tick after load.
        if(isPassenger()) return false;
        var landing=safeLanding(this,anchor);
        // The owner stepping into lava can be the reason for leaving the shoulder.
        setPos(landing!=null?landing:HedgehogShoulder.landing(this));
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
        return landing!=null;
    }

    // ---------------------------------------------------------------- the animal's own business

    @Override public boolean isFood(ItemStack stack) {return portion(stack)>0||stack.is(Items.HONEY_BOTTLE);}
    private boolean availableToBreed() {
        return isTame()&&isAlive()&&getAge()==0&&freeToFollow()&&!shouldTryTeleportToOwner()
                &&!isTreeClimbing()&&getTarget()==null;
    }
    // A change of keeper requires a fresh meal. Loading the same UUID preserves courtship.
    @Override public void setOwner(@Nullable LivingEntity owner) {
        var current=getOwnerReference();
        if(isInLove()&&(owner==null||current==null||!current.matches(owner))) resetLove();
        super.setOwner(owner);
    }
    @Override public void setOwnerReference(@Nullable EntityReference<LivingEntity> owner) {
        if(isInLove()&&!java.util.Objects.equals(owner,getOwnerReference())) resetLove();
        super.setOwnerReference(owner);
    }
    private boolean sharesKeeper(BrownBear mate) {
        var owner=getOwnerReference();
        return isTame()&&mate.isTame()&&owner!=null&&owner.equals(mate.getOwnerReference());
    }
    @Override public boolean canMate(Animal other) {
        return other instanceof BrownBear bear&&getType()==bear.getType()&&sharesKeeper(bear)&&availableToBreed()
                &&bear.availableToBreed()&&super.canMate(other);
    }
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        if(!(other instanceof BrownBear mate)||mate.getType()!=getType()) return null;
        // Vanilla also calls the factory with the parent itself for a spawn egg.
        if(mate!=this&&(isTame()||mate.isTame())&&!sharesKeeper(mate)) return null;
        var cub=familyType().create(level,EntitySpawnReason.BREEDING);
        if(cub!=null&&mate!=this&&isTame()) {
            cub.setOwnerReference(getOwnerReference());
            cub.setTame(true,true);
        }
        return cub;
    }
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        if(isBaby()&&onShoulder()) return BrownBearContent.CUB_SIZE.scale(.5F);
        return isBaby()?BrownBearContent.CUB_SIZE:super.getDefaultDimensions(pose);
    }
    /** R398. THE ROAR, on the tick the blow lands. */
    @Override public boolean doHurtTarget(ServerLevel level,net.minecraft.world.entity.Entity target) {
        boolean hit=super.doHurtTarget(level,target);
        if(hit) playSound(AtmosphereContent.voice("bear",voicePart(isBaby(),"roar",0)),.8F,.92F+random.nextFloat()*.12F);
        return hit;
    }
    /** R399. WHICH of the bear's sound events a voice part plays, by age: a cub has its own (soft bawls, hums and
     *  squeaks), never the adult's pitched up. {@code roll} picks between two takes of one part (an adult's ambient is
     *  a grumble three times in four and a huff the fourth; a cub's is a hum or a squeak). Static so a test can pin it
     *  without a world. */
    public static String voicePart(boolean baby,String part,int roll) {
        if(baby) return switch(part) {
            case "ambient" -> (roll&1)==0?"cub.hum":"cub.squeak";
            case "hurt" -> "cub.bawl";
            case "death" -> "cub.whimper";
            case "step" -> "cub.step";
            default -> "cub.squeak"; // the cub's threat is a squeak; it has no growl.
        };
        return switch(part) {
            case "ambient" -> (roll&3)==0?"huff":"grumble";
            case "roar" -> "roar";
            default -> part;
        };
    }
    @Override protected SoundEvent getAmbientSound() {
        return asleep()||resting()?null:AtmosphereContent.voice("bear",voicePart(isBaby(),"ambient",random.nextInt(4)));
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {
        return AtmosphereContent.voice("bear",voicePart(isBaby(),"hurt",0));
    }
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("bear",voicePart(isBaby(),"death",0));}
    /** Rare and quiet: a bear grumbles perhaps once in twenty seconds, a cub twice as often. */
    @Override public int getAmbientSoundInterval() {return isBaby()?240:400;}
    @Override protected void playStepSound(BlockPos pos,net.minecraft.world.level.block.state.BlockState state) {
        playSound(AtmosphereContent.voice("bear",voicePart(isBaby(),"step",0)),isBaby()?.45F:.6F,
                .88F+random.nextFloat()*.16F);
    }
    /** The cub's own sounds are already a cub's; no more pitch is added on top of them. */
    @Override public float getVoicePitch() {return .94F+random.nextFloat()*.12F;}

    /** Keep one adult per natural pack. Disable AgeableMob's independent baby roll. */
    private static final class WildFamily extends AgeableMobGroupData {
        final BrownBear sow;
        WildFamily(BrownBear sow) {super(false);this.sow=sow;}
    }

    /** A protochunk serializes the adult immediately and cannot see earlier members in collision queries.
     *  Record her sex before that save and let worldgen retry occupied or cliff-separated spots. */
    public boolean prepareGeneratedFamily(SpawnGroupData group,int count) {
        if(group==null&&count>1&&!isTame()&&!isBaby()) setFemale(true);
        if(!(group instanceof WildFamily family)) return true;
        var sow=family.sow;
        if(sow.distanceToSqr(this)>12*12||Math.abs(sow.getY()-getY())>3
                ||sow.getBoundingBox().intersects(getBoundingBox())) return false;
        for(var sibling:sow.cubsSeen) if(sibling.getBoundingBox().intersects(getBoundingBox())) return false;
        return true;
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
                                                  EntitySpawnReason reason,SpawnGroupData data) {
        boolean wild=(reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION)
                &&!isTame()&&!isBaby();
        if(wild&&data==null) data=new WildFamily(this);
        var result=super.finalizeSpawn(level,difficulty,reason,data);
        float at=Seasons.localPhase(level,blockPosition());
        // Condition follows the season it was spawned in: a bear met in October is fat and one met in April is not.
        condition=Math.clamp(.30F+.55F*Year.autumn(at)+.25F*Year.summer(at),.18F,.95F);
        belly=.35F+random.nextFloat()*.6F;
        home=blockPosition();
        // Only turn a successfully placed pack member into a cub. NaturalSpawner counts each one normally.
        if(wild&&data instanceof WildFamily family&&family.getGroupSize()<=3&&family.sow!=this
                &&family.sow.getType()==getType()&&!family.sow.isTame()&&!family.sow.isBaby()) {
            family.sow.setFemale(true);
            setAge(cubSpawnAge(at));
            family.sow.adopt(this);
        }
        entityData.set(CONDITION,(byte)Math.round(condition*100));
        return result;
    }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putFloat("Condition",condition);
        out.putFloat("Belly",belly);
        if(honeyRest>0) out.putInt("HoneyRest",honeyRest);
        if(berryRest>0) out.putInt("BerryRest",berryRest);
        if(isTame()&&winterDen!=null)save(out,"WinterPillow",winterDen.restingAt());
        if(stickyTicks>0) out.putInt("HoneyTicks",stickyTicks);
        if(honeyPawsTicks>0) out.putInt("HoneyPawsTicks",honeyPawsTicks);
        if(berryFaceTicks>0) out.putInt("BerryFaceTicks",berryFaceTicks);
        if(berryPawsTicks>0) out.putInt("BerryPawsTicks",berryPawsTicks);
        out.putInt("CoatVariant",coatVariant());
        if(!isPassenger()&&(onShoulder()||needsLanding)) out.putBoolean("WasCarried",true);
        out.putBoolean("Foraging",foraging);
        out.putInt("Angry",angry);
        save(out,"Tree",tree);save(out,"Den",den);save(out,"Bed",bed);save(out,"Home",home);
        out.putFloat("WarmDays",warmDays);
        out.putInt("NearDen",nearDen);
        if(sexed) out.putBoolean("Female",female);
        out.putBoolean("Expecting",expecting);
        out.putBoolean("OwnDen",ownDen);
        out.putBoolean("DenAsleep",denAsleepToSave(denGoal!=null&&denGoal.asleep(),denGoal!=null&&denGoal.armed()));
        out.putInt("DecidedYear",decidedYear);
        if(denGoal!=null) {out.putLong("NextDenSearchTick",denGoal.backoff().nextSearchTick());out.putInt("DenMisses",denGoal.backoff().misses());}
        if(mother!=null) out.putString("Mother",mother.toString());
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        entityData.set(SHOULDER,false);
        entityData.set(SALMON_START,-1L);
        shoulderCarrier=null;
        super.readAdditionalSaveData(in);
        condition=Math.clamp(in.getFloatOr("Condition",.55F),0,1);
        belly=Math.clamp(in.getFloatOr("Belly",.6F),0,1);
        honeyRest=Math.clamp(in.getIntOr("HoneyRest",0),0,HONEY_REST);
        berryRest=Math.clamp(in.getIntOr("BerryRest",0),0,BERRY_REST);
        stickyTicks=Math.clamp(in.getIntOr("HoneyTicks",0),0,HONEY_TICKS);
        honeyPawsTicks=Math.clamp(in.getIntOr("HoneyPawsTicks",0),0,HONEY_TICKS);
        berryFaceTicks=Math.clamp(in.getIntOr("BerryFaceTicks",0),0,HONEY_TICKS);
        berryPawsTicks=Math.clamp(in.getIntOr("BerryPawsTicks",0),0,HONEY_TICKS);
        syncResidue();
        entityData.set(COAT,(byte)Math.clamp(in.getIntOr("CoatVariant",0),0,2));
        needsLanding=isTame()&&in.getBooleanOr("WasCarried",false);
        foraging=in.getBooleanOr("Foraging",false);
        angry=in.getIntOr("Angry",0);
        entityData.set(CONDITION,(byte)Math.round(condition*100));
        tree=load(in,"Tree");den=load(in,"Den");bed=load(in,"Bed");home=load(in,"Home");
        warmDays=Math.max(0F,in.getFloatOr("WarmDays",0F));
        // Mob saves its home and radius; the two-day timer that ends them must come back with them, or the family stays leashed for good.
        nearDen=nearDenLoaded(in.getIntOr("NearDen",0));
        if(nearDen==0) clearHome();
        // A sex that was never saved is assigned from the UUID at the first tick; the two reads agree only when the key is there.
        sexed=in.getBooleanOr("Female",false)==in.getBooleanOr("Female",true);
        female=sexed&&in.getBooleanOr("Female",false);
        expecting=in.getBooleanOr("Expecting",false);
        ownDen=in.getBooleanOr("OwnDen",false);
        // A sleeper in a chunk that unloaded is asleep again on its first goal tick (BD-7, 5.4); neither flag survived a reload before.
        if(!isTame()&&denGoal!=null&&rearmOnLoad(in.getBooleanOr("DenAsleep",false),den!=null)) denGoal.armDenned();
        decidedYear=in.getIntOr("DecidedYear",Integer.MIN_VALUE);
        if(denGoal!=null) denGoal.backoff().restore(in.getLongOr("NextDenSearchTick",0L),in.getIntOr("DenMisses",0));
        String mum=in.getStringOr("Mother","");
        try {mother=mum.isEmpty()?null:UUID.fromString(mum);} catch(IllegalArgumentException bad) {mother=null;}
        if(isTame()) {
            clearWildState();
            setOrderedToSit(isOrderedToSit());
            if(winterDen!=null&&!isOrderedToSit())winterDen.restore(load(in,"WinterPillow"));
        }
    }
    private static void save(ValueOutput out,String key,BlockPos pos) {
        if(pos==null) return;
        out.putInt(key+"X",pos.getX());out.putInt(key+"Y",pos.getY());out.putInt(key+"Z",pos.getZ());
    }
    private static BlockPos load(ValueInput in,String key) {
        if(in.getIntOr(key+"Y",Integer.MIN_VALUE)==Integer.MIN_VALUE) return null;
        return new BlockPos(in.getIntOr(key+"X",0),in.getIntOr(key+"Y",0),in.getIntOr(key+"Z",0));
    }

    /** R202, R304. WHERE A BEAR LIVES, read from the planet model rather than from a biome. */
    public static boolean checkSpawnRules(EntityType<BrownBear> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        if(!level.getBlockState(pos.below()).isSolid()) return false;
        return level.getRawBrightness(pos,0)>6&&MobSpawns.inBearCountry(level,pos);
    }

    /** R304, R302. WHAT A BEAR IS WORTH DEPENDS ON WHEN YOU KILL IT. The table rolls one hide and one to three fat; this
     *  adds up to {@link #FAT_BONUS} more on a bear in autumn condition, none on one just out of its den, and nothing at
     *  all from a cub. */
    public static final int FAT_BONUS=4;
    @Override protected void dropCustomDeathLoot(ServerLevel level,DamageSource source,boolean hurtByPlayer) {
        super.dropCustomDeathLoot(level,source,hurtByPlayer);
        int extra=fatBonus();
        if(extra>0) spawnAtLocation(level,new ItemStack(BearDenContent.BEAR_FAT,extra));
    }
    /** How many pieces of fat this bear carries beyond the table's own roll: floored, so a bear at {@link #THIN} has none. */
    public int fatBonus() {return isBaby()?0:(int)(condition*FAT_BONUS);}
}
