package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** Probes soft banks by touch. A worm pulled out of the soil is a mouthful, never a loose item. */
public final class StarMole extends PathfinderMob {
    private static final EntityDataAccessor<Integer> STEP=SynchedEntityData.defineId(StarMole.class,EntityDataSerializers.INT);
    public static final int WALK=0,TOUCH=1,RAKE=2,FEED=3,PULL=4;
    public float feel,feelO,dig,digO,pull,pullO;
    public StarMole(EntityType<? extends StarMole> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6).add(Attributes.MOVEMENT_SPEED,.201)
                .add(Attributes.STEP_HEIGHT,1);
    }
    public static boolean marsh(PlanetModel p,int x,int z) {
        return MobSpawns.freshMarginColumn(p,x,z)&&MobSpawns.thermal(p,x,z)<.57;
    }
    static boolean bank(LevelAccessor level,BlockPos at) {
        var p=MobSpawns.planet(level);
        if(p==null||!level.hasChunkAt(at)||!level.getBlockState(at).isAir())return false;
        boolean underground=!level.canSeeSky(at)&&at.getY()<p.column(at.getX(),at.getZ()).height()-4;
        if(!underground&&!marsh(p,at.getX(),at.getZ()))return false;
        return soft(level.getBlockState(at.below()))&&waterNear(level,at.below())!=null;
    }
    private static boolean soft(BlockState soil) {
        return soil.is(Blocks.MUD)||soil.is(Blocks.DIRT)||soil.is(Blocks.CLAY)||soil.is(Blocks.GRASS_BLOCK)
                ||soil.is(Blocks.ROOTED_DIRT)||soil.is(Blocks.MUDDY_MANGROVE_ROOTS);
    }
    private static boolean openWater(LevelAccessor level,BlockPos p) {
        return level.hasChunkAt(p)&&level.getFluidState(p).is(FluidTags.WATER)&&level.getBlockState(p.above()).isAir();
    }
    private static BlockPos waterNear(LevelAccessor level,BlockPos floor) {
        for(var p:BlockPos.withinManhattan(floor,3))
            if(Math.abs(p.getY()-floor.getY())<=1&&openWater(level,p))return p.immutable();
        return null;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STEP,WALK);
    }
    public int action() {return entityData.get(STEP);}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.35));
        goalSelector.addGoal(2,new Probe());
        goalSelector.addGoal(5,new WaterAvoidingRandomStrollGoal(this,.89,68));
        goalSelector.addGoal(6,new RandomLookAroundGoal(this));
    }
    @Override protected float getSoundVolume() {return .12F;}
    @Override public int getAmbientSoundInterval() {return 330;}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.STAR_NOSED_MOLE_SNUFFLE.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.STAR_NOSED_MOLE_SQUEAK.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            feelO=feel;
            digO=dig;
            pullO=pull;
            int phase=action();
            feel=Mth.approach(feel,phase==TOUCH?1:0,.22F);
            dig=Mth.approach(dig,phase==RAKE?1:0,.21F);
            pull=Mth.approach(pull,phase==PULL?1:0,.2F);
        }
    }
    private final class Probe extends Goal {
        private int ready,deadline,time;
        private BlockPos bed,pool;
        private Earthworm worm;
        private Vec3 bite;
        Probe() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private boolean free() {
            return isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&!isInWater()&&!isOnFire()&&hurtTime==0;
        }
        private boolean exposed(Earthworm w) {
            return w.level()==level()&&!w.isPassenger()&&!w.isInWater()&&!w.onWall()&&!w.hasCustomName()
                    &&w.takeableBy(StarMole.this);
        }
        // Only a short, level bank. Check both sides of diagonal corners before committing a step.
        private boolean approach(Vec3 target) {
            if(!onGround()||mayBeLeashed()||Math.abs(target.y-getY())>.16
                    ||target.subtract(position()).horizontalDistanceSqr()>4)return false;
            var at=BlockPos.containing(target);
            for(var p:BlockPos.betweenClosed(new BlockPos(getBlockX(),at.getY(),getBlockZ()),at)) {
                if(!level().hasChunkAt(p)||!level().getWorldBorder().isWithinBounds(p)
                        ||!level().getBlockState(p).isAir()||!soft(level().getBlockState(p.below())))return false;
            }
            return true;
        }
        private void surfacedWorm() {
            double best=Double.MAX_VALUE;
            for(var w:level().getEntitiesOfClass(Earthworm.class,getBoundingBox().inflate(2,.2,2))) {
                double d=distanceToSqr(w);
                if(d>=best||!exposed(w)||!approach(w.position()))continue;
                var floor=w.blockPosition().below();
                var water=floor.equals(bed)?pool:waterNear(level(),floor);
                if(water==null)continue;
                bed=floor;
                pool=water;
                worm=w;
                bite=w.position();
                best=d;
            }
        }
        @Override public boolean canUse() {
            if(tickCount<ready||level().isClientSide()||!onGround()||!free()||!level().hasChunkAt(blockPosition()))return false;
            ready=tickCount+72;
            // getOnPos can still name the old support immediately after a transfer.
            var here=BlockPos.containing(getX(),getY()-.01,getZ());
            for(var p:BlockPos.withinManhattan(here,5)) {
                if(Math.abs(p.getY()-here.getY())>1||!level().hasChunkAt(p)
                        ||!level().getBlockState(p.above()).isAir()||!soft(level().getBlockState(p)))continue;
                pool=waterNear(level(),p);
                if(pool==null)continue;
                bed=p.immutable();
                if(!mayBeLeashed())surfacedWorm();
                return true;
            }
            return false;
        }
        @Override public void start() {
            navigation.stop();
            deadline=tickCount+(bite==null?168:80);
            time=0;
        }
        private int feedAt() {return bite==null?45:23;}
        @Override public boolean canContinueToUse() {
            return bed!=null&&pool!=null&&tickCount<deadline&&time<feedAt()+20&&free()
                    &&bed.distToCenterSqr(position())<=36&&level().hasChunkAt(bed)
                    &&(worm==null||exposed(worm)&&bite.equals(worm.position()));
        }
        private boolean checkBank() {
            if(bite==null) {
                if(!level().getBlockState(bed.above()).isAir()||!soft(level().getBlockState(bed)))return false;
            } else if(!approach(bite))return false;
            // A second search is needed only when the water contact changes.
            if(!openWater(level(),pool)) {
                pool=waterNear(level(),bed);
                if(pool==null)return false;
            }
            return true;
        }
        @Override public void stop() {
            if(bed==null)return;
            entityData.set(STEP,WALK);
            navigation.stop();
            var move=getMoveControl();
            if(bite!=null&&move.hasWanted()&&move.getSpeedModifier()==.68
                    &&move.getWantedX()==bite.x&&move.getWantedZ()==bite.z)
                move.setWait();
            ready=tickCount+(time>=65||bite!=null&&worm==null?426+random.nextInt(272):54);
            bed=pool=null;
            worm=null;
            bite=null;
        }
        @Override public void tick() {
            // An every-tick update may arrive before selector cleanup or after another hunter took the worm.
            if(!canContinueToUse()||!checkBank()) {stop();return;}
            if(bite!=null) {
                var delta=bite.subtract(position());
                if(delta.horizontalDistanceSqr()>.30*.30) {
                    if(time>0) {stop();return;}
                    getMoveControl().setWantedPosition(bite.x,getY(),bite.z,.68);
                    return;
                }
                if(delta.horizontalDistanceSqr()>.0001) {
                    setYRot((float)(Mth.atan2(delta.z,delta.x)*Mth.RAD_TO_DEG)-90);
                    setYBodyRot(getYRot());
                    setYHeadRot(getYRot());
                }
            } else {
                var goal=Vec3.atBottomCenterOf(bed.above());
                if(position().distanceToSqr(goal)>.44) {
                    if(time!=0) {stop();return;}
                    if(navigation.isDone()||tickCount%14==0)navigation.moveTo(goal.x,goal.y,goal.z,.94);
                    if(position().distanceToSqr(goal)<2.8)getMoveControl().setWantedPosition(goal.x,goal.y,goal.z,.88);
                    return;
                }
            }
            navigation.stop();
            time++;
            if(time==1) {
                entityData.set(STEP,TOUCH);
                playSound(BigFaunaCall.STAR_NOSED_MOLE_SNUFFLE.event(),.13F,1);
            } else if(time==(bite==null?23:13)) {
                entityData.set(STEP,bite==null?RAKE:PULL);
                playSound(BigFaunaCall.STAR_NOSED_MOLE_RAKE.event(),.15F,1);
            } else if(time==feedAt()) {
                if(worm!=null) {
                    FoodWeb.ate(StarMole.this,worm);
                    worm.taken(StarMole.this);
                    worm=null;
                }
                entityData.set(STEP,FEED);
            } else if(time==feedAt()+19)heal(2);
        }
    }
}
