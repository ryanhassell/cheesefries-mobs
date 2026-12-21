package org.realisticworldgen.fabric.mob;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.WhaleRoads;

import java.util.EnumSet;
import java.util.function.DoubleSupplier;

/** R319, R202, R366. THE MIGRATION: cold feeding water in the summer, warm calving water in the winter, along the same
 *  road every year.
 *
 *  <h2>The season, from the year this world already has</h2>
 *  {@link BirdSeason} gives the world a ninety-six-day year and -- the part that matters here -- gives it a HEMISPHERE,
 *  so a whale south of the equator is half a year out of step with one north of it. That is the whole seasonal
 *  mechanism and there is no second one: {@link BirdSeason#phase(net.minecraft.world.level.LevelAccessor, BlockPos)}
 *  is asked once every {@link #THINK} ticks and its answer decides which way the animal is going. A player who sails
 *  from one hemisphere to the other in one season meets whales going the other way, which is correct and is free.
 *
 *  <h2>The route, from the planet's own temperature field</h2>
 *  "Cold feeding water" and "warm calving water" are the ends of a TEMPERATURE GRADIENT, and this planet has one: it is
 *  the field every climate rule in the mod already reads, it falls off toward the poles, and it is defined at every
 *  column whether a chunk exists or not. So "go to the feeding ground" is "go down the gradient" and "go to the calving
 *  ground" is "go up it" -- four column reads, once every few seconds, and no stored path, no waypoint list and no
 *  second field anywhere. It is also self-correcting: an animal that has arrived finds no gradient worth following and
 *  settles, which is what an animal on its feeding ground does.
 *
 *  <h2>"The same routes", which is the clause that needed real work</h2>
 *  Gradient-following alone gives a FAN: every animal goes poleward, but each on its own line, and a player who found
 *  whales here last year finds empty water this year. R319 asks for the opposite -- "they travel the same routes" --
 *  so the crossing is snapped to LANES. Take the direction across the gradient; the animal's position along that
 *  direction is its lateral coordinate; lane centres sit every {@link #LANE} blocks along it. An animal steers toward
 *  the centre of whatever lane it is in while it travels, so a scattered group funnels onto a handful of lines, the
 *  lines are the same lines for every animal and for every year because they are arithmetic on a fixed field, and a
 *  player who learns one has learned a place where whales pass. Nothing is stored and nothing is remembered.
 *
 *  <h2>Cheap</h2>
 *  The planet supplies the long bearing. Both kinds of ocean check local clearance
 *  once per decision, looking to the sides only when the bearing runs aground. */
public class WhaleRouteGoal extends Goal {
    /** Ticks between one decision and the next. A whale's course changes on the scale of minutes; asking more often
     *  would cost more and show less. */
    public static final int THINK=70;
    /** How far apart the sampling points for the temperature gradient are, in blocks. Far enough that the gradient is
     *  the planet's and not one column's noise. */
    public static final int GRADIENT=96;
    /** How far ahead the animal is steered in one go. Short enough that it answers the ground and long enough that it
     *  is unhurried -- R319's own word for how a great whale moves. */
    public static final int HOP=26;
    /** How far apart the roads are, in blocks. Close enough that a player sailing a coast crosses one; far enough
     *  apart that being ON one is a different thing from being at sea. */
    public static final int LANE=512;
    /** How hard the animal is pulled back toward the centre of its lane, as a share of the hop. A whale does not swim
     *  a ruled line, so the pull is gentle and the lane is a corridor rather than a rail. */
    public static final double LANE_PULL=.45;
    /** How far into the year's warm half the feeding push begins and ends. Outside it the animal is heading the other
     *  way; the changeover is what a player actually notices. */
    public static final float SUMMER_MIDDLE=.5F;
    /** The temperature difference across {@link #GRADIENT} blocks under which the animal counts as ARRIVED and stops
     *  pushing. At a feeding ground the sea is uniformly cold, so this is what makes an arrival an arrival. */
    public static final double FLAT=.004;

