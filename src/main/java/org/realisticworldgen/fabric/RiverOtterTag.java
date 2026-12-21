package org.realisticworldgen.fabric;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.SwimControl;

/** River Life RL-34. Pups overtake on separate arcs. Only the lead changes hands,
 *  never their lanes. Positions below are steering references, not entity moves. */
record RiverOtterTag(Vec3 center,Vec3 radial,Vec3 forward,double outerRadius) {
    static final int LEG=60,TICKS=4*LEG,REST=1800;
    private static final double INNER=1.25;
    private static final int RAMP=12;

    static RiverOtterTag of(RiverOtterPlayGoal.Course course) {
        var radial=course.left();
        return new RiverOtterTag(course.adult().subtract(radial.scale(INNER)),radial,course.forward(),
                INNER+course.pup().subtract(course.adult()).dot(radial));
    }

    static boolean chasing(boolean outer,int tick) {
        return outer==((tick/LEG&1)==0);
    }

    AABB pool() {
        double r=outerRadius+.8;
        return AABB.ofSize(center,2*r,1.6,2*r);
    }

    boolean together(Vec3 inner,Vec3 outer) {
        return inside(inner,INNER)&&inside(outer,outerRadius)
                &&inner.distanceToSqr(outer)<=16&&inner.subtract(outer).horizontalDistanceSqr()>=1.15*1.15;
    }

    private boolean inside(Vec3 pos,double radius) {
        return Mth.floor(pos.y)==Mth.floor(center.y)&&Math.abs(pos.subtract(center).horizontalDistance()-radius)<.48;
    }

    private Vec3 point(boolean outer,int tick) {
        int edge=Math.min(tick,TICKS-tick);
        double elapsed=edge<RAMP?edge*edge/(2.0*RAMP):edge-RAMP*.5;
        elapsed*=TICKS/(double)(TICKS-RAMP);
        if(tick>TICKS/2) elapsed=TICKS-elapsed;
        double angle=.034*elapsed+(outer?-.34:.34)*Math.sin(Math.PI*elapsed/LEG);
        double radius=outer?outerRadius:INNER;
        return center.add(radial.scale(radius*Math.cos(angle))).add(forward.scale(radius*Math.sin(angle)));
    }

    /** Invert the normal water drag for one stroke, with small corrections for
     *  the turn limit and drift. Let the last push coast instead of turning back. */
    Vec3 push(boolean outer,int tick,Vec3 pos,Vec3 velocity) {
        if(tick>=TICKS-RAMP) return Vec3.ZERO;
        var here=point(outer,tick);
        var drift=here.subtract(point(outer,Math.max(0,tick-1))).scale(SwimControl.DRAG);
        return point(outer,tick+1).subtract(here).subtract(drift)
                .add(here.subtract(pos).scale(.016)).add(drift.subtract(velocity).scale(.16)).multiply(1,0,1);
    }

    static double speed(double push) {
        return Math.min(.9,push*SwimControl.TOP_PER_PUSH/RiverOtter.SWIM_TOP);
    }
}
