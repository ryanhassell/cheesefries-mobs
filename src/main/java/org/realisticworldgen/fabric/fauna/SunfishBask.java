package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Wildlife-50 #42. Swim out from under a shaded or cramped rim before showing the dorsal fin.
 * No pathfinding. Try at most four short, straight lanes and stay upright below the rim. */
final class SunfishBask {
    private Vec3 opening;
    private long next,last,deadline;
    record Course(float bearing,double speed) {}

    static boolean daylight(long time,int rest,boolean rain) {
        return rest==0&&time>=900&&time<=10900&&!rain;
    }

    static int surface(LevelReader sea,Vec3 feet,PelagicWater water) {
        int top=Sunfish.surface(sea,BlockPos.containing(feet),water);
        // A clear cross is enough to come up from depth. Check both fin tips before surfacing.
        if(top!=Integer.MIN_VALUE&&top-feet.y<=8.5&&!ascent(sea,feet,top))
            return Integer.MIN_VALUE;
        return top;
    }

    // The cross above the swimmer can look clear even with reef jutting into the ascent.
    private static boolean ascent(LevelReader sea,Vec3 feet,int top) {
        if(!SunfishScull.roomToRoll(sea,feet,top))return false;
        return feet.y>=top-2||waterBox(sea,new AABB(feet,feet).inflate(1.32,0,1.32).setMaxY(top-2));
    }

    boolean active() {return opening!=null;}

    private void release(long now) {
        opening=null;
        next=now+80;
    }

    Course step(LevelReader sea,PelagicWater water,long now,boolean calm,int top,Vec3 feet,Vec3 drift,float yaw) {
        if(!calm||drift.lengthSqr()>.16*.16) {
            if(active())release(now);
            return null;
        }
        if(!active()) {
            if(top!=Integer.MIN_VALUE||now<next)return null;
            next=now+40;
            int cover=water.depth(sea,BlockPos.containing(feet),9);
            if(cover<3||cover>=9)return null;
            Direction ahead=Direction.fromYRot(yaw);
            for(int i=0;i<4;i++) {
                Direction side=switch(i) {
                    case 0 -> ahead;
                    case 1 -> ahead.getClockWise();
                    case 2 -> ahead.getCounterClockWise();
                    default -> ahead.getOpposite();
                };
                var end=feet.add(side.getStepX()*4,0,side.getStepZ()*4);
                int sky=surface(sea,end,water);
                if(sky-feet.y<3.6||sky-feet.y>8.5||!passage(sea,feet,end))continue;
                opening=new Vec3(end.x,sky,end.z);
                deadline=now+80;
                break;
            }
            if(!active())return null;
        } else if(last+1!=now||now>=deadline||opening.y-feet.y<3.6||opening.y-feet.y>8.5
                ||!ascent(sea,new Vec3(opening.x,feet.y,opening.z),(int)opening.y)
                ||!sea.canSeeSky(BlockPos.containing(opening))) {
            release(now);
            return null;
        }
        last=now;
        var line=opening.subtract(feet);
        double range=line.horizontalDistance();
        if(range<.38||range>4.6||!passage(sea,feet,feet.add(drift))) {
            release(now);
            return null;
        }
        float bearing=PelagicFish.bearing(line);
        // Turn in place while facing away. Slow down before handing the ascent back to swimTick.
        double speed=Math.abs(Mth.wrapDegrees(bearing-yaw))>12?0:Math.min(.115,range*.14);
        return new Course(bearing,speed);
    }

    private static boolean passage(LevelReader sea,Vec3 from,Vec3 to) {
        // Include the extended upright fins and one stroke of steering error.
        var box=new AABB(from,to).inflate(1.32,0,1.32).expandTowards(0,-.9,0).expandTowards(0,2.3,0);
        return waterBox(sea,box);
    }

    private static boolean waterBox(LevelReader sea,AABB box) {
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        if(!sea.hasChunksAt(lo,hi))return false;
        for(var p:BlockPos.betweenClosed(lo,hi)) {
            var state=sea.getBlockState(p);
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource())return false;
        }
        return true;
    }
}
