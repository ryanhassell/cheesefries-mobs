package org.realisticworldgen.fabric.fauna;

import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** SMALL FAUNA 2.0.1. A bounded, evicting memo of a species' column rule at a column, so the stock's round-robin probes of the
 *  same few columns round a standing player cost one model read each and not one per look.
 *
 *  Keyed by (planet, packed column); a value holds species slots as two growable bit sets (known, holds). Least recently
 *  used entries go first once there are {@link #MAX}; the stock clears it when the server stops, so no planet is kept. */
public final class DomainCache {
    /** The most columns kept. */
    public static final int MAX=4096;
    private record Key(Object planet,long column) {
        // Long.hashCode on the packed position gives x ^ z. Mix first so nearby
        // chunks don't all compete for a handful of buckets during spawn checks.
        @Override public int hashCode() {
            return 31*java.util.Objects.hashCode(planet)+Long.hashCode(column*0x9e3779b97f4a7c15L);
        }
    }
    private static final class Entry {
        private final BitSet known=new BitSet(),value=new BitSet();
        boolean holds(int slot,BooleanSupplier compute) {
            if(!known.get(slot)) {
                value.set(slot,compute.getAsBoolean());
                known.set(slot);
            }
            return value.get(slot);
        }
        void reset() {known.clear();value.clear();}
    }

    private final Map<Key,Entry> entries=new LinkedHashMap<>(256,.75F,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key,DomainCache.Entry> eldest) {return size()>MAX;}
    };
    // Vanilla tests many species at one position. Until the next column access
    // this is already the most recently used entry in the access-ordered map.
    private Key last;
    private Entry recent;

    /** Whether species {@code slot} holds at the column: remembered, else {@code compute}d once and remembered. */
    public synchronized boolean holds(Object planet,int x,int z,int slot,BooleanSupplier compute) {
        if(slot<0) throw new IllegalArgumentException("slot "+slot);
        long column=((long)x<<32)^(z&0xffffffffL);
        if(last==null||last.planet!=planet||last.column!=column) {
            var key=new Key(planet,column);
            recent=entries.computeIfAbsent(key,k->new Entry());
            last=key;
        }
        return recent.holds(slot,compute);
    }
    public synchronized int size() {return entries.size();}
    public synchronized void clear() {entries.clear();last=null;recent=null;}

    /** SMALL FAUNA 2.0.1. One player's memo of WHICH species' column rules hold round them, so 47 domain rules cost one set read a
     *  look and not a rule evaluation a look. The answer for a species is computed the first time a look asks it (from the five sample
     *  columns, the player's and four at +-{@link #OFFSET}: the caller's {@code compute}) and kept until the player enters another
     *  {@link #CELL}-block cell or {@link #EVERY} ticks pass; then {@link #begin} forgets all of it. A small landform 20 blocks off
     *  (a hot spring) is therefore found, not missed because the player's own column is something else.
     *
     *  Server thread only. The player and column caches support the same number of species. */
    public static final class Near {
        /** The cell side, the refresh period in ticks, and how far the four extra sample columns lie from the player. */
        public static final int CELL=16,EVERY=1200,OFFSET=24;
        private int cellX,cellZ;
        private long at=Long.MIN_VALUE;
        private final Entry entry=new Entry();
        private int refreshes;

        /** Whether the memo is out of date at this place and tick. */
        public boolean stale(int blockX,int blockZ,long tick) {
            return at==Long.MIN_VALUE||Math.floorDiv(blockX,CELL)!=cellX||Math.floorDiv(blockZ,CELL)!=cellZ||tick-at>=EVERY;
        }
        /** Starts a look: forgets everything if the memo is stale (a new cell or 1200 ticks). Returns whether it did. */
        public boolean begin(int blockX,int blockZ,long tick) {
            if(!stale(blockX,blockZ,tick)) return false;
            cellX=Math.floorDiv(blockX,CELL);cellZ=Math.floorDiv(blockZ,CELL);at=tick;entry.reset();refreshes++;
            return true;
        }
        /** Whether the species at {@code slot} has its domain round the player: remembered, else {@code compute}d once. */
        public boolean holds(int slot,BooleanSupplier compute) {
            if(slot<0) throw new IllegalArgumentException("slot "+slot);
            return entry.holds(slot,compute);
        }
        /** A cached refusal can be skipped without spending another habitat check. */
        boolean excluded(int slot) {
            return entry.known.get(slot)&&!entry.value.get(slot);
        }
        /** How many times the memo was forgotten (the first look counts). */
        public int refreshes() {return refreshes;}
    }
}
