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
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** Probes soft banks by touch. A worm pulled out of the soil is a mouthful, never a loose item. */
public final class StarMole extends PathfinderMob {
    private static final EntityDataAccessor<Integer> STEP=SynchedEntityData.defineId(StarMole.class,EntityDataSerializers.INT);
    public static final int WALK=0,TOUCH=1,RAKE=2,FEED=3;
    public float feel,feelO,dig,digO;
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
        if(p==null||!level.getBlockState(at).isAir())return false;
        boolean underground=!level.canSeeSky(at)&&at.getY()<p.column(at.getX(),at.getZ()).height()-4;
        if(!underground&&!marsh(p,at.getX(),at.getZ()))return false;
        return wetSoil(level,at.below());
    }
    private static boolean wetSoil(LevelAccessor level,BlockPos floor) {
        if(!level.hasChunkAt(floor))return false;
        var soil=level.getBlockState(floor);
        if(!(soil.is(Blocks.MUD)||soil.is(Blocks.DIRT)||soil.is(Blocks.CLAY)||soil.is(Blocks.GRASS_BLOCK)
                ||soil.is(Blocks.ROOTED_DIRT)||soil.is(Blocks.MUDDY_MANGROVE_ROOTS)))return false;
        for(var p:BlockPos.withinManhattan(floor,3)) {
            if(Math.abs(p.getY()-floor.getY())>1||!level.hasChunkAt(p))continue;
            if(level.getFluidState(p).is(FluidTags.WATER)&&level.getBlockState(p.above()).isAir())return true;
        }
        return false;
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
            feel=Mth.approach(feel,action()==TOUCH?1:0,.22F);
            dig=Mth.approach(dig,action()==RAKE?1:0,.21F);
        }
    }
    private final class Probe extends Goal {
        private int ready,deadline,time;
        private BlockPos bed;
        Probe() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canUse() {
            if(tickCount<ready||!onGround()||isPassenger()||isInWater())return false;
            ready=tickCount+72;
            for(var p:BlockPos.withinManhattan(getOnPos(),5)) {
                if(!level().hasChunkAt(p)||Math.abs(p.getY()-getOnPos().getY())>1
                        ||!level().getBlockState(p.above()).isAir())continue;
                if(wetSoil(level(),p)) {bed=p.immutable();return true;}
            }
            return false;
        }
        @Override public void start() {
            navigation.stop();
            deadline=tickCount+168;
            time=0;
        }
        @Override public boolean canContinueToUse() {
            return tickCount<deadline&&time<65&&!isPassenger()&&!isInWater()&&level().hasChunkAt(bed)
                    &&level().getBlockState(bed.above()).isAir()&&wetSoil(level(),bed);
        }
        @Override public void stop() {
            entityData.set(STEP,WALK);
            navigation.stop();
            ready=tickCount+(time>=65?426+random.nextInt(272):54);
        }
        @Override public void tick() {
            var goal=Vec3.atBottomCenterOf(bed.above());
            if(position().distanceToSqr(goal)>.44) {
                if(time!=0) {deadline=tickCount;return;}
                if(navigation.isDone()||tickCount%14==0)navigation.moveTo(goal.x,goal.y,goal.z,.94);
                if(position().distanceToSqr(goal)<2.8)getMoveControl().setWantedPosition(goal.x,goal.y,goal.z,.88);
                return;
            }
            navigation.stop();
            time++;
            if(time==1) {
                entityData.set(STEP,TOUCH);
                playSound(BigFaunaCall.STAR_NOSED_MOLE_SNUFFLE.event(),.13F,1);
            } else if(time==23) {
                entityData.set(STEP,RAKE);
                playSound(BigFaunaCall.STAR_NOSED_MOLE_RAKE.event(),.15F,1);
            } else if(time==45)entityData.set(STEP,FEED);
            else if(time==64&&wetSoil(level(),bed))heal(2);
        }
    }
}
