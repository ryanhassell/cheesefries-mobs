package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.CuttlefishRules.Alarm;
import org.realisticworldgen.fabric.fauna.CuttlefishRules.By;
import org.realisticworldgen.fabric.fauna.CuttlefishRules.Mode;
import org.realisticworldgen.fabric.fauna.CuttlefishRules.Skin;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.PreyFright;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.StrikeBurst;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.WildPrey;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** MORE FAUNA MF-B16 (design/more-fauna/cuttlefish.md 5). The common cuttlefish: a cod-sized, flat, finned oval that hangs a block over
 *  the bed in the colour of the bed, stalks a fish with a moving "passing clouds" display and takes it with two tentacles, and
 *  answers a threat with a pale flash, a cloud of ink and a backward jet. It never attacks anyone.
 *
 *  <p>Four goals and the mind's own thinking (at most ten): {@link FrightGoal} (1), {@link HuntGoal} (2), {@link SettleGoal} (4) and
 *  {@link HoverGoal} (5). Every rule is in {@link CuttlefishRules}; every destination goes through {@link LooseSpots}, so twelve
 *  over one bed do not choose one block. No block is changed (the settle only throws particles of the bed).
 *
 *  <p>Synced: the {@link Mode} and the {@link Skin} byte (one whole-skin swap on the tick it changes), nothing else; the client derives
 *  the fin phase, the arm raise, the flattening and the tentacle from the mode and the ticks it has been in it. */
public final class Cuttlefish extends WaterAnimal implements Mind.Holder,SmallFauna,MobBehaviour.Prey {
    private static final Skin[] SKINS=Skin.values();
    static final EntityDataAccessor<Byte> SKIN=SkinStates.define(Cuttlefish.class);
    static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(Cuttlefish.class,EntityDataSerializers.BYTE);

    public static final double MAX_HEALTH=6,MOVEMENT_SPEED=.1,SWIM_TOP=.1;
    /** A meal feeds this much. */
    public static final float WORTH=.30F;

    private boolean stocked;
    private Mind mind;
    private final CuttlefishRules.BedSense bedSense=new CuttlefishRules.BedSense(Skin.SAND);
    private final CuttlefishRules.Appetite appetite=new CuttlefishRules.Appetite();
    private final CuttlefishRules.Escape escape=new CuttlefishRules.Escape();
    private final Alarm alarm=new Alarm();
    /** The mode it has been in this many ticks (both sides count it). */
    int modeAge;
    private Mode clientMode=Mode.HOVER;
    /** Set by a hurt or a cancelled take: the fright goal jets on its next look. */
    boolean hurtPending;
    private boolean inkedThisAlarm;
    /** Where the last threat was (the jet runs away from it) and where it fled from (the next hover point is far from it). */
    private Vec3 fearAt,fledFrom;
    private double headingX=1,headingZ;
    private Vec3 inkAt;
    private int inkAge=-1;
    private double lastThreatDistance=Double.MAX_VALUE;
    private final CuttlefishWatch watch=new CuttlefishWatch();
    private Vec3 watchedAt=Vec3.ZERO;
    private UUID watched;
    private int watchedTick;
    /** Test hook: null means the level's own clock; otherwise whether it is day. */
    Boolean dayOverride;
    /** Counters a test reads. */
    public int meals,strikes,jets,settles,flicks;
    /** Client only: eased values of the render contract. */
    private float armRaiseV,armRaiseO,flattenV,flattenO,finV,finO;
    private int clientInkAge=-1;

