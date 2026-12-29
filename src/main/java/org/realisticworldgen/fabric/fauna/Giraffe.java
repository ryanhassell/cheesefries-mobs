package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.BrowseHighGoal;
import org.realisticworldgen.fabric.mob.FollowLeaderGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.Herd;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.SentinelGoal;
import org.realisticworldgen.fabric.mob.SparGoal;
import org.realisticworldgen.fabric.mob.Tell;

/** LARGE FAUNA 2 LF2-B1 (design/large-fauna-2/giraffe.md). THE GIRAFFE: the tall browser that makes acacia matter, and the savanna lookout.
 *
 *  <ul>
 *  <li><b>Eats where nothing else reaches</b> ({@link BrowseHighGoal}): a leaf bottom 3 to 6 blocks over its feet, the neck up, the tongue wrapped round
 *      the leaf; nothing is ever removed.</li>
 *  <li><b>The lookout</b> ({@link SentinelGoal}, its own rules, no walk to a post: {@link GiraffeContent#sentinelRules}): one adult of the herd watches
 *      from where it stands, and its call is {@code Mind.alarm}, which tells its kin and is overheard by other species.</li>
 *  <li><b>Necking</b> ({@link SparGoal}): two bulls swing their necks at one another; nobody is hurt.</li>
 *  <li><b>The stoop</b>: a ceiling over its head (one block read every 20 ticks) lowers the neck.</li>
 *  <li><b>The kick</b> ({@link GiraffeKickGoal}): only when hit by a survival or adventure player: a foreleg lifted for {@link Tell#MIN} ticks, one
 *      kick of {@link GiraffeKickGoal#DAMAGE} if he is still within 3, then it runs.</li>
 *  </ul>
 *  Size: 1.2 x 3.0 (the shoulder), a bull {@code Attributes.SCALE} {@value #BULL_SCALE} (4.65 blocks to the horns), a calf {@value #CALF_SCALE}.
 *  The model is 4.3 blocks tall: a named exception to Z2 (3.5), height only.
 *
 *  THE RENDER CONTRACT: {@link Work}, {@link #male()}, {@link #stooping()}, {@link #kickValue()}, {@link #individual()}; the client half is
 *  {@code GiraffeRenderState}. */
