package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.animal.AgeableWaterCreature;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BreathGoal;
import org.realisticworldgen.fabric.mob.DiveForageGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.SiteLedger;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.SwimControl;

import java.util.EnumSet;
import java.util.UUID;

/** MORE FAUNA MF-B20 (manatee.md 5 to 9). THE MANATEE: the one animal that crops the seagrass of a warm river mouth.
 *
 *  <p>It grazes: down to a seagrass bed, nose in, one tall seagrass cropped to a short tuft ({@link ManateeGrazing}), up for air,
 *  again, the next bed looked for near the last so a LANE of cropped grass forms behind it. It never leaves a floor bare (a crop
 *  always leaves seagrass, so the seahorse keeps its meadow) and the tufts grow back in three days. It puffs at the surface
 *  ({@link BreathGoal}), rolls and sinks out of the way of a fast boat, and a calf keeps to its mother and nurses.
 *
 *  <p><b>It never attacks</b>, on any difficulty. No breeding item (feeding wild manatees is the harm, not the help). A stocked body
 *  ({@link LandStock#stocked}) crops nothing: the natural spawner is its only door, because a stocked animal writes no block.
 *
 *  <p>Cheap: the boat scan is one box every 20 ticks, the graze search at most every 20 ticks (the dive goal's own), and the
 *  muzzle checks only the claimed tuft. */
public final class Manatee extends AgeableWaterCreature implements Mind.Holder,BreathGoal.Diver,DiveForageGoal.Forager<ManateeGrazing.Kind> {
    /** Every state the model draws (manatee.md 9). The server decides them; the client only reads them. */
    public enum Pose {IDLE,SWIM,DESCEND,GRAZE,RISE,BREATHE,REST,DUCK,NURSE,STRANDED}

