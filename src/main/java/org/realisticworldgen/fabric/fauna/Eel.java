package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.RiverFlow;
import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;

import java.util.List;
import java.util.function.Predicate;

/** SMALL FAUNA 2.12 (SF-12). THE EEL: a long snake-like fish of rivers, lakes and ponds, 22 texels and a hitbox of .9 x .2.
 *
 *  <ul>
 *  <li><b>DAY.</b> It hides: it swims to the nearest soft bed (sand, gravel, mud, clay, dirt) or the nearest stone to lie under
 *      within {@link EelRules#HIDE_RADIUS} blocks (one scan every {@link EelRules#HIDE_SCAN_EVERY} ticks, {@link EelRules#findHide})
 *      and BURIES itself there: {@link #buried()} rises 0 to 1 over {@link EelRules#BURY_TICKS} ticks and only the head shows.</li>
 *  <li><b>CURRENT.</b> On entering a soft bed it can turn upstream during the first half of burial.
 *      One current sample, then local clearance checks every five turning ticks. No sampling while buried.</li>
 *  <li><b>NIGHT.</b> It comes up and swims a slow sine along the bed ({@link #NIGHT_SPEED}); {@link SnapPreyGoal} on crayfish,
 *      shrimp, minnow and sculpin (the food web's row for the eel, nothing else).</li>
 *  <li><b>CROSSING.</b> On a night with rain at its water, one night in three per eel ({@link EelRules#crossesTonight}), if the
 *      search {@link EelRules#plan} finds another water body within {@link EelRules#CROSS_STEPS} steps over grass, dirt, mud,
 *      moss or podzol, it leaves the water and slithers across at {@link EelRules#CROSS_SPEED} a tick: a slither sound and a
 *      wet trail of two DRIPPING_WATER drops every {@link EelRules#SLITHER_EVERY} ticks. It does not flop while crossing
 *      ({@link #aiStep} clears the collision flag {@code AbstractFish}'s flop reads) and only loses air once the rain has stopped
 *      for {@link EelRules#AIR_GRACE} ticks ({@link #handleAirSupply}). With no path it stays in the water.</li>
 *  </ul>
 *  The design's NOT VERIFIED (that {@code AbstractFish}'s flop and air rules override cleanly in 26.3) is verified with javap:
 *  the flop is gated on {@code !isInWater() && onGround() && verticalCollision} (a public field, read at the top of
 *  {@code aiStep}) and {@code WaterAnimal.handleAirSupply} is a protected method, so the eel stays an {@code AbstractFish}
 *  (the food web, the otter, the heron and the bucket all come with it). The crossing's walk is the eel's own arithmetic over
 *  the path of {@link EelRules#plan} rather than {@code AmphibiousPathNavigation}: no pathfinder, no navigation swap.
 *
 *  <h2>Cheap by construction</h2>
 *  No wander goal and no navigation: its motion is arithmetic on its own velocity in {@link #aiStep}. The block reads of a tick
 *  are the bed under it and one cell ahead (and three for the hiding test by day); the scans are the hide scan (day, once in 200
 *  ticks) and the crossing search (a rainy night with the roll, once in 1 200 ticks at worst). The only entity query is the snap
 *  goal's, every 20 ticks inside its reach box.
 *
 *  <h2>Render contract (2.3 and 2.12)</h2>
 *  {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()}, {@link #variant()}, and the three of its own:
 *  {@link #buried()} (0 afloat to 1 under the bed), {@link #wave()} (the sine phase, radians) and {@link #onLand()}. All of them
 *  are eased on the client from the synchronised bury counter and mode. */
public final class Eel extends AbstractFish implements Mind.Holder,SmallFauna {
    /** What it is doing: lying on the bed (buried when the bed or a stone allows), swimming at night, going to a hiding place,
     *  crossing land, or getting away. */
    public enum Mode {REST,ROAM,HIDE,CROSS,FLEE}
    static final EntityDataAccessor<Integer> BURY=SynchedEntityData.defineId(Eel.class,EntityDataSerializers.INT);
    static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(Eel.class,EntityDataSerializers.BYTE);

