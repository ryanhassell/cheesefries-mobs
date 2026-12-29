package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.mob.HeldSaltGoal;
import org.realisticworldgen.fabric.mob.Herd;
import org.realisticworldgen.fabric.mob.HerdRingGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.NeedGoals;
import org.realisticworldgen.fabric.mob.WallowGoal;

/** BIG FAUNA BF-B1 (1.2, 2.5). THE PLAINS BISON: a dark humped herd on the open grassland, calves the colour of rust.
 *
 *  <ul>
 *  <li><b>The herd.</b> It IS a {@link Herd} answering {@link Herd.Answer#RING}: wolves meet a bunch that closes round its calves
 *      ({@link HerdRingGoal}, the musk ox's own goal) and a player meets a bunch that RUNS ({@code Mind.Style.BUNCH}, {@link Minds#BISON}).
 *      A grown bison stands past what a pack commits to ({@link #GROWN_STAND}), a calf under it.</li>
 *  <li><b>The wallow.</b> Once a day an adult rolls in the dust ({@link WallowGoal}): a bare patch within 16, else a flat grass spot, which
 *      becomes plain dirt only through {@code NaturalSite} and greens over again in a day or two.
 *      A nearby calf can copy a completed roll on the vacated patch without disturbing the soil.</li>
 *  <li><b>The bellow.</b> Bulls bellow in the local summer ({@link #inRut}); {@link #voice} is an empty hook until BF-V fills it.</li>
 *  <li><b>Size.</b> 1.4 x 1.8 (BIG-FAUNA 1.0); a bull is the same type at {@code Attributes.SCALE} {@value #BULL_SCALE}; a calf is
 *      {@value #CALF_SCALE} of the animal.</li>
 * </ul>
 *  Ten goals at most, scans gated by the shared goals; block changes only through {@code NaturalSite}.
 *
 *  THE RENDER CONTRACT: {@link Work} (the states of 1.2), {@link #wallowTick()}, {@link #male()}, {@link #individual()}; the client
 *  half is {@code BisonRenderState}. There is no renderer here: the install card (BF-I1) writes it. */
