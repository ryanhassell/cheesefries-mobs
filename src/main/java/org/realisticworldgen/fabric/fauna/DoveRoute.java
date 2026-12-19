package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.planet.Deposit;
import org.realisticworldgen.planet.Deposits;
import org.realisticworldgen.planet.PlanetModel;

import java.util.ArrayList;
import java.util.List;

/** A straight commute over a valley. Only after both ends are known do we consult geology. */
final class DoveRoute {
    static final int MARGIN=32, MAX_COVER=64, ARC=16;
    interface Ground {double height(int x,int z);}
    record Leg(Vec3 start, Vec3 finish) {}
    record Flight(List<Vec3> path, Vec3 centre, Vec3 drift) {
        boolean confused() {return centre!=null;}
    }

    static Flight plan(PlanetModel model, Leg leg, Vec3 wind, int seed) {
        if(model==null) return straight(leg);
        Vec3 a=leg.start, b=leg.finish;
        var nearby=Deposits.of(model).near((int)Math.floor(Math.min(a.x,b.x))-MARGIN,
                (int)Math.floor(Math.min(a.z,b.z))-MARGIN,(int)Math.ceil(Math.max(a.x,b.x))+MARGIN,
                (int)Math.ceil(Math.max(a.z,b.z))+MARGIN);
        return cross(leg,wind,seed,nearby,(x,z)->model.column(x,z).height());
    }

    static Flight straight(Leg leg) {return new Flight(List.of(leg.start,leg.finish),null,Vec3.ZERO);}

    static Flight cross(Leg leg, Vec3 wind, int seed, List<Deposit> nearby, Ground terrain) {
        Vec3 a=leg.start;
        Vec3 delta=leg.finish.subtract(a).multiply(1,0,1);
        double length=delta.length();
        Vec3 forward=delta.normalize();
        double entry=Double.POSITIVE_INFINITY;
        for(var d:nearby) {
            if(d.type!=Deposits.Type.SKARN_IRON) continue;
            double x=d.x-a.x,z=d.z-a.z;
            double radius=Math.max(d.a,d.b)+MARGIN;
            double along=x*forward.x+z*forward.z,side=x*forward.z-z*forward.x;
            if(Math.abs(side)>=radius) continue;
            // Entry only. A route wholly inside the zone never reveals its centre.
            double t=along-Math.sqrt(radius*radius-side*side);
            if(t<0 || t>length || t>=entry) continue;
            if(terrain.height((int)Math.floor(d.x),(int)Math.floor(d.z))-(d.y+d.c)<=MAX_COVER) entry=t;
        }
        if(!Double.isFinite(entry)||length<1) return straight(leg);
        Vec3 edge=a.lerp(leg.finish,entry/length);
        double radius=13+Math.floorMod(seed,3);
        Vec3 normal=new Vec3(-forward.z,0,forward.x).scale((seed&4)==0?1:-1);
        Vec3 centre=edge.add(normal.scale(radius));
        Vec3 breeze=wind.multiply(1,0,1);
        Vec3 drift=(breeze.lengthSqr()<1e-6?forward:breeze.normalize()).scale(9);
        List<Vec3> points=new ArrayList<>();
        points.add(a);
        for(int i=0;i<=ARC;i++) {
            double fraction=(double)i/ARC, angle=fraction*Math.PI*2;
            points.add(centre.add(drift.scale(fraction)).add(forward.scale(radius*Math.sin(angle)))
                    .subtract(normal.scale(radius*Math.cos(angle))).add(0,1.25*Math.sin(2*angle),0));
        }
        if(length-entry>32) points.add(a.lerp(leg.finish,(entry+24)/length));
        points.add(leg.finish);
        return new Flight(List.copyOf(points),centre,drift);
    }

    private DoveRoute() {}
}
