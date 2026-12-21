package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Wildlife-50 #50. A turn runs down the shoal instead of swinging every follower
 * around the leader at once. Only the lead fish records a short track in loaded water. */
final class HatchetfishSchool {
    private static final int GAP=20, HISTORY=5*GAP+1;
    private final Vec3[] path=new Vec3[HISTORY];
    private int head,count;
    private long last;

    void reset() {count=0;}

    void record(long now,Vec3 feet) {
        if(count>0&&(now-last!=1||feet.distanceToSqr(path[head])>.2*.2))reset();
        head=(head+1)%HISTORY;
        path[head]=feet;
        last=now;
        if(count<HISTORY)count++;
    }

    private Vec3 ago(int ticks) {return path[(head+HISTORY-ticks)%HISTORY];}

    // Reuse the existing ten-tick neighbour query. Two adjacent pools cannot share a leader.
    static boolean connected(LevelReader sea,Vec3 a,Vec3 b) {
        if(a.distanceToSqr(b)>81||Math.abs(a.y-b.y)>3)return false;
        return BlockGetter.traverseBlocks(a,b,sea,(level,p)->
                open(level,p)?null:Boolean.FALSE,level->true);
    }

    private static boolean open(LevelReader sea,BlockPos p) {
        return sea.hasChunkAt(p)&&sea.getBlockState(p).is(Blocks.WATER);
    }

    record Course(float yaw,double speed,double rise) {}

    // Stagger pairs and trios by rank, independent of the gaps between entity IDs.
    // In a straight cruise drag leaves about .054 blocks/tick, or 1.08 blocks between rows.
    Course follow(LevelReader sea,long now,int rank,AABB body,Vec3 velocity,float yaw) {
        if(rank<1||rank>12||count<7||now<last||now-last>1||velocity.lengthSqr()>.18*.18)return null;
        int slot=(rank-1)%5;
        int row=(rank-1)/5*2+(slot<2?1:2);
        double across=switch(slot) {case 0->-.56;case 1->.56;case 2->-1.12;case 3->1.12;default->0;};
        int age=Math.min(row*GAP,count-1);
        Vec3 pivot=ago(age);
        Vec3 motion=ago(age-6).subtract(pivot);
        if(motion.horizontalDistanceSqr()<.12*.12)return null;
        Vec3 axis=new Vec3(motion.x,0,motion.z).normalize();
        // Extend a newly formed trail backwards until there is enough real history.
        Vec3 target=pivot.add(-axis.z*across,0,axis.x*across).subtract(axis.scale(.054*(row*GAP-age)));
        Vec3 error=target.subtract(body.getBottomCenter());
        if(error.lengthSqr()>121||!open(sea,BlockPos.containing(target)))return null;
        // Look a little ahead along the trail and slow down when ahead of the row.
        float aim=PelagicFish.bearing(error.add(axis.scale(.84)));
        double speed=Math.clamp(.059+.037*error.dot(axis),.023,.134);
        double rise=Math.clamp(error.y*.11,-.068,.068);
        Vec3 step=PelagicFish.forward(Mth.approachDegrees(yaw,aim,7F)).scale(speed);
        var drift=velocity.lerp(step.add(0,rise,0),.32);
        // Allow for the depth controller's Â±.03 adjustment and the full forked tail.
        var swept=body.inflate(.35,.17,.35).expandTowards(0,.12,0).expandTowards(drift);
        var lo=BlockPos.containing(swept.minX,swept.minY,swept.minZ);
        var hi=BlockPos.containing(swept.maxX,swept.maxY,swept.maxZ);
        if(!sea.hasChunksAt(lo,hi))return null;
        for(var p:BlockPos.betweenClosed(lo,hi))if(!sea.getBlockState(p).is(Blocks.WATER))return null;
        return new Course(aim,speed,rise);
    }
}