public final class Giraffe extends Animal implements Herd,Mind.Holder,MobBehaviour.Alarmable,MobBehaviour.Busy,SentinelGoal.Sentry,SparGoal.Sparrer,
        BrowseHighGoal.Browser,FollowLeaderGoal.Follower,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;
    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    /** The states of giraffe.md 9. New values go on the END (the value is synced as an ordinal). */
    public enum Work {IDLE,WALK,GALLOP,BROWSE_HIGH,DRINK_SPLAY,LOOKOUT,STOOP,NECK,KICK,SLEEP}
    public enum Voice {SNORT,HUM,CALF_BLEAT,NECK_THUD}

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Giraffe.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Giraffe.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> STOOP=SynchedEntityData.defineId(Giraffe.class,EntityDataSerializers.BOOLEAN);
    /** The kick: 0 none; {@code 1 + ticks} while the foreleg is lifted ({@link Tell#sync}); {@code -n} for the n ticks the kick has left. */
    private static final EntityDataAccessor<Integer> KICK=SynchedEntityData.defineId(Giraffe.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> LESSON=SynchedEntityData.defineId(Giraffe.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> LESSON_YAW=SynchedEntityData.defineId(Giraffe.class,EntityDataSerializers.FLOAT);

    // ---------------------------------------------------------------- the numbers
    public static final double BULL_SCALE=1.08;
    public static final float CALF_SCALE=.42F;
    public static final float WIDE=1.2F,TALL=3.0F;
    public static final double HEALTH=38,SPEED=.24,KNOCKBACK=.3,FOLLOW=32;
    /** {@link Herd#stand} grown and as a calf; {@link Herd#gallop} grown and as a calf (a giraffe outruns most of what hunts it). */
    public static final double GROWN_STAND=3.0,CALF_STAND=.6,GROWN_GALLOP=.42,CALF_GALLOP=.33;
    /** The speed factors the goals use: the stroll, the walk to a leaf or water, the run from a person. */
    public static final double STROLL=.7,WALK=.9,RUN=1.5;
    /** How far a giraffe kin are looked for (a calf mother), in blocks. */
    public static final double KIN=24;
    /** The head height over the feet, in blocks, of a cow at scale 1 (to the horn tips 4.3); the stoop reads the block this high. */
    public static final double HEAD_HIGH=4.4;
    /** Ticks between two reads of the block over the head; speed (blocks a tick) of the gallop and walk poses. */
    public static final int STOOP_EVERY=20;
    public static final double GALLOP_SPEED=.16,WALK_SPEED=.02;

    private Mind mind;
    private int alarm,stoopIn,kickLeft;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private float doingPhase;
    private boolean browsing,necking;
    private PathfinderMob challenger;
    private Player provoker;
    private SentinelGoal sentinel;
    private FollowLeaderGoal follow;
    @Override public LivingEntity leader() {return follow==null?null:follow.leader();}
    private Giraffe adult;
    private int adultLook;
    private long browseStart=-1;
    GiraffeBrowseLessonGoal lesson;

    public Giraffe(EntityType<? extends Giraffe> type,Level level) {
        super(type,level);
        stoopIn=1+random.nextInt(STOOP_EVERY);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.FOLLOW_RANGE,FOLLOW)
                .add(Attributes.ATTACK_DAMAGE,GiraffeKickGoal.DAMAGE)
                .add(Attributes.ATTACK_KNOCKBACK,1.2);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.GIRAFFE,random);return mind;}

    /** The calf's imitation comes after feeding, staying with the herd and resting. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        var wiring=Minds.wire(this,mind(),goalSelector).wary(2,RUN,null);
        goalSelector.addGoal(1,new GiraffeKickGoal(this));
        wiring.drink(4,WALK);
        goalSelector.addGoal(5,new BrowseHighGoal(this,mind(),WALK,this));
        sentinel=new SentinelGoal(this,GiraffeContent.sentinelRules(),WALK,this);
        goalSelector.addGoal(6,sentinel);
        goalSelector.addGoal(7,new SparGoal(this,16,WALK,1200,()->true,phase->necking=phase>=0F,BigFaunaCall.GIRAFFE_NECK_THUD.event()));
        goalSelector.addGoal(8,new FollowMotherGoal(this,this::nearestAdult,6,2.5,1.1,1.5));
        follow=new FollowLeaderGoal(this,1.0,KIN,6,600).steady();
        goalSelector.addGoal(9,follow);
        wiring.rest(10);
        lesson=new GiraffeBrowseLessonGoal(this);
        goalSelector.addGoal(11,lesson);
        goalSelector.addGoal(12,new WaterAvoidingRandomStrollGoal(this,STROLL,100));
    }
    /** For a calf: the nearest grown giraffe within {@link #KIN}, looked for once in 40 ticks. */
    Giraffe nearestAdult() {
        if(!isBaby()) return null;
        if(tickCount>=adultLook||adult!=null&&(!adult.isAlive()||adult.isBaby()||adult.level()!=level())) {
            adultLook=tickCount+40;
            adult=null;double best=KIN*KIN;
            for(var other:level().getEntitiesOfClass(Giraffe.class,getBoundingBox().inflate(KIN),g->g!=this&&!g.isBaby()&&g.isAlive())) {
                double d=distanceToSqr(other);
                if(d<best) {best=d;adult=other;}
            }
        }
        return adult;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.IDLE.ordinal());
        data.define(MALE,false);
        data.define(STOOP,false);
        data.define(KICK,0);
        data.define(LESSON,-1L);
        data.define(LESSON_YAW,0F);
    }

    // ---------------------------------------------------------------- what the client reads (the render contract)

    public Work work() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public boolean male() {return entityData.get(MALE);}
    /** Whether a ceiling is over the head (the neck is lowered, whatever else it is doing). */
    public boolean stooping() {return entityData.get(STOOP);}
    /** The synced kick number: see {@link #KICK}. */
    public int kickValue() {return entityData.get(KICK);}
    /** One shared start time keeps the two poses together, including for late viewers. */
    public int lessonTick() {
        long start=entityData.get(LESSON),elapsed=level().getGameTime()-start;
        return start>=0&&elapsed>=0&&elapsed<GiraffeBrowseLessonGoal.DURATION?(int)elapsed:-1;
    }
    public float lessonYaw() {return entityData.get(LESSON_YAW);}
    void startLesson(long now,float yaw) {
        entityData.set(LESSON_YAW,yaw);
        entityData.set(LESSON,now);
    }
    void endLesson() {entityData.set(LESSON,-1L);}
    /** 0 to 1 from the UUID: puts the tail swish, the head tilt and the ear flick out of step with the next giraffe. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}
    private void setWork(Work next) {if(work()!=next) entityData.set(WORK,(byte)next.ordinal());}

    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case SNORT -> BigFaunaCall.GIRAFFE_SNORT;
            case HUM -> BigFaunaCall.GIRAFFE_HUM;
            case CALF_BLEAT -> BigFaunaCall.GIRAFFE_CALF_BLEAT;
            case NECK_THUD -> BigFaunaCall.GIRAFFE_NECK_THUD;
        };
        SavannaCalls.play(this,call,voice==Voice.HUM?.18F:voice==Voice.SNORT?1F:.55F);
    }

    // ---------------------------------------------------------------- the kick's side

    /** The player who last hit it (a survival or adventure one), or null. */
    public Player provoker() {return provoker;}
    public void provoke(Player by) {provoker=by;}
    public void setTell(Tell from) {
        int now=from==null?0:from.sync();
        if(kickLeft<=0&&entityData.get(KICK)!=now) entityData.set(KICK,now);
    }
    /** The kick has landed: the leg stays out for {@link GiraffeKickGoal#KICK_TICKS}. */
    public void setKick() {kickLeft=GiraffeKickGoal.KICK_TICKS;entityData.set(KICK,-kickLeft);}

    // ---------------------------------------------------------------- what the goals set

    @Override public void setBrowsing(boolean on) {
        if(on&&!browsing) {browseStart=level().getGameTime();stoopIn=1;}
        if(!on&&browsing) {browseStart=-1;endLesson();}
        browsing=on;
        doing=on?MobBehaviour.Doing.BROWSE:MobBehaviour.Doing.IDLE;
    }
    long browseStart() {return browseStart;}
    boolean freeForLesson() {
        return !alarmed()&&provoker==null&&!necking&&kickValue()==0&&getTarget()==null
                &&(isBaby()?doing==MobBehaviour.Doing.IDLE&&!browsing:doing==MobBehaviour.Doing.BROWSE&&browsing);
    }
    @Override public void alarm(boolean on) {if(on) alarm=Math.max(alarm,40);}
    @Override public void voice() {voice(Voice.SNORT);}
    @Override public void setAlarm(boolean alarmed) {if(alarmed) alarm=Math.max(alarm,40);}
    @Override public boolean alarmed() {return alarm>0;}
    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {doingPhase=phase;}

    /** An adult of the herd that may stand watch: grown, awake, not afraid, and not busy with a leaf or a rival. */
    public boolean mayWatch() {
        return !isBaby()&&isAlive()&&!browsing&&!necking&&mind().fear()<.3F&&mind().awake(this)>=.5&&getTarget()==null;
    }
    @Override public boolean willSpar() {
        return male()&&!isBaby()&&isAlive()&&!browsing&&mind().fear()<.2F&&getTarget()==null&&provoker==null&&doing!=MobBehaviour.Doing.SLEEP;
    }
    @Override public void challenge(PathfinderMob by) {challenger=by;}
    @Override public PathfinderMob challenger() {return challenger;}

    // ---------------------------------------------------------------- what a pack sees

    @Override public Answer answer() {return Answer.SCATTER;}
    @Override public double stand() {return isBaby()?CALF_STAND:GROWN_STAND;}
    @Override public double gallop() {
        double health=getHealth()/Math.max(1,getMaxHealth());
        return (isBaby()?CALF_GALLOP:GROWN_GALLOP)*(.55+.45*Math.clamp(health,0,1));
    }
    @Override public boolean holding() {return false;}
    @Override public void tested(Entity by) {setAlarm(true);alarm=Math.max(alarm,MobBehaviour.SEARCH_EVERY*3);}

    // ---------------------------------------------------------------- the tick

    /** Pure: the state to show, in the order of what beats what. {@code kick} is the synced kick number, {@code speed} blocks a tick on the ground. */
    public static Work workFor(int kick,boolean necking,boolean browsing,boolean drinking,boolean lookout,boolean stoop,MobBehaviour.Doing doing,double speed) {
        if(kick!=0) return Work.KICK;
        if(necking) return Work.NECK;
        if(browsing) return Work.BROWSE_HIGH;
        if(drinking) return Work.DRINK_SPLAY;
        if(speed>GALLOP_SPEED) return Work.GALLOP;
        if(speed>WALK_SPEED) return Work.WALK;
        if(lookout) return Work.LOOKOUT;
        if(stoop) return Work.STOOP;
        if(doing==MobBehaviour.Doing.SLEEP) return Work.SLEEP;
        return Work.IDLE;
    }
    /** Pure: the neck is lowered when the block over the head is not air. */
    public static boolean stoops(boolean headBlockIsAir) {return !headBlockIsAir;}

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        if(alarm>0) alarm--;
        if(kickLeft>0&&--kickLeft==0) entityData.set(KICK,0);
        else if(kickLeft>0) entityData.set(KICK,-kickLeft);
        if(--stoopIn<=0) {
            stoopIn=STOOP_EVERY;
            var head=BlockPos.containing(getX(),getY()+HEAD_HIGH*getBbHeight()/TALL,getZ());
            boolean low=stoops(level().getBlockState(head).isAir());
            if(low!=stooping()) entityData.set(STOOP,low);
        }
        double speed=getDeltaMovement().horizontalDistance();
        if(Mth.abs((float)speed)>WALK_SPEED&&doing==MobBehaviour.Doing.SLEEP) doing=MobBehaviour.Doing.IDLE;
        boolean drinking=doing==MobBehaviour.Doing.BROWSE&&!browsing;
        boolean lookout=sentinel!=null&&sentinel.watch().holds();
        setWork(workFor(kickValue(),necking,browsing,drinking,lookout,stooping(),doing,speed));
        if(!alarmed()&&SavannaCalls.due(this,isBaby()?780:1480)) {
            if(isBaby()&&(work()==Work.IDLE||work()==Work.WALK)) voice(Voice.CALF_BLEAT);
            if(!isBaby()&&(work()==Work.IDLE||work()==Work.SLEEP)&&SavannaCalls.night(level().getDefaultClockTime()))
                voice(Voice.HUM);
        }
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The giraffe ground ({@link GiraffeContent#onGiraffeGround}), asked of the planet model at the column. */
    public static boolean checkSpawnRules(EntityType<Giraffe> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return GiraffeContent.onGiraffeGround(level,pos);
    }
    // The registered shoulder box ends at three blocks. The bull roll comes later.
    @Override public boolean checkSpawnRules(LevelAccessor level,EntitySpawnReason reason) {
        if(!super.checkSpawnRules(level,reason))return false;
        if(!firstTick||isBaby()||reason!=EntitySpawnReason.NATURAL&&reason!=EntitySpawnReason.CHUNK_GENERATION)return true;
        var box=getType().getDimensions().scale((float)BULL_SCALE).makeBoundingBox(position());
        return level.hasChunksAt(BlockPos.containing(box.getMinPosition()),BlockPos.containing(box.getMaxPosition()))
                &&level.noBlockCollision(this,box);
    }
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData data) {
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        boolean bull=random.nextInt(10)<3;
        entityData.set(MALE,bull);
        if(bull&&!isBaby()) getAttribute(Attributes.SCALE).setBaseValue(BULL_SCALE);
        return out;
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.WHEAT);}
    @Override public net.minecraft.world.InteractionResult mobInteract(Player player,net.minecraft.world.InteractionHand hand) {
        boolean food=isFood(player.getItemInHand(hand));
        var result=super.mobInteract(player,hand);
        if(food&&result.consumesAction()&&!level().isClientSide()) mind().fedBy(this,player);
        return result;
    }
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=GiraffeContent.GIRAFFE.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,other,child);
        return child;
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) {
            setAlarm(true);
            // Only a survival or adventure player is kicked at, and only a grown giraffe kicks.
            if(source.getEntity() instanceof Player p&&GiraffeKickGoal.counts(p.isSpectator(),p.isCreative())&&!isBaby()) provoker=p;
        }
        return hurt;
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Male",male());
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        freshCoat=false;
        entityData.set(MALE,input.getBooleanOr("Male",false));
        mind().load(input);
        alarm=0;browsing=false;necking=false;provoker=null;challenger=null;
        browseStart=-1;endLesson();
    }

    @Override protected float getSoundVolume() {return .7F;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}

    private static final EntityDimensions CALF=EntityDimensions.scalable(WIDE*CALF_SCALE,TALL*CALF_SCALE).withEyeHeight(GiraffeContent.EYES*CALF_SCALE);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?CALF:super.getDefaultDimensions(pose);}
}
