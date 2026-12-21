package org.realisticworldgen.fabric.fauna;

import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.FishRheotaxisGoal;

/** RL-20, SF-12. One turn as a river eel settles into soft sediment.
 * The current sets a bearing only. Never move the eel or a bed block. */
record EelSettle(BlockPos cell,BlockState water,long start,float from,float arc) {
    static final int TURN=20,RETRY=80;
    static final double CLEARANCE=.83;

    static boolean due(int burial,long now,long next) {
        return burial==1&&now>=next;
    }

    static EelSettle begin(LevelReader level,Vec3 feet,float yaw,long now,
                           BiFunction<BlockGetter,BlockPos,Vec3> current) {
        var at=BlockPos.containing(feet);
        if(!level.hasChunkAt(at)||!EelRules.softBed(level.getBlockState(at.below())))return null;
        var water=level.getBlockState(at);
        if(!water.is(Blocks.WATER))return null;
        var fluid=water.getFluidState();
        if(fluid.isFalling()||feet.y-at.getY()+EelRules.HEIGHT>fluid.getOwnHeight())return null;
        Vec3 down=current.apply(level,at);
        if(down==null) {
            // Wildlife has no river model. Vanilla flow is a direction, never a speed.
            if(fluid.isSource()||!level.hasChunksAt(at.offset(-1,0,-1),at.offset(1,0,1)))return null;
            down=fluid.getFlow(level,at);
        }
        double speed=down.horizontalDistanceSqr();
        double min=FishRheotaxisGoal.MIN_CURRENT;
        if(!Double.isFinite(speed)||speed<min*min)return null;
        float arc=Mth.wrapDegrees(FishRheotaxisGoal.upstreamYaw(down.x,down.z)-yaw);
        if(Math.abs(arc)<3||!clear(level,feet))return null;
        return new EelSettle(at,water,now,yaw,arc);
    }

    /** The ribbon projects beyond its square hitbox. Reserve its full turn
     * in water, including the corners, before allowing a swing near a bank. */
    static boolean clear(LevelReader level,Vec3 feet) {
        var lo=BlockPos.containing(feet.x-CLEARANCE,feet.y,feet.z-CLEARANCE);
        var hi=BlockPos.containing(feet.x+CLEARANCE,feet.y,feet.z+CLEARANCE);
        if(!level.hasChunksAt(lo,hi))return false;
        for(var pos:BlockPos.betweenClosed(lo,hi)) {
            var state=level.getBlockState(pos);
            if(!state.is(Blocks.WATER)||state.getFluidState().isFalling()
                    ||feet.y-pos.getY()+EelRules.HEIGHT>state.getFluidState().getOwnHeight())return false;
        }
        return true;
    }

    boolean valid(LevelReader level,Vec3 feet,long now,int buried) {
        long age=now-start;
        return age>=0&&age<TURN&&age+1==buried&&cell.equals(BlockPos.containing(feet))
                &&feet.y-cell.getY()+EelRules.HEIGHT<=water.getFluidState().getOwnHeight()
                &&level.hasChunkAt(cell)&&level.getBlockState(cell)==water
                &&(age%5!=0||EelRules.softBed(level.getBlockState(cell.below()))&&clear(level,feet));
    }

    float yaw(int buried) {
        float f=Math.clamp(buried/(float)TURN,0,1);
        return from+arc*f*f*(3-2*f);
    }
}
