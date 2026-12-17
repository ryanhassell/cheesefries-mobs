package org.realisticworldgen.fabric.mob;

import org.realisticworldgen.planet.TermiteColonies;

/** A hungry anteater on the outskirts can head towards a colony's old mound
 * between local searches. No mound is reserved until normal feeding takes over. */
final class ColonyRoute {
    private ColonyRoute() {}

    static TermiteColonies.Colony nearest(MoundFinder.Source source,double x,double z,long avoid) {
        int cell=TermiteColonies.COLONY_CELL;
        int radius=(int)Math.ceil(TermiteColonies.REACH+MoundFinder.SEARCH);
        int bx=(int)Math.floor(x),bz=(int)Math.floor(z);
        TermiteColonies.Colony best=null;
        double score=Double.POSITIVE_INFINITY;
        for(int cz=Math.floorDiv(bz-radius,cell);cz<=Math.floorDiv(bz+radius,cell);cz++) {
            for(int cx=Math.floorDiv(bx-radius,cell);cx<=Math.floorDiv(bx+radius,cell);cx++) {
                var colony=source.cachedCell(cx,cz);
                if(colony==null||colony.none()||MoundFinder.gap(colony,x,z)>MoundFinder.SEARCH)continue;
                double dist=Math.hypot(colony.x()-x,colony.z()-z);
                if(dist<=MoundFinder.LEG)continue;
                double cost=dist+(colony.id()==avoid?2*radius:0);
                if(cost<score) {
                    best=colony;
                    score=cost;
                }
            }
        }
        return best;
    }
}
