package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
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
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.bird.OstrichClutch;
import org.realisticworldgen.fabric.mob.DustRollGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.GrazeGoal;
import org.realisticworldgen.fabric.mob.Herd;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.ScatterGoal;

import java.util.UUID;

/** LARGE FAUNA 2, LF2-B5 (design/large-fauna-2/ostrich.md, run 1). THE OSTRICH AS A RUNNER: the fastest thing on the savanna.
 *
 *  <ul>
 *  <li><b>It outruns you.</b> It is the first grazer to go: the {@link Minds#OSTRICH} mind flees a person at SIXTEEN blocks (the others wait
 *      for 14 or less) and hears another kind's alarm (the giraffe's) through {@code Mind.overheard}. Fleeing it SPRINTS: {@link Sprint} is a
 *      pure clock, {@link #SPRINT_TICKS} (200) at {@link #SPRINT_SPEED}, a horse's gallop beaten, then {@link #TIRED_TICKS} at a walking
 *      pace before the next burst.</li>
 *  <li><b>Hit, it runs; it never kicks.</b> It has no attack attribute and no attack goal (the kick belongs to the held nest card LF2-B5b:
 *      a survival or adventure player within 3 of a sat scrape, 20 tell ticks first, {@code ATTACK_DAMAGE} 3 through {@code doHurtTarget}).</li>
 *  <li>Wild pairs may start one protected scrape on open ground. Stocked animals never build.
 *      Seed breeding still produces a chick directly.</li>
 *  <li><b>Size.</b> .9 x 2.2 (a camel's height); the chick is {@value #CHICK_SCALE} of it and follows the cock ({@link FollowMotherGoal}).</li>
 * </ul>
 *  THE RENDER CONTRACT: {@link Work}, {@link #male()}, {@link #individual()}; the client half is {@code OstrichRenderState}. */
