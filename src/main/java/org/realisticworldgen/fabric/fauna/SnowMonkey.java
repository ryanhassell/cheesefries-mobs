package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.HuddleGoal;
import org.realisticworldgen.fabric.mob.GroomGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.season.FaunaClimate;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** SMALL FAUNA 2.33 (SF2-39). The SNOW MONKEY: a Japanese macaque of the hot spring and geyser basins that sits chest deep in the
 *  spring through a snowy winter with snow settling on its head. Stocked only where the cell's coldest daily mean is under 0 C.
 *
 *  <ul>
 *  <li>TROOP ({@link TroopGoal}): 3 to 6 round the OLDEST ADULT, the leader ({@link #leaderOf}); the leader goes on a trip to a loose
 *      spot now and then, the rest keep within {@link #FOLLOW_FAR} of it by aiming at their own place behind and beside it
 *      ({@link Spots#behind}); 1 or 2 are juveniles ({@link #rollBaby}, scale .6).</li>
 *  <li>BATHE ({@link BathGoal}): by day, when {@link FaunaClimate} says the surface air is under {@link #BATH_BELOW_C} or it is snowing
 *      ({@link #wantsBath}), an adult walks to a cell of water that {@link Bath#bathes} accepts within {@link #BATH_REACH} and sits in
 *      it for {@link #BATH_MIN} to {@link #BATH_MAX} ticks, eyes half closed, a puff of steam ({@code CLOUD}) every second at the head.
 *      The cell is the hot spring's own bathing water ({@code HotSprings.bathing}, the exact test of {@code SpringWater}, so the
 *      Regeneration I of the spring is free and nothing else is entered), and never within {@link #GEYSER_CLEAR} of a geyser vent.
 *      Each holds a cell of its own ({@link Spots.Claims}), so a troop sits in a ring and never on one block.</li>
 *  <li>SNOWCAP: while it is snowing and the monkey is still, {@link #snow} rises 0..1 over {@link #CAP_TICKS}; it is shaken off the
 *      moment it moves ({@code shake}, ten snow BLOCK particles); it melts when the snow stops ({@link #nextSnow}).</li>
 *  <li>GROOM ({@link GroomGoal}, pairs, 200-600 ticks), HUDDLE (a juvenile tucked beside an adult or the troop's
 *      {@link HuddleGoal}) on cold nights out of the water, FORAGE (a cosmetic
 *      pick at bark or dig at snow and ground), SNOWBALL (a juvenile on snow rolls a prop up in its hands over 100 ticks, pushes it a few
 *      blocks and drops it: no item, no block), ALARM (a sprinting player within 6: bark, the troop moves off 8 to 12), COO.</li>
 *  </ul>
 *  Eats: nothing in the mod. Eaten by: nothing ({@code FoodWeb.SNOW_MONKEY} weight 0 and no hunter lists it). Drops: none.
 *
 *  THE RENDER CONTRACT (2.3 and 2.33): {@link #individual()}, {@link #bathe()} (0..1, eased: sitting chest deep, eyes half shut),
 *  {@link #snow()} (0..1 cap), {@link #shake()} (0..1 through a shake, 1 to 0), {@link #groom()} (0..1 through a bout),
 *  {@link #huddle()}, {@link #snowball()} (0..1 prop size), {@link #alarm()}, {@code isBaby()} and {@link #inWater()}. */
public final class SnowMonkey extends Animal implements Mind.Holder,SmallFauna,MobBehaviour.Busy,HuddleGoal.Huddler,
        ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    private static final EntityDataAccessor<Byte> BATHE=SynchedEntityData.defineId(SnowMonkey.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SNOW=SynchedEntityData.defineId(SnowMonkey.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SHAKE=SynchedEntityData.defineId(SnowMonkey.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SNOWBALL=SynchedEntityData.defineId(SnowMonkey.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(SnowMonkey.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> PHASE=SynchedEntityData.defineId(SnowMonkey.class,EntityDataSerializers.FLOAT);
    /** Posture flags independent of {@link MobBehaviour.Doing}. */
    private static final EntityDataAccessor<Byte> FLAGS=SynchedEntityData.defineId(SnowMonkey.class,EntityDataSerializers.BYTE);
    private static final int HUDDLING=1,ALARMED=2,PAIRED=4,PICKING_BARK=8;

    // ---------------------------------------------------------------- the numbers of section 2.33
    public static final double MAX_HEALTH=16,MOVEMENT_SPEED=.24;
    /** The hitbox (2.1): .6 by .8; a juvenile is .6 of it. */
    public static final float WIDTH=.6F,HEIGHT=.8F,SIT_HEIGHT=.6F,BABY_SCALE=.6F;
    /** Offsets in blocks for the juvenile beside a seated adult, plus the allowed drift. */
    public static final double PAIR_SIDE=.625,PAIR_FORWARD=.095,PAIR_DRIFT=.020;
    /** Bathing is wanted under this air temperature (C), or in snow. */
    public static final double BATH_BELOW_C=2;
    /** A bath lasts this many ticks; the search reach (blocks) and the wait between two searches that found nothing. */
    public static final int BATH_MIN=1200,BATH_MAX=4800,BATH_REACH=24,BATH_SEARCH=100,BATH_BACKOFF=400;
    /** A geyser vent within this many blocks of a cell makes it no bath. */
    public static final int GEYSER_CLEAR=4;
    /** The snow cap rises over this many ticks; it melts over {@link #MELT_TICKS} once it stops snowing. */
    public static final int CAP_TICKS=600,MELT_TICKS=300;
    /** The cap is shaken off when it is at least this thick and the monkey moves. */
    public static final float SHAKE_FROM=.15F;
    public static final int SHAKE_TICKS=10,SHAKE_PARTICLES=10,STEAM_EVERY=20;
    /** A groom bout; a snowball takes this long to grow in the hands. */
    public static final int GROOM_MIN=200,GROOM_MAX=600,BALL_TICKS=100;
    /** Alarm: a sprinting player this near; the troop moves off between these distances; it lasts this long and rests this long. */
    public static final double ALARM_AT=6,MOVE_OFF_MIN=8,MOVE_OFF_MAX=12,ALARM_HEARD=12;
    private static final double WALK_JITTER=.3,STEP_MARGIN=WALK_JITTER*Math.sqrt(2);
    public static final int ALARM_TICKS=80,ALARM_COOL=300;
    /** A follower keeps within this many blocks of its leader (it moves when it is farther); the troop is read this far round. */
    public static final double FOLLOW_FAR=7,TROOP_READ=24;
    public static final int TROOP_EVERY=40,TRIP_MIN=300,TRIP_MAX=900,TRIP_R=10;
    /** The cold at which a huddle starts and holds (the {@link HuddleGoal} numbers): air C at night. */
    public static final double CHILL_ZERO_C=4,CHILL_SPAN_C=10;
    /** A stocked troop member is 1 baby in this many adults: see {@link #rollBaby}. */
    public static final int BABY_IN=4;
    /** Claim kinds on {@link Spots.Claims}: the bath's cell, a trip's or a flight's spot. */
    public static final byte CLAIM_BATH=61,CLAIM_SPOT=62;

    private boolean stocked;
    private Mind mind;
    private long born;
    private float air=Float.NaN;
    private boolean bathing,snowingHere,ballRolling;
    private int bathLeft,nextBath,alarmLeft,nextCoo,nextTrip=120,shakeLeft,nextBall,nextForage;
    private long nextAlarm=Long.MIN_VALUE;
    private float snowCap;
    private Vec3 alarmFrom;
    private List<SnowMonkey> troop=List.of();
    private SnowMonkey leader;
    SnowMonkeyWarmthGoal warmth;

    public SnowMonkey(EntityType<? extends SnowMonkey> type,Level level) {
        super(type,level);
        setPathfindingMalus(PathType.WATER,2F);
        nextCoo=200+random.nextInt(400);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE,16).add(Attributes.STEP_HEIGHT,1.0);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.SNOW_MONKEY,random);return mind;}
    /** Only while it sits in the spring does it keep its breath: the water over a chest-deep seat is a block deep. */
    @Override public boolean canBreatheUnderwater() {return bathing;}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** Whether it is snowing where the monkey sits: it rains (the game's precipitation), the sky is open, and the air is cold enough
     *  for the fall to be snow. */
    public static boolean snowing(boolean raining,boolean openSky,double airC) {return raining&&openSky&&airC<=0.5;}
    /** Whether it wants a bath: by day only (at night it huddles), and under {@link #BATH_BELOW_C} C or while it snows. */
    public static boolean wantsBath(double airC,boolean snowing,boolean night) {return !night&&(airC<BATH_BELOW_C||snowing);}
    /** The length of a bath: {@link #BATH_MIN} to {@link #BATH_MAX} ticks. */
    public static int rollBath(RandomSource random) {return BATH_MIN+random.nextInt(BATH_MAX-BATH_MIN+1);}
    /** The snow cap of the next tick: rises 1/{@link #CAP_TICKS} a tick ONLY while it is snowing and the monkey is still; melts
     *  (1/{@link #MELT_TICKS}) otherwise. 0..1. */
    public static float nextSnow(float snow,boolean snowing,boolean still) {
        if(snowing&&still) return Math.min(1F,snow+1F/CAP_TICKS);
        return Math.max(0F,snow-1F/MELT_TICKS);
    }
    /** Whether the cap is shaken off now: it has some thickness and the monkey stands up and moves. */
    public static boolean shakesOff(float snow,boolean still) {return snow>=SHAKE_FROM&&!still;}
    /** The huddle's chill 0..1: nothing by day, and at night it rises as the air falls under {@link #CHILL_ZERO_C} over
     *  {@link #CHILL_SPAN_C}. {@link HuddleGoal#START} (.62) is therefore about -2.2 C. */
    public static float chill(double airC,boolean night) {
        return night?(float)Math.clamp((CHILL_ZERO_C-airC)/CHILL_SPAN_C,0,1):0F;
    }
    /** A sprinting player within {@link #ALARM_AT}. A walking or sneaking one does not alarm it. */
    public static boolean alarmedBy(boolean sprinting,double distance) {return sprinting&&distance<=ALARM_AT;}
    /** One member of a troop as the election sees it. */
    public record Member(UUID id,boolean adult,long born) {}
    /** The leader: the OLDEST ADULT (the earliest {@code born}; ties go to the smaller id, so it is stable), or null with no adult. */
    public static UUID leaderOf(List<Member> members) {
        Member best=null;
        for(var m:members) {
            if(!m.adult()) continue;
            if(best==null||m.born()<best.born()||m.born()==best.born()&&m.id().compareTo(best.id())<0) best=m;
        }
        return best==null?null:best.id();
    }
    /** Whether a member put down now is a juvenile, given the adults and juveniles already round it: a troop gets 1 or 2 juveniles
     *  (never more) once it has two adults; before that one in {@link #BABY_IN} by chance. */
    public static boolean rollBaby(int adultsNear,int babiesNear,RandomSource random) {
        if(babiesNear>=2) return false;
        if(adultsNear>=2&&babiesNear==0) return true;
        return adultsNear>=1&&random.nextInt(BABY_IN)==0;
    }
    /** The wait before a leader's next trip. */
    public static int rollTrip(RandomSource random) {return TRIP_MIN+random.nextInt(TRIP_MAX-TRIP_MIN+1);}
    /** A stocked troop nobody is near goes at once, beyond 64 blocks. */
    public static boolean goesWhenFar(boolean stocked,boolean persistent,boolean playerWithin64) {return stocked&&!persistent&&!playerWithin64;}

    /** What a bath needs of the world, so the rule is tested without one. */
    public interface Bath {
        /** Standing water in the cell. */ boolean water(BlockPos cell);
        /** The cell is open air. */ boolean air(BlockPos cell);
        /** Firm ground under the cell (a bed, not water). */ boolean bed(BlockPos cell);
        /** {@code HotSprings.bathing} at the cell's centre and its height: the very test that gives the spring's Regeneration. */
        boolean springing(BlockPos cell);
        /** A geyser vent within {@link #GEYSER_CLEAR} of the cell. */ boolean geyserNear(BlockPos cell);
        /** Whether this cell is a bath: spring water one block deep over a bed under open air, not by a geyser. */
        default boolean bathes(BlockPos cell) {
            return water(cell)&&air(cell.above())&&bed(cell.below())&&springing(cell)&&!geyserNear(cell);
        }
    }
    /** The live level read as a {@link Bath}: the hot springs biome and the model's own bathing test. */
    public static Bath bathOf(ServerLevel level) {
        var planet=MobSpawns.planet(level);
        var springs=planet==null?null:org.realisticworldgen.planet.HotSprings.of(planet);
        return new Bath() {
            @Override public boolean water(BlockPos c) {
                var state=level.getBlockState(c);
                return state.getFluidState().isSourceOfType(FluidTags.WATER)&&state.getCollisionShape(level,c).isEmpty();
            }
            @Override public boolean air(BlockPos c) {return level.getBlockState(c).getCollisionShape(level,c).isEmpty()&&level.getFluidState(c).isEmpty();}
            @Override public boolean bed(BlockPos c) {return level.getFluidState(c).isEmpty()&&level.getBlockState(c).isFaceSturdy(level,c,Direction.UP);}
            @Override public boolean springing(BlockPos c) {
                return springs!=null&&level.getBiome(c).is(org.realisticworldgen.fabric.WorldgenContent.HOT_SPRINGS_BIOME)
                        &&springs.bathing(c.getX()+.5,c.getZ()+.5,c.getY()+.5);
            }
            @Override public boolean geyserNear(BlockPos c) {
                for(var p:BlockPos.betweenClosed(c.offset(-GEYSER_CLEAR,-2,-GEYSER_CLEAR),c.offset(GEYSER_CLEAR,3,GEYSER_CLEAR)))
                    if(level.getBlockState(p).getBlock() instanceof org.realisticworldgen.fabric.GeyserVentBlock) return true;
                return false;
            }
        };
    }
    /** A cell a monkey can stand in on dry ground: free of collision and fluid over firm ground that is not fire or magma. */
    public static boolean groundCell(LevelReader level,BlockPos cell) {
        var state=level.getBlockState(cell);
        if(!state.getCollisionShape(level,cell).isEmpty()||!level.getFluidState(cell).isEmpty()||state.is(Blocks.FIRE)||state.is(Blocks.SOUL_FIRE)) return false;
        var below=cell.below();
        var under=level.getBlockState(below);
        return level.getFluidState(below).isEmpty()&&!under.is(Blocks.MAGMA_BLOCK)&&under.isFaceSturdy(level,below,Direction.UP);
    }
    /** Snow under the feet: a snow layer in the cell or snow on top of the block below. */
    public static boolean snowyGround(LevelReader level,BlockPos cell) {
        var here=level.getBlockState(cell);
        if(here.is(Blocks.SNOW)) return true;
        var under=level.getBlockState(cell.below());
        return under.is(Blocks.SNOW_BLOCK)||under.is(Blocks.POWDER_SNOW)||under.is(Blocks.SNOW);
    }

    // ---------------------------------------------------------------- synced state and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(BATHE,(byte)0);
        data.define(SNOW,(byte)0);
        data.define(SHAKE,(byte)0);
        data.define(SNOWBALL,(byte)0);
        data.define(DOING,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,0F);
        data.define(FLAGS,(byte)0);
    }
    private static byte pct(float v) {return (byte)Math.clamp(Math.round(v*100F),0,100);}
    private void sync(EntityDataAccessor<Byte> key,float value) {
        byte b=pct(value);
        if(entityData.get(key)!=b) entityData.set(key,b);
    }
    private void flag(int bit,boolean on) {
        byte now=entityData.get(FLAGS);
        byte next=(byte)(on?now|bit:now&~bit);
        if(next!=now) entityData.set(FLAGS,next);
    }
    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    /** 0..1: sat chest deep in the spring (eased over about a second), eyes half closed, steaming. */
    public float bathe() {return entityData.get(BATHE)/100F;}
    /** 0..1: the white cap on head and shoulders. */
    public float snow() {return entityData.get(SNOW)/100F;}
    /** 1 to 0 through a shake of the snow off. */
    public float shake() {return entityData.get(SHAKE)/100F;}
    /** 0..1 through a grooming bout. */
    public float groom() {return doing()==MobBehaviour.Doing.GROOM?Math.clamp(entityData.get(PHASE),0F,1F):0F;}
    public boolean huddle() {return (entityData.get(FLAGS)&HUDDLING)!=0;}
    /** 0..1: the size of the snowball in a juvenile's hands (0 none). */
    public float snowball() {return entityData.get(SNOWBALL)/100F;}
    public boolean alarm() {return (entityData.get(FLAGS)&ALARMED)!=0;}
    public boolean bathing() {return bathing;}
    public int alarmLeft() {return alarmLeft;}
    public Vec3 alarmFrom() {return alarmFrom;}
    public long born() {return born;}
    public void setBorn(long born) {this.born=born;}
    public boolean isLeader() {return leader==this||leader==null&&!isBaby();}
    public SnowMonkey leader() {return leader;}

    @Override public void setDoing(MobBehaviour.Doing doing) {entityData.set(DOING,(byte)doing.ordinal());}
    @Override public MobBehaviour.Doing doing() {return MobBehaviour.Doing.values()[Math.clamp(entityData.get(DOING),0,MobBehaviour.Doing.values().length-1)];}
    @Override public void setDoingPhase(float phase) {entityData.set(PHASE,phase);}

    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        float h=bathing?SIT_HEIGHT:HEIGHT;   // design 2.1: .6 x .8, sitting .6 x .6
        var adult=EntityDimensions.scalable(WIDTH,h).withEyeHeight(.65F*h/HEIGHT);
        return isBaby()?adult.scale(BABY_SCALE):adult;
    }

    // ---------------------------------------------------------------- the weather it sits in

    /** The surface air temperature at the monkey (C); read from the year at its block once every 40 ticks. */
    public double airC() {
        if(fixedAir) return air;
        if(level() instanceof ServerLevel server&&(Float.isNaN(air)||(tickCount+getId())%40==0)) {
            try {air=(float)FaunaClimate.at(server,blockPosition()).surfaceAirC();}
            catch(RuntimeException noModel) {air=0F;}
        }
        return Float.isNaN(air)?0:air;
    }
    private boolean fixedAir;
    /** Test hook: fix the air temperature by hand and stop reading the planet's. */
    public void fixAir(double airC) {air=(float)airC;fixedAir=true;}
    private Bath bathProbe;
    /** Test hook: read the bath from this instead of the level. */
    public void bathProbe(Bath probe) {bathProbe=probe;}
    private Boolean snowingOverride;
    /** Test hook: say whether it is snowing, instead of asking the weather. */
    public void forceSnowing(Boolean snowing) {snowingOverride=snowing;snowingHere=snowing!=null&&snowing;}
    private boolean snowingNow() {
        if(snowingOverride!=null) return snowingOverride;
        return snowing(level().isRaining(),level().canSeeSky(blockPosition()),airC());
    }
    boolean night() {return SmallFaunaStock.Rules.night(level().getDefaultClockTime());}
    private boolean still() {
        return getDeltaMovement().horizontalDistanceSqr()<.0004&&!getNavigation().isInProgress();
    }

    // ---------------------------------------------------------------- the troop

    /** Re-reads the troop within {@link #TROOP_READ} and elects its leader (every {@link #TROOP_EVERY} ticks, staggered by id). */
    public void readTroop() {
        var box=getBoundingBox().inflate(TROOP_READ,8,TROOP_READ);
        troop=level().getEntitiesOfClass(SnowMonkey.class,box,m->m!=this&&m.isAlive());
        var members=new ArrayList<Member>();
        members.add(new Member(getUUID(),!isBaby(),born));
        for(var m:troop) members.add(new Member(m.getUUID(),!m.isBaby(),m.born));
        var id=leaderOf(members);
        leader=null;
        if(id==null) return;
        if(id.equals(getUUID())) {leader=this;return;}
        for(var m:troop) if(m.getUUID().equals(id)) {leader=m;break;}
    }
    public List<SnowMonkey> troop() {return troop;}
    private boolean mateNear(double within) {
        for(var m:troop) if(m.isAlive()&&!m.bathing&&distanceToSqr(m)<=within*within) return true;
        return false;
    }
    private boolean mateGrooming() {
        for(var m:troop) if(m.isAlive()&&m.doing()==MobBehaviour.Doing.GROOM&&distanceToSqr(m)<=3.5*3.5) return true;
        return false;
    }

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(0,new FloatGoal(this) {
            @Override public boolean canUse() {return !bathing&&super.canUse();}
        });
        goalSelector.addGoal(1,new AlarmGoal());
        goalSelector.addGoal(2,new BathGoal());
        // First chance at a shared seat. A running troop huddle keeps its place.
        warmth=new SnowMonkeyWarmthGoal(this);
        goalSelector.addGoal(3,warmth);
        goalSelector.addGoal(3,new HuddleGoal(this,.9,TROOP_READ/2,1.2));
        goalSelector.addGoal(4,new SnowballGoal());
        goalSelector.addGoal(5,new GroomGoal(this,this,GROOM_MIN,GROOM_MAX,120,this::groomable) {
            @Override public boolean canUse() {
                return super.canUse()||mateGrooming()&&groomable()&&random.nextInt(10)==0;
            }
        });
        // BreedGoal reads its level as a ServerLevel in its constructor: always true in the game, not on the tests' plain level.
        if(level() instanceof ServerLevel) goalSelector.addGoal(6,new BreedGoal(this,1.0));
        goalSelector.addGoal(7,new TroopGoal());
        goalSelector.addGoal(8,new ForageGoal());
        goalSelector.addGoal(9,new LookAtPlayerGoal(this,Player.class,7));
        goalSelector.addGoal(10,new RandomLookAroundGoal(this));
    }
    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    void buildGoalsForTest() {registerGoals();}
    java.util.List<String> goalNames() {
        var out=new ArrayList<String>();
        for(var wrapped:goalSelector.getAvailableGoals()) {
            var type=wrapped.getGoal().getClass();
            out.add((type.isAnonymousClass()?type.getSuperclass():type).getSimpleName());
        }
        return out;
    }
    Goal goalOf(Class<?> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return wrapped.getGoal();
        return null;
    }
    private Spots.Env env() {return new Spots.LevelEnv(level());}
    private boolean groomable() {
        return !bathing&&!huddle()&&alarmLeft<=0&&!isInWater()&&mateNear(3.5)&&!ballRolling;
    }
    @Override public float chill() {return chill(airC(),night());}
    @Override public boolean canHuddle() {return !bathing&&!isInWater()&&alarmLeft<=0&&night();}
    @Override public void huddling(boolean on) {flag(HUDDLING,on);}
    void pairHuddle(boolean on) {
        flag(PAIRED|HUDDLING,on);
    }
    boolean freeForPair() {
        return canHuddle()&&!ballRolling&&bathe()==0&&!isInLove()&&doing()==MobBehaviour.Doing.IDLE
                &&mind().need()!=Mind.Need.SAFETY;
    }

    /** A walk to a loose spot with a point inside the cell (never the block's centre), through {@link Spots.Approach}. */
    abstract class Walk extends Goal {
        Spots.Approach approach;BlockPos cell;
        public BlockPos cell() {return cell;}
        public Spots.Approach approach() {return approach;}
        void aim(BlockPos target,double speed) {
            cell=target;
            var point=Spots.jitter(env(),target,random,WALK_JITTER,p->true);
            approach=Spots.approach(SnowMonkey.this,point,speed);
        }
        boolean walking() {return approach!=null&&approach.state()==Spots.State.MOVING;}
        void release() {
            if(cell!=null) Spots.Claims.of(level()).release(cell,claimKind(),getUUID());
            cell=null;approach=null;
        }
        byte claimKind() {return CLAIM_SPOT;}
    }

    /** Each listener retreats from its own position. Search outwards on the far side first,
     *  leaving the flanks open when the bank directly behind it is water or unsafe ground. */
    static BlockPos retreat(LevelReader level,Spots.Claims claims,UUID who,Vec3 feet,Vec3 threat,RandomSource random,long now) {
        Vec3 away=new Vec3(feet.x-threat.x,0,feet.z-threat.z).normalize();
        var centre=BlockPos.containing(feet.add(away.scale(MOVE_OFF_MIN*.75)));
        var terrain=new Spots.LevelEnv(level);
        var spot=Spots.choose(terrain,claims,CLAIM_SPOT,1,who,centre,10,2,random,c->{
            double x=c.getX()+.5-feet.x,z=c.getZ()+.5-feet.z;
            double distance=Math.sqrt(x*x+z*z);
            // Keep even the jittered point inside the escape distance band.
            return distance>=MOVE_OFF_MIN+STEP_MARGIN&&distance<=MOVE_OFF_MAX-STEP_MARGIN
                    &&x*away.x+z*away.z>=0&&SnowMonkeyWarmthGoal.safe(level,Vec3.atBottomCenterOf(c));
        },c->-c.distSqr(centre)*.04,1.5,now);
        if(spot!=null)return spot;
        // A short retreat on a cramped shelf is still better than running back towards the sprinter.
        return Spots.choose(terrain,claims,CLAIM_SPOT,1,who,BlockPos.containing(feet),5,2,random,c->{
            double x=c.getX()+.5-feet.x,z=c.getZ()+.5-feet.z;
            return x*x+z*z>=9&&(away.lengthSqr()==0||x*away.x+z*away.z>=STEP_MARGIN)
                    &&SnowMonkeyWarmthGoal.safe(level,Vec3.atBottomCenterOf(c));
        },c->-c.distSqr(centre)*.1,1.5,now);
    }

    /** A sprinting player within {@link #ALARM_AT}: bark, then the whole troop moves off. */
    public final class AlarmGoal extends Walk {
        public AlarmGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {return alarmLeft>0&&alarmFrom!=null;}
        @Override public boolean canContinueToUse() {return alarmLeft>0;}
        @Override public void start() {
            if(bathing) endBath();
            var target=retreat(level(),Spots.Claims.of(level()),getUUID(),position(),alarmFrom,random,level().getGameTime());
            if(target!=null) aim(target,1.5);
        }
        @Override public void tick() {
            if(approach!=null&&approach.state()==Spots.State.MOVING) approach.tick();
            if(alarmFrom!=null) getLookControl().setLookAt(alarmFrom.x,getEyeY(),alarmFrom.z);
        }
        @Override public void stop() {release();getNavigation().stop();}
    }

    /** Bathing: choose a cell of the spring's own water within {@link #BATH_REACH} (a loose one, its own, softmax over a scan), walk
     *  in, sit there for {@link #BATH_MIN} to {@link #BATH_MAX} ticks. Adults only; by day only; never the geyser. */
    public final class BathGoal extends Walk {
        private Bath bath;
        public BathGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override byte claimKind() {return CLAIM_BATH;}
        @Override public boolean canUse() {
            if(isBaby()||bathing||tickCount<nextBath||alarmLeft>0) return false;
            var probe=bathProbe!=null?bathProbe:level() instanceof ServerLevel server?bathOf(server):null;
            if(probe==null) return false;
            nextBath=tickCount+BATH_SEARCH;
            if(!wantsBath(airC(),snowingNow(),night())) return false;
            var found=findBath(probe);
            if(found==null) {nextBath=tickCount+BATH_BACKOFF;return false;}
            bath=probe;
            aim(found,.9);
            return true;
        }
        /** Recheck the three cells without repeating the spring model and vent search every tick. */
        private boolean hasSeat() {
            return cell!=null&&bath!=null&&level().hasChunkAt(cell)
                    &&bath.water(cell)&&bath.air(cell.above())&&bath.bed(cell.below());
        }
        @Override public boolean canContinueToUse() {
            if(alarmLeft>0||!hasSeat()) return false;
            if(bathing) return bathLeft>0;
            return walking();
        }
        @Override public void tick() {
            if(!hasSeat()) {stop();return;}
            if(!bathing) {
                if(approach.tick()==Spots.State.ARRIVED) startBath();
                else if(approach.state()==Spots.State.GAVE_UP) {nextBath=tickCount+BATH_BACKOFF;}
                return;
            }
            bathLeft--;
            getNavigation().stop();
            setDeltaMovement(getDeltaMovement().multiply(0,1,0));
        }
        @Override public void stop() {
            if(bathing) endBath();
            if(cell!=null) getNavigation().stop();
            bath=null;
            release();
        }
    }

    /** A cell for a bath: a scan from the monkey with a random start, a softmax pick and a claim of one, so a troop never all go to
     *  one cell. Null when nothing within {@link #BATH_REACH} is a bath. */
    public BlockPos findBath(Bath bath) {
        var from=blockPosition();
        return Spots.choose(env(),Spots.Claims.of(level()),CLAIM_BATH,1,getUUID(),from,BATH_REACH,3,random,bath::bathes,
                c->-Math.sqrt(c.distSqr(from))/6.0,1.5,level().getGameTime());
    }
    private void startBath() {
        bathing=true;
        refreshDimensions();
        bathLeft=rollBath(random);
        getNavigation().stop();
        setDoing(MobBehaviour.Doing.IDLE);
    }
    private void endBath() {
        bathing=false;
        refreshDimensions();
        bathLeft=0;
        nextBath=tickCount+BATH_SEARCH*3;
    }
    /** Test hook: sit down in the bath now. */
    public void sitInBath(int ticks) {bathing=true;bathLeft=ticks;refreshDimensions();}

    /** The troop: the leader goes on a trip to a loose spot now and then; the rest keep within {@link #FOLLOW_FAR} of it by aiming at
     *  their own place behind and beside it. */
    public final class TroopGoal extends Walk {
        public TroopGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(bathing||isBaby()&&leader==null||alarmLeft>0||isInWater()) return false;
            if(leader==null||leader==SnowMonkey.this) {
                if(tickCount<nextTrip) return false;
                nextTrip=tickCount+rollTrip(random);
                var from=blockPosition();
                var spot=Spots.choose(env(),Spots.Claims.of(level()),CLAIM_SPOT,1,getUUID(),from,TRIP_R,2,random,
                        c->c.distSqr(from)>=9&&groundCell(level(),c),c->0.0,1.5,level().getGameTime());
                if(spot==null) return false;
                aim(spot,.8);
                return true;
            }
            if(distanceToSqr(leader)<=FOLLOW_FAR*FOLLOW_FAR) return false;
            if(tickCount<nextTrip) return false;
            nextTrip=tickCount+20+random.nextInt(20);
            var heading=leader.getDeltaMovement();
            if(heading.horizontalDistanceSqr()<1e-4) heading=position().subtract(leader.position());
            var want=Spots.behind(getUUID(),leader.position(),heading,2.5,3.0);
            var near=BlockPos.containing(want);
            var spot=Spots.choose(env(),Spots.Claims.of(level()),CLAIM_SPOT,1,getUUID(),near,2,2,random,
                    c->groundCell(level(),c),c->0.0,1.0,level().getGameTime());
            if(spot==null) return false;
            aim(spot,1.0);
            return true;
        }
        @Override public boolean canContinueToUse() {return walking()&&alarmLeft<=0&&!bathing;}
        @Override public void tick() {approach.tick();}
        @Override public void stop() {release();getNavigation().stop();}
    }

    public boolean pickingBark() {return (entityData.get(FLAGS)&PICKING_BARK)!=0;}

    /** The monkey stays where it is. Only the near face of a log within arm's reach is of interest. */
    record Bark(BlockPos trunk,BlockState state,Vec3 face) {
        // The seated muzzle extends about seven model pixels, the reaching hand eight.
        boolean inReach(Vec3 feet) {
            double d=face.distanceToSqr(feet.x,face.y,feet.z);
            return d>=.46*.46&&d<=.54*.54&&Math.abs(face.y-(feet.y+.43))<.1;
        }
        boolean reachable(LevelReader level,Vec3 feet) {
            return inReach(feet)&&level.hasChunkAt(trunk)&&level.getBlockState(trunk)==state;
        }
    }
    static Bark barkBeside(LevelReader level,Vec3 feet) {
        var at=BlockPos.containing(feet);
        for(var d:Direction.Plane.HORIZONTAL) {
            var p=at.relative(d);
            if(!level.hasChunkAt(p)) continue;
            var state=level.getBlockState(p);
            if(!state.hasProperty(BlockStateProperties.AXIS)||state.getValue(BlockStateProperties.AXIS)!=Direction.Axis.Y) continue;
            var path=BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
            if(!path.endsWith("_log")||path.startsWith("stripped_")) continue;
            var face=new Vec3(d.getStepX()==0?feet.x:p.getX()+.5-.5*d.getStepX(),feet.y+.43,
                    d.getStepZ()==0?feet.z:p.getZ()+.5-.5*d.getStepZ());
            var bark=new Bark(p,state,face);
            if(face.y<p.getY()+1&&bark.inReach(feet)) return bark;
        }
        return null;
    }

    /** Cosmetic only. The picking motion shares the grooming pose, never a social grooming invitation. */
    public final class ForageGoal extends Goal {
        private int left,elapsed;
        private Bark bark;
        public ForageGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean settled() {
            return isAlive()&&onGround()&&!isInWater()&&!isPassenger()&&!isVehicle()&&getLeashData()==null
                    &&!bathing&&!huddle()&&!ballRolling&&alarmLeft<=0&&hurtTime==0;
        }
        @Override public boolean canUse() {
            if(tickCount<nextForage||!settled()) return false;
            nextForage=tickCount+100+random.nextInt(200);
            return random.nextInt(3)==0;
        }
        @Override public boolean canContinueToUse() {
            return left>0&&settled()&&entityData.get(DOING)==MobBehaviour.Doing.BROWSE.ordinal();
        }
        @Override public void start() {
            left=40+random.nextInt(40);elapsed=0;
            getNavigation().stop();
            bark=isBaby()?null:barkBeside(level(),position());
            flag(PICKING_BARK,bark!=null);
            setDoing(MobBehaviour.Doing.BROWSE);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            left--;elapsed++;
            if(bark!=null) {
                if(isBaby()||!bark.reachable(level(),position())) {stop();return;}
                var face=bark.face();
                getLookControl().setLookAt(face.x,face.y,face.z,30F,30F);
                if(elapsed%10==0&&level() instanceof ServerLevel server)
                    server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,bark.state()),
                            Mth.lerp(.1,face.x,getX()),face.y,Mth.lerp(.1,face.z,getZ()),2,.04,.04,.04,.015);
            } else if(left%10==0&&level() instanceof ServerLevel server) {
                var top=server.getBlockState(blockPosition());
                if(!top.is(Blocks.SNOW)) top=server.getBlockState(blockPosition().below());
                if(!top.isAir()) server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,top),getX(),getY()+.1,getZ(),3,.15,.05,.15,.04);
            }
        }
        @Override public void stop() {
            left=0;bark=null;flag(PICKING_BARK,false);
            if(doing()==MobBehaviour.Doing.BROWSE) setDoing(MobBehaviour.Doing.IDLE);
        }
    }

    /** A juvenile on snow: a snowball grows in its hands over {@link #BALL_TICKS}, it walks a few blocks pushing it, and drops it (the
     *  prop vanishes: no item, no block). */
    public final class SnowballGoal extends Walk {
        private int grow;
        public SnowballGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(!isBaby()||bathing||alarmLeft>0||isInWater()||tickCount<nextBall) return false;
            nextBall=tickCount+300+random.nextInt(600);
            if(!snowyGround(level(),blockPosition())) return false;
            var from=blockPosition();
            var spot=Spots.choose(env(),Spots.Claims.of(level()),CLAIM_SPOT,1,getUUID(),from,6,1,random,
                    c->c.distSqr(from)>=9&&groundCell(level(),c),c->0.0,1.5,level().getGameTime());
            if(spot==null) return false;
            aim(spot,.8);
            return true;
        }
        @Override public boolean canContinueToUse() {return alarmLeft<=0&&(grow<BALL_TICKS||walking());}
        @Override public void start() {grow=0;ballRolling=true;getNavigation().stop();}
        @Override public void tick() {
            if(grow<BALL_TICKS) {grow++;sync(SNOWBALL,grow/(float)BALL_TICKS);return;}
            approach.tick();
        }
        @Override public void stop() {grow=0;ballRolling=false;sync(SNOWBALL,0F);release();getNavigation().stop();}
    }

    // ---------------------------------------------------------------- the alarm

    /** A sprinting player within {@link #ALARM_AT} (or a mate's cry): bark, and the troop moves off. */
    public void raiseAlarm(Vec3 from,boolean bark) {
        long now=level().getGameTime();
        if(now<nextAlarm||alarmLeft>0) return;
        // A listener that ticks after the caller in this same tick must not rearm a tick earlier.
        alarmLeft=ALARM_TICKS;alarmFrom=from;nextAlarm=now+ALARM_COOL;
        if(warmth!=null) warmth.interrupt();
        if(bark) {
            level().playSound(null,getX(),getY(),getZ(),barkVoice(),net.minecraft.sounds.SoundSource.NEUTRAL,.6F,.95F+random.nextFloat()*.1F);
            for(var m:level().getEntitiesOfClass(SnowMonkey.class,getBoundingBox().inflate(ALARM_HEARD),m->m!=this&&m.isAlive()))
                m.raiseAlarm(from,false);
        }
    }

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        // SF2-61: bark picking shares the ease into the seated grooming posture.
        sitO=sit;
        sit+=Math.clamp(Math.max(bathe(),huddle()||grooming()||pickingBark()?1F:0F)-sit,-.1F,.1F);
        warmthO=warmthAmount;
        boolean paired=(entityData.get(FLAGS)&PAIRED)!=0;
        warmthAmount+=Math.clamp((paired?1F:0F)-warmthAmount,-.1F,.1F);
        if(level().isClientSide()) return;
        tickOwn();
    }
    private float sit,sitO,warmthAmount,warmthO;
    public float warmth(float partialTick) {return Mth.lerp(partialTick,warmthO,warmthAmount);}
    /** 0..1: how far it is sat down (eased over about ten ticks; bathing, huddling or grooming), and last tick's value. */
    public float sit() {return sit;}
    public float sitO() {return sitO;}
    /** True through a grooming bout (the render state's flag; {@link #groom()} is the bout's phase, which is 0 at both ends). */
    public boolean grooming() {return doing()==MobBehaviour.Doing.GROOM;}
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void tickOwn() {
        if((tickCount+getId())%TROOP_EVERY==0) readTroop();
        if((tickCount+getId())%10==0&&alarmLeft<=0&&level().getGameTime()>=nextAlarm) {
            // Filter before ranking so a quiet observer cannot mask a runner. nearest uses a strict radius.
            var runner=MobBehaviour.nearest(this,Math.nextUp(ALARM_AT),
                    e->e instanceof Player p&&p.isAlive()&&!p.isSpectator()&&alarmedBy(p.isSprinting(),distanceTo(p)));
            if(runner!=null)raiseAlarm(runner.position(),true);
        }
        if(alarmLeft>0) {
            alarmLeft--;
            setDoing(alarmLeft>0?MobBehaviour.Doing.ALARM:MobBehaviour.Doing.IDLE);
            flag(ALARMED,alarmLeft>0);
        }
        // The bath: eased in over about a second, out as fast; steam at the head once a second.
        int bathe=entityData.get(BATHE);
        int want=bathing?100:0;
        if(bathe!=want) entityData.set(BATHE,(byte)Math.clamp(bathe+(want>bathe?5:-5),0,100));
        if(bathing&&tickCount%STEAM_EVERY==0&&level() instanceof ServerLevel server)
            server.sendParticles(ParticleTypes.CLOUD,getX(),getEyeY(),getZ(),1,.1,.05,.1,.01);
        // The cap: rises only while it snows and the monkey is still; shaken off the moment it moves.
        if((tickCount+getId())%20==0||snowingOverride!=null) snowingHere=snowingNow();
        boolean still=still();
        // The cap is kept as a float here (a byte of percent would lose a 600th of a tick) and its percent is what is synced.
        if(shakesOff(snowCap,still)) {
            shakeLeft=SHAKE_TICKS;
            if(level() instanceof ServerLevel server)
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.SNOW.defaultBlockState()),getX(),getY()+.7,getZ(),
                        SHAKE_PARTICLES,.3,.2,.3,.05);
            snowCap=0F;
        } else snowCap=nextSnow(snowCap,snowingHere,still);
        sync(SNOW,snowCap);
        if(shakeLeft>0) {shakeLeft--;sync(SHAKE,shakeLeft/(float)SHAKE_TICKS);}
        // Coo to keep together: when it has strayed from its leader.
        if(tickCount>=nextCoo) {
            nextCoo=tickCount+300+random.nextInt(500);
            if(leader!=null&&leader!=this&&distanceToSqr(leader)>(FOLLOW_FAR*.8)*(FOLLOW_FAR*.8)&&!bathing)
                level().playSound(null,getX(),getY(),getZ(),cooVoice(),net.minecraft.sounds.SoundSource.NEUTRAL,.4F,.95F+random.nextFloat()*.1F);
        }
    }

    // ---------------------------------------------------------------- breeding, where it lives

    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.APPLE);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var young=FaunaTwoContent.SNOW_MONKEY.create(level,EntitySpawnReason.BREEDING);
        if(young!=null) young.born=level.getGameTime();
        return young;
    }
    /** The stock puts it down in a spring basin; an egg or a command may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<SnowMonkey> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }
    /** Its age comes from when it was put down (an adult is some days old), and a troop's juveniles from {@link #rollBaby}. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        int adults=0,babies=0;
        for(var m:level.getEntitiesOfClass(SnowMonkey.class,getBoundingBox().inflate(10,6,10),m->m!=this&&m.isAlive())) {
            if(m.isBaby()) babies++;else adults++;
        }
        boolean young=reason==EntitySpawnReason.NATURAL&&rollBaby(adults,babies,random);
        long now=level.getLevel().getGameTime();
        born=young?now:now-24000L*(5+random.nextInt(400));
        if(young) setAge(-24000);
        return super.finalizeSpawn(level,difficulty,reason,group);
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&goesWhenFar(stocked,SmallFaunaStock.persistent(this),server.getNearestPlayer(this,64)!=null)) {
            discard();
            return;
        }
        super.checkDespawn();
    }
    @Override public boolean removeWhenFarAway(double distance) {return false;}

    // ---------------------------------------------------------------- the voices (2.0.6): SF2-41b-i's

    /** HOOK ({@code snow_monkey.coo}): the contact call that keeps the troop together. */
    protected SoundEvent cooVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("snow_monkey","coo");}
    /** HOOK ({@code snow_monkey.bark}): the alarm bark. */
    protected SoundEvent barkVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("snow_monkey","bark");}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.SNOW_MONKEY_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.SNOW_MONKEY_DEATH;}
    @Override protected float getSoundVolume() {return .6F;}

    // ---------------------------------------------------------------- saved

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
        output.putLong("Born",born);
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        // Untagged residents also keep their original tails.
        freshCoat = false;
        super.readAdditionalSaveData(input);
        mind().load(input);
        born=input.getLongOr("Born",0L);
    }
}
