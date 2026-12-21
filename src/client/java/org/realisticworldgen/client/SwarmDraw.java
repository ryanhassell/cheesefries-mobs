package org.realisticworldgen.client;

import org.realisticworldgen.fabric.fauna.SmallFaunaBudget;
import org.realisticworldgen.fabric.fauna.SwarmEntity;

/** SMALL FAUNA 2.15 and SF2-3. The pure half of how a swarm is drawn: which members, and where each one sits. Shared by every swarm
 *  (a member cap and a distance cull), and tested without a client. The place of a member is a function of (shape, seed, index, count,
 *  tick, flee) alone: {@link #bed} for a {@link SwarmEntity.Shape.Bed} (P1's shrimp, look A), {@link #volume} for a
 *  {@link SwarmEntity.Shape.Volume} (a cloud: krill, brine shrimp) and {@link #wall} for a {@link SwarmEntity.Shape.Wall} (the yeti
 *  crab cluster on a chimney's face). */
public final class SwarmDraw {
    private SwarmDraw() {}

    /** How many members to draw for a swarm of {@code count} at squared distance {@code distanceSq} from the camera:
     *  none beyond {@link SmallFaunaBudget#SWARM_DRAW}, never more than {@link SmallFaunaBudget#SWARM_MEMBERS}. */
    public static int members(int count,double distanceSq) {
        double far=SmallFaunaBudget.SWARM_DRAW;
        if(distanceSq>far*far) return 0;
        return Math.clamp(count,0,SmallFaunaBudget.SWARM_MEMBERS);
    }
    /** The same for a swarm whose own cap is {@code cap} (a cloud of krill draws more than a bed of shrimp): none beyond
     *  {@link SmallFaunaBudget#SWARM_DRAW}, never more than {@code cap}. */
    public static int members(int count,double distanceSq,int cap) {
        double far=SmallFaunaBudget.SWARM_DRAW;
        if(distanceSq>far*far) return 0;
        return Math.clamp(count,0,Math.max(0,cap));
    }
    private static float unit(int seed,int i,int salt) {
        long h=(seed*0x9E3779B97F4A7C15L)^((long)i*0xC2B2AE3D27D4EB4FL)^(salt*0x165667B19E3779F9L);
        h^=h>>>29;h*=0xBF58476D1CE4E5B9L;h^=h>>>32;
        return (h&0xFFFFFF)/(float)0x1000000;
    }
    /** The flick: a scatter is {@code t = 1 - flee} of the way through (flee 1 at its first tick, 0 at its end). The spread eases in over
     *  the first {@link #EASE_IN} of it (so no member jumps out in one frame) and the backward flick lives in the first
     *  {@link #FLICK_SPAN} of it (about ten ticks of forty). */
    public static final float EASE_IN=.2F,FLICK_SPAN=.25F;
    /** Most a member flicks back along its heading, in blocks (each member's own share of this is .6 to 1). */
    public static final float FLICK_MAX=.3F;

    // ---------------------------------------------------------------- BED (P1's shrimp, picked look A)

    /** Shrimp {@code i} of {@code k} on the bed at {@code t}, {@code since} look-ticks after a scare (negative: none). The shrimp renderer
     *  asks here, so the BED layout lives behind the shape like the others; the picture is the look's own ({@link ShrimpSwarmLayout}), unchanged. */
    public static ShrimpSwarmLayout.Placed bed(int seed,int i,int k,float t,float since,boolean loop) {
        return ShrimpSwarmLayout.place(seed,i,k,t,since,loop);
    }

    // ---------------------------------------------------------------- VOLUME (a cloud)

    /** How full of its ellipsoid a cloud's members sit: a member is at a seeded 0.45 to 1.0 of the way out, never at the centre alone. */
    public static final float VOLUME_INNER=.45F;
    /** How far a member wanders off its seeded place (a fraction of the cloud's size). */
    public static final float VOLUME_DRIFT=.1F;

    /** The unit direction of member {@code i} in a volume (x,y,z into out), uniform on the sphere, before the ellipsoid scales it. */
    public static void sphere(int seed,int i,float[] out) {
        double z=unit(seed,i,21)*2-1,angle=unit(seed,i,22)*Math.PI*2,ring=Math.sqrt(1-z*z);
        out[0]=(float)(Math.cos(angle)*ring);out[1]=(float)z;out[2]=(float)(Math.sin(angle)*ring);
    }
    /** Member {@code i}'s offset in blocks from the cloud's centre into {@code out} (x, y up from the centre, z): a seeded place at
     *  {@link #VOLUME_INNER} to 1.0 of the ellipsoid {@code width} wide (half) and {@code height} high (half), spread as the disc is
     *  when {@code flee} rises (the same {@link #spread}), a slow drift of {@link #VOLUME_DRIFT} of the size on each axis (periods 60 and
     *  97 ticks) and the flick back along its heading at the start of a scatter. */
    public static void volume(SwarmEntity.Shape.Volume shape,int seed,int i,float time,float flee,float[] out) {
        volumeAndHeading(shape,seed,i,time,flee,out);
    }

