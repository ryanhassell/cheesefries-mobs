package org.realisticworldgen.client;

import net.minecraft.util.Mth;

/** SF-13 look candidates. The one motion both sculpin looks share, as numbers: the models read them and move their own
 *  parts. Three things a sculpin does: sit STILL with the fans spread flat and breathe, HOP (crouch with the fans cocked,
 *  a hard push back with the fans and a whip of the tail, a low arc with the fans swept back along the flanks, a landing
 *  where they flare to catch it), and SETTLE (the fans flare out in turn, one a beat behind the other, the body presses
 *  to the bed and the tail slackens).
 *
 *  A sculpin never leaves the bed by more than a couple of units, so the arc is low, and the body never goes BELOW its
 *  rest height: the belly is the floor of the box.
 *
 *  Sides: 0 is the +x fan, 1 the -x fan. A fan's SWEEP is its yaw back from straight out (about the shoulder), its LIFT is
 *  its tip raised off the bed. */
final class SculpinMotion {
    private SculpinMotion() {}

    static final class Pose {
        /** Body: offset from rest (negative is up), squash (1 is none), pitch (positive is nose down), roll, yaw. */
        float y,squash=1,pitch,roll,yaw;
        /** Head pitch relative to the body, the upper lip's lift, the tail's swing and the tail fan's spread. */
        float head,jaw,tail,fan=1;
        /** How upright the dorsal fins are, 1 up and 0.35 laid back. */
        float erect=1;
        final float[] sweep=new float[2],lift=new float[2];
    }

    private static final float[] HOP_X={0,.10F,.20F,.32F,.48F,.66F,.82F,.92F,1};
    private static final float[] HOP_Y={0,-.2F,-.9F,-2.1F,-2.3F,-1.5F,-.8F,-.15F,0};
    private static final float[] HOP_PITCH={0,.04F,-.10F,-.27F,-.14F,.05F,.12F,.05F,0};
    private static final float[] HOP_FINS={1,.62F,.15F,.05F,.06F,.12F,.85F,1.05F,1};
    private static final float[] HOP_TAIL={0,.50F,-.62F,.45F,-.25F,.18F,-.10F,.04F,0};
    private static final float[] HOP_HEAD={0,.05F,-.08F,-.22F,-.10F,.06F,.08F,.03F,0};
    private static final float[] HOP_JAW={.1F,.0F,.35F,.45F,.25F,.1F,.3F,.1F,.1F};
    private static final float[] HOP_ERECT={1,.9F,.5F,.35F,.35F,.4F,.8F,1,1};
    private static final float[] HOP_FAN={1,.8F,1.3F,1.2F,1.0F,.9F,1.15F,1,1};
    private static final float[] SET_X={0,.30F,.55F,.80F,1};
    private static final float[] SET_FINS={.45F,.95F,1.12F,1.0F,1};
    private static final float[] SET_ERECT={.5F,.5F,.8F,1,1};

    /** A smooth path through keyed values: the value at {@code p} in 0..1. */
    static float key(float p,float[] xs,float[] ys) {
        p=Math.clamp(p,0,1);
        for(int i=1;i<xs.length;i++) if(p<=xs[i]) {
            float u=(p-xs[i-1])/(xs[i]-xs[i-1]);
            u=u*u*(3-2*u);
            return Mth.lerp(u,ys[i-1],ys[i]);
        }
        return ys[ys.length-1];
    }

    static Pose pose(float t,float own,float hop,float settle,float fins) {
        var o=new Pose();
        float breath=Mth.sin(t*.12F+own);
        boolean hopping=hop>0&&hop<1,settling=settle>0&&settle<1;
        float f=fins;
        // ---- STILL: it breathes, the tail drifts, the fans flutter a beat apart ----
        o.head=-.03F*(.5F+.5F*breath);
        o.jaw=.12F+.10F*(.5F+.5F*breath);
        o.tail=.10F*Mth.sin(t*.07F+own)+.05F*Mth.sin(t*.19F+own*2);
        o.roll=.02F*Mth.sin(t*.05F+own*2);
        o.yaw=.02F*Mth.sin(t*.04F+own);
        o.erect=1-.06F*(.5F+.5F*Mth.sin(t*.09F+own));
        o.fan=.96F+.05F*Mth.sin(t*.13F+own+1);
        if(hopping) {
            f=key(hop,HOP_X,HOP_FINS);
            o.y=key(hop,HOP_X,HOP_Y);
            o.pitch=key(hop,HOP_X,HOP_PITCH);
            o.tail=key(hop,HOP_X,HOP_TAIL);
            o.head=key(hop,HOP_X,HOP_HEAD);
            o.jaw=key(hop,HOP_X,HOP_JAW);
            o.erect=key(hop,HOP_X,HOP_ERECT);
            o.fan=key(hop,HOP_X,HOP_FAN);
            o.roll=.07F*Mth.sin(hop*Mth.TWO_PI*1.5F+own);
            o.yaw=.06F*Mth.sin(hop*Mth.TWO_PI);
        }
        if(settling) {
            f=key(settle,SET_X,SET_FINS);
            float fade=1-settle;
            o.squash=1-.13F*Mth.sin(Mth.PI*Math.min(1,settle*1.6F))*fade;
            o.roll=.11F*fade*Mth.sin(settle*Mth.TWO_PI*2);
            o.tail=.38F*fade*Mth.sin(settle*Mth.TWO_PI*2+.6F);
            o.yaw=.07F*fade*Mth.sin(settle*Mth.TWO_PI*2+1.3F);
            o.head=.035F*Mth.sin(Mth.PI*Math.min(1,settle*2))*fade;
            o.jaw=.18F*fade;
            o.erect=key(settle,SET_X,SET_ERECT);
            o.fan=.8F+.2F*settle+.25F*fade*Mth.sin(settle*Mth.TWO_PI*2);
        }
        for(int s=0;s<2;s++) {
            // The second fan follows the first by a beat in a settle, so the flare is never a mirror.
            float fs=settling&&s==1?key(Math.max(0,settle-.14F),SET_X,SET_FINS):f;
            float flutter=Mth.sin(t*.17F+own+s*2.3F)*(settling||hopping?0:1);
            o.sweep[s]=Mth.lerp(Math.clamp(fs,0,1.15F),1.25F,.40F)+.07F*Mth.sin(own+s*1.7F)*Math.clamp(fs,0,1)+.05F*flutter;
            o.lift[s]=Math.max(0,.6F*(1-Math.clamp(fs,0,1)))+.045F*flutter*Math.clamp(fs,0,1)+.03F*Math.clamp(fs,0,1);
        }
        return o;
    }
}
