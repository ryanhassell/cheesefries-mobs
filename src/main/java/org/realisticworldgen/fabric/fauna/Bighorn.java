package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.tags.BlockTags;
import org.realisticworldgen.fabric.CliffGrazer;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** Desert bighorn sheep forage below the alpine crags. Salt changes visits, never spawn eligibility. */
public final class Bighorn extends CliffGrazer implements MobBehaviour.Busy, ShinyCharm.LocalHost {
    private boolean restoredLocalCoat;
    @Override public boolean restoredLocalCoat() {return restoredLocalCoat;}

    private static final EntityDataAccessor<Long> CROP_START=SynchedEntityData.defineId(Bighorn.class,EntityDataSerializers.LONG);
    public static final int CROP_TICKS=56;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private BlockPos feedingAt,tuft;
    private boolean tried;

    public Bighorn(EntityType<? extends Bighorn> type,Level level) {super(type,level);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(CROP_START,-1L);
    }
    @Override public MobBehaviour.Doing doing() {return doing;}
    // NeedGoals.Forage and Drink both signal BROWSE on arrival, after setting their look target.
    @Override public void setDoing(MobBehaviour.Doing activity) {
        doing=activity;
        if(activity==MobBehaviour.Doing.BROWSE) {
            feedingAt=BlockPos.containing(getLookControl().getWantedPosition());
        } else {
            feedingAt=null;
            tried=false;
            stopCrop();
        }
    }
    @Override public void setDoingPhase(float phase) {} // The needs goals send no phase.
    public float cropTicks(float partial) {
        long start=entityData.get(CROP_START);
        if(start<0)return -1;
        float elapsed=level().getGameTime()-start+partial;
        return elapsed>=CROP_TICKS?-1:Math.max(0,elapsed);
    }
    @Override public void aiStep() {
        super.aiStep();
        if(!level().isClientSide())checkCrop();
    }
    void checkCrop() {
        var target=feedingAt;
        feedingAt=null; // No fresh arrival this tick means the animal has moved off the food.
        if(tuft!=null) {
            if(!tuft.equals(target)||cropTicks(0)<0||!BighornGraze.canReach(this,tuft))stopCrop();
        } else if(!tried&&target!=null&&BighornGraze.canReach(this,target)) {
            tuft=target;
            tried=true;
            entityData.set(CROP_START,level().getGameTime());
        }
    }
    private void stopCrop() {
        tuft=null;
        entityData.set(CROP_START,-1L);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        restoredLocalCoat=true;
        super.readAdditionalSaveData(input);
        setDoing(MobBehaviour.Doing.IDLE);
    }
    @Override protected boolean visitsInBands() {return true;}
    @Override public float getVoicePitch() {return super.getVoicePitch()*(isBaby()?1.22F:.87F);}
    @Override protected float getSoundVolume() {return .48F;}

    public static boolean habitat(PlanetModel world,int x,int z) {
        return MobSpawns.sunRockColumn(world,x,z)&&world.relief(world.grid.cellAt(x,z))>=75
                &&!MobSpawns.cragColumn(world,x,z);
    }

    static boolean ground(LevelAccessor level,BlockPos pos) {
        var world=MobSpawns.planet(level);
        if(world==null||!level.canSeeSky(pos)||!level.getBlockState(pos).isAir()
                ||!level.getBlockState(pos.above()).isAir()||MobSpawns.onCrag(level,pos)) return false;
        var state=level.getBlockState(pos.below());
        return (state.is(BlockTags.BASE_STONE_OVERWORLD)||state.is(BlockTags.TERRACOTTA)
                ||state.is(Blocks.SANDSTONE)||state.is(Blocks.RED_SANDSTONE)
                ||state.is(BlockTags.MINEABLE_WITH_PICKAXE)&&state.isSolid())
                &&habitat(world,pos.getX(),pos.getZ());
    }
    @Override protected void dropCustomDeathLoot(net.minecraft.server.level.ServerLevel level,
            net.minecraft.world.damagesource.DamageSource source,boolean killedByPlayer) {
        super.dropCustomDeathLoot(level,source,killedByPlayer);
        if(!isBaby()&&male()) spawnAtLocation(level,BighornContent.HORN);
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
                                                EntitySpawnReason reason,SpawnGroupData group) {
        boolean follower=group!=null;
        var result=super.finalizeSpawn(level,difficulty,reason,group);
        if(reason==EntitySpawnReason.NATURAL) {
            float phase=BirdSeason.phase(level(),blockPosition());
            setBaby(follower&&Math.abs(phase-.25F)<.125F&&random.nextInt(4)==0);
        }
        return result;
    }
}
