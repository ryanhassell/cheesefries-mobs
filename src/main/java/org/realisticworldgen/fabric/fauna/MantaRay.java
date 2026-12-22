package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BreachGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.PatrolWaterGoal;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.SwimmerArc;
import org.realisticworldgen.fabric.mob.WildPrey;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.UUID;

/** MORE FAUNA MF-B12 (design/more-fauna/manta_ray.md 4 to 6, 9). THE REEF MANTA RAY: a 3.1-block-wide black and white diamond that
 *  glides over the coral, pauses for a small reef fish to inspect its wing, circles a swimmer, feeds at the surface from dusk to dawn in loops (through a
 *  krill swarm where there is one), and now and then leaps clear of the water and lands flat with a slap.
 *
 *  <h2>What is new here and what is not</h2>
 *  The glide (legs over the reef, coral stations, the curious circle, the bolt when hurt) is MF-G0d's {@link PatrolWaterGoal}, the
 *  leap is MF-G0d's {@link BreachGoal}; this class gives each its numbers ({@link #PATROL}, {@link #BREACH}) and adds the one goal that is
 *  the manta's own, {@link FeedGoal}: surface passes, a loop every two to four passes, 1 to 3 krill a pass, sated 6,000 ticks after six.
 *  It fears the orca through its {@link Minds#MANTA_RAY} profile (which senses every 20 ticks), and a pup also a reef shark.
 *
 *  <h2>Danger to players: none</h2>
 *  No sting, no attack goal, no attack attribute; a leap does no damage and no knockback. A hit makes it flee.
 *
 *  <h2>Render contract</h2>
 *  {@link #state()} (one synced byte, {@link State}), {@link #stateTicks()} (client: ticks in this state), {@link #individual()},
 *  {@link #pup()} and {@link #skin()} (from the UUID: chevrons by parity, black one in twelve). */
public final class MantaRay extends WaterAnimal implements Mind.Holder, SmallFauna, SwimmerArc.Observer {
    /** The whole of the animal, as the model sees it (design 9). */
    public enum State {IDLE,CRUISE,CIRCLE,FEED,LOOP,RISE,AIRBORNE,SPLASH,FLEE,STRANDED}
    /** The three skins: two belly-spot sets and the black morph. */
    public enum Skin {CHEVRON_A,CHEVRON_B,BLACK}
    static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(MantaRay.class,EntityDataSerializers.BYTE);
    static final EntityDataAccessor<Boolean> PUP=SynchedEntityData.defineId(MantaRay.class,EntityDataSerializers.BOOLEAN);

    /** The hitbox (design 3): 1.4 by .4 for the adult (the wings reach out of it), .65 by .2 for a pup, whose render scale is {@link #PUP_SCALE}. */
    public static final float WIDE=1.4F,TALL=.4F,EYES=.2F,PUP_WIDE=.65F,PUP_TALL=.2F,PUP_EYES=.1F;
    public static final double PUP_SCALE=.45;
    private static final EntityDimensions ADULT_BOX=EntityDimensions.scalable(WIDE,TALL).withEyeHeight(EYES);
    private static final EntityDimensions PUP_BOX=EntityDimensions.scalable(PUP_WIDE,PUP_TALL).withEyeHeight(PUP_EYES);

    /** Its pace: about .04 blocks a tick at a cruise, three times that in flight (design 5). */
    public static final double SWIM_SPEED=1.0,SWIM_TOP=.045;
    /** A turn of at most 4 degrees a tick in yaw: it banks round and never spins (A8). */
    public static final int TURN_YAW=4,TURN_PITCH=24;

    // ---------------------------------------------------------------- its numbers

    /** The glide over the reef (design 5, PatrolWaterGoal): legs 6 to 20 blocks within 32 of home, 2 to 8 over the bed, a 5 x 5 ring of
     *  water open round every point (the wings are 3 blocks), one leg in three ends over a coral block within 12 and holds 200 to 400
     *  ticks, and a swimmer within 12 is circled one time in four on a ring 4 to 6 out (two points, never under 3, 2,400 ticks' rest). */
    public static final PatrolWaterGoal.Patrol PATROL=PatrolWaterGoal.Patrol.of(LooseSpots.PATROL,LooseSpots.PATROL_CAPACITY,32)
            .legs(6,20,2,8).clearance(2).stations(LooseSpots.STATION,LooseSpots.STATION_CAPACITY,3,12).curious(12,4,2,2400);
    /** The leap (design 5, BreachGoal): the shared goal's flat landing, every 1,200 to 3,600 ticks, the core's apex 1.6 above the surface. */
    public static final BreachGoal.Breach BREACH=BreachGoal.Breach.flat().withApex(1.6);