    /** Position and facing use the same drift. Return the heading used for the flick
     *  so the model can rotate this member without evaluating the drift twice. */
    static float volumeAndHeading(SwarmEntity.Shape.Volume shape,int seed,int i,float time,float flee,float[] out) {
        sphere(seed,i,out);
        float reach=VOLUME_INNER+(1-VOLUME_INNER)*(float)Math.cbrt(unit(seed,i,23));
        float stretch=1+spread(flee);
        double w=shape.width(),h=shape.height();
        double dx=Math.sin(time*(Math.PI*2/60)+unit(seed,i,3)*6.28)*VOLUME_DRIFT*w;
        double dy=Math.sin(time*(Math.PI*2/97)+unit(seed,i,4)*6.28)*VOLUME_DRIFT*h;
        double dz=Math.sin(time*(Math.PI*2/97)+unit(seed,i,24)*6.28)*VOLUME_DRIFT*w;
        double flick=flick(seed,i,flee);
        float hd=heading(seed,i,time);
        double x=out[0]*reach*stretch*w+dx,z=out[2]*reach*stretch*w+dz;
        // Outside the flick interval the displacement is zero. Keep the original
        // subtraction on an axis so even the sign of an exact zero is preserved.
        if(flick!=0||x==0||z==0) {
            x-=Math.sin(hd)*flick;
            z-=Math.cos(hd)*flick;
        }
        out[0]=(float)x;
        out[1]=(float)(out[1]*reach*stretch*h+dy);
        out[2]=(float)z;
        return hd;
    }

    /** The disc spot of member {@code i} on the unit disc (x, z in out[0], out[2]; out[1] is left alone), before spread and drift. */
    public static void disc(int seed,int i,float[] out) {
        double angle=unit(seed,i,1)*Math.PI*2,radius=Math.sqrt(unit(seed,i,2));
        out[0]=(float)(Math.cos(angle)*radius);
        out[2]=(float)(Math.sin(angle)*radius);
    }
    /** How far the disc is stretched on top of 1.0 at {@code flee}: 0 at rest, .6 at most, eased in from the scatter's first tick. */
    public static float spread(float flee) {
        float t=1-Math.clamp(flee,0F,1F);
        float ease=Math.clamp(t/EASE_IN,0F,1F);
        ease=ease*ease*(3-2*ease);
        return .6F*Math.clamp(flee,0F,1F)*ease;
    }
    /** How far (blocks, never negative) member {@code i} is flicked back along its heading at {@code flee}: 0 at rest and at the very
     *  first tick, a hump over the first {@link #FLICK_SPAN} of the scatter, then 0 again while the swarm regathers. */
    public static float flick(int seed,int i,float flee) {
        float t=1-Math.clamp(flee,0F,1F);
        if(flee<=0F||t>=FLICK_SPAN) return 0F;
        float hump=(float)Math.sin(Math.PI*t/FLICK_SPAN);
        return FLICK_MAX*(.6F+.4F*unit(seed,i,8))*hump;
    }
    /** The drift of member {@code i} at {@code time} (x in out[0], z in out[2]). */
    private static void drift(int seed,int i,float time,double[] out) {
        out[0]=Math.sin(time*(Math.PI*2/60)+unit(seed,i,3)*6.28)*.12;
        out[1]=Math.sin(time*(Math.PI*2/97)+unit(seed,i,4)*6.28)*.12;
    }
    /** The way member {@code i} faces at {@code time}: the heading of its own drift (the derivative of the two slow sines), as a
     *  yaw in the model's convention (atan2 of x over z). A member at rest in a turn keeps the heading of a moment earlier. */
    public static float heading(int seed,int i,float time) {
        double dx=.12*(Math.PI*2/60)*Math.cos(time*(Math.PI*2/60)+unit(seed,i,3)*6.28);
        double dz=.12*(Math.PI*2/97)*Math.cos(time*(Math.PI*2/97)+unit(seed,i,4)*6.28);
        if(Math.hypot(dx,dz)<1e-5) return unit(seed,i,9)*(float)(Math.PI*2);
        return (float)Math.atan2(dx,dz);
    }
    /** Member {@code i}'s offset in blocks from the swarm centre into {@code out} (x, height over the bed, z): a seeded spot on
     *  a 1.0 radius disc that spreads up to 1.6 as {@code flee} rises (eased in over the scatter's first frames, never a jump), plus
     *  two slow sine drifts (periods 60 and 97 ticks), a height of 0 to .15 and a pick bob every 20 to 40 ticks. At the start of a
     *  scatter each member is also flicked back against its {@link #heading} (tail first) for a few ticks. */
    public static void offset(int seed,int i,float time,float flee,float[] out) {
        disc(seed,i,out);
        float stretch=1+spread(flee);
        var d=new double[2];
        drift(seed,i,time,d);
        double flick=flick(seed,i,flee),h=heading(seed,i,time);
        out[0]=(float)(out[0]*stretch+d[0]-Math.sin(h)*flick);
        out[2]=(float)(out[2]*stretch+d[1]-Math.cos(h)*flick);
        double period=20+unit(seed,i,5)*20;
        double bob=Math.max(0,Math.sin(time*(Math.PI*2/period)+unit(seed,i,6)*6.28))*.03;
        out[1]=(float)(unit(seed,i,7)*.12+bob);
    }

