package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdLife;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdRoutine;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.Courtship;
import org.realisticworldgen.fabric.bird.Territory;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;

import java.util.EnumSet;
import java.util.UUID;

/** PROSPECTING FAUNA 16 (PF-CAN-B). THE WILD CANARY: a small yellow finch of island scrub, on {@link PerchBird} (a perched, singing, flushing
 *  individual, never a flock, so a player can walk up and cage one with a {@code canary_cage}). Its song is the cue the held cage item carries
 *  into bad air ({@link org.realisticworldgen.fabric.CanaryAir}); this wild bird itself reads nothing and sings in every air (the page's
 *  false cues: it always sings in clean air, no reaction to ore or heat).
 *
 *  It does not nest yet (see {@link #NESTING}). A free chick copies a nearby adult's seed peck and ducks when it flushes.
 *
 *  THE RENDER CONTRACT: the inherited {@code flight}, {@code perched}, {@code peck}, {@code perchAct}, {@code beg}, {@code crouch}, {@code baby},
 *  plus {@link #sing()} and {@link #individual()}. */
public final class Canary extends PerchBird implements SmallFauna {
    public static final double MAX_HEALTH=4,MOVEMENT_SPEED=.22;
    /** A player within this many blocks (half when sneaking) flushes it up to a perch. */
    public static final double FLUSH=4;
    /** How far from the stock's player a stocked canary is let go (blocks). */
    public static final double FAR=64;
    public static final double MOUTH_REACH=1.6,MOUTH_FRONT=.4;
    public static final double TERRITORY=10;
    /** The week temperature (C) under which no canary is stocked. */
    public static final double ACTIVE_FROM=4;