public final class Bison extends Animal implements Herd,Mind.Holder,MobBehaviour.Alarmable,MobBehaviour.Displays,MobBehaviour.Busy,
        WallowGoal.Wallower,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    /** The states of BIG-FAUNA 1.2: idle (chew cud), walk, trot, gallop, graze, wallow, ring, bellow, sleep. New values go on the END. */
    public enum Work {IDLE,WALK,TROT,GALLOP,GRAZE,WALLOW,RING,BELLOW,SLEEP,LICK,LICK_PILE}
    public enum Voice {BELLOW,GRUNT,CALF_BLEAT,ROLL}

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Bison.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Bison.class,EntityDataSerializers.BOOLEAN);
    /** The tick of the wallow roll, -1 when none: the model plays the same stage the server does. */
    private static final EntityDataAccessor<Integer> WALLOW=SynchedEntityData.defineId(Bison.class,EntityDataSerializers.INT);

    // ---------------------------------------------------------------- the numbers
    /** A bull is this much bigger than a cow (SH 1.8 m against 1.5). */
    public static final double BULL_SCALE=1.15;
    /** The calf is this fraction of the animal (hitbox .63 x .81). */
    public static final float CALF_SCALE=.45F;
    public static final float WIDE=1.4F,TALL=1.8F;
    public static final double STAND=40,SPEED=.22,KNOCKBACK=.6,FOLLOW=24;
    /** {@link Herd#stand} grown and as a calf; {@link Herd#gallop} grown and as a calf, in a pack's units (a bison outruns wolves). */
    public static final double GROWN_STAND=4.0,CALF_STAND=.8,GROWN_GALLOP=.40,CALF_GALLOP=.31;
    /** How far it counts its herd, how close it crowds, how far out the ring stands from the calves, how far a wolf is frightening. */
    public static final double HERD_LOOK=20,PERSONAL=2.8,RING_RADIUS=3.4,FRIGHTENED=16;
    /** The speed factors the goals use: the stroll, the walk to a patch, the run from a player. */
    public static final double STROLL=.7,WALK=.9,RUN=1.55;
    /** The steppe seam, on the habitability continuum (0 dry to 1 closed forest): below it is the saiga's dry steppe, at or over it
     *  the bison's prairie. It sits inside the steppe position (under {@code positionEdge(0)}, .16), at its wetter half. The saiga
     *  (BF-B5) read this same number until BF-CENSUS-4 (user yes, 2026-11-10, from the census sweeps): its seam is now its own .15. */
    public static final double STEPPE_SPLIT=.11;
    /** The summer rut, as a share of the local year (BirdSeason's phase: .5 is midsummer), and its half width. */
    public static final float RUT_MIDDLE=.5F,RUT_HALF=.10F;
    /** A bull bellows every {@code BELLOW_MIN..BELLOW_MAX} ticks in the rut, for {@code BELLOW_TICKS}. */
    public static final int BELLOW_MIN=500,BELLOW_MAX=1500,BELLOW_TICKS=50;

    private Mind mind;
    private int alarm,bellowIn,bellowing;
    private long nextWallow;
    private BisonCalfWallowGoal calfWallow;
    private final BisonSalt salt=new BisonSalt();
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private float doingPhase;
    private boolean ringing;
    /** Client only, eased 0..1: how far the ring is closed and how far into the wallow. */
    public float ring,ringO,wallow,wallowO;
    // Client pose only. Keep the last roll angle briefly when a threat ends a wallow.
    public static final int RISE_TICKS=10;
    public int riseTicks;
    private WrappedGoal forage;
    private int biteTick=-1;
    private float lick,lickO,graze,grazeO;
    private float lickHeight;
    // Client only. A newly tracked sleeper should already be lying down.
    private int recline=-1,reclineO;
    private static final int SETTLE_TICKS=20;
    public float recline(float partialTick) {
        return recline<0?-1F:Mth.lerp(partialTick,reclineO,recline)/SETTLE_TICKS;
    }
    public float graze(float partialTick) {return Mth.lerp(partialTick,grazeO,graze);}
    public float lickHeight() {return lickHeight;}
    public float lick(float partialTick) {return Mth.lerp(partialTick,lickO,lick);}

    public Bison(EntityType<? extends Bison> type,Level level) {
        super(type,level);
        bellowIn=BELLOW_MIN+random.nextInt(BELLOW_MAX-BELLOW_MIN);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,STAND)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.FOLLOW_RANGE,FOLLOW);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.BISON,random);return mind;}

    /** Float, the ring, the adult wallow, then the mind's wary (a bunch that runs from a player), drink, graze,
     *  cohesion and rest, a stroll and a look. The wolf is the ring's, not the mind's ({@link Minds#BISON} fears nothing by type). */
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        var wiring=Minds.wire(this,mind(),goalSelector).wary(1,RUN,null);
        // The ring goal also owns ordinary herd movement. Yield to its wolf before the display even starts.
        HeldSaltGoal.install(goalSelector,1,this,()->calm()&&doing==MobBehaviour.Doing.IDLE
                &&bellowing==0&&wallowTick()<0&&!isInPowderSnow&&!mind().wants(Mind.Need.SAFETY)
                &&mind().noticed(this,FRIGHTENED,Bison::wolfAfraid)==null);
        goalSelector.addGoal(2,new HerdRingGoal(this,1.0,HERD_LOOK,PERSONAL,RING_RADIUS,FRIGHTENED,Bison::wolfAfraid));
        goalSelector.addGoal(3,new WallowGoal(this,this,WALK));
        wiring.drink(4,WALK).forage(5,WALK,Minds.GRAZE).cohesion(5,1.0).rest(6);
        for(var entry:goalSelector.getAvailableGoals()) {
            if(entry.getGoal() instanceof NeedGoals.Forage)forage=entry;
        }
        goalSelector.addGoal(6,calfWallow=new BisonCalfWallowGoal(this));
        goalSelector.addGoal(7,new Stroll());
        goalSelector.addGoal(8,new LookAtPlayerGoal(this,Player.class,8));
    }

    /** A short salt visit can replace a stroll. Higher priority movement still interrupts it. */
    private final class Stroll extends WaterAvoidingRandomStrollGoal {
        private boolean visiting;
        Stroll() {super(Bison.this,STROLL,100);}
        @Override public boolean canUse() {
            visiting=salt.tryStep(Bison.this);
            return visiting||super.canUse();
        }
        @Override public void start() {if(!visiting)super.start();}
        @Override public boolean requiresUpdateEveryTick() {return visiting;}
        @Override public boolean canContinueToUse() {
            return visiting?salt.continuing(Bison.this):super.canContinueToUse();
        }
        @Override public void tick() {
            if(visiting)salt.step(Bison.this);
            else super.tick();
        }
        @Override public void stop() {
            if(visiting)salt.stop(Bison.this);
            else super.stop();
            visiting=false;
        }
    }
    /** What closes the ring: a wolf that is not somebody's. (A player is the mind's: the bunch runs.) */
    public static boolean wolfAfraid(Entity entity) {return entity instanceof Wolf wolf&&!wolf.isTame();}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.IDLE.ordinal());
        data.define(MALE,false);
        data.define(WALLOW,-1);
    }

    // ---------------------------------------------------------------- what the client reads (the render contract)

    public Work work() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public boolean male() {return entityData.get(MALE);}
    /** The tick of the wallow roll ({@code WallowGoal.TOTAL} long), or -1. */
    public int wallowTick() {return entityData.get(WALLOW);}
    /** 0 to 1 from the UUID: puts the tail swish, the head tilt and the chew out of step with the next bison. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}
    private void setWork(Work next) {
        if(work()==next)return;
        entityData.set(WORK,(byte)next.ordinal());
        if(next==Work.WALLOW&&!isBaby())voice(Voice.ROLL);
    }

    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case BELLOW -> BigFaunaCall.BISON_BELLOW;
            case GRUNT -> BigFaunaCall.BISON_GRUNT;
            case CALF_BLEAT -> BigFaunaCall.BISON_CALF_BLEAT;
            case ROLL -> BigFaunaCall.BISON_ROLL;
        };
        call.say(this);
    }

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

    @Override public void setDoing(MobBehaviour.Doing doing) {
        this.doing=doing;
        // Drink and Forage both signal BROWSE. Only a fresh forage arrival is a bite.
        if(doing==MobBehaviour.Doing.BROWSE&&forage!=null&&forage.isRunning())biteTick=tickCount;
    }
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {doingPhase=phase;}

    // ---------------------------------------------------------------- the wallow's side

    @Override public long nextWallow() {return nextWallow;}
    @Override public void setNextWallow(long time) {nextWallow=time;}
    @Override public void setWallowTick(int tick) {
        int previous=wallowTick();
        if(previous==tick) return;
        entityData.set(WALLOW,tick);
        if(!isBaby()&&level() instanceof ServerLevel level) calfWallow.adultTick(level,previous,tick);
    }
    BisonCalfWallowGoal calfWallow() {return calfWallow;}
    // Share only the rendering clock. A calf never starts the terrain-changing adult goal.
    void setCalfWallowTick(int tick) {if(wallowTick()!=tick) entityData.set(WALLOW,tick);}
    @Override public boolean calm() {return alarm<=0&&!ringing&&mind().fear()<.3F&&getTarget()==null;}
    @Override public boolean mayWallow() {return !isBaby();}

    // ---------------------------------------------------------------- the rut and the tick

    /** Whether the local year is in the bulls' summer: pure over the year phase. */
    public static boolean inRut(float phase) {
        float off=Math.abs(phase-RUT_MIDDLE);
        return Math.min(off,1-off)<=RUT_HALF;
    }
    /** Pure: the state to show, in the order of what beats what. {@code speed} is blocks per tick on the ground. */
    public static Work workFor(boolean wallowing,boolean ring,boolean bellow,MobBehaviour.Doing doing,double speed) {
        if(wallowing) return Work.WALLOW;
        if(ring) return Work.RING;
        if(bellow) return Work.BELLOW;
        if(speed>.15) return Work.GALLOP;
        if(speed>.085) return Work.TROT;
        if(speed>.02) return Work.WALK;
        if(doing==MobBehaviour.Doing.SLEEP) return Work.SLEEP;
        if(doing==MobBehaviour.Doing.GRAZE) return Work.GRAZE;
        return Work.IDLE;
    }

    /** NeedGoals.Forage accepts both turf below the feet and plants at hoof height. */
    static boolean canCrop(LevelReader level,Vec3 feet,BlockPos food) {
        var here=BlockPos.containing(feet);
        int y=here.getY();
        if(food.getY()<y-1||food.getY()>y||feet.y-y>.1)return false;
        double dx=food.getX()+.5-feet.x,dz=food.getZ()+.5-feet.z;
        // The goal stops up to 1.6 blocks from a point jittered by .4 on either axis.
        if(dx*dx+dz*dz>2.17*2.17||!level.hasChunkAt(food)||!Minds.GRAZE.test(level.getBlockState(food)))return false;
        var soil=new BlockPos(food.getX(),y-1,food.getZ());
        if(!level.getBlockState(soil).isFaceSturdy(level,soil,Direction.UP))return false;
        for(var p:BlockPos.betweenClosed(here,soil.above(2))) {
            if(!level.hasChunkAt(p))return false;
            var state=level.getBlockState(p);
            if(state.isAir()||state.is(Blocks.LEAF_LITTER)||state.is(Blocks.MOSS_CARPET))continue;
            if(!Minds.GRAZE.test(state)||!state.getCollisionShape(level,p).isEmpty()||!state.getFluidState().isEmpty())return false;
        }
        return true;
    }

    private Work grazing(Work base) {
        if(base!=Work.IDLE||doing!=MobBehaviour.Doing.BROWSE||biteTick!=tickCount
                ||!calm()||!isAlive()||hurtTime>0||!onGround()||isInWater()||isInLava()||isOnFire()
                ||isPassenger()||isVehicle()||!navigation.isDone()||!getLookControl().isLookingAtTarget())return base;
        var aim=getLookControl().getWantedPosition();
        if(!canCrop(level(),position(),BlockPos.containing(aim)))return base;
        var offset=aim.subtract(position());
        if(offset.horizontalDistanceSqr()>.25) {
            float bearing=(float)(Mth.atan2(-offset.x,offset.z)*Mth.RAD_TO_DEG);
            float turn=Mth.approachDegrees(getYRot(),bearing,10);
            setYRot(turn);
            setYBodyRot(turn);
            if(Math.abs(Mth.wrapDegrees(bearing-turn))>12)return base;
        }
        return Work.GRAZE;
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(alarm>0) alarm--;
        if(bellowing>0) bellowing--;
        else if(male()&&!isBaby()&&--bellowIn<=0) {
            bellowIn=BELLOW_MIN+random.nextInt(BELLOW_MAX-BELLOW_MIN);
            if(inRut(BirdSeason.phase(level(),blockPosition()))&&!ringing&&wallowTick()<0) {
                bellowing=BELLOW_TICKS;voice(Voice.BELLOW);
            }
        }
        double speed=getDeltaMovement().horizontalDistance();
        if(Mth.abs((float)speed)>.02&&doing==MobBehaviour.Doing.SLEEP) doing=MobBehaviour.Doing.IDLE;
        var base=workFor(wallowTick()>=0,ringing,bellowing>0,doing,speed);
        setWork(salt.update(this,grazing(base)));
    }
    private void ease() {
        ringO=ring;wallowO=wallow;
        var pose=work();
        // Settle over one second and rise twice as fast. Interruptions reverse from the current fold.
        if(recline<0)recline=pose==Work.SLEEP?SETTLE_TICKS:0;
        reclineO=recline;
        recline=pose==Work.SLEEP?Math.min(SETTLE_TICKS,recline+1):Math.max(0,recline-2);
        grazeO=graze;
        graze=pose==Work.GRAZE?Math.min(1F,graze+.1F):pose==Work.IDLE?Math.max(0F,graze-.1F):0;
        lickO=lick;
        // Keep the surface height through the lift back to idle.
        boolean tasting=pose==Work.LICK||pose==Work.LICK_PILE;
        lick=tasting?Math.min(1F,lick+.08F):pose==Work.IDLE?Math.max(0F,lick-.08F):0;
        if(tasting||lickO==0)lickHeight=pose==Work.LICK_PILE?.125F:0F;
        ring=Math.clamp(ring+Math.clamp((pose==Work.RING?1:0)-ring,-.06F,.06F),0,1);
        int tick=wallowTick();
        if(tick>=0) {
            riseTicks=0;
            wallow=Math.min(1F,tick/(float)WallowGoal.TOTAL);
        } else if(wallow>0&&riseTicks<RISE_TICKS) riseTicks++;
        else wallow=0;
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The prairie column ({@link BisonContent#onPrairie}), asked of the planet model at the column. */
    public static boolean checkSpawnRules(EntityType<Bison> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return BisonContent.onPrairie(level,pos);
    }
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData data) {
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        boolean bull=random.nextInt(10)<4;
        entityData.set(MALE,bull);
        if(bull&&!isBaby()) getAttribute(Attributes.SCALE).setBaseValue(BULL_SCALE);
        // A herd does not all roll on the morning it is made.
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
        var child=BisonContent.BISON.create(level,EntitySpawnReason.BREEDING);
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
        output.putBoolean("Male",male());
        output.putLong("NextWallow",nextWallow);
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
        entityData.set(MALE,input.getBooleanOr("Male",false));
        nextWallow=input.getLongOr("NextWallow",0L);
        mind().load(input);
        alarm=0;ringing=false;bellowing=0;
        salt.stop(this);
    }

    @Override protected float getSoundVolume() {return .7F;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}
    /** An animal holding a ring is holding a POSITION. */
    @Override public boolean isPushable() {return !ringing;}

    private static final EntityDimensions CALF=EntityDimensions.scalable(WIDE*CALF_SCALE,TALL*CALF_SCALE).withEyeHeight(TALL*CALF_SCALE*.85F);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?CALF:super.getDefaultDimensions(pose);}
}
