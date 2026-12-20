package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.fish.AbstractSchoolingFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;

/** SMALL FAUNA 2.7 (SF-7). The YELLOW PERCH: a gold-yellow fish with dark vertical bars and orange lower fins, in schools in
 *  lakes and ponds, mid-water by day, resting near the bottom at night.
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li><b>Schools</b> the vanilla way ({@link AbstractSchoolingFish}), at most {@link #SCHOOL_MAX} to a school.</li>
 *  <li><b>Rests at night</b> ({@link #rest}): after dark the school settles to within one block of the bed and slows to 30 % of
 *      its speed ({@link #speedFactor}, applied to the movement-speed attribute); by day it swims at mid-water as any vanilla fish. A perch that is alarmed (hurt, or a
 *      player within {@link #ALARM_RANGE}) wakes at once, so a night rest never pins it under a net.</li>
 *  <li><b>Snaps</b> at minnows and shrimp it passes within two blocks, chase allowed ({@link SnapPreyGoal}: lunge, long cooldown).</li>
 *  <li><b>Raises its spiny dorsal</b> when alarmed ({@link #dorsal}), for the look to draw.</li>
 *  </ul>
 *
 *  <h2>Bounded by construction</h2>
 *  No entity query of its own except {@link SnapPreyGoal}'s (a 20 tick scan inside a box the size of its reach). Its two reads
 *  are the nearest player (every {@link #ALARM_LOOK} ticks, the level's own short player list) and the bed under it (a column
 *  walk of at most {@link #BED_SCAN} cells, every {@link #BED_LOOK} ticks, only while it rests). A stocked perch is never
 *  saved and despawns like any fish ({@link SmallFauna}); a bucketed one stays.
 *
 *  <h2>The render contract (2.3 + 2.7)</h2>
 *  {@link #individual}, {@link #inWater()} (vanilla), {@link #swim}, {@link #flee}, {@link #variant} (always 0), {@link #rest}
 *  (night 0..1, eased) and {@link #dorsal} (0..1, eased). The temporary renderer draws vanilla's cod model; the look reads these. */
public final class YellowPerch extends AbstractSchoolingFish implements SmallFauna {
    /** The largest school (the card: vanilla's cod school is 5). */
    public static final int SCHOOL_MAX=8;
    /** How near the bed a resting perch lies (blocks above the bed's top surface, to its feet), and where it aims. */
    public static final double BAND=1.0D,REST_HEIGHT=.35D,DEADBAND=.30D;
    /** The most a rest nudges its height in a tick, and how hard it leans toward the resting height. */
    public static final double PULL_MAX=.05D,PULL_GAIN=.12D;
    /** Resting swims at this share of its day speed. */
    public static final double REST_SPEED=.30D;
    /** Ticks a full change into or out of rest takes (4 s), and the steps the synced value is cut into. */
    public static final int REST_TICKS=80,REST_STEPS=20;
    /** Ticks between looks at the clock, at the bed, and at the nearest player. */
    public static final int CLOCK_LOOK=20,BED_LOOK=10,ALARM_LOOK=20;
    /** The cells a bed search walks down, the player distance that alarms it, and how long an alarm lasts (ticks). */
    public static final int BED_SCAN=24,ALARM_FOR=60;
    public static final double ALARM_RANGE=5.0D;
    /** The reach of its snap at a minnow or a shrimp (blocks) and the cooldown between meals (ticks). */
    public static final double SNAP_REACH=2.0D;
    public static final int SNAP_COOLDOWN_MIN=1200,SNAP_COOLDOWN_MAX=2400;

