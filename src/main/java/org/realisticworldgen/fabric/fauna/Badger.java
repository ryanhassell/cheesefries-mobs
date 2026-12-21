package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.CosmeticDig;
import org.realisticworldgen.fabric.mob.DigBurrowGoal;
import org.realisticworldgen.fabric.mob.GroomGoal;
import org.realisticworldgen.fabric.mob.GroundForage;
import org.realisticworldgen.fabric.mob.HoldGroundGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.PlayFightGoal;
import org.realisticworldgen.fabric.mob.SettGoal;
import org.realisticworldgen.fabric.mob.Sett;
import org.realisticworldgen.fabric.mob.SniffAirGoal;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.StrikeGoal;
import org.realisticworldgen.fabric.mob.Tell;
import org.realisticworldgen.fabric.mob.WildPrey;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.season.SeasonCalendar;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** MORE FAUNA MF-B3 (design/more-fauna/badger.md 4 to 9; RUN1 card MF-B3). THE EUROPEAN BADGER of woodland banks. By day: a sett, two
 *  or three holes DRAWN on a bank (a {@link BurrowMouth} decal; nothing is dug) and nobody there. At dusk a striped face rises out of
 *  a hole, sniffs, scratches, digs at the mouth, and trots off nose down; on a wet night it eats the earthworms and garden snails
 *  the rain brought up, on a dry night it digs little snuffle holes for show; at dawn it trots back to its own hole and sinks into it.
 *
 *  <p>Built from MF-G0's pieces: {@link Sett} (the site rule and the mouths), {@link SettGoal} (in at dawn, out at dusk, the alarm
 *  dash, the sink), {@link CosmeticDig} (the dig for show), {@link Tell} (the wind-up of a bite) and {@link WildPrey}. Its own is
 *  {@link SnuffleGoal} (worms and snails, the dry dig, the dig at the mouth) and {@link BiteGoal}.
 *
 *  <p><b>Danger (RUN1 rule D).</b> It never attacks first. Cornered (no mouth within {@link #FLEE_MOUTH} blocks, or the threat between
 *  it and the mouth) it shows a DISPLAY (back arched, hackles up, a growl) for at least {@link #DISPLAY_MIN} ticks before a bite, and
 *  then only at what hurt it: never on Peaceful, never a creative or spectator player, never a player in a boat or riding, never a
 *  player its group knows, never a tamed, named, leashed or owned animal or a villager ({@link WildPrey#ok}). At most
 *  {@link #BITES} bites, {@link #BITE_GAP} ticks apart, and it breaks off when the player is {@link #BREAK_OFF} blocks away.
 *
 *  <p>Goals (10 of its own, the cap; {@code Minds.wire}'s floor is not counted, RUN1 rule G): FloatGoal, SettGoal, HoldGroundGoal,
 *  BiteGoal, PlayFightGoal (cubs), SnuffleGoal, GroomGoal, SniffAirGoal, a night stroll, LookAtPlayerGoal. NO target selector: a badger
 *  that was hit keeps its {@code getLastHurtByMob()} and runs for its sett ({@link SettGoal} refuses a mob with a target), and only a
 *  cornered one turns on it. Eats earthworms and garden snails, never the hedgehog (no row lists it).
 *
 *  <p>THE RENDER CONTRACT: {@link #doing()}, {@link #phase()}, {@link #burrowed()} and {@link #trend()}, {@link #displaying()},
 *  {@link #biting()}, {@link #mouthFace()} and {@link #individual()}; {@code BadgerRenderState.stateOf} maps them to the 14 states. */
public final class Badger extends Animal implements Mind.Holder,MobBehaviour.Busy,MobBehaviour.Burrower,MobBehaviour.Displays,
        SettGoal.Home {
    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(Badger.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> PHASE=SynchedEntityData.defineId(Badger.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> BURROW=SynchedEntityData.defineId(Badger.class,EntityDataSerializers.BYTE);
    /** Bits: {@link #F_DISPLAY}, {@link #F_BITE}, and the burrow trend in {@link #F_SINK} (sinking) and {@link #F_RISE} (rising). */
    private static final EntityDataAccessor<Byte> FLAGS=SynchedEntityData.defineId(Badger.class,EntityDataSerializers.BYTE);
    /** The face of the mouth it works at, as {@link Direction#get3DDataValue()}; {@link #NO_FACE} for none. */
    private static final EntityDataAccessor<Byte> FACE=SynchedEntityData.defineId(Badger.class,EntityDataSerializers.BYTE);
    private static final int F_DISPLAY=1,F_BITE=2,F_SINK=4,F_RISE=8,NO_FACE=6;

    // ---------------------------------------------------------------- the numbers (design 5, 6)

    /** Health 12, speed .23 (fox .3), attack 2 (one heart), knockback resistance .3 (low and heavy). */
    public static final double MAX_HEALTH=12,MOVEMENT_SPEED=.23,ATTACK=2,KNOCKBACK=.3;
    /** The least display before a bite, the ticks between two bites, the most bites, and the distance a player must reach to end it. */
    public static final int DISPLAY_MIN=Tell.STANDARD,BITE_GAP=30,BITES=3;
    public static final double BREAK_OFF=6,CORNERED=2;
    /** A mouth farther than this is no way out (design 5, "cornered"). */
    public static final int FLEE_MOUTH=24;
    /** Meals before it is sated, and how long it stays so (design 6: 6000 ticks after 12 meals). */
    public static final int MEALS_SATED=12,SATED_TICKS=6000;
    public static final int SETT_GROOM_TICKS=80;
    /** Looks for prey every this many ticks (GroundForage.LOOK_EVERY is 40), snuffles per meal. */
    public static final int SNUFFLES=3;
    /** The dig at the mouth after emerging, and the dry snuffle dig, in ticks (min, max); the dry dig's wait between two. */
    public static final int MOUTH_DIG_MIN=60,MOUTH_DIG_MAX=120,DRY_DIG=60,DRY_WAIT_MIN=300,DRY_WAIT_MAX=600;
    /** A Mind meal of a dry dig, and how far from the badger its cell lies. */
    public static final float DRY_MEAL=.05F;
    public static final int DRY_REACH=12;
    /** A cub's body is half an adult's; one body in six is a cub in spring and summer (so about one group in three has one). */
    public static final float CUB_SCALE=.5F;
    public static final int CUB_ONE_IN=6;
    /** Cubs wrestle at the mouth for this long after emerging. */
    public static final int PLAY_TICKS=2000;
    private static final EntityDimensions CUB=EntityDimensions.scalable(.4F*CUB_SCALE,.4F*CUB_SCALE).withEyeHeight(.3F*CUB_SCALE);

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** What the bite rule asks about the thing it would bite. {@code known}: a player its group has been fed by. {@code wild}:
     *  {@link WildPrey#ok} for an animal. */
    public record Victim(boolean player,boolean creativeOrSpectator,boolean passenger,boolean known,boolean wild) {}

    /** Whether a bite is allowed at all: never on Peaceful, never unprovoked; a player must be a survival player on foot whom the group
     *  does not know; any other body must be wild prey (not tamed, named, leashed, owned or a villager). */
    public static boolean mayBite(boolean peaceful,boolean provoked,Victim v) {
        if(peaceful||!provoked||v==null) return false;
        if(v.player()) return !v.creativeOrSpectator()&&!v.passenger()&&!v.known();
        return v.wild();
    }
    /** Whether it winters indoors tonight: only in WINTER; with snow on the mouth all night, otherwise it stays in the second half of the
     *  night and is out for the first (design 5 "winter"). {@code dayTime} is the clock in ticks. */
    public static boolean winterStay(boolean winter,boolean snowOnMouth,long dayTime) {
        if(!winter) return false;
        if(snowOnMouth) return true;
        long t=Math.floorMod(dayTime,24000L);
        return t>=18000&&t<23000;
    }
    /** Snow on a block of the mouth. */
    public static boolean snow(BlockState state) {
        return state.is(Blocks.SNOW)||state.is(Blocks.SNOW_BLOCK)||state.is(Blocks.POWDER_SNOW);
    }
    /** Whether a cub is wanted on this spawn: spring and summer, one body in {@link #CUB_ONE_IN}. */
    public static boolean cubWanted(SeasonCalendar.Season season,int roll) {
        return (season==SeasonCalendar.Season.SPRING||season==SeasonCalendar.Season.SUMMER)&&roll==0;
    }
    /** The sett site parameters (design 4): a bank or the flat ground, 2 to 3 mouths, spacing 32, within 24 blocks. */
    public static Sett.Params settParams() {
        return new Sett.Params().faces(Sett.FaceKind.BANK,Sett.FaceKind.GROUND).reach(24,4).bank(2,4).waterClear(2).spacing(32)
                .mouths(2,3).ring(2,4,2).flat(true,1,1);
    }
    /** The sett rules (SettGoal.Rules): its mouth is a HIDE claim of 2; fright at .6; in 30 ticks calmly, 10 on fright; 30 to rise. */
    public static SettGoal.Rules settRules() {
        return new SettGoal.Rules(LooseSpots.HIDE,LooseSpots.HIDE_CAPACITY).fear(.6F,.25F,40).sink(10,30,30).peek(40,80,.6F)
                .minUnder(600).rain(false).speeds(1.0,1.4);
    }
    /** Sated for {@link #SATED_TICKS} after {@link #MEALS_SATED} meals; counted by the clock. */
    public static final class Appetite {
        private int meals;
        private long satedUntil=Long.MIN_VALUE;
        private boolean returnDue;
        public void meal(long now) {
            if(++meals>=MEALS_SATED) {meals=0;satedUntil=now+SATED_TICKS;returnDue=true;}
        }
        public boolean sated(long now) {return now<satedUntil;}
        boolean takeReturn(long now) {
            if(!returnDue||!sated(now))return false;
            returnDue=false;
            return true;
        }
        public int meals() {return meals;}
    }
    /** The bite state of one engagement: the tell, the gap and the count. Pure on the clock. */
    public static final class Bout {
        private final Tell tell=new Tell(DISPLAY_MIN);
        private long nextBite;
        private int bites;
        private Object foe;
        public Tell tell() {return tell;}
        public int bites() {return bites;}
        /** One tick of the display (true while it is showing); the tell runs only then. */
        public void display(boolean displaying) {
            if(displaying) {tell.begin();tell.tick();} else reset();   // a display that drops ends the engagement: the count starts again
        }
        /** Names who this engagement is with; a different one (or the first) starts the count again. */
        public void engage(Object who) {
            if(who!=foe) {reset();foe=who;}
        }
        /** Whether a bite may land now: the tell ran its {@link #DISPLAY_MIN} ticks, the gap has passed, and fewer than {@link #BITES} landed. */
        public boolean ready(long now) {return tell.ready()&&now>=nextBite&&bites<BITES;}
        /** Takes the bite if it is ready; false (and nothing changes) otherwise. */
        public boolean strike(long now) {
            if(!ready(now)||!tell.strike()) return false;
            bites++;nextBite=now+BITE_GAP;
            return true;
        }
        public boolean done() {return bites>=BITES;}
        /** The engagement is over (its foe is gone): the count starts again; the tell is left to the display. */
        public void forget() {bites=0;nextBite=0;foe=null;}
        public void reset() {tell.cancel();bites=0;nextBite=0;foe=null;}
    }

    // ---------------------------------------------------------------- state

    /** The sett and who keeps its decals, shared by reference between the clan (the eldest owns; when it dies the next takes over). */
    public static final class Holding {
        public final Sett.Site site;
        public UUID owner;
        public Holding(Sett.Site site,UUID owner) {this.site=site;this.owner=owner;}
    }
    private Holding holding;
    private Mind mind;
    private final Appetite appetite=new Appetite();
    private final Bout bout=new Bout();
    private SettGoal settGoal;
    private boolean strikeOk,digPending;
    private long duskGroomUntil=-1;
    private Sett.Mouth digMouth;
    private float burrowPrev;
    private int biteLeft,displayTicks;
    private long playUntil;

    public Badger(EntityType<? extends Badger> type,Level level) {
        super(type,level);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.ATTACK_DAMAGE,ATTACK).add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.FOLLOW_RANGE,16).add(Attributes.STEP_HEIGHT,1.0);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.BADGER,random);return mind;}
    public Appetite appetite() {return appetite;}
    public Bout bout() {return bout;}
    public SettGoal settGoal() {return settGoal;}

    // ---------------------------------------------------------------- Home: the sett

    @Override public Sett.Site sett() {return holding==null?null:holding.site;}
    @Override public void setSett(Sett.Site site) {
        if(site==null) {holding=null;return;}
        if(holding==null||holding.site!=site) holding=new Holding(site,null);
    }
    public Holding holding() {return holding;}
    /** Test and goal seam: share a clan's sett. */
    public void shareSett(Holding other) {holding=other;}

    /** The decals: if the clan's owner is gone, this badger takes them over; the owner (and only it) makes any that are missing. Cheap:
     *  called once per {@value #DECALS_EVERY} ticks. */
    public static final int DECALS_EVERY=100;
    void keepDecals() {
        if(holding==null||!(level() instanceof ServerLevel server)) return;
        var owner=holding.owner==null?null:server.getEntity(holding.owner);
        if(owner==null||!owner.isAlive()) holding.owner=getUUID();
        if(holding.owner.equals(getUUID())) Sett.ensureMouths(server,getUUID(),holding.site);
    }

    // ---------------------------------------------------------------- synced state and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DOING,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,0F);
        data.define(BURROW,(byte)0);
        data.define(FLAGS,(byte)0);
        data.define(FACE,(byte)NO_FACE);
    }
    private void flag(int bit,boolean on) {
        int now=entityData.get(FLAGS);
        int next=on?now|bit:now&~bit;
        if(next!=now) entityData.set(FLAGS,(byte)next);
    }
    @Override public void setDoing(MobBehaviour.Doing doing) {
        if(entityData.get(DOING)!=(byte)doing.ordinal()) entityData.set(DOING,(byte)doing.ordinal());
    }
    @Override public MobBehaviour.Doing doing() {
        return MobBehaviour.Doing.values()[Math.clamp(entityData.get(DOING),0,MobBehaviour.Doing.values().length-1)];
    }
    @Override public void setDoingPhase(float phase) {
        if(Math.abs(entityData.get(PHASE)-phase)>.01F) entityData.set(PHASE,phase);
    }
    public float phase() {return entityData.get(PHASE);}
    @Override public void setBurrowing(float amount) {
        byte b=(byte)Math.clamp(Math.round(amount*100F),0,100);
        if(entityData.get(BURROW)!=b) entityData.set(BURROW,b);
    }
    @Override public float burrowed() {return entityData.get(BURROW)/100F;}
    @Override public boolean canBurrowInto(BlockState state) {return DigBurrowGoal.earth(state);}
    /** 1 sinking, -1 rising, 0 steady: what ENTER and EMERGE read. */
    public int trend() {
        int f=entityData.get(FLAGS);
        return (f&F_SINK)!=0?1:(f&F_RISE)!=0?-1:0;
    }
    @Override public void setDisplaying(boolean displaying) {
        // MF-V1: the cornered tell growls through the display; it opens with the growl.
        if(displaying&&!displaying()) FaunaVoice.say(this,"badger","growl",1F);
        flag(F_DISPLAY,displaying);
    }
    @Override public boolean displaying() {return (entityData.get(FLAGS)&F_DISPLAY)!=0;}
    public boolean biting() {return (entityData.get(FLAGS)&F_BITE)!=0;}
    /** The direction from the mouth to the badger's side of it is the opposite of this face; null for none. */
    public Direction mouthFace() {
        int v=entityData.get(FACE);
        return v>=NO_FACE?null:Direction.from3DDataValue(v);
    }
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- the hidden body (the crab's rules)

    @Override public boolean isPushable() {return SettGoal.pushable(burrowed())&&super.isPushable();}
    @Override public boolean isInvulnerableTo(ServerLevel level,DamageSource source) {
        return SettGoal.invulnerable(burrowed(),source.isCreativePlayer())||super.isInvulnerableTo(level,source);
    }

    // ---------------------------------------------------------------- time and place

    /** Whether the Mind's hours say it is up and about (night). */
    public boolean awake() {return mind().awake(this)>=.5;}
    private SeasonCalendar.Season season() {return Seasons.season(level(),blockPosition());}
    /** Snow on the main mouth: in front of it or over it. */
    boolean snowOnMouth() {
        if(holding==null) return false;
        var m=holding.site.mouths().get(0);
        return snow(level().getBlockState(m.cell()))||snow(level().getBlockState(m.cell().above()));
    }
    private Sett.Ground ground() {return new Sett.LevelGround(level(),DigBurrowGoal::earth);}
    private Spots.Env env() {return new Spots.LevelEnv(level());}

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        settGoal=new SettGoal(this,settRules(),new SettHooks());
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,settGoal);
        goalSelector.addGoal(2,new HoldGroundGoal(this,CORNERED,40,this::canEscape,this::provokes));
        goalSelector.addGoal(3,new BiteGoal());
        goalSelector.addGoal(4,new PlayFightGoal(this,this,1.0,()->level().getGameTime()<playUntil));
        goalSelector.addGoal(5,new SnuffleGoal());
        goalSelector.addGoal(6,new GroomGoal(this,this,60,120,400,()->awake()&&burrowed()<.05F&&getTarget()==null));
        goalSelector.addGoal(7,new SniffAirGoal(this,this,e->e instanceof Player p&&!p.isSpectator(),4,14,40,300,0,
                ()->awake()&&burrowed()<.05F&&getTarget()==null,e->{}));
        goalSelector.addGoal(8,new WaterAvoidingRandomStrollGoal(this,.8,.002F) {
            @Override public boolean canUse() {return awake()&&burrowed()<.05F&&!displaying()&&super.canUse();}
        });
        goalSelector.addGoal(9,new LookAtPlayerGoal(this,Player.class,7));
    }
    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    public void buildGoalsForTest() {registerGoals();}
    public List<String> goalNames() {
        var out=new java.util.ArrayList<String>();
        for(var wrapped:goalSelector.getAvailableGoals()) out.add(wrapped.getGoal().getClass().getSimpleName());
        return out;
    }
    public int ownGoalCount() {return goalSelector.getAvailableGoals().size()-floorGoals();}
    private int floorGoals() {
        int n=0;
        for(var wrapped:goalSelector.getAvailableGoals()) {
            var g=wrapped.getGoal();
            if(g instanceof Mind.Thinking||g.getClass().getName().startsWith("org.realisticworldgen.fabric.mob.Safety")) n++;
        }
        return n;
    }
    public boolean hasTargetGoals() {return !targetSelector.getAvailableGoals().isEmpty();}

    /** What provokes a display: a player (not a spectator) or one of the things it fears. */
    private boolean provokes(Entity e) {
        return e instanceof Player p&&!p.isSpectator()||Minds.BADGER_FEARS.test(e);
    }
    /** Whether it can run: a mouth of its sett within {@link #FLEE_MOUTH} blocks. (Cornered = false: HoldGroundGoal then shows.) */
    private boolean canEscape() {
        var site=sett();
        if(site==null) return false;
        for(var m:site.mouths()) if(m.cell().distSqr(blockPosition())<=(double)FLEE_MOUTH*FLEE_MOUTH) return true;
        return false;
    }

    /** MF-B3. The night schedule opens at 12300. Allow the clock poll and rise,
     * but not a second emergence after a fright (at least 600 ticks below). */
    static boolean duskRise(long clock,int ticksUnder) {
        long t=Math.floorMod(clock,24000L);
        return t>=12300&&t<12900&&ticksUnder>=40;
    }

    /** The species' hooks for {@link SettGoal}: the winter stay, the dig at the mouth when it emerges, and the join look. */
    final class SettHooks implements SettGoal.Hooks {
        @Override public boolean stay(PathfinderMob mob) {
            return winterStay(season()==SeasonCalendar.Season.WINTER,snowOnMouth(),level().getDefaultClockTime());
        }
        @Override public void emerged(PathfinderMob mob) {
            digMouth=settGoal.mouth();
            digPending=true;
            // Read the completed rest before SettGoal.stop resets its clock.
            duskGroomUntil=!isBaby()&&duskRise(level().getDefaultClockTime(),settGoal.core().underTicks())
                    ?level().getGameTime()+10:-1;
            // MF-V1: the soft churr as it comes out of the mouth (the page's mother-to-cubs churr is the ambient timer's, approximated).
            if(!isBaby()) FaunaVoice.say(Badger.this,"badger","churr",1F);
            if(isBaby()) playUntil=level().getGameTime()+PLAY_TICKS;
        }
        @Override public Sett.Site join(PathfinderMob mob) {
            if(!(level() instanceof ServerLevel server)) return null;
            // The clan's sett first: a badger within 48 blocks that has one.
            Holding kin=null;double best=Double.MAX_VALUE;
            for(var other:server.getEntitiesOfClass(Badger.class,getBoundingBox().inflate(48),b->b!=Badger.this&&b.isAlive()&&b.holding!=null)) {
                double d=other.distanceToSqr(Badger.this);
                if(d<best) {best=d;kin=other.holding;}
            }
            if(kin!=null) {holding=kin;return kin.site;}
            var found=Sett.find(ground(),settParams(),blockPosition(),random);
            if(found==null) return null;
            holding=new Holding(found,getUUID());
            keepDecals();
            // A group stocked by day starts under: it is put at its mouth, so the player meets holes and no badger at noon.
            if(LandStock.stocked(Badger.this)&&!awake()&&server.getNearestPlayer(Badger.this,LandStock.KEEP_OFF)==null) {
                var cell=found.mouths().get(0).cell();
                setPos(cell.getX()+.5,cell.getY(),cell.getZ()+.5);
            }
            return found;
        }
    }

    // ---------------------------------------------------------------- the bite

    /** A bite at what hurt it, and only after the display has run its {@link #DISPLAY_MIN} ticks. No flags: it runs beside the
     *  {@link HoldGroundGoal} that is showing the display. */
    public final class BiteGoal extends Goal {
        private LivingEntity target;
        public BiteGoal() {setFlags(EnumSet.noneOf(Flag.class));}
        private boolean active(LivingEntity foe) {
            return foe!=null&&foe.level()==level()&&foe.isAlive()&&isAlive()&&!isBaby()
                    &&burrowed()<=0F&&displaying()&&foe==getLastHurtByMob()
                    &&tickCount-getLastHurtByMobTimestamp()<=400&&distanceTo(foe)<=BREAK_OFF;
        }
        @Override public boolean canUse() {
            if(level().isClientSide()) return false;
            var hurter=getLastHurtByMob();
            if(!active(hurter)||!mayBite(hurter)) return false;
            bout.engage(hurter);
            if(bout.done()) return false;   // three bites landed in this engagement: no fresh tell, no fourth
            target=hurter;
            return true;
        }
        @Override public boolean canContinueToUse() {
            return active(target)&&!bout.done()&&mayBite(target);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            if(!active(target)||bout.done()) return;
            getLookControl().setLookAt(target,30,30);
            if(!getBoundingBox().inflate(.6).intersects(target.getBoundingBox())) return;
            // Alternate ticks skip canContinueToUse. Spend a bite only on a reachable, still eligible attacker.
            long now=level().getGameTime();
            if(!bout.ready(now)||!mayBite(target)||!hasLineOfSight(target)||!bout.strike(now)) return;
            if(level() instanceof ServerLevel server) {
                strikeOk=true;
                try {doHurtTarget(server,target);} finally {strikeOk=false;}
                biteLeft=6;
            }
        }
        /** Only the tell is cancelled: the bite count stays until the engagement really ends (display dropped, hurter changed or gone). */
        @Override public void stop() {target=null;bout.tell().cancel();}
    }
    /** Whether this body may be bitten now (provoked: it is what hurt this badger; the rest from {@link #mayBite(boolean,boolean,Victim)}). */
    boolean mayBite(LivingEntity victim) {
        boolean provoked=victim==getLastHurtByMob();
        boolean player=victim instanceof Player;
        boolean creative=victim instanceof Player p&&(p.isCreative()||p.isSpectator());
        return mayBite(level().getDifficulty()==Difficulty.PEACEFUL,provoked,
                new Victim(player,creative,victim.isPassenger(),player&&groupKnows(victim),!player&&WildPrey.ok(victim)));
    }
    /** Whether this badger or one of its clan within 12 blocks has been fed by the player. */
    boolean groupKnows(LivingEntity player) {
        long now=level().getGameTime();
        if(mind().faces.friendOf(player.getUUID(),now)) return true;
        for(var other:level().getEntitiesOfClass(Badger.class,getBoundingBox().inflate(12),b->b!=this&&b.isAlive()))
            if(other.mind().faces.friendOf(player.getUUID(),now)) return true;
        return false;
    }
    /** Only {@link BiteGoal} may bite (a stray vanilla goal asking for a hit gets nothing). */
    @Override public boolean doHurtTarget(ServerLevel level,Entity target) {
        return strikeOk&&super.doHurtTarget(level,target);
    }

    // ---------------------------------------------------------------- snuffle: worms and snails, the dry dig, the dig at the mouth

    /** Dig on emergence, forage for worms and snails or dig for show. Once
     * full, try one trip back to groom beside a mouth of the clan's sett. */
    public final class SnuffleGoal extends Goal {
        enum Mode {NONE,MOUTH,WORM,DRY,RETURN}
        private Mode mode=Mode.NONE;
        private final GroundForage<Entity> forage=new GroundForage<>(SNUFFLES);
        private CosmeticDig dig,voicedDig;
        private CosmeticDig.Stage digStage;
        private Entity prey;
        /** A countdown between path searches toward the worm, never {@code tickCount % n} or {@code isDone()}: with prey that
         *  cannot be reached {@code isDone} stays true and every tick would search. 0 searches at once (the first walk tick). */
        private int repath;
        private BlockPos cell,floor;
        private Spots.Approach approach;
        private BadgerSettVisit visit;
        private long nextLook,nextDry;
        private int trip;
        private boolean waking;
        public SnuffleGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        public Mode mode() {return mode;}
        public Entity prey() {return prey;}
        public BlockPos cell() {return cell;}

        private boolean free() {
            return isAlive()&&awake()&&burrowed()<.05F&&getTarget()==null&&!isInWater()&&!displaying()&&!isPassenger();
        }
        @Override public boolean canUse() {
            if(level().isClientSide()||!free()) return false;
            long now=level().getGameTime();
            if(digPending) {
                digPending=false;
                if(!BurrowSpoil.atMouth(level(),sett(),digMouth,position()))return false;
                waking=now<=duskGroomUntil&&canWake(now);
                startMouthDig();
                return true;
            }
            if(appetite.sated(now)) {
                if(!onGround()||!appetite.takeReturn(now)||!canRelax())return false;
                visit=BadgerSettVisit.choose(sett(),ground(),position(),Spots.Claims.of(level()),getUUID(),now);
                if(visit==null)return false;
                approach=Spots.approach(Badger.this,visit.target,.78);
                mode=Mode.RETURN;
                return true;
            }
            if(now>=nextLook) {
                nextLook=now+GroundForage.LOOK_EVERY+random.nextInt(8);
                if(forage.mayLook(now,level().getNearestPlayer(Badger.this,GroundForage.SHY)!=null)&&startWorm(now)) return true;
                if(now>=nextDry) {
                    nextDry=now+DRY_WAIT_MIN+random.nextInt(DRY_WAIT_MAX-DRY_WAIT_MIN+1);
                    return startDry(now);
                }
            }
            return false;
        }
        private boolean canWake(long now) {
            return onGround()&&getDeltaMovement().horizontalDistanceSqr()<.02*.02
                    &&!appetite.sated(now)&&!mind().toldWithin(40)&&canRelax();
        }
        private void startMouthDig() {
            mode=Mode.MOUTH;
            dig=new CosmeticDig(MOUTH_DIG_MIN+random.nextInt(MOUTH_DIG_MAX-MOUTH_DIG_MIN+1));
            dig.start();
            floor=digMouth.solid();
            entityData.set(FACE,(byte)digMouth.face().get3DDataValue());
        }
        private boolean startWorm(long now) {
            var claims=Spots.Claims.of(level());
            var found=GroundForage.onLand(level(),Badger.this);
            found.removeIf(e->!StrikeGoal.accepts(Badger.this,e));
            var pick=forage.nearest(found,e->e.distanceToSqr(Badger.this),now,random,
                    e->claims.free(e.blockPosition(),LooseSpots.PREY,getUUID(),LooseSpots.PREY_CAPACITY,now));
            if(pick==null||!claims.claim(pick.blockPosition(),LooseSpots.PREY,getUUID(),LooseSpots.PREY_CAPACITY,now)) return false;
            prey=pick;cell=pick.blockPosition();
            forage.begin(pick);
            mode=Mode.WORM;repath=0;
            return true;
        }
        private boolean startDry(long now) {
            var claims=Spots.Claims.of(level());
            var got=Spots.choose(env(),claims,LooseSpots.ROOT,LooseSpots.ROOT_CAPACITY,getUUID(),blockPosition(),DRY_REACH,3,random,
                    c->level().getBlockState(c).isAir()&&DigBurrowGoal.earth(level().getBlockState(c.below())),
                    c->-Math.sqrt(c.distSqr(blockPosition()))*.2,LooseSpots.NEAR_TEMP,now);
            if(got==null) return false;
            cell=got;floor=got.below();
            var point=Spots.jitter(env(),got,random,LooseSpots.POINT_R);
            approach=Spots.approach(Badger.this,point==null?Vec3.atBottomCenterOf(got):point,.9);
            mode=Mode.DRY;trip=0;dig=null;
            return true;
        }
        private boolean canRelax() {
            return !isInLove()&&!isLeashed()&&!isVehicle()&&!isOnFire()&&!isInLava()&&hurtTime==0&&!biting()
                    &&BadgerSettVisit.calm(mind().fear(),mind().need())&&level().getGameTime()>=playUntil;
        }
        @Override public boolean canContinueToUse() {
            return mode!=Mode.NONE&&free()&&(mode!=Mode.WORM||prey!=null)&&trip<400
                    &&(mode!=Mode.MOUTH||!waking||canWake(level().getGameTime()))
                    &&(mode!=Mode.RETURN||canRelax()&&appetite.sated(level().getGameTime()));
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            if(!canContinueToUse())return;
            trip++;
            long now=level().getGameTime();
            switch(mode) {
                case MOUTH -> {
                    if(!BurrowSpoil.atMouth(level(),sett(),digMouth,position())) {mode=Mode.NONE;return;}
                    // The face-bound groom already opens with a sniff. Keep the dig clock,
                    // its first sound and its first stroke together after the shake.
                    if(waking&&trip<=SETT_GROOM_TICKS) {
                        getNavigation().stop();
                        setDoing(MobBehaviour.Doing.GROOM);
                        setDoingPhase((trip-1)/(float)SETT_GROOM_TICKS);
                        return;
                    }
                    waking=false;
                    digTick();
                }
                case RETURN -> visitTick(now);
                case DRY -> {
                    // A dry dig only feeds the animal while it still holds a reachable patch of earth.
                    if(!level().hasChunkAt(cell)||!level().getBlockState(cell).isAir()
                            ||!DigBurrowGoal.earth(level().getBlockState(floor))
                            ||(dig!=null&&!Spots.arrived(position(),Vec3.atBottomCenterOf(cell),GroundForage.TAKE_REACH))
                            ||!Spots.Claims.of(level()).refresh(cell,LooseSpots.ROOT,getUUID(),now)) {
                        mode=Mode.NONE;
                        return;
                    }
                    if(dig==null) {
                        if(approach!=null&&approach.tick()==Spots.State.ARRIVED) {
                            dig=new CosmeticDig(DRY_DIG);dig.start();getNavigation().stop();
                        } else if(approach!=null&&approach.state()==Spots.State.GAVE_UP) mode=Mode.NONE;
                    } else digTick();
                }
                case WORM -> wormTick(now);
                default -> {}
            }
        }
        private void visitTick(long now) {
            if(!visit.keep(sett(),ground(),Spots.Claims.of(level()),getUUID(),now)) {
                mode=Mode.NONE;
                return;
            }
            boolean still=onGround()&&getDeltaMovement().horizontalDistanceSqr()<.02*.02;
            switch(visit.advance(approach.tick(),position(),still)) {
                case WALK -> {}
                case END -> mode=Mode.NONE;
                case GROOM -> {
                    getNavigation().stop();
                    entityData.set(FACE,(byte)visit.mouth.face().get3DDataValue());
                    setDoing(MobBehaviour.Doing.GROOM);
                    setDoingPhase(visit.phase());
                }
            }
        }
        private void digTick() {
            getNavigation().stop();
            getLookControl().setLookAt(floor.getX()+.5,floor.getY()+.5,floor.getZ()+.5);
            setDoing(MobBehaviour.Doing.DIG);
            // MF-V1: the scratch is voiced once per dig (very quiet), on the edge where this dig begins, at the mouth and in the dry dig alike.
            if(voicedDig!=dig) {voicedDig=dig;FaunaVoice.say(Badger.this,"badger","dig",.5F);}
            setDoingPhase(dig.pose());
            if(digStage==null) {
                var server=(ServerLevel)level();
                digStage=CosmeticDig.stage(server,floor);
                if(mode==Mode.MOUTH)digStage=BurrowSpoil.settDig(server,digMouth.face(),digStage,s->s.scatter(server,6));
            }
            boolean running=dig.tick(digStage,floor);
            if(!running) {
                if(mode==Mode.DRY) mind().ate(cell,DRY_MEAL);
                mode=Mode.NONE;
            }
        }
        private void wormTick(long now) {
            if(prey==null||prey.level()!=level()||!prey.isAlive()||prey.isPassenger()||prey.isInWater()
                    ||distanceToSqr(prey)>GroundForage.SPOT*GroundForage.SPOT
                    ||(distanceToSqr(prey)<=GroundForage.TAKE_REACH*GroundForage.TAKE_REACH&&!hasLineOfSight(prey))) {
                getNavigation().stop();
                prey=null;mode=Mode.NONE;forage.abandon(now,false);return;
            }
            boolean near=level().getNearestPlayer(Badger.this,GroundForage.SHY)!=null;
            var act=forage.tick(now,distanceToSqr(prey),near,()->StrikeGoal.accepts(Badger.this,prey));
            switch(act) {
                case WALK -> {
                    setDoing(MobBehaviour.Doing.IDLE);
                    if(--repath<=0) {repath=10;getNavigation().moveTo(prey,.9);}
                }
                case PECK -> {
                    getNavigation().stop();
                    getLookControl().setLookAt(prey,60,30);
                    setDoing(MobBehaviour.Doing.SCAVENGE);
                    setDoingPhase(forage.peckPhase());
                }
                case TAKE -> {
                    FoodWeb.ate(Badger.this,prey);
                    float worth=FoodWeb.worth(Badger.this,prey);
                    if(prey instanceof MobBehaviour.Prey eaten) eaten.taken(Badger.this);
                    else prey.discard();
                    mind().ate(blockPosition(),worth>0?worth:.1F);
                    appetite.meal(now);
                    prey=null;mode=Mode.NONE;
                }
                case ABORT,NONE -> {prey=null;mode=Mode.NONE;}
            }
        }
        @Override public void stop() {
            getNavigation().stop();approach=null;dig=null;digStage=null;prey=null;mode=Mode.NONE;trip=0;
            setDoing(MobBehaviour.Doing.IDLE);setDoingPhase(0);
            entityData.set(FACE,(byte)NO_FACE);
            var claims=Spots.Claims.of(level());
            if(visit!=null) {visit.release(claims,getUUID());visit=null;}
            if(cell!=null) {claims.release(cell,LooseSpots.ROOT,getUUID());claims.release(cell,LooseSpots.PREY,getUUID());cell=null;}
            if(forage.busy()) forage.abandon(level().getGameTime(),false);
        }
    }

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        tickOwn();
    }
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void tickOwn() {
        float now=burrowed();
        flag(F_SINK,now>burrowPrev+.001F);
        flag(F_RISE,now<burrowPrev-.001F);
        burrowPrev=now;
        bout.display(displaying());
        var hurter=getLastHurtByMob();
        if(hurter==null||!hurter.isAlive()||hurter.level()!=level()) bout.forget();
        if(biteLeft>0) {biteLeft--;flag(F_BITE,true);} else flag(F_BITE,false);
        if(displaying()) displayTicks++; else displayTicks=0;
        if(!(level() instanceof ServerLevel)) return;
        if((tickCount+getId())%DECALS_EVERY==0) keepDecals();
    }
    public int displayTicks() {return displayTicks;}

    // ---------------------------------------------------------------- where it lives

    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?CUB:super.getDefaultDimensions(pose);}
    /** The stock and the biome list put it on a wood floor in its country ({@link BadgerContent#inSett}); an egg or a command anywhere. */
    public static boolean checkSpawnRules(EntityType<Badger> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND) return true;
        return BadgerContent.inSett(level,pos);
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        if(reason!=EntitySpawnReason.SPAWN_ITEM_USE&&reason!=EntitySpawnReason.COMMAND&&reason!=EntitySpawnReason.BREEDING
                &&cubWanted(Seasons.season(level,blockPosition()),random.nextInt(CUB_ONE_IN))) setBaby(true);
        return super.finalizeSpawn(level,difficulty,reason,group);
    }
    /** Wild only: it does not breed (cubs come with the season). */
    @Override public boolean isFood(ItemStack stack) {return false;}
    @Override public boolean canFallInLove() {return false;}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {return null;}

    // ---------------------------------------------------------------- voices (hooks; MF-V1 fills them) and saving

    /** MF-V1 voices (badger.md 8): a cub whickers, a grown badger churrs now and then; hurt is the snort (the page names it as the hurt sound). */
    @Override protected SoundEvent getAmbientSound() {return FaunaVoice.of("badger",isBaby()?"cub.whicker":"churr");}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return FaunaVoice.of("badger","snort");}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.BADGER_DEATH;}
    @Override protected float getSoundVolume() {return .5F;}
    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        mind().load(input);
    }
}
