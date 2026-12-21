package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Wildlife-50 #45. Pick a single shell-first escape into shade, then commit to the jet.
 * Only sampled on a diver encounter. A straight dark route needs no side probes. */
final class NautilusJet {
    private NautilusJet() {}
    static final int TICKS=11;
    private static final double SPEED=.43,DROP=.105;
    private static final int BLOCKED=Integer.MAX_VALUE;

    static Vec3 choose(LevelReader sea,AABB box,Vec3 fromDiver,float yaw) {
        // A diver directly overhead has no horizontal bearing. Back away along the shell's axis.
        var axis=fromDiver.horizontalDistanceSqr()<1e-6?Vec3.directionFromRotation(0,yaw).reverse()
                :new Vec3(fromDiver.x,0,fromDiver.z).normalize();
        Vec3 straight=axis.scale(SPEED).add(0,-DROP,0);
        int best=cost(sea,box,straight,fromDiver);
        Vec3 chosen=best==BLOCKED?null:straight;
        if(best==0)return chosen;

        // Both alternatives retain at least 70% of the outward speed. Prefer straight in a tie.
        for(int side=-1;side<=1;side+=2) {
            var diagonal=new Vec3(axis.x-side*axis.z,0,axis.z+side*axis.x)
                    .scale(SPEED/Math.sqrt(2)).add(0,-DROP,0);
            int score=cost(sea,box,diagonal,fromDiver);
            if(score<best) {
                best=score;
                chosen=diagonal;
                if(score==0)break;
            }
        }
        return chosen;
    }

    private static int cost(LevelReader sea,AABB box,Vec3 step,Vec3 fromDiver) {
        if(step.dot(fromDiver)<=0)return BLOCKED;
        // Sweep one stroke at a time. A single diagonal bounding box would reject clear runs around coral.
        AABB shell=box;
        for(int i=0;i<TICKS;i++) {
            if(!NautilusLedge.clear(sea,shell,step))return BLOCKED;
            shell=shell.move(step);
        }
        // Both lighting cells are inside the already verified, loaded corridor.
        int darken=sea.getSkyDarken();
        var middle=BlockPos.containing(box.getCenter().add(step.scale(TICKS*.5)));
        var end=BlockPos.containing(shell.getCenter());
        return sea.getRawBrightness(middle,darken)+2*sea.getRawBrightness(end,darken);
    }
}
