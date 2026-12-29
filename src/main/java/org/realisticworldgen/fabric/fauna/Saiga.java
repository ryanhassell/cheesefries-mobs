package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.FollowLeaderGoal;
import org.realisticworldgen.fabric.mob.Herd;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.MigrateRouteGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.ScatterGoal;
import org.realisticworldgen.fabric.season.Seasons;

/** BIG FAUNA BF-B5 (1.6, 2.5). THE SAIGA: a dozen small sandy antelopes with big drooping noses amble across the dry cold plains, then
 *  bolt as one. In winter their coats are almost white.
 *
 *  <ul>
 *  <li><b>The route.</b> A herd walks the SAME route between the SAME grounds, 64 to 128 blocks apart ({@link #ROUTE}, the reindeer's
 *      {@link MigrateRouteGoal} on a smaller square): the route is computed from the seed and the ground, never stored, so a player who
 *      finds it meets the herd again. Each hop ends on a claimed cell ({@link #HOP_CLAIM}), so a herd lands spread, never on one block.
 *      The herd strings out behind its leader ({@link FollowLeaderGoal}).</li>
 *  <li><b>The bolt.</b> {@code Mind.Style.BUNCH} ({@link Minds#SAIGA}): a person who comes close finds the herd closed up, and then gone
 *      as one. A wolf meets {@link Herd.Answer#SCATTER} ({@link ScatterGoal}): the herd comes apart as it runs. A grown saiga outruns a
 *      pack; a lamb or a hurt one does not ({@link #GROWN_GALLOP}).</li>
 *  <li><b>The coat.</b> {@link SaigaCoat}: sandy in the local summer, nearly white in the local winter (the animal's own hemisphere).</li>
 *  <li><b>The rut.</b> Males roar through the nose in the early winter ({@link #inRut}); {@link #voice} is an empty hook until BF-V fills it.</li>
 *  <li><b>Sex and size.</b> A sex is set at birth and at spawn ({@link #male()}); only a grown male has horns. There is no size by sex in
 *      the design: 0.6 x 0.9 for all, a lamb is {@value #CALF_SCALE} of that.</li>
 * </ul>
 *  Ten goals at most (counted in {@code SaigaBehaviourTests}), scans gated by the shared goals; the saiga changes no block.
 *
 *  THE RENDER CONTRACT: {@link Work} (the states of 1.6), {@link #coat()}, {@link #male()}, {@link #individual()}; the client half is
 *  {@code SaigaRenderState}. There is no renderer here: the install card (BF-I5) writes it. */
