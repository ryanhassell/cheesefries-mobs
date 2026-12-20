package org.realisticworldgen.client;

import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;

/** SMALL FAUNA 2.15 (SF-26). The pure half of how the shrimp swarm is drawn, the layout of the picked look A: shrimp i of K sits on
 *  a 1.0-radius disc at a place seeded from the swarm's seed and i, plus two slow sine drifts, 0 to 1.4 model units over the bed,
 *  facing its drift, with a pick bob every 20 to 40 ticks; a scare sends every shrimp flicking backwards while the cluster spreads to
 *  1.6 and regathers to 1.0. EVERYTHING here is a function of (seed, i, K, tick, ticks since the scare): no per-shrimp server state,
 *  which is what lets one entity draw a dozen. The cap and the distance cull are {@link SwarmDraw#members}'s.
 *
 *  {@code since} is time in the LOOK's scale: the envelope runs 60 of them from the scare to rest, so the renderer hands in the
 *  game's scatter age (0 to {@code ShrimpSwarm.SCATTER_TICKS}, 40) times {@link #LOOK_PER_TICK}. {@code loop} swaps the in-game drift
 *  periods (60 and 97 ticks) for 45 and 90 so a ninety-tick studio preview loops cleanly. */
public final class ShrimpSwarmLayout {
    private ShrimpSwarmLayout() {}
    /** One block, in model units. */
    public static final float DISC=16F;
    /** What a scare is measured in: look time per game tick of the 40-tick scatter (the look's envelope is 60 long). */
    public static final float LOOK_PER_TICK=1.5F;
    /** Where the thing that scared them stands (model x, z). A swarm bolts from its threat and turns to run, so in the swarm's own frame
     *  the threat is behind it (model +z; the swarm faces -z). */
    public static final float THREAT_X=0F,THREAT_Z=30F;

    /** One shrimp this frame: its place (model units, y up from the bed), heading and the scalars the model takes. */
    public record Placed(float x,float y,float z,float yaw,float pick,float flick,float swim,float individual,boolean eggs) {}

    static float h(int seed,int i,int track) {
        int x=seed*0x9E3779B1+i*0x85EBCA6B+track*0xC2B2AE35;
        x^=x>>>15;x*=0x2C1B3C6D;x^=x>>>12;x*=0x297A2D39;x^=x>>>15;
        return (x>>>8)/(float)(1<<24);
    }

    /** 0 at rest, up to 1 in six look-ticks of the scare, held to 20, back to 0 by 60. */
    public static float envelope(float since) {
        if(since<0) return 0;
        if(since<6) return MobAnimations.easeOut(since/6F);
        if(since<20) return 1;
        if(since<60) return 1-MobAnimations.ease((since-20)/40F);
        return 0;
    }

    /** The tail's curl through a flick: snaps under in the first quarter, lets go slowly. */
    public static float curl(float flick) {
        if(flick<=0||flick>=1) return 0;
        return MobAnimations.easeOut(Math.min(1,flick/.25F))*(1-MobAnimations.ease((flick-.3F)/.7F));
    }

