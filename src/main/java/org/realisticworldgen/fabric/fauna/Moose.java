package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.GrazeGoal;
import org.realisticworldgen.fabric.mob.HeldSaltGoal;
import org.realisticworldgen.fabric.mob.Herd;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Tell;
import org.realisticworldgen.fabric.mob.WadeControl;
import org.realisticworldgen.fabric.mob.WadeFeedGoal;
import org.realisticworldgen.fabric.season.Seasons;

import java.util.List;
import java.util.UUID;

/** BIG FAUNA BF-B2 (1.3). THE MOOSE: the largest deer, a tall dark animal of the taiga lake that wades belly-deep and eats the water
 *  plants with its head under.
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li>WADES AND FEEDS ({@link WadeFeedGoal}): finds a claimed, jittered spot where the water is a wader's depth with duckweed or lily
 *      pads within 3, wades in on the bed ({@link WadeControl}, wade mode: a 2.2-tall body stands in water up to
 *      {@link #WADING_DEPTH} deep and floats, head up, only above it), dips its head for 3 to 6 seconds and eats one duckweed block
 *      or only nibbles a lily pad (the pad stays). A waterline of {@link #WATERLINE} blocks over the feet is the number the model's
 *      wade_feed pose is judged against.</li>
 *  <li>DRINKS, GRAZES, BROWSES ({@link Minds#MOOSE}): the shared drink, graze and forage goals.</li>
 *  <li>At twilight a passing adult can stop at an exposed salt surface ({@link MooseSaltGoal}).</li>
 *  <li>WOLVES meet a stand: a grown moose answers {@link Herd.Answer#RING} with a {@link #stand()} no pack of three commits to; the
 *      calf is the only thing a pack wants.</li>
 *  <li>A COW WITH A CALF guards it ({@link MooseGuardGoal}): a 20-tick tell, then one short charge, never on Peaceful.</li>
 *  <li>THE BULL'S RACK follows the LOCAL month ({@link MooseRack}): none January to March, velvet April to August, hard September
 *      to December; cows and calves never carry one.</li>
 *  </ul>
 *  The render contract is {@link #work()}, {@link #rack()}, {@link #male()}, {@link #tellSync()}, {@link #feedPhase()} and
 *  {@link #individual()}; the client reads them in {@code MooseRenderState}. */
