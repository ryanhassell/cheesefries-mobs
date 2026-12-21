package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BlowGoal;
import org.realisticworldgen.fabric.mob.BreathingHoleGoal;
import org.realisticworldgen.fabric.mob.CallGoal;
import org.realisticworldgen.fabric.mob.FollowLeaderGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.MoultRubGoal;
import org.realisticworldgen.fabric.mob.RefugeGoal;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.WildPrey;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.season.SeasonCalendar;

import java.util.List;
import java.util.function.Predicate;

/** MORE FAUNA MF-B11 (beluga.md 5 and 6). The white whale of the cold river mouth.
 *
 *  <p>THE SIGNATURE IS THE SUMMER MOUTH. A pod spawned at a river mouth in summer keeps it as home and drifts out to the ice edge when
 *  summer ends. In the shallows it SINGS in bouts (one starts, two or three answer), ROLLS on a gravel, sand or clay bed to moult (a
 *  yellowed one comes up white, {@link MoultRubGoal}), and bolts inshore from orcas into water an orca cannot enter
 *  ({@link RefugeGoal}), where it spyhops, head up, watching. The orca's harry ends the tick a beluga reaches water two deep or less
 *  ({@link #harriable}); a calf caught in deep water is taken.
 *
 *  <p>It NEVER ATTACKS: it has no attack goal and a hit only makes it flee. It drops nothing (the narwhal's empty pool). It eats herring
 *  and krill swarms through {@link FoodWeb} (wild prey only, {@link WildPrey}); nothing hunts it through the table.
 *
 *  <p>Between breaths a calm adult sometimes swims through a bubble ring. Only during that brief pass does
 *  {@link BelugaBubbleRingGoal} recheck the water ahead. The bubbles leave no blocks behind. */
