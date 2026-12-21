package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** SF-6. A loaded, connected one-block rise with a wet landing beyond the lip.
 * Checked only on a successful leap roll and again immediately before takeoff. */
record TroutStep(BlockPos surface,Direction up,int lip,double top,boolean modeled) {
    static TroutStep find(LevelReader level,BlockPos feet,Vec3 river) {
        if(river!=null&&!BrookTroutRules.holds(river.horizontalDistance())) return null;
        if(!level.hasChunkAt(feet)) return null;
        if(!level.getBlockState(feet).is(Blocks.WATER)) return null;
        BlockPos at=feet;
        for(int i=0;i<3&&level.getBlockState(at.above()).is(Blocks.WATER);i++) at=at.above();
        var state=level.getBlockState(at);
        if(!state.is(Blocks.WATER)||!level.getBlockState(at.above()).isAir()) return null;
        var water=state.getFluidState();
        if(water.isFalling()||water.getOwnHeight()<.55) return null;
        Vec3 down=river;
        if(down==null) {
            // FluidState.getFlow also looks into the columns beside the fish.
            if(water.isSource()||!level.hasChunksAt(at.offset(-1,0,-1),at.offset(1,0,1))) return null;
            down=water.getFlow(level,at);
            if(down.horizontalDistanceSqr()<1e-6) return null;
        }
        Direction up=Math.abs(down.x)>=Math.abs(down.z)
                ?(down.x>0?Direction.WEST:Direction.EAST):(down.z>0?Direction.NORTH:Direction.SOUTH);
        int lip=0,end=3;
        for(int i=0;i<=end;i++) {
            BlockPos p=at.relative(up,i);
            if(!level.hasChunkAt(p)) return null;
            if(!level.getBlockState(p.above(2)).isAir()||!level.getBlockState(p.above(3)).isAir()) return null;
            var upper=level.getBlockState(p.above());
            if(lip==0) {
                // No dry gap, vertical wall or waterlogged fence in the approach.
                var lower=level.getBlockState(p);
                if(!lower.is(Blocks.WATER)||lower.getFluidState().getOwnHeight()<.55) return null;
                if(upper.isAir()) continue;
                lip=i;
                end=lip+2;
            }
            if(!upper.is(Blocks.WATER)||upper.getFluidState().getOwnHeight()<.55
                    ||upper.getFluidState().isFalling()) return null;
        }
        return lip==0?null:new TroutStep(at,up,lip,at.getY()+water.getOwnHeight(),river!=null);
    }

    boolean overChannel(BlockPos cell) {
        return cell.getX()==surface.getX()&&cell.getZ()==surface.getZ()&&cell.getY()<=surface.getY();
    }

    /** Line up within the takeoff column. Leave enough room to break the surface before
     * touching the high water, even when the lip is just one cell away. */
    Vec3 approach(Vec3 feet) {
        double back=lip==1?.18:0;
        return new Vec3(Math.clamp(surface.getX()+.5-back*up.getStepX()-feet.x,-.07,.07),
                Math.clamp(top-.15-feet.y,-.06,.12),
                Math.clamp(surface.getZ()+.5-back*up.getStepZ()-feet.z,-.07,.07));
    }

    boolean aligned(Vec3 aim,float yaw) {
        return aim.horizontalDistanceSqr()<=.035*.035&&Math.abs(aim.y)<=.045
                &&Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw-up.toYRot()))<=10F;
    }

    Vec3 impulse(Vec3 feet,float roll) {
        double gap=top-feet.y;
        if(gap<.09||gap>.20) return null;
        double dx=feet.x-surface.getX()-.5,dz=feet.z-surface.getZ()-.5;
        if(Math.abs(dx)>.5-BrookTrout.WIDTH*.5||Math.abs(dz)>.5-BrookTrout.WIDTH*.5) return null;
        double edge=lip-.5-dx*up.getStepX()-dz*up.getStepZ();
        // One tick of fish drag then air drag. Bring the nose to the lip near the apex,
        // rather than swimming through the face or sailing over the far bank.
        if(edge<.62) return null;
        double forward=Math.max(.13,(edge-BrookTrout.WIDTH*.5)/4.1);
        double vy=BrookTroutRules.leapVy(.5F+.25F*roll);
        return new Vec3(up.getStepX()*forward,vy,up.getStepZ()*forward);
    }

    static boolean inFlight(long now,long until,boolean wet,boolean collision) {
        // The launching tick can still report water. Any later wet contact ends the jump.
        return now<until&&!collision&&(!wet||until-now==BrookTrout.LEAP_TICKS);
    }
}
