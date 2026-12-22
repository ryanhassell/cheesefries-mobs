package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.fish.Salmon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdLife;
import org.realisticworldgen.fabric.bird.ForageTrips;
import org.realisticworldgen.fabric.bird.BirdRoutine;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.Courtship;
import org.realisticworldgen.fabric.bird.Territory;
import java.util.UUID;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.bird.BirdMotion;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.DefendNestGoal;
import org.realisticworldgen.fabric.bird.NestingGoal;
import org.realisticworldgen.fabric.bird.Nests;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.fauna.FoodWeb;
import org.realisticworldgen.fabric.fauna.MoleCrab;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.WildPrey;

/** R314. The heron of the shallow river margins, the lakes, the reed beds, the oxbows and the estuaries.
 *
 *  THE HUNT IS THE POINT, and it is written out in full because R314 asks for the whole of it and because the halves
 *  of it that are usually skipped -- the WAIT and the SWALLOW -- are the halves a player remembers.
 *
 *  <ol>
 *  <li>WADE. It walks into water it can stand up in, slowly, and stops.</li>
 *  <li>STAND. It stands DEAD STILL over the shallows, for {@link #WAIT_MIN} to {@link #WAIT_MAX} ticks -- half a minute
 *      to two minutes of real time. This is not dead air; it is the behaviour. Every {@link #LOOK_EVERY} ticks it looks
 *      at a small box in front of its own beak and at nothing else, which is both what a heron does and the reason this
 *      whole animal costs almost nothing to run.</li>
 *  <li>STRIKE. The neck goes, and at the bottom of it the prey is TAKEN: a real {@link AbstractFish}, {@link Frog} or
 *      tadpole out of the water, made to ride this bird so that it is genuinely held, not drawn.</li>
 *  <li>HOLD. It comes up with the fish CROSSWISE in its beak -- {@link #positionRider} sets the passenger square across
 *      the head -- and the fish thrashes and is hurt by it.</li>
 *  <li>WORK. It works the fish ROUND HEAD-FIRST, which is the step that makes the whole thing read as feeding rather
 *      than as carrying: the passenger's own yaw is turned from square across the beak to straight down it.</li>
 *  <li>SWALLOW. The fish goes down, and at that instant it leaves the world -- it is inside the bird now -- and the
 *      client runs the lump down the neck ({@link org.realisticworldgen.client.HeronModel}). Nothing is dropped,
 *      because the heron ate it.</li>
 *  </ol>
 *
 *  And the two things it does about a player, which are not the same thing. FREEZE first: at {@link #WARY} blocks it
 *  stops dead with its neck drawn right in, and it will stand like that all day. Only at {@link #FLUSH} does it go, and
 *  going is loud and heavy -- a croak and a slow wingbeat -- so a player who wants to watch one learns to stop walking.
 *
 *  At dusk it flies up to a treetop and roosts, and it looks for a tree another heron is already in: a heronry is a
 *  colony, and the one rule that makes one is "go where one of your own already is".
 *
 *  What it leaves (R302): a roosting heron drops a feather under its tree now and then, so a player who never watches
 *  the bird still finds the colony by the feathers under it.
 *
 *  AND IT NESTS (R336), as the first user of the shared bird framework in {@link org.realisticworldgen.fabric.bird}.
 *  The colony tree it already roosts in is where its nest goes, so the heronry becomes the thing it is in the real
 *  world -- several stick platforms in one canopy, eggs visible in them, birds sitting and relieving each other. It
 *  owes the framework a {@link BirdBehaviour.Kind} and four answers and nothing else; every piece of the cycle --
 *  picking a site beside another heron's, building the platform a visible stage at a time, laying, sitting the clock
 *  that only runs while it IS sitting, hatching, and feeding chicks -- is {@link NestingGoal}'s, and the defence is
 *  {@link DefendNestGoal}'s.
 *
 *  THE ONE THING THAT IS THE HERON'S OWN is the interlock between the hunt and the brood, and it is the best part of
 *  the animal: a heron with chicks to feed goes fishing exactly as it always did, and the fish it catches, instead of
 *  filling its own belly, is carried back to the nest. A player watching a heronry in spring sees adults leaving for
 *  the water and coming back to a nest full of noise. */
