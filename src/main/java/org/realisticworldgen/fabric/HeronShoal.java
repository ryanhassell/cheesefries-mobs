package org.realisticworldgen.fabric;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.fish.Salmon;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** A wild salmon swimming beside a second one is a cue to wade closer. No run event is created. */
final class HeronShoal {
    private HeronShoal() {}

    static final int RANGE=12,POOL=3,LIMIT=8;
    static final double SWIMMING=.025;
    record Fish(int id,Vec3 feet,double speedSqr) {}
    @FunctionalInterface interface Survey {List<Fish> read(AABB area);}

    /** Planet rivers already have recorded leaps. Vanilla observers only sample living fish in loaded sections. */
    static Survey local(Heron bird) {
        if(!(bird.level() instanceof ServerLevel level)||MobSpawns.planet(level)!=null) return null;
        if(level.dimension()!=Level.OVERWORLD) return box->List.of();
        return box->{
            if(bird.level()!=level) return List.of();
            var fish=new ArrayList<Salmon>();
            level.getEntities(EntityTypeTest.forClass(Salmon.class),box,s->{
                if(s.isNoAi()||s.isInvisible()||s.isVehicle()||!s.isInWater()) return false;
                var p=s.blockPosition();
                // The ordinary prey rules can inspect a neighbouring cell. Never invite that read across a border.
                return level.hasChunksAt(p.offset(-1,0,-1),p.offset(1,0,1))&&Heron.isPrey(bird,s);
            },fish,LIMIT);
            var result=new ArrayList<Fish>(fish.size());
            for(var s:fish) result.add(new Fish(s.getId(),s.position(),s.getDeltaMovement().horizontalDistanceSqr()));
            return result;
        };
    }

    static BlockPos find(LevelReader level,Vec3 here,Survey survey) {
        var fish=survey.read(AABB.ofSize(here,2*RANGE,4,2*RANGE));
        if(fish.size()<2) return null;
        var seen=new ArrayList<Fish>();
        for(var s:fish) {
            double d=here.distanceToSqr(s.feet);
            if(d>RANGE*RANGE||!visible(level,here,s.feet)) continue;
            // Already in reach: leave the bird to the ordinary standing strike.
            if(d<=Heron.STRIKE_REACH*Heron.STRIKE_REACH) return null;
            seen.add(s);
        }
        BlockPos best=null;
        double closest=Double.MAX_VALUE;
        for(var s:seen) {
            double d=here.distanceToSqr(s.feet);
            if(s.speedSqr<SWIMMING*SWIMMING||d>=closest) continue;
            for(var other:seen) if(s.id!=other.id&&s.feet.distanceToSqr(other.feet)<=POOL*POOL) {
                best=BlockPos.containing(s.feet);
                closest=d;
                break;
            }
        }
        return best;
    }

    /** A shoal can pause or split. Keep the stand only while a visible fish remains within striking range of it. */
    static boolean remains(LevelReader level,Vec3 here,HeronRun.Site site) {
        Vec3 at=Vec3.atCenterOf(site.leap()),stand=Vec3.atBottomCenterOf(site.stand());
        for(var s:site.shoal().read(AABB.ofSize(at,2*POOL,4,2*POOL)))
            if(at.distanceToSqr(s.feet)<=POOL*POOL&&stand.distanceToSqr(s.feet)<=Heron.STRIKE_REACH*Heron.STRIKE_REACH
                    &&visible(level,here,s.feet)) return true;
        return false;
    }

    /** Look through open air and water, with an individual loaded check before every ray cell.
     *  A submerged fish under ice or below the reach of the bill cannot start a visit. */
    private static boolean visible(LevelReader level,Vec3 here,Vec3 fish) {
        int top=BlockPos.containing(here).getY();
        var wet=BlockPos.containing(fish);
        if(fish.y>=top+1||!Heron.reachable(top+1-fish.y)||!level.hasChunkAt(wet)) return false;
        var surface=new BlockPos(wet.getX(),top,wet.getZ());
        if(!level.getBlockState(wet).is(Blocks.WATER)||!level.getBlockState(surface).is(Blocks.WATER)
                ||!level.getBlockState(surface.above()).isAir()) return false;
        return BlockGetter.traverseBlocks(here.add(0,1.35,0),fish.add(0,.15,0),level,(river,p)->{
            if(!river.hasChunkAt(p)) return false;
            var state=river.getBlockState(p);
            return state.isAir()||state.is(Blocks.WATER)?null:Boolean.FALSE;
        },river->true);
    }
}