    private static final EntityDataAccessor<Byte> POSE=SynchedEntityData.defineId(Manatee.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Manatee.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> NUZZLE=SynchedEntityData.defineId(Manatee.class,EntityDataSerializers.BYTE);

    /** The hitbox (3 units a block): .95 wide, .8 tall, the eyes just under the top of the back. */
    public static final float WIDE=.95F,TALL=.8F,EYES=.6F;
    /** Health, and the speed it cruises at in open water (blocks a tick at a goal's speed of one: 3 to 8 km/h is .04 to .11). */
    public static final double HEALTH=30,SWIM_SPEED=1.0,SWIM_TOP=.12;
    /** A calf is a calf for two game days. */
    public static final int CALF_AGE=-48000;

    // ---------------------------------------------------------------- the dive clock and the rests

    /** A dive's budget (ticks) when it is active, and when it is resting: it surfaces every 45 to 90 s active, 2 to 3 min resting. */
    public static final int ACTIVE_MIN=900,ACTIVE_MAX=1800,REST_MIN=2400,REST_MAX=3600;
    // Match Mind's emergency reserve. An uninterrupted rest can use the remaining 40%.
    private static final double AIR_RESERVE=.60;
    private static final int LUNG_TICKS=(int)Math.round(REST_MAX/(1-AIR_RESERVE));
    /** A rest bout (ticks) and how often one is thought of (about one hour in six). */
    public static final int REST_BOUT_MIN=600,REST_BOUT_MAX=1200,REST_THINK=1200;
    /** How long a graze works one floor (ticks). */
    public static final int WORK_TICKS=600;
    /** The dive goal: how far it looks, how many columns, how deep, and its speed. */
    public static final double LOOK=8,GRAZE_SPEED=.7;
    public static final int LOOK_TRIES=6,DEEPEST=8;

    // ---------------------------------------------------------------- the boat duck

    /** The scan box (12 x 6 x 12) and its interval, how fast a boat must move (blocks a tick), how long it rolls and sinks. */
    public static final double BOX_X=12,BOX_Y=6,BOX_Z=12,BOAT_FAST=.15;
    public static final int BOAT_EVERY=20,DUCK_TICKS=100;
    /** PURE. Whether a boat ducks a manatee: someone is in it, and it moves faster than {@link #BOAT_FAST}. A parked boat and an
     *  empty drifting one do not. */
    public static boolean boatDucks(boolean ridden,double speed) {return ridden&&speed>BOAT_FAST;}

    // ---------------------------------------------------------------- the calf

    /** A nurse lasts 80 to 160 ticks, at most once a minute, and the calf starts at 6 blocks and settles at 2. */
    public static final int NURSE_MIN=80,NURSE_MAX=160,NURSE_GAP=1200;
    public static final double CALF_START=6,CALF_SETTLE=2;

    // ---------------------------------------------------------------- state (no field here is read by registerGoals)

    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.MANATEE,random);return mind;}
    private final ManateeGrazing.Trail trail=new ManateeGrazing.Trail();
    /** Ticks until it is hungry again (fed 0 means hungry), bites since it last fed, crops today and the game day they count for. */
    private int fed,bites,cropsToday;
    private long cropDay=-1;
    /** The floor it holds a claim on (the dive goal's), and the dive stage it is in. */
    private BlockPos claimed;
    private DiveForageGoal.Stage stage=DiveForageGoal.Stage.NONE;
    private int stageSince;
    private float grazeYaw,nuzzle,nuzzleO;
    private boolean returnPending;
    private AirTrip emergency,returnForAir;
    /** The dive clock: set when the eyes go under; the budget rolled for that dive; the breath held at the top. */
    private boolean diving,breathing;
    private int underSince,diveBudget,restFor,restThink;
    /** The duck: ticks left, and the point it rolls away from. */
    private int duckFor,duckSince;
    private Vec3 duckFrom,boatMotion;
    /** The nurse: ticks left (a calf), when the next may begin, and where in it. */
    private int nurseFor,nurseLen,nurseIn;
    private UUID motherId;

    public Manatee(EntityType<? extends Manatee> type,Level level) {
        super(type,level);
        moveControl=new SwimControl<>(this,70,10,SwimControl.factor(SWIM_TOP,SWIM_SPEED),.1F);
        lookControl=new SwimControl.Look(this,10);
        fed=random.nextInt(FED_SPREAD);
        restThink=random.nextInt(REST_THINK);
    }
    private static final int FED_SPREAD=1200;

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SWIM_SPEED)
                .add(Attributes.FOLLOW_RANGE,20);
    }
    @Override protected PathNavigation createNavigation(Level level) {return new WaterBoundPathNavigation(this,level);}

    @Override protected void registerGoals() {
        emergency=new AirTrip(true);
        returnForAir=new AirTrip(false);
        goalSelector.addGoal(0,emergency);
        goalSelector.addGoal(1,new PanicGoal(this,1.6));
        goalSelector.addGoal(2,new DuckGoal());
        // R433: a mind. It shies from a swimmer who comes too close, away through the water.
        Minds.wire(this,mind(),goalSelector).wary(2,1.3,Minds.AWAY_IN_WATER);
        goalSelector.addGoal(3,new NurseGoal());
        goalSelector.addGoal(3,new FollowMotherGoal(this,this::mother,CALF_START,CALF_SETTLE,1.0,1.5)
                .recheckMother(adult->adult==mother()));
        goalSelector.addGoal(3,returnForAir);
        goalSelector.addGoal(4,new Graze());
        goalSelector.addGoal(5,new RandomSwimmingGoal(this,.6,120) {
            @Override public boolean canUse() {return !resting()&&super.canUse();}
        });
        goalSelector.addGoal(6,new LookAtPlayerGoal(this,Player.class,6F));
    }

    // ---------------------------------------------------------------- synced state

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(POSE,(byte)Pose.IDLE.ordinal());
        data.define(PHASE,(byte)0);
        data.define(NUZZLE,(byte)0);
    }
    public Pose pose() {return Pose.values()[Math.clamp(entityData.get(POSE),(byte)0,(byte)(Pose.values().length-1))];}
    /** 0 to 1 through the current state's cycle (the graze's work, the duck's roll, the nurse). */
    public float phase() {return entityData.get(PHASE)/100F;}
    private void setPose(Pose next,float phase) {
        if(pose()!=next) entityData.set(POSE,(byte)next.ordinal());
        byte hundredths=(byte)Math.clamp(Math.round(phase*100),0,100);
        if(entityData.get(PHASE)!=hundredths) entityData.set(PHASE,hundredths);
    }
    /** A number of its own, 0 to 1, from the UUID: puts its breath and its flipper drift out of step with the next. */
    public static float individual(UUID id) {return (id.getLeastSignificantBits()>>>8&1023)/1023F;}
    public float individual() {return individual(getUUID());}
    /** One adult in three carries an algae film on its back, decided by the UUID so both sides agree and it never changes. */
    public static boolean algae(UUID id) {return Math.floorMod(id.getMostSignificantBits()>>>5,3L)==0;}
    public boolean algae() {return !isBaby()&&algae(getUUID());}

    // ---------------------------------------------------------------- the mother and the calf

    public void setMother(UUID id) {motherId=id;}
    public UUID motherId() {return motherId;}
    private Manatee mother() {
        if(motherId==null||!isBaby()||!isAlive()||isPassenger()||!(level() instanceof ServerLevel server)) return null;
        // A UUID lookup also detects a hidden body or its replacement on the same tick.
        return server.getEntity(motherId) instanceof Manatee m&&m.level()==server&&m.isAlive()&&!m.isBaby()
                &&!m.isPassenger()&&distanceToSqr(m)<48*48?m:null;
    }
    @Override protected int getBabyStartAge() {return CALF_AGE;}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {return null;}
    @Override public boolean canBreed() {return false;}

    /** One group in three comes with a calf, for the spawns that add an animal as the natural spawner and the egg do (the sea otter's
     *  pup): made here, with the mother's UUID, a flipper's length off her side. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        // No random babies from vanilla's group data: the calf is the rule below. Only the FIRST of a group (no group data yet) may
        // bring one, so it is one group in three and not one animal in three.
        boolean first=data==null;
        var out=super.finalizeSpawn(level,difficulty,reason,first?new AgeableMobGroupData(false):data);
        if(first&&!isBaby()&&(reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.SPAWN_ITEM_USE)&&random.nextInt(3)==0) {
            var calf=ManateeContent.MANATEE.create(level.getLevel(),reason);
            if(calf!=null) {
                calf.setBaby(true);
                calf.snapTo(getX()+.7,getY(),getZ()+.4,getYRot(),0);
                calf.setMother(getUUID());
                if(reason==EntitySpawnReason.SPAWN_ITEM_USE||YoungSite.place(level,reason,this,calf,true))
                    level.addFreshEntity(calf);
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- the dive (BreathGoal.Diver)

    @Override public int underSince() {return diving?underSince:-1;}
    @Override public int diveBudget() {return diveBudget;}
    @Override public boolean hunting() {return false;}
    @Override public void holdSurface(boolean hold) {
        breathing=hold;
        if(hold&&!isUnderWater()) {
            returnPending=false;
            getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
        }
    }
    // A water creature normally refills to 300 on every wet tick. Keep the living
    // entity's eye-based air use and only apply the original stranding rule ashore.
    @Override protected void handleAirSupply(int previous) {
        if(!isInWater()) super.handleAirSupply(Math.min(previous,300));
    }
    @Override public int getMaxAirSupply() {return LUNG_TICKS;}
    private boolean hasReserve() {return getAirSupply()>=getMaxAirSupply()*AIR_RESERVE;}
    @Override protected int increaseAirSupply(int air) {return Math.min(getMaxAirSupply(),air+80);}
    /** PURE. A dive's budget in ticks: 900 to 1800 active, 2400 to 3600 resting. */
    public static int budget(RandomSource random,boolean resting) {
        return resting?REST_MIN+random.nextInt(REST_MAX-REST_MIN+1):ACTIVE_MIN+random.nextInt(ACTIVE_MAX-ACTIVE_MIN+1);
    }
    boolean resting() {return restFor>0;}

    // ---------------------------------------------------------------- the graze (DiveForageGoal.Forager)

    @Override public boolean hungry() {
        return fed<=0&&!isBaby()&&restFor<=0&&duckFor<=0&&!breathing&&!returnPending
                &&hasReserve()&&mayGraze(this);
    }
    /** A STOCKED body crops nothing (AB-2b: a stocked animal writes no block): the natural spawner is the manatee's only door, and
     *  this is belt and braces if anyone ever stocks one. */
    static boolean mayGraze(net.minecraft.world.entity.Entity entity) {return !LandStock.stocked(entity);}
    /** Sets the ticks until it is hungry (tests). */
    void feed(int ticks) {fed=ticks;}
    @Override public ManateeGrazing.Kind prey(ServerLevel level,BlockPos floor) {
        if(isBaby()||!mayGraze(this)) return null;
        var kind=ManateeGrazing.kind(level,floor);
        var claims=Spots.Claims.of(level);
        if(!ManateeGrazing.accept(kind,floor,trail,claims,getUUID(),level.getGameTime())) return null;
        ManateeGrazing.release(claims,claimed,getUUID());
        claimed=floor.immutable();
        return kind;
    }
    @Override public void take(ServerLevel level,BlockPos floor,ManateeGrazing.Kind prey) {
        if(isBaby()||duckFor>0||isPassenger()||!isInWater()||!mayGraze(this)
                ||!hasReserve()) return;
        long now=level.getGameTime();
        long day=SiteLedger.day(now);
        if(day!=cropDay) {cropDay=day;cropsToday=0;}
        var bite=ManateeGrazing.bite(level,floor,NaturalSite.griefing(level),SiteLedger.of(level),now,cropsToday);
        if(bite.result()==ManateeGrazing.Result.CROPPED) {cropsToday++;trail.cropped(floor,now);}
        if(!bite.counts()) return;
        FaunaVoice.say(this,ANIMAL,"chew",1F);   // MF-V4: quiet tearing, once per bite that takes
        mind().ate(blockPosition(),.1F);
        if(++bites>=ManateeGrazing.BITES_FED) {
            bites=0;
            fed=ManateeGrazing.FED_TICKS;
            restFor=REST_BOUT_MIN+random.nextInt(REST_BOUT_MAX-REST_BOUT_MIN+1);
        }
    }
    @Override public void stage(DiveForageGoal.Stage next) {
        // Also come back from a spoiled or interrupted dive. Another search starts at the surface.
        boolean interrupted=next==DiveForageGoal.Stage.NONE
                &&(stage==DiveForageGoal.Stage.WORK||stage==DiveForageGoal.Stage.DOWN);
        if(next==DiveForageGoal.Stage.UP||interrupted)
            returnPending=!isBaby()&&isInWater()&&!isPassenger();
        if(next==DiveForageGoal.Stage.NONE) {
            trail.ended(level().getGameTime());
            if(level() instanceof ServerLevel server) ManateeGrazing.release(Spots.Claims.of(server),claimed,getUUID());
            claimed=null;
        }
        if(next==DiveForageGoal.Stage.WORK&&claimed!=null) {
            double dx=claimed.getX()+.5-getX(),dz=claimed.getZ()+.5-getZ();
            grazeYaw=dx*dx+dz*dz<.01?getYRot():(float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90;
        } else setNuzzle(0);
        stage=next;stageSince=tickCount;
    }
    @Override public double surface() {
        double top=SwimControl.surfaceAbove(this,DEEPEST+4);
        return Double.isNaN(top)?getY()+1:top;
    }

    /** Only the lower-priority trip back from the meadow can be interrupted by a boat
     * or panic. The normal emergency breath remains at priority zero for both ages. */
    private final class AirTrip extends Goal {
        private final boolean urgent;
        private final BreathGoal breath=new BreathGoal(Manatee.this,Manatee.this,.9);
        AirTrip(boolean urgent) {
            this.urgent=urgent;
            setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
        }
        boolean active() {return breath.active();}
        private boolean safe() {return duckFor<=0&&!isBaby()&&!isPassenger()&&isInWater();}
        @Override public boolean canUse() {
            if(urgent) return breath.canUse()||isInWater()&&isUnderWater()&&!hasReserve();
            return returnPending&&safe();
        }
        @Override public boolean canContinueToUse() {return (urgent||safe())&&breath.canContinueToUse();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {breath.start();}
        @Override public void tick() {breath.tick();}
        @Override public void stop() {
            // Keep a pending trip through panic or avoidance, but respect the shared rise timeout.
            if(!breath.canContinueToUse()) returnPending=false;
            breath.stop();
        }
    }

    /** Keep the lip over the claimed tuft, with the body's pivot just behind it.
     * The shared descent, crop gate, timing and release still belong to DiveForageGoal. */
    private final class Graze extends DiveForageGoal<ManateeGrazing.Kind> {
        private int nextTuftCheck;
        Graze() {super(Manatee.this,Manatee.this,GRAZE_SPEED,LOOK,LOOK_TRIES,DEEPEST,WORK_TICKS);}
        @Override public boolean canContinueToUse() {
            if(isBaby()||duckFor>0||!super.canContinueToUse()) return false;
            if(stage()!=Stage.WORK||tickCount<nextTuftCheck) return true;
            nextTuftCheck=tickCount+10;
            return claimed!=null&&level().hasChunkAt(claimed)&&ManateeGrazing.kind(level(),claimed)!=null;
        }
        @Override public void tick() {
            super.tick();
            if(stage()!=Stage.WORK||claimed==null||isBaby()||duckFor>0) return;
            double angle=Math.toRadians(grazeYaw);
            double reach=Math.min(.95,.84*getScale());
            double dx=claimed.getX()+.5+Math.sin(angle)*reach-getX();
            double dz=claimed.getZ()+.5-Math.cos(angle)*reach-getZ();
            double dy=claimed.getY()+1.15-getY();
            getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
            float yaw=getYRot()+Math.clamp(Mth.wrapDegrees(grazeYaw-getYRot()),-5,5);
            setYRot(yaw);
            yHeadRot=yBodyRot=yaw;
            var v=getDeltaMovement();
            double gain=Math.min(.08,.032/Math.max(.001,Math.hypot(dx,dz)));
            setDeltaMovement(.7*v.x+.3*gain*dx,.7*v.y+.3*Math.clamp(dy*.09,-.025,.025),.7*v.z+.3*gain*dz);
        }
    }

    private void setNuzzle(int side) {
        if(entityData.get(NUZZLE)!=side) entityData.set(NUZZLE,(byte)side);
    }
    public float nuzzle(float partialTick) {return Mth.lerp(partialTick,nuzzleO,nuzzle);}
    int nuzzleSide() {return entityData.get(NUZZLE);}

    private void grazeWisps(ServerLevel server) {
        int elapsed=tickCount-stageSince;
        int side=ManateeGrazing.nuzzleSide(elapsed,getUUID());
        if(side==0||isBaby()||duckFor>0||isPassenger()||!isInWater()
                ||!server.hasChunkAt(claimed)||!mayGraze(this)
                ||!hasReserve()) {setNuzzle(0);return;}
        var lip=ManateeGrazing.lip(position(),yBodyRot,getScale(),side);
        var tuft=claimed.above();
        var plant=server.getBlockState(tuft);
        if(!BlockPos.containing(lip).equals(tuft)||ManateeGrazing.kind(plant,server.getBlockState(tuft.above()))==null) {
            setNuzzle(0);
            return;
        }
        boolean working=nuzzleSide()==side;
        setNuzzle(side);
        if(!working||!ManateeGrazing.wispDue(elapsed,getUUID())) return;
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,plant),
                lip.x,lip.y,lip.z,3,.08,.045,.08,.015);
    }

    // ---------------------------------------------------------------- hurt, ducked and nursed

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) {
            setNuzzle(0);
            duckFor=DUCK_TICKS;duckSince=tickCount;
            var by=source.getEntity();
            duckFrom=by!=null?by.position():position();
            boatMotion=null;
        }
        return hurt;
    }
    /** Rolls and sinks to the bed, away from what ducked it, for {@link #DUCK_TICKS}. */
    private final class DuckGoal extends Goal {
        DuckGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private ManateeSlip slip;
        private Vec3 order;
        private double speed;
        private int recheck;

        @Override public boolean canUse() {
            return duckFor>0&&isAlive()&&isInWater()&&!isPassenger()
                    &&(boatMotion==null||boatReady());
        }
        @Override public boolean canContinueToUse() {return canUse();}
        @Override public boolean requiresUpdateEveryTick() {return true;}

        @Override public void start() {
            if(boatMotion==null)return;
            getNavigation().stop();
            getMoveControl().setWait();
            slip=ManateeSlip.choose(level(),getBoundingBox(),position(),duckFrom,boatMotion,getLookAngle());
            recheck=tickCount+5;
        }

        private void coast() {
            var move=getMoveControl();
            if(order!=null&&move.hasWanted()&&move.getSpeedModifier()==speed
                    &&move.getWantedX()==order.x&&move.getWantedY()==order.y&&move.getWantedZ()==order.z)
                move.setWait();
            order=null;
            slip=null;
        }

        @Override public void stop() {
            coast();
            if(boatMotion!=null) {boatMotion=null;duckFor=0;}
        }

        @Override public void tick() {
            if(!canUse()) {stop();return;}
            if(boatMotion!=null) {
                if(slip==null)return;
                double pace=slip.speed(position(),getDeltaMovement(),getLookAngle());
                if(pace==0||tickCount>=recheck&&!slip.clear(level(),getBoundingBox(),position())) {
                    coast();
                    return;
                }
                if(tickCount>=recheck)recheck=tickCount+5;
                order=slip.aim();
                speed=pace;
                getMoveControl().setWantedPosition(order.x,order.y,order.z,speed);
                return;
            }
            // Damage can replace a boat startle before the selector runs again.
            if(slip!=null)coast();
            var away=position().subtract(duckFrom==null?position():duckFrom);
            away=new Vec3(away.x,0,away.z);
            away=away.lengthSqr()<1e-4?new Vec3(getLookAngle().x,0,getLookAngle().z):away.normalize();
            // down to the bed: the first solid block under it, and a hand over it
            var cursor=new BlockPos.MutableBlockPos(getBlockX(),getBlockY(),getBlockZ());
            int low=level().getMinY();
            while(cursor.getY()>low&&level().getFluidState(cursor).is(net.minecraft.tags.FluidTags.WATER)) cursor.move(0,-1,0);
            double y=cursor.getY()+1.5;
            getMoveControl().setWantedPosition(getX()+away.x*6,Math.min(y,getY()),getZ()+away.z*6,1.4);
        }
    }
    /** The calf under its mother's flipper: when it has settled at her flank and she is idle or resting, it moves in and nurses for
     *  80 to 160 ticks, at most once a minute. */
    private final class NurseGoal extends Goal {
        private static final double SPEED=.6;
        private Manatee nursing;
        private Vec3 destination;
        NurseGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(nurseIn>0||!isInWater()) return false;
            return inReach(mother());
        }
        private boolean inReach(Manatee m) {
            return m!=null&&m.isInWater()&&distanceToSqr(m)<=(CALF_SETTLE+1)*(CALF_SETTLE+1)
                    &&(m.pose()==Pose.IDLE||m.pose()==Pose.REST);
        }
        @Override public boolean canContinueToUse() {
            return nurseFor>0&&isInWater()&&nursing==mother()&&inReach(nursing);
        }
        @Override public void start() {
            nursing=mother();
            nurseLen=NURSE_MIN+random.nextInt(NURSE_MAX-NURSE_MIN+1);
            nurseFor=nurseLen;
        }
        @Override public void stop() {
            if(nursing==null&&nurseFor==0) return;
            if(destination!=null&&moveControl.hasWanted()&&moveControl.getSpeedModifier()==SPEED
                    &&moveControl.getWantedX()==destination.x&&moveControl.getWantedY()==destination.y
                    &&moveControl.getWantedZ()==destination.z) moveControl.setWait();
            destination=null;
            nursing=null;
            nurseIn=NURSE_GAP;
            nurseFor=0;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            var m=nursing;
            nurseFor--;
            // under her flipper: an offset from her side, not a block
            double yaw=Math.toRadians(m.getYRot());
            double side=Math.cos(yaw)*.55,fore=Math.sin(yaw)*-.55;
            destination=new Vec3(m.getX()+side,m.getY()-.15,m.getZ()-fore);
            moveControl.setWantedPosition(destination.x,destination.y,destination.z,SPEED);
            getLookControl().setLookAt(m,30,30);
        }
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            nuzzleO=nuzzle;
            nuzzle=Mth.approach(nuzzle,pose()==Pose.GRAZE&&!isBaby()?nuzzleSide():0,.1F);
            return;
        }
        if(fed>0) fed--;
        if(restFor>0) restFor--;
        else if(--restThink<=0) {
            restThink=REST_THINK;
            if(!isBaby()&&random.nextInt(6)==0) restFor=REST_BOUT_MIN+random.nextInt(REST_BOUT_MAX-REST_BOUT_MIN+1);
        }
        if(nurseIn>0) nurseIn--;
        boolean ducking=duckFor>0;
        if(ducking&&--duckFor==0)boatMotion=null;
        // the dive clock: a dive starts the tick the eyes go under, with the budget its rest decides
        if(isUnderWater()) {
            if(!diving) {diving=true;underSince=tickCount;diveBudget=budget(random,restFor>0);}
        } else diving=false;
        if(level() instanceof ServerLevel server) {
            // the claim lives as long as the dive does
            if(claimed!=null&&stage!=DiveForageGoal.Stage.NONE&&tickCount%40==0)
                ManateeGrazing.hold(Spots.Claims.of(server),claimed,getUUID(),server.getGameTime());
            // the boat: one box, once in twenty ticks
            if(!ducking&&(tickCount+getId())%BOAT_EVERY==0) boatScan();
            if(stage==DiveForageGoal.Stage.WORK&&claimed!=null) grazeWisps(server);
        }
        decidePose();
    }
    private boolean boatReady() {
        return !isNoAi()&&!isPassenger()&&!isVehicle()&&!isLeashed()&&isInWater()&&!breathing
                &&hasReserve()&&!emergency.active()&&!emergency.canUse();
    }
    /** The scan: a ridden boat moving over {@link #BOAT_FAST} in the box ducks it. */
    private void boatScan() {
        if(!boatReady())return;
        var box=AABB.ofSize(position().add(0,TALL/2,0),BOX_X,BOX_Y,BOX_Z);
        for(var boat:level().getEntitiesOfClass(AbstractBoat.class,box)) {
            var travel=ManateeSlip.motion(boat.getKnownMovement(),boat.getX()-boat.xo,boat.getZ()-boat.zo);
            if(boatDucks(!boat.getPassengers().isEmpty(),travel.horizontalDistance())) {
                duckFor=DUCK_TICKS;duckSince=tickCount;duckFrom=boat.position();
                boatMotion=travel;
                return;
            }
        }
    }
    private void decidePose() {
        float phase=0;
        Pose next;
        if(!isInWater()&&onGround()) next=Pose.STRANDED;
        else if(emergency.active()) next=breathing&&!isUnderWater()?Pose.BREATHE:Pose.RISE;
        else if(duckFor>0) {next=Pose.DUCK;phase=Math.clamp((tickCount-duckSince)/(float)DUCK_TICKS,0,1);}
        else if(nurseFor>0&&isBaby()) {next=Pose.NURSE;phase=1-nurseFor/(float)Math.max(1,nurseLen);}
        else if(breathing&&!isUnderWater()) next=Pose.BREATHE;
        else if(stage==DiveForageGoal.Stage.UP||returnForAir.active()) next=Pose.RISE;
        else if(stage==DiveForageGoal.Stage.DOWN) next=Pose.DESCEND;
        else if(stage==DiveForageGoal.Stage.WORK) {next=Pose.GRAZE;phase=Math.clamp((tickCount-stageSince)/(float)WORK_TICKS,0,1);}
        else if(restFor>0&&getDeltaMovement().horizontalDistanceSqr()<4e-4) next=Pose.REST;
        else next=getDeltaMovement().horizontalDistanceSqr()>4e-4?Pose.SWIM:Pose.IDLE;
        setPose(next,phase);
    }

    /** Held at the top for a breath: the dolphin's travel, then a hold at the surface with the nostrils out. */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        SwimControl.swimUnderRoof(this,input,0);
        if(!breathing) return;
        double top=SwimControl.surfaceAbove(this,4);
        if(Double.isNaN(top)) return;
        var v=getDeltaMovement();
        // the back just awash: the nostrils above the water, the back at most a block under it
        double target=top-(getEyeHeight()-.15);
        setDeltaMovement(v.x,v.y*.5+Math.clamp((target-getY())*.3,-.08,.08),v.z);
    }

    // ---------------------------------------------------------------- spawning and saving

    /** R202. In water, in the column rule and with seagrass near; a spawn egg goes anywhere. */
    public static boolean checkSpawnRules(EntityType<Manatee> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return ManateeContent.spawnable(level,pos);
    }
    @Override public int getBaseExperienceReward(ServerLevel level) {return 1+random.nextInt(3);}

    // ---------------------------------------------------------------- voices (MF-V4, manatee.md 8: quiet, like the bear's)

    /** The animal's name in its events: {@code mob.manatee.breath|chirp|chew|calf.squeak}. */
    public static final String ANIMAL="manatee";
    /** PURE. The voice of one ambient call: at the top of a dive ({@link BreathGoal} calls {@link #playAmbientSound} on one surfacing in three,
     *  and {@code holdSurface(true)} is already set) it is the breath, the most heard sound; otherwise the calf calls in its own voice and a
     *  mother with her calf near chirps to it; a manatee alone is quiet. */
    public static String ambientPart(boolean breathing,boolean calf,boolean calfNear) {
        if(breathing) return "breath";
        if(calf) return "calf.squeak";
        return calfNear?"chirp":null;
    }
    @Override protected SoundEvent getAmbientSound() {
        if(level().isClientSide()) return null;
        String part=ambientPart(breathing,isBaby(),!isBaby()&&calfNear());
        return part==null?null:FaunaVoice.of(ANIMAL,part);
    }
    /** The contact calls are an occasional thing: roughly one in ten seconds (the water animals' default is 120 ticks). */
    @Override public int getAmbientSoundInterval() {return 200;}
    /** Whether a calf of this mother is within 16 blocks (only asked when an ambient call is due). */
    private boolean calfNear() {
        return !level().getEntitiesOfClass(Manatee.class,getBoundingBox().inflate(16),m->m.isBaby()&&getUUID().equals(m.motherId())).isEmpty();
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Fed",fed);
        if(motherId!=null) output.putString("Mother",motherId.toString());
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        fed=input.getIntOr("Fed",0);
        var id=input.getStringOr("Mother","");
        try {motherId=id.isEmpty()?null:UUID.fromString(id);} catch(IllegalArgumentException bad) {motherId=null;}
    }
}
