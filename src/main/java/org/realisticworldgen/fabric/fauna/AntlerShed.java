package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.BearDenContent;
import org.realisticworldgen.fabric.DenScatterBlock;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.SiteLedger;

/** MORE FAUNA MF-B1 (red_deer.md 5, "the cast"). WHERE A CAST ANTLER GOES. A stag that casts an antler lays the bear den's
 *  {@code antler_shed} decal on the forest floor at its feet, if and only if:
 *  <ul>
 *  <li>{@code mobGriefing} is on and {@link NaturalSite} allows it (a natural floor round the cell, the per-chunk and per-day
 *      quota), because a block change by an animal goes through that gate;</li>
 *  <li>the cell is air, short grass or fern, and the floor under it is sturdy (the block's own {@code canSurvive});</li>
 *  <li>fewer than {@link #MAX_NEAR} sheds already lie within {@link #WITHIN} blocks across and {@link #UP_DOWN} up or down: a
 *      wood is dotted with sheds, never carpeted.</li>
 *  </ul>
 *  Anything else drops ONE {@code antler_shed} item at the stag's feet instead, so a player still finds it and nothing is placed.
 *  The second antler of a stag, if it falls within one block of the first shed, raises that block to amount 2 (the pair).
 *  A placed shed is booked in the {@link SiteLedger} and goes back to what was there after {@link #LIFE} ticks (64 days: two
 *  local years), unless a player took it first.
 *
 *  <p>{@link #plan} is the pure decision over a {@link Site}; {@link #cast} runs it on a server level. */
public final class AntlerShed {
    private AntlerShed() {}

    /** The reach of the cap: blocks across, blocks up or down, and the most sheds within it that still lets one more be placed. */
    public static final int WITHIN=12,UP_DOWN=3,MAX_NEAR=3;
    /** 64 game days: two local years (a year is 32 days). */
    public static final long LIFE=64L*SiteLedger.DAY_TICKS;
    /** The quota a shed asks of {@link NaturalSite}: per chunk and per level on one game day. */
    public static final NaturalSite.Quota QUOTA=new NaturalSite.Quota("antler_shed",2,8);

    /** What a cast does. */
    public enum Plan {
        /** A new block. */
        PLACE,
        /** Raise the first antler's block to amount 2. */
        PAIR,
        /** Nothing placed: one item at the stag's feet. */
        DROP
    }

    /** The world as the decision reads it, one cell at a time. */
    public interface Site {
        boolean griefing();
        /** Whether {@link NaturalSite} allows a change at the cell (asked, not counted). */
        boolean natural(BlockPos cell);
        /** Air, short grass or fern. */
        boolean cellFree(BlockPos cell);
        /** A floor under the cell that holds a decal. */
        boolean floorSturdy(BlockPos cell);
        /** How many sheds lie within {@link #WITHIN} across and {@link #UP_DOWN} up or down of the cell. */
        int shedsNear(BlockPos cell);
        /** The first antler's block when it lies within one block of the cell and still holds amount 1, else null. */
        BlockPos pairTarget(BlockPos cell);
    }

    /** The decision. mobGriefing off drops the item first (even a pair is a block change); a pair target comes before the cap,
     *  because it adds no block; a refused floor, cell or natural check drops; the cap drops. */
    public static Plan plan(Site site,BlockPos cell) {
        if(!site.griefing()) return Plan.DROP;
        if(site.pairTarget(cell)!=null) return Plan.PAIR;
        if(!site.natural(cell)||!site.cellFree(cell)||!site.floorSturdy(cell)) return Plan.DROP;
        if(site.shedsNear(cell)>=MAX_NEAR) return Plan.DROP;
        return Plan.PLACE;
    }

    /** Whether two cells are within one block of each other (across, and one up or down): the pair rule. */
    public static boolean adjacent(BlockPos a,BlockPos b) {
        return Math.abs(a.getX()-b.getX())<=1&&Math.abs(a.getZ()-b.getZ())<=1&&Math.abs(a.getY()-b.getY())<=1;
    }

