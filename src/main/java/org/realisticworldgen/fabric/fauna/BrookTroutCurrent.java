package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** SF-6. The vanilla flow vector is a direction, not a river speed. Use it only to turn
 *  upstream and check a little of the drift the water has already given this fish. */
record BrookTroutCurrent(BlockPos cell,BlockState water,Vec3 down,float upstream,long until) {
    static final int TICKS=16,COOLDOWN=80;
    static final double MIN_DRIFT=.005;

    /** A modeled current, even an explicit zero, takes priority over vanilla flow. */
    static BrookTroutCurrent catchDrift(LevelReader level,Vec3 modeled,Vec3 feet,Vec3 velocity,long now,long next) {
        if(modeled!=null||now<next||velocity.horizontalDistanceSqr()<MIN_DRIFT*MIN_DRIFT||!gentle(velocity)) return null;
        var cell=BlockPos.containing(feet);
        if(!level.hasChunkAt(cell)) return null;
        var water=level.getBlockState(cell);
        if(!water.is(Blocks.WATER)) return null;
        var fluid=water.getFluidState();
        if(fluid.isSource()||fluid.isFalling()
                ||feet.y-cell.getY()+BrookTrout.HEIGHT>fluid.getOwnHeight()) return null;
        // Vanilla compares the four neighbouring columns, including drops below their edges.
        if(!level.hasChunksAt(cell.offset(-1,0,-1),cell.offset(1,0,1))) return null;
        var flow=fluid.getFlow(level,cell);
        if(flow.horizontalDistanceSqr()<1e-6) return null;
        var down=new Vec3(flow.x,0,flow.z).normalize();
        if(velocity.dot(down)<MIN_DRIFT) return null;
        float yaw=(float)(Mth.atan2(-down.z,-down.x)*Mth.RAD_TO_DEG)-90;
        return new BrookTroutCurrent(cell,water,down,yaw,now+TICKS);
    }

    private static boolean gentle(Vec3 v) {
        return v.horizontalDistanceSqr()<.14*.14&&Math.abs(v.y)<.1;
    }

    boolean valid(LevelReader level,Vec3 feet,Vec3 velocity,long now) {
        return now<until&&gentle(velocity)&&velocity.dot(down)>=0&&cell.equals(BlockPos.containing(feet))
                &&feet.y-cell.getY()+BrookTrout.HEIGHT<=water.getFluidState().getOwnHeight()
                &&level.hasChunkAt(cell)&&level.getBlockState(cell)==water;
    }

    float turn(float yaw) {return Mth.approachDegrees(yaw,upstream,12F);}

    /** Only when facing into the flow. Never reverse it, cancel a vertical motion or steer across the stream. */
    Vec3 brake(Vec3 velocity,float yaw) {
        if(Math.abs(Mth.wrapDegrees(yaw-upstream))>60F) return velocity;
        double slow=Math.clamp(velocity.dot(down)*.35,0,.012);
        return velocity.subtract(down.scale(slow));
    }
}