    /** Feeding (design 5): a krill box every 20 ticks, 1 to 3 krill a pass, sated 6,000 ticks after six takes or after 2,400 ticks of
     *  plankton, passes of 8 to 14 blocks, a loop (30 to 40 ticks) every 2 to 4 passes. */
    public static final int SCAN_EVERY=20,SATED_TAKES=6,SATED_TICKS=6000,PLANKTON_TICKS=2400,LOOP_MIN=30,LOOP_MAX=40;
    public static final int PASS_MIN=8,PASS_MAX=14,LOOP_EVERY_MIN=2,LOOP_EVERY_MAX=4,PASS_TICKS=260,STRIKE_COOLDOWN=20;
    public static final double KRILL_BOX=16,KRILL_BOX_Y=8,TAKE_REACH=2.4,FEED_SPEED=1.25;
    /** A pup is spooked by a reef shark within this many blocks (a box, at most every {@link #SPOOK_EVERY} ticks). */
    public static final double SPOOK_RANGE=12;
    public static final int SPOOK_EVERY=40,SPLASH_TICKS=10;
    /** One group in four holds a pup, in water 4 to 8 deep or in a bay (the nursery). */
    public static final int PUP_ONE_IN=4,NURSERY_LEAST=4,NURSERY_MOST=8;

    // ---------------------------------------------------------------- pure rules (the tests read these)

    /** Who frightens it: an orca, adult or pup; and, for a pup only, a reef shark (design 6). */
    public static boolean fears(String threatPath,boolean pup) {
        return "orca".equals(threatPath)||pup&&"reef_shark".equals(threatPath);
    }
    /** The skin of the animal with this UUID: chevron set A or B by the parity of its low bit, and the black morph one in twelve. */
    public static Skin skinFor(UUID id) {
        long h=id.getMostSignificantBits()*0x9E3779B97F4A7C15L^id.getLeastSignificantBits()*0xBF58476D1CE4E5B9L;
        h^=h>>>31;h*=0x94D049BB133111EBL;h^=h>>>29;
        if(Math.floorMod(h,12L)==0) return Skin.BLACK;
        return (id.getLeastSignificantBits()&1L)==0?Skin.CHEVRON_A:Skin.CHEVRON_B;
    }
    /** The registry path of an entity's type ("orca", "reef_shark"). */
    static String pathOf(net.minecraft.world.entity.Entity e) {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
    }
    /** A number of its own, 0 to 1, from the UUID. */
    public static float individual(UUID id) {return (id.getLeastSignificantBits()&0xFFFFL)/65535F;}
    /** Whether the water at a spawn is a nursery for a pup: 4 to 8 deep, or a bioluminescent bay. */
    public static boolean nursery(int depth,boolean bay) {return bay||depth>=NURSERY_LEAST&&depth<=NURSERY_MOST;}
    /** Feeding hours: dusk through dawn (the clock {@code FaunaTwoRows.Gate.DUSK_OR_NIGHT} uses). */
    public static boolean feedingHours(long clock) {return FaunaTwoRows.Gate.twilightOrNight(clock);}
    /** The loop a manta turns after this many passes: every 2 to 4 ({@code roll} in [0,1)). */
    public static int passesPerLoop(float roll) {
        return LOOP_EVERY_MIN+(int)(Math.clamp(roll,0F,.999999F)*(LOOP_EVERY_MAX-LOOP_EVERY_MIN+1));
    }
    /** Whether a manta may take this swarm: wild (not named, not leashed), a swarm the tag lists it for, and one the food web lets it
     *  eat (which refuses a kept swarm, the manta being a discarder). */
    public static boolean mayTake(PathfinderMob hunter,SwarmEntity swarm) {
        return swarm.isAlive()&&swarm.count()>0&&swarm.isInWater()
                &&WildPrey.ok(swarm)&&swarm.takeableBy(hunter)&&FoodWeb.allows(hunter,swarm)
                &&hunter.hasLineOfSight(swarm);
    }

