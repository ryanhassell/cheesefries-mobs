package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.Shearable;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.DustRollGoal;
import org.realisticworldgen.fabric.mob.FollowLeaderGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.GrazeGoal;
import org.realisticworldgen.fabric.mob.HeldSaltGoal;
import org.realisticworldgen.fabric.mob.Herd;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.RestGoal;
import org.realisticworldgen.fabric.mob.SentinelGoal;
import org.realisticworldgen.fabric.mob.WaryGoal;

import java.util.List;
import java.util.UUID;

/** MORE FAUNA MF-B10 (design/more-fauna/vicuna.md 5 to 9). THE VICUNA: the smallest camelid, a slender cinnamon-and-white animal
 *  of the high tropical grassland, in loose family herds with one male keeping watch.
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li>THE FAMILY: one adult male (the first of a spawned group) is the leader; the rest follow ({@link FollowLeaderGoal}), a cria
 *      keeps by its mother ({@link FollowMotherGoal}).</li>
 *  <li>THE WATCH: only the leader stands on a rise within 8 and keeps lookout ({@link SentinelGoal} with
 *      {@link VicunaContent#SENTINEL}); at fear {@code .6} he holds the ALARM pose for 20 ticks and calls
 *      ({@code Mind.alarm}), at most once per 60 ticks per threat. Every vicuna within 12 is told and bunches and gallops
 *      uphill ({@link org.realisticworldgen.fabric.mob.WaryGoal}, {@link Minds#UPHILL}).</li>
 *  <li>THE FLEECE: wheat makes the feeder a friend for six days ({@code Mind.fedBy}); shears on an unshorn adult drop 1 to 2
 *      brown wool and mark it shorn. {@link Fleece} grows back after a day AND six bites of grazing.</li>
 *  <li>THE DUST ROLL ({@link DustRollGoal}): once a day, by day, onto the side on bare ground; no block changes.</li>
 *  </ul>
 *  Wolves hunt it through {@link Herd} (SCATTER). It never attacks. The render contract is {@link #work()}, {@link #shorn()},
 *  {@link #male()} and {@link #individual()}; the client reads them in {@code VicunaRenderState}. */
public final class Vicuna extends Animal implements Mind.Holder,Herd,FollowLeaderGoal.Follower,MobBehaviour.Busy,MobBehaviour.Alarmable,Shearable,ShinyCharm.LocalHost {
    private boolean restoredLocalCoat;
    @Override public boolean restoredLocalCoat() {return restoredLocalCoat;}

