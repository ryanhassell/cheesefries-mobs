package org.realisticworldgen.fabric.fauna;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A low branch is both a lookout and a launch point. Commit to a spot in the water, never home in midair. */
public final class Jaguar extends PathfinderMob {
    private static final EntityDataAccessor<Integer> WORK=SynchedEntityData.defineId(Jaguar.class,EntityDataSerializers.INT);
    public static final int WALK=0,SPRING=1,WATCH=2,DIVE=3,SWIM=4;
    public float crouch,crouchO,stretch,stretchO,paddle,paddleO;
    public Jaguar(EntityType<? extends Jaguar> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,30).add(Attributes.MOVEMENT_SPEED,.293)
                .add(Attributes.FALL_DAMAGE_MULTIPLIER,.22);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,WALK);
    }
    public int work() {return entityData.get(WORK);}
    @Override protected float getSoundVolume() {return .26F;}
    @Override public int getAmbientSoundInterval() {return 590;}
    @Override protected SoundEvent getAmbientSound() {return work()==WALK?BigFaunaCall.JAGUAR_SAW.event():null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.JAGUAR_SNARL.event();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new Fish());
        goalSelector.addGoal(2,new FloatGoal(this));
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.91,130));
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            crouchO=crouch;stretchO=stretch;paddleO=paddle;
            crouch=Mth.approach(crouch,work()==WATCH?1:0,.105F);
            stretch=Mth.approach(stretch,work()==DIVE?1:work()==SPRING?.64F:0,.236F);
            paddle=Mth.approach(paddle,isInWater()?1:0,.16F);
        }
    }
    private void face(Vec3 delta) {
        setYRot((float)(Mth.atan2(delta.z,delta.x)*Mth.RAD_TO_DEG)-90);
        setYHeadRot(getYRot());
        setYBodyRot(getYRot());
    }
    private boolean wild(AbstractFish fish) {
        return fish.isAlive()&&fish.level()==level()&&!fish.fromBucket()&&!fish.hasCustomName()
                &&!fish.isPersistenceRequired()&&!fish.isLeashed()&&!fish.isPassenger()&&fish.isInWater();
    }
    private boolean shallows(AbstractFish fish) {
        if(!wild(fish))return false;
        var p=fish.blockPosition();
        return !level().getFluidState(p.above()).is(FluidTags.WATER)
                &&(level().getBlockState(p.below()).isSolid()||level().getBlockState(p.below(2)).isSolid());
    }
    private boolean branch(BlockPos log) {
        if(!CanopyMob.wood(level(),log)||!level().getBlockState(log.above()).isAir())return false;
        for(var side:Direction.Plane.HORIZONTAL)if(CanopyMob.wood(level(),log.relative(side)))return true;
        return false;
    }
    private final class Fish extends Goal {
        private AbstractFish quarry;
        private BlockPos log;
        private int ready,ticks;
        Fish() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean lane(Vec3 start,Vec3 delta) {
            for(int i=1;i<=12;i++) {
                double t=i/12.0;
                var p=start.add(delta.x*t,delta.y*t*t+1.6*t*(1-t),delta.z*t);
                if(!level().hasChunkAt(BlockPos.containing(p))
                        ||!level().noCollision(Jaguar.this,getBoundingBox().move(p.subtract(position()))))return false;
            }
            return true;
        }
        private boolean inRange(Vec3 perch,AbstractFish fish) {
            var delta=fish.position().subtract(perch);
            return delta.y<-.92&&delta.y>=-4.9&&delta.horizontalDistanceSqr()>=2.25
                    &&delta.horizontalDistanceSqr()<24&&lane(perch,delta.add(0,.12,0));
        }
        private boolean ambush(BlockPos trunk) {
            Vec3 perch=Vec3.atBottomCenterOf(trunk.above());
            if(!branch(trunk)||!inRange(perch,quarry))return false;
            log=trunk.immutable();
            return true;
        }
        @Override public boolean canUse() {
            if(!onGround()||isInWater()||isLeashed()||isPassenger()||tickCount<ready)return false;
            ready=tickCount+36;
            quarry=level().getEntitiesOfClass(AbstractFish.class,getBoundingBox().inflate(10,5,10),Jaguar.this::shallows)
                    .stream().min(Comparator.comparingDouble(p->distanceToSqr(p))).orElse(null);
            if(quarry==null)return false;
            if(ambush(blockPosition().below()))return true;
            // Rise beside an overhanging limb, then pull onto its lip.
            for(var trial:BlockPos.withinManhattan(blockPosition().above(),5)) {
                int high=trial.getY()+1-getBlockY();
                if(high<1||high>3||!CanopyMob.wood(level(),trial))continue;
                Vec3 perch=Vec3.atBottomCenterOf(trial.above());
                var lift=position().add(0,high+.15,0);
                var across=perch.subtract(lift);
                if(across.horizontalDistanceSqr()>6.5||!lane(position(),lift.subtract(position()))
                        ||!lane(lift,across)||!ambush(trial))continue;
                return true;
            }
            return false;
        }
        private void act(int next) {ticks=0;entityData.set(WORK,next);}
        @Override public void start() {
            navigation.stop();
            act(blockPosition().below().equals(log)?WATCH:SPRING);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            if(isPassenger()||isLeashed())return false;
            return switch(work()) {
                case SPRING -> ticks<29&&branch(log)&&wild(quarry);
                case WATCH -> ticks<60&&branch(log)&&shallows(quarry)&&blockPosition().below().equals(log);
                case DIVE -> ticks<27;
                case SWIM -> ticks<17&&isInWater();
                default -> false;
            };
        }
        @Override public void stop() {act(WALK);quarry=null;ready=tickCount+165;}
        @Override public void tick() {
            ticks++;
            if(work()==SPRING) {
                var delta=Vec3.atBottomCenterOf(log.above()).subtract(position());
                face(delta);
                if(ticks==1)setDeltaMovement(0,.83,0);
                else if(delta.y<-.04) {
                    var flat=delta.multiply(1,0,1);
                    setDeltaMovement(flat.normalize().scale(Math.min(.33,flat.length())).add(0,getDeltaMovement().y,0));
                }
                if(onGround()&&ticks>2)act(blockPosition().below().equals(log)?WATCH:WALK);
            } else if(work()==WATCH) {
                Vec3 delta=quarry.position().subtract(position());
                face(delta);
                getLookControl().setLookAt(quarry,35,35);
                if(ticks<35||!hasLineOfSight(quarry)||!inRange(position(),quarry))return;
                double flight=Math.sqrt(-delta.y/.04)+1;
                double reach=1+.546*(1-Math.pow(.91,flight-1))/.09;
                act(DIVE);
                setDeltaMovement(delta.x/reach,.065,delta.z/reach);
                needsSync=true;
            } else if(work()==DIVE) {
                if(isInWater()) {
                    act(SWIM);
                    playSound(BigFaunaCall.JAGUAR_SPLASH.event(),.28F,1);
                    if(shallows(quarry)&&distanceToSqr(quarry)<2.25&&hasLineOfSight(quarry)
                            &&level() instanceof ServerLevel server
                            &&quarry.hurtServer(server,damageSources().mobAttack(Jaguar.this),7)&&!quarry.isAlive())heal(3);
                } else if(onGround()&&ticks>2)act(WALK);
            } else if(work()==SWIM)setDeltaMovement(getDeltaMovement().multiply(.70,0,.70).add(0,.073,0));
        }
    }
}
