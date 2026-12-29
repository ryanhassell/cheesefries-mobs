package org.realisticworldgen.fabric.fauna;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The short, reversible leg under the roof. The flock owns the original stone-backed
 * cell even if its two-wide body hangs towards one edge of that cell. */
record SwiftletFlight(SwiftletPlan.Way way,List<Vec3> out) {
    Vec3 feet() {return out.getFirst();}

    // Shared by all alternatives in a single search. Each attempt is local, but
    // an obstructed opening should not pay for every elbow at a dozen ceilings.
    static final int MAX_PROBES=192;
    static Predicate<AABB> bounded(Predicate<AABB> clear) {
        return new Predicate<>() {
            private int left=MAX_PROBES;
            @Override public boolean test(AABB box) {return left-- > 0&&clear.test(box);}
        };
    }

    // BlockCollisions looks one block past the query, including just beyond exact faces.
    static boolean loaded(LevelReader level,AABB box) {
        if(box.minY<level.getMinY()||box.maxY>level.getMinY()+level.getHeight()) return false;
        int x0=Mth.floor(box.minX-1e-7)-1,x1=Mth.floor(box.maxX+1e-7)+1;
        int z0=Mth.floor(box.minZ-1e-7)-1,z1=Mth.floor(box.maxZ+1e-7)+1;
        for(int x=x0>>4;x<=x1>>4;x++) for(int z=z0>>4;z<=z1>>4;z++)
            if(!level.hasChunk(x,z)) return false;
        return true;
    }

    static boolean clear(Entity flock,AABB box) {
        var level=flock.level();
        return loaded(level,box)&&level.getWorldBorder().isWithinBounds(box)
                &&level.noCollision(flock,box)&&dry(level,box,null);
    }

    // Called only after loaded(). Read the exact cells of the body, never a section scan.
    static boolean dry(LevelReader level,AABB box,AABB escaping) {
        for(var pos:BlockPos.betweenClosed(box.deflate(1e-7))) {
            var fluid=level.getFluidState(pos);
            if(fluid.isEmpty()) continue;
            double top=pos.getY()+fluid.getHeight(level,pos);
            if(box.minY>=top-1e-7) continue;
            // A previously flooded rest can pull free of the same liquid, never enter a new one.
            if(escaping==null||escaping.minY>=top-1e-7||!escaping.intersects(new AABB(pos))) return false;
        }
        return true;
    }

    /** Only centre, sides and corners of the original support. Never widen the habitat search.
     * A cell-wide air ray alone does not prove either a landing or a way back out. */
    static SwiftletFlight find(SwiftletPlan.Way way,AABB body,Predicate<AABB> clear) {
        var shaft=Vec3.atBottomCenterOf(way.shaft());
        if(!clear.test(body.move(shaft))) return null;
        var centre=Vec3.atBottomCenterOf(way.roost());
        var mouth=Vec3.atBottomCenterOf(way.mouth());
        for(int i=0;i<9;i++) {
            var at=centre.add(DX[i]*.5,0,DZ[i]*.5);
            if(!clear.test(body.move(at))) continue;
            if(line(body,at,mouth,clear)&&line(body,mouth,shaft,clear))
                return new SwiftletFlight(way,List.of(at,mouth,shaft));
            // The centre of a mouth can graze a wall. Try a nearby straight or elbow approach.
            var route=link(body,at,shaft,clear);
            if(route!=null) return new SwiftletFlight(way,route);
        }
        return null;
    }
    private static final int[] DX={0,-1,1,0,0,-1,-1,1,1};
    private static final int[] DZ={0,0,0,-1,1,-1,1,-1,1};

    /** A saved rest or departure may already be in rock. Try the same cell's
     * edges, then one block down. No crossing the roof or leaving this footprint.
     * Each step still uses the ordinary collision solver. */
    static List<Vec3> release(Entity flock,BlockPos home) {
        var here=flock.position();
        var box=flock.getBoundingBox();
        if(!loaded(flock.level(),box)||clear(flock,box)) return null;
        var centre=home==null?here:Vec3.atBottomCenterOf(home);
        if(Math.abs(here.x-centre.x)>.5||here.y!=centre.y||Math.abs(here.z-centre.z)>.5) return null;
        for(int down=0;down<=1;down++) for(int i=0;i<9;i++) {
            var turn=centre.add(DX[i]*.5,0,DZ[i]*.5);
            var to=turn.add(0,-down,0);
            if(!clear(flock,box.move(to.subtract(here)))) continue;
            if(down==0||turn.equals(here)) return List.of(to);
            if(peelsAway(flock,box,turn.subtract(here))) return List.of(turn,to);
        }
        return null;
    }

