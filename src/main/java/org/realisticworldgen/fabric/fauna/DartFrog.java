package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;
import java.util.function.Predicate;

/** SMALL FAUNA 2.30 (SF2-36). The POISON DART FROG of a rainforest floor: a thumbnail of warning colour that hops over leaf litter,
 *  grass, moss and podzol and up onto the TOP of a low leaf block and back, by day. Nothing eats it (it is toxic: the food web lists
 *  it for no hunter) and it eats nothing in the mod (the tongue flick at the litter is cosmetic: no target, never an insect).
 *
 *  <ul>
 *  <li>HOP ({@link HopAboutGoal}): a hop of {@link #HOP_MIN} to {@link #HOP_MAX} blocks toward a loose spot of the litter
 *      ({@link Spots}: a scan with a random start, a softmax pick and a claim of one, so they never all go to one block), with a
 *      pause of {@link #PAUSE_MIN} to {@link #PAUSE_MAX} ticks between hops and a rest between trips. A hop may land one block
 *      UP, on the top of a leaf block, or one down. There is no pathfinding: a hop is a physical impulse ({@link #hopVelocity}).</li>
 *  <li>CALL (males, by day, more in rain): a throat pulse {@link #call()} for {@link #CALL_TICKS} ticks and a buzz
 *      ({@link #buzzVoice}, a vanilla stand-in until SF2-41a's {@code dart_frog.buzz}).</li>
 *  <li>CARRY: one male in {@link #CARRY_ONE_IN} carries one to three tadpoles on its back, drawn as dark texels ({@link #tadpoles()}).
 *      No tadpole entity.</li>
 *  <li>TONGUE: a grounded flick, stirring real leaf litter at full extension without consuming it.</li>
 *  <li>FLEE ({@link HopAwayGoal}): only a player within {@link #FRIGHT} blocks ({@link #FRIGHT_SNEAK} sneaking) makes it hop away. It
 *      does not flee birds or anything else (toxic).</li>
 *  </ul>
 *  Eats: nothing. Eaten by: nothing (refused by every hunter, {@link FoodWeb#DART_FROG}). Drops: none.
 *
 *  THE RENDER CONTRACT (2.3 and 2.30): {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()}, {@link #variant()}
 *  (0..4, {@link Variant}), {@link #hop()} (0..1 through the flight of a hop, 0 on the ground), {@link #call()} (0..1 throat pulse),
 *  {@link #tadpoles()} (0..3), {@link #tongue()} (0..1 through a flick) and {@link #male()}. */
