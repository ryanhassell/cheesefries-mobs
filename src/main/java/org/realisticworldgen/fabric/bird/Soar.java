package org.realisticworldgen.fabric.bird;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;

/** BIG FAUNA BF-B9 (1.10). SOARING: how a condor stays up for minutes without a wingbeat. The steering is pure over a {@link Ground},
 *  so it is tested on a fake slope; the condor's goal only feeds it the world and moves the bird by the velocity it returns.
 *
 *  <ul>
 *  <li><b>RIDGE lift</b>: where the ground RISES INTO THE WIND within {@link #RIDGE_REACH} blocks (the ground six blocks upwind is at least
 *      {@link #RIDGE_RISE_LEAST} higher than the ground under the bird) the wind is forced up the slope and the bird holds in it, flying
 *      along the ridge and turning back at the ends. No rise, no lift: a flat field, or the lee of a slope, gives nothing.</li>
 *  <li><b>THERMAL</b>, by day only, over open sunlit ground: a column of rising air in a 64-block cell (found from the world seed, not
 *      stored), of radius {@link #R_MIN} to {@link #R_MAX}; the bird circles it at that radius and climbs until it reaches
 *      {@link #CEILING} above the ground.</li>
 *  <li><b>GLIDE</b> otherwise, sinking slowly, toward the nearest thermal by day or upwind to look for a slope; <b>FLAP</b> only to climb
 *      out when it has sunk to {@link #FLAP_BELOW} above the ground with no lift (the design's {@code flapGlide}).</li></ul>
 *
 *  THE BUDGET: the world is read through {@link Ground#groundY}, one heightmap read each, at most {@link #MAX_READS} (two: under the bird
 *  and six blocks upwind) every {@link #READ_EVERY} (40) ticks; between reads the bird steers by what it last saw. The count is kept
 *  here ({@link #readsSince}) so a test can hold it. Units: blocks and ticks. */
public final class Soar {
    /** What the bird is doing in the air; the ordinal is the byte the server sends (0 is "not soaring"). */
    public enum Mode {
        NONE,GLIDE,RIDGE,THERMAL,FLAP;
        public static Mode of(int code) {return values()[Math.clamp(code,0,values().length-1)];}
    }
    /** The world as the soaring reads it. */
    public interface Ground {
        /** The height of what blocks motion at the column: ONE heightmap read. {@link Integer#MIN_VALUE} when the chunk is not loaded. */
        int groundY(int x,int z);
        /** Whether the ground (at the height just read) is open to the sky: a light read, not a heightmap read. */
        boolean sunlit(int x,int z,int groundY);
    }
    /** The wind the air moves with, blocks a second toward which it blows. */
    public record Wind(double x,double z) {
        public static final Wind CALM=new Wind(0,0);
        public double speed() {return Math.hypot(x,z);}
    }
    /** A column of rising air. */
    public record Thermal(double x,double z,double radius,double strength) {}

    public static final int READ_EVERY=40,MAX_READS=2,RIDGE_REACH=6,RIDGE_RISE_LEAST=3,RIDGE_RISE_FULL=9;
    /** The thermal radius range of the design, and the cell the world is divided into. */
    public static final double R_MIN=12,R_MAX=20;
    public static final int CELL=64;
    /** Blocks above the ground at which it flaps out of no lift, stops flapping, and stops climbing. */
    public static final double FLAP_BELOW=6,FLAP_UNTIL=16,CEILING=56;
    /** Vertical speeds, blocks a tick: still-air sink, the strongest ridge lift, the strongest thermal lift, a flap's climb. */
    public static final double SINK=.012,RIDGE_LIFT=.034,THERMAL_LIFT=.06,FLAP_CLIMB=.07;
    /** Horizontal speeds, blocks a tick: gliding, circling, flapping. */
    public static final double GLIDE_SPEED=.26,CIRCLE_SPEED=.22,FLAP_SPEED=.20;
    /** The most the heading turns in a tick (radians), and how far from home a bird glides before it turns back. */
    public static final double TURN_MAX=.06,HOME_RADIUS=160;
    /** How far a thermal pulls a gliding bird, and the lowest wind that makes a ridge work (blocks a second). */
    public static final double THERMAL_SEEK=96,WIND_LEAST=1.0;
    /** A ridge is flown one way for this long, then back. */
    public static final int RIDGE_LEG=480;

    private final long seed;
    private Mode mode=Mode.NONE;
    private double heading;
    private int side=1,spin=1,legLeft=RIDGE_LEG;
    private long nextRead=Long.MIN_VALUE;
    private int groundHere=Integer.MIN_VALUE,groundUpwind=Integer.MIN_VALUE;
    private boolean sunlit;
    private double ridge;
    private Thermal thermal;
    private int thermalBan;
    private double bank;
    private int dry;
    private final ArrayDeque<Long> readLog=new ArrayDeque<>();

