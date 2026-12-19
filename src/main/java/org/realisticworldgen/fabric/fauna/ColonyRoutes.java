package org.realisticworldgen.fabric.fauna;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.CaveEnvironment;
import org.realisticworldgen.planet.CaveSolver;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.SolverCarve;

/** Immutable flight paths along the existing passage graph. No registry siting, terrain edits or chunk reads. */
public final class ColonyRoutes {
    private ColonyRoutes() {}
    public enum Kind { BATS, OILBIRDS }
    public static final int DEEP_ROOMS=6;
    public record Hall(int segment,int system,Vec3 center,double radius,double humid,double draught,
                       double exchange,double cold,double cover,double sky,double light) {
        boolean dark() {return light>radius+6&&cover>=12;}
        boolean bat() {
            return dark()&&radius>=7&&humid>=.30&&draught<.25&&exchange>=.25&&cold<.45&&sky<=84;
        }
        boolean deep() {return dark()&&radius>=8&&sky>84&&Double.isFinite(sky);}
    }
    public record Route(Kind kind,Hall room,SolverCarve.Mouth opening,List<Vec3> points) {
        public Route {points=List.copyOf(points);}
        public Vec3 home() {return points.getFirst();}
        public Vec3 mouth() {return points.getLast();}
    }

    private static Vec3 vertex(CaveSolver solver,int id) {
        return new Vec3(solver.vx(id),solver.vy(id),solver.vz(id));
    }

    /** Pick at most one colony of each kind in a solver system. Daylight is measured
     *  from all surface mouths, even if the chosen flight path has to make a detour. */
    public static List<Route> plan(PlanetModel model) {
        var env=CaveEnvironment.of(model);
        var solver=env.carve().solver();
        var systems=new TreeMap<Integer,List<SolverCarve.Mouth>>();
        for(var m:env.carve().mouths()) if(m.top()>model.config.seaLevel())
            systems.computeIfAbsent(m.system(),i->new ArrayList<>()).add(m);
        var rooms=new HashMap<Integer,List<Hall>>();
        var passages=new HashMap<Integer,List<Integer>>();
        var counts=new HashMap<Integer,Integer>();
        for(int s=0;s<solver.segmentCount();s++) {
            int id=solver.system(s);
            if(!systems.containsKey(id))continue;
            if(solver.type(s)==CaveSolver.Type.ROOM) counts.merge(id,1,Integer::sum);
            if(solver.water(s)==CaveSolver.Water.FLOODED)continue;
            passages.computeIfAbsent(id,i->new ArrayList<>()).add(s);
            if(solver.type(s)!=CaveSolver.Type.ROOM)continue;
            var seg=env.seg(s);
            if(seg.radius()<7||seg.cover()<12)continue;
            Vec3 v=vertex(solver,solver.vertexA(s)).lerp(vertex(solver,solver.vertexB(s)),.5);
            double sky=Double.POSITIVE_INFINITY,light=sky;
            for(var m:systems.get(id)) {
                double dist=Math.hypot(m.x()-v.x,m.z()-v.z);
                sky=Math.min(sky,dist);
                if(m.skylight())light=Math.min(light,dist);
            }
            var hall=new Hall(s,id,v,seg.radius(),seg.humidity(),seg.draughtPotential(),seg.airExchange(),
                    seg.cold(),seg.cover(),sky,light);
            if(hall.bat()||hall.deep()) rooms.computeIfAbsent(id,i->new ArrayList<>()).add(hall);
        }
        var result=new ArrayList<Route>();
        for(var entry:systems.entrySet()) {
            int id=entry.getKey();
            if(!rooms.containsKey(id))continue;
            var choices=rooms.get(id);
            choices.sort(Comparator.comparingDouble(Hall::radius).reversed().thenComparingInt(Hall::segment));
            var paths=new HashMap<Integer,List<Integer>>();
            for(int s:passages.get(id)) {
                int a=solver.vertexA(s),b=solver.vertexB(s);
                paths.computeIfAbsent(a,i->new ArrayList<>()).add(b);
                paths.computeIfAbsent(b,i->new ArrayList<>()).add(a);
            }
            for(var kind:Kind.values()) {
                if(kind==Kind.OILBIRDS&&counts.get(id)<DEEP_ROOMS)continue;
                for(var room:choices) {
                    if(kind==Kind.BATS?!room.bat():!room.deep())continue;
                    var exits=new ArrayList<SolverCarve.Mouth>();
                    for(var mouth:entry.getValue()) {
                        if(kind==Kind.BATS) {
                            if(Math.hypot(room.center.x-mouth.x(),room.center.z-mouth.z())>84)continue;
                        } else if(!MobSpawns.rainforestColumn(model,(int)Math.floor(mouth.x()),(int)Math.floor(mouth.z())))continue;
                        exits.add(mouth);
                    }
                    exits.sort(Comparator.comparingDouble(m->room.center.distanceToSqr(m.x(),m.y0(),m.z())));
                    var route=trace(solver,paths,room,exits,kind);
                    if(route!=null) {result.add(route);break;}
                }
            }
        }
        return List.copyOf(result);
    }

    private static Route trace(CaveSolver solver,Map<Integer,List<Integer>> paths,Hall room,
                               List<SolverCarve.Mouth> exits,Kind kind) {
        if(exits.isEmpty())return null;
        var back=new HashMap<Integer,Integer>();
        var queue=new ArrayDeque<Integer>();
        for(int root:new int[]{solver.vertexA(room.segment),solver.vertexB(room.segment)}) {
            queue.add(root);
            back.put(root,-1);
        }
        while(!queue.isEmpty()) {
            int v=queue.remove();
            for(int w:paths.getOrDefault(v,List.of()))if(back.putIfAbsent(w,v)==null)queue.add(w);
        }
        for(var m:exits) {
            int v=m.vertex();
            if(m.skylight()) {
                if(solver.water(m.segment())==CaveSolver.Water.FLOODED)continue;
                int a=solver.vertexA(m.segment()),b=solver.vertexB(m.segment());
                v=back.containsKey(a)&&(!back.containsKey(b)||vertex(solver,a).distanceToSqr(m.x(),m.y0(),m.z())<
                        vertex(solver,b).distanceToSqr(m.x(),m.y0(),m.z()))?a:b;
            }
            if(!back.containsKey(v))continue;
            var points=new ArrayList<Vec3>();
            points.add(new Vec3(m.x(),m.top()+1,m.z()));
            points.add(new Vec3(m.x(),m.y0(),m.z()));
            for(;v>=0;v=back.get(v)) {
                Vec3 at=vertex(solver,v);
                if(at.distanceToSqr(points.getLast())>.01)points.add(at);
            }
            points.add(room.center.add(0,Math.min(3,room.radius*.4),0));
            return new Route(kind,room,m,points.reversed());
        }
        return null;
    }
}