    public static final double MAX_HEALTH=6D;
    /** Blocks a tick: the slow night swim; going to a hiding place; a flight. */
    public static final double NIGHT_SPEED=.05D,HIDE_SPEED=.06D,FLEE_SPEED=.12D;
    /** The sine of the night swim: the sway of the heading (radians) and the phase's step a tick. */
    public static final double SWAY=.55D;
    public static final float WAVE_STEP=.22F;
    /** How close (blocks) to the hiding place it must be to go down, and how near the bed (blocks) it lies. */
    public static final double ARRIVE=.3D,SETTLE_GAP=.4D;
    /** The gap it keeps over the bed, and the largest vertical step a tick (up, down). */
    public static final double HOVER=.05D,CLIMB=.1D,SINK=.06D;
    /** The upward speed of a leap out of the water or up a one-block step on land. */
    public static final double LEAP=.45D;
    /** The downward speed with which it slips into its pond from the edge. */
    public static final double DROP_IN=.12D;
    /** A roam leg is this many ticks before it turns a little; a turn is this many degrees at most. */
    public static final int LEG_MIN=60,LEG_MAX=160;
    public static final double TURN_MAX_DEGREES=60D;
    /** Ticks without progress before it gives up a hiding place or a way point. */
    public static final int STUCK_LIMIT=60;
    public static final int REPLANS=2;
    /** A flight from an otter, a heron or a bear: ticks. */
    public static final int FLEE_FOR=20;
    /** Its snap: reach in blocks and the rest after a lunge or a meal, in ticks. */
    public static final double SNAP_REACH=1.2D;
    public static final int SNAP_MIN=1200,SNAP_MAX=2400;
    /** How far under it the bed search goes, and how far up the column ahead it looks for water over a wall (blocks). */
    public static final int BED_REACH=8,CLIMB_REACH=10;
    /** A way point is reached within this horizontal distance (blocks). */
    public static final double WAYPOINT=.35D;

    private boolean stocked;
    private Mind mind;
    private int fleeing,legLeft,stuck,pathIndex,replans;
    private double headingX=1,headingZ,fleeX=1,fleeZ,lastGap=Double.MAX_VALUE;
    private float phase;
    private BlockPos hide;
    private EelSettle settling;
    private long nextTurn;
    private long nextHideScan,nextCross,nextSlither,crossedDay=Long.MIN_VALUE;
    /** The game tick it was last rained on out of the water: air is kept for {@link EelRules#AIR_GRACE} after. */
    private long lastRain=Long.MIN_VALUE/2;
    private List<EelRules.Step> path;
    /** True while the snap goal is lunging: nothing else moves it. */
    private boolean lunging;
    /** Whether it is raining at a cell (the level's own test; a test replaces it, the plain level has no weather). */
    Predicate<BlockPos> rain=pos->level().isRainingAt(pos);
    /** Counters a test reads: hide scans, crossing searches, slithers. */
    public int scans,plans,slithers;
    /** Client only, eased with the previous tick's value: the render contract. */
    public float buried,buriedO,swim,swimO,flee,fleeO,wave,waveO,land,landO;

