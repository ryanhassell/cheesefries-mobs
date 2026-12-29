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
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.NeedGoals;
import org.realisticworldgen.fabric.mob.Tell;
import org.realisticworldgen.fabric.mob.WallowGoal;

import java.util.UUID;

/** LARGE FAUNA 2, LF2-B2 (page design/large-fauna-2/white_rhinoceros.md). THE WHITE RHINOCEROS: the savanna's wallower and its one honest charge.
 *
 *  <ul>
 *  <li><b>The blind charge</b> ({@link BlindChargeGoal}): it cannot see you, only your movement; a player who comes at it walking or sprinting, or hits it,
 *      is met by a 20-tick tell and one straight rush, hit through {@code doHurtTarget} ({@link #DAMAGE} on the installed ladder: the crocodile's rung).</li>
 *  <li><b>The wallow</b> ({@link WallowGoal}): once a day in dust or on open mud. Only dry rolls can leave a grass mark.</li>
 *  <li><b>Graze, drink, rest</b> from the mind ({@link Minds#WHITE_RHINOCEROS}); a calf follows its cow and keeps {@link #CALF_LEAD} blocks IN FRONT
 *      of her ({@link FollowMotherGoal}).</li>
 *  <li><b>Size.</b> 1.7 x 1.8 (page 3, BIG); a calf is {@value #CALF_SCALE} of the animal. No sex difference, no drops, no horn item, ever.</li>
 *  </ul>
 *  Eight goals (the page's seven and one stroll).
 *
 *  THE RENDER CONTRACT: {@link Work}, {@link #wallowTick()}, {@link #tellSync()}, {@link #individual()}; the client half is {@code RhinocerosRenderState}. */
public final class WhiteRhinoceros extends Animal implements Mind.Holder,MobBehaviour.Alarmable,MobBehaviour.Busy,WallowGoal.Wallower,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    public enum Work {
        IDLE,WALK,TROT,GRAZE,WALLOW,TELL,CHARGE,LOST,SLEEP,DRINK;