public final class Beluga extends WaterAnimal implements Mind.Holder,BlowGoal.Rises,RefugeGoal.Warned,MobBehaviour.Keeps,
        MobBehaviour.Busy,FollowLeaderGoal.Follower,MoultRubGoal.Host {
    /** The render contract (beluga.md 9): the state the install animates. */
    public enum Work {IDLE,SWIM,FLEE,BLOW,DIVE,SING,RUB,FEED,SPYHOP}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Beluga.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Beluga.class,EntityDataSerializers.BYTE);
    /** Whether it has moulted this year (it comes up white; picks the skin). */
    private static final EntityDataAccessor<Boolean> MOULTED=SynchedEntityData.defineId(Beluga.class,EntityDataSerializers.BOOLEAN);
    /** A calf (its own box and skin). */
    private static final EntityDataAccessor<Boolean> CALF=SynchedEntityData.defineId(Beluga.class,EntityDataSerializers.BOOLEAN);

    /** Health, speed: a slow cruiser (3 to 9 km/h), short bursts faster (the flee's modifier). */
    public static final double STAND=24,SWIM_SPEED=1.0,SWIM_TOP=.2;
    /** A bull is the same type at this scale, one adult in two (beluga.md 3). */
    public static final double BULL_SCALE=1.12;
    /** The calf's box (L 24, .36 square: beluga.md 3). */
    public static final EntityDimensions CALF_BOX=EntityDimensions.scalable(.36F,.36F).withEyeHeight(.28F);
    /** The breath: down, rise, up, blows. A beluga is at the surface every 20 s or so. */
    public static final int DOWN=360,RISE_TICKS=40,UP=60,BLOWS=2,HOLE_LOOK=40;
    public static final double SURFACED=.2;
    /** The pod: how far mates count, how far a follower looks, how close it keeps, how long it holds a leader. */
    public static final double POD=16,BEHIND=3;
    public static final int LOYALTY=400;
    /** The song: length, cool-down, mates needed within {@link #POD}, how long a mate's start is news. */
    public static final int SONG_LENGTH=50,SONG_COOL=400,SONG_MATES=2,SONG_NEWS=60;
    /** The refuge: how far an orca is noticed, the deepest water that is refuge, how far it looks, how long it stays alert, the look
     *  period, and how long a warning stays fresh. */
    public static final double ALERT=24;
    public static final int REFUGE_DEPTH=2,REFUGE_REACH=24,REFUGE_CALM=400,REFUGE_LOOK=20,WARN_FRESH=200;
    /** Spyhop: a head-up of this many ticks every 100 to 160 while at the refuge with the threat in {@link #ALERT}. */
    public static final int SPYHOP_TICKS=40,SPYHOP_EVERY=100,SPYHOP_SPREAD=60;
    /** The summer tether: how far from the mouth the pod roams. */
    public static final double HOME_RANGE=40,HOME_SPREAD=10;
    /** A calf comes in one group in this many. */
    public static final int CALF_ONE_IN=3;
    /** The harry stops when the water is this deep or less. */
    public static final int HARRY_SHALLOW=2;
    /** SnapPrey: reach, and the meal's cool-down (a meal sates 900 to 1,500 ticks). */
    public static final double SNAP_REACH=1.4;
    public static final int SNAP_MIN=900,SNAP_MAX=1500;

    /** MF-V3: the song and the blow are the beluga's own events ({@code mob.beluga.trill}, {@code mob.beluga.blow}); null (silence) while the registry
     *  has not run, as in a unit test. */
    private static SoundEvent songSound() {return FaunaVoice.of("beluga","trill");}
    private static SoundEvent blowSound() {return FaunaVoice.of("beluga","blow");}

    private BlowGoal breath;
    private BreathingHoleGoal breathing;
    private RefugeGoal refuge;
    private static final int FEED_TICKS=12;
    private int ateAt=-FEED_TICKS;
    private boolean snapping;
    private FollowLeaderGoal follow;
    private BlockPos hole;
    private BlockPos home;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private Entity warnedBy;
    private int warnedAt=-1_000_000;
    private long singStart=Long.MIN_VALUE/2;
    private float singProgress=-1F,rubProgress=-1F;
    private int spyhopIn=SPYHOP_EVERY,spyhopFor,slowClock,podClock,iceClock,mothersClock;
    private List<Beluga> mates=List.of();
    private Beluga mother;
    private boolean ice,harriable=true;
    private SeasonCalendar.Season season=SeasonCalendar.Season.WINTER;
    private Mind mind;

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.BELUGA,random);return mind;}

    public Beluga(EntityType<? extends Beluga> type,Level level) {
        super(type,level);
        moveControl=new SwimControl<>(this,70,10,SwimControl.factor(SWIM_TOP,SWIM_SPEED),.1F);
        lookControl=new SwimControl.Look(this,10);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,STAND)
                .add(Attributes.MOVEMENT_SPEED,SWIM_SPEED)
                .add(Attributes.FOLLOW_RANGE,28);
    }
    @Override protected PathNavigation createNavigation(Level level) {return new WaterBoundPathNavigation(this,level);}

    // ---------------------------------------------------------------- the goals

    @Override protected void registerGoals() {
        // 0. The breath: the hole under ice in winter, the blow in open water. Under ice the blow stays off (the lid is ice) and the hole
        //    goal takes the animal; in open water the hole goal finds no ice and ends.
        breathing=new BreathingHoleGoal(this,1.0,HOLE_LOOK,DOWN,UP,surfacing->setWork(surfacing?Work.BLOW:Work.SWIM,1),blowSound());
        goalSelector.addGoal(0,breathing);
        breath=new BlowGoal(this,1.0,DOWN,RISE_TICKS,UP,BLOWS,SURFACED,ordinal->{},blowSound()) {
            @Override public boolean canUse() {return !underIce()&&super.canUse();}
            @Override public boolean canContinueToUse() {return !underIce()&&super.canContinueToUse();}
        };
        goalSelector.addGoal(0,breath);
        Minds.wire(this,mind(),goalSelector);
        // 1. The orca: run for water an orca cannot enter; the alarm spreads. Asks once in 20 ticks.
        refuge=new RefugeGoal(this,this,1.4,ALERT,REFUGE_DEPTH,REFUGE_REACH,REFUGE_CALM,
                e->Minds.ORCAS.test(e)||e==getLastHurtByMob()).every(REFUGE_LOOK);
        goalSelector.addGoal(1,refuge);
        // 2. The calf keeps her flank.
        goalSelector.addGoal(2,new FollowMotherGoal(this,this::motherOf,6,2,1.0,1.3)
                .recheckMother(adult->adult==motherOf()));
        // 3. Herring and krill; wild ones only.
        goalSelector.addGoal(3,new SnapPreyGoal(this,WildPrey::ok,SNAP_REACH,SNAP_MIN,SNAP_MAX,false) {
            @Override public void start() {super.start();snapping=true;}
            @Override public void stop() {snapping=false;super.stop();}
            @Override protected void eat(LivingEntity prey) {
                if(!accepts(prey)) return;
                super.eat(prey);
                ateAt=tickCount;
            }
        });
        // 4. The moult rub.
        goalSelector.addGoal(4,new MoultRubGoal(this,this));
        // 5. The song, in bouts: one starts, two or three answer (the chance is in wantsToSing).
        goalSelector.addGoal(5,new CallGoal(this,this::wantsToSing,SONG_LENGTH,SONG_COOL,1,songSound(),.8F,p->{
            if(p<0) {singProgress=-1F;return;}
            if(singProgress<0&&!level().isClientSide()) singStart=level().getGameTime();
            singProgress=p;
        }));
        // 6. The pod as a loose line.
        // A calf cannot guide the same adult whose shoulder it is trying to keep.
        follow=new FollowLeaderGoal(this,1.0,POD,BEHIND,LOYALTY).steady().adultLeaders();
        goalSelector.addGoal(6,follow);
        // 7. Play gives way to the entire pod routine. Only aimless wandering ranks below it.
        goalSelector.addGoal(7,new BelugaBubbleRingGoal(this));
        // Once the long follow settles, a calf can swim abreast instead of wandering off.
        goalSelector.addGoal(7,new BelugaFlankGoal(this));
        // 8. The wander, inside HOME_RANGE of the summer mouth while it has one.
        goalSelector.addGoal(8,new RandomSwimmingGoal(this,1.0,40) {
            @Override protected Vec3 getPosition() {
                var at=homePoint();
                return at!=null?at:super.getPosition();
            }
        });
    }
    @Override public BlowGoal blowGoal() {return breath;}
    @Override public LivingEntity leader() {return follow==null?null:follow.leader();}

    // The snap cooldown is 900 to 1500 ticks and includes missed lunges. Only a meal animates a bite.
    private boolean feeding() {return tickCount-ateAt<FEED_TICKS;}
    boolean freeToPlay() {
        if(!isAlive()||isBaby()||isPassenger()||isVehicle()||!isUnderWater()||!isInWater()
                ||getAirSupply()<getMaxAirSupply()||hurtTime>0||getLastHurtByMob()!=null
                ||alarmed()||mind().fear()>=.3F||spyhopFor>0||feeding()||singProgress>=0||rubProgress>=0
                ||breath.breath()!=BlowGoal.Breath.DOWN||breathing.hole()!=null) return false;
        if(home!=null&&position().distanceToSqr(Vec3.atCenterOf(home))>HOME_RANGE*HOME_RANGE) return false;
        for(var mate:mates) if(mate.isAlive()&&mate.isBaby()) return false;
        return true;
    }

    /** A point near the summer mouth when the animal has strayed past {@link #HOME_RANGE} of it; null otherwise. Through
     *  {@link LooseSpots#point} so a pod does not gather on one block. */
    private Vec3 homePoint() {
        if(home==null||position().distanceToSqr(Vec3.atCenterOf(home))<=HOME_RANGE*HOME_RANGE) return null;
        return LooseSpots.point(home,home.getY(),getRandom(),HOME_SPREAD);
    }
    /** Whether the block above the water over it is ice (a cached read, once in 20 ticks): the blow stays off under a sheet. */
    private boolean underIce() {
        if(level().isClientSide()) return false;
        if(--iceClock<=0) {
            iceClock=MobBehaviour.SEARCH_EVERY;
            var lid=BreathingHoleGoal.lid(level(),blockPosition());
            ice=lid!=null&&level().getBlockState(lid).is(net.minecraft.tags.BlockTags.ICE);
        }
        return ice;
    }
    /** The adult it follows (a calf): the nearest adult mate, found on the pod's clock. */
    Beluga motherOf() {
        if(!isBaby()||isPassenger()||isLeashed())return null;
        if(mother!=null&&adultMate(mother)&&distanceToSqr(mother)<48*48)return mother;
        mother=null;
        double best=POD*POD;
        for(var mate:mates)if(adultMate(mate)) {
            double d=distanceToSqr(mate);
            if(d<best) {mother=mate;best=d;}
        }
        return mother;
    }

    private boolean adultMate(Beluga mate) {
        return mate.level()==level()&&mate.isAlive()&&!mate.isBaby()&&!mate.isPassenger()&&mate.leader()!=this;
    }

    boolean calmForFlank() {
        return isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&!isLeashed()&&isInWater()&&isUnderWater()
                &&getScale()>=.99F&&getScale()<=1.13F&&hurtTime==0&&getLastHurtByMob()==null&&getTarget()==null
                &&!snapping&&!alarmed()&&mind().threat()==null&&mind().fear()<.3F&&singProgress<0&&rubProgress<0&&freeToRub()
                &&(home==null||position().distanceToSqr(Vec3.atCenterOf(home))<=HOME_RANGE*HOME_RANGE);
    }

    // ---------------------------------------------------------------- the song

    /** Whether it sings now (asked every 10 ticks by the {@link CallGoal}, which then always calls): the pod clause and the chance. */
    private boolean wantsToSing() {
        if(!canSing(mates.size(),alarmed(),isBaby())) return false;
        long now=level().getGameTime();
        boolean answering=false;
        for(var mate:mates) if(mate.sangRecently(now)) {answering=true;break;}
        return random.nextInt(songBound(answering,season==SeasonCalendar.Season.SUMMER))==0;
    }
    private boolean sangRecently(long now) {return singProgress>=0&&now-singStart<=SONG_NEWS;}
    /** The song needs {@link #SONG_MATES} or more pod mates within {@link #POD}, no alarm, and a grown animal. */
    public static boolean canSing(int mates,boolean alarmed,boolean calf) {
        return mates>=SONG_MATES&&!alarmed&&!calf;
    }
    /** The bound of the chance roll (one in this many each look): 2 when a mate began a song in the last {@link #SONG_NEWS} ticks (it
     *  answers at one in two), otherwise 8 at the summer mouth and 14 elsewhere. */
    public static int songBound(boolean answering,boolean summer) {return answering?2:summer?8:14;}
    /** Whether any mate began a song in the last {@link #SONG_NEWS} ticks. */
    public static boolean answering(long now,long... starts) {
        for(long start:starts) if(now-start>=0&&now-start<=SONG_NEWS) return true;
        return false;
    }

    // ---------------------------------------------------------------- the orca

    /** Whether an orca's harry may take it now: false in water {@link #HARRY_SHALLOW} deep or less (the refuge). Refreshed every 20
     *  ticks from its own column. */
    public boolean harriable() {return harriable;}
    /** Pure: deeper than the refuge. */
    public static boolean harriable(int waterDepth) {return waterDepth>HARRY_SHALLOW;}
    /** The orca's quarry test: a wild beluga that has not reached the shallows. */
    public static boolean quarry(LivingEntity living) {
        return living instanceof Beluga b&&b.harriable()&&WildPrey.ok(b);
    }
    /** Water cells in the column through {@code pos} (it included), counted down then up to {@code cap}. */
    public static int columnDepth(Predicate<BlockPos> water,BlockPos pos,int cap) {
        int depth=0;
        for(int n=0;n<cap&&water.test(pos.below(n));n++) depth++;
        for(int n=1;n<cap&&water.test(pos.above(n));n++) depth++;
        return depth;
    }
    /** A test seam: set the cached flag. */
    void setHarriable(boolean harriable) {this.harriable=harriable;}

    @Override public void warn(Entity threat) {warnedBy=threat;warnedAt=tickCount;}
    @Override public Entity warnedOf() {return warnedBy!=null&&tickCount-warnedAt<WARN_FRESH?warnedBy:null;}

    // ---------------------------------------------------------------- Busy, Keeps, Host

    @Override public void setDoing(MobBehaviour.Doing next) {doing=next;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {}
    @Override public BlockPos kept() {return hole;}
    @Override public void keep(BlockPos pos) {hole=pos;}
    @Override public boolean moulted() {return entityData.get(MOULTED);}
    @Override public void setMoulted(boolean moulted) {entityData.set(MOULTED,moulted);}
    @Override public SeasonCalendar.Season season() {return season;}
    @Override public boolean alarmed() {return doing==MobBehaviour.Doing.ALARM||warnedOf()!=null;}
    @Override public boolean calf() {return isBaby();}
    @Override public boolean freeToRub() {
        return !feeding()&&spyhopFor<=0&&breath.breath()==BlowGoal.Breath.DOWN
                &&!breathing.surfacing()&&breathing.hole()==null&&getAirSupply()>=getMaxAirSupply();
    }
    @Override public void rubbing(float progress) {rubProgress=progress;}
    /** A test seam: the season the animal reads. */
    void setSeason(SeasonCalendar.Season season) {this.season=season;}

    // ---------------------------------------------------------------- state

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.IDLE.ordinal());
        data.define(PHASE,(byte)0);
        data.define(MOULTED,false);
        data.define(CALF,false);
    }
    public Work working() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public float phase() {return entityData.get(PHASE)/100F;}
    private void setWork(Work next,float phase) {
        if(working()!=next) {
            // MF-V3: a soft burst of clicks as a take begins (FEED is shown for the 12 ticks after the snap).
            if(next==Work.FEED&&!level().isClientSide()) FaunaVoice.say(this,"beluga","click",1F);
            entityData.set(WORK,(byte)next.ordinal());
        }
        byte hundredths=(byte)Math.clamp(Math.round(phase*100),0,100);
        if(entityData.get(PHASE)!=hundredths) entityData.set(PHASE,hundredths);
    }
    /** The summer mouth it keeps, or null. */
    public BlockPos home() {return home;}
    public boolean bull() {return !isBaby()&&getScale()>1.05F;}
    @Override public boolean isBaby() {return entityData.get(CALF);}
    public void setCalf(boolean calf) {entityData.set(CALF,calf);refreshDimensions();}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(CALF.equals(key)) refreshDimensions();
    }
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        return isBaby()?CALF_BOX:super.getDefaultDimensions(pose);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        if(--podClock<=0) {
            podClock=MobBehaviour.SEARCH_EVERY;
            mates=level().getEntitiesOfClass(Beluga.class,getBoundingBox().inflate(POD),b->b!=this&&b.isAlive());
            var level=level();
            harriable=harriable(columnDepth(p->level.getFluidState(p).is(FluidTags.WATER),blockPosition(),4));
        }
        if(--slowClock<=0) {
            slowClock=200;
            season=Seasons.season(level(),blockPosition());
            setMoulted(MoultRubGoal.nextMoulted(moulted(),season));
            if(season!=SeasonCalendar.Season.SUMMER) home=null;
        }
        spyhop();
        updateWork();
        // MF-V3: the alarm squeal, once, as an orca is first seen (the alarm flips on) and at most once per SQUEAL_GAP ticks.
        boolean alarmedNow=alarmed();
        if(squealNow(wasAlarmed,alarmedNow,tickCount,squealedAt)) {
            squealedAt=tickCount;
            FaunaVoice.say(this,"beluga",squealPart(isBaby()),1F);
        }
        wasAlarmed=alarmedNow;
    }

    // ---------------------------------------------------------------- voices (MF-V3, beluga.md 8)

    /** Ticks between two alarm squeals of one animal. */
    public static final int SQUEAL_GAP=200;
    private boolean wasAlarmed;
    private long squealedAt=-SQUEAL_GAP;
    /** Pure: the squeal sounds on the tick the alarm turns on, and not again within {@link #SQUEAL_GAP} ticks. */
    public static boolean squealNow(boolean wasAlarmed,boolean alarmed,long now,long last) {
        return alarmed&&!wasAlarmed&&now-last>=SQUEAL_GAP;
    }
    /** Pure: the part of the alarm's event: a calf has its own call (never the adult's pitched up). */
    public static String squealPart(boolean calf) {return calf?"calf.squeak":"squeal";}
    /** Pure: the idle voice, or null. A grown beluga whistles to its pod (one or more mates within {@link #POD}) when it is calm and not singing;
     *  a calf calls in its own voice whenever it is calm. */
    public static String ambientPart(boolean calf,int mates,boolean alarmed,boolean singing) {
        if(alarmed||singing) return null;
        if(calf) return "calf.squeak";
        return mates>=1?"whistle":null;
    }
    @Override protected SoundEvent getAmbientSound() {
        if(level().isClientSide()) return null;
        String part=ambientPart(isBaby(),mates.size(),alarmed(),singProgress>=0);
        return part==null?null:FaunaVoice.of("beluga",part);
    }
    /** A pod's whistles are an occasional thing: roughly one in a quarter minute (the default is four times as often). */
    @Override public int getAmbientSoundInterval() {return 240;}
    @Override protected SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {return FaunaVoice.of("beluga",squealPart(isBaby()));}
    @Override protected SoundEvent getDeathSound() {return FaunaVoice.of("beluga",squealPart(isBaby()));}
    /** At the refuge with the threat in reach: every 100 to 160 ticks lift head and chest out for {@link #SPYHOP_TICKS}. */
    private void spyhop() {
        if(spyhopFor>0) {spyhopFor--;return;}
        var threat=refuge==null?null:refuge.threat();
        if(doing!=MobBehaviour.Doing.ALARM||threat==null||harriable||threat.distanceToSqr(this)>ALERT*ALERT) return;
        if(--spyhopIn>0) return;
        spyhopIn=SPYHOP_EVERY+random.nextInt(SPYHOP_SPREAD+1);
        spyhopFor=SPYHOP_TICKS;
    }
    private void updateWork() {
        Work work=Work.SWIM;float phase=(float)Math.min(1,getDeltaMovement().length()*5);
        if(spyhopFor>0) {work=Work.SPYHOP;phase=1-spyhopFor/(float)SPYHOP_TICKS;}
        else if(doing==MobBehaviour.Doing.ALARM) {work=Work.FLEE;phase=1;}
        else if(singProgress>=0) {work=Work.SING;phase=singProgress;}
        else if(rubProgress>=0) {work=Work.RUB;phase=rubProgress;}
        else if(breath!=null&&breath.breath()!=BlowGoal.Breath.DOWN) {
            work=breath.breath()==BlowGoal.Breath.SOUNDING?Work.DIVE:Work.BLOW;phase=breath.progress();
        }
        else if(breathing!=null&&breathing.surfacing()) {work=Work.BLOW;phase=1;}
        else if(feeding()) {work=Work.FEED;phase=(tickCount-ateAt)/(float)FEED_TICKS;}
        else if(getDeltaMovement().lengthSqr()<1e-4) work=Work.IDLE;
        setWork(work,Math.clamp(phase,0,1));
    }

    // ---------------------------------------------------------------- spawning

    /** A calf comes in one group in {@link #CALF_ONE_IN}. */
    public static boolean groupHasCalf(RandomSource random) {return random.nextInt(CALF_ONE_IN)==0;}
    /** The calf of a group is its second animal, so the first (an adult) is the mother. */
    public static boolean calfAt(boolean groupHasCalf,int index) {return groupHasCalf&&index==1;}
    /** Whether the animal has moulted when it appears: summer, a third have (they roll over the season); spring none; autumn and winter
     *  all (they moulted last summer). */
    public static boolean moultedAtSpawn(SeasonCalendar.Season season,float roll) {
        return switch(season) {
            case SUMMER->roll<.33F;
            case SPRING->false;
            default->true;
        };
    }
    /** What a spawning group remembers. */
    private static final class Group implements SpawnGroupData {
        final boolean hasCalf;int count;
        Group(boolean hasCalf) {this.hasCalf=hasCalf;}
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        var group=data instanceof Group g?g:new Group(groupHasCalf(random));
        int index=group.count++;
        var made=super.finalizeSpawn(level,difficulty,reason,group);
        season=Seasons.season(level,blockPosition());
        if(calfAt(group.hasCalf,index)) setCalf(true);
        else if(random.nextBoolean()) {
            var scale=getAttribute(Attributes.SCALE);
            if(scale!=null) scale.setBaseValue(BULL_SCALE);
        }
        setMoulted(moultedAtSpawn(season,random.nextFloat()));
        var planet=MobSpawns.planet(level);
        if(season==SeasonCalendar.Season.SUMMER&&planet!=null&&BelugaContent.mouthColumn(planet,getBlockX(),getBlockZ())) home=blockPosition();
        return made;
    }

    /** R202. Water at the block, then the season's column rule ({@link BelugaContent#checkSpawnRules}). */
    public static boolean checkSpawnRules(EntityType<Beluga> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        return BelugaContent.checkSpawnRules(type,level,reason,pos,random);
    }

    // Vanilla biomes replace the model's estuary and ice fields. Keep the seasonal depth
    // at the final natural placement check, before finalizeSpawn initializes this pod.
    @Override public boolean checkSpawnRules(LevelAccessor level,EntitySpawnReason reason) {
        if(!super.checkSpawnRules(level,reason)) return false;
        if(!(level instanceof ServerLevel server)||!SchoolingWater.vanilla(server,reason)) return true;
        var pos=blockPosition();
        return vanillaDepth(server,pos,Seasons.season(server,pos));
    }

    static boolean vanillaDepth(ServerLevel level,BlockPos pos,SeasonCalendar.Season season) {
        if(!level.hasChunkAt(pos)) return false;
        return season==SeasonCalendar.Season.SUMMER
                ?SchoolingWater.depth(level,pos,BelugaContent.MOUTH_LEAST,BelugaContent.MOUTH_MOST)
                :SchoolingWater.atLeast(level,pos,BelugaContent.ICE_EDGE_LEAST);
    }

    // ---------------------------------------------------------------- the body

    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        SwimControl.swimUnderRoof(this,input,0);
    }
    @Override public boolean canBreatheUnderwater() {return true;}
    @Override public boolean isPushable() {return true;}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected float getSoundVolume() {return .7F;}

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Moulted",moulted());
        output.putBoolean("Calf",isBaby());
        mind().save(output);
        if(home!=null) {output.putInt("HomeX",home.getX());output.putInt("HomeY",home.getY());output.putInt("HomeZ",home.getZ());}
        if(hole!=null) {output.putInt("HoleX",hole.getX());output.putInt("HoleY",hole.getY());output.putInt("HoleZ",hole.getZ());}
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setMoulted(input.getBooleanOr("Moulted",false));
        setCalf(input.getBooleanOr("Calf",false));
        mind().load(input);
        int hx=input.getIntOr("HomeX",Integer.MIN_VALUE);
        home=hx==Integer.MIN_VALUE?null:new BlockPos(hx,input.getIntOr("HomeY",0),input.getIntOr("HomeZ",0));
        int ox=input.getIntOr("HoleX",Integer.MIN_VALUE);
        hole=ox==Integer.MIN_VALUE?null:new BlockPos(ox,input.getIntOr("HoleY",0),input.getIntOr("HoleZ",0));
    }
}
