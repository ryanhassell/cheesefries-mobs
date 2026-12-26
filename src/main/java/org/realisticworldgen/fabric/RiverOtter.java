package org.realisticworldgen.fabric;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.ChaseFishGoal;
import org.realisticworldgen.fabric.mob.DiveRhythm;
import org.realisticworldgen.fabric.mob.FollowLeaderGoal;
import org.realisticworldgen.fabric.mob.HaulOutGoal;
import org.realisticworldgen.fabric.mob.HoltGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.SlideGoal;
import org.realisticworldgen.fabric.mob.TakeToWaterGoal;
import org.realisticworldgen.planet.Year;

/** R365. THE RIVER OTTER, and it is deliberately NOT the sea otter of R296.
 *
 *  The two are one family and nothing else. R296's animal is a raft of kelp, a stone on its chest and a shell it is
 *  hammering; this one is a long-bodied hunter that runs a fish down under water, hauls it out onto a rock and eats it
 *  there, travels in a family, lives in a hole under a bank, and SLIDES down the same muddy bank over and over for no
 *  reason at all. Nothing is shared between them but the word otter -- different model, different gait, different
 *  goals, different water.
 *
 *  <h2>The slide is the animal (R302)</h2>
 *  {@link SlideGoal} brings the otter back to the same bank to slide into the water. The bank stays intact.
 *
 *  <h2>The rest of the animal</h2>
 *  {@link ChaseFishGoal} runs fish down and eats them on a kept perch, which drives shoals into the shallows where a
 *  player can take one (R302's interaction, and R335's side of the bargain with vanilla's fish).
 *  {@link HoltGoal} finds and marks a holt under a bank or a root and lies up in it by day.
 *  {@link FollowLeaderGoal} keeps the family together, because R365 says they fish in family groups and an otter on
 *  its own is a different and much duller animal. */
