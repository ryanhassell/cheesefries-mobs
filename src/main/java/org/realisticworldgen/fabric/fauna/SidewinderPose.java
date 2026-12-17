package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;

/** SMALL FAUNA 2.29 (SF2-35). The sidewinder's body as a CHAIN OF POINTS, pure: the head, six segments and the rattle, laid out
 *  in the animal's own frame (x forward, y up, z to its left), for any state of the render contract. The renderer draws a tinted
 *  cube at each point; the tests and the pictures read the same numbers, so the gait that is drawn is the gait that is tested.
 *
 *  <ul>
 *  <li>SIDEWIND ({@code wind} 0..1): the body makes an S, and a lift runs along it: only TWO contact points touch the sand
 *      ({@link #contacts}), every other point is held {@link #LIFT} above it, the loops moving tailward as the phase advances.</li>
 *  <li>The body axis lies {@link #BODY_ANGLE} degrees off the heading while moving ({@link #bodyAngle}): the snake travels
 *      diagonally to the way its body points, as a real one does.</li>
 *  <li>COIL: the points close into a ring (buried by day, basking).</li>
 *  <li>BURIED ({@code buried} 0..{@link Sidewinder#BURIED_DEPTH}): the body sinks by {@link #SINK}, the head by a third of it, so
 *      the eyes and horns stay above the sand. No block changes: the renderer lowers the drawing.</li>
 *  <li>RATTLE 0..1: the last point (the rattle) rises and quivers. STRIKE .5 aimed, 1 lunging: the head reaches forward.</li>
 *  </ul> */
public final class SidewinderPose {
    private SidewinderPose() {}

    /** Head, six segments, rattle. */
    public static final int POINTS=8;
    /** The gap between points along the body, blocks (22 texels over the chain, 2.1). */
    public static final double GAP=3.0/16.0;
    /** How high a lifted point is held, blocks; and how far the S swings sideways. */
    public static final double LIFT=.12,SWAY=.09;
    /** The angle between the body axis and the heading while moving, degrees (2.29). */
    public static final float BODY_ANGLE=60F;
    /** How far a buried body sinks, blocks (the head sinks a third of it). */
    public static final double SINK=.14;
    /** The ring a coiled body makes, blocks. */
    public static final double COIL_RADIUS=.12;
    /** The rattle's rise and the head's reach in a lunge, blocks. */
    public static final double RATTLE_RISE=.17,STRIKE_REACH=.3;

    /** Body parameter of a point: 0 at the head, 1 at the rattle. */
    public static double param(int point) {return (double)point/(POINTS-1);}

    /** The two body parameters (0..1) where the snake touches the ground at {@code wind}: half a body apart. */
    public static double[] contacts(double wind) {
        double a=wind-Math.floor(wind);
        return new double[]{a,(a+.5)%1.0};
    }
    /** How far point {@code point} is held above the sand at {@code wind}: 0 at a contact, {@link #LIFT} well away from one. */
    public static double lift(int point,double wind) {
        double q=2.0*(param(point)-wind);
        q-=Math.floor(q);
        double d=Math.min(q,1.0-q)/2.0;      // 0..1/4: how far along the body from the nearest contact
        return LIFT*Math.min(1.0,d/.1);
    }
    /** Whether the point rests on the sand (a lift under a quarter of the full one). */
    public static boolean touching(int point,double wind) {return lift(point,wind)<LIFT*.25;}

    /** The angle the body makes with the heading: {@link #BODY_ANGLE} to the snake's side while it moves, none while it rests.
     *  {@code moving} is 0..1 and {@code side} is +1 or -1 (a snake sidewinds to one hand). */
    public static float bodyAngle(float moving,int side) {return BODY_ANGLE*Mth.clamp(moving,0F,1F)*(side<0?-1:1);}

    /** One point of the chain: {@code {x, y, z}} in blocks, in the snake's frame. */
    public static double[] point(int point,double wind,float coil,float buried,float rattle,float strike,float moving,double tick) {
        double s=param(point);
        // the S: a sine across the body that travels with the phase; at rest the body lies straight
        double sway=SWAY*Math.sin(2.0*Math.PI*(s*1.0-wind))*moving;
        double x=-point*GAP,z=sway,y=lift(point,wind)*moving;
        // closed into a ring when coiled
        if(coil>0F) {
            double a=2.0*Math.PI*(point/(double)POINTS*1.15);
            double rx=-COIL_RADIUS+COIL_RADIUS*Math.cos(a),rz=COIL_RADIUS*Math.sin(a);
            x=x+(rx-x)*coil;z=z+(rz-z)*coil;y=y*(1F-coil);
        }
        // a lunge reaches the head (and, less and less, the rest of the body, so it stretches rather than parts) forward
        if(strike>0F) x+=strike*STRIKE_REACH*(1.0-s);
        // the rattle rises and quivers
        if(point==POINTS-1&&rattle>0F) y+=rattle*(RATTLE_RISE+.02*Math.sin(tick*2.4));
        // sunk into the sand: the head a third as far as the body
        y-=(buried/Sidewinder.BURIED_DEPTH)*(point==0?SINK/3.0:SINK);
        return new double[]{x,y,z};
    }
}