    /** Every state the model draws (page 9). The server decides all of them; the gaits come from its own speed. */
    public enum Work {IDLE,WALK,PACE,GALLOP,GRAZE,DRINK,WATCH,ALARM,DUST_ROLL,KUSH,SLEEP}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Vicuna.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> SHORN=SynchedEntityData.defineId(Vicuna.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Vicuna.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> SALT=SynchedEntityData.defineId(Vicuna.class,EntityDataSerializers.BYTE);

    /** Hitbox (page 3): .7 wide, 1.35 tall; a cria is half. */
    public static final float WIDE=.7F,TALL=1.35F,EYES=1.25F,CRIA_WIDE=.4F,CRIA_TALL=.7F;
    /** Health, speed, the run (a modifier on the speed), the step (hills), how far it looks for its own kind. */
    public static final double HEALTH=14,SPEED=.21,RUN=1.35,STEP=1.0,FOLLOW_LOOK=22;
    /** {@link Herd#stand} grown and as a cria, and the gallop a pack measures it against (the reindeer's, 1.4 and .5 / .52 and .36). */
    public static final double GROWN_STAND=.5,CRIA_STAND=.2,GROWN_GALLOP=.50,CRIA_GALLOP=.34;
    /** The leader's rise search and the grid the family's one watch is anchored on (blocks). */
    public static final int RISE_LOOK=8,ANCHOR_GRID=24;
    /** The horizontal speed (blocks a tick) at which the pose is a walk, a pace and a gallop (inference, NOT VERIFIED in play). */
    public static final double WALK_AT=.02,PACE_AT=.10,GALLOP_AT=.22;

    /** The fleece: {@link #regrown} is true only after a full day AND {@link #BITES} finished bites of grazing since the shearing. */
    public static final class Fleece {
        private Fleece() {}
        public static final long REGROW_AFTER=24000L;
        public static final int BITES=6;
        public static boolean regrown(long shornAt,long now,int bites) {return now-shornAt>=REGROW_AFTER&&bites>=BITES;}
    }

    private Mind mind;
    private FollowLeaderGoal follow;
    private SentinelGoal sentinel;
    private DustRollGoal dust;
    private BlockPos bed;
    private LivingEntity motherCached;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private boolean calling,wary,rolling;
    private float lickO,lick;
    private int saltLayers;
    private long shornAt;
    private int bites,regrowCheck,motherLook;
    private UUID mother;

    public Vicuna(EntityType<? extends Vicuna> type,Level level) {super(type,level);}

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.FOLLOW_RANGE,24)
                .add(Attributes.STEP_HEIGHT,STEP);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.VICUNA,random);return mind;}

    /** The fleece cue follows the watch without taking movement away from the herd. */
    @Override protected void registerGoals() {
        var wiring=Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(0,new FloatGoal(this));
        var watch=new WaryGoal(this,mind(),RUN,Minds.UPHILL);
        goalSelector.addGoal(1,watch);
        goalSelector.addGoal(1,new VicunaFleeceGoal(this,watch));
        sentinel=new SentinelGoal(this,VicunaContent.SENTINEL,.8,new SentinelGoal.Sentry() {
            @Override public void alarm(boolean on) {calling=on;}
            /** MF-V2: the sentinel's shrill trilling whistle (the goal's settle gate spaces the calls). */
            @Override public void voice() {FaunaVoice.say(Vicuna.this,"vicuna","alarm",1F);}
        });
        goalSelector.addGoal(2,sentinel);
        goalSelector.addGoal(3,new BreedGoal(this,.9));
        goalSelector.addGoal(3,new FollowMotherGoal(this,this::motherNow,6,2.5,1.0,1.4));
        wiring.drink(4,.8);
        HeldSaltGoal.install(goalSelector,4,this,()->freeForSalt()&&mind().fear()<.2F
                &&!mind().wants(Mind.Need.SAFETY)&&mind().awake(this)>.5);
        goalSelector.addGoal(5,new GrazeGoal(this,this,.6,()->mind().hunger()>.35F&&mind().fear()<.4F,GrazeGoal::forage,this::bite));
        dust=new DustRollGoal(this,.7,()->!isBaby()&&mind().fear()<.2F&&mind().awake(this)>.6,()->mind().fear()>=.3F||getLastHurtByMob()!=null,
                new DustRollGoal.Roller() {
                    @Override public void rolling(boolean on) {rolling=on;}
                });
        goalSelector.addGoal(6,dust);
        goalSelector.addGoal(7,new RestGoal(this,this,new MobBehaviour.Keeps() {
            @Override public BlockPos kept() {return bed;}
            @Override public void keep(BlockPos pos) {bed=pos;}
        },.7,()->mind().wants(Mind.Need.REST)&&mind().fear()<.2F&&onGround()&&!isInWater(),
                ()->mind().fear()>=.3F||getLastHurtByMob()!=null,()->level().isDarkOutside()?1200+random.nextInt(600):400+random.nextInt(400),1200));
        follow=new FollowLeaderGoal(this,.9,FOLLOW_LOOK,3.5,220).steady();
        goalSelector.addGoal(8,follow);
        goalSelector.addGoal(9,new VicunaSaltGoal(this,()->SaigaRoute.Sites.registered(level())));
        goalSelector.addGoal(9,new WaterAvoidingRandomStrollGoal(this,.6,120));
        goalSelector.addGoal(10,new RandomLookAroundGoal(this));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)0);
        data.define(SHORN,false);
        data.define(MALE,false);
        data.define(SALT,(byte)-1);
    }

    // ---------------------------------------------------------------- the render contract

    public Work work() {return Work.values()[Math.clamp(entityData.get(WORK),0,Work.values().length-1)];}
    /** Whether the fleece is off: a skin flag, not a state. */
    public boolean shorn() {return entityData.get(SHORN);}
    boolean freeForSalt() {
        return !calling&&!wary&&!rolling&&doing==MobBehaviour.Doing.IDLE
                &&(sentinel==null||!sentinel.watch().holds());
    }
    void salt(int layers) {entityData.set(SALT,(byte)layers);}
    public float lick(float partial) {return lickO+(lick-lickO)*partial;}
    public int saltLayers() {return saltLayers;}
    void easeSalt() {
        lickO=lick;
        int layers=entityData.get(SALT);
        boolean dipping=layers>=0&&work()==Work.IDLE;
        if(dipping)saltLayers=layers;
        lick=Math.clamp(lick+(dipping?.0625F:-.08334F),0,1);
    }
    /** Whether it is a male (the only sex that leads). */
    public boolean male() {return entityData.get(MALE);}
    public void setMale(boolean male) {entityData.set(MALE,male);}
    /** 0 to 1 from the UUID: puts its ear flicks and chewing out of step with the next vicuna. */
    public float individual() {return individual(getUUID());}
    public static float individual(UUID id) {return (id.getLeastSignificantBits()&0xFFFF)/65535F;}

    /** The pose from what the server knows, pure so a test can run it on numbers. Order: the call, the roll, a wary animal (watching, or
     *  running), what the goals say it does, the post, then the gait from the speed. */
    public static Work decide(boolean calling,boolean rolling,boolean wary,boolean posted,MobBehaviour.Doing doing,boolean night,double speed) {
        if(calling) return Work.ALARM;
        if(rolling) return Work.DUST_ROLL;
        if(wary) return speed>=PACE_AT?Work.GALLOP:speed>WALK_AT?Work.WALK:Work.WATCH;
        switch(doing) {
            case REST: return night?Work.SLEEP:Work.KUSH;
            case SLEEP: return Work.SLEEP;
            case GRAZE: return Work.GRAZE;
            case BROWSE: return Work.DRINK;
            default: break;
        }
        if(posted&&speed<=WALK_AT) return Work.WATCH;
        return gait(speed);
    }
    /** The gait of a speed. */
    public static Work gait(double speed) {
        if(speed<=WALK_AT) return Work.IDLE;
        if(speed<PACE_AT) return Work.WALK;
        return speed<GALLOP_AT?Work.PACE:Work.GALLOP;
    }

    // ---------------------------------------------------------------- the family and the watch

    /** Whether it is the family's leader: a grown male. The only one that keeps watch and calls. */
    public boolean leads() {return !isBaby()&&male();}
    /** The cell of the family's one watch: the animal's own block snapped to a grid of {@link #ANCHOR_GRID}, so the males of one
     *  country share a post and the sentinel's claim holds one watch for it. */
    public static BlockPos anchorCell(BlockPos at) {
        return new BlockPos(Math.floorDiv(at.getX(),ANCHOR_GRID)*ANCHOR_GRID+ANCHOR_GRID/2,Math.floorDiv(at.getY(),8)*8,
                Math.floorDiv(at.getZ(),ANCHOR_GRID)*ANCHOR_GRID+ANCHOR_GRID/2);
    }
    static BlockPos anchorOf(Mob mob) {return anchorCell(mob.blockPosition());}
    /** Room to stand: solid ground, no water, two open cells above it. */
    static boolean standable(Mob mob,BlockPos cell) {
        var level=mob.level();
        return level.getBlockState(cell.below()).isSolid()&&level.getFluidState(cell).isEmpty()
                &&level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()
                &&level.getBlockState(cell.above()).getCollisionShape(level,cell.above()).isEmpty();
    }
    @Override public LivingEntity leader() {return follow==null?null:follow.leader();}
    public SentinelGoal sentinel() {return sentinel;}

    /** The mother a cria keeps by: the one it was born to, else the nearest grown female within 12 (looked for every 100 ticks). */
    private LivingEntity motherNow() {
        if(!isBaby()||level().isClientSide()) return null;
        if(mother!=null&&level() instanceof ServerLevel server&&server.getEntity(mother) instanceof Vicuna born&&born.isAlive()) return born;
        if(--motherLook>0) return motherCached!=null&&motherCached.isAlive()?motherCached:null;
        motherLook=100;
        motherCached=null;
        double best=Double.MAX_VALUE;
        for(var other:level().getEntitiesOfClass(Vicuna.class,getBoundingBox().inflate(12),v->v!=this&&!v.isBaby()&&!v.male()&&v.isAlive())) {
            double d=distanceToSqr(other);
            if(d<best) {best=d;motherCached=other;}
        }
        return motherCached;
    }

    // ---------------------------------------------------------------- the fleece

    @Override public boolean readyForShearing() {return isAlive()&&!shorn()&&!isBaby();}

    @Override public void shear(ServerLevel level,SoundSource source,ItemStack tool) {
        if(!readyForShearing()) return;
        level.playSound(null,this,SoundEvents.SHEEP_SHEAR,source,1F,1F);
        dropFromShearingLootTable(level,VicunaContent.SHEARING,tool,(where,wool)->{
            for(int i=0;i<wool.getCount();i++) {
                var drop=spawnAtLocation(where,wool.copyWithCount(1),1F);
                if(drop!=null) drop.setDeltaMovement(drop.getDeltaMovement().add((random.nextFloat()-random.nextFloat())*.1F,
                        random.nextFloat()*.05F,(random.nextFloat()-random.nextFloat())*.1F));
            }
        });
        becomeShorn(level.getGameTime());
    }
    /** The state change of a shearing: shorn, the clock stamped, the bite count started again. */
    public void becomeShorn(long now) {
        entityData.set(SHORN,true);
        shornAt=now;
        bites=0;
    }
    /** One finished bite of grazing: a small meal, and (while shorn) one of the six the fleece wants. */
    public void bite(int worth) {
        mind().ate(null,Math.min(.4F,worth*.1F));
        if(shorn()) bites++;
    }
    /** The fleece is back when {@link Fleece#regrown} says so. Returns whether it grew back now. */
    public boolean regrowIfDue(long now) {
        if(!shorn()||!Fleece.regrown(shornAt,now,bites)) return false;
        entityData.set(SHORN,false);
        return true;
    }
    public int bitesSinceShearing() {return bites;}
    public long shornAt() {return shornAt;}

    // ---------------------------------------------------------------- what a pack sees

    @Override public Answer answer() {return Answer.SCATTER;}
    @Override public double stand() {return isBaby()?CRIA_STAND:GROWN_STAND;}
    @Override public double gallop() {
        double health=getHealth()/Math.max(1,getMaxHealth());
        return (isBaby()?CRIA_GALLOP:GROWN_GALLOP)*(.55+.45*Math.clamp(health,0,1));
    }
    @Override public boolean holding() {return false;}
    /** Told the pack is on the herd: it knows, at once, and the wary goal bunches and runs it. */
    @Override public void tested(Entity by) {
        mind().told(by,by.position());
    }
    @Override public void setAlarm(boolean alarmed) {wary=alarmed;}
    @Override public boolean alarmed() {return wary;}

    @Override public void setDoing(MobBehaviour.Doing doing) {
        this.doing=doing;
        // A lying animal tires no more and recovers: the mind's own rest follows the goal's.
        mind().rest(doing==MobBehaviour.Doing.REST||doing==MobBehaviour.Doing.SLEEP);
    }
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {easeSalt();return;}
        if(--regrowCheck<=0) {
            regrowCheck=100;
            regrowIfDue(level().getGameTime());
        }
        boolean posted=sentinel!=null&&sentinel.watch().holds();
        var next=decide(calling,rolling,wary,posted,doing,level().isDarkOutside(),getDeltaMovement().horizontalDistance());
        if(next.ordinal()!=entityData.get(WORK)) {
            String part=edgePart(lastWork,next);
            if(part!=null) FaunaVoice.say(this,"vicuna",part,1F);
            lastWork=next;
            entityData.set(WORK,(byte)next.ordinal());
        }
    }
    private Work lastWork=Work.IDLE;

    /** MF-V2: the voice at the edge from one pose to the next, or null. The dust roll scuffles as it begins ({@code roll}); a watch that ends
     *  and a dust roll that ends each close with a {@code snort} (a watch that ends in the alarm call has the whistle instead). Pure. */
    public static String edgePart(Work from,Work to) {
        if(to==Work.DUST_ROLL&&from!=Work.DUST_ROLL) return "roll";
        if(from==Work.DUST_ROLL&&to!=Work.DUST_ROLL) return "snort";
        if(from==Work.WATCH&&to!=Work.WATCH&&to!=Work.ALARM) return "snort";
        return null;
    }
    /** MF-V2 voices (vicuna.md 8): the family's soft contact hum, the cria's own higher, breathier one; one roll in three, only with kin within 12. */
    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        if(random.nextInt(3)!=0) return null;
        boolean kin=!level().getEntitiesOfClass(Vicuna.class,getBoundingBox().inflate(12),v->v!=this&&v.isAlive()).isEmpty();
        return kin?FaunaVoice.of("vicuna",isBaby()?"cria.hum":"hum"):null;
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The column rule ({@link VicunaContent#punaColumn}) and the block rule ({@link VicunaContent#onPunaGround}). */
    public static boolean checkSpawnRules(EntityType<Vicuna> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return VicunaContent.onPunaGround(level,pos);
    }
    /** The first of a group is the male that leads it; the rest are females. One group in three comes with young. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData data) {
        boolean first=!(data instanceof AgeableMob.AgeableMobGroupData group)||group.getGroupSize()==0;
        if(data==null) data=new AgeableMob.AgeableMobGroupData(random.nextInt(3)==0,.4F);
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        setMale(first&&!isBaby());
        return out;
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.WHEAT);}

    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        if(held.is(Items.SHEARS)) {
            if(level() instanceof ServerLevel server&&readyForShearing()) {
                shear(server,SoundSource.PLAYERS,held);
                gameEvent(GameEvent.SHEAR,player);
                held.hurtAndBreak(1,player,hand.asEquipmentSlot());
                return InteractionResult.SUCCESS_SERVER;
            }
            return InteractionResult.CONSUME;
        }
        boolean food=isFood(held);
        var result=super.mobInteract(player,hand);
        // Fed by a hand: a friend for six days (it lets a friend come to a quarter of the distance), and shearing follows.
        if(food&&result.consumesAction()&&!level().isClientSide()) mind().fedBy(this,player);
        return result;
    }

    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=VicunaContent.VICUNA.create(level,EntitySpawnReason.BREEDING);
        if(child!=null) {
            child.setMale(random.nextBoolean());
            if(!male()) child.mother=getUUID();
            else if(other instanceof Vicuna female) child.mother=female.getUUID();
        }
        LandStock.inherit(this,other,child);
        return child;
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Male",male());
        output.putBoolean("Shorn",shorn());
        output.putLong("ShornAt",shornAt);
        output.putInt("Bites",bites);
        if(mother!=null) output.putString("Mother",mother.toString());
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        restoredLocalCoat=true;
        super.readAdditionalSaveData(input);
        entityData.set(MALE,input.getBooleanOr("Male",false));
        entityData.set(SHORN,input.getBooleanOr("Shorn",false));
        shornAt=input.getLongOr("ShornAt",0L);
        bites=input.getIntOr("Bites",0);
        var m=input.getStringOr("Mother","");
        try {mother=m.isEmpty()?null:UUID.fromString(m);} catch(IllegalArgumentException e) {mother=null;}
        mind().load(input);
        calling=false;wary=false;rolling=false;
    }

    @Override public boolean removeWhenFarAway(double distance) {return false;}
    private static final EntityDimensions CRIA=EntityDimensions.scalable(CRIA_WIDE,CRIA_TALL).withEyeHeight(.62F);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?CRIA:super.getDefaultDimensions(pose);}
    /** A vicuna is not a mount. */
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.ALL;}

    /** The vicunas within {@code reach} of this one, for a test or a census. */
    public List<Vicuna> kin(double reach) {
        return level().getEntitiesOfClass(Vicuna.class,getBoundingBox().inflate(reach),v->v!=this&&v.isAlive());
    }
}
