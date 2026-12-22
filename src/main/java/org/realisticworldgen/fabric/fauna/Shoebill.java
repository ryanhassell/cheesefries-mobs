package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The bird holds its ground and waits for the fish to close the distance. */
public final class Shoebill extends ForestBird {
    public static final int FREE=0,STILL=1,FALL=2,CLAMP=3;
    private static final EntityDataAccessor<Integer> POSE=SynchedEntityData.defineId(Shoebill.class,EntityDataSerializers.INT);
    public float tilt,tiltO,gape,gapeO;
    public Shoebill(EntityType<? extends Shoebill> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return birdAttributes(16,.16);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(POSE,FREE);
    }
    public int fishing() {return entityData.get(POSE);}
    @Override SoundEvent alarm() {return BigFaunaCall.SHOEBILL_GRUNT.event();}
    @Override protected SoundEvent getAmbientSound() {return fishing()==FREE?BigFaunaCall.SHOEBILL_CLATTER.event():null;}
    @Override Goal displayGoal() {return new Stand();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            tiltO=tilt;
            gapeO=gape;
            tilt=Mth.approach(tilt,fishing()>=FALL?1:0,fishing()==FALL?.21F:.076F);
            gape=Mth.approach(gape,fishing()==FALL?1:0,.4F);
        }
    }
    private final class Stand extends Goal {
        private int next,age,fall;
        private AbstractFish fish;
        private Vec3 mark,feet;
        Stand() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean standing() {
            return isAlive()&&onGround()&&!isPassenger()&&!mayBeLeashed()&&!isNoAi();
        }
        private boolean inReach(Vec3 delta) {
            return delta.horizontalDistanceSqr()<1.93&&Math.abs(delta.y)<1.12;
        }
        private boolean livePool(AbstractFish prey) {
            // isInWater() is the fish's last fluid sample. Check the pool again before a ray or a bite.
            if(!RiverHunt.wild(Shoebill.this,prey)||prey.isVehicle()||prey.mayBeLeashed()||distanceToSqr(prey)>=36)return false;
            var p=prey.blockPosition();
            return level().hasChunksAt(Math.min(getBlockX(),p.getX()),Math.min(getBlockZ(),p.getZ()),
                    Math.max(getBlockX(),p.getX()),Math.max(getBlockZ(),p.getZ()))&&PoolLife.water(level(),p);
        }
        @Override public boolean canUse() {
            if(tickCount<next||!standing())return false;
            next=tickCount+18;
            fish=level().getEntitiesOfClass(AbstractFish.class,getBoundingBox().inflate(4,1.65,4),
                    f->livePool(f)&&hasLineOfSight(f)).stream()
                    .min(java.util.Comparator.comparingDouble(f->distanceToSqr(f))).orElse(null);
            return fish!=null&&Math.abs(fish.getY()-getY())<1.22;
        }
        @Override public void start() {
            navigation.stop();
            age=fall=0;
            feet=mark=position();
            face(fish.position().subtract(mark));
            entityData.set(POSE,STILL);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return fish!=null&&standing()&&distanceToSqr(feet)<.36&&age<190&&fall<16
                    &&(fall>0||RiverHunt.wild(Shoebill.this,fish)&&distanceToSqr(fish)<36);
        }
        @Override public void stop() {
            if(fish==null)return;
            entityData.set(POSE,FREE);
            next=tickCount+(fall>0?420:45);
            fish=null;
        }
        @Override public void tick() {
            // Running-only selector ticks skip continuation, including the seventh strike frame.
            if(!canContinueToUse()) {stop();return;}
            age++;
            if(fall>0) {
                if(++fall==7) {
                    entityData.set(POSE,CLAMP);
                    playSound(BigFaunaCall.SHOEBILL_SNAP.event(),.25F,1);
                    if(fish.distanceToSqr(mark)<1.15&&inReach(fish.position().subtract(position()))&&livePool(fish))
                        RiverHunt.bite(Shoebill.this,fish);
                }
                return;
            }
            if(age<36)return;
            var delta=fish.position().subtract(position());
            boolean close=inReach(delta);
            if(!close&&age%6!=0)return;
            if(!livePool(fish)) {stop();return;}
            if(close&&hasLineOfSight(fish)) {
                mark=fish.position();
                face(delta);
                fall=1;
                entityData.set(POSE,FALL);
            } else if(age%6==0) {
                var to=delta.multiply(1,0,1).normalize();
                var target=position().add(to.scale(1.06));
                if(PoolLife.water(level(),net.minecraft.core.BlockPos.containing(target.x,fish.getY(),target.z)))
                    fish.getNavigation().moveTo(target.x,fish.getY(),target.z,.9);
            }
        }
    }
}
