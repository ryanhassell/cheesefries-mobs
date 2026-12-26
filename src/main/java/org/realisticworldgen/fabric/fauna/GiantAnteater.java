package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.WeightedListInt;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.SavannaLife;
import org.realisticworldgen.fabric.TermiteScarBlock;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.OpenMoundGoal;

import java.util.EnumSet;

public final class GiantAnteater extends Animal implements Mind.Holder,MobBehaviour.Alarmable,MobBehaviour.Busy {
    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(GiantAnteater.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> PHASE=SynchedEntityData.defineId(GiantAnteater.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> ALARMED=SynchedEntityData.defineId(GiantAnteater.class,EntityDataSerializers.BOOLEAN);

    /** 16 HP, .2 speed, step 1, a swipe of 3 (only ever after a blow). */
    public static final double HEALTH=16,SPEED=.2,SWIPE=3;
    /** The hours it is abroad, on the level's own day clock (0 sunrise, 6000 noon, 12000 sunset): the cool of the morning and the
     *  late afternoon. It rests from {@link #NOON_FROM} to {@link #NOON_TO} and from {@link #DUSK} round to the dawn. */
    public static final long NOON_FROM=5000,NOON_TO=8000,DUSK=12500;
    /** Sips (one scar each) in all before it is sated, and how long it is sated for. Three sips make a visit to a colony: the
     *  goal's {@link OpenMoundGoal.Style#SIP}. */
    public static final int SIPS_SATED=9,SATED_FOR=1800;
    /** A player nearer than this makes it rear; a blow within this reach gets the one swipe; and how long a rear is held at least. */
    public static final double REAR=3,SWIPE_REACH=3.2,REAR_LETGO=4;
    public static final int REAR_HOLD=40,SWIPE_TICKS=14,SWIPE_HITS=7,WALK_OFF=120;
    /** A natural group requests one pup 30% of the time. Stock uses the same odds with its own budget. */
    private static final int PUP_WEIGHT=3;
    public static final float PUP_CHANCE=PUP_WEIGHT/10F;
    public static final IntProvider NATURAL_GROUP=new WeightedListInt(WeightedList.<IntProvider>builder()
            .add(ConstantInt.of(1),10-PUP_WEIGHT).add(ConstantInt.of(2),PUP_WEIGHT).build());
    /** TM-V1: the animal id of its events ({@code mob.giant_anteater.<part>}); the six parts are listed in {@code GiantAnteaterVoiceTests}. */
    public static final String VOICE="giant_anteater";
    /** The pup is half the animal, as the design says. */
    private static final EntityDimensions PUP=EntityDimensions.scalable(.45F,.48F).withEyeHeight(.36F);

    private int sated,sips;
    private static final byte SHAKE_EVENT=99;
    private static final int SHAKE_TICKS=14;
    private long shakeStart=Long.MIN_VALUE;
    /** Who hit it last (server only); {@link Defence} holds the sequence. */
    private LivingEntity struck;
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.ANTEATER,random);return mind;}
    /** Client only, eased: the rear, the lie under the tail, and the sip. */
    public float rear,rearO,rest,restO,sip,sipO,swipe,swipeO,alarm,alarmO;

