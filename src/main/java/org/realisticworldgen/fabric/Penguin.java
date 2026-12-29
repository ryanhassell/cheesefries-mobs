package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.bird.DefendNestGoal;
import org.realisticworldgen.fabric.bird.NestingGoal;
import org.realisticworldgen.fabric.bird.Nests;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.HuddleGoal;
import org.realisticworldgen.fabric.mob.MobSpawns;

import java.util.UUID;

/** R362, R435, pkg/penguin2. THE PENGUINS: the ADELIE of the cold rocky coasts ({@link AdeliePenguin}) and the EMPEROR
 *  of the winter sea ice ({@link EmperorPenguin}), one body of code with each species' life written into it.
 *
 *  <h2>What both do</h2>
 *  They move as three different animals, each ON A PATH that goes round what it cannot pass: UPRIGHT, waddling, on the
 *  amphibious navigation's path; ON ITS BELLY, the TOBOGGAN, on snow and ice where the way ahead is long and not uphill,
 *  and down any slope; IN THE WATER, the fastest thing in this mod's water, PORPOISING at the surface, DIVING for what is
 *  below it, and coming out by a HOP onto the ice or the shore -- a real leap with collision the whole way. A colony
 *  HUDDLES in the cold ({@link HuddleGoal}), CALLS in the ecstatic display, goes to the sea in SINGLE FILE and BOLTS for
 *  it together when something comes ({@link PenguinGoals}).
 *
 *  <h2>What each does as its own species</h2>
 *  <ul>
 *  <li>THE ADELIE breeds on ice-free rocky shore in the summer, on a SCRAPE of PEBBLES carried one at a time and stolen
 *      from the next nest in full view (R362, {@link NestingGoal}, {@link DefendNestGoal}); it toboggans at every
 *      chance. Its chick is a ball of sooty down, brooded under the sitting parent at the nest and then left in a creche.
 *      </li>
 *  <li>THE EMPEROR lives and breeds on the sea ice through the polar WINTER and makes NO NEST: a pair courts, the egg is
 *      passed to one of them and carried on its FEET under the fold of its belly all winter, and the chick rides there
 *      too until it is big enough to stand on the ice ({@link #emperorYear}). It huddles hard, in a slowly turning mass;
 *      it walks slowly and upright and toboggans less; it dives longer and deeper.</li>
 *  </ul>
 *
 *  <h2>Chicks</h2>
 *  A chick is its own model and skin, not a small adult. It keeps to its parent, BEGS at its bill and is fed from it,
 *  SHELTERS against it -- under the sitting Adelie at the nest, on the emperor's feet -- and older, when the parents
 *  are away at sea, stands in a CRECHE with the others ({@link PenguinGoals.Chick}). It grows up on vanilla's own
 *  ageing, faster for every feed.
 *
 *  IT DOES NOT FLY, and the shared {@link BirdFlight} is therefore never started -- {@link #goTo} walks. */
public abstract class Penguin extends AgeableMob implements BirdBehaviour.Nester,HuddleGoal.Huddler,org.realisticworldgen.fabric.bird.Brood.Chick {
    /** WHAT MAKES ONE SPECIES NOT THE OTHER, in numbers the shared code reads. */
    public enum Species {
        /** Common tobogganer, a near-surface feeder, a colony that huddles only in real cold. */
        ADELIE(5,4,.42,0,1400,.62F,.45F,.95,0,.85F,.40F),
        /** A slow upright walker that toboggans less, dives long and deep, and huddles hard in a turning mass. */
        EMPEROR(9,14,.46,6,2600,.34F,.22F,.78,.22,.60F,.22F);

