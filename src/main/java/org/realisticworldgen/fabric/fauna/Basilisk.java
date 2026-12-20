package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.ai.goal.FloatGoal;

/** Only a running start from a bank lets the lizard cross the surface. */
public final class Basilisk extends PathfinderMob {
    private static final EntityDataAccessor<Integer> STRIDE=SynchedEntityData.defineId(Basilisk.class,EntityDataSerializers.INT);
    public float rear,rearO;
    public Basilisk(EntityType<? extends Basilisk> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,5).add(Attributes.MOVEMENT_SPEED,.23)
                .add(Attributes.FALL_DAMAGE_MULTIPLIER,.15);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STRIDE,0);
    }
    public int stride() {return entityData.get(STRIDE);}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            rearO=rear;
            rear=Mth.approach(rear,stride()>0?1:0,.27F);
        }
    }
    @Override protected float getSoundVolume() {return .17F;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.COMMON_BASILISK_HISS.event();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new Cross());
        goalSelector.addGoal(1,new FloatGoal(this));
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.89,90));
    }
    private final class Cross extends Goal {
        private int next,age,steps,launch;
        private Vec3 way;
        private double surface;
        Cross() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean wet(Vec3 point) {
            var pos=BlockPos.containing(point.x,surface-.45,point.z);
            return level().hasChunkAt(pos)&&level().getFluidState(pos).is(FluidTags.WATER)
                    &&level().getBlockState(pos.above()).isAir();
        }
        @Override public boolean canUse() {
            if(tickCount<next||!onGround()||isLeashed()||isPassenger()||isInWater())return false;
            next=tickCount+8;
            var threat=getLastHurtByMob();
            if(threat==null||!threat.isAlive()||tickCount-getLastHurtByMobTimestamp()>50) {
                var p=level().getNearestPlayer(Basilisk.this,5);
                if(p==null||p.isSpectator()||p.isCreative()||p.isShiftKeyDown())return false;
                threat=p;
            }
            Vec3 away=position().subtract(threat.position()).multiply(1,0,1).normalize();
            if(away.lengthSqr()<.5)away=new Vec3(0,0,1);
            for(int depth=0;depth<=1;depth++) {
                surface=getY()-depth;
                for(float angle:new float[]{0,.49F,-.49F,1.05F,-1.05F}) {
                    way=away.yRot(angle);
                    for(int i=1;i<=4;i++) {
                        var pt=position().add(way.scale(i));
                        if(!level().hasChunkAt(BlockPos.containing(pt))||
                                !level().noCollision(Basilisk.this,getBoundingBox().move(way.scale(i))))break;
                        if(wet(pt)&&wet(pt.add(way)))return true;
                    }
                }
            }
            return false;
        }
        @Override public void start() {
            navigation.stop();
            age=steps=launch=0;
            playSound(BigFaunaCall.COMMON_BASILISK_SCURRY.event(),.19F,1);
            entityData.set(STRIDE,1);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return age<38&&!isPassenger()&&!isLeashed()&&!horizontalCollision
                    &&level().hasChunkAt(BlockPos.containing(position().add(way)))
                    &&(launch>0?age-launch<6&&!onGround():wet(position())||steps==0&&age<13);
        }
        @Override public void stop() {
            next=tickCount+115;
            entityData.set(STRIDE,0);
        }
        @Override public void tick() {
            entityData.set(STRIDE,++age);
            setYRot((float)(Mth.atan2(way.z,way.x)*Mth.RAD_TO_DEG)-90);
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
            boolean water=wet(position());
            double lift=age==1?.14:water?Math.clamp(surface-.06-getY(),-.27,.16):-.09;
            // The waterline is just below the bank. Push off before the
            // front of the hitbox meets the last block.
            if(water&&launch==0&&steps>0) {
                Vec3 ahead=position().add(way.scale(.82));
                var bank=BlockPos.containing(ahead.x,surface-.45,ahead.z);
                if(level().getBlockState(bank).isSolid()&&level().getBlockState(bank.above()).isAir()
                        &&level().noCollision(Basilisk.this,getBoundingBox().expandTowards(0,.78,0)))launch=age;
            }
            if(launch>0)lift=age==launch?.34:age-launch==1?.19:-.15;
            if(water&&getY()<=surface+.18) {
                if(steps%3==0&&level() instanceof ServerLevel server) {
                    double side=(steps/3%2==0?.19:-.19);
                    server.sendParticles(ParticleTypes.SPLASH,getX()+way.z*side,surface,getZ()-way.x*side,4,.028,.03,.028,.055);
                    if(steps%9==0)playSound(BigFaunaCall.COMMON_BASILISK_PATTER.event(),.12F,1.1F);
                }
                steps++;
            }
            setDeltaMovement(way.scale(.394).add(0,lift,0));
        }
    }
}
