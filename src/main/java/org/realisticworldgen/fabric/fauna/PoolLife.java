package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.RiverCurrentRuntime;
import org.realisticworldgen.planet.RiverFlowLaw;

/** The stock pass supplies the first wet block under the sky. Check depth without a bed scan. */
abstract class PoolLife extends WaterAnimal {
    enum Pool { BAY,RIVER,STILL }
    static final Pool BAY=Pool.BAY,RIVER=Pool.RIVER,STILL=Pool.STILL;
    PoolLife(EntityType<? extends PoolLife> type,Level level) {super(type,level);}
    static boolean water(LevelAccessor level,BlockPos pos) {
        return level.hasChunkAt(pos)&&level.getFluidState(pos).is(FluidTags.WATER)
                &&level.getBlockState(pos).getCollisionShape(level,pos).isEmpty();
    }
    private static boolean surface(LevelAccessor level,BlockPos pos) {
        return water(level,pos)&&level.getBlockState(pos.above()).isAir();
    }
    private static boolean fits(LevelAccessor level,BlockPos pos,Pool pool) {
        return switch(pool) {
            case BAY -> !water(level,pos.below(5));
            case RIVER -> water(level,pos.below())&&!water(level,pos.below(8));
            case STILL -> water(level,pos.below())&&still(level,pos);
        };
    }
    static boolean habitat(LevelAccessor level,BlockPos pos,Pool pool) {
        if(!surface(level,pos))return false;
        var planet=MobSpawns.planet(level);
        if(planet==null)return false;
        int x=pos.getX(),z=pos.getZ();
        boolean suitable=switch(pool) {
            case BAY -> MobSpawns.freshMarginColumn(planet,x,z);
            case RIVER -> RiverHunt.channel(planet,x,z);
            case STILL -> RiverHunt.margin(planet,x,z);
        };
        return suitable&&fits(level,pos,pool);
    }
    static boolean vanillaSite(LevelAccessor level,BlockPos pos,Pool pool) {
        if(!surface(level,pos))return false;
        // Vanilla fluid flow reads neighboring columns. Never load a chunk to test a lungfish site.
        if(pool==STILL&&!level.hasChunksAt(pos.getX()-1,pos.getZ()-1,pos.getX()+1,pos.getZ()+1))return false;
        return fits(level,pos,pool);
    }
    static Vec3 cap(Vec3 v,double max) {
        return v.lengthSqr()>max*max?v.normalize().scale(max):v;
    }
    static boolean still(LevelAccessor level,BlockPos pos) {
        var fluid=level.getFluidState(pos);
        if(!fluid.is(FluidTags.WATER)||!fluid.isSource())return false;
        // The fluid hook returns a unit direction, even in almost stationary backwaters.
        var current=RiverCurrentRuntime.velocity(level,pos);
        if(current==null)return fluid.getFlow(level,pos).lengthSqr()<.001;
        return current.length()<RiverFlowLaw.SpeedClass.SLOW.min;
    }
    static AttributeSupplier.Builder poolAttributes(double health) {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,health).add(Attributes.MOVEMENT_SPEED,.12);
    }
    @Override public boolean canBreatheUnderwater() {return true;}
    @Override protected float getSoundVolume() {return .22F;}
    final void turn(Vec3 delta) {
        if(delta.horizontalDistanceSqr()<1E-5)return;
        setYRot((float)(Mth.atan2(delta.z,delta.x)*Mth.RAD_TO_DEG)-90);
        setYHeadRot(getYRot());
        setYBodyRot(getYRot());
    }
    final boolean swimming() {return isInWater()&&!isNoAi()&&!isPassenger()&&!isLeashed();}
}
