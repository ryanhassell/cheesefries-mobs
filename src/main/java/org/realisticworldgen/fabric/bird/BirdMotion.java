package org.realisticworldgen.fabric.bird;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** R430. WHAT A BIRD'S MODEL NEEDS TO KNOW ABOUT LEAVING THE GROUND AND ARRIVING ON IT, for every bird.
 *
 *  A bird is drawn differently climbing, cruising and coming in to land, and the part that says which is
 *  {@link BirdFlight} -- which only ever runs on the server. So on every client every bird was GROUNDED for the whole of
 *  every flight: the heron's laboured climb and its landing flare, both drawn since R402, had never once been seen in a
 *  game. The phase is SENT now (a bird defines one byte with {@link #define} and writes it with {@link #send}), and this
 *  eases what the model draws from it, on the client's own clock:
 *
 *  <ul>
 *  <li><b>launch</b>, 0 to 1 through a TAKE-OFF -- the crouch, the spring off the legs and the first heavy strokes --
 *      started on the tick the bird goes from the ground (or the water) to the air, and 0 at every other time;</li>
 *  <li><b>climb</b>, how hard it is working to gain height;</li>
 *  <li><b>land</b>, how far into its arrival it is: the cup, the brake, the legs coming forward last.</li>
 *  </ul>
 *
 *  One per bird, ticked from the bird's own client-side easing. */
public final class BirdMotion {
    /** How long a take-off takes, in ticks: about the time a big bird needs to get its feet off the ground. */
    public static final float LAUNCH_TICKS=14;
    public float launch,launchO,climb,climbO,land,landO;
    /** Since touchdown, 0 to 1: 0 in the air, easing up to 1 once the bird is down (1 for a bird that has not flown). A landing pose uses it to carry on from where an arrival that ended early had got to. */
    public float ground=1,groundO=1;
    /** What {@link #land} was on the tick the bird stopped being airborne (1 for a bird that has not flown). land falls again once it is down, so a landing pose that blends out of its
     *  aloft end holds that end here instead of playing the arrival backwards. Nothing in this class reads it. */
    public float touchdown=1;
    /** How fast the settled pose takes over after touchdown, a share a tick (sixteen ticks: at twelve a wing still open from an arrival that ended early shut faster than a full
     *  arrival's does). */
    public static final float GROUND_RATE=.0625F;
    private boolean wasAirborne,wasGrounded;

    /** The synced byte, defined once per bird class. */
    public static EntityDataAccessor<Byte> define(Class<? extends Entity> bird) {
        return SynchedEntityData.defineId(bird,EntityDataSerializers.BYTE);
    }
    /** A clear route can consist entirely of the approach segment. Reserve the brake
     *  pose for the last four blocks so a long approach still has powered strokes. */
    public static BirdFlight.Phase visualPhase(BirdFlight.Phase route,double distanceSquared) {
        return route==BirdFlight.Phase.DESCEND&&distanceSquared>16?BirdFlight.Phase.CRUISE:route;
    }

    public static void send(Entity bird,EntityDataAccessor<Byte> key,BirdFlight flight) {
        var target=flight.target();
        if(flight.phase()!=BirdFlight.Phase.DESCEND||target==null) {
            send(bird.getEntityData(),key,flight);
            return;
        }
        double distance=target.distToCenterSqr(bird.getX(),bird.getY(),bird.getZ());
        byte code=(byte)visualPhase(flight.phase(),distance).ordinal();
        if(bird.getEntityData().get(key)!=code)bird.getEntityData().set(key,code);
    }

    /** Write the flight's phase into the bird's synced data, on the server, when it changes. */
    public static void send(SynchedEntityData data,EntityDataAccessor<Byte> key,BirdFlight flight) {
        if(data.get(key)!=flight.code()) data.set(key,flight.code());
    }

    /** R433. WHETHER THE BIRD IS IN THE AIR, answered on either side: from its flight on the server, where the flight
     *  runs, and from the phase the server sent everywhere else. A bird's gravity, its travel and its wingbeat all ask
     *  this, and a client that answered "grounded" from a flight it never runs pulled every bird down between packets. */
    public static boolean aloft(Entity bird,SynchedEntityData data,EntityDataAccessor<Byte> key,BirdFlight flight) {
        return bird.level().isClientSide()?BirdFlight.phase(data.get(key))!=BirdFlight.Phase.GROUNDED:flight.flying();
    }

    /** Once a tick, on the client.
     *  @param airborne whether the bird is flying by its own synced state
     *  @param grounded whether it is standing on something or sitting on water this tick
     *  @param phase the synced flight phase */
    public void tick(boolean airborne,boolean grounded,BirdFlight.Phase phase) {
        launchO=launch;climbO=climb;landO=land;groundO=ground;
        if(airborne&&!wasAirborne&&(wasGrounded||grounded)) launch=.001F;
        else if(launch>0&&launch<1) launch=Math.min(1,launch+1/LAUNCH_TICKS);
        if(!airborne) launch=0;
        if(!airborne&&wasAirborne) touchdown=land;
        climb=approach(climb,airborne&&phase==BirdFlight.Phase.CLIMB?1:0,.10F);
        land=approach(land,airborne&&phase==BirdFlight.Phase.DESCEND?1:0,.085F);
        ground=approach(ground,airborne?0:1,GROUND_RATE);
        wasAirborne=airborne;wasGrounded=grounded;
    }
    public float launch(float partial) {return launch<=0?0:Mth.lerp(partial,launchO,launch);}
    public float climb(float partial) {return Mth.lerp(partial,climbO,climb);}
    public float land(float partial) {return Mth.lerp(partial,landO,land);}
    public float ground(float partial) {return Mth.lerp(partial,groundO,ground);}

    private static float approach(float value,float target,float rate) {
        return Math.clamp(value+Math.clamp(target-value,-rate,rate),Math.min(value,target),Math.max(value,target));
    }
}
