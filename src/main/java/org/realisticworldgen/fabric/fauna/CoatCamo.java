package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.planet.season.SeasonCoat.Coat;

/** MF-G0k (more fauna, G0.md 1.4). CAMOUFLAGE BY COAT: HOW FAR AWAY A HUNTER SEES AN ANIMAL THAT CHANGES COLOUR WITH THE YEAR.
 *
 *  <p>A snowshoe hare in its white coat on snow, or in its brown coat on bare ground, that keeps still is hard to see; the
 *  same hare moving is seen from as far as any, and a white hare on bare ground (or a brown one on snow) is seen from far off
 *  however still it keeps. The hare's own hunters (the fox's {@code HareHuntGoal}, MF-B6, and the lynx, MF-B5) filter their
 *  prey with {@link #spotRange}: a hare beyond it is not targeted.
 *
 *  <p>Pure: no Minecraft types. The caller reads {@code onSnow} (the ptarmigan's {@code snowAt} plus the mod's powder-snow
 *  layers) and {@code moving} (a speed above a walk's floor). The {@link Coat} is the seasonal coat the ptarmigan and the
 *  hare share ({@code SeasonCoat.Coat}). */
public final class CoatCamo {
    private CoatCamo() {}

    /** An animal whose seasonal coat a hunter can read (the snowshoe hare, MF-B6), so a hunter built without knowing its class
     *  (the lynx, MF-B5) can filter it: {@code if(target instanceof CoatCamo.Wearer w&&dist>spotRange(w.coat(),onSnow,moving))}. */
    public interface Wearer { Coat coat(); }

    /** Blocks. Moving, or still and mismatched: the hunter's full sight. */
    public static final double MOVING=16,MISMATCHED=16,
    /** Still, and the coat matches the ground (WINTER on snow, SUMMER on bare ground). */
            MATCHED=4,
    /** Still, in the middle of the moult: the coat is half and half, so it matches neither well. */
            MOULTING=8;

    /** Whether {@code coat} matches the ground: white on snow, brown on bare ground. MOULT matches neither fully. */
    public static boolean matched(Coat coat,boolean onSnow) {
        return coat==Coat.WINTER?onSnow:coat==Coat.SUMMER&&!onSnow;
    }

    /** How far away a hunter can pick this animal out: {@link #MOVING} when it moves; still, {@link #MATCHED} when the coat
     *  suits the ground, {@link #MOULTING} in the moult (on either ground), {@link #MISMATCHED} otherwise. */
    public static double spotRange(Coat coat,boolean onSnow,boolean moving) {
        if(moving) return MOVING;
        if(coat==Coat.MOULT) return MOULTING;
        return matched(coat,onSnow)?MATCHED:MISMATCHED;
    }
}
