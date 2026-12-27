package org.realisticworldgen.client;

import net.minecraft.core.Direction;
import org.realisticworldgen.fabric.fauna.BirdFlock;
import org.realisticworldgen.fabric.fauna.BirdFlock.Mode;

/** SMALL FAUNA 2 (SF2-4, design 2.0.4 item 2). The pure half of how a bird flock is drawn: which members, and where, which way and
 *  how each one is posed. One flock entity stands for up to {@link BirdFlock#COUNT_MAX} birds; the members are parts of one model, never
 *  entities, and nothing is kept per member anywhere: a member's place is a function of ({@code seed}, {@code i}, the clock and the
 *  flock's contract), tested without a client.
 *
 *  <ul>
 *  <li><b>WHEEL, STREAM.</b> A member follows the flock's centre with its own LAG (it sits where the centre was a few ticks ago: a
 *      spring, not boids) and circles it on its own radius and rate. A stream is the same with longer lags and a narrower ribbon.
 *      A hard turn of the centre flashes the wings white, through the flock a member at a time.</li>
 *  <li><b>FEED.</b> Members stand on the ground in the {@code patchSide} square under the flock, each at its own spot, hop to a new spot
 *      every so often and peck between hops.</li>
 *  <li><b>ROOST.</b> Members cling in a scatter on the surface the roost face names.</li>
 *  </ul>
 *  Offsets are blocks from the entity's FEET (the flock box is 1 tall; a flying member rides at about half a block up). */
public final class FlockDraw {
    private FlockDraw() {}

    /** The farthest (blocks) a flock is drawn at, and the output slots of {@link #place}. */
    public static final int DRAW=48;
    public static final int X=0,Y=1,Z=2,YAW=3,FLY=4,PECK=5,FLASH=6,CLING=7,SIZE=8;
    /** A turn of the centre (radians a tick) that flashes white wings. */
    public static final float FLASH_TURN=.04F;
    /** A hop between two feeding spots takes this many ticks and rises this high (blocks). */
    public static final float HOP_TICKS=8,HOP_HEIGHT=.3F;

    /** How many members to draw at squared distance {@code distanceSq}: none beyond {@link #DRAW}, never more than the count. */
    public static int members(int count,double distanceSq) {
        if(distanceSq>(double)DRAW*DRAW) return 0;
        return Math.clamp(count,0,BirdFlock.COUNT_MAX);
    }

    private static float unit(int seed,int i,int salt) {
        long h=(seed*0x9E3779B97F4A7C15L)^((long)i*0xC2B2AE3D27D4EB4FL)^(salt*0x165667B19E3779F9L);
        h^=h>>>29;h*=0xBF58476D1CE4E5B9L;h^=h>>>32;
        return (h&0xFFFFFF)/(float)0x1000000;
    }
    /** The wing-beat phase of member {@code i} (radians), so the flock's wings are never in step. */
    public static float flapPhase(int seed,int i) {return unit(seed,i,11)*(float)(Math.PI*2);}

    /** Member {@code i}: its offset from the entity's feet in {@code out[X..Z]}, its yaw in {@code out[YAW]} (model convention, atan2 of
     *  x over z), wing effort 0..1 in {@code out[FLY]}, a peck 0..1 in {@code out[PECK]}, white wings 0 or 1 in {@code out[FLASH]} (a
     *  whole-skin swap, never a blend) and clinging 0 or 1 in {@code out[CLING]}. {@code fx}, {@code fz} is the flock's unit heading,
     *  {@code speed} blocks a tick, {@code turn} radians a tick (signed). */
    public static void place(Mode mode,int seed,int i,float time,float fx,float fz,float speed,float turn,int patchSide,Direction face,float[] out) {
        java.util.Arrays.fill(out,0F);
        switch(mode) {
            case WHEEL->fly(false,seed,i,time,fx,fz,speed,turn,out);
            case STREAM->fly(true,seed,i,time,fx,fz,speed,turn,out);
            case FEED->feed(seed,i,time,patchSide,out);
            case ROOST->roost(seed,i,time,face,out);
        }
    }

    // ---------------------------------------------------------------- world frame <-> model frame

    /** The body yaw the flock renderer passes to the vanilla pipeline, whatever the entity's own yaw: {@link #place} is in the WORLD frame
     *  (heading, wall face, patch square), so the model must not be turned a second time by the entity's body yaw. */
    public static float bodyRot(float entityBodyYawDegrees) {return 0F;}
    /** Turns {@link #place}'s world-frame offsets and yaw into the model frame in place (the model is drawn with {@link #bodyRot} 0, where
     *  model +x is world +x and model +z is world -z): z is mirrored and the yaw is {@code PI - yaw}, so the beak still points where the
     *  world yaw says. */
    public static void toModel(float[] out) {
        out[Z]=-out[Z];
        out[YAW]=(float)Math.PI-out[YAW];
    }
    /** Pure: where a point of the model (model x, model z) lands in the world, relative to the entity, when the vanilla pipeline draws the
     *  model with {@code bodyRotDegrees} (scale (-1,-1,1), then a turn of 180 - bodyRot about the vertical). Returns {x, z}. */
    public static float[] modelToWorld(float modelX,float modelZ,float bodyRotDegrees) {
        double x=-modelX,z=modelZ,phi=Math.toRadians(180.0-bodyRotDegrees),c=Math.cos(phi),s=Math.sin(phi);
        return new float[]{(float)(x*c+z*s),(float)(-x*s+z*c)};
    }
    /** Pure: the world direction (unit x, z) a part with model yaw {@code modelYaw} faces (its local +z), drawn with {@code bodyRotDegrees}. */
    public static float[] facingInWorld(float modelYaw,float bodyRotDegrees) {
        return modelToWorld((float)Math.sin(modelYaw),(float)Math.cos(modelYaw),bodyRotDegrees);
    }

