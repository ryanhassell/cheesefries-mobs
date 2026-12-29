package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.*;
import org.realisticworldgen.planet.Ecoregions;
import org.realisticworldgen.planet.PlanetModel;

/** A grazing mob with real pouch passengers. The only attack is a single warned kick in self defence. */
public final class Kangaroo extends Animal implements Mind.Holder,RideParentGoal.Carrier,RideParentGoal.Young,
        SparGoal.Sparrer,MobBehaviour.Busy,MobBehaviour.Keeps,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    private static final Mind.Profile PROFILE=new Mind.Profile(Senses.Perception.grazer(24,32))
            .wary(19,9).style(Mind.Style.FLEE).fears(Minds.LAND_HUNTERS).needs(3,1,1)
            .hours(Mind.Hours.ANY).herd(8).alarms(true).senseEvery(20);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Kangaroo.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> ACTION=SynchedEntityData.defineId(Kangaroo.class,EntityDataSerializers.INT);
    public enum Action { IDLE,GRAZE,REST,SLEEP,THUMP,BOX,BRACE,KICK,DIVE,BOUND,BANK,DRINK }
    private static final Action[] ACTIONS=Action.values();
    private Mind mind;
    private WaryGoal wary;
    private WrappedGoal drinkGoal;
    private int lastSip=-1;
    private float bank,bankO,dip,dipO;
    private UUID dam;
    private BlockPos bed;
    private PathfinderMob opponent;
    private MobBehaviour.Doing work=MobBehaviour.Doing.IDLE;
    private static final int ALARM_TICKS=150;
    private int alertUntil,thumpUntil,answerUntil,hitUntil,hitCooldown;
    private static final byte POUCH_NOTE=102;
    private static final int CHECK_LEFT=34,REPLY_DELAY=9;
    private int pouchAt=-1,replyId=-1;
    private boolean boxing,fleeing;
    private Player offender;
    public float graze,grazeO,rest,restO,hop,hopO,box,boxO,brace,braceO,kick,kickO,dive,diveO,thump,thumpO;

    public Kangaroo(EntityType<? extends Kangaroo> type,Level level) {
        super(type,level);
        moveControl=new HopControl(this);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH,22)
                .add(Attributes.MOVEMENT_SPEED,.24).add(Attributes.STEP_HEIGHT,1)
                .add(Attributes.ATTACK_DAMAGE,4).add(Attributes.ATTACK_KNOCKBACK,1.3);
    }
    public static boolean habitat(PlanetModel world,int x,int z) {
        return DesertTortoiseContent.scrubColumn(world,x,z)
                &&Ecoregions.band(MobSpawns.thermal(world,x,z))==3&&!MobSpawns.moundSavannaColumn(world,x,z);
    }
    static boolean ground(LevelAccessor level,BlockPos pos) {
        var p=MobSpawns.planet(level);
        return p!=null&&DesertTortoiseContent.inScrub(level,pos)&&habitat(p,pos.getX(),pos.getZ());
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(MALE,false);
        data.define(ACTION,0);
    }
    public boolean male() {return entityData.get(MALE);}
    public void setMale(boolean value) {
        entityData.set(MALE,value);
        getAttribute(Attributes.SCALE).setBaseValue(value?1:.7);
        refreshDimensions();
    }
    @Override public float getAgeScale() {return isBaby()?.3F:1;}
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return getType().getDimensions().scale(getAgeScale());}
    public Action action() {return ACTIONS[entityData.get(ACTION)];}
    @Override public Mind mind() {if(mind==null)mind=new Mind(PROFILE,random);return mind;}
    @Override public boolean isFood(ItemStack food) {return food.is(Items.WHEAT);}
    @Override public boolean canMate(Animal other) {return other instanceof Kangaroo k&&k.male()!=male()&&super.canMate(other);}
    @Override public Kangaroo getBreedOffspring(ServerLevel level,AgeableMob other) {
        var young=KangarooContent.TYPE.create(level,EntitySpawnReason.BREEDING);
        if(young!=null) {
            young.setParent(male()?other.getUUID():getUUID());
            young.setMale(random.nextBoolean());
        }
        return young;
    }
    private static final class MobGroup extends AgeableMob.AgeableMobGroupData {
        UUID mother;
        MobGroup() {super(false);}
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
            EntitySpawnReason reason,SpawnGroupData data) {
        var mob=data instanceof MobGroup group?group:new MobGroup();
        int index=mob.getGroupSize();
        super.finalizeSpawn(level,difficulty,reason,mob);
        setMale(index==0||index>2&&random.nextInt(3)==0);
        if(index==2&&mob.mother!=null) {
            setBaby(true);
            setParent(mob.mother);
        } else if(!male())mob.mother=getUUID();
        return mob;
    }
    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector).drink(7,.82);
        for(var entry:goalSelector.getAvailableGoals())
            if(entry.getGoal() instanceof NeedGoals.Drink)drinkGoal=entry;
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new Defence());
        goalSelector.addGoal(2,new RideParentGoal(this,1.35,14));
        wary=new WaryGoal(this,mind(),1.45,(mob,threat)->{
            Vec3 to=LandRandomPos.getPosAway(mob,14,4,threat);
            return to==null?null:LooseSpots.point(BlockPos.containing(to),to.y,random,.33);
        });
        goalSelector.addGoal(3,wary);
        goalSelector.addGoal(4,new BreedGoal(this,.84));
        goalSelector.addGoal(4,new FollowMotherGoal(this,this::mother,4,2,.95,1.25));
        goalSelector.addGoal(5,new SparGoal(this,14,.87,1700,()->random.nextInt(12)==0,f->boxing=f>0,null));
        goalSelector.addGoal(6,new RestGoal(this,this,this,.76,this::restTime,
                ()->mind().fear()>.28F||isVehicle()||alert(),()->360+random.nextInt(380),1100));
        goalSelector.addGoal(8,new GrazeGoal(this,this,.48,()->!alert(),
                GrazeGoal::forage,worth->mind().ate(blockPosition(),.13F*Math.max(1,worth)))
                .startWhen(()->random.nextInt(14)==0));
        goalSelector.addGoal(9,new WaterAvoidingRandomStrollGoal(this,.82,105));
        goalSelector.addGoal(10,new RandomLookAroundGoal(this));
    }
    private boolean restTime() {
        long time=Math.floorMod(level().getDefaultClockTime(),24000L);
        return (time>=4900&&time<=8300||level().isDarkOutside())&&!alert()&&!isVehicle()&&!isPassenger()
                &&random.nextInt(30)==0;
    }
    @Override public void setDoing(MobBehaviour.Doing doing) {
        work=doing;
        if(doing==MobBehaviour.Doing.BROWSE)lastSip=tickCount;
    }
    @Override public MobBehaviour.Doing doing() {return work;}
    @Override public void setDoingPhase(float phase) {}
    @Override public BlockPos kept() {return bed;}
    @Override public void keep(BlockPos pos) {bed=pos;if(pos!=null)mind().shelterAt(pos);}
    @Override public boolean willSpar() {return male()&&!isBaby()&&!alert()&&mind().fear()<.27F&&offender==null&&!isInLove();}
    @Override public void challenge(PathfinderMob other) {opponent=other;}
    @Override public PathfinderMob challenger() {return opponent;}
    @Override public UUID parent() {return dam;}
    @Override public void setParent(UUID id) {dam=id;}
    private Kangaroo knownMother() {
        if(dam!=null&&level() instanceof ServerLevel server&&server.getEntity(dam) instanceof Kangaroo k
                &&k.isAlive()&&!k.isBaby()&&k.canCarryYoung())return k;
        return null;
    }
    private LivingEntity mother() {
        if(!isBaby()||!(level() instanceof ServerLevel level))return null;
        var known=knownMother();
        if(known!=null)return known;
        if((getId()+tickCount)%20>2)return null;
        var best=level.getEntitiesOfClass(Kangaroo.class,getBoundingBox().inflate(15,5,15),
                k->!k.isBaby()&&!k.male()&&k.isAlive()).stream()
                .min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if(best!=null)dam=best.getUUID();
        return best;
    }
    @Override public boolean canCarryYoung() {return !male();}
    /** A joey rides in the pouch while its mother steers the escape. */
    @Override public boolean canControlVehicle() {
        return !(getVehicle() instanceof Kangaroo)&&super.canControlVehicle();
    }
    @Override public boolean willCarry(LivingEntity child) {
        return canCarryYoung()&&!isBaby()&&isAlive()&&child instanceof Kangaroo joey
                &&joey.level()==level()&&joey.isAlive()&&joey.isBaby()
                &&!boxing&&work!=MobBehaviour.Doing.REST&&(alert()||joey.alert())&&!isInWater()
                &&(getPassengers().isEmpty()||hasPassenger(joey))
                &&(joey.dam==null||joey.dam.equals(getUUID())||joey.knownMother()==null);
    }
    @Override protected boolean canAddPassenger(Entity other) {return other instanceof Kangaroo k&&willCarry(k);}
    @Override protected Vec3 getPassengerAttachmentPoint(Entity passenger,EntityDimensions dimensions,float scale) {
        return new Vec3(0,.7*scale,.29*scale).yRot(-yBodyRot*Mth.DEG_TO_RAD);
    }
    @Override protected void positionRider(Entity passenger,Entity.MoveFunction move) {
        super.positionRider(passenger,move);
        passenger.setYRot(yBodyRot);
        if(passenger instanceof Kangaroo young)young.yHeadRot=young.yBodyRot=yBodyRot;
    }
    private boolean alert() {return tickCount<alertUntil;}
    private void alarm(Entity from) {
        if(alert()||level().isClientSide())return;
        thumpUntil=tickCount+10;
        playSound(BigFaunaCall.RED_KANGAROO_THUMP.event(),.26F,1);
        for(var k:level().getEntitiesOfClass(Kangaroo.class,getBoundingBox().inflate(18,5,18),Kangaroo::isAlive)) {
            k.alertUntil=k.tickCount+ALARM_TICKS;
            k.mind().told(from,from.position());
            if(!k.male()&&!k.isBaby()&&k.work==MobBehaviour.Doing.REST)k.getNavigation().stop();
        }
    }
    private boolean canKick(Player p) {
        return male()&&!isBaby()&&level().getDifficulty()!=Difficulty.PEACEFUL&&p!=null&&p.isAlive()
                &&p.level()==level()&&!p.isCreative()&&!p.isSpectator()&&tickCount<answerUntil;
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        if(!super.hurtServer(level,source,amount))return false;
        if(source.getEntity() instanceof LivingEntity cause) {
            alarm(cause);
            if(cause instanceof Player player&&tickCount>=hitCooldown&&offender==null) {
                answerUntil=tickCount+200;
                if(canKick(player)&&distanceToSqr(player)<=12.25)offender=player;
            }
        }
        return true;
    }
    private final class Defence extends Goal {
        int strike;
        Defence() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {return canKick(offender);}
        @Override public void start() {navigation.stop();strike=tickCount+20;}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {return canKick(offender)&&tickCount<=strike;}
        @Override public void tick() {
            // A goal can tick once more before the next continuation check.
            if(!canKick(offender))return;
            getLookControl().setLookAt(offender,50,35);
            if(tickCount>=strike) {
                hitUntil=tickCount+7;
                if(canKick(offender)&&distanceToSqr(offender)<5.3&&hasLineOfSight(offender)
                        &&level() instanceof ServerLevel level)doHurtTarget(level,offender);
                hitCooldown=tickCount+200;
                offender=null;
            }
        }
        @Override public void stop() {offender=null;}
    }
    private final class HopControl extends MoveControl {
        private int next;
        HopControl(Kangaroo animal) {super(animal);}
        @Override public void tick() {
            boolean moving=operation==Operation.MOVE_TO;
            double dx=wantedX-getX(),dz=wantedZ-getZ();
            super.tick();
            if(!moving||!onGround()||tickCount<next||isInWater()||isPassenger()||offender!=null
                    ||work==MobBehaviour.Doing.GRAZE||work==MobBehaviour.Doing.REST||boxing)return;
            double dist=Math.hypot(dx,dz);
            if(dist<.38)return;
            boolean run=speedModifier>1.13;
            double speed=Math.min(dist*.4,run?.47:.245);
            setDeltaMovement(dx/dist*speed,run?.42:.32,dz/dist*speed);
            next=tickCount+(run?9:12);
        }
    }
    @Override protected float getSoundVolume() {return .16F;}
    @Override public int getAmbientSoundInterval() {return 480;}
    @Override protected SoundEvent getAmbientSound() {
        if(work==MobBehaviour.Doing.REST||pouchAt>=0&&tickCount-pouchAt<24
                ||getVehicle() instanceof Kangaroo mother&&mother.replyId>=0)return null;
        return (isBaby()?BigFaunaCall.RED_KANGAROO_JOEY_SQUEAK:male()?BigFaunaCall.RED_KANGAROO_COUGH:
                BigFaunaCall.RED_KANGAROO_CLUCK).event();
    }
    /** Drink reports BROWSE on each sip. It can retain that work while resuming its approach. */
    private Action atBank() {
        if(work!=MobBehaviour.Doing.BROWSE||lastSip!=tickCount||drinkGoal==null||!drinkGoal.isRunning()
                ||!isAlive()||isNoAi()||isBaby()||isPassenger()||isVehicle()||isLeashed()||isInLove()
                ||alert()||hurtTime>0||mind().fear()>.27F||!onGround()||isInWater()||isInLava()||isOnFire()
                ||!navigation.isDone()||getDeltaMovement().horizontalDistanceSqr()>.05*.05
                ||!getLookControl().isLookingAtTarget())return Action.IDLE;
        var aim=getLookControl().getWantedPosition();
        var target=BlockPos.containing(aim);
        var offset=aim.subtract(position());
        if(Math.abs(getY()-target.getY()-1)>.01||offset.horizontalDistanceSqr()>2.7*2.7
                ||offset.horizontalDistanceSqr()<.04||!level().isLoaded(target)
                ||!level().getBlockState(target).is(Blocks.WATER))return Action.IDLE;
        for(var p:BlockPos.betweenClosed(blockPosition(),target.above())) {
            if(!level().isLoaded(p)||!level().getFluidState(p).isEmpty()
                    ||!level().getBlockState(p).getCollisionShape(level(),p).isEmpty())return Action.IDLE;
        }
        float yaw=(float)(Mth.atan2(-offset.x,offset.z)*Mth.RAD_TO_DEG);
        float turn=Mth.approachDegrees(getYRot(),yaw,10);
        setYRot(turn);
        setYBodyRot(turn);
        if(Math.abs(Mth.wrapDegrees(yaw-turn))>1)return Action.IDLE;

        // A stop can be two blocks back. Only reach below the bank over a clear patch of source water.
        double scale=getScale();
        if(Math.abs(scale-(male()?1:.7))>.01)return Action.BANK;
        double dx=-Mth.sin(turn*Mth.DEG_TO_RAD),dz=Mth.cos(turn*Mth.DEG_TO_RAD);
        double x=getX()+dx*scale,z=getZ()+dz*scale;
        // Project the widest submerged corners of the baked rig, including the cheeks on smaller adults.
        double rx=(Math.abs(dx)*.25+Math.abs(dz)*.21)*scale;
        double rz=(Math.abs(dz)*.25+Math.abs(dx)*.21)*scale;
        boolean wet=true;
        for(var p:BlockPos.betweenClosed(BlockPos.containing(x-rx,target.getY(),z-rz),
                BlockPos.containing(x+rx,target.getY(),z+rz))) {
            if(!level().isLoaded(p))return Action.IDLE;
            var above=p.above();
            if(!level().getBlockState(above).getCollisionShape(level(),above).isEmpty()
                    ||!level().getFluidState(above).isEmpty())return Action.IDLE;
            var water=level().getBlockState(p);
            if(!water.getFluidState().isEmpty()&&!water.is(Blocks.WATER))return Action.IDLE;
            if(!water.is(Blocks.WATER)||!water.getFluidState().isSource())wet=false;
        }
        return wet?Action.DRINK:Action.BANK;
    }
    public float bank(float partial) {return Mth.lerp(partial,bankO,bank);}
    public float dip(float partial) {return Mth.lerp(partial,dipO,dip);}
    void tickBank(Action pose) {
        bankO=bank;
        dipO=dip;
        boolean lower=pose==Action.BANK||pose==Action.DRINK;
        bank=Mth.approach(bank,lower?1:0,lower?.09F:.16F);
        // If a source dries up under the muzzle the shallow stance must clear the rim again.
        dip=pose==Action.BANK?0:Mth.approach(dip,pose==Action.DRINK&&bank==1?1:0,pose==Action.DRINK?.16F:.34F);
    }
    private boolean quietForPouch() {
        return isAlive()&&!isNoAi()&&!isLeashed()&&!isOnFire()&&!isInWater()&&!isInLava()
                &&hurtTime==0&&!fleeing&&getTarget()==null&&mind().threatDistance(this)>PROFILE.wary();
    }
    private boolean settledPair(Action pose,Kangaroo joey) {
        return pose==Action.IDLE&&work==MobBehaviour.Doing.IDLE&&!isPassenger()&&onGround()
                &&getDeltaMovement().horizontalDistanceSqr()<=.05*.05&&navigation.isDone()
                &&!male()&&!isBaby()&&quietForPouch()&&joey.getVehicle()==this&&joey.level()==level()
                &&joey.isBaby()&&getUUID().equals(joey.dam)&&distanceToSqr(joey)<1.6*1.6&&joey.quietForPouch();
    }

    static boolean sameRide(int age,int elapsed,int expectedId,int passengerId) {
        return age>=0&&age<=REPLY_DELAY&&age==elapsed&&expectedId>=0&&passengerId==expectedId;
    }

    // One opportunity near the end of the existing alarm. A renewed alarm, a different
    // rider or even a brief interruption between the two notes cancels the answer.
    private void checkPouch(Action pose) {
        int age=CHECK_LEFT-(alertUntil-tickCount);
        boolean start=age==0&&pouchAt!=tickCount;
        if(!start&&replyId<0)return;
        if(!(getFirstPassenger() instanceof Kangaroo joey)||!settledPair(pose,joey)
                ||!start&&!sameRide(age,tickCount-pouchAt,replyId,joey.getId())) {
            replyId=-1;
            return;
        }
        if(start) {
            replyId=joey.getId();
            pouchNote(BigFaunaCall.RED_KANGAROO_CLUCK);
        } else if(age==REPLY_DELAY) {
            replyId=-1;
            joey.pouchNote(BigFaunaCall.RED_KANGAROO_JOEY_SQUEAK);
        }
    }
    private void pouchNote(BigFaunaCall note) {
        pouchAt=tickCount;
        if(!isSilent())playSound(note.event(),.22F,1);
        level().broadcastEntityEvent(this,POUCH_NOTE);
    }
    @Override public void handleEntityEvent(byte event) {
        if(event==POUCH_NOTE)pouchAt=tickCount;
        else super.handleEntityEvent(event);
    }
    public float pouchNod(float partial) {
        return pouchAt<0?0:pouchPulse(tickCount-pouchAt+partial);
    }
    static float pouchPulse(float t) {
        return Math.clamp(Math.min(t/4,(14-t)/6),0,1);
    }
    void syncAction() {
        Action pose=offender!=null?Action.BRACE:tickCount<hitUntil?Action.KICK:
                isBaby()&&alert()&&!isPassenger()?Action.DIVE:
                tickCount<thumpUntil?Action.THUMP:boxing?Action.BOX:
                work==MobBehaviour.Doing.REST?(level().isDarkOutside()?Action.SLEEP:Action.REST):
                work==MobBehaviour.Doing.GRAZE?Action.GRAZE:fleeing?Action.BOUND:atBank();
        if(isVehicle()||replyId>=0)checkPouch(pose);
        entityData.set(ACTION,pose.ordinal());
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level() instanceof ServerLevel) {
            if(offender!=null&&!canKick(offender))offender=null;
            boolean run=wary.stage()==WaryGoal.Stage.FLEE;
            if(run&&!fleeing&&mind().threat()!=null)alarm(mind().threat());
            fleeing=run;
            if(isPassenger()&&getVehicle() instanceof Kangaroo mother&&!mother.willCarry(this))stopRiding();
            syncAction();
        } else {
            var a=action();
            if(pouchAt>=0&&(tickCount-pouchAt>=14||a!=Action.IDLE
                    ||!((isBaby()?getVehicle():getFirstPassenger()) instanceof Kangaroo)))pouchAt=-1;
            tickBank(a);
            grazeO=graze;restO=rest;hopO=hop;boxO=box;braceO=brace;kickO=kick;diveO=dive;thumpO=thump;
            graze=Mth.approach(graze,a==Action.GRAZE?1:0,.092F);
            rest=Mth.approach(rest,a==Action.REST||a==Action.SLEEP?1:0,.058F);
            hop=Mth.approach(hop,!onGround()&&!isInWater()&&!isPassenger()?1:0,.33F);
            box=Mth.approach(box,a==Action.BOX?1:0,.2F);
            brace=Mth.approach(brace,a==Action.BRACE||a==Action.KICK?1:0,.07F);
            kick=Mth.approach(kick,a==Action.KICK?1:0,.48F);
            dive=Mth.approach(dive,a==Action.DIVE?1:0,.22F);
            thump=Mth.approach(thump,a==Action.THUMP?1:0,.3F);
        }
    }
    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putBoolean("Male",male());
        if(dam!=null)out.putString("Dam",dam.toString());
        // Either animal's alarm can keep the joey aboard. A reload starts a new tick counter.
        if(alert()&&(getVehicle() instanceof Kangaroo||getFirstPassenger() instanceof Kangaroo))
            out.putInt("PouchAlertTicks",alertUntil-tickCount);
        mind().save(out);
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        freshCoat=false;
        super.readAdditionalSaveData(in);
        setMale(in.getBooleanOr("Male",false));
        try {dam=in.getString("Dam").map(UUID::fromString).orElse(null);}
        catch(IllegalArgumentException malformed) {dam=null;}
        alertUntil=tickCount+Math.clamp(in.getIntOr("PouchAlertTicks",0),0,ALARM_TICKS);
        pouchAt=replyId=-1;
        mind().load(in);
    }
}
