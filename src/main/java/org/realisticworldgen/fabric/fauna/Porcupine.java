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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;

/** The quills stay attached. After an audible warning only contact behind the animal can hurt. */
public final class Porcupine extends PathfinderMob implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {
        // Loading a resident closes the draw even if it predates the coat tag.
        freshCoat = false;
        super.readAdditionalSaveData(input);
    }

    public enum Work { CALM, RATTLE, BACK, ESCAPE, TUCK, REVERSE, DOZE }
    private static final Work[] ACTIONS=Work.values();
    private static final EntityDataAccessor<Integer> WORK=SynchedEntityData.defineId(Porcupine.class,EntityDataSerializers.INT);
    public float fan,fanO,rattle,rattleO;
    public float tuck,tuckO,doze,dozeO;

    public Porcupine(EntityType<? extends Porcupine> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,13).add(Attributes.MOVEMENT_SPEED,.255);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,0);
    }
    public Work work() {return ACTIONS[entityData.get(WORK)];}
    void show(Work work) {entityData.set(WORK,work.ordinal());}
    @Override protected float getSoundVolume() {return .31F;}
    @Override public int getAmbientSoundInterval() {return 240;}
    @Override protected SoundEvent getAmbientSound() {
        return work()==Work.CALM?BigFaunaCall.CRESTED_PORCUPINE_HUFF.event():null;
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.CRESTED_PORCUPINE_SNORT.event();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new Warn());
        goalSelector.addGoal(4,new PorcupineBurrow(this));
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.84,76));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            fanO=fan;
            fan=Mth.approach(fan,work()==Work.RATTLE||work()==Work.BACK?1:0,.092F);
            rattleO=rattle;
            rattle=Mth.approach(rattle,work()==Work.RATTLE?1:0,.185F);
            tuckO=tuck;
            dozeO=doze;
            tuck=Mth.approach(tuck,PorcupineBurrow.sheltering(work())?1:0,.13F);
            doze=Mth.approach(doze,work()==Work.DOZE?1:0,.08F);
        }
    }
    private final class Warn extends Goal {
        private LivingEntity threat;
        private int started,cooldown;
        private Vec3 rear,closest;
        Warn() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean dangerous(LivingEntity e) {
            if(!e.isAlive()||e.level()!=level()||e.isSpectator()||!hasLineOfSight(e))return false;
            if(e instanceof Player p)return !p.isCreative()&&!p.isShiftKeyDown();
            return e instanceof Lion&&!e.isBaby()||e instanceof Hyena||e==getLastHurtByMob();
        }
        @Override public boolean canUse() {
            if(tickCount<cooldown||!isAlive()||isPassenger()||isInWater()||!onGround())return false;
            cooldown=tickCount+6;
            threat=null;
            double best=16;
            for(var e:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(4,2,4),
                    e->e!=Porcupine.this&&dangerous(e))) {
                double d=distanceToSqr(e);
                if(d<best) {best=d;threat=e;}
            }
            return threat!=null;
        }
        @Override public void start() {
            navigation.stop();
            started=tickCount;
            show(Work.RATTLE);
            closest=threat.position();
            rear=threat.position().subtract(position()).multiply(1,0,1).normalize();
            if(rear.lengthSqr()<.01)rear=new Vec3(0,0,1);
            playSound(BigFaunaCall.CRESTED_PORCUPINE_RATTLE.event(),.44F,1);
        }
        @Override public boolean canContinueToUse() {
            return threat!=null&&isAlive()&&tickCount-started<60&&!isPassenger()&&!isInWater()
                    &&(work()==Work.ESCAPE||distanceToSqr(threat)<25&&dangerous(threat));
        }
        @Override public void stop() {
            if(threat==null)return;
            cooldown=tickCount+85;
            navigation.stop();
            threat=null;
            closest=null;
            show(Work.CALM);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private void leave() {
            show(Work.ESCAPE);
            var dest=position().subtract(rear.scale(5));
            navigation.moveTo(dest.x,dest.y,dest.z,1.36);
        }
        // Compare both positions to the same origin. Pushing the porcupine or jumping in place
        // must not count as the player backing off during the warning.
        private boolean gaveRoom(Vec3 delta) {
            double x=closest.x-getX(),z=closest.z-getZ();
            double gapSqr=delta.horizontalDistanceSqr(),nearSqr=x*x+z*z;
            if(gapSqr<=nearSqr) {closest=threat.position();return false;}
            // Project the step onto the outward direction so a sideways pass is not a retreat.
            return gapSqr>=2.25&&(nearSqr==0||x*(delta.x-x)+z*(delta.z-z)>=Math.sqrt(nearSqr));
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            if(work()==Work.ESCAPE)return;
            int age=tickCount-started;
            var delta=threat.position().subtract(position());
            if(work()==Work.RATTLE&&threat instanceof Player&&gaveRoom(delta)) {
                rear=delta.multiply(1,0,1).normalize();
                leave();
                return;
            }
            if(age<24&&delta.horizontalDistance()>.1)rear=delta.multiply(1,0,1).normalize();
            float yaw=(float)(Mth.atan2(-rear.z,-rear.x)*Mth.RAD_TO_DEG)-90;
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
            if(age<28)return;
            double along=rear.dot(delta);
            if(age>38||along<0||along>2.85||delta.horizontalDistanceSqr()-along*along>.58
                    ||Math.abs(delta.y)>.74||horizontalCollision) {
                leave();
                return;
            }
            show(Work.BACK);
            if(along<=1.18&&level() instanceof ServerLevel server) {
                threat.hurtServer(server,damageSources().mobAttack(Porcupine.this),3);
                leave();
                return;
            }
            var to=blockPosition().offset((int)Math.round(rear.x),0,(int)Math.round(rear.z));
            if(!onGround()||!level().getBlockState(to.below()).isSolid()) {leave();return;}
            setDeltaMovement(rear.scale(.194).add(0,getDeltaMovement().y,0));
        }
    }
}
