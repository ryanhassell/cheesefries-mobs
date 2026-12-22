package org.realisticworldgen.fabric.fauna;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.PushTreeGoal;

/** BF-B6. One trunk-to-mouth cycle beside a freshly toppled tree. No search or return trip. */
final class ElephantBark {
    static final int BITE=70; // ElephantModel.BROWSE cycles at .09 radians per tick.
    final BlockPos log;
    private final BlockState expected;
    private final long deadline;
    private long last;
    private int ticks;

    private ElephantBark(BlockPos log,BlockState state,long now) {
        this.log=log.immutable();
        expected=state;
        last=now-1;
        deadline=now+PushTreeGoal.PUSH_TICKS-PushTreeGoal.FALL_AT+BITE;
    }

    static ElephantBark offer(List<BlockPos> laid,BlockState state,Vec3 feet,long now) {
        if(!state.hasProperty(BlockStateProperties.AXIS)||state.getValue(BlockStateProperties.AXIS)==Direction.Axis.Y)
            return null;
        BlockPos nearest=null;
        for(var p:laid) {
            if(inReach(feet,p)&&(nearest==null||p.distToCenterSqr(feet)<nearest.distToCenterSqr(feet))) nearest=p;
        }
        return nearest==null?null:new ElephantBark(nearest,state,now);
    }

    private static boolean inReach(Vec3 feet,BlockPos p) {
        return Math.abs(feet.y-p.getY())<=.5&&Vec3.atCenterOf(p).subtract(feet).horizontalDistanceSqr()<=3*3;
    }

    enum Stage {WAIT, CHEW, FINISH, STOP}

    Stage step(LevelReader world,Vec3 feet,long now,Elephant.Work work,boolean free,Mind.Need need) {
        if(ticks<0||now>deadline||now<last||now>last+(ticks==0?2:1)||!free||!inReach(feet,log)
                ||need==Mind.Need.SAFETY||need==Mind.Need.THIRST||need==Mind.Need.REST
                ||work!=Elephant.Work.IDLE&&!(work==Elephant.Work.PUSH&&ticks==0)
                ||!clear(world,feet)) {
            ticks=-1;
            return Stage.STOP;
        }
        // The pusher still has the end of its lean to play. Other herd members can start at once.
        if(work==Elephant.Work.PUSH) {last=now;return Stage.WAIT;}
        if(now!=last) ticks++;
        last=now;
        if(ticks<BITE) return Stage.CHEW;
        ticks=-1;
        return Stage.FINISH;
    }

    private boolean clear(LevelReader world,Vec3 feet) {
        var from=feet.add(0,.95,0);
        var to=Vec3.atCenterOf(log);
        var route=new AABB(from,to).inflate(1);
        var low=BlockPos.containing(route.getMinPosition());
        var high=BlockPos.containing(route.getMaxPosition());
        if(!world.hasChunksAt(low,high)||world.getBlockState(log)!=expected||!world.getBlockState(log.above()).isAir())
            return false;
        var hit=world.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,CollisionContext.empty()));
        return hit.getType()==HitResult.Type.BLOCK&&hit.getBlockPos().equals(log);
    }
}
