package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.Heron;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.SwimControl;

import java.util.EnumSet;
import java.util.function.Predicate;

/** SMALL FAUNA 2.11 (SF-11). The MUDSKIPPER: an amphibious goby of mangrove mud flats. It crutches over the mud on its pectoral
 *  fins and skips in short hops, keeps wet, and goes to the water when frightened. It is NOT an {@code AbstractFish} (it would
 *  flop on land); the heron and the food web take it as {@link MobBehaviour.Prey}.
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li><b>Lives within {@link #LEASH} blocks of water.</b> Every place it chooses to walk to on land has water within six blocks
 *      ({@link #pickTarget}); one that finds itself farther (an egg, a bucket) goes back ({@link ReturnGoal}).</li>
 *  <li><b>Keeps wet.</b> {@code moist} (0..1) falls on land at 1/{@link #DRY_TICKS} a tick and rises in water (and in rain). Each
 *      time it is wet it rolls when it will next want water, 400 to 900 ticks out ({@link #rollWetBelow}); below that
 *      it returns to the water or a puddle. At 0 it takes 1 damage per {@link #DRY_HURT_EVERY} ticks ({@link #dryHurts}).</li>
 *  <li><b>Displays</b> (males only): with another mudskipper within {@link #DISPLAY_NEAR} blocks on land it raises its dorsal and
 *      leaps {@link #LEAP_HEIGHT} straight up, with a slap ({@link DisplayGoal}, {@link #mayDisplay}).</li>
 *  <li><b>Flees</b> a player within {@link #FRIGHT} blocks (or a heron or a small hunter), skipping to the water in
 *      {@link #SKIP_LENGTH}-block hops and plopping in ({@link FleeGoal}).</li>
 *  <li><b>Pecks</b> at the mud now and then (cosmetic).</li>
 *  </ul>
 *
 *  <h2>Bounded by construction</h2>
 *  The one entity scan it makes is {@link DisplayGoal}'s and {@link FleeGoal}'s, both gated to once every
 *  {@link #SCAN_EVERY} ticks and inside a box no bigger than their reach; a water search is a block read of shells out to six
 *  (or twelve, only when it is out of its leash) at most once every {@link #SCAN_EVERY} ticks. A stocked mudskipper is never
 *  saved and despawns like any water animal ({@link SmallFauna}); a bucketed one stays.
 *
 *  <h2>The render contract (2.3 + 2.11)</h2>
 *  {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()}, {@link #variant()} (always 0), and its own
 *  {@link #hop()} (0..1, in the air), {@link #dorsal()} (0..1, males displaying), {@link #moist()} (0..1) and {@link #crutch()}
 *  (the walk phase, 0..1 per stride). */
