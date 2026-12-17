package org.realisticworldgen.fabric.mob;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.realisticworldgen.fabric.RealisticWorldgen;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** BIG FAUNA BF-G1 (2.8). THE BOOK OF WHAT AN ANIMAL CHANGED. Level {@link SavedData}, in two parts:
 *  <ul>
 *  <li><b>Timed reverts.</b> A block an animal changed where vanilla does not put it back (a dug seep, a worn
 *      trail) is entered with the state it made ({@code expected}), the state it was ({@code original}) and when to restore
 *      it. When the time comes the block is put back only if it still is the state the animal made; a block the player has
 *      since changed is left alone and forgotten. At most {@link #MAX_REVERTS} are held; a full book refuses a new one. A
 *      block already booked keeps its FIRST original, so a trail walked over twice still reverts to grass.</li>
 *  <li><b>Daily counts.</b> How many changes of each kind were made in each chunk on each game day, which
 *      {@link NaturalSite} reads for its per-chunk and per-day caps. Only the current day's counts are kept.</li>
 *  </ul>
 *  A day is {@link #DAY_TICKS} ticks of the level's game time (not the sky). The rules are pure on the book
 *  ({@link #schedule}, {@link #count}, {@link #used}, {@link #resolve}) and on a {@link Level} ({@link #tickDue}); {@link #register}
 *  runs {@code tickDue} on every server level every {@link #EVERY} ticks. Generic: no animal is named, so every
 *  program books into the same ledger. */
public final class SiteLedger extends SavedData {
    public static final int MAX_REVERTS=256,MAX_COUNTS=1024;
    public static final long DAY_TICKS=24_000L;
    /** Ticks between two passes over the due reverts. */
    public static final int EVERY=200;
    /** Reverts made in one pass at most. */
    public static final int PER_PASS=16;
    /** A revert whose chunk stays unloaded this long past its time is dropped (the block is out of sight and mind). */
    public static final long OVERDUE_DROP=30*DAY_TICKS;

    /** One booked revert. */
    public record Revert(long pos,BlockState expected,BlockState original,long due,String kind) {
        public BlockPos at() {return BlockPos.of(pos);}
    }
    /** One day's count of a kind of change in one chunk. */
    public record Count(String kind,long chunk,long day,int used) {}

    /** What became of a due revert. */
    public enum Outcome {
        /** The block still was what the animal made: restored. */
        REVERTED,
        /** The block is something else now: left alone, forgotten. */
        CHANGED
    }

    private static final Codec<Revert> REVERT_CODEC=RecordCodecBuilder.create(i->i.group(
            Codec.LONG.fieldOf("pos").forGetter(Revert::pos),
            BlockState.CODEC.fieldOf("expected").forGetter(Revert::expected),
            BlockState.CODEC.fieldOf("original").forGetter(Revert::original),
            Codec.LONG.fieldOf("due").forGetter(Revert::due),
            Codec.STRING.fieldOf("kind").forGetter(Revert::kind)
    ).apply(i,Revert::new));
    private static final Codec<Count> COUNT_CODEC=RecordCodecBuilder.create(i->i.group(
            Codec.STRING.fieldOf("kind").forGetter(Count::kind),
            Codec.LONG.fieldOf("chunk").forGetter(Count::chunk),
            Codec.LONG.fieldOf("day").forGetter(Count::day),
            Codec.INT.fieldOf("used").forGetter(Count::used)
    ).apply(i,Count::new));
    public static final Codec<SiteLedger> CODEC=RecordCodecBuilder.create(i->i.group(
            REVERT_CODEC.listOf(0,MAX_REVERTS).optionalFieldOf("reverts",List.of()).forGetter(SiteLedger::reverts),
            COUNT_CODEC.listOf(0,MAX_COUNTS).optionalFieldOf("counts",List.of()).forGetter(SiteLedger::counts)
    ).apply(i,SiteLedger::restore));
    public static final SavedDataType<SiteLedger> TYPE=new SavedDataType<>(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"site_ledger"),SiteLedger::new,CODEC,DataFixTypes.LEVEL);

    private final ArrayList<Revert> reverts=new ArrayList<>();
    private final ArrayList<Count> counts=new ArrayList<>();

    public SiteLedger() {}
    private static SiteLedger restore(List<Revert> reverts,List<Count> counts) {
        var ledger=new SiteLedger();
        ledger.reverts.addAll(reverts);
        ledger.counts.addAll(counts);
        return ledger;
    }
    public static SiteLedger of(ServerLevel level) {return level.getDataStorage().computeIfAbsent(TYPE);}

    public List<Revert> reverts() {return List.copyOf(reverts);}
    public List<Count> counts() {return List.copyOf(counts);}

    // ---------------------------------------------------------------- the clock

    /** The game day a game time falls in. */
    public static long day(long gameTime) {return Math.floorDiv(gameTime,DAY_TICKS);}

    // ---------------------------------------------------------------- reverts

    /** Books a revert of {@code pos} to {@code original} at game time {@code due}, if the block then is still
     *  {@code expected}. False when the book is full. A block already booked keeps its first original and takes the new
     *  expected state, due time and kind. */
    public boolean schedule(BlockPos pos,BlockState expected,BlockState original,long due,String kind) {
        long key=pos.asLong();
        for(int i=0;i<reverts.size();i++) {
            var old=reverts.get(i);
            if(old.pos()==key) {
                reverts.set(i,new Revert(key,expected,old.original(),due,kind));
                setDirty();
                return true;
            }
        }
        if(reverts.size()>=MAX_REVERTS) return false;
        reverts.add(new Revert(key,expected,original,due,kind));
        setDirty();
        return true;
    }
    /** Whether a revert is booked for this block. */
    public boolean booked(BlockPos pos) {
        long key=pos.asLong();
        for(var r:reverts) if(r.pos()==key) return true;
        return false;
    }
    public int size() {return reverts.size();}

    /** The pure decision for one due revert: restore only a block that still is what the animal made. */
    public static Outcome resolve(Revert revert,BlockState now) {
        return now.equals(revert.expected())?Outcome.REVERTED:Outcome.CHANGED;
    }

    /** Puts back the reverts due at {@code now} in a level (at most {@link #PER_PASS}), skipping a block that changed and
     *  leaving a revert in an unloaded chunk for later (dropped after {@link #OVERDUE_DROP}). Returns how many blocks were
     *  restored. */
    public int tickDue(Level level,long now) {
        int restored=0,handled=0;
        for(Iterator<Revert> it=reverts.iterator();it.hasNext()&&handled<PER_PASS;) {
            var r=it.next();
            if(r.due()>now) continue;
            var pos=r.at();
            if(!level.isLoaded(pos)) {
                if(now-r.due()>OVERDUE_DROP) {it.remove();setDirty();}
                continue;
            }
            handled++;
            if(resolve(r,level.getBlockState(pos))==Outcome.REVERTED) {
                level.setBlock(pos,r.original(),Block.UPDATE_ALL);
                restored++;
            }
            it.remove();
            setDirty();
        }
        return restored;
    }

    // ---------------------------------------------------------------- counts

    /** What a kind has made in a chunk on a day. */
    public int used(String kind,long chunk,long day) {
        for(var c:counts) if(c.day()==day&&c.chunk()==chunk&&c.kind().equals(kind)) return c.used();
        return 0;
    }
    /** What a kind has made anywhere in the level on a day. */
    public int usedOnDay(String kind,long day) {
        int sum=0;
        for(var c:counts) if(c.day()==day&&c.kind().equals(kind)) sum+=c.used();
        return sum;
    }
    /** Counts one change of a kind in a chunk on a day. Counts of earlier days are dropped. False only if the table is full. */
    public boolean count(String kind,long chunk,long day) {
        counts.removeIf(c->c.day()<day);
        for(int i=0;i<counts.size();i++) {
            var c=counts.get(i);
            if(c.day()==day&&c.chunk()==chunk&&c.kind().equals(kind)) {
                counts.set(i,new Count(kind,chunk,day,c.used()+1));
                setDirty();
                return true;
            }
        }
        if(counts.size()>=MAX_COUNTS) return false;
        counts.add(new Count(kind,chunk,day,1));
        setDirty();
        return true;
    }

    // ---------------------------------------------------------------- the game

    private static boolean registered;
    /** Called once from {@code BigFaunaContent.register()}: every {@link #EVERY} ticks each server level restores what is due. */
    public static synchronized void register() {
        if(registered) return;
        registered=true;
        ServerTickEvents.END_LEVEL_TICK.register(level->{
            long now=level.getGameTime();
            if(now%EVERY==0) of(level).tickDue(level,now);
        });
    }
}
