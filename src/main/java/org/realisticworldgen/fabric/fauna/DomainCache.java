package org.realisticworldgen.fabric.fauna;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** SMALL FAUNA 2.0.1. A bounded, evicting memo of a species' column rule at a column, so the stock's round-robin probes of the
 *  same few columns round a standing player cost one model read each and not one per look.
 *
 *  Keyed by (planet, packed column); a value holds up to 64 species slots as two bit sets (known, holds). Least recently
 *  used entries go first once there are {@link #MAX}; the stock clears it when the server stops, so no planet is kept. */
public final class DomainCache {
    /** The most columns kept (about a quarter of a megabyte). */
    public static final int MAX=4096;
    private record Key(Object planet,long column) {}
    private static final class Entry {long known,value;}

    private final Map<Key,Entry> entries=new LinkedHashMap<>(256,.75F,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key,DomainCache.Entry> eldest) {return size()>MAX;}
    };

    /** Whether species {@code slot} (0 to 63) holds at the column: remembered, else {@code compute}d once and remembered. */
    public synchronized boolean holds(Object planet,int x,int z,int slot,BooleanSupplier compute) {
        if(slot<0||slot>63) throw new IllegalArgumentException("slot "+slot);
        var entry=entries.computeIfAbsent(new Key(planet,((long)x<<32)^(z&0xffffffffL)),k->new Entry());
        long bit=1L<<slot;
        if((entry.known&bit)!=0) return (entry.value&bit)!=0;
        boolean value=compute.getAsBoolean();
        entry.known|=bit;
        if(value) entry.value|=bit;
        return value;
    }
    public synchronized int size() {return entries.size();}
    public synchronized void clear() {entries.clear();}

    /** SMALL FAUNA 2.0.1. One player's memo of WHICH species' column rules hold round them, so 47 domain rules cost one set read a
     *  look and not a rule evaluation a look. The answer for a species is computed the first time a look asks it (from the five sample
     *  columns, the player's and four at +-{@link #OFFSET}: the caller's {@code compute}) and kept until the player enters another
     *  {@link #CELL}-block cell or {@link #EVERY} ticks pass; then {@link #begin} forgets all of it. A small landform 20 blocks off
     *  (a hot spring) is therefore found, not missed because the player's own column is something else.
     *
     *  Server thread only; a long per player (64 species slots) plus the cell. A table with more than 64 rows uses {@link #holds}
     *  with a slot of 64 or more, which is computed each time (never wrongly remembered). */
    public static final class Near {
        /** The cell side, the refresh period in ticks, and how far the four extra sample columns lie from the player. */
        public static final int CELL=16,EVERY=1200,OFFSET=24;
        private int cellX,cellZ;
        private long at=Long.MIN_VALUE,known,value;
        private int refreshes;

        /** Whether the memo is out of date at this place and tick. */
        public boolean stale(int blockX,int blockZ,long tick) {
            return at==Long.MIN_VALUE||Math.floorDiv(blockX,CELL)!=cellX||Math.floorDiv(blockZ,CELL)!=cellZ||tick-at>=EVERY;
        }
        /** Starts a look: forgets everything if the memo is stale (a new cell or 1200 ticks). Returns whether it did. */
        public boolean begin(int blockX,int blockZ,long tick) {
            if(!stale(blockX,blockZ,tick)) return false;
            cellX=Math.floorDiv(blockX,CELL);cellZ=Math.floorDiv(blockZ,CELL);at=tick;known=0;value=0;refreshes++;
            return true;
        }
        /** Whether the species at {@code slot} has its domain round the player: remembered, else {@code compute}d once. */
        public boolean holds(int slot,BooleanSupplier compute) {
            if(slot<0) throw new IllegalArgumentException("slot "+slot);
            if(slot>63) return compute.getAsBoolean();
            long bit=1L<<slot;
            if((known&bit)!=0) return (value&bit)!=0;
            boolean holds=compute.getAsBoolean();
            known|=bit;
            if(holds) value|=bit;
            return holds;
        }
        /** How many times the memo was forgotten (the first look counts). */
        public int refreshes() {return refreshes;}
    }
}