    private final PathfinderMob mob;
    private final DoubleSupplier speed;
    private int think;
    /** Which way it last decided to go, kept so the animal holds a course between decisions rather than drifting. */
    private double courseX,courseZ;
    private double orderX,orderY,orderZ,orderSpeed;
    private boolean ordered;
    private int detours;
    private double bearingX,bearingZ;
    /** Whether it is on its way to the feeding ground. Sent to the animal so it can say so to the model. */
    private boolean feeding;
    private boolean travelling;

    public WhaleRouteGoal(PathfinderMob mob,double speed) {
        this(mob,()->speed);
    }

    /** Only a route order samples this pace. Breath, feeding and escape retain their own speeds. */
    public WhaleRouteGoal(PathfinderMob mob,DoubleSupplier speed) {
        this.mob=mob;this.speed=speed;
        this.think=mob.getRandom().nextInt(THINK);
        setFlags(EnumSet.of(Flag.MOVE));
    }
    /** Whether the animal is pushing for the cold end of its road. */
    public boolean feeding() {return feeding;}
    /** Whether it is actually going anywhere, or has arrived and is milling on its ground. */
    public boolean travelling() {return travelling;}

    /** R433. IT LETS GO WHEN IT HAS ARRIVED. The goal used to hold the whale's MOVE for as long as it was in water,
     *  travelling or not, so the wander under it -- "the wandering goal below takes it", as the arrival above says --
     *  never ran, and a whale on its ground lay dead in the water: the harness measured two thirds of its time stuck.
     *  It now runs while there is a road to follow, asks again every {@link #THINK} ticks when there is not, and turns
     *  along the coast at once when it is pressing into the bottom or a shore. */
    @Override public boolean canUse() {
        if(!mob.isInWater()) return false;
        if(travelling) return true;
        if(--idle>0) return false;
        idle=THINK;think=0;
        decide();
        return travelling;
    }
    private int idle;
    /** Whether it was pressing into something when it last decided: the course is turned along the coast. */
    private boolean blocked;
    /** Ticks of pressing it takes before it turns, so one bump is not a turn. */
    private int pressed=10;
    @Override public boolean canContinueToUse() {return mob.isInWater()&&travelling;}
    @Override public void stop() {
        // A lunge or a breath can carry the animal to a different part of the bay.
        if(travelling) idle=0;
        releaseOrder();
        detours=0;
        travelling=false;
        blocked=false;
        pressed=10;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void tick() {
        // A running-only selector pass may skip the continuation check.
        if(!canContinueToUse()){stop();return;}
        // Pressing into the bottom or a shore: turn now, not at the next decision.
        if(mob.horizontalCollision&&travelling&&think>10&&--pressed<=0) {think=1;blocked=true;pressed=10;}
        if(--think>0) {
            if(courseX!=0||courseZ!=0)
                steer(courseX,courseZ);
            return;
        }
        decide();
    }
    private void decide() {
        think=THINK;
        var planet=MobSpawns.planet(mob.level());
        if(planet==null) {
            // Keep the original crossing for a few hops around a reef.
            // An extended coastline eventually becomes the new bearing.
            if(detours==0||detours>=3) {
                double yaw=Math.toRadians(mob.getYRot());
                bearingX=-Math.sin(yaw);
                bearingZ=Math.cos(yaw);
                detours=0;
            }
            localCourse(bearingX,bearingZ);
            return;
        }
        var at=mob.blockPosition();
        // WHICH WAY, from the year and the hemisphere. BirdSeason has already turned the world clock and the latitude
        // into one number; the warm half of a place's own year is when the animal wants the cold end of its road.
        float phase=BirdSeason.phase(mob.level(),at);
        feeding=Mth.cos((phase-SUMMER_MIDDLE)*Mth.TWO_PI)>0;

        // THE GRADIENT, four column reads. Warmer is the direction the calving ground is in; the feeding ground is
        // the other way. The model is asked directly rather than through the level, so this works over unloaded sea.
        double east=temperature(planet,at.getX()+GRADIENT,at.getZ());
        double west=temperature(planet,at.getX()-GRADIENT,at.getZ());
        double south=temperature(planet,at.getX(),at.getZ()+GRADIENT);
        double north=temperature(planet,at.getX(),at.getZ()-GRADIENT);
        double gx=east-west,gz=south-north;
        double slope=Math.hypot(gx,gz);
        if(slope<FLAT) {
            // ARRIVED. There is nowhere warmer or colder worth swimming to, which at this end of a road is what being
            // on a ground means. The animal stops pushing and the wandering goal below takes it.
            releaseOrder();travelling=false;courseX=0;courseZ=0;
            return;
        }
        double dirX=(feeding?-gx:gx)/slope,dirZ=(feeding?-gz:gz)/slope;

        // THE LANE. Across the gradient is across the road; where the animal stands along that line decides which lane
        // it is in, and it is steered toward that lane's centre as it goes. Every whale in this water is steered to the
        // same centres, because the centres are arithmetic on a field that does not change.
        double acrossX=-dirZ,acrossZ=dirX;
        double along=at.getX()*acrossX+at.getZ()*acrossZ;
        double centre=Math.round(along/LANE)*(double)LANE;
        double off=Math.clamp((centre-along)/LANE,-1,1);
        double wantX=dirX+acrossX*off*LANE_PULL,wantZ=dirZ+acrossZ*off*LANE_PULL;
        double length=Math.hypot(wantX,wantZ);
        if(length<1e-6) {courseX=dirX;courseZ=dirZ;} else {courseX=wantX/length;courseZ=wantZ/length;}

        // AND IT STAYS ON THE ROAD. A course that would run the animal onto a shelf or into a sound is turned along
        // the coast instead. Check this long bearing against the actual shelf below.
        int aheadX=(int)(at.getX()+courseX*HOP*2),aheadZ=(int)(at.getZ()+courseZ*HOP*2);
        if(!blocked&&!WhaleRoads.road(planet,aheadX,aheadZ)) {
            double turnX=acrossX,turnZ=acrossZ;
            if(!WhaleRoads.road(planet,(int)(at.getX()+turnX*HOP*2),(int)(at.getZ()+turnZ*HOP*2))) {turnX=-turnX;turnZ=-turnZ;}
            courseX=turnX;courseZ=turnZ;
        }
        localCourse(courseX,courseZ);
    }

    private void localCourse(double x,double z) {
        int side=(mob.getUUID().getLeastSignificantBits()&1)==0?1:-1;
        var direction=WhaleShelf.choose(mob.level().getChunkSource()::getChunkNow,
                mob.getBoundingBox(),x,z,side,blocked);
        blocked=false;
        travelling=direction!=null;
        if(!travelling) {
            releaseOrder();
            courseX=courseZ=0;
            detours=0;
            return;
        }
        detours=direction.x*x+direction.z*z>.999?0:detours+1;
        courseX=direction.x;
        courseZ=direction.z;
        steer(courseX,courseZ);
    }

    private void steer(double x,double z) {
        orderX=mob.getX()+x*HOP;
        orderY=mob.getY();
        orderZ=mob.getZ()+z*HOP;
        orderSpeed=speed.getAsDouble();
        mob.getMoveControl().setWantedPosition(orderX,orderY,orderZ,orderSpeed);
        ordered=true;
    }

    // A swim order otherwise persists after a newly blocked passage.
    // Never cancel a newer order from a breath, lunge or calf reunion.
    private void releaseOrder() {
        if(!ordered)return;
        ordered=false;
        var move=mob.getMoveControl();
        if(move.hasWanted()&&move.getWantedX()==orderX&&move.getWantedY()==orderY
                &&move.getWantedZ()==orderZ&&move.getSpeedModifier()==orderSpeed)
            move.setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
    }

    private static double temperature(PlanetModel planet,int x,int z) {return planet.column(x,z).temperature();}
}
