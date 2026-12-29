package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** SMALL FAUNA 2 (SF2-20, design 2.14). The cave swiftlets' PLAN, pure over {@link World}: when the flock comes and goes, where it
 *  roosts (a bounded scan), and the routes it flies (in from the sky, wheeling over the pit, down into the cave, out again).
 *  Nothing here touches an entity or a level, so a test builds a small stone world and asserts on the geometry.
 *
 *  <ul>
 *  <li><b>Day.</b> DUSK is day time 11500 to 13500, DAWN 22500 to 500. A flock stocked from dusk to dawn is a NIGHT flock (16 to 40
 *      birds) that leaves at dawn; one stocked by day is a DAY flock (6 to 10) that stays and roosts.</li>
 *  <li><b>Roost.</b> A stone ceiling with 6 blocks of air in the column, no sky straight above, sky within 16 sideways
 *      ({@link MobSpawns#roost}), found once per flock from at most {@link #ROOST_COLUMNS} columns and {@link #ROOST_UP} blocks
 *      up. A roost counts only if there is a {@link Way} out of it: an air line to a cell that sees the sky (the cave mouth or the
 *      pit), and the open column up from there.</li>
 *  <li><b>Routes.</b> Waypoints in the flock's own feet frame. {@link #arrival} is sky, wheel over the mouth, spiral down inside
 *      the shaft, along the cave to the ceiling; {@link #departure} is the same backwards and out 64 blocks.</li>
 *  </ul> */
public final class SwiftletPlan {
    private SwiftletPlan() {}

    /** The world as the plan sees it: whole-block reads, no entity. */
    public interface World {
        /** A cell a bird can fly through (no collision, no fluid). */
        boolean air(int x,int y,int z);
        /** A stone ceiling or wall a cup glues to and a roost hangs under. */
        boolean stone(int x,int y,int z);
        /** Nothing above the cell up to the sky. */
        boolean sky(int x,int y,int z);
        /** The first free height over the column ({@code MOTION_BLOCKING}). */
        int surface(int x,int z);
    }

    /** Day time: dusk streams in, dawn streams out (design 2.14). */
    public static final int DUSK_FROM=11500,DUSK_TO=13500,DAWN_FROM=22500,DAWN_TO=500;
    /** A roost is found from at most this many columns, each read this far up; the air under it is read this far down. */
    public static final int ROOST_COLUMNS=24,ROOST_UP=32,ROOST_DOWN=16,ROOST_REACH=4;
    /** A stocked night flock begins this far out in the sky (blocks), a dawn flock leaves this far (and is discarded). */
    public static final int SKY_MIN=30,SKY_MAX=60,OUT_FAR=64;
    /** It wheels over the pit this many ticks before it goes in. */
    public static final int WHEEL_MIN=200,WHEEL_MAX=400;
    /** The wheel over the mouth: its radius (blocks). */
    public static final double WHEEL_RADIUS=6;
    /** The cave mouth is looked for out to this many blocks from the roost sideways (design: sky within 16). */
    public static final int MOUTH_REACH=16;
    /** Counts: a night flock and a day roost flock. */
    public static final int NIGHT_MIN=16,NIGHT_MAX=40,DAY_MIN=6,DAY_MAX=10;

    public enum Kind {NIGHT,DAY}

    // ---------------------------------------------------------------- the clock

    public static long timeOfDay(long clock) {return Math.floorMod(clock,24000L);}
    public static boolean isDusk(long clock) {long t=timeOfDay(clock);return t>=DUSK_FROM&&t<DUSK_TO;}
    public static boolean isDawn(long clock) {long t=timeOfDay(clock);return t>=DAWN_FROM||t<DAWN_TO;}
    /** From the start of dusk to the start of dawn: the hours a night flock is in the cave. */
    public static boolean isNightWindow(long clock) {long t=timeOfDay(clock);return t>=DUSK_FROM&&t<DAWN_FROM;}
    /** A flock stocked at this time of day. */
    public static Kind kindAt(long clock) {return isNightWindow(clock)?Kind.NIGHT:Kind.DAY;}
    /** Whether a flock of this kind goes out to the sky now: only a night flock, and only once the night window is over. */
    public static boolean leaves(Kind kind,long clock) {return kind==Kind.NIGHT&&!isNightWindow(clock);}
    /** Whether a flock stocked now comes in from the sky (dusk) rather than being already in the cave. */
    public static boolean streamsIn(Kind kind,long clock) {return kind==Kind.NIGHT&&isDusk(clock);}
    public static int rollCount(RandomSource random,Kind kind) {
        return kind==Kind.NIGHT?BirdFlock.rollCount(random,NIGHT_MIN,NIGHT_MAX):BirdFlock.rollCount(random,DAY_MIN,DAY_MAX);
    }
    /** 200 to 400 ticks of wheeling. */
    public static int rollWheel(RandomSource random) {return WHEEL_MIN+random.nextInt(WHEEL_MAX-WHEEL_MIN+1);}

    // ---------------------------------------------------------------- the way out of a roost

    /** From a roost cell to the sky: {@code mouth} is a cell that sees the sky (the cave mouth or the pit floor) joined to the roost by an
     *  air line, {@code shaft} the middle of the opening round it (the birds spiral round that, not along the wall), {@code rim} the height above the rim of the opening, {@code spiral} the radius a bird can spiral at inside the shaft. */
    public record Way(BlockPos roost,BlockPos mouth,BlockPos shaft,int rim,double spiral) {}

    /** The ceiling roost cells (the air cell under the stone) among at most {@link #ROOST_COLUMNS} columns round {@code from}. The columns
     *  are the ones nearest {@code from} within {@link #ROOST_REACH}, in a random order: a flock is stocked inside the cave, so the cave's
     *  own columns are read first. Up to {@code k} cells, one per column. */
    public static List<BlockPos> roosts(World w,BlockPos from,RandomSource random,int k) {
        // each column carries ONE fixed sort key {dx, dz, key}: nearest first, ties shuffled by a random jitter below one ring. The jitter
        // is drawn once per column BEFORE the sort: a comparator that draws random numbers breaks the Comparator contract and TimSort throws.
        var columns=new ArrayList<double[]>();
        for(int dx=-ROOST_REACH;dx<=ROOST_REACH;dx++) for(int dz=-ROOST_REACH;dz<=ROOST_REACH;dz++)
            columns.add(new double[]{dx,dz,Math.hypot(dx,dz)+random.nextDouble()*.9});
        columns.sort(java.util.Comparator.comparingDouble(c->c[2]));
        var hits=new ArrayList<BlockPos>();
        for(int i=0;i<Math.min(ROOST_COLUMNS,columns.size())&&hits.size()<k;i++) {
            int x=from.getX()+(int)columns.get(i)[0],z=from.getZ()+(int)columns.get(i)[1];
            var cell=ceilingCell(w,x,from.getY(),z);
            if(cell!=null) hits.add(cell);
        }
        return hits;
    }
    /** The air cell under a stone ceiling in this column, going up from {@code y} through at most {@link #ROOST_UP} cells of air, when
     *  the cell passes {@link MobSpawns#roost}; else null. */
    public static BlockPos ceilingCell(World w,int x,int y,int z) {
        if(!w.air(x,y,z)) return null;
        int up=0;
        while(up<ROOST_UP&&w.air(x,y+up+1,z)) up++;
        if(!w.stone(x,y+up+1,z)) return null;
        int cy=y+up;
        int down=0;
        while(down<ROOST_DOWN&&w.air(x,cy-down-1,z)) down++;
        // the headroom under the ceiling counts from the cell itself; the roost rule wants it as the column of air round the cell
        if(!MobSpawns.roost(0,true,down,w.sky(x,cy,z),skyBeside(w,x,cy,z))) return null;
        return new BlockPos(x,cy,z);
    }
    private static boolean skyBeside(World w,int x,int y,int z) {
        for(int r=4;r<=MobSpawns.ROOST_SKY;r+=4) for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++)
            if((dx!=0||dz!=0)&&w.sky(x+dx*r,y,z+dz*r)) return true;
        return false;
    }
    /** The headroom under the roost cell (air cells, to {@link #ROOST_DOWN}). */
    public static int headroom(World w,BlockPos cell) {
        int down=0;
        while(down<ROOST_DOWN&&w.air(cell.getX(),cell.getY()-down-1,cell.getZ())) down++;
        return down;
    }
    /** The way out of a roost, or null when there is none (a sealed room never roosts a flock). The mouth is the nearest cell, within
     *  {@link #MOUTH_REACH} sideways and 2 up or down, that sees the sky and is joined to the roost by an air line. */
    public static Way way(World w,BlockPos roost,RandomSource random) {
        int[][] dirs={{1,0},{1,1},{0,1},{-1,1},{-1,0},{-1,-1},{0,-1},{1,-1}};
        int start=random.nextInt(dirs.length);
        for(int r=2;r<=MOUTH_REACH;r++) for(int k=0;k<dirs.length;k++) {
            var d=dirs[(start+k)%dirs.length];
            for(int dy:new int[]{0,-1,1,-2,2}) {
                int mx=roost.getX()+d[0]*r,my=roost.getY()+dy,mz=roost.getZ()+d[1]*r;
                if(!w.air(mx,my,mz)||!w.sky(mx,my,mz)||!airLine(w,roost,new BlockPos(mx,my,mz))) continue;
                var mouth=new BlockPos(mx,my,mz);
                var shaft=shaftCentre(w,mouth);
                return new Way(roost,mouth,shaft,rim(w,shaft),shaftRadius(w,shaft));
            }
        }
        return null;
    }
    /** The middle of the open sky-lit cells round the mouth at its own level (a window of 13 by 13), when an air line joins it to the mouth. */
    static BlockPos shaftCentre(World w,BlockPos mouth) {
        long sx=0,sz=0,n=0;
        for(int dx=-6;dx<=6;dx++) for(int dz=-6;dz<=6;dz++) {
            int x=mouth.getX()+dx,z=mouth.getZ()+dz;
            if(w.air(x,mouth.getY(),z)&&w.sky(x,mouth.getY(),z)) {sx+=x;sz+=z;n++;}
        }
        if(n==0) return mouth;
        var c=new BlockPos(Math.round((float)sx/n),mouth.getY(),Math.round((float)sz/n));
        return w.air(c.getX(),c.getY(),c.getZ())&&w.sky(c.getX(),c.getY(),c.getZ())&&airLine(w,mouth,c)?c:mouth;
    }
    /** Whether every cell on the straight line between two cells is air. */
    public static boolean airLine(World w,BlockPos a,BlockPos b) {
        int n=Math.max(Math.max(Math.abs(b.getX()-a.getX()),Math.abs(b.getY()-a.getY())),Math.abs(b.getZ()-a.getZ()));
        for(int i=0;i<=n;i++) {
            double s=n==0?0:(double)i/n;
            if(!w.air(Mth.floor(a.getX()+.5+(b.getX()-a.getX())*s),Mth.floor(a.getY()+.5+(b.getY()-a.getY())*s),
                    Mth.floor(a.getZ()+.5+(b.getZ()-a.getZ())*s))) return false;
        }
        return true;
    }
    /** The height of the highest ground round the mouth within 6 (a ring of 8 points at 3 and 6, and the mouth), plus 3: above the rim. */
    static int rim(World w,BlockPos mouth) {
        int top=w.surface(mouth.getX(),mouth.getZ());
        for(int r=3;r<=6;r+=3) for(int i=0;i<8;i++) {
            double a=i*Math.PI/4;
            top=Math.max(top,w.surface(mouth.getX()+(int)Math.round(Math.cos(a)*r),mouth.getZ()+(int)Math.round(Math.sin(a)*r)));
        }
        return Math.max(top+3,mouth.getY()+3);
    }
    /** The radius a bird can spiral at in the shaft over the mouth: the nearest rock on 8 bearings one cell above the mouth, less one, to 3. */
    static double shaftRadius(World w,BlockPos mouth) {
        double near=6;
        for(int i=0;i<8;i++) {
            double a=i*Math.PI/4;
            for(int r=1;r<=6;r++) {
                if(!w.air(mouth.getX()+(int)Math.round(Math.cos(a)*r),mouth.getY()+1,mouth.getZ()+(int)Math.round(Math.sin(a)*r))) {near=Math.min(near,r);break;}
            }
        }
        return Math.clamp(near-1,0,3);
    }

    /** A roost and its way: of {@code from}'s roost cells those with a way out, one by a soft pick on headroom and nearness, never one
     *  {@code free} refuses (a cell another flock holds). Null when there is none. */
    public static Way pickRoost(World w,BlockPos from,RandomSource random,Predicate<BlockPos> free) {
        return pickRoost(w,from,random,free,way->way);
    }
    /** Keep the original soft pick. If its path cannot fit the flock, only retry other
     * free candidates in their original near-first order. Do not expand the search. */
    static <T> T pickRoost(World w,BlockPos from,RandomSource random,Predicate<BlockPos> free,
                         java.util.function.Function<Way,T> fit) {
        var ways=new ArrayList<Way>();
        for(var cell:roosts(w,from,random,12)) {
            var way=way(w,cell,random);
            if(way!=null) ways.add(way);
        }
        if(ways.isEmpty()) return null;
        var cells=new ArrayList<BlockPos>();
        for(var way:ways) cells.add(way.roost());
        var got=Spots.pick(random,cells,c->headroom(w,c)*.25-Math.hypot(c.getX()-from.getX(),c.getZ()-from.getZ())/8.0,1.5,free);
        if(got==null) return null;
        for(var way:ways) if(way.roost().equals(got)) {
            T route=fit.apply(way);
            if(route!=null) return route;
            break;
        }
        for(var way:ways) if(!way.roost().equals(got)&&(free==null||free.test(way.roost()))) {
            T route=fit.apply(way);
            if(route!=null) return route;
        }
        return null;
    }

    // ---------------------------------------------------------------- routes

    /** The cruising height from a point out to the mouth: the highest ground on the way plus 4, never under {@code floor}. */
    static int cruise(World w,double fromX,double fromZ,double toX,double toZ,int floor) {
        int top=floor;
        int steps=Math.max(1,(int)Math.ceil(Math.hypot(toX-fromX,toZ-fromZ)/4));
        for(int i=0;i<=steps;i++) {
            double s=(double)i/steps;
            top=Math.max(top,w.surface(Mth.floor(fromX+(toX-fromX)*s),Mth.floor(fromZ+(toZ-fromZ)*s))+4);
        }
        return top;
    }
    private static Vec3 above(Way way,double y) {return new Vec3(way.shaft().getX()+.5,y,way.shaft().getZ()+.5);}

    /** A start in the sky {@code SKY_MIN} to {@code SKY_MAX} blocks from the mouth, on a bearing whose cruising height stays within 40 of the
     *  rim, from {@code allowed} (a bearing is refused when its point is in an unloaded chunk). Falls back to straight above the rim. */
    public static Vec3 skyStart(World w,Way way,RandomSource random,Predicate<Vec3> allowed) {
        double base=random.nextDouble()*Math.PI*2;
        for(int i=0;i<8;i++) {
            double a=base+i*Math.PI/4,d=SKY_MIN+random.nextInt(SKY_MAX-SKY_MIN+1);
            double x=way.shaft().getX()+.5+Math.cos(a)*d,z=way.shaft().getZ()+.5+Math.sin(a)*d;
            int h=cruise(w,x,z,way.shaft().getX()+.5,way.shaft().getZ()+.5,way.rim());
            if(h-way.rim()>40) continue;
            var at=new Vec3(x,h,z);
            if(allowed.test(at)) return at;
        }
        return above(way,way.rim()+SKY_MIN*.6);
    }
    /** The points of a circle of {@link #WHEEL_RADIUS} round the mouth at height {@code y}, starting at the point nearest {@code from}, going
     *  round until the path is {@code ticks} long at {@link BirdFlock#STREAM_SPEED}. */
    public static List<Vec3> wheel(Way way,Vec3 from,double y,int ticks) {
        double cx=way.shaft().getX()+.5,cz=way.shaft().getZ()+.5;
        double a0=Math.atan2(from.z-cz,from.x-cx);
        double length=ticks*BirdFlock.STREAM_SPEED;
        double step=Math.PI/9; // 20 degrees: a chord of about 2.1 blocks, just over the waypoint reach
        int n=(int)Math.ceil(length/(WHEEL_RADIUS*step));
        var out=new ArrayList<Vec3>();
        for(int i=0;i<n;i++) out.add(new Vec3(cx+Math.cos(a0+i*step)*WHEEL_RADIUS,y,cz+Math.sin(a0+i*step)*WHEEL_RADIUS));
        return out;
    }
    /** The spiral down inside the shaft from height {@code top} to the mouth cell, then the line along the cave to the roost cell. */
    public static List<Vec3> descent(World w,Way way,double top) {
        var out=new ArrayList<Vec3>();
        double cx=way.shaft().getX()+.5,cz=way.shaft().getZ()+.5,floor=way.mouth().getY();
        double drop=Math.max(0,top-floor);
        int turns=Math.clamp((int)Math.round(drop/12),1,4);
        int n=turns*8;
        for(int i=1;i<=n;i++) {
            double s=(double)i/n,a=s*turns*Math.PI*2;
            double y=top+(floor-top)*s;
            double px=cx+Math.cos(a)*way.spiral()*(1-s),pz=cz+Math.sin(a)*way.spiral()*(1-s);
            if(!w.air(Mth.floor(px),Mth.floor(y),Mth.floor(pz))) {px=cx;pz=cz;}
            out.add(new Vec3(px,y,pz));
        }
        out.add(new Vec3(cx,floor,cz));
        out.add(new Vec3(way.mouth().getX()+.5,floor,way.mouth().getZ()+.5));
        out.add(new Vec3(way.roost().getX()+.5,way.roost().getY(),way.roost().getZ()+.5));
        return out;
    }
    /** From the sky to the roost: {@code from}, the wheel over the mouth for {@code wheelTicks} (none: straight to the shaft), the spiral
     *  down and the line to the ceiling. */
    public static List<Vec3> arrival(World w,Way way,Vec3 from,int wheelTicks) {
        double y=Math.max(from.y,cruise(w,from.x,from.z,way.shaft().getX()+.5,way.shaft().getZ()+.5,way.rim()));
        var out=new ArrayList<Vec3>();
        out.add(from);
        if(wheelTicks>0) out.addAll(wheel(way,from,y,wheelTicks));
        else out.add(above(way,y));
        out.addAll(descent(w,way,y));
        return out;
    }
    /** From the roost to the sky: back along the cave, a spiral up the shaft, then out to {@link #OUT_FAR} blocks on {@code bearing}
     *  (radians) at the height the ground on that line asks. The last point is where the flock is discarded. */
    public static List<Vec3> departure(World w,Way way,double bearing) {
        var out=new ArrayList<Vec3>();
        var down=descent(w,way,way.rim());
        // reversed: the descent ends at the roost, so the climb starts at the roost and ends above the rim
        for(int i=down.size()-1;i>=0;i--) out.add(down.get(i));
        double cx=way.shaft().getX()+.5,cz=way.shaft().getZ()+.5;
        double ex=cx+Math.cos(bearing)*OUT_FAR,ez=cz+Math.sin(bearing)*OUT_FAR;
        double y=cruise(w,cx,cz,ex,ez,way.rim());
        out.add(above(way,y));
        out.add(new Vec3(ex,y,ez));
        return out;
    }
    /** Out to the sky from a point already in the open: over the mouth at cruising height, then {@link #OUT_FAR} blocks on {@code bearing}. */
    public static List<Vec3> exit(World w,Way way,Vec3 from,double bearing) {
        double cx=way.shaft().getX()+.5,cz=way.shaft().getZ()+.5;
        double ex=cx+Math.cos(bearing)*OUT_FAR,ez=cz+Math.sin(bearing)*OUT_FAR;
        double y=Math.max(from.y,cruise(w,cx,cz,ex,ez,way.rim()));
        return List.of(from,new Vec3(ex,y,ez));
    }
    /** Startled at rest, circle the roost or make a short flight along a clear ledge and back. */
    public static List<Vec3> startle(World w,BlockPos cell,int ticks) {
        return startle(w,cell,ticks,true);
    }
    static List<Vec3> startle(World w,BlockPos cell,int ticks,boolean atRest) {
        double cx=cell.getX()+.5,cz=cell.getZ()+.5,y=cell.getY();
        double radius=0;
        for(double r=3;r>=1;r-=.5) {
            boolean clear=true;
            for(int i=0;i<12&&clear;i++) {
                double a=i*Math.PI/6;
                clear=w.air(Mth.floor(cx+Math.cos(a)*r),cell.getY(),Mth.floor(cz+Math.sin(a)*r));
            }
            if(clear) {radius=r;break;}
        }
        if(radius==0) {
            var home=Vec3.atBottomCenterOf(cell);
            // A one-point route lands immediately. Only launch from the checked origin, beyond the two-block waypoint reach.
            if(atRest&&ticks>0) for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++)
                if((dx!=0||dz!=0)&&clearRun(w,cell,dx,dz)) return List.of(home.add(3*dx,0,3*dz),home);
            return List.of(home);
        }
        var out=new ArrayList<Vec3>();
        double step=Math.min(Math.PI/6,2.1/radius);
        int n=(int)Math.ceil(ticks*BirdFlock.STREAM_SPEED/(radius*step));
        for(int i=0;i<n;i++) out.add(new Vec3(cx+Math.cos(i*step)*radius,y,cz+Math.sin(i*step)*radius));
        out.add(new Vec3(cx,y,cz));
        return out;
    }
    // At half-block centres the two-wide flock overlaps three cells on each axis. Air also excludes fluid and unloaded cells.
    private static boolean clearRun(World w,BlockPos cell,int dx,int dz) {
        for(int i=1;i<=3;i++) for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++)
            if(!w.air(cell.getX()+i*dx+x,cell.getY(),cell.getZ()+i*dz+z)) return false;
        return true;
    }
    /** The route's length in blocks. */
    public static double length(List<Vec3> route) {
        double sum=0;
        for(int i=1;i<route.size();i++) sum+=route.get(i).distanceTo(route.get(i-1));
        return sum;
    }
}
