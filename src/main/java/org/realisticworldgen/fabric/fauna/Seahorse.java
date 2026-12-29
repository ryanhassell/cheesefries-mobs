package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.SeahorseRules.Skin;
import org.realisticworldgen.fabric.fauna.SeahorseRules.Variant;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.SwimControl;

import java.util.EnumSet;
import java.util.UUID;

/** SMALL FAUNA 2.21 (SF2-27). The seahorse: a small upright fish of seagrass meadows and kelp that holds a blade with its curled tail
 *  and sways with it, swims slowly upright between holds with its dorsal fin fluttering, snicks with a click of the snout, and greets
 *  its pair every dawn with a dance and a brighter coat. A bucket takes one (and keeps its colour and sex).
 *
 *  <ul>
 *  <li><b>Hold.</b> A seagrass, tall seagrass or kelp block within {@link SeahorseRules#HOLD_RANGE} (one scan every
 *      {@link SeahorseRules#SCAN_EVERY} ticks while it is free): it swims there and holds for 600 to 1800 ticks, its tail round the
 *      blade's x/z. Seahorses never crowd one blade: a blade held or sought by another is not a candidate, and the pick has a
 *      jitter ({@link SeahorseRules#pickPlant}), so a meadow's seahorses spread over its blades.</li>
 *  <li><b>Swim.</b> Between holds: short upright swims at {@link SeahorseRules#SWIM_TOP} to a spot of water within a few blocks.</li>
 *  <li><b>Snick.</b> A click every 40 to 100 ticks: the client plays the snout ({@link #snick}); the voice is a HOOK
 *      (SF2-41a points it at {@code seahorse.click}).</li>
 *  <li><b>Greet.</b> Only at dawn (day time 0 to 1200), only with its pair within six, once a day: both circle each other for 200
 *      ticks in the BRIGHT skin. Pairs form between two unbonded seahorses of opposite sex, at spawn (a group of two is a pair) or when
 *      they meet.</li>
 *  <li><b>Bounded.</b> Stocked, not persistent, never saved unless a bucket or a name tag asked it to stay. Eats nothing in the mod;
 *      nothing eats it; drops nothing.</li>
 *  </ul>
 *  Render contract (2.21, 2.3): {@link #hold} (0..1, eased), {@link #fin} (flutter rate 0..1), {@link #snick} (0..1 through a click),
 *  {@link #skin}, {@link #male}, {@link #variant}, plus {@link #holdPhase} (the blade's sway phase) and the common {@link #individual},
 *  {@link #inWater}, {@link #swim}. */
public final class Seahorse extends WaterAnimal implements Mind.Holder,Bucketable,SmallFauna {
    public static final double MAX_HEALTH=3,MOVEMENT_SPEED=.1;
    /** The entity event the server broadcasts for one click of the snout. */
    public static final byte SNICK_EVENT=99;
    /** Ticks a click of the snout takes on the client. */
    public static final int SNICK_LEN=6;

