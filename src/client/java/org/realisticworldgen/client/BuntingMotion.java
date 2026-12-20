package org.realisticworldgen.client;

import net.minecraft.util.Mth;


/** SMALL FAUNA 2 (SF2-54, from the look sf2/look-snow_bunting r2, head 6d1d98118).  Every pose of one bird as plain numbers: hop-peck, take-off flash, flight, the wheel's bank and the
 *  landing. The same numbers drive look A and look B and every member of a flock. */
public final class BuntingMotion {
    private BuntingMotion() {}
    static final float TAU=(float)(Math.PI*2);

    /** One bird's pose. Wings: spread 0 folded .. 1 open level, flap + up, sweep how far the open wing is swept back. */
    public static final class P {
        public float x,z,yaw,lift,pitch,roll,crouch,breathe,peck,headPitch,headYaw,headRoll;
        public float spread,flapL,flapR,sweep=.22F,tailLift,tailFan,tailYaw,legs,legSwing;
        P lerp(P b,float t) {
            var r=new P();
            r.x=Mth.lerp(t,x,b.x);r.z=Mth.lerp(t,z,b.z);r.yaw=Mth.lerp(t,yaw,b.yaw);r.lift=Mth.lerp(t,lift,b.lift);
            r.pitch=Mth.lerp(t,pitch,b.pitch);r.roll=Mth.lerp(t,roll,b.roll);r.crouch=Mth.lerp(t,crouch,b.crouch);
            r.breathe=Mth.lerp(t,breathe,b.breathe);r.peck=Mth.lerp(t,peck,b.peck);
            r.headPitch=Mth.lerp(t,headPitch,b.headPitch);r.headYaw=Mth.lerp(t,headYaw,b.headYaw);r.headRoll=Mth.lerp(t,headRoll,b.headRoll);
            r.spread=Mth.lerp(t,spread,b.spread);r.flapL=Mth.lerp(t,flapL,b.flapL);r.flapR=Mth.lerp(t,flapR,b.flapR);
            r.sweep=Mth.lerp(t,sweep,b.sweep);r.tailLift=Mth.lerp(t,tailLift,b.tailLift);r.tailFan=Mth.lerp(t,tailFan,b.tailFan);
            r.tailYaw=Mth.lerp(t,tailYaw,b.tailYaw);r.legs=Mth.lerp(t,legs,b.legs);r.legSwing=Mth.lerp(t,legSwing,b.legSwing);
            return r;
        }
    }

    static float sin(float x) {return (float)Math.sin(x);}
    static float cos(float x) {return (float)Math.cos(x);}
    static float sm(float a,float b,float x) {float t=Math.clamp((x-a)/(b-a),0F,1F);return t*t*(3-2*t);}
    static float pulse(float x,float a,float b,float c,float d) {return sm(a,b,x)*(1-sm(c,d,x));}
    public static float frac(float x) {return x-(float)Math.floor(x);}
    static float rnd(int i,int k) {double v=Math.sin(i*12.9898+k*78.233)*43758.5453;return (float)(v-Math.floor(v));}
    public static P pose(String state,float ph,float ind) {
        return switch(state) {
            case "hop"->hop(ph,ind);
            case "peck"->peck(ph,ind);
            case "takeoff"->takeoff(ph,ind);
            case "fly","underwing"->fly(ph,ind,6F);
            case "wheel"->wheel(ph,ind);
            case "land"->land(ph,ind);
            default->stand(ph,ind);
        };
    }

    public static P stand(float ph,float ind) {
        var p=new P();float t=frac(ph+ind);
        p.pitch=-.10F;
        p.breathe=.10F*sin(TAU*4*ph+ind*6);
        p.headYaw=.75F*pulse(t,.06F,.14F,.28F,.36F)-.65F*pulse(t,.52F,.60F,.76F,.84F);
        p.headRoll=.2F*pulse(t,.06F,.14F,.28F,.36F);
        p.peck=.75F*(pulse(t,.40F,.43F,.44F,.47F)+pulse(t,.48F,.51F,.52F,.55F));
        p.spread=.06F*pulse(t,.84F,.88F,.90F,.94F);
        p.tailLift=.10F*pulse(t,.30F,.34F,.38F,.44F);
        p.tailYaw=.15F*pulse(t,.30F,.34F,.38F,.44F)-.1F*pulse(t,.60F,.64F,.68F,.72F);
        return p;
    }