public final class DartFrog extends PathfinderMob implements Mind.Holder,SmallFauna {
    private static final EntityDataAccessor<Byte> VARIANT=SynchedEntityData.defineId(DartFrog.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> CALL=SynchedEntityData.defineId(DartFrog.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> TADPOLES=SynchedEntityData.defineId(DartFrog.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> TONGUE=SynchedEntityData.defineId(DartFrog.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(DartFrog.class,EntityDataSerializers.BOOLEAN);

    /** The five morphs of 2.30, one per place ({@link DartFrogVariants}). The ids are the order of the render sheet's rows. */
    public enum Variant {
        STRAWBERRY(0),AZUREUS(1),GOLDEN(2),GREEN_BLACK(3),YELLOW_BANDED(4);
        private final int id;
        Variant(int id) {this.id=id;}
        public int id() {return id;}
        public static Variant byId(int id) {return values()[Math.clamp(id,0,values().length-1)];}
    }

    // ---------------------------------------------------------------- the numbers of section 2.30
    public static final double MAX_HEALTH=2,MOVEMENT_SPEED=.12;
    /** A hop is this long on the ground (blocks), the pause after it, and the rest between trips (day and night). */
    public static final double HOP_MIN=.4,HOP_MAX=.8;
    public static final int PAUSE_MIN=6,PAUSE_MAX=24,REST_MIN=40,REST_MAX=160,NIGHT_REST_MIN=400,NIGHT_REST_MAX=900;
    /** A hop up onto the top of a leaf block is one block up at most; a hop down is one block down at most. */
    public static final int HOP_UP=1,HOP_DOWN=1;
    /** The launch speed up (blocks a tick) of a flat hop and of a hop up one block; and the air's and the ground's gravity numbers. */
    public static final double LAUNCH_FLAT=.28,LAUNCH_UP=.42,GRAVITY=.08,AIR_DRAG=.91,FALL_DRAG=.98;
    /** The trip: a loose spot within this radius and this height, given up after this many ticks, and the hop heading's tries. */
    public static final int SPOT_R=4,SPOT_DY=1,TRIP_GIVE_UP=160;
    /** The least distance (blocks) of a trip's spot from where it sits: two, then three if the near ring is held. */
    public static final double[] TRIP_LEAST={2.0,3.0};
    /** A player this near makes it hop away; a SNEAKING player is let nearer. */
    public static final double FRIGHT=2,FRIGHT_SNEAK=1.2;
    public static final int SENSE_EVERY=10,THREAT_MEMORY=20,FLEE_TICKS=40,FLEE_PAUSE=4;
    /** The call: ticks it lasts, the pulses in it, and the wait before the next (dry, rain). */
    public static final float CALL_HOLD_UP=.34F,CALL_HOLD_DOWN=.10F;
    public static final int CALL_TICKS=24,CALL_PULSES=3,CALL_MIN=300,CALL_MAX=700,RAIN_CALL_MIN=100,RAIN_CALL_MAX=300;
    /** One male in this many carries tadpoles, one to {@link #CARRY_MOST}. */
    public static final int CARRY_ONE_IN=4,CARRY_MOST=3;
    /** The tongue flick: every this many ticks (rolled), lasting {@link #TONGUE_TICKS}. */
    public static final int TONGUE_MIN=100,TONGUE_MAX=300,TONGUE_TICKS=6;
    /** Claim kind on {@link Spots.Claims} (the frog's own; a spot holds one frog). */
    public static final byte CLAIM_SPOT=51;
    /** A frog's floor: grass, podzol, moss, soil and mud, and the top of a leaf block. Leaf litter in the cell itself is also a floor
     *  of its own kind ({@link #standable}). Named blocks and the leaf class, not tags, so it reads the same wherever tags are not
     *  bound; a stand-in the tests may swap. */
    public static Predicate<BlockState> floor=s->{
        var block=s.getBlock();
        return block instanceof net.minecraft.world.level.block.LeavesBlock||s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.PODZOL)
                ||s.is(Blocks.MOSS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.COARSE_DIRT)||s.is(Blocks.ROOTED_DIRT)||s.is(Blocks.MUD)
                ||s.is(Blocks.MYCELIUM);
    };
    /** What makes it hop away: a player who is not a spectator, and nothing else. */
    public static final Predicate<Entity> THREATS=e->e instanceof Player p&&!p.isSpectator();

    private boolean stocked;
    private Mind mind;
    private int hopCool,nextCall,callLeft,nextTongue,tongueLeft,airTicks;
    private BlockPos tongueSite;
    private BlockState tongueCover;
    private float hop,hopO,callHold,callHoldO;
    private Entity threat;
    private long threatAt=Long.MIN_VALUE;
    private boolean fleeing;

    public DartFrog(EntityType<? extends DartFrog> type,Level level) {
        super(type,level);
        nextCall=rollCall(random,false);
        nextTongue=rollTongue(random);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE,8);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.DART_FROG,random);return mind;}
    @Override public boolean canBreatheUnderwater() {return false;}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** A hop's length on the ground, in [{@link #HOP_MIN}, {@link #HOP_MAX}]. */
    public static double rollHop(RandomSource random) {return HOP_MIN+random.nextDouble()*(HOP_MAX-HOP_MIN);}
    /** The pause after a hop, in [{@link #PAUSE_MIN}, {@link #PAUSE_MAX}] ticks. */
    public static int rollPause(RandomSource random) {return PAUSE_MIN+random.nextInt(PAUSE_MAX-PAUSE_MIN+1);}
    /** The rest between trips: by day {@link #REST_MIN} to {@link #REST_MAX}; at night it sits (a rest several times as long). */
    public static int rollRest(boolean night,RandomSource random) {
        return night?NIGHT_REST_MIN+random.nextInt(NIGHT_REST_MAX-NIGHT_REST_MIN+1):REST_MIN+random.nextInt(REST_MAX-REST_MIN+1);
    }
    /** The launch speed up for a hop whose landing is {@code rise} blocks above the take-off (a hop UP onto a leaf top needs more). */
    public static double launchFor(int rise) {return rise>0?LAUNCH_UP:LAUNCH_FLAT;}
    /** The ticks a body launched up at {@code vy} spends in the air before it is at or below {@code rise} again, falling: vanilla's
     *  gravity {@link #GRAVITY} and drag {@link #FALL_DRAG} each tick. Capped at 40. */
    public static int airTicks(double vy,int rise) {
        double y=0,v=vy;
        for(int n=1;n<=40;n++) {
            y+=v;v=(v-GRAVITY)*FALL_DRAG;
            if(v<0&&y<=rise) return n;
        }
        return 40;
    }
    /** How far a horizontal launch speed of 1 carries in {@code ticks} ticks of air with {@link #AIR_DRAG} each tick. */
    public static double reach(int ticks) {
        double sum=0,k=1;
        for(int i=0;i<ticks;i++) {sum+=k;k*=AIR_DRAG;}
        return sum;
    }
    /** THE HOP IMPULSE: the velocity that carries a frog over the horizontal offset (dx, dz) and up {@code rise} blocks, in one
     *  flight (a model of vanilla's air physics: the landing is as far as {@link #hopDistance} says). */
    public static Vec3 hopVelocity(double dx,double dz,int rise) {
        double length=Math.sqrt(dx*dx+dz*dz);
        double vy=launchFor(rise);
        if(length<1e-6) return new Vec3(0,vy,0);
        double speed=length/reach(airTicks(vy,rise));
        return new Vec3(dx/length*speed,vy,dz/length*speed);
    }
    /** The horizontal distance a launch {@code velocity} covers (the inverse of {@link #hopVelocity}). */
    public static double hopDistance(Vec3 velocity,int rise) {
        double speed=Math.sqrt(velocity.x*velocity.x+velocity.z*velocity.z);
        return speed*reach(airTicks(velocity.y,rise));
    }
    /** Whether a player at {@code distance} makes it hop away (a sneaking one is let nearer). Inclusive at the edge. */
    public static boolean frightened(double distance,boolean sneaking) {return distance<=(sneaking?FRIGHT_SNEAK:FRIGHT);}
    /** The next call, in ticks: shorter in rain. */
    public static int rollCall(RandomSource random,boolean raining) {
        return raining?RAIN_CALL_MIN+random.nextInt(RAIN_CALL_MAX-RAIN_CALL_MIN+1):CALL_MIN+random.nextInt(CALL_MAX-CALL_MIN+1);
    }
    /** Whether it calls now: a male, by day, on the ground, and not running from anything, once the wait is over. */
    public static boolean callsNow(boolean male,boolean night,boolean onGround,boolean fleeing,boolean due) {
        return male&&!night&&onGround&&!fleeing&&due;
    }
    /** The throat pulse, 0..1, with {@code left} ticks of a call to go: {@link #CALL_PULSES} pulses, 0 when not calling. */
    public static float pulseAt(int left) {
        if(left<=0) return 0F;
        float t=1F-(float)left/CALL_TICKS;
        return .5F-.5F*(float)Math.cos(2*Math.PI*CALL_PULSES*t);
    }
    /** The tadpoles on its back: only a male, one in {@link #CARRY_ONE_IN} of them, one to {@link #CARRY_MOST}; else 0. */
    public static int rollTadpoles(boolean male,RandomSource random) {
        return male&&random.nextInt(CARRY_ONE_IN)==0?1+random.nextInt(CARRY_MOST):0;
    }
    public static int rollTongue(RandomSource random) {return TONGUE_MIN+random.nextInt(TONGUE_MAX-TONGUE_MIN+1);}
    /** 0..1 through a flick of {@code left} ticks to go (out and back in: a triangle). */
    public static float tongueAt(int left) {
        if(left<=0) return 0F;
        float t=1F-(float)left/TONGUE_TICKS;
        return 1F-Math.abs(2F*t-1F);
    }
    /** The flight phase after {@code air} ticks off the ground: 0 on the ground, then 0..1 up to the flight's length. */
    public static float hopPhase(int air) {return air<=0?0F:Math.clamp((float)air/airTicks(LAUNCH_FLAT,0),0F,1F);}
    /** A stocked frog that nobody is near goes at once, beyond 64 blocks. */
    public static boolean goesWhenFar(boolean stocked,boolean persistent,boolean playerWithin64) {return stocked&&!persistent&&!playerWithin64;}

    /** A cell a frog can sit in: free to be in (no collision, no fluid) over a floor ({@link #floor}), or with leaf litter in it over
     *  any firm floor. The cell is the one its feet are in; a leaf block's top is the cell above the leaf block. */
    public static boolean standable(LevelReader level,BlockPos cell) {
        if(!level.hasChunkAt(cell)) return false;
        var state=level.getBlockState(cell);
        if(!level.getFluidState(cell).isEmpty()) return false;
        boolean litter=state.is(Blocks.LEAF_LITTER);
        if(!litter&&!state.getCollisionShape(level,cell).isEmpty()) return false;
        var below=cell.below();
        var under=level.getBlockState(below);
        if(!level.getFluidState(below).isEmpty()) return false;
        if(floor.test(under)) return true;
        return litter&&under.isFaceSturdy(level,below,net.minecraft.core.Direction.UP);
    }
    /** Where a hop of {@code length} from (x, z) along {@code heading} (radians, x toward z) lands: the y of the cell it can stand
     *  in at the landing column, within {@link #HOP_UP} up and {@link #HOP_DOWN} down of {@code y}; or {@link Integer#MIN_VALUE}. */
    public static int landingY(LevelReader level,double x,double z,int y,double heading,double length) {
        int lx=Mth.floor(x+Math.cos(heading)*length),lz=Mth.floor(z+Math.sin(heading)*length);
        var cell=new BlockPos.MutableBlockPos();
        // the nearest height first: level, then up, then down
        int[] tries={0,1,-1};
        for(int d:tries) {
            if(d>HOP_UP||-d>HOP_DOWN) continue;
            if(standable(level,cell.set(lx,y+d,lz))) return y+d;
        }
        return Integer.MIN_VALUE;
    }

    // ---------------------------------------------------------------- synced state

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(VARIANT,(byte)0);
        data.define(CALL,(byte)0);
        data.define(TADPOLES,(byte)0);
        data.define(TONGUE,(byte)0);
        data.define(MALE,false);
    }
    private static byte pct(float v) {return (byte)Math.clamp(Math.round(v*100F),0,100);}
    private void sync(EntityDataAccessor<Byte> key,float value) {
        byte b=pct(value);
        if(entityData.get(key)!=b) entityData.set(key,b);
    }

