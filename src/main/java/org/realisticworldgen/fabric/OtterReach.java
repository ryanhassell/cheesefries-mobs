package org.realisticworldgen.fabric;

import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.planet.RiverLifeSpeeds;

/** Local surface water shared by the rider and the journal. No remembered river or chunk references. */
public final class OtterReach {
    private OtterReach() {}

    private static Vec3 river(LevelReader level,BlockPos at) {
        if(!(level instanceof ServerLevel server)) return null;
        var flow=RiverFlow.velocity(server,at);
        return flow==null?null:flow.scale(RiverFlow.strength(server));
    }

    public static Vec3 current(LevelReader level,BlockPos at) {
        var sample=sample(level,at,OtterReach::river);
        return sample==null?null:sample.velocity;
    }

    record Water(Vec3 velocity,boolean authored) {
        boolean gentle() {
            double speed=velocity.horizontalDistance();
            return speed>RiverLifeSpeeds.OTTER_RIDE_MIN&&speed<RiverLifeSpeeds.OTTER_RIDE_MAX;
        }
    }
    static Water sample(LevelReader level,BlockPos at,BiFunction<LevelReader,BlockPos,Vec3> river) {
        if(!level.hasChunkAt(at)) return null;
        var flow=river.apply(level,at);
        if(flow!=null) return flow.horizontalDistance()>=.01?new Water(new Vec3(flow.x,0,flow.z),true):null;
        // Vanilla flow supplies direction, not blocks/tick. Never infer a current from still or falling water.
        if(!level.getBlockState(at).is(Blocks.WATER)) return null;
        var fluid=level.getFluidState(at);
        if(fluid.isSource()||fluid.isFalling()
                ||!level.hasChunksAt(at.offset(-1,0,-1),at.offset(1,0,1))) return null;
        var u=fluid.getFlow(level,at);
        double speed=u.horizontalDistance();
        return speed>1e-3?new Water(new Vec3(u.x,0,u.z).scale(.055/speed),false):null;
    }

    /** A surface corridor one full otter wide, with room for its head and a dry breath all the way. */
    static boolean clear(LevelReader level,Vec3 point,double radius) {
        var lo=BlockPos.containing(point.x-radius,point.y,point.z-radius);
        var hi=BlockPos.containing(point.x+radius,point.y,point.z+radius);
        if(!level.hasChunksAt(lo,hi)) return false;
        for(var p:BlockPos.betweenClosed(lo,hi)) {
            var state=level.getBlockState(p);
            if(!state.is(Blocks.WATER)||!level.getBlockState(p.above()).isAir()) return false;
            var fluid=state.getFluidState();
            if(fluid.isFalling()||fluid.getOwnHeight()<.33) return false;
        }
        return true;
    }

    record Run(Vec3 direction,double distance,boolean authored) {
        Vec3 next(LevelReader level,Vec3 point,double radius,BiFunction<LevelReader,BlockPos,Vec3> flow) {
            var local=sample(level,BlockPos.containing(point),flow);
            if(local==null||authored!=local.authored||!local.gentle()
                    ||local.velocity.normalize().dot(direction)<.87) return null;
            return clear(level,point,radius)&&clear(level,point.add(local.velocity.scale(3)),radius)
                    ?local.velocity:null;
        }
    }

    static Run plan(LevelReader level,Vec3 start,double radius,int length,
                    BiFunction<LevelReader,BlockPos,Vec3> flow) {
        var water=sample(level,BlockPos.containing(start),flow);
        if(water==null||!water.gentle()||!clear(level,start,radius)) return null;
        var dir=water.velocity.normalize();
        // A vanilla stream thins out in seven blocks. Require at least 30 ticks of drifting there.
        double required=water.authored?Math.max(16,length):1.75;
        double stride=water.authored?1:.25;
        double end=water.authored?required:4;
        double last=0;
        for(double d=stride;d<=end;d+=stride) {
            var point=start.add(dir.scale(d));
            if(!clear(level,point,radius)) break;
            if(!water.authored||d%4==0||d==end) {
                var u=sample(level,BlockPos.containing(point),flow);
                if(u==null||!u.gentle()||u.authored!=water.authored||u.velocity.normalize().dot(dir)<.90) break;
            }
            last=d;
        }
        if(last<required) return null;
        return new Run(dir,water.authored?length:last-.15,water.authored);
    }

    /** An otter already on a bank can step off it. Check just the four bordering cells. */
    static BlockPos entry(LevelReader level,BlockPos feet,double radius) {
        for(var side:Direction.Plane.HORIZONTAL) {
            var p=feet.below().relative(side);
            if(!level.hasChunkAt(p)||!level.getBlockState(p).is(Blocks.WATER)) continue;
            if(plan(level,Vec3.atCenterOf(p),radius,12,OtterReach::river)!=null) return p;
        }
        return null;
    }

    static Run plan(RiverOtter otter,int length) {
        return plan(otter.level(),otter.position(),otter.getBbWidth()*.5,length,OtterReach::river);
    }

    static Vec3 next(RiverOtter otter,Run run) {
        return run.next(otter.level(),otter.position(),otter.getBbWidth()*.5,OtterReach::river);
    }

    /** Only a nearby, dry, solid shore can serve as a return route. */
    static BlockPos shore(LevelReader level,BlockPos water) {
        for(int d=1;d<=4;d++) for(var side:Direction.Plane.HORIZONTAL) {
            var p=water.relative(side,d);
            if(!level.hasChunkAt(p)) continue;
            var floor=level.getBlockState(p);
            if((floor.is(BlockTags.DIRT)||floor.is(BlockTags.SAND)||floor.is(Blocks.STONE)
                    ||floor.is(Blocks.GRAVEL)||floor.is(Blocks.GRASS_BLOCK))
                    &&floor.isFaceSturdy(level,p,Direction.UP)&&level.getBlockState(p.above()).isAir()
                    &&level.getBlockState(p.above(2)).isAir()) return p.above();
        }
        return null;
    }
}
