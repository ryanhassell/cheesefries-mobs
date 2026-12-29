package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/** MORE FAUNA MF-B7 (desert tortoise, design/more-fauna/desert_tortoise.md 5). THE RULES OF THE TORTOISE'S BURROW, PURE.
 *
 *  <p>A burrow is the three cells {@link DigBurrowGoal.Shape#TORTOISE} cuts, or any three like them that nature left: a mouth, a
 *  tunnel and a chamber in a line, one high, each with air in it, a solid floor, a roof, and earth or rock on at least two sides
 *  ({@link #isBurrow}). Because every cell has a roof it is lizard cover by the lizard's own rule
 *  ({@code LizardMoves.isCover}), which is the whole purpose of digging it for real: nothing frozen is edited.
 *
 *  <p>Everything here is a function of a block reader ({@code Function<BlockPos,BlockState>}), a ledger or numbers, so the tests
 *  drive it on a fake bank and a fake book. The goals ({@link UseBurrowGoal}, {@link DigBurrowGoal}) and the animal call it. */
public final class TortoiseBurrow {
    private TortoiseBurrow() {}

    /** The kind the ledger books this burrow's cuts and counts under. */
    public static final String KIND="tortoise_burrow";
    /** A burrow is put back this long after a tortoise last rested in it: 30 in-game days. */
    public static final long REVERT_TICKS=30*SiteLedger.DAY_TICKS;
    /** What a day may dig: two burrows in a chunk, and eight in the level. */
    public static final NaturalSite.Quota QUOTA=new NaturalSite.Quota(KIND,2,8);
    /** The cells a chunk may hold at once (two burrows of three), however long ago they were dug. */
    public static final int CHUNK_CELLS=6;
    /** One dig per tortoise per game day. */
    public static final long DIG_EVERY=SiteLedger.DAY_TICKS;
    /** The clock hours: night is dusk to just after dawn on the day clock. */
    public static final long NIGHT_FROM=12800,NIGHT_TO=500;
    /** The summer midday rest: the local year phase and the day time. */
    public static final float HEAT_FROM=.25F,HEAT_TO=.55F;
    public static final long HEAT_DAY_FROM=5000,HEAT_DAY_TO=8500;
    /** The warm band's winter: the local year phase it brumates in, and the only band that does. */
    public static final float BRUMATE_FROM=.80F,BRUMATE_TO=.97F;
    public static final int BRUMATE_BAND=3;

    // ---------------------------------------------------------------- what a burrow is

    /** Whether {@code pos} is a burrow cell: air, a solid dry floor, a solid roof, and solid earth or rock on at least two of its
     *  four sides. */
    public static boolean isBurrow(Function<BlockPos,BlockState> at,BlockPos pos) {
        return isBurrow(at,pos,p->true);
    }

    private static boolean isBurrow(Function<BlockPos,BlockState> at,BlockPos pos,Predicate<BlockPos> loaded) {
        if(!loaded.test(pos)||!at.apply(pos).isAir()) return false;
        var floor=at.apply(pos.below());
        if(!floor.isSolid()||!floor.getFluidState().isEmpty()) return false;
        if(!at.apply(pos.above()).isSolid()) return false;
        int walls=0;
        for(var side:Direction.Plane.HORIZONTAL) {
            var wall=pos.relative(side);
            if(!loaded.test(wall)) return false;
            if(at.apply(wall).isSolid()) walls++;
        }
        return walls>=2;
    }

    /** A burrow seen from its chamber: the tunnel and the mouth going {@code out}, which is the way out to the open air. */
    public record Layout(BlockPos chamber,BlockPos tunnel,BlockPos mouth,Direction out) {
        public List<BlockPos> cells() {return List.of(mouth,tunnel,chamber);}
    }

    /** The burrow whose chamber (its dead end) is {@code chamber}: three burrow cells in a line, solid behind the chamber and
     *  open air in front of the mouth. Null when it is not one. */
    public static Layout layout(Function<BlockPos,BlockState> at,BlockPos chamber) {
        return layout(at,chamber,p->true);
    }

