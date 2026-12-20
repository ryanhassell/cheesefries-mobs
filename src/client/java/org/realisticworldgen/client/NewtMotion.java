package org.realisticworldgen.client;

import net.minecraft.util.Mth;

/** SMALL FAUNA 2.16 (SF-32). The motion both newt looks share, as numbers: the models read them and move their own parts.
 *  Four things a newt does: REST (breathe, look about, curl the tail, shift a foreleg), WALK (a salamander's gait: diagonal
 *  pairs, the body bending toward the stepping foreleg and the tail swinging against it; on land with the head up, on the
 *  pond bed slower with the head low), and SWIM UP (kick off the bed with the legs swept back, climb on the tail's beat,
 *  level out and gulp at the surface, dive nose down).
 *
 *  Legs: 0 front right (-x), 1 front left (+x), 2 hind right, 3 hind left. A leg's SWING is its yaw about the shoulder,
 *  forward positive; its LIFT raises the foot. Body pitch is nose UP positive. */
final class NewtMotion {
    private NewtMotion() {}

    static final class Pose {
        float y,pitch,roll,yaw;
        float headPitch,headYaw,jaw;
        float tail1,tail2;
        final float[] swing=new float[4],lift=new float[4];
    }

    static float frac(float v) {return v-Mth.floor(v);}
    static float smooth(float u) {u=Math.clamp(u,0,1);return u*u*(3-2*u);}
    /** A smooth path through keyed values given as x,y pairs: the value at {@code p} in 0..1. */
    static float key(float p,float... kv) {
        p=Math.clamp(p,0,1);
        for(int i=2;i<kv.length;i+=2) if(p<=kv[i]) return Mth.lerp(smooth((p-kv[i-2])/(kv[i]-kv[i-2])),kv[i-1],kv[i+1]);
        return kv[kv.length-1];
    }
    /** A half-sine bump between a and b, 0 elsewhere. */
    static float bump(float p,float a,float b) {return p>a&&p<b?Mth.sin(Mth.PI*(p-a)/(b-a)):0;}
    /** A triangle of half-width w round c. */
    static float tri(float p,float c,float w) {return Math.max(0,1-Math.abs(p-c)/w);}

    /** A step: swing in -1 (foot back) .. 1 (foot forward), and lift 0..1. The foot slides back in a straight line while it
     *  is down (62% of the cycle) and returns in an arc. */
    static float[] step(float q) {
        q=frac(q);
        if(q<.62F) return new float[]{1-2*q/.62F,0};
        float u=(q-.62F)/.38F;
        return new float[]{-1+2*smooth(u),Mth.sin(Mth.PI*u)};
    }

    private static final float[] REST_SWING={.30F,.22F,-.25F,-.18F};

    static Pose pose(float t,float own,float stride,float moving,float bed,boolean rising,float rise) {
        var o=new Pose();
        float tw=Mth.TWO_PI,p=frac(t/120F+own/tw);
        // ---- REST: it breathes, looks about, curls its tail, shifts a foreleg ----
        float br=Mth.sin(tw*6*p+own);
        o.y=.04F*br;
        o.headPitch=.03F+.03F*br;
        o.headYaw=.42F*Mth.sin(tw*p)+.10F*Mth.sin(tw*3*p+1);
        o.jaw=.16F*tri(p,.33F,.05F)+.12F*tri(p,.78F,.04F);
        o.tail1=.20F*Mth.sin(tw*p+.7F);o.tail2=.30F*Mth.sin(tw*p+1.5F);
        o.roll=.015F*Mth.sin(tw*2*p+own);
        for(int i=0;i<4;i++) o.swing[i]=REST_SWING[i];
        float shift=bump(p,.52F,.66F),twitch=bump(p,.85F,.93F);
        o.lift[0]=.5F*shift;o.swing[0]+=.18F*shift;
        o.lift[3]=.4F*twitch;o.swing[3]-=.12F*twitch;
        // ---- WALK ----
        if(moving>0) {
            float amp=Mth.lerp(bed,.55F,.38F),lf=Mth.lerp(bed,.55F,.40F),cw=1+.4F*bed;
            float[] ph={0,.5F,.5F,0};
            for(int i=0;i<4;i++) {
                var s=step(stride+ph[i]);
                o.swing[i]=Mth.lerp(moving,o.swing[i],amp*s[0]+(i<2?.10F:-.10F));
                o.lift[i]=Mth.lerp(moving,o.lift[i],lf*s[1]);
            }
            float by=.13F*Mth.sin(tw*stride);
            o.yaw=Mth.lerp(moving,o.yaw,by);
            o.headYaw=Mth.lerp(moving,o.headYaw,-.6F*by+.08F*Mth.sin(tw*2*stride));
            o.headPitch=Mth.lerp(moving,o.headPitch,Mth.lerp(bed,.10F,-.12F)+.04F*Mth.sin(tw*2*stride));
            o.jaw=Mth.lerp(moving,o.jaw,0);
            o.tail1=Mth.lerp(moving,o.tail1,-.30F*cw*Mth.sin(tw*stride-.4F));
            o.tail2=Mth.lerp(moving,o.tail2,-.34F*cw*Mth.sin(tw*stride-1.3F));
            o.pitch=moving*bed*.06F;
            o.y=Mth.lerp(moving,o.y,-.10F*bed);
        }
        // ---- SWIM UP ----
        if(rising) {
            float r=rise;
            o.pitch=key(r, 0,.10F, .12F,.55F, .30F,.70F, .50F,.55F, .62F,.20F, .70F,.22F, .78F,.10F, .90F,-.35F, 1,.10F);
            o.headPitch=key(r, 0,.05F, .30F,0, .62F,.10F, .70F,.50F, .78F,.10F, .90F,-.2F, 1,.05F);
            o.jaw=key(r, 0,0, .62F,.04F, .66F,.15F, .70F,.85F, .74F,.85F, .78F,.1F, .82F,0, 1,0);
            float amp=key(r, 0,.25F, .12F,.55F, .50F,.50F, .62F,.18F, .78F,.15F, .90F,.5F, 1,.25F);
            float ph=tw*5*r;
            o.tail1=amp*Mth.sin(ph);o.tail2=1.15F*amp*Mth.sin(ph-.9F);
            o.yaw=.25F*amp*Mth.sin(ph+.6F);
            o.headYaw=-.6F*o.yaw;
            o.roll=.05F*bump(r,.62F,.78F);
            // the box stays put and the model rises with it: lifted by what its pitch swings the tail or the nose below the floor
            o.y=-4.6F*Math.abs(Mth.sin(o.pitch));
            float w=key(r, 0,0, .10F,1, .90F,1, 1,0);
            float tuck=key(r, 0,-1.1F, .5F,-1.15F, .62F,-.45F, .78F,-.5F, .9F,-1.1F, 1,-1.1F);
            for(int i=0;i<4;i++) {
                float rs=(i<2?.30F:-.25F)+(i%2==0?0:-.08F);
                o.swing[i]=Mth.lerp(w,rs,tuck+.06F*i);
                o.lift[i]=Mth.lerp(w,0,.12F);
            }
        }
        return o;
    }
}
