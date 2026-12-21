package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.List;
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
        return fish!=null&&fish.isAlive()&&fish.level()==level()&&!fish.fromBucket()&&!fish.hasCustomName()
                &&!fish.isPersistenceRequired()&&!fish.mayBeLeashed()&&!fish.isPassenger()&&fish.isInWater();
    }
    private boolean shallows(AbstractFish fish) {
        if(!wild(fish))return false;
        var p=fish.blockPosition();
        return level().isLoaded(p)&&level().isInWorldBounds(p.below(2))&&level().isInWorldBounds(p.above())
                &&level().getWorldBorder().isWithinBounds(p)&&level().getFluidState(p).is(FluidTags.WATER)
                &&!level().getFluidState(p.above()).is(FluidTags.WATER)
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
        private JaguarLookout lookout;
        private int ready,ticks,restUntil;
        Fish() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean lane(Vec3 start,Vec3 delta) {
            var swept=getBoundingBox().move(start.subtract(position())).expandTowards(delta);
            if(!level().hasChunksAt(Mth.floor(swept.minX),Mth.floor(swept.minZ),
                    Mth.floor(swept.maxX),Mth.floor(swept.maxZ)))return false;
            for(int i=1;i<=12;i++) {
                double t=i/12.0;
                var p=start.add(delta.x*t,delta.y*t*t+1.6*t*(1-t),delta.z*t);
                if(!level().getWorldBorder().isWithinBounds(BlockPos.containing(p))
                        ||!level().noCollision(Jaguar.this,getBoundingBox().move(p.subtract(position()))))return false;
            }
            return true;
        }
        private boolean inRange(Vec3 perch,AbstractFish fish) {
            var delta=fish.position().subtract(perch);
            return JaguarLookout.inReach(delta)&&lane(perch,delta.add(0,.12,0));
        }
        private boolean ambush(BlockPos trunk) {
            Vec3 perch=Vec3.atBottomCenterOf(trunk.above());
            if(!branch(trunk)||!inRange(perch,quarry))return false;
            log=trunk.immutable();
            return true;
        }
        private boolean free() {
            return isAlive()&&!isNoAi()&&!mayBeLeashed()&&!isPassenger()&&!isVehicle()
                    &&hurtTime==0&&!isOnFire()&&!isInLava();
        }
        // Keep the closest fish as a possible target from a different branch. From the current one,
        // try at most two reachable candidates, even in a large school.
        private boolean choose(List<AbstractFish> fish,boolean perched) {
            AbstractFish first=null,second=null;
            double nearest=Double.MAX_VALUE,best=nearest,next=nearest;
            quarry=null;
            for(var f:fish) {
                double d=distanceToSqr(f);
                if((d>=nearest&&(!perched||d>=next))||!shallows(f))continue;
                if(d<nearest) {nearest=d;quarry=f;}
                if(!perched||!JaguarLookout.inReach(f.position().subtract(position())))continue;
                if(d<best) {second=first;next=best;first=f;best=d;}
                else if(d<next) {second=f;next=d;}
            }
            if(first!=null&&inRange(position(),first))quarry=first;
            else if(second!=null&&inRange(position(),second))quarry=second;
            else return false;
            return true;
        }
        private boolean watchWater(BlockPos perch) {
            if(tickCount<restUntil||getDeltaMovement().horizontalDistanceSqr()>.0025)return false;
            for(var side:Direction.Plane.HORIZONTAL) {
                var column=perch.relative(side,3);
                for(int drop=1;drop<=3;drop++) {
                    var spot=new JaguarLookout(column.below(drop),side);
                    if(!spot.open(level()))continue;
                    var delta=Vec3.atCenterOf(spot.water()).subtract(position());
                    if(!JaguarLookout.inReach(delta)||!lane(position(),delta))continue;
                    lookout=spot;
                    log=perch;
                    return true;
                }
            }
            return false;
        }
        @Override public boolean canUse() {
            if(tickCount<ready||!onGround()||isInWater()||!free())return false;
            ready=tickCount+JaguarLookout.CHECK;
            var fish=level().getEntitiesOfClass(AbstractFish.class,getBoundingBox().inflate(10,5,10));
            var trunk=blockPosition().below();
            boolean perched=branch(trunk);
            if(choose(fish,perched)) {log=trunk;return true;}
            if(quarry==null)return fish.isEmpty()&&perched&&watchWater(trunk);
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
            if(log==null||!free()||lookout!=null&&!blockPosition().below().equals(log)) {stop();return;}
            navigation.stop();
            act(blockPosition().below().equals(log)?WATCH:SPRING);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            if(log==null||!free())return false;
            return switch(work()) {
                case SPRING -> ticks<29&&log.closerThan(blockPosition(),6)&&branch(log)&&wild(quarry)
                        &&level().isLoaded(quarry.blockPosition())&&distanceToSqr(quarry)<256;
                case WATCH -> onGround()&&!isInWater()&&blockPosition().below().equals(log)&&branch(log)
                        &&(lookout==null?ticks<60&&distanceToSqr(quarry)<256&&shallows(quarry)
                                :ticks<JaguarLookout.WAIT&&lookout.open(level()));
                case DIVE -> ticks<27;
                case SWIM -> ticks<17&&isInWater();
                default -> false;
            };
        }
        @Override public void stop() {
            if(log==null)return;
            if(lookout!=null)restUntil=tickCount+165;
            else ready=tickCount+165;
            act(WALK);
            log=null;
            quarry=null;
            lookout=null;
        }
        private void waitForFish() {
            if(ticks>=JaguarLookout.WAIT) {stop();return;}
            var point=lookout.focus(ticks);
            if(ticks==1)face(point.subtract(position()));
            getLookControl().setLookAt(point.x,point.y,point.z,8,8);
            if(ticks%JaguarLookout.CHECK!=0)return;
            ready=tickCount+JaguarLookout.CHECK;
            var fish=level().getEntitiesOfClass(AbstractFish.class,getBoundingBox().inflate(5));
            if(choose(fish,true)) {
                lookout=null;
                ticks=0; // A passing fish earns the full observation period before launch.
            } else if(!fish.isEmpty()||!lane(position(),Vec3.atCenterOf(lookout.water()).subtract(position())))stop();
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            ticks++;
            if(lookout!=null) {waitForFish();return;}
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
                if(ticks<35||!inRange(position(),quarry)||!hasLineOfSight(quarry))return;
                double flight=Math.sqrt(-delta.y/.04)+1;
                double reach=1+.546*(1-Math.pow(.91,flight-1))/.09;
                act(DIVE);
                setDeltaMovement(delta.x/reach,.065,delta.z/reach);
                needsSync=true;
            } else if(work()==DIVE) {
                if(isInWater()) {
                    act(SWIM);
                    playSound(BigFaunaCall.JAGUAR_SPLASH.event(),.28F,1);
                    if(distanceToSqr(quarry)<2.25&&shallows(quarry)&&hasLineOfSight(quarry)
                            &&level() instanceof ServerLevel server
                            &&quarry.hurtServer(server,damageSources().mobAttack(Jaguar.this),7)&&!quarry.isAlive())heal(3);
                } else if(onGround()&&ticks>2)act(WALK);
            } else if(work()==SWIM)setDeltaMovement(getDeltaMovement().multiply(.70,0,.70).add(0,.073,0));
        }
    }
}