    /** @param seed the world seed (or any number): the same seed gives the same thermals.
     *  @param heading the bird's heading to begin with, radians, as {@code atan2(z,x)}. */
    public Soar(long seed,double heading) {this.seed=seed;this.heading=heading;}

    public Mode mode() {return mode;}
    public double heading() {return heading;}
    /** -1 to 1: the bank of the wings, the sign being the turn (the model leans into it). */
    public double bank() {return bank;}
    /** The thermal the bird is working, or null. */
    public Thermal thermal() {return thermal;}
    /** 0 to 1: how much ridge lift the last look found. */
    public double ridge() {return ridge;}
    /** Ticks it has flapped for with no lift to hold it (a bout that goes on too long is ended by the goal). */
    public int dry() {return dry;}
    /** Heightmap reads made within the {@link #READ_EVERY} ticks up to {@code now}. */
    public int readsSince(long now) {
        int n=0;
        for(long t:readLog) if(now-t<READ_EVERY) n++;
        return n;
    }

    // ---------------------------------------------------------------- the world's thermals (pure)

    private static long mix(long z) {
        z=(z^(z>>>30))*0xBF58476D1CE4E5B9L;
        z=(z^(z>>>27))*0x94D049BB133111EBL;
        return z^(z>>>31);
    }
    private static double unit(long h,int shift) {return ((h>>>shift)&0xFFFF)/65536.0;}

