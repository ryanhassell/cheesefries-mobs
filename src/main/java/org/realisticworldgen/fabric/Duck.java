package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.StandardLookControl;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdLife;
import org.realisticworldgen.fabric.bird.ForageTrips;
import org.realisticworldgen.fabric.bird.BirdRoutine;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.Courtship;
import org.realisticworldgen.fabric.bird.LooseFlock;
import java.util.UUID;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.bird.BirdMotion;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.DefendNestGoal;
import org.realisticworldgen.fabric.bird.NestingGoal;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.GroundForage;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.season.FaunaClimate;
import org.realisticworldgen.planet.season.SeasonCalendar;

/** R391. The dabbling duck of the prairie potholes -- a mallard, the waterfowl of the northern plains -- and the reason
 *  R391 can say "they are where the birds are" and mean it.
 *
 *  THE PLACE IS THE ANIMAL. It spawns only on a pothole that holds water ({@link MobSpawns#atPothole}), read from
 *  {@link org.realisticworldgen.planet.PrairiePotholes} at the level the generator laid it, so a scrape the year's mean
 *  leaves dry has no ducks on it and the plain's birds are on its standing ponds -- which is what the census can count
 *  offline, and what the blocks a player sees agree with.
 *
 *  WHAT IT DOES, and every piece of it is a thing a player standing on a pothole's shore sees:
 *  <ol>
 *  <li>PADDLE. It sits ON the water, riding at the surface, and paddles slowly from one part of the pond to another.</li>
 *  <li>DABBLE. It stops and TIPS UP: head and neck under, tail straight up in the air, for two to four seconds. A
 *      dabbling duck does not dive, and this upended stern is the silhouette that says "duck" from across a pond.</li>
 *  <li>LOAF. Now and then it walks out onto the mud or the grass at the edge and stands, preening.</li>
 *  <li>FLUSH. A player within {@link #FLUSH} blocks and the whole raft jumps straight up off the water -- a dabbler
 *      takes off vertically, it does not run along the surface like a diver -- and flies to another pond, which it
 *      finds by asking the same rule it spawns on. Nowhere to go, it circles off and away.</li>
 *  </ol>
 *
 *  AND IT NESTS, through the shared framework ({@link BirdBehaviour}): a SCRAPE in the grass near the water, alone, with
 *  a big clutch and a short brood, because ducklings leave the nest the day they hatch. */
