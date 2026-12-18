package org.realisticworldgen.fabric.fauna;

import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** Broad climate check followed by a local water check on already loaded banks. */
public final class RiverHunt {
    private RiverHunt() {}
    public static boolean margin(PlanetModel planet,int x,int z) {
        return MobSpawns.freshMarginColumn(planet,x,z)&&CrocodileContent.warmBand(MobSpawns.thermal(planet,x,z));
    }
    public static boolean channel(PlanetModel planet,int x,int z) {
        return margin(planet,x,z)&&Double.isFinite(planet.column(x,z).riverWater());
    }
    static boolean bank(LevelAccessor level,BlockPos pos,boolean river) {
        var planet=MobSpawns.planet(level);
        if(planet==null||!(river?channel(planet,pos.getX(),pos.getZ()):margin(planet,pos.getX(),pos.getZ()))
                ||!level.getBlockState(pos).isAir()||!level.getBlockState(pos.below()).isSolid())return false;
        for(var cell:BlockPos.withinManhattan(pos.below(),7)) {
            if(Math.abs(cell.getY()-pos.getY())>2||!level.hasChunkAt(cell))continue;
            if(level.getFluidState(cell).is(FluidTags.WATER)&&level.getBlockState(cell.above()).isAir()
                    &&(!river||level.getFluidState(cell.below()).is(FluidTags.WATER)))return true;
        }
        return false;
    }
    static boolean wild(Mob hunter,AbstractFish fish) {
        return fish!=null&&fish.isAlive()&&fish.level()==hunter.level()&&!fish.fromBucket()&&!fish.hasCustomName()
                &&!fish.isPersistenceRequired()&&!fish.isLeashed()&&!fish.isPassenger()&&fish.isInWater();
    }
    static AbstractFish nearest(Mob hunter,double range) {
        return hunter.level().getEntitiesOfClass(AbstractFish.class,hunter.getBoundingBox().inflate(range,1.65,range),
                f->wild(hunter,f)&&hunter.hasLineOfSight(f)).stream()
                .min(Comparator.comparingDouble(f->hunter.distanceToSqr(f))).orElse(null);
    }
    static void bite(Mob hunter,AbstractFish fish) {
        if(hunter.level() instanceof ServerLevel server&&wild(hunter,fish)&&hunter.hasLineOfSight(fish)
                &&fish.hurtServer(server,hunter.damageSources().mobAttack(hunter),6)&&!fish.isAlive())hunter.heal(2);
    }
}
