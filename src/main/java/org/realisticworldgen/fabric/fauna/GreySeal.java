package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.mob.BreathGoal;
import org.realisticworldgen.fabric.mob.DiveRhythm;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.RefugeGoal;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.TakeToWaterGoal;

import java.util.EnumSet;
import java.util.UUID;

/** BIG FAUNA BF-B4 (1.5). THE GREY SEAL: a spindle of a swimmer that hauls out in a loose line on a cold shore, fishes the herring shoals
 *  on a dive rhythm, and runs for the shallows when an orca comes.
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li>HAULS OUT ({@link SealHaulOutGoal}): when fed it comes out onto a rock, bar or floe a body apart from the next seal, one seal to
 *      a cell, and lies there (the HAUL, then SLEEP states).</li>
 *  <li>FISHES ({@link SealFishGoal}, {@link DiveGoal}, {@link BreathGoal}): hungry, it goes under on a {@link DiveRhythm} budget, takes the
 *      herring (and the game's cod and salmon) it passes, and comes up to breathe, bottling upright at the top.</li>
 *  <li>RUNS FROM AN ORCA ({@link RefugeGoal}): to the shallows or the nearest haul-out, its kin warned with it. The orca's side is
 *      {@code OrcaSealChaseGoal}.</li>
 *  <li>SEXES: a bull is the same type at {@link #BULL_SCALE}, a cow at {@link #COW_SCALE}; a pup (born white) is half size. The sex is
 *      decided at spawn and at birth, the scale applied when it is grown.</li>
 *  </ul>
 *  The render contract is {@link #work()}, {@link #male()}, {@link #individual()} and the pup flag; the client reads them in
 *  {@code GreySealRenderState}. */
public final class GreySeal extends Animal implements Mind.Holder,MobBehaviour.Busy,BreathGoal.Diver,RefugeGoal.Warned {
    /** Every state the server decides (galumph is read from the speed on the client). */
    public enum Work {IDLE,HAUL,SWIM,DIVE,BOTTLE,CATCH,FLEE,SLEEP,NURSE}
    private static final Work[] WORKS=Work.values();
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(GreySeal.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(GreySeal.class,EntityDataSerializers.BOOLEAN);

    /** Hitbox (1.0): .9 x .6, a pup half of it. */
    public static final float WIDE=.9F,TALL=.6F,EYES=.45F,PUP_WIDE=.45F,PUP_TALL=.3F;
    public static final double HEALTH=30,SPEED=.10,SWIM_TOP=.22,KNOCKBACK=.2;
    /** Bull and cow against the type's median (2.2 m): 2.5 m and 1.9 m. */
    public static final double BULL_SCALE=1.1,COW_SCALE=.9,BULLS=.5;
    /** The air it carries and refills (a dive of 30 to 60 s). */
    public static final int MAX_AIR=4800,AIR_REFILL=40;
    /** From this hunger (0 to 1) it fishes, and under {@code FED_UNDER} it is fed enough to haul out; between the two it does neither. */
    public static final float FISH_FROM=.5F,FED_UNDER=.4F;
    /** How long a catch is shown, ticks. */
    public static final int CATCH_SHOWN=24;
    /** How long it lies out once settled: 30 s to 90 s, and the sleep state after this many ticks lying. */
    public static final int LIE_MIN=600,LIE_MAX=1800,SLEEP_AFTER=400;

    private Mind mind;
    private SealHaulOutGoal haul;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private float doingPhase;
    private boolean diving,breathing;
    private float bottle,bottleO;
    private RenderClock renderClock;

    private int underSince,diveBudget,catchLeft,alarmLeft,lying;
    private Entity warnedOf;
    // Short server leases expire even if a pup stops ticking at a chunk boundary.
    private long shoreTick=-1;
    long nursingUntil=-1;
    long nextNursing;
    private final MotherLink<GreySeal> family=new MotherLink<>(GreySeal.class);

    public GreySeal(EntityType<? extends GreySeal> type,Level level) {
        super(type,level);
        // A walk on land (galumph) and a real swim in the water.
        moveControl=SwimControl.amphibious(this,85,12,SwimControl.factor(SWIM_TOP,SPEED));
        lookControl=new SwimControl.Look(this,10);
        setPathfindingMalus(PathType.WATER,0F);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.FOLLOW_RANGE,20);
    }
    @Override protected PathNavigation createNavigation(Level level) {return new AmphibiousPathNavigation(this,level);}

