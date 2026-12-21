package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** MF-B20. Slip out of a boat's track into a wet lane, then coast.
 * No reference to the boat survives the original scan. */
record ManateeSlip(Vec3 aim) {
    static Vec3 motion(Vec3 reported,double dx,double dz) {
        return reported.horizontalDistanceSqr()>=dx*dx+dz*dz
                ?new Vec3(reported.x,0,reported.z):new Vec3(dx,0,dz);
    }

    static ManateeSlip choose(LevelReader water,AABB box,Vec3 feet,Vec3 boat,Vec3 motion,Vec3 facing) {
        if(box.getXsize()>1.5||box.getYsize()>1.5)return null;
        var track=motion.normalize();
        var normal=new Vec3(track.z,0,-track.x);
        var offset=feet.subtract(boat);
        double side=offset.dot(normal);
        if(side<-.05||Math.abs(side)<=.05&&facing.dot(normal)<0)normal=normal.scale(-1);
        // When the boat has passed or is well off to one side, keep the
        // old retreat bearing if there is actually water in that direction.
        if(offset.dot(track)<-1||Math.abs(side)>1.75) {
            var away=new Vec3(offset.x,0,offset.z).normalize();
            var retreat=lane(water,box,feet,away.scale(4));
            if(retreat!=null)return retreat;
        }
        var near=lane(water,box,feet,normal.scale(4));
        // Only at the centreline can either shoulder lead away from the keel.
        if(Math.abs(side)<.55) {
            var far=lane(water,box,feet,normal.scale(-4));
            if(far!=null&&(near==null||far.aim.y<near.aim.y-.5))return far;
        }
        if(near!=null)return near;
        // In a narrow channel prefer a short step out, or sink in place.
        var shortStep=lane(water,box,feet,normal.scale(2));
        return shortStep!=null?shortStep:lane(water,box,feet,Vec3.ZERO);
    }

    private static ManateeSlip lane(LevelReader water,AABB box,Vec3 feet,Vec3 advance) {
        var path=box.expandTowards(advance);
        double floor=bottom(water,path);
        if(!Double.isFinite(floor))return null;
        double drop=Math.max(0,feet.y-floor-.45);
        if(advance.horizontalDistanceSqr()==0&&drop<.55)return null;
        return new ManateeSlip(feet.add(advance.scale(.82)).add(0,-drop,0));
    }

    // Validate the whole swept body before moving. Allow the back above a
    // shallow surface, but never choose dry feet, waterlogged walls or ice.
    // Four layers below the feet suffice even over a deep channel.
    private static double bottom(LevelReader water,AABB path) {
        var lo=BlockPos.containing(path.minX,path.minY,path.minZ);
        var hi=BlockPos.containing(path.maxX-1e-6,path.maxY-1e-6,path.maxZ-1e-6);
        for(int x=lo.getX()>>4;x<=(hi.getX()>>4);x++)
            for(int z=lo.getZ()>>4;z<=(hi.getZ()>>4);z++)
                if(!water.hasChunk(x,z))return Double.NaN;
        int floor=lo.getY()-4;
        var pos=new BlockPos.MutableBlockPos();
        for(int x=lo.getX();x<=hi.getX();x++)for(int z=lo.getZ();z<=hi.getZ();z++) {
            for(int y=hi.getY();y>=floor;y--) {
                var state=water.getBlockState(pos.set(x,y,z));
                if((state.is(Blocks.WATER)&&state.getFluidState().isSource())||state.is(Blocks.SEAGRASS)
                        ||state.is(Blocks.TALL_SEAGRASS)||state.is(Blocks.KELP)||state.is(Blocks.KELP_PLANT))continue;
                if(y>lo.getY()&&state.isAir())continue;
                if(y>=lo.getY())return Double.NaN;
                floor=y+1;
                break;
            }
        }
        return floor;
    }

    boolean clear(LevelReader water,AABB box,Vec3 feet) {
        if(feet.distanceToSqr(aim)>49)return false;
        return bottom(water,box.expandTowards(aim.x-feet.x,0,aim.z-feet.z))<=aim.y;
    }

    double speed(Vec3 feet,Vec3 velocity,Vec3 facing) {
        var delta=aim.subtract(feet);
        var direction=delta.normalize();
        // Release before overshooting. SwimControl retains nine tenths of
        // the previous impulse each tick, even after it stops steering.
        if(delta.length()<.45+8*Math.max(0,velocity.dot(direction)))return 0;
        if(facing.dot(direction)<.6)return .18;
        return Math.min(1.4,.55*delta.length());
    }
}