    /** The thermal of one cell, or null (about three cells in five have one): its centre inside the cell's middle half, its radius 12 to 20. */
    public static Thermal thermalOf(long seed,int cellX,int cellZ) {
        long h=mix(seed^mix(cellX*0x9E3779B97F4A7C15L+cellZ*0xC2B2AE3D27D4EB4FL+17));
        if(unit(h,0)>=.6) return null;
        double x=cellX*(double)CELL+CELL*.25+unit(h,16)*CELL*.5,z=cellZ*(double)CELL+CELL*.25+unit(h,32)*CELL*.5;
        return new Thermal(x,z,R_MIN+unit(h,48)*(R_MAX-R_MIN),.6+unit(mix(h),0)*.4);
    }
    /** The nearest thermal whose centre is within {@code reach} of the point, among the nine cells round it. */
    public static Thermal thermalNear(long seed,double x,double z,double reach) {
        int cx=Mth.floor(x/CELL),cz=Mth.floor(z/CELL);
        Thermal best=null;double bestD=reach;
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            var t=thermalOf(seed,cx+dx,cz+dz);
            if(t==null) continue;
            double d=Math.hypot(t.x()-x,t.z()-z);
            if(d<bestD) {bestD=d;best=t;}
        }
        return best;
    }
    /** How strong the sun's heating is at a day time: 0 at night, a rise from tick 1000 to a peak at 6000 and a fall to 11000. */
    public static double sun(long dayTime) {
        long t=Math.floorMod(dayTime,24000L);
        if(t<1000||t>11000) return 0;
        return Math.sin(Math.PI*(t-1000)/10000.0);
    }
    /** The lift at a distance from a thermal's centre, 0 to 1: strongest in the middle, still lifting out to a third beyond the radius. */
    public static double thermalLift(Thermal t,double distance) {
        double r=distance/t.radius();
        return r>=1.3?0:Math.max(0,1-.4*r*r)*t.strength();
    }

    // ---------------------------------------------------------------- one tick

    /** Steers one tick and returns the velocity to move by. Looks at the world only when {@link #READ_EVERY} ticks have passed.
     *  @param home where the bird lives: it turns back when it has strayed {@link #HOME_RADIUS} from it. */
    public Vec3 step(Ground ground,Vec3 pos,Wind wind,long dayTime,long now,Vec3 home) {
        if(now>=nextRead) {look(ground,pos,wind,dayTime,now);nextRead=now+READ_EVERY;}
        if(thermalBan>0) thermalBan--;
        double agl=groundHere==Integer.MIN_VALUE?30:pos.y-groundHere;
        double sun=sun(dayTime);
        // Which lift it is in, decided every tick from what the last look found (the thermal is a pure function of the position).
        Thermal inside=null;double dist=0;
        if(thermal!=null&&sun>.15&&sunlit&&thermalBan==0) {
            dist=Math.hypot(pos.x-thermal.x(),pos.z-thermal.z());
            if(dist<=thermal.radius()*1.3) inside=thermal;
        }
        double vy,speed,want=heading;
        if(mode==Mode.FLAP) {
            if(agl>=FLAP_UNTIL||inside!=null||ridge>0) mode=Mode.GLIDE;
        }
        if(inside!=null&&agl<CEILING) {
            mode=Mode.THERMAL;
            double radial=Math.atan2(pos.z-inside.z(),pos.x-inside.x());
            double err=Math.clamp((dist-inside.radius())/inside.radius(),-.8,.8);
            want=radial+spin*(Math.PI/2+err*Math.PI/2);
            speed=CIRCLE_SPEED;
            vy=THERMAL_LIFT*thermalLift(inside,dist)*sun-SINK;
            dry=0;
        } else if(ridge>0&&agl>=2&&agl<CEILING*.75&&mode!=Mode.FLAP) {
            mode=Mode.RIDGE;
            double windAngle=Math.atan2(wind.z(),wind.x());
            if(--legLeft<=0) {side=-side;legLeft=RIDGE_LEG;}
            // Along the ridge (across the wind), nudged upwind when the lift is thin so it does not drift off the slope.
            want=windAngle+side*Math.PI/2+(windAngle+Math.PI-(windAngle+side*Math.PI/2))*(1-ridge)*.4;
            speed=GLIDE_SPEED;
            vy=RIDGE_LIFT*ridge-SINK;
            dry=0;
        } else {
            if(mode==Mode.THERMAL||mode==Mode.RIDGE) {
                mode=Mode.GLIDE;
                if(agl>=CEILING*.75) thermalBan=400;
            }
            if(mode==Mode.NONE) mode=Mode.GLIDE;
            if(mode!=Mode.FLAP&&agl<FLAP_BELOW) mode=Mode.FLAP;
            if(mode==Mode.FLAP) {vy=FLAP_CLIMB;speed=FLAP_SPEED;dry++;}
            else {vy=-SINK;speed=GLIDE_SPEED;}
            want=seek(pos,wind,sun,home);
        }
        double turn=Math.clamp(wrap(want-heading),-TURN_MAX,TURN_MAX);
        heading=wrap(heading+turn);
        bank=Math.clamp(turn/TURN_MAX,-1,1)*(mode==Mode.THERMAL?1:.5);
        return new Vec3(Math.cos(heading)*speed,vy,Math.sin(heading)*speed);
    }

    /** Where a gliding bird heads: home when it has strayed, the nearest thermal by day, else up into the wind to find a slope. */
    private double seek(Vec3 pos,Wind wind,double sun,Vec3 home) {
        if(home!=null&&Math.hypot(pos.x-home.x,pos.z-home.z)>HOME_RADIUS) return Math.atan2(home.z-pos.z,home.x-pos.x);
        if(sun>.15&&sunlit&&thermalBan==0) {
            var t=thermalNear(seed,pos.x,pos.z,THERMAL_SEEK);
            if(t!=null) return Math.atan2(t.z()-pos.z,t.x()-pos.x);
        }
        if(wind.speed()>=WIND_LEAST) return Math.atan2(-wind.z(),-wind.x());
        return heading;
    }

    /** The look: at most two heightmap reads (under the bird, six blocks upwind) and a light read. */
    private void look(Ground ground,Vec3 pos,Wind wind,long dayTime,long now) {
        while(!readLog.isEmpty()&&now-readLog.peekFirst()>=READ_EVERY) readLog.removeFirst();
        int x=Mth.floor(pos.x),z=Mth.floor(pos.z);
        groundHere=ground.groundY(x,z);readLog.addLast(now);
        sunlit=groundHere!=Integer.MIN_VALUE&&ground.sunlit(x,z,groundHere);
        ridge=0;
        if(wind.speed()>=WIND_LEAST) {
            double ux=-wind.x()/wind.speed(),uz=-wind.z()/wind.speed();
            groundUpwind=ground.groundY(Mth.floor(pos.x+ux*RIDGE_REACH),Mth.floor(pos.z+uz*RIDGE_REACH));readLog.addLast(now);
            if(groundHere!=Integer.MIN_VALUE&&groundUpwind!=Integer.MIN_VALUE) {
                int rise=groundUpwind-groundHere;
                if(rise>=RIDGE_RISE_LEAST) ridge=Math.clamp(rise/(double)RIDGE_RISE_FULL,.3,1);
            }
        }
        thermal=sun(dayTime)>.15&&sunlit?thermalNear(seed,pos.x,pos.z,THERMAL_SEEK):null;
    }

    private static double wrap(double a) {
        while(a>Math.PI) a-=2*Math.PI;
        while(a<-Math.PI) a+=2*Math.PI;
        return a;
    }

    /** Back to nothing: the bird has landed or been called off. */
    public void end() {mode=Mode.NONE;bank=0;dry=0;nextRead=Long.MIN_VALUE;thermal=null;ridge=0;}
    /** Turns away from rock or a tree: only the heading, the bank and the mode change. It leaves the next look and the read ledger alone
     *  (so the two-reads-per-{@link #READ_EVERY}-ticks bound holds against a cliff face) and does not clear {@link #dry()} (so a bird that keeps
     *  hitting rock is still ended by the goal's dry limit). */
    public void turnAway(double heading) {
        this.heading=wrap(heading);bank=0;mode=Mode.FLAP;
    }
    /** Takes off facing {@code heading} with the climb out already begun: flap until it has height. */
    public void begin(double heading) {
        this.heading=heading;mode=Mode.FLAP;nextRead=Long.MIN_VALUE;dry=0;
        spin=(mix(seed^Double.doubleToLongBits(heading))&1)==0?1:-1;
    }
}
