package org.realisticworldgen.fabric.fauna;

import java.util.List;
import net.minecraft.world.phys.Vec3;
import static org.realisticworldgen.fabric.fauna.ColonyRoutes.Kind;

/** Position on the connected passage graph, driven by the sky clock. A late observer
 *  sees the same stage as someone waiting at the mouth since daylight. */
public final class CaveFlight {
    private CaveFlight() {}
    /** Passages can grow speleothems after the solver placed its centreline.
     *  Bend around the obstruction in loaded space. Never dig or force-load a passage. */
    public static Vec3 clear(net.minecraft.world.level.Level level,Vec3 at) {
        var center=net.minecraft.core.BlockPos.containing(at);
        if(!level.hasChunkAt(center))return null;
        if(level.getBlockState(center).isAir())return at;
        Vec3 best=null;
        double distance=13;
        for(var p:net.minecraft.core.BlockPos.withinManhattan(center,4)) {
            var point=Vec3.atCenterOf(p);
            double d=point.distanceToSqr(at);
            if(d>=distance||!level.hasChunkAt(p)||!level.getBlockState(p).isAir())continue;
            best=point;
            distance=d;
        }
        return best;
    }

    public enum Phase { ROOST, OUT, SPIRAL, AWAY, RETURN }
    public record Sample(Phase phase,Vec3 at,Vec3 forward) {}
    public static final class Path {
        private final ColonyRoutes.Route route;
        private final double[] distance;
        private final double length;
        public Path(ColonyRoutes.Route route) {
            this.route=route;
            var points=route.points();
            distance=new double[points.size()];
            for(int i=1;i<distance.length;i++)distance[i]=distance[i-1]+points.get(i-1).distanceTo(points.get(i));
            length=distance[distance.length-1];
        }
        public ColonyRoutes.Route route() {return route;}
        public double length() {return length;}
        public Sample at(long clock) {
            int t=Math.floorMod(clock,24000);
            boolean bats=route.kind()==Kind.BATS;
            int out=bats?12000:13500;
            int back=bats?22500:22000;
            if(t<out||t>=back+1000)return new Sample(Phase.ROOST,route.home(),Vec3.ZERO);
            if(t>=back)return pass(Phase.RETURN,1-(t-back)/1000.0);
            if(t>=out+1000)return new Sample(Phase.AWAY,route.mouth(),Vec3.ZERO);
            int duration=bats?Math.max(120,Math.min(400,(int)Math.ceil(length/.42))):1000;
            if(t<out+duration)return pass(Phase.OUT,(t-out)/(double)duration);
            return new Sample(Phase.SPIRAL,route.mouth(),new Vec3(0,1,0));
        }

        private Sample pass(Phase phase,double fraction) {
            double wanted=length*fraction;
            List<Vec3> points=route.points();
            int hi=1;
            while(hi<distance.length-1&&distance[hi]<wanted)hi++;
            var start=points.get(hi-1);
            var end=points.get(hi);
            double portion=(wanted-distance[hi-1])/Math.max(1e-8,distance[hi]-distance[hi-1]);
            var forward=(phase==Phase.RETURN?start.subtract(end):end.subtract(start)).normalize();
            return new Sample(phase,start.lerp(end,portion),forward);
        }
    }
}
