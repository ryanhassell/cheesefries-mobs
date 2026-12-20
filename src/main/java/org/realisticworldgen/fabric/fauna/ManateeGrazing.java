package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.SiteLedger;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.List;
import java.util.UUID;

/** MORE FAUNA MF-B20 (manatee.md 5, "The Forager"). THE MANATEE'S CROP, as data: what a floor offers, the blocks one bite writes, the
 *  trail it follows, the caps, and the regrowth entries it books. The animal ({@link Manatee}) owns the dive; this owns the rules, so
 *  they are tested on a plain in-memory level with no entity.
 *
 *  <ul>
 *  <li>{@link #kind}: a floor with a TALL seagrass over it (its lower half, its upper half above) offers a {@link Kind#CROP}; a short
 *      SEAGRASS offers a {@link Kind#NIBBLE}; anything else (kelp, coral, bare sand) offers nothing.</li>
 *  <li>A CROP writes, in this order, the upper half to a water SOURCE and the lower half to SEAGRASS ({@link #cropPlan}): never a lone
 *      upper half, and never a bare floor, so {@code MobSpawns.inSeagrass} stays true and the seahorse keeps its meadow. It goes
 *      through {@link NaturalSite} (mobGriefing, a natural cube within 3, the per-chunk and per-day caps) and is booked in the
 *      level's {@link SiteLedger} to grow back after {@link #REGROW_DAYS} game days, if the cell is still what the animal made.</li>
 *  <li>A NIBBLE writes nothing. Both count one bite; {@link #BITES_FED} bites make it fed for {@link #FED_TICKS}.</li>
 *  <li>{@link #TRAIL}: a floor within 4 blocks of the last crop is taken first, so a lane forms; after {@link #EMPTY_SEARCHES} empty
 *      searches any floor in reach will do.</li>
 *  <li>A floor is claimed ({@link LooseSpots#BED}, capacity 1) so two manatees never work one tuft.</li>
 *  </ul> */
public final class ManateeGrazing {
    private ManateeGrazing() {}

    public enum Kind {CROP,NIBBLE}

    /** The lane: how far from the last crop (blocks) the next floor is looked for first, and how many empty searches it takes to
     *  give that up. */
    public static final int TRAIL=4,EMPTY_SEARCHES=2;
    /** Game days a cropped tuft takes to grow back (vanilla never regrows tall seagrass on its own). */
    public static final int REGROW_DAYS=3;
    /** The most crops one manatee makes in a game day. */
    public static final int DAILY_CROPS=24;
    /** Bites that make it fed, and for how long (ticks). */
    public static final int BITES_FED=6,FED_TICKS=2400;
    /** The ledger kind, and what {@link NaturalSite} allows: 8 crops a chunk and 30 a level a game day. A crop books two reverts, held
     *  for {@link #REGROW_DAYS}, so at most 2 x 30 x 3 = 180 of the book's {@link SiteLedger#MAX_REVERTS}. */
    public static final String LEDGER="manatee_crop";
    public static final NaturalSite.Quota QUOTA=new NaturalSite.Quota(LEDGER,8,30);

    // ---------------------------------------------------------------- what a floor offers

    /** What the two cells over a floor offer: a tall seagrass pair (lower half under its upper half) is a crop, a short seagrass is a
     *  nibble, anything else is nothing (null). */
    public static Kind kind(BlockState above,BlockState above2) {
        if(above.is(Blocks.TALL_SEAGRASS)&&above.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.LOWER
                &&above2.is(Blocks.TALL_SEAGRASS)&&above2.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.UPPER)
            return Kind.CROP;
        if(above.is(Blocks.SEAGRASS)) return Kind.NIBBLE;
        return null;
    }
    /** {@link #kind(BlockState,BlockState)} for the floor block {@code floor} of a level. */
    public static Kind kind(Level level,BlockPos floor) {
        return kind(level.getBlockState(floor.above()),level.getBlockState(floor.above(2)));
    }

    // One brief sweep per hundred work ticks. Offset the first by the individual's
    // UUID so two neighbors do not comb their tufts in sync. A puff is three flecks.
    static int nuzzleSide(int elapsed,UUID animal) {
        if(elapsed<0||elapsed>=Manatee.WORK_TICKS) return 0;
        int start=40+(int)(animal.getLeastSignificantBits()&15);
        if(elapsed%100<start||elapsed%100>=start+14) return 0;
        return ((elapsed/100+animal.getMostSignificantBits())&1)==0?1:-1;
    }
    static boolean wispDue(int elapsed,UUID animal) {
        return nuzzleSide(elapsed,animal)!=0&&elapsed%100==51+(int)(animal.getLeastSignificantBits()&15);
    }
    /** Centre of the posed lower lip in world coordinates at the peak of the sweep. */
    static Vec3 lip(Vec3 feet,float bodyYaw,float scale,int side) {
        double yaw=Math.toRadians(bodyYaw),sin=Math.sin(yaw),cos=Math.cos(yaw);
        return feet.add(scale*(.14*side*cos-.84*sin),scale*.086,scale*(.14*side*sin+.84*cos));
    }

    // ---------------------------------------------------------------- the crop plan