    private static void fly(boolean stream,int seed,int i,float time,float fx,float fz,float speed,float turn,float[] out) {
        float radius=stream?.35F+.55F*(float)Math.sqrt(unit(seed,i,1)):.8F+1.5F*(float)Math.sqrt(unit(seed,i,1));
        float omega=(unit(seed,i,2)<.5F?-1:1)*(.045F+.05F*unit(seed,i,4));
        float angle=unit(seed,i,3)*(float)(Math.PI*2)+time*omega;
        // the lag: where the centre was `lag` ticks ago, the member's spring
        float lag=stream?3F+9F*unit(seed,i,5):1F+5F*unit(seed,i,5);
        float squeeze=stream?.6F:1F;
        float orbitX=(float)Math.cos(angle)*radius*squeeze,orbitZ=(float)Math.sin(angle)*radius*squeeze;
        out[X]=orbitX-fx*speed*lag;
        out[Z]=orbitZ-fz*speed*lag;
        out[Y]=.5F+(unit(seed,i,6)-.5F)*1.1F+(float)Math.sin(time*(.06F+.05F*unit(seed,i,7))+unit(seed,i,8)*6.28F)*.3F;
        // The velocity is tangent to the same orbit, including the narrower stream.
        float vx=fx*speed-orbitZ*omega,vz=fz*speed+orbitX*omega;
        out[YAW]=Math.hypot(vx,vz)<1e-4?(float)Math.atan2(fx,fz):(float)Math.atan2(vx,vz);
        out[FLY]=1F;
        // white wings on a hard turn: most of the flock, each at its own moment of the beat, so the flash runs through it
        out[FLASH]=Math.abs(turn)>=FLASH_TURN&&Math.sin(time*.5F+unit(seed,i,9)*6.28F)>-.25F?1F:0F;
    }

    private static void feed(int seed,int i,float time,int patchSide,float[] out) {
        float side=Math.max(BirdFlock.PATCH_MIN,patchSide);
        float period=50F+70F*unit(seed,i,21),t=time+unit(seed,i,22)*period;
        int epoch=(int)Math.floor(t/period);
        float s=t-epoch*period;
        float x0=spot(seed,i,epoch-1,1,side),z0=spot(seed,i,epoch-1,2,side),x1=spot(seed,i,epoch,1,side),z1=spot(seed,i,epoch,2,side);
        if(s<HOP_TICKS) {
            float k=s/HOP_TICKS;
            out[X]=x0+(x1-x0)*k;out[Z]=z0+(z1-z0)*k;
            out[Y]=(float)Math.sin(Math.PI*k)*HOP_HEIGHT;
            out[FLY]=.55F;
            out[YAW]=Math.hypot(x1-x0,z1-z0)<1e-3?unit(seed,i,23)*6.28F:(float)Math.atan2(x1-x0,z1-z0);
        } else {
            out[X]=x1;out[Z]=z1;
            float beat=14F+10F*unit(seed,i,24),k=((s-HOP_TICKS)/beat)%1F;
            out[PECK]=k<.35F?(float)Math.sin(Math.PI*k/.35F):0F;
            out[YAW]=unit(seed,i,25+(epoch&7))*6.28F;
        }
    }
    /** A feeding spot inside the patch for one rest (epoch) of one member. */
    private static float spot(int seed,int i,int epoch,int axis,float side) {
        return (unit(seed,i*31+epoch,40+axis)-.5F)*(side-.5F);
    }

    private static void roost(int seed,int i,float time,Direction face,float[] out) {
        float a=(unit(seed,i,31)-.5F)*2.2F,b=(unit(seed,i,32)-.5F)*2.2F;
        float sx=face.getStepX(),sy=face.getStepY(),sz=face.getStepZ();
        float depth=.42F;
        if(face.getAxis()==Direction.Axis.Y) {
            out[X]=a+.02F*(float)Math.sin(time*.05F+i);out[Z]=b;out[Y]=.5F+sy*depth;
            out[YAW]=unit(seed,i,33)*6.28F;
        } else {
            // a wall: a runs along it (horizontal), b up it
            float tx=-sz,tz=sx;
            out[X]=sx*depth+tx*a;out[Z]=sz*depth+tz*a;out[Y]=.5F+b*.8F;
            out[YAW]=(float)Math.atan2(-sx,-sz); // head out, facing away from the wall
        }
        out[CLING]=1F;
        out[FLY]=Math.sin(time*.13F+unit(seed,i,34)*6.28F)>.93F?.5F:0F; // a twitch of the wings now and then
    }
}
