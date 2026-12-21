package org.realisticworldgen.fabric.fauna;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.LilyPadBlock;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LandStock;

/** Two real passengers, one under each wing. A carrying father walks away rather than taking flight. */
public final class Jacana extends Animal {
    private static final EntityDataAccessor<Boolean> FLIGHT=SynchedEntityData.defineId(Jacana.class,EntityDataSerializers.BOOLEAN);
    public float shelter,shelterO,spread,spreadO,splay,splayO;
    private static final int SHELTER_TICKS=104;
    private int releaseAt;
    public Jacana(EntityType<? extends Jacana> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return createAnimalAttributes().add(Attributes.MAX_HEALTH,9).add(Attributes.MOVEMENT_SPEED,.236)
                .add(Attributes.FALL_DAMAGE_MULTIPLIER,0);
    }
    @Override public float getAgeScale() {return isBaby()?.56F:1;}
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.WHEAT_SEEDS);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=JacanaContent.TYPE.create(level,EntitySpawnReason.BREEDING);
        if(child!=null)LandStock.inherit(this,other,child);
        return child;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor world,DifficultyInstance difficulty,
            EntitySpawnReason reason,SpawnGroupData data) {
        var out=super.finalizeSpawn(world,difficulty,reason,data);
        if(reason==EntitySpawnReason.NATURAL&&out instanceof AgeableMobGroupData group)
            setBaby(group.getGroupSize()>1);
        return out;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(FLIGHT,false);
    }
    public boolean flying() {return entityData.get(FLIGHT);}
    // By default a mounted mob takes over the carrier's MOVE and JUMP goals.
    @Override public boolean canControlVehicle() {return !(getVehicle() instanceof Jacana);}
    @Override protected boolean canAddPassenger(Entity e) {
        return isAlive()&&!isBaby()&&!isPassenger()&&!isLeashed()&&!flying()&&getPassengers().size()<2
                &&e instanceof Jacana chick&&chick.isBaby()&&chick.isAlive()&&!chick.isLeashed();
    }
    @Override protected Vec3 getPassengerAttachmentPoint(Entity passenger,EntityDimensions dimensions,float scale) {
        double side=getFirstPassenger()==passenger?.17:-.17;
        return new Vec3(side*scale,.117*scale,-.021*scale).yRot(-yBodyRot*Mth.DEG_TO_RAD);
    }
    @Override protected void positionRider(Entity passenger,Entity.MoveFunction move) {
        super.positionRider(passenger,move);
        passenger.setYRot(yBodyRot);
        if(passenger instanceof Jacana chick)chick.yBodyRot=chick.yHeadRot=yBodyRot;
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new Gather());
        goalSelector.addGoal(2,new BreedGoal(this,1));
        goalSelector.addGoal(3,new TemptGoal(this,1.08,this::isFood,false));
        goalSelector.addGoal(4,new FollowParentGoal(this,1.11));
        goalSelector.addGoal(5,new Pad());
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.85));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override protected float getSoundVolume() {return isBaby()?.12F:.18F;}
    @Override public int getAmbientSoundInterval() {return 392;}
    @Override protected SoundEvent getAmbientSound() {
        return isBaby()?BigFaunaCall.AFRICAN_JACANA_PIPING.event():BigFaunaCall.AFRICAN_JACANA_CHIRRUP.event();
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {return getAmbientSound();}
    // A pad is less than one block tall. The feet occupy its cell, not the water underneath.
    boolean spreadingToes() {
        return onGround()&&!isPassenger()&&!isVehicle()&&!flying()&&hurtTime==0
                &&getInBlockState().getBlock() instanceof LilyPadBlock;
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            shelterO=shelter;
            spreadO=spread;
            splayO=splay;
            splay=Mth.approach(splay,spreadingToes()?1:0,.16F);
            shelter=Mth.approach(shelter,isVehicle()?1:0,.14F);
            spread=Mth.approach(spread,flying()||!isBaby()&&!isVehicle()&&!onGround()
                    &&!isInWater()&&getDeltaMovement().y<-.27?1:0,.19F);
        } else if(isVehicle()) {
            if(tickCount>=releaseAt||!isAlive()||isBaby()||isPassenger()||isLeashed())ejectPassengers();
            else for(var p:getPassengers()) {
                if(!(p instanceof Jacana chick)||!chick.isBaby()||!chick.isAlive()||chick.isLeashed())p.stopRiding();
            }
        }
    }
    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if(isVehicle()&&releaseAt>tickCount)out.putInt("ShelterTicks",releaseAt-tickCount);
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        // Passengers reload independently of the escape goal. Keep its remaining timeout bounded.
        releaseAt=tickCount+Math.clamp(in.getIntOr("ShelterTicks",0),0,SHELTER_TICKS);
    }
    private void face(Vec3 to) {
        setYRot((float)(Mth.atan2(to.z,to.x)*Mth.RAD_TO_DEG)-90);
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }
    private final class Gather extends Goal {
        private Player visitor;
        private int next,age;
        private Vec3 away;
        Gather() {setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP,Flag.LOOK));}
        @Override public boolean canUse() {
            if(tickCount<next||isBaby()||isPassenger()||isVehicle()||isLeashed()||!onGround())return false;
            next=tickCount+10;
            visitor=level().getEntitiesOfClass(Player.class,getBoundingBox().inflate(6,3,6),
                    p->p.isAlive()&&!p.isSpectator()&&!p.isCreative()&&!p.isShiftKeyDown()
                            &&!isFood(p.getMainHandItem())&&!isFood(p.getOffhandItem())&&hasLineOfSight(p))
                    .stream().min(Comparator.comparingDouble(p->distanceToSqr(p))).orElse(null);
            return visitor!=null;
        }
        @Override public void start() {
            navigation.stop();
            age=0;
            away=position().subtract(visitor.position()).multiply(1,0,1).normalize();
            if(away.lengthSqr()<.1)away=new Vec3(0,0,1);
            releaseAt=tickCount+SHELTER_TICKS;
            playSound(BigFaunaCall.AFRICAN_JACANA_HUDDLE.event(),.19F,.98F);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {return isAlive()&&!isBaby()&&!isPassenger()&&!isLeashed()&&age<100;}
        @Override public void stop() {
            navigation.stop();
            entityData.set(FLIGHT,false);
            ejectPassengers();
            next=tickCount+100;
            visitor=null;
        }
        @Override public void tick() {
            if(!canContinueToUse())return;
            if(++age<24) {
                if(age%3!=1)return;
                for(var chick:level().getEntitiesOfClass(Jacana.class,getBoundingBox().inflate(4,2,4),
                        c->c.isAlive()&&c.isBaby()&&!c.isPassenger()&&!c.isLeashed()&&hasLineOfSight(c))) {
                    if(getPassengers().size()==2)break;
                    if(distanceToSqr(chick)<4)chick.startRiding(Jacana.this);
                    else chick.getNavigation().moveTo(Jacana.this,1.32);
                }
                return;
            }
            face(away);
            if(isVehicle()) {
                if(age==24) {
                    var p=position().add(away.scale(4.2));
                    navigation.moveTo(p.x,p.y,p.z,1.11);
                }
                return;
            }
            if(age==24&&level().noCollision(Jacana.this,getBoundingBox().expandTowards(0,.8,0)))entityData.set(FLIGHT,true);
            if(flying()) {
                if((age>26&&onGround())||age>65) {
                    entityData.set(FLIGHT,false);
                    age=100;
                    return;
                }
                setDeltaMovement(away.scale(.25).add(0,age<30?.28:age<41?.035:-.164,0));
            }
        }
    }
    private final class Pad extends Goal {
        private static final int RANGE=5;
        private BlockPos pad;
        private Vec3 top;
        private int next,age,settled,deadline;
        Pad() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean free() {
            return isAlive()&&!isNoAi()&&hurtTime==0&&!isOnFire()&&!isPassenger()&&!isVehicle()&&!mayBeLeashed();
        }
        // Worldgen's white and pink water lilies share the vanilla pad shape and support rule.
        private boolean landing(BlockPos p) {
            var world=level();
            if(!world.isLoaded(p))return false;
            var state=world.getBlockState(p);
            return state.getBlock() instanceof LilyPadBlock&&world.getWorldBorder().isWithinBounds(p)
                    &&world.getBlockState(p.above()).isAir()&&state.canSurvive(world,p);
        }
        @Override public boolean canUse() {
            if(tickCount<next||!onGround()||!free())return false;
            next=tickCount+112;
            for(var p:BlockPos.withinManhattan(blockPosition(),RANGE))
                if(Math.abs(p.getY()-getY())<.85&&landing(p)
                        &&distanceToSqr(Vec3.atBottomCenterOf(p))>1.12) {
                    pad=p.immutable();
                    return true;
                }
            return false;
        }
        private double speed() {return isBaby()?.16:.25;}
        @Override public void start() {
            age=settled=0;
            navigation.stop();
            // Aim above the 1.5-pixel rim until the feet are over the leaf.
            top=Vec3.atBottomCenterOf(pad).add(0,1.5/16,0);
            // Keep the short-hop budget. A chick takes 32 steps to cross five blocks.
            deadline=Math.max(23,(int)Math.ceil(top.subtract(position()).horizontalDistance()/speed())+6);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private boolean nearPad() {
            return top!=null&&Math.abs(top.y-getY())<=2&&distanceToSqr(top)<=(RANGE+1)*(RANGE+1);
        }
        @Override public boolean canContinueToUse() {
            if(!free()||!nearPad()||!landing(pad))return false;
            return settled==0?age<deadline:settled<16&&onGround()&&distanceToSqr(top)<=.042;
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            age++;
            Vec3 d=top.subtract(position());
            if(d.lengthSqr()<=.042) {
                // Brake on arrival, then balance briefly without fighting a shove or overriding a higher goal.
                entityData.set(FLIGHT,false);
                if(!onGround())setDeltaMovement(0,-.08,0);
                else if(settled++==0)setDeltaMovement(0,Math.min(0,getDeltaMovement().y),0);
                return;
            }
            face(d);
            entityData.set(FLIGHT,!isBaby()&&d.lengthSqr()>1);
            double up=age<4?.19:Math.clamp(d.y*.52+.028,-.22,.28);
            setDeltaMovement(PoolLife.cap(d.multiply(1,0,1),speed()).add(0,up,0));
        }
        @Override public void stop() {
            if(pad==null)return;
            entityData.set(FLIGHT,false);
            if(settled==0&&nearPad()&&free())setDeltaMovement(0,Math.min(0,getDeltaMovement().y),0);
            pad=null;
            top=null;
        }
    }
}
