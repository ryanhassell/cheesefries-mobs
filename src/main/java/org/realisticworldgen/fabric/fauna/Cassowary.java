package org.realisticworldgen.fabric.fauna;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LandStock;

/** The adult leading a brood shields it. The warning never targets or damages a visitor. */
public final class Cassowary extends Animal {
    private static final EntityDataAccessor<Boolean> GUARD=SynchedEntityData.defineId(Cassowary.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> SHAKE_START=SynchedEntityData.defineId(Cassowary.class,EntityDataSerializers.LONG);
    public static final int SHAKE_TICKS=CassowaryDrying.DURATION;
    private final CassowaryDrying drying=new CassowaryDrying();
    public float shield,shieldO;
    public int callTicks;
    private int quietUntil;
    public Cassowary(EntityType<? extends Cassowary> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return createAnimalAttributes().add(Attributes.MAX_HEALTH,26).add(Attributes.MOVEMENT_SPEED,.292);
    }
    @Override public float getAgeScale() {return isBaby()?.51F:1;}
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.APPLE)||stack.is(Items.MELON_SLICE);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=CassowaryContent.TYPE.create(level,EntitySpawnReason.BREEDING);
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
        data.define(GUARD,false);
        data.define(SHAKE_START,-1L);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.41));
        goalSelector.addGoal(2,new Shield());
        goalSelector.addGoal(3,new BreedGoal(this,1));
        goalSelector.addGoal(4,new TemptGoal(this,1.13,this::isFood,false));
        goalSelector.addGoal(5,new FollowParentGoal(this,1.14));
        goalSelector.addGoal(6,new ShakeOff());
        goalSelector.addGoal(7,new WaterAvoidingRandomStrollGoal(this,.87,110));
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        // Float and escape can own MOVE for the entire swim.
        if(!level().isClientSide())observeWade();
        super.aiStep();
        if(level().isClientSide()) {
            shieldO=shield;
            shield=Mth.approach(shield,guarding()?1:0,.081F);
            if(callTicks>0)callTicks--;
        }
    }
    @Override public void handleEntityEvent(byte event) {
        if(event==61)callTicks=25;
        else super.handleEntityEvent(event);
    }
    @Override protected float getSoundVolume() {return isBaby()?.19F:.26F;}
    @Override public int getAmbientSoundInterval() {return 430;}
    @Override protected SoundEvent getAmbientSound() {
        return guarding()?null:isBaby()?BigFaunaCall.SOUTHERN_CASSOWARY_PEEP.event():BigFaunaCall.SOUTHERN_CASSOWARY_GRUNT.event();
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {
        return isBaby()?BigFaunaCall.SOUTHERN_CASSOWARY_PEEP.event():BigFaunaCall.SOUTHERN_CASSOWARY_GRUNT.event();
    }
    public boolean guarding() {return entityData.get(GUARD);}
    public boolean justBoomed() {return quietUntil-tickCount>130;}
    void observeWade() {
        var feet=blockPosition();
        boolean wet=isInWater()&&!isPassenger()&&!isLeashed()&&!isNoAi()
                &&level().isLoaded(feet)&&level().getBlockState(feet).is(Blocks.WATER);
        drying.observe(level().getGameTime(),wet?feet:null);
    }
    public float shakeTicks(float partial) {
        long start=entityData.get(SHAKE_START);
        if(start<0)return -1;
        long elapsed=level().getGameTime()-start;
        return elapsed>=SHAKE_TICKS?-1:Math.max(0,elapsed+partial);
    }
    final class ShakeOff extends Goal {
        private Vec3 start;
        private int lastBurst;
        ShakeOff() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean settled() {
            return isAlive()&&!isNoAi()&&hurtTime==0&&!isOnFire()&&!isLeashed()&&!isPassenger()
                    &&!isVehicle()&&!isInLove()&&!guarding()&&!justBoomed()&&getTarget()==null
                    &&onGround()&&!isInWater()&&navigation.isDone()&&getDeltaMovement().horizontalDistanceSqr()<.0036
                    &&getY()-blockPosition().getY()<.001
                    &&CassowaryDrying.clearBank(level(),blockPosition(),getX(),getZ(),isBaby());
        }
        @Override public boolean canUse() {
            return drying.nearBank(level().getGameTime(),blockPosition())&&settled();
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            start=position();
            lastBurst=0;
            long now=level().getGameTime();
            drying.begin(now);
            entityData.set(SHAKE_START,now);
        }
        @Override public boolean canContinueToUse() {
            return start!=null&&shakeTicks(0)>=0&&position().distanceToSqr(start)<.04&&settled();
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            int age=(int)shakeTicks(0);
            if((age==5||age==12)&&lastBurst!=age&&level() instanceof ServerLevel server) {
                lastBurst=age;
                double scale=getAgeScale();
                server.sendParticles(ParticleTypes.FALLING_WATER,getX(),getY()+scale,getZ(),
                        isBaby()?2:4,.24*scale,.12*scale,.24*scale,.02);
            }
        }
        @Override public void stop() {
            start=null;
            entityData.set(SHAKE_START,-1L);
        }
    }
    private final class Shield extends Goal {
        private Cassowary chick;
        private Player visitor;
        private int nextStep;
        Shield() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean approaching(Player p) {
            return p.isAlive()&&!p.isSpectator()&&!p.isCreative()&&!p.isShiftKeyDown()
                    &&!isFood(p.getMainHandItem())&&!isFood(p.getOffhandItem())&&hasLineOfSight(p);
        }
        @Override public boolean canUse() {
            if(isBaby()||isLeashed()||isPassenger()||isInWater())return false;
            visitor=level().getEntitiesOfClass(Player.class,getBoundingBox().inflate(10,4,10),this::approaching)
                    .stream().min(Comparator.comparingDouble(p->distanceToSqr(p))).orElse(null);
            if(visitor==null)return false;
            chick=level().getEntitiesOfClass(Cassowary.class,getBoundingBox().inflate(11,4,11),
                    c->c.isAlive()&&c.isBaby()&&visitor.distanceToSqr(c)<121&&hasLineOfSight(c))
                    .stream().min(Comparator.comparingDouble(c->visitor.distanceToSqr(c))).orElse(null);
            return chick!=null;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            navigation.stop();
            entityData.set(GUARD,true);
            nextStep=0;
            if(tickCount>=quietUntil) {
                quietUntil=tickCount+160;
                playSound(BigFaunaCall.SOUTHERN_CASSOWARY_BOOM.event(),.37F,.98F+random.nextFloat()*.05F);
                level().broadcastEntityEvent(Cassowary.this,(byte)61);
            }
        }
        @Override public boolean canContinueToUse() {
            return !isLeashed()&&!isPassenger()&&chick.isAlive()&&chick.isBaby()&&distanceToSqr(chick)<169
                    &&approaching(visitor)&&visitor.distanceToSqr(chick)<144&&distanceToSqr(visitor)<169;
        }
        @Override public void stop() {
            navigation.stop();
            entityData.set(GUARD,false);
            chick=null;
            visitor=null;
        }
        @Override public void tick() {
            getLookControl().setLookAt(visitor,38,26);
            if(tickCount<nextStep)return;
            nextStep=tickCount+5;
            Vec3 line=visitor.position().subtract(chick.position()).multiply(1,0,1);
            Vec3 goal=chick.position().add(line.normalize().scale(Math.min(1.75,line.length()*.53)));
            if(position().distanceToSqr(goal)>.52)navigation.moveTo(goal.x,goal.y,goal.z,1.16);
            else navigation.stop();
        }
    }
}
