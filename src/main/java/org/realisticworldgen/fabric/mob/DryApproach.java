package org.realisticworldgen.fabric.mob;

import org.realisticworldgen.fabric.Heights;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.planet.TermiteMounds;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.BiPredicate;

/** A waypoint for an anteater between local feeding searches. Routes never
 * reserve mounds, survey cold tiles or bring chunks into memory. */
record DryApproach(double x,double z) {
    private static final int RADIUS=208;

    static DryApproach choose(ServerLevel level,MoundFinder.Source source,double x,double z,long avoid,long skip,
                              java.util.function.Predicate<TermiteMounds.Mound> hasWall) {
        var colony=ColonyRoute.nearest(source,x,z,avoid);
        var sites=new ArrayList<TermiteMounds.Mound>();
        int tile=TermiteMounds.TILE_SIZE;
        for(int tz=Math.floorDiv((int)Math.floor(z)-RADIUS,tile);tz<=Math.floorDiv((int)Math.floor(z)+RADIUS,tile);tz++) {
            for(int tx=Math.floorDiv((int)Math.floor(x)-RADIUS,tile);tx<=Math.floorDiv((int)Math.floor(x)+RADIUS,tile);tx++) {
                var known=source.cachedTile(tx,tz);
                if(known==null)continue;
                for(var mound:known) {
                    double distance=Math.hypot(mound.x()-x,mound.z()-z);
                    if(distance>MoundFinder.LEG&&distance<=RADIUS&&mound.seed()!=skip&&mound.colony()!=0)sites.add(mound);
                }
            }
        }
        sites.sort(Comparator.comparingDouble(m->Math.hypot(m.x()-x,m.z()-z)+(m.colony()==avoid?2*RADIUS:0)));
        for(int i=0;i<Math.min(6,sites.size());i++) {
            var m=sites.get(i);
            if(clear(level,x,z,m.x(),m.z())&&hasWall.test(m))return new DryApproach(m.x(),m.z());
        }
        if(colony==null||!clear(level,x,z,colony.x(),colony.z()))return null;
        return new DryApproach(colony.x(),colony.z());
    }

    static boolean clear(ServerLevel level,double x,double z,double endX,double endZ) {
        return passable(x,z,endX,endZ,(bx,bz)->{
            if(!level.hasChunkAt(new BlockPos(bx,0,bz)))return false;
            int y=Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,bx,bz);
            return !level.getFluidState(new BlockPos(bx,y-1,bz)).isEmpty();
        });
    }

    /** Two wet samples in succession indicate a broad channel. Ignore a single puddle. */
    static boolean passable(double x,double z,double endX,double endZ,BiPredicate<Integer,Integer> wet) {
        int steps=(int)Math.ceil(Math.hypot(endX-x,endZ-z)/4);
        boolean previous=false;
        for(int n=1;n<=steps;n++) {
            double t=n/(double)steps;
            boolean water=wet.test((int)Math.floor(x+(endX-x)*t),(int)Math.floor(z+(endZ-z)*t));
            if(previous&&water)return false;
            previous=water;
        }
        return true;
    }
}
