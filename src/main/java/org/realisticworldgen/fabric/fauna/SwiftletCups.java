package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.bird.NestClaims;
import org.realisticworldgen.fabric.bird.NestLedger;
import org.realisticworldgen.fabric.bird.NestSites;
import org.realisticworldgen.fabric.bird.Nests;
import org.realisticworldgen.fabric.bird.WallNestBlock;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** SMALL FAUNA 2 (SF2-20, BIRDS-NESTS A4). THE FLOCK'S NEST DUTY: in the breeding season the roosting flock keeps up to
 *  {@link #MOST} {@code wall_nest} cups on the walls round its roost, builds them up a stage at a time, and lays into them through
 *  {@link Nests#lay} (two white eggs a cup). The cup's own {@link EggClock} does the rest: it cracks, hatches NESTLINGS and fledges them
 *  into the nearest flock ({@link SwiftletFlock#fledger}).
 *
 *  The rule is {@link #step}, pure over {@link Cups} (what a cup is, where one may go, who holds it) so a test drives it with a map of
 *  block states; {@link Live} is the same seam over a {@link ServerLevel}. Cups the world already has (the generated ones,
 *  {@code NestGen}, BN-13) are taken over when they stand empty near the roost, and a cup that is broken is let go.
 *
 *  Each call does ONE thing, in this order: let a gone cup go; (out of the season, nothing more); work on a kept cup that needs it,
 *  turn by turn (glue a stage, or lay an egg); and only when every kept cup is full put up another, to {@link #MOST}. */
public final class SwiftletCups {
    private SwiftletCups() {}

    /** The most cups a flock keeps; the cups of one flock stand within this many blocks of its roost. */
    public static final int MOST=4,NEAR=6;
    /** Cups are at least this far apart (Chebyshev), as {@code NestGen} keeps them. */
    public static final int APART=2;
    /** A flock works at its cups every this many ticks. */
    public static final int EVERY=100;

    public enum Did {NOTHING,LET_GO,PLACED,BUILT,LAID}

    /** The world as the duty sees it. */
    public interface Cups {
        /** The breeding season at the roost. */
        boolean breeding();
        /** The ledger's cap on active clutches near the player allows another. */
        boolean allowed();
        /** A saved cup may be in an unloaded chunk beside the roost. */
        default boolean loaded(BlockPos at) {return true;}
        /** The block at a cell. */
        BlockState state(BlockPos at);
        /** Takes the cell for this flock; false when another pair or flock holds it. */
        boolean claim(BlockPos at);
        void release(BlockPos at);
        /** A cell for a new cup within {@link #NEAR} of the roost that {@code free} accepts (a pure test: it may be asked of every candidate) and nobody holds, or null. */
        BlockPos site(BlockPos roost,RandomSource random,java.util.function.Predicate<BlockPos> free);
        /** Puts a fresh, unbuilt cup at the cell (the finished state if it already is one); false if it cannot. */
        boolean put(BlockPos at);
        /** A blocked approach pauses work without losing the nest or its clutch. */
        default boolean canTend(BlockPos at,BlockState state) {return true;}
        /** One more stage of the gluing. */
        void build(BlockPos at);
        /** One more egg. */
        void lay(BlockPos at);
    }

    public static boolean isCup(BlockState state) {return state.is(BirdContent.WALL_NEST);}

    /** One beat of the duty. {@code kept} is the flock's list of cups (changed here); {@code turn} is the one that is next. */
    public static Did step(Cups world,List<BlockPos> kept,int turn,BlockPos roost,RandomSource random) {
        boolean breeding=world.breeding();
        for(var at:List.copyOf(kept)) {
            if(!world.loaded(at)) continue;
            // Cups are saved, claims are not. Never work a cup now held by another flock.
            if(breeding&&!world.claim(at)) {kept.remove(at);return Did.LET_GO;}
            if(!isCup(world.state(at))) {
                kept.remove(at);
                world.release(at);
                return Did.LET_GO;
            }
        }
        if(!breeding) return Did.NOTHING;
        for(int i=0;i<kept.size();i++) {
            var at=kept.get((turn+i)%kept.size());
            if(!world.loaded(at)) continue;
            var state=world.state(at);
            if(state.getValue(WallNestBlock.EGGS)>=WallNestBlock.CLUTCH||!world.canTend(at,state)) continue;
            if(!WallNestBlock.finished(state)) {world.build(at);return Did.BUILT;}
            if(WallNestBlock.laid(state,WallNestBlock.SPECIES)!=null) {
                world.lay(at);
                return Did.LAID;
            }
        }
        if(kept.size()>=MOST||!world.allowed()) return Did.NOTHING;
        var site=world.site(roost,random,p->apartFrom(p,kept));
        if(site==null||!world.claim(site)) return Did.NOTHING;
        if(!world.put(site)) {world.release(site);return Did.NOTHING;}
        kept.add(site.immutable());
        return Did.PLACED;
    }
    /** Whether a cell stands clear of the cups already kept. */
    public static boolean apartFrom(BlockPos at,List<BlockPos> kept) {return Nests.clear(at,APART,kept);}

    // Empty plans count against the cap even after the block is gone. Match the
    // species and kind and protect any other claimant, as NestingGoal.forget does.
    static void releaseCup(Spots.Claims claims,NestLedger ledger,BlockPos at,UUID self,long now) {
        NestClaims.release(claims,at,self,null);
        var plan=ledger.get(at,now);
        if(plan!=null&&plan.planned()&&plan.species()==BirdEggs.Species.CAVE_SWIFTLET
                &&plan.kind()==BirdNestBlock.Kind.WALL&&!NestClaims.claimed(claims,at,now)) ledger.remove(at);
    }

    /** The cup opens away from its wall. Look for a dry, face-connected approach from this
     *  ceiling, even for an old cup. Only the shortlist and cups awaiting work pay for this. */
    static boolean accessible(NestSites.LevelTerrain t,BlockPos roost,BlockPos at,Direction wall) {
        if(wall==null||roost.distChessboard(at)>NEAR||!t.loaded(at)||t.sky(at)) return false;
        var back=at.relative(wall);
        if(!t.loaded(back)||!t.stone(back)||!t.solid(back)) return false;
        var front=at.relative(wall.getOpposite());
        // Try both ways around a buttress, at the lower end's height or one above it
        // to clear a ledge. Each route stays face-connected and only moves toward the goal.
        boolean down=roost.getY()>=front.getY();
        var high=down?roost:front;
        var low=down?front:roost;
        for(int y=low.getY();y<=Math.min(low.getY()+1,high.getY());y++) {
            if(passage(t,high,low,y,true)||passage(t,high,low,y,false)) return true;
        }
        return false;
    }

    private static boolean passage(NestSites.LevelTerrain t,BlockPos high,BlockPos low,int y,boolean xFirst) {
        var p=high.mutable();
        for(int i=0;i<=3*NEAR+1;i++) {
            if(!t.loaded(p)) return false;
            var state=t.level().getBlockState(p);
            if(!state.getFluidState().isEmpty()||!state.getCollisionShape(t.level(),p).isEmpty()) return false;
            if(p.equals(low)) return true;
            if(p.getY()>y||(p.getX()==low.getX()&&p.getZ()==low.getZ())) p.move(Direction.DOWN);
            else if(p.getX()!=low.getX()&&(xFirst||p.getZ()==low.getZ())) p.move(p.getX()<low.getX()?Direction.EAST:Direction.WEST);
            else p.move(p.getZ()<low.getZ()?Direction.SOUTH:Direction.NORTH);
        }
        return false;
    }

    /** Reuse a dark cup first, then try a dark wall. NestGen uses roof depth as a proxy for
     *  darkness, so keep sheltered cups with indirect light usable at pit edges as a fallback. */
    static BlockPos choose(NestSites.LevelTerrain t,BlockPos roost,RandomSource random,List<BlockPos> hits,
                           java.util.function.Predicate<BlockPos> free,java.util.function.Function<BlockPos,Direction> emptyWall) {
        var cups=new ArrayList<BlockPos>();
        var walls=new ArrayList<BlockPos>();
        var sheltered=new ArrayList<BlockPos>();
        for(var p:hits) {
            if(!t.loaded(p)||!free.test(p)) continue;
            var cup=emptyWall.apply(p);
            if(!accessible(t,roost,p,cup!=null?cup:NestSites.wallFace(t,p))) continue;
            if(cup==null) walls.add(p);
            else if(t.dark(p)) cups.add(p);
            else sheltered.add(p);
        }
        var options=!cups.isEmpty()?cups:!walls.isEmpty()?walls:sheltered;
        return Spots.pick(random,options,p->-Math.hypot(p.getX()-roost.getX(),p.getZ()-roost.getZ())/8.0,1.5);
    }

    // ---------------------------------------------------------------- the live level

    /** The duty over a server level: the cups are {@link BirdContent#WALL_NEST} blocks, claimed in {@link NestClaims} under the flock's id
     *  and counted in the {@link NestLedger}. */
    public static final class Live implements Cups {
        private final ServerLevel level;private final UUID self;private final BlockPos roost;private final BlockPos player;
        public Live(ServerLevel level,UUID self,BlockPos roost) {
            this.level=level;this.self=self;this.roost=roost;
            var near=level.getNearestPlayer(roost.getX(),roost.getY(),roost.getZ(),NestLedger.CAP_RADIUS*1.5,false);
            this.player=near!=null?near.blockPosition():roost;
        }
        @Override public boolean breeding() {return BirdSeason.nesting(level,roost);}
        @Override public boolean allowed() {return NestLedger.allows(level,player,BirdEggs.Species.CAVE_SWIFTLET);}
        @Override public boolean loaded(BlockPos at) {return level.hasChunkAt(at);}
        @Override public BlockState state(BlockPos at) {return level.getBlockState(at);}
        @Override public boolean claim(BlockPos at) {return NestClaims.claim(level,at,self,null);}
        @Override public void release(BlockPos at) {
            releaseCup(NestClaims.of(level),NestLedger.of(level),at,self,level.getGameTime());
        }
        @Override public boolean canTend(BlockPos at,BlockState state) {
            return accessible(new NestSites.LevelTerrain(level),roost,at,state.getValue(WallNestBlock.FACING));
        }
        @Override public BlockPos site(BlockPos roost,RandomSource random,java.util.function.Predicate<BlockPos> free) {
            var t=new NestSites.LevelTerrain(level);
            // A legal cell for a cup (NestSites' own rule), or a cup the world already has standing empty.
            var hits=Spots.scan(t,roost,NEAR,NEAR,random,p->emptyCup(level.getBlockState(p))||NestSites.wallFace(t,p)!=null,Spots.K_DEFAULT,60);
            return choose(t,roost,random,hits,p->NestClaims.free(level,p,self,null)&&free.test(p),p->{
                var here=state(p);
                return emptyCup(here)?here.getValue(WallNestBlock.FACING):null;
            });
        }
        @Override public boolean put(BlockPos at) {
            var here=level.getBlockState(at);
            if(isCup(here)) {
                if(!emptyCup(here)||!canTend(at,here)) return false;
                NestLedger.of(level).plan(at,BirdEggs.Species.CAVE_SWIFTLET,BirdNestBlock.Kind.WALL,level.getGameTime());
                return true;
            }
            var fresh=Nests.fresh(level,at,BirdNestBlock.Kind.WALL,BirdEggs.Species.CAVE_SWIFTLET);
            if(fresh==null||!canTend(at,fresh)||!level.setBlock(at,fresh,3)) return false;
            NestLedger.of(level).plan(at,BirdEggs.Species.CAVE_SWIFTLET,BirdNestBlock.Kind.WALL,level.getGameTime());
            return true;
        }
        @Override public void build(BlockPos at) {Nests.build(level,at,level.getBlockState(at));}
        @Override public void lay(BlockPos at) {Nests.lay(level,at,level.getBlockState(at),BirdEggs.Species.CAVE_SWIFTLET);}
    }
    /** A finished cup with nothing in it: one a flock takes over (a generated cup, or last year's). */
    public static boolean emptyCup(BlockState state) {
        return isCup(state)&&state.getValue(WallNestBlock.EGGS)==0&&WallNestBlock.finished(state);
    }
}
