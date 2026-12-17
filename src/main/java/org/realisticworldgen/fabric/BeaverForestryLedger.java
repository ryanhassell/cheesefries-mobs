package org.realisticworldgen.fabric;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** RIVER-LIFE 3.11, THE FORESTRY LEDGER. Which trees each beaver colony has felled, how many today and how many ever.
 *
 *  Keyed by colony: the dam keystone's {@code BlockPos.asLong}, or {@link BeaverForestry#wanderKey} for a beaver that
 *  has no dam yet. Per colony a FIFO of at most {@link #MAX_FELLINGS} {@link Felling}s (the newest are kept: the stump,
 *  the way it was laid, how long, the species, when, and which logs of it are already stripped), the count felled in
 *  the in-game day it was last rolled to, and the lifetime count. Everything is bounded: the codec refuses more than
 *  {@link #MAX_FELLINGS} fellings a colony and the ledger forgets its oldest colony past {@link #MAX_COLONIES}.
 *
 *  The caps live here and are pure on the numbers: {@link #cap} says whether a colony may fell another tree at a given
 *  game time, {@link #record} counts it. Nothing here touches a level, so the tests drive it directly. */
public final class BeaverForestryLedger extends SavedData {
    public static final int MAX_FELLINGS=24,MAX_COLONIES=8192;
    /** Trees one colony may fell per in-game day, and in its whole life (then it abandons, as WOOD_GONE does). */
    public static final int DAILY_CAP=2,LIFETIME_CAP=60;
    public static final long DAY_TICKS=24_000L;

    /** One felled tree. {@code strippedMask} bit i is set once the i-th lying log from the stump has been stripped
     *  (RL-21 fills it; 24 bits are more than the 14 logs of the tallest lying trunk). */
    public record Felling(long stump,Direction way,int length,Identifier species,long felledAt,int strippedMask) {
        public Felling withStripped(int bit) {return new Felling(stump,way,length,species,felledAt,strippedMask|1<<bit);}
    }

    /** A colony's book. */
    public static final class Colony {
        private final ArrayList<Felling> fellings=new ArrayList<>();
        private long dayIndex;
        private int felledToday,lifetime;
        public List<Felling> fellings() {return List.copyOf(fellings);}
        public long dayIndex() {return dayIndex;}
        public int felledToday() {return felledToday;}
        public int lifetime() {return lifetime;}
        private void roll(long day) {if(day!=dayIndex) {dayIndex=day;felledToday=0;}}
    }

    private record RawColony(long key,long dayIndex,int felledToday,int lifetime,List<Felling> fellings) {}
    private static final Codec<Felling> FELLING_CODEC=RecordCodecBuilder.create(i->i.group(
            Codec.LONG.fieldOf("stump").forGetter(Felling::stump),
            Direction.CODEC.fieldOf("way").forGetter(Felling::way),
            Codec.INT.fieldOf("length").forGetter(Felling::length),
            Identifier.CODEC.fieldOf("species").forGetter(Felling::species),
            Codec.LONG.fieldOf("felled_at").forGetter(Felling::felledAt),
            Codec.INT.fieldOf("stripped_mask").forGetter(Felling::strippedMask)
    ).apply(i,Felling::new));
    private static final Codec<RawColony> COLONY_CODEC=RecordCodecBuilder.create(i->i.group(
            Codec.LONG.fieldOf("key").forGetter(RawColony::key),
            Codec.LONG.fieldOf("day_index").forGetter(RawColony::dayIndex),
            Codec.INT.fieldOf("felled_today").forGetter(RawColony::felledToday),
            Codec.INT.fieldOf("lifetime").forGetter(RawColony::lifetime),
            FELLING_CODEC.listOf(0,MAX_FELLINGS).fieldOf("fellings").forGetter(RawColony::fellings)
    ).apply(i,RawColony::new));
    private static final Codec<List<RawColony>> RAW_CODEC=COLONY_CODEC.listOf(0,MAX_COLONIES);
    public static final Codec<BeaverForestryLedger> CODEC=RAW_CODEC.flatXmap(BeaverForestryLedger::decode,
            ledger->DataResult.success(ledger.raw()));
    public static final SavedDataType<BeaverForestryLedger> TYPE=new SavedDataType<>(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"beaver_forestry"),
            BeaverForestryLedger::new,CODEC,DataFixTypes.LEVEL);

    private final LinkedHashMap<Long,Colony> colonies=new LinkedHashMap<>();

    public int colonyCount() {return colonies.size();}
    /** The colony's book, or null if it has never felled anything. Read-only use. */
    public Colony find(long key) {return colonies.get(key);}
    public List<Felling> fellings(long key) {var colony=colonies.get(key);return colony==null?List.of():colony.fellings();}
    public int lifetime(long key) {var colony=colonies.get(key);return colony==null?0:colony.lifetime;}
    public boolean exhausted(long key) {return lifetime(key)>=LIFETIME_CAP;}
    public static long dayIndex(long gameTime) {return Math.floorDiv(gameTime,DAY_TICKS);}

    /** Whether the colony may fell one more tree at this game time: NONE, DAILY_CAP or LIFETIME_CAP. */
    public BeaverForestry.Refusal cap(long key,long gameTime) {
        var colony=colonies.get(key);
        if(colony==null) return BeaverForestry.Refusal.NONE;
        if(colony.lifetime>=LIFETIME_CAP) return BeaverForestry.Refusal.LIFETIME_CAP;
        if(colony.dayIndex==dayIndex(gameTime)&&colony.felledToday>=DAILY_CAP) return BeaverForestry.Refusal.DAILY_CAP;
        return BeaverForestry.Refusal.NONE;
    }

    /** Counts one felled tree: rolls the day, bumps both counters and appends to the FIFO, dropping the oldest past
     *  {@link #MAX_FELLINGS}. */
    public void record(long key,long gameTime,Felling felling) {
        var colony=colonies.get(key);
        if(colony==null) {
            if(colonies.size()>=MAX_COLONIES) {
                Iterator<Long> eldest=colonies.keySet().iterator();
                eldest.next();
                eldest.remove();
            }
            colony=new Colony();
            colonies.put(key,colony);
        }
        colony.roll(dayIndex(gameTime));
        colony.felledToday++;
        colony.lifetime=Math.min(colony.lifetime+1,Integer.MAX_VALUE-1);
        colony.fellings.add(felling);
        while(colony.fellings.size()>MAX_FELLINGS) colony.fellings.remove(0);
        setDirty();
    }

    /** Marks one log of a felled tree as stripped. Returns false if the tree is no longer listed. */
    public boolean markStripped(long key,long stump,int bit) {
        var colony=colonies.get(key);
        if(colony==null||bit<0||bit>=24) return false;
        for(int i=0;i<colony.fellings.size();i++) {
            var felling=colony.fellings.get(i);
            if(felling.stump()!=stump) continue;
            colony.fellings.set(i,felling.withStripped(bit));
            setDirty();
            return true;
        }
        return false;
    }

    /** Removes the felling of this stump (regrown, or the stump is gone). */
    public boolean forget(long key,long stump) {
        var colony=colonies.get(key);
        if(colony==null) return false;
        boolean removed=colony.fellings.removeIf(felling->felling.stump()==stump);
        if(removed) setDirty();
        return removed;
    }

    private static DataResult<BeaverForestryLedger> decode(List<RawColony> raw) {
        var ledger=new BeaverForestryLedger();
        for(var entry:raw) {
            if(entry.felledToday()<0||entry.lifetime()<0) return DataResult.error(()->"negative beaver forestry counter");
            var colony=new Colony();
            colony.dayIndex=entry.dayIndex();
            colony.felledToday=entry.felledToday();
            colony.lifetime=entry.lifetime();
            colony.fellings.addAll(entry.fellings());
            if(ledger.colonies.put(entry.key(),colony)!=null) return DataResult.error(()->"duplicate beaver colony key");
        }
        return DataResult.success(ledger);
    }
    private List<RawColony> raw() {
        var out=new ArrayList<RawColony>(colonies.size());
        for(Map.Entry<Long,Colony> entry:colonies.entrySet()) {
            var colony=entry.getValue();
            out.add(new RawColony(entry.getKey(),colony.dayIndex,colony.felledToday,colony.lifetime,List.copyOf(colony.fellings)));
        }
        return out;
    }
}