public final class Saiga extends Animal implements Herd,Mind.Holder,MobBehaviour.Alarmable,MobBehaviour.Busy,FollowLeaderGoal.Follower,ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;
    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    /** BIG-FAUNA 1.6 and the PT-4 salt stop. New values go on the end to preserve synced ordinals. */
    public enum Work {IDLE,WALK,AMBLE,GALLOP,GRAZE,BOLT,ROAR,SLEEP,LICK}
    public enum Voice {NASAL_GRUNT,ROAR,LAMB_BLEAT}

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Saiga.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> COAT=SynchedEntityData.defineId(Saiga.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Saiga.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> SALT=SynchedEntityData.defineId(Saiga.class,EntityDataSerializers.BYTE);

    // ---------------------------------------------------------------- the numbers
    /** A lamb is this fraction of the animal (hitbox .3 x .45). */
    public static final float CALF_SCALE=.5F;
    public static final float WIDE=.6F,TALL=.9F;
    public static final double STAND=10,SPEED=.28,FOLLOW=24;
    /** {@link Herd#stand} grown and as a lamb (a grown saiga is inside what three wolves commit to, a lamb under what two will);
     *  {@link Herd#gallop} grown and as a lamb, in a pack's units (a grown saiga outruns a pack, a lamb does not). */
    public static final double GROWN_STAND=1.0,CALF_STAND=.4,GROWN_GALLOP=.50,CALF_GALLOP=.34;
    /** How far it is frightened by a wolf, and how long it runs on after losing sight of one. */
    public static final double FRIGHTENED=18;
    public static final int RUNS_ON=170;
    /** The speed factors the goals use: the walk to a patch, the run from a person, and how far the herd keeps behind its leader. */
    public static final double WALK=.9,RUN=1.6,KEEP_BEHIND=2.4;
    /** THE ROUTE: squares of 256 blocks, the two grounds 64 to 128 apart, a hop of 16, arrived within 12, and 5 to 10 minutes at a ground. */
    public static final MigrateRouteGoal.Route ROUTE=new MigrateRouteGoal.Route(256,64,128,16,12,6000,12000);
    /** The claim kind (BF kinds start at 64; 68 is BF-B5's, 71 its second) a hop's end cell is held under, and how many saiga one cell takes. */
    public static final byte HOP_CLAIM=68;
    public static final int HOP_CAPACITY=2;
    /** The share of a herd that are males. */
    public static final int MALE_PERCENT=35;
    /** A male roars every {@code ROAR_MIN..ROAR_MAX} ticks in the rut, for {@code ROAR_TICKS}. */
    public static final int ROAR_MIN=400,ROAR_MAX=1200,ROAR_TICKS=40;

    private Mind mind;
    private ScatterGoal scatter;
    private FollowLeaderGoal follow;
    private MigrateRouteGoal route;
    private int alarm,roarIn,roaring;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private float doingPhase;
    private float lickO,lick;
    private int lastLayers;

    public Saiga(EntityType<? extends Saiga> type,Level level) {
        super(type,level);
        roarIn=ROAR_MIN+random.nextInt(ROAR_MAX-ROAR_MIN);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,STAND)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.FOLLOW_RANGE,FOLLOW);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.SAIGA,random);return mind;}

    /** Ten goals: float, the scatter (a wolf), the mind's wary (a person or a bear: the bunch, then the bolt), drink, graze, cohesion and
     *  rest, the string behind a leader, the route, a look. The wolf is the scatter's, not the mind's ({@link Minds#SAIGA}). */
    @Override protected void registerGoals() {
        scatter=new ScatterGoal(this,1.75,FRIGHTENED,RUNS_ON,Saiga::wolfAfraid);
        follow=new FollowLeaderGoal(this,1.05,FOLLOW,KEEP_BEHIND,220).steady();
        route=new SaigaRoute(this,()->SaigaRoute.Sites.registered(level()));
        goalSelector.addGoal(0,new FloatGoal(this));
        var wiring=Minds.wire(this,mind(),goalSelector).wary(2,RUN,null);
        goalSelector.addGoal(1,scatter);
        wiring.drink(4,WALK).forage(5,WALK,Minds.GRAZE).cohesion(5,1.0).rest(6);
        goalSelector.addGoal(7,follow);
        goalSelector.addGoal(8,route);
        goalSelector.addGoal(9,new LookAtPlayerGoal(this,Player.class,8));
    }
    /** What starts the scatter: a wolf that is not somebody's. (A person or a bear is the mind's: the bunch runs.) */
    public static boolean wolfAfraid(Entity entity) {return entity instanceof Wolf wolf&&!wolf.isTame();}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.IDLE.ordinal());
        data.define(COAT,(byte)SaigaCoat.SUMMER.ordinal());
        data.define(MALE,false);
        data.define(SALT,(byte)-1);
    }

    // ---------------------------------------------------------------- what the client reads (the render contract)

    public Work work() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    /** The coat it wears now, by the local month (one rig, two coats). */
    public SaigaCoat coat() {return SaigaCoat.values()[Math.clamp(entityData.get(COAT),(byte)0,(byte)(SaigaCoat.values().length-1))];}
    /** Whether it is a male (set at birth; only a grown male carries horns). */
    public boolean male() {return entityData.get(MALE);}
    /** 0 to 1 from the UUID: puts the nose breath, the ear flick and the stride out of step with the next saiga. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}
    private void setWork(Work next) {if(work()!=next) entityData.set(WORK,(byte)next.ordinal());}

    // Salt is transient. A bare halite top is zero, a dry pile is measured in eighths.
    void salt(int layers) {entityData.set(SALT,(byte)layers);}
    boolean roaring() {return roaring>0;}
    public float lick(float partial) {return lickO+(lick-lickO)*partial;}
    public int saltLayers() {return lastLayers;}

    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case NASAL_GRUNT -> BigFaunaCall.SAIGA_NASAL_GRUNT;
            case ROAR -> BigFaunaCall.SAIGA_ROAR;
            case LAMB_BLEAT -> BigFaunaCall.SAIGA_LAMB_BLEAT;
        };
        call.say(this);
    }

    // ---------------------------------------------------------------- what a pack sees

    @Override public Answer answer() {return Answer.SCATTER;}
    @Override public double stand() {return isBaby()?CALF_STAND:GROWN_STAND;}
    @Override public double gallop() {
        double health=getHealth()/Math.max(1,getMaxHealth());
        return (isBaby()?CALF_GALLOP:GROWN_GALLOP)*(.55+.45*Math.clamp(health,0,1));
    }
    /** A saiga never holds anything. */
    @Override public boolean holding() {return false;}
    @Override public void tested(Entity by) {setAlarm(true);alarm=Math.max(alarm,MobBehaviour.SEARCH_EVERY*3);}
    @Override public void setAlarm(boolean alarmed) {if(alarmed) alarm=Math.max(alarm,60);}
    @Override public boolean alarmed() {return alarm>0;}
    @Override public LivingEntity leader() {return follow==null?null:follow.leader();}

    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {doingPhase=phase;}
    /** Where this animal's route runs, for a command, a test or a report that wants to draw one. */
    public BlockPos ground(boolean second) {return route==null?blockPosition():route.ground(second);}

    // ---------------------------------------------------------------- the rut, the coat and the tick

    /** Whether the local year is in the early-winter rut: pure over the year phase. */
    public static boolean inRut(float phase) {return SaigaCoat.rut(phase);}
    /** Pure: the state to show, in the order of what beats what. {@code speed} is blocks per tick on the ground. */
    public static Work workFor(boolean roaring,boolean bolting,MobBehaviour.Doing doing,double speed) {
        if(roaring) return Work.ROAR;
        if(bolting&&speed>.02) return Work.BOLT;
        if(speed>.15) return Work.GALLOP;
        if(speed>.085) return Work.AMBLE;
        if(speed>.02) return Work.WALK;
        if(doing==MobBehaviour.Doing.SLEEP) return Work.SLEEP;
        if(doing==MobBehaviour.Doing.GRAZE) return Work.GRAZE;
        return Work.IDLE;
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            lickO=lick;
            boolean dipping=work()==Work.LICK&&entityData.get(SALT)>=0;
            if(dipping)lastLayers=entityData.get(SALT);
            lick=Math.clamp(lick+(dipping?.085F:-.125F),0,1);
            return;
        }
        if(alarm>0) alarm--;
        // The coat follows the local month, read now and then (a month is days long).
        if(tickCount%100==1) setCoat(SaigaCoat.at(Seasons.localPhase(level(),blockPosition())));
        if(roaring>0) roaring--;
        else if(male()&&!isBaby()&&--roarIn<=0) {
            roarIn=ROAR_MIN+random.nextInt(ROAR_MAX-ROAR_MIN);
            if(inRut(Seasons.localPhase(level(),blockPosition()))&&alarm<=0) {roaring=ROAR_TICKS;voice(Voice.ROAR);}
        }
        double speed=getDeltaMovement().horizontalDistance();
        if(speed>.02&&doing==MobBehaviour.Doing.SLEEP) doing=MobBehaviour.Doing.IDLE;
        boolean bolting=scatter!=null&&scatter.running()||alarm>0&&speed>.1;
        Work next=workFor(roaring>0,bolting,doing,speed);
        setWork(next==Work.IDLE&&entityData.get(SALT)>=0&&!alarmed()&&!isBaby()?Work.LICK:next);
    }
    void setCoat(SaigaCoat coat) {if(coat()!=coat) entityData.set(COAT,(byte)coat.ordinal());}

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The steppe column ({@link SaigaContent#onSteppe}), asked of the planet model at the column. */
    public static boolean checkSpawnRules(EntityType<Saiga> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return SaigaContent.onSteppe(level,pos);
    }
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData data) {
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        entityData.set(MALE,random.nextInt(100)<MALE_PERCENT);
        setCoat(SaigaCoat.at(Seasons.localPhase(level.getLevel(),blockPosition())));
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
        var child=SaigaContent.SAIGA.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,other,child);
        // The sex is set at birth (a lamb has no horns, but it is already one or the other).
        if(child!=null) child.entityData.set(MALE,random.nextInt(100)<MALE_PERCENT);
        return child;
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) setAlarm(true);
        return hurt;
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Male",male());
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        // Earlier residents keep the original skin even if they predate the coat tag.
        freshCoat = false;
        super.readAdditionalSaveData(input);
        // Restore the local season before the first observation, including winter reloads.
        if (level() instanceof ServerLevel server) setCoat(SaigaCoat.at(Seasons.localPhase(server, blockPosition())));
        entityData.set(MALE,input.getBooleanOr("Male",false));
        mind().load(input);
        alarm=0;roaring=0;
    }

    @Override protected float getSoundVolume() {return .6F;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}

    private static final EntityDimensions LAMB=EntityDimensions.scalable(WIDE*CALF_SCALE,TALL*CALF_SCALE).withEyeHeight(TALL*CALF_SCALE*.85F);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?LAMB:super.getDefaultDimensions(pose);}
}