    // ---------------------------------------------------------------- the render contract

    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    /** 0..1: how fast it is moving now. */
    public float swim() {return Math.clamp((float)getDeltaMovement().horizontalDistance()/.12F,0F,1F);}
    /** 1 while it hops away from a player. */
    public float flee() {return fleeing?1F:0F;}
    public int variant() {return entityData.get(VARIANT);}
    public Variant form() {return Variant.byId(variant());}
    public void setVariant(Variant variant) {entityData.set(VARIANT,(byte)variant.id());}
    /** 0..1: through the flight of a hop (both sides: it follows {@code onGround}, which is synced), 0 on the ground. */
    public float hop() {return hop;}
    public float hopO() {return hopO;}
    /** 0..1: the throat pulse of a call. */
    public float call() {return entityData.get(CALL)/100F;}
    /** 0..1: the calling posture (head and chest up), an envelope over the pulses of {@link #call()} so the head stays up between
     *  them; eased on both sides by {@link #stepCallHold} (nothing about it is synced), and its value one tick ago for the renderer. */
    public float callHold() {return callHold;}
    public float callHoldO() {return callHoldO;}
    /** 0..3: tadpoles on its back. */
    public int tadpoles() {return entityData.get(TADPOLES);}
    public void setTadpoles(int count) {entityData.set(TADPOLES,(byte)Math.clamp(count,0,CARRY_MOST));}
    /** 0..1: through a flick of the tongue. */
    public float tongue() {return entityData.get(TONGUE)/100F;}
    public boolean male() {return entityData.get(MALE);}
    public void setMale(boolean male) {entityData.set(MALE,male);}
    public int callLeft() {return callLeft;}
    public int hopCool() {return hopCool;}