public final class Moose extends Animal implements Mind.Holder,Herd,MobBehaviour.Alarmable,MobBehaviour.Busy,WadeFeedGoal.Feeder {
    /** Every state the model draws that the server decides (walk, trot and gallop are read from the speed on the client). */
    public enum Work {IDLE,SWIM,WADE,WADE_FEED,GRAZE,BROWSE,STAND,CHARGE,SLEEP}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Moose.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> RACK=SynchedEntityData.defineId(Moose.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> FEED=SynchedEntityData.defineId(Moose.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Moose.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> TELL=SynchedEntityData.defineId(Moose.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> SALT=SynchedEntityData.defineId(Moose.class,EntityDataSerializers.BYTE);

    /** Hitbox (design 1.0): 1.4 wide, 2.2 tall; a calf is half. */
    public static final float WIDE=1.4F,TALL=2.2F,EYES=1.95F,CALF_WIDE=.72F,CALF_TALL=1.1F;
    /** Health, speed, knockback resistance. */
    public static final double HEALTH=36,SPEED=.24,KNOCKBACK=.4;
    /** The water over the feet at which the wade_feed pose is declared (the mouth is judged a block under it). */
    public static final double WATERLINE=1.25;
    /** The deepest water it stands in (WadeControl's wading line for this body). */
    public static final double WADING_DEPTH=WadeControl.wadingDepth(TALL);
    /** {@link Herd#stand} for a grown one and a calf, and the gallop a pack measures (a moose outruns nothing it needs to). */
    public static final double GROWN_STAND=3.0,CALF_STAND=.8,GROWN_GALLOP=.34,CALF_GALLOP=.26;
    /** The share of bulls (decided once, at spawn). */
    public static final double BULLS=.5;

    private Mind mind;
    private final WadeControl wade=new WadeControl(WadeControl.Mode.WADE,TALL);
    private MooseGuardGoal guard;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private boolean feeding,charging;
    private float feedPhase;
    private int alarm;
    private float lick,lickO;
    private float graze=-1,grazeO;
    // Retain the incoming gait while its stride winds down through the idle threshold.
    private float grazeApproach;
    private Shore shore;
    private int layers;

    public Moose(EntityType<? extends Moose> type,Level level) {
        super(type,level);
        // Water is where it works: it wades and swims, so water does not cost it a step.
        setPathfindingMalus(PathType.WATER,0F);
        setPathfindingMalus(PathType.WATER_BORDER,0F);
    }
    @Override protected PathNavigation createNavigation(Level level) {
        return new GuardTarget.Navigation(this,level);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.ATTACK_DAMAGE,MooseGuardGoal.DAMAGE)
                .add(Attributes.ATTACK_KNOCKBACK,1.2)
                .add(Attributes.FOLLOW_RANGE,24)
                .add(Attributes.STEP_HEIGHT,1.0);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.MOOSE,random);return mind;}

    /** The guard, stand, wade-feed, drink, graze, browse and rest take priority over salt and roaming. */
    @Override protected void registerGoals() {
        guard=new MooseGuardGoal(this);
        goalSelector.addGoal(1,guard);
        var wiring=Minds.wire(this,mind(),goalSelector).wary(1,1.4,null);
        goalSelector.addGoal(3,new WadeFeedGoal(this,mind(),this,.8,m->!guarding()));
        wiring.drink(4,.9);
        HeldSaltGoal.install(goalSelector,4,this,()->freeForSalt()&&!isInPowderSnow
                &&mind().fear()<.2F&&!mind().wants(Mind.Need.SAFETY));
        goalSelector.addGoal(5,new GrazeGoal(this,this,.7,()->mind().hunger()>.35F&&!baby(),GrazeGoal::forage,
                worth->mind().ate(null,Math.min(.4F,worth*.1F))));
        wiring.forage(5,.8,Minds.BROWSE).rest(6);
        goalSelector.addGoal(7,new MooseSaltGoal(this,()->SaigaRoute.Sites.registered(level())));
        goalSelector.addGoal(7,new WaterAvoidingRandomStrollGoal(this,.7,120));
        goalSelector.addGoal(8,new LookAtPlayerGoal(this,Player.class,10));
        goalSelector.addGoal(9,new RandomLookAroundGoal(this));
    }
    private boolean baby() {return isBaby();}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)0);
        data.define(RACK,(byte)0);
        data.define(FEED,(byte)0);
        data.define(MALE,false);
        data.define(TELL,0);
        data.define(SALT,(byte)-1);
    }

    // ---------------------------------------------------------------- the render contract

    public Work work() {
        int i=entityData.get(WORK);
        return Work.values()[Math.clamp(i,0,Work.values().length-1)];
    }
    public MooseRack rack() {
        int i=entityData.get(RACK);
        return MooseRack.values()[Math.clamp(i,0,MooseRack.values().length-1)];
    }
    /** Whether it is a bull (calves are decided when they grow, by their sex at birth). */
    public boolean male() {return entityData.get(MALE);}
    /** The synced tell number ({@link Tell#sync}): 0, or 1 plus the ticks the tell has run. */
    public int tellSync() {return entityData.get(TELL);}
    /** 0 to 1 through the head-under dip of a wade-feed. */
    public float feedPhase() {return entityData.get(FEED)/100F;}
    /** -1 off, 0 exposed rock, 1..3 dry salt pile layers. Retain the height as the head rises. */
    void salt(int height) {entityData.set(SALT,(byte)height);}
    public float lick(float partial) {return lickO+(lick-lickO)*partial;}
    public int saltLayers() {return layers;}
    /** Client pose only. Begin on the observed side of the motion when first tracking a grazer. */
    public float graze(float partial) {
        return graze<0?-1:grazeO+(graze-grazeO)*partial;
    }
    public float grazeApproach() {return grazeApproach;}
    private void easeGraze() {
        int code=entityData.get(WORK);
        boolean down=code==Work.GRAZE.ordinal();
        if(!down&&code!=Work.IDLE.ordinal()&&code!=Work.WADE.ordinal()&&code!=Work.STAND.ordinal()) {
            grazeO=graze=0;
            return;
        }
        grazeO=graze<0?(down?1:0):graze;
        if(down&&grazeO==0)grazeApproach=walkAnimation.speed(0);
        graze=Math.clamp(grazeO+(down?.0625F:-.125F),0,1);
    }
    /** Client tick samples for a single depth refresh. Keep the incoming dry gait
     *  on a short crossing, and the last feeding phase if a dip is interrupted. */
    public static final class Shore {
        public static final int TICKS=WadeControl.REFRESH+1;
        public static final float WALK_FROM=.04F,TROT_FROM=.45F,GALLOP_FROM=.8F;
        public static int stride(float speed) {
            return speed>=GALLOP_FROM?2:speed>=TROT_FROM?1:speed>=WALK_FROM?0:-1;
        }
        private final int[] work=new int[TICKS+1];
        private final float[] speed=new float[TICKS+1];
        private int left=-1,last=Work.IDLE.ordinal();
        private float phase,phaseO;

        public void tick(int code,float feed,float before,float after) {
            boolean water=code==Work.SWIM.ordinal()||code==Work.WADE_FEED.ordinal()||code==Work.WADE.ordinal();
            if(water&&left<=0) {
                java.util.Arrays.fill(work,left<0?code:last);
                java.util.Arrays.fill(speed,before);
                phase=feed;
            }
            boolean land=code==Work.IDLE.ordinal()||code==Work.GRAZE.ordinal();
            // Let the last change of gait finish before handing control back to dry motion.
            boolean changing=left>0&&land&&(code!=work[0]||stride(after)!=stride(before));
            left=water||changing?TICKS+1:land?Math.max(0,left-1):0;
            last=land?code:Work.IDLE.ordinal();
            if(left==0)return;
            System.arraycopy(work,0,work,1,TICKS);
            System.arraycopy(speed,0,speed,1,TICKS);
            work[0]=code;
            speed[0]=after;
            phaseO=phase;
            if(code==Work.WADE_FEED.ordinal()) {
                phase=feed;
                if(work[1]!=code)phaseO=phase;
            }
        }
        public boolean active() {return left>0;}
        public int lastLand() {return last;}
        public int work(int ago) {return work[ago];}
        public float speed(int ago) {return speed[ago];}
        public float phase(float t) {return phaseO+(phase-phaseO)*t;}
    }
    public Shore shore() {return shore;}

    void easeSalt() {
        lickO=lick;
        int height=entityData.get(SALT);
        if(height>=0) layers=height;
        lick=Math.clamp(lick+(height>=0?.0625F:-.08334F),0,1);
    }
    boolean freeForSalt() {return !charging&&!feeding&&tellSync()==0&&doing==MobBehaviour.Doing.IDLE&&!alarmed();}
    /** 0 to 1 from the UUID: puts its ear flicks and glances out of step with the next moose. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- behaviour seams

    /** Whether it is a grown cow (the only one that guards). */
    public boolean guards() {return !male()&&!isBaby();}
    private boolean guarding() {return guard!=null&&charging;}
    /** The nearest calf of its kind within {@code reach}, or null. */
    public Moose calfNear(double reach) {
        List<Moose> calves=level().getEntitiesOfClass(Moose.class,getBoundingBox().inflate(reach),m->m!=this&&m.isBaby()&&m.isAlive());
        Moose best=null;double bestD=Double.MAX_VALUE;
        for(var c:calves) {double d=distanceToSqr(c);if(d<bestD) {bestD=d;best=c;}}
        return best;
    }
    public void setTell(Tell tell) {
        entityData.set(TELL,tell==null?0:tell.sync());
    }
    public void setCharging(boolean on) {charging=on;}
    @Override public void feeding(boolean headUnder,float phase) {
        feeding=headUnder;feedPhase=headUnder?phase:0;
    }
    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {}

    // ---------------------------------------------------------------- what a pack sees

    @Override public Answer answer() {return Answer.RING;}
    @Override public double stand() {return isBaby()?CALF_STAND:GROWN_STAND;}
    @Override public double gallop() {
        double health=getHealth()/Math.max(1,getMaxHealth());
        return (isBaby()?CALF_GALLOP:GROWN_GALLOP)*(.55+.45*Math.clamp(health,0,1));
    }
    /** A grown moose that has seen the pack stands and faces it. */
    @Override public boolean holding() {return !isBaby()&&alarm>0;}
    @Override public void tested(Entity by) {setAlarm(true);alarm=Math.max(alarm,MobBehaviour.SEARCH_EVERY*3);}
    @Override public void setAlarm(boolean alarmed) {if(alarmed) alarm=Math.max(alarm,60);}
    @Override public boolean alarmed() {return alarm>0;}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            easeSalt();easeGraze();
            if(shore==null)shore=new Shore();
            shore.tick(entityData.get(WORK),feedPhase(),walkAnimation.speed(0),walkAnimation.speed(1));
            return;
        }
        if(alarm>0) alarm--;
        var buoyancy=wade.tick(this,false);
        Work work=Work.IDLE;
        if(charging) work=Work.CHARGE;
        else if(Tell.winding(entityData.get(TELL))) work=Work.STAND;
        else if(feeding) work=Work.WADE_FEED;
        else if(buoyancy==WadeControl.Buoyancy.FLOAT) work=Work.SWIM;
        else if(isInWater()) work=Work.WADE;
        else switch(doing) {
            case GRAZE->work=Work.GRAZE;
            case BROWSE->work=Work.BROWSE;
            case SLEEP->work=Work.SLEEP;
            default->{}
        }
        if(work==Work.WADE_FEED&&work()!=work&&!isBaby())BigFaunaCall.MOOSE_CHEW_SPLASH.say(this);
        entityData.set(WORK,(byte)work.ordinal());
        entityData.set(FEED,(byte)Math.clamp((int)(feedPhase*100),0,100));
        // The rack follows the local month, read now and then (a month is days long).
        if(tickCount%100==1) {
            var rack=male()&&!isBaby()?MooseRack.at(Seasons.localPhase(level(),blockPosition())):MooseRack.NONE;
            entityData.set(RACK,(byte)rack.ordinal());
        }
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The column rule ({@link MooseContent#mooseColumn}): the boreal band with fresh water or wetland within 24. */
    public static boolean checkSpawnRules(EntityType<Moose> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MooseContent.onMooseGround(level,pos);
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        entityData.set(MALE,random.nextDouble()<BULLS);
        return out;
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.WHEAT);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=MooseContent.MOOSE.create(level,EntitySpawnReason.BREEDING);
        if(child!=null) child.entityData.set(MALE,random.nextBoolean());
        LandStock.inherit(this,other,child);
        return child;
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) setAlarm(true);
        return hurt;
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Bull",male());
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(MALE,input.getBooleanOr("Bull",false));
        alarm=0;
    }

    @Override public boolean removeWhenFarAway(double distance) {return false;}
    private static final EntityDimensions CALF=EntityDimensions.scalable(CALF_WIDE,CALF_TALL).withEyeHeight(.95F);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?CALF:super.getDefaultDimensions(pose);}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.ALL;}
    /** A moose is not a mount. */
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}
    /** The unique id, for a test that wants the individual without a level. */
    public static float individual(UUID id) {return (id.getLeastSignificantBits()&0xFFFF)/65535F;}
}
