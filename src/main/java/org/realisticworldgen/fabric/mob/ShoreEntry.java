package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Predicate;

/** Entering from land requires a clear surface, even for a one-block-deep pool.
 *  Filter before picking so ice and waterlogged solids cannot fill the shortlist. */
final class ShoreEntry implements Spots.Env {
    private final Level level;
    private final Spots.LevelEnv env;
    private final int cx,cz;
    private final BlockGetter[] chunks=new BlockGetter[9];
    private int checked;

    ShoreEntry(Level level,BlockPos from) {
        this.level=level;
        env=new Spots.LevelEnv(level);
        cx=from.getX()>>4;
        cz=from.getZ()>>4;
    }

    private static BlockGetter ready(Level level,int x,int z) {
        return level.hasChunk(x,z)?level.getChunkSource().getChunkNow(x,z):null;
    }

    // Remember ready chunks and misses only for this search.
    private BlockGetter column(BlockPos p) {
        int x=p.getX()>>4,z=p.getZ()>>4,dx=x-cx,dz=z-cz;
        if(dx< -1||dx>1||dz< -1||dz>1) return ready(level,x,z);
        int i=(dz+1)*3+dx+1;
        if((checked&(1<<i))==0) {
            chunks[i]=ready(level,x,z);
            checked|=1<<i;
        }
        return chunks[i];
    }

    @Override public boolean loaded(BlockPos p) {return column(p)!=null;}
    @Override public double topY(BlockPos p) {return env.topY(p);}
    @Override public boolean openAt(double x,double y,double z) {return env.openAt(x,y,z);}

    // The reverse trip needs a dry landing next to at least one accessible water cell.
    boolean landing(BlockPos p) {
        var bank=column(p);
        if(bank==null||!level.isInValidBounds(p)||!bank.getBlockState(p).isAir()
                ||!bank.getBlockState(p.below()).isSolidRender()||!bank.getFluidState(p).isEmpty()) return false;
        for(var side:Direction.Plane.HORIZONTAL) {
            var edge=p.relative(side);
            if(open(level,column(edge),edge)) return true;
        }
        return false;
    }

    static boolean open(Level level,BlockPos p) {
        return p!=null&&open(level,ready(level,p.getX()>>4,p.getZ()>>4),p);
    }

    private static boolean open(Level level,BlockGetter chunk,BlockPos p) {
        if(chunk==null||!level.isInValidBounds(p)) return false;
        return chunk.getFluidState(p).is(FluidTags.WATER)&&clear(level,p,chunk.getBlockState(p),chunk.getBlockState(p.above()));
    }

    static boolean clear(BlockGetter level,BlockPos p,BlockState water,BlockState head) {
        return head.getFluidState().isEmpty()&&head.getCollisionShape(level,p.above()).isEmpty()
                &&water.getCollisionShape(level,p).isEmpty();
    }

    static BlockPos find(Level level,BlockPos from,int reach,int down,int up,RandomSource random) {
        var scan=new ShoreEntry(level,from);
        int lo=from.getY()-down,hi=from.getY()+up;
        var entries=Spots.scan(scan,from,reach,Math.max(down,up),random,
                p->p.getY()>=lo&&p.getY()<=hi&&open(level,scan.column(p),p),Spots.K_DEFAULT);
        // Keep the shared water finder's distance and shore preference. Unknown is not dry land.
        Predicate<BlockPos> wetOrUnknown=p->{
            var chunk=scan.column(p);
            return chunk==null||chunk.getFluidState(p).is(FluidTags.WATER);
        };
        return Spots.pick(random,entries,p->-Math.sqrt(p.distSqr(from))
                -(MobBehaviour.shore(wetOrUnknown,p)?0:MobBehaviour.OPEN_WATER_PENALTY),MobBehaviour.WATER_TEMP);
    }
}
