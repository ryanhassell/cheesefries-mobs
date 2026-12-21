package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CoralBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One night ascent and, only on clearing a connected reef lip, a short shell-first glide along it. */
final class NautilusLedge {
    static final int ASCENT=92,GLIDE=26;
    private final Direction side;
    private final boolean warm;
    private final int deadline;
    private BlockPos last;
    private int distance;
    private Direction along;
    private int turn;

    private NautilusLedge(BlockPos feet,Direction side,boolean warm,int distance,int tick) {
        this.side=side;
        this.warm=warm;
        this.last=feet;
        this.distance=distance;
        deadline=tick+ASCENT;
    }

    static NautilusLedge find(LevelReader sea,BlockPos feet,boolean warm,int tick) {
        for(var side:Direction.Plane.HORIZONTAL) {
            int distance=face(sea,feet,side,warm);
            if(distance>0) return new NautilusLedge(feet,side,warm,distance,tick);
        }
        return null;
    }

    private static boolean water(LevelReader sea,BlockPos p,BlockState block) {
        return block.is(Blocks.WATER)||(!block.is(Blocks.BUBBLE_COLUMN)&&block.getFluidState().is(FluidTags.WATER)
                &&block.getCollisionShape(sea,p).isEmpty());
    }

    private static boolean open(LevelReader sea,BlockPos p) {
        return sea.hasChunkAt(p)&&water(sea,p,sea.getBlockState(p));
    }

    /** Do not see a reef through dry space, an obstacle or an unloaded column. */
    private static int face(LevelReader sea,BlockPos p,Direction dir,boolean warm) {
        for(int d=1;d<=4;d++) {
            var at=p.relative(dir,d);
            if(!sea.hasChunkAt(at)) break;
            var block=sea.getBlockState(at);
            if(block.getBlock() instanceof CoralBlock||block.is(BlockTags.CORAL_BLOCKS)||block.is(BlockTags.CORALS)
                    ||(warm&&block.isFaceSturdy(sea,at,dir.getOpposite()))) return d;
            if(!water(sea,at,block)) break;
        }
        return 0;
    }

    /** Check the whole swept shell, including the far edge at chunk boundaries. */
    static boolean clear(LevelReader sea,AABB box,Vec3 move) {
        var above=BlockPos.containing(box.getBottomCenter().add(move)).above();
        if(!open(sea,above)) return false;
        for(var cell:BlockPos.betweenClosed(box.expandTowards(move).deflate(1E-6)))
            if(!open(sea,cell)) return false;
        return true;
    }

    private boolean lip(LevelReader sea,BlockPos p) {
        if(face(sea,p.below(),side,warm)!=distance) return false;
        for(int i=1;i<=distance;i++) if(!open(sea,p.relative(side,i))) return false;
        return true;
    }

    private boolean lane(LevelReader sea,BlockPos p,AABB box,Direction dir) {
        return lip(sea,p.relative(dir))&&clear(sea,box,new Vec3(dir.getStepX()*1.4,.35,dir.getStepZ()*1.4));
    }

    boolean gliding() {return along!=null;}

    /** Returns the next velocity, or null to give control back to vanilla. Never relocates the animal. */
    Vec3 step(LevelReader sea,Vec3 feet,AABB box,Vec3 velocity,int tick,float yaw) {
        if(velocity.lengthSqr()>.25) return null; // Leave knockback or a strong current alone.
        var p=BlockPos.containing(feet);
        if(along==null) {
            if(tick>=deadline) return null;
            int next=face(sea,p,side,warm);
            if(next>0) {
                distance=next;
                last=p;
                var rise=new Vec3(velocity.x*.3,.079,velocity.z*.3);
                return clear(sea,box,new Vec3(rise.x,.32,rise.z))?rise:null;
            }
            if(!p.equals(last.above())||!lip(sea,p)) return null;
            // Keep the shell in front without a half turn if either side is clear.
            var dir=side.getClockWise();
            Vec3 facing=Vec3.directionFromRotation(0,yaw);
            if(facing.x*dir.getStepX()+facing.z*dir.getStepZ()>0) dir=dir.getOpposite();
            if(!lane(sea,p,box,dir)) {
                dir=dir.getOpposite();
                if(!lane(sea,p,box,dir)) return null;
            }
            along=dir;
            turn=tick;
        }
        int elapsed=tick-turn;
        var origin=last.above();
        if(elapsed>=GLIDE||(!p.equals(origin)&&!p.equals(origin.relative(along))
                &&!p.equals(origin.relative(along,2)))||!lip(sea,p)) return null;
        double speed=.08*Math.sin(Math.PI*(elapsed+1)/(GLIDE+1));
        double lift=Math.clamp((p.getY()+.32-feet.y)*.22,-.04,.06);
        var glide=new Vec3(along.getStepX()*speed,lift,along.getStepZ()*speed);
        return clear(sea,box,glide)?glide:null;
    }
}