public final class RiverOtter extends Animal implements Mind.Holder,MobBehaviour.Busy,MobBehaviour.Keeps,
        org.realisticworldgen.fabric.mob.HomeGoal.Housed,org.realisticworldgen.fabric.mob.BreathGoal.Diver,MobBehaviour.Picky,FollowLeaderGoal.Follower {
    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(RiverOtter.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(RiverOtter.class,EntityDataSerializers.BYTE);

    /** How hungry it has to be to start a chase. An otter eats a seventh of its own weight a day and is therefore
     *  nearly always hungry, which is why this is high: fishing is what it does. ABUNDANCE 2.1 D: .80 (was .88), so a
     *  crayfish meal (.20) lands at exactly full and the gap between hunts is about 2.8 minutes. */
    public static final float HUNGRY=.80F;
    /** ABUNDANCE 2.1 D. How well fed it must be to lie up in the holt by day: split off {@link #HUNGRY} so lowering the
     *  hunger line does not move the resting rule (it was HUNGRY*.8 = .704). */
    public static final float REST_FED=.70F;
    /** ABUNDANCE 2.1 D. After swallowing a crayfish an otter leaves crayfish alone for two minutes (fish stay unlimited),
     *  and after a pinch for thirty seconds. */
    public static final int CRAYFISH_REST=2400;
    public static final int SHY_AFTER_PINCH=ChaseFishGoal.SHY_AFTER_PINCH;
    /** ABUNDANCE 2.1 D. A fresh spawn arrives with a belly of U(.6,.9), not starving (it was .5 for all). */
    public static final float SPAWN_FED_MIN=.6F,SPAWN_FED_MAX=.9F;
    static {
        // OTTER-SWIM 2.4: an otter never chases a pufferfish.
        ChaseFishGoal.alsoRequire((hunter,fish)->org.realisticworldgen.fabric.mob.OtterPrey.fairFish(fish));
        // SMALL FAUNA 2.0.3: and never a new fish the table does not list for it, or one too big for its mouth (a giant catfish).
        ChaseFishGoal.alsoRequire((hunter,fish)->org.realisticworldgen.fabric.fauna.FoodWeb.allows(hunter,fish));
    }
    /** What a fish is worth and what it burns a tick. A fish holds it for about four in-game hours. */
    public static final float WORTH_FISH=ChaseFishGoal.FISH_WORTH,BURN=.00006F;
    /** The normal midday holt window. Local winter moves the rest to night. */
    public static final float REST_FROM=.13F,REST_TO=.36F;

    private float fed=.5F;
    // RL-34. The parent which produced the litter remembers its youngest pup, never a live entity reference.
    private UUID pupId;

    public static boolean dependent(int age) {return age<AgeableMob.BABY_START_AGE/4;}

    /** Resolve a loaded family member only when bringing back a real catch.
     *  A saved lead still binds either otter while its holder is loading. */
    public RiverOtter pupForMeal() {
        if(pupId==null||!(level() instanceof ServerLevel server)||isBaby()||!isAlive()||housed||isNoAi()
                ||isPassenger()||isVehicle()||mayBeLeashed()||isOnFire()||hurtTime>0||breathing||mind().fear()>=.3F) return null;
        if(!(server.getEntity(pupId) instanceof RiverOtter pup)) return null;
        if(!dependent(pup.getAge())) {pupId=null;return null;}
        if(!pup.isAlive()||pup.isNoAi()||pup.isPassenger()||pup.isVehicle()||pup.mayBeLeashed()
                ||pup.isOnFire()||pup.hurtTime>0||pup.fed>=HUNGRY||pup.doing()!=MobBehaviour.Doing.IDLE
                ||!pup.freeToPlay()||pup.getAirSupply()<MAX_AIR/2+110) return null;
        return pup;
    }
    /** What a meal does to the belly, pure: fed rises by the worth handed over and tops out at full. */
    public static float feed(float fed,float worth) {return Math.min(1,fed+worth);}
    /** ABUNDANCE 2.1 D. The belly of a fresh spawn for a roll in [0,1): uniform over {@link #SPAWN_FED_MIN} to {@link #SPAWN_FED_MAX}. */
    public static float spawnFed(float roll) {return SPAWN_FED_MIN+Math.clamp(roll,0F,1F)*(SPAWN_FED_MAX-SPAWN_FED_MIN);}
    /** ABUNDANCE 2.1 D. Whether it refuses crayfish at game time {@code now}, the rest ending at {@code freeAt}. */
    public static boolean refusesCrayfish(long now,long freeAt) {return now<freeAt;}
    /** ABUNDANCE 2.1 D. When crayfish are free again after a meal: a crayfish meal starts a {@link #CRAYFISH_REST}, any
     *  other meal (a fish) leaves the rest as it was. */
    public static long restAfter(long now,long freeAt,boolean crayfishMeal) {return crayfishMeal?now+CRAYFISH_REST:freeAt;}
    /** ABUNDANCE 2.1 D. When crayfish are free again after a pinch: never earlier than it already was. */
    public static long shyUntil(long now,long freeAt,int ticks) {return Math.max(freeAt,now+ticks);}
    /** ABUNDANCE 2.1 D. Game time at which crayfish are on the menu again (saved as CrayfishFreeAt). */
    private long crayfishFreeAt;
    /** ABUNDANCE 2.1 D. Picky: it refuses a crayfish while it is resting from the last meal or from a pinch. Fish never. */
    @Override public boolean refuses(net.minecraft.world.entity.Entity prey) {
        return prey instanceof Crayfish&&restingFromCrayfish();
    }
    public boolean restingFromCrayfish() {
        return refusesCrayfish(level().getGameTime(),crayfishFreeAt);
    }
    /** A donated catch counts against the hunter's quota without feeding it. */
    public void provisionedCrayfish() {
        crayfishFreeAt=shyUntil(level().getGameTime(),crayfishFreeAt,CRAYFISH_REST);
    }
    @Override public void shy(net.minecraft.world.entity.Entity prey,int ticks) {
        if(!(prey instanceof Crayfish)) return;
        long now=level().getGameTime();
        boolean first=!refusesCrayfish(now,crayfishFreeAt);
        crayfishFreeAt=shyUntil(now,crayfishFreeAt,ticks);
        // ChaseFishGoal calls this after resistance, just before it releases the quarry.
        if(first&&ticks==SHY_AFTER_PINCH&&hunting()&&!isBaby()&&isAlive()&&getMainHandItem().isEmpty()
                &&level() instanceof ServerLevel server) server.broadcastEntityEvent(this,PINCHED);
    }
    private BlockPos chute,holt,perch;
    /** The fishing goal (set in registerGoals, which runs inside the Mob constructor: no initialiser here). */
    private ChaseFishGoal chasing;
    private FollowLeaderGoal follow;
    @Override public LivingEntity leader() {return follow==null?null:follow.leader();}
    RiverOtterPlayGoal play;
    RideCurrentGoal ride;
    /** R365, from play: "the river otters should do the same beehive like behavior". Whether it has gone INTO
     *  its holt: out of the world and not dead, which is the difference a smoke that watches animals has to be
     *  able to tell ({@link MobSmoke}). It is never saved, because an otter that is in is a tag in the holt and
     *  not an entity in the world. */
    private boolean housed;
    /** R433. What it knows, wants and fears ({@link Mind}): made on first asking, because the goals that read it are
     *  built inside the Mob constructor, before this class's own fields are. Server-side only in use; nothing the
     *  client draws reads it. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.RIVER_OTTER,random);return mind;}
    /** Client only. */
    public float swim,swimO,slide,slideO,chase,chaseO;
    public float bank,bankO;

    // One tracking event per failed take. No saved or continuously synced animation clock.
    private static final byte PINCHED=99;
    public static final int RECOIL_TICKS=10;
    private long pinchedAt=Long.MIN_VALUE;

    @Override public void handleEntityEvent(byte event) {
        if(event!=PINCHED) {super.handleEntityEvent(event);return;}
        long now=level().getGameTime();
        if(now<pinchedAt||now>=pinchedAt+RECOIL_TICKS) pinchedAt=now;
    }

    static boolean recoiling(long start,long now,MobBehaviour.Doing work) {
        return now>=start&&now<start+RECOIL_TICKS
                &&(work==MobBehaviour.Doing.CHASE||work==MobBehaviour.Doing.IDLE);
    }

    private boolean canRecoil(long now,MobBehaviour.Doing work) {
        return recoiling(pinchedAt,now,work)&&isAlive()&&!isBaby()&&!isPassenger()&&getMainHandItem().isEmpty();
    }

    public float recoilPhase(float partial) {
        if(pinchedAt==Long.MIN_VALUE) return 0;
        long now=level().getGameTime();
        return canRecoil(now,doing())?(now-pinchedAt+partial)/RECOIL_TICKS:0;
    }

    public RiverOtter(EntityType<? extends RiverOtter> type,Level level) {
        super(type,level);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,0);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER_BORDER,0);
        // OTTER-SWIM 2.1: a land step costs double, so a path that can go by water goes by water.
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WALKABLE,WALK_MALUS);
        // R349: vanilla's walk on land and a real swim in the water (SwimControl).
        moveControl=org.realisticworldgen.fabric.mob.SwimControl.amphibious(this,85,12,
                org.realisticworldgen.fabric.mob.SwimControl.factor(SWIM_TOP,.27));
        // OTTER-SWIM 2.1: vanilla's look control levels the pitch every tick, which is why it could never dive.
        lookControl=new org.realisticworldgen.fabric.mob.SwimControl.Look(this,10);
    }
    /** OTTER-SWIM 2.1. Plans through water in 3D and walks ashore (the walrus's and the sea otter's navigation). Not
     *  vanilla's ground navigation, whose {@code canFloat} sent every path along the top of the water. */
    @Override protected PathNavigation createNavigation(Level level) {return new AmphibiousPathNavigation(this,level);}
    /** The river's current does not push it about: it swims where it means to (the axolotl's, the crayfish's). */
    @Override public boolean isPushedByFluid() {return false;}
    /** OTTER-SWIM 2.1. The path cost of a plain land step. Water costs nothing (set above), so water is preferred. */
    public static final float WALK_MALUS=1F;
    /** OTTER-SWIM 2.1. The pace in the water, as the speed modifier a goal asks for (times {@link #SWIM_TOP} a tick):
     *  about .10 cruising, .18 following or hauling, .26 chasing, .31 fleeing. A vanilla cod makes about .10. */
    public static final double SPEED_CRUISE=.40,SPEED_FOLLOW=.7,SPEED_CHASE=1.0,SPEED_FLEE=1.2;
    /** R349. Its top speed in the water, blocks a tick at a goal's speed of one: quicker than the fish it chases, which
     *  vanilla's cod manage at about a tenth of a block a tick. */
    public static final double SWIM_TOP=.26;

    public static AttributeSupplier.Builder createAttributes() {
        // Quick, and quicker in water than the fish it is chasing: R365's hunt is a pursuit and a pursuit it lost
        // every time would be a different animal.
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,12.0)
                .add(Attributes.MOVEMENT_SPEED,.27)
                .add(Attributes.ATTACK_DAMAGE,3.0)
                .add(Attributes.FOLLOW_RANGE,24)
                .add(Attributes.STEP_HEIGHT,1.0);
    }

    @Override protected void registerGoals() {
        // R433: the panic this had only ever run AFTER a blow. A mind watches what it notices -- a family on the bank
        // stops and stands up to look at a player long before it goes -- and runs for the water, not just away.
        Minds.wire(this,mind(),goalSelector).wary(1,SPEED_FLEE,Minds.TO_WATER_DEEP).drink(6,1.0);
        // OTTER-SWIM 2.2: a dive has a clock. It comes up for air when its budget (30 to 60 s, 90 hunting) is spent or the
        // tank is half gone, breathes a few seconds at the top, and goes down again.
        goalSelector.addGoal(0,new org.realisticworldgen.fabric.mob.BreathGoal(this,this,SPEED_FOLLOW));
        // Courtship can interrupt play, but breath and escape always come first.
        goalSelector.addGoal(2,new net.minecraft.world.entity.ai.goal.BreedGoal(this,SPEED_FOLLOW));
        // A pup can take the last few steps to a fresh catch even inside normal following distance.
        goalSelector.addGoal(2,new org.realisticworldgen.fabric.mob.OtterPerchGoal(this));
        goalSelector.addGoal(2,new net.minecraft.world.entity.ai.goal.FollowParentGoal(this,SPEED_CHASE));
        // The slide comes before the fishing on purpose. R365: "for no reason but that it wants to" -- an otter that
        // only played when it had nothing better to do would never be seen playing.
        // OTTER-SWIM 2.3: it plays when it is fed and not fishing, and at most once in two minutes; the rest of the time
        // it is in the water.
        goalSelector.addGoal(2,new SlideGoal(this,this,kept(()->chute,p->chute=p),1.1)
                .gated(()->slideWanted(fed,hunting())&&freeToPlay()
                        &&(doing()==MobBehaviour.Doing.IDLE||doing()==MobBehaviour.Doing.SLIDE)
                        &&getAirSupply()>MAX_AIR/2+80,SLIDE_GAP));
        // OTTER-SWIM 2.4: the catch is the REAL item in its jaws; the worth is fed when it is swallowed, and a catch it
        // already holds is finished once it is calm (fear < .4), whatever its belly says.
        chasing=new ChaseFishGoal(this,this,kept(()->perch,p->perch=p),SPEED_CHASE,
                ()->fed<HUNGRY&&mind().fear()<.4F,()->mind().fear()<.4F,this::setSurfaceWanted,
                (meal,worth)->{
                    fed=feed(fed,worth);mind().ate(blockPosition(),worth);
                    crayfishFreeAt=restAfter(level().getGameTime(),crayfishFreeAt,meal.is(CrayfishContent.RAW_CRAYFISH));
                });
        goalSelector.addGoal(3,chasing);
        goalSelector.addGoal(4,new HoltGoal(this,this,kept(()->holt,p->{holt=p;if(p!=null) mind().shelterAt(p);}),1.0,this::resting));
        // R433: steady -- follows a leader that has gone on, rather than holding the otter still beside one that has not.
        follow=new FollowLeaderGoal(this,SPEED_FOLLOW,12,2.5,240).adultLeaders().steady();
        goalSelector.addGoal(5,follow);
        // OTTER-SWIM 2.3. Water first. A timed haul-out to rest and groom (the holt and the slide stay as they were).
        goalSelector.addGoal(6,new OtterHaulOut());
        goalSelector.addGoal(6,new OtterNightRest(this));
        // A pup can ask a nearby adult for a short swim before either wanders off.
        // Breath, flight, breeding, the chute, fishing and family travel all come first.
        play=new RiverOtterPlayGoal(this);
        goalSelector.addGoal(6,play);
        // Take a free swimming turn only after the family, air, escape and hunting goals have passed.
        ride=new RideCurrentGoal(this);
        goalSelector.addGoal(6,ride);
        // Swimming about is what it does (the walrus's pattern: a swimming goal that runs only in the water).
        goalSelector.addGoal(7,new RandomSwimmingGoal(this,SPEED_CRUISE,40) {
            @Override public boolean canUse() {return isInWater()&&activity().cruise(tickCount,getId())&&super.canUse();}
        });
        // On land it goes back to the water, unless it is resting at its holt.
        goalSelector.addGoal(8,new TakeToWaterGoal(this,.9,()->!resting()&&!housed));
        // And now and then it ambles along the bank: one in six hundred of the land stroll's chances.
        goalSelector.addGoal(9,new WaterAvoidingRandomStrollGoal(this,.6) {
            @Override public boolean canUse() {return !isInWater()&&RiverOtter.this.getRandom().nextInt(AMBLE_ONE_IN)==0&&super.canUse();}
        });
        // OTTER-SWIM 2.1: the look goals only above water; a look target re-pitches the head off the swim pitch.
        goalSelector.addGoal(10,new LookAtPlayerGoal(this,Player.class,8F) {
            @Override public boolean canUse() {return !isUnderWater()&&super.canUse();}
            @Override public boolean canContinueToUse() {return !isUnderWater()&&super.canContinueToUse();}
        });
        goalSelector.addGoal(11,new RandomLookAroundGoal(this) {
            @Override public boolean canUse() {return !isUnderWater()&&super.canUse();}
            @Override public boolean canContinueToUse() {return !isUnderWater()&&super.canContinueToUse();}
        });
    }
    private static MobBehaviour.Keeps kept(java.util.function.Supplier<BlockPos> get,java.util.function.Consumer<BlockPos> set) {
        return new MobBehaviour.Keeps() {
            @Override public BlockPos kept() {return get.get();}
            @Override public void keep(BlockPos pos) {set.accept(pos);}
        };
    }
    /** The otter's own kept place is its CHUTE, because that is the one a player comes looking for. */
    @Override public BlockPos kept() {return chute;}
    @Override public void keep(BlockPos pos) {chute=pos;}
    /** Where its slide is, for the census and for anything that wants to find a family's stretch of river. */
    public BlockPos chute() {return chute;}
    public BlockPos holt() {return holt;}
    @Override public BlockPos home() {return holt;}
    @Override public boolean homing() {return resting();}
    /** An otter goes home to sleep, never in a panic: what frightens it is answered in the water. */
    @Override public boolean hurried() {return false;}
    @Override public boolean housed() {return housed;}
    /** It has gone in: the holt keeps it from here. */
    public void goneHome(BlockPos at) {holt=at;housed=true;setDoing(MobBehaviour.Doing.DEN);}
    /** And out again, at the mouth, with its holt still its own. */
    public void cameOut(BlockPos at) {holt=at;housed=false;setDoing(MobBehaviour.Doing.IDLE);}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DOING,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,(byte)0);
    }
    @Override public MobBehaviour.Doing doing() {
        return MobBehaviour.Doing.values()[Math.clamp(entityData.get(DOING),(byte)0,
                (byte)(MobBehaviour.Doing.values().length-1))];
    }
    @Override public void setDoing(MobBehaviour.Doing doing) {if(doing()!=doing) entityData.set(DOING,(byte)doing.ordinal());}
    @Override public void setDoingPhase(float phase) {entityData.set(PHASE,(byte)Math.clamp((int)(phase*100),0,100));}
    public float phase() {return Math.clamp(entityData.get(PHASE)/100F,0,1);}

    private int rhythmTick=Integer.MIN_VALUE;
    private OtterRhythm rhythm;
    OtterRhythm activity() {
        if(rhythmTick!=tickCount||rhythm==null) {
            rhythm=OtterRhythm.at(level(),blockPosition());
            rhythmTick=tickCount;
        }
        return rhythm;
    }

    private boolean resting() {return fed>REST_FED&&activity()==OtterRhythm.REST;}

    boolean mayRestOnBank() {
        return OtterNightRest.willing(fed,isBaby(),freeToPlay(),getAirSupply());
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        fed=Math.max(0,fed-BURN);
        if(isInWater()) inWater++;
        // OTTER-SWIM 2.2: a dive starts the tick the eyes go under; it rolls its budget then.
        if(isUnderWater()) {
            if(!diving) {diving=true;underSince=tickCount;diveBudget=DiveRhythm.budget(random);}
        } else diving=false;
    }

    // ---------------------------------------------------------------- water first (OTTER-SWIM 2.3)

    /** The least gap between two slides: two minutes. */
    public static final int SLIDE_GAP=2400;
    /** It plays when it is well fed (above .6) and is not fishing. */
    public static final float SLIDE_FED=.6F;
    public static boolean slideWanted(float fed,boolean hunting) {return fed>SLIDE_FED&&!hunting;}
    /** A haul-out: every three minutes in the water at the soonest, twenty to thirty-five seconds out. */
    public static final int HAUL_AFTER=3600,STAY_LEAST=400,STAY_MOST=700;
    /** The land stroll's odds, on top of its own one in 120: one in 600 in all. */
    public static final int AMBLE_ONE_IN=5;
    /** Pure: whether it feels like coming out to rest and groom. Awake, not fishing, long enough in the water, and by
     *  daylight or at dusk. */
    public static boolean wantsHaulOut(boolean awake,boolean hunting,int ticksInWater,boolean light) {
        return awake&&!hunting&&ticksInWater>=HAUL_AFTER&&light;
    }
    /** Pure: the day from dawn (0) round to dawn (1): the light hours are the day itself and the dusk after it. */
    public static boolean daylit(float withinDay) {return withinDay<=.58F||withinDay>=.96F;}
    /** Pure: how long a haul-out lasts, from a draw of [0,1). */
    public static int stay(float draw) {return STAY_LEAST+(int)(draw*(STAY_MOST-STAY_LEAST+1));}
    /** Pure: what a place is worth to walk to (the walk target value the land strolls and the pathing read). Water 10, a
     *  dry bank with water beside it 3, other land 0 and never below it. */
    public static float walkValue(boolean water,boolean bankBesideWater) {return water?10F:bankBesideWater?3F:0F;}
    @Override public float getWalkTargetValue(BlockPos pos,net.minecraft.world.level.LevelReader level) {
        var chunk = level instanceof net.minecraft.server.level.WorldGenRegion region ? region.getCenter() : null;
        return bankValue(pos, chunk, p -> level.getFluidState(p).is(net.minecraft.tags.FluidTags.WATER));
    }

    // PathfinderMob also asks this during chunk generation. Neighbouring terrain may still be unfinished.
    // Unknown banks score zero, which keeps otherwise valid spawn positions eligible.
    static float bankValue(BlockPos pos, net.minecraft.world.level.ChunkPos chunk,
                           java.util.function.Predicate<BlockPos> water) {
        if (chunk != null && !chunk.equals(net.minecraft.world.level.ChunkPos.containing(pos))) return walkValue(false,false);
        if (water.test(pos)) return walkValue(true,false);
        for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var next = pos.relative(side);
            if (chunk != null && !chunk.equals(net.minecraft.world.level.ChunkPos.containing(next))) continue;
            if (water.test(next)) return walkValue(false,true);
        }
        return walkValue(false,false);
    }
    /** Ticks in the water since it last hauled out (not saved). */
    private int inWater;
    private BlockPos haulSpot;
    /** Awake outside the local holt hours. */
    private boolean awake() {return !resting()&&!housed;}
    /** Comes out of the water to lie on a rock or a log and groom, for twenty to thirty-five seconds. */
    private final class OtterHaulOut extends HaulOutGoal {
        OtterHaulOut() {super(RiverOtter.this,SPEED_FOLLOW,12,STAY_LEAST,20);}
        @Override protected boolean wantsToHaulOut() {
            return wantsHaulOut(awake(),hunting(),inWater,daylit(Year.withinDay(level().getDefaultClockTime())));
        }
        @Override protected int stayTicks() {return stay(getRandom().nextFloat());}
        // Its slide chute is its kept place; the haul-out spot must not overwrite it.
        @Override protected MobBehaviour.Keeps keeper() {return kept(()->haulSpot,p->haulSpot=p);}
        @Override public void start() {super.start();inWater=0;}
        @Override public void tick() {
            super.tick();
            if(hauledOut()) setDoing(MobBehaviour.Doing.GROOM);
        }
        @Override public void stop() {
            super.stop();
            if(doing()==MobBehaviour.Doing.GROOM) setDoing(MobBehaviour.Doing.IDLE);
        }
    }

    // ---------------------------------------------------------------- the dive (OTTER-SWIM 2.2)

    /** Four thousand eight hundred ticks of air (240 s: a real river otter's longest dive is about four minutes, which is
     *  the ceiling, not the habit -- {@link DiveRhythm} sets the habit). */
    public static final int MAX_AIR=4800;
    /** A tank refills fast at the top: an empty half-tank in sixty ticks (vanilla's is four a tick). */
    public static final int AIR_REFILL=40;
    /** Pure: the air after a tick at the surface. */
    public static int refill(int air,int max) {return Math.min(max,air+AIR_REFILL);}
    @Override public int getMaxAirSupply() {return MAX_AIR;}
    @Override protected int increaseAirSupply(int air) {return refill(air,getMaxAirSupply());}
    /** Set when the eyes go under; no initialisers (see {@code chasing}). */
    private boolean diving;
    private int underSince,diveBudget;
    @Override public int underSince() {return diving?underSince:-1;}
    @Override public int diveBudget() {return diveBudget;}
    @Override public boolean hunting() {return chasing!=null&&chasing.hunting();}
    @Override public void holdSurface(boolean hold) {breathing=hold;}
    private boolean breathing;
    boolean freeToPlay() {return (ride==null||!ride.busy())&&freeForLeisure();}
    boolean readyToRide() {
        boolean young=pupId!=null&&level() instanceof ServerLevel level
                &&level.getEntity(pupId) instanceof RiverOtter pup&&dependent(pup.getAge());
        return RideCurrentGoal.willing(fed,activity(),isBaby(),young,freeForLeisure(),getAirSupply());
    }
    private boolean freeForLeisure() {
        return !housed&&!resting()&&!surfaceWanted&&!breathing&&!hunting()
                &&getMainHandItem().isEmpty()&&!isInLove()&&getTarget()==null
                &&mind().fear()<.3F&&mind().need()!=Mind.Need.SAFETY&&mind().need()!=Mind.Need.THIRST;
    }

    /** Two banks. The pup watches for seven ticks before it copies each one. */
    public static float playBank(boolean pup,float phase) {
        float tick=phase*PLAY_TICKS-(pup?7:0);
        float distance=Math.min(Math.abs(tick-12),Math.abs(tick-30));
        float k=Math.clamp(1-distance/9F,0,1);
        return k*k*(3-2*k);
    }
    public static final int PLAY_TICKS=48;
    public static float easeBank(float current,float target) {
        return current+Math.clamp(target-current,-.19F,.19F);
    }

    private void ease() {
        swimO=swim;slideO=slide;chaseO=chase;
        var doing=doing();
        if(pinchedAt!=Long.MIN_VALUE&&!canRecoil(level().getGameTime(),doing)) pinchedAt=Long.MIN_VALUE;
        float wantSwim=isInWater()?1:0;
        float wantSlide=doing==MobBehaviour.Doing.SLIDE?1:0;
        float wantChase=doing==MobBehaviour.Doing.CHASE?1:0;
        swim+=(wantSwim-swim)*.18F;
        slide+=(wantSlide-slide)*.40F;
        chase+=(wantChase-chase)*.22F;
        bankO=bank;
        float target=doing==MobBehaviour.Doing.PLAY?playBank(isBaby(),phase()):0;
        bank=easeBank(bank,target);
    }

    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.BREEDING);
        org.realisticworldgen.fabric.mob.LandStock.inherit(this,other,child);
        if(child!=null) pupId=child.getUUID();
        return child;
    }
    @Override public boolean isFood(net.minecraft.world.item.ItemStack stack) {return otterFood(stack);}
    /** What a player can feed one: cod, salmon and (CRAYFISH 2.6) a raw crayfish, which is what it hunts. */
    public static boolean otterFood(net.minecraft.world.item.ItemStack stack) {
        return stack.is(net.minecraft.world.item.Items.COD)||stack.is(net.minecraft.world.item.Items.SALMON)||stack.is(CrayfishContent.RAW_CRAYFISH);
    }
    /** R433. FED BY A PLAYER'S HAND: remembered, as a friend it lets come much nearer than a stranger (Mind#fedBy). */
    @Override public net.minecraft.world.InteractionResult mobInteract(net.minecraft.world.entity.player.Player player,net.minecraft.world.InteractionHand hand) {
        boolean food=isFood(player.getItemInHand(hand));
        var result=super.mobInteract(player,hand);
        if(food&&result.consumesAction()&&!level().isClientSide()) mind().fedBy(this,player);
        return result;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
                                                  EntitySpawnReason reason,SpawnGroupData data) {
        // ABUNDANCE 2.1 D: a fresh spawn is not starving; a saved otter never comes through here (its Fed is read back).
        fed=spawnFed(random.nextFloat());
        return super.finalizeSpawn(level,difficulty,reason,data);
    }
    /** R398. A family keeps together by chirping, and the river otter now says so in its own voice, not a fox's. */
    /** R349. A RIVER OTTER SWIMS. Its own attributes say "quicker in water than the fish it is chasing"; under vanilla's water travel
     *  it made two thousandths of a block a tick when sent anywhere on water, measured in the smoke, so it lost
     *  every chase.
     *  The dolphin's travel ({@link org.realisticworldgen.fabric.mob.SwimControl#swim}). OTTER-SWIM 2.1: NEUTRAL under
     *  water (sink 0: it stays at the depth it swims to, no bob), and a surface hold only while {@link #holdsSurface()}. */
    @Override protected void travelInWater(net.minecraft.world.phys.Vec3 input,double gravity,boolean falling,double oldY) {
        org.realisticworldgen.fabric.mob.SwimControl.swimUnderRoof(this,input,SINK);
        if(!holdsSurface()) return;
        double top=org.realisticworldgen.fabric.mob.SwimControl.surfaceAbove(this,SURFACE_REACH);
        if(Double.isNaN(top)) return;
        var v=getDeltaMovement();
        setDeltaMovement(v.x,holdVelocity(v.y,getY(),holdTarget(top,getEyeHeight())),v.z);
    }
    /** OTTER-SWIM 2.1. Sink under water (none), how far the eyes stand out of the water at the surface hold, the hold's
     *  gain and clamp (SeaOtter's float), and how many blocks of water above it the surface is looked for. */
    public static final double SINK=0,EYE_OUT=.15,HOLD_GAIN=.3,HOLD_CLAMP=.08;
    public static final int SURFACE_REACH=4;
    /** The y its feet hold at the surface: the eyes {@link #EYE_OUT} above the top of the water. */
    public static double holdTarget(double surface,double eyeHeight) {return surface-(eyeHeight-EYE_OUT);}
    /** The hold's vertical velocity: half the old one plus a clamped pull toward the target. */
    public static double holdVelocity(double vy,double y,double target) {
        return vy*.5+Math.clamp((target-y)*HOLD_GAIN,-HOLD_CLAMP,HOLD_CLAMP);
    }
    /** Set by the goals that need the eyes out (OT-2's breath, OT-4's meal at the surface); false by default. */
    private boolean surfaceWanted;
    public void setSurfaceWanted(boolean wanted) {surfaceWanted=wanted;}
    /** Whether it holds itself at the top of the water: a goal wants it there, or it is idle with its eyes already out. */
    public boolean holdsSurface() {
        return surfaceWanted||breathing||(ride!=null&&ride.drifting())||holdsWhenIdle(isInWater(),isUnderWater(),getNavigation().isDone(),getMoveControl().hasWanted());
    }
    /** Pure: in the water, eyes already out of it, and going nowhere -- no path AND no goal steering through the move
     *  control. The chase steers through the move control only (it stops the navigation every tick in water), so a chase
     *  begun with the eyes out must not keep the hold: it would halve the velocity and pull up toward the surface against
     *  the dive to a fish below. SwimControl keeps its wanted position until it arrives, so the wanted flag is true for the
     *  whole chase. */
    public static boolean holdsWhenIdle(boolean inWater,boolean eyesUnder,boolean navDone,boolean steering) {
        return inWater&&!eyesUnder&&navDone&&!steering;
    }
    @Override protected SoundEvent getAmbientSound() {return AtmosphereContent.voice("river_otter","chirp");}
    @Override protected SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {return AtmosphereContent.voice("river_otter","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("river_otter","death");}
    @Override protected float getSoundVolume() {return isBaby()?.35F:.6F;}

    /** R202, R365. Rivers, lakes and their wooded banks, read from the planet model. */
    public static boolean checkSpawnRules(EntityType<RiverOtter> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        return MobSpawns.onOtterBank(level,pos);
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putFloat("Fed",fed);
        if(pupId!=null) output.store("OtterPup",UUIDUtil.CODEC,pupId);
        output.putLong("CrayfishFreeAt",crayfishFreeAt);
        put(output,"Chute",chute);put(output,"Holt",holt);put(output,"Perch",perch);
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        fed=input.getFloatOr("Fed",.5F);
        pupId=input.read("OtterPup",UUIDUtil.CODEC).orElse(null);
        crayfishFreeAt=input.getLongOr("CrayfishFreeAt",0L);
        chute=get(input,"Chute");holt=get(input,"Holt");perch=get(input,"Perch");
        mind().load(input);
    }
    private static void put(ValueOutput output,String name,BlockPos pos) {
        if(pos==null) return;
        output.putInt(name+"X",pos.getX());output.putInt(name+"Y",pos.getY());output.putInt(name+"Z",pos.getZ());
    }
    private static BlockPos get(ValueInput input,String name) {
        int x=input.getIntOr(name+"X",Integer.MIN_VALUE);
        return x==Integer.MIN_VALUE?null:new BlockPos(x,input.getIntOr(name+"Y",0),input.getIntOr(name+"Z",0));
    }
}