    public static P hop(float u,float ind) {
        var p=new P();
        p.crouch=.55F*pulse(u,0F,.10F,.10F,.20F)+.4F*pulse(u,.30F,.34F,.36F,.44F);
        float t=(u-.14F)/.18F;boolean air=t>0&&t<1;float arc=air?sin((float)Math.PI*t):0F;
        p.lift=2.6F*arc;
        p.spread=.5F*arc;p.flapL=.55F*arc;p.flapR=.4F*arc*(1+.2F*ind);
        p.legs=.9F*arc;
        p.peck=pulse(u,.40F,.46F,.48F,.54F)+pulse(u,.58F,.64F,.66F,.72F);
        p.pitch=-.10F+.3F*pulse(u,.22F,.30F,.32F,.36F)+.3F*p.peck-.25F*pulse(u,.10F,.16F,.18F,.22F);
        p.tailLift=.35F*p.peck;
        p.headYaw=.3F*pulse(u,.78F,.84F,.90F,.96F);
        return p;
    }

    public static P peck(float u,float ind) {
        var p=new P();
        float run=pulse(u,.12F,.2F,.74F,.82F);
        float beat=Math.abs(sin(TAU*3*u+ind*3));
        p.peck=run*(.35F+.65F*beat);
        p.pitch=.42F*run-.1F*(1-run);
        p.tailLift=.5F*run;p.tailFan=.2F*run;
        p.headYaw=.3F*sin(TAU*u)*run;
        p.headPitch=-.5F*pulse(u,.84F,.9F,.94F,.99F);
        p.breathe=.1F*sin(TAU*4*u);
        return p;
    }

    public static P takeoff(float u,float ind) {
        var p=new P();
        p.crouch=.45F*pulse(u,0F,.14F,.16F,.22F)+.3F*pulse(u,.80F,.86F,.88F,.96F);
        p.lift=5.5F*sm(.16F,.34F,u)*(1-sm(.60F,.90F,u));
        float win=sm(.17F,.22F,u)*(1-sm(.74F,.88F,u));
        p.spread=win;
        p.flapL=-.8F*sin(TAU*5*(u-.2F))*pulse(u,.20F,.24F,.62F,.74F)+.5F*pulse(u,.12F,.16F,.17F,.2F);
        p.flapR=-.8F*sin(TAU*5*(u-.21F))*pulse(u,.20F,.24F,.62F,.74F)+.5F*pulse(u,.12F,.16F,.17F,.2F);
        p.legs=sm(.2F,.3F,u)*(1-sm(.62F,.78F,u));
        p.pitch=.3F*pulse(u,.04F,.12F,.14F,.18F)-.4F*pulse(u,.2F,.3F,.5F,.7F);
        p.tailFan=.7F*win;p.tailLift=.2F*win;
        p.headPitch=-.3F*pulse(u,.2F,.3F,.5F,.7F);
        return p;
    }

    public static P fly(float ph,float ind,float airLift) {
        var p=new P();float th=TAU*ph;
        p.lift=airLift+.6F*cos(th);
        p.spread=1-.4F*Math.max(0F,cos(th));
        p.flapL=.8F*sin(th);p.flapR=.8F*sin(th-.12F-ind*.1F);
        p.legs=1F;p.pitch=-.12F;p.sweep=.25F;p.tailFan=.5F;p.tailLift=.1F*sin(th);
        p.headPitch=.1F;
        return p;
    }

    public static P wheel(float ph,float ind) {
        var p=fly(frac(ph*4),ind,7F);
        float bank=sin(TAU*ph);
        float glide=(float)Math.pow(Math.abs(bank),3);
        p.roll=.8F*bank;
        p.yaw=.5F*sin(TAU*ph+1.2F);
        p.lift=7F+1.2F*sin(TAU*ph*2);
        p.flapL*=1-.7F*glide;p.flapR*=1-.7F*glide;
        p.spread=Math.max(p.spread,.55F+.45F*glide);
        p.tailYaw=.3F*bank;
        return p;
    }

    public static P land(float u,float ind) {
        var p=new P();
        p.lift=5.5F*(1-sm(0F,.64F,u));
        p.pitch=-.12F-.8F*pulse(u,.30F,.52F,.60F,.72F);
        p.spread=1-sm(.66F,.84F,u);
        float beat=.8F*sin(TAU*3.5F*u)*(1-sm(.35F,.6F,u));
        float cup=.9F*pulse(u,.5F,.58F,.66F,.74F);
        p.flapL=beat+cup;p.flapR=.9F*beat+cup*.9F;
        p.legs=u<.6F?1-1.9F*sm(.2F,.42F,u):-.9F*(1-sm(.66F,.8F,u));
        p.crouch=.5F*pulse(u,.62F,.68F,.70F,.80F);
        p.tailFan=.7F*(1-sm(.5F,.8F,u));p.tailLift=.4F*pulse(u,.4F,.55F,.62F,.74F);
        p.headPitch=.1F;p.headYaw=.4F*pulse(u,.84F,.9F,.93F,.99F);
        return p;
    }
}
