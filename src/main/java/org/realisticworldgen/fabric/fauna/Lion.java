package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.*;

import java.util.List;
import java.util.UUID;

public final class Lion extends Animal implements Mind.Holder,MobBehaviour.Alarmable,MobBehaviour.Busy,MobBehaviour.Keeps,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    public enum Work {IDLE,WALK,TROT,RUN,CROUCH,STALK,POUNCE,FEED,REST,ROAR,GROWL_TELL,CUB_PLAY,SLEEP,SWIPE,LOOK_LEFT,DRINK}
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Lion.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Lion.class,EntityDataSerializers.BYTE);
    private static final EntityDimensions CUB=EntityDimensions.scalable(.36F,.44F).withEyeHeight(.38F);
    private static final EntityDimensions MANED=EntityDimensions.scalable(1.008F,1.232F).withEyeHeight(1.06F);
    private static final Mind.Profile PROFILE=new Mind.Profile(Senses.Perception.hunter(28,32))
            .style(Mind.Style.IGNORE).needs(1,1,1).hours(Mind.Hours.TWILIGHT);
    private Mind mind;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private long lastMeal=-1,lastRoar=-1;
    private long lastPurr=-1;
    private int alarm,roaring,warn,poseTicks;
    private int sipTick=-1;
    private float resting;
    private BlockPos bed;
    private Lion mother;
    private int lookForMother;
    private Work previous=Work.IDLE;
    LionHunt hunt;
    LionDefence defence;

    public Lion(EntityType<? extends Lion> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH,32).add(Attributes.MOVEMENT_SPEED,.31)
                .add(Attributes.ATTACK_DAMAGE,6).add(Attributes.FOLLOW_RANGE,32).add(Attributes.STEP_HEIGHT,1);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(PROFILE,random);return mind;}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        defence=new LionDefence(this);
        goalSelector.addGoal(1,defence);
        goalSelector.addGoal(2,new FollowMotherGoal(this,this::mother,7,3.5,1,1.35));
        hunt=new LionHunt(this);
        goalSelector.addGoal(3,hunt);
        Minds.wire(this,mind(),goalSelector).drink(4,.9);
        goalSelector.addGoal(5,new PlayFightGoal(this,this,1.15,()->isBaby()&&!alarmed()));
        goalSelector.addGoal(6,new RestGoal(this,this,this,.9,this::restTogether,
                ()->!day()||alarmed()||hunt.busy(),()->1200+random.nextInt(1800),60));
        goalSelector.addGoal(7,new WaterAvoidingRandomStrollGoal(this,.72,120));
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(MALE,false);data.define(WORK,(byte)0);
    }
    public boolean male() {return !isBaby()&&entityData.get(MALE);}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(key==MALE) refreshDimensions();
    }
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        return isBaby()?CUB:male()?MANED:super.getDefaultDimensions(pose);
    }
    @Override public void setDoing(MobBehaviour.Doing next) {
        doing=next;
        // Drink is the lion's only BROWSE producer. It signals each sip, but leaves the
        // previous activity set if the animal has to walk back to the bank.
        if(next==MobBehaviour.Doing.BROWSE)sipTick=tickCount;
    }
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {resting=phase;}
    @Override public void setAlarm(boolean active) {if(active)alarm=60;}
    @Override public boolean alarmed() {return alarm>0;}
    @Override public BlockPos kept() {return bed;}
    @Override public void keep(BlockPos pos) {bed=pos;}
    public Work work() {return Work.values()[entityData.get(WORK)];}
    public int poseTicks() {return poseTicks;}
    boolean day() {return daylight(level().getDefaultClockTime());}
    static boolean daylight(long clock) {return Math.floorMod(clock,24000)<12000;}
    static boolean dusk(long clock) {int hour=Math.floorMod(clock,24000);return hour>=12000&&hour<13200;}
    void warn() {warn=16;}
    boolean sleeping() {return doing==MobBehaviour.Doing.REST;}
    List<Lion> others(double range) {
        return level().getEntitiesOfClass(Lion.class,getBoundingBox().inflate(range),
                l->l!=this&&l.isAlive()&&!l.isNoAi()&&distanceToSqr(l)<=range*range);
    }
    private boolean restTogether() {
        if(!day()||alarmed()||hunt.busy()) return false;
        if(bed==null||!bed.closerThan(blockPosition(),12)) {
            var mates=others(12);
            bed=mates.stream().filter(Lion::sleeping).findFirst().map(Lion::blockPosition)
                    .orElseGet(()->mates.stream().filter(l->l.bed!=null).findFirst().map(l->l.bed).orElse(blockPosition()));
        }
        return true;
    }
    private LivingEntity mother() {
        if(!isBaby()) {mother=null;return null;}
        if(mother!=null&&mother.isAlive()&&distanceToSqr(mother)<32*32) return mother;
        if(--lookForMother>0) return null;
        lookForMother=20;
        mother=others(24).stream().filter(l->!l.isBaby()&&!l.male())
                .min(java.util.Comparator.comparingDouble(l->distanceToSqr(l))).orElse(null);
        return mother;
    }

    boolean hungry() {return !LionHunt.sated(level().getGameTime(),lastMeal)&&mind().wants(Mind.Need.HUNGER);}
    void fed(BlockPos where) {lastMeal=level().getGameTime();mind().ate(where);}
    public long lastMeal() {return lastMeal;}

    @Override public void aiStep() {
        super.aiStep();
        if(!level().isClientSide()) {
            if(alarm>0) alarm--;
            if(warn>0) warn--;
            if(roaring>0) roaring--;
            long clock=level().getDefaultClockTime(),date=Math.floorDiv(clock,24000L);
            if(male()&&dusk(clock)&&lastRoar!=date&&!alarmed()&&defence.pose()==null&&!hunt.busy()) {
                lastRoar=date;roaring=60;
            }
            Work next=action();
            if(next!=work()) {
                if(next==Work.ROAR)playSound(LionContent.ROAR,1.5F,.85F);
                if(next==Work.GROWL_TELL)playSound(LionContent.GROWL,.8F,.78F);
                if(next==Work.CUB_PLAY&&random.nextInt(3)==0)playSound(LionContent.MEW,.4F,1.25F);
                if(next==Work.POUNCE)playSound(LionContent.HUFF,.45F,.85F);
            }
            if(next==Work.SLEEP)purr(level().getGameTime());
            entityData.set(WORK,(byte)next.ordinal());
        }
        Work current=work();
        poseTicks=previous==current?poseTicks+1:0;
        previous=current;
    }

    // A pride can load on the same tick. Keep each lion on its own nine-second
    // phase across reloads, independent of the daylight clock and entity age.
    static boolean purrDue(long now,UUID id) {
        return Math.floorMod(now,180)==Math.floorMod(id.hashCode(),180);
    }
    static boolean purrPlaying(long now,long last) {
        // Longest take is 22404 samples at 32 kHz. At pitch .7 it ends just after tick 20.
        return last>=0&&now>=last&&now-last<21;
    }
    private void purr(long now) {
        if(!purrDue(now,getUUID())||!SavannaCalls.canCall(this))return;
        // Check the same radius as restTogether only when due. Skip a clash without queuing a retry.
        for(var mate:others(12))if(purrPlaying(now,mate.lastPurr))return;
        lastPurr=now;
        playSound(LionContent.PURR,.15F,.7F);
    }

    private boolean drinking() {
        if(doing!=MobBehaviour.Doing.BROWSE||sipTick!=tickCount||!onGround()||isInWater()||isInLava()
                ||isPassenger()||!isAlive()||isOnFire()||alarmed()||hurtTime>0)return false;
        // NeedGoals.Drink points the gaze at the exact water cell before each sip.
        var target=getLookControl().getWantedPosition();
        if(target==null)return false;
        var water=BlockPos.containing(target);
        return Math.abs(water.getY()+1-getY())<.5&&water.closerToCenterThan(position(),2.75)
                &&level().hasChunkAt(water)&&MobBehaviour.waterTop(level(),water);
    }
    private Work action() {
        if(defence.pose()!=null) return defence.pose();
        if(warn>0&&!isBaby()) return Work.GROWL_TELL;
        if(hunt.pose()!=null) return hunt.pose();
        if(roaring>0) return Work.ROAR;
        if(doing==MobBehaviour.Doing.PLAY) return Work.CUB_PLAY;
        if(sleeping()) return resting>.18F?Work.SLEEP:Work.REST;
        double speed=getDeltaMovement().horizontalDistance();
        if(speed>.21) return Work.RUN;
        if(speed>.11) return Work.TROT;
        if(speed>.02) return Work.WALK;
        if(drinking()) return Work.DRINK;
        return getYHeadRot()-yBodyRot>32?Work.LOOK_LEFT:Work.IDLE;
    }

    static final class Pride implements SpawnGroupData {
        SpawnGroupData vanilla;
        int count;
        final boolean cub;
        Pride(boolean cub) {this.cub=cub;}
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData data) {
        if(reason!=EntitySpawnReason.NATURAL&&reason!=EntitySpawnReason.CHUNK_GENERATION) {
            entityData.set(MALE,random.nextBoolean());
            return super.finalizeSpawn(level,difficulty,reason,data);
        }
        var group=data instanceof Pride p?p:new Pride(random.nextInt(3)==0);
        group.vanilla=super.finalizeSpawn(level,difficulty,reason,group.vanilla);
        int index=group.count++;
        boolean young=group.cub&&index==2;
        setAge(young?-24000:0);
        entityData.set(MALE,index==0||young&&random.nextBoolean());
        return group;
    }
    public static boolean checkSpawnRules(EntityType<Lion> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,net.minecraft.util.RandomSource random) {
        return reason==EntitySpawnReason.SPAWN_ITEM_USE||GiraffeContent.onGiraffeGround(level,pos);
    }
    @Override public boolean isFood(ItemStack stack) {return false;}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=LionContent.LION.create(level,EntitySpawnReason.BREEDING);
        if(child!=null) {child.entityData.set(MALE,random.nextBoolean());LandStock.inherit(this,other,child);}
        return child;
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) {
            setAlarm(true);
            if(source.getEntity() instanceof Player p&&!isBaby()) defence.hit(p);
        }
        return hurt;
    }
    @Override public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        mind().save(out);
        out.putBoolean("Male",entityData.get(MALE));out.putLong("LastMeal",lastMeal);out.putLong("LastRoar",lastRoar);
    }
    @Override public void readAdditionalSaveData(ValueInput in) {
        freshCoat=false;
        super.readAdditionalSaveData(in);
        mind().load(in);
        entityData.set(MALE,in.getBooleanOr("Male",false));
        lastMeal=in.getLongOr("LastMeal",-1L);lastRoar=in.getLongOr("LastRoar",-1L);
    }
    @Override public boolean canBeLeashed() {return false;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
}
