package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdLife;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdRoutine;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.Courtship;
import org.realisticworldgen.fabric.bird.LooseFlock;
import org.realisticworldgen.fabric.bird.Territory;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.StrikeGoal;
import org.realisticworldgen.fabric.season.FaunaClimate;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Predicate;

public final class Robin extends PerchBird implements SmallFauna {
    private static final EntityDataAccessor<Byte> COCK=SynchedEntityData.defineId(Robin.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PULL=SynchedEntityData.defineId(Robin.class,EntityDataSerializers.BYTE);
    // One mutually exclusive timed pose. Keep the original fruit timestamp and idle value for older clients.
    // A shake starting at tick t uses -2-t, which those clients already ignore.
    private static final EntityDataAccessor<Long> BOUT=SynchedEntityData.defineId(Robin.class,EntityDataSerializers.LONG);
    private static final int SHAKE_TICKS=BirdRoutine.Act.SHAKE.base;
    private static final int DRY_WINDOW=1200; // A minute to find a dry perch, then at least a minute between shakes.
    private Vec3 shakeSpot;
    private long wetUntil,nextShake;

    // ---------------------------------------------------------------- the numbers of section 2.4
    public static final double MAX_HEALTH=6,MOVEMENT_SPEED=.22;
    /** A player within this many blocks (half when sneaking) flushes it up to a perch (2.4: FLUSH at 6). */
    public static final double FLUSH=6;
    /** Hops in a run, the speed multiplier of a run, a stop (ticks), the runs of one foraging bout. */
    public static final int HOPS_MIN=3,HOPS_MAX=6,STOP_MIN=20,STOP_MAX=50,RUNS_MIN=3,RUNS_MAX=6;
    public static final double RUN_SPEED=1.4;
    /** One hop is this long (blocks); a run is its hops long. */
    public static final double HOP_LENGTH=.8;
    /** The worm scan: every this many ticks, in a box this wide and this high (8 x 2 x 8). */
    public static final int SCAN_EVERY=20,MAX_CANDIDATES=8;
    public static final double BOX_W=8,BOX_H=2;
    /** A pull: this many tugs over this many ticks; at most one worm per this many ticks; how near it must stand to pull. */
    public static final int TUGS=3,PULL_TICKS=24,PULL_EVERY=200,WORM_GIVE_UP=240;
    public static final double PULL_REACH=.9;
    /** The week temperature (C) under which it flocks and works the berries. */
    public static final double BERRY_BELOW=6;
    /** The week temperature (C) under which no robin is stocked (the stock row's floor). */
    public static final double ACTIVE_FROM=2;
    /** How far from the stock's player a stocked robin is let go (blocks). */
    public static final double FAR=64;
    /** Claim kinds on {@link Spots.Claims}: a run point, a worm, a berry bush's standing place. */
    public static final byte CLAIM_RUN=61,CLAIM_WORM=62,CLAIM_BERRY=63;
    /** How near the mouth of its hollow it must be to count as there, and how far in front of the mouth it holds. */
    public static final double MOUTH_REACH=.8,MOUTH_FRONT=.4;
    /** A territory of 12 round the nest (BIRDS-NESTS 2.6). */
    public static final double TERRITORY=12;

    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.HOLLOW,BirdBehaviour.ALONE,4,4,240,4200,7200,4,8,BirdEggs.Species.ROBIN,false,false,null)
            .lived(BirdRoutine.Routine.GENERIC,Courtship.Display.SING,TERRITORY,BirdBehaviour.Young.ALTRICIAL);

    private boolean stocked,cold;
    private long lastPull=Long.MIN_VALUE/2;
    private final BirdLife life=new BirdLife(getUUID());
    private Brood.Pin pin;
    private int crouchTicks,freeUntil;
    private Vec3 held;
    private RunStopGoal runStop;
    private PullWormGoal puller;
    // Mob calls registerGoals during super construction, before this class's field initializers.
    // Build the adapter with its goal. All chick state lives on the bird.
    private final class ChickView implements Brood.Chick {
        @Override public Vec3 pinPoint() {return pin==null?null:pin.point();}
        @Override public void setPin(Brood.Pin next) {pin=next;}
        @Override public void beg(boolean begging) {Robin.this.setBeg(begging);}
        @Override public int crouch() {return crouchTicks;}
        @Override public void setCrouch(int ticks) {crouchTicks=ticks;Robin.this.setCrouch(ticks>0);}
    }

