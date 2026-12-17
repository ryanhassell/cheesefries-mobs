package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/** BIG FAUNA BF-B9 (2.5 item 2 and 5): where a condor lands. Two destinations, both pure over a {@link World} so twelve birds through
 *  them are tested without a level, and both CLAIMED ({@link Spots.Claims}), scored with a softmax and scanned on a column budget:
 *  <ul>
 *  <li>a LEDGE to roost on (claim kind {@link #ROOST}, capacity 1): standable rock with open sky over it and a drop beside it, the higher the
 *      better, within {@link #ROOST_R} of the ground under the bird;</li>
 *  <li>a place to land AT MEAT (claim kind {@link #LAND}, capacity {@link #LAND_CAPACITY}): open ground within {@link #LAND_R} of the piece,
 *      so a carcass is fed at by birds standing round it and not on it.</li></ul> */
public final class CondorSpots {
    private CondorSpots() {}

    /** The lane's claim kinds: BF-B9 is 75 and 80 (its second kind: the elephant took 77 and the hippo 78 in id order). */
    public static final byte ROOST=75,LAND=80;
    public static final int ROOST_CAPACITY=1,LAND_CAPACITY=2;
    public static final int ROOST_R=28,ROOST_DY=14,LAND_R=5,LAND_DY=3;
    /** Columns tested in one search (the scan's budget): a search reads at most this many columns. A flock needs more candidates than the
     *  default eight, or the ninth bird finds the eight nearest ledges held. */
    public static final int COLUMNS=200,CANDIDATES=24;
    /** How far a ledge must drop beside it to be a crag and not a mound, blocks. */
    public static final int DROP=3;
    /** The score a cell loses for each bird already holding it (PerchFinder's rule). */
    static final double CROWD=PerchFinder.CROWD;

    /** The world as the two finders read it. */
    public interface World extends Spots.Env {
        /** A ledge for a roost: standing room on rock under open sky with a drop beside it. */
        boolean ledge(BlockPos cell);
        /** Open ground to land on at meat. */
        boolean landable(BlockPos cell);
    }

    /** A cell to roost on, claimed, or null. */
    public static BlockPos findRoost(World world,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,long now) {
        return choose(world,claims,ROOST,ROOST_CAPACITY,who,from,ROOST_R,ROOST_DY,random,world::ledge,c->c.getY()*.15-.02*horizontal(c,from),now);
    }
    /** A cell to land on beside a piece of meat, claimed, or null. */
    public static BlockPos findLanding(World world,Spots.Claims claims,UUID who,BlockPos meat,RandomSource random,long now) {
        return choose(world,claims,LAND,LAND_CAPACITY,who,meat,LAND_R,LAND_DY,random,world::landable,c->-.3*horizontal(c,meat),now);
    }
    private static double horizontal(BlockPos a,BlockPos b) {return Math.hypot(a.getX()-b.getX(),a.getZ()-b.getZ());}

    /** {@link Spots#choose} with a column budget: scan, drop the crowded, softmax, claim. */
    static BlockPos choose(World world,Spots.Claims claims,byte kind,int capacity,UUID who,BlockPos from,int r,int dy,RandomSource random,
                           Predicate<BlockPos> valid,ToDoubleFunction<BlockPos> score,long now) {
        var cells=Spots.scan(world,from,r,dy,random,valid,CANDIDATES,COLUMNS);
        for(int attempt=0;attempt<3&&!cells.isEmpty();attempt++) {
            var got=Spots.pick(random,cells,c->score.applyAsDouble(c)-CROWD*claims.holders(c,kind,who,now),
                    PerchFinder.TEMP,c->claims.free(c,kind,who,capacity,now));
            if(got==null) return null;
            if(claims.claim(got,kind,who,capacity,now)) return got;
            cells=new java.util.ArrayList<>(cells);cells.remove(got);
        }
        return null;
    }

    /** The live level read as a {@link World}. */
    public record LevelWorld(LevelReader level) implements World {
        private Spots.Env env() {return new Spots.LevelEnv(level);}
        @Override public double topY(BlockPos pos) {return env().topY(pos);}
        @Override public boolean openAt(double x,double y,double z) {return env().openAt(x,y,z);}
        @Override public boolean loaded(BlockPos pos) {return level.hasChunkAt(pos);}
        private boolean free(BlockPos pos) {return level.getBlockState(pos).getCollisionShape(level,pos).isEmpty();}
        private boolean standable(BlockPos cell) {
            if(!free(cell)||!free(cell.above())) return false;
            var below=cell.below();
            return !level.getBlockState(below).getCollisionShape(level,below).isEmpty()&&level.getFluidState(below).isEmpty();
        }
        @Override public boolean landable(BlockPos cell) {return standable(cell);}
        @Override public boolean ledge(BlockPos cell) {
            if(!standable(cell)||!level.canSeeSky(cell.above())) return false;
            for(Direction d:Direction.Plane.HORIZONTAL) {
                var beside=cell.relative(d,2);
                if(free(beside.below(DROP))&&free(beside.below(DROP+1))&&free(beside.below())) return true;
            }
            return false;
        }
    }
}