    /** One check of a remembered burrow. A missing column is not evidence that the player filled it. */
    static final class Readiness implements Predicate<BlockPos> {
        private final Spots.Env env;
        private boolean pending;
        Readiness(Spots.Env env) {this.env=env;}
        @Override public boolean test(BlockPos pos) {
            if(env.loaded(pos)) return true;
            pending=true;
            return false;
        }
        boolean pending() {return pending;}
    }

    static Layout layout(Function<BlockPos,BlockState> at,BlockPos chamber,Predicate<BlockPos> loaded) {
        // Each successful cell checked all four neighbours, including the back wall and the space outside the mouth.
        if(!isBurrow(at,chamber,loaded)) return null;
        for(var out:Direction.Plane.HORIZONTAL) {
            var tunnel=chamber.relative(out);
            var mouth=tunnel.relative(out);
            if(!at.apply(chamber.relative(out.getOpposite())).isSolid()) continue;
            if(!isBurrow(at,tunnel,loaded)||!isBurrow(at,mouth,loaded)) continue;
            if(at.apply(mouth.relative(out)).isSolid()) continue;
            return new Layout(chamber.immutable(),tunnel,mouth,out);
        }
        return null;
    }
    public static boolean isChamber(Function<BlockPos,BlockState> at,BlockPos pos) {return layout(at,pos)!=null;}

    /** An open burrow to adopt: one of the chambers nearest {@code from} within {@code radius} (and two cells up and down), found
     *  by a ring scan and chosen by softmax, CLAIMED ({@link LooseSpots#BURROW}, two at once) so twelve tortoises do not all
     *  take the nearest. Null when none is free. */
    public static BlockPos adopt(Spots.Env env,Function<BlockPos,BlockState> at,Spots.Claims claims,UUID who,BlockPos from,int radius,
                                 RandomSource random,long now) {
        Predicate<BlockPos> loaded=env::loaded;
        return LooseSpots.nearby(env,claims,LooseSpots.BURROW,LooseSpots.BURROW_CAPACITY,who,from,radius,2,random,
                c->layout(at,c,loaded)!=null,now);
    }

    /** Where the tortoise stands for a reason: the chamber at night, in winter and when it runs, the tunnel (its head at the
     *  mouth) through the summer midday. */
    public static BlockPos standAt(Layout layout,Reason reason) {
        return reason==Reason.HEAT?layout.tunnel():layout.chamber();
    }

    // ---------------------------------------------------------------- why it is in

    /** Why a tortoise goes into its burrow. */
    public enum Reason {NIGHT,HEAT,BRUMATE,SAFETY}

    /** Night: from {@link #NIGHT_FROM} round to {@link #NIGHT_TO} on the day clock. */
    public static boolean night(long dayTime) {
        long t=Math.floorMod(dayTime,24000L);
        return t>=NIGHT_FROM||t<NIGHT_TO;
    }
    /** The summer midday: the local year phase in [{@link #HEAT_FROM}, {@link #HEAT_TO}) at day time [{@link #HEAT_DAY_FROM},
     *  {@link #HEAT_DAY_TO}), and the tortoise in the open (or already in its burrow). */
    public static boolean heat(float phase,long dayTime,boolean exposed) {
        long t=Math.floorMod(dayTime,24000L);
        return exposed&&phase>=HEAT_FROM&&phase<HEAT_TO&&t>=HEAT_DAY_FROM&&t<HEAT_DAY_TO;
    }
    /** Brumation: the warm band's winter only. The hot band (4) never brumates, nor does a cooler one (it is not here). */
    public static boolean brumates(float phase,int band) {
        return band==BRUMATE_BAND&&phase>=BRUMATE_FROM&&phase<BRUMATE_TO;
    }
    /** The reason it should be in, or null. Safety first (a juvenile with a threat close), then winter, night and the midday heat. */
    public static Reason reason(long dayTime,float phase,int band,boolean exposed,boolean juvenileThreatened) {
        if(juvenileThreatened) return Reason.SAFETY;
        if(brumates(phase,band)) return Reason.BRUMATE;
        if(night(dayTime)) return Reason.NIGHT;
        if(heat(phase,dayTime,exposed)) return Reason.HEAT;
        return null;
    }

