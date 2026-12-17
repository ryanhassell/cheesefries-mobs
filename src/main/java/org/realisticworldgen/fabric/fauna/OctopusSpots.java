package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** SMALL FAUNA 2.23 (SF2-29). The octopus's reservations, so that no two of them go to one block: a den (a block position) is
 *  held by ONE octopus, and a crab being stalked is stalked by ONE octopus. A claim is a (owner, expiry) pair on the level's game
 *  clock and lapses by itself ({@link #DEN_TICKS}, {@link #PREY_TICKS}), so an octopus that was unloaded or killed without
 *  releasing never blocks a den for long; a live one renews its claim on a schedule shorter than the lapse. State is per level
 *  (weakly), never saved, and tiny: at most the stocked octopus count of entries. */
public final class OctopusSpots {
    private OctopusSpots() {}
    /** How long a den claim and a prey claim last unless renewed (ticks). */
    public static final int DEN_TICKS=1200,PREY_TICKS=200;
    private record Claim(UUID owner,long until) {}
    private static final Map<Level,Map<Object,Claim>> CLAIMS=new WeakHashMap<>();

    private static synchronized Map<Object,Claim> of(Level level) {return CLAIMS.computeIfAbsent(level,l->new HashMap<>());}

    /** Whether {@code key} (a packed den position as a {@code Long}, or a prey's {@code UUID}) is free for {@code who} at
     *  {@code now}: unclaimed, lapsed, or already theirs. */
    public static synchronized boolean free(Level level,Object key,UUID who,long now) {
        var c=of(level).get(key);
        return c==null||c.until()<=now||c.owner().equals(who);
    }
    /** Claims {@code key} for {@code who} for {@code ticks}; false (and nothing changed) when someone else holds it. */
    public static synchronized boolean claim(Level level,Object key,UUID who,long now,int ticks) {
        if(!free(level,key,who,now)) return false;
        of(level).put(key,new Claim(who,now+ticks));
        return true;
    }
    /** Lets go of {@code key} if {@code who} holds it. */
    public static synchronized void release(Level level,Object key,UUID who) {
        if(key==null) return;
        var map=of(level);
        var c=map.get(key);
        if(c!=null&&c.owner().equals(who)) map.remove(key);
    }
    /** Who holds {@code key} at {@code now}, or null. */
    public static synchronized UUID holder(Level level,Object key,long now) {
        var c=of(level).get(key);
        return c==null||c.until()<=now?null:c.owner();
    }
}