    /** One write of a crop: {@code dy} blocks over the floor. */
    public record Write(int dy,BlockState state) {}
    /** The blocks one crop writes, IN ORDER: the upper half to a water source, then the lower half to short seagrass. */
    public static List<Write> cropPlan() {
        return List.of(new Write(2,Blocks.WATER.defaultBlockState()),new Write(1,Blocks.SEAGRASS.defaultBlockState()));
    }
    /** The tall pair the crop takes and the regrowth puts back, lower half first. */
    public static BlockState tallLower() {
        return Blocks.TALL_SEAGRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.LOWER);
    }
    public static BlockState tallUpper() {
        return Blocks.TALL_SEAGRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.UPPER);
    }

    /** What became of one bite. */
    public enum Result {
        /** A tall pair was cropped to short seagrass and booked to grow back. */
        CROPPED,
        /** Short seagrass was nibbled (nothing written), or a crop was held to a nibble by a cap. */
        NIBBLED,
        /** The gate refused the crop ({@link Bite#verdict}): it eats the tips and writes nothing. */
        REFUSED,
        /** The floor no longer offers anything: no bite. */
        GONE
    }
    public record Bite(Result result,NaturalSite.Verdict verdict) {
        /** Whether it counts as a bite toward being fed. */
        public boolean counts() {return result!=Result.GONE;}
    }

    /** Whether a manatee that has cropped {@code today} times may crop again. */
    public static boolean mayCrop(int today) {return today<DAILY_CROPS;}

    /** ONE BITE at the floor {@code floor}. The plan is read again now (the world moved while it worked); a nibble writes nothing; a
     *  crop asks {@link NaturalSite#claim} and, if the book has room for its two reverts, writes the upper half to water (no shape
     *  update, so the lower half does not pop), then the lower half to seagrass, and books both to grow back. {@code cropsToday} is
     *  the animal's own count for the day. */
    public static Bite bite(Level level,BlockPos floor,boolean griefing,SiteLedger ledger,long now,int cropsToday) {
        var kind=kind(level,floor);
        if(kind==null) return new Bite(Result.GONE,null);
        if(kind==Kind.NIBBLE||!mayCrop(cropsToday)) return new Bite(Result.NIBBLED,null);
        var lower=floor.above();
        var upper=floor.above(2);
        if(ledger.size()+2>SiteLedger.MAX_REVERTS) return new Bite(Result.REFUSED,null);
        var verdict=NaturalSite.claim(griefing,level,lower,QUOTA,ledger,now);
        if(!verdict.ok()) return new Bite(Result.REFUSED,verdict);
        var plan=cropPlan();
        // The upper half first, with no shape update; then the lower half, which tells its neighbours.
        level.setBlock(floor.above(plan.get(0).dy()),plan.get(0).state(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(floor.above(plan.get(1).dy()),plan.get(1).state(),Block.UPDATE_ALL);
        long due=now+(long)REGROW_DAYS*SiteLedger.DAY_TICKS;
        // What is there now is what the revert expects (water in a river may have settled to another level), lower half first.
        ledger.schedule(lower,level.getBlockState(lower),tallLower(),due,LEDGER);
        ledger.schedule(upper,level.getBlockState(upper),tallUpper(),due,LEDGER);
        return new Bite(Result.CROPPED,verdict);
    }

    // ---------------------------------------------------------------- the lane and the claim

    /** Where the last crop was and when the last dive ended: the lane the next floor is looked for along. */
    public static final class Trail {
        private BlockPos last;
        private long endedAt;
        /** A crop was made at {@code floor}. */
        public void cropped(BlockPos floor,long now) {last=floor.immutable();endedAt=now;}
        /** A dive ended (a bite taken, or it came up with nothing): the empty searches are counted from here. */
        public void ended(long now) {endedAt=now;}
        public BlockPos last() {return last;}
        /** Searches (one every {@link MobBehaviour#SEARCH_EVERY} ticks) made since the last dive ended. */
        public int searches(long now) {return (int)Math.max(0,(now-endedAt)/MobBehaviour.SEARCH_EVERY);}
        /** Whether this floor is wanted now: any floor with no lane yet or after {@link #EMPTY_SEARCHES} empty searches, else one
         *  within {@link #TRAIL} blocks of the last crop (level). */
        public boolean allows(BlockPos floor,long now) {
            if(last==null||searches(now)>=EMPTY_SEARCHES) return true;
            int dx=floor.getX()-last.getX(),dz=floor.getZ()-last.getZ();
            return dx*dx+dz*dz<=TRAIL*TRAIL;
        }
    }

    /** THE FINDER'S TEST for one candidate floor the dive goal sampled: it offers something, the lane allows it, and the floor is
     *  claimed for this manatee ({@link LooseSpots#BED}, capacity 1) so no two work one tuft. Claims on the way out of a refused floor
     *  are never taken. */
    public static boolean accept(Kind kind,BlockPos floor,Trail trail,Spots.Claims claims,UUID who,long now) {
        if(kind==null||!trail.allows(floor,now)) return false;
        return claims.claim(floor,LooseSpots.BED,who,LooseSpots.BED_CAPACITY,now);
    }
    /** Keeps the claim alive while the dive runs. */
    public static void hold(Spots.Claims claims,BlockPos floor,UUID who,long now) {
        if(floor!=null) claims.refresh(floor,LooseSpots.BED,who,now);
    }
    /** Lets the floor go. */
    public static void release(Spots.Claims claims,BlockPos floor,UUID who) {
        if(floor!=null) claims.release(floor,LooseSpots.BED,who);
    }
}
