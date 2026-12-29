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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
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

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Predicate;

/** PROSPECTING FAUNA 16 (PF-CAN-B). THE WILD CANARY: a small yellow finch of island scrub, on {@link PerchBird} (a perched, singing, flushing
 *  individual, never a flock, so a player can walk up and cage one with a {@code canary_cage}). Its song is the cue the held cage item carries
 *  into bad air ({@link org.realisticworldgen.fabric.CanaryAir}); this wild bird itself reads nothing and sings in every air (the page's
 *  false cues: it always sings in clean air, no reaction to ore or heat).
 *
 *  A clutch in a generated shrub scrape hatches on the nest clock. Free chicks answer songs, copy seed pecks and duck when an adult flushes.
 *
 *  THE RENDER CONTRACT: the inherited {@code flight}, {@code perched}, {@code peck}, {@code perchAct}, {@code beg}, {@code crouch}, {@code baby},
 *  plus {@link #sing()} and {@link #individual()}. */
public final class Canary extends PerchBird implements SmallFauna, ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    public static final double MAX_HEALTH=4,MOVEMENT_SPEED=.22;
    /** A player within this many blocks (half when sneaking) flushes it up to a perch. */
    public static final double FLUSH=4;
    /** How far from the stock's player a stocked canary is let go (blocks). */
    public static final double FAR=64;
    public static final double TERRITORY=10;
    /** The week temperature (C) under which no canary is stocked. */
    public static final double ACTIVE_FROM=4;

    /** The natural scrape remains a shrub site. A pair may also adopt an offered cup. */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.SCRAPE,BirdBehaviour.ALONE,1,2,240,4200,7200,4,8,BirdEggs.Species.CANARY,false,false,null)
            .lived(BirdRoutine.Routine.GENERIC,Courtship.Display.SING,TERRITORY,BirdBehaviour.Young.ALTRICIAL);

    private boolean stocked;
    private final BirdLife life=new BirdLife(getUUID());
    private final SeedLesson lesson=new SeedLesson();
    private long nextAlarm;
    private long nextReply,replyUntil;

    /** Use the same vacancy check at birth, after reload and while holding a pin.
     *  The egg clock clears a hatched clutch before the chicks run their goals. */
    private static boolean vacantBed(BlockState state) {
        return state.getBlock() instanceof BirdNestBlock
                &&(state.getValue(BirdNestBlock.KIND)==BirdNestBlock.Kind.SCRAPE
                    ||state.getValue(BirdNestBlock.KIND)==BirdNestBlock.Kind.CUP)
                &&state.getValue(BirdNestBlock.SPECIES)==BirdEggs.Species.CANARY&&BirdNestBlock.finished(state)
                &&BirdNestBlock.empty(state)&&state.getValue(BirdNestBlock.HATCH)==0;
    }

    /** At a chunk corner both parents may be loaded while the sight ray crosses an unloaded scrape.
     *  Walk only the cells vanilla will clip, so an unrelated missing corner cannot stop breeding. */
    static boolean courtshipLoaded(Vec3 from,Vec3 to,Predicate<BlockPos> loaded) {
        return BlockGetter.traverseBlocks(from,to,loaded,(check,p)->check.test(p)?null:Boolean.FALSE,check->Boolean.TRUE);
    }

    /** A seed-fed pair beside the same vacant shrub scrape can raise their one chick there.
     *  Only checked at birth. The existing ScrapeChick goal owns the pin and its release. */
    void tryScrape(ServerLevel level,Canary first,Canary second) {
        if(level.dimension()!=Level.OVERWORLD||!first.onGround()||!second.onGround()
                ||first.blockPosition().getY()!=second.blockPosition().getY()) return;
        for(var side:Direction.Plane.HORIZONTAL) {
            var pos=first.blockPosition().relative(side);
            if(pos.distManhattan(second.blockPosition())!=1||!level.hasChunkAt(pos)
                    ||!level.getWorldBorder().isWithinBounds(pos)) continue;
            var state=level.getBlockState(pos);
            if(!vacantBed(state)||state.getValue(BirdNestBlock.KIND)!=BirdNestBlock.Kind.SCRAPE) continue;
            // Same dry substrates as a generated canary scrape. Never move a chick onto a hot support.
            var floor=level.getBlockState(pos.below());
            if(!floor.is(Blocks.PODZOL)&&!floor.is(Blocks.COARSE_DIRT)&&!floor.is(Blocks.SAND)
                    &&!floor.is(Blocks.GRASS_BLOCK)&&!floor.is(Blocks.DIRT)) continue;
            if(!level.getEntitiesOfClass(LivingEntity.class,new AABB(pos),LivingEntity::isAlive).isEmpty()) continue;
            var at=Brood.pin(BirdNestBlock.Kind.SCRAPE,pos,null,null,0,0).point();
            if(!level.noCollision(this,getBoundingBox().move(at.subtract(position())))) continue;
            snapTo(at,getYRot(),0);
            return;
        }
    }

    /** Never settle in a different bird's bed or pull a moved chick back to an obsolete pin. */
    private final class ScrapeChick extends Goal {
        private final Brood.NestlingGoal brood=new Brood.NestlingGoal(Canary.this);
        ScrapeChick() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean settledAt(BlockPos pos) {
            return isAlive()&&!isPassenger()&&!mayBeLeashed()&&!isInWater()&&blockPosition().equals(pos)
                    &&level().hasChunkAt(pos)&&vacantBed(level().getBlockState(pos));
        }
        @Override public boolean canUse() {
            return isBaby()&&level().hasChunkAt(blockPosition())&&brood.canUse()&&settledAt(blockPosition());
        }
        @Override public boolean canContinueToUse() {
            return pinPoint()!=null&&brood.canContinueToUse()&&settledAt(BlockPos.containing(pinPoint()));
        }
        @Override public void start() {brood.start();}
        @Override public void tick() {
            if(canContinueToUse())brood.tick();
            else brood.stop();
        }
        @Override public void stop() {brood.stop();}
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
        goalSelector.addGoal(0,new ScrapeChick());
        goalSelector.addGoal(2,new Territory.ChaseGoal(this,this));
        goalSelector.addGoal(2,new Courtship.CourtshipGoal(this,this));
        goalSelector.addGoal(5,new FledglingGoal());
    }
    /** A chick free of its scrape but not yet grown walks about, close to the ground. */
    private final class FledglingGoal extends WaterAvoidingRandomStrollGoal {
        FledglingGoal() {super(Canary.this,.7);}
        private boolean free() {return isBaby()&&pinPoint()==null&&!crouching()&&replyUntil==0;}
        @Override public boolean canUse() {return free()&&super.canUse();}
        @Override public boolean canContinueToUse() {return free()&&super.canContinueToUse();}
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
            chick.replyUntil=0;
            chick.setDisplay(0);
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
    /** A full perch song or display, or a fledgling lifting its head for a brief reply. */
    public float sing() {return perchAct()==Act.SING?1F:display();}

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        tickOwn();
    }
    /** The server half of a tick, public so tests drive it. */
    public void tickOwn() {
        if(crouch()>0&&pinPoint()==null) setCrouch(canDuck()?crouch()-1:0);
        float reply=0;
        if(replyUntil!=0) {
            if(canAnswer()) reply=replyPose(replyUntil-level().getGameTime());
            if(reply==0) replyUntil=0;
        }
        setDisplay(life.displaying()?1F:reply);
        if(perchAct()==Act.SING) {
            if(actTicks()==2) song();
            if(perched()&&actTicks()==Act.SING.ticks-1) finishSong();
        }
        if(level() instanceof ServerLevel level) seedPeck(level);
    }

    private static final int REPLY_TICKS=14,REPLY_REST=200;

    static float replyPose(long left) {
        if(left<=0||left>REPLY_TICKS) return 0;
        return Math.min(1,Math.min((REPLY_TICKS+1-left)/4F,left/5F));
    }

    private boolean canAnswer() {
        return canDuck()&&!crouching()&&!beg()&&lesson.teacher()==null&&!isSilent()&&!mayBeLeashed();
    }

    /** Like the seed lesson, any visible adult can teach. Only a completed perch song prompts a call. */
    void finishSong() {
        if(level().isClientSide()||isBaby()||!isAlive()||isNoAi()||isSilent()||hurtTime>0||flying()
                ||isPassenger()||isInWater()||isOnFire()||getTarget()!=null||life.displaying()) return;
        long now=level().getGameTime();
        if(now<nextReply) return;
        nextReply=now+REPLY_REST;
        double range=Brood.ALARM_RADIUS;
        Canary child=null;
        for(var chick:level().getEntitiesOfClass(Canary.class,getBoundingBox().inflate(range),
                c->now>=c.nextReply&&c.canAnswer()&&c.distanceToSqr(this)<=range*range&&c.hasLineOfSight(this))) {
            if(child==null||distanceToSqr(chick)<distanceToSqr(child)) child=chick;
        }
        if(child==null) return;
        child.nextReply=now+REPLY_REST;
        child.replyUntil=now+REPLY_TICKS;
        child.getNavigation().stop();
        child.getLookControl().setLookAt(this,40,30);
        child.setDisplay(replyPose(REPLY_TICKS));
        child.playSound(WildlifeSounds.CANARY_CALL,.36F,1.18F);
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
                &&!flying()&&!perched()&&!nestBusy()&&!life.displaying()&&pinPoint()==null;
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
            if(pinPoint()==null) setBeg(lesson.watching(now));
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

    // ---------------------------------------------------------------- the scrape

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

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        // SmallFaunaStock sets its own tag before this hook. Natural birds may build a nest.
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
        // Untagged residents also keep their original yellow plumage.
        freshCoat = false;
        super.readAdditionalSaveData(input);
        // Older natural spawns carried the visitor tag even though no stock created them.
        if (!stocked && input.getBooleanOr("WildAmbient",false)) removeTag(LandStock.TAG);
        life.load(input);
    }
}
