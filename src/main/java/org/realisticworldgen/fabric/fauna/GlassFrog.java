package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LandStock;

/** Clutches hang from intact leaves. The larvae use this species' age clock all the way to adulthood. */
public final class GlassFrog extends Animal implements ShinyCharm.FreshFieldHost {
    private static final EntityDataAccessor<Boolean> CLUTCH=SynchedEntityData.defineId(GlassFrog.class,EntityDataSerializers.BOOLEAN);
    public float spring,springO,guard,guardO;
    public GlassFrog(EntityType<? extends GlassFrog> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return createAnimalAttributes().add(Attributes.MAX_HEALTH,5).add(Attributes.MOVEMENT_SPEED,.21)
                .add(Attributes.FALL_DAMAGE_MULTIPLIER,0);
    }
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {
        // Old frogs and tadpoles lack a marking tag. Both keep the plain adult skin.
        freshCoat = false;
        super.readAdditionalSaveData(input);
    }

    @Override public float getAgeScale() {return isBaby()?.71F:1;}
    @Override public boolean isFood(ItemStack stack) {return false;}
    @Override public boolean canBreatheUnderwater() {return true;}
    @Override public AgeableMob getBreedOffspring(ServerLevel server,AgeableMob other) {
        var child=GlassFrogContent.TYPE.create(server,EntitySpawnReason.BREEDING);
        if(child!=null)LandStock.inherit(this,other,child);
        return child;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor world,DifficultyInstance difficulty,
            EntitySpawnReason reason,SpawnGroupData data) {
        var out=super.finalizeSpawn(world,difficulty,reason,data);
        if(reason==EntitySpawnReason.NATURAL)setBaby(false);
        return out;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(CLUTCH,false);
    }
    public boolean guarding() {return entityData.get(CLUTCH);}
    @Override protected float getSoundVolume() {return .13F;}
    @Override public int getAmbientSoundInterval() {return 407;}
    @Override protected SoundEvent getAmbientSound() {return isBaby()?null:BigFaunaCall.GLASS_FROG_PEEP.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return isBaby()?null:BigFaunaCall.GLASS_FROG_CLICK.event();}
    @Override protected void registerGoals() {goalSelector.addGoal(1,new Clutch());}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            guardO=guard;
            guard=Mth.approach(guard,guarding()?1:0,.23F);
            springO=spring;
            spring=Mth.approach(spring,!guarding()&&!onGround()&&!isInWater()?1:0,.25F);
        } else if(!isNoAi()&&!isLeashed()&&!isPassenger()&&!guarding()) {
            if(isInWater()) {
                if(isBaby()) {
                    if(tickCount%16==0)setYRot(getYRot()+random.nextInt(101)-50);
                    setDeltaMovement(new Vec3(0,PoolLife.water(level(),blockPosition().above())?.038:-.012,.041)
                            .yRot(-getYRot()*Mth.DEG_TO_RAD));
                } else if(tickCount%13==0)setDeltaMovement(new Vec3(0,.46,.21).yRot(-getYRot()*Mth.DEG_TO_RAD));
            } else if(onGround()&&!isBaby()&&tickCount%43==0) {
                setYRot(getYRot()+random.nextInt(157)-78);
                setDeltaMovement(new Vec3(0,.37,.24).yRot(-getYRot()*Mth.DEG_TO_RAD));
            }
        }
    }
    private final class Clutch extends Goal {
        private int next,age,approach;
        private BlockPos leaf;
        private Vec3 hold;
        Clutch() {setFlags(EnumSet.of(Flag.LOOK,Flag.MOVE,Flag.JUMP));}
        private boolean free() {
            return isAlive()&&getAge()==0&&!isPassenger()&&!isLeashed()&&hurtTime==0;
        }
        private boolean safe(BlockPos above) {
            if(!level().hasChunkAt(above)||!level().getBlockState(above).is(BlockTags.LEAVES))return false;
            for(int i=1;i<=6;i++) {
                var p=above.below(i);
                if(PoolLife.water(level(),p))return i>1;
                if(!level().getBlockState(p).isAir())return false;
            }
            return false;
        }
        private boolean room() {
            return level().getEntitiesOfClass(GlassFrog.class,getBoundingBox().inflate(12,8,12),
                    f->f!=GlassFrog.this&&f.isAlive()).size()<5;
        }
        private boolean occupied(BlockPos site) {
            return !level().getEntitiesOfClass(GlassFrog.class,new net.minecraft.world.phys.AABB(site).inflate(1.5),
                    f->f!=GlassFrog.this&&f.isAlive()&&f.guarding()).isEmpty();
        }
        @Override public boolean canUse() {
            if(!free()||tickCount<next)return false;
            next=tickCount+61;
            if(!room())return false;
            for(var p:BlockPos.withinManhattan(blockPosition().above(2),6)) {
                if(p.getY()<=getY()||p.getY()>getY()+5||!safe(p))continue;
                var dest=Vec3.atBottomCenterOf(p).add(0,-.29,0);
                if(occupied(p))continue;
                leaf=p.immutable();
                hold=dest;
                return true;
            }
            return false;
        }
        @Override public void start() {age=approach=0;}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return hold!=null&&free()&&age<148&&approach<37&&hold.distanceToSqr(position())<=12*12&&safe(leaf);
        }
        @Override public void stop() {
            entityData.set(CLUTCH,false);
            leaf=null;hold=null;
            next=tickCount+96;
        }
        @Override public void tick() {
            // The hatch tick can run between selector checks.
            if(!canContinueToUse()) {stop();return;}
            Vec3 delta=hold.subtract(position());
            if(delta.lengthSqr()>.012) {
                if(guarding()&&delta.lengthSqr()>.25) {
                    approach=37;
                    return;
                }
                approach++;
                var step=PoolLife.cap(delta,.29);
                if(!level().noCollision(GlassFrog.this,getBoundingBox().move(step))) {
                    approach=37;
                    return;
                }
                setDeltaMovement(step);
                return;
            }
            // Two adults can have chosen the same free leaf while both were still approaching.
            if(age==0&&occupied(leaf)) {stop();return;}
            setDeltaMovement(delta);
            if(++age==1) {
                entityData.set(CLUTCH,true);
                playSound(BigFaunaCall.GLASS_FROG_CLICK.event(),.14F,1);
            }
            if(age==148&&room()&&level() instanceof ServerLevel server) {
                for(int i=0;i<2;i++) {
                    var child=getBreedOffspring(server,GlassFrog.this);
                    if(child==null)continue;
                    child.setAge(-12000);
                    child.setPos(hold.add(i==0?-.17:.17,-.17,0));
                    child.setDeltaMovement(0,-.12,0);
                    server.addFreshEntity(child);
                }
                setAge(18000);
                playSound(BigFaunaCall.GLASS_FROG_DROP.event(),.19F,1);
            }
        }
    }
}
