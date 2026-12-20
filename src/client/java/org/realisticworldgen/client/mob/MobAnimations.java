package org.realisticworldgen.client.mob;

import net.minecraft.util.Mth;

import java.util.UUID;

/** R366. The curves every animal in this mod is animated with.
 *
 *  Three things R334 asks for are arithmetic, not art, and were being retyped per animal: motion that eases instead of
 *  running at a constant rate, a following part that trails the part that leads it BY A BEAT rather than moving with it,
 *  and a phase of its own for each individual so a group never moves as one body. All three live here.
 *
 *  {@link #lag} is the one worth reading twice. A tail that copies its body's curve exactly reads as welded to it; a
 *  tail that reads the SAME curve a fifth of a second earlier reads as carried by it. The whole difference is one
 *  subtraction, which is why it is the thing most likely to be left out.
 *
 *  {@link #stance} and {@link #lift} are the pair that plants a foot. A limb driven by a sine skates, because a sine
 *  spends its whole cycle changing speed while the body it carries moves at a constant one. A limb driven by a straight
 *  line through the part of the cycle its foot is down, and a quick arc back through the part it is up, does not. */
public final class MobAnimations {
    private MobAnimations() {}

    // ---------------------------------------------------------------- easing

    /** Smooth at both ends, 0 to 1. */
    public static float ease(float t) {float p=Math.clamp(t,0,1);return p*p*(3-2*p);}
    /** Slow to start. */
    public static float easeIn(float t) {float p=Math.clamp(t,0,1);return p*p;}
    /** Slow to stop -- what most animal motion does, because most of it is braking. */
    public static float easeOut(float t) {float p=Math.clamp(t,0,1);return 1-(1-p)*(1-p);}
    /** Out fast and back slowly, 0 to 1 to 0 over one cycle: a stroke and its recovery. */
    public static float stroke(float phase,float out) {
        float p=phase-Mth.floor(phase);
        return p<out?Mth.sin(p/out*Mth.HALF_PI):Mth.cos((p-out)/(1-out)*Mth.HALF_PI);
    }
    /** A triangle, 0 to 1 to 0 over one cycle. */
    public static float saw(float phase) {
        float p=phase-Mth.floor(phase);
        return p<.5F?p*2:2-p*2;
    }
    /** Something small and fast on top of something else: a tremble, a shiver, a held threat. */
    public static float tremble(float ticks,float rate) {
        return Mth.sin(ticks*rate)*.6F+Mth.sin(ticks*rate*1.71F+1.3F)*.4F;
    }
    /** A slow rise and fall for an animal at rest: breathing, a gill, a flank. */
    public static float breathe(float ticks,float rate,float phase) {return Mth.sin(ticks*rate+phase);}
    /** A wave running along a set of parts rather than all of them moving together. */
    public static float wave(float ticks,float rate,float phase,int index,int count,float spread) {
        return Mth.sin(ticks*rate+phase+index*spread/Math.max(1,count));
    }
    /** A value eased toward a target at a bounded rate: what turns a flag that snaps into a motion that swells. */
    public static float approach(float value,float target,float rate) {
        return Math.clamp(value+Math.clamp(target-value,-rate,rate),Math.min(value,target),Math.max(value,target));
    }

    // ---------------------------------------------------------------- lag

    /** The time a FOLLOWING part should read, given the time the part it follows is reading and how far behind it
     *  trails, in ticks. Feed the result to the same curve the leader used:
     *  <pre>
     *  float body=breathe(t,.09F,own);
     *  float tail=breathe(lag(t,2.5F),.09F,own);   // the same wave, two and a half ticks late
     *  </pre>
     *  A beat of two to five ticks reads as carried; over about ten it reads as a separate animal. */
    public static float lag(float ticks,float beats) {return ticks-beats;}
    /** The same for a cycle counted in turns rather than in ticks: a phase behind a phase. */
    public static float lagPhase(float phase,float turns) {return phase-turns;}

    // ---------------------------------------------------------------- gait

    /** THESE THREE ARE SUPERSEDED BY {@link Gait} AND SHOULD NOT BE USED FOR A LEG.
     *
     *  They are the right shape and they are not enough, which took a user watching a reindeer to find out. A stance
     *  that turns a limb at a constant rate does not plant a foot: the foot then travels on an ARC, so it digs into the
     *  ground at mid-stance, lifts off it at both ends, and its backward speed is the cosine of the swing rather than
     *  the animal's own. Worse, nothing here says how far the animal TRAVELS while the cycle runs, so every model that
     *  used them picked its own {@code STRIDE} constant out of the air and every one of them was out by a factor of
     *  about four. {@link Gait} declares a gait as the ground it covers, says where the foot must be, and bends the
     *  leg to put it there. What is left here is for anything that is NOT a leg -- a fin's beat, a wing's duty cycle,
     *  a tentacle's wave -- where a share of a cycle is all that is wanted. */
    public static final float DUTY=.62F;

    /** Where a leg is in its step: 0 at the start of the stance, 1 at the end of it, straight through the stance and
     *  quickly back through the swing. Straight is the point: the body moves at a constant rate, so a foot that is not
     *  to slide must turn at a constant rate while it is down. */
    public static float stance(float phase,float duty) {
        float p=phase-Mth.floor(phase);
        return p<duty?p/duty:1-(p-duty)/(1-duty);
    }
    public static float stance(float phase) {return stance(phase,DUTY);}
    /** How far the foot is off the ground: nothing through the stance, an arc through the swing. */
    public static float lift(float phase,float duty) {
        float p=phase-Mth.floor(phase);
        return p<duty?0:Mth.sin((p-duty)/(1-duty)*Mth.PI);
    }
    public static float lift(float phase) {return lift(phase,DUTY);}

    // ---------------------------------------------------------------- the individual

    /** A number of this animal's own, 0 to 1, from its UUID: the thing that stops a group of them moving as one body.
     *  Taken from the high bits of the most significant half, which vanilla's own per-entity variation reads, and which
     *  is stable for the life of the entity and the same on both sides. */
    public static float individual(UUID id) {return (id.getMostSignificantBits()>>>40)/(float)(1<<24);}
    /** The same number as a phase in radians, which is what most callers actually want. */
    public static float individualPhase(UUID id) {return individual(id)*Mth.TWO_PI;}
    /** A period of this animal's own, in ticks, between the two given: a pulse, a blink, a call. Read from a different
     *  part of the UUID than {@link #individual}, so an animal's rate and its phase are not the same number twice. */
    public static int period(UUID id,int shortest,int longest,int track) {
        long bits=id.getLeastSignificantBits()>>>(track*7&31);
        return shortest+(int)Math.floorMod(bits,Math.max(1,longest-shortest+1));
    }
}