    // A sideways step before dropping may still be partly embedded. Refuse
    // any new obstacle and require strictly less contact at the turn.
    private static boolean peelsAway(Entity flock,AABB box,Vec3 step) {
        var swept=box.expandTowards(step);
        if(!loaded(flock.level(),swept)) return false;
        var turn=box.move(step);
        double freed=0;
        for(var shape:flock.level().getBlockCollisions(flock,swept)) for(var rock:shape.toAabbs()) {
            if(!rock.intersects(swept)) continue;
            if(!rock.intersects(box)) return false;
            freed+=volume(box.intersect(rock));
            if(rock.intersects(turn)) freed-=volume(turn.intersect(rock));
        }
        return freed>1e-7;
    }
    private static double volume(AABB box) {return box.getXsize()*box.getYsize()*box.getZsize();}

    /** Bounded to the existing roost search and mouth. Check whole swept boxes, not samples
     * of the centre. A turn may change one coordinate first, or align before climbing. */
    static List<Vec3> link(AABB body,Vec3 a,Vec3 b,Predicate<AABB> clear) {
        if(Math.abs(a.y-b.y)>SwiftletPlan.ROOST_UP
                ||Math.max(Math.abs(a.x-b.x),Math.abs(a.z-b.z))>SwiftletPlan.MOUTH_REACH+6) return null;
        if(line(body,a,b,clear)) return List.of(a,b);
        for(var axis:Direction.Axis.values()) for(int order=0;order<2;order++) {
            var p=order==0?a.with(axis,b.get(axis)):b.with(axis,a.get(axis));
            if(!p.equals(a)&&!p.equals(b)&&line(body,a,p,clear)&&line(body,p,b,clear)) return List.of(a,p,b);
        }
        return null;
    }

    private static boolean line(AABB body,Vec3 from,Vec3 to,Predicate<AABB> clear) {
        // Rising from the floor can span 32 levels. Test the tight ceiling
        // end first so a shoulder there rejects a diagonal immediately.
        if(to.y-from.y>2) {var swap=from;from=to;to=swap;}
        var d=to.subtract(from);
        // One box on an axial run. Split diagonals to bound the volume and permit close corners.
        int axes=(d.x==0?0:1)+(d.y==0?0:1)+(d.z==0?0:1);
        int n=axes<2?1:Mth.ceil(Math.max(Math.abs(d.y),Math.max(Math.abs(d.x),Math.abs(d.z))));
        var a=from;
        for(int i=1;i<=n;i++) {
            var b=i==n?to:from.lerp(to,i/(double)n);
            if(!clear.test(body.move(a).expandTowards(b.subtract(a)))) return false;
            a=b;
        }
        return true;
    }

    /** Follow the checked leg in reverse on arrival. Leave the shaft spiral and sky wheel alone. */
    List<Vec3> join(List<Vec3> route,boolean leaving) {
        var shaft=out.getLast();
        var fromHome=leaving?route:route.reversed();
        if(route.size()<3||!fromHome.getFirst().equals(Vec3.atBottomCenterOf(way.roost()))
                ||!fromHome.get(1).equals(Vec3.atBottomCenterOf(way.mouth()))||!fromHome.get(2).equals(shaft)) return route;
        int i=leaving?2:route.size()-3;
        var joined=new ArrayList<Vec3>(route.size()+1);
        if(leaving) {
            joined.addAll(out);
            while(i<route.size()&&route.get(i).equals(shaft)) i++;
            joined.addAll(route.subList(i,route.size()));
        } else {
            while(i>0&&route.get(i-1).equals(shaft)) i--;
            joined.addAll(route.subList(0,i));
            joined.addAll(out.reversed());
        }
        return joined;
    }

    /** A stream can hit a new wall after planning. Time only lack of progress on
     * one target. A long crossing that is still closing distance has no timeout. */
    static final class Progress {
        static final int STALLED=32;
        private int point=-1,stalled;
        private double best;
        void reset() {point=-1;}
        boolean advances(int waypoint,double distance) {
            if(point!=waypoint||distance<best-1.0/64) {
                point=waypoint;
                stalled=0;
                best=distance;
            }
            return ++stalled<=STALLED;
        }
    }

    /** A short flush along the clear way out when a circle centred on the stone would hit the wall. */
    List<Vec3> startle() {
        var points=new ArrayList<Vec3>();
        double left=3;
        var prev=feet();
        for(int i=1;i<out.size();i++) {
            var to=out.get(i);
            double d=prev.distanceTo(to);
            if(d>0) points.add(d<=left?to:prev.lerp(to,left/d));
            left-=d;
            if(left<=0) break;
            prev=to;
        }
        for(int i=points.size()-2;i>=0;i--) points.add(points.get(i));
        points.add(feet());
        return points;
    }
}