    private static final EntityDataAccessor<Byte> SKIN=SkinStates.define(Seahorse.class);
    private static final EntityDataAccessor<Byte> VARIANT=SynchedEntityData.defineId(Seahorse.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Seahorse.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> HOLDING=SynchedEntityData.defineId(Seahorse.class,EntityDataSerializers.BOOLEAN);

    private boolean stocked,fromBucket;
    // The constructor starts yellow. Only admit after the cell and any mate resolve the actual host.
    private boolean freshCoat=true, nativeReady;
    boolean claimFreshCoat() {
        boolean eligible=freshCoat&&nativeReady&&!fromBucket;
        freshCoat=false;
        return eligible;
    }
    private Mind mind;
    /** The blade it holds or is on its way to (null when free), and ticks of the hold left. */
    private BlockPos plant;
    private int holdLeft,seekFor,swimLeft,scanIn,snickIn,wanderFor;
    private Vec3 wanderTo;
    private UUID pair;
    private long lastGreetDay=Long.MIN_VALUE;
    private int greetLeft;
    private GreetGoal greeting;
    private Vec3 greetingMotion;
    /** Client only: the hold eased 0..1, the fin's phase, the click's age in ticks (-1 when none). */
    public float holdAmt,holdAmtO,finPhase,finPhaseO,greetAmt,greetAmtO;
    private int snickAge=-1;
    private float snickTurn;
    public float snickTurn() {return holding()&&snickAge>=0&&hurtTime==0?snickTurn:0;}

    public Seahorse(EntityType<? extends Seahorse> type,Level level) {
        super(type,level);
        moveControl=new SwimControl<>(this,85,10,SwimControl.factor(SeahorseRules.SWIM_TOP,MOVEMENT_SPEED),.1F);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,0);
        scanIn=random.nextInt(SeahorseRules.SCAN_EVERY);
        snickIn=SeahorseRules.snickTicks(random);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.SEAHORSE,random);return mind;}
    @Override public boolean canBreatheUnderwater() {return true;}

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector).wary(1,.8,Minds.AWAY_IN_WATER);
        greeting=new GreetGoal();
        goalSelector.addGoal(2,greeting);
        goalSelector.addGoal(3,new HoldGoal());
        goalSelector.addGoal(5,new SwimGoal());
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        SkinStates.init(data,SKIN);
        data.define(VARIANT,(byte)0);
        data.define(MALE,false);
        data.define(HOLDING,false);
    }

    // ---------------------------------------------------------------- the swim

    /** The upright swim: the push its control asks for, the water takes a tenth back, nothing sinks it. */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        if(holding()) {setDeltaMovement(Vec3.ZERO);return;}
        // A .6-block turn needs finer steps than SwimControl's .35 arrival radius.
        // Keep ordinary water drag and collision resolution for every step.
        if(greetingMotion!=null&&!isNoAi()) {
            setDeltaMovement(greetingMotion);
            SwimControl.swim(this,Vec3.ZERO,0);
            return;
        }
        SwimControl.swim(this,input,0);
    }

    // ---------------------------------------------------------------- the render contract (2.21, 2.3)

    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    public float swim() {return Math.clamp((float)getDeltaMovement().horizontalDistance()/(float)SeahorseRules.SWIM_TOP,0F,1F);}
    /** 0..1: holding a blade (eased on the client over about half a second; the server's is the flag). */
    public float hold(float partial) {return level().isClientSide()?Mth.lerp(partial,holdAmtO,holdAmt):(holding()?1F:0F);}
    public boolean holding() {return entityData.get(HOLDING);}
    /** The blade's sway phase: a function of the block it holds, the same on both sides. */
    public float holdPhase() {return SeahorseRules.swayPhase(blockPosition());}
    /** The dorsal fin's flutter rate. */
    public float fin() {return SeahorseRules.finRate(holding(),getDeltaMovement().horizontalDistance());}
    /** 0..1 through a click of the snout (client), 0 when none. */
    public float snick() {return snickAge<0?0F:Mth.sin((float)snickAge/SNICK_LEN*Mth.PI);}
    public Skin skin() {return SkinStates.get(entityData,SKIN,Skin.values());}
    public boolean male() {return entityData.get(MALE);}
    public Variant variant() {return Variant.values()[SkinStates.decode(entityData.get(VARIANT),Variant.values().length)];}
    public void setMale(boolean male) {entityData.set(MALE,male);}
    public void setVariant(Variant variant) {entityData.set(VARIANT,(byte)variant.ordinal());}
    private void setSkin(Skin skin) {SkinStates.set(entityData,SKIN,skin,Skin.values());}
    /** Public so a test can drive the contract. */
    public void setHolding(boolean value) {if(entityData.get(HOLDING)!=value) entityData.set(HOLDING,value);}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        setXRot(0F);xRotO=0F;        // upright, always
        if(level().isClientSide()) {clientTick();return;}
        serverTick();
    }
    private void clientTick() {
        holdAmtO=holdAmt;
        holdAmt=Math.clamp(holdAmt+(holding()?.1F:-.1F),0F,1F);
        greetAmtO=greetAmt;
        greetAmt=Math.clamp(greetAmt+(skin()==Skin.BRIGHT?.1F:-.1F),0F,1F);
        finPhaseO=finPhase;
        finPhase+=.25F+.9F*fin();
        if(snickAge>=0&&++snickAge>SNICK_LEN) snickAge=-1;
    }
    /** The server half of {@link #aiStep}: the hold's pin, the click. Public so a test can drive it. */
    public void serverTick() {
        if(greetingMotion!=null&&(!isInWater()||!isAlive()||isNoAi()||isPassenger()))greeting.stop();
        if(holding()&&plant!=null) {
            // The tail is curled round the blade: it stays on the blade's x/z, at rest.
            double tx=plant.getX()+.5,tz=plant.getZ()+.5;
            setDeltaMovement(Vec3.ZERO);
            setPos(getX()+(tx-getX())*.3,getY(),getZ()+(tz-getZ())*.3);
        }
        if(--snickIn<=0) {
            snickIn=SeahorseRules.snickTicks(random);
            if(isInWater()) {
                level().broadcastEntityEvent(this,click());
                level().playSound(null,getX(),getY(),getZ(),snickVoice(),SoundSource.NEUTRAL,.25F,1.7F);
            }
        }
    }
    // A single check on an already scheduled click. Never steer away from
    // the blade, claim prey or compete with the dawn dance and escape goals.
    private byte click() {
        if(!holding()||plant==null||!isAlive()||isNoAi()||isPassenger()||isVehicle()
                ||getTarget()!=null||getLastHurtByMob()!=null||getAirSupply()<getMaxAirSupply()
                ||!SeahorseSnick.available(holdLeft,greetingMotion!=null||greeting.invited()||skin()==Skin.BRIGHT,
                        hurtTime,mind().fear(),mind().threat()!=null)
                ||WildlifeCourtship.seeking(this,level().getGameTime())
                ||!SeahorseSnick.anchored(level(),plant,position()))return SNICK_EVENT;
        var eye=getEyePosition();
        double nearest=Double.POSITIVE_INFINITY;
        byte result=SNICK_EVENT;
        for(var swarm:level().getEntitiesOfClass(SwarmEntity.class,getBoundingBox().inflate(1.7,.7,1.7),
                s->(s instanceof BrineShrimpSwarm||s instanceof ShrimpSwarm||s instanceof KrillSwarm)
                        &&s.isAlive()&&s.isInWater()&&!s.isPassenger()&&s.count()>0&&s.flee()==0)) {
            var centre=swarm.getBoundingBox().getCenter();
            double distance=centre.distanceToSqr(eye);
            if(distance>=nearest)continue;
            byte aim=SeahorseSnick.event(level(),eye,yBodyRot,centre,swarm.getBbWidth(),swarm.getBbHeight());
            if(aim!=0) {
                nearest=distance;
                result=aim;
            }
        }
        return result;
    }

    @Override public void handleEntityEvent(byte event) {
        if(SeahorseSnick.click(event)) {
            snickTurn=SeahorseSnick.turn(event);
            snickAge=0;
        }
        else super.handleEntityEvent(event);
    }

    // ---------------------------------------------------------------- the pair

    private Seahorse partnerCache;
    private int partnerQueryTick=Integer.MIN_VALUE/2;
    private int partnerQueries;
    /** The animal it is bonded to, or null (gone, unloaded or none). The last one found is kept; the box query runs at most once per 20 ticks
     *  and only when that one is no longer good (dead, removed, on another level, more than 32 away). */
    public Seahorse partner() {
        if(pair==null) return null;
        var c=partnerCache;
        if(c!=null&&!c.isRemoved()&&c.isAlive()&&c.level()==level()&&c.getUUID().equals(pair)&&distanceToSqr(c)<=32*32) return c;
        partnerCache=null;
        if(tickCount-partnerQueryTick>=0&&tickCount-partnerQueryTick<20) return null;
        partnerQueryTick=tickCount;
        partnerQueries++;
        // A box query, not an id lookup, so the pair is found the same on any level; the pair greets within six, so a box of 32 is ample.
        for(var s:level().getEntitiesOfClass(Seahorse.class,getBoundingBox().inflate(32),s->s!=this&&s.getUUID().equals(pair)&&s.isAlive())) {
            partnerCache=s;
            return s;
        }
        return null;
    }
    /** Test hook: how many box queries the partner lookup has run. */
    public int partnerQueries() {return partnerQueries;}
    public boolean paired() {return pair!=null;}
    public UUID pairId() {return pair;}
    /** Bonds two unbonded seahorses of opposite sex; false when the rule says no. */
    public boolean bond(Seahorse other) {
        if(other==this||!isAlive()||!other.isAlive()||other.level()!=level()||getUUID().equals(other.getUUID())
                ||!SeahorseRules.canBond(male(),pair!=null,other.male(),other.pair!=null)) return false;
        pair=other.getUUID();other.pair=getUUID();
        partnerCache=other;other.partnerCache=this;
        return true;
    }
    /** An unbonded seahorse of the opposite sex within {@code reach} blocks, or null. */
    private Seahorse stranger(double reach) {
        Seahorse best=null;double bd=Double.MAX_VALUE;
        for(var s:level().getEntitiesOfClass(Seahorse.class,getBoundingBox().inflate(reach),s->s!=this&&s.isAlive())) {
            if(!SeahorseRules.canBond(male(),pair!=null,s.male(),s.pair!=null)) continue;
            double d=distanceToSqr(s);
            if(d<bd) {bd=d;best=s;}
        }
        return best;
    }

    // ---------------------------------------------------------------- the goals

    /** The scan: free plants in reach, one pick. */
    BlockPos scanForPlant() {
        return SeahorseRules.pickFreePlant(position(),
                p->SeahorseRules.holdable(level().getBlockState(p))&&level().getFluidState(p).is(FluidTags.WATER),
                box->level().getEntitiesOfClass(Seahorse.class,box,s->s!=this&&s.isAlive()&&s.plant!=null),
                s->s.plant,Seahorse::getBoundingBox,random);
    }

    private final class HoldGoal extends Goal {
        HoldGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(greetLeft>0||!isInWater()) return false;
            if(swimLeft>0) {swimLeft--;return false;}
            if(--scanIn>0) return false;
            scanIn=SeahorseRules.SCAN_EVERY;
            var found=scanForPlant();
            if(found==null) return false;
            plant=found.immutable();
            return true;
        }
        @Override public boolean canContinueToUse() {
            if(plant==null||greetLeft>0||!isInWater()) return false;
            if(holding()) {
                if(holdLeft--<=0) return false;
                // The blade can be eaten, grown over or broken while it holds: look every scan.
                return tickCount%SeahorseRules.SCAN_EVERY!=0||SeahorseRules.holdable(level().getBlockState(plant));
            }
            return seekFor<SeahorseRules.SEEK_MAX&&SeahorseRules.holdable(level().getBlockState(plant));
        }
        @Override public void start() {seekFor=0;}
        @Override public void tick() {
            if(holding()) return;
            seekFor++;
            double tx=plant.getX()+.5,ty=plant.getY()+.1,tz=plant.getZ()+.5;
            getMoveControl().setWantedPosition(tx,ty,tz,1.0);
            if(Math.hypot(tx-getX(),tz-getZ())<.3&&Math.abs(ty-getY())<.5) {
                holdLeft=SeahorseRules.holdTicks(random);
                setHolding(true);
                setDeltaMovement(Vec3.ZERO);
            }
        }
        @Override public void stop() {
            setHolding(false);
            plant=null;holdLeft=0;
            swimLeft=SeahorseRules.swimTicks(random);
        }
    }

    private final class SwimGoal extends Goal {
        SwimGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(!isInWater()||holding()||greetLeft>0||random.nextInt(20)!=0) return false;
            wanderTo=pickWander(random);
            return wanderTo!=null;
        }
        @Override public boolean canContinueToUse() {
            return wanderTo!=null&&!holding()&&greetLeft<=0&&wanderFor<120&&distanceToSqr(wanderTo)>.12;
        }
        @Override public void start() {wanderFor=0;}
        @Override public void tick() {
            wanderFor++;
            getMoveControl().setWantedPosition(wanderTo.x,wanderTo.y,wanderTo.z,1.0);
        }
        @Override public void stop() {wanderTo=null;}
    }
    /** A spot of open water within five blocks, a few tries; each seahorse picks its own bearing, so none swims where another does. */
    public Vec3 pickWander(RandomSource random) {
        for(int i=0;i<6;i++) {
            double x=getX()+(random.nextDouble()*2-1)*5,y=getY()+(random.nextDouble()*2-1)*1.5,z=getZ()+(random.nextDouble()*2-1)*5;
            var cell=BlockPos.containing(x,y,z);
            if(level().getFluidState(cell).is(FluidTags.WATER)&&level().getFluidState(cell.above()).is(FluidTags.WATER))
                return new Vec3(x,y,z);
        }
        return null;
    }

    /** Both movement goals must take the invitation. Losing either one ends the visit. */
    private final class GreetGoal extends SeahorseDance.Dancer {
        private int nextCheck;
        @Override long clock() {return level().getGameTime();}

        @Override public Vec3 feet() {return position();}
        @Override public boolean calm(net.minecraft.world.level.LevelReader sea) {
            return level()==sea&&isAlive()&&!isRemoved()&&isInWater()&&!isNoAi()&&!isPassenger()&&!isVehicle()
                    &&(SeahorseRules.isDawn(level().getDefaultClockTime())||skin()==Skin.BRIGHT)
                    &&hurtTime==0&&getTarget()==null&&getDeltaMovement().lengthSqr()<.12*.12
                    &&mind().fear()<.3F&&getAirSupply()>=getMaxAirSupply()
                    &&getBbWidth()<=.33&&getBbHeight()<=.90&&!WildlifeCourtship.seeking(Seahorse.this,level().getGameTime());
        }
        @Override public boolean canUse() {
            if(invited())return true;
            if(!isInWater()||tickCount<nextCheck)return false;
            // Goal selection may see only odd ticks. Keep the existing 20-tick cadence.
            nextCheck=tickCount+20;
            long time=level().getDefaultClockTime();
            if(paired()&&(!SeahorseRules.isDawn(time)||lastGreetDay==SeahorseRules.dayIndex(time)))return false;
            var mate=partner();
            if(mate==null&&pair==null) {
                mate=stranger(SeahorseRules.GREET_RANGE);
                if(mate!=null&&!bond(mate))return false;
            }
            if(mate==null||mate.greeting==null||mate.greeting.invited()||!getUUID().equals(mate.pair)
                    ||!SeahorseRules.mayGreet(time,true,distanceTo(mate),lastGreetDay)
                    ||!SeahorseRules.mayGreet(time,true,distanceTo(mate),mate.lastGreetDay))return false;
            return SeahorseDance.invite(level(),this,mate.greeting,clock())!=null;
        }
        @Override public void start() {
            getNavigation().stop();
            getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
            setHolding(false);
            plant=null;
            holdLeft=0;
            greetingMotion=Vec3.ZERO;
            greetLeft=SeahorseRules.GREET_TICKS;
        }
        @Override public void swim(Vec3 motion,int left) {
            greetingMotion=motion;
            if(motion.horizontalDistanceSqr()>1e-7) {
                float yaw=(float)(Mth.atan2(motion.z,motion.x)*Mth.RAD_TO_DEG)-90;
                setYRot(Mth.approachDegrees(getYRot(),yaw,10));
                yBodyRot=yHeadRot=getYRot();
            }
            if(left>0) {
                if(left==SeahorseRules.GREET_TICKS) {
                    lastGreetDay=SeahorseRules.dayIndex(level().getDefaultClockTime());
                    setSkin(Skin.BRIGHT);
                }
                greetLeft=left;
            }
        }
        @Override public void release() {
            greetingMotion=null;
            greetLeft=0;
            nextCheck=tickCount+20;
            setSkin(Skin.NORMAL);
        }
    }

    @Override public void onRemoval(RemovalReason reason) {
        if(greeting!=null)greeting.stop();
        // A captured fish returns with a fresh UUID. Free its loaded mate even across dimensions on permanent removal,
        // never during serialization, chunk unload or dimension transfer.
        if(reason.shouldDestroy()&&getRemovalReason()==reason&&pair!=null&&level() instanceof ServerLevel server) {
            var current=server.getEntityInAnyDimension(getUUID());
            if((current==null||current==this)&&server.getEntityInAnyDimension(pair) instanceof Seahorse mate&&getUUID().equals(mate.pair)) {
                mate.pair=null;
                mate.partnerCache=null;
            }
            pair=null;
            partnerCache=null;
        }
        super.onRemoval(reason);
    }
    public int greetLeft() {return greetLeft;}
    /** The blade it holds or is on its way to, or null. */
    public BlockPos heldPlant() {return plant;}
    public int holdLeft() {return holdLeft;}
    public long lastGreetDay() {return lastGreetDay;}

    // ---------------------------------------------------------------- where it comes from

    /** Rolls its place's colour and its sex; a stocked pair-mate beside it is of the opposite sex and bonded. A bucket carries its own. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                   SpawnGroupData group) {
        if(reason!=EntitySpawnReason.BUCKET) {
            setVariant(SeahorseRules.variantAt(level.getLevel().getSeed(),Mth.floor(getX()),Mth.floor(getZ())));
            setMale(random.nextBoolean());
            var mate=stranger(4);
            if(mate!=null) {setMale(!mate.male());setVariant(mate.variant());bond(mate);}
        }
        nativeReady=reason!=EntitySpawnReason.BUCKET&&reason!=EntitySpawnReason.LOAD;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }

    /** The stock places it; a spawn egg, a command and a bucket may put it in any water. */
    public static boolean checkSpawnRules(EntityType<Seahorse> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.BUCKET) return true;
        return level.getFluidState(pos).is(FluidTags.WATER)&&level.getFluidState(pos.above()).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- stocked, saved, bucketed

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public boolean fromBucket() {return fromBucket;}
    @Override public void setFromBucket(boolean value) {fromBucket=value;}
    @Override public boolean requiresCustomPersistence() {return fromBucket||super.requiresCustomPersistence();}
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        return Bucketable.bucketMobPickup(player,hand,this).orElse(super.mobInteract(player,hand));
    }
    @Override public void saveToBucketTag(ItemStack stack) {
        Bucketable.saveDefaultDataToBucketTag(this,stack);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,stack,tag->{
            tag.putInt("Variant",variant().ordinal());
            tag.putBoolean("Male",male());
            tag.putLong("LastGreet",lastGreetDay);
        });
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        freshCoat=false; // Also closes old buckets without a saved decision, before the common hook.
        Bucketable.loadDefaultDataFromBucketTag(this,tag);
        setVariant(Variant.values()[Math.clamp(tag.getIntOr("Variant",0),0,Variant.values().length-1)]);
        setMale(tag.getBooleanOr("Male",false));
        lastGreetDay=tag.getLongOr("LastGreet",Long.MIN_VALUE);
    }
    @Override public ItemStack getBucketItemStack() {return new ItemStack(SeahorseContent.BUCKET_OF_SEAHORSE);}
    @Override public SoundEvent getPickupSound() {return SoundEvents.BUCKET_FILL_FISH;}

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("FromBucket",fromBucket);
        output.putInt("Variant",variant().ordinal());
        output.putBoolean("Male",male());
        output.putLong("LastGreet",lastGreetDay);
        if(pair!=null) output.putString("Pair",pair.toString());
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
        fromBucket=input.getBooleanOr("FromBucket",false);
        setVariant(Variant.values()[Math.clamp(input.getIntOr("Variant",0),0,Variant.values().length-1)]);
        setMale(input.getBooleanOr("Male",false));
        lastGreetDay=input.getLongOr("LastGreet",Long.MIN_VALUE);
        var p=input.getStringOr("Pair","");
        try {pair=p.isEmpty()?null:UUID.fromString(p);} catch(IllegalArgumentException e) {pair=null;}
    }

    // ---------------------------------------------------------------- the voices (2.0.7): silent but for the click

    /** HOOK: a vanilla bubble pop until SF2-41a points it at {@code seahorse.click}. */
    protected SoundEvent snickVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("seahorse","click");}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.SEAHORSE_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.SEAHORSE_DEATH;}
}
