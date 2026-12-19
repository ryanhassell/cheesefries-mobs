package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.BlockTags;
import org.realisticworldgen.fabric.CliffGrazer;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** Desert bighorn sheep forage below the alpine crags. Salt changes visits, never spawn eligibility. */
public final class Bighorn extends CliffGrazer {
    public Bighorn(EntityType<? extends Bighorn> type,Level level) {super(type,level);}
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