    public Robin(EntityType<? extends Robin> type,Level level) {
        super(type,level,2.0,.11,.06);
    }
    public static AttributeSupplier.Builder createAttributes() {return createAttributes(MAX_HEALTH,MOVEMENT_SPEED);}

    // ---------------------------------------------------------------- what a PerchBird asks of a card

    @Override protected Mind.Profile profile() {return Minds.ROBIN;}
    @Override protected EnumSet<PerchFinder.Kind> perchKinds() {
        return EnumSet.of(PerchFinder.Kind.LEAF,PerchFinder.Kind.BRANCH,PerchFinder.Kind.POST,PerchFinder.Kind.LOG_TOP,PerchFinder.Kind.ROCK_TOP);
    }
    @Override protected double flushDistance() {return FLUSH;}
    @Override protected int actWeight(Act act) {
        boolean song=singTime(Math.floorMod(level().getDefaultClockTime(),24000L));
        return switch(act) {
            case SING->song&&perched()?8:0;
            case PECK->perched()?0:3;
            case PREEN->2;
            case BOB->1;
            case STRETCH->1;
            default->0;
        };
    }
    /** At dawn and dusk it likes a perch two to six up (it sings from one); by day a low one. */
    @Override protected double perchWeight(PerchFinder.Perch perch) {
        double up=perch.point().y-getY();
        boolean song=singTime(Math.floorMod(level().getDefaultClockTime(),24000L));
        if(song) return up>=2&&up<=6?1.2:-.3;
        return up<=1.5?.4:0;
    }
    @Override protected void registerBirdGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(0,new Brood.NestlingGoal(this,new ChickView()));
        puller=new PullWormGoal();
        goalSelector.addGoal(1,puller);
        goalSelector.addGoal(1,new BerryPeckGoal());
        runStop=new RunStopGoal();
        goalSelector.addGoal(2,new Territory.ChaseGoal(this,this));
        goalSelector.addGoal(2,new Courtship.CourtshipGoal(this,this));
        goalSelector.addGoal(2,new LooseFlock.FlockGoal(this,()->cold&&!isBaby()&&!nestBusy(),2.0));
        goalSelector.addGoal(2,runStop);
        goalSelector.addGoal(5,new FledglingGoal());
    }
    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    void buildGoalsForTest() {registerGoals();}
    Goal goalOf(Class<?> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return wrapped.getGoal();
        return null;
    }

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** Dawn and dusk (the day clock): the hours it sings from a perch. */
    public static boolean singTime(long dayTime) {
        long t=Math.floorMod(dayTime,24000L);
        return t>=22500||t<1800||t>=11300&&t<13300;
    }
    /** A run of 3 to 6 hops. */
    public static int hops(RandomSource random) {return HOPS_MIN+random.nextInt(HOPS_MAX-HOPS_MIN+1);}
    /** A stop of 20 to 50 ticks. */
    public static int stopLength(RandomSource random) {return STOP_MIN+random.nextInt(STOP_MAX-STOP_MIN+1);}
    /** The runs of one foraging bout, 3 to 6. */
    public static int runs(RandomSource random) {return RUNS_MIN+random.nextInt(RUNS_MAX-RUNS_MIN+1);}
    /** How far a run of {@code hops} goes. */
    public static double runDistance(int hops) {return hops*HOP_LENGTH;}
    /** Whether a worm may be pulled now: at most one per {@link #PULL_EVERY} ticks. */
    public static boolean mayPull(long now,long lastPull) {return now-lastPull>=PULL_EVERY;}
    /** The head cock through a stop: up over the first six ticks, held, and let go in the last four. */
    public static float cockAt(int stoppedFor,int stopLength) {
        if(stopLength<=0) return 0F;
        float up=Math.clamp(stoppedFor/6F,0F,1F),down=Math.clamp((stopLength-stoppedFor)/4F,0F,1F);
        return Math.min(up,down);
    }
    /** The worm in the bill through a pull: {@link #TUGS} tugs, each 0 to 1 to 0 over a third of {@link #PULL_TICKS}; 0 outside it. */
    public static float tug(int into) {
        if(into<0||into>=PULL_TICKS) return 0F;
        float phase=(into%(PULL_TICKS/TUGS))/(float)(PULL_TICKS/TUGS);
        return 1F-Math.abs(2F*phase-1F);
    }
    /** Whether this week is cold enough for the berry bushes and the winter flock. */
    public static boolean winter(double tWeek) {return tWeek<BERRY_BELOW;}
    /** A loose point for a run, or null. {@code dist} blocks off in a random direction (samples at random bearings), a softmax pick
     *  of the free cells, a claim of 1, a jitter inside the cell: eight robins in one meadow take different cells. */
    public static Vec3 runPoint(Spots.Env env,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,long now,double dist,
                                Predicate<BlockPos> standable,BlockPos[] chosen) {
        var cells=new ArrayList<BlockPos>();
        for(int i=0;i<10;i++) {
            double angle=random.nextDouble()*Math.PI*2,d=dist*(.8+random.nextDouble()*.4);
            int dx=(int)Math.round(Math.cos(angle)*d),dz=(int)Math.round(Math.sin(angle)*d);
            for(int dy:new int[]{0,1,-1}) {
                var c=from.offset(dx,dy,dz);
                if(standable.test(c)) {cells.add(c);break;}
            }
        }
        var got=Spots.pick(random,cells,c->0.0,1.5,c->claims.free(c,CLAIM_RUN,who,1,now));
        if(got==null||!claims.claim(got,CLAIM_RUN,who,1,now)) return null;
        if(chosen!=null) chosen[0]=got;
        var p=Spots.jitter(env,got,random,.4);
        return p!=null?p:Vec3.atBottomCenterOf(got);
    }

    // ---------------------------------------------------------------- synced state and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(COCK,(byte)0);
        data.define(PULL,(byte)0);
        data.define(BOUT,-1L);
    }
    private static byte pct(float v) {return (byte)Math.clamp(Math.round(v*100F),0,100);}
    private void sync(EntityDataAccessor<Byte> key,float value) {
        byte b=pct(value);
        if(entityData.get(key)!=b) entityData.set(key,b);
    }
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    public float swim() {return 0F;}
    public float flee() {return flight().flying()?1F:0F;}
    public int variant() {return 0;}
    /** 0..1: the head cocked to one side (it is looking). */
    public float cock() {return entityData.get(COCK)/100F;}
    /** 0..1: the tug of war with a worm (the worm stretched in the bill). */
    public float pull() {return entityData.get(PULL)/100F;}
    public float berryTicks(float partial) {
        long at=entityData.get(BOUT);
        if(at<0||isBaby()||carryingFood()||crouching()||!isAlive()||isNoAi())return -1;
        long age=level().getGameTime()-at;
        return age>=0&&age<RobinBerries.DURATION?age+partial:-1;
    }
    /** BN-11. A wet adult can shake off the rain once it settles somewhere dry. */
    public float shakeTicks(float partial) {
        long stamp=entityData.get(BOUT);
        if(stamp>=-1||isBaby()||!isAlive()||isNoAi()||crouching()||carryingFood())return -1;
        long age=level().getGameTime()-(-2-stamp);
        return age>=0&&age<SHAKE_TICKS?age+partial:-1;
    }

    /** 0..1: singing (the beak open, the throat up): a perch song or a courtship display. */
    public float sing() {return perchAct()==Act.SING||display()>0F?1F:0F;}

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        tickOwn();
    }
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void tickOwn() {
        if(crouchTicks>0&&pin==null) {crouchTicks--;if(crouchTicks==0) setCrouch(false);}
        setDisplay(life.displaying()?1F:0F);
        if(perchAct()==Act.SING&&actTicks()==2) song();
        if((tickCount+getId())%200==0&&level() instanceof ServerLevel server) {
            cold=winter(FaunaClimate.at(server,blockPosition()).tWeek());
        }
        holdTheMouth();
        dryOff();
    }

    // Sample local rain at this bird only. A dry ledge under an overhang works even during a shower.
    private void dryOff() {
        boolean active=shakeSpot!=null;
        if(!active&&((tickCount+getId())%40!=0||isBaby()||isNoAi()||!isAlive()))return;
        long now=level().getGameTime();
        if(!active&&now<nextShake)return;
        if(active) {
            if(shakeTicks(0)<0||!resting()||position().distanceToSqr(shakeSpot)>.01) {endShake();return;}
            if(tickCount%5!=0)return;
        }
        var feet=blockPosition();
        if(!level().isLoaded(feet)) {
            if(active)endShake();
            return;
        }
        if(level().isRainingAt(feet)) {
            wetUntil=now+DRY_WINDOW;
            if(active)endShake();
            return;
        }
        if(!active&&(now>=wetUntil||entityData.get(BOUT)!=-1||!resting()))return;
        if(!dryPerch(feet)) {
            if(active)endShake();
            return;
        }
        if(!active) {
            shakeSpot=position();
            wetUntil=0;
            nextShake=now+DRY_WINDOW;
            entityData.set(BOUT,-2-now);
        }
    }
    private boolean resting() {
        return groundMode()&&isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&getLeashData()==null
                &&!isOnFire()&&hurtTime==0&&getTarget()==null&&mind().fear()<.2F&&!crouching()&&!carryingFood()
                &&!life.displaying()&&perchAct()==Act.NONE&&getNavigation().isDone()&&getDeltaMovement().horizontalDistanceSqr()<.0004
                &&(runStop==null||runStop.runsLeft()==0)&&(puller==null||puller.prey==null);
    }
    private boolean dryPerch(BlockPos feet) {
        var support=level().getBlockState(feet.below());
        return support.getFluidState().isEmpty()&&(support.is(Blocks.GRASS_BLOCK)||support.is(Blocks.MOSS_BLOCK)
                ||support.is(BlockTags.LOGS)||support.is(BlockTags.LEAVES)
                ||PerchFinder.LevelSite.rock(support));
    }
    private void endShake() {
        shakeSpot=null;
        if(entityData.get(BOUT)<-1)entityData.set(BOUT,-1L);
    }
    /** While it builds, lays or sits it stands in front of its hollow's mouth, held there without gravity. */
    private void holdTheMouth() {
        var nest=nest();
        Vec3 at=nest!=null&&nestBusy()&&!flight().flying()?mouthPoint(nest):null;
        if(at!=null&&position().distanceTo(at)<=MOUTH_REACH) {
            held=at;
            setDeltaMovement(Vec3.ZERO);
            if(position().distanceTo(at)>.05) setPos(at.x,at.y,at.z);
        } else held=null;
    }
    /** Where it stands for a hollow at {@code pos}: just in front of the mouth, on the cavity's floor; null when it is no hollow. */
    Vec3 mouthPoint(BlockPos pos) {
        if(!level().hasChunkAt(pos)) return null;
        BlockState state=level().getBlockState(pos);
        if(!(state.getBlock() instanceof TreeHollowBlock)) return null;
        Direction face=state.getValue(TreeHollowBlock.FACING);
        if(!level().hasChunkAt(pos.relative(face))||!level().getBlockState(pos.relative(face)).isAir()) return null;
        Vec3 mouth=TreeHollowBlock.mouth(pos,state);
        return new Vec3(mouth.x+face.getStepX()*MOUTH_FRONT,pos.getY()+TreeHollowBlock.floor(state),mouth.z+face.getStepZ()*MOUTH_FRONT);
    }
    /** The server's pin of a nestling, for the tests. */
    Brood.Pin pinForTest() {return pin;}
    Brood.Chick chickViewForTest() {return new ChickView();}
    void setColdForTest(boolean cold) {this.cold=cold;}
    long lastPullForTest() {return lastPull;}
    void setLastPullForTest(long at) {lastPull=at;}

    /** Whether the bird is spooked now (a player inside {@link #FLUSH}, half sneaking, or a fright in its mind): it goes up to a perch. */
    boolean spooked() {
        if(isBaby()||nestBusy()) return false;
        Player player=level().getNearestPlayer(this,FLUSH);
        Vec3 from=null;
        if(player!=null&&!player.isSpectator()&&Flush.should(player.distanceTo(this),player.isShiftKeyDown(),FLUSH)) from=player.position();
        else if(BirdBehaviour.startled(this,mind())) from=mind().threatAt();
        if(from==null) return false;
        flushFrom(from);
        return true;
    }
    private Spots.Env env() {return new Spots.LevelEnv(level());}
    private boolean groundMode() {
        return !isBaby()&&!nestBusy()&&onGround()&&hoverPoint()==null&&!flight().flying()&&!isInWater();
    }

    @Override protected boolean nestBusy() {return super.nestBusy()&&tickCount>=freeUntil;}
    /** Told that its mate has taken over the sitting: it is free of the nest for a while. */
    @Override public void relieved() {freeUntil=tickCount+400;}

    // ---------------------------------------------------------------- the goals

    /** One tentative dip, then a full stab at the same damp patch. No worm is created or taken. */
    static final class SoilProbe {
        private BlockPos patch;
        private boolean used,paired;

        void reset() {used=false;beginStop();}
        void beginStop() {paired=false;patch=null;}
        void interrupt() {patch=null;}
        boolean active() {return patch!=null;}

        // The opening ten-tick pause cannot start a pair. Keep the usual one-in-three
        // stab on other stops, but never restart a cancelled pair with that roll.
        boolean stroke(int left,BlockPos feet,boolean ordinary,Predicate<BlockPos> damp) {
            if(left==18&&!used&&damp.test(feet)) {
                patch=feet.immutable();
                used=paired=true;
                return true;
            }
            if(left!=8)return false;
            if(!paired)return ordinary;
            if(active()&&patch.equals(feet)&&damp.test(feet))return true;
            interrupt();
            return false;
        }

        float depth(int remaining,int left) {
            float dip=1F-Math.abs(remaining-4F)/4F;
            return active()&&left>8 ? .65F*dip : dip;
        }
    }

    /** RUN, STOP, cock, stab: a bout of {@link #RUNS_MIN} to {@link #RUNS_MAX} runs over the grass. */
    public final class RunStopGoal extends Goal {
        private enum Mode {RUN,STOP}
        private Mode mode=Mode.STOP;
        private int runsLeft,stopped,stopLength,stab,look=10;
        private final SoilProbe probe=new SoilProbe();
        private boolean freeToProbe() {
            return groundMode()&&!isPassenger()&&!isVehicle()&&getLeashData()==null&&!isOnFire()
                    &&hurtTime==0&&getTarget()==null&&!carryingFood()&&!life.displaying()&&!crouching();
        }
        private boolean damp(BlockPos feet) {
            return freeToProbe()&&level() instanceof ServerLevel server&&server.hasChunkAt(feet)
                    &&WormRain.natural(server,feet);
        }
        private Spots.Approach approach;
        private BlockPos cell;
        private long lastCell;
        public RunStopGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        public Mode mode() {return mode;}
        public int runsLeft() {return runsLeft;}
        @Override public boolean canUse() {
            if(--look>0) return false;
            look=20;
            if(!groundMode()||random.nextInt(3)!=0) return false;
            return Math.floorMod(level().getDefaultClockTime(),24000L)<13000||level().isRaining();
        }
        @Override public boolean canContinueToUse() {return runsLeft>0&&groundMode();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            probe.reset();
            runsLeft=runs(random);
            beginStop(STOP_MIN/2);
        }
        private void beginStop(int length) {
            probe.beginStop();
            mode=Mode.STOP;stopped=0;stopLength=length;stab=0;approach=null;
            getNavigation().stop();
        }
        @Override public void tick() {
            if(spooked()) {runsLeft=0;return;}
            if(mode==Mode.STOP) {
                stopped++;
                sync(COCK,cockAt(stopped,stopLength));
                int left=stopLength-stopped;
                if(probe.active()&&(!freeToProbe()||!probe.patch.equals(blockPosition()))) {
                    probe.interrupt();
                    stab=0;
                    setPeck(0F);
                }
                if(stab>0) {
                    setPeck(probe.depth(--stab,left));
                } else if(left==18||left==8) {
                    boolean ordinary=left==8&&random.nextInt(3)==0;
                    if(probe.stroke(left,blockPosition(),ordinary,this::damp)) stab=8;
                }
                if(stopped>=stopLength) {
                    if(--runsLeft<=0) return;
                    startRun();
                }
                return;
            }
            if(approach==null||approach.tick()!=Spots.State.MOVING) beginStop(stopLength(random));
        }
        private void startRun() {
            release();
            var chosen=new BlockPos[1];
            int hops=hops(random);
            var point=runPoint(env(),Spots.Claims.of(level()),getUUID(),blockPosition(),random,level().getGameTime(),runDistance(hops),
                    c->Hedgehog.standable(level(),c),chosen);
            if(point==null) {beginStop(stopLength(random));return;}
            cell=chosen[0];
            mode=Mode.RUN;sync(COCK,0F);
            approach=Spots.approach(Robin.this,point,RUN_SPEED);
        }
        private void release() {
            if(cell!=null) {Spots.Claims.of(level()).release(cell,CLAIM_RUN,getUUID());cell=null;}
        }
        @Override public void stop() {
            release();
            probe.interrupt();
            runsLeft=0;approach=null;
            getNavigation().stop();
            sync(COCK,0F);setPeck(0F);
        }
    }

    /** Runs to an earthworm the food web and the tag say yes to, tugs it out and takes it. */
    public final class PullWormGoal extends Goal {
        private long nextScan;private boolean staggered;private Entity prey;private BlockPos reserved;
        private Spots.Approach approach;private int trip,pulling;
        private int scans;
        public PullWormGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        boolean scanDue() {
            long now=level().getGameTime();
            if(!staggered) {staggered=true;nextScan=now+1+random.nextInt(SCAN_EVERY);}
            if(!mayPull(now,lastPull)||now<nextScan) return false;
            nextScan=now+SCAN_EVERY;
            return true;
        }
        public static AABB scanBox(Vec3 feet) {
            return new AABB(feet.x-BOX_W/2,feet.y-BOX_H/2,feet.z-BOX_W/2,feet.x+BOX_W/2,feet.y+BOX_H/2,feet.z+BOX_W/2);
        }
        public int scans() {return scans;}
        public Entity prey() {return prey;}
        @Override public boolean canUse() {
            if(level().isClientSide()||isPassenger()||isBaby()||nestBusy()||isInWater()||flight().flying()||!scanDue()) return false;
            scans++;
            Entity best=null;double closest=Double.MAX_VALUE;int seen=0;
            var claims=Spots.Claims.of(level());
            for(var candidate:level().getEntities(Robin.this,scanBox(position()),e->e.isAlive()&&!e.isPassenger())) {
                if(++seen>MAX_CANDIDATES) break;
                if(!StrikeGoal.accepts(Robin.this,candidate)||candidate.isInWater()) continue;
                if(!claims.free(candidate.blockPosition(),CLAIM_WORM,getUUID(),1,level().getGameTime())) continue;
                double d=candidate.distanceToSqr(Robin.this);
                if(d<closest) {closest=d;best=candidate;}
            }
            if(best==null||!claims.claim(best.blockPosition(),CLAIM_WORM,getUUID(),1,level().getGameTime())) return false;
            prey=best;reserved=best.blockPosition();
            return true;
        }
        @Override public boolean canContinueToUse() {return prey!=null&&prey.isAlive()&&trip<WORM_GIVE_UP&&!isInWater()&&!flight().flying();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            trip=0;pulling=0;
            sync(COCK,1F);
            approach=Spots.approach(Robin.this,prey.position(),RUN_SPEED);
        }
        @Override public void tick() {
            if(prey==null) return;
            getLookControl().setLookAt(prey,60,30);
            trip++;
            if(trip%4==0&&spooked()) {prey=null;return;}
            if(pulling>0) {
                getNavigation().stop();
                sync(PULL,tug(PULL_TICKS-pulling));
                if(--pulling==0) take();
                return;
            }
            if(distanceToSqr(prey)<=PULL_REACH*PULL_REACH) {
                getNavigation().stop();
                pulling=PULL_TICKS;
                sync(COCK,0F);
                return;
            }
            if(approach!=null&&approach.tick()==Spots.State.GAVE_UP) prey=null;
        }
        private void take() {
            // The worm agrees once more as it is taken (one that has left is not food).
            if(prey!=null&&prey.isAlive()&&StrikeGoal.accepts(Robin.this,prey)&&distanceToSqr(prey)<=(PULL_REACH+.4)*(PULL_REACH+.4)) {
                FoodWeb.ate(Robin.this,prey);
                if(prey instanceof org.realisticworldgen.fabric.mob.MobBehaviour.Prey eaten) eaten.taken(Robin.this);
                else prey.discard();
                heal(1F);
                lastPull=level().getGameTime();
                if(nest()!=null&&random.nextInt(2)==0) setCarrying(true);
            }
            prey=null;
        }
        @Override public void stop() {
            getNavigation().stop();approach=null;pulling=0;prey=null;trip=0;
            sync(PULL,0F);sync(COCK,0F);
            if(reserved!=null) {Spots.Claims.of(level()).release(reserved,CLAIM_WORM,getUUID());reserved=null;}
        }
    }

    /** In a cold week three bites and a head toss point to ripe fruit. The player can still pick it. */
    public final class BerryPeckGoal extends Goal {
        private BlockPos bush,cell;
        private Spots.Approach approach;
        private int trip,look=40;
        private boolean crumbs;
        public BerryPeckGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}

        private boolean available() {
            return cold&&groundMode()&&!isNoAi()&&isAlive()&&!isPassenger()&&!isVehicle()&&!isLeashed()
                    &&!isOnFire()&&hurtTime==0&&!crouching()&&!carryingFood()&&!life.displaying()&&perchAct()==Act.NONE;
        }

        @Override public boolean canUse() {
            if(level().isClientSide()||!cold||--look>0)return false;
            look=60+random.nextInt(60);
            if(!available())return false;
            // Check the eight neighbours before the occasional wider search.
            var here=blockPosition();
            for(var p:BlockPos.betweenClosed(here.offset(-1,0,-1),here.offset(1,0,1)))
                if(!p.equals(here)&&reserve(p))return true;
            for(int i=0;i<10;i++)
                if(reserve(here.offset(random.nextInt(11)-5,random.nextInt(3)-1,random.nextInt(11)-5)))return true;
            return false;
        }

        private boolean reserve(BlockPos at) {
            if(!RobinBerries.fruit(level(),at))return false;
            var claims=Spots.Claims.of(level());
            var from=position().subtract(Vec3.atBottomCenterOf(at));
            BlockPos best=null;
            double nearest=Double.MAX_VALUE;
            for(var side:Direction.Plane.HORIZONTAL) {
                // Never aim through the thorns at a spot on the other side.
                if(from.x()*side.getStepX()+from.z()*side.getStepZ()<.5)continue;
                var p=at.relative(side);
                double d=position().distanceToSqr(RobinBerries.stand(at,p));
                if(d<nearest&&RobinBerries.footing(level(),p)&&claims.free(p,CLAIM_BERRY,getUUID(),1,level().getGameTime())) {
                    nearest=d;
                    best=p;
                }
            }
            if(best==null||!claims.claim(best,CLAIM_BERRY,getUUID(),1,level().getGameTime()))return false;
            bush=at.immutable();
            cell=best;
            approach=Spots.approach(Robin.this,RobinBerries.stand(bush,cell),1);
            return true;
        }

        private boolean close() {return RobinBerries.inReach(position(),bush,cell,getBbWidth(),getScale());}
        @Override public boolean canContinueToUse() {
            return cell!=null&&trip<300&&available()&&RobinBerries.fruit(level(),bush)&&RobinBerries.footing(level(),cell)
                    &&(approach!=null||close()&&berryTicks(0)>=0);
        }
        @Override public void start() {trip=0;crumbs=false;}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            boolean bite=!crumbs&&berryTicks(0)==RobinBerries.LAST_BITE;
            if(!canContinueToUse()||((++trip%4==0||bite)&&spooked())
                    ||!Spots.Claims.of(level()).refresh(cell,CLAIM_BERRY,getUUID(),level().getGameTime())) {
                stop();
                return;
            }
            if(approach!=null) {
                var result=approach.tick();
                if(result==Spots.State.MOVING)return;
                if(result!=Spots.State.ARRIVED||!close()) {stop();return;}
            }
            var to=Vec3.atBottomCenterOf(bush).subtract(position());
            float yaw=(float)(Mth.atan2(to.z(),to.x())*Mth.RAD_TO_DEG)-90;
            setYRot(Mth.approachDegrees(getYRot(),yaw,24));
            setYHeadRot(getYRot());
            yBodyRot=getYRot();
            if(approach!=null) {
                if(Math.abs(Mth.wrapDegrees(yaw-getYRot()))>4)return;
                approach=null;
                entityData.set(BOUT,level().getGameTime());
            }
            if(bite) {
                crumbs=true;
                if(level() instanceof ServerLevel server) {
                    var tip=position().add(to.normalize().scale(.46*getScale()));
                    server.sendParticles(new ItemParticleOption(ParticleTypes.ITEM,Items.SWEET_BERRIES),
                            tip.x(),getY()+.30*getScale(),tip.z(),2,.025,.022,.025,.012);
                }
            }
        }
        @Override public void stop() {
            if(cell==null)return;
            getNavigation().stop();
            entityData.set(BOUT,-1L);
            Spots.Claims.of(level()).release(cell,CLAIM_BERRY,getUUID());
            cell=null;
            approach=null;
        }
    }

    /** A chick free of its hollow but not yet grown walks about, close to the ground. */
    private final class FledglingGoal extends WaterAvoidingRandomStrollGoal {
        FledglingGoal() {super(Robin.this,.7);}
        @Override public boolean canUse() {return isBaby()&&pin==null&&super.canUse();}
        @Override public boolean canContinueToUse() {return isBaby()&&pin==null&&super.canContinueToUse();}
    }

    // ---------------------------------------------------------------- the nest (a vacant tree hollow)

    @Override public BirdBehaviour.Kind kind() {return NESTING;}
    @Override public AgeableMob chick() {return RobinContent.ROBIN.create(level(),EntitySpawnReason.BREEDING);}
    @Override public boolean needsMate() {return true;}
    @Override public UUID mate() {return life.mate();}
    @Override public void setMate(UUID mate) {life.setMate(mate);}
    @Override public boolean male() {return life.male();}
    @Override public void setMale(boolean male) {life.setMale(male);}
    @Override public byte act() {return life.act();}
    @Override public void setAct(byte act,int ticks) {life.setAct(act,ticks);}
    @Override public net.minecraft.sounds.SoundEvent callSound() {return tutSound();}

    /** To the hollow's mouth: on foot when it is at hand, on the wing otherwise, landing at the point in front of the mouth. */
    @Override public void goTo(BlockPos pos) {
        var at=pos==null?null:mouthPoint(pos);
        if(at==null) {super.goTo(pos);return;}
        if(flight().flying()) return;
        double dx=at.x-getX(),dz=at.z-getZ(),dy=at.y-getY();
        if(Math.sqrt(dx*dx+dz*dz)<=3&&Math.abs(dy)<=1.2&&onGround()) {
            var path=getNavigation().createPath(BlockPos.containing(at),0);
            if(path!=null&&path.canReach()&&getNavigation().moveTo(path,WALK)) return;
        }
        flight().flyTo(BlockPos.containing(at),at);
    }
    @Override public boolean reached(BlockPos pos) {
        var at=pos==null?null:mouthPoint(pos);
        if(at==null) return super.reached(pos);
        return !flight().flying()&&position().distanceTo(at)<=MOUTH_REACH;
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        life.spawned(this,level,reason);
        return out;
    }
    /** The stock puts it down on a lawn with trees; an egg or a command may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<Robin> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    /** A temporary robin may adopt an empty cup or cavity but never creates a new nest block. */
    @Override public void setStocked(boolean stocked) {
        this.stocked=stocked;
        if(stocked) addTag(LandStock.TAG);
    }
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&stocked&&!SmallFaunaStock.persistent(this)&&server.getNearestPlayer(this,FAR)==null) {
            discard();
            return;
        }
        super.checkDespawn();
    }

    // ---------------------------------------------------------------- physics

    @Override public void travel(Vec3 input) {
        if(held!=null||pin!=null) return;
        super.travel(input);
    }
    @Override protected double getDefaultGravity() {return held!=null||pin!=null?0:super.getDefaultGravity();}
    @Override public boolean isPushable() {return held==null&&pin==null&&super.isPushable();}
    @Override public boolean isInWall() {return held==null&&pin==null&&super.isInWall();}
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()&&!isBaby()) held=null;
        return hurt;
    }

    // ---------------------------------------------------------------- the voices (2.0.6): hooks; the voices come with SF2-41a

    /** The mod's {@code mob.robin.<part>} sound, or {@code fallback} while SF2-41a has not registered it. */
    static SoundEvent voice(String part,SoundEvent fallback) {
        try {return AtmosphereContent.voice("robin",part);}
        catch(IllegalArgumentException notYet) {return fallback;}
    }
    static SoundEvent songSound() {return AtmosphereContent.voice("robin","song");}
    static SoundEvent tutSound() {return AtmosphereContent.voice("robin","tut");}
    /** HOOK ({@code robin.song}): the dawn and dusk song from a perch. */
    private void song() {
        if(level() instanceof net.minecraft.server.level.ServerLevel server) {
            var sound=songSound();
            playSound(sound,.8F,.95F+random.nextFloat()*.1F);
            if(!isSilent())Lyrebird.heard(server,blockPosition(),sound);
        }
    }
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return tutSound();}
    @Override protected SoundEvent getDeathSound() {return tutSound();}
    @Override protected float getSoundVolume() {return .5F;}
    @Override public float getVoicePitch() {return isBaby()?1.7F:1.3F+random.nextFloat()*.12F;}

    // ---------------------------------------------------------------- saved

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        life.save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        endShake();
        wetUntil=0;
        life.load(input);
    }

    /** Routine work between goals: a parent that has a nest and is feeding fetches a worm's worth now and then. */
    @Override protected void routineTick() {
        if(nestingPhase()!=null&&nestingPhase().phase()==org.realisticworldgen.fabric.bird.NestingGoal.Phase.BROOD&&!carryingFood()
                &&random.nextInt(200)==0) setCarrying(true);
    }
}