    /** The cell an antler lands on: the stag's own cell or one of its eight neighbours (a cell is a place, not a point), never
     *  the same draw twice for two stags because the caller hands its own random source. */
    public static BlockPos cellNear(BlockPos feet,RandomSource random) {
        if(random.nextInt(3)==0) return feet;
        return feet.offset(random.nextInt(3)-1,0,random.nextInt(3)-1);
    }

    // ---------------------------------------------------------------- on a level

    /** The pure decision over a server level. */
    public static final class LevelSite implements Site {
        private final ServerLevel level;
        private final BlockPos first;
        public LevelSite(ServerLevel level,BlockPos first) {this.level=level;this.first=first;}
        @Override public boolean griefing() {return NaturalSite.griefing(level);}
        @Override public boolean natural(BlockPos cell) {return NaturalSite.check(level,cell,QUOTA).ok();}
        @Override public boolean cellFree(BlockPos cell) {
            var state=level.getBlockState(cell);
            return state.isAir()||state.is(Blocks.SHORT_GRASS)||state.is(Blocks.FERN);
        }
        @Override public boolean floorSturdy(BlockPos cell) {
            var below=cell.below();
            return level.getBlockState(below).isFaceSturdy(level,below,Direction.UP);
        }
        @Override public int shedsNear(BlockPos cell) {
            int n=0;
            for(var p:BlockPos.betweenClosed(cell.offset(-WITHIN,-UP_DOWN,-WITHIN),cell.offset(WITHIN,UP_DOWN,WITHIN))) {
                if(!level.hasChunkAt(p)) continue;
                if(level.getBlockState(p).is(BearDenContent.ANTLER_SHED)) n++;
            }
            return n;
        }
        @Override public BlockPos pairTarget(BlockPos cell) {
            if(first==null||!adjacent(first,cell)) return null;
            var state=level.getBlockState(first);
            if(!state.is(BearDenContent.ANTLER_SHED)) return null;
            return state.getValue(DenScatterBlock.AMOUNT_2)==1?first:null;
        }
    }

    /** One antler cast at {@code feet}. {@code first} is the block the stag's first antler of this cast made (null before it).
     *  Returns that block after this antler (the new one, the pair's, or {@code first} again when the antler was dropped), and
     *  drops the item at the stag when nothing was placed. {@code drop} gets the item; the stag passes {@code spawnAtLocation}. */
    public static BlockPos cast(ServerLevel level,BlockPos feet,BlockPos first,RandomSource random,java.util.function.Consumer<ItemStack> drop) {
        var cell=cellNear(feet,random);
        var site=new LevelSite(level,first);
        var plan=plan(site,cell);
        // The cell's own height may differ on a slope: try the cell under, then the cell over, for one that holds a decal.
        if(plan==Plan.DROP&&site.griefing()) {
            for(var alt:new BlockPos[]{cell.below(),cell.above()}) {
                var again=plan(site,alt);
                if(again==Plan.PLACE) {cell=alt;plan=again;break;}
            }
        }
        long now=level.getGameTime();
        var ledger=SiteLedger.of(level);
        switch(plan) {
            case PAIR->{
                var target=site.pairTarget(cell);
                var pair=level.getBlockState(target).setValue(DenScatterBlock.AMOUNT_2,2);
                level.setBlock(target,pair,3);
                ledger.schedule(target,pair,Blocks.AIR.defaultBlockState(),now+LIFE,QUOTA.kind());
                return target;
            }
            case PLACE->{
                if(!NaturalSite.claim(level,cell,QUOTA).ok()) break;
                BlockState original=level.getBlockState(cell);
                var facing=Direction.Plane.HORIZONTAL.getRandomDirection(random);
                var shed=BearDenContent.ANTLER_SHED.defaultBlockState().setValue(DenScatterBlock.FACING,facing)
                        .setValue(DenScatterBlock.AMOUNT_2,1);
                if(!ledger.schedule(cell,shed,original,now+LIFE,QUOTA.kind())) break;
                level.setBlock(cell,shed,3);
                return cell;
            }
            case DROP->{}
        }
        drop.accept(new ItemStack(BearDenContent.ANTLER_SHED.asItem()));
        return first;
    }
}