    // ---------------------------------------------------------------- WALL (a cluster clinging to a face, SF2-30)

    /** The most a crab turns off true on the face (radians): .17 to .35, either way (10 to 20 degrees). */
    public static final float WALL_YAW_MIN=.17F,WALL_YAW_SPAN=.18F;
    /** How far (blocks) a seeded place is jittered on the face, and how far a crab drifts on the face in one shuffle (blocks, over
     *  {@link #SHUFFLE_PERIOD} ticks). */
    public static final float WALL_JITTER=.08F,SHUFFLE_DRIFT=.1F;
    public static final int SHUFFLE_PERIOD=200;
    /** The slots of a ring: five members on a pentagon, so the nearest two are {@code 2 sin 36 = 1.18} radii apart. */
    public static final int WALL_SLOTS=5;
    /** The slot (0 to 4) member {@code i} of a cluster seeded {@code seed} sits in: a seeded shuffle of the five, so a cluster of three
     *  takes three of the five and a fourth crab joining adds the next. */
    public static int wallSlot(int seed,int i) {
        int[] order={0,1,2,3,4};
        for(int k=WALL_SLOTS-1;k>0;k--) {
            int j=(int)(unit(seed,k,31)*(k+1));
            int t=order[k];order[k]=order[j];order[j]=t;
        }
        return order[Math.floorMod(i,WALL_SLOTS)];
    }
    /** The wave's period for a whole cluster (ticks): 30 to 50, one for all of it, so the arms go roughly together. */
    public static float wavePeriod(int seed) {return 30F+20F*unit(seed,99,41);}
    /** Member {@code i}'s own phase (radians, about -1 to 1) on top of the cluster's: "roughly together", never in step. */
    public static float wavePhase(int seed,int i) {return (unit(seed,i,40)-.5F)*2F;}
    /** Member {@code i}'s place on the face at {@code time} into {@code out}: {@code out[0]} across the face (blocks, from the cluster's
     *  centre), {@code out[1]} up it, {@code out[2]} the yaw off true (radians), {@code out[3]} the shuffle strength 0 to 1 (the legs
     *  step only while it is above 0) and {@code out[4]} the leg clock (radians). The members sit on the ring of
     *  {@link SwarmEntity.Shape.Wall#radius()} blocks (a pentagon turned by the seed, the whole cluster mirrored by it), each jittered
     *  by {@link #WALL_JITTER}, and drift {@link #SHUFFLE_DRIFT} across the face over {@link #SHUFFLE_PERIOD} ticks. */
    public static void wall(SwarmEntity.Shape.Wall shape,int seed,int i,float time,float[] out) {
        double turn=Math.PI/2+(unit(seed,0,32)*2-1)*.35;
        double angle=turn+wallSlot(seed,i)*(Math.PI*2/WALL_SLOTS);
        double mirror=unit(seed,0,33)<.5F?-1:1;
        double u=Math.cos(angle)*shape.radius()*mirror+(unit(seed,i,34)*2-1)*WALL_JITTER;
        double v=Math.sin(angle)*shape.radius()+(unit(seed,i,35)*2-1)*WALL_JITTER;
        double phase=unit(seed,i,36)*Math.PI*2,clock=Math.PI*2*time/SHUFFLE_PERIOD+phase;
        out[0]=(float)(u+SHUFFLE_DRIFT*Math.sin(clock));
        out[1]=(float)v;
        out[2]=(WALL_YAW_MIN+WALL_YAW_SPAN*unit(seed,i,37))*(unit(seed,i,38)<.5F?-1F:1F);
        double speed=Math.abs(Math.cos(clock));
        out[3]=(float)Math.max(0,(speed-.75)/.25);
        out[4]=(float)(clock*10);
    }
}
