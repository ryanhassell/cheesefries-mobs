package org.realisticworldgen.fabric.mob;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.realisticworldgen.fabric.RealisticWorldgen;

import java.util.HashMap;
import java.util.Map;

/** BIG FAUNA BF-B6 (1.7). HOW MANY TREES AN ELEPHANT HAS EVER PUSHED OVER IN EACH CHUNK: "one per herd per day and two per chunk ever".
 *  {@code SiteLedger}'s counts keep only the current day, so the "ever" half is kept here, level {@link SavedData}, one small number per
 *  chunk that has had a tree pushed (a savanna is not forested, so the book stays short; at most {@link #MAX_CHUNKS} chunks). */
public final class TreePushes extends SavedData {
    /** Trees pushed over in one chunk, ever. */
    public static final int PER_CHUNK_EVER=2;
    public static final int MAX_CHUNKS=4096;

    public static final Codec<TreePushes> CODEC=Codec.unboundedMap(Codec.STRING,Codec.INT)
            .xmap(m->{
                var out=new TreePushes();
                for(var e:m.entrySet()) {
                    try {out.counts.put(Long.parseLong(e.getKey()),e.getValue());} catch(NumberFormatException ignored) {}
                }
                return out;
            },t->{
                var out=new HashMap<String,Integer>();
                for(var e:t.counts.entrySet()) out.put(Long.toString(e.getKey()),e.getValue());
                return out;
            });
    public static final SavedDataType<TreePushes> TYPE=new SavedDataType<>(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"tree_pushes"),TreePushes::new,CODEC,DataFixTypes.LEVEL);

    private final Map<Long,Integer> counts=new HashMap<>();

    public TreePushes() {}
    public static TreePushes of(ServerLevel level) {return level.getDataStorage().computeIfAbsent(TYPE);}

    /** The pure rule: another tree may be pushed in a chunk that has had {@code already}. */
    public static boolean allowed(int already) {return already<PER_CHUNK_EVER;}

    public int pushed(long chunk) {return counts.getOrDefault(chunk,0);}
    /** Whether a tree may still be pushed in this chunk. */
    public boolean mayPush(long chunk) {return allowed(pushed(chunk))&&(counts.containsKey(chunk)||counts.size()<MAX_CHUNKS);}
    /** Counts a pushed tree. */
    public void count(long chunk) {
        counts.merge(chunk,1,Integer::sum);
        setDirty();
    }
}