        /** How far a path must run on over snow or ice before it is worth lying down for, and how rarely it lies down
         *  on a slope for its own sake. */
        public final double tobogganWorth;public final int funSlide;
        /** Its swimming speed, how far under the surface it cruises when it is only travelling, and the longest it
         *  stays at sea. */
        public final double swimSpeed;public final int deep,longestSwim;
        /** How cold it must be to huddle and to keep huddling, how close it presses, and how its huddle turns. */
        public final float huddleStart,huddleHold;public final double huddleSpacing,swirl;
        /** Its voice: the lowest pitch a bird of it calls at, and the spread above that. */
        public final float voiceLow,voiceSpread;
        Species(double tobogganWorth,int funSlide,double swimSpeed,int deep,int longestSwim,float huddleStart,float huddleHold,
                double huddleSpacing,double swirl,float voiceLow,float voiceSpread) {
            this.tobogganWorth=tobogganWorth;this.funSlide=funSlide;this.swimSpeed=swimSpeed;this.deep=deep;
            this.longestSwim=longestSwim;this.huddleStart=huddleStart;this.huddleHold=huddleHold;
            this.huddleSpacing=huddleSpacing;this.swirl=swirl;this.voiceLow=voiceLow;this.voiceSpread=voiceSpread;
        }
    }
    /** The whole of the animal. A chick BEGS and SHELTERS; its creche is a HUDDLE. */
    public enum Work {STAND,WALK,TOBOGGAN,SWIM,PORPOISE,DIVE,HOP,PEBBLE,NEST,HUDDLE,CALL,BEG,SHELTER}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Penguin.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Penguin.class,EntityDataSerializers.BYTE);
    /** WHETHER IT HAS A PEBBLE IN ITS BILL, sent to the client because the stealing happens IN FULL VIEW (R362). */
    private static final EntityDataAccessor<Boolean> PEBBLE=SynchedEntityData.defineId(Penguin.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SITTING=SynchedEntityData.defineId(Penguin.class,EntityDataSerializers.BOOLEAN);
    /** An emperor's EGG, carried on its feet: sent, because the white of it under the belly is the whole display. */
    private static final EntityDataAccessor<Boolean> EGG=SynchedEntityData.defineId(Penguin.class,EntityDataSerializers.BOOLEAN);
    /** Whether an emperor is on its heels over an egg or a small chick: sent, because the pose is the carrying. */
    private static final EntityDataAccessor<Boolean> POUCH=SynchedEntityData.defineId(Penguin.class,EntityDataSerializers.BOOLEAN);
    /** How grown a chick is, 0 to 100: sent, because the client draws it from small to near its parent's size and
     *  vanilla sends a young animal's age as nothing but a flag. */
    private static final EntityDataAccessor<Byte> GROWTH=SynchedEntityData.defineId(Penguin.class,EntityDataSerializers.BYTE);

    /** The drop over two blocks at which it goes on its belly for the fun of it, and how hard a toboggan pushes. */
    public static final double TOBOGGAN_SLOPE=.55,TOBOGGAN_PUSH=.075,TOBOGGAN_MOST_SPEED=.36;
    /** How long it will slide down a slope for no reason before it gets up and looks about. */
    public static final int TOBOGGAN_MOST=90;
    /** How often it leaves the water in an arc, and how high. */
    public static final double PORPOISE_UP=.62;
    public static final int PORPOISE_EVERY=26,PORPOISE_TICKS=14;
    /** THE HOP OUT: how high a lip it will leap onto from the water, how long the leap may take, and its throw. */
    public static final double HOP_MOST=1.7,HOP_UP=.56,HOP_ALONG=.27;
    public static final int HOP_TICKS=16;
    /** How far it looks for a nest to rob, for a pebble on the ground, for the sea and for a fish. */
    public static final int ROB_LOOK=16,PEBBLE_LOOK=20,SEA_LOOK=48,FISH_LOOK=12;
    /** One pebble errand in this many is a theft from the nest next door. */
    public static final int ROB_ONE_IN=3;
    /** How often a walked block is counted toward wear. */
    public static final int WEAR_EVERY=40;
    /** A full belly lasts this long; under this share of it the bird goes to sea, over this share it comes out. */
    public static final int FED=3000,FED_SPREAD=2400;
    public static final float HUNGRY=.55F,SATED=.18F;
    /** How grown a chick is before it stops sheltering against its parent, and before it will stand in a creche. */
    public static final float SMALL=.35F,CRECHE=.45F;
    /** How much of its growing one feed from a parent gives a chick, in seconds of vanilla's ageing. */
    public static final int FEED_GROWS=60;

    /** R336, R362. THE ADELIE'S NEST: a SCRAPE of pebbles on open ground, in a CROWD -- two blocks apart and a score of
     *  nests to a colony; two eggs; and it FETCHES, which is the whole of the pebble economy in one boolean. */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.SCRAPE,new BirdBehaviour.Colony(true,2,20,8),
            1,2,120,5000,11000,2,6,BirdEggs.Species.PENGUIN,true);
    /** THE EMPEROR'S YEAR, in ticks: how long a pair courts before the egg is passed, how long it is carried on the feet
     *  before it hatches, and how close two birds must be to pair. It makes no nest; the {@link BirdBehaviour.Kind} it
     *  answers the shared contract with is never handed to a nesting goal. */
    public static final int COURT=240,CARRY=6000,PAIR_REACH=8;
    static final BirdBehaviour.Kind NO_NEST=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.CARRY,BirdBehaviour.ALONE,1,1,120,CARRY,11000,1,3,BirdEggs.Species.PENGUIN,false);

    /** THE COLONY SMOKE'S CLOCK. A season is a quarter of a 32-day year (eight days) and an egg takes most of an hour; the colony smoke
     *  watches for three minutes. So the smoke -- and nothing else -- runs the breeding clocks this many times over, which
     *  is the only way an egg can be SEEN to hatch and a chick to grow in a run that finishes. 1 in any real game. */
    static int haste=1;

    private Work work=Work.STAND;
    private int timer,fed,slide,stroke,wear,swum,afraid,hop,tired;
    private final PenguinDrying drying=new PenguinDrying();
    private int shookAt=-PenguinDrying.LENGTH;
    private BlockPos nestAt,errand,shore;
    private LivingEntity prey;
    private double errandBest;private int errandSince;
    private BlockPos hopLip,failedLip;private int failedAt;
    private Vec3 hopDir;private double hopTop;
    private boolean carrying,funSlide;
    /** Made in {@link #registerGoals}, which the Mob constructor calls: no initialiser, or it would be wiped after. */
    private NestingGoal nesting;
    /** It never flies. The shared flight is held so the framework's Nester contract is answered honestly. */
    private final BirdFlight wings=new BirdFlight(this,0,0,0);
    /** The emperor's year: its mate, how long they have courted, how long it has carried the egg. And a chick's two
     *  parents -- the one that brooded it and that one's mate -- which is who it begs from. */
    private UUID mate,parent,parent2;
    /** BN-12. Its sex, assigned once at spawn ({@link org.realisticworldgen.fabric.bird.Courtship#sexAtSpawn}); a nestling's pin on
     *  its scrape ({@link org.realisticworldgen.fabric.bird.Brood.Chick}); the loose walks of an errand and of a goTo. */
    private boolean male=true;
    private org.realisticworldgen.fabric.bird.Brood.Pin pin;
    private int crouchTicks;
    private org.realisticworldgen.fabric.mob.Spots.Approach errandWalk,goWalk;
    private BlockPos errandWalkFor,goWalkFor;
    /** Errand cells: a pebble or a nest to rob is a claimed cell (two thieves at most). */
    static final byte ERRAND=(byte)'E';
    private int courted,carried,shelteredAt=-100,fedAt=-1000;
    /** Client only, eased: upright, on its belly, wet, porpoising, diving, the hop, the huddle, the call, brooding, the
     *  pebble, the flipper beat -- and the pouch and the egg, and a chick's begging, sheltering and growth. */
    public float upright,uprightO,belly,bellyO,beat,beatO,brood,broodO,wet,wetO,bill,billO,arc,arcO,dive,diveO,
            huddle,huddleO,call,callO,hopping,hoppingO,pouchO,pouched,eggO,egged,begO,begging,shelterO,sheltering;

    protected Penguin(EntityType<? extends Penguin> type,Level level) {
        super(type,level);
        moveControl=new Control(this);
        fed=random.nextInt(FED);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,0);
    }
    /** Which penguin this is. A method and not a field, because the Mob constructor asks it -- in registerGoals -- before
     *  any field of this class is set. */
    public abstract Species species();
    public boolean emperor() {return species()==Species.EMPEROR;}

    /** ATTACK DAMAGE because DefendNestGoal strikes an intruder at the nest, and a mob without it cannot strike at all.
     *  WATER MOVEMENT at a full walk: wading up a beach a penguin is on its feet and not slowed like a cow. */
    static AttributeSupplier.Builder attributes(double health,double speed) {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,health).add(Attributes.MOVEMENT_SPEED,speed)
                .add(Attributes.WATER_MOVEMENT_EFFICIENCY,1.0)
                .add(Attributes.FOLLOW_RANGE,20)
                .add(Attributes.ATTACK_DAMAGE,1);
    }
    /** ONE NAVIGATION FOR LAND AND WATER, so a path to the sea runs into the sea and a path to a fish goes round the
     *  rocks between: the swimming and the toboggan both follow the path it plans, with their own push. */
    @Override protected PathNavigation createNavigation(Level level) {
        var nav=new AmphibiousPathNavigation(this,level);
        nav.setCanFloat(false);
        return nav;
    }
    /** THE VANILLA WALK IS ITS OWN ONLY ON ITS FEET. In the water, on its belly and in the leap it moves itself. */
    static final class Control extends net.minecraft.world.entity.ai.control.MoveControl {
        Control(Penguin penguin) {super(penguin);}
        @Override public void tick() {
            var p=(Penguin)mob;
            if(p.swimming()&&!p.sitting()||p.work==Work.TOBOGGAN||p.work==Work.HOP) {
                operation=Operation.WAIT;mob.setZza(0);mob.setJumping(false);return;
            }
            super.tick();
        }
    }
    @Override protected void registerGoals() {
        // FEAR FIRST: the whole colony bolts for the water, and the water is where a penguin is not clumsy.
        // BN-12: an Adelie chick hatched on its scrape is PINNED there (Brood.NESTLING) until it can stand; the emperor's chick
        // is on no nest block, so the goal never finds a pin for it.
        goalSelector.addGoal(0,new org.realisticworldgen.fabric.bird.Brood.NestlingGoal(this));
        goalSelector.addGoal(0,new PenguinGoals.Bolt(this));
        // A CHICK's whole life, in one goal: its parent, its begging, its shelter and its creche.
        goalSelector.addGoal(1,new PenguinGoals.Chick(this));
        if(species()==Species.ADELIE) {
            nesting=new NestingGoal(this,this);
            // THE DEFENCE IS INVERTED HERE: what an Adelie drives off its nest is ANOTHER PENGUIN WITH A PEBBLE.
            goalSelector.addGoal(1,new DefendNestGoal(this,this,NESTING.defend(),this::thief));
            goalSelector.addGoal(2,nesting);
        }
        var s=species();
        goalSelector.addGoal(3,new HuddleGoal(this,.7,9,s.huddleSpacing,s.huddleStart,s.huddleHold,s.swirl));
        goalSelector.addGoal(4,new PenguinGoals.ToSea(this));
        goalSelector.addGoal(5,new PenguinGoals.SingleFile(this));
        goalSelector.addGoal(6,new PenguinGoals.Display(this));
        goalSelector.addGoal(7,new PenguinGoals.Stroll(this));
        goalSelector.addGoal(8,new net.minecraft.world.entity.ai.goal.RandomLookAroundGoal(this));
    }
    /** What an Adelie considers an intruder: a neighbour carrying a pebble, or anything that is not a penguin at all. */
    private boolean thief(Entity entity) {
        if(entity==this) return false;
        if(entity instanceof Penguin other) return other.carrying&&!other.isBaby();
        if(entity instanceof net.minecraft.world.entity.player.Player player&&player.isSpectator()) return false;
        return entity instanceof LivingEntity living&&living.isAlive();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.STAND.ordinal());
        data.define(PHASE,(byte)0);
        data.define(PEBBLE,false);
        data.define(SITTING,false);
        data.define(EGG,false);
        data.define(POUCH,false);
        data.define(GROWTH,(byte)100);
    }
    public Work working() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public float phase() {return Math.clamp(entityData.get(PHASE)/100F,0,1);}
    /** Whether a pebble is drawn in its bill. */
    public boolean pebble() {return entityData.get(PEBBLE);}
    /** Whether an egg is on its feet. */
    public boolean egg() {return entityData.get(EGG);}
    /** Whether it is on its heels over what it carries on its feet. */
    public boolean pouching() {return entityData.get(POUCH);}
    /** How grown it is, 0 hatched to 1 grown: what the client draws a chick's size from. */
    public float growth() {return Math.clamp(entityData.get(GROWTH)/100F,0,1);}
    void setWork(Work next) {
        if(working()!=next) entityData.set(WORK,(byte)next.ordinal());
        if(work!=next) {timer=0;entityData.set(PHASE,(byte)0);}
        work=next;
    }
    void setPhase(int now,int of) {entityData.set(PHASE,(byte)Math.clamp(now*100/Math.max(1,of),0,100));}
    private void setCarrying(boolean has) {carrying=has;entityData.set(PEBBLE,has);}

    // ---------------------------------------------------------------- what it wants (R433's shape)

    /** How hungry, 0 fed to 1 starving: it goes to sea over {@link #HUNGRY} and comes out under {@link #SATED}. A chick
     *  is never hungry in this sense -- it is fed, and does not go to sea. */
    public float hunger() {return isBaby()?0:1-Math.clamp(fed/(float)FED,0,1);}
    /** HOW COLD, 0 to 1: nothing on a warm shore; on a cold coast a little by day, a good deal at night, and a
     *  blizzard -- snow falling in a cold place -- is the worst there is. An emperor on the winter ice is colder again:
     *  the polar winter is what its huddle is for. What it huddles against. */
    @Override public float chill() {
        if(chillAt!=tickCount/20) {
            chillAt=tickCount/20;
            var pos=blockPosition();
            var biome=level().getBiome(pos).value();
            float cold=biome.coldEnoughToSnow(pos,level().getSeaLevel())?1:Math.clamp((.45F-biome.getBaseTemperature())*2.5F,0,1);
            // The planet's own climate as well as the biome's: a penguin's cold coast is cold because of its sea.
            var planet=MobSpawns.planet(level());
            if(planet!=null) cold=Math.max(cold,Math.clamp((float)(.35-planet.column(pos.getX(),pos.getZ()).temperature())/.25F,0,1));
            float night=level().isBrightOutside()?0:1;
            float storm=PlanetGlobalWeather.precipitatingOver(level(),pos)?1:0;
            float winter=emperor()&&BirdSeason.season(level(),pos)==BirdSeason.Season.WINTER?1:0;
            chilled=Math.clamp(cold*(.30F+.45F*night+.50F*storm+.25F*winter),0,1);
        }
        return chilled;
    }
    private int chillAt=-1;
    private float chilled;
    /** How tired, 0 to 1: a long swim tires it, and a tired bird rests ashore before it goes to sea again. */
    public float fatigue() {return Math.clamp(tired/600F,0,1);}
    /** How frightened, 0 to 1, falling away over a few seconds after whatever did it. */
    public float fear() {return Math.clamp(afraid/100F,0,1);}
    /** Told by a neighbour's alarm, or by something it saw, to be afraid. */
    void frighten(int ticks) {afraid=Math.max(afraid,ticks);}
    /** Whether it is carrying something on its feet it must not leave -- an egg, or a small chick -- and so stays where
     *  it is: no running to the sea, no strolling, only the slow shuffle of the huddle. */
    public boolean tethered() {return !isBaby()&&(egg()||tickCount-shelteredAt<20&&emperor());}
    @Override public boolean canHuddle() {
        return !isBaby()&&!swimming()&&!sitting()&&!carrying&&work!=Work.TOBOGGAN&&work!=Work.HOP&&fear()<.3F
                &&(hunger()<.85F||tethered());
    }
    @Override public void huddling(boolean on) {
        if(on) setWork(Work.HUDDLE); else if(work==Work.HUDDLE) setWork(Work.STAND);
    }
    /** SWIMMING, which is not the same as wet: water at least half way up it. In the shallows it WALKS. */
    public boolean swimming() {return isInWater()&&getFluidHeight(FluidTags.WATER)>SWIM_DEPTH;}
    public static final double SWIM_DEPTH=.45;
    /** Whether it is going somewhere on land, and not otherwise busy: what the single file falls in behind. */
    public boolean travelling() {return (work==Work.WALK||work==Work.TOBOGGAN)&&getNavigation().isInProgress();}
    /** Whether it is on its way to the sea. */
    public boolean seaBound() {return seaBound;}
    private boolean seaBound;
    void headForSea(boolean on) {seaBound=on;}
    /** Who it is walking behind in a single file, so two never take each other. */
    private Penguin follows;
    Penguin follows() {return follows;}
    void following(Penguin leader) {follows=leader;}
    /** Whether it is standing in a huddle. */
    boolean huddled() {return work==Work.HUDDLE;}
    /** Whether it is free to stand and display: grown, on its feet, on land, with nothing else on. */
    public boolean idle() {
        return !isBaby()&&!tethered()&&!swimming()&&(work==Work.STAND||work==Work.NEST&&!sitting())&&!carrying&&fear()<.2F;
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        if(fed>0&&!tethered()) fed--;
        if(afraid>0) afraid--;
        if(tickCount%20==0) {
            entityData.set(GROWTH,(byte)(isBaby()?Math.clamp((getAge()+AgeableMob.BABY_START_AGE*-1)*100/-AgeableMob.BABY_START_AGE,0,99):100));
            entityData.set(POUCH,tethered());
        }
        if(emperor()&&!isBaby()) {emperorYear();if(tickCount%20==11) fetchChick();}
        else if(!isBaby()) adelieGuard();
        if(!isBaby()&&tickCount%40==7) comeToChick();
        // BEGGED AT, a parent stands still for it: a chick cannot feed from a bird that walks off.
        if(!isBaby()&&tickCount-beggedAt<10&&!swimming()&&beggar!=null) {
            getNavigation().stop();
            getLookControl().setLookAt(beggar,30,40);
        }
        if(drying.pending()) {
            byte event=drying.tick(tickCount,work,onGround(),!isInWater(),
                    getNavigation().isDone()&&getDeltaMovement().horizontalDistanceSqr()<.03*.03,
                    isAlive()&&!isNoAi()&&!isBaby()&&afraid==0&&hurtTime==0&&!isPassenger()
                            &&!isVehicle()&&getTarget()==null,
                    carrying||sitting()||tethered()||tickCount-beggedAt<10||tickCount-shelteredAt<20
                            ||nestBusy()||seaBound);
            if(event!=0) level().broadcastEntityEvent(this,event);
        }
        if(work==Work.HOP) {hopping();return;}
        // IN THE WATER IT IS A DIFFERENT ANIMAL, and that outranks everything but the nest.
        if(swimming()&&!sitting()) {
            if(egg()) dropEgg();
            if(swum==0) fledAt=fear()>.3F?1:0;
            swim();return;
        }
        if(onGround()&&tickCount%10==0) lastLand=blockPosition();
        // IN THE AIR ON A PORPOISE the arc carries it and it is still swimming: it is not out until it stands.
        if(work==Work.PORPOISE&&!onGround()) return;
        if(swum>0&&onGround()) {
            drying.ashore(tickCount,swum,isBaby());
            if(swum>400) tired=Math.min(1200,swum/2);
            swum=0;swimTo=null;swimFrom=null;prey=null;fledAt=0;
        }
        if(tired>0) tired--;
        if(nestBusy()) {setWork(Work.NEST);wearHere();return;}
        switch(work) {
            case TOBOGGAN->tobogganing();
            case PEBBLE->{onErrand();if(getNavigation().isInProgress()) wearHere();}
            case HUDDLE,CALL,BEG,SHELTER->{}
            case SWIM,PORPOISE,DIVE->setWork(Work.STAND);
            default->onFoot();
        }
    }
    private boolean nestBusy() {
        if(nesting==null) return false;
        var phase=nesting.phase();
        if(phase==NestingGoal.Phase.NONE||phase==NestingGoal.Phase.SITE) return false;
        // The pebble errand is the bird's own business: BUILD with nothing in the bill is when it is out stealing.
        if(phase==NestingGoal.Phase.BUILD&&!carrying) return false;
        return phase!=NestingGoal.Phase.BROOD||carrying||sitting();
    }

    // ---------------------------------------------------------------- the Adelie's guard

    /** THE GUARD STAGE. For its first weeks an Adelie chick is never left: a parent sits over it on the nest, and the
     *  chick is under its belly with its head out. So an Adelie whose nest has a small chick of its own by it goes back
     *  onto the nest and SITS, and stands up again once the chick is big enough to be left -- which is when it goes to
     *  sea, comes back with food, and the chick comes running to beg. */
    private void adelieGuard() {
        if(nesting==null||tickCount%10!=0) return;
        boolean brooding=nesting.phase()==NestingGoal.Phase.BROOD;
        if(!brooding) return;
        var nest=nestAt;
        boolean guard=nest!=null&&reached(nest)&&!level().getEntitiesOfClass(Penguin.class,
                net.minecraft.world.phys.AABB.ofSize(Vec3.atBottomCenterOf(nest),4,3,4),
                c->c.isBaby()&&c.getType()==getType()&&getUUID().equals(c.parent)&&c.growth()<SMALL).isEmpty();
        if(guard!=sitting()) setSitting(guard);
    }

    // ---------------------------------------------------------------- the emperor's year

    /** THE EMPEROR'S WINTER. No nest and no ground of its own: the colony stands on the sea ice and the year is carried
     *  on the birds' feet.
     *  <ol>
     *  <li>PAIRING, in the winter only: an unpaired bird finds another within {@link #PAIR_REACH} and they are a pair.</li>
     *  <li>COURTING: the two keep together and call to each other ({@link PenguinGoals.Display} fires three times as often
     *      beside a mate) for {@link #COURT} ticks.</li>
     *  <li>THE EGG PASSES: one of the pair -- the one whose id is the smaller, which is as good a rule as any -- lays, and
     *      the egg goes onto the OTHER's feet, which carries it for {@link #CARRY} ticks, standing, fasting, huddling
     *      with the others, never going to the sea (a bird that is washed into the water loses it). The layer is free
     *      to go and feed.</li>
     *  <li>THE HATCH: a chick on the same feet, which shelters there ({@link PenguinGoals.Chick}) until it can stand on
     *      the ice, and is fed by whichever of the pair comes back from the sea with food.</li>
     *  </ol> */
    private void emperorYear() {
        if(egg()) {
            carried+=haste;
            if(carried>=CARRY) hatch();
            return;
        }
        if(tickCount%40!=0) return;
        var level=(ServerLevel)level();
        var partner=mate==null?null:level.getEntity(mate) instanceof Penguin p&&p.isAlive()&&!p.isBaby()?p:null;
        // A returning bird can still name a mate that has already paired again.
        if(mate!=null&&(partner==null||!getUUID().equals(partner.mate)||partner.distanceToSqr(this)>48*48)) {
            // Lost at sea, or gone: the pair is over unless there is a chick of theirs still growing.
            if(!childOf(level,mate)) {mate=null;courted=0;}
            return;
        }
        if(partner==null) {
            if(BirdSeason.season(level,blockPosition())!=BirdSeason.Season.WINTER||childOf(level,getUUID())) return;
            for(var other:level.getEntitiesOfClass(Penguin.class,getBoundingBox().inflate(PAIR_REACH),
                    p->p!=this&&p.getType()==getType()&&!p.isBaby()&&p.mate==null&&!p.egg()&&p.isAlive())) {
                mate=other.getUUID();other.mate=getUUID();courted=0;other.courted=0;
                break;
            }
            return;
        }
        if(partner.egg()||egg()||childOf(level,getUUID())||childOf(level,mate)) return;
        courted+=40*haste;
        if(distanceToSqr(partner)>9) goTo(partner.blockPosition());
        // Only the layer passes the egg, and only once the pair has courted: then it goes onto its mate's feet.
        if(courted>=COURT&&getUUID().compareTo(mate)<0&&partner.courted>=COURT) {
            partner.takeEgg();
            playSound(displaySound(),.8F,getVoicePitch());
        }
    }
    /** AN EMPEROR'S SMALL CHICK OFF ITS FEET -- washed off them, or left after it begged from the other parent -- is
     *  fetched: the parent walks to it, and the chick climbs back on. */
    private void fetchChick() {
        if(swimming()||!getNavigation().isDone()||tickCount-shelteredAt<40) return;
        for(var c:level().getEntitiesOfClass(Penguin.class,getBoundingBox().inflate(12),
                c->c.isBaby()&&c.getType()==getType()&&c.isAlive()&&getUUID().equals(c.parent)&&c.growth()<SMALL&&!c.swimming())) {
            if(c.distanceToSqr(this)<4) return;
            var path=getNavigation().createPath(c,1);
            if(path!=null&&path.canReach()) {getNavigation().moveTo(path,.9);squeezing(40);}
            return;
        }
    }
    /** Whether a chick of this bird is alive near it. */
    private boolean childOf(ServerLevel level,UUID who) {
        return !level.getEntitiesOfClass(Penguin.class,getBoundingBox().inflate(32),
                c->c.isBaby()&&c.getType()==getType()&&(who.equals(c.parent)||who.equals(c.parent2))).isEmpty();
    }
    /** The egg comes onto its feet. */
    void takeEgg() {entityData.set(EGG,true);carried=0;entityData.set(POUCH,true);getNavigation().stop();}
    private void dropEgg() {
        entityData.set(EGG,false);carried=0;
        playSound(SoundEvents.TURTLE_EGG_CRACK,.6F,1.2F);
    }
    /** HATCHING, on the feet: the chick is put down where the egg was, and knows both of the pair for its parents. */
    private void hatch() {
        // Incubation runs before the swim branch. Being washed off the ice still costs the egg on its last tick.
        if(swimming()&&!sitting()) {dropEgg();return;}
        entityData.set(EGG,false);carried=0;courted=0;
        var chick=makeChick();
        if(chick!=null) {
            // On the feet it hatched on -- not a step ahead of them, which at the edge of the ice is the sea.
            chick.snapTo(getX(),getY(),getZ(),getYRot(),0F);
            level().addFreshEntity(chick);
            shelteredAt=tickCount;
        }
        playSound(SoundEvents.TURTLE_EGG_HATCH,.6F,1.3F);
    }
    /** A chick of this bird's species, with this bird and its mate for parents. */
    Penguin makeChick() {
        var made=getType().create(level(),EntitySpawnReason.BREEDING);
        if(!(made instanceof Penguin chick)) return null;
        chick.setBaby(true);
        chick.parent=getUUID();chick.parent2=mate;
        LandStock.inherit(this,null,chick);
        return chick;
    }

    // ---------------------------------------------------------------- a chick and its parents

    /** Its parents, as a chick knows them, and whether an adult is one of them. */
    UUID parent() {return parent;}
    void adopt(Penguin by) {parent=by.getUUID();parent2=by.mate;}
    boolean parentOf(Penguin chick) {return getUUID().equals(chick.parent)||getUUID().equals(chick.parent2);}
    /** A parent told that its chick is on its feet or under it this tick, so it stays and keeps its pose. */
    void sheltering() {shelteredAt=tickCount;}
    /** Going to its own through the press of a colony -- a chick to its parent's feet or bill, a parent to fetch its
     *  chick -- it slips between the birds for the next few ticks rather than being shoved back off them. */
    void squeezing(int ticks) {squeezedUntil=Math.max(squeezedUntil,tickCount+ticks);}
    private int squeezedUntil=-100;
    /** A parent told that its chick is begging at it this tick: it stops where it is and turns to it. */
    void begged(Penguin chick) {beggedAt=tickCount;beggar=chick;}
    private int beggedAt=-100;private Penguin beggar;
    /** FED: a parent that came back from the sea full brings some of it up into the chick's bill, and the chick is
     *  that much nearer grown. */
    boolean feed(Penguin chick) {
        if(!carryingFood()||!chick.canAgeUp()) return false;
        chick.ageUp(FEED_GROWS*haste);
        chick.fedAt=chick.tickCount;
        gaveFood();
        playSound(SoundEvents.GENERIC_EAT.value(),.4F,1.5F);
        chick.playSound(chick.peepSound(),.4F,chick.peepPitch());
        return true;
    }
    /** When it was last fed, for a report to read. */
    int fedAt() {return fedAt;}
    /** BACK FROM THE SEA WITH FOOD, a parent goes and finds its chick -- in the creche, or wherever it has wandered --
     *  until it is near enough to be seen, and the chick runs the rest of the way to it to beg. */
    private void comeToChick() {
        if(!carryingFood()||tethered()||swimming()||sitting()||!getNavigation().isDone()||work==Work.NEST) return;
        Penguin mine=null;double best=32*32;
        for(var c:level().getEntitiesOfClass(Penguin.class,getBoundingBox().inflate(32),
                c->c.getType()==getType()&&c.isAlive()&&c.canAgeUp()&&parentOf(c))) {
            double d=c.distanceToSqr(this);
            if(d<best) {best=d;mine=c;}
        }
        // Near enough to be seen, it stops and lets the chick come; further off it walks to it, if it can get there.
        if(mine==null||best<=64) return;
        var path=getNavigation().createPath(mine,2);
        if(path!=null&&path.canReach()) {getNavigation().moveTo(path,1.0);squeezing(40);}
    }

    // ---------------------------------------------------------------- on the ice

    /** ON ITS FEET: walking wherever its path goes, and lying down onto its belly when the way ahead is long snow or
     *  ice and not uphill, or when the ground under it falls away. Standing, now and then it notices it is on a hill. */
    private void onFoot() {
        boolean moving=getNavigation().isInProgress();
        if(work!=Work.PEBBLE) setWork(moving?Work.WALK:Work.STAND);
        if(moving) {
            wearHere();
            if(!isBaby()&&!tethered()&&onGround()&&tickCount%10==0&&slideAhead()>=species().tobogganWorth) {startToboggan(false);return;}
        } else {
            setDeltaMovement(getDeltaMovement().multiply(.6,1,.6));
            if(++timer>=40) {
                timer=0;
                if(!isBaby()&&!tethered()&&work==Work.STAND&&onGround()&&downhill()!=null&&random.nextInt(species().funSlide)==0)
                    startToboggan(true);
            }
        }
    }
    private void startToboggan(boolean forFun) {
        funSlide=forFun;slide=0;setWork(Work.TOBOGGAN);
    }
    /** How far the path ahead runs over snow or ice without climbing: what makes lying down worth it. */
    private double slideAhead() {
        var path=getNavigation().getPath();
        if(path==null||path.isDone()) return 0;
        double run=0;int y=blockPosition().getY();
        Vec3 from=position();
        for(int i=path.getNextNodeIndex();i<path.getNodeCount()&&run<12;i++) {
            var node=path.getNodePos(i);
            if(node.getY()>y) break;
            if(!slippery(level().getBlockState(node.below()))&&!slippery(level().getBlockState(node))) break;
            var at=Vec3.atBottomCenterOf(node);
            run+=at.distanceTo(from);from=at;y=node.getY();
        }
        return run;
    }
    private static boolean slippery(BlockState state) {
        return state.is(BlockTags.ICE)||state.is(BlockTags.SNOW)||state.is(Blocks.SNOW_BLOCK)||state.is(Blocks.POWDER_SNOW)
                ||state.is(Blocks.SNOW);
    }
    /** ON ITS BELLY, ON THE PATH: it pushes along the navigation's own route toward the next node with its feet and
     *  its flippers, so it goes ROUND what the path goes round; it gets up where the path climbs or leaves the snow.
     *  A slide for its own sake goes down the slope under it until the slope runs out. Every step is a collided move. */
    private void tobogganing() {
        slide++;
        Vec3 toward=null;
        var path=getNavigation().getPath();
        if(!funSlide) {
            if(path==null||path.isDone()) {getUp();return;}
            var next=path.getNextNodePos();
            if(next.getY()>blockPosition().getY()||horizontalCollision&&slide>4) {getUp();return;}
            if(!slippery(level().getBlockState(blockPosition().below()))&&!slippery(level().getBlockState(blockPosition()))
                    &&slide>6) {getUp();return;}
            toward=Vec3.atBottomCenterOf(next);
        } else {
            var down=slide%10==1?downhill():null;
            if(slide%10==1&&down==null||slide>TOBOGGAN_MOST) {getUp();return;}
            if(down!=null) shore=down;
            toward=shore==null?null:Vec3.atBottomCenterOf(shore);
        }
        if(toward==null) {getUp();return;}
        setPhase(slide%60,60);
        var away=toward.subtract(position());
        double flat=Math.sqrt(away.x*away.x+away.z*away.z);
        var v=getDeltaMovement();
        double push=flat<.01?0:TOBOGGAN_PUSH;
        double vx=v.x*.90+(flat<.01?0:away.x/flat*push),vz=v.z*.90+(flat<.01?0:away.z/flat*push);
        double h=Math.sqrt(vx*vx+vz*vz);
        if(h>TOBOGGAN_MOST_SPEED) {vx*=TOBOGGAN_MOST_SPEED/h;vz*=TOBOGGAN_MOST_SPEED/h;}
        setDeltaMovement(vx,onGround()?-.02:v.y-.08,vz);
        move(MoverType.SELF,getDeltaMovement());
        if(h>.02) {
            float yaw=(float)(Mth.atan2(vz,vx)*Mth.RAD_TO_DEG)-90;
            setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        }
        // A belly on snow polishes it, and faster than feet do.
        if(slide%8==0) wearHere();
        if(slide%16==0) playSound(AtmosphereContent.voice("penguin","slide"),.5F,1.1F+random.nextFloat()*.2F);
    }
    private void getUp() {setWork(getNavigation().isInProgress()?Work.WALK:Work.STAND);funSlide=false;}
    /** Where the ground falls away from here, or null if it is flat. */
    private BlockPos downhill() {
        var here=blockPosition();
        BlockPos best=null;double drop=TOBOGGAN_SLOPE;
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var at=here.relative(side,2);
            // Not through a wall: the block between must be passable at its own height.
            if(!level().getBlockState(here.relative(side)).getCollisionShape(level(),here.relative(side)).isEmpty()) continue;
            int floor=groundUnder(at);
            if(floor==Integer.MIN_VALUE) continue;
            double fall=here.getY()-floor;
            if(fall>drop) {drop=fall;best=at.atY(floor);}
        }
        return best;
    }
    private int groundUnder(BlockPos at) {
        var cursor=at.mutable();
        for(int k=0;k<5;k++) {
            if(level().getBlockState(cursor).isSolid()) return cursor.getY()+1;
            cursor.move(0,-1,0);
        }
        return Integer.MIN_VALUE;
    }
    @Override public void travel(Vec3 input) {
        // Its own push on its belly, in the water and in the leap: the vanilla walk would add to it and double it.
        if(work==Work.TOBOGGAN||work==Work.HOP||swimming()&&!sitting()) return;
        super.travel(input);
    }
    /** THE PATH WEARS: snow under a penguin highway is packed down to ice, one block every two seconds of walking. */
    private void wearHere() {
        if(LandStock.stocked(this)) return; // AB-2b: a stocked penguin packs no path
        if(++wear<WEAR_EVERY) return;
        wear=0;
        if(!(level() instanceof ServerLevel server)) return;
        var under=blockPosition().below();
        var state=server.getBlockState(under);
        if(state.is(Blocks.SNOW_BLOCK)||state.is(Blocks.POWDER_SNOW)) {
            server.setBlockAndUpdate(under,Blocks.PACKED_ICE.defaultBlockState());
        } else if(server.getBlockState(blockPosition()).is(Blocks.SNOW)) {
            server.setBlockAndUpdate(blockPosition(),Blocks.AIR.defaultBlockState());
        }
    }

    // ---------------------------------------------------------------- in the water

    /** THE FASTEST THING IN THIS MOD'S WATER, and it swims FOR something: a fish it is after, the shore it is making
     *  for, or somewhere out in the water it fancies ({@link #chooseWaterGoal}). It steers straight at it, and a probe a
     *  body length ahead turns it off anything solid in the way. IT FLOATS: it swims under the surface -- an Adelie a
     *  little under it, an emperor a good way down, because an emperor feeds deep -- unless what it is after is below
     *  it, which is a DIVE. At the surface and travelling it PORPOISES; at the edge it HOPS OUT. */
    private void swim() {
        if(!isAlive()) {prey=null;swimTo=null;return;}
        stroke++;swum++;
        if(swimFrom==null||stroke%40==0) {
            if(swimFrom!=null&&swimFrom.distanceToSqr(position())<.36&&swimTo!=null) {swimTo=null;prey=null;shore=null;}
            swimFrom=position();
        }
        if(stroke%10==1||swimTo==null) chooseWaterGoal();
        // A catch can change owners, move or disappear between the periodic searches.
        if(prey!=null&&(isBaby()||hunger()<=SATED||fear()>=.5F
                ||!canPursue(prey)||distanceToSqr(prey)>FISH_LOOK*FISH_LOOK)) {
            prey=null;swimTo=null;
        }
        var fish=prey;
        if(fish!=null) swimTo=fish.position().add(0,fish.getBbHeight()/2,0);
        if(fish!=null&&fish.distanceToSqr(this)<2.2) {
            // SF2-40: a krill swarm is struck, not killed: 4 to 8 of its krill are taken and the rest scatter from the strike.
            if(hasLineOfSight(fish)&&org.realisticworldgen.fabric.fauna.FoodWeb.allows(this,fish)) {
                boolean ate;
                if(fish instanceof org.realisticworldgen.fabric.fauna.KrillSwarm krill) {
                    takeKrill(krill);
                    ate=true;
                } else ate=fish.hurtServer((ServerLevel)level(),damageSources().mobAttack(this),100);
                if(ate) {
                    fed=FED+random.nextInt(FED_SPREAD);
                    playSound(SoundEvents.GENERIC_EAT.value(),.5F,1.4F);
                }
            }
            prey=null;swimTo=null;
        }
        if(TRACE&&getId()%4==0&&stroke%40==0) RealisticWorldgen.LOGGER.info("[smoke] penguin {} swim t{} at {} {} {} surface {} to {} shore {} prey {} hunger {} fear {} fled {} swum {}",
                getId(),stroke,String.format(java.util.Locale.ROOT,"%.2f",getX()),String.format(java.util.Locale.ROOT,"%.2f",getY()),
                String.format(java.util.Locale.ROOT,"%.2f",getZ()),String.format(java.util.Locale.ROOT,"%.2f",surfaceOver()),swimTo,shore,prey!=null,
                hunger(),fear(),fledAt,swum);
        // Out: at the edge of the water, with somewhere to come out onto, it leaps.
        if(shore!=null&&swimTo!=null&&tryHop(swimTo)) return;
        double surface=surfaceOver();
        boolean lid=!level().getBlockState(BlockPos.containing(getX(),surface+.5,getZ())).getCollisionShape(level(),
                BlockPos.containing(getX(),surface+.5,getZ())).isEmpty();
        // THE DEPTH: under the surface by the species' own habit, unless a fish, a lid or the way home says otherwise.
        double cruise=surface-getBbHeight()*.6-(shore==null?species().deep:0);
        Vec3 aim;
        if(swimTo==null) aim=getLookAngle().multiply(1,0,1);
        else {
            double wantY=fish!=null?swimTo.y-getBbHeight()/2:lid?Math.min(swimTo.y,cruise-1):cruise;
            aim=new Vec3(swimTo.x-getX(),wantY-getY(),swimTo.z-getZ());
        }
        if(aim.lengthSqr()<1e-4) aim=getLookAngle();
        aim=steer(aim.normalize());
        boolean atSurface=surface-getY()<getBbHeight()*.9;
        boolean travelling=swimTo!=null&&fish==null&&position().distanceTo(swimTo)>6;
        boolean leaping=atSurface&&travelling&&!lid&&stroke%PORPOISE_EVERY<PORPOISE_TICKS;
        var v=getDeltaMovement();
        double speed=species().swimSpeed;
        // A penguin floats: under its cruising depth and after nothing below it, it rises.
        double buoy=fish==null&&getY()<cruise-.3?.010:0;
        setDeltaMovement(v.x*.84+aim.x*speed*.22,
                v.y*.84+aim.y*speed*.14+buoy+(leaping?PORPOISE_UP*.055:0),
                v.z*.84+aim.z*speed*.22);
        move(MoverType.SELF,getDeltaMovement());
        var moving=getDeltaMovement();
        double flat=Math.sqrt(moving.x*moving.x+moving.z*moving.z);
        if(flat>.01) {
            float yaw=(float)(Mth.atan2(moving.z,moving.x)*Mth.RAD_TO_DEG)-90;
            setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        }
        setXRot((float)Math.clamp(-moving.y*70,-60,60));
        if(!isInWater()&&leaping) setWork(Work.PORPOISE);
        else setWork(moving.y<-.08||aim.y<-.4||surface-getY()>2.5?Work.DIVE:Work.SWIM);
    }
    private Vec3 swimTo,swimFrom;
    /** A trace of a few birds' swims, for the colony smoke: -PsmokeTrace=penguin. */
    static final boolean TRACE=System.getProperty("realistic_worldgen.smoke.trace","").contains("penguin");
    /** What it is swimming for: a fish while it is hungry; the SHORE once it is fed, once it has been in long enough,
     *  once whatever it fled into the water from has gone, or at once if it is a chick, whose down is not a swimmer's;
     *  and otherwise a little way off through the water. */
    private void chooseWaterGoal() {
        getNavigation().stop();
        if(!isBaby()&&hunger()>SATED&&fear()<.5F&&(prey==null||!prey.isAlive()||stroke%40==1)) {
            if(prey!=null) swimTo=null;
            prey=nearestFish();
            if(prey!=null) {shore=null;return;}
        }
        boolean fled=fledAt>0&&swum>FLED_STAY&&fear()<.2F;
        if(isBaby()||hunger()<SATED||swum>species().longestSwim||fled) {
            // HOME: the shore near where it went in (or its nest), and until that is in sight, the way back to it.
            if(shore==null||stroke%120==1) shore=findShore();
            if(shore!=null) {swimTo=Vec3.atBottomCenterOf(shore);prey=null;return;}
            var home=nestAt!=null?nestAt:lastLand;
            if(home!=null) {swimTo=Vec3.atBottomCenterOf(home);prey=null;return;}
        }
        shore=null;
        // Roaming, it keeps within reach of the shore it came from: out past that, it turns back toward it.
        boolean far=lastLand!=null&&lastLand.distToCenterSqr(position())>ROAM*ROAM;
        if(swimTo==null||swimTo.distanceToSqr(position())<4||far||random.nextInt(12)==0) {
            var out=far?null:findWater(14);
            swimTo=out!=null?Vec3.atCenterOf(out):lastLand!=null?Vec3.atBottomCenterOf(lastLand):null;
        }
    }
    /** How far from the shore it went in from it roams, and where that was. */
    public static final int ROAM=24;
    private BlockPos lastLand;
    /** How long a bird that went into the water to get away stays in it before it heads back. */
    public static final int FLED_STAY=300;
    private int fledAt;
    /** THE PROBE: a body length ahead in the direction it means to go, at the middle of its body; if that is solid it
     *  tries half a right angle either way and then up, and takes the first that is open. */
    private Vec3 steer(Vec3 aim) {
        if(open(aim)) return aim;
        for(float turn:new float[]{.8F,-.8F,1.6F,-1.6F}) {
            var turned=aim.yRot(turn);
            if(open(turned)) return turned;
        }
        return new Vec3(aim.x*.3,.8,aim.z*.3).normalize();
    }
    private boolean open(Vec3 dir) {
        var probe=getBoundingBox().move(dir.x*.9,dir.y*.9,dir.z*.9);
        return level().noCollision(this,probe);
    }
    /** The water's top over where it is. */
    private double surfaceOver() {
        var cursor=BlockPos.containing(getX(),getY(),getZ()).mutable();
        for(int k=0;k<24&&level().getFluidState(cursor.above()).is(FluidTags.WATER);k++) cursor.move(0,1,0);
        return cursor.getY()+level().getFluidState(cursor).getHeight(level(),cursor);
    }
    /** THE HOP OUT, onto the ice or the shore, from the water: only at the surface, only where the lip in the direction
     *  it is going is solid ground with room over it for a penguin, and no higher than {@link #HOP_MOST} over the
     *  water. Then it LEAPS: thrown up and along, stood on end, and it lands on its feet with collision the whole way. */
    private boolean tryHop(Vec3 goal) {
        double surface=surfaceOver();
        if(surface-getY()>getBbHeight()) return false;
        var dir=goal.subtract(position()).multiply(1,0,1);
        if(dir.lengthSqr()<1e-4) return false;
        dir=dir.normalize();
        var ahead=BlockPos.containing(getX()+dir.x*(getBbWidth()*.5+.7),surface-.5,getZ()+dir.z*(getBbWidth()*.5+.7));
        for(int dy=0;dy<=2;dy++) {
            var ground=ahead.above(dy);
            var state=level().getBlockState(ground);
            if(state.getCollisionShape(level(),ground).isEmpty()||!level().getFluidState(ground).isEmpty()) continue;
            double top=ground.getY()+state.getCollisionShape(level(),ground).max(net.minecraft.core.Direction.Axis.Y);
            if(top-surface>HOP_MOST) return false;
            // A lip it can simply step up onto from where its feet are is not a hop: it swims on until it stands.
            if(top-getY()<=maxUpStep()-.05) return false;
            // Where it has fallen back twice, it does not try a third time: another way out.
            if(ground.equals(failedLip)&&failedAt>=2) {shore=null;swimTo=null;return false;}
            hopLip=ground;
            // Room to land: a penguin's own box, stood on that top.
            var landing=getBoundingBox().move(ground.getX()+.5-getX(),top+.01-getY(),ground.getZ()+.5-getZ());
            if(!level().noCollision(this,landing)) return false;
            double lift=HOP_UP+.18*Math.max(0,top-surface);
            setDeltaMovement(dir.x*HOP_ALONG,lift,dir.z*HOP_ALONG);
            hopDir=dir;hopTop=top;
            float yaw=(float)(Mth.atan2(dir.z,dir.x)*Mth.RAD_TO_DEG)-90;
            setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;setXRot(0);
            hop=0;setWork(Work.HOP);
            playSound(SoundEvents.GENERIC_SPLASH,.35F,1.5F);
            return true;
        }
        return false;
    }
    /** In the air on a hop: its own ballistic arc, collided; on its feet when it lands, back to swimming if it fell
     *  short. */
    private void hopping() {
        hop++;
        setPhase(hop,HOP_TICKS);
        var v=getDeltaMovement();
        // The throw carries it ON: against the lip's face it rises with no way on, and the moment it clears the top
        // the way it was thrown takes it over, as a bird's leap does. Without this it met the face, stopped, and fell back.
        double along=hopDir==null?0:(getY()<hopTop+.05||horizontalCollision?HOP_ALONG:Math.sqrt(v.x*v.x+v.z*v.z)*.98);
        setDeltaMovement(hopDir==null?v.x*.98:hopDir.x*along,v.y-.08,hopDir==null?v.z*.98:hopDir.z*along);
        move(MoverType.SELF,getDeltaMovement());
        if(onGround()&&hop>2) {setDeltaMovement(Vec3.ZERO);shore=null;getNavigation().stop();setWork(Work.STAND);return;}
        if(hop>HOP_TICKS*2||swimming()&&hop>6) {
            if(hopLip!=null) {if(hopLip.equals(failedLip)) failedAt++; else {failedLip=hopLip;failedAt=1;}}
            setWork(Work.SWIM);
        }
    }
    public LivingEntity nearestFish() {
        LivingEntity best=null;double closest=FISH_LOOK*FISH_LOOK;
        for(var fish:level().getEntitiesOfClass(AbstractFish.class,getBoundingBox().inflate(FISH_LOOK),
                f->canPursue(f)&&org.realisticworldgen.fabric.fauna.FoodWeb.allows(this,f))) {
            double d=fish.distanceToSqr(this);
            if(d<closest&&hasLineOfSight(fish)) {closest=d;best=fish;}
        }
        if(best==null) best=nearestKrill();
        return best;
    }
    private boolean canPursue(LivingEntity fish) {
        return fish.level()==level()&&fish.isAlive()&&fish.isInWater()&&!fish.isPassenger()
                &&org.realisticworldgen.fabric.mob.WildPrey.ok(fish)&&!org.realisticworldgen.fabric.fauna.FoodWeb.kept(fish)
                &&(!(fish instanceof org.realisticworldgen.fabric.fauna.KrillSwarm krill)||krill.takeableBy(this));
    }
    /** SF2-40: with no fish in reach, a swarm of krill (the food web's row and the krill's own eats tag both say yes), nearest first. */
    /** SF2-40: a strike on a krill swarm: 4 to 8 of its krill are taken ({@code KrillSwarm.taken} reads this hunter) and the rest scatter. */
    public void takeKrill(org.realisticworldgen.fabric.fauna.KrillSwarm krill) {
        krill.taken(this);
        org.realisticworldgen.fabric.fauna.FoodWeb.ate(this,krill);
    }
    private LivingEntity nearestKrill() {
        LivingEntity best=null;double closest=FISH_LOOK*FISH_LOOK;
        for(var krill:level().getEntitiesOfClass(org.realisticworldgen.fabric.fauna.KrillSwarm.class,getBoundingBox().inflate(FISH_LOOK),
                k->canPursue(k)&&org.realisticworldgen.fabric.fauna.FoodWeb.allows(this,k))) {
            double d=krill.distanceToSqr(this);
            if(d<closest&&hasLineOfSight(krill)) {closest=d;best=krill;}
        }
        return best;
    }
    /** Water within reach: the sea from the colony, found along a few lines rather than over an area. On the sea ice
     *  that is the edge of the ice or a lead through it. */
    BlockPos findSea() {
        var cursor=new BlockPos.MutableBlockPos();
        for(int k=0;k<14;k++) {
            int x=Mth.floor(getX())+random.nextInt(SEA_LOOK*2+1)-SEA_LOOK;
            int z=Mth.floor(getZ())+random.nextInt(SEA_LOOK*2+1)-SEA_LOOK;
            var chunk=level().getChunkSource().getChunkNow(x>>4,z>>4);
            var target=seaInColumn(level(),chunk,cursor.set(x,Mth.floor(getY())+4,z));
            if(target!=null)return target;
        }
        return null;
    }
    /** A whole colony can bolt together. Never wait for distant terrain to find a lead in the ice. */
    static BlockPos seaInColumn(BlockGetter level,BlockGetter chunk,BlockPos.MutableBlockPos cursor) {
        if(chunk==null)return null;
        for(int k=0;k<20;k++) {
            var state=chunk.getBlockState(cursor);
            if(state.getFluidState().is(FluidTags.WATER))return cursor.immutable();
            // Ice is a floor to a walking penguin. Water underneath is out of reach.
            if(!state.getCollisionShape(level,cursor).isEmpty())break;
            cursor.move(0,-1,0);
        }
        return null;
    }
    private BlockPos findWater(int reach) {
        var cursor=new BlockPos.MutableBlockPos();
        int deep=species().deep;
        for(int k=0;k<8;k++) {
            cursor.set(Mth.floor(getX())+random.nextInt(reach*2+1)-reach,Mth.floor(getY())+random.nextInt(5)-3-random.nextInt(deep+1),
                    Mth.floor(getZ())+random.nextInt(reach*2+1)-reach);
            var chunk=level().getChunkSource().getChunkNow(cursor.getX()>>4,cursor.getZ()>>4);
            if(chunk!=null&&chunk.getFluidState(cursor).is(FluidTags.WATER)&&chunk.getFluidState(cursor.above()).is(FluidTags.WATER))
                return cursor.immutable();
        }
        return null;
    }
    /** Dry standing ground at the water's edge: where it will come out, and a nest near it is better. */
    private BlockPos findShore() {
        var cursor=new BlockPos.MutableBlockPos();
        var toward=nestAt;
        BlockPos best=null;double bestScore=Double.MAX_VALUE;
        for(int k=0;k<16;k++) {
            int x=Mth.floor(getX())+random.nextInt(33)-16;
            int z=Mth.floor(getZ())+random.nextInt(33)-16;
            var chunk=level().getChunkSource().getChunkNow(x>>4,z>>4);
            if(chunk==null)continue;
            for(int y=Mth.floor(getY())+4;y>getY()-3;y--) {
                cursor.set(x,y,z);
                var feet=chunk.getBlockState(cursor);
                if(!feet.getFluidState().isEmpty()||!feet.getCollisionShape(level(),cursor).isEmpty()) continue;
                var floor=chunk.getBlockState(cursor.below());
                if(!floor.isSolid()||!floor.getFluidState().isEmpty()) continue;
                var head=cursor.above();
                if(!chunk.getBlockState(head).getCollisionShape(level(),head).isEmpty()) continue;
                double score=cursor.distSqr(blockPosition())+(toward==null?0:cursor.distSqr(toward)*.5);
                if(score<bestScore) {bestScore=score;best=cursor.immutable();}
                break;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- THE PEBBLE (the Adelie)

    /** R362, R336. Told by the shared goal to go and get a piece of nest material: from the beach, and one time in
     *  {@link #ROB_ONE_IN} from the NEST NEXT DOOR -- in full view. A colony that robbed first every time never finished
     *  a nest: a scrape is two pebbles and a theft takes one, so the colony's pebbles only went round and round and no
     *  egg was ever laid (the colony smoke, the first time it was run on both species). */
    @Override public void fetchMaterial() {
        if(carrying) return;
        if(work!=Work.PEBBLE) {errand=null;setWork(Work.PEBBLE);}
    }
    @Override public boolean carryingMaterial() {return carrying;}
    /** THE ERRAND: it robs first and forages second, and it does both on foot in full view. */
    private void onErrand() {
        if(carrying) {setWork(Work.STAND);return;}
        if(++timer>400) {setWork(Work.STAND);return;}
        if(errand==null) {
            errand=random.nextInt(ROB_ONE_IN)==0?findRobbery():null;
            if(errand==null) errand=findPebble();
            if(errand==null) errand=findRobbery();
            if(errand==null) {setWork(Work.STAND);return;}
            // A pebble it cannot walk to is not a pebble: if no path reaches it, it looks for another.
            var path=getNavigation().createPath(errand,1);
            if(path==null||!path.canReach()) {errand=null;timer+=60;return;}
            getNavigation().moveTo(path,1.1);
            Spots.Claims.of(level()).claim(errand,ERRAND,getUUID(),2,level().getGameTime());
            errandBest=Double.MAX_VALUE;errandSince=timer;
            errandWalk=null;
            return;
        }
        double away=blockPosition().distSqr(errand);
        if(away>4) {
            // Getting nowhere near it for three seconds, it gives this one up.
            if(away<errandBest-.5) {errandBest=away;errandSince=timer;}
            else if(timer-errandSince>60) {errand=null;getNavigation().stop();return;}
            // BN-12: at a JITTERED point of the claimed cell, never its centre.
            if(errandWalk==null||!errand.equals(errandWalkFor)) {
                errandWalk=Spots.approach(this,Spots.jitter(new Spots.LevelEnv(level()),errand,random,.4),1.1);errandWalkFor=errand;
            }
            if(errandWalk.tick()==Spots.State.GAVE_UP) errandWalk=null;
            return;
        }
        // ARRIVED. A nest is ROBBED -- and the theft costs the owner a stage: a zero-sum economy of pebbles.
        if(level() instanceof ServerLevel server) {
            var state=server.getBlockState(errand);
            if(state.is(BirdContent.BIRD_NEST)&&!errand.equals(nestAt)) {
                if(!LandStock.stocked(this)&&BirdNestBlock.unbuild(server,errand,state)) { // AB-2b: a stocked penguin never robs a real nest
                    setCarrying(true);
                    playSound(displaySound(),.7F,1.3F);
                }
            } else if(loosePebble(server,errand)) {
                setCarrying(true);
            }
        }
        errand=null;
        if(!carrying) timer=Math.max(timer,300);
    }
    private BlockPos findRobbery() {
        if(LandStock.stocked(this)) return null; // AB-2b: a stocked penguin does not set out to rob a real nest
        for(var at:Nests.near(level(),blockPosition(),ROB_LOOK,BirdNestBlock.Kind.SCRAPE,8)) {
            if(at.equals(nestAt)) continue;
            var state=level().getBlockState(at);
            if(state.getValue(BirdNestBlock.BUILT)>0) return at;
        }
        return null;
    }
    private BlockPos findPebble() {
        for(int k=0;k<16;k++) {
            int x=Mth.floor(getX())+random.nextInt(PEBBLE_LOOK*2+1)-PEBBLE_LOOK;
            int z=Mth.floor(getZ())+random.nextInt(PEBBLE_LOOK*2+1)-PEBBLE_LOOK;
            var found=pebbleInColumn(pos->level().getBlockState(pos),x,Mth.floor(getY())+3,getY()-4,z);
            if(found!=null) return found;
        }
        return null;
    }
    /** The scan of one column, top down: the cell to take a pebble from, or null. A placed cell of loose pebbles is itself the
     *  pebble (DECO-BLOCKS 2.3; one in water is out of reach), so the air above it is NOT a spot: only bare ground (gravel,
     *  cobble, stone) makes the air cell above it one, and the pebble cell, reached next, is the one that is returned. */
    static BlockPos pebbleInColumn(java.util.function.Function<BlockPos,BlockState> lookup,int x,int topY,double bottomY,int z) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int y=topY;y>bottomY;y--) {
            cursor.set(x,y,z);
            var here=lookup.apply(cursor);
            if(here.is(DecoContent.Deco.LOOSE_PEBBLES)&&!here.getValue(LoosePebblesBlock.WATERLOGGED)) return cursor.immutable();
            if(!here.isAir()) continue;
            var below=lookup.apply(cursor.below());
            if(isPebbleGround(below)&&!below.is(DecoContent.Deco.LOOSE_PEBBLES)) return cursor.immutable();
        }
        return null;
    }
    static boolean isPebbleGround(BlockState state) {
        return state.is(Blocks.GRAVEL)||state.is(Blocks.COBBLESTONE)||state.is(Blocks.STONE)
                ||state.is(BlockTags.BASE_STONE_OVERWORLD)||state.is(DecoContent.Deco.LOOSE_PEBBLES);
    }
    /** DECO-BLOCKS 2.3. What a cell of loose pebbles becomes when one is taken: one fewer, and at the last one nothing (the
     *  water, if it was waterlogged). A state that is not loose pebbles is returned as it is. */
    static BlockState takePebble(BlockState state) {
        if(!state.is(DecoContent.Deco.LOOSE_PEBBLES)) return state;
        int count=state.getValue(LoosePebblesBlock.PEBBLES);
        if(count>1) return state.setValue(LoosePebblesBlock.PEBBLES,count-1);
        return state.getValue(LoosePebblesBlock.WATERLOGGED)?Blocks.WATER.defaultBlockState():Blocks.AIR.defaultBlockState();
    }
    /** The pickup: the bird always gets its pebble (gravel and stone are never used up), and a cell of loose pebbles also loses
     *  one, in one {@code setBlock}, only where mobs may grief the world ({@code mob_griefing}). */
    private boolean loosePebble(ServerLevel server,BlockPos at) {
        var here=server.getBlockState(at);
        if(here.is(DecoContent.Deco.LOOSE_PEBBLES)) {
            if(!LandStock.stocked(this)&&BeaverForestry.griefing(server)) server.setBlock(at,takePebble(here),3); // AB-2b
            return true;
        }
        return isPebbleGround(server.getBlockState(at.below()));
    }

    // ---------------------------------------------------------------- the client's easing

    @Override public void handleEntityEvent(byte event) {
        if(event==EntityEvent.SHAKE_WETNESS) shookAt=tickCount;
        else if(event==EntityEvent.CANCEL_SHAKE_WETNESS) shookAt=-PenguinDrying.LENGTH;
        else super.handleEntityEvent(event);
    }

    public float dryingPhase(float partial) {
        int age=tickCount-shookAt;
        if(age<0||age>=PenguinDrying.LENGTH||working()!=Work.STAND||isBaby()||isInWater()
                ||hurtTime>0||pebble()||sitting()||egg()||pouching()) return 0;
        return (age+partial)/PenguinDrying.LENGTH;
    }

    private void ease() {
        uprightO=upright;bellyO=belly;beatO=beat;broodO=brood;wetO=wet;billO=bill;arcO=arc;diveO=dive;
        huddleO=huddle;callO=call;hoppingO=hopping;pouchO=pouched;eggO=egged;begO=begging;shelterO=sheltering;
        var state=working();
        boolean water=state==Work.SWIM||state==Work.PORPOISE||state==Work.DIVE;
        belly=approach(belly,state==Work.TOBOGGAN?1:0,.12F);
        upright=approach(upright,water?0:1-belly,.10F);
        wet=approach(wet,water?1:0,.09F);
        dive=approach(dive,state==Work.DIVE?1:0,.06F);
        brood=approach(brood,sitting()?1:0,.05F);
        bill=approach(bill,pebble()?1:0,.14F);
        huddle=approach(huddle,state==Work.HUDDLE?1:0,.05F);
        call=approach(call,state==Work.CALL?1:0,.12F);
        pouched=approach(pouched,pouching()?1:0,.05F);
        egged=approach(egged,egg()?1:0,.10F);
        begging=approach(begging,state==Work.BEG?1:0,.15F);
        sheltering=approach(sheltering,state==Work.SHELTER?1:0,.08F);
        // THE HOP is the server's own clock, read straight: it lasts under a second and has to land on the tick.
        hopping=state==Work.HOP?Math.max(.01F,phase()):0;
        // HOW FAR OUT OF THE WATER IT IS ON A PORPOISE, the arc as a number.
        arc=approach(arc,state==Work.PORPOISE?1:0,.16F);
        // The flippers beat in the water, fast -- a penguin's stroke is a wingbeat -- and on a toboggan at half the rate.
        if(wet>.02F) beat=(beat+.115F+.04F*dive)%1; else if(belly>.02F) beat=(beat+.052F)%1;
    }
    private static float approach(float value,float target,float rate) {
        return Math.clamp(value+Math.clamp(target-value,-rate,rate),Math.min(value,target),Math.max(value,target));
    }

    // ---------------------------------------------------------------- R336: the nest (the Adelie)

    /** The Adelie's nest, run faster for the colony smoke's watch; the emperor answers the contract with no nest. */
    @Override public BirdBehaviour.Kind kind() {
        if(emperor()) return NO_NEST;
        if(haste<=1) return NESTING;
        var k=NESTING;
        return new BirdBehaviour.Kind(k.nest(),k.colony(),k.clutchLeast(),k.clutchMost(),Math.max(2,k.buildBeat()/haste),
                k.incubation()/haste,k.brood()/haste,k.feeds(),k.defend(),k.species(),k.fetches(),k.bores(),k.site());
    }
    @Override public BlockPos nest() {return nestAt;}
    @Override public void setNest(BlockPos pos) {nestAt=pos;}
    @Override public boolean sitting() {return entityData.get(SITTING);}
    @Override public void setSitting(boolean down) {entityData.set(SITTING,down);}
    @Override public boolean carryingFood() {return !isBaby()&&fed>FED/2;}
    @Override public void gaveFood() {fed=FED/4;}
    @Override public BirdFlight flight() {return wings;}
    @Override public AgeableMob chick() {return makeChick();}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob partner) {return makeChick();}
    /** IT WALKS, on the path; on snow the path may well be slid. */
    @Override public void goTo(BlockPos pos) {
        if(pos==null) return;
        // BN-12: toward a jittered point of the cell (a scrape holds one bird, but its neighbours stand beside it, not on it).
        if(goWalk==null||!pos.equals(goWalkFor)) {
            goWalk=Spots.approach(this,Spots.jitter(new Spots.LevelEnv(level()),pos,random,.4),1.0);goWalkFor=pos;
        }
        if(goWalk.tick()==Spots.State.GAVE_UP) goWalk=null;
    }
    // ---- BN-12: sex at spawn, and a nestling pinned on the scrape top (Brood.Chick)
    @Override public boolean male() {return male;}
    @Override public void setMale(boolean male) {this.male=male;}
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        if(!isBaby()) male=org.realisticworldgen.fabric.bird.Courtship.sexAtSpawn(level,this,reason);
        return out;
    }
    @Override public Vec3 pinPoint() {return pin==null?null:pin.point();}
    @Override public void setPin(org.realisticworldgen.fabric.bird.Brood.Pin next) {
        pin=next;
        if(next!=null) setWork(Work.NEST);
        else if(isBaby()&&working()==Work.NEST) setWork(Work.STAND);
    }
    @Override public void beg(boolean begging) {}
    @Override public int crouch() {return crouchTicks;}
    @Override public void setCrouch(int ticks) {crouchTicks=ticks;}
    /** A pinned chick: held on its scrape (server: the pin; client: the NEST work a chick never otherwise has). */
    private boolean pinnedNow() {return isBaby()&&(pin!=null||level().isClientSide()&&working()==Work.NEST);}
    @Override public boolean reached(BlockPos pos) {return pos!=null&&pos.distToCenterSqr(getX(),getY(),getZ())<6;}
    @Override public void usedMaterial() {setCarrying(false);}
    public NestingGoal nestingPhase() {return nesting;}

    @Override protected double getDefaultGravity() {return sitting()||pinnedNow()?0:.08;}
    /** A penguin is never hurt by a fall (it never was), and a chick is Brood.fallSafe besides. */
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {
        return org.realisticworldgen.fabric.bird.BirdLife.hurtsOnFall(this,true)&&super.causeFallDamage(distance,multiplier,source);
    }
    @Override public boolean isInWall() {return !pinnedNow()&&super.isInWall();}
    @Override public boolean canBreatheUnderwater() {return true;}
    /** Not shoved about on a nest, in a huddle, over an egg, or with a chick on its feet or under it -- and a chick in
     *  its shelter is not shoved off it. */
    @Override public boolean isPushable() {
        return work!=Work.NEST&&work!=Work.HUDDLE&&work!=Work.SHELTER&&!tethered()&&!(sitting()&&tickCount-shelteredAt<20)
                &&tickCount>squeezedUntil;
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) {
            // Interrupt the display with the species' short warning.
            playSound(alarmSound(),1F,(.96F+random.nextFloat()*.16F)*pitchOf());
            frighten(160);
            PenguinGoals.alarm(this,120);
        }
        return hurt;
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Fed",fed);
        output.putBoolean("Pebble",carrying);
        output.putBoolean("Egg",egg());
        output.putInt("Carried",carried);
        output.putBoolean("Male",male);
        output.putInt("Courted",courted);
        if(nestAt!=null) {
            output.putInt("NestX",nestAt.getX());output.putInt("NestY",nestAt.getY());output.putInt("NestZ",nestAt.getZ());
        }
        if(mate!=null) output.store("Mate",UUIDUtil.CODEC,mate);
        if(parent!=null) output.store("Parent",UUIDUtil.CODEC,parent);
        if(parent2!=null) output.store("Parent2",UUIDUtil.CODEC,parent2);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        fed=input.getIntOr("Fed",FED);
        setCarrying(input.getBooleanOr("Pebble",false));
        entityData.set(EGG,input.getBooleanOr("Egg",false));
        carried=input.getIntOr("Carried",0);
        male=input.getBooleanOr("Male",male);
        courted=input.getIntOr("Courted",0);
        nestAt=input.getIntOr("NestY",Integer.MIN_VALUE)==Integer.MIN_VALUE?null
                :new BlockPos(input.getIntOr("NestX",0),input.getIntOr("NestY",0),input.getIntOr("NestZ",0));
        mate=input.read("Mate",UUIDUtil.CODEC).orElse(null);
        parent=input.read("Parent",UUIDUtil.CODEC).orElse(null);
        parent2=input.read("Parent2",UUIDUtil.CODEC).orElse(null);
        errand=null;
        drying.cancel();
        shookAt=-PenguinDrying.LENGTH;
        setWork(Work.STAND);
    }
    /** An emperor is a bigger bird with a deeper voice, and a chick is a thin piping version of its parent. */
    // Keep the original Adélie event IDs so existing resource packs still work.
    SoundEvent displaySound() {
        return emperor()?AtmosphereContent.voice("emperor_penguin","trumpet"):AtmosphereContent.voice("penguin","bray");
    }
    SoundEvent alarmSound() {
        return emperor()?AtmosphereContent.voice("emperor_penguin","alarm"):AtmosphereContent.voice("penguin","alarm");
    }
    SoundEvent peepSound() {
        return emperor()?AtmosphereContent.voice("emperor_penguin","chick.peep"):AtmosphereContent.voice("penguin","chick.peep");
    }
    float peepPitch() {return .94F+random.nextFloat()*.12F;}

    private float pitchOf() {return (emperor()?.72F:1F)*(isBaby()?1.5F:1F);}
    @Override protected SoundEvent getAmbientSound() {
        if(work==Work.HUDDLE||work==Work.SHELTER) return null;
        return isBaby()?peepSound():displaySound();
    }
    @Override public int getAmbientSoundInterval() {return 240;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {
        return emperor()?AtmosphereContent.voice("emperor_penguin","hurt"):AtmosphereContent.voice("penguin","hurt");
    }
    /** R398. Flat-footed on rock and ice: a whole foot down at once, which is a slap and not a tap. */
    @Override protected void playStepSound(BlockPos pos,BlockState state) {
        playSound(AtmosphereContent.voice("penguin","step"),.20F,(.92F+random.nextFloat()*.2F)*pitchOf());
    }
    @Override protected SoundEvent getDeathSound() {
        return emperor()?AtmosphereContent.voice("emperor_penguin","death"):AtmosphereContent.voice("penguin","death");
    }
    @Override protected float getSoundVolume() {return .5F;}
    /** A colony is a wall of noise because no two of them are in tune -- and an emperor's is a note lower. */
    @Override public float getVoicePitch() {
        var s=species();
        return isBaby()?peepPitch():s.voiceLow+random.nextFloat()*s.voiceSpread;
    }
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.EVENTS;}
}