    public Cuttlefish(EntityType<? extends Cuttlefish> type,Level level) {
        super(type,level);
        moveControl=new SwimControl<>(this,85,10,SwimControl.factor(SWIM_TOP,MOVEMENT_SPEED),.1F);
        setPathfindingMalus(PathType.WATER,0);
        double angle=random.nextDouble()*Math.PI*2;
        headingX=Math.cos(angle);headingZ=Math.sin(angle);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.CUTTLEFISH,random);return mind;}
    @Override public boolean canBreatheUnderwater() {return true;}

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(1,new FrightGoal());
        goalSelector.addGoal(2,new HuntGoal());
        goalSelector.addGoal(4,new SettleGoal());
        goalSelector.addGoal(5,new HoverGoal());
    }

    // ---------------------------------------------------------------- state

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        SkinStates.init(data,SKIN);
        data.define(MODE,(byte)Mode.HOVER.ordinal());
    }
    public Mode mode() {return Mode.values()[Math.clamp(entityData.get(MODE),(byte)0,(byte)(Mode.values().length-1))];}
    void setMode(Mode mode) {
        if(mode()==mode) return;
        entityData.set(MODE,(byte)mode.ordinal());
        modeAge=0;
    }
    public Skin skin() {return SkinStates.get(entityData,SKIN,SKINS);}
    boolean setSkin(Skin skin) {return SkinStates.set(entityData,SKIN,skin,SKINS);}
    public Alarm alarm() {return alarm;}
    public CuttlefishRules.Escape escape() {return escape;}
    public CuttlefishRules.Appetite appetite() {return appetite;}
    public CuttlefishRules.BedSense bedSense() {return bedSense;}
    boolean day() {return dayOverride!=null?dayOverride:Math.floorMod(level().getDefaultClockTime(),24000L)<13000L;}
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}

    // ---------------------------------------------------------------- the swim

    /** A swimmer's travel: the push its control asks for, the water takes a tenth back, nothing sinks it. */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        if(mode()==Mode.SETTLE&&settledStill) {setDeltaMovement(Vec3.ZERO);return;}
        SwimControl.swim(this,input,0);
    }
    /** SETTLE: lying on the bed (the goal sets and clears it). */
    boolean settledStill;

    // ---------------------------------------------------------------- the render contract (cuttlefish.md 9)

    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFFL)/65535F;}
    public boolean inWater() {return isInWater();}
    /** Ticks into a settle (the fin flicks, then the rest). */
    public int settleAge() {return mode()==Mode.SETTLE?modeAge:0;}
    public float fin(float partial) {return Mth.lerp(partial,finO,finV);}
    public float armRaise(float partial) {return Mth.lerp(partial,armRaiseO,armRaiseV);}
    public float flatten(float partial) {return Mth.lerp(partial,flattenO,flattenV);}
    /** 0..1..0 through a strike's six ticks. */
    public float tentacle() {return tentacle(0);}
    public float tentacle(float partial) {
        return mode()==Mode.STRIKE&&isInWater()?CuttlefishRules.tentacleAt(modeAge+Math.clamp(partial,0F,1F)):0F;
    }
    /** Ticks since the ink went up (client; -1 when none). */
    public int inkAge() {return clientInkAge;}

    // ---------------------------------------------------------------- items, sounds, spawning

    /** The animal's name in its events (MF-V4, cuttlefish.md 8): {@code mob.cuttlefish.squirt|flick|strike}. Quiet and its own: it borrows no vanilla
     *  sound, has no ambient voice and no young. */
    public static final String ANIMAL="cuttlefish";
    private void say(String part) {FaunaVoice.say(this,ANIMAL,part,1F);}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return null;}
    @Override protected SoundEvent getDeathSound() {return null;}
    @Override public int getMaxSpawnClusterSize() {return 1;}

    /** Water over a bed the column rule knows; an egg may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<Cuttlefish> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.BUCKET) return true;
        return CuttlefishContent.inCuttleBed(level,pos);
    }

    // ---------------------------------------------------------------- the prey side: the ink escape

    @Override public boolean takeableBy(PathfinderMob hunter) {return isAlive()&&isInWater();}
    @Override public float worth() {return WORTH;}
    /** Resolve the escape before a reef shark records a meal. If the ink is spent, leave
     * the ordinary take to the strike goal. There is only one call to taken per bite. */
    public boolean repelBite(PathfinderMob hunter) {
        if(!escape.ink().ready(level().getGameTime()))return false;
        taken(hunter);
        return true;
    }
    /** A hunter has it. With ink ready the first take fails (it inks, jets and lives); otherwise it is eaten whole. */
    @Override public void taken(PathfinderMob hunter) {
        var verdict=escape.struck(level().getGameTime(),By.MOB);
        if(verdict.inked()) inkBurst();
        if(verdict.jet()) alarmNow(hunter.position(),verdict.inked());
        if(verdict.cancelled()) return;
        MobBehaviour.Prey.super.taken(hunter);
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        var by=source.getEntity() instanceof Player?By.PLAYER:source.getEntity() instanceof LivingEntity?By.MOB:By.OTHER;
        var verdict=escape.struck(level.getGameTime(),by);
        if(verdict.inked()) inkBurst();
        if(verdict.jet()) alarmNow(source.getEntity()!=null?source.getEntity().position():null,verdict.inked());
        if(verdict.cancelled()) return false;
        return super.hurtServer(level,source,damage);
    }
    private void alarmNow(Vec3 from,boolean inked) {
        hurtPending=true;
        if(from!=null) fearAt=from;
        if(inked) inkedThisAlarm=true;
    }
    /** The ink goes up: the event the client turns into 20 particles, and the pseudomorph's 4 more every 5 ticks for 40. */
    private void inkBurst() {
        StrikeBurst.broadcast(this);
        say("squirt");   // MF-V4: once per burst (the pseudomorph's later puffs are silent)
        inkAt=position().add(0,getBbHeight()*.5,0);
        inkAge=0;
    }

    @Override public void handleEntityEvent(byte event) {
        if(StrikeBurst.onEvent(this,event,ParticleTypes.SQUID_INK,CuttlefishRules.INK_NOW)) {clientInkAge=0;return;}
        super.handleEntityEvent(event);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {clientTick();return;}
        serverStep();
    }

    /** What it does each server tick after vanilla's own step. Package-private so a test drives it on the plain test level. */
    void serverStep() {
        if(watch.diver()!=null) watchFish();
        if(!isInWater()) return;
        modeAge++;
        if(inkAge>=0) {
            if(inkAge>0&&inkAge<=CuttlefishRules.INK_FOR&&inkAge%CuttlefishRules.INK_EVERY==0)
                StrikeBurst.burst(level(),inkAt,ParticleTypes.SQUID_INK,CuttlefishRules.INK_MORE);
            if(++inkAge>CuttlefishRules.INK_FOR) inkAge=-1;
        }
        updateSkin();
    }

    private static boolean offering(Player p) {
        return p.isAlive()&&!p.isRemoved()&&!p.isSpectator()&&!p.isCreative()&&!p.isSprinting()
                &&p.isUnderWater()&&CuttlefishWatch.offered(p.getMainHandItem(),p.getOffhandItem());
    }

    private void watchFish() {
        long now=level().getGameTime();
        boolean quiet=isAlive()&&isUnderWater()&&!isNoAi()&&!isPassenger()&&!isVehicle()
                &&hurtTime==0&&!hurtPending&&alarm.phase()==Alarm.Phase.CALM&&getTarget()==null
                &&getDeltaMovement().lengthSqr()<.04*.04;
        if(!CuttlefishWatch.available(mode(),quiet,appetite.sated(now),WildlifeCourtship.seeking(this,now))
                ||!(level().getEntity(watch.diver()) instanceof Player p)||!offering(p)) {
            if(watch.showing()&&!isInWater()) setSkin(bedSense.skin());
            watch.stop();
            return;
        }
        float yaw=watch.step(level(),now,getBoundingBox().getCenter(),yBodyRot,p.getEyePosition(),p.getLookAngle());
        if(watch.diver()!=null) {
            setYRot(yaw);
            yBodyRot=yHeadRot=yaw;
        }
    }

    /** The passing bands also accompany the brief raised-arm sighting. */
    void updateSkin() {
        if(watch.showing()&&mode()==Mode.HOVER) {setSkin(Skin.CLOUDS);return;}
        Skin target=switch(mode()) {
            case STALK,STRIKE->Skin.CLOUDS;
            case DEIMATIC,JET->Skin.PALE;
            default->bedSense.update(level().getGameTime(),()->CuttlefishRules.readBed(level(),blockPosition(),CuttlefishRules.READ_DOWN));
        };
        setSkin(target);
    }

    private void clientTick() {
        var mode=mode();
        if(mode!=clientMode) {clientMode=mode;modeAge=0;} else modeAge++;
        armRaiseO=armRaiseV;flattenO=flattenV;finO=finV;
        armRaiseV=CuttlefishWatch.arms(armRaiseV,mode,skin());
        flattenV=Math.clamp(flattenV+(mode==Mode.DEIMATIC?.2F:-.2F),0F,1F);
        // The fin wave: a phase that runs faster the faster it swims, and is tucked (stopped) in a jet.
        finV+=mode==Mode.JET?0F:.2F+(float)(getDeltaMovement().horizontalDistance()/SWIM_TOP)*.6F;
        if(clientInkAge>=0&&++clientInkAge>CuttlefishRules.INK_FOR) clientInkAge=-1;
    }

    // ---------------------------------------------------------------- helpers

    private void faceToward(double dx,double dz) {
        float yaw=(float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90F;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
    }
    private boolean water(BlockPos p) {return level().getFluidState(p).is(FluidTags.WATER);}
    private boolean sturdy(BlockPos p) {return level().getBlockState(p).isFaceSturdy(level(),p,Direction.UP);}
    private boolean softBed(BlockPos p) {return Flounder.softBed(level().getBlockState(p));}

    /** Whether it may take this one: the strict rule (herring, a wild cod or tropical fish) and nothing kept or owned. */
    boolean accepts(LivingEntity e) {
        return e!=this&&e.isAlive()&&e.isInWater()&&!e.isPassenger()
                &&CuttlefishRules.takes(FoodWeb.id(e),e.getScale(),FoodWeb.edible(e),e instanceof Player,FoodWeb.kept(e),WildPrey.ok(e));
    }

    // ---------------------------------------------------------------- goal 1: the flash, the ink, the jet

    /** The fright. On its own 20-tick beat it asks the mind and the nearest player; a threat flashes it pale (DEIMATIC) for at least
     *  ten ticks, then (threat within 3, or closing) it inks and jets backwards, then rests and takes the bed colour again at a hover point
     *  at least eight blocks from where it fled. Any hurt jets at once. */
    final class FrightGoal extends Goal {
        private boolean threatened,closing;
        private double distance=Double.MAX_VALUE;
        private Alarm.Phase last=Alarm.Phase.CALM;
        FrightGoal() {setFlags(EnumSet.of(Flag.MOVE));}

        private boolean beat() {return (tickCount+getId())%CuttlefishRules.SCAN_EVERY==0;}

        void resample() {
            Entity feared=mind().threat();
            double fd=feared!=null?distanceTo(feared):Double.MAX_VALUE;
            Player p=level().getNearestPlayer(getX(),getY(),getZ(),CuttlefishRules.SPEED_WITHIN,EntitySelector.NO_CREATIVE_OR_SPECTATOR);
            double pd=Double.MAX_VALUE,speed=0;boolean sprint=false;
            if(p!=null) {
                pd=Math.sqrt(distanceToSqr(p));sprint=p.isSprinting();
                if(p.getUUID().equals(watched)) speed=p.position().distanceTo(watchedAt)/Math.max(1,tickCount-watchedTick);
                watched=p.getUUID();watchedAt=p.position();watchedTick=tickCount;
            } else watched=null;
            threatened=CuttlefishRules.threatened(fd,pd,speed,sprint);
            watch.notice(level().getGameTime(),!threatened&&p!=null&&mode()==Mode.HOVER&&offering(p)?p.getUUID():null);
            double nearest=Math.min(fd,pd);
            closing=nearest<lastThreatDistance-.05;
            lastThreatDistance=nearest;
            distance=nearest;
            if(threatened) fearAt=fd<=pd&&feared!=null?feared.position():p!=null?p.position():fearAt;
        }

        @Override public boolean canUse() {
            if(level().isClientSide()||!isInWater()) return false;
            if(alarm.phase()!=Alarm.Phase.CALM) return true;
            boolean due=beat();
            if(!hurtPending&&!due) return false;
            if(due) resample(); else threatened=false;
            boolean hurt=hurtPending;
            hurtPending=false;
            alarm.tick(level().getGameTime(),threatened,distance,closing,hurt);
            return alarm.phase()!=Alarm.Phase.CALM;
        }
        @Override public boolean canContinueToUse() {return alarm.phase()!=Alarm.Phase.CALM&&isInWater();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {last=Alarm.Phase.CALM;enter(alarm.phase());last=alarm.phase();}
        @Override public void stop() {
            last=Alarm.Phase.CALM;
            inkedThisAlarm=false;
            fledFrom=position();
            settledStill=false;
            setMode(Mode.HOVER);
        }
        @Override public void tick() {
            if(beat()) resample();
            boolean hurt=hurtPending;
            hurtPending=false;
            var after=alarm.tick(level().getGameTime(),threatened,distance,closing,hurt);
            if(after!=last) {enter(after);last=after;}
            switch(after) {
                case DEIMATIC->{
                    setDeltaMovement(getDeltaMovement().scale(.5));
                    if(fearAt!=null) faceToward(fearAt.x-getX(),fearAt.z-getZ());
                }
                case JET->{
                    setDeltaMovement(headingX*CuttlefishRules.JET_SPEED,.02,headingZ*CuttlefishRules.JET_SPEED);
                    if(horizontalCollision) setDeltaMovement(getDeltaMovement().scale(.2));
                }
                default->{}
            }
        }
        private void enter(Alarm.Phase phase) {
            switch(phase) {
                case DEIMATIC->{settledStill=false;setMode(Mode.DEIMATIC);}
                case JET->beginJet();
                default->{}
            }
        }
        /** Away from the threat, a little off straight so two startled by one thing do not jet down one line; mantle first (it faces the threat). */
        private void beginJet() {
            settledStill=false;
            jets++;
            double ax=-headingX,az=-headingZ;
            if(fearAt!=null) {ax=getX()-fearAt.x;az=getZ()-fearAt.z;}
            if(ax*ax+az*az<1e-6) {double a=random.nextDouble()*Math.PI*2;ax=Math.cos(a);az=Math.sin(a);}
            double a=Math.atan2(az,ax)+(random.nextDouble()-.5)*CuttlefishRules.JET_JITTER;
            headingX=Math.cos(a);headingZ=Math.sin(a);
            faceToward(-headingX,-headingZ);
            setMode(Mode.JET);
            // The ink goes up with the jet when a hurt has not already sent it.
            if(!inkedThisAlarm) {
                inkedThisAlarm=true;
                if(escape.ink().fire(level().getGameTime())) inkBurst();
            }
        }
    }

    // ---------------------------------------------------------------- goal 2: stalk and strike

    /** The hunt. Hungry (not sated), a scan every 20 ticks in ONE box (its hitbox grown by 6 x 3 x 6, at most eight candidates examined),
     *  one fish nobody else is stalking; CLOUDS skin, arms up, a creep at .3 of cruise to a point a block from it, then the strike:
     *  tentacles out over three ticks, the take on the third, back by the sixth. One strike in three misses and the fish darts four
     *  blocks. On the take every other fish of the scan gets one {@link PreyFright} shove. Gives up after 200 ticks. */
    final class HuntGoal extends Goal {
        private LivingEntity prey;
        private BlockPos claimed;
        private List<LivingEntity> others=List.of();
        private int stalkAge,nextScan=-1;
        private CuttlefishStrike cast;
        private boolean miss;
        private long restUntil;
        HuntGoal() {setFlags(EnumSet.of(Flag.MOVE));}

        @Override public boolean canUse() {
            if(level().isClientSide()||!isInWater()||alarm.phase()!=Alarm.Phase.CALM||hurtPending) return false;
            long now=level().getGameTime();
            if(appetite.sated(now)||now<restUntil) return false;
            if(nextScan<0)nextScan=tickCount+Math.floorMod(-tickCount-getId(),CuttlefishRules.SCAN_EVERY);
            if(tickCount<nextScan||!calm()) return false;
            nextScan=tickCount+CuttlefishRules.SCAN_EVERY;
            var box=getBoundingBox().inflate(CuttlefishRules.SCAN_X,CuttlefishRules.SCAN_Y,CuttlefishRules.SCAN_X);
            var found=new ArrayList<LivingEntity>();
            int seen=0;
            for(var e:level().getEntitiesOfClass(LivingEntity.class,box,e->e!=Cuttlefish.this&&e.isAlive()&&!e.isPassenger())) {
                if(++seen>CuttlefishRules.MAX_CANDIDATES) break;
                if(accepts(e)) found.add(e);
            }
            if(found.isEmpty()) return false;
            var pick=CuttlefishRules.pickPrey(random,found,e->distanceToSqr(e),Entity::blockPosition,Spots.Claims.of(level()),getUUID(),now);
            if(pick==null) return false;
            prey=pick;
            claimed=pick.blockPosition();
            others=new ArrayList<>(found);
            others.remove(pick);
            return true;
        }
        private Vec3 centre() {return getBoundingBox().getCenter();}
        private boolean calm() {
            return isAlive()&&isInWater()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&hurtTime==0
                    &&alarm.phase()==Alarm.Phase.CALM&&!hurtPending&&!WildlifeCourtship.seeking(Cuttlefish.this,level().getGameTime());
        }
        private boolean fair(LivingEntity fish) {
            return fish!=null&&fish.level()==level()&&!fish.isRemoved()&&!fish.isVehicle()&&accepts(fish);
        }
        @Override public boolean canContinueToUse() {
            if(!calm())return false;
            if(cast!=null&&cast.recovering())return !cast.done();
            return fair(prey)&&distanceToSqr(prey)<=64&&(cast!=null||stalkAge<CuttlefishRules.STALK_GIVE_UP);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            stalkAge=0;cast=null;settledStill=false;
            setMode(Mode.STALK);
        }
        private void release() {
            if(claimed!=null) Spots.Claims.of(level()).release(claimed,LooseSpots.PREY,getUUID());
            claimed=null;prey=null;others=List.of();
        }
        @Override public void stop() {
            if(cast==null&&prey==null)return;
            release();cast=null;
            if(mode()==Mode.STALK||mode()==Mode.STRIKE) {
                getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
                setMode(Mode.HOVER);
            }
            restUntil=level().getGameTime()+CuttlefishRules.HUNT_REST;
        }
        @Override public void tick() {
            // The selector also ticks goals between continuation checks.
            if(!canContinueToUse()) {stop();return;}
            if(cast==null) {
                stalkAge++;
                var fish=prey.getBoundingBox();
                var here=centre();
                var stand=CuttlefishStrike.stalk(here,fish.getCenter(),prey.getDeltaMovement());
                getLookControl().setLookAt(prey,60,30);
                var facing=Vec3.directionFromRotation(0,yBodyRot);
                cast=CuttlefishStrike.launch(level(),here,facing,fish);
                if(cast==null) {
                    var d=stand.subtract(here);
                    var step=d.lengthSqr()>1?d.normalize():d;
                    if(!CuttlefishStrike.water(level(),getBoundingBox().expandTowards(step))) {stop();return;}
                    var next=here.add(step);
                    getMoveControl().setWantedPosition(next.x,next.y-getBbHeight()*.5,next.z,CuttlefishRules.CREEP);
                    return;
                }
                if(!Spots.Claims.of(level()).refresh(claimed,LooseSpots.PREY,getUUID(),level().getGameTime())) {stop();return;}
                strikes++;
                miss=random.nextInt(CuttlefishRules.MISS_ONE_IN)==0;
                getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
                faceToward(cast.heading().x,cast.heading().z);
                setMode(Mode.STRIKE);
            }
            var frame=cast.advance(level(),centre(),prey==null?null:prey.getBoundingBox());
            if(frame==null) {stop();return;}
            if(!cast.recovering()||frame.snap())setDeltaMovement(frame.motion());
            if(!frame.snap())return;
            if(!Spots.Claims.of(level()).refresh(claimed,LooseSpots.PREY,getUUID(),level().getGameTime())) {stop();return;}
            say("strike");
            var here=centre();
            others.removeIf(e->!fair(e)||PreyFright.shoaled(e)
                    ||!CuttlefishStrike.nearby(level(),here,e.getBoundingBox(),e.getDeltaMovement()));
            PreyFright.list(Cuttlefish.this,others,PreyFright.MAX);
            if(frame.contact()) {
                if(miss) {
                    var dart=CuttlefishStrike.escape(level(),here,prey.getBoundingBox(),prey.getDeltaMovement());
                    if(dart.lengthSqr()>0)prey.setDeltaMovement(dart);
                } else eat(prey);
            }
            // No victim or reservation is needed for the return stroke.
            release();
        }
        private void eat(LivingEntity target) {
            if(!accepts(target)) return;
            var id=FoodWeb.id(target);
            FoodWeb.ate(FoodWeb.CUTTLEFISH,id);
            if(level() instanceof ServerLevel server)
                server.sendParticles(ParticleTypes.BUBBLE,target.getX(),target.getY()+target.getBbHeight()*.5,target.getZ(),4,.1,.1,.1,.02);
            mind().ate(target.blockPosition(),CuttlefishRules.worth(id));
            appetite.ate(level().getGameTime());
            meals++;
            if(target instanceof MobBehaviour.Prey eaten) eaten.taken(Cuttlefish.this);
            else target.discard();
        }
    }

    // ---------------------------------------------------------------- goal 4: settle and flick

    /** Fed, by day, over a soft bed: it lowers onto the bed (one cell, claimed alone), flicks it over its back for twenty ticks (six
     *  particles of the bed block, no block change) and rests 400 to 1200 ticks. */
    final class SettleGoal extends Goal {
        private BlockPos cell;
        private Vec3 point;
        private int restLeft,goingFor;
        private boolean lying;
        private long notBefore;
        SettleGoal() {setFlags(EnumSet.of(Flag.MOVE));}

        @Override public boolean canUse() {
            if(level().isClientSide()||!isInWater()||alarm.phase()!=Alarm.Phase.CALM||hurtPending) return false;
            long now=level().getGameTime();
            if(now<notBefore||!appetite.sated(now)||!day()||random.nextInt(40)!=0) return false;
            var env=new Spots.LevelEnv(level());
            var got=CuttlefishRules.settleCell(env,Spots.Claims.of(level()),getUUID(),blockPosition(),random,
                    c->CuttlefishRules.settleable(Cuttlefish.this::water,Cuttlefish.this::softBed,c),now);
            if(got==null) return false;
            cell=got;
            point=LooseSpots.point(got,got.getY()+.05,random,LooseSpots.POINT_R);
            return true;
        }
        @Override public boolean canContinueToUse() {
            if(cell==null||!isInWater()||alarm.phase()!=Alarm.Phase.CALM||hurtPending) return false;
            return lying?restLeft>0:goingFor<200;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {lying=false;goingFor=0;restLeft=0;settles++;setMode(Mode.SWIM);}
        @Override public void stop() {
            if(cell!=null) Spots.Claims.of(level()).release(cell,LooseSpots.BED,getUUID());
            cell=null;lying=false;settledStill=false;
            notBefore=level().getGameTime()+CuttlefishRules.REST_MIN;
            if(mode()==Mode.SETTLE||mode()==Mode.SWIM) setMode(Mode.HOVER);
        }
        @Override public void tick() {
            if(cell==null) return;
            long now=level().getGameTime();
            if(!lying) {
                goingFor++;
                getMoveControl().setWantedPosition(point.x,point.y,point.z,.5);
                if(distanceToSqr(point)<.5*.5||Math.abs(getY()-point.y)<.2&&Math.hypot(getX()-point.x,getZ()-point.z)<.5) {
                    lying=true;settledStill=true;
                    restLeft=CuttlefishRules.FLICK_TICKS+CuttlefishRules.restTicks(random);
                    setMode(Mode.SETTLE);
                    Spots.Claims.of(level()).claim(cell,LooseSpots.BED,getUUID(),LooseSpots.BED_CAPACITY,now);
                }
                return;
            }
            restLeft--;
            setDeltaMovement(Vec3.ZERO);
            // the fin flicks of the first twenty ticks throw the bed over its back: six particles of the bed block, once, half way
            if(modeAge==CuttlefishRules.FLICK_TICKS/2&&level() instanceof ServerLevel server) {
                flicks++;
                say("flick");   // MF-V4: once per settle
                var bed=level().getBlockState(cell.below());
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,bed),getX(),getY()+.1,getZ(),CuttlefishRules.FLICK_PARTICLES,.3,.1,.3,.02);
            }
            if(tickCount%CuttlefishRules.READ_EVERY==0) Spots.Claims.of(level()).refresh(cell,LooseSpots.BED,getUUID(),now);
        }
    }

    // ---------------------------------------------------------------- goal 5: hover and drift

    /** Hangs one or two blocks over the bed, a slow drift to a new point every 100 to 300 ticks (a cell with room for two). After a fright
     *  the new point is at least eight blocks from where it fled. */
    final class HoverGoal extends Goal {
        private BlockPos cell;
        private Vec3 point;
        private int holdLeft=-1,swimFor,delay;
        HoverGoal() {setFlags(EnumSet.of(Flag.MOVE));}

        @Override public boolean canUse() {
            if(level().isClientSide()||!isInWater()||alarm.phase()!=Alarm.Phase.CALM) return false;
            if(delay>0) {delay--;return false;}
            long now=level().getGameTime();
            var env=new Spots.LevelEnv(level());
            final Vec3 far=fledFrom;
            var got=CuttlefishRules.hoverCell(env,Spots.Claims.of(level()),getUUID(),blockPosition(),random,
                    c->CuttlefishRules.hoverable(Cuttlefish.this::water,Cuttlefish.this::sturdy,c)
                            &&(far==null||Vec3.atCenterOf(c).distanceToSqr(far)>=CuttlefishRules.FLEE_FAR*CuttlefishRules.FLEE_FAR),now);
            if(got==null) {delay=40;return false;}
            cell=got;
            point=LooseSpots.point(got,got.getY()+.5,random,LooseSpots.POINT_R);
            return true;
        }
        @Override public boolean canContinueToUse() {
            if(cell==null||!isInWater()||alarm.phase()!=Alarm.Phase.CALM) return false;
            return holdLeft<0?swimFor<200:holdLeft>0;
        }
        @Override public void start() {holdLeft=-1;swimFor=0;fledFrom=null;setMode(Mode.SWIM);}
        @Override public void stop() {
            if(cell!=null) Spots.Claims.of(level()).release(cell,LooseSpots.HOVER,getUUID());
            cell=null;holdLeft=-1;
            delay=random.nextInt(20);
        }
        @Override public void tick() {
            if(cell==null) return;
            if(holdLeft<0) {
                swimFor++;
                getMoveControl().setWantedPosition(point.x,point.y,point.z,.6);
                if(distanceToSqr(point)<.6*.6||swimFor>=200) {holdLeft=CuttlefishRules.hoverTicks(random);setMode(Mode.HOVER);}
                return;
            }
            holdLeft--;
            if(tickCount%CuttlefishRules.READ_EVERY==0) Spots.Claims.of(level()).refresh(cell,LooseSpots.HOVER,getUUID(),level().getGameTime());
        }
    }
}
