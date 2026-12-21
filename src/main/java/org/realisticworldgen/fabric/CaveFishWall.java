package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A drifting cave fish turns along a short rock face. It follows neither a map nor another animal. */
final class CaveFishWall {
    static final int EVERY=8,REST=160;
    static final double LENGTH=1.25,PACE=.032;
    // The swinging tail reaches 11/16 of a block behind the origin, beyond the hitbox.
    private static final double ROOM=.74;
    private Direction along;
    private BlockPos rock;
    private Vec3 start;
    private int spent,rest,pushes;

    record Stroke(double x,double z,double speed) {
        // Hold level just for this pass. Vanilla applies a passive sink after every water move.
        Vec3 velocity() {return new Vec3(x*speed,0,z*speed);}
    }

    static boolean steady(Vec3 velocity,double layerPush) {
        return layerPush==0&&velocity.horizontalDistanceSqr()<.0036&&Math.abs(velocity.y)<.025;
    }

    void stop() {
        if(along!=null) rest=REST;
        along=null;
        rock=null;
        start=null;
    }

    /** FlowingFluid reads the four horizontal neighbours even for a source block. */
    static boolean flowReady(LevelReader level,BlockPos p) {
        int x=p.getX()&15,z=p.getZ()&15;
        return (x!=0||level.hasChunkAt(p.west()))&&(x!=15||level.hasChunkAt(p.east()))
                &&(z!=0||level.hasChunkAt(p.north()))&&(z!=15||level.hasChunkAt(p.south()));
    }

    static int light(LevelReader level,BlockPos p) {
        return level.hasChunkAt(p)?level.getBrightness(LightLayer.BLOCK,p):0;
    }

    /** Only a calm drift can yield to rock. On a direct approach give each fish a preferred side. */
    Stroke step(LevelReader level,Vec3 feet,double x,double z,int tick,int id,boolean calm) {
        if(!calm) {stop();return null;}
        if(rest>0) {rest--;return null;}
        if(along==null) {
            if((tick+id)%EVERY!=0) return null;
            Direction normal=Math.abs(x)>Math.abs(z)?(x>0?Direction.EAST:Direction.WEST):(z>0?Direction.SOUTH:Direction.NORTH);
            var face=BlockPos.containing(feet.x+normal.getStepX()*1.3,feet.y,feet.z+normal.getStepZ()*1.3);
            double gap=(face.getX()+.5-feet.x)*normal.getStepX()+(face.getZ()+.5-feet.z)*normal.getStepZ()-.5;
            if(gap<.8||!wall(level,face)) return null;
            var side=normal.getClockWise();
            double dot=x*side.getStepX()+z*side.getStepZ();
            if(Math.abs(dot)<.05?(id&1)==0:dot<0) side=side.getOpposite();
            if(!lane(level,feet,face,side)) {
                if(Math.abs(dot)>.15||!lane(level,feet,face,side.getOpposite())) return null;
                side=side.getOpposite();
            }
            rock=face;
            along=side;
            start=feet;
            spent=pushes=0;
        } else {
            double dx=feet.x-start.x,dz=feet.z-start.z;
            double distance=dx*along.getStepX()+dz*along.getStepZ();
            double offset=dx*along.getStepZ()-dz*along.getStepX();
            if(spent>=60||distance>=LENGTH||distance<-.08||Math.abs(offset)>.05
                    ||Math.abs(feet.y-start.y)>.5||!wall(level,rock)||!wall(level,rock.relative(along))
                    ||!clear(level,feet,along,PACE)) {
                stop();
                return null;
            }
        }
        spent++;
        double angle=Math.atan2(z,x);
        double delta=Mth.wrapDegrees((along.toYRot()+90)-Math.toDegrees(angle));
        angle+=Math.toRadians(Math.clamp(delta,-9,9));
        // Pivot first. A gentle push starts only when the nose is parallel to the rock.
        double speed=Math.abs(delta)>9.01?0:PACE*Math.min(1,++pushes/5.0);
        return new Stroke(Math.cos(angle),Math.sin(angle),speed);
    }

    private static boolean wall(LevelReader level,BlockPos p) {
        if(!level.hasChunkAt(p)) return false;
        var s=level.getBlockState(p);
        return s.is(Blocks.STONE)||s.is(Blocks.DEEPSLATE)||s.is(Blocks.TUFF)||s.is(Blocks.CALCITE)
                ||s.is(Blocks.DRIPSTONE_BLOCK)||s.is(Blocks.ANDESITE)||s.is(Blocks.GRANITE)||s.is(Blocks.DIORITE);
    }

    private static boolean lane(LevelReader level,Vec3 feet,BlockPos face,Direction side) {
        return wall(level,face.relative(side))&&clear(level,feet,side,LENGTH+PACE);
    }

    private static boolean clear(LevelReader level,Vec3 p,Direction side,double length) {
        double dx=side.getStepX()*length,dz=side.getStepZ()*length;
        var low=BlockPos.containing(p.x+Math.min(0,dx)-ROOM,p.y,p.z+Math.min(0,dz)-ROOM);
        var high=BlockPos.containing(p.x+Math.max(0,dx)+ROOM,p.y+.38,p.z+Math.max(0,dz)+ROOM);
        for(var at:BlockPos.betweenClosed(low,high)) {
            if(!level.hasChunkAt(at)) return false;
            var state=level.getBlockState(at);
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource()) return false;
        }
        return true;
    }
}
