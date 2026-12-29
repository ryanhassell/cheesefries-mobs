package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.UUID;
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
import net.minecraft.world.entity.ai.goal.PanicGoal;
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

/** A woodland-edge family. A threatened adult lies on its side until the danger moves on. */
public final class Opossum extends Animal implements SmallFauna,RideParentGoal.Carrier,RideParentGoal.Young,ShinyCharm.LocalHost {
    // Only the generated record can carry a pending charm check. A regular save,
    // even one predating coat attachments, never creates another opportunity.
    static final String PENDING_CHARM="OpossumPendingCharm";
    private boolean restoredLocalCoat,pendingCharm;
    @Override public boolean restoredLocalCoat() {return restoredLocalCoat;}
    boolean takePendingCharm() {
        boolean pending=pendingCharm;
        pendingCharm=false;
        return pending;
    }

    private static final EntityDataAccessor<Boolean> STILL=SynchedEntityData.defineId(Opossum.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> SEARCH=SynchedEntityData.defineId(Opossum.class,EntityDataSerializers.LONG);
    private boolean stocked;
    private UUID parent;
    private int freeze,cooldown;
    public float roll,rollO;

    public Opossum(EntityType<? extends Opossum> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH,10).add(Attributes.MOVEMENT_SPEED,.24);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STILL,false);
        data.define(SEARCH,-1L);
    }
    public boolean playingDead() {return entityData.get(STILL);}
    boolean recovering() {return cooldown>0;}
    void searchingSince(long start) {entityData.set(SEARCH,start);}
    public float litterTicks(float partial) {
        long start=entityData.get(SEARCH);
        if(start<0||playingDead()||isVehicle()||isPassenger()||isBaby()||isNoAi()||!isAlive())return -1;
        return OpossumLitter.elapsed(start,level().getGameTime(),partial);
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {
        if(!super.shouldBeSaved())return false;
        // Only the carrier is saved as a root. Riding alone would mark every stocked infant persistent.
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))
                ||getFirstPassenger() instanceof Opossum pup&&SmallFauna.saves(pup.stocked(),pup.isPersistenceRequired());
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new RideParentGoal(this,1.2,12));
        goalSelector.addGoal(2,new PlayDead());
        goalSelector.addGoal(3,new PanicGoal(this,1.4));
        goalSelector.addGoal(4,new BreedGoal(this,1));
        goalSelector.addGoal(5,new FollowParentGoal(this,1));
        goalSelector.addGoal(6,new OpossumLitter(this));
        goalSelector.addGoal(7,new WaterAvoidingRandomStrollGoal(this,.84,80));
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }
    @Override public boolean isFood(ItemStack food) {return food.is(Items.SWEET_BERRIES);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var baby=OpossumContent.TYPE.create(level,EntitySpawnReason.BREEDING);
        if(baby!=null)baby.setParent(getUUID());
        return baby;
    }
    @Override public boolean willCarry(LivingEntity young) {
        return young instanceof Opossum pup&&pup.isBaby()&&!isBaby()&&isAlive()&&!playingDead()
                &&!isInWater()&&!isPassenger()&&(getPassengers().isEmpty()||hasPassenger(pup));
    }
    @Override public UUID parent() {return parent;}
    @Override public void setParent(UUID id) {parent=id;}
    @Override protected boolean canAddPassenger(Entity other) {
        return other instanceof Opossum pup&&willCarry(pup);
    }
    @Override protected void addPassenger(Entity other) {
        super.addPassenger(other);
        // Transfers and loading a passenger tree can bypass the child's ride goal.
        if(!level().isClientSide()&&other instanceof Opossum pup&&willCarry(pup))pup.setParent(getUUID());
    }
    @Override protected Vec3 getPassengerAttachmentPoint(Entity passenger,EntityDimensions dimensions,float scale) {
        return new Vec3(0,.65*scale,-.08*scale).yRot(-getYRot()*Mth.DEG_TO_RAD);
    }
    @Override protected void positionRider(Entity passenger,Entity.MoveFunction move) {
        super.positionRider(passenger,move);
        passenger.setYRot(yBodyRot);
        if(passenger instanceof LivingEntity young)young.yBodyRot=young.yHeadRot=yBodyRot;
    }

    private boolean threatClose() {
        for(Player player:level().players()) {
            if(!player.isAlive()||player.isSpectator()||!player.isSprinting()||player.isShiftKeyDown())continue;
            if(distanceToSqr(player)<16&&hasLineOfSight(player))return true;
        }
        return false;
    }
    private void fallStill() {
        if(!isAlive()||isBaby()||isPassenger()||isVehicle()||!onGround()||isInWater()||isOnFire()||cooldown>0)return;
        if(playingDead())return;
        getNavigation().stop();
        freeze=100+random.nextInt(41);
        searchingSince(-1);
        entityData.set(STILL,true);
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        boolean hurt=super.hurtServer(level,source,amount);
        if(hurt&&source.getEntity() instanceof LivingEntity)fallStill();
        return hurt;
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            rollO=roll;
            roll=Mth.approach(roll,playingDead()&&onGround()?1:0,playingDead()?.16F:.085F);
            return;
        }
        if(getVehicle() instanceof Opossum&&!isBaby())stopRiding();
        if(cooldown>0)cooldown--;
        if(playingDead()) {
            // A hit can lift the animal briefly. Let the roll finish when it lands.
            if(isInWater()||isOnFire()||--freeze<=0) {
                entityData.set(STILL,false);
                cooldown=260;
            } else if(freeze<30&&tickCount%10==0&&threatClose())freeze=36;
        } else if(tickCount%6==0&&cooldown==0&&!isBaby()&&threatClose())fallStill();
    }
    private final class PlayDead extends Goal {
        PlayDead() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {return playingDead();}
        @Override public void start() {getNavigation().stop();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            setXxa(0);setZza(0);setJumping(false);
        }
    }
    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(parent!=null)output.putString("Parent",parent.toString());
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        restoredLocalCoat=true;
        pendingCharm=input.getBooleanOr(PENDING_CHARM,false);
        super.readAdditionalSaveData(input);
        var value=input.getStringOr("Parent","");
        try {parent=value.isEmpty()?null:UUID.fromString(value);}
        catch(IllegalArgumentException malformed) {parent=null;}
    }
}
