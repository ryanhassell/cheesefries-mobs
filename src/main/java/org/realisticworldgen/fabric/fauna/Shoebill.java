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
        @Override public boolean canUse() {
            if(tickCount<next||!onGround()||isPassenger()||isLeashed())return false;
            next=tickCount+18;
            fish=RiverHunt.nearest(Shoebill.this,4);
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
            return !isPassenger()&&!isLeashed()&&distanceToSqr(feet)<.36&&age<190&&fall<16
                    &&(fall>0||RiverHunt.wild(Shoebill.this,fish)&&distanceToSqr(fish)<36);
        }
        @Override public void stop() {
            entityData.set(POSE,FREE);
            next=tickCount+(fall>0?420:45);
            fish=null;
        }
        @Override public void tick() {
            age++;
            if(fall>0) {
                if(++fall==7) {
                    entityData.set(POSE,CLAMP);
                    playSound(BigFaunaCall.SHOEBILL_SNAP.event(),.25F,1);
                    if(fish.distanceToSqr(mark)<1.15)RiverHunt.bite(Shoebill.this,fish);
                }
                return;
            }
            if(age<36)return;
            var delta=fish.position().subtract(position());
            if(delta.horizontalDistanceSqr()<1.93&&Math.abs(delta.y)<1.12&&hasLineOfSight(fish)) {
                mark=fish.position();
                face(delta);
                fall=1;
                entityData.set(POSE,FALL);
            } else if(age%6==0) {
                var to=delta.multiply(1,0,1).normalize();
                var target=position().add(to.scale(1.06));
                if(level().getFluidState(net.minecraft.core.BlockPos.containing(target.x,fish.getY(),target.z))
                        .is(net.minecraft.tags.FluidTags.WATER))fish.getNavigation().moveTo(target.x,fish.getY(),target.z,.9);
            }
        }
    }
}