    private static final EntityDataAccessor<Byte> REST=SynchedEntityData.defineId(YellowPerch.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> ALARMED=SynchedEntityData.defineId(YellowPerch.class,EntityDataSerializers.BOOLEAN);

    private boolean stocked;
    /** Server truth: how far into the night rest it is, 0 to 1. */
    private float restNow;
    private boolean night;
    private int alarm;
    private double bedTop=Double.NaN;
    /** Client only: the eased rest and dorsal, now and last tick, and the flee burst. */
    public float rest,restO,dorsal,dorsalO,flee;

    public YellowPerch(EntityType<? extends YellowPerch> type,Level level) {super(type,level);}

    public static AttributeSupplier.Builder createAttributes() {return AbstractFish.createAttributes();}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** Whether the clock is dark by the same split the whole program uses. */
    public static boolean isNight(long clock) {return SmallFaunaStock.Rules.night(clock);}
    /** One tick of easing the rest toward 1 (night, calm, in water) or 0, a full change in {@link #REST_TICKS}. */
    public static float easeRest(float rest,boolean wantRest) {
        float target=wantRest?1F:0F,step=1F/REST_TICKS;
        return Math.clamp(target,rest-step,rest+step);
    }
    /** The share of its day speed it swims at while resting: 1 awake, {@link #REST_SPEED} fully asleep. */
    public static double speedFactor(float rest) {return 1D-(1D-REST_SPEED)*Math.clamp(rest,0F,1F);}
    /** The vertical nudge of a tick that settles a resting perch toward {@link #REST_HEIGHT} above the bed's top surface:
     *  nothing awake, nothing without a bed (NaN), nothing inside the dead band round the resting height. */
    public static double pull(double y,double bedTop,float rest) {
        if(rest<=0F||Double.isNaN(bedTop)) return 0D;
        double want=bedTop+REST_HEIGHT,d=want-y;
        if(Math.abs(d)<=DEADBAND) return 0D;
        return Math.clamp(d*PULL_GAIN,-PULL_MAX,PULL_MAX)*rest;
    }
    /** The synced step of a rest value, and back. */
    public static byte pack(float rest) {return (byte)Math.round(Math.clamp(rest,0F,1F)*REST_STEPS);}
    public static float unpack(byte step) {return Math.clamp(step,(byte)0,(byte)REST_STEPS)/(float)REST_STEPS;}
    /** Whether a perch rests now: dark, in water, and not alarmed. */
    public static boolean wantsRest(boolean night,boolean inWater,boolean alarmed) {return night&&inWater&&!alarmed;}
    /** Whether a player at {@code distance} alarms it. */
    public static boolean alarms(double distance) {return distance<=ALARM_RANGE;}

    // ---------------------------------------------------------------- the animal

    @Override public int getMaxSchoolSize() {return SCHOOL_MAX;}
    // Removal can bypass the vanilla follow goal's stop, leaving a live leader permanently full.
    @Override public void onRemoval(RemovalReason reason) {
        if(isFollower()) stopFollowing();
        super.onRemoval(reason);
    }
    @Override public boolean checkSpawnRules(LevelAccessor level,EntitySpawnReason reason) {
        return super.checkSpawnRules(level,reason)&&(!(level instanceof ServerLevel server)
                ||!SchoolingWater.vanilla(server,reason)||SchoolingWater.depth(server,blockPosition(),2,12));
    }

    @Override protected void registerGoals() {
        super.registerGoals();
        // A snap at a minnow or a shrimp swarm it passes; the table (FoodWeb) says what a perch eats, the goal is strict.
        goalSelector.addGoal(3,new SnapPreyGoal(this,e->true,SNAP_REACH,SNAP_COOLDOWN_MIN,SNAP_COOLDOWN_MAX,false));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(REST,(byte)0);
        data.define(ALARMED,false);
    }

    @Override public ItemStack getBucketItemStack() {return new ItemStack(SmallFaunaContent.BUCKET_OF_YELLOW_PERCH);}
    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.YELLOW_PERCH_FLOP;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.YELLOW_PERCH_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.YELLOW_PERCH_DEATH;}