    // ---------------------------------------------------------------- what it senses

    /** A player within reach has been noticed (the senses call this; a test may too). Remembered for {@link #THREAT_MEMORY}. */
    public void startled(Entity by) {
        threat=by;
        threatAt=level().getGameTime();
    }
    public Entity threat() {
        if(threat!=null&&(!threat.isAlive()||threat.level()!=level()||threat instanceof Player p&&p.isSpectator()
                ||level().getGameTime()-threatAt>THREAT_MEMORY)) threat=null;
        return threat;
    }
    private Entity sense() {
        var found=MobBehaviour.nearest(this,FRIGHT,THREATS);
        if(found instanceof Player player&&!frightened(Math.sqrt(distanceToSqr(player)),player.isShiftKeyDown())) return null;
        return found;
    }
    boolean night() {return SmallFaunaStock.Rules.night(level().getDefaultClockTime());}

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new HopAwayGoal());
        goalSelector.addGoal(2,new HopAboutGoal());
        goalSelector.addGoal(3,new RandomLookAroundGoal(this));
    }
    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    void buildGoalsForTest() {registerGoals();}
    java.util.List<String> goalNames() {
        var out=new java.util.ArrayList<String>();
        for(var wrapped:goalSelector.getAvailableGoals()) {
            var type=wrapped.getGoal().getClass();
            out.add((type.isAnonymousClass()?type.getSuperclass():type).getSimpleName());
        }
        return out;
    }
    Goal goalOf(Class<?> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return wrapped.getGoal();
        return null;
    }
    int targetGoalCount() {return targetSelector.getAvailableGoals().size();}
    private Spots.Env env() {return new Spots.LevelEnv(level());}

    /** One hop along {@code heading} (radians, x toward z) of {@code length} blocks, if it is on the ground and the pause is over:
     *  the heading is tried first, then {@code +-35} and {@code +-70} degrees (the side chosen at random), and the first that has a
     *  place to land is taken. Returns whether it hopped. */
    public boolean hopAlong(double heading,double length) {
        if(!isAlive()||isPassenger()||!onGround()||hopCool>0||isInWater()) return false;
        double side=random.nextBoolean()?1:-1;
        double[] offsets={0,.61*side,-.61*side,1.22*side,-1.22*side};
        for(double off:offsets) {
            double h=heading+off;
            int landing=landingY(level(),getX(),getZ(),blockPosition().getY(),h,length);
            if(landing==Integer.MIN_VALUE) continue;
            int rise=landing-blockPosition().getY();
            var v=hopVelocity(Math.cos(h)*length,Math.sin(h)*length,rise);
            setDeltaMovement(v);
            needsSync=true;
            float yaw=(float)(Math.toDegrees(h)-90.0);
            setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
            hopCool=rollPause(random);
            return true;
        }
        return false;
    }

    /** A trip over the litter: a loose spot each time (never one block for all), hopped to a hop at a time, with a rest between
     *  trips that is far longer at night. */
    public final class HopAboutGoal extends Goal {
        private int next=20;private BlockPos cell;private Vec3 point;private int trip,failed;
        public HopAboutGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(tickCount<next||isPassenger()||!onGround()||threat()!=null||isInWater()) return false;
            next=tickCount+rollRest(night(),random);
            var from=blockPosition();
            // a trip is at least two blocks; when the near ring is full (a crowd on one block) the next try asks for three
            for(double least:TRIP_LEAST) {
                cell=Spots.choose(env(),Spots.Claims.of(level()),CLAIM_SPOT,1,getUUID(),from,SPOT_R,SPOT_DY,random,
                        c->c.distSqr(from)>=least*least&&standable(level(),c),c->0.0,1.5,level().getGameTime());
                if(cell!=null) break;
            }
            if(cell==null) return false;
            point=Spots.jitter(env(),cell,random,.35);
            if(point==null) point=Vec3.atBottomCenterOf(cell);
            trip=0;failed=0;
            return true;
        }
        @Override public boolean canContinueToUse() {return point!=null&&trip<TRIP_GIVE_UP&&threat()==null&&!Spots.arrived(position(),point,.3);}
        @Override public void tick() {
            trip++;
            if(!onGround()) return;
            double dx=point.x-getX(),dz=point.z-getZ();
            double dist=Math.sqrt(dx*dx+dz*dz);
            if(dist<.05) {point=null;return;}
            if(hopAlong(Math.atan2(dz,dx),Math.min(dist,rollHop(random)))) failed=0;
            else if(hopCool<=0&&++failed>=3) point=null;
        }
        @Override public void stop() {
            point=null;
            if(cell!=null) {Spots.Claims.of(level()).release(cell,CLAIM_SPOT,getUUID());cell=null;}
        }
        public BlockPos cell() {return cell;}
        public Vec3 point() {return point;}
    }

    /** A player within {@link #FRIGHT}: hop away from it, the longest hops, for {@link #FLEE_TICKS}. Nothing but a player does this. */
    public final class HopAwayGoal extends Goal {
        private int left;
        public HopAwayGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {return !isPassenger()&&threat()!=null;}
        @Override public boolean canContinueToUse() {return left>0&&canUse();}
        @Override public void start() {left=FLEE_TICKS;fleeing=true;}
        @Override public void tick() {
            left--;
            var from=threat();
            if(from==null||!onGround()) return;
            double heading=Math.atan2(getZ()-from.getZ(),getX()-from.getX())+(random.nextDouble()-.5)*.8;
            if(hopAlong(heading,HOP_MAX)) hopCool=Math.min(hopCool,FLEE_PAUSE+random.nextInt(4));
        }
        @Override public void stop() {fleeing=false;threat=null;left=0;}
    }

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        stepHop();
        stepCallHold();
        if(level().isClientSide()) return;
        tickOwn();
    }
    /** The hop phase follows how long it has been off the ground, the same on both sides, so nothing about it is synced. */
    public void stepHop() {
        hopO=hop;
        if(onGround()) airTicks=0;else airTicks++;
        hop=hopPhase(airTicks);
    }
    /** The calling posture rises over {@link #CALL_HOLD_UP} of a tick while the throat pulses and falls over {@link #CALL_HOLD_DOWN}
     *  after it (the pulse itself touches 0 between beats, and the head must not drop with it). */
    public void stepCallHold() {
        callHoldO=callHold;
        callHold=call()>0F?Math.min(1F,callHold+CALL_HOLD_UP):Math.max(0F,callHold-CALL_HOLD_DOWN);
    }
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void tickOwn() {
        if(hopCool>0) hopCool--;
        if((tickCount+getId())%SENSE_EVERY==0) {
            var seen=sense();
            if(seen!=null) startled(seen);
        }
        boolean raining=level().isRaining()&&level().canSeeSky(blockPosition());
        // The call: a male's throat pulses; the buzz is played on the first tick of it.
        if(callLeft>0) {
            callLeft--;
            sync(CALL,pulseAt(callLeft));
        } else if(tickCount>=nextCall&&callsNow(male(),night(),onGround(),fleeing,true)) {
            callLeft=CALL_TICKS;
            nextCall=tickCount+rollCall(random,raining);
            level().playSound(null,getX(),getY(),getZ(),buzzVoice(),SoundSource.NEUTRAL,.3F,1.02F);
        } else if(tickCount>=nextCall) {
            nextCall=tickCount+rollCall(random,raining);
        }
        if(tongueLeft>0||tickCount>=nextTongue) tickTongue();
    }

    /** Vanilla litter fills NW, SW, SE, NE when facing north. Rotate the occupied quarters with the block. */
    static boolean litterAt(BlockState state,double x,double z) {
        var facing=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        int quarter=x<.5?(z<.5?0:1):(z<.5?3:2);
        int turns=switch(facing) {case EAST->1;case SOUTH->2;case WEST->3;default->0;};
        return (quarter+turns)%4<state.getValue(BlockStateProperties.SEGMENT_AMOUNT);
    }

    // SF2-36: only the point under the extended tongue, five model units in front of the body.
    private void tickTongue() {
        if(tongueLeft==1) {endFlick();return;}
        boolean starting=tongueLeft==0;
        if(starting) nextTongue=tickCount+rollTongue(random);
        if(!isAlive()||!onGround()||isInWater()||isPassenger()||isVehicle()||getLeashData()!=null
                ||hurtTime>0||fleeing||threat()!=null||callLeft>0||callHold>0||getDeltaMovement().y>0) {
            endFlick();
            return;
        }
        float yaw=yBodyRot*Mth.DEG_TO_RAD;
        double reach=5.0/16;
        double x=getX()-Mth.sin(yaw)*reach,z=getZ()+Mth.cos(yaw)*reach;
        var pos=BlockPos.containing(x,getY(),z);
        if(blockPosition().distManhattan(pos)>1||!level().hasChunkAt(pos)||getY()-pos.getY()>.05
                ||!starting&&!pos.equals(tongueSite)) {
            endFlick();
            return;
        }
        var cover=level().getBlockState(pos);
        boolean litter=cover.is(Blocks.LEAF_LITTER);
        boolean clear=litter?litterAt(cover,x-pos.getX(),z-pos.getZ()):cover.isAir();
        if(!clear||(!starting&&cover!=tongueCover)) {
            endFlick();
            return;
        }
        // Keep quiet practice flicks on ordinary rainforest ground where there is no litter.
        var below=pos.below();
        var ground=level().getBlockState(below);
        boolean supported=litter?ground.isFaceSturdy(level(),below,Direction.UP):floor.test(ground);
        if(!supported||!ground.getFluidState().isEmpty()) {
            endFlick();
            return;
        }
        if(starting) {
            tongueSite=pos;
            tongueCover=cover;
            tongueLeft=TONGUE_TICKS;
            return;
        }
        sync(TONGUE,tongueAt(--tongueLeft));
        if(litter&&tongueLeft==TONGUE_TICKS/2&&level() instanceof ServerLevel server)
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,cover),x,getY()+.02,z,2,.025,.012,.025,.01);
    }

    private void endFlick() {
        tongueSite=null;
        tongueCover=null;
        tongueLeft=0;
        sync(TONGUE,0);
    }

    // ---------------------------------------------------------------- where it lives

    /** The stock puts it down on the rainforest floor; an egg or a command may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<DartFrog> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }
    /** Its morph comes from the place it is put down ({@link DartFrogVariants}); half are males, and one male in four carries tadpoles. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        setVariant(DartFrogVariants.pick(level.getLevel().getSeed(),Mth.floor(getX()),Mth.floor(getZ()),random));
        setMale(random.nextBoolean());
        setTadpoles(rollTadpoles(male(),random));
        return super.finalizeSpawn(level,difficulty,reason,group);
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&goesWhenFar(stocked,SmallFaunaStock.persistent(this),server.getNearestPlayer(this,64)!=null)) {
            discard();
            return;
        }
        super.checkDespawn();
    }
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {return distance>6&&super.causeFallDamage(distance,multiplier,source);}

    // ---------------------------------------------------------------- the voices (2.0.6): the buzz is SF2-41a's; a vanilla stand-in until then

    /** The male's call. A vanilla frog croak, pitched up, until SF2-41a's {@code dart_frog.buzz} replaces it. */
    protected SoundEvent buzzVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("dart_frog","buzz");}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.DART_FROG_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.DART_FROG_DEATH;}
    @Override protected float getSoundVolume() {return .3F;}

    // ---------------------------------------------------------------- saved

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
        output.putInt("Variant",variant());
        output.putBoolean("Male",male());
        output.putInt("Tadpoles",tadpoles());
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        mind().load(input);
        setVariant(Variant.byId(input.getIntOr("Variant",0)));
        setMale(input.getBooleanOr("Male",false));
        setTadpoles(input.getIntOr("Tadpoles",0));
    }
}