public final class Ostrich extends Animal implements Herd,Mind.Holder,MobBehaviour.Alarmable,MobBehaviour.Busy,DustRollGoal.Roller,OstrichClutch.Bird {
    /** The states of the page (section 9): idle (head turns), walk, run (wings out), peck, sit_nest, tell_wings, kick, dust_roll, sleep. SIT_NEST is used for
     *  brooding. TELL_WINGS and KICK remain reserved. New values go on the END. */
    public enum Work {IDLE,WALK,RUN,PECK,SIT_NEST,TELL_WINGS,KICK,DUST_ROLL,SLEEP}

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Ostrich.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Ostrich.class,EntityDataSerializers.BOOLEAN);

    // ---------------------------------------------------------------- the numbers
    public static final float WIDE=.9F,TALL=2.2F,CHICK_SCALE=.3F;
    public static final double HEALTH=24,FOLLOW=40,KNOCKBACK=.3;
    /** The movement attribute in each of the three paces. A horse's best is .3375; the sprint beats it once the run's factor ({@link #RUN}) is on. */
    public static final double CALM_SPEED=.12,SPRINT_SPEED=.30,TIRED_SPEED=.07;
    /** The speed factors the goals use: the stroll, the walk to a patch, the run from a threat. */
    public static final double STROLL=.7,WALK=.8,RUN=1.5;
    /** Ground speed in blocks a tick over which the legs run (the sprint is about .97, a tired flight about .23). */
    public static final double RUNS_AT=.4;
    /** {@link Herd}: a grown ostrich is past a pack, a chick is not; both outrun wolves. */
    public static final double GROWN_STAND=2.5,CHICK_STAND=.6,GROWN_GALLOP=.55,CHICK_GALLOP=.30;
    /** How close a wolf frightens the scatter, and how long it runs on. */
    public static final double FRIGHTENED=24;
    public static final int RUNS_ON=120;

    /** THE SPRINT CLOCK, pure: {@code ran} ticks spent sprinting in this burst, {@code tired} ticks of walking pace left. */
    public record Sprint(int ran,int tired) {
        public static final Sprint FRESH=new Sprint(0,0);
        public enum Pace {CALM,SPRINT,TIRED}
        /** The pace now: tired beats fleeing beats calm. */
        public Pace pace(boolean fleeing) {return tired>0?Pace.TIRED:fleeing?Pace.SPRINT:Pace.CALM;}
        /** One tick on. A fleeing, rested ostrich sprints; on the {@link #SPRINT_TICKS}th tick of it, it is tired for {@link #TIRED_TICKS}. Tiredness runs
         *  down whether it is still chased or not, and a burst that ended early is forgotten two ticks to a tick it was run. */
        public Sprint next(boolean fleeing) {
            if(tired>0) return new Sprint(0,tired-1);
            if(!fleeing) return new Sprint(Math.max(0,ran-2),0);
            int run=ran+1;
            return run>=SPRINT_TICKS?new Sprint(0,TIRED_TICKS):new Sprint(run,0);
        }
        public double speed(boolean fleeing) {
            return switch(pace(fleeing)) {case SPRINT->SPRINT_SPEED;case TIRED->TIRED_SPEED;case CALM->CALM_SPEED;};
        }
    }
    /** A 200-tick sprint, then a walk of 300 ticks. */
    public static final int SPRINT_TICKS=200,TIRED_TICKS=300;

    private Mind mind;
    private int alarm,cockLook;
    private long lastBoom=Long.MIN_VALUE;
    private Sprint sprint=Sprint.FRESH;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private boolean rolling;
    private UUID cock;
    private LivingEntity cockCached;
    private Ostrich teacher;
    private int nextLesson,peckAt;
    static final int CHICK_PECK=30;

    public Ostrich(EntityType<? extends Ostrich> type,Level level) {super(type,level);}

    /** No ATTACK_DAMAGE: it cannot hurt anything (the kick is the nest card's, and goes through {@code doHurtTarget} with a damage attribute of its own). */
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,CALM_SPEED)
                .add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.FOLLOW_RANGE,FOLLOW);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.OSTRICH,random);return mind;}

    // Includes flock chicks and stocked birds. Never reopen a draw on a saved or moved bird.
    private enum CoatDraw { NEW, FLOCK, CLOSED }
    private CoatDraw coatDraw=CoatDraw.NEW;

    boolean claimFlockCoat() {
        boolean fresh=coatDraw==CoatDraw.FLOCK;
        coatDraw=CoatDraw.CLOSED;
        return fresh;
    }

    // Only adults from a fresh natural flock may start a scrape. Unknown provenance stays read-only.
    private OstrichScrapeGoal scrape;
    private boolean wild;
    boolean laid; // per parent, survives a broken or carried-off clutch

    boolean availableForScrape() {
        return wild&&!isBaby()&&isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&!isInLove()&&!isOnFire()
                &&!isInWater()&&!isInLava()&&!alarmed()&&!rolling&&hurtTime==0&&mind().fear()<.2F
                &&broodChick==null&&getTarget()==null&&!LandStock.stocked(this)&&!hasCustomName()
                &&!WildlifeCourtship.seeking(this,level().getGameTime());
    }
    @Override public boolean guarding(BlockPos pos) {return scrape!=null&&scrape.guarding(pos);}
    @Override public void hatch(boolean male,UUID father) {setMale(male);cock=father;}

    @Override public void onRemoval(RemovalReason reason) {
        if(scrape!=null) scrape.stop();
        super.onRemoval(reason);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        var wiring=Minds.wire(this,mind(),goalSelector).wary(1,RUN,null);
        goalSelector.addGoal(1,new ScatterGoal(this,RUN,FRIGHTENED,RUNS_ON,Ostrich::wolfAfraid));
        goalSelector.addGoal(3,new FollowMotherGoal(this,this::watchCock,6,2.5,1.0,1.4));
        wiring.drink(4,WALK);
        goalSelector.addGoal(4,scrape=new OstrichScrapeGoal(this));
        goalSelector.addGoal(5,new GrazeGoal(this,this,.6,()->mind().hunger()>.35F&&mind().fear()<.4F,GrazeGoal::forage,worth->mind().ate(null,Math.min(.4F,worth*.1F))));
        goalSelector.addGoal(6,new DustRollGoal(this,.7,()->!isBaby()&&mind().fear()<.2F&&mind().awake(this)>.6,
                ()->mind().fear()>=.3F||getLastHurtByMob()!=null,this));
        wiring.cohesion(5,1.0).rest(7);
        goalSelector.addGoal(8,new WaterAvoidingRandomStrollGoal(this,STROLL,100));
    }
    /** What starts the scatter: a wolf that is not somebody's. (A person or a cat is the mind's.) */
    public static boolean wolfAfraid(Entity entity) {return entity instanceof Wolf wolf&&!wolf.isTame();}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.IDLE.ordinal());
        data.define(MALE,false);
    }

    // ---------------------------------------------------------------- what the client reads (the render contract)

    public Work work() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    /** The cock (black, white plumes); the hen is the same grid in the grey-brown palette. */
    public boolean male() {return entityData.get(MALE);}
    public void setMale(boolean male) {entityData.set(MALE,male);}
    /** 0 to 1 from the UUID: puts the head turn and the peck out of step with the next ostrich. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}
    private void setWork(Work next) {if(work()!=next) entityData.set(WORK,(byte)next.ordinal());}

    // ---------------------------------------------------------------- what a pack sees

    @Override public Answer answer() {return Answer.SCATTER;}
    @Override public double stand() {return isBaby()?CHICK_STAND:GROWN_STAND;}
    @Override public double gallop() {
        double health=getHealth()/Math.max(1,getMaxHealth());
        return (isBaby()?CHICK_GALLOP:GROWN_GALLOP)*(.55+.45*Math.clamp(health,0,1));
    }
    @Override public boolean holding() {return false;}
    @Override public void tested(Entity by) {setAlarm(true);alarm=Math.max(alarm,MobBehaviour.SEARCH_EVERY*3);}
    @Override public void setAlarm(boolean alarmed) {
        if(!alarmed) return;
        if(alarm==0&&!isBaby()) SavannaCalls.play(this,BigFaunaCall.OSTRICH_HISS,.69F);
        alarm=Math.max(alarm,40);
    }
    @Override public boolean alarmed() {return alarm>0;}
    @Override public void setDoing(MobBehaviour.Doing doing) {
        this.doing=doing;
        mind().rest(doing==MobBehaviour.Doing.REST||doing==MobBehaviour.Doing.SLEEP);
    }
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {}
    @Override public void rolling(boolean on) {rolling=on;}

    // ---------------------------------------------------------------- the cock a chick keeps by

    /** The cock a chick follows: the one it was born to, else the nearest grown cock within 12 (looked for every 100 ticks). */
    private LivingEntity cockNow() {
        if(!isBaby()||level().isClientSide()) return null;
        if(cock!=null&&level() instanceof ServerLevel server&&server.getEntity(cock) instanceof Ostrich born&&born.isAlive()) return born;
        if(--cockLook>0) return cockCached!=null&&cockCached.isAlive()?cockCached:null;
        cockLook=100;
        cockCached=null;
        double best=Double.MAX_VALUE;
        for(var other:level().getEntitiesOfClass(Ostrich.class,getBoundingBox().inflate(12),o->o!=this&&!o.isBaby()&&o.male()&&o.isAlive())) {
            double d=distanceToSqr(other);
            if(d<best) {best=d;cockCached=other;}
        }
        return cockCached;
    }

    // Use the follow goal's existing lookup. It also runs when the chick is already close enough.
    private LivingEntity watchCock() {
        var father=cockNow();
        if(teacher==null&&tickCount>=nextLesson&&father instanceof Ostrich adult
                &&adult.doing==MobBehaviour.Doing.GRAZE&&(cock==null||cock.equals(adult.getUUID()))) {
            nextLesson=tickCount+60;
            if(canCopy(adult)&&canWatch(adult)) {
                teacher=adult;
                peckAt=tickCount+peckDelay(tickCount,individual());
            }
        }
        return father;
    }
    // Wait at least four ticks, then start at the upright end of the chick's own peck cycle.
    static int peckDelay(int age,float individual) {
        return 4+Math.floorMod(-age-Math.round(CHICK_PECK*individual)-4,CHICK_PECK);
    }
    private boolean settled() {
        return isAlive()&&!isNoAi()&&!alarmed()&&!rolling&&!isPassenger()&&!isInLove()
                &&onGround()&&!isInWater()&&!isInLava()&&!isOnFire()&&hurtTime==0
                &&getNavigation().isDone()&&getDeltaMovement().horizontalDistanceSqr()<=.0004&&mind().fear()<.2F;
    }
    private boolean canCopy(Ostrich adult) {
        if(!isBaby()||adult.isBaby()||!adult.male()||adult.level()!=level()||adult.isInvisible()
                ||doing!=MobBehaviour.Doing.IDLE||adult.doing!=MobBehaviour.Doing.GRAZE
                ||!settled()||!adult.settled()||mind().need()!=Mind.Need.NONE)return false;
        double d=distanceToSqr(adult);
        return d>=4&&d<=20.25&&Math.abs(getY()-adult.getY())<=.5;
    }
    private boolean canWatch(Ostrich adult) {
        return level().hasChunksAt(Mth.floor(Math.min(getX(),adult.getX())-1e-5),Mth.floor(Math.min(getZ(),adult.getZ())-1e-5),
                Mth.floor(Math.max(getX(),adult.getX())+1e-5),Mth.floor(Math.max(getZ(),adult.getZ())+1e-5))
                &&hasLineOfSight(adult);
    }
    private boolean grassAtBill() {
        float yaw=yBodyRot*Mth.DEG_TO_RAD;
        if(Math.abs(getY()-getBlockY())>.01)return false;
        // The two-unit-wide bill touches 0.32 to 0.38 blocks ahead. Include edges across a block seam.
        double x=getX()-.35*Mth.sin(yaw),z=getZ()+.35*Mth.cos(yaw);
        for(var patch:BlockPos.betweenClosed(BlockPos.containing(x-.08,getY(),z-.08),BlockPos.containing(x+.08,getY(),z+.08))) {
            if(!level().hasChunkAt(patch))return false;
            var plant=level().getBlockState(patch);
            if(!plant.isAir()&&!plant.is(Blocks.SHORT_GRASS))return false;
            var floor=level().getBlockState(patch.below());
            if(!floor.is(Blocks.GRASS_BLOCK)&&!floor.is(Blocks.MOSS_BLOCK)&&!floor.is(Blocks.PODZOL))return false;
        }
        return true;
    }
    // Pose only. A practice peck never takes a bite, sets a need or claims a patch.
    private Work lesson(Work normal) {
        if(teacher==null)return normal;
        int elapsed=tickCount-peckAt;
        if(normal!=Work.IDLE||elapsed>=CHICK_PECK||!canCopy(teacher)
                ||elapsed>=0&&elapsed%5==0&&(!grassAtBill()||!canWatch(teacher))) {
            teacher=null;
            return normal;
        }
        if(elapsed<0)return normal;
        if(elapsed==0)nextLesson=tickCount+600;
        return Work.PECK;
    }

    // A seed-fed family can use bare ground without writing a nest or adopting another bird's clutch.
    // Try just the space between the parents, before adding the existing chick. Return its sitter.
    private UUID broodChick;
    private long broodUntil;

    Ostrich placeBetween(ServerLevel level,Ostrich first,Ostrich second) {
        if(level.dimension()!=Level.OVERWORLD||first.male()==second.male()||!first.onGround()||!second.onGround()
                ||first.getBlockY()!=second.getBlockY()||!first.atGroundHeight()||!second.atGroundHeight()) return null;
        var middle=BlockPos.containing(first.position().lerp(second.position(),.5));
        if(first.blockPosition().distManhattan(middle)!=1||second.blockPosition().distManhattan(middle)!=1
                ||!level.getWorldBorder().isWithinBounds(middle)||!openGround(level,middle)
                ||!openGround(level,first.blockPosition())||!openGround(level,second.blockPosition())) return null;
        var at=net.minecraft.world.phys.Vec3.atBottomCenterOf(middle);
        var box=getBoundingBox().move(at.subtract(position()));
        if(!level.noCollision(this,box)||!level.getEntitiesOfClass(LivingEntity.class,box.inflate(.1),LivingEntity::isAlive).isEmpty()) return null;
        snapTo(at,getYRot(),0);
        return first.male()==Lion.daylight(level.getDefaultClockTime())?second:first;
    }

    private boolean atGroundHeight() {return Math.abs(getY()-getBlockY())<.01;}

    private static boolean openGround(Level level,BlockPos p) {
        if(!level.hasChunkAt(p)||!level.getBlockState(p).isAir()||!level.getBlockState(p.above()).isAir()||!level.canSeeSky(p)) return false;
        var under=level.getBlockState(p.below());
        return under.is(Blocks.GRASS_BLOCK)||under.is(Blocks.DIRT)||under.is(Blocks.COARSE_DIRT)
                ||under.is(Blocks.SAND)||under.is(Blocks.RED_SAND);
    }

    void tend(UUID chick) {
        broodChick=chick;
        // A recently fed wild bird may need ~24 ten-tick sense checks to settle.
        broodUntil=level().getGameTime()+300;
    }

    // One cycle of the existing sitting pose. No pin, path order or persistent claim.
    private Work broodPose(Work normal) {
        if(broodChick==null) return normal;
        long now=level().getGameTime();
        if((normal!=Work.IDLE&&normal!=Work.SLEEP)||getTarget()!=null||isBaby()||hurtTime>0
                ||(doing!=MobBehaviour.Doing.IDLE&&doing!=MobBehaviour.Doing.REST&&doing!=MobBehaviour.Doing.SLEEP)
                ||now>broodUntil||male()==Lion.daylight(level().getDefaultClockTime())
                ||!(level() instanceof ServerLevel server)||!(server.getEntity(broodChick) instanceof Ostrich chick)
                ||!chick.isAlive()||!chick.isBaby()||chick.isPassenger()||chick.hurtTime>0
                ||distanceToSqr(chick)>2.25||Math.abs(getY()-chick.getY())>.01
                ||blockPosition().distManhattan(chick.blockPosition())!=1) {
            broodChick=null;
            return normal;
        }
        boolean sitting=work()==Work.SIT_NEST;
        if(!settled()||chick.alarmed()) {
            if(sitting) broodChick=null;
            return normal;
        }
        if(!openGround(level(),blockPosition())||!openGround(level(),chick.blockPosition())) {
            broodChick=null;
            return normal;
        }
        if(!sitting) broodUntil=now+99;
        return Work.SIT_NEST;
    }

    // ---------------------------------------------------------------- the tick

    /** Pure: the state to show, in the order of what beats what. {@code speed} is blocks per tick on the ground. */
    public static Work workFor(boolean rolling,MobBehaviour.Doing doing,double speed) {
        if(rolling) return Work.DUST_ROLL;
        if(speed>RUNS_AT) return Work.RUN;
        if(speed>.02) return Work.WALK;
        if(doing==MobBehaviour.Doing.SLEEP) return Work.SLEEP;
        if(doing==MobBehaviour.Doing.GRAZE) return Work.PECK;
        return Work.IDLE;
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        if(alarm>0) alarm--;
        boolean fleeing=alarm>0;
        sprint=sprint.next(fleeing);
        var speedNow=getAttribute(Attributes.MOVEMENT_SPEED);
        double want=sprint.speed(fleeing);
        if(speedNow.getBaseValue()!=want) speedNow.setBaseValue(want);
        double speed=getDeltaMovement().horizontalDistance();
        if(Mth.abs((float)speed)>.02&&doing==MobBehaviour.Doing.SLEEP) doing=MobBehaviour.Doing.IDLE;
        setWork(scrape.sitting()?Work.SIT_NEST:broodPose(lesson(workFor(rolling,doing,speed))));
        if(!fleeing&&(work()==Work.IDLE||work()==Work.PECK||work()==Work.WALK)) {
            if(isBaby()) {
                if(SavannaCalls.due(this,740)) SavannaCalls.play(this,BigFaunaCall.OSTRICH_CHICK_PEEP,.43F);
            } else if(male()&&SavannaCalls.due(this,1260)) {
                long clock=level().getDefaultClockTime();
                if(CanyonWren.dawn(clock)&&lastBoom!=SavannaCalls.morning(clock)&&SavannaCalls.canCall(this)) {
                    lastBoom=SavannaCalls.morning(clock);
                    SavannaCalls.play(this,BigFaunaCall.OSTRICH_BOOM,.83F);
                }
            }
        }
    }

    @Override protected void playStepSound(BlockPos pos,BlockState state) {
        if(work()==Work.RUN&&onGround()&&!isInWater())
            SavannaCalls.play(this,BigFaunaCall.OSTRICH_FOOTFALL_RUN,.38F);
        else super.playStepSound(pos,state);
    }
    public Sprint sprint() {return sprint;}

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The hot savanna column ({@link OstrichContent#onSavanna}), asked of the planet model at the column. */
    public static boolean checkSpawnRules(EntityType<Ostrich> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return OstrichContent.onSavanna(level,pos);
    }
    /** The first of a group is the cock; one group in three comes with chicks; a hen is a hen. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData data) {
        boolean first=!(data instanceof AgeableMob.AgeableMobGroupData group)||group.getGroupSize()==0;
        if(data==null) data=new AgeableMob.AgeableMobGroupData(random.nextInt(3)==0,.4F);
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        setMale(first&&!isBaby());
        boolean flock=reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION;
        if(coatDraw==CoatDraw.NEW) coatDraw=flock?CoatDraw.FLOCK:CoatDraw.CLOSED;
        wild=flock&&!isBaby()&&!LandStock.stocked(this);
        return out;
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.WHEAT_SEEDS)||stack.is(Items.BEETROOT_SEEDS);}
    @Override public net.minecraft.world.InteractionResult mobInteract(Player player,net.minecraft.world.InteractionHand hand) {
        boolean food=isFood(player.getItemInHand(hand));
        var result=super.mobInteract(player,hand);
        if(food&&result.consumesAction()&&!level().isClientSide()) mind().fedBy(this,player);
        return result;
    }
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=OstrichContent.OSTRICH.create(level,EntitySpawnReason.BREEDING);
        if(child!=null) {
            child.setMale(random.nextBoolean());
            if(male()) child.cock=getUUID();
            else if(other instanceof Ostrich father&&father.male()) child.cock=father.getUUID();
        }
        LandStock.inherit(this,other,child);
        return child;
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Male",male());
        if(wild) output.putBoolean("WildOstrich",true);
        if(laid) output.putBoolean("OstrichClutch",true);
        if(cock!=null) output.putString("Cock",cock.toString());
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(MALE,input.getBooleanOr("Male",false));
        var c=input.getStringOr("Cock","");
        try {cock=c.isEmpty()?null:UUID.fromString(c);} catch(IllegalArgumentException e) {cock=null;}
        mind().load(input);
        coatDraw=CoatDraw.CLOSED;
        wild=input.getBooleanOr("WildOstrich",false);
        laid=input.getBooleanOr("OstrichClutch",false);
        alarm=0;rolling=false;sprint=Sprint.FRESH;
        teacher=null;nextLesson=peckAt=0;broodChick=null;
    }

    @Override protected float getSoundVolume() {return .7F;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean canBeLeashed() {return false;}
    /** Not rideable. */
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}

    private static final EntityDimensions CHICK=EntityDimensions.scalable(WIDE*CHICK_SCALE,TALL*CHICK_SCALE).withEyeHeight(TALL*CHICK_SCALE*.9F);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?CHICK:super.getDefaultDimensions(pose);}
}