    // ---------------------------------------------------------------- the world's say, and the book

    /** May a burrow be dug here: the level's griefing rule, loaded ground, natural blocks round it ({@link NaturalSite#natural}
     *  within {@link NaturalSite#RADIUS} of the tunnel), the day's counts for the chunk and the level ({@link #QUOTA}), the
     *  chunk's standing cells ({@link #CHUNK_CELLS}, counted in the ledger's book) and room in the book for the revert. PURE over
     *  {@code at} and the ledger. {@code cells} are the burrow's cells, mouth first. */
    public static NaturalSite.Verdict siteVerdict(boolean griefing,boolean loaded,Function<BlockPos,BlockState> at,List<BlockPos> cells,
                                                  SiteLedger ledger,long gameTime) {
        var tunnel=cells.get(1);
        boolean natural=loaded;
        if(loaded) {
            for(var p:BlockPos.betweenClosed(tunnel.offset(-NaturalSite.RADIUS,-NaturalSite.RADIUS,-NaturalSite.RADIUS),
                    tunnel.offset(NaturalSite.RADIUS,NaturalSite.RADIUS,NaturalSite.RADIUS))) {
                if(!NaturalSite.natural(at.apply(p))) {natural=false;break;}
            }
        }
        long chunk=NaturalSite.chunk(tunnel),day=SiteLedger.day(gameTime);
        var verdict=NaturalSite.verdict(griefing,loaded,natural,ledger.used(KIND,chunk,day),ledger.usedOnDay(KIND,day),QUOTA);
        if(!verdict.ok()) return verdict;
        if(standing(ledger,chunk)+cells.size()>CHUNK_CELLS) return NaturalSite.Verdict.CHUNK_CAP;
        if(ledger.size()+cells.size()>SiteLedger.MAX_REVERTS) return NaturalSite.Verdict.DAY_CAP;
        return verdict;
    }
    /** How many cells of this kind the book holds in a chunk now (a burrow is three). */
    public static int standing(SiteLedger ledger,long chunk) {
        int n=0;
        for(var r:ledger.reverts()) if(KIND.equals(r.kind())&&NaturalSite.chunk(r.at())==chunk) n++;
        return n;
    }
    /** Counts the day's dig against the quota (after an OK verdict). */
    public static boolean count(SiteLedger ledger,BlockPos tunnel,long gameTime) {
        return ledger.count(KIND,NaturalSite.chunk(tunnel),SiteLedger.day(gameTime));
    }
    /** Books the revert of a cell the tortoise cut: air now, {@code was} again {@link #REVERT_TICKS} after the last use. */
    public static boolean book(SiteLedger ledger,BlockPos cell,BlockState was,long gameTime) {
        return ledger.schedule(cell,Blocks.AIR.defaultBlockState(),was,gameTime+REVERT_TICKS,KIND);
    }
    /** A tortoise rested in this burrow: the revert of every cell of it that is booked starts its 30 days again. Returns how many
     *  were renewed. */
    public static int renew(SiteLedger ledger,Layout layout,long gameTime) {
        int n=0;
        for(var cell:layout.cells()) {
            if(!ledger.booked(cell)) continue;
            // A booked block keeps its FIRST original; only the due time moves.
            ledger.schedule(cell,Blocks.AIR.defaultBlockState(),Blocks.AIR.defaultBlockState(),gameTime+REVERT_TICKS,KIND);
            n++;
        }
        return n;
    }
}