    /** What it has eaten: the satiety clock of design 5 and 6, pure. Six krill takes, or 2,400 ticks of plankton feeding, and it is sated for
     *  a quarter of a day. */
    public static final class Meal {
        private int takes,plankton;
        private long satedUntil=Long.MIN_VALUE;
        public boolean hungry(long now) {return now>=satedUntil;}
        /** A krill take; true when it was the sixth and the manta is now sated. */
        public boolean took(long now) {
            if(++takes<SATED_TAKES) return false;
            sate(now);return true;
        }
        /** One tick of plankton feeding; true when the feeding time is spent and the manta is now sated. */
        public boolean planktonTick(long now) {
            if(++plankton<PLANKTON_TICKS) return false;
            sate(now);return true;
        }
        public void sate(long now) {satedUntil=now+SATED_TICKS;takes=0;plankton=0;}
        public int takes() {return takes;}
        public long satedUntil() {return satedUntil;}
    }

    // ---------------------------------------------------------------- state

    private boolean stocked;
    private Mind mind;
    private final Meal meal=new Meal();
    private BreachGoal breach;
    private FeedGoal feed;
    private PatrolWaterGoal patrol;
    final MantaCleaningStation cleaning=new MantaCleaningStation();
    /** Ticks left of the 10-tick slap after a landing, ticks in the current state (client and server), the next spook look. */
    private int splashLeft,stateTicks,nextSpook;
    private State lastState=State.CRUISE;
    private Shore shore;
    private long spookedAt=Long.MIN_VALUE;

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.MANTA_RAY,random);return mind;}

    public MantaRay(EntityType<? extends MantaRay> type,Level level) {
        super(type,level);
        // A swim that goes where it is sent, at a glide, with a low turn rate; out of the water the control gives no push at all (a leap is ballistic).
        moveControl=new SwimControl<>(this,TURN_PITCH,TURN_YAW,SwimControl.factor(SWIM_TOP,SWIM_SPEED),0F);
        lookControl=new SwimControl.Look(this,10);
        nextSpook=random.nextInt(SPOOK_EVERY);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,30D).add(Attributes.MOVEMENT_SPEED,SWIM_SPEED).add(Attributes.FOLLOW_RANGE,24D);
    }
    @Override protected PathNavigation createNavigation(Level level) {return new WaterBoundPathNavigation(this,level);}

    @Override protected void registerGoals() {
        // A mind that watches for an orca every 20 ticks and sends it away through the water; the leap, the feed and the glide below it.
        Minds.wire(this,mind(),goalSelector).wary(1,3.0,Minds.AWAY_IN_WATER);
        breach=new BreachGoal(this,BREACH,this::onBreach);
        goalSelector.addGoal(2,breach);
        feed=new FeedGoal();
        goalSelector.addGoal(3,feed);
        patrol=new PatrolWaterGoal(this,PATROL,this::coral);
        goalSelector.addGoal(4,patrol);
    }
    private boolean coral(BlockPos pos) {
        var state=level().getBlockState(pos);
        return state.is(BlockTags.CORAL_BLOCKS)||state.is(BlockTags.CORALS)||state.is(BlockTags.WALL_CORALS);
    }
    private void onBreach(BreachGoal.Phase phase) {
        if(phase==BreachGoal.Phase.SPLASH) splashLeft=SPLASH_TICKS;
    }
    BreachGoal breachGoal() {return breach;}
    FeedGoal feedGoal() {return feed;}
    PatrolWaterGoal patrolGoal() {return patrol;}
    public Meal meal() {return meal;}

    // ---------------------------------------------------------------- synced data and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STATE,(byte)State.CRUISE.ordinal());
        data.define(PUP,false);
    }
    @Override public void onSyncedDataUpdated(net.minecraft.network.syncher.EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if(PUP.equals(accessor)) refreshDimensions();
    }
    public State state() {return State.values()[Math.clamp(entityData.get(STATE),(byte)0,(byte)(State.values().length-1))];}
    /** Ticks it has been in its current state (kept on both sides: the client reads the synced byte, the server writes it). */
    public int stateTicks() {return stateTicks;}
    private void setState(State next) {
        if(state()!=next) entityData.set(STATE,(byte)next.ordinal());
    }
    public boolean pup() {return entityData.get(PUP);}
    public void setPup(boolean pup) {
        if(pup()==pup) return;
        entityData.set(PUP,pup);
        refreshDimensions();
    }
    public Skin skin() {return skinFor(getUUID());}
    public float individual() {return individual(getUUID());}
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return pup()?PUP_BOX:ADULT_BOX;}

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}

    // ---------------------------------------------------------------- spawning

    /** Water over a warm reef or in a bay; an egg or a command may put it in any water. The stock places it by its own column and block rules. */
    public static boolean checkSpawnRules(EntityType<MantaRay> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.BUCKET) return level.getFluidState(pos).is(FluidTags.WATER);
        return MantaRayContent.inWarmReef(level,pos);
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData data) {
        var result=super.finalizeSpawn(level,difficulty,reason,data);
        // A pup is born in a nursery (shallow lagoon or bay), one animal in four, and never beside another pup: it has no mother (design 4).
        if(reason==EntitySpawnReason.NATURAL&&random.nextInt(PUP_ONE_IN)==0) {
            var at=blockPosition();
            boolean bay=org.realisticworldgen.fabric.mob.MobSpawns.inBioBay(level,at);
            int depth=org.realisticworldgen.fabric.mob.MobSpawns.waterDepth(level,at,NURSERY_MOST+1);
            if(nursery(depth,bay)&&level.getEntitiesOfClass(MantaRay.class,getBoundingBox().inflate(16),m->m!=this&&m.pup()).isEmpty()) setPup(true);
        }
        return result;
    }
    @Override public int getMaxSpawnClusterSize() {return 3;}

    // ---------------------------------------------------------------- the water

    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {SwimControl.swimUnderRoof(this,input,0);}
    @Override public boolean canBreatheUnderwater() {return true;}
    @Override public boolean isPushable() {return true;}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {return WildlifeSounds.MANTA_RAY_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.MANTA_RAY_DEATH;}

    // ---------------------------------------------------------------- the tick

    /** Whether it is afraid right now: its mind's fear, or a hit it is running from. */
    public boolean fleeing() {
        return mind().fear()>=.4F&&mind().threatAt()!=null;
    }
    /** Whether the leap is running (any phase but the wait). */
    public boolean breaching() {return breach!=null&&breach.phase()!=BreachGoal.Phase.WAIT;}

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            State now=state();
            if(now!=lastState) {lastState=now;stateTicks=0;} else stateTicks++;
            return;
        }
        serverStep();
        State now=state();
        if(now!=lastState) {lastState=now;stateTicks=0;} else stateTicks++;
    }

    /** One server tick of what is its own: the stranded flop, the pup's spook, the state byte. Package-private so a test drives it. */
    void serverStep() {
        if(splashLeft>0) splashLeft--;
        // The boat can cross a bar before the cached search expires.
        boolean riding=isPassenger();
        if(riding) shore=null;
        boolean stranded=!riding&&!isInWater()&&onGround()&&!breaching();
        if(stranded) flop();
        if(pup()&&!stranded) spook();
        setState(deriveState(stranded));
        cleaning.tick(this);
    }

    @Override public void onRemoval(Entity.RemovalReason reason) {
        cleaning.release();
        super.onRemoval(reason);
    }

    /** The state it is in, from what its goals are doing. */
    State deriveState(boolean stranded) {
        if(stranded) return State.STRANDED;
        if(breach!=null) switch(breach.phase()) {
            case RISE->{return State.RISE;}
            case AIRBORNE->{return State.AIRBORNE;}
            case SPLASH->{return State.SPLASH;}
            default->{}
        }
        if(splashLeft>0) return State.SPLASH;
        if(fleeing()||patrol!=null&&patrol.run()!=null&&patrol.run().phase()==PatrolWaterGoal.Phase.BOLT) return State.FLEE;
        if(feed!=null&&feed.active()) return feed.looping()?State.LOOP:State.FEED;
        if(patrol!=null&&patrol.run()!=null) {
            var phase=patrol.run().phase();
            if(phase==PatrolWaterGoal.Phase.HOLD) return State.IDLE;
            if(patrol.run().circling()) return State.CIRCLE;
        }
        return State.CRUISE;
    }
    /** One lookup at a patrol decision. Keep the same swimmer during the pass, without chasing them. */
    @Override public SwimmerArc observe(double reach) {
        if(horizontalCollision||fleeing()) return null;
        var player=level().getNearestPlayer(this,reach);
        if(player==null||!player.isInWater()) return null;
        return new SwimmerArc(player.position(),circleTurn(individual()),()->
                !horizontalCollision&&!fleeing()&&player.level()==level()&&player.isAlive()
                        &&!player.isSpectator()&&player.isInWater()?player.position():null);
    }

    /** Increasing Minecraft yaw turns right. The server and both rigs use the same handedness. */
    public static int circleTurn(float individual) {return individual<.5F?-1:1;}

    /** Out of the water on a bar: flop toward the nearest water, a hop every 8 ticks. The look for water is a bounded box read once in 20
     *  ticks, and only while stranded. */
    private void flop() {
        if(shore==null) shore=new Shore(this::waterIn);
        boolean hop=tickCount%8==0;
        var waterAt=shore.target(blockPosition(),level().getGameTime(),hop);
        if(!hop) return;
        double dx=0,dz=0;
        if(waterAt!=null) {
            dx=waterAt.getX()+.5-getX();dz=waterAt.getZ()+.5-getZ();
            double len=Math.sqrt(dx*dx+dz*dz);
            if(len>1e-4) {dx/=len;dz/=len;}
        } else {dx=random.nextDouble()*2-1;dz=random.nextDouble()*2-1;}
        setDeltaMovement(dx*.18,.22,dz*.18);
        setYRot((float)(Math.toDegrees(Math.atan2(dz,dx))-90));
        playSound(WildlifeSounds.MANTA_RAY_SWIM,.4F,.7F);
    }
    private Shore.Water waterIn(int x,int z) {
        var chunk=level().getChunkSource().getChunkNow(x,z);
        return chunk==null?null:p->chunk.getFluidState(p).is(FluidTags.WATER);
    }

    /** Keep only the destination between hops. A failed search has the same cooldown as a successful one. */
    static final class Shore {
        interface Water {boolean at(BlockPos pos);}
        interface Chunks {Water loaded(int x,int z);}
        private final Chunks sea;
        private long next=Long.MIN_VALUE;
        private BlockPos water;

        Shore(Chunks sea) {this.sea=sea;}

        BlockPos target(BlockPos here,long now,boolean hop) {
            if(now>=next) {
                next=now+20;
                water=nearest(here);
            } else if(hop&&water!=null&&!valid(here)) water=null;
            return hop?water:null;
        }

        private boolean valid(BlockPos here) {
            int dy=water.getY()-here.getY();
            if(Math.abs(water.getX()-here.getX())>8||Math.abs(water.getZ()-here.getZ())>8||dy< -2||dy>1) return false;
            var chunk=sea.loaded(water.getX()>>4,water.getZ()>>4);
            return chunk!=null&&chunk.at(water);
        }

        private BlockPos nearest(BlockPos here) {
            // Seventeen columns always span exactly two chunks per axis. Retain the original tie order.
            int west=(here.getX()-8)>>4,north=(here.getZ()-8)>>4;
            Water[] area={sea.loaded(west,north),sea.loaded(west,north+1),
                    sea.loaded(west+1,north),sea.loaded(west+1,north+1)};
            BlockPos best=null;
            int bestD=Integer.MAX_VALUE;
            var m=new BlockPos.MutableBlockPos();
            for(int dx=-8;dx<=8;dx++) for(int dz=-8;dz<=8;dz++) {
                int x=here.getX()+dx,z=here.getZ()+dz;
                var chunk=area[2*((x>>4)-west)+(z>>4)-north];
                if(chunk==null) continue;
                for(int dy=-2;dy<=1;dy++) {
                    int d=dx*dx+dz*dz+dy*dy;
                    if(d<bestD&&chunk.at(m.set(x,here.getY()+dy,z))) {bestD=d;best=m.immutable();}
                }
            }
            return best;
        }
    }

    /** A pup shies from a reef shark within 12, looked for in one box at most every 40 ticks: treated as a hit, so its mind and its patrol
     *  both take it away at a bolt. Never twice in 200 ticks. */
    private void spook() {
        if(--nextSpook>0) return;
        nextSpook=SPOOK_EVERY;
        long now=level().getGameTime();
        if(now-spookedAt<200) return;
        var sharks=level().getEntitiesOfClass(PathfinderMob.class,getBoundingBox().inflate(SPOOK_RANGE),
                e->e.isAlive()&&"reef_shark".equals(pathOf(e)));
        if(sharks.isEmpty()) return;
        spookedAt=now;
        setLastHurtByMob(sharks.get(0));
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Pup",pup());
        output.putLong("SatedUntil",meal.satedUntil()==Long.MIN_VALUE?0L:meal.satedUntil());
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        shore=null;
        setPup(input.getBooleanOr("Pup",false));
        long sated=input.getLongOr("SatedUntil",0L);
        if(sated>0) meal.sate(sated-SATED_TICKS);
        mind().load(input);
    }

    // ---------------------------------------------------------------- the feeding goal

    /** THE FEEDING PASS (design 5). From dusk to dawn, and by day one time in three when krill is in reach, it holds 1 to 2 below the surface
     *  with its fins unrolled and swims straight passes of 8 to 14 blocks, a loop (one back-flip in place, 30 to 40 ticks) every 2 to 4
     *  passes. A swarm in reach (one box every 20 ticks) becomes the pass's aim; each pass through it takes 1 to 3 krill. Six takes, or 2,400
     *  ticks of plankton, and it is sated for 6,000 ticks and ignores krill until then. Destinations are claimed through {@link LooseSpots}. */
    final class FeedGoal extends Goal {
        private boolean active,looping;
        private long nextScan;
        private int passes,loopAt,loopLeft,passAge,struckAt=-STRIKE_COOLDOWN;
        private Vec3 dest;
        private BlockPos claimed;
        private KrillSwarm swarm;
        /** Counted for the tests: krill boxes asked, krill taken. */
        int scans,krillTaken;

        FeedGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
            nextScan=Math.floorMod(getUUID().getLeastSignificantBits(),(long)SCAN_EVERY);
        }
        boolean active() {return active;}
        boolean looping() {return active&&looping;}
        KrillSwarm swarm() {return swarm;}

        /** Whether the krill box may be asked now: at most once in {@link #SCAN_EVERY} ticks. */
        boolean scanDue(long now) {
            if(now<nextScan) return false;
            nextScan=now+SCAN_EVERY;
            return true;
        }
        /** The nearest swarm in reach that it may take, or null. One box query: counted in {@link #scans}. */
        KrillSwarm scan() {
            scans++;
            if(!meal.hungry(level().getGameTime())) return null;
            var box=getBoundingBox().inflate(KRILL_BOX,KRILL_BOX_Y,KRILL_BOX);
            KrillSwarm best=null;double bestD=Double.MAX_VALUE;
            for(var k:level().getEntitiesOfClass(KrillSwarm.class,box,s->mayTake(MantaRay.this,s))) {
                double d=k.distanceToSqr(MantaRay.this);
                if(d<bestD) {bestD=d;best=k;}
            }
            return best;
        }

        @Override public boolean canUse() {
            long now=level().getGameTime();
            if(!isInWater()||isPassenger()||breaching()||fleeing()||!meal.hungry(now)) return false;
            if(!scanDue(now)) return false;
            var found=scan();
            boolean hours=feedingHours(level().getDefaultClockTime());
            // by night plankton alone is worth a surface pass; by day it takes krill within reach, and then one time in three
            if(hours?random.nextInt(3)!=0:found==null||random.nextInt(3)!=0) return false;
            swarm=found;
            return true;
        }
        @Override public boolean canContinueToUse() {
            if(!isInWater()||isPassenger()||breaching()||fleeing()) return false;
            long now=level().getGameTime();
            if(!meal.hungry(now)) return false;
            return feedingHours(level().getDefaultClockTime())||swarm!=null;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            active=true;looping=false;passes=0;loopAt=passesPerLoop(random.nextFloat());dest=null;passAge=0;
        }
        @Override public void stop() {
            active=false;looping=false;dest=null;swarm=null;
            release();
            getNavigation().stop();
        }
        private void release() {
            if(claimed!=null) {Spots.Claims.of(level()).release(claimed,LooseSpots.PATROL,getUUID());claimed=null;}
        }

        @Override public void tick() {
            long now=level().getGameTime();
            if(meal.planktonTick(now)) return; // the canContinueToUse above ends it next tick
            if(scanDue(now)) swarm=scan();
            if(looping) {
                // one back-flip in place: hold still while the model turns over
                getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
                if(--loopLeft<=0) {looping=false;passes=0;loopAt=passesPerLoop(random.nextFloat());dest=null;}
                return;
            }
            if(dest==null&&!beginPass()) {return;}
            passAge++;
            getMoveControl().setWantedPosition(dest.x,dest.y,dest.z,FEED_SPEED);
            if(swarm!=null&&swarm.isAlive()&&tickCount-struckAt>=STRIKE_COOLDOWN&&swarm.distanceToSqr(MantaRay.this)<=TAKE_REACH*TAKE_REACH) strike(swarm);
            if(position().distanceTo(dest)<=PatrolWaterGoal.ARRIVED||passAge>PASS_TICKS) {
                release();dest=null;
                if(++passes>=loopAt) {looping=true;loopLeft=LOOP_MIN+random.nextInt(LOOP_MAX-LOOP_MIN+1);}
            }
        }

        /** A pass through the swarm: 1 to 3 krill, the swarm bolts. At most once in {@link #STRIKE_COOLDOWN} ticks. Returns how many were taken. */
        int strike(KrillSwarm target) {
            if(target==null||!mayTake(MantaRay.this,target)||!meal.hungry(level().getGameTime())) return 0;
            struckAt=tickCount;
            int before=target.count();
            FoodWeb.ate(MantaRay.this,target);
            target.taken(MantaRay.this);
            int took=Math.max(0,before-(target.isAlive()?target.count():0));
            krillTaken+=took;
            mind().ate(blockPosition(),.25F);
            level().playSound(null,blockPosition(),WildlifeSounds.MANTA_RAY_SWIM,SoundSource.NEUTRAL,.35F,.8F);
            if(meal.took(level().getGameTime())||target==swarm&&!target.isAlive()) swarm=null;
            return took;
        }

        /** The next pass: toward the swarm if there is one, else 8 to 14 blocks along a claimed heading, 1 to 2 under the surface. */
        private boolean beginPass() {
            var sea=new PatrolWaterGoal.LevelSea(level());
            passAge=0;
            if(swarm!=null&&swarm.isAlive()&&swarm.isInWater()) {
                dest=surfacePoint(sea,swarm.getX(),swarm.getY(),swarm.getZ(),random.nextDouble(),true);
                if(dest!=null) return true;
            }
            var here=blockPosition();
            var cells=new ArrayList<BlockPos>();
            var cellDest=new java.util.HashMap<BlockPos,Vec3>();
            double base=random.nextDouble()*Math.PI*2;
            for(int k=0;k<8;k++) {
                double a=base+k*Math.PI/4+(random.nextDouble()-.5)*.4;
                double r=PASS_MIN+random.nextDouble()*(PASS_MAX-PASS_MIN);
                var cell=new BlockPos((int)Math.floor(getX()+Math.cos(a)*r),here.getY(),(int)Math.floor(getZ()+Math.sin(a)*r));
                var point=surfacePoint(sea,cell.getX()+.5,here.getY(),cell.getZ()+.5,random.nextDouble(),false);
                if(point!=null) {cells.add(cell);cellDest.put(cell,point);}
            }
            var claims=Spots.Claims.of(level());
            var got=LooseSpots.pickClaimed(random,cells,claims,LooseSpots.PATROL,LooseSpots.PATROL_CAPACITY,getUUID(),c->0,1,level().getGameTime());
            if(got==null) return false;
            claimed=got;
            dest=cellDest.get(got);
            return dest!=null;
        }
        /** A point 1 to 2 under the surface of the column at x,z (the box top, so the fins break the surface a little less than a block under),
         *  null unless the water there is at least 3 deep and the 5 x 5 ring is open at that height. A krill aim may be shallower than that. */
        Vec3 surfacePoint(PatrolWaterGoal.Sea sea,double x,double y,double z,double frac,boolean aim) {
            int bx=(int)Math.floor(x),bz=(int)Math.floor(z);
            var col=PatrolWaterGoal.column(sea,bx,(int)Math.floor(y),bz,6,12);
            if(col==null||col.depth()<3) return null;
            double fy=col.surface()-(1+frac)-getBbHeight();
            int cy=(int)Math.floor(fy+getBbHeight()*.5);
            if(!aim&&!PatrolWaterGoal.ringClear(sea,bx,cy,bz,PATROL.ring())) return null;
            return new Vec3(aim?x:bx+.5,fy,aim?z:bz+.5);
        }
    }
}
