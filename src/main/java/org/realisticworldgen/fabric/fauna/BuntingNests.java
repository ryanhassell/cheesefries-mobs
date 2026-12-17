package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.bird.NestClaims;
import org.realisticworldgen.fabric.bird.NestLedger;
import org.realisticworldgen.fabric.bird.NestSites;
import org.realisticworldgen.fabric.bird.Nests;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** SMALL FAUNA 2 (SF2-21, design 2.15, BIRDS-NESTS A4, A5). THE BUNTING FLOCK'S NEST DUTY: in the breeding season the feeding flock keeps up
 *  to {@link BuntingPlan#NESTS_MOST} {@code bird_nest} CREVICE nests within {@link BuntingPlan#NEST_REACH} of its patch (the site is
 *  {@link NestSites#crevice}: a pocket of ground walled by rock on three sides and the roof, with a way in), builds each up a stage at a
 *  time and lays four pale freckled eggs into it through {@link Nests#lay}. The nest's own {@code EggClock} does the rest: it cracks,
 *  hatches NESTLINGS and fledges them into the nearest flock ({@link BuntingFlock#fledger}).
 *
 *  The rule is {@link #step}, pure over {@link World} (what the nests are, where one may go, who holds it) so a test drives it with a map
 *  of block states; {@link Live} is the same seam over a {@link ServerLevel}. A nest in {@code laid} that is empty again has raised its
 *  brood and is let go: a flock does not lay twice into one pocket in a season, and the pocket is no longer a free site because it holds a
 *  nest block, so the nests a flock can keep in a year are as many as the ground has crevices.
 *
 *  Each call does ONE thing, in this order: let a gone, left-behind or finished nest go; (out of the season, nothing more); work on a kept
 *  nest that needs it, turn by turn (build a stage, or lay an egg); and only when every kept nest is full put up another, to the most. */
public final class BuntingNests {
    private BuntingNests() {}

    public enum Did {NOTHING,LET_GO,PLACED,BUILT,LAID}

    /** The world as the duty sees it. */
    public interface World {
        /** The breeding season at the patch. */
        boolean breeding();
        /** The ledger's cap on active clutches near the player allows another. */
        boolean allowed();
        /** Whether a cell is in a loaded chunk (a nest in an unloaded one is neither read nor worked). */
        boolean loaded(BlockPos at);
        BlockState state(BlockPos at);
        /** Takes the cell for this flock; false when another pair or flock holds it. */
        boolean claim(BlockPos at);
        void release(BlockPos at);
        /** A crevice for a new nest that {@code free} accepts (a pure test: it may be asked of every candidate), or null. */
        BlockPos site(BlockPos patch,RandomSource random,Predicate<BlockPos> free);
        /** Puts a fresh, unbuilt crevice nest at the cell; false if it cannot. */
        boolean put(BlockPos at);
        /** One more stage of the building. */
        void build(BlockPos at);
        /** One more egg. */
        void lay(BlockPos at);
    }

    /** Whether a block is a bunting's crevice nest. */
    public static boolean isNest(BlockState state) {return Nests.isNest(state,BirdNestBlock.Kind.CREVICE);}

    /** Horizontal distance between two cells. */
    static double away(BlockPos a,BlockPos b) {return Math.hypot(a.getX()-b.getX(),a.getZ()-b.getZ());}

    /** One beat of the duty. {@code kept} is the flock's list of nests and {@code laid} the ones it has laid into (both changed here);
     *  {@code turn} is the one that is next; {@code patch} is where it feeds. */
    public static Did step(World world,List<BlockPos> kept,Set<BlockPos> laid,int turn,BlockPos patch,RandomSource random) {
        for(var at:List.copyOf(kept)) {
            if(away(at,patch)>BuntingPlan.FAR) {drop(world,kept,laid,at);return Did.LET_GO;}
            if(!world.loaded(at)) continue;
            var state=world.state(at);
            // gone (mined, or never was), or its brood is raised: eggs and nestlings both back to nothing on a finished nest we laid into
            if(!isNest(state)||laid.contains(at)&&state.getValue(BirdNestBlock.EGGS)==0) {drop(world,kept,laid,at);return Did.LET_GO;}
        }
        if(!world.breeding()) return Did.NOTHING;
        for(int i=0;i<kept.size();i++) {
            var at=kept.get((turn+i)%kept.size());
            if(!world.loaded(at)) continue;
            var state=world.state(at);
            if(!BirdNestBlock.finished(state)) {world.build(at);return Did.BUILT;}
            if(BirdNestBlock.laid(state,BirdEggs.Species.SNOW_BUNTING)!=null) {
                world.lay(at);
                laid.add(at.immutable());
                return Did.LAID;
            }
        }
        if(kept.size()>=BuntingPlan.NESTS_MOST||!world.allowed()) return Did.NOTHING;
        var site=world.site(patch,random,p->away(p,patch)<=BuntingPlan.NEST_REACH&&Nests.clear(p,BuntingPlan.NEST_APART,kept));
        if(site==null||!world.claim(site)) return Did.NOTHING;
        if(!world.put(site)) {world.release(site);return Did.NOTHING;}
        kept.add(site.immutable());
        return Did.PLACED;
    }
    private static void drop(World world,List<BlockPos> kept,Set<BlockPos> laid,BlockPos at) {
        kept.remove(at);laid.remove(at);
        world.release(at);
    }

    // ---------------------------------------------------------------- the live level

    /** The duty over a server level: the nests are {@link BirdContent#BIRD_NEST} blocks of kind CREVICE, claimed in {@link NestClaims}
     *  under the flock's id and counted in the {@link NestLedger}. */
    public static final class Live implements World {
        private final ServerLevel level;private final UUID self;private final BlockPos player;
        public Live(ServerLevel level,UUID self,BlockPos patch) {
            this.level=level;this.self=self;
            var near=level.getNearestPlayer(patch.getX(),patch.getY(),patch.getZ(),NestLedger.CAP_RADIUS*1.5,false);
            this.player=near!=null?near.blockPosition():patch;
        }
        @Override public boolean breeding() {return BirdSeason.nesting(level,player);}
        @Override public boolean allowed() {return NestLedger.allows(level,player,BirdEggs.Species.SNOW_BUNTING);}
        @Override public boolean loaded(BlockPos at) {return level.hasChunkAt(at);}
        @Override public BlockState state(BlockPos at) {return level.getBlockState(at);}
        @Override public boolean claim(BlockPos at) {return NestClaims.claim(level,at,self,null);}
        @Override public void release(BlockPos at) {NestClaims.release(level,at,self,null);}
        @Override public BlockPos site(BlockPos patch,RandomSource random,Predicate<BlockPos> free) {
            var terrain=new NestSites.LevelTerrain(level);
            Predicate<BlockPos> open=p->level.hasChunkAt(p)&&NestClaims.free(level,p,self,null)&&free.test(p);
            for(int i=0;i<BuntingPlan.SITE_TRIES;i++) {
                var found=NestSites.crevice(terrain,patch,random,open);
                if(found!=null) return found.pos();
            }
            return null;
        }
        @Override public boolean put(BlockPos at) {
            var fresh=Nests.fresh(level,at,BirdNestBlock.Kind.CREVICE,BirdEggs.Species.SNOW_BUNTING);
            if(fresh==null) return false;
            level.setBlock(at,fresh,3);
            NestLedger.of(level).plan(at,BirdEggs.Species.SNOW_BUNTING,BirdNestBlock.Kind.CREVICE,level.getGameTime());
            return true;
        }
        @Override public void build(BlockPos at) {Nests.build(level,at,level.getBlockState(at));}
        @Override public void lay(BlockPos at) {Nests.lay(level,at,level.getBlockState(at),BirdEggs.Species.SNOW_BUNTING);}
    }
}