    /** The goal of this type the animal runs, or null (a seam for tests and the behaviour harness; the selector itself is protected). */
    @SuppressWarnings("unchecked")
    public <G extends Goal> G goal(Class<G> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return (G)wrapped.getGoal();
        return null;
    }
    /** How many goals it runs (a test holds the card's ceiling). */
    public int goalCount() {return goalSelector.getAvailableGoals().size();}

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.GREY_SEAL,random);return mind;}

    /** Ten goals: breath, refuge from an orca, the mind's fright, the pup's mother, the catch, the dive, the haul-out, the way back to the
     *  sea, a swim and a look round. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new BreathGoal(this,this,1.0));
        goalSelector.addGoal(1,new RefugeGoal(this,this,1.4,24,1,20,400,Minds.ORCAS));
        Minds.wire(this,mind(),goalSelector).wary(2,1.3,Minds.TO_WATER);
        goalSelector.addGoal(3,new FollowMotherGoal(this,this::motherOf,6,2.5,1.0,1.3));
        goalSelector.addGoal(4,new SealFishGoal(this,this::hungry,this::caught));
        goalSelector.addGoal(5,new DiveGoal(this));
        haul=new SealHaulOutGoal(this,1.0,16,LIE_MIN,LIE_MAX,this::wantsShore);
        goalSelector.addGoal(6,haul);
        goalSelector.addGoal(7,new TakeToWaterGoal(this,1.0,this::wantsSea));
        goalSelector.addGoal(8,new RandomSwimmingGoal(this,.8,60) {
            @Override public boolean canUse() {return isInWater()&&super.canUse();}
        });
        goalSelector.addGoal(9,new RandomLookAroundGoal(this));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)0);
        data.define(MALE,false);
    }

    // ---------------------------------------------------------------- the render contract

    /** The existing work byte drives a client-only pivot, independent of frame rate. */
    public float bottle(float partial) {
        return Mth.lerp(partial,bottleO,bottle);
    }

    public Work work() {
        int i=entityData.get(WORK);
        return WORKS[Math.clamp(i,0,WORKS.length-1)];
    }

    /** Client ticks keep time even while a seal is off camera. Bottle is a lift over a swimming stroke. */
    public static final class RenderClock {
        public static final float MOVING_AT=.02F;
        public static final int BLEND_TICKS=7;
        private int swimLead;
        private Work current,previous;
        private boolean stride,previousStride;
        private int since,previousSince;

        public void tick(int tick,Work work,boolean wet,float speed) {
            Work base=work==Work.BOTTLE?(wet?Work.SWIM:Work.IDLE):work;
            boolean walking=!wet&&speed>MOVING_AT&&(base==Work.IDLE||base==Work.FLEE);
            if(base==current&&walking==stride) return;
            // Crossing the waterline again reverses the same two looping clips.
            // Mirror the unfinished smoothstep, keeping both actual start ticks intact.
            boolean reversing=base==previous&&((current==Work.SWIM&&base==Work.DIVE)
                    ||(current==Work.DIVE&&base==Work.SWIM));
            swimLead=reversing?Math.max(0,BLEND_TICKS-(tick-since)-swimLead):0;
            previous=current;
            previousStride=stride;
            previousSince=since;
            current=base;
            stride=walking;
            since=tick;
        }

        public Work current() {return current;}
        public Work previous() {return previous;}
        public boolean stride() {return stride;}
        public boolean previousStride() {return previousStride;}
        public int swimLead() {return swimLead;}
        public int since() {return since;}
        public int previousSince() {return previousSince;}
    }

    public RenderClock renderClock() {return renderClock;}
    /** Whether it is a bull (a pup is decided when it grows, by its sex at birth). */
    public boolean male() {return entityData.get(MALE);}
    /** A pup (born white, moulting in about three weeks). */
    public boolean pup() {return isBaby();}
    /** 0 to 1 from the UUID: puts the bottle bob, the blink and the flipper scratch out of step with the next seal. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- hunger and wants (pure cores below)

    /** Pure: whether it goes fishing at this hunger. */
    public static boolean fishes(float hunger) {return hunger>=FISH_FROM;}
    /** Pure: whether it is fed enough to come out and lie. */
    public static boolean fed(float hunger) {return hunger<FED_UNDER;}
    private boolean hungry() {return !isBaby()&&fishes(mind().hunger());}
    private boolean wantsShore() {
        if(alarmLeft>0||warnedOf!=null&&warnedOf.isAlive()) return false;
        if(isBaby()) {var mum=motherOf();return mum!=null&&!mum.isInWater();}
        return fed(mind().hunger());
    }
    private boolean wantsSea() {
        if(isBaby()) {var mum=motherOf();return mum!=null&&mum.isInWater();}
        return !fed(mind().hunger())||alarmLeft>0;
    }
    private void caught() {
        mind().ate(blockPosition(),.34F);
        catchLeft=CATCH_SHOWN;
    }

    // ---------------------------------------------------------------- the dive and the breath

    @Override public int underSince() {return diving?underSince:-1;}
    @Override public int diveBudget() {return diveBudget;}
    @Override public boolean hunting() {return hungry();}
    @Override public void holdSurface(boolean hold) {breathing=hold;}
    @Override public int getMaxAirSupply() {return MAX_AIR;}
    @Override protected int increaseAirSupply(int air) {return Math.min(getMaxAirSupply(),air+AIR_REFILL);}
    @Override public boolean canBreatheUnderwater() {return false;}
    /** The otter's swim (neutral under water, a surface hold only while it breathes). */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        SwimControl.swimUnderRoof(this,input,0);
        if(!breathing) return;
        double top=SwimControl.surfaceAbove(this,RiverOtter.SURFACE_REACH);
        if(Double.isNaN(top)) return;
        var v=getDeltaMovement();
        setDeltaMovement(v.x,RiverOtter.holdVelocity(v.y,getY(),RiverOtter.holdTarget(top,getEyeHeight())),v.z);
    }

    /** A hungry seal in deep water goes down: a point 3 to 6 blocks under the surface, up to 10 blocks off, kept while the dive budget
     *  holds (the {@link BreathGoal} brings it up). Gated: it looks at most every 40 ticks. */
    static final class DiveGoal extends Goal {
        private final GreySeal seal;
        private static final double DIVE_SPEED=.9;
        private Vec3 to;
        private boolean ordered;
        private int look,going;
        DiveGoal(GreySeal seal) {this.seal=seal;setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(seal.level().isClientSide()||!seal.isInWater()||!seal.hungry()||seal.breathing) return false;
            if(--look>0) return false;
            look=40;
            var r=seal.getRandom();
            double x=seal.getX()+(r.nextDouble()*2-1)*10,z=seal.getZ()+(r.nextDouble()*2-1)*10;
            double top=SwimControl.surfaceAbove(seal,6);
            double surface=Double.isNaN(top)?seal.getY()+1:top;
            double y=surface-3-r.nextInt(4);
            var target=new Vec3(x,y,z);
            if(!open(target)) return false;
            to=target;
            return true;
        }
        private boolean open(Vec3 target) {
            // A waterlogged obstacle or the underside of the ice can still intersect the seal.
            var level=seal.level();
            var box=seal.getBoundingBox().move(target.subtract(seal.position()));
            return level.hasChunksAt(BlockPos.containing(box.getMinPosition()),BlockPos.containing(box.getMaxPosition()))
                    &&level.getFluidState(BlockPos.containing(target)).is(net.minecraft.tags.FluidTags.WATER)
                    &&level.noBlockCollision(seal,box);
        }
        @Override public boolean canContinueToUse() {
            return to!=null&&going<200&&seal.isInWater()&&!seal.breathing&&seal.hungry()&&open(to);
        }
        @Override public void start() {going=0;}
        @Override public void tick() {
            going++;
            SwimControl.steer(seal,to.x,to.y,to.z,DIVE_SPEED);
            ordered=true;
        }
        @Override public void stop() {
            // The amphibious control retains its destination, including across a change to land.
            var move=seal.getMoveControl();
            if(ordered&&move.hasWanted()&&move.getSpeedModifier()==DIVE_SPEED
                    &&move.getWantedX()==to.x&&move.getWantedY()==to.y&&move.getWantedZ()==to.z) move.setWait();
            ordered=false;
            to=null;
        }
    }

    // ---------------------------------------------------------------- the family and the alarm

    private GreySeal motherOf() {return family.resolve(this);}
    @Override public void warn(Entity threat) {warnedOf=threat;alarmLeft=Math.max(alarmLeft,300);}
    @Override public Entity warnedOf() {return alarmLeft>0?warnedOf:null;}
    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {doingPhase=phase;}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            var current=work();
            if(renderClock==null) renderClock=new RenderClock();
            renderClock.tick(tickCount,current,isInWater(),walkAnimation.speed());
            bottleO=bottle;
            bottle=bottleStep(bottle,current,isInWater());
            return;
        }
        if(alarmLeft>0&&--alarmLeft==0) warnedOf=null;
        if(catchLeft>0) catchLeft--;
        // A dive starts the tick the eyes go under; it rolls its budget then (the otter's rhythm).
        if(isUnderWater()) {
            if(!diving) {diving=true;underSince=tickCount;diveBudget=DiveRhythm.budget(random);}
        } else diving=false;
        if(haul!=null&&haul.hauledOut()) shoreTick=level().getGameTime();
        Work next=decide();
        if(next==Work.BOTTLE) setDeltaMovement(SealBottle.settle(getDeltaMovement()));
        if(next==Work.FLEE&&work()!=next&&!isBaby()&&!isUnderWater())BigFaunaCall.GREY_SEAL_SNORT.say(this);
        entityData.set(WORK,(byte)next.ordinal());
    }

    public static float bottleStep(float lift,Work work,boolean wet) {
        if(!wet) return 0;
        return Mth.approach(lift,work==Work.BOTTLE?1:0,
                work==Work.BOTTLE?1/16F:work==Work.SWIM?1/12F:1/5F);
    }

    /** The state the model draws, decided in one place so two can never both be true. */
    private Work decide() {
        if(doing==MobBehaviour.Doing.ALARM) return Work.FLEE;
        if(nursingUntil>=level().getGameTime()&&nursingSafe()
                &&(isBaby()||!male()&&haul!=null&&haul.hauledOut())) return Work.NURSE;
        if(haul!=null&&haul.hauledOut()) {
            lying++;
            return lying>SLEEP_AFTER?Work.SLEEP:Work.HAUL;
        }
        lying=0;
        if(isInWater()) {
            if(catchLeft>0) return Work.CATCH;
            if(isUnderWater()) return Work.DIVE;
            if(breathing&&!hungry()&&SealBottle.ready(level(),position(),getDeltaMovement(),isBaby(),getScale(),getEyeHeight(),
                    alarmLeft==0&&hurtTime==0&&getTarget()==null&&!horizontalCollision&&!verticalCollision
                    &&isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle())) return Work.BOTTLE;
            return Work.SWIM;
        }
        return Work.IDLE;
    }
    boolean nursingSafe() {
        return isAlive()&&!isNoAi()&&!isInWater()&&onGround()&&!isPassenger()&&!isVehicle()
                &&hurtTime==0&&!isOnFire()&&!mayBeLeashed()&&getTarget()==null&&alarmLeft==0
                &&doing!=MobBehaviour.Doing.ALARM&&catchLeft==0&&!breathing;
    }
    GreySeal nursingMother() {
        if(!isBaby()||!nursingSafe()) return null;
        var mum=motherOf();
        return mum!=null&&!mum.isBaby()&&!mum.male()&&mum.nursingSafe()&&mum.haul!=null
                &&mum.haul.hauledOut()&&mum.wantsShore()&&mum.shoreTick>=level().getGameTime()-1
                &&distanceToSqr(mum)<=9?mum:null;
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The coast rule ({@link GreySealContent#sealCoastColumn}): a low cold shore with a shoal off it. */
    public static boolean checkSpawnRules(EntityType<GreySeal> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return GreySealContent.onSealCoast(level,pos);
    }
    /** Decides the sex of a grown spawn (a pup's is decided when it is born and applied when it grows). */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        entityData.set(MALE,random.nextDouble()<BULLS);
        applyBuild();
        return out;
    }
    /** Pure: the scale of a grown seal of this sex; a pup is 1 (its hitbox is the small one). */
    public static double buildScale(boolean male,boolean pup) {return pup?1:male?BULL_SCALE:COW_SCALE;}
    private void applyBuild() {
        var scale=getAttribute(Attributes.SCALE);
        if(scale!=null) scale.setBaseValue(buildScale(male(),isBaby()));
    }
    @Override protected void ageBoundaryReached() {
        super.ageBoundaryReached();
        if(!isBaby()) {family.clear();applyBuild();}
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.COD)||stack.is(Items.SALMON);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=GreySealContent.GREY_SEAL.create(level,EntitySpawnReason.BREEDING);
        if(child!=null) {
            child.entityData.set(MALE,random.nextBoolean());
            child.family.remember(male()&&other instanceof GreySeal cow&&!cow.male()?cow:this);
        }
        LandStock.inherit(this,other,child);
        return child;
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()&&source.getEntity() instanceof LivingEntity) alarmLeft=Math.max(alarmLeft,200);
        return hurt;
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Bull",male());
        family.save(output);
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(MALE,input.getBooleanOr("Bull",false));
        family.load(input);
        mind().load(input);
        applyBuild();
    }

    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean isPushable() {return isInWater();}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}
    private static final EntityDimensions PUP=EntityDimensions.scalable(PUP_WIDE,PUP_TALL).withEyeHeight(.22F);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?PUP:super.getDefaultDimensions(pose);}
    /** The unique id's individual, for a test that wants it without a level. */
    public static float individual(UUID id) {return (id.getLeastSignificantBits()&0xFFFF)/65535F;}
}
