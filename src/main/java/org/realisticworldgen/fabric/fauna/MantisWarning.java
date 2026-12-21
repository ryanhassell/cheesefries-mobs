package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CoralBlock;
import net.minecraft.world.phys.Vec3;

/** A stationary shrimp at a living reef spreads both clubs toward a watching
 * diver. No attack, targeting, shell clock, navigation or block changes. */
final class MantisWarning {
    static final byte START=103,STOP=104;
    static final int DURATION=24;
    private static final int REST=240;
    private UUID viewer;
    private long start=-REST,last;

    UUID viewer() {return viewer;}
    boolean due(long now,int id) {return viewer!=null||now-start>=REST&&Math.floorMod(now+id,12)==0;}

    static boolean facing(Vec3 feet,float yaw,Vec3 eye,Vec3 look) {
        var to=eye.subtract(feet.add(0,.21,0));
        double d2=to.lengthSqr(),flat=to.horizontalDistanceSqr();
        if(flat<.75*.75||d2>3.25*3.25||to.y<-.35||to.y>1.8)return false;
        return Vec3.directionFromRotation(0,yaw).dot(to)>.5*Math.sqrt(flat)
                &&look.dot(to)<-.6*Math.sqrt(d2);
    }

    byte step(LevelReader sea,long now,Vec3 feet,UUID diver,Vec3 eye) {
        if(viewer!=null) {
            if(!viewer.equals(diver)||now-last!=1||!shelf(sea,feet,eye)) {
                viewer=null;
                return STOP;
            }
            last=now;
            if(now-start>=DURATION)viewer=null;
            return 0;
        }
        if(diver==null||now-start<REST||!shelf(sea,feet,eye))return 0;
        viewer=diver;
        start=last=now;
        return START;
    }

    private static boolean water(LevelReader sea,BlockPos p) {
        if(!sea.hasChunkAt(p))return false;
        var state=sea.getBlockState(p);
        return state.is(Blocks.WATER)&&state.getFluidState().isSource();
    }

    private static boolean shelf(LevelReader sea,Vec3 feet,Vec3 eye) {
        var at=BlockPos.containing(feet);
        if(feet.y-at.getY()>.005||!sea.hasChunkAt(at))return false;
        var bed=at.below();
        var floor=sea.getBlockState(bed);
        if(!floor.isFaceSturdy(sea,bed,Direction.UP))return false;
        boolean reef=floor.getBlock() instanceof CoralBlock;
        if(!reef)for(var d:Direction.Plane.HORIZONTAL) {
            var wall=at.relative(d);
            if(sea.hasChunkAt(wall)&&sea.getBlockState(wall).getBlock() instanceof CoralBlock) {
                reef=true;
                break;
            }
        }
        if(!reef)return false;
        // Include the fan and both open clubs at any heading.
        var low=BlockPos.containing(feet.add(-.36,0,-.36));
        var high=BlockPos.containing(feet.add(.36,.4,.36));
        for(var p:BlockPos.betweenClosed(low,high))
            if(!water(sea,p))return false;
        return BlockGetter.traverseBlocks(feet.add(0,.21,0),eye,sea,(level,p)->
                water(level,p)?null:Boolean.FALSE,level->true);
    }
}
