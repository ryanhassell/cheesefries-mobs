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
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.realisticworldgen.fabric.mob.DigSeepGoal;
import org.realisticworldgen.fabric.mob.FollowLeaderGoal;
import org.realisticworldgen.fabric.mob.Herd;
import org.realisticworldgen.fabric.mob.HerdRingGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.PushTreeGoal;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** BIG FAUNA BF-B6 (1.7, 2.5). THE ELEPHANT: a grey herd led by an old cow, calves in the middle. In a dry river bed the leader kicks and
 *  trunks out a hole until water seeps in and the herd drinks. Now and then one leans on a small tree until it goes over.
 *
 *  <ul>
 *  <li><b>The matriarch.</b> The herd's leader is the grown cow with the lowest UUID within {@link #HERD_LOOK} ({@link #leads}); the rest
 *      string out behind a leader ({@link FollowLeaderGoal}). Only she digs.</li>
 *  <li><b>The seep.</b> {@link DigSeepGoal}: thirsty, with no water in the planet's fields within 24, she digs one bed block into a source that never flows
 *      over shallow groundwater. Any animal can drink there. The bed comes back after 3 days.</li>
 *  <li><b>The tree.</b> {@link PushTreeGoal}: a small natural tree of at most 10 logs goes over; one a day for a herd, two a chunk ever.</li>
 *  <li><b>The herd.</b> It IS a {@link Herd} answering {@link Herd.Answer#RING}: wolves meet a bunch that closes round its calves
 *      ({@link HerdRingGoal}); a person meets a mind that STANDS ({@link Minds#ELEPHANT}). A cow with a calf near answers a person who comes
 *      within 5 of it with a 20-tick tell and a mock charge that stops short ({@link ElephantChargeGoal}); only a player who hit her is
 *      charged for real.</li>
 *  <li><b>Sex and size.</b> A sex is set at birth and at spawn; a bull is the same type at {@code Attributes.SCALE} {@value #BULL_SCALE},
 *      applied at spawn when grown and when a young one grows up ({@link #ageBoundaryReached}); a calf is {@value #CALF_SCALE} of the animal.</li>
 * </ul>
 *  Ten goals at most (counted in {@code ElephantBehaviourTests}), scans gated by the shared goals; block changes only through {@code NaturalSite}.
 *
 *  THE RENDER CONTRACT: {@link Work} (the states of 1.7), {@link #digTick()}, {@link #pushTick()}, {@link #tellSync()}, {@link #male()},
 *  {@link #individual()}; the client half is {@code ElephantRenderState}. There is no renderer here: the install card (BF-I6) writes it. */
public final class Elephant extends Animal implements Herd,Mind.Holder,MobBehaviour.Alarmable,MobBehaviour.Displays,MobBehaviour.Busy,
        FollowLeaderGoal.Follower,DigSeepGoal.Digger,PushTreeGoal.Pusher,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    /** The states of BIG-FAUNA 1.7: idle (ear fan, trunk sway), walk, amble, drink, dig, push, browse, dust, ring, mock charge, sleep (standing).
     *  New values go on the END. */
    public enum Work {IDLE,WALK,AMBLE,DRINK,DIG,PUSH,BROWSE,DUST,RING,MOCK_CHARGE,SLEEP,SALT,SPRAY}
    public enum Voice {RUMBLE,TRUMPET,CALF_SQUEAL,DIG,EAR_FLAP}

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Elephant.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Elephant.class,EntityDataSerializers.BOOLEAN);
    /** The tick of the dig and of the push, -1 when none: the model plays the same stage the server does. */
    private static final EntityDataAccessor<Integer> DIG=SynchedEntityData.defineId(Elephant.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PUSH=SynchedEntityData.defineId(Elephant.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TELL=SynchedEntityData.defineId(Elephant.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SALT_TICK=SynchedEntityData.defineId(Elephant.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3fc> SALT_OFFSET=SynchedEntityData.defineId(Elephant.class,EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> SPRAY_TICK=SynchedEntityData.defineId(Elephant.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SCOOP=SynchedEntityData.defineId(Elephant.class,EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Byte> DUST_TICK=SynchedEntityData.defineId(Elephant.class,EntityDataSerializers.BYTE);

    private static final EntityDataAccessor<Optional<BlockPos>> SEEP=SynchedEntityData.defineId(Elephant.class,EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final EntityDataAccessor<Long> DRAW_START=SynchedEntityData.defineId(Elephant.class,EntityDataSerializers.LONG);

    // ---------------------------------------------------------------- the numbers
    /** A bull is this much bigger than a cow (SH 3.0 m against 2.5; 2.2 x 3.1). */
    public static final double BULL_SCALE=1.15;
    /** The calf is this fraction of the animal. */
    public static final float CALF_SCALE=.35F;
    public static final float WIDE=1.9F,TALL=2.7F,EYES=2.4F;
    public static final double STAND=120,SPEED=.2,KNOCKBACK=.8,FOLLOW=24,DAMAGE=8;
    /** {@link Herd#stand} grown and as a calf; {@link Herd#gallop} grown and as a calf, in a pack's units (an elephant never gallops). */
    public static final double GROWN_STAND=8.0,CALF_STAND=.8,GROWN_GALLOP=.20,CALF_GALLOP=.15;
    /** How far it counts its herd (and looks for the leader), how close it crowds, how far out the ring stands from the calves, how far a wolf frightens. */
    public static final double HERD_LOOK=24,PERSONAL=3.2,RING_RADIUS=4.2,FRIGHTENED=16;
    /** The speed factors the goals use: the walk to a patch, the amble (its fast), and how far the herd keeps behind its leader. */
    public static final double WALK=.9,AMBLE=1.25,KEEP_BEHIND=4.0;
    /** The share of a herd that are bulls. */
    public static final int MALE_PERCENT=25;
    /** Ticks between two looks for the herd's leader. */
    public static final int LEAD_EVERY=100;

    private Mind mind;
    private FollowLeaderGoal follow;
    private int alarm,leadIn;
    private boolean leads,charging,ringing;
    private DigSeepGoal seep;
    ElephantSprayGoal spray;
    private ElephantDustGoal dust;
    private ElephantBark bark;
    private long nextDig,nextPush,hitAt=-1;
    private UUID hitBy;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private float doingPhase;

    public Elephant(EntityType<? extends Elephant> type,Level level) {
        super(type,level);
        leadIn=random.nextInt(LEAD_EVERY);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,STAND)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.ATTACK_DAMAGE,DAMAGE)
                .add(Attributes.FOLLOW_RANGE,FOLLOW);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.ELEPHANT,random);return mind;}

    /** Ten goals: float, the mock charge, the ring (a wolf), the dig and the push (block changes, only through NaturalSite), the mind's wary
     *  (a person: it stands), drink, graze and rest, the string behind a leader. The wolf is the ring's, not the mind's. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        var wiring=Minds.wire(this,mind(),goalSelector).wary(1,AMBLE,null);
        goalSelector.addGoal(2,new ElephantChargeGoal(this));
        goalSelector.addGoal(2,new HerdRingGoal(this,1.0,HERD_LOOK,PERSONAL,RING_RADIUS,FRIGHTENED,Elephant::wolfAfraid).defenseOnly());
        goalSelector.addGoal(3,seep=new DigSeepGoal(this,this,mind(),WALK));
        goalSelector.addGoal(3,new PushTreeGoal(this,this,WALK));
        wiring.drink(4,WALK).forage(5,WALK,Minds.GRAZE).rest(6);
        goalSelector.addGoal(6,new ElephantSaltGoal(this));
        goalSelector.addGoal(6,spray=new ElephantSprayGoal(this));
        goalSelector.addGoal(6,dust=new ElephantDustGoal(this));
        // The matriarch follows no one: the herd strings out behind her.
        follow=new FollowLeaderGoal(this,1.0,FOLLOW,KEEP_BEHIND,220) {
            @Override public boolean canUse() {return !leads&&super.canUse();}
        }.steady();
        goalSelector.addGoal(7,follow);
    }
    /** What closes the ring: a wolf that is not somebody's. */
    public static boolean wolfAfraid(Entity entity) {return entity instanceof Wolf wolf&&!wolf.isTame();}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.IDLE.ordinal());
        data.define(MALE,false);
        data.define(DIG,-1);
        data.define(PUSH,-1);
        data.define(TELL,0);
        data.define(SALT_TICK,-1);
        data.define(SALT_OFFSET,new Vector3f());
        data.define(SPRAY_TICK,-1);
        data.define(SCOOP,false);
        data.define(DUST_TICK,(byte)-1);
        data.define(SEEP,Optional.empty());
        data.define(DRAW_START,-1L);
    }

    // ---------------------------------------------------------------- what the client reads (the render contract)

    public Work work() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public boolean male() {return entityData.get(MALE);}
    /** The tick of the dig ({@code DigSeepGoal.DIG_TICKS} long), or -1; the water is let in at {@code HOLE_AT}. */
    public int digTick() {return entityData.get(DIG);}
    /** The tick of the push ({@code PushTreeGoal.PUSH_TICKS} long), or -1; the tree goes over at {@code FALL_AT}. */
    public int pushTick() {return entityData.get(PUSH);}
    public int saltTick() {return entityData.get(SALT_TICK);}
    public Vector3fc saltOffset() {return entityData.get(SALT_OFFSET);}
    void beginSalt(Vec3 target) {
        entityData.set(SALT_OFFSET,target.subtract(position()).toVector3f());
    }
    void setSaltTick(int tick) {entityData.set(SALT_TICK,tick);}
    public int dustTick() {return entityData.get(DUST_TICK);}
    void setDustTick(int tick) {entityData.set(DUST_TICK,(byte)tick);}
    public int sprayTick() {return entityData.get(SPRAY_TICK);}
    public boolean scooping() {return entityData.get(SCOOP);}
    void setSpray(int tick,boolean scoop) {
        entityData.set(SCOOP,scoop);
        entityData.set(SPRAY_TICK,tick);
    }
    /** The synced tell counter of the mock charge (0 when none; {@link Tell#winding}, {@link Tell#progress}). */
    public int tellSync() {return entityData.get(TELL);}
    /** 0 to 1 from the UUID: puts the ear fan, the trunk sway and the stride out of step with the next elephant. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}
    private void setWork(Work next) {
        if(work()==next)return;
        entityData.set(WORK,(byte)next.ordinal());
        if(!isBaby())switch(next) {
            case DIG -> voice(Voice.DIG);
            case MOCK_CHARGE -> voice(Voice.TRUMPET);
            case RING -> voice(Voice.EAR_FLAP);
            default -> {}
        }
    }

    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case RUMBLE -> BigFaunaCall.ELEPHANT_RUMBLE;
            case TRUMPET -> BigFaunaCall.ELEPHANT_TRUMPET;
            case CALF_SQUEAL -> BigFaunaCall.ELEPHANT_CALF_SQUEAL;
            case DIG -> BigFaunaCall.ELEPHANT_DIG;
            case EAR_FLAP -> BigFaunaCall.ELEPHANT_EAR_FLAP;
        };
        call.say(this);
    }

    // ---------------------------------------------------------------- the matriarch

    /** Pure: whether this animal leads its herd: a grown cow with the lowest UUID of the grown cows near. */
    public static boolean leads(UUID self,boolean cow,boolean grown,Collection<UUID> otherGrownCows) {
        if(!cow||!grown) return false;
        for(var other:otherGrownCows) if(other.compareTo(self)<0) return false;
        return true;
    }
    @Override public boolean leads() {return leads;}
    private void lookForLead() {
        List<Elephant> near=level().getEntitiesOfClass(Elephant.class,getBoundingBox().inflate(HERD_LOOK),e->e!=this&&e.isAlive()&&!e.isBaby()&&!e.male());
        leads=leads(getUUID(),!male(),!isBaby(),near.stream().map(Entity::getUUID).toList());
    }

    // ---------------------------------------------------------------- the mock charge's side

    /** A grown cow guards a calf. */
    public boolean guards() {return !male()&&!isBaby();}
    /** The nearest calf of its kind within {@code reach}, or null. */
    public Elephant calfNear(double reach) {
        List<Elephant> calves=level().getEntitiesOfClass(Elephant.class,getBoundingBox().inflate(reach),m->m!=this&&m.isBaby()&&m.isAlive());
        Elephant best=null;double bestD=Double.MAX_VALUE;
        for(var c:calves) {double d=distanceToSqr(c);if(d<bestD) {bestD=d;best=c;}}
        return best;
    }
    public void setTell(Tell tell) {
        int now=tell==null?0:tell.sync();
        if(entityData.get(TELL)!=now) entityData.set(TELL,now);
    }
    public void setCharging(boolean on) {charging=on;}
    /** The game time this player last hit it, or -1. */
    public long hitAt(Player player) {return hitBy!=null&&hitBy.equals(player.getUUID())?hitAt:-1;}

    // ---------------------------------------------------------------- what a pack sees

    @Override public Answer answer() {return Answer.RING;}
    @Override public double stand() {return isBaby()?CALF_STAND:GROWN_STAND;}
    @Override public double gallop() {
        double health=getHealth()/Math.max(1,getMaxHealth());
        return (isBaby()?CALF_GALLOP:GROWN_GALLOP)*(.55+.45*Math.clamp(health,0,1));
    }
    @Override public boolean holding() {return ringing;}
    @Override public void tested(Entity by) {setAlarm(true);alarm=Math.max(alarm,MobBehaviour.SEARCH_EVERY*3);}
    @Override public void setDisplaying(boolean displaying) {ringing=displaying;}
    @Override public boolean displaying() {return ringing;}
    @Override public void setAlarm(boolean alarmed) {if(alarmed) alarm=Math.max(alarm,40);}
    @Override public boolean alarmed() {return alarm>0;}
    @Override public LivingEntity leader() {return follow==null?null:follow.leader();}

    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {doingPhase=phase;}

    // ---------------------------------------------------------------- the digger's and the pusher's side

    @Override public long nextDig() {return nextDig;}
    @Override public void setNextDig(long time) {nextDig=time;}
    /** Apply the daily limit immediately, even if another cow takes the lead. */
    @Override public void dug(BlockPos hole,long nextTime) {
        nextDig=nextTime;
        for(var other:level().getEntitiesOfClass(Elephant.class,getBoundingBox().inflate(HERD_LOOK),
                e->e!=this&&e.isAlive()&&!e.isNoAi())) {
            other.nextDig=Math.max(other.nextDig,nextTime);
            other.seep.offer(hole);
        }
    }
    @Override public void setDigTick(int tick) {if(entityData.get(DIG)!=tick) entityData.set(DIG,tick);}

    public static final int DRAW_TICKS=36;
    /** Horizontal reach in model pixels before the adult or bull scale is applied. */
    public static boolean drawFits(double reach,float scale) {
        return scale>=1&&scale<=(float)BULL_SCALE&&reach>=39&&reach<=51.5;
    }
    public Optional<BlockPos> seepWater() {return entityData.get(SEEP);}
    /** Game time is shared with late observers. Only the start and cancellation need tracking updates. */
    public int drawTick() {
        long start=entityData.get(DRAW_START),now=level().getGameTime();
        return start>=0&&now>=start&&now-start<DRAW_TICKS?(int)(now-start)+1:0;
    }

    /** Let the shoulders settle for five sips. One draw per visit, never restart after a shove.
     * The goal already checks the source. Keep the ordinary lip pose outside the adult rig's reach. */
    @Override public void seepSip(BlockPos water,int sip) {
        int frame=sip-5;
        if(frame!=1&&seepWater().isEmpty())return;
        if(frame>0&&frame<=DRAW_TICKS&&!isBaby()&&onGround()&&isAlive()&&!isNoAi()&&!isPassenger()
                &&hurtTime==0&&calm()
                &&getDeltaMovement().horizontalDistance()<=WALK_FROM&&canDraw(water)) {
            if(frame==1) {
                entityData.set(SEEP,Optional.of(water));
                entityData.set(DRAW_START,level().getGameTime());
            }
        } else if(seepWater().isPresent())clearDraw();
    }

    private void clearDraw() {
        entityData.set(DRAW_START,-1L);
        entityData.set(SEEP,Optional.empty());
    }

    private boolean canDraw(BlockPos water) {
        double dx=water.getX()+.5-getX(),dz=water.getZ()+.5-getZ();
        double reach=Math.hypot(dx,dz)*16/getScale();
        if(Math.abs(getY()-water.getY()-1)>.01||!drawFits(reach,getScale())
                ||Math.abs(net.minecraft.util.Mth.wrapDegrees(Math.toDegrees(Math.atan2(-dx,dz))-yBodyRot))>20)return false;
        // Include the swept width and the space above the one-block source. Never query a missing chunk.
        var span=new net.minecraft.world.phys.AABB(position(),Vec3.atBottomCenterOf(water.above())).inflate(.4,0,.4);
        for(var p:BlockPos.betweenClosed(BlockPos.containing(span.minX,water.getY()+1,span.minZ),
                BlockPos.containing(span.maxX,water.getY()+3,span.maxZ))) {
            if(!level().hasChunkAt(p)||!level().getBlockState(p).isAir())return false;
        }
        return true;
    }

    @Override public long nextPush() {return nextPush;}
    @Override public void setNextPush(long time) {nextPush=time;}
    @Override public void setPushTick(int tick) {if(entityData.get(PUSH)!=tick) entityData.set(PUSH,tick);}
    @Override public boolean calm() {return alarm<=0&&!ringing&&!charging&&mind().fear()<.3F&&getTarget()==null&&entityData.get(TELL)==0;}
    @Override public boolean mayPush() {return !isBaby();}

    @Override public void treeDown(List<BlockPos> laid,net.minecraft.world.level.block.state.BlockState trunk,long now) {
        if(bark==null&&!isBaby()&&isAlive()&&!isNoAi()&&calm())
            bark=ElephantBark.offer(laid,trunk,position(),now);
    }

    private Work browseTree(Work work) {
        boolean free=isAlive()&&!isBaby()&&!isNoAi()&&calm()&&hurtTime==0&&onGround()
                &&!isInWater()&&!isInLava()&&!isOnFire()&&!isInLove()&&!isPassenger()&&!isVehicle()
                &&getLeashData()==null&&getNavigation().isDone()&&doing==MobBehaviour.Doing.IDLE
                &&org.realisticworldgen.fabric.mob.NaturalSite.griefing((ServerLevel)level());
        var stage=bark.step(level(),position(),level().getGameTime(),work,free,mind().need());
        if(stage==ElephantBark.Stage.WAIT) return work;
        if(stage==ElephantBark.Stage.STOP) {bark=null;return work;}
        var bite=Vec3.atCenterOf(bark.log);
        float yaw=(float)Math.toDegrees(Math.atan2(getX()-bite.x,bite.z-getZ()));
        setYRot(net.minecraft.util.Mth.approachDegrees(getYRot(),yaw,16));
        setYBodyRot(getYRot());
        getLookControl().setLookAt(bite.x,bite.y,bite.z);
        if(stage==ElephantBark.Stage.FINISH) {
            bark=null;
            mind().ate(null,.2F); // A single mouthful. Do not remember logs as grazing patches.
        }
        return Work.BROWSE;
    }

    // ---------------------------------------------------------------- the tick

    // At the adult's 34-tick stride about .019 blocks/tick remain after ground friction.
    private static final double WALK_FROM=.018;

    /** Pure: the state to show, in the order of what beats what. {@code speed} is blocks per tick on the ground. */
    public static Work workFor(boolean mockCharge,boolean ringing,boolean digging,boolean pushing,MobBehaviour.Doing doing,double speed) {
        if(mockCharge) return Work.MOCK_CHARGE;
        if(ringing) return Work.RING;
        if(digging) return Work.DIG;
        if(pushing) return Work.PUSH;
        if(speed>.075) return Work.AMBLE;
        if(speed>WALK_FROM) return Work.WALK;
        if(doing==MobBehaviour.Doing.SLEEP) return Work.SLEEP;
        if(doing==MobBehaviour.Doing.BROWSE) return Work.DRINK;
        if(doing==MobBehaviour.Doing.GRAZE) return Work.BROWSE;
        return Work.IDLE;
    }

    static Work withSalt(Work work,int tick,boolean calf) {
        return work==Work.IDLE&&tick>=0&&tick<ElephantSaltGoal.DURATION&&!calf?Work.SALT:work;
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        if(group!=null) {
            // The first tick: the group is complete. A lone natural spawn (the lone-bull entry) is a bull.
            boolean lone=loneBull(true,group.members());
            group=null;
            if(lone&&!isBaby()&&!male()) {entityData.set(MALE,true);getAttribute(Attributes.SCALE).setBaseValue(BULL_SCALE);}
        }
        if(alarm>0) alarm--;
        if(--leadIn<=0) {leadIn=LEAD_EVERY;lookForLead();}
        double speed=getDeltaMovement().horizontalDistance();
        if(speed>WALK_FROM&&doing==MobBehaviour.Doing.SLEEP) doing=MobBehaviour.Doing.IDLE;
        Work work=workFor(charging||Tell.winding(entityData.get(TELL)),ringing,digTick()>=0,pushTick()>=0,doing,speed);
        work=withSalt(work,saltTick(),isBaby());
        if(work==Work.IDLE&&sprayTick()>=0&&calm())work=Work.SPRAY;
        if(dustTick()>=0) {
            if(work!=Work.IDLE||isNoAi()||!calm()||hurtTime>0)dust.stop();
            else work=Work.DUST;
        }
        if(seepWater().isPresent()&&(work!=Work.DRINK||isNoAi()))clearDraw();
        setWork(bark==null?work:browseTree(work));
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The elephant's range ({@link ElephantContent#onElephantGround}), asked of the planet model at the column. */
    public static boolean checkSpawnRules(EntityType<Elephant> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return ElephantContent.onElephantGround(level,pos);
    }
    // A group can finish with one survivor, forced to bull size on its first tick.
    @Override public boolean checkSpawnRules(LevelAccessor level,EntitySpawnReason reason) {
        if(!super.checkSpawnRules(level,reason))return false;
        if(!firstTick||isBaby()||reason!=EntitySpawnReason.NATURAL&&reason!=EntitySpawnReason.CHUNK_GENERATION)return true;
        var box=getType().getDimensions().scale((float)BULL_SCALE).makeBoundingBox(position());
        return level.hasChunksAt(BlockPos.containing(box.getMinPosition()),BlockPos.containing(box.getMaxPosition()))
                &&level.noBlockCollision(this,box);
    }
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData data) {
        // A natural spawn group shares one data object: it counts the members, so a group of exactly one (the lone-bull entry) is known.
        boolean natural=reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION;
        if(natural&&data==null) data=new HerdData();
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        if(out instanceof HerdData herd) {herd.members++;group=herd;}
        boolean bull=random.nextInt(100)<MALE_PERCENT;
        entityData.set(MALE,bull);
        if(bull&&!isBaby()) getAttribute(Attributes.SCALE).setBaseValue(BULL_SCALE);
        // A herd does not all dig or push on the morning it is made.
        long now=level.getLevel().getGameTime();
        nextDig=now+random.nextInt((int)DigSeepGoal.DAY_TICKS);
        nextPush=now+random.nextInt((int)PushTreeGoal.DAY_TICKS);
        return out;
    }
    /** The shared data of a natural spawn group: counts its members (the whole group is made within one call, before any elephant ticks). */
    public static final class HerdData extends net.minecraft.world.entity.AgeableMob.AgeableMobGroupData {
        int members;
        public HerdData() {super(true);}
        public int members() {return members;}
    }
    /** The lone-bull rule (BIG-FAUNA 1.0: one group in four is a lone bull): a natural group of exactly one is a bull. */
    public static boolean loneBull(boolean natural,int members) {return natural&&members==1;}
    private HerdData group;
    /** A young bull grows into the bull's size. */
    @Override protected void ageBoundaryReached() {
        super.ageBoundaryReached();
        if(!level().isClientSide()&&!isBaby()&&male()) getAttribute(Attributes.SCALE).setBaseValue(BULL_SCALE);
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.SUGAR_CANE);}
    @Override public net.minecraft.world.InteractionResult mobInteract(Player player,net.minecraft.world.InteractionHand hand) {
        boolean food=isFood(player.getItemInHand(hand));
        var result=super.mobInteract(player,hand);
        if(food&&result.consumesAction()&&!level().isClientSide()) mind().fedBy(this,player);
        return result;
    }
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=ElephantContent.ELEPHANT.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,other,child);
        // The sex is set at birth; the bull's size comes when the calf grows up (ageBoundaryReached).
        if(child!=null) child.entityData.set(MALE,random.nextInt(100)<MALE_PERCENT);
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
        output.putBoolean("Male",male());
        output.putLong("NextDig",nextDig);
        output.putLong("NextPush",nextPush);
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        // Even a resident without coat data has already had its first admission.
        freshCoat=false;
        super.readAdditionalSaveData(input);
        entityData.set(MALE,input.getBooleanOr("Male",false));
        nextDig=input.getLongOr("NextDig",0L);
        nextPush=input.getLongOr("NextPush",0L);
        mind().load(input);
        alarm=0;ringing=false;charging=false;bark=null;
    }

    @Override protected float getSoundVolume() {return .7F;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}
    /** An animal holding a ring is holding a POSITION. */
    @Override public boolean isPushable() {return !ringing;}

    private static final EntityDimensions CALF=EntityDimensions.scalable(WIDE*CALF_SCALE,TALL*CALF_SCALE).withEyeHeight(EYES*CALF_SCALE);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?CALF:super.getDefaultDimensions(pose);}
}