public final class Duck extends AgeableMob implements Mind.Holder,BirdBehaviour.Nester,Brood.Chick,ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    /** Preserve the renderer's native UUID choice. Pairing can assign a different sex at spawn. */
    public boolean drakePlumage() {
        return (getUUID().getLeastSignificantBits() & 1L) == 0;
    }

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        // Only the server knows the saved pairing sex. Require both hen traits before drawing.
        return first && !male() && !drakePlumage();
    }

    public enum Work {PADDLE,DABBLE,LOAF,FLY,NEST,
        /** SF-2b: pecking at a worm on the shore, or at a prey afloat within reach ({@link GroundForage}). */
        FORAGE}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Duck.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Duck.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> SITTING=SynchedEntityData.defineId(Duck.class,EntityDataSerializers.BOOLEAN);

    /** Blocks at which it goes. A duck on open water lets a person closer than a heron does, and then goes all at once. */
    public static final double FLUSH=7;
    /** Ticks a dabble lasts, and a paddle between dabbles. */
    public static final int DABBLE_MIN=40,DABBLE_MAX=90,PADDLE_MIN=80,PADDLE_MAX=320,LOAF_MIN=200,LOAF_MAX=700;
    /** How far it looks for another pond to fly to when it is flushed, in blocks. */
    public static final int POND_LOOK=56;
    /** How high and fast it flies. Low and quick: a duck crossing between potholes is a few blocks over the grass. */
    public static final double CRUISE_HEIGHT=6,CRUISE_SPEED=.13,CLIMB=.085;

    /** BN-12. The idle acts of a duck on the shore (the routine runs while it LOAFS): preening, stretching, shaking the wet
     *  off, bathing, a doze; it has no perch and eats no dust. Declared BEFORE the kind that names it. */
    public static final BirdRoutine.Routine ROUTINE=new BirdRoutine.Routine(3.5,1.5,2,2,1,2,2.5,0,1,1.5,0);

    /** A SCRAPE in the grass, alone; eight to ten eggs; a stage of building every ten seconds; a sitting of four minutes;
     *  a brood of five, because ducklings feed themselves; one brood; and it goes for anything within six blocks. */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.SCRAPE,BirdBehaviour.ALONE,8,10,200,4800,6000,10,6,BirdEggs.Species.DUCK,false,
            false,org.realisticworldgen.fabric.bird.NestSites.Finder.HOLLOW_OR_GROUND)
            // BN-12: the drake pumps his head to a hen (HEAD_PUMP); the young are PRECOCIAL, they follow her in file.
            .lived(ROUTINE,Courtship.Display.HEAD_PUMP,0,BirdBehaviour.Young.PRECOCIAL);

    private int timer,span,scan;
    private long nextSieve=Long.MIN_VALUE;
    private BlockPos nestAt;
    /** BN-12. The pair, the sex, the act and the loose walk ({@link BirdLife}); a duckling's crouch; and whether a raft of
     *  adults or a mother is near (looked at once a second, not every tick). */
    private final BirdLife life=new BirdLife(getUUID());
    private int crouchTicks;
    private boolean rafted,mothered;
    private NestingGoal nesting;
    private ForageTrips.TripGoal trips;
    public ForageTrips.TripGoal forageTrip() {return trips;}
    private final BirdFlight wings=new BirdFlight(this,CRUISE_HEIGHT,CRUISE_SPEED,CLIMB);
    /** Client only, eased: how far it is tipped up, how far into flight, the wingbeat, and how far down on the nest. */
    public float tip,tipO,peck,peckO,flight,flightO,beat,beatO,brood,broodO;
    public float pump,pumpO;
    public boolean answering;
    private static final byte HEAD_PUMP=(byte)(BirdRoutine.Act.values().length+1+Courtship.Display.HEAD_PUMP.ordinal());
    private static final byte LEAD=101,ANSWER=102;
    private Duck displayingWith;
    private long lastLook;
    /** R430. Client only: the take-off (a dabbling duck SPRINGS straight up off the water), the climb and the landing,
     *  eased from the synced flight phase. */
    public final BirdMotion motion=new BirdMotion();
    /** R430. The flight's phase, sent: BirdFlight only runs on the server, and the model draws a landing. */
    private static final EntityDataAccessor<Byte> FLIGHT=BirdMotion.define(Duck.class);

    /** R433. What it knows, wants and fears ({@link Mind}), ticked from its own AI on the server; nothing the client
     *  draws reads it. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.DUCK,random);return mind;}
    public Duck(EntityType<? extends Duck> type,Level level) {
        super(type,level);
        span=PADDLE_MIN+random.nextInt(PADDLE_MAX-PADDLE_MIN);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,0);
        // R349: vanilla's walk on land and a real paddle on the water (SwimControl).
        moveControl=org.realisticworldgen.fabric.mob.SwimControl.amphibious(this,85,10,
                org.realisticworldgen.fabric.mob.SwimControl.factor(PADDLE_TOP,.18));
        // CourtshipGoal sets both acts and looks at its selected partner on each close tick.
        // Use that exact bird. A hen can still have an old act after an interrupted courtship.
        lookControl=new StandardLookControl(this) {
            @Override public void setLookAt(Entity target,float yaw,float pitch) {
                super.setLookAt(target,yaw,pitch);
                if(target instanceof Duck hen&&male()&&act()==HEAD_PUMP)displayTo(hen);
            }
        };
    }
    /** R349. Its top speed paddling, blocks a tick at a goal's speed of one: slow, and it is sitting on the water. */
    public static final double PADDLE_TOP=.10;
    public static AttributeSupplier.Builder createAttributes() {
        // ATTACK DAMAGE because DefendNestGoal strikes an intruder at the nest, and a mob without it cannot strike at all:
        // doHurtTarget reads the attribute and throws "Can't find attribute minecraft:attack_damage" on the server.
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6.0).add(Attributes.MOVEMENT_SPEED,.18)
                .add(Attributes.FLYING_SPEED,.5).add(Attributes.FOLLOW_RANGE,16)
                .add(Attributes.ATTACK_DAMAGE,1);
    }
    @Override protected PathNavigation createNavigation(Level level) {
        var ground=new net.minecraft.world.entity.ai.navigation.GroundPathNavigation(this,level);
        ground.setCanFloat(true);
        return ground;
    }
    @Override protected void registerGoals() {
        nesting=new NestingGoal(this,this);
        goalSelector.addGoal(1,new DefendNestGoal(this,this,NESTING.defend()));
        goalSelector.addGoal(2,nesting);
        // BN-12: ducklings FOLLOW the hen at slots in file; the idle routine runs while it loafs ashore; adults on water
        // drift as a loose raft round a leader; the drake courts a hen.
        goalSelector.addGoal(3,new Brood.FollowGoal(this,false));
        goalSelector.addGoal(4,new Courtship.CourtshipGoal(this,this));
        trips=new ForageTrips.TripGoal(this,this,this::feedingCell,
                ()->!nestBusy()&&mind().fear()<.2F,
                ()->mind().wants(Mind.Need.HUNGER)&&!forage.busy(),
                ()->working()==Work.FORAGE||working()==Work.DABBLE,
                ()->{life.stopWalk(this);life.releaseClaim(this);});
        goalSelector.addGoal(5,trips);
        goalSelector.addGoal(5,new LooseFlock.FlockGoal(this,this::rafting,2.2));
        goalSelector.addGoal(6,new BirdRoutine.RoutineGoal(this,this,()->working()==Work.LOAF&&mind().fear()<.2F));
    }
    /** Whether it drifts with a raft now: an adult on the water, not nesting, not wary. */
    private boolean rafting() {
        return !isBaby()&&nestAt==null&&isInWater()&&working()==Work.PADDLE&&mind().fear()<.45F;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.PADDLE.ordinal());
        data.define(PHASE,(byte)0);
        data.define(SITTING,false);
        data.define(FLIGHT,(byte)0);
    }
    public Work working() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public float phase() {
        byte code=entityData.get(PHASE);
        return code>100?0:Math.clamp(Math.abs(code)/100F,0,1);
    }
    private boolean readyToDisplay() {
        // An idle routine already running on the hen can count down only her act.
        var work=working();
        return act()==HEAD_PUMP&&actTicks()>0&&mate()==null&&isAlive()&&!isBaby()&&!isNoAi()&&!sitting()&&!nestBusy()
                &&!wings.flying()&&(work==Work.PADDLE||work==Work.LOAF)&&(onGround()||isInWater())
                &&!isPassenger()&&!isVehicle()&&getLeashData()==null&&!isOnFire()&&hurtTime==0&&getTarget()==null&&mind().fear()<.45F;
    }
    private void displayTo(Duck hen) {
        if(level().isClientSide()||hen.male()||hen.level()!=level()||distanceToSqr(hen)>9
                ||!readyToDisplay()||!hen.readyToDisplay())return;
        if(displayingWith!=hen) {
            endDisplay();
            if(hen.displayingWith!=null)return;
            displayingWith=hen;
            hen.displayingWith=this;
        }
        lastLook=hen.lastLook=level().getGameTime();
        // Feeding uses -100..100. The two display codes only apply while paddling or loafing.
        entityData.set(PHASE,LEAD);
        hen.entityData.set(PHASE,ANSWER);
    }
    private void checkDisplay() {
        var other=displayingWith;
        // The goal can run every other tick. Never keep a pose because only one act was cleared.
        if(other!=null&&(other.level()!=level()||level().getGameTime()-lastLook>2||distanceToSqr(other)>9
                ||male()==other.male()||!readyToDisplay()||!other.readyToDisplay()))endDisplay();
    }
    private void endDisplay() {
        var other=displayingWith;
        if(other==null)return;
        displayingWith=null;
        if(entityData.get(PHASE)>100)entityData.set(PHASE,(byte)0);
        if(other.displayingWith==this)other.endDisplay();
    }
    // SF-2b. Reuse PHASE. Positive is a water dip, negative a shore peck. Zero leaves the duck free to waddle.
    static byte foragePhase(float phase,boolean onGround,boolean inWater) {
        int percent=Math.clamp(Math.round(phase*100),0,100);
        return (byte)(inWater?Math.max(1,percent):onGround?-percent:0);
    }
    static boolean tips(Work work,byte phase) {
        return work==Work.DABBLE||work==Work.FORAGE&&phase>0&&phase<50;
    }
    // While loafing, 1..27 count two bill strokes on the mud. Display codes start at 101.
    private static final int PROBE_TICKS=2*GroundForage.PECK_TICKS;
    private static boolean probing(Work work,byte phase) {
        return work==Work.LOAF&&phase>0&&phase<PROBE_TICKS;
    }
    static float shorePeck(float old,Work work,byte phase) {
        if(probing(work,phase)) {
            phase=foragePhase((phase%GroundForage.PECK_TICKS)/(float)GroundForage.PECK_TICKS,true,false);
            work=Work.FORAGE;
        }
        // A full down-and-up stroke per peck. Blend back if the prey moves or the bird flushes.
        float dip=work==Work.FORAGE&&phase<0?Mth.sin(-phase*.01F*Mth.PI):0;
        return approach(old,dip*dip,.24F);
    }
    private void setWork(Work next) {
        if(next!=Work.PADDLE&&next!=Work.LOAF)endDisplay();
        if(next==Work.FLY) life.stopWalk(this);
        if(working()!=next) entityData.set(WORK,(byte)next.ordinal());
        timer=0;
        if(displayingWith==null)entityData.set(PHASE,(byte)0);
        span=switch(next) {
            case DABBLE->DABBLE_MIN+random.nextInt(DABBLE_MAX-DABBLE_MIN);
            case LOAF->LOAF_MIN+random.nextInt(LOAF_MAX-LOAF_MIN);
            default->PADDLE_MIN+random.nextInt(PADDLE_MAX-PADDLE_MIN);
        };
    }

    /** R391, R202. On the water or the wet shore of a prairie pothole that holds water today, and nowhere else. */
    public static boolean checkSpawnRules(EntityType<Duck> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return level.getRawBrightness(pos,0)>6&&MobSpawns.atPothole(level,pos);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        checkDisplay();
        wings.tick();
        BirdMotion.send(this,FLIGHT,wings);
        life.tickWalk();
        if(tickCount%20==3) lookAround();
        if(wings.flying()) {if(forage.busy()) forage.abandon(level().getGameTime(),false);if(working()!=Work.FLY) setWork(Work.FLY);return;}
        // It rides AT the surface: a little lift whenever its body is under, so it floats rather than sinks or bobs.
        if(isInWater()&&getFluidHeight(FluidTags.WATER)>.28) setDeltaMovement(getDeltaMovement().add(0,.045,0).multiply(.9,.8,.9));
        if(nestBusy()) {if(forage.busy()) forage.abandon(level().getGameTime(),false);if(working()!=Work.NEST) setWork(Work.NEST);return;}
        // R433: what it has NOTICED, not every player in a box: a duck sees nearly all the way round and a person on
        // the bank is watched -- the head comes up out of the dabble and the duck paddles off -- before the flush,
        // and when one goes the raft goes, to the same pond.
        mind().tick(this);
        if(BirdBehaviour.startled(this,mind())) {flush();return;}
        if(mind().fear()>=.45F&&(working()==Work.DABBLE||working()==Work.FORAGE)) {forage.abandon(level().getGameTime(),false);setWork(Work.PADDLE);}
        byte step=entityData.get(PHASE);
        if(step>0&&step<PROBE_TICKS&&entityData.get(WORK)==Work.LOAF.ordinal())
            entityData.set(PHASE,(byte)(step+1<PROBE_TICKS&&atMudEdge()?step+1:0));
        if(trips!=null&&trips.active()&&(working()==Work.LOAF||working()==Work.PADDLE)) {
            if(trips.atFood()) {
                if(onPond()) {
                    setWork(Work.DABBLE);
                    playSound(AtmosphereContent.voice("duck","dabble"),.5F,.9F+random.nextFloat()*.2F);
                } else {
                    if(working()!=Work.LOAF)setWork(Work.LOAF);
                    if(++timer%GroundForage.LOOK_EVERY==0)startOnLand();
                }
            } else if(working()!=Work.PADDLE)setWork(Work.PADDLE);
            return;
        }
        timer++;
        switch(working()) {
            case PADDLE->paddling();
            case DABBLE->dabbling();
            case LOAF->loafing();
            case FLY->setWork(isInWater()?Work.PADDLE:Work.LOAF);
            case NEST->setWork(Work.PADDLE);
            case FORAGE->foraging();
        }
    }
    private boolean nestBusy() {
        if(nesting==null) return false;
        var phase=nesting.phase();
        return phase!=NestingGoal.Phase.NONE&&phase!=NestingGoal.Phase.SITE;
    }
    // The surface lift can carry the feet clear of the fluid for a tick mid-dip.
    // Only a thin layer above actual water counts. A bank ends the dip immediately.
    private boolean onPond() {
        if(isInWater())return true;
        var pos=blockPosition();
        // The fluid surface lies just below the top of its block.
        if(level().getFluidState(pos).is(FluidTags.WATER))return true;
        if(getY()-pos.getY()>=.35)return false;
        var top=level().getBlockState(pos);
        if(top.getBlock() instanceof DuckweedBlock)return openMat(level(),pos,level().getBlockState(pos.below()));
        return top.isAir()&&level().getFluidState(pos.below()).is(FluidTags.WATER);
    }

    private boolean feedingCell(BlockPos pos) {
        var above=pos.above();
        var top=level().getBlockState(above);
        if(top.getBlock() instanceof DuckweedBlock)return openMat(level(),above,level().getBlockState(pos));
        if(!top.isAir())return false;
        if(level().getFluidState(pos).is(FluidTags.WATER))return true;
        if(!level().getBlockState(pos).isAir()||!level().getBlockState(pos.below()).isSolid())return false;
        for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var beside=pos.relative(dir);
            if(level().hasChunkAt(beside)&&level().getFluidState(beside.below()).is(FluidTags.WATER))return true;
        }
        return false;
    }

    private void paddling() {
        // Wary: across the pond from it, not about the pond at random.
        if(mind().fear()>=.45F&&mind().threatAt()!=null&&(!life.walking()&&getNavigation().isDone()||random.nextInt(20)==0)) {
            BlockPos best=null;double far=-1;
            for(int k=0;k<4;k++) {
                var to=onThePond(10);
                if(to==null) continue;
                double d=mind().threatAt().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(to));
                if(d>far) {far=d;best=to;}
            }
            if(best!=null) pondWalk(best,.75);
        }
        // BN-12: a raft drifts together and a duckling follows its hen, so only a lone adult wanders the pond by itself.
        if(!rafted&&!mothered&&!life.walking()&&getNavigation().isDone()&&random.nextInt(40)==0) {
            var to=onThePond(8);
            if(to!=null) pondWalk(to,.55);
        }
        if(timer>=span) {
            life.stopWalk(this);
            getNavigation().stop();
            if(isInWater()) {
                setWork(random.nextInt(5)==0?Work.LOAF:Work.DABBLE);
                // R398. Tipping up is the thing this duck is for, and it is heard: the bill sieving the surface.
                if(working()==Work.DABBLE) playSound(AtmosphereContent.voice("duck","dabble"),.5F,.9F+random.nextFloat()*.2F);
            }
            else setWork(Work.LOAF);
        }
    }
    /** Tipped up. It goes nowhere while it does it: the phase is what the model reads. */
    private void dabbling() {
        life.stopWalk(this);
        getNavigation().stop();
        setDeltaMovement(getDeltaMovement().multiply(.5,1,.5));
        entityData.set(PHASE,(byte)Math.clamp(timer*100/Math.max(1,span),0,100));
        // SF-2b: halfway through the dip, a prey afloat within a bill's reach is taken (two pecks). One look per dabble.
        if(timer==span/2&&startAtHand()) return;
        if(!onPond()||timer>=span) setWork(Work.PADDLE);
    }
    /** On the shore. When it is done it walks back into the water, which is where it lives. */
    private void loafing() {
        // SF-2b: on the shore it looks every GroundForage.LOOK_EVERY ticks for a worm near its water.
        if(timer%GroundForage.LOOK_EVERY==GroundForage.LOOK_EVERY-1&&startOnLand()) return;
        if(timer>=span) {
            var to=onThePond(10);
            if(to!=null) pondWalk(to,.6);
            setWork(Work.PADDLE);
        }
    }
    // ---------------------------------------------------------------- ground forage (SF-2b)

    private final GroundForage<Entity> forage=new GroundForage<>(GroundForage.DUCK_PECKS);
    public GroundForage<Entity> forageState() {return forage;}
    private boolean playerNear() {
        var player=level().getNearestPlayer(getX(),getY(),getZ(),GroundForage.SHY,false);
        return player!=null&&!player.isSpectator();
    }
    /** On the shore: the nearest prey on the land within sight whose own spot is within {@link GroundForage#DUCK_WATER} of
     *  water. The prey's {@code takeableBy} is asked at the bill; the food web is never asked. */
    private boolean startOnLand() {return startOnLand(FaunaClimate::at);}
    boolean startOnLand(java.util.function.BiFunction<ServerLevel,BlockPos,FaunaClimate.Reading> climate) {
        if(isInWater()||!(level() instanceof ServerLevel level)) return false;
        long now=level.getGameTime();
        if(!forage.mayLook(now,playerNear())) return false;
        var found=GroundForage.onLand(level,this);
        found.removeIf(e->!GroundForage.wild(e));
        if(found.isEmpty()) {
            // On the first empty look and then at most once per meal interval. Never invent prey or credit a meal.
            if(timer%GroundForage.COOLDOWN==GroundForage.LOOK_EVERY-1&&timer+PROBE_TICKS<=span
                    &&entityData.get(PHASE)==0&&atMudEdge()&&springMud(climate.apply(level,blockPosition())))
                entityData.set(PHASE,(byte)1);
            return false;
        }
        var claims=org.realisticworldgen.fabric.mob.Spots.Claims.of(level);
        // BIRDS-NESTS 2.7 (BN-6): of the worms in sight one by softmax over the distance, one nobody else has claimed.
        var prey=forage.nearest(found,e->e.distanceToSqr(this),now,getRandom(),e->claims.free(e.blockPosition(),
                org.realisticworldgen.fabric.mob.LooseSpots.PREY,getUUID(),org.realisticworldgen.fabric.mob.LooseSpots.PREY_CAPACITY,now));
        if(prey==null) return false;
        claims.claim(prey.blockPosition(),org.realisticworldgen.fabric.mob.LooseSpots.PREY,getUUID(),org.realisticworldgen.fabric.mob.LooseSpots.PREY_CAPACITY,now);
        if(!waterNear(level,prey.blockPosition(),(int)GroundForage.DUCK_WATER)) {forage.refuse(prey,now);return false;}
        forage.begin(prey);
        setWork(Work.FORAGE);
        return true;
    }
    static boolean springMud(FaunaClimate.Reading local) {
        return !local.noWinter()&&local.season()==SeasonCalendar.Season.SPRING
                &&local.tWeek()>=2&&local.tDay()>0&&local.surfaceAirC()>0;
    }
    private boolean atMudEdge() {
        if(working()!=Work.LOAF||isBaby()||!isAlive()||isNoAi()||!onGround()||isInWater()||isOnFire()||hurtTime>0
                ||isPassenger()||isVehicle()||getLeashData()!=null||sitting()||nestBusy()||wings.flying()
                ||displayingWith!=null||actTicks()>0||mind().fear()>=.2F||forage.busy()||trips!=null&&trips.active()
                ||life.walking()||!getNavigation().isDone()||getDeltaMovement().horizontalDistanceSqr()>.0004)return false;
        var feet=blockPosition();
        // Vanilla mud holds the feet an eighth of a block below its top.
        if(Math.abs(getY()-feet.getY()-.875)>.02||!level().hasChunkAt(feet)||!level().getBlockState(feet).is(Blocks.MUD))return false;
        double yaw=Math.toRadians(yBodyRot);
        var bill=BlockPos.containing(getX()-.61*Math.sin(yaw),getY(),getZ()+.61*Math.cos(yaw));
        return exposedMud(level(),bill);
    }
    static boolean exposedMud(LevelReader level,BlockPos bill) {
        if(!level.hasChunkAt(bill)||!level.getBlockState(bill).is(Blocks.MUD)||!level.getBlockState(bill.above()).isAir())return false;
        for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var bank=bill.relative(dir);
            if(!level.hasChunkAt(bank))continue;
            var water=level.getBlockState(bank);
            if(water.is(Blocks.WATER)&&water.getFluidState().isSource()&&level.getBlockState(bank.above()).isAir())return true;
        }
        return false;
    }
    /** In the water, dabbling: a prey afloat within {@link GroundForage#TAKE_REACH}. */
    private boolean startAtHand() {
        if(!(level() instanceof ServerLevel level)) return false;
        long now=level.getGameTime();
        if(!forage.mayLook(now,playerNear())) return false;
        var found=GroundForage.nearAtHand(level,this);
        found.removeIf(e->!GroundForage.wild(e));
        var prey=found.isEmpty()?null:forage.nearest(found,e->e.distanceToSqr(this),now);
        if(prey==null||distanceToSqr(prey)>GroundForage.TAKE_REACH*GroundForage.TAKE_REACH) {
            sieve(level,now);
            return false;
        }
        forage.begin(prey);
        setWork(Work.FORAGE);
        // Carry the water dip through the hand-off from DABBLE to the first peck.
        entityData.set(PHASE,(byte)1);
        return true;
    }
    // The feeding trip, the brief bob and the bill must agree on the same floating mat.
    private static boolean openMat(LevelReader level,BlockPos mat,BlockState support) {
        return support.is(Blocks.WATER)&&support.getFluidState().isSource()&&level.getBlockState(mat.above()).isAir();
    }
    record Sift(BlockState plant,double height) {}
    /** Read just the duck's own column. Duckweed floats one block above the water, seagrass grows in it. */
    static Sift surfaceFood(LevelReader level,BlockPos feet,double lift) {
        if(!level.hasChunkAt(feet)) return null;
        var here=level.getBlockState(feet);
        boolean lifted=here.isAir()||here.getBlock() instanceof DuckweedBlock;
        if(lifted&&lift>=.35) return null;
        var state=lifted?level.getBlockState(feet.below()):here;
        if(state.is(Blocks.WATER)) {
            var mat=lifted?feet:feet.above();
            var top=lifted?here:level.getBlockState(mat);
            return top.getBlock() instanceof DuckweedBlock&&openMat(level,mat,state)?new Sift(top,mat.getY()+.08):null;
        }
        if(!state.is(Blocks.SEAGRASS)&&!(state.is(Blocks.TALL_SEAGRASS)
                &&state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.UPPER)) return null;
        if(!(lifted?here:level.getBlockState(feet.above())).isAir()) return null;
        return new Sift(state,feet.getY()+lift+.12);
    }
    /** Once at mid-dip, after the usual prey check. Leave the plants intact. */
    private void sieve(ServerLevel level,long now) {
        if(now<nextSieve||!isAlive()||isBaby()||sitting()||nestBusy()||getLeashData()!=null||isPassenger()||isVehicle()
                ||isNoAi()||hurtTime>0||isOnFire()||mind().fear()>=.2F||!mind().wants(Mind.Need.HUNGER)) return;
        var feet=blockPosition();
        var food=surfaceFood(level,feet,getY()-feet.getY());
        if(food==null) return;
        nextSieve=now+GroundForage.COOLDOWN;
        mind().ate(feet,.1F);
        if(trips!=null) trips.fed();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,food.plant()),getX(),food.height(),getZ(),3,.1,.04,.1,.015);
    }
    /** Whether any water is within {@code reach} columns of a spot (a square of columns, the surface and one block under). */
    private static boolean waterNear(ServerLevel level,BlockPos at,int reach) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-reach;dx<=reach;dx++) for(int dz=-reach;dz<=reach;dz++) for(int dy=-1;dy<=0;dy++)
            if(level.getFluidState(cursor.set(at.getX()+dx,at.getY()+dy,at.getZ()+dz)).is(FluidTags.WATER)) return true;
        return false;
    }
    /** FORAGE: waddles (or paddles) to the prey, dips twice, takes it. */
    private void foraging() {
        var prey=forage.target();
        var level=level();
        if(prey==null||!prey.isAlive()||!(prey instanceof MobBehaviour.Prey held)||!GroundForage.wild(prey)) {
            forage.abandon(level.getGameTime(),false);setWork(isInWater()?Work.PADDLE:Work.LOAF);return;
        }
        var act=forage.tick(level.getGameTime(),distanceToSqr(prey),playerNear(),()->held.takeableBy(this));
        switch(act) {
            case WALK->{
                entityData.set(PHASE,(byte)0);
                getLookControl().setLookAt(prey.getX(),prey.getY(),prey.getZ());
                if(getNavigation().isDone()||tickCount%10==0) getNavigation().moveTo(prey,.7);
            }
            case PECK->{
                getNavigation().stop();
                setDeltaMovement(getDeltaMovement().multiply(.5,1,.5));
                entityData.set(PHASE,foragePhase(forage.peckPhase(),onGround(),isInWater()));
            }
            case TAKE->{
                getNavigation().stop();
                float share=held.worth();
                held.taken(this);
                mind().ate(blockPosition(),share);
                if(trips!=null)trips.fed();
                playSound(net.minecraft.sounds.SoundEvents.GENERIC_EAT.value(),.4F,1.2F+random.nextFloat()*.2F);
                setWork(isInWater()?Work.PADDLE:Work.LOAF);
            }
            case ABORT,NONE->setWork(isInWater()?Work.PADDLE:Work.LOAF);
        }
    }
    /** BN-12. A spot on the pond, CLAIMED (two ducks at most) and reached at a jittered point of it, never the block centre. */
    private void pondWalk(BlockPos to,double speed) {life.walkTo(this,to,BirdLife.POND,BirdLife.POND_CAPACITY,speed,.45);}
    /** Once a second: is a raft of adults round it, is a hen near a duckling. */
    private void lookAround() {
        var near=level().getEntitiesOfClass(Duck.class,getBoundingBox().inflate(LooseFlock.REACH,6,LooseFlock.REACH),d->d!=this&&d.isAlive()&&!d.isBaby());
        rafted=!isBaby()&&!near.isEmpty();
        mothered=isBaby()&&!near.isEmpty();
    }
    /** A block of open water on the surface of the pond within reach, or null. */
    private BlockPos onThePond(int reach) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int k=0;k<12;k++) {
            int x=Mth.floor(getX())+random.nextInt(reach*2+1)-reach,z=Mth.floor(getZ())+random.nextInt(reach*2+1)-reach;
            for(int y=Mth.floor(getY())+2;y>getY()-4;y--) {
                cursor.set(x,y,z);
                if(!level().getFluidState(cursor).is(FluidTags.WATER)) continue;
                if(!level().getBlockState(cursor.above()).isAir()) break;
                return cursor.immutable();
            }
        }
        return null;
    }
    /** Up and off, all at once, to another pothole with water in it today; else away. */
    private void flush() {
        forage.abandon(level().getGameTime(),false);
        float pitch=.92F+random.nextFloat()*.16F; // Every duck still draws its pitch before choosing a pond.
        life.stopWalk(this);
        getNavigation().stop();
        BlockPos to=null;
        var planet=MobSpawns.planet(level());
        if(planet!=null&&level() instanceof ServerLevel server) {
            for(int k=0;k<16&&to==null;k++) {
                double angle=random.nextDouble()*Math.PI*2,far=18+random.nextDouble()*(POND_LOOK-18);
                int x=Mth.floor(getX()+Math.cos(angle)*far),z=Mth.floor(getZ()+Math.sin(angle)*far);
                if(!MobSpawns.potholeColumn(planet,x,z)) continue;
                int y=Heights.free(server,net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,x,z);
                to=new BlockPos(x,y,z);
            }
        }
        if(to==null) to=BirdBehaviour.away(this,mind().threatAt(),24,6);
        // THE RAFT GOES TOGETHER: a duck flushed with its flock makes for the pond the first of them made for.
        long now=level().getGameTime();
        var raft=level().getEntitiesOfClass(Duck.class,getBoundingBox().inflate(14),d->d!=this&&d.flushedTo!=null
                &&now-d.flushedAt<60);
        if(!raft.isEmpty())to=raft.getFirst().flushedTo.offset(random.nextInt(5)-2,0,random.nextInt(5)-2);
        soundedFlush=!isSilent();
        for(var other:raft) {
            if(sharesFlush(other.soundedFlush,now-other.flushedAt,distanceToSqr(other))) {
                soundedFlush=false;
                break;
            }
        }
        if(soundedFlush)playSound(AtmosphereContent.voice("duck","flush"),1F,pitch);
        flushedTo=to;flushedAt=now;
        wings.flyTo(to);
        setWork(Work.FLY);
    }
    /** Where and when it last flushed to, for the rest of its flock to follow. */
    private BlockPos flushedTo;private long flushedAt;
    private boolean soundedFlush;
    // A flock alarm reaches birds that have already ticked on the next tick.
    // Share only this takeoff, and only within the duck's close company radius.
    static boolean sharesFlush(boolean sounded,long elapsed,double distanceSqr) {
        double radius=Minds.DUCK.company();
        return sounded&&elapsed>=0&&elapsed<=1&&distanceSqr<=radius*radius;
    }
    private void ease() {
        tipO=tip;flightO=flight;beatO=beat;broodO=brood;
        Work work=working();
        byte step=entityData.get(PHASE);
        pumpO=pump;
        boolean display=!isBaby()&&!sitting()&&(work==Work.PADDLE||work==Work.LOAF)&&(step==LEAD||step==ANSWER);
        if(display)answering=step==ANSWER;
        pump=approach(pump,display?1:0,.2F);
        peckO=peck;
        peck=shorePeck(peck,work,step);
        tip=approach(tip,tips(work,step)?1:0,.12F);
        flight=approach(flight,work==Work.FLY?1:0,.15F);
        brood=approach(brood,sitting()?1:0,.05F);
        motion.tick(work==Work.FLY,onGround()||isInWater(),BirdFlight.phase(entityData.get(FLIGHT)));
        // A duck's wingbeat is FAST, several beats a second, which is half of why it reads as a duck and not a heron.
        if(flight>.02F) beat=(beat+.16F)%1;
    }
    private static float approach(float value,float target,float rate) {
        return Math.clamp(value+Math.clamp(target-value,-rate,rate),Math.min(value,target),Math.max(value,target));
    }

    // ---------------------------------------------------------------- the nest

    @Override public BirdBehaviour.Kind kind() {return NESTING;}
    @Override public BlockPos nest() {return nestAt;}
    @Override public void setNest(BlockPos pos) {nestAt=pos;}
    @Override public boolean sitting() {return entityData.get(SITTING);}
    @Override public void setSitting(boolean down) {
        if(down)endDisplay();
        entityData.set(SITTING,down);
    }
    /** Ducklings feed themselves from the day they hatch, so a parent never carries anything to them. */
    @Override public boolean carryingFood() {return true;}
    // ---- BN-12: the pair, the act and the duckling (Brood.Chick, precocial: nothing is pinned)
    @Override public UUID mate() {return life.mate();}
    @Override public void setMate(UUID mate) {
        if(mate!=null)endDisplay();
        life.setMate(mate);
    }
    @Override public boolean male() {return life.male();}
    @Override public void setMale(boolean male) {life.setMale(male);}
    @Override public boolean needsMate() {return true;}
    @Override public byte act() {return life.act();}
    @Override public int actTicks() {return life.actTicks();}
    @Override public void setAct(byte act,int ticks) {
        if(act!=HEAD_PUMP)endDisplay();
        life.setAct(act,ticks);
    }
    @Override public net.minecraft.sounds.SoundEvent callSound() {return AtmosphereContent.voice("duck","quack");}
    @Override public Vec3 pinPoint() {return null;}
    @Override public void setPin(Brood.Pin pin) {}
    @Override public void beg(boolean begging) {}
    @Override public int crouch() {return crouchTicks;}
    @Override public void setCrouch(int ticks) {crouchTicks=ticks;}
    @Override public boolean precocial() {return true;}
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        life.spawned(this,level,reason);
        return out;
    }
    @Override public void gaveFood() {}
    @Override public BirdFlight flight() {return wings;}
    @Override public AgeableMob chick() {return DuckContent.DUCK.create(level(),EntitySpawnReason.BREEDING);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob partner) {
        var child=chick();
        LandStock.inherit(this,partner,child);
        return child;
    }
    @Override public void goTo(BlockPos pos) {
        if(pos==null||wings.flying()) return;
        double flat=pos.distToCenterSqr(getX(),getY(),getZ());
        if(flat>100||pos.getY()-getY()>3) {wings.flyTo(pos);setWork(Work.FLY);return;}
        if(!life.walking()) life.goNear(this,pos,.7,.4);
    }
    @Override public boolean reached(BlockPos pos) {return pos!=null&&!wings.flying()&&pos.distToCenterSqr(getX(),getY(),getZ())<4;}

    /** R433. In the air, on either side: the flight on the server, the phase it sent on a client. */
    private boolean aloft() {return BirdMotion.aloft(this,entityData,FLIGHT,wings);}
    @Override public void travel(Vec3 input) {
        if(aloft()) return;
        super.travel(input);
    }
    @Override protected double getDefaultGravity() {return aloft()||sitting()?0:.08;}
    /** A duckling jumps from its hollow and lands unhurt (Brood.fallSafe), and a duck is a flier. */
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {
        return BirdLife.hurtsOnFall(this,true)&&super.causeFallDamage(distance,multiplier,source);
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()&&!wings.flying()) flush();
        return hurt;
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(nestAt!=null) {output.putInt("NestX",nestAt.getX());output.putInt("NestY",nestAt.getY());output.putInt("NestZ",nestAt.getZ());}
        life.save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        // A saved hen with no attachment keeps her original bill.
        freshCoat = false;
        super.readAdditionalSaveData(input);
        nestAt=input.getIntOr("NestY",Integer.MIN_VALUE)==Integer.MIN_VALUE?null
                :new BlockPos(input.getIntOr("NestX",0),input.getIntOr("NestY",0),input.getIntOr("NestZ",0));
        endDisplay();
        if(act()==HEAD_PUMP)life.setAct((byte)0,0);
        life.load(input);
        wings.stop();
        setWork(Work.PADDLE);
    }
    /** No voice of its own yet: this world has no authored duck call, and a borrowed chicken's is not a duck. */
    /** R398. A hen's quack, running down the scale -- the voice everybody knows, which it did not have at all. */
    /** R349. A DUCK SWIMS. Paddling from one part of the pond to another is the whole of what R391 asks of it on the water, and
     *  under vanilla's water travel it made two thousandths of a block a tick, measured in the smoke. Its own lift
     *  keeps it riding AT the surface.
     *  The dolphin's travel ({@link org.realisticworldgen.fabric.mob.SwimControl#swim}) with vanilla's own small
     *  weight in water, which its float answers. */
    @Override protected void travelInWater(net.minecraft.world.phys.Vec3 input,double gravity,boolean falling,double oldY) {
        org.realisticworldgen.fabric.mob.SwimControl.swim(this,input,.005);
    }
    @Override protected SoundEvent getAmbientSound() {return AtmosphereContent.voice("duck","quack");}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("duck","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("duck","death");}
    @Override protected float getSoundVolume() {return .5F;}
    @Override public float getVoicePitch() {return .7F+random.nextFloat()*.15F;}
    @Override public boolean isFlapping() {return aloft();}
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.EVENTS;}
}