        // Older readers clamp negative work bytes to idle. Do not send 9, which they show as sleep.
        private static final Work[] VALUES=values();
        public byte code() {return this==DRINK?-1:(byte)ordinal();}
        public static Work decode(byte code) {return code==-1?DRINK:VALUES[Math.clamp((int)code,0,SLEEP.ordinal())];}
    }
    public enum Voice {SNORT,PANT,CALF_SQUEAL,WALLOW}

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(WhiteRhinoceros.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> WALLOW=SynchedEntityData.defineId(WhiteRhinoceros.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TELL=SynchedEntityData.defineId(WhiteRhinoceros.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> CALL_START=SynchedEntityData.defineId(WhiteRhinoceros.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Byte> CALL_TURN=SynchedEntityData.defineId(WhiteRhinoceros.class,EntityDataSerializers.BYTE);
    public static final int SQUEAL_TICKS=16,ANSWER_AT=20,ANSWER_END=40;

    // ---------------------------------------------------------------- the numbers
    public static final float WIDE=1.7F,TALL=1.8F,EYES=1.5F;
    /** The calf is this fraction of the animal (hitbox .68 x .72: it fits the crocodile, page 6). */
    public static final float CALF_SCALE=.4F;

    public static final double STAND=90,SPEED=.2,KNOCKBACK=.8,FOLLOW=24,DAMAGE=6;
    /** {@code Herd#stand}-style figures are not used (it keeps no herd); these are the speed factors the goals use: the walk to a patch. */
    public static final double WALK=.9;
    /** How far in front of its cow the calf keeps, how far off it starts to follow and settles. */
    public static final double CALF_LEAD=2.5,CALF_START=6,CALF_SETTLE=2;

    private Mind mind;
    private int alarm;
    private UUID callingCalf;
    private long nextWallow,hitAt=-1;
    private WallowGoal bath;
    private WrappedGoal forage,drink,rest;
    private int arrival=-1;
    private Work activity=Work.IDLE;
    private final RhinocerosPosture posture;
    private UUID hitBy;
    private final MotherLink<WhiteRhinoceros> family=new MotherLink<>(WhiteRhinoceros.class);
    private boolean charging,lost;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private float doingPhase;

    public WhiteRhinoceros(EntityType<? extends WhiteRhinoceros> type,Level level) {
        super(type,level);
        posture=level.isClientSide()?new RhinocerosPosture():null;
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,STAND)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.ATTACK_DAMAGE,DAMAGE)
                .add(Attributes.FOLLOW_RANGE,FOLLOW);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.WHITE_RHINOCEROS,random);return mind;}

    /** Eight goals: float, the blind charge, the wallow, the calf's lead in front of its mother, then the mind's drink, graze and rest, and a stroll. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(2,new BlindChargeGoal(this));
        goalSelector.addGoal(3,bath=new WallowGoal(this,this,WALK));
        goalSelector.addGoal(3,new FollowMotherGoal(this,()->isBaby()?motherOf():null,CALF_START,CALF_SETTLE,1.0,1.4,CALF_LEAD));
        var wiring=Minds.wire(this,mind(),goalSelector);
        wiring.drink(4,WALK).forage(5,WALK,Minds.GRAZE).rest(6);
        for(var entry:goalSelector.getAvailableGoals()) {
            if(entry.getGoal() instanceof NeedGoals.Forage)forage=entry;
            if(entry.getGoal() instanceof NeedGoals.Drink)drink=entry;
            if(entry.getGoal() instanceof NeedGoals.Rest)rest=entry;
        }
        goalSelector.addGoal(7,new WaterAvoidingRandomStrollGoal(this,.7,100));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.IDLE.ordinal());
        data.define(WALLOW,-1);
        data.define(TELL,0);
        data.define(CALL_START,-1L);
        data.define(CALL_TURN,(byte)0);
    }

    // ---------------------------------------------------------------- what the client reads (the render contract)

    public Work work() {return Work.decode(entityData.get(WORK));}
    public RhinocerosPosture posture() {return posture;}
    /** The tick of the wallow roll ({@code WallowGoal.TOTAL} long), or -1. */
    public int wallowTick() {return entityData.get(WALLOW);}
    /** The synced tell counter of the charge (0 when none; {@link Tell#winding}, {@link Tell#ticks}). */
    public int tellSync() {return entityData.get(TELL);}
    /** 0 to 1 from the UUID: puts the ear swivel, the tail and the head turn out of step with the next rhinoceros. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}
    private void setWork(Work next) {if(work()!=next) entityData.set(WORK,next.code());}

    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case SNORT -> BigFaunaCall.WHITE_RHINOCEROS_SNORT;
            case PANT -> BigFaunaCall.WHITE_RHINOCEROS_PANT;
            case CALF_SQUEAL -> BigFaunaCall.WHITE_RHINOCEROS_CALF_SQUEAL;
            case WALLOW -> BigFaunaCall.WHITE_RHINOCEROS_WALLOW;
        };
        SavannaCalls.play(this,call,voice==Voice.SNORT?1F:.55F);
    }

    // ---------------------------------------------------------------- the charge's side

    public void setTell(Tell tell) {
        int now=tell==null?0:tell.sync();
        if(entityData.get(TELL)!=now) entityData.set(TELL,now);
    }
    public void setCharging(boolean on) {charging=on;}
    public void setLost(boolean on) {lost=on;}
    /** The game time this player last hit it, or -1. */
    public long hitAt(Player player) {return hitBy!=null&&hitBy.equals(player.getUUID())?hitAt:-1;}

    // ---------------------------------------------------------------- the wallow's side

    @Override public long nextWallow() {return nextWallow;}
    @Override public void setNextWallow(long time) {nextWallow=time;}
    @Override public void setWallowTick(int tick) {if(entityData.get(WALLOW)!=tick) entityData.set(WALLOW,tick);}
    @Override public boolean calm() {return alarm<=0&&!charging&&mind().fear()<.3F&&getTarget()==null;}
    @Override public boolean mayWallow() {
        // mayBeLeashed also covers the interval before a saved lead finds its holder.
        return !isBaby()&&!isNoAi()&&!mayBeLeashed()&&!isPassenger()&&!isVehicle()&&!isInLove()
                &&hasPose(Pose.STANDING)&&!isSleeping()&&doing!=MobBehaviour.Doing.SLEEP&&doing!=MobBehaviour.Doing.REST;
    }
    @Override public boolean usesMud() {return mayWallow();}

    @Override public void setAlarm(boolean alarmed) {if(alarmed) alarm=Math.max(alarm,40);}
    @Override public boolean alarmed() {return alarm>0;}
    @Override public void setDoing(MobBehaviour.Doing doing) {
        this.doing=doing;
        if(doing==MobBehaviour.Doing.BROWSE)arrival=tickCount;
    }
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {doingPhase=phase;}

    // ---------------------------------------------------------------- the calf's mother

    private WhiteRhinoceros motherOf() {return family.resolve(this);}
    @Override protected void ageBoundaryReached() {
        super.ageBoundaryReached();
        if(!isBaby()) family.clear();
        if(!level().isClientSide()) endCall();
    }

    // A calf lifts its chin. Its cow pricks her ears towards that particular squeal before panting back.
    public float callTicks(float partial) {
        long start=entityData.get(CALL_START);
        return start<0?-1:level().getGameTime()-start+partial;
    }
    public int callTurn() {return entityData.get(CALL_TURN);}

    private boolean readyToCall() {
        Work current=activity; // Displaying a need never changes who calls or answers.
        return (current==Work.IDLE||current==Work.WALK||current==Work.GRAZE)
                &&(doing==MobBehaviour.Doing.IDLE||doing==MobBehaviour.Doing.GRAZE)
                &&onGround()&&!isPassenger()&&!isNoAi()&&!isOnFire()&&hurtTime==0
                &&!lost&&wallowTick()<0&&!Tell.winding(tellSync())&&calm()&&SavannaCalls.canCall(this);
    }

    private void beginCall(WhiteRhinoceros partner) {
        // Turn towards the source of the sound without steering either animal's path.
        float yaw=partner==null?0:Mth.wrapDegrees((float)Math.toDegrees(
                Math.atan2(getX()-partner.getX(),partner.getZ()-getZ()))-yBodyRot);
        entityData.set(CALL_TURN,(byte)Math.round(Math.clamp(yaw,-25F,25F)));
        entityData.set(CALL_START,level().getGameTime());
    }

    private void endCall() {
        callingCalf=null;
        entityData.set(CALL_START,-1L);
        entityData.set(CALL_TURN,(byte)0);
    }

    void squeal(WhiteRhinoceros cow) {
        if(!isBaby()||entityData.get(CALL_START)>=0||!readyToCall()) return;
        boolean near=cow!=null&&cow.level()==level()&&!cow.isBaby()&&cow.isAlive()&&distanceToSqr(cow)<144;
        beginCall(near?cow:null);
        voice(Voice.CALF_SQUEAL);
        if(near&&cow.entityData.get(CALL_START)<0&&cow.readyToCall()) {
            cow.callingCalf=getUUID();
            cow.beginCall(this);
        }
    }

    void tickCall() {
        long start=entityData.get(CALL_START);
        if(start<0) return;
        long elapsed=level().getGameTime()-start;
        if(elapsed<0||elapsed>=(isBaby()?SQUEAL_TICKS:ANSWER_END)||!readyToCall()) {
            endCall();
            return;
        }
        if(callingCalf==null) return;
        if(elapsed>ANSWER_AT||!(level().getEntity(callingCalf) instanceof WhiteRhinoceros calf)
                ||calf.level()!=level()||!calf.isBaby()||!calf.readyToCall()||distanceToSqr(calf)>=144) {
            endCall();
        } else if(elapsed==ANSWER_AT) {
            callingCalf=null;
            voice(Voice.PANT);
        }
    }

    // ---------------------------------------------------------------- the state shown and the tick

    /** Pure: the state to show, in the order of what beats what. {@code speed} is blocks per tick on the ground. */
    public static Work workFor(boolean wallowing,boolean charging,boolean tell,boolean lost,MobBehaviour.Doing doing,double speed) {
        if(wallowing) return Work.WALLOW;
        if(charging) return Work.CHARGE;
        if(tell) return Work.TELL;
        if(lost) return Work.LOST;
        if(speed>.085) return Work.TROT;
        if(speed>.02) return Work.WALK;
        if(doing==MobBehaviour.Doing.SLEEP) return Work.SLEEP;
        if(doing==MobBehaviour.Doing.GRAZE) return Work.GRAZE;
        return Work.IDLE;
    }

    private Work displayWork() {
        if(activity!=Work.IDLE||isNoAi()||!onGround()||!isAlive()||isPassenger()||hurtTime>0||isOnFire())return activity;
        // Both needs report BROWSE only on arrival and again on every valid bite or sip.
        if(doing==MobBehaviour.Doing.BROWSE&&arrival==tickCount&&navigation.isDone()) {
            if(drink!=null&&drink.isRunning())return Work.DRINK;
            if(forage!=null&&forage.isRunning())return Work.GRAZE;
        }
        // Rest signals only on start. Residual motion can clear SLEEP while that same goal is still active.
        if(doing==MobBehaviour.Doing.IDLE&&rest!=null&&rest.isRunning()&&!isInWater()&&entityData.get(CALL_START)<0)
            return Work.SLEEP;
        return activity;
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {posture.tick(work());return;}
        if(bath!=null&&isNoAi()) bath.stop(); // Paused selectors cannot release their own claim.
        if(alarm>0) alarm--;
        double speed=getDeltaMovement().horizontalDistance();
        if(Mth.abs((float)speed)>.02&&doing==MobBehaviour.Doing.SLEEP) doing=MobBehaviour.Doing.IDLE;
        Work previous=work();
        activity=workFor(wallowTick()>=0,charging,Tell.winding(entityData.get(TELL)),lost,doing,speed);
        setWork(displayWork());
        Work current=work();
        if(current!=previous) {
            if(current==Work.TELL) voice(Voice.SNORT);
            if(current==Work.WALLOW) voice(Voice.WALLOW);
        }
        tickCall();
        if(isBaby()&&SavannaCalls.due(this,820)&&readyToCall()) squeal(motherOf());
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The savanna column ({@link RhinoContent#onRhinoGround}), asked of the planet model at the column. */
    public static boolean checkSpawnRules(EntityType<WhiteRhinoceros> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return RhinoContent.onRhinoGround(level,pos);
    }
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData data) {
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        // A group does not all roll on the morning it is made.
        nextWallow=level.getLevel().getGameTime()+random.nextInt((int)WallowGoal.DAY_TICKS);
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
        var child=RhinoContent.WHITE_RHINOCEROS.create(level,EntitySpawnReason.BREEDING);
        if(child!=null) child.family.remember(this);
        LandStock.inherit(this,other,child);
        return child;
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) {
            setAlarm(true);
            if(source.getEntity() instanceof Player player) {hitBy=player.getUUID();hitAt=level.getGameTime();}
        }
        return hurt;
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putLong("NextWallow",nextWallow);
        family.save(output);
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
        nextWallow=input.getLongOr("NextWallow",0L);
        family.load(input);
        mind().load(input);
        alarm=0;charging=false;lost=false;
        endCall();
    }

    @Override protected float getSoundVolume() {return .7F;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}

    private static final EntityDimensions CALF=EntityDimensions.scalable(WIDE*CALF_SCALE,TALL*CALF_SCALE).withEyeHeight(EYES*CALF_SCALE);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?CALF:super.getDefaultDimensions(pose);}
}