    private static float[] drift(int seed,int i,float t,boolean loop) {
        float p1=loop?45:60,p2=loop?90:97;
        float a=h(seed,i,10)*Mth.TWO_PI,b=h(seed,i,11)*Mth.TWO_PI,c=h(seed,i,12)*Mth.TWO_PI,d=h(seed,i,13)*Mth.TWO_PI;
        return new float[]{2.4F*Mth.sin(Mth.TWO_PI*t/p1+a)+1.3F*Mth.sin(Mth.TWO_PI*t/p2+b),
                2.4F*Mth.sin(Mth.TWO_PI*t/p1+c)+1.3F*Mth.sin(Mth.TWO_PI*t/p2+d)};
    }
    private static float[] home(int seed,int i,int k) {
        float ang=i*2.39996F+h(seed,i,0)*1.2F;
        float r=DISC*Mth.sqrt((i+.5F)/k)*(.78F+.3F*h(seed,i,1));
        return new float[]{r*Mth.cos(ang),r*Mth.sin(ang)};
    }
    /** Away from the threat: the unit vector from it to this shrimp's home. */
    private static float[] away(int seed,int i,int k,float threatX,float threatZ) {
        var home=home(seed,i,k);
        float dx=home[0]-threatX,dz=home[1]-threatZ,len=Mth.sqrt(dx*dx+dz*dz);
        return len<1e-4F?new float[]{0,-1}:new float[]{dx/len,dz/len};
    }
    private static float[] position(int seed,int i,int k,float t,float since,boolean loop,float threatX,float threatZ) {
        var home=home(seed,i,k);var aw=away(seed,i,k,threatX,threatZ);var dr=drift(seed,i,t,loop);
        float e=envelope(since),push=5F*(.7F+.6F*h(seed,i,3));
        float spread=1+.6F*e,calm=1-.6F*e;
        return new float[]{home[0]*spread+aw[0]*push*e+dr[0]*calm,home[1]*spread+aw[1]*push*e+dr[1]*calm};
    }
    private static float angleLerp(float from,float to,float f) {
        float d=Mth.wrapDegrees((to-from)*Mth.RAD_TO_DEG)*Mth.DEG_TO_RAD;
        return from+d*f;
    }

    /** Shrimp i of k at tick t, {@code since} look-ticks after a scare (negative: no scare), the threat behind the swarm. */
    public static Placed place(int seed,int i,int k,float t,float since,boolean loop) {
        return place(seed,i,k,t,since,loop,THREAT_X,THREAT_Z);
    }
    /** The same with the threat where the caller says (the studio's sheets put it beside the swarm). */
    public static Placed place(int seed,int i,int k,float t,float since,boolean loop,float threatX,float threatZ) {
        var a=position(seed,i,k,t-1,since,loop,threatX,threatZ);var b=position(seed,i,k,t+1,since,loop,threatX,threatZ);
        var c=position(seed,i,k,t,since,loop,threatX,threatZ);
        var d0=drift(seed,i,t-1,loop);var d1=drift(seed,i,t+1,loop);
        float e=envelope(since);
        // A model yaw of theta faces (-sin theta, -cos theta): the head leads along the drift.
        float driftYaw=(float)Mth.atan2(-(d1[0]-d0[0]),-(d1[1]-d0[1]));
        var aw=away(seed,i,k,threatX,threatZ);
        float threatYaw=(float)Mth.atan2(aw[0],aw[1]);   // facing the threat: it flicks backwards, away from it
        float yaw=angleLerp(driftYaw,threatYaw,Math.clamp(e*3,0,1));
        float speed=Mth.sqrt((b[0]-a[0])*(b[0]-a[0])+(b[1]-a[1])*(b[1]-a[1]))/2;
        float swim=Math.clamp(speed/.3F,0,1);
        // The pick: a bump eight ticks long every 20 to 40 ticks (in the preview, 18, 30, 45 or 90).
        float period=loop?new float[]{18,30,45,90}[(int)(h(seed,i,4)*4)%4]:20+20*h(seed,i,4);
        float u=((t+h(seed,i,5)*period)%period)/8F;
        float pick=(u<1?Mth.sin(u*Mth.PI):0)*(1-e);
        float y=.7F+.7F*Mth.sin(Mth.TWO_PI*t/(loop?90:73)+h(seed,i,14)*Mth.TWO_PI);
        y=Mth.lerp(pick,y,0F);
        // The flicks: one right at the scare, a second for most of them nine ticks later.
        float flick=0;
        if(since>=0) {
            float ev=since-h(seed,i,3)*3.2F;
            if(ev>=0&&ev<6) flick=ev/6F;
            else if(h(seed,i,6)<.6F&&ev-9>=0&&ev-9<6) flick=(ev-9)/6F;
        }
        return new Placed(c[0],y,c[1],yaw,pick,flick,flick>0?0:swim,h(seed,i,8),h(seed,i,7)<.3F);
    }
}
