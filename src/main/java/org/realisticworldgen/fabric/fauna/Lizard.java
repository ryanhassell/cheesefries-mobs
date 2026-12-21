package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BaskGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Minds;

import java.util.EnumSet;
import java.util.Locale;
import java.util.function.Predicate;

/** SMALL FAUNA 2.18 (SF-18). A small lizard of dry, sunny, rocky country (wall and side-blotched lizards).
 *
 *  <ul>
 *  <li>BASK ({@link BaskGoal}): flat on a warm {@code basking_rock} top with sky over it, in the sun (day, no rain), body
 *      down and legs out, 600 to 2400 ticks, facing the sun.</li>
 *  <li>DART ({@link LizardMoves.Rhythm}): never a steady walk. A 1 to 3 block burst at speed 1.6, a freeze of 20 to 60 ticks,
 *      a series of up to four, then a rest. By day only.</li>
 *  <li>DISPLAY: another lizard within four blocks and it does three head-bob push-ups ({@code bob}).</li>
 *  <li>HIDE: a player (sneaking, nearer) or a small hunter within five blocks, and it darts to the nearest cover (an
 *      overhang, a dead bush, a rock edge) and freezes there.</li>
 *  <li>TAIL DROP: the first hurt by something while the tail is whole is cancelled, the tail goes (a {@link LizardTail}, a
 *      wriggling picture that holds the eye of whatever grabbed it), and the lizard sprints away at double speed for 60 ticks.
 *      The tail grows back over 24000 ticks, plainer ({@link #regrown()}). A stump is not shed again until it has grown.</li>
 *  <li>EATEN: only by a hunter in the eats tag ({@link #takeableBy}); BN-3 removed the raven and the magpie; SF2-18's burrowing owl takes it.</li>
 *  </ul>
 *
 *  THE RENDER CONTRACT (2.3 and 2.18): {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()},
 *  {@link #variant()}, and {@link #bask()} (0..1 flat on the rock), {@link #bob()} (the push-up phase), {@link #tail()}
 *  (0 a stump, 1 whole), {@link #regrown()} and {@link #dart()} (0..1 through a burst). All synced; none eased here (the
 *  renderer eases).
 *
 *  A stocked lizard is not persistent and never written to a chunk ({@link SmallFauna}); it goes at once when no player is
 *  within 64 blocks ({@link #goesWhenFar}). */
public class Lizard extends PathfinderMob implements Mind.Holder,SmallFauna,BaskGoal.Basker,MobBehaviour.Prey {
    /** The two colour forms: a wall lizard's green above thermal .25, the sandy one with two pale stripes below. */
    public enum Variant {
        GREEN,SANDY;
        public int id() {return ordinal();}
        public static Variant byId(int id) {return id>=0&&id<values().length?values()[id]:GREEN;}
        public static Variant byName(String name) {
            for(var v:values()) if(v.name().equalsIgnoreCase(name)) return v;
            return GREEN;
        }
        /** The form of a place by its thermal (green above {@link #GREEN_ABOVE}). */
        public static Variant forThermal(double thermal) {return thermal>GREEN_ABOVE?GREEN:SANDY;}
    }
    public static final double GREEN_ABOVE=.25;

