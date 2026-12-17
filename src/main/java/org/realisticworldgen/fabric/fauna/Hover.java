package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** SF2-7. HOVER: a bird that holds a point in the air (hummingbird at a flower head, kingfisher over water, owl over prey)
 *  by small velocity corrections, not by a flight plan. Pure maths, so it is tested without a world.
 *
 *  One tick is a damped spring: the new velocity is the old one times {@code 1 - DAMP} plus the error to the point times
 *  {@link #GAIN}, capped at {@link #MAX_SPEED}. The poles of that map are complex with modulus .81 (stable, a little
 *  overshoot), so a gust or a push is walked back to the point in about twenty ticks and a steady wind of .008 a tick is
 *  held to about .13 of a block. A slow vertical {@link #bobbed} offset is added to the point itself so the bird is never a
 *  rigid dot; it stays inside {@link #BOB}. */
public final class Hover {
    private Hover() {}

    public static final double GAIN=.06,DAMP=.35,MAX_SPEED=.09,BOB=.04;
    /** Ticks for the model's {@code hover} value to rise 0 to 1 (and fall back). */
    public static final int EASE_TICKS=8;

    /** The velocity for the next tick. {@code gain} is {@link #GAIN} in play; tests pass 0 to show what drift costs. */
    public static Vec3 steer(Vec3 position,Vec3 velocity,Vec3 point,double gain) {return steer(position,velocity,point,gain,MAX_SPEED);}
    /** The same with its own speed cap: a bird that DARTS to a point (the hummingbird between flowers) flies faster than it holds. */
    public static Vec3 steer(Vec3 position,Vec3 velocity,Vec3 point,double gain,double maxSpeed) {
        Vec3 v=velocity.scale(1-DAMP).add(point.subtract(position).scale(gain));
        double len=v.length();
        return len>maxSpeed?v.scale(maxSpeed/len):v;
    }
    public static Vec3 steer(Vec3 position,Vec3 velocity,Vec3 point) {return steer(position,velocity,point,GAIN);}

    /** The point with its slow bob: {@code phase} is a per-bird offset so two hovering birds do not rise together. */
    public static Vec3 bobbed(Vec3 point,long tick,double phase) {
        return point.add(0,Math.sin(tick*.21+phase)*BOB,0);
    }

    /** The model's {@code hover} value (0..1), eased one tick towards {@code hovering}. */
    public static float ease(float level,boolean hovering) {
        float step=1F/EASE_TICKS;
        return Mth.clamp(level+(hovering?step:-step),0,1);
    }
}
