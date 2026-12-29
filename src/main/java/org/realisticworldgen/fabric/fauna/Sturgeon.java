package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BreachGoal;
import org.realisticworldgen.fabric.mob.LurkGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;
import org.realisticworldgen.fabric.mob.SturgeonRunGoal;
import org.realisticworldgen.fabric.mob.WildPrey;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** MORE FAUNA MF-B17 (design/more-fauna/sturgeon.md). THE STURGEON: a long armoured river fish, 24 units and a hitbox of .6 x .3 at
 *  scale 1, 1.1 to 1.7 m by the {@code SCALE} attribute, and 3 in 100 are old (2.4 to 3.0 m). It never attacks.
 *
 *  <ul>
 *  <li><b>DAY:</b> a deep hold. It lies in a cell within one of the depth of the deepest hole near it ({@link CatfishRules#deepest},
 *      one scan in 400 ticks) through {@link LurkGoal}, two to a cell (kind HOLD).</li>
 *  <li><b>NIGHT:</b> it swims about and sucks crayfish, shrimp swarms, pond snails and mussels off the bed ({@link SnapPreyGoal},
 *      bottom only). What it eats is the food web's row; it is sated 600 to 1200 ticks after a meal.</li>
 *  <li><b>SPRING:</b> where the salmon run, {@link SturgeonRunGoal}: push upstream, hold and roll in the fast water, drop back.</li>
 *  <li><b>ANY HOUR:</b> now and then it breaches ({@link BreachGoal}, the side landing): up, a turn in the air, a heavy splash.</li>
 *  </ul>
 *
 *  <h2>Cheap by construction</h2>
 *  Every scan is gated: the run's model question every 100 ticks, the deep hole every 400 and only by day, the ambush's box every 20
 *  ticks, the breach's one player query at most once in 600 ticks. No wander goal: the night swim is vanilla's own random swim.
 *
 *  <h2>Render contract (sturgeon.md 9)</h2>
 *  {@link #state()} (nine states), {@link #settled()}, {@link #roll()}, {@link #breach()}, {@link #scale()} and {@link #individual()}. */
public final class Sturgeon extends AbstractFish implements Mind.Holder,SmallFauna,SturgeonRunGoal.RollPartner {
    /** What it is doing: on the bed, open-water swim, snout to the bed, pushing upstream, station in fast water, the spawning roll,
     *  the leap, a burst away, or out of the water. */
    public enum State {REST,CRUISE,FORAGE,PUSH,HOLD,ROLL,BREACH,FLEE,FLOP}
    static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(Sturgeon.class,EntityDataSerializers.BYTE);
    static final EntityDataAccessor<Integer> SETTLE=SynchedEntityData.defineId(Sturgeon.class,EntityDataSerializers.INT);
    static final EntityDataAccessor<Float> ROLL=SynchedEntityData.defineId(Sturgeon.class,EntityDataSerializers.FLOAT);
    static final EntityDataAccessor<Byte> BREACH=SynchedEntityData.defineId(Sturgeon.class,EntityDataSerializers.BYTE);

    public static final double MAX_HEALTH=10D;
    /** Ticks from afloat to lying; and how fast it gets up (counts a tick). */
    public static final int SETTLE_TICKS=40,UNSETTLE_STEP=3;
    /** A burst away from a bear or a hand: blocks a tick and ticks. */
    public static final double FLEE_SPEED=.14D;
    public static final int FLEE_FOR=20;
    /** The ambush strikes only from the bed. */
    public static final boolean BOTTOM_ONLY=true;
    /** The deep hole is looked for every this many ticks, by day only. */
    public static final int HOLE_EVERY=400;

    private boolean stocked,spawnSizeRolled;
    private Mind mind;
    private int fleeing;
    private double fleeX=1,fleeZ;
    // Goal creation can be the first access, inside the Mob constructor.
    private SturgeonRules.Run run;
    /** The breach phase byte (0 not breaching), set by the breach goal's callback. */
    private byte breachPhase;
    /** The deep hole's depth near it (blocks), 0 unknown, and the level tick of the next scan. */
    private int holeDepth;
    private long nextHole;
    /** Deep-hole scans made (a test counts them). */
    public int scans;
    private float rollDegrees=45F;
    private boolean lastRolling;
    /** Client only, eased: the render contract. */
    public float settled,settledO,roll,rollO,breach,breachO;

    public Sturgeon(EntityType<? extends Sturgeon> type,Level level) {
        super(type,level);
        rollDegrees=SturgeonRules.ROLL_DEGREES_MIN+(SturgeonRules.ROLL_DEGREES_MAX-SturgeonRules.ROLL_DEGREES_MIN)*individual();
    }
    public static AttributeSupplier.Builder createAttributes() {
        return AbstractFish.createAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.STURGEON,random);return mind;}
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps the water animals' 64. */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked sturgeon is never written to a chunk; a bucketed or named one is. */
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    public SturgeonRules.Run run() {
        if(run==null) run=new SturgeonRules.Run();
        return run;
    }
    /** Asked to roll by a fish that has begun a roll within 4 blocks. */
    @Override public void rollWith() {run().nudgeRoll();}

    // ---------------------------------------------------------------- goals

    /** Only the ordinary breach counts down outside the run. */
    static final class Gated extends Goal {
        private final Goal inner;private final BooleanSupplier when;
        Gated(Goal inner,BooleanSupplier when) {
            this.inner=inner;this.when=when;
            setFlags(inner.getFlags().isEmpty()?EnumSet.noneOf(Flag.class):EnumSet.copyOf(inner.getFlags()));
        }
        @Override public boolean canUse() {return when.getAsBoolean()&&inner.canUse();}
        @Override public boolean canContinueToUse() {return inner.canContinueToUse();}
        @Override public boolean requiresUpdateEveryTick() {return inner.requiresUpdateEveryTick();}
        @Override public void start() {inner.start();}
        @Override public void stop() {inner.stop();}
        @Override public void tick() {inner.tick();}
    }
    /** MF-B17. Between ordinary night swims, feel along a patch of loose bed with the barbels.
     *  Same MOVE slot as before. A real prey strike, run or breach can always preempt it. */
    private final class NightSwim extends RandomSwimmingGoal {
        private final SnapPreyGoal hunt;
        private final SturgeonSift sift=new SturgeonSift();

        NightSwim(SnapPreyGoal hunt) {super(Sturgeon.this,.8D,60);this.hunt=hunt;}

        private boolean calm() {
            return isAlive()&&isInWater()&&!isNoAi()&&!isVehicle()&&!isPassenger()&&!isLeashed()
                    &&getTarget()==null&&!horizontalCollision
                    &&SturgeonSift.unhurried(fleeing(),hurtTime,mind().fear(),hunt.cooldownLeft());
        }
        @Override public boolean canUse() {
            if(!night()||running()||breachPhase!=0) return false;
            if(sift.due(tickCount)&&calm()&&sift.begin(level(),getBoundingBox(),getDeltaMovement(),getYRot(),
                    scale(),tickCount,individual())) return true;
            return super.canUse();
        }
        @Override public boolean canContinueToUse() {
            return night()&&!running()&&breachPhase==0&&(sift.active()?calm():super.canContinueToUse());
        }
        @Override public boolean requiresUpdateEveryTick() {return sift.active()||super.requiresUpdateEveryTick();}
        @Override public void start() {
            if(sift.active()) getNavigation().stop();
            else super.start();
        }
        @Override public void tick() {
            if(!sift.active()) {super.tick();return;}
            if(!canContinueToUse()) {sift.stop();return;}
            var step=sift.step(level(),getBoundingBox(),getDeltaMovement(),scale(),tickCount);
            if(step==null) return;
            setYRot(step.yaw());
            yBodyRot=yHeadRot=step.yaw();
            setDeltaMovement(step.velocity());
            if(step.bed()!=null&&level() instanceof ServerLevel server) {
                var at=step.sip();
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,step.bed()),
                        at.x,at.y,at.z,2,.035,.015,.035,.012);
            }
        }
        @Override public void stop() {sift.stop();super.stop();}
    }

    boolean night() {return SturgeonRules.night(level().getDefaultClockTime());}
    boolean running() {return run().stage()!=SturgeonRules.Stage.IDLE;}
    boolean fleeing() {return fleeing>0;}

    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new Gated(new BreachGoal(this,SturgeonRules.breach(),this::onBreach),()->!running()));
        var journey=new SturgeonRunGoal(this,run(),this::fleeing,share->{});
        var leap=new BreachGoal(this,SturgeonRules.breachInRun(),this::onBreach);
        // Use the same alternate-tick countdown as Mob's full selector updates.
        goalSelector.addGoal(2,new SturgeonSpring(run(),journey,leap,
                ()->!fleeing()&&isInWater()&&!isPassenger()&&((tickCount+getId())&1)==0,journey::pauseForBreach));
        var hunt=new SnapPreyGoal(this,e->night()&&WildPrey.ok(e),SturgeonRules.SNAP_REACH,
                SturgeonRules.FEED_MIN,SturgeonRules.FEED_MAX,BOTTOM_ONLY);
        goalSelector.addGoal(3,hunt);
        goalSelector.addGoal(4,new LurkGoal(this,SturgeonRules.dayHold(),this::deepCell,this::holdsNow));
        goalSelector.addGoal(5,new NightSwim(hunt));
    }
    /** Its goals (a test counts them). */
    java.util.Set<WrappedGoal> goals() {return goalSelector.getAvailableGoals();}

    /** The day hold runs by day, out of the run, out of a flight, out of a breach; it also keeps the hole scan (by day only). */
    private boolean holdsNow() {
        if(night()||running()||fleeing()||breachPhase!=0) return false;
        refreshHole();
        return holeDepth>0;
    }
    /** One scan of the deepest water near it, once in {@link #HOLE_EVERY} ticks. */
    void refreshHole() {
        long now=level().getGameTime();
        if(now<nextHole) return;
        nextHole=now+HOLE_EVERY;
        scans++;
        var best=CatfishRules.deepest(level(),blockPosition());
        holeDepth=best==null?0:best.depth();
    }
    /** Whether a water cell is a day-hold cell: its water column is within one of the hole's depth. */
    private boolean deepCell(LevelReader level,BlockPos cell) {
        if(!level.getFluidState(cell).is(FluidTags.WATER)) return false;
        int depth=1;
        var m=cell.mutable();
        while(depth<CatfishRules.SCAN_DEPTH&&level.getFluidState(m.move(0,-1,0)).is(FluidTags.WATER)) depth++;
        m.set(cell);
        while(depth<CatfishRules.SCAN_DEPTH&&level.getFluidState(m.move(0,1,0)).is(FluidTags.WATER)) depth++;
        return SturgeonRules.deepCell(depth,holeDepth);
    }
    private void onBreach(BreachGoal.Phase phase) {
        breachPhase=(byte)switch(phase) {case WAIT->0;case DIVE->10;case RISE->30;case AIRBORNE->60;case SPLASH->95;};
        if(!level().isClientSide()&&entityData.get(BREACH)!=breachPhase) entityData.set(BREACH,breachPhase);
    }

    // ---------------------------------------------------------------- size

    public float scale() {return getScale();}
    public boolean isOld() {return SturgeonRules.isOld(getScale());}
    void setSize(float scale) {
        var attribute=getAttribute(Attributes.SCALE);
        if(attribute!=null) attribute.setBaseValue(scale);
        refreshDimensions();
    }
    /** Another old sturgeon within 64 blocks (a box, one query, at birth only). */
    private boolean oldNear() {
        double r=SturgeonRules.OLD_SPACING;
        return !level().getEntitiesOfClass(Sturgeon.class,getBoundingBox().inflate(r,r,r),c->c!=this&&c.isAlive()&&c.isOld()).isEmpty();
    }
    void rollSize(RandomSource random) {setSize(SturgeonRules.rollScale(random,oldNear()));}

    // NaturalSpawner tests the registered box before finalizeSpawn. Check the actual roll first.
    @Override public boolean checkSpawnRules(LevelAccessor level,EntitySpawnReason reason) {
        if(!super.checkSpawnRules(level,reason))return false;
        if(reason!=EntitySpawnReason.NATURAL||!firstTick)return true;
        if(!spawnSizeRolled) {
            rollSize(getRandom());
            spawnSizeRolled=true;
        }
        return SmallFaunaStock.fitsRolledFish(level,this);
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData data) {
        var result=super.finalizeSpawn(level,difficulty,reason,data);
        if(reason!=EntitySpawnReason.BUCKET&&reason!=EntitySpawnReason.LOAD&&reason!=EntitySpawnReason.CONVERSION
                &&!(reason==EntitySpawnReason.NATURAL&&spawnSizeRolled))rollSize(getRandom());
        return result;
    }

    // ---------------------------------------------------------------- bucket, loot, save

    @Override public boolean canBePickedUpWithBucket(ItemStack bucket) {
        return super.canBePickedUpWithBucket(bucket)&&SturgeonRules.bucketable(getScale());
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if(!SturgeonRules.bucketable(getScale())) return InteractionResult.PASS;
        return super.mobInteract(player,hand);
    }
    @Override public void saveToBucketTag(ItemStack stack) {
        super.saveToBucketTag(stack);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,stack,tag->{
            tag.putFloat("SturgeonScale",getScale());
            // Transport ends the route but does not grant another run in the same spring.
            tag.putBoolean("RanThisYear",run().spawnedThisYear());
        });
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        float scale=tag.getFloatOr("SturgeonScale",1F);
        if(scale>=SturgeonRules.NORMAL_MIN-1e-3F&&SturgeonRules.bucketable(scale)) setSize(scale);
        run().spawnedThisYear(tag.getBooleanOr("RanThisYear",false));
    }
    @Override public ItemStack getBucketItemStack() {return new ItemStack(SturgeonContent.BUCKET_OF_STURGEON);}
    /** By scale ({@link SturgeonRules#lootPath}): an old one drops 3 to 5 raw sturgeon (its own table), one of scale 1 or more two
     *  (the large table), a smaller one one (the entity's own table). */
    @Override protected void dropFromLootTable(ServerLevel level,DamageSource source,boolean playerKill) {
        float scale=getScale();
        if(SturgeonRules.isOld(scale)) dropFromLootTable(level,source,playerKill,SturgeonContent.OLD_LOOT);
        else if(scale>=SturgeonRules.LARGE_SCALE) dropFromLootTable(level,source,playerKill,SturgeonContent.LARGE_LOOT);
        else super.dropFromLootTable(level,source,playerKill);
    }
    @Override public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("RanThisYear",run().spawnedThisYear());
    }
    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        super.readAdditionalSaveData(input);
        run().spawnedThisYear(input.getBooleanOr("RanThisYear",false));
    }

    // ---------------------------------------------------------------- sounds: vanilla's, quiet (a fish; MF-V4 gets none)

    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.STURGEON_FLOP;}
    @Override protected SoundEvent getSwimSound() {return WildlifeSounds.STURGEON_SWIM;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.STURGEON_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.STURGEON_DEATH;}
    @Override public int getMaxSpawnClusterSize() {return 2;}

    /** Where one may be PLACED outside the stock: an egg, a command, a bucket anywhere in water. */
    public static boolean checkSpawnRules(EntityType<Sturgeon> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- state (synchronised)

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STATE,(byte)State.CRUISE.ordinal());
        data.define(SETTLE,0);
        data.define(ROLL,0F);
        data.define(BREACH,(byte)0);
    }
    public State state() {return State.values()[Math.clamp(entityData.get(STATE),(byte)0,(byte)(State.values().length-1))];}
    private void setState(State state) {if(state()!=state) entityData.set(STATE,(byte)state.ordinal());}
    public int settle() {return entityData.get(SETTLE);}
    private void setSettle(int settle) {if(settle!=settle()) entityData.set(SETTLE,settle);}
    /** The tilt of its back (degrees) while it rolls at the surface. */
    public float rollDegrees() {return entityData.get(ROLL);}
    /** 0 when not breaching, up to 95 in the splash. */
    public int breachByte() {return entityData.get(BREACH)&0xFF;}

    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFFL)/65535F;}
    public float settled() {return settled;}
    public float settled(float partial) {return Mth.lerp(partial,settledO,settled);}
    public float roll() {return roll;}
    public float roll(float partial) {return Mth.lerp(partial,rollO,roll);}
    public float breach() {return breach;}
    public float breach(float partial) {return Mth.lerp(partial,breachO,breach);}

    // ---------------------------------------------------------------- pure rules (the tests read these)

    public static int settleStep(int settle,boolean lying) {
        return lying?Math.min(SETTLE_TICKS,settle+1):Math.max(0,settle-UNSETTLE_STEP);
    }
    /** The state it shows: a breach first, then out of the water, a flight, the run's stages, the hold in a day cell, a night
     *  forage with the snout to the bed, else the cruise. */
    public static State stateFor(boolean breaching,boolean inWater,boolean fleeing,SturgeonRules.Stage stage,boolean rolling,
                                 boolean holdingCell,boolean nearBed,boolean night) {
        if(breaching) return State.BREACH;
        if(!inWater) return State.FLOP;
        if(fleeing) return State.FLEE;
        switch(stage) {
            case PUSH: return State.PUSH;
            case HOLD: return rolling?State.ROLL:State.HOLD;
            default: break;
        }
        if(holdingCell) return State.REST;
        if(night&&nearBed) return State.FORAGE;
        return State.CRUISE;
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        serverStep();
    }
    /** What a sturgeon does each server tick after vanilla's own step. Package-private so a test drives it on the plain test level. */
    void serverStep() {
        if(!isInWater()) {setState(stateFor(breachPhase!=0,false,false,run().stage(),false,false,false,false));return;}
        mind().tick(this);
        if(fleeing==0&&breachPhase==0&&mind().fear()>=.8F&&mind().threatAt() instanceof Vec3 at) {
            double dx=getX()-at.x,dz=getZ()-at.z,d=Math.sqrt(dx*dx+dz*dz);
            if(d<mind().flightFrom(this,mind().threat())*1.2) {
                if(d<1e-3) {dx=fleeX;dz=fleeZ;d=1;}
                fleeX=dx/d;fleeZ=dz/d;
                fleeing=FLEE_FOR;
            }
        }
        if(fleeing>0) {
            fleeing--;
            double ease=Math.max(.3,fleeing/(double)FLEE_FOR);
            setDeltaMovement(fleeX*FLEE_SPEED*ease,getDeltaMovement().y,fleeZ*FLEE_SPEED*ease);
            float yaw=(float)(Mth.atan2(fleeZ,fleeX)*Mth.RAD_TO_DEG)-90;
            setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        }
        boolean rolling=run().rolling();
        float angle=rolling?SturgeonRules.rollAngle(run().rollShare(),rollDegrees):0F;
        if(rolling||lastRolling) {if(Math.abs(angle-rollDegrees())>.5F||!rolling) entityData.set(ROLL,angle);}
        lastRolling=rolling;
        boolean cell=false;
        for(var g:goals()) if(g.getGoal() instanceof LurkGoal lurk&&g.isRunning()&&lurk.holding()) cell=true;
        var state=stateFor(breachPhase!=0,true,fleeing>0,run().stage(),rolling,cell,onGround()||nearBed(),night());
        setState(state);
        setSettle(settleStep(settle(),state==State.REST));
    }
    private boolean nearBed() {
        var below=blockPosition().below();
        return level().getBlockState(below).isFaceSturdy(level(),below,net.minecraft.core.Direction.UP);
    }

    /** The client eases the contract rather than switching it. */
    private void ease() {
        settledO=settled;rollO=roll;breachO=breach;
        settled=Math.clamp(settle()/(float)SETTLE_TICKS,0,1);
        roll+=Math.clamp(rollDegrees()-roll,-6F,6F);
        float want=breachByte()/95F;
        breach+=Math.clamp(want-breach,-.2F,.2F);
    }
}