    private static final EntityDataAccessor<Byte> BASK=SynchedEntityData.defineId(Lizard.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> BOB=SynchedEntityData.defineId(Lizard.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> TAIL=SynchedEntityData.defineId(Lizard.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DART=SynchedEntityData.defineId(Lizard.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> VARIANT=SynchedEntityData.defineId(Lizard.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> REGROWN=SynchedEntityData.defineId(Lizard.class,EntityDataSerializers.BOOLEAN);

    // ---------------------------------------------------------------- the numbers
    public static final double MAX_HEALTH=4,MOVEMENT_SPEED=.25;
    /** Speeds of the navigation (times the attribute): a dart, a run for cover. A sprint is {@link LizardMoves#SPRINT_SPEED}. */
    public static final double DART_SPEED=1.6,HIDE_SPEED=1.8;
    /** A threat this near sends it to cover; a SNEAKING player is let nearer. */
    public static final double FRIGHT=5,FRIGHT_SNEAK=3;
    /** How long a threat is remembered once it is out of sight (a Mind's sense runs every 10 ticks). */
    public static final int THREAT_MEMORY=20;
    /** Ticks it holds still in cover, and the least it waits before it hides again. */
    public static final int HOLD_LEAST=40,HOLD_SPREAD=61,HIDE_AGAIN=20;
    public static final int SENSE_EVERY=10;

    private boolean stocked;
    private Mind mind;
    /** Ticks since the tail went; -1 while it is whole. Saved. */
    private int tailAge=-1;
    private boolean baskOn,displaying;
    private int sprint,displayTick,displayAfter;
    private Entity threat;
    private long threatAt=Long.MIN_VALUE;
    private Vec3 fleeFrom;
    /** The rock a lizard basks on: the tag in the game, a stand-in the tests may swap. */
    public static Predicate<BlockState> basking=s->s.is(SmallFaunaContent.BASKING_ROCK);

    public Lizard(EntityType<? extends Lizard> type,Level level) {
        super(type,level);
        getNavigation().setCanFloat(false);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED);
    }

    /** Made on first asking: the goals that read it are built inside the {@code Mob} constructor, before this class's fields. */
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.LIZARD,random);return mind;}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(BASK,(byte)0);
        data.define(BOB,(byte)0);
        data.define(TAIL,(byte)100);
        data.define(DART,(byte)0);
        data.define(VARIANT,(byte)Variant.GREEN.id());
        data.define(REGROWN,false);
    }

    // ---------------------------------------------------------------- who it hides from, and its goals

    /** What sends a lizard to cover: a player who is not a spectator, and what takes small things on the ground. */
    public static final Predicate<Entity> THREATS=e->e instanceof Player p&&!p.isSpectator()||Minds.SMALL_HUNTERS.test(e);

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(1,new SprintGoal());
        goalSelector.addGoal(2,new HideGoal());
        goalSelector.addGoal(3,new DisplayGoal());
        goalSelector.addGoal(4,new BaskGoal(this,this,BaskGoal.Rules.lizard(baskingRock())));
        goalSelector.addGoal(5,new DartGoal());
        goalSelector.addGoal(6,new RandomLookAroundGoal(this));
    }

    /** The rock it basks on. A subclass answers for its own (this runs inside the {@code Mob} constructor, so it may read only statics). */
    protected Predicate<BlockState> baskingRock() {return s->basking.test(s);}
    /** Whether another lizard sets off its push-up display (the SF lizard: any lizard; the lava lizard: only its own kind). */
    protected boolean displaysWith(Lizard other) {return !(other instanceof LavaLizard);}
    /** How many ticks its display lasts, and the render phase at tick {@code t} of it. */
    protected int displayLength() {return LizardMoves.DISPLAY_TICKS;}
    protected float displayPhase(int t) {return LizardMoves.bob(t);}

    // ---------------------------------------------------------------- the render contract

    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    /** 0..1: the speed of the walk cycle. */
    public float swim() {return Math.clamp((float)getDeltaMovement().horizontalDistance()/.2F,0F,1F);}
    /** 0..1: the burst (the common "flee" of 2.3 is the dart). */
    public float flee() {return dart();}
    public int variant() {return entityData.get(VARIANT);}
    public Variant form() {return Variant.byId(variant());}
    public void setVariant(Variant variant) {entityData.set(VARIANT,(byte)variant.id());}
    /** 0..1: lying flat on the rock. */
    public float bask() {return entityData.get(BASK)/100F;}
    /** 0..1: the push-up phase (0 when it is not displaying). */
    public float bob() {return entityData.get(BOB)/100F;}
    /** 0 a stump .. 1 whole. */
    public float tail() {return entityData.get(TAIL)/100F;}
    /** The tail has grown back: plainer, one tone. */
    public boolean regrown() {return entityData.get(REGROWN);}
    /** 0..1: through a burst of darting. */
    public float dart() {return entityData.get(DART)/100F;}