    /** Where it may be put by an egg, a bucket or a command anywhere; by the world, only in water (the stock decides where). */
    public static boolean checkSpawnRules(EntityType<YellowPerch> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.BUCKET) return true;
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- SmallFauna

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked perch is never written to a chunk unless a bucket or a name tag asked it to stay. */
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }

    // ---------------------------------------------------------------- the render contract

    /** A stable 0..1 from the UUID, for asymmetry (bar spacing, fin tone). */
    public float individual() {
        return (float)((getUUID().getLeastSignificantBits()>>>8)&0xFF)/255F;
    }
    /** The look has one colour form. */
    public int variant() {return 0;}
    /** 0..1: how fast it is swimming now (a client estimate from how far it moved last tick). */
    public float swim() {
        double dx=getX()-xo,dz=getZ()-zo;
        return Math.clamp((float)Math.sqrt(dx*dx+dz*dz)*8F,0F,1F);
    }
    /** Night rest, 0..1 (eased). */
    public float rest() {return level().isClientSide()?rest:restNow;}
    /** The spiny dorsal, 0..1: raised when alarmed (eased on the client). */
    public float dorsal() {return level().isClientSide()?dorsal:(alarm>0?1F:0F);}
    /** The 0..1 flee burst: the same alarm, a little quicker to rise. */
    public float flee() {return level().isClientSide()?flee:(alarm>0?1F:0F);}
    public boolean alarmed() {return entityData.get(ALARMED);}

    /** The movement-speed modifier that slows a resting perch. It scales the TARGET speed (the movement-speed attribute), not
     *  {@link #getSpeed}: vanilla's fish move control lerps the stored speed toward {@code speedModifier * attribute} each tick, so
     *  scaling getSpeed itself would sit inside that feedback loop and shrink the speed twice (about 5 % instead of 30 %). */
    public static final Identifier REST_SLOW_ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"yellow_perch_rest");
    /** The modifier amount (ADD_MULTIPLIED_TOTAL) that makes the attribute {@link #speedFactor} of its day value. */
    public static double slowAmount(float rest) {return speedFactor(rest)-1D;}
    /** Puts the rest slow on the movement-speed attribute for this packed rest step (removed when awake). */
    private void applyRestSlow(byte step) {
        var speed=getAttribute(Attributes.MOVEMENT_SPEED);
        if(speed==null) return;
        if(step<=0) {speed.removeModifier(REST_SLOW_ID);return;}
        speed.addOrUpdateTransientModifier(new AttributeModifier(REST_SLOW_ID,slowAmount(unpack(step)),AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        settleStep();
    }

    /** The server half of {@link #aiStep}: the clock, the alarm, the rest and the settling pull, one tick. Public so a test can
     *  drive it on a plain level (which cannot run a mob's whole server step). */
    public void settleStep() {
        long phase=tickCount+getId();
        // The clock, rarely: dark is a fact of minutes.
        if(phase%CLOCK_LOOK==0) night=isNight(level().getDefaultClockTime());
        // Alarm: hurt, or a player close by (the level's own player list, nearest within range, every ALARM_LOOK ticks).
        if(hurtTime>0) alarm=ALARM_FOR;
        else if(phase%ALARM_LOOK==0&&level().getNearestPlayer(getX(),getY(),getZ(),ALARM_RANGE,EntitySelector.NO_SPECTATORS)!=null) alarm=ALARM_FOR;
        else if(alarm>0) alarm--;
        boolean alarmed=alarm>0;
        if(alarmed!=entityData.get(ALARMED)) entityData.set(ALARMED,alarmed);
        // The rest, eased, and sent when its step changes.
        restNow=easeRest(restNow,wantsRest(night,isInWater(),alarmed));
        byte step=pack(restNow);
        if(step!=entityData.get(REST)) {entityData.set(REST,step);applyRestSlow(step);}
        if(restNow<=0F) {bedTop=Double.NaN;return;}
        // Settling: find the bed, then lean toward its resting height.
        if(Double.isNaN(bedTop)||phase%BED_LOOK==0) bedTop=bedTopUnder();
        double dy=pull(getY(),bedTop,restNow);
        if(dy!=0D) {
            var v=getDeltaMovement();
            setDeltaMovement(v.x,v.y+dy,v.z);
        }
    }

    /** The top surface of the bed under it: the first cell that is not water, walked down at most {@link #BED_SCAN} cells;
     *  NaN when the column is deeper than that (it then does not settle: a deep pool is not a pond). */
    private double bedTopUnder() {
        var cursor=blockPosition().mutable();
        for(int i=0;i<BED_SCAN;i++) {
            if(!level().getFluidState(cursor).is(FluidTags.WATER)) return cursor.getY()+1D;
            cursor.move(0,-1,0);
        }
        return Double.NaN;
    }

    /** The client eases the two shows so the dorsal lifts and the body settles rather than snapping. */
    private void ease() {
        restO=rest;dorsalO=dorsal;
        float wantRest=unpack(entityData.get(REST)),wantDorsal=entityData.get(ALARMED)?1F:0F;
        rest=Math.clamp(rest+Math.clamp(wantRest-rest,-1F/REST_TICKS,1F/REST_TICKS),0F,1F);
        dorsal=Math.clamp(dorsal+Math.clamp(wantDorsal-dorsal,-.2F,.2F),0F,1F);
        flee=Math.clamp(flee+Math.clamp(wantDorsal-flee,-.1F,.4F),0F,1F);
    }
}
