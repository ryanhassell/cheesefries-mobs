package org.realisticworldgen.fabric.fauna;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** PF-W3. A parrotfish crosses the lip of its own coral head before dropping beside it.
 * The feeding cell, the rim and the bed form an L. Never cut across the solid corner. */
record ParrotfishShelter(BlockPos bed,Direction out,Direction along) {
    static final int REST=-1,DOWN=-2,UP=-3;
    record Step(Vec3 motion,float yaw,int action,boolean done) {}

    private static boolean water(LevelReader level,BlockPos p) {
        if(!level.hasChunkAt(p)) return false;
        var block=level.getBlockState(p);
        return block.is(Blocks.WATER)&&block.getFluidState().isSource();
    }

    // Only at dusk arrival. Favor a recess between two walls. Leave room for the
    // fork of the tail beyond the .8-wide hitbox when resting parallel to the reef.
    static ParrotfishShelter choose(LevelReader level,BlockPos coral,float yaw,Predicate<BlockPos> taken) {
        ParrotfishShelter fallback=null;
        var dir=Direction.fromYRot(yaw);
        for(int i=0;i<4;i++,dir=dir.getClockWise()) {
            var p=coral.relative(dir);
            if(!water(level,p)||!water(level,p.above())||taken.test(p)) continue;
            var face=dir.getClockWise();
            if(!water(level,p.relative(face.getOpposite()))) {
                face=face.getOpposite();
                if(!water(level,p.relative(face.getOpposite()))) continue;
            }
            var spot=new ParrotfishShelter(p,dir,face);
            var wall=p.relative(dir);
            if(level.hasChunkAt(wall)&&level.getBlockState(wall).isCollisionShapeFullBlock(level,wall)) return spot;
            if(fallback==null) fallback=spot;
        }
        return fallback;
    }

    boolean claims(BlockPos p) {return bed.equals(p)||bed.above().equals(p);}
    boolean overlaps(BlockPos other) {return claims(other)||claims(other.above());}

    static int alert(int remaining,boolean disturbed,boolean committed,Vec3 velocity) {
        // A shark's .20 shove must survive even opposite the last .075 glide.
        // The fish's subsequent escape stroke must not restart the alarm.
        return disturbed||committed&&shoved(velocity)?35:Math.max(0,remaining-1);
    }
    static boolean shoved(Vec3 velocity) {return velocity.lengthSqr()>.115*.115;}

    Step step(LevelReader level,Vec3 pos,float yaw,boolean night) {
        if(!water(level,bed)||!water(level,bed.above())
                ||!water(level,bed.relative(along.getOpposite()))) return null;
        // A settled fish spends most of the night here. No route search or turns.
        if(night&&pos.distanceToSqr(bed.getX()+.5,bed.getY()+.24,bed.getZ()+.5)<.0009
                &&Math.abs(Mth.wrapDegrees(along.toYRot()-yaw))<=11)
            return new Step(Vec3.ZERO,along.toYRot(),REST,false);
        var rim=Vec3.atBottomCenterOf(bed.above()).add(0,.13,0);
        var home=Vec3.atBottomCenterOf(bed.relative(out.getOpposite()).above()).add(0,.13,0);
        var rest=Vec3.atBottomCenterOf(bed).add(0,.24,0);
        boolean over=pos.subtract(rim).horizontalDistanceSqr()<.065*.065;
        // Bound the entire .8 by .5 box in the three checked water cells.
        if(!new AABB(home,rim).inflate(.085,1,.085).contains(pos)||pos.y>rim.y+.2
                ||pos.y<bed.getY()+1&&!over) return null;
        if(!night&&pos.distanceToSqr(home)<.0025) return new Step(Vec3.ZERO,yaw,0,true);
        boolean vertical=over&&(night||pos.y<rim.y-.015);
        Direction facing=vertical?along:night?out:out.getOpposite();
        float turn=Mth.approachDegrees(yaw,facing.toYRot(),11);
        if(Math.abs(Mth.wrapDegrees(facing.toYRot()-turn))>10) return new Step(Vec3.ZERO,turn,0,false);
        var goal=vertical?(night?rest:rim):(night?rim:home);
        var delta=goal.subtract(pos);
        double speed=vertical?.055:.075;
        var motion=delta.scale(Math.min(.42,speed/Math.max(.001,delta.length())));
        return new Step(motion,turn,vertical?(night?DOWN:UP):0,false);
    }
}
