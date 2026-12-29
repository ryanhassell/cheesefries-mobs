package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.RideParentGoal;

/** A troop consists of a silverback, females and an infant that rides on its mother. */
public final class Gorilla extends Animal implements SmallFauna,RideParentGoal.Carrier,RideParentGoal.Young,
        ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    public enum Action {WALK,FEED,REST,BEAT,CHARGE,STRIKE}
    private static final Action[] ACTIONS=Action.values();
    private static final EntityDataAccessor<Boolean> SILVER=SynchedEntityData.defineId(Gorilla.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> ACTION=SynchedEntityData.defineId(Gorilla.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> SHOOT_START=SynchedEntityData.defineId(Gorilla.class,EntityDataSerializers.LONG);
    private boolean stocked;
    private UUID parent,leader,offender,guest;
    private int graceUntil;
    private int offendedUntil,quietUntil;
    public float rise,riseO,fold,foldO,feeding,feedingO,hit,hitO;
    public float reach,reachO,cup,cupO;
    public int drumming;

    public Gorilla(EntityType<? extends Gorilla> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH,36).add(Attributes.MOVEMENT_SPEED,.24)
                .add(Attributes.ATTACK_DAMAGE,4).add(Attributes.ATTACK_KNOCKBACK,1.35)
                .add(Attributes.KNOCKBACK_RESISTANCE,.45);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SILVER,false);
        data.define(ACTION,(byte)0);
        data.define(SHOOT_START,-1L);
    }
    public boolean silverback() {return entityData.get(SILVER)&&!isBaby();}
    public void setSilverback(boolean value) {
        entityData.set(SILVER,value);
        getAttribute(Attributes.SCALE).setBaseValue(value?1.15:1);
    }
    public Action action() {return ACTIONS[entityData.get(ACTION)];}
    void act(Action state) {entityData.set(ACTION,(byte)state.ordinal());}
    void follow(Gorilla male) {leader=male.getUUID();}
    boolean sameTroop(Gorilla other) {
        return other==this||other.getUUID().equals(leader)||getUUID().equals(other.leader)
                ||leader!=null&&leader.equals(other.leader);
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {
        if(!super.shouldBeSaved())return false;
        // Only the carrier is saved as a root. Riding alone would mark every stocked infant persistent.
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))
                ||getFirstPassenger() instanceof Gorilla pup&&SmallFauna.saves(pup.stocked(),pup.isPersistenceRequired());
    }

    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(
            net.minecraft.world.level.ServerLevelAccessor level,net.minecraft.world.DifficultyInstance difficulty,
            EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        var result=super.finalizeSpawn(level,difficulty,reason,group);
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE&&!isBaby()&&random.nextInt(4)==0)setSilverback(true);
        return result;
    }
    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        if(action()==Action.REST||action()==Action.BEAT)return null;
        if(isBaby())return BigFaunaCall.GORILLA_INFANT_WHIMPER.event();
        return (silverback()&&random.nextInt(4)==0?BigFaunaCall.GORILLA_HOOT:BigFaunaCall.GORILLA_GRUNT).event();
    }
    @Override public int getAmbientSoundInterval() {return isBaby()?490:380;}
    @Override protected float getSoundVolume() {return .38F;}
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source) {
        return (isBaby()?BigFaunaCall.GORILLA_INFANT_WHIMPER:BigFaunaCall.GORILLA_BARK).event();
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new MeetVisitor());
        goalSelector.addGoal(2,new RideParentGoal(this,1.2,12));
        goalSelector.addGoal(2,new BluffChargeGoal(this));
        goalSelector.addGoal(3,new BreedGoal(this,1));
        goalSelector.addGoal(4,new FollowParentGoal(this,1.14));
        goalSelector.addGoal(5,new FollowTroop());
        goalSelector.addGoal(6,new Forage());
        goalSelector.addGoal(7,new WaterAvoidingRandomStrollGoal(this,.79,110));
        goalSelector.addGoal(8,new LookAtPlayerGoal(this,Player.class,7));
        goalSelector.addGoal(9,new RandomLookAroundGoal(this));
    }
    @Override public boolean isFood(ItemStack food) {return food.is(Items.BAMBOO);}
    @Override public boolean canMate(Animal other) {
        return other instanceof Gorilla ape&&silverback()!=ape.silverback()&&super.canMate(other);
    }
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var baby=GorillaContent.TYPE.create(level,EntitySpawnReason.BREEDING);
        if(baby!=null) {
            baby.setParent(silverback()?other.getUUID():getUUID());
            baby.leader=silverback()?getUUID():other.getUUID();
        }
        return baby;
    }
    @Override public boolean canCarryYoung() {return !silverback();}
    @Override public boolean willCarry(LivingEntity young) {
        return young instanceof Gorilla pup&&pup.isBaby()&&!isBaby()&&isAlive()&&canCarryYoung()
                &&!isInWater()&&!isPassenger()&&(getPassengers().isEmpty()||hasPassenger(pup));
    }
    @Override public UUID parent() {return parent;}
    @Override public void setParent(UUID id) {parent=id;}
    @Override protected boolean canAddPassenger(Entity other) {
        return other instanceof Gorilla pup&&willCarry(pup);
    }
    @Override protected void addPassenger(Entity other) {
        super.addPassenger(other);
        // Transfers and loading a passenger tree can bypass the child's ride goal.
        if(!level().isClientSide()&&other instanceof Gorilla pup&&willCarry(pup))pup.setParent(getUUID());
    }
    @Override protected Vec3 getPassengerAttachmentPoint(Entity passenger,EntityDimensions dimensions,float scale) {
        return new Vec3(0,.885*scale,-.23*scale).yRot(-getYRot()*Mth.DEG_TO_RAD);
    }
    @Override protected void positionRider(Entity passenger,Entity.MoveFunction move) {
        super.positionRider(passenger,move);
        passenger.setYRot(yBodyRot);
        if(passenger instanceof LivingEntity young)young.yBodyRot=young.yHeadRot=yBodyRot;
    }


    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        boolean hurt=super.hurtServer(level,source,amount);
        if(hurt&&source.getEntity() instanceof Player player) {
            if(silverback())warn(player);
            for(var ape:level.getEntitiesOfClass(Gorilla.class,getBoundingBox().inflate(18)))
                if(ape.silverback()&&sameTroop(ape))ape.warn(player);
        }
        return hurt;
    }
    private void warn(Player player) {
        offender=player.getUUID();
        offendedUntil=tickCount+200;
    }
    boolean provokedBy(Player player) {
        return player.getUUID().equals(offender)&&tickCount<offendedUntil;
    }
    @Override public void aiStep() {
        super.aiStep();
        if(!level().isClientSide()) {
            if(getVehicle() instanceof Gorilla&&!isBaby())stopRiding();
            return;
        }
        var state=action();
        riseO=rise;foldO=fold;feedingO=feeding;hitO=hit;
        // Hold the last stroke until both ends of the rise blend are down.
        if(state==Action.BEAT)drumming++;
        else if(rise==0)drumming=0;
        rise=Mth.approach(rise,state==Action.BEAT?1:0,.16F);
        fold=Mth.approach(fold,state==Action.REST?1:0,.0625F);
        updateFeeding();
        hit=Mth.approach(hit,state==Action.STRIKE?1:0,.25F);
    }

    void updateFeeding() {
        long start=entityData.get(SHOOT_START);
        boolean eating=action()==Action.FEED;
        feeding=Mth.approach(feeding,eating&&start<0?1:0,.1F);
        float t=eating&&start>=0?level().getGameTime()-start:0;
        reachO=reach;cupO=cup;
        reach=Mth.approach(reach,GorillaShoot.reach(t),.25F);
        cup=Mth.approach(cup,GorillaShoot.cup(t),.25F);
    }

    boolean invited(Player p) {
        return p.getUUID().equals(guest)&&tickCount<graceUntil;
    }

    /** Leave a resting mother briefly to investigate a quiet visitor. */
    private final class MeetVisitor extends Goal {
        private Player observer;
        private Gorilla mother;
        private int next,end;
        MeetVisitor() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            if(!isBaby()||tickCount<next||!(getVehicle() instanceof Gorilla ape)
                    ||ape.action()!=Action.REST||!ape.onGround()||!(level() instanceof ServerLevel server))return false;
            next=tickCount+20;
            for(Player p:server.players()) {
                if(p.isShiftKeyDown()&&p.isAlive()&&!p.isSpectator()&&distanceToSqr(p)<36&&hasLineOfSight(p)) {
                    observer=p;
                    mother=ape;
                    return true;
                }
            }
            return false;
        }
        @Override public void start() {
            guest=observer.getUUID();
            end=tickCount+70;
            graceUntil=end+200;
            stopRiding();
        }
        @Override public boolean canContinueToUse() {
            return isBaby()&&tickCount<end&&hurtTime==0&&observer.isAlive()&&observer.isShiftKeyDown()
                    &&!observer.isSpectator()&&observer.level()==level()&&mother.isAlive()
                    &&mother.action()==Action.REST&&distanceToSqr(mother)<36&&mother.distanceToSqr(observer)<49;
        }
        @Override public void tick() {
            getLookControl().setLookAt(observer,30,25);
            if(distanceToSqr(observer)<4)getNavigation().stop();
            else if(getNavigation().isDone())getNavigation().moveTo(observer,.8);
        }
        @Override public void stop() {
            graceUntil=tickCount+200;
            next=tickCount+600;
            getNavigation().stop();
            observer=null;
            mother=null;
        }
    }

    private final class FollowTroop extends Goal {
        private Gorilla male;
        private int next,until;
        FollowTroop() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(leader==null||tickCount<next||isBaby()||!(level() instanceof ServerLevel server))return false;
            next=tickCount+35;
            if(!(server.getEntity(leader) instanceof Gorilla ape)||!ape.silverback())return false;
            male=ape;
            return distanceToSqr(male)>49&&distanceToSqr(male)<1024;
        }
        @Override public void start() {until=tickCount+100;getNavigation().moveTo(male,1.1);}
        @Override public boolean canContinueToUse() {
            return male.isAlive()&&tickCount<until&&distanceToSqr(male)>12&&!getNavigation().isDone();
        }
        @Override public void stop() {getNavigation().stop();male=null;}
    }
    final class Forage extends Goal {
        private int end;
        private boolean rest;
        private GorillaShoot shoot;
        private Vec3 planted;
        Forage() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean restTime() {
            long time=Math.floorMod(level().getDefaultClockTime(),24000L);
            return time>=5300&&time<=7800||SmallFaunaStock.Rules.night(time);
        }
        @Override public boolean canUse() {
            if(tickCount<quietUntil||!onGround()||isInWater()||isPassenger()||level().isClientSide())return false;
            quietUntil=tickCount+40;
            shoot=null;
            rest=restTime();
            if(rest)return true;
            var at=blockPosition();
            for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var pos=at.relative(dir);
                if(!level().hasChunkAt(pos))continue;
                var state=level().getBlockState(pos);
                if(state.is(Blocks.BAMBOO_SAPLING)) {
                    var stem=GorillaShoot.at(Gorilla.this,pos);
                    if(stem!=null&&stem.ready(Gorilla.this)) {
                        shoot=stem;
                        return true;
                    }
                }
                if(state.is(Blocks.BAMBOO)||state.is(BlockTags.LEAVES)||level().getBlockState(pos.above()).is(BlockTags.LEAVES)) {
                    getLookControl().setLookAt(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,40,30);
                    return true;
                }
            }
            return false;
        }
        @Override public void start() {
            getNavigation().stop();
            if(shoot!=null) {
                end=tickCount+18; // face it first, even if the stem is behind the animal
                return;
            }
            act(rest?Action.REST:Action.FEED);
            end=tickCount+(rest?320:90);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            if(tickCount>=end||!onGround()||isInWater()||isPassenger())return false;
            if(shoot==null)return true;
            return action()==(planted==null?Action.WALK:Action.FEED)&&!restTime()&&shoot.ready(Gorilla.this)
                    &&(planted==null||position().distanceToSqr(planted)<.01)
                    &&level().hasChunkAt(shoot.block())&&level().getBlockState(shoot.block()).is(Blocks.BAMBOO_SAPLING);
        }
        @Override public void tick() {
            if(shoot==null)return;
            if(!canContinueToUse()) {stop();return;}
            float yaw=shoot.heading(position());
            float facing=Mth.approachDegrees(getYRot(),yaw,18);
            setYRot(facing);
            setYBodyRot(facing);
            setYHeadRot(facing);
            long now=level().getGameTime();
            if(planted==null) {
                if(Math.abs(Mth.wrapDegrees(yaw-facing))>1||getDeltaMovement().horizontalDistance()>.02)return;
                planted=position();
                act(Action.FEED);
                entityData.set(SHOOT_START,now);
                end=tickCount+GorillaShoot.DURATION;
            }
            if(now-entityData.get(SHOOT_START)==GorillaShoot.CONTACT&&level() instanceof ServerLevel server) {
                var tip=shoot.tip();
                var fleck=new BlockParticleOption(ParticleTypes.BLOCK,server.getBlockState(shoot.block()));
                server.sendParticles(fleck,tip.x,tip.y,tip.z,2,.04,.04,.04,.01);
            }
        }
        @Override public void stop() {
            if(end==0)return;
            end=0;
            shoot=null;planted=null;
            entityData.set(SHOOT_START,-1L);
            quietUntil=tickCount+120+random.nextInt(90);
            if(action()==Action.FEED||action()==Action.REST)act(Action.WALK);
        }
    }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if(parent!=null)out.putString("Parent",parent.toString());
        if(leader!=null)out.putString("Leader",leader.toString());
        out.putBoolean("Silverback",entityData.get(SILVER));
    }
    private static UUID link(ValueInput in,String field) {
        try {return UUID.fromString(in.getStringOr(field,""));}
        catch(IllegalArgumentException invalid) {return null;}
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        // Residents without a saved coat also keep the original noseprint.
        freshCoat = false;
        super.readAdditionalSaveData(in);
        parent=link(in,"Parent");
        leader=link(in,"Leader");
        setSilverback(in.getBooleanOr("Silverback",false));
    }
}