public final class Heron extends AgeableMob implements Mind.Holder,BirdBehaviour.Nester,Brood.Chick {
    /** The whole of the animal's life. NEST is "the nesting goal has it", which is most of a spring. */
    public enum Work {WADE,STAND,STRIKE,HOLD,TURN,SWALLOW,FREEZE,FLY,ROOST,NEST}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Heron.class,EntityDataSerializers.BYTE);
    /** How far into the current state it is, 0 to 100, sent so the client can run a strike, a turn and a swallow to the
     *  same clock the server is using rather than guessing at one. */
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Heron.class,EntityDataSerializers.BYTE);
    /** Whether it is down on its nest. Sent, because a bird sitting eggs is a completely different silhouette from a
     *  bird standing, and it is the shape a player looks for in a treetop from the far bank. */
    private static final EntityDataAccessor<Boolean> SITTING=SynchedEntityData.defineId(Heron.class,EntityDataSerializers.BOOLEAN);
    /** R430. Which part of a flight it is in -- climb, cruise or descent -- sent, because {@link BirdFlight} only runs on
     *  the server and the model draws the three differently: the laboured climb, the cruise, and the landing flare. */
    private static final EntityDataAccessor<Byte> FLIGHT=BirdMotion.define(Heron.class);

    /** How long it stands still between one look and the next, and the whole wait: half a minute to two minutes. */
    public static final int WAIT_MIN=600,WAIT_MAX=2400,LOOK_EVERY=20;
    /** How far in front of its own beak it will look, and how far it will strike. A heron does not chase. */
    public static final double LOOK=4.5,STRIKE_REACH=3.2;
    /** The ticks each part of the meal takes: the strike, the hold, the working round, the swallow. */
    public static final int STRIKE_TICKS=10,HOLD_TICKS=40,TURN_TICKS=50,SWALLOW_TICKS=36;
    /** How long a full belly lasts, and the spread so a reach of river does not all feed at once. */
    public static final int FED=1800,FED_SPREAD=1200;
    /** Blocks at which it freezes, and at which it gives up and goes. */
    public static final double WARY=9,FLUSH=4.5;
    /** How long it holds a freeze after the thing that caused it has gone. */
    public static final int FROZEN_FOR=100;
    /** Ticks before it can croak again. Comfortably longer than the call itself, so two never overlap. */
    public static final int CROAK_COOLDOWN=70;
    /** How far it will look for a roost tree and for one of its own already in one. */
    public static final int ROOST_LOOK=40,COLONY_LOOK=48;
    /** One roosting heron in this many ticks lets a feather go under its tree. */
    public static final int FEATHER_EVERY=1200;
    /** How deep the water it will wade into is, in blocks. It stands in it; it does not swim. */
    public static final int WADEABLE=2;

    /** BN-12. The idle acts of a heron standing in the shallows or roosting: only the ones that keep it where it is (it never
     *  hops, bathes, dusts or swaps perches mid-hunt), weighted to preening, looking and stretching. */
    public static final BirdRoutine.Routine ROUTINE=new BirdRoutine.Routine(3,2.5,1,3.5,0,.4,0,0,1.5,1.2,0);

    /** R336. Everything about this bird's nesting that differs from another bird's, and the whole of what the shared
     *  framework needs of it: a stick PLATFORM, COLONIAL so a heronry forms, three to four eggs, a stage of building
     *  every fifteen seconds, five minutes of sitting an egg, ten minutes of feeding a brood, and it will go twelve
     *  blocks off the nest to drive something away. */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.PLATFORM,BirdBehaviour.LOOSE,3,4,300,6000,12000,4,12,
            org.realisticworldgen.fabric.bird.BirdEggs.Species.HERON,false)
            // BN-12: the heron STRETCHES its neck to a mate, defends three blocks round its platform inside the heronry
            // (colonial: a tight territory), and its young are NESTLINGS pinned on the platform.
            .lived(ROUTINE,Courtship.Display.STRETCH,3,BirdBehaviour.Young.ALTRICIAL);
    /** How high and how fast it flies, and how hard it climbs off the water. A heron's climb is laboured and its
     *  cruise is unhurried, and both of those are numbers here rather than adjectives. */
    public static final double CRUISE_HEIGHT=9,CRUISE_SPEED=.085,CLIMB=.055;

    private Work work=Work.STAND;
    private int timer,wait,fed,look,scan,croaked;
    private LivingEntity prey;
    private HeronCrab peck;
    private BlockPos roost,nestAt;
    /** Whether the fish it just swallowed is for a chick rather than for itself. */
    private boolean carrying;
    private NestingGoal nesting;
    private ForageTrips.TripGoal trips;
    private RunGoal run;
    public ForageTrips.TripGoal forageTrip() {return trips;}
    /** BN-12. The pair, the sex, the act and the loose walk ({@link BirdLife}); a nestling's pin on its platform. */
    private final BirdLife life=new BirdLife(getUUID());
    private Brood.Pin pin;
    private int crouchTicks;
    private final BirdFlight wings=new BirdFlight(this,CRUISE_HEIGHT,CRUISE_SPEED,CLIMB);
    /** Client only, eased: the neck, the strike, the gape, the lump, the working round, the freeze, the flight, and
     *  how far down on the nest it is sitting. */
    public float neck,neckO,strike,strikeO,gape,gapeO,swallow,swallowO,turn,turnO,alert,alertO,flight,flightO,beat,beatO,
            brood,broodO;
    /** R430. Client only: the take-off, the climb and the landing, eased from the synced flight phase. */
    public final BirdMotion motion=new BirdMotion();

    /** R433. What it knows, wants and fears ({@link Mind}), ticked from its own AI on the server; nothing the client
     *  draws reads it. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.HERON,random);return mind;}
    public Heron(EntityType<? extends Heron> type,Level level) {
        super(type,level);
        fed=random.nextInt(FED);
        wait=WAIT_MIN+random.nextInt(WAIT_MAX-WAIT_MIN);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,0);
    }
    public static AttributeSupplier.Builder createAttributes() {
        // ATTACK DAMAGE because DefendNestGoal strikes an intruder at the nest, and a mob without it cannot strike at all:
        // doHurtTarget reads the attribute and throws "Can't find attribute minecraft:attack_damage" on the server.
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,10.0).add(Attributes.MOVEMENT_SPEED,.20)
                .add(Attributes.FLYING_SPEED,.45).add(Attributes.FOLLOW_RANGE,16)
                .add(Attributes.ATTACK_DAMAGE,2);
    }
    /** It WALKS on a ground navigation and FLIES on {@link BirdFlight}, and the two are separate on purpose. A flying
     *  path navigation was what it had first, and it produced the shallow diagonal drift R336 calls "a walk with a
     *  flap": a bird leaving a marsh has to go UP first, and a pathfinder will never decide to. */
    @Override protected PathNavigation createNavigation(Level level) {
        var ground=new net.minecraft.world.entity.ai.navigation.GroundPathNavigation(this,level);
        ground.setCanOpenDoors(false);ground.setCanFloat(true);
        return ground;
    }
    /** The hunt is not a goal -- it is the switch in {@link #aiStep}, because the wait is the longest thing this animal
     *  does and a goal list that strolled about between strikes would be a different bird. The NEST is a goal, because
     *  it is the shared one every bird after this uses, and the DEFENCE is a goal above it because it alone interrupts. */
    @Override protected void registerGoals() {
        nesting=new NestingGoal(this,this);
        goalSelector.addGoal(0,new Brood.NestlingGoal(this));
        goalSelector.addGoal(1,new DefendNestGoal(this,this,NESTING.defend()));
        goalSelector.addGoal(2,nesting);
        // BN-12: a heron with a platform sees another off within three blocks; an unpaired male stretches his neck to a hen;
        // the routine runs only while it STANDS (the hunt is its own state machine).
        goalSelector.addGoal(3,new Territory.ChaseGoal(this,this));
        goalSelector.addGoal(4,new Courtship.CourtshipGoal(this,this));
        trips=new ForageTrips.TripGoal(this,this,this::fishingCell,
                ()->!nestBusy()&&mind().fear()<.2F&&pin==null&&!carrying&&working()!=Work.FREEZE&&working()!=Work.ROOST,
                ()->fed==0&&(working()==Work.STAND||working()==Work.WADE)&&level().isBrightOutside(),
                ()->working()==Work.STRIKE||feeding(),
                ()->{life.stopWalk(this);life.releaseClaim(this);});
        // RL-33. Check the run before a new foraging trip. Never displace a trip already in progress.
        run=new RunGoal();
        goalSelector.addGoal(5,run);
        goalSelector.addGoal(5,trips);
        goalSelector.addGoal(6,new BirdRoutine.RoutineGoal(this,this,()->working()==Work.STAND&&!feeding()&&pin==null&&mind().fear()<.2F));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.STAND.ordinal());
        data.define(PHASE,(byte)0);
        data.define(SITTING,false);
        data.define(FLIGHT,(byte)0);
    }
    /** R430. The part of its flight it is in, on either side. */
    public BirdFlight.Phase flightPhase() {return BirdFlight.phase(entityData.get(FLIGHT));}
    public Work working() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    /** How far through the current state it is, 0 to 1. */
    public float phase() {return Math.clamp(entityData.get(PHASE)/100F,0,1);}
    private void setWork(Work next) {
        // Nesting, flight and alarms can interrupt the hunt before its next tick.
        if(next!=Work.WADE&&next!=Work.STAND&&run!=null&&run.visit.active()) run.stop();
        if(next!=Work.STRIKE) peck=null;
        if(prey!=null&&next!=Work.STRIKE&&next!=Work.HOLD&&next!=Work.TURN) {
            var released=prey;
            prey=null;
            if(released.getVehicle()==this) released.stopRiding();
        }
        if(next!=Work.WADE&&next!=Work.NEST) life.stopWalk(this);
        if(working()!=next) entityData.set(WORK,(byte)next.ordinal());
        work=next;timer=0;entityData.set(PHASE,(byte)0);
    }
    private void setPhase(int now,int of) {entityData.set(PHASE,(byte)Math.clamp(now*100/Math.max(1,of),0,100));}

    /** R202, R314. The shared fresh-margin rule ({@link MobSpawns#freshMarginColumn}): a river's own bank, a lake's
     *  edge, a reed bed or an estuary, read from the planet model at the column rather than from a biome, because
     *  vanilla's river biome is every river from a mountain torrent to a delta and a heron only lives on one of them. */
    public static boolean checkSpawnRules(EntityType<Heron> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return level.getRawBrightness(pos,0)>6&&MobSpawns.atFreshMargin(level,pos);
    }

    @Override public void aiStep() {
        if(run!=null&&run.visit.active()&&!isAlive()) run.stop();
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        // The death animation still ticks the bird. Release a catch before another bite or swallow.
        if(!isAlive()) {
            if(prey!=null||peck!=null) setWork(Work.STAND);
            return;
        }
        if(!isLocalInstanceAuthoritative()) return;
        if(fed>0) fed--;
        if(croaked>0) croaked--;
        // BN-12: a nestling is PINNED on its platform by Brood.NestlingGoal until it can fly; it hunts nothing.
        if(isBaby()&&pin!=null) {if(working()!=Work.NEST) setWork(Work.NEST);return;}
        life.tickWalk();
        // Flight is ticked wherever it is in the cycle, because a bird carrying a fish home is still a bird flying.
        wings.tick();
        BirdMotion.send(this,FLIGHT,wings);
        if(wings.flying()) {setWork(Work.FLY);return;}
        // THE NEST COMES FIRST. While the shared goal is building, laying or sitting, the hunt is off: the goal has the
        // bird. The one exception is the reason the two fit together at all -- a heron with chicks and nothing in it
        // goes fishing, and what it catches goes home rather than down.
        if(nestBusy()) {setWork(sitting()?Work.NEST:Work.NEST);return;}
        // The one thing asked every tick is whether something is close, and only by a counter: the box query itself
        // happens five times a second at most and over nine blocks.
        // R433: what it has NOTICED -- a heron's eyes see a long way, and a player crouched in the reeds is seen late
        // -- and another bird going up off the water puts it on the alert: it freezes, head up, before anything else.
        mind().tick(this);
        // SAFETY: a heron wades, it does not swim. One that has its head under -- stood frozen in water over its depth,
        // or put down in it -- goes up and off at once, before anything else; the harness watched one drown standing still.
        if(mind().drowning()&&working()!=Work.FLY) {flush();return;}
        // Inside its flight distance, from what it noticed: up, heavily. A grey heron goes at a dozen blocks, not four.
        if(BirdBehaviour.startled(this,mind())&&working()!=Work.FLY&&!feeding()) {flush();return;}
        if(--scan<=0) {
            scan=4;
            var near=MobBehaviour.feared(this,WARY,e->!(e instanceof net.minecraft.world.entity.player.Player p)||!p.isSpectator());
            if(near!=null) {
                double d=near.distanceToSqr(this);
                if(d<FLUSH*FLUSH&&working()!=Work.FLY) {flush();return;}
                if(working()!=Work.FREEZE&&working()!=Work.FLY&&!feeding()) {freeze();return;}
            } else if(mind().fear()>=.45F&&working()!=Work.FREEZE&&working()!=Work.FLY&&!feeding()) {freeze();return;}
        }
        // Ordinary wading stops at the first wet block. A run has a particular standing place.
        if(run!=null&&run.visit.active()&&!run.visit.watching()) return;
        if(trips!=null&&trips.active()&&(working()==Work.WADE||working()==Work.STAND)) {
            if(!trips.atFood()) {
                if(working()!=Work.WADE)setWork(Work.WADE);
                return;
            }
            if(working()!=Work.STAND)setWork(Work.STAND);
        }
        switch(working()) {
            case WADE->wading();
            case STAND->standing();
            case STRIKE->striking();
            case HOLD->holding();
            case TURN->turning();
            case SWALLOW->swallowing();
            case FREEZE->frozen();
            case FLY->flying();
            case ROOST->roosting();
            case NEST->{}
        }
    }
    /** Whether the nesting goal has the bird. It has it for everything except the half of the brood when the parent is
     *  away fetching food, which is exactly when the hunt should be running. */
    private boolean nestBusy() {
        if(nesting==null) return false;
        var phase=nesting.phase();
        // LOOKING FOR A SITE IS NOT BEING BUSY. Reported from play alongside the crowding: birds that stood "doing
        // nothing". A bird in SITE has not chosen anywhere yet and has nowhere to be, and freezing the hunt for it left
        // it standing in the open for as long as the search took. It wades, stands and hunts while it looks, which is
        // what a heron with nothing else on actually does.
        if(phase==NestingGoal.Phase.NONE||phase==NestingGoal.Phase.SITE) return false;
        return phase!=NestingGoal.Phase.BROOD||carrying;
    }
    /** Whether it has something in its beak, which is the one thing a player coming near will not interrupt: a heron
     *  that has just caught a fish finishes it. */
    private boolean feeding() {
        var state=working();
        return state==Work.HOLD||state==Work.TURN||state==Work.SWALLOW;
    }
    /** The client eases everything, so a strike is a curve and not a switch, and the lump moves rather than appearing. */
    private void ease() {
        neckO=neck;strikeO=strike;gapeO=gape;swallowO=swallow;turnO=turn;alertO=alert;flightO=flight;beatO=beat;
        broodO=brood;
        // The three parts of a flight are three different animations, so the model is told which one it is in -- from
        // the SYNCED phase (R430): this used to ask the client's own BirdFlight, which is never ticked, so the climb
        // and the landing sat at nought in every game ever played. The take-off runs from the tick it leaves the mud.
        motion.tick(working()==Work.FLY,onGround()||isInWater(),flightPhase());
        // Settling onto a clutch takes a second or two, because a bird lowering itself onto eggs is careful about it.
        brood=approach(brood,sitting()?1:0,.045F);
        var state=working();float p=phase();
        float wantNeck=switch(state) {case STRIKE->p<.35F?p/.35F:1-(p-.35F)/.65F*.55F;
            case HOLD,TURN->.45F;case SWALLOW->.30F;case WADE->.12F;default->0F;};
        float wantGape=switch(state) {case STRIKE->Math.min(1,p*3);case HOLD->1;case TURN->.45F;default->0F;};
        neck=approach(neck,wantNeck,.16F);
        gape=approach(gape,wantGape,.18F);
        // The strike is the one thing not eased: it IS the fast part, and smoothing it is what would kill it.
        strike=state==Work.STRIKE?(p<.35F?p/.35F:Math.max(0,1-(p-.35F)/.65F)):Math.max(0,strike-.14F);
        // The lump only exists while it is going down, and it goes down at the rate the server says.
        swallow=state==Work.SWALLOW?p:0;
        turn=approach(turn,state==Work.TURN?1:0,.10F);
        alert=approach(alert,state==Work.FREEZE?1:0,.06F);
        flight=approach(flight,state==Work.FLY?1:state==Work.ROOST?.15F:0,.07F);
        // Sitting, the neck is folded right down onto the shoulders and nothing else is happening at all.
        if(brood>.02F) neck=approach(neck,0,.12F);
        // A heron's wingbeat is SLOW and heavy. Climbing it works at about two beats a second; once it is up it drops
        // to not much more than one, because the rest of the cycle is a glide. A constant rate was half of why the
        // flight read as janky: the bird laboured and cruised at exactly the same tempo.
        if(flight>.02F) beat=(beat+Mth.lerp(motion.climb,.042F,.075F))%1;
    }
    private static float approach(float value,float target,float rate) {
        return Math.clamp(value+Math.clamp(target-value,-rate,rate),Math.min(value,target),Math.max(value,target));
    }

    // ---------------------------------------------------------------- the hunt

    /** RL-33. Only the journey and the direction of the bill change. Standing, striking and feeding stay here. */
    private final class RunGoal extends Goal {
        final HeronRun visit=new HeronRun();
        HeronRun.Site site;

        RunGoal() {setFlags(java.util.EnumSet.of(Flag.MOVE,Flag.LOOK));}

        private boolean ready() {
            return isAlive()&&isInWater()&&!isBaby()&&!isPassenger()&&!isVehicle()&&!isLeashed()&&hurtTime==0&&getTarget()==null
                    &&pin==null&&!nestBusy()&&!sitting()&&!wings.flying()&&!trips.active()&&prey==null
                    &&HeronRun.available(working(),fed,carrying,level().isBrightOutside(),mind().fear());
        }
        @Override public boolean canUse() {
            long now=level().getGameTime();
            if(!visit.due(now)||!ready()) return false;
            site=visit.find(level(),position(),Spots.Claims.of(level()),getUUID(),now,HeronShoal.local(Heron.this));
            return site!=null;
        }
        @Override public void start() {
            life.stopWalk(Heron.this);
            life.releaseClaim(Heron.this);
            if(visit.begin(site,Spots.Claims.of(level()),getUUID(),level().getGameTime())) getNavigation().stop();
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {return visit.active()&&ready();}
        @Override public void tick() {
            if(!canContinueToUse()||!visit.advance(level(),position(),level().getGameTime())) {stop();return;}
            if(visit.watching()) {
                if(working()!=Work.STAND) setWork(Work.STAND);
                Vec3 splash=Vec3.atCenterOf(site.leap());
                getLookControl().setLookAt(splash.x,splash.y,splash.z,25,20);
            } else {
                if(working()!=Work.WADE) setWork(Work.WADE);
                Vec3 to=Vec3.atBottomCenterOf(site.stand());
                getMoveControl().setWantedPosition(to.x,to.y,to.z,.6);
                setDeltaMovement(HeronRun.wade(position(),to,getDeltaMovement()));
            }
        }
        @Override public void stop() {
            visit.end();
            site=null;
        }
    }

    /** Walking in. A heron wades; it does not swim and it does not stand on the bank to fish. */
    private void wading() {
        if(++timer>200) {setWork(Work.STAND);return;}
        if(standingInShallows()) {getNavigation().stop();setWork(Work.STAND);return;}
        if(!life.walking()&&getNavigation().isDone()) {
            var shallow=findShallows();
            if(shallow==null) {setWork(Work.STAND);return;}
            // BN-12: a standing place in the shallows is CLAIMED (one heron) and walked to at a jittered point of it.
            life.walkTo(this,shallow,BirdLife.SHALLOW,BirdLife.SHALLOW_CAPACITY,.6,.4);
        }
    }
    /** THE WAIT, which is most of the animal. It stands, and every {@link #LOOK_EVERY} ticks it looks at one small box
     *  in front of its beak. Nothing else happens, and nothing else should. */
    private void standing() {
        getNavigation().stop();
        setDeltaMovement(getDeltaMovement().multiply(.2,1,.2));
        if(!standingInShallows()&&++timer>80) {setWork(Work.WADE);return;}
        if(!level().isBrightOutside()&&random.nextInt(200)==0) {toRoost();return;}
        if(fed>0) return;
        if(--look>0) return;
        look=LOOK_EVERY;
        var found=seekPrey();
        if(found==null) {
            // R397. Nothing swimming past, but there may be eggs in the gravel it is standing in. A heron picking a
            // redd over is the same bird doing the same thing -- standing in a shallow taking what the water holds --
            // and it costs a handful of block reads only on the ticks when a strike was already going to fail.
            if(level() instanceof ServerLevel server) {
                var nest=Redds.rob(server,blockPosition(),Redds.ROB_REACH);
                if(nest!=null) {
                    getLookControl().setLookAt(nest.getX()+.5,nest.getY()+.5,nest.getZ()+.5);
                    playSound(AtmosphereContent.voice("heron","bill"),.35F,1.1F);
                    fed=FED/2+random.nextInt(FED_SPREAD);
                    if(trips!=null)trips.fed();
                    return;
                }
            }
            // It gives up on a spot eventually and moves a few blocks along the margin, which is what makes a heron
            // something a player meets in a different place each time rather than a fixture.
            if(++timer>wait) {wait=WAIT_MIN+random.nextInt(WAIT_MAX-WAIT_MIN);setWork(Work.WADE);}
            return;
        }
        if(found instanceof MoleCrab crab) peck=new HeronCrab(crab,crab.relocations());
        else prey=(LivingEntity)found;
        getLookControl().setLookAt(found,60,30);
        setWork(Work.STRIKE);
        playSound(AtmosphereContent.voice("heron","step"),.25F,1.25F);
    }
    /** One box per ordinary look. A surfaced mole crab is a fallback after living prey. */
    private Entity seekPrey() {
        LivingEntity best=null;double closest=LOOK*LOOK;
        MoleCrab snack=null;
        boolean beach=standingInShallows()&&!carrying&&(run==null||!run.visit.active());
        for(var seen:level().getEntitiesOfClass(Entity.class,getBoundingBox().inflate(LOOK),
                e->e instanceof LivingEntity living?isPrey(this,living):beach&&e instanceof MoleCrab crab&&crab.out())) {
            if(seen instanceof MoleCrab crab) {
                if(best==null&&(snack==null||distanceToSqr(crab)<distanceToSqr(snack))
                        &&HeronCrab.available(this,crab)) snack=crab;
                continue;
            }
            var entity=(LivingEntity)seen;
            if(!inHuntingGround(entity)) continue;
            // SMALL FAUNA 2.0.3: an adult newt is refused one strike in four.
            if(FoodWeb.refuses(this,entity,random)) continue;
            double d=entity.distanceToSqr(this);
            if(d<closest&&hasLineOfSight(entity)) {closest=d;best=entity;}
        }
        return best==null?snack:best;
    }
    private static boolean inHuntingGround(LivingEntity entity) {
        return entity.isInWater()||FoodWeb.landPrey(FoodWeb.id(entity));
    }
    private static boolean wild(PathfinderMob hunter,LivingEntity entity) {
        return entity.isAlive()&&entity.level()==hunter.level()&&WildPrey.ok(entity)&&!FoodWeb.kept(entity);
    }
    /** What a heron takes: a fish of any kind, a tadpole (which is a fish to the game), or a frog. R314 names all
     *  three, and the same strike serves all three. */
    public static boolean isPrey(PathfinderMob hunter,LivingEntity entity) {
        if(entity.isPassenger()||!wild(hunter,entity)) return false;
        // SMALL FAUNA 2.0.3: the food web decides for the new small animals (listed, fits the mouth, not an eft); the rest
        // keeps the rule below bit for bit.
        String preyId=FoodWeb.id(entity);
        if(FoodWeb.known(preyId)) {
            if(!FoodWeb.allows(hunter,entity)) return false;
            var here=entity.level();
            boolean waterNear=false;
            for(var way:net.minecraft.core.Direction.values()) {
                // SF-11: the cell beside it AND the cell below that one: a mud flat at the tide line is level with the water, so
                // the water a mudskipper sits beside is one cell down from its own feet.
                var beside=entity.blockPosition().relative(way);
                if(here.getFluidState(beside).is(net.minecraft.tags.FluidTags.WATER)
                        ||way.getAxis().isHorizontal()&&here.getFluidState(beside.below()).is(net.minecraft.tags.FluidTags.WATER)) {waterNear=true;break;}
            }
            var floor=here.getBlockState(entity.blockPosition().below());
            boolean mud=floor.is(net.minecraft.world.level.block.Blocks.MUD)||floor.is(net.minecraft.world.level.block.Blocks.MUDDY_MANGROVE_ROOTS);
            // SF2-2: a mole crab out of the water is reached on wet sand within one block of water.
            boolean wetSand=org.realisticworldgen.fabric.mob.MobSpawns.wetSand(here,entity.blockPosition().below());
            if(!FoodWeb.heronReaches(preyId,entity.isInWater(),waterDepth(entity),waterNear,mud,wetSand)) return false;
            return !(entity instanceof MobBehaviour.Prey held)||held.takeableBy(hunter);
        }
        if(entity instanceof AbstractFish||entity instanceof Frog) return true;
        // CRAYFISH 2.6: a crayfish in the shallows, no deeper than a heron can wade to.
        return entity instanceof MobBehaviour.Prey prey&&prey.takeableBy(hunter)&&reachable(waterDepth(entity));
    }
    /** How deep a heron can reach into the water (CRAYFISH 2.6: 1.5 blocks), pure. */
    public static final double REACH_DEPTH=1.5;
    public static boolean reachable(double depth) {return depth<=REACH_DEPTH;}
    /** The water over the animal's feet, in blocks: whole blocks up the column, and the top one at the height the fluid
     *  stands. 0 when it is not in water at all. */
    public static double waterDepth(LivingEntity entity) {
        var level=entity.level();
        var cursor=entity.blockPosition().mutable();
        double depth=0;
        for(int i=0;i<4;i++) {
            var here=level.getFluidState(cursor);
            if(!here.is(FluidTags.WATER)) return depth;
            if(level.getFluidState(cursor.above()).is(FluidTags.WATER)) depth+=1;
            else return depth+here.getHeight(level,cursor);
            cursor.move(0,1,0);
        }
        return 4;
    }
    /** The strike. The neck goes at {@link #STRIKE_TICKS} ticks for the whole movement, and the prey is taken at the
     *  bottom of it -- taken, not damaged at range: it is made to ride this bird. */
    private void striking() {
        setPhase(timer,STRIKE_TICKS);
        getNavigation().stop();
        if(peck!=null) {pecking();return;}
        if(prey==null||isVehicle()||prey.isPassenger()||!wild(this,prey)||prey.distanceToSqr(this)>LOOK*LOOK) {
            setWork(Work.STAND);look=LOOK_EVERY;
            return;
        }
        getLookControl().setLookAt(prey,60,30);
        if(++timer<STRIKE_TICKS) return;
        if(prey.distanceToSqr(this)>STRIKE_REACH*STRIKE_REACH||!atStrikeSurface(prey)
                ||!isPrey(this,prey)||!hasLineOfSight(prey)||!prey.startRiding(this,true,false)) {
            setWork(Work.STAND);look=LOOK_EVERY;
            return;
        }
        prey.setDeltaMovement(Vec3.ZERO);
        setWork(Work.HOLD);
        playSound(AtmosphereContent.voice("heron","step"),.7F,.85F);
    }
    /** RL-33. A salmon targeted in water can breach during the ten-tick strike. Never acquire a fish on land. */
    private boolean atStrikeSurface(LivingEntity target) {
        if(inHuntingGround(target)) return true;
        return target instanceof Salmon fish&&!fish.onGround()&&!fish.isNoAi()&&!fish.isVehicle()&&!fish.isInvisible()
                &&isInWater()&&HeronRun.breach(level(),blockPosition(),fish.blockPosition(),level().getGameTime(),fish.getUUID())
                &&clearBreach(fish);
    }

    /** A salmon with a visible head can still overlap the side of a bank. */
    private boolean clearBreach(Salmon fish) {
        var box=fish.getBoundingBox();
        // Match BlockCollisions' search halo. Only the original fish box decides shape overlap.
        var bounds=box.inflate(1.0e-7);
        return level().hasChunksAt(BlockPos.containing(bounds.minX,bounds.minY,bounds.minZ).offset(-1,-1,-1),
                BlockPos.containing(bounds.maxX,bounds.maxY,bounds.maxZ).offset(1,1,1))
                &&!level().getBlockCollisions(fish,box).iterator().hasNext();
    }
    /** A flat sprite cannot ride the beak. Recheck its exposed position at the bottom of the strike. */
    private void pecking() {
        var crab=peck.crab();
        var result=HeronCrab.result(timer++,standingInShallows()&&HeronCrab.available(this,crab),
                peck.hops(),crab.relocations());
        if(result==HeronCrab.Result.MISS) {setWork(Work.STAND);look=LOOK_EVERY;return;}
        getLookControl().setLookAt(crab,60,30);
        float yaw=Mth.approachDegrees(yBodyRot,HeronCrab.toward(position(),crab.position()),24);
        setYRot(yaw);yBodyRot=yaw;
        if(result==HeronCrab.Result.AIM) return;
        crab.taken(this);
        FoodWeb.ate(this,crab);
        if(trips!=null) trips.fed();
        setWork(Work.SWALLOW);
    }
    /** Held crosswise, and thrashing. The damage is what makes it a kill rather than a carry: a player watching sees
     *  the fish flash and go limp over a couple of seconds. */
    private void holding() {
        setPhase(timer,HOLD_TICKS);
        getNavigation().stop();
        if(lostPrey()) return;
        if(++timer%12==0&&prey.getHealth()>1) prey.hurt(level().damageSources().mobAttack(this),1);
        if(timer>=HOLD_TICKS) setWork(Work.TURN);
    }
    /** Working it round head-first: the turn is real, and {@link #positionRider} reads it. */
    private void turning() {
        setPhase(timer,TURN_TICKS);
        getNavigation().stop();
        if(lostPrey()) return;
        if(++timer%9==0) playSound(SoundEvents.GENERIC_EAT.value(),.25F,1.5F+random.nextFloat()*.4F);
        if(timer>=TURN_TICKS) {
            // DOWN IT GOES. The fish leaves the world here, because from here on it is inside the bird and the only
            // thing to see is the lump. Nothing is dropped: the heron ate it.
            playSound(SoundEvents.GENERIC_EAT.value(),.6F,.9F);
            prey.stopRiding();
            FoodWeb.ate(this,prey);
            if(trips!=null)trips.fed();
            prey.discard();
            prey=null;
            setWork(Work.SWALLOW);
        }
    }
    /** The lump going down. The client runs the bulge off {@link #phase()}, so the two sides agree on where it is. */
    private void swallowing() {
        setPhase(timer,SWALLOW_TICKS);
        getNavigation().stop();
        if(++timer>=SWALLOW_TICKS) {
            // THE INTERLOCK. A heron with a brood to feed does not fill its own belly with what it has just caught: it
            // carries it home. Nothing else about the hunt changes, which is the point -- the behaviour R314 already
            // built is what feeds R336's chicks, rather than a second way of getting food that only nestlings use.
            if(nesting!=null&&nesting.phase()==NestingGoal.Phase.BROOD) carrying=true;
            else fed=FED+random.nextInt(FED_SPREAD);
            setWork(Work.STAND);look=LOOK_EVERY;
            timer=0;
        }
    }
    /** Whether the thing it caught is gone -- killed by something else, or despawned. */
    private boolean lostPrey() {
        if(prey!=null&&prey.getVehicle()==this&&wild(this,prey)) return false;
        setWork(Work.STAND);look=LOOK_EVERY;
        return true;
    }

    // ---------------------------------------------------------------- the player, and the night

    /** FROZEN. It stops, draws its neck right in and holds. It will stand like this for as long as the thing is there,
     *  which is the whole lesson: a player who stops walking gets to watch a heron fish. */
    private void freeze() {
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        setWork(Work.FREEZE);
    }
    private void frozen() {
        getNavigation().stop();
        setDeltaMovement(getDeltaMovement().multiply(.1,1,.1));
        if(MobBehaviour.feared(this,WARY,e->true)!=null||mind().fear()>=.45F) {timer=0;return;}
        if(++timer>FROZEN_FOR) {setWork(Work.STAND);look=LOOK_EVERY;}
    }
    /** Going, HEAVILY. The croak first, then a slow climb: a heron leaving is a loud event, which is what makes coming
     *  too close feel like a mistake. */
    private void flush() {
        // ONE CROAK A FLUSH. Reported from play as "cutting in and out": a bird that was flushed and could not get
        // clear re-entered this method every four ticks -- the scan's own beat -- and started the sound again over
        // itself each time. The sound is now gated on its own cooldown, which is longer than the call it plays, so a
        // croak finishes before another can begin however many times the bird is startled.
        if(croaked<=0) {
            croaked=CROAK_COOLDOWN;
            playSound(AtmosphereContent.voice("heron","croak"),.55F,.95F+random.nextFloat()*.12F);
        }
        // R336: a flushed heron goes to its NEST if it has one, and to the colony tree if it has not -- which is what
        // makes disturbing a heronry send the birds up and then straight back to the same canopy.
        var to=loadedNest(level(),nestAt)?nestAt:findRoost();
        if(to!=null) {roost=to;flyToPerch(to);}
        else {
            // Nowhere to go, so it goes UP and away, which is what a flushed bird with no plan does.
            wings.flyTo(blockPosition().offset(random.nextInt(31)-15,8,random.nextInt(31)-15));
        }
        setWork(Work.FLY);
    }
    /** The flight is {@link BirdFlight}'s -- climb, cruise, descend -- and this only says what to do on landing. */
    private void flying() {
        getNavigation().stop();
        if(wings.flying()) return;
        if(wings.arrived()&&roost!=null&&roost.equals(nestAt)) {setWork(Work.NEST);return;}
        setWork(wings.arrived()&&!level().isBrightOutside()?Work.ROOST:Work.WADE);
    }
    /** A treetop, and BY PREFERENCE one another heron is already in: a heronry is a colony, and one rule makes one.
     *  Its OWN NEST outranks all of that, because the nest tree and the roost tree are the same tree and that is what
     *  makes a heronry the place the eggs are rather than a place the birds happen to sleep. */
    private BlockPos findRoost() {
        if(loadedNest(level(),nestAt)&&level().getBlockState(nestAt).is(BirdContent.BIRD_NEST)) return nestAt;
        // A HERONRY IS BIRDS IN ONE TREE, NOT BIRDS ON ONE BRANCH. Reported from play: a dozen of them "all crowded on
        // a single block". Every bird found the first neighbour and was handed its perch VERBATIM -- one BlockPos, a
        // dozen herons, and nothing in the rule that knew the others existed. It now takes the neighbour as an ANCHOR
        // and asks the shared spacing arithmetic for a perch of its own that stands clear of every roost and every nest
        // the colony has already claimed, and if the tree is full it goes and finds its own rather than sharing.
        var taken=perchesTaken();
        var anchor=colonyAnchor();
        if(anchor!=null) {
            var perch=Nests.spread(anchor,Nests.SPREAD,Nests.APART,taken,p->canPerch(level(),p),random);
            if(perch!=null) return perch;
        }
        return canopy(level(),position(),random,taken);
    }
    // A remembered nest can outlive the chunk. Even landing jitter reads its block.
    static boolean loadedNest(LevelReader level,BlockPos nest) {
        return nest!=null&&level.hasChunkAt(nest);
    }
    static BlockPos canopy(LevelReader level,Vec3 feet,RandomSource random,java.util.List<BlockPos> taken) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int k=0;k<12;k++) {
            int x=Mth.floor(feet.x)+random.nextInt(ROOST_LOOK*2+1)-ROOST_LOOK;
            int z=Mth.floor(feet.z)+random.nextInt(ROOST_LOOK*2+1)-ROOST_LOOK;
            if(!level.hasChunk(x>>4,z>>4)) continue;
            // Walk DOWN from well above: the first leaves found from the top are a canopy, and a heron roosts on top
            // of one and not inside it.
            for(int y=Mth.floor(feet.y)+24;y>feet.y-4;y--) {
                cursor.set(x,y,z);
                if(!level.getBlockState(cursor).is(BlockTags.LEAVES)) continue;
                var over=cursor.above();
                // And a perch of its own still has to stand clear of what the others have taken.
                if(level.getBlockState(over).isAir()&&Nests.clear(over,Nests.APART,taken)) return over.immutable();
                break;
            }
        }
        return null;
    }
    /** The colony's anchor: the roost or nest of the nearest other heron, which is what a new arrival joins. */
    private BlockPos colonyAnchor() {
        BlockPos best=null;double closest=Double.MAX_VALUE;
        for(var other:level().getEntitiesOfClass(Heron.class,getBoundingBox().inflate(COLONY_LOOK),
                h->h!=this&&(h.roost!=null||h.nestAt!=null))) {
            var at=other.nestAt!=null?other.nestAt:other.roost;
            double d=at.distToCenterSqr(getX(),getY(),getZ());
            if(d<closest) {closest=d;best=at;}
        }
        return best;
    }
    /** Every perch and nest the herons within reach have already claimed. A CLAIM, not an occupancy: a bird that has
     *  chosen a branch and is still flying to it owns that branch. */
    private java.util.List<BlockPos> perchesTaken() {
        var out=new java.util.ArrayList<BlockPos>();
        for(var other:level().getEntitiesOfClass(Heron.class,getBoundingBox().inflate(COLONY_LOOK),h->h!=this)) {
            if(other.roost!=null) out.add(other.roost);
            if(other.nestAt!=null) out.add(other.nestAt);
        }
        return out;
    }
    /** Whether a block is somewhere a heron can stand: air, on a canopy or on anything solid. */
    static boolean canPerch(LevelReader level,BlockPos at) {
        if(!level.hasChunkAt(at)||!level.getBlockState(at).isAir()) return false;
        var under=level.getBlockState(at.below());
        return under.is(BlockTags.LEAVES)||under.is(BlockTags.LOGS)
                ||under.isFaceSturdy(level,at.below(),net.minecraft.core.Direction.UP);
    }
    /** Roosting. It stands in the top of its tree on one leg until the light comes back, and now and then a feather
     *  comes down -- which is what a player who never sees the birds finds under a heronry (R302). */
    private void roosting() {
        getNavigation().stop();
        setDeltaMovement(getDeltaMovement().multiply(.4,.6,.4));
        if(level() instanceof ServerLevel server&&random.nextInt(FEATHER_EVERY)==0)
            server.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(server,getX(),getY()-1,getZ(),
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FEATHER)));
        if(level().isBrightOutside()&&++timer>40) {roost=null;setWork(Work.FLY);}
    }
    private void toRoost() {
        roost=findRoost();
        if(roost!=null) {flyToPerch(roost);setWork(Work.FLY);}
    }
    /** BN-12. Flies to a perch and lands at a JITTERED point of its top, the perch cell claimed (one heron to a branch top),
     *  so a heronry's birds spread over a canopy instead of standing on one block. */
    private void flyToPerch(BlockPos to) {
        var env=new org.realisticworldgen.fabric.mob.Spots.LevelEnv(level());
        boolean nest=to.equals(nestAt);
        var cell=nest?to:to.below();
        if(!nest) org.realisticworldgen.fabric.mob.Spots.Claims.of(level()).claim(to,BirdRoutine.RoutineGoal.PERCH,getUUID(),1,level().getGameTime());
        wings.flyTo(to,org.realisticworldgen.fabric.mob.Spots.jitter(env,cell,random,.35));
    }

    // ---------------------------------------------------------------- R336: the nest

    @Override public BirdBehaviour.Kind kind() {return NESTING;}
    @Override public BlockPos nest() {return nestAt;}
    @Override public void setNest(BlockPos pos) {nestAt=pos;if(pos!=null) roost=pos;}
    @Override public boolean sitting() {return entityData.get(SITTING);}
    @Override public void setSitting(boolean down) {entityData.set(SITTING,down);}
    @Override public boolean carryingFood() {return carrying;}
    // ---- BN-12: the pair, the act and the nestling (Brood.Chick)
    @Override public UUID mate() {return life.mate();}
    @Override public void setMate(UUID mate) {life.setMate(mate);}
    @Override public boolean male() {return life.male();}
    @Override public void setMale(boolean male) {life.setMale(male);}
    @Override public boolean needsMate() {return true;}
    @Override public byte act() {return life.act();}
    @Override public int actTicks() {return life.actTicks();}
    @Override public void setAct(byte act,int ticks) {life.setAct(act,ticks);}
    @Override public net.minecraft.sounds.SoundEvent callSound() {return AtmosphereContent.voice("heron","bill");}
    @Override public Vec3 pinPoint() {return pin==null?null:pin.point();}
    @Override public void setPin(Brood.Pin next) {
        pin=next;
        if(next!=null) setWork(Work.NEST);
        else if(isBaby()) setWork(Work.STAND);
    }
    @Override public void beg(boolean begging) {}
    @Override public int crouch() {return crouchTicks;}
    @Override public void setCrouch(int ticks) {crouchTicks=ticks;}
    /** A pinned chick: held on its platform (server: the pin; client: the NEST work a baby never otherwise has). */
    private boolean pinnedNow() {return isBaby()&&(pin!=null||level().isClientSide()&&working()==Work.NEST);}
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        life.spawned(this,level,reason);
        return out;
    }
    @Override public void gaveFood() {carrying=false;fed=FED/3;}
    @Override public BirdFlight flight() {return wings;}
    /** A chick is a heron that is a baby, so vanilla's own ageing grows it and nothing here invents a second way. */
    @Override public AgeableMob chick() {return HeronContent.HERON.create(level(),EntitySpawnReason.BREEDING);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob partner) {
        var child=chick();
        LandStock.inherit(this,partner,child);
        return child;
    }
    /** Told to go somewhere. Anything far off or well above it is a FLIGHT; a few blocks across the shallows is a walk.
     *  Which of the two it is is the bird's business and not the goal's, which is why this is here. */
    @Override public void goTo(BlockPos pos) {
        if(pos==null) return;
        double flat=pos.distToCenterSqr(getX(),getY(),getZ());
        if(wings.flying()) return;
        if(flat>64||pos.getY()-getY()>3) {wings.flyTo(pos);setWork(Work.FLY);return;}
        if(!life.walking()) life.goNear(this,pos,.8,.4);
    }
    @Override public boolean reached(BlockPos pos) {return pos!=null&&!wings.flying()&&pos.distToCenterSqr(getX(),getY(),getZ())<9;}
    /** What the nesting goal is up to, for the model, the census and the report. */
    public NestingGoal nestingPhase() {return nesting;}

    // ---------------------------------------------------------------- standing in the water

    /** Whether it is in water it can stand up in: ankle to knee, and not swimming. */
    private boolean standingInShallows() {
        var under=blockPosition().below();
        if(!level().getBlockState(under).isSolid()&&!level().getFluidState(under).is(FluidTags.WATER)) return false;
        return level().getFluidState(blockPosition()).is(FluidTags.WATER)
                ||level().getFluidState(blockPosition().below()).is(FluidTags.WATER);
    }
    private boolean fishingCell(BlockPos pos) {
        if(!level().getBlockState(pos.below()).isSolid()||!level().getFluidState(pos).is(FluidTags.WATER))return false;
        for(int i=1;i<=WADEABLE;i++) {
            var p=pos.above(i);
            if(!level().getFluidState(p).is(FluidTags.WATER))return level().getBlockState(p).isAir()&&level().getBlockState(p.above()).isAir();
        }
        return false;
    }
    /** A place to stand in the shallows: a column of water no deeper than {@link #WADEABLE}, within a short walk. */
    private BlockPos findShallows() {
        var cursor=new BlockPos.MutableBlockPos();
        for(int k=0;k<10;k++) {
            int x=Mth.floor(getX())+random.nextInt(17)-8;
            int z=Mth.floor(getZ())+random.nextInt(17)-8;
            if(!level().hasChunk(x>>4,z>>4)) continue;
            for(int y=Mth.floor(getY())+3;y>getY()-5;y--) {
                cursor.set(x,y,z);
                if(!level().getFluidState(cursor).is(FluidTags.WATER)) continue;
                // Deep water is no use: it has to be able to reach the bottom with its feet.
                int floor=y;
                while(floor>y-WADEABLE-1&&level().getFluidState(cursor.set(x,floor-1,z)).is(FluidTags.WATER)) floor--;
                if(y-floor>WADEABLE) break;
                return new BlockPos(x,floor,z);
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- the fish in the beak

    /** THE FISH IS HELD AT THE BEAK, and the model's beak is a long way from the bird's own position: seven units out
     *  and about twenty up. This is what makes R314's "held crosswise in its beak" literally true rather than a picture
     *  of it, and it is why the prey is a passenger and not a number on the entity. */
    @Override protected Vec3 getPassengerAttachmentPoint(Entity passenger,EntityDimensions dimensions,float scale) {
        float yaw=yBodyRot*Mth.DEG_TO_RAD;
        // The beak's tip in the model drops as the neck goes out and lifts as it comes back, so the hold is at the
        // height the beak is actually at rather than at a constant one.
        float p=phase();
        double high=switch(working()) {case HOLD->1.42;case TURN->1.46;case STRIKE->Mth.lerp(p,1.40,.30);default->1.40;};
        double ahead=switch(working()) {case STRIKE->Mth.lerp(p,.70,1.20);default->.75;};
        return new Vec3(-Mth.sin(yaw)*ahead,high,Mth.cos(yaw)*ahead);
    }
    /** Crosswise across the beak, and then worked ROUND. The passenger's own yaw is turned from square across the head
     *  to straight down it over the whole of {@link Work#TURN}, which is the thing a player is meant to watch. */
    @Override protected void positionRider(Entity passenger,Entity.MoveFunction move) {
        super.positionRider(passenger,move);
        float round=working()==Work.TURN?phase():working()==Work.SWALLOW?1:0;
        // Ninety degrees across the beak at the moment it comes out of the water, nought when it is head-first and
        // ready to go down.
        float across=Mth.lerp(round,90,0);
        // It is not dead yet and it is not still: while it is crosswise it thrashes, and it thrashes less as it tires.
        float alive=working()==Work.HOLD?1-phase()*.7F:working()==Work.TURN?.3F*(1-phase()):0;
        float shake=alive*14*Mth.sin(tickCount*.9F);
        passenger.setYRot(yBodyRot+across+shake);
        passenger.setYHeadRot(passenger.getYRot());
        passenger.setXRot(alive*10*Mth.sin(tickCount*.7F));
    }
    @Override protected boolean canAddPassenger(Entity passenger) {
        return peck==null&&getPassengers().isEmpty()&&passenger instanceof LivingEntity living&&isPrey(this,living);
    }
    /** Nothing climbs onto a heron: the only thing that ever rides one is the fish it has just taken, and only at the
     *  moment it takes it. */
    @Override protected boolean couldAcceptPassenger() {return peck==null&&working()==Work.STRIKE;}

    /** {@link BirdFlight} moves the bird itself while it is in the air, so travel must keep out of its way entirely:
     *  two things calling move in one tick is how a flying mob ends up jittering. On the ground it walks like anything
     *  else. */
    /** R433. In the air, on either side: the flight on the server, the phase it sent on a client. */
    private boolean aloft() {return BirdMotion.aloft(this,entityData,FLIGHT,wings);}
    @Override public void travel(Vec3 input) {
        if(aloft()) return;
        super.travel(input);
    }
    /** No gravity while it is flying -- the flight does its own vertical -- and a sitting bird does not slide off its
     *  nest either, because a nest has no collision and the bird would fall through the canopy. */
    @Override protected double getDefaultGravity() {return aloft()||sitting()||pinnedNow()?0:.08;}
    /** A chick on a treetop platform never falls hurt (Brood.fallSafe), and a heron is a flier. */
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {
        return BirdLife.hurtsOnFall(this,true)&&super.causeFallDamage(distance,multiplier,source);
    }
    @Override public boolean isInWall() {return !pinnedNow()&&super.isInWall();}

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()&&working()!=Work.FLY) {
            playSound(AtmosphereContent.voice("heron","bill"),.6F,1F);
            roost=findRoost();
            setWork(Work.FLY);
        }
        return hurt;
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Fed",fed);
        output.putString("Work",working().name());
        output.putBoolean("Carrying",carrying);
        life.save(output);
        // A nest outlives a session, an unload and a winter, so it is the one thing here that must be written down.
        if(nestAt!=null) {
            output.putInt("NestX",nestAt.getX());output.putInt("NestY",nestAt.getY());output.putInt("NestZ",nestAt.getZ());
        }
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        fed=input.getIntOr("Fed",FED);
        String name=input.getStringOr("Work",Work.STAND.name());
        for(Work w:Work.values()) if(w.name().equals(name)) setWork(w);
        carrying=input.getBooleanOr("Carrying",false);
        life.load(input);
        nestAt=input.getIntOr("NestY",Integer.MIN_VALUE)==Integer.MIN_VALUE?null
                :new BlockPos(input.getIntOr("NestX",0),input.getIntOr("NestY",0),input.getIntOr("NestZ",0));
        if(nestAt!=null) roost=nestAt;
        // Nothing is resumed with a fish in its beak, or in mid-air: a heron loaded mid-meal starts again, standing.
        if(feeding()||working()==Work.STRIKE||working()==Work.FLY) setWork(Work.STAND);
        wings.stop();
        prey=null;look=LOOK_EVERY;
    }
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("heron","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("heron","death");}
    @Override protected float getSoundVolume() {return .5F;}
    @Override public float getVoicePitch() {return 1.9F+random.nextFloat()*.2F;}
    @Override public boolean isFlapping() {return aloft();}
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.EVENTS;}
    /** A standing heron does not push and is not pushed: it is holding a position, which is the whole behaviour. */
    @Override public boolean isPushable() {return working()!=Work.STAND&&working()!=Work.FREEZE&&!pinnedNow();}
}