    public GiantAnteater(EntityType<? extends GiantAnteater> type,Level level) {
        super(type,level);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,-1);
    }
    public static AttributeSupplier.Builder createAttributes() {
        // From the ANIMAL's attributes: TemptGoal reads tempt_range every tick (the squirrel crash), and the swipe reads attack_damage.
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH,HEALTH).add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.STEP_HEIGHT,1.0).add(Attributes.ATTACK_DAMAGE,SWIPE).add(Attributes.FOLLOW_RANGE,24);
    }

    // ---------------------------------------------------------------- the hours, and the rules that are pure

    /** Abroad at this time of the day clock: the morning and the late afternoon; at noon and through the night it rests. */
    public static boolean abroad(long clock) {
        long t=Math.floorMod(clock,24000L);
        return t<NOON_FROM||t>=NOON_TO&&t<DUSK;
    }
    /** How long it is sated for after this many sips in all: nothing until {@link #SIPS_SATED}, then {@link #SATED_FOR}. */
    public static int satedFor(int sipsSoFar) {return sipsSoFar>=SIPS_SATED?SATED_FOR:0;}
    /** Whether a player at this distance makes it rear. A creative or spectating player is no threat. */
    public static boolean rears(double distance,boolean harmless) {return !harmless&&distance<REAR;}
    /** Whether a blow gets a swipe: only after one, only once, only at a body within reach, and never at a harmless one. */
    public static boolean swipes(boolean struck,boolean alreadySwiped,double distance,boolean harmless) {
        return struck&&!alreadySwiped&&!harmless&&distance<=SWIPE_REACH;
    }
    private static boolean harmless(Entity entity) {
        return entity instanceof Player player&&(player.isCreative()||player.isSpectator());
    }
    public boolean abroad() {return abroad(level().getDefaultClockTime());}
    int sips() {return sips;}
    int sated() {return sated;}
    boolean struck() {return defence.struck();}

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        // The pause first: nose up, still, reading the air. STAND hands a CLOSE threat to Defend below.
        var wiring=Minds.wire(this,mind(),goalSelector).wary(1,1.1,null);
        goalSelector.addGoal(2,new Defend());
        var forage=new OpenMoundGoal(this,this,.95,this::hungry,
                state->state.is(WorldgenContent.TERMITE_MOUND),
                state->state.is(WorldgenContent.TERMITE_COMB),
                state->state.is(WorldgenContent.TERMITE_SCAR),
                state->state.getValue(TermiteScarBlock.REPAIR),
                ()->WorldgenContent.TERMITE_SCAR.defaultBlockState(),OpenMoundGoal.Style.SIP,this::sipped,TermiteNests::tornBy);
        // A trail underfoot can earn a brief taste, never interrupt a mound already being worked.
        goalSelector.addGoal(3,new AntTrailProbe(this));
        goalSelector.addGoal(3,forage);
        // BreedGoal reads its level as a ServerLevel in its constructor: always true in the game, not on the tests' plain level.
        if(level() instanceof ServerLevel) goalSelector.addGoal(4,new BreedGoal(this,1.0));
        goalSelector.addGoal(5,new TemptGoal(this,1.1,this::isFood,false));
        goalSelector.addGoal(6,new FollowParentGoal(this,1.1));
        wiring.drink(6,.85);
        goalSelector.addGoal(7,new RestUnderTail());
        goalSelector.addGoal(8,forage.approachColony());
        goalSelector.addGoal(9,new WaterAvoidingRandomStrollGoal(this,.8,.6F) {
            @Override public boolean canUse() {return abroad()&&super.canUse();}
        });
        goalSelector.addGoal(10,new LookAtPlayerGoal(this,Player.class,7));
        goalSelector.addGoal(11,new RandomLookAroundGoal(this));
    }

    /** Hungry enough to sip: abroad, grown, not sated, not afraid, not just struck. */
    boolean hungry() {
        return sated<=0&&!isBaby()&&!isInLove()&&!defence.struck()&&!defence.rearing()&&mind().fear()<.4F&&abroad();
    }
    /** The sip landed (a scar, nothing taken from the mound): counted, and sated after {@link #SIPS_SATED} in all. TM-X1: and it takes up
     *  to one live worker within 3 blocks ({@link TermiteNests#takeOne}: a worker fewer in its nest), once per sip; no chase, no goal. */
    void sipped(BlockPos at,boolean drops) {
        mind().ate(at);
        // An empty sip and a live catch leave the same scar. Only a catch gets a shake.
        if(sated<=0&&meal.getAsBoolean()&&level() instanceof ServerLevel server) {
            shakeStart=level().getGameTime();
            server.broadcastEntityEvent(this,SHAKE_EVENT);
        }
        FaunaVoice.say(this,VOICE,"snuffle",.9F);
        heal(.5F);
        sips++;
        int sat=satedFor(sips);
        if(sat>0) {sated=sat;sips=0;}
    }

    /** TM-X1: the meal of a sip: up to one body (a worker or a soldier a tear sent out, never a young one) within 3 blocks, over the real level. Whether it took one.
     *  A seam for the tests, which have no ServerLevel. */
    private java.util.function.BooleanSupplier meal=()->level() instanceof ServerLevel server&&TermiteNests.takeOne(server,position());
    void meal(java.util.function.BooleanSupplier meal) {this.meal=meal;}

    /** THE THREAT, as pure steps (a test drives it with distances and no world). In the design's order: a player comes on under
     *  {@link #REAR} blocks and it rears (no damage), held while one is near and for at least {@link #REAR_HOLD} ticks; only AFTER a
     *  blow does it swipe, once, and walk off for {@link #WALK_OFF} ticks. It never hunts: nothing here sets a target. */
    static final class Defence {
        /** What the body does this tick. */
        enum Act {IDLE,REAR,SWIPE,SWIPE_HIT,WALK_OFF}
        private boolean struck,swiped,rearing;
        private int held,age,swipeAge,walkOff;
        boolean struck() {return struck;}
        boolean rearing() {return rearing;}
        int age() {return age;}
        /** A player has come within {@link #REAR}: begin to rear (not while a blow is being answered). */
        void rear() {if(!struck&&!rearing) {rearing=true;held=REAR_HOLD;age=0;}}
        /** A blow: the swipe is unlocked for it, and a rear gives way. */
        void blow() {struck=true;swiped=false;rearing=false;held=0;swipeAge=0;walkOff=0;}
        void reset() {struck=swiped=rearing=false;held=age=swipeAge=walkOff=0;}
        /** One tick. {@code player} is the distance to the nearest harmful player, {@code struckAt} the distance to whoever struck
         *  (NaN when they are gone), {@code harmless} whether they are no threat (creative, spectating). */
        Act step(double player,double struckAt,boolean harmless) {
            if(struck) {
                if(Double.isNaN(struckAt)) {reset();return Act.IDLE;}
                if(swipeAge>0) {
                    swipeAge--;
                    boolean hit=swipeAge==SWIPE_TICKS-SWIPE_HITS&&struckAt<=SWIPE_REACH+.8;
                    if(swipeAge==0) walkOff=WALK_OFF;
                    return hit?Act.SWIPE_HIT:Act.SWIPE;
                }
                if(!swiped) {
                    swiped=true;
                    if(swipes(true,false,struckAt,harmless)) {swipeAge=SWIPE_TICKS;return Act.SWIPE;}
                    walkOff=WALK_OFF;
                }
                if(walkOff>0&&--walkOff>0) return Act.WALK_OFF;
                reset();
                return Act.IDLE;
            }
            if(!rearing) return Act.IDLE;
            if(player<=REAR_LETGO) held=Math.max(held,10);
            held--;age++;
            if(held<=0) {rearing=false;return Act.IDLE;}
            return Act.REAR;
        }
    }
    private final Defence defence=new Defence();

    /** The goal shell over {@link Defence}. Every tick survives a body that is gone. */
    private final class Defend extends Goal {
        /** TM-V1: the rake is voiced once a swipe, not once a tick. */
        private boolean clawed;
        private int look;
        Defend() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            if(level().isClientSide()) return false;
            if(defence.struck()) return true;
            if(isBaby()||--look>0) return false;
            look=5;
            var near=level().getNearestPlayer(GiantAnteater.this,REAR);
            if(near==null||!rears(distanceTo(near),harmless(near))) return false;
            defence.rear();
            return true;
        }
        @Override public boolean canContinueToUse() {return defence.struck()||defence.rearing();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            getNavigation().stop();
            clawed=false;
            if(defence.rearing()) {setDoing(MobBehaviour.Doing.THREAT);setDoingPhase(0);FaunaVoice.say(GiantAnteater.this,VOICE,"huff",1.1F);}
        }
        @Override public void stop() {
            defence.reset();struck=null;clawed=false;
            setDoing(MobBehaviour.Doing.IDLE);setDoingPhase(0);
            getNavigation().stop();
        }
        @Override public void tick() {
            if(!(level() instanceof ServerLevel server)) return;
            var who=struck;
            double struckAt=who!=null&&who.isAlive()?distanceTo(who):Double.NaN;
            var near=level().getNearestPlayer(GiantAnteater.this,REAR_LETGO);
            double player=near!=null&&!harmless(near)?distanceTo(near):Double.POSITIVE_INFINITY;
            var act=defence.step(player,struckAt,who!=null&&harmless(who));
            switch(act) {
                case REAR -> {
                    // Still, facing the player: a posture and not a flinch.
                    getNavigation().stop();
                    setDoing(MobBehaviour.Doing.THREAT);
                    setDoingPhase(Math.min(1,defence.age()/10F));
                    if(near!=null) getLookControl().setLookAt(near,30,30);
                }
                case SWIPE,SWIPE_HIT -> {
                    getNavigation().stop();
                    setDoing(MobBehaviour.Doing.SWIPE);
                    if(who!=null) getLookControl().setLookAt(who,60,60);
                    if(!clawed) {clawed=true;FaunaVoice.say(GiantAnteater.this,VOICE,"claw",1F);}
                    if(act==Defence.Act.SWIPE_HIT&&who!=null) doHurtTarget(server,who);
                }
                case WALK_OFF -> {
                    // At a walk and not a bolt, away from the one that hit it, a different way each time.
                    setDoing(MobBehaviour.Doing.IDLE);
                    if(who!=null&&getNavigation().isDone()) {
                        Vec3 away=LandRandomPos.getPosAway(GiantAnteater.this,14,6,who.position());
                        if(away!=null) getNavigation().moveTo(away.x,away.y,away.z,1.15);
                    }
                }
                case IDLE -> struck=null;
            }
        }
    }

    /** RESTING UNDER ITS TAIL at the noon heat and through the night: it lies where it is. Wakes for danger or for a held termite. */
    private final class RestUnderTail extends Goal {
        RestUnderTail() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean may() {
            return !abroad()&&onGround()&&!isInWater()&&!defence.struck()&&mind().fear()<.4F&&getTarget()==null&&!isInLove();
        }
        @Override public boolean canUse() {return !level().isClientSide()&&may();}
        @Override public boolean canContinueToUse() {return may();}
        @Override public void start() {getNavigation().stop();setDoing(MobBehaviour.Doing.REST);setDoingPhase(0);}
        @Override public void tick() {getNavigation().stop();}
        @Override public void stop() {setDoing(MobBehaviour.Doing.IDLE);setDoingPhase(0);}
    }

    // ---------------------------------------------------------------- what the goals set and the model reads

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DOING,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,0F);
        data.define(ALARMED,false);
    }
    @Override public void setDoing(MobBehaviour.Doing doing) {
        if(entityData.get(DOING)!=(byte)doing.ordinal()) entityData.set(DOING,(byte)doing.ordinal());
    }
    @Override public MobBehaviour.Doing doing() {
        return MobBehaviour.Doing.values()[Math.clamp(entityData.get(DOING),0,MobBehaviour.Doing.values().length-1)];
    }
    @Override public void setDoingPhase(float phase) {
        if(Math.abs(entityData.get(PHASE)-phase)>.01F) entityData.set(PHASE,phase);
    }
    public float phase() {return entityData.get(PHASE);}
    @Override public void setAlarm(boolean alarmed) {if(entityData.get(ALARMED)!=alarmed) entityData.set(ALARMED,alarmed);}
    @Override public boolean alarmed() {return entityData.get(ALARMED);}

    @Override public void handleEntityEvent(byte event) {
        if(event==SHAKE_EVENT) shakeStart=level().getGameTime();
        else super.handleEntityEvent(event);
    }

    // Clients can keep tracking an entity while its chunk is not ticking.
    private boolean shakingAt(long now) {
        return now>=shakeStart&&now<shakeStart+SHAKE_TICKS;
    }

    float shakePhaseAt(long now,float partial) {
        return shakingAt(now)?(now-shakeStart+partial)/SHAKE_TICKS:0;
    }

    public float shakePhase(float partial) {
        return shakeStart==Long.MIN_VALUE?0:shakePhaseAt(level().getGameTime(),partial);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            rearO=rear;restO=rest;sipO=sip;swipeO=swipe;alarmO=alarm;
            var doing=doing();
            if(shakeStart!=Long.MIN_VALUE&&(!shakingAt(level().getGameTime())||alarmed()||hurtTime>0||isInWater()
                    ||isBaby()||doing!=MobBehaviour.Doing.IDLE&&doing!=MobBehaviour.Doing.RAID)) shakeStart=Long.MIN_VALUE;
            rear=approach(rear,doing==MobBehaviour.Doing.THREAT?1:0,.1F);
            rest=approach(rest,doing==MobBehaviour.Doing.REST?1:0,.05F);
            sip=approach(sip,doing==MobBehaviour.Doing.DIG||doing==MobBehaviour.Doing.RAID?1:0,.12F);
            swipe=approach(swipe,doing==MobBehaviour.Doing.SWIPE?1:0,.25F);
            alarm=approach(alarm,alarmed()?1:0,.09F);
            return;
        }
        tickSated();
    }
    /** One tick of the sated spell. */
    void tickSated() {if(sated>0) sated--;}
    private static float approach(float value,float target,float rate) {
        return value+Math.clamp(target-value,-rate,rate);
    }

    /** A blow is what unlocks the swipe: noted when it lands, whoever dealt it. */
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        boolean hurt=super.hurtServer(level,source,amount);
        if(hurt&&isAlive()&&source.getEntity() instanceof LivingEntity who&&who!=this&&!harmless(who)&&!defence.struck()) {
            struck=who;defence.blow();
        }
        return hurt;
    }

    // ---------------------------------------------------------------- the player, young, spawning

    /** TM-V1 voices: the grown animal is quiet (its huff and its rake are said from the behaviour); a pup squeaks; hurt and death are its own. */
    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() {return isBaby()?FaunaVoice.of(VOICE,"pup.squeak"):null;}
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source) {return FaunaVoice.of(VOICE,"hurt");}
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {return FaunaVoice.of(VOICE,"death");}

    @Override public boolean isFood(ItemStack stack) {return stack.is(WorldgenContent.TERMITES);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=SavannaLife.GIANT_ANTEATER.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,other,child);
        return child;
    }
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?PUP:super.getDefaultDimensions(pose);}

    /** R202. Spawned on grass inside a termite colony ({@link MobSpawns#ANTEATER_COLONY_PAD}), so a mound is within its finder's reach; it can still be met
     *  walking the savanna beside a colony, which is where a player will see it. */
    public static boolean checkSpawnRules(EntityType<GiantAnteater> type,LevelAccessor level,EntitySpawnReason reason,
            BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND) return true;
        return MobSpawns.inAnteaterCountry(level,pos);
    }
    /** Let NaturalSpawner place and count the pup. Only custom stock has a separate dependent budget. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
            EntitySpawnReason reason,SpawnGroupData data) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        var result=super.finalizeSpawn(level,difficulty,reason,data==null?new AgeableMob.AgeableMobGroupData(false):data);
        if(reason!=EntitySpawnReason.NATURAL||isBaby()) return result;
        if(!LandStock.stocked(this)) {
            if(result instanceof AgeableMobGroupData group&&group.getGroupSize()==2) setAge(-24000);
        } else if(random.nextFloat()<PUP_CHANCE) {
            var pup=SavannaLife.GIANT_ANTEATER.create(level.getLevel(),EntitySpawnReason.NATURAL);
            if(pup!=null) {
                pup.setAge(-24000);
                pup.snapTo(getX()+.9,getY(),getZ()+.5,getYRot(),0);
                LandStock.inherit(this,null,pup);
                LandStock.deferYoung(this,pup);
            }
        }
        return result;
    }

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Sated",sated);
        output.putInt("Sips",sips);
        mind().save(output);
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        sated=input.getIntOr("Sated",0);
        sips=input.getIntOr("Sips",0);
        mind().load(input);
        struck=null;defence.reset();
    }
    @Override public int getMaxHeadYRot() {return 50;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    /** A mount it is not. */
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.ALL;}
}