    /** NOT BUILT: nesting in tree hollows. A fifth hollow species costs the tree_hollow block 3760 states (18800, over the 15040 cap that
     *  {@code HollowClutchTests} holds), so the canary has no egg species of its own; every canary carries the stock tag ({@link #finalizeSpawn}),
     *  which makes {@code NestingGoal} write no nest, and this kind (the robin's species, never laid) only completes the {@code Nester} contract. */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.HOLLOW,BirdBehaviour.ALONE,4,4,240,4200,7200,4,8,BirdEggs.Species.ROBIN,false,false,null)
            .lived(BirdRoutine.Routine.GENERIC,Courtship.Display.SING,TERRITORY,BirdBehaviour.Young.ALTRICIAL);

    private boolean stocked;
    private final BirdLife life=new BirdLife(getUUID());
    private final SeedLesson lesson=new SeedLesson();
    private Brood.Pin pin;
    private int freeUntil;
    private long nextAlarm;
    private Vec3 held;
    // Mob calls registerGoals during super construction, before this class's field initializers.
    // Build the adapter with its goal. All chick state lives on the bird.
    private final class ChickView implements Brood.Chick {
        @Override public Vec3 pinPoint() {return pin==null?null:pin.point();}
        @Override public void setPin(Brood.Pin next) {pin=next;}
        @Override public void beg(boolean begging) {Canary.this.setBeg(begging);}
        @Override public int crouch() {return Canary.this.crouch();}
        @Override public void setCrouch(int ticks) {Canary.this.setCrouch(ticks);}
    }

    public Canary(EntityType<? extends Canary> type,Level level) {
        super(type,level,2.0,.12,.06);
    }
    public static AttributeSupplier.Builder createAttributes() {return createAttributes(MAX_HEALTH,MOVEMENT_SPEED);}

    // ---------------------------------------------------------------- what a PerchBird asks of a card

    @Override protected Mind.Profile profile() {return Minds.CANARY;}
    @Override protected EnumSet<PerchFinder.Kind> perchKinds() {
        return EnumSet.of(PerchFinder.Kind.LEAF,PerchFinder.Kind.BRANCH,PerchFinder.Kind.POST,PerchFinder.Kind.LOG_TOP,PerchFinder.Kind.ROCK_TOP);
    }
    @Override protected double flushDistance() {return FLUSH;}
    /** It sings a great deal, from a perch, by day; it pecks seed on the ground. */
    @Override protected int actWeight(Act act) {
        return switch(act) {
            case SING->perched()?6:0;
            case PECK->perched()?0:3;
            case PREEN->2;
            case BOB->1;
            default->0;
        };
    }
    @Override protected void registerBirdGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(0,new Brood.NestlingGoal(this,new ChickView()));
        goalSelector.addGoal(2,new Territory.ChaseGoal(this,this));
        goalSelector.addGoal(2,new Courtship.CourtshipGoal(this,this));
        goalSelector.addGoal(5,new FledglingGoal());
    }
    /** A chick free of its hollow but not yet grown walks about, close to the ground. */
    private final class FledglingGoal extends WaterAvoidingRandomStrollGoal {
        FledglingGoal() {super(Canary.this,.7);}
        @Override public boolean canUse() {return isBaby()&&pin==null&&!crouching()&&super.canUse();}
        @Override public boolean canContinueToUse() {return isBaby()&&pin==null&&!crouching()&&super.canContinueToUse();}
    }

    /** A sudden takeoff is a visual alarm. Normal perch changes never call this hook. */
    @Override protected void flushed() {
        if(level().isClientSide()||isBaby()||!isAlive()||isNoAi()||isPassenger()) return;
        long now=level().getGameTime();
        if(now<nextAlarm) return;
        nextAlarm=now+Brood.CROUCH_TICKS;
        double range=Brood.ALARM_RADIUS;
        for(var chick:level().getEntitiesOfClass(Canary.class,getBoundingBox().inflate(range),
                c->now>=c.nextAlarm&&!c.crouching()&&c.canDuck()&&c.distanceToSqr(this)<=range*range&&c.hasLineOfSight(this))) {
            // Several adults can scatter together. Let the chick get up before another alarm.
            chick.nextAlarm=now+2*Brood.CROUCH_TICKS;
            chick.getNavigation().stop();
            chick.lesson.advance(now,false);
            chick.setPeck(0);
            chick.setBeg(false);
            chick.setCrouch(Brood.CROUCH_TICKS);
        }
    }

    private boolean canDuck() {
        return isBaby()&&freeOnGround()&&!isVehicle()&&!isOnFire()&&!isInLava()&&!isInPowderSnow&&getTarget()==null;
    }

    // ---------------------------------------------------------------- the render contract

    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    /** 0 or 1: singing (the bill open, the head up): a perch song or a courtship display. */
    public float sing() {return perchAct()==Act.SING||display()>0F?1F:0F;}

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        tickOwn();
    }
    /** The server half of a tick, public so tests drive it. */
    public void tickOwn() {
        if(crouch()>0&&pin==null&&pinPoint()==null) setCrouch(canDuck()?crouch()-1:0);
        setDisplay(life.displaying()?1F:0F);
        if(perchAct()==Act.SING&&actTicks()==2) song();
        if(level() instanceof ServerLevel level) seedPeck(level);
        var nest=nest();
        Vec3 at=nest!=null&&nestBusy()&&!flight().flying()?mouthPoint(nest):null;
        if(at!=null&&position().distanceTo(at)<=MOUTH_REACH) {
            held=at;
            setDeltaMovement(Vec3.ZERO);
            if(position().distanceTo(at)>.05) setPos(at.x,at.y,at.z);
        } else held=null;
    }

    /** The first adult to demonstrate holds the chick's attention for one head dip. */
    static final class SeedLesson {
        private static final int WATCH=8,REST=160;
        private UUID teacher;
        private long start,next;
        boolean ready(long now) {return teacher==null&&now>=next;}
        void watch(UUID adult,long now) {
            if(!ready(now)) return;
            teacher=adult;
            start=now;
            next=now+REST;
        }
        UUID teacher() {return teacher;}
        boolean watching(long now) {return teacher!=null&&now-start<WATCH;}
        static float dip(long tick) {
            int half=Act.PECK.ticks/2;
            return Math.max(0,1-Math.abs(tick-half)/(float)half);
        }
        float advance(long now,boolean together) {
            long elapsed=now-start;
            if(!together||elapsed<0||elapsed>=WATCH+Act.PECK.ticks) teacher=null;
            return teacher==null?0:dip(elapsed-WATCH);
        }
    }

    private boolean freeOnGround() {
        return isAlive()&&!isNoAi()&&hurtTime==0&&onGround()&&!isInWater()&&!isPassenger()&&!isLeashed()
                &&!flying()&&!perched()&&!nestBusy()&&!life.displaying()&&pin==null&&pinPoint()==null;
    }
    private boolean settled() {return !crouching()&&freeOnGround();}
    private boolean canWatch(Canary adult) {
        return isBaby()&&settled()&&!adult.isBaby()&&adult.level()==level()&&adult.settled()
                &&distanceToSqr(adult)<=9&&Math.abs(getY()-adult.getY())<=1&&hasLineOfSight(adult);
    }
    private void seedPeck(ServerLevel level) {
        long now=level.getGameTime();
        if(lesson.teacher()!=null) {
            Canary adult=level.getEntity(lesson.teacher()) instanceof Canary bird?bird:null;
            boolean together=adult!=null&&canWatch(adult);
            setPeck(lesson.advance(now,together));
            if(pin==null&&pinPoint()==null) setBeg(lesson.watching(now));
            if(lesson.teacher()!=null) getLookControl().setLookAt(adult,30,20);
            return;
        }
        if(isBaby()) return;
        boolean peck=perchAct()==Act.PECK&&settled();
        setPeck(peck?SeedLesson.dip(actTicks()):0);
        if(!peck||actTicks()!=2) return;
        Canary pupil=null;
        for(var chick:level.getEntitiesOfClass(Canary.class,getBoundingBox().inflate(3,1,3),
                c->c.isBaby()&&c.lesson.ready(now)&&c.canWatch(this))) {
            if(pupil==null||distanceToSqr(chick)<distanceToSqr(pupil)) pupil=chick;
        }
        if(pupil!=null) pupil.lesson.watch(getUUID(),now);
    }
    /** Where it stands for a hollow at {@code pos}: just in front of the mouth, on the cavity's floor; null when it is no hollow. */
    Vec3 mouthPoint(BlockPos pos) {
        BlockState state=level().getBlockState(pos);
        if(!(state.getBlock() instanceof TreeHollowBlock)) return null;
        Direction face=state.getValue(TreeHollowBlock.FACING);
        Vec3 mouth=TreeHollowBlock.mouth(pos,state);
        return new Vec3(mouth.x+face.getStepX()*MOUTH_FRONT,pos.getY()+TreeHollowBlock.floor(state),mouth.z+face.getStepZ()*MOUTH_FRONT);
    }

    @Override protected boolean nestBusy() {return super.nestBusy()&&tickCount>=freeUntil;}
    @Override public void relieved() {freeUntil=tickCount+400;}

    // ---------------------------------------------------------------- the nest (a vacant tree hollow)

    @Override public BirdBehaviour.Kind kind() {return NESTING;}
    @Override public AgeableMob chick() {return CanaryContent.CANARY.create(level(),EntitySpawnReason.BREEDING);}
    @Override public boolean needsMate() {return true;}
    @Override public UUID mate() {return life.mate();}
    @Override public void setMate(UUID mate) {life.setMate(mate);}
    @Override public boolean male() {return life.male();}
    @Override public void setMale(boolean male) {life.setMale(male);}
    @Override public byte act() {return life.act();}
    @Override public void setAct(byte act,int ticks) {life.setAct(act,ticks);}
    @Override public SoundEvent callSound() {return WildlifeSounds.CANARY_CALL;}

    @Override public void goTo(BlockPos pos) {
        var at=pos==null?null:mouthPoint(pos);
        if(at==null) {super.goTo(pos);return;}
        if(flight().flying()) return;
        double dx=at.x-getX(),dz=at.z-getZ(),dy=at.y-getY();
        if(Math.sqrt(dx*dx+dz*dz)<=3&&Math.abs(dy)<=1.2&&onGround()) {
            var path=getNavigation().createPath(BlockPos.containing(at),1);
            if(path!=null) getNavigation().moveTo(path,WALK);
        } else flight().flyTo(BlockPos.containing(at),at);
    }
    @Override public boolean reached(BlockPos pos) {
        var at=pos==null?null:mouthPoint(pos);
        if(at==null) return super.reached(pos);
        return !flight().flying()&&position().distanceTo(at)<=MOUTH_REACH;
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        addTag(LandStock.TAG);
        life.spawned(this,level,reason);
        return out;
    }
    /** The stock puts it down in fynbos or a hedge by day; an egg, a release or a command may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<Canary> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {
        this.stocked=stocked;
        if(stocked) addTag(LandStock.TAG);
    }
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&stocked&&!SmallFaunaStock.persistent(this)&&server.getNearestPlayer(this,FAR)==null) {
            discard();
            return;
        }
        super.checkDespawn();
    }

    // ---------------------------------------------------------------- physics

    @Override public void travel(Vec3 input) {
        if(held!=null||pin!=null) return;
        super.travel(input);
    }
    @Override protected double getDefaultGravity() {return held!=null||pin!=null?0:super.getDefaultGravity();}
    @Override public boolean isPushable() {return held==null&&pin==null&&super.isPushable();}
    @Override public boolean isInWall() {return held==null&&pin==null&&super.isInWall();}
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()&&!isBaby()) held=null;
        return hurt;
    }

    // ---------------------------------------------------------------- the voices

    private void song() {
        if(!level().isClientSide()) playSound(WildlifeSounds.CANARY_SONG,.8F,1F+random.nextFloat()*.065F);
    }
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.CANARY_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.CANARY_DEATH;}
    @Override protected float getSoundVolume() {return .5F;}
    @Override public float getVoicePitch() {return isBaby()?1.13F:.97F+random.nextFloat()*.08F;}

    // ---------------------------------------------------------------- saved

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        life.save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        life.load(input);
    }
}
