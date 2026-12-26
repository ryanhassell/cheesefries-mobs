package org.realisticworldgen.fabric.fauna;

import java.util.ArrayList;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.animal.fish.Salmon;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.SalmonRun;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** A perched dipper notices the water stirring over newly worked spawning gravel.
 * No visit to the bed: a guarding salmon keeps its place and all of its eggs. */
final class DipperRedd {
    private DipperRedd() {}

    static final int RANGE=12,LIMIT=4,INTERVAL=60,REST=600;

    static boolean due(int tick,int id,int after) {
        return tick>=after&&(tick+id)%INTERVAL==0;
    }

    static Vec3 find(ServerLevel river,Vec3 eye) {
        if(MobSpawns.planet(river)==null)return null;
        var fish=new ArrayList<Salmon>(LIMIT);
        river.getEntities(EntityTypeTest.forClass(Salmon.class),AABB.ofSize(eye,2*RANGE,12,2*RANGE),
                s->s.isAlive()&&s.isInWater()&&!s.isInvisible()&&!s.isNoAi()&&!s.fromBucket()
                        &&!s.isPassenger()&&!s.isVehicle()&&!s.entityTags().contains(SalmonRun.FRY_TAG)
                        &&eye.distanceToSqr(s.position())<=RANGE*RANGE,fish,LIMIT);
        for(var salmon:fish) {
            // running() alone indicates a run reach, not that eggs have actually been laid.
            if(!SalmonRun.running(salmon))continue;
            var wake=inspect(river,eye,salmon.blockPosition(),TroutRoeDrift::fresh,DipperRedd::pit);
            if(wake!=null)return wake;
        }
        return null;
    }

    // A placed redd defaults to a fresh tail. A salmon also cuts a distinct pit.
    // Like TroutRoeDrift, use saved properties so Wildlife needs no ReddBlock class.
    private static boolean pit(BlockState tail,BlockState other) {
        if(!other.is(tail.getBlock())||!other.getValueOrElse(BlockStateProperties.WATERLOGGED,false))return false;
        for(var key:other.getProperties())if(key.getName().equals("part")
                &&other.getValue(key) instanceof StringRepresentable part)return part.getSerializedName().equals("pit");
        return false;
    }

    // The first mound cell can be level with the pit or one step below it on sloping gravel.
    private static boolean paired(LevelReader river,BlockPos bed,BlockState tail,BiPredicate<BlockState,BlockState> pit) {
        for(var p:BlockPos.betweenClosed(bed.offset(-1,0,-1),bed.offset(1,1,1))) {
            if(p.getX()==bed.getX()&&p.getZ()==bed.getZ())continue;
            if(river.hasChunkAt(p)&&pit.test(tail,river.getBlockState(p)))return true;
        }
        return false;
    }

    static Vec3 inspect(LevelReader river,Vec3 eye,BlockPos fish,Predicate<BlockState> fresh,
                        BiPredicate<BlockState,BlockState> pit) {
        if(!river.hasChunkAt(fish)||!river.getBlockState(fish).is(Blocks.WATER))return null;
        for(var bed:BlockPos.betweenClosed(fish.offset(-1,-2,-1),fish.offset(1,-1,1))) {
            if(!river.hasChunkAt(bed))continue;
            var tail=river.getBlockState(bed);
            if(!fresh.test(tail)||!paired(river,bed,tail,pit))continue;
            var top=bed.above();
            var water=river.getBlockState(top);
            if(!water.is(Blocks.WATER))continue;
            var above=river.getBlockState(top.above());
            for(int i=1;i<Dipper.MOST_DEEP&&above.is(Blocks.WATER);i++) {
                top=top.above();
                water=above;
                above=river.getBlockState(top.above());
            }
            if(!above.isAir())continue;
            var wake=Vec3.atBottomCenterOf(top).add(0,water.getFluidState().getOwnHeight()+.025,0);
            if(eye.y<=wake.y||eye.distanceToSqr(wake)>RANGE*RANGE)continue;
            if(visible(river,eye,Vec3.atCenterOf(fish))&&visible(river,eye,Vec3.atCenterOf(bed.above())))return wake;
        }
        return null;
    }

    private static boolean visible(LevelReader river,Vec3 eye,Vec3 target) {
        return BlockGetter.traverseBlocks(eye,target,river,(level,p)->{
            if(!level.hasChunkAt(p))return false;
            var state=level.getBlockState(p);
            return state.isAir()||state.is(Blocks.WATER)?null:Boolean.FALSE;
        },level->true);
    }

    static float heading(Vec3 eye,Vec3 wake) {
        return (float)(Mth.atan2(wake.z-eye.z,wake.x-eye.x)*Mth.RAD_TO_DEG)-90;
    }
}
