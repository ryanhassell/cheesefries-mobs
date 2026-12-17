package org.realisticworldgen.fabric.fauna;

/** BIG FAUNA BF-B3 (1.4). THE LEAP: a snow leopard crosses a gap of up to {@link #ACROSS} blocks and climbs up to {@link #UP} in one
 *  spring. Pure arithmetic over the game's own flight (a launch speed, a gravity of {@link #GRAVITY}, the air's drag), so the plan
 *  that the goal launches is the plan a test flies.
 *
 *  <p>The game moves a falling body {@code p += v} then {@code v.y = (v.y - GRAVITY) * DRAG_V} and {@code v.xz *= DRAG_H}; the
 *  plan below solves that for a horizontal and a vertical launch speed that land on the target after a whole number of ticks, with the
 *  apex {@link #CLEARANCE} over the higher of the take-off and the landing (the lip is cleared). */
public final class SnowLeopardLeap {
    private SnowLeopardLeap() {}

    /** Farthest across (blocks of ground distance) and highest up (blocks) one leap takes it, and the deepest drop it will spring to
     *  (a fall of more than 3 blocks hurts). */
    public static final double ACROSS=4.0,UP=2.0,DOWN=3.0;
    /** Air physics of a walking mob in the game. */
    public static final double GRAVITY=.08,DRAG_V=.98,DRAG_H=.91;
    /** How far over the higher end the apex must pass. */
    public static final double CLEARANCE=.45;
    /** Fastest launch it manages (blocks a tick). */
    public static final double MAX_H=.95,MAX_V=1.05;

    /** A planned leap: launch speeds and how many ticks it flies. */
    public record Plan(double horizontal,double vertical,int ticks) {}

    /** The height after {@code ticks} ticks of flight from a vertical launch speed. */
    public static double heightAfter(double vy,int ticks) {
        double y=0,v=vy;
        for(int i=0;i<ticks;i++) {y+=v;v=(v-GRAVITY)*DRAG_V;}
        return y;
    }
    /** The highest point of the same flight. */
    public static double apex(double vy,int ticks) {
        double y=0,v=vy,top=0;
        for(int i=0;i<ticks;i++) {y+=v;v=(v-GRAVITY)*DRAG_V;top=Math.max(top,y);}
        return top;
    }
    /** The ground covered after {@code ticks} ticks from a horizontal launch speed. */
    public static double reachAfter(double vh,int ticks) {
        double x=0,v=vh;
        for(int i=0;i<ticks;i++) {x+=v;v*=DRAG_H;}
        return x;
    }

    /** Whether a leap over this ground distance and height difference (the target's feet minus its own) is within its power. */
    public static boolean possible(double across,double up) {
        return across>=0&&across<=ACROSS+1e-9&&up<=UP+1e-9&&up>=-DOWN-1e-9;
    }

    /** The plan for a leap of {@code across} blocks of ground and {@code up} blocks of height, or null when it is out of its power. */
    public static Plan plan(double across,double up) {
        if(!possible(across,up)) return null;
        double need=Math.max(0,up)+CLEARANCE;
        for(int ticks=6;ticks<=40;ticks++) {
            double lo=0,hi=MAX_V;
            if(heightAfter(hi,ticks)<up) continue;
            for(int i=0;i<40;i++) {
                double mid=(lo+hi)/2;
                if(heightAfter(mid,ticks)<up) lo=mid; else hi=mid;
            }
            double vy=hi;
            if(apex(vy,ticks)<need) continue;
            double vh=across/Math.max(1e-6,reachAfter(1,ticks));
            if(vh>MAX_H) continue;
            return new Plan(vh,vy,ticks);
        }
        return null;
    }

    /** Whether the way is worth a leap: it is in power, far enough that a step would not do, and there is no walkable way
     *  (no path, or a path longer than twice the ground distance plus four nodes). {@code pathNodes} is -1 when there is none. */
    public static boolean worthIt(double across,double up,int pathNodes) {
        if(!possible(across,up)||across<MIN_ACROSS) return false;
        return pathNodes<0||pathNodes>2*across+4;
    }
    /** Nearer than this it walks. */
    public static final double MIN_ACROSS=1.8;
}
