package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.ai.goal.FloatGoal;

/** Only a running start from a bank lets the lizard cross the surface. */
public final class Basilisk extends PathfinderMob implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {
        // Residents without a coat record keep their original flanks.
        freshCoat = false;
        super.readAdditionalSaveData(input);
    }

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
        private BasiliskRun run;
        private int hurtAt;
        Cross() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean free() {
            return isAlive()&&!isNoAi()&&!mayBeLeashed()&&!isPassenger()&&!isVehicle()&&getScale()==1;
        }
        @Override public boolean canUse() {
            if(tickCount<next||!onGround()||!free()||isInWater())return false;
            next=tickCount+8;
            var threat=getLastHurtByMob();
            if(threat==null||!threat.isAlive()||tickCount-getLastHurtByMobTimestamp()>50) {
                threat=level().getNearestPlayer(getX(),getY(),getZ(),5,e->e instanceof Player p&&p.isAlive()
                        &&!p.isSpectator()&&!p.isCreative()&&!p.isShiftKeyDown()&&!p.isInvisible()&&hasLineOfSight(p));
                if(threat==null)return false;
            }
            run=BasiliskRun.find(level(),position(),threat.position());
            return run!=null;
        }
        @Override public void start() {
            navigation.stop();
            age=steps=launch=0;
            hurtAt=getLastHurtByMobTimestamp();
            playSound(BigFaunaCall.COMMON_BASILISK_SCURRY.event(),.19F,1);
            entityData.set(STRIDE,1);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            if(run==null||age>=BasiliskRun.TICKS||!free()||horizontalCollision
                    ||getLastHurtByMobTimestamp()!=hurtAt)return false;
            if(launch>0)return age-launch<6&&!onGround();
            return steps==0&&age<13||run.wet(level(),position());
        }
        @Override public void stop() {
            run=null;
            next=tickCount+115;
            entityData.set(STRIDE,0);
        }
        @Override public void tick() {
            // GoalSelector may skip the continuation check on alternate ticks.
            if(!canContinueToUse()||!run.clear(level(),position(),getBoundingBox(),steps>0,launch>0)) {
                stop();
                return;
            }
            Vec3 way=run.way();
            double surface=run.surface();
            entityData.set(STRIDE,++age);
            setYRot((float)(Mth.atan2(way.z,way.x)*Mth.RAD_TO_DEG)-90);
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
            boolean water=run.wet(level(),position());
            double lift=age==1?.14:water?Math.clamp(surface-.06-getY(),-.27,.16):-.09;
            // The waterline is just below the bank. Push off before the
            // front of the hitbox meets the last block.
            if(water&&launch==0&&steps>0&&run.pushOff(position())
                    &&level().noCollision(Basilisk.this,getBoundingBox().expandTowards(0,.78,0)))launch=age;
            if(launch>0)lift=age==launch?.34:age-launch==1?.19:-.15;
            if(water&&getY()<=surface+.18) {
                if(steps%3==0&&level() instanceof ServerLevel server) {
                    double side=(steps/3%2==0?.19:-.19);
                    server.sendParticles(ParticleTypes.SPLASH,getX()+way.z*side,surface,getZ()-way.x*side,4,.028,.03,.028,.055);
                    if(steps%9==0)playSound(BigFaunaCall.COMMON_BASILISK_PATTER.event(),.12F,1.1F);
                }
                steps++;
            }
            setDeltaMovement(way.scale(BasiliskRun.SPEED).add(0,lift,0));
        }
    }
}