    private static byte pct(float v) {return (byte)Math.clamp(Math.round(v*100F),0,100);}
    private void sync(EntityDataAccessor<Byte> key,float value) {
        byte b=pct(value);
        if(entityData.get(key)!=b) entityData.set(key,b);
    }

    // ---------------------------------------------------------------- the tail

    /** Where a dropped tail goes: the lizard asks, and a refusal (too many tails near) leaves it with its tail. */
    @FunctionalInterface public interface TailSink {boolean drop(double x,double y,double z);}

    /** Whether a hurt is the kind that makes a lizard shed its tail: something grabbed or struck it (an entity is behind
     *  the damage), and it is not the void or a command. A fall, a fire, a drowning take their damage as they are. */
    public static boolean sheds(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)&&(source.getEntity()!=null||source.getDirectEntity()!=null);
    }
    public boolean tailWhole() {return tailAge<0;}
    /** The hurt reaches the tail: returns true when the damage is CANCELLED (the tail was whole, the hurt is of the shedding
     *  kind, and the sink took the tail). Sets the stump, starts the regrowth and the sprint away. */
    public boolean shed(DamageSource source,TailSink sink) {
        if(!tailWhole()||!sheds(source)) return false;
        if(!sink.drop(getX(),getY(),getZ())) return false;
        tailAge=0;
        sprint=LizardMoves.SPRINT_TICKS;
        var from=source.getEntity()!=null?source.getEntity():source.getDirectEntity();
        fleeFrom=from!=null?from.position():null;
        displaying=false;displayTick=0;
        sync(TAIL,0F);
        entityData.set(REGROWN,false);
        getNavigation().stop();
        return true;
    }
    public int tailAge() {return tailAge;}
    public int sprint() {return sprint;}

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        if(shed(source,(x,y,z)->LizardTail.drop(level,x,y,z)!=null)) return false;
        return super.hurtServer(level,source,damage);
    }

    // ---------------------------------------------------------------- what it senses

    /** It has noticed something to hide from (the senses call this; a test may too). Remembered for {@link #THREAT_MEMORY}. */
    public void startled(Entity by) {
        threat=by;
        threatAt=level().getGameTime();
    }
    /** What it is hiding from now, or null. */
    public Entity threat() {
        if(threat==null||!threat.isAlive()) return null;
        return level().getGameTime()-threatAt<=THREAT_MEMORY?threat:null;
    }
    private Entity sense() {
        var found=MobBehaviour.feared(this,FRIGHT,THREATS);
        if(found instanceof Player player&&player.isShiftKeyDown()&&distanceToSqr(player)>FRIGHT_SNEAK*FRIGHT_SNEAK) return null;
        return found;
    }
    @Override public boolean disturbed() {return threat()!=null;}
    @Override public void bask(boolean on) {baskOn=on;}

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        tickOwn();
    }
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void tickOwn() {
        if((tickCount+getId())%SENSE_EVERY==0) {
            var seen=sense();
            if(seen!=null) startled(seen);
        }
        // The tail grows back.
        if(tailAge>=0&&++tailAge>=LizardMoves.REGROW_TICKS) {
            tailAge=-1;
            entityData.set(REGROWN,true);
        }
        sync(TAIL,LizardMoves.tailLength(tailAge));
        if(sprint>0) sprint--;
        // The flat pose eases in and out over ten ticks.
        float b=bask(),to=baskOn?1F:0F;
        if(b!=to) sync(BASK,b<to?Math.min(to,b+.1F):Math.max(to,b-.1F));
        // The push-ups run their count; the animal itself is held still by the goal.
        if(displaying) {
            sync(BOB,displayPhase(displayTick));
            if(++displayTick>=displayLength()) {displaying=false;displayTick=0;sync(BOB,0F);displayAfter=tickCount+LizardMoves.DISPLAY_REST;}
        }
    }

    // ---------------------------------------------------------------- goals

    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    void buildGoalsForTest() {registerGoals();}
    java.util.List<String> goalNames() {
        var out=new java.util.ArrayList<String>();
        for(var wrapped:goalSelector.getAvailableGoals()) out.add(wrapped.getGoal().getClass().getSimpleName());
        return out;
    }
    /** The goal of a class name, for the tests (the goals are inner classes of this one). */
    Goal goalNamed(String simpleName) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(wrapped.getGoal().getClass().getSimpleName().equals(simpleName)) return wrapped.getGoal();
        return null;
    }

    /** After a tail drop: runs from where the hurt came for 60 ticks at double speed. */
    private final class SprintGoal extends Goal {
        private int again;
        SprintGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {return sprint>0&&!isPassenger();}
        @Override public boolean canContinueToUse() {return sprint>0;}
        @Override public void start() {again=0;run();}
        private void run() {
            Vec3 away=fleeFrom!=null?DefaultRandomPos.getPosAway(Lizard.this,10,4,fleeFrom):DefaultRandomPos.getPos(Lizard.this,10,4);
            if(away!=null) getNavigation().moveTo(away.x,away.y,away.z,LizardMoves.SPRINT_SPEED);
        }
        @Override public void tick() {
            if(getNavigation().isDone()&&again++<3) run();
        }
        @Override public void stop() {getNavigation().stop();dartTo(false);}
    }

    /** A threat within five blocks: darts to the nearest cover and freezes there. */
    private final class HideGoal extends Goal {
        private BlockPos cover;
        private int trip,hold;
        private int idleUntil;
        HideGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(isPassenger()||tickCount<idleUntil||threat()==null||isInWater()) return false;
            return true;
        }
        @Override public boolean canContinueToUse() {
            if(hold>0) return true;
            return cover!=null&&trip<80&&threat()!=null;
        }
        @Override public void start() {
            trip=0;hold=0;cover=null;
            var at=threat().position();
            cover=LizardMoves.findCover(new BaskGoal.LiveEnv(level()),basking,blockPosition(),at);
            if(cover==null) {
                // No cover near: a short dart straight away from it, and freeze where it ends.
                Vec3 away=DefaultRandomPos.getPosAway(Lizard.this,5,2,at);
                if(away!=null) cover=BlockPos.containing(away);
            }
            if(cover==null) {hold=HOLD_LEAST+random.nextInt(HOLD_SPREAD);return;}
            if(blockPosition().equals(cover)) {hold=HOLD_LEAST+random.nextInt(HOLD_SPREAD);return;}
            dartTo(true);
            getNavigation().moveTo(cover.getX()+.5,cover.getY(),cover.getZ()+.5,HIDE_SPEED);
        }
        @Override public void tick() {
            if(hold>0) {
                hold--;
                getNavigation().stop();
                dartTo(false);
                return;
            }
            trip++;
            boolean there=cover==null||distanceToSqr(cover.getX()+.5,cover.getY(),cover.getZ()+.5)<.6||getNavigation().isDone();
            if(there) {
                hold=HOLD_LEAST+random.nextInt(HOLD_SPREAD);
                getNavigation().stop();
                dartTo(false);
            }
        }
        @Override public void stop() {
            getNavigation().stop();dartTo(false);
            cover=null;hold=0;
            idleUntil=tickCount+HIDE_AGAIN;
        }
    }

    /** Another lizard within four blocks: three head-bob push-ups, standing still. */
    private final class DisplayGoal extends Goal {
        private int nextLook;
        DisplayGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(isPassenger()||tickCount<displayAfter||threat()!=null||tickCount<nextLook||!LizardMoves.day(level().getDefaultClockTime())) return false;
            // One reach-box query every 20 ticks at most.
            nextLook=tickCount+20;
            var near=level().getEntitiesOfClass(Lizard.class,getBoundingBox().inflate(LizardMoves.DISPLAY_RANGE,1,LizardMoves.DISPLAY_RANGE),
                    other->other!=Lizard.this&&other.isAlive()&&displaysWith(other));
            if(near.isEmpty()) return false;
            facing=near.get(0);
            return true;
        }
        private Lizard facing;
        @Override public boolean canContinueToUse() {return displaying&&threat()==null;}
        @Override public void start() {
            displaying=true;displayTick=0;
            getNavigation().stop();
        }
        @Override public void tick() {
            getNavigation().stop();
            if(facing!=null&&facing.isAlive()) getLookControl().setLookAt(facing,30F,30F);
        }
        @Override public void stop() {
            displaying=false;displayTick=0;sync(BOB,0F);
            displayAfter=Math.max(displayAfter,tickCount+LizardMoves.DISPLAY_REST);
            facing=null;
        }
    }

    /** The stop-start of its day: a 1 to 3 block burst, a freeze, up to four, then a rest. */
    private final class DartGoal extends Goal {
        private final LizardMoves.Rhythm rhythm=new LizardMoves.Rhythm();
        private int restUntil;
        DartGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(isPassenger()||isInWater()||!onGround()||tickCount<restUntil||getTarget()!=null) return false;
            if(!LizardMoves.day(level().getDefaultClockTime())) return false;
            return random.nextInt(20)==0;
        }
        @Override public boolean canContinueToUse() {return rhythm.phase()!=LizardMoves.Rhythm.Phase.IDLE&&threat()==null;}
        @Override public void start() {rhythm.begin(random);}
        @Override public void tick() {
            if(rhythm.takeWants()) {
                if(!burst()) {rhythm.giveUp();return;}
                dartTo(true);
            }
            boolean arrived=getNavigation().isDone();
            if(snapDue(rhythm,arrived)) snapAtGround();
            var phase=rhythm.tick(arrived,random);
            if(phase==LizardMoves.Rhythm.Phase.FREEZE) {getNavigation().stop();dartTo(false);}
        }
        /** Aims one burst: a heading at random, 1 to 3 blocks, onto firm free ground. */
        private boolean burst() {
            for(int tries=0;tries<6;tries++) {
                double a=random.nextDouble()*Math.PI*2;
                int len=LizardMoves.burstBlocks(random);
                int x=Mth.floor(getX()+Math.cos(a)*len),z=Mth.floor(getZ()+Math.sin(a)*len);
                for(int dy=1;dy>=-2;dy--) {
                    var pos=new BlockPos(x,Mth.floor(getY())+dy,z);
                    if(standable(pos)&&getNavigation().moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,DART_SPEED)) return true;
                }
            }
            return false;
        }
        private boolean standable(BlockPos pos) {
            var level=level();
            if(!level.hasChunkAt(pos)) return false;
            var here=level.getBlockState(pos);
            var floor=level.getBlockState(pos.below());
            return here.getCollisionShape(level,pos).isEmpty()&&here.getFluidState().isEmpty()
                    &&!floor.getCollisionShape(level,pos.below()).isEmpty()&&floor.getFluidState().isEmpty();
        }
        @Override public void stop() {
            getNavigation().stop();dartTo(false);
            rhythm.giveUp();
            restUntil=tickCount+LizardMoves.REST_LEAST+random.nextInt(LizardMoves.REST_SPREAD);
        }
    }

    static boolean snapDue(LizardMoves.Rhythm rhythm,boolean arrived) {
        return arrived&&rhythm.phase()==LizardMoves.Rhythm.Phase.RUN&&rhythm.burstsLeft()==1;
    }

    /** SF-18: one cosmetic snap as the last dash ends. The lowered pose eases back out in tickOwn. */
    private void snapAtGround() {
        if(this instanceof LavaLizard||!(level() instanceof ServerLevel server)||!isAlive()||!onGround()
                ||isInWater()||isPassenger()||isVehicle()||getLeashData()!=null||hurtTime>0||sprint>0
                ||threat()!=null||getTarget()!=null||displaying||baskOn||bask()>0
                ||!LizardMoves.day(server.getDefaultClockTime())) return;
        float yaw=yBodyRot*Mth.DEG_TO_RAD;
        double x=getX()-.24*Mth.sin(yaw),z=getZ()+.24*Mth.cos(yaw);
        var mouth=BlockPos.containing(x,getY(),z);
        if(getY()-mouth.getY()>.05) return;
        var ground=snapGround(server,mouth);
        if(ground==null) return;
        sync(BASK,.8F);
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,ground),x,getY()+.045,z,3,.035,.015,.035,.01);
    }

    static BlockState snapGround(LevelReader level,BlockPos mouth) {
        if(!level.hasChunkAt(mouth)) return null;
        var cover=level.getBlockState(mouth);
        if(!cover.isAir()&&!cover.is(Blocks.SHORT_DRY_GRASS)&&!cover.is(Blocks.LEAF_LITTER)) return null;
        var ground=level.getBlockState(mouth.below());
        return ground.is(Blocks.SAND)||ground.is(Blocks.RED_SAND)||ground.is(Blocks.DIRT)
                ||ground.is(Blocks.COARSE_DIRT)||ground.is(Blocks.GRASS_BLOCK)?ground:null;
    }

    private void dartTo(boolean on) {
        sync(DART,on?1F:0F);
    }

    // ---------------------------------------------------------------- who eats it

    /** Who may take a lizard is the tag #realistic_worldgen:eats/lizard (SF2-2; empty since BN-3 removed the raven and its
     *  windows; the burrowing owl, SF2-18, and the sidewinder, SF2-35, are the hunters): only a tailless one. */
    @Override public boolean takeableBy(PathfinderMob hunter) {
        // SF2-35: the sidewinder AMBUSHES a lizard (tail and all, any time it comes within a stride); any other listed hunter
        // takes only a tailless one.
        if(isAlive()&&FoodWeb.SIDEWINDER.equals(FoodWeb.id(hunter))) return FaunaTags.eats(FoodWeb.LIZARD,hunter);
        return isAlive()&&FaunaTags.eats(FoodWeb.LIZARD,hunter)&&!tailWhole();
    }
    @Override public float worth() {return org.realisticworldgen.fabric.fauna.FoodWeb.preyWorth(org.realisticworldgen.fabric.fauna.FoodWeb.LIZARD);}

    // ---------------------------------------------------------------- where it lives

    /** The stock places it on a basking rock; a spawn egg and a command put it anywhere. */
    public static boolean checkSpawnRules(EntityType<Lizard> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.BUCKET) return true;
        return level.getBlockState(pos.below()).is(SmallFaunaContent.BASKING_ROCK)&&level.canSeeSky(pos);
    }
    /** The colour is rolled once, from the thermal of the place; where no planet answers (a test world), by chance. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData group) {
        var planet=MobSpawns.planet(level);
        if(planet!=null) setVariant(Variant.forThermal(MobSpawns.thermal(planet,getBlockX(),getBlockZ())));
        else setVariant(random.nextBoolean()?Variant.GREEN:Variant.SANDY);
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** A stocked lizard is never written to a chunk unless something asked it to stay (a name tag). */
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    /** A stocked lizard that nobody is near goes at once, beyond 64 blocks; the rest is vanilla's despawn. */
    public static boolean goesWhenFar(boolean stocked,boolean persistent,boolean playerWithin64) {return stocked&&!persistent&&!playerWithin64;}
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&goesWhenFar(stocked,SmallFaunaStock.persistent(this),server.getNearestPlayer(this,64)!=null)) {
            discard();
            return;
        }
        super.checkDespawn();
    }
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {return distance>6&&super.causeFallDamage(distance,multiplier,source);}

    // ---------------------------------------------------------------- sounds (2.0.7)

    /** HOOK: the dry scuttle of a lizard on land (volume .06), {@code lizard.step}. Nothing else
     *  makes a sound but vanilla's own hurt and death. */
    protected SoundEvent stepVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("lizard","step");}
    @Override protected void playStepSound(BlockPos pos,BlockState state) {
        var voice=stepVoice();
        if(voice!=null&&!isInWater()) playSound(voice,STEP_VOLUME,1F+(random.nextFloat()-.5F)*.2F);
    }
    public static final float STEP_VOLUME=.06F;

    // ---------------------------------------------------------------- saved

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString("Variant",form().name().toLowerCase(Locale.ROOT));
        output.putInt("TailAge",tailAge);
        output.putBoolean("Regrown",regrown());
        mind().save(output);
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setVariant(Variant.byName(input.getStringOr("Variant","green")));
        tailAge=input.getIntOr("TailAge",-1);
        entityData.set(REGROWN,input.getBooleanOr("Regrown",false));
        sync(TAIL,LizardMoves.tailLength(tailAge));
        mind().load(input);
    }
}