    public Eel(EntityType<? extends Eel> type,Level level) {
        super(type,level);
        double angle=random.nextDouble()*Math.PI*2;
        headingX=Math.cos(angle);headingZ=Math.sin(angle);
        legLeft=LEG_MIN+random.nextInt(LEG_MAX-LEG_MIN+1);
        phase=random.nextFloat()*Mth.TWO_PI;
    }
    public static AttributeSupplier.Builder createAttributes() {
        return AbstractFish.createAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.EEL,random);return mind;}
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked eel is never written to a chunk (it despawns behind the player like a fish); a bucketed or named one is. */
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}

    /** The snap goal: only on its night swim (not buried, not crossing, not fleeing), and it tells the body not to move on its own
     *  while it lunges. */
    private final class Hunt extends SnapPreyGoal {
        Hunt(Eel mob) {super(mob,e->true,SNAP_REACH,SNAP_MIN,SNAP_MAX,true);}
        @Override public boolean canUse() {return hunting()&&super.canUse();}
        @Override public void start() {lunging=true;super.start();}
        @Override public void stop() {lunging=false;super.stop();}
    }
    /** No wander, no panic, no avoid goal: everything but the snap is arithmetic in {@link #aiStep}. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new Hunt(this));
    }
    /** Its goals (a test counts them and finds the snap). */
    java.util.Set<WrappedGoal> goals() {return goalSelector.getAvailableGoals();}
    /** Whether the snap may start: it is swimming its night swim. */
    boolean hunting() {return mode()==Mode.ROAM&&!lunging;}

    // ---------------------------------------------------------------- sounds (SF-22 points the slither at eel.slither)

    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.EEL_FLOP;}
    @Override protected SoundEvent getSwimSound() {return SoundEvents.FISH_SWIM;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.EEL_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.EEL_DEATH;}
    /** Hook: the wet slither on grass, land only. {@code eel.slither}. */
    protected SoundEvent slitherSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("eel","slither");}
    @Override public int getMaxSpawnClusterSize() {return 1;}

    /** Where an eel may be PLACED outside the stock: an egg, a command, a bucket anywhere in water; the stock has its own rules
     *  (the table row) and the vanilla spawner never rolls for it (no biome lists it). */
    public static boolean checkSpawnRules(EntityType<Eel> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- bucket

    @Override public net.minecraft.world.item.ItemStack getBucketItemStack() {
        return new net.minecraft.world.item.ItemStack(EelContent.BUCKET_OF_EEL);
    }

    // ---------------------------------------------------------------- state (synchronised)

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(BURY,0);
        data.define(MODE,(byte)Mode.ROAM.ordinal());
    }
    /** 0 afloat to {@link EelRules#BURY_TICKS} buried. */
    public int bury() {return entityData.get(BURY);}
    void setBury(int bury) {if(bury!=bury()) entityData.set(BURY,bury);}
    public Mode mode() {return Mode.values()[Math.clamp(entityData.get(MODE),(byte)0,(byte)(Mode.values().length-1))];}
    void setMode(Mode mode) {if(mode()!=mode) entityData.set(MODE,(byte)mode.ordinal());}
    public boolean isBuried() {return bury()>=EelRules.BURY_TICKS;}
    /** Crossing land (the synchronised mode, so the client knows it too). */
    public boolean crossing() {return mode()==Mode.CROSS;}
    /** Where the hide scan sent it (the water cell over the bed), or null. */
    BlockPos hidingPlace() {return hide;}
    /** The crossing path in progress, or null. */
    List<EelRules.Step> path() {return path;}

    // ---------------------------------------------------------------- the render contract (2.3, 2.12)

    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFFL)/65535F;}
    public boolean inWater() {return isInWater();}
    public int variant() {return 0;}
    public float swim() {return swim;}
    public float flee() {return flee;}
    /** 0 afloat to 1 under the bed (only the head shows). */
    public float buried() {return buried;}
    public float buried(float partial) {return Mth.lerp(partial,buriedO,buried);}
    /** The sine phase of the body's wave, radians (slow when buried, quick while it slithers). */
    public float wave() {return wave;}
    public float wave(float partial) {return Mth.lerp(partial,waveO,wave);}
    /** Out of the water, slithering. */
    public boolean onLand() {return crossing()&&!isInWater();}
    /** 0 in the water to 1 slithering on land, eased on the client so the S and the fin change shape over about seven ticks, not in one frame. */
    public float land(float partial) {return Mth.lerp(partial,landO,land);}

    // ---------------------------------------------------------------- pure rules (the tests read these)

    /** The vertical velocity that reaches {@code want} from {@code y}: eased, climbing at most {@link #CLIMB}, sinking at most {@link #SINK}. */
    public static double vertical(double want,double y) {return Math.clamp((want-y)*.35,-SINK,CLIMB);}
    /** The bury counter one tick on: up while it lies in a hiding place, down {@link EelRules#UNBURY_STEP} a tick once it is up. */
    public static int buryStep(int bury,boolean burying) {
        return burying?Math.min(EelRules.BURY_TICKS,bury+1):Math.max(0,bury-EelRules.UNBURY_STEP);
    }
    /** How fast the body's wave runs (radians a tick) in a mode, buried to what degree. */
    public static float waveRate(Mode mode,float buried) {
        return switch(mode) {
            case ROAM->WAVE_STEP;
            case HIDE->.15F;
            case CROSS->.35F;
            case FLEE->.5F;
            case REST->Mth.lerp(buried,.1F,.02F);
        };
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        // AbstractFish flops out of the water when it stands on the ground with a vertical collision; a crossing eel does not.
        if(crossing()&&!isInWater()) verticalCollision=false;
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        serverStep();
    }

    /** Only loses air once the rain has stopped for {@link EelRules#AIR_GRACE} ticks while it crosses (design 2.12). */
    @Override protected void handleAirSupply(ServerLevel level,int air) {
        if(holdsBreath(level.getGameTime())) {setAirSupply(getMaxAirSupply());return;}
        super.handleAirSupply(level,air);
    }
    /** Whether an eel out of the water keeps its air this tick. */
    boolean holdsBreath(long now) {return !isInWater()&&EelRules.keepsAir(crossing(),now-lastRain);}

    /** What an eel does each server tick after vanilla's own step. Package-private so a test drives it on the plain test level,
     *  which is no {@code ServerLevel} and so cannot run {@code Mob.serverAiStep}. */
    void serverStep() {
        long now=level().getGameTime();
        if(settling!=null&&(path!=null||!isInWater()||lunging||now-settling.start()!=bury()))settling=null;
        if(path!=null) {crossStep(now);return;}
        if(!isInWater()) return;
        mind().tick(this);
        if(lunging) return;
        if(fleeing==0&&mind().fear()>=.8F&&mind().threatAt() instanceof Vec3 at) {
            double dx=getX()-at.x,dz=getZ()-at.z,d=Math.sqrt(dx*dx+dz*dz);
            if(d<mind().flightFrom(this,mind().threat())*1.2) {
                if(d<1e-3) {dx=fleeX;dz=fleeZ;d=1;}
                fleeX=dx/d;fleeZ=dz/d;
                fleeing=FLEE_FOR;
            }
        }
        if(fleeing>0) {settling=null;fleeStep();return;}
        if(EelRules.night(level().getDefaultClockTime())) {
            settling=null;
            if(maybeCross(now)) {crossStep(now);return;}
            roam();
        } else day(now);
    }

    private void fleeStep() {
        fleeing--;
        setMode(Mode.FLEE);
        setBury(buryStep(bury(),false));
        hide=null;
        double ease=Math.max(.3,fleeing/(double)FLEE_FOR);
        phase+=waveRate(Mode.FLEE,0);
        setDeltaMovement(fleeX*FLEE_SPEED*ease,vertical(want(bedTop(getX(),getZ())),getY()),fleeZ*FLEE_SPEED*ease);
        headingX=fleeX;headingZ=fleeZ;
        face(0);
    }

    // ---------------------------------------------------------------- DAY: hide and bury

    private void day(long now) {
        double bedHere=bedTop(getX(),getZ());
        boolean onBed=!Double.isNaN(bedHere)&&getY()-bedHere<=SETTLE_GAP+.1;
        if(EelRules.hideAt(level(),blockPosition())) {
            if(onBed||onGround()) rest(true,bedHere); else sinkDown();
            return;
        }
        settling=null;
        if(now>=nextHideScan) {
            nextHideScan=now+EelRules.HIDE_SCAN_EVERY;
            scans++;
            var found=EelRules.findHide(level(),blockPosition());
            hide=found==null?null:found.pos();
            stuck=0;lastGap=Double.MAX_VALUE;
        }
        if(hide==null) {rest(false,bedHere);return;}
        double dx=hide.getX()+.5-getX(),dz=hide.getZ()+.5-getZ(),d=Math.sqrt(dx*dx+dz*dz);
        if(stuck>=STUCK_LIMIT) {hide=null;rest(false,bedHere);return;}
        if(d<=ARRIVE) {sinkDown();return;}
        setMode(Mode.HIDE);
        setBury(buryStep(bury(),false));
        headingX=dx/d;headingZ=dz/d;
        stuck=d<lastGap-.005?Math.max(0,stuck-1):stuck+1;
        lastGap=d;
        phase+=waveRate(Mode.HIDE,0);
        swimAlong(HIDE_SPEED,Math.sin(phase)*SWAY*.5,false);
    }

    /** Down onto the bed over the hiding place. */
    private void sinkDown() {
        settling=null;
        setMode(Mode.HIDE);
        setBury(buryStep(bury(),false));
        var v=getDeltaMovement();
        setDeltaMovement(v.x*.5,-SINK,v.z*.5);
    }

    /** Lying still on the bed; buried when {@code hidden} (a soft bed or a roof), else just lying where it is. */
    private void rest(boolean hidden,double bedHere) {
        setMode(Mode.REST);
        boolean down=onGround()||!Double.isNaN(bedHere)&&getY()-bedHere<=SETTLE_GAP+.1;
        setBury(buryStep(bury(),hidden&&down));
        if(hidden&&down&&(bury()==1||settling!=null))faceCurrent();
        else settling=null;
        var v=getDeltaMovement();
        setDeltaMovement(v.x*.5,down?Math.min(v.y,0)-.01:-SINK,v.z*.5);
    }

    /** Turn before the body disappears. Leave the night swim pointing the way
     * the visible head was facing, without changing the animal's velocity. */
    private void faceCurrent() {
        if(isNoAi()||!isAlive()||isPassenger()||isVehicle()||isLeashed()||hurtTime>0||mind().fear()>=.8F
                ||!getNavigation().isDone()||getMoveControl().hasWanted()||getDeltaMovement().horizontalDistanceSqr()>.01) {
            settling=null;return;
        }
        long now=level().getGameTime();
        if(EelSettle.due(bury(),now,nextTurn)) {
            nextTurn=now+EelSettle.RETRY;
            settling=EelSettle.begin(level(),position(),getYRot(),now,RiverFlow::velocity);
        } else if(settling!=null&&!settling.valid(level(),position(),now,bury()))settling=null;
        if(settling==null)return;
        float yaw=settling.yaw(bury());
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        aim(Math.toRadians(yaw+90));
        if(bury()>=EelSettle.TURN)settling=null;
    }

    // ---------------------------------------------------------------- NIGHT: the slow sine swim

    private void roam() {
        setMode(Mode.ROAM);
        setBury(buryStep(bury(),false));
        hide=null;stuck=0;lastGap=Double.MAX_VALUE;
        if(--legLeft<=0) {
            legLeft=LEG_MIN+random.nextInt(LEG_MAX-LEG_MIN+1);
            turn((random.nextDouble()*2-1)*Math.toRadians(TURN_MAX_DEGREES));
        }
        phase+=waveRate(Mode.ROAM,0);
        swimAlong(NIGHT_SPEED,Math.sin(phase)*SWAY,true);
    }

    /** Along the heading (swayed by {@code sway} radians) at {@code speed}, hugging the bed (it climbs a step it sees one cell ahead). */
    private void swimAlong(double speed,double sway,boolean avoidShores) {
        if(avoidShores&&(tickCount+getId())%3==0&&blockedAhead()) turn(Math.PI/2+random.nextDouble()*Math.PI/2*(random.nextBoolean()?1:-1));
        double here=bedTop(getX(),getZ()),ahead=bedTop(getX()+headingX*.9,getZ()+headingZ*.9);
        double bed=Double.isNaN(here)?ahead:Double.isNaN(ahead)?here:Math.max(here,ahead);
        double a=Math.atan2(headingZ,headingX)+sway;
        setDeltaMovement(Math.cos(a)*speed,vertical(want(bed),getY()),Math.sin(a)*speed);
        face(sway);
    }
    /** The height it wants over a bed whose top is {@code bed}; with no bed in reach it sinks. */
    private double want(double bed) {return Double.isNaN(bed)?getY()-1:bed+HOVER;}

    /** Heading in radians, retained for the next night swim. */
    void aim(double radians) {headingX=Math.cos(radians);headingZ=Math.sin(radians);}
    private void turn(double radians) {
        double a=Math.atan2(headingZ,headingX)+radians;
        headingX=Math.cos(a);headingZ=Math.sin(a);
    }
    /** Whether the way ahead is shut: a shore (no water in the column ahead within {@link #CLIMB_REACH} blocks above its height). */
    private boolean blockedAhead() {
        double reach=.8+getBbWidth()*.5;
        var m=BlockPos.containing(getX()+headingX*reach,getY()+.1,getZ()+headingZ*reach).mutable();
        for(int k=0;k<=CLIMB_REACH;k++) {
            if(level().getFluidState(m).is(FluidTags.WATER)) return false;
            m.move(Direction.UP);
        }
        return true;
    }
    /** The top of the first collidable block under (x, z) within {@link #BED_REACH} of its own height, or NaN. */
    private double bedTop(double x,double z) {
        var m=BlockPos.containing(x,getY()+.6,z).mutable();
        for(int i=0;i<=BED_REACH;i++) {
            var state=level().getBlockState(m);
            var shape=state.getCollisionShape(level(),m);
            if(!shape.isEmpty()) return m.getY()+shape.max(Direction.Axis.Y);
            m.move(Direction.DOWN);
        }
        return Double.NaN;
    }
    private void face(double sway) {
        float yaw=(float)(Mth.atan2(headingZ,headingX)*Mth.RAD_TO_DEG+sway*Mth.RAD_TO_DEG)-90;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
    }

    // ---------------------------------------------------------------- CROSSING

    /** The top water cell of its column (the surface the rain falls on), at most 24 cells up. */
    private BlockPos waterTop() {
        var m=blockPosition().mutable();
        for(int i=0;i<24&&level().getFluidState(m.above()).is(FluidTags.WATER);i++) m.move(Direction.UP);
        return m.immutable();
    }

    /** Starts a crossing when every rule holds: night, the roll of this night, rain at its water, a path. Checks at most once in
     *  {@link EelRules#CROSS_CHECK_EVERY} ticks; a search that finds no path rests {@link EelRules#CROSS_RETRY} ticks. */
    private boolean maybeCross(long now) {
        if(now<nextCross) return false;
        nextCross=now+EelRules.CROSS_CHECK_EVERY;
        long day=EelRules.dayIndex(level().getDefaultClockTime());
        if(crossedDay==day||!EelRules.crossesTonight(getUUID().getLeastSignificantBits(),day)) return false;
        var top=waterTop();
        if(!rain.test(top)) return false;
        plans++;
        var plan=EelRules.plan(new EelRules.LevelSurface(level(),top.getY()),Mth.floor(getX()),Mth.floor(getZ()),false);
        if(plan==null) {nextCross=now+EelRules.CROSS_RETRY;return false;}
        crossedDay=day;
        lastRain=now;
        begin(plan);
        return true;
    }
    private void begin(List<EelRules.Step> plan) {
        path=plan;pathIndex=0;stuck=0;lastGap=Double.MAX_VALUE;
        hide=null;
        setMode(Mode.CROSS);
        setBury(0);
    }
    /** Ends a crossing (arrived, or given up): back to its night swim. */
    private void endCross(long now,boolean arrived) {
        path=null;pathIndex=0;replans=0;stuck=0;lastGap=Double.MAX_VALUE;
        if(!arrived) nextCross=now+EelRules.CROSS_RETRY;
        setMode(Mode.ROAM);
    }

    /** The height it stands at for a way point: just under the surface in water, on the ground's top on land. */
    private static double standY(EelRules.Step step) {
        return step.kind()==EelRules.Kind.WATER?step.level()-.15:step.level();
    }

    private void crossStep(long now) {
        if(tickCount%10==0&&rain.test(blockPosition())) lastRain=now;
        if(pathIndex>=path.size()) {endCross(now,true);return;}
        var wp=path.get(pathIndex);
        double dx=wp.x()+.5-getX(),dz=wp.z()+.5-getZ(),d=Math.sqrt(dx*dx+dz*dz);
        double gapY=Math.abs(getY()-standY(wp));
        // a way point on land, and the last one in the water before it, are reached only at their height; the rest it rises through
        boolean needsHeight=wp.kind()==EelRules.Kind.LAND||pathIndex+1<path.size()&&path.get(pathIndex+1).kind()==EelRules.Kind.LAND;
        // the last way point is the pond: the crossing ends only once the body is really in the water, not hanging over its edge
        boolean inPond=pathIndex+1<path.size()||wp.kind()!=EelRules.Kind.WATER||isInWater();
        if(d<=WAYPOINT&&(!needsHeight||gapY<=1.3)&&inPond) {
            pathIndex++;stuck=0;lastGap=Double.MAX_VALUE;
            if(pathIndex>=path.size()) endCross(now,true);
            return;
        }
        // on the lip of its pond it keeps its heading rather than turning back over the bank (a body that turns steps up onto it)
        if(d>1e-3&&(d>.1||inPond)) {headingX=dx/d;headingZ=dz/d;}
        // progress is nearer in the plane or nearer in height (it rises through the water at a way point)
        double gap=d+gapY;
        stuck=gap<lastGap-.004?0:stuck+1;
        lastGap=gap;
        if(stuck>STUCK_LIMIT) {replan(now);return;}
        phase+=waveRate(Mode.CROSS,0);
        // it does not stop short on the lip of the pond: a body .9 wide still rests on the bank until its centre is over the water
        double speed=d>.1||!inPond?EelRules.CROSS_SPEED:0;
        var v=getDeltaMovement();
        if(isInWater()) {
            double vy=vertical(standY(wp)+.1,getY());
            // at the surface under a bank that is a block higher: one leap out onto it (a step of 0.6 is all the body climbs)
            if(wp.kind()==EelRules.Kind.LAND&&wp.level()>getY()+.45&&getY()>=wp.level()-1.25) vy=LEAP;
            setDeltaMovement(headingX*speed,vy,headingZ*speed);
        } else {
            double vy=v.y;
            if(onGround()&&wp.level()>getY()+.45) vy=LEAP;
            // over its pond's edge with nothing under it: it slips in (a fish out of the water has almost no weight of its own)
            else if(wp.kind()==EelRules.Kind.WATER&&getY()>standY(wp)+.05) vy=Math.min(vy,-DROP_IN);
            setDeltaMovement(headingX*speed,vy,headingZ*speed);
            if(now>=nextSlither) {nextSlither=now+EelRules.SLITHER_EVERY;slither();}
        }
        face(Math.sin(phase)*.3);
    }
    /** Stuck on the way: look again from here (twice at most), otherwise give up. */
    private void replan(long now) {
        if(replans++>=REPLANS) {endCross(now,false);return;}
        var fresh=EelRules.plan(new EelRules.LevelSurface(level(),Mth.floor(getY())),Mth.floor(getX()),Mth.floor(getZ()),!isInWater());
        plans++;
        if(fresh==null) {endCross(now,false);return;}
        path=fresh;pathIndex=0;stuck=0;lastGap=Double.MAX_VALUE;
    }
    /** A slither: the (hook) sound and a wet trail of two drops. */
    void slither() {
        slithers++;
        var sound=slitherSound();
        if(sound!=null) playSound(sound,.4F,.9F+random.nextFloat()*.3F);
        if(level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.DRIPPING_WATER,getX(),getY()+.1,getZ(),EelRules.TRAIL_DROPS,.1,0,.1,0);
        }
    }

    /** The client eases the contract rather than switching it, so it buries itself and comes up instead of snapping. */
    private void ease() {
        buriedO=buried;swimO=swim;fleeO=flee;waveO=wave;landO=land;
        buried=Math.clamp(bury()/(float)EelRules.BURY_TICKS,0,1);
        var mode=mode();
        swim=Math.clamp(swim+Math.clamp((mode==Mode.REST?0F:1F)-swim,-.1F,.1F),0,1);
        flee=Math.clamp(flee+Math.clamp((mode==Mode.FLEE?1F:0F)-flee,-.3F,.3F),0,1);
        wave+=waveRate(mode,buried);
        land=Math.clamp(land+Math.clamp((onLand()?1F:0F)-land,-.15F,.15F),0,1);
    }
}