public final class Mudskipper extends PathfinderMob implements Mind.Holder,MobBehaviour.Prey,Bucketable,SmallFauna,ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean fresh = freshCoat && !fromBucket();
        freshCoat = false;
        return fresh;
    }

    /** What it is doing, synced as a byte, in the order the client reads it. */
    public enum Work {IDLE,PECK,DISPLAY,FLEE}

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Mudskipper.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> MOIST=SynchedEntityData.defineId(Mudskipper.class,EntityDataSerializers.BYTE);
    // Release gives a fish a new UUID. Zero keeps the natural roll, 1 and -1 preserve a captured male or female.
    private static final EntityDataAccessor<Byte> CAPTURED_SEX=SynchedEntityData.defineId(Mudskipper.class,EntityDataSerializers.BYTE);

    // ---------------------------------------------------------------- the numbers of section 2.11
    public static final double MAX_HEALTH=3,MOVEMENT_SPEED=.20;
    /** How far from water it will walk on land (blocks, each way), and how far it looks for water when it is out of that. */
    public static final int LEASH=6,WATER_REACH=12;
    /** A player (or a heron) this close sends it for the water. */
    public static final double FRIGHT=5.0;
    /** Another mudskipper this close on land starts a male's display; the display's length and rest (ticks). */
    public static final double DISPLAY_NEAR=3.0;
    public static final int DISPLAY_TICKS=40,LEAP_AT=10,DISPLAY_REST_MIN=300,DISPLAY_REST_SPREAD=400;
    /** The height of the display leap (blocks) and the skip of a flight (blocks). */
    public static final double LEAP_HEIGHT=.8,SKIP_LENGTH=.6;
    /** A full dry-out takes this many ticks; wetting takes {@link #WET_TICKS} in water and {@link #RAIN_TICKS} in rain. */
    public static final int DRY_TICKS=1200,WET_TICKS=60,RAIN_TICKS=200,DRY_HURT_EVERY=200;
    /** It wants water 400 to 900 ticks after it was last wet. */
    public static final int WET_AFTER_MIN=400,WET_AFTER_MAX=900;
    /** Ticks between the looks the goals make (entity scan, water search, player check). */
    public static final int SCAN_EVERY=20,PLAYER_EVERY=5;
    /** Ticks between skips, and how long it keeps to the water after a fright. */
    public static final int SKIP_EVERY=5,SHY_TICKS=200;
    /** Walking pace on land (crutching), and the speed modifier of a flight. */
    public static final double SPEED_CRUTCH=.6,SPEED_SWIM=1.0,SPEED_FLEE=1.5;
    /** Its swim, blocks a tick at a speed modifier of one. */
    public static final double SWIM_TOP=.12;

    private Mind minded;
    private boolean stocked,fromBucket,wasWet,fleeing,rained;
    private float moist=1F,wetBelow=.5F;
    private int dry,skipCool,displayCool,shyUntil,peckLeft;
    public static final int BATH_TICKS=22;
    private final MudskipperBath bath=new MudskipperBath();
    private int bathStart=-1,bathEnd=-1,peckAge;
    /** Client only: the render contract, each with its previous value where the look eases it. */
    public float hop,hopO,dorsal,dorsalO,flee,fleeO,crutch,crutchO,moistClient=1F;
    /** Client only, for the model's progress values (SF-30): ticks each show has run (display, peck, in the air, the slide into the
     *  water), ticks left of a landing, the length the current skip is expected to last, the eased swim speed (now, last tick) and
     *  the tail's accumulated phase in radians (now, last tick). */
    public int displayT,peckT,airT,landLeft,slideT,hopTotal=5;
    public float swimE,swimEO,beat,beatO;
    private boolean wetC;
    /** Ticks of a landing's last third of the hop show, and of the slide into the water. */
    public static final int LAND_TICKS=4,SLIDE_TICKS=26;

    @Override public boolean checkSpawnObstruction(net.minecraft.world.level.LevelReader level) {
        return org.realisticworldgen.fabric.mob.WaterSpawn.fits(this,level);
    }

    public Mudskipper(EntityType<? extends Mudskipper> type,Level level) {
        super(type,level);
        setPathfindingMalus(PathType.WATER,0);
        setPathfindingMalus(PathType.WATER_BORDER,0);
        moveControl=SwimControl.amphibious(this,85,12,SwimControl.factor(SWIM_TOP,MOVEMENT_SPEED));
        lookControl=new SwimControl.Look(this,10);
        wetBelow=rollWetBelow(random);
    }
    /** Walks on land and swims in water: the same navigation the otter has. */
    @Override protected PathNavigation createNavigation(Level level) {return new AmphibiousPathNavigation(this,level);}
    @Override public Mind mind() {if(minded==null) minded=new Mind(Minds.MUDSKIPPER,random);return minded;}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE,12);
    }
    @Override public boolean canBreatheUnderwater() {return true;}
    /** The river's own current carries it as it carries a bed animal (a coupling in {@link SmallFaunaContent}); nothing else pushes it. */
    @Override public boolean isPushedByFluid() {return false;}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** What it will stand on out of the water: mud, muddy mangrove roots and mangrove roots, sand, clay. */
    public static boolean landable(BlockState floor) {
        return floor.is(Blocks.MUD)||floor.is(Blocks.MUDDY_MANGROVE_ROOTS)||floor.is(Blocks.MANGROVE_ROOTS)
                ||floor.is(Blocks.CLAY)||floor.is(Blocks.SAND)||floor.is(Blocks.RED_SAND);
    }
    /** Mud proper, the footing a heron takes it on (the food web's rule reads the same two blocks). */
    public static boolean onMud(BlockState floor) {return floor.is(Blocks.MUD)||floor.is(Blocks.MUDDY_MANGROVE_ROOTS);}

    /** Whether water lies within {@link #LEASH} blocks of {@code pos} (horizontally each way; two down and one up): a
     *  bounded shell search, nearest first. */
    public static boolean withinLeash(LevelReader level,BlockPos pos) {
        return MobBehaviour.nearestWater(level,pos,LEASH,2,1)!=null;
    }
    /** Where it walks next: a cell to stand in, within five of {@code from}, that is shallow water or {@link #landable} ground
     *  with water within {@link #LEASH} of it; or null. {@code land} false keeps it to the water (after a fright, in the heat of
     *  the day). At most {@link #PICK_TRIES} candidates are read. */
    public static final int PICK_TRIES=6;
    public static BlockPos pickTarget(LevelReader level,BlockPos from,RandomSource random,boolean land) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int t=0;t<PICK_TRIES;t++) {
            int x=from.getX()+random.nextInt(11)-5,z=from.getZ()+random.nextInt(11)-5;
            if(!level.hasChunk(x>>4,z>>4))continue;
            for(int dy=2;dy>=-3;dy--) {
                cursor.set(x,from.getY()+dy,z);
                var here=level.getFluidState(cursor);
                if(here.is(FluidTags.WATER)) {
                    // Shallow water only: it walks the shallows, not the open deep.
                    if(!level.getFluidState(cursor.above()).is(FluidTags.WATER)||!level.getFluidState(cursor.above(2)).is(FluidTags.WATER)) return cursor.immutable();
                    break;
                }
                if(!land) continue;
                var floor=level.getBlockState(cursor.below());
                if(level.getBlockState(cursor).getCollisionShape(level,cursor).isEmpty()&&landable(floor)) {
                    if(withinLeash(level,cursor)) return cursor.immutable();
                    break;
                }
            }
        }
        return null;
    }

    /** One tick of moisture: up in water (a full wetting in {@link #WET_TICKS}), up slowly in rain, down on dry land. */
    public static float moistStep(float moist,boolean inWater,boolean rain) {
        float next=inWater?moist+1F/WET_TICKS:rain?moist+1F/RAIN_TICKS:moist-1F/DRY_TICKS;
        return Math.clamp(next,0F,1F);
    }
    /** The moisture below which it wants water again, rolled each time it is wet: {@code WET_AFTER_MIN..MAX} ticks out of
     *  the water at the dry-out rate. {@code roll} is a uniform draw in [0,1). */
    public static float rollWetBelow(float roll) {
        int after=WET_AFTER_MIN+(int)(roll*(WET_AFTER_MAX-WET_AFTER_MIN+1));
        return 1F-(float)Math.min(after,WET_AFTER_MAX)/DRY_TICKS;
    }
    public static float rollWetBelow(RandomSource random) {return rollWetBelow(random.nextFloat());}
    /** Whether it wants water now: out of the water and no more moist than it rolled. */
    public static boolean wantsWet(float moist,float wetBelow,boolean inWater) {return !inWater&&moist<=wetBelow;}
    /** Whether a dry animal takes its 1 damage this tick: only at 0 moisture, one hurt per {@link #DRY_HURT_EVERY} ticks dry. */
    public static boolean dryHurts(float moist,int dryTicks) {return moist<=0F&&dryTicks>=DRY_HURT_EVERY;}

    /** Whether a display may start: a MALE on land and on the ground, not busy, rested, with another mudskipper within
     *  {@link #DISPLAY_NEAR} blocks (the distance to the nearest other, or infinity). */
    public static boolean mayDisplay(boolean male,boolean inWater,boolean onGround,boolean idle,boolean rested,double nearestOther) {
        return male&&!inWater&&onGround&&idle&&rested&&nearestOther<=DISPLAY_NEAR;
    }
    /** Whether a player (or a hunter) at this distance sends it for the water. */
    public static boolean frightens(double distance) {return distance<=FRIGHT;}

    /** The peak of a vertical launch at {@code v0}, ticked as an entity is: moved by the velocity, then gravity .08 and drag .98. */
    public static double peak(double v0) {
        double y=0,v=v0,max=0;
        for(int i=0;i<400;i++) {
            y+=v;max=Math.max(max,y);
            v=(v-.08)*.98;
            if(v<0&&y<=0) break;
        }
        return max;
    }
    /** The upward speed that peaks at {@code height} blocks. */
    public static double launchFor(double height) {
        double lo=0,hi=1;
        for(int i=0;i<40;i++) {double mid=(lo+hi)/2;if(peak(mid)<height) lo=mid;else hi=mid;}
        return (lo+hi)/2;
    }
    public static final double LEAP_V=launchFor(LEAP_HEIGHT),SKIP_UP=.16,SKIP_FORWARD;
    /** How far a skip of this launch carries over level ground: up for {@code up}, forward at {@code forward}, with the air's
     *  .91 on the way (ticked as an entity is). */
    public static double skipDistance(double up,double forward) {
        double y=0,v=up,x=0,h=forward;
        for(int i=0;i<60;i++) {
            y+=v;x+=h;
            if(y<=0&&v<0) break;
            v=(v-.08)*.98;h*=.91;
        }
        return x;
    }
    static {
        double lo=0,hi=1;
        for(int i=0;i<40;i++) {double mid=(lo+hi)/2;if(skipDistance(SKIP_UP,mid)<SKIP_LENGTH) lo=mid;else hi=mid;}
        SKIP_FORWARD=(lo+hi)/2;
    }

    // ---------------------------------------------------------------- the goals

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(1,new FleeGoal());
        goalSelector.addGoal(2,new ReturnGoal());
        goalSelector.addGoal(3,new DisplayGoal());
        goalSelector.addGoal(4,new PeckGoal());
        goalSelector.addGoal(5,new StrollGoal());
        goalSelector.addGoal(6,new RandomLookAroundGoal(this));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.IDLE.ordinal());
        data.define(MOIST,(byte)100);
        data.define(CAPTURED_SEX,(byte)0);
    }

    public Work work() {return Work.values()[Math.clamp(entityData.get(WORK),0,Work.values().length-1)];}
    public void work(Work w) {if(w!=work()) entityData.set(WORK,(byte)w.ordinal());}

    /** The thing it runs from, among the players near it (every {@link #PLAYER_EVERY} ticks), or null. */
    private Player nearPlayer() {
        var p=level().getNearestPlayer(this,FRIGHT);
        return p!=null&&!p.isSpectator()&&!p.isCreative()&&frightens(p.distanceTo(this))?p:null;
    }
    /** What else frightens it: a heron or a small hunter, found in a box the size of its fright (the caller gates it to
     *  once every {@link #SCAN_EVERY} ticks). */
    private Entity nearHunter() {
        Entity best=null;double closest=FRIGHT*FRIGHT;
        for(var e:level().getEntitiesOfClass(Mob.class,getBoundingBox().inflate(FRIGHT),m->m instanceof Heron||Minds.SMALL_HUNTERS.test(m))) {
            double d=e.distanceToSqr(this);
            if(d<closest) {closest=d;best=e;}
        }
        return best;
    }

    /** Runs for the water: a skip, a skip, a plop. */
    public final class FleeGoal extends Goal {
        private BlockPos water;private int nextPlayer,nextScan;
        public FleeGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(isInWater()||tickCount<nextPlayer) return false;
            nextPlayer=tickCount+PLAYER_EVERY;
            boolean scared=nearPlayer()!=null;
            if(!scared&&tickCount>=nextScan) {nextScan=tickCount+SCAN_EVERY;scared=nearHunter()!=null;}
            if(!scared) return false;
            water=MobBehaviour.nearestWater(level(),blockPosition(),WATER_REACH,2,1);
            return water!=null;
        }
        @Override public boolean canContinueToUse() {return water!=null&&!isInWater()&&!getNavigation().isDone();}
        @Override public void start() {
            fleeing=true;work(Work.FLEE);
            getNavigation().moveTo(water.getX()+.5,water.getY(),water.getZ()+.5,SPEED_FLEE);
        }
        @Override public void stop() {
            getNavigation().stop();water=null;
            if(work()==Work.FLEE) work(Work.IDLE);
            shyUntil=tickCount+SHY_TICKS;
        }
    }

    /** Back to the water: thirsty (moisture below the rolled bar), or out of its leash. Wet is a puddle as much as a pond. */
    public final class ReturnGoal extends Goal {
        private BlockPos water;private int next;
        public ReturnGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(isInWater()||!onGround()||tickCount<next||work()==Work.DISPLAY) return false;
            next=tickCount+SCAN_EVERY;
            boolean thirsty=wantsWet(moist,wetBelow,false);
            var near=MobBehaviour.nearestWater(level(),blockPosition(),LEASH,2,1);
            if(near!=null) {
                if(!thirsty) return false;
                water=near;
                return true;
            }
            // Out of its leash: look farther, and go.
            water=MobBehaviour.nearestWater(level(),blockPosition(),WATER_REACH,2,1);
            return water!=null;
        }
        @Override public boolean canContinueToUse() {return water!=null&&!isInWater()&&!getNavigation().isDone();}
        @Override public void start() {getNavigation().moveTo(water.getX()+.5,water.getY(),water.getZ()+.5,SPEED_CRUTCH+.3);}
        @Override public void stop() {getNavigation().stop();water=null;}
    }

    /** The male's display: dorsal up, a straight leap and a slap, when another is near. */
    public final class DisplayGoal extends Goal {
        private int ticks,nextLook;private boolean leaped,landed;private Mudskipper other;
        public DisplayGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private Mudskipper nearestOther() {
            Mudskipper best=null;double closest=Double.MAX_VALUE;
            for(var m:level().getEntitiesOfClass(Mudskipper.class,getBoundingBox().inflate(DISPLAY_NEAR,1,DISPLAY_NEAR),
                    o->o!=Mudskipper.this&&o.isAlive()&&!o.isInWater())) {
                double d=Math.sqrt(m.distanceToSqr(Mudskipper.this));
                if(d<closest) {closest=d;best=m;}
            }
            return best;
        }
        @Override public boolean canUse() {
            // The cheap questions first; the box scan only when due, and only for a male on land.
            if(!male()||isInWater()||!onGround()||work()!=Work.IDLE||tickCount<displayCool||tickCount<nextLook) return false;
            nextLook=tickCount+SCAN_EVERY;
            other=nearestOther();
            return other!=null&&mayDisplay(true,false,true,true,true,Math.sqrt(other.distanceToSqr(Mudskipper.this)));
        }
        @Override public boolean canContinueToUse() {return ticks<DISPLAY_TICKS&&other!=null&&other.isAlive();}
        @Override public void start() {
            ticks=0;leaped=false;landed=false;
            getNavigation().stop();work(Work.DISPLAY);
        }
        @Override public void tick() {
            ticks++;
            if(other!=null) getLookControl().setLookAt(other);
            if(ticks==LEAP_AT&&onGround()) {
                var v=getDeltaMovement();
                setDeltaMovement(v.x,LEAP_V,v.z);leaped=true;
            }
            if(leaped&&!landed&&ticks>LEAP_AT+1&&onGround()) {
                landed=true;
                var sound=slapSound();
                if(sound!=null) playSound(sound,.4F,1.2F+random.nextFloat()*.2F);
            }
        }
        @Override public void stop() {
            if(work()==Work.DISPLAY) work(Work.IDLE);
            displayCool=tickCount+DISPLAY_REST_MIN+random.nextInt(DISPLAY_REST_SPREAD);
            other=null;
        }
    }

    /** One dip on exposed mud, a second after a short rest at the waterline. */
    public final class PeckGoal extends Goal {
        private int next=60;
        public PeckGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean settled() {
            return onGround()&&!isInWater()&&isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&!mayBeLeashed()
                    &&hurtTime==0&&!isOnFire()&&!fleeing&&tickCount>=shyUntil&&getTarget()==null&&getScale()==1
                    &&!wantsWet(moist,wetBelow,false)&&getDeltaMovement().horizontalDistanceSqr()<.04*.04;
        }
        @Override public boolean canUse() {
            if(tickCount<next||isInWater()||!onGround()||work()!=Work.IDLE) return false;
            next=tickCount+100+random.nextInt(200);
            if(random.nextInt(3)!=0||!settled())return false;
            peckLeft=MudskipperPeck.duration(level(),position(),yBodyRot);
            return peckLeft>0;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {return peckLeft>0&&work()==Work.PECK;}
        @Override public void start() {getNavigation().stop();work(Work.PECK);}
        @Override public void tick() {
            int before=peckLeft;
            peckLeft=MudskipperPeck.advance(level(),position(),yBodyRot,peckLeft,settled());
            // Leave the final frame visible until the next goal tick. Cancel an interrupted dip immediately.
            if(peckLeft==0&&before!=1&&work()==Work.PECK) work(Work.IDLE);
        }
        @Override public void stop() {peckLeft=0;if(work()==Work.PECK) work(Work.IDLE);}
    }

    /** Hold the finished pose between dips. The server ends a single peck before it can repeat. */
    public static int peckFrame(int age) {
        if(age<=0||age>MudskipperPeck.PAIR)return 0;
        int repeat=MudskipperPeck.DIP+MudskipperPeck.REST;
        return age>repeat?age-repeat:age;
    }

    /** Wanders: along the mud within the leash, and in the shallows; only the shallows for a while after a fright. */
    public final class StrollGoal extends Goal {
        private int next=40;
        public StrollGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(tickCount<next||work()!=Work.IDLE) return false;
            next=tickCount+60+random.nextInt(100);
            boolean land=tickCount>=shyUntil&&!wantsWet(moist,wetBelow,isInWater())&&random.nextFloat()<.6F;
            var target=pickTarget(level(),blockPosition(),random,land);
            if(target==null) return false;
            return getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,isInWater()?SPEED_SWIM:SPEED_CRUTCH);
        }
        @Override public boolean canContinueToUse() {return !getNavigation().isDone()&&work()==Work.IDLE;}
        @Override public void stop() {getNavigation().stop();}
    }

    // ---------------------------------------------------------------- Prey (2.0.3): the heron, on mud within a block of water

    @Override public boolean takeableBy(PathfinderMob hunter) {return isAlive()&&!isPassenger();}
    @Override public float worth() {return FoodWeb.worth(FoodWeb.HERON,FoodWeb.MUDSKIPPER);}

    // ---------------------------------------------------------------- where it lives

    /** A spawn egg, a command and a bucket anywhere; the world only at the water's edge: in water, or on a landable floor. */
    public static boolean checkSpawnRules(EntityType<Mudskipper> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.BUCKET) return true;
        return level.getFluidState(pos).is(FluidTags.WATER)||landable(level.getBlockState(pos.below()));
    }
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }

    // ---------------------------------------------------------------- SmallFauna

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked mudskipper is never written to a chunk unless a bucket or a name tag asked it to stay. */
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }

    // ---------------------------------------------------------------- the bucket (2.0.6: a bucket, no food)

    @Override public boolean fromBucket() {return fromBucket;}
    @Override public void setFromBucket(boolean value) {fromBucket=value;}
    @Override public boolean requiresCustomPersistence() {return fromBucket||super.requiresCustomPersistence();}
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        return Bucketable.bucketMobPickup(player,hand,this).orElse(super.mobInteract(player,hand));
    }
    @Override public void saveToBucketTag(ItemStack stack) {
        Bucketable.saveDefaultDataToBucketTag(this,stack);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,stack,tag->{
            tag.putFloat("Moist",moist);
            tag.putBoolean("Male",male());
        });
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        // Legacy buckets can have sex and moisture but no coat. Never draw on release.
        freshCoat = false;
        Bucketable.loadDefaultDataFromBucketTag(this,tag);
        tag.getBoolean("Male").ifPresent(male->entityData.set(CAPTURED_SEX,(byte)(male?1:-1)));
        moist=Math.clamp(tag.getFloatOr("Moist",1F),0F,1F);
    }
    @Override public ItemStack getBucketItemStack() {return new ItemStack(SmallFaunaContent.BUCKET_OF_MUDSKIPPER);}
    @Override public SoundEvent getPickupSound() {return SoundEvents.BUCKET_FILL_FISH;}

    // ---------------------------------------------------------------- the voices (2.0.7): hooks pointed at the SF-22 voices

    /** The wet slap of the display leap's landing (SF-22: {@code mudskipper.slap}). */
    protected SoundEvent slapSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("mudskipper","slap");}
    /** The plop into the water after a flight (SF-22: {@code mudskipper.plop}). */
    protected SoundEvent plopSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("mudskipper","plop");}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.MUDSKIPPER_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.MUDSKIPPER_DEATH;}
    @Override protected float getSoundVolume() {return .5F;}

    // ---------------------------------------------------------------- the render contract

    /** A stable 0..1 from the UUID, for asymmetry. */
    public float individual() {return (float)((getUUID().getLeastSignificantBits()>>>8)&0xFF)/255F;}
    /** Males raise the tall dorsal and leap. Half are male by their original UUID. */
    public boolean male() {
        byte captured=entityData.get(CAPTURED_SEX);
        return captured==0?(getUUID().getLeastSignificantBits()&1L)==0L:captured>0;
    }
    public boolean inWater() {return isInWater();}
    public int variant() {return 0;}
    /** 0..1: how fast it is moving now (a client estimate from how far it moved last tick). */
    public float swim() {
        double dx=getX()-xo,dz=getZ()-zo;
        return Math.clamp((float)Math.sqrt(dx*dx+dz*dz)*8F,0F,1F);
    }
    public float flee() {return level().isClientSide()?flee:(work()==Work.FLEE?1F:0F);}
    /** 0..1 in the air of a skip or a leap (eased on the client). */
    public float hop() {return hop;}
    /** 0..1 the dorsal raised (a displaying male). */
    public float dorsal() {return level().isClientSide()?dorsal:(male()&&work()==Work.DISPLAY?1F:0F);}
    /** Sets the server's moisture and the bar it wants water below (a test seam, and a bucket's restore). */
    public void setMoist(float moist,float wetBelow) {this.moist=Math.clamp(moist,0F,1F);this.wetBelow=wetBelow;}
    public float moist() {return level().isClientSide()?moistClient:moist;}
    /** The walk phase, 0..1 per stride of the pectoral crutches. */
    public float crutch() {return crutch;}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        serverStep();
    }
    /** The server half of {@link #aiStep}: moisture, the dry-out, the plop and the skips, one tick. Public so a test can drive it
     *  on a plain level. */
    public void serverStep() {
        boolean wet=isInWater();
        if(tickCount%10==0) rained=level().isRaining()&&level().canSeeSky(blockPosition());
        // Remember the dry arrival before normal water recovery erases it.
        boolean arrivedDry=MudskipperBath.arrivedDry(wet,wasWet,tickCount,moist);
        if(arrivedDry||bath.pending()) {
            boolean calm=wet&&isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&getScale()==1
                    &&work()==Work.IDLE&&!fleeing&&tickCount>=shyUntil&&hurtTime==0&&getTarget()==null
                    &&(tickCount%PLAYER_EVERY!=0||nearPlayer()==null)
                    &&(tickCount%SCAN_EVERY!=0||nearHunter()==null);
            boolean settled=calm&&getNavigation().isDone()&&!horizontalCollision
                    &&getDeltaMovement().lengthSqr()<.02*.02;
            byte event=bath.step(level(),level().getGameTime(),position(),arrivedDry,calm,settled);
            if(event!=0)level().broadcastEntityEvent(this,event);
        }
        moist=moistStep(moist,wet,rained);
        byte pct=(byte)Math.round(moist*100F);
        if(pct!=entityData.get(MOIST)) entityData.set(MOIST,pct);
        if(moist>=.95F) wetBelow=rollWetBelow(random);
        if(moist<=0F&&!wet) {
            if(dryHurts(moist,++dry)&&level() instanceof ServerLevel server) {dry=0;hurtServer(server,damageSources().dryOut(),1F);}
        } else dry=0;
        if(wet&&!wasWet&&fleeing) {
            fleeing=false;
            var sound=plopSound();
            if(sound!=null) playSound(sound,.3F,1.5F+random.nextFloat()*.3F);
        }
        wasWet=wet;
        // The skips of a flight: short hops along the way to the water, not a run.
        if(skipCool>0) skipCool--;
        else if(work()==Work.FLEE&&onGround()&&!wet&&!getNavigation().isDone()) {
            double yaw=Math.toRadians(getYRot());
            var v=getDeltaMovement();
            setDeltaMovement(v.x-Math.sin(yaw)*SKIP_FORWARD,SKIP_UP,v.z+Math.cos(yaw)*SKIP_FORWARD);
            skipCool=SKIP_EVERY;
        }
    }
    @Override public void handleEntityEvent(byte event) {
        if(event==MudskipperBath.START) {
            bathStart=tickCount;
            bathEnd=-1;
        } else if(event==MudskipperBath.STOP)bathEnd=tickCount;
        else super.handleEntityEvent(event);
    }

    public float bathDip(float partial) {
        if(bathStart<0)return 0;
        return bathDip(tickCount-bathStart+partial,bathEnd<0?0:tickCount-bathEnd+partial);
    }

    /** Zero time since stop also denotes an uninterrupted roll. */
    public static float bathDip(float age,float sinceStop) {
        float phase=age/BATH_TICKS;
        if(phase<=0||phase>=1)return 0;
        float dip=net.minecraft.util.Mth.sin(phase*net.minecraft.util.Mth.PI);
        float release=Math.clamp(1-sinceStop/4F,0,1);
        return dip*dip*release;
    }

    /** The client eases the shows so the dorsal lifts and the hops land rather than snap. */
    private void ease() {
        hopO=hop;dorsalO=dorsal;fleeO=flee;crutchO=crutch;
        var w=work();
        hop+=Math.clamp((!onGround()&&!isInWater()?1F:0F)-hop,-.25F,.5F);
        dorsal+=Math.clamp((male()&&w==Work.DISPLAY?1F:0F)-dorsal,-.1F,.2F);
        flee+=Math.clamp((w==Work.FLEE?1F:0F)-flee,-.1F,.4F);
        double dx=getX()-xo,dz=getZ()-zo;
        crutch=(crutch+(float)Math.sqrt(dx*dx+dz*dz)*2.2F)%1F;
        moistClient=entityData.get(MOIST)/100F;
        boolean wet=isInWater(),air=!onGround()&&!wet;
        displayT=w==Work.DISPLAY?displayT+1:0;
        peckAge=w==Work.PECK?Math.min(peckAge+1,MudskipperPeck.PAIR+1):0;
        peckT=peckFrame(peckAge);
        if(air) {
            if(airT==0) hopTotal=(int)Math.clamp(Math.round(getDeltaMovement().y/.04D),4L,14L);
            airT++;landLeft=0;
        } else {
            if(airT>0) landLeft=LAND_TICKS;else if(landLeft>0) landLeft--;
            airT=0;
        }
        if(wet&&!wetC&&tickCount>5) slideT=1;else if(slideT>0) slideT=slideT>=SLIDE_TICKS?0:slideT+1;
        wetC=wet;
        swimEO=swimE;beatO=beat;
        swimE+=(swim()-swimE)*.25F;
        beat+=.2F+.7F*swimE;
    }

    // ---------------------------------------------------------------- saving

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("FromBucket",fromBucket);
        if(entityData.get(CAPTURED_SEX)!=0) output.putByte("CapturedSex",entityData.get(CAPTURED_SEX));
        output.putFloat("Moist",moist);
        mind().save(output);
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        freshCoat = false;
        super.readAdditionalSaveData(input);
        fromBucket=input.getBooleanOr("FromBucket",false);
        entityData.set(CAPTURED_SEX,input.getByteOr("CapturedSex",(byte)0));
        moist=Math.clamp(input.getFloatOr("Moist",1F),0F,1F);
        mind().load(input);
    }
}
