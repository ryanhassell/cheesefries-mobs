package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import org.realisticworldgen.planet.DamArc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** R301. THE POND IS REAL TERRAIN, AND THE WHOLE OF R301 TURNS ON THAT.
 *
 *  "It builds a dam of those logs and mud across a channel narrow and shallow enough to hold, raising the water behind
 *  it into a pond that floods the flat ground, drowns the trees standing in it and leaves them dead and grey ... the
 *  dam fails, the pond drains and leaves a flat wet meadow of rich soil."
 *
 *  Every word of that is a block operation on a real world, and this class is all four of them -- the FILL, the
 *  DROWNING, the DRAIN and the MEADOW -- with the one thing that makes them safe to ship: a {@link Plan}, computed
 *  once from the world for a given crest, which says exactly which columns a pond at that height would cover and
 *  refuses outright to be a plan that does something unfair.
 *
 *  <h2>Why a plan rather than a flood fill every tick</h2>
 *  A pond that re-walked its own basin every tick would be the most expensive thing in this mod, and a pond that
 *  spread a block at a time by a fluid update would leak downstream the moment a player put a hole in the dam and
 *  would never come back. So the basin is walked when the pond is to rise -- a bounded breadth-first walk of at most
 *  {@link #POND_MOST} columns within {@link #POND_REACH} of the dam -- and what comes back is a list of columns and the
 *  floor of each. Filling, draining and laying the meadow are then all the same walk down that list, and none of them
 *  ever searches anything.
 *
 *  <h2>Water that never runs: the pond holds at every stage, or it does not rise</h2>
 *  Reported from play of the flooded forest -- "they spawn water" -- and true of the first version of this pond too:
 *  it laid water eight blocks a step, a column at a time, so every step left a column of water standing beside the
 *  air of the next, and the world smoke's run of a colony on a real stream counted 64 faces of it open to the air and
 *  33 blocks already running 40 ticks after the pond filled. Two rules replace that, and both are the game's own
 *  ({@link RunningWater}):
 *  <ol>
 *  <li><b>The plan must HOLD.</b> Every block of water the pond would stand -- every column, every height from its
 *      floor to the crest -- is asked whether it would pass into the block beside it or under it. Only water of the
 *      pond itself, or a block the fluid engine will not enter, may stand there. One open face anywhere -- a doorway,
 *      a bush on the bank, an overhang, a shoulder of the dam line below the crest, a chunk not loaded -- and the plan
 *      does not hold, and a pond whose plan does not hold does not rise: the colony keeps the crest it has
 *      ({@link BeaverWorks#nextCrest}), exactly as it does where the pond would spill out of the valley.</li>
 *  <li><b>It rises a WHOLE LAYER at a time.</b> {@link #fill} lays every block of the lowest height that is not yet
 *      full, over every column of the pond, in one go, so between one step and the next the pond is one level body
 *      held by its own ground and its own dam. A player on the bank watches it come up a block at a time.</li>
 *  </ol>
 *  And the drain is the fill run backwards, all at once, followed by {@link #settle}: whatever is left above the gap
 *  that would run -- a waterlogged raft, a litter of chips, a pocket the walk never reached -- is taken off too, so a
 *  drained valley holds no water the game would move.
 *
 *  <h2>Bounded and fair: the four rules, and they are hard</h2>
 *  R301 says it in as many words -- "a dam raises water by a limited amount and stops at the valley's sides, it must
 *  not flood a player's build without limit, and breaking the dam must drain the pond." So:
 *  <ol>
 *  <li><b>A limited amount.</b> {@link #RAISE_MOST} blocks over the stream the dam was built on. Three. Not a
 *      fraction of the valley, not "until it stops spreading": three courses of dam and then the colony stops
 *      building height and starts building lodge.</li>
 *  <li><b>It stops at the valley's sides.</b> The walk only leaves a column for a neighbour whose floor is BELOW the
 *      crest. A column whose ground stands at or above the crest is the bank, and the pond ends there -- which is
 *      what a valley side is. If the walk runs out of room ({@link #POND_MOST} columns or {@link #POND_REACH} blocks)
 *      before it runs out of low ground, the plan comes back {@link Plan#spilled}, and a dam whose plan spilled DOES
 *      NOT RAISE: this is flat country, the pond would be a flood, and the colony holds the crest it has.</li>
 *  <li><b>It must not flood a player's build.</b> Two rules, and both are absolute. The pond only ever replaces air,
 *      water, and the things that grow -- {@link #drownable} -- so nothing a player put down is ever overwritten. And
 *      the walk REFUSES a column that has anything standing in the water's own depth that is not a tree
 *      ({@link #clearColumn}) or whose ground is not natural ground ({@link #naturalFloor}), so water never walks in
 *      at a doorway, never climbs a staircase and never lies on a floor somebody laid. A refused column is also a
 *      WALL: the walk does not go through it, so a house on the bank stops the pond exactly as a rock would.</li>
 *  <li><b>Breaking the dam drains the pond.</b> {@link #drain} is the fill run backwards and it is driven by the dam
 *      block's own removal, so there is no timer to miss and no state to lose: the water above the gap goes, over the
 *      whole basin, loading any of its chunks that have been unloaded since it filled rather than leaving a wall of
 *      water standing in one.</li>
 *  </ol>
 *
 *  <h2>The drowned timber is the mark that outlasts the pond</h2>
 *  A tree in a flooded column is not floor -- {@link #floorOf} walks down THROUGH logs and leaves to the ground under
 *  them -- so the pond closes over its roots, and {@link #drown} then walks that one trunk to its top, turns every log
 *  of it to {@link StreamLife#DROWNED_WOOD} and strips the leaves off it. What is left is a stand of grey dead timber
 *  standing in water, which is what a beaver pond looks like from a distance and is the single thing that tells a
 *  player what happened here years after the beavers have gone. */
public final class BeaverPond {
    private BeaverPond() {}

    /** How far above the stream a dam ever raises the water, in blocks. R301's "limited amount", as a number: three
     *  courses of dam. A beaver pond in the world is a metre or two deep and this is that, at this game's scale. */
    public static final int RAISE_MOST=3;
    /** The most columns a pond may ever cover. A bound, not a target: most ponds are a fraction of it, and a plan that
     *  hits it is a plan in country too flat to dam, which is refused rather than trimmed. */
    public static final int POND_MOST=900;
    /** How far from the dam a pond reaches, in blocks. Beyond this is somebody else's valley. */
    public static final int POND_REACH=40;
    /** How wide and how deep a channel a dam will cross: R301's "narrow and shallow enough to hold". A beaver does not
     *  dam a big river, and a colony that tried would be building a wall a player could never break. */
    public static final int DAM_WIDE=9,DAM_DEEP=3;
    /** How often the pond takes a step: one whole layer of water, every column of it at once. The pond is not laid in
     *  one frame -- a player standing on the bank watches the water come up a block at a time, which is the point of
     *  the whole animal -- and it is never laid a column at a time, because a column standing full beside an empty one
     *  is water the game runs. */
    public static final int STEP_EVERY=200;
    /** How far up a drowned trunk is followed, in blocks, and how far the leaves are stripped round each log of it. */
    public static final int TRUNK_UP=24,STRIP=2;

    /** ONE POND AT ONE CREST: the columns it covers, packed as {@link BlockPos#asLong} of the column's own FLOOR, and
     *  what the walk found out about the country while it was doing it.
     *
     *  {@code spilled} means the walk ran out of room rather than out of low ground -- flat country, where a pond at
     *  this crest is a flood -- and a dam whose plan spilled does not rise to it. {@code blocked} means it met
     *  something built or something unnatural on the ground and stopped there; that is not a reason to refuse the
     *  pond, because stopping at it is exactly the behaviour R301 asks for, but the colony records it so a player can
     *  see that their wall held.
     *
     *  {@code holds} decides whether water is laid at all: every block of the pond at this crest has been asked whether
     *  the game would run it, and none would (the class notes). Where it does not hold, {@code leak} says where and into
     *  what, for a report. */
    public record Plan(long[] columns,int crest,boolean spilled,boolean blocked,boolean holds,String leak) {
        public int size() {return columns.length;}
        /** How much water this pond holds: every block from each column's floor to the crest. */
        public int water() {
            int total=0;
            for(long packed:columns) total+=crest-BlockPos.getY(packed);
            return total;
        }
        public static final Plan NONE=new Plan(new long[0],0,false,false,false,"no plan");
    }

    /** When each dam last took a step of water, by keystone. Server-only, and it is not saved: after a restart a pond
     *  simply takes its next step at once, which costs nothing and loses nothing. Pruned when it grows, so a world with a
     *  thousand abandoned dams in it does not carry a thousand entries. */
    private static final java.util.Map<Long,Long> STEPPED=new java.util.HashMap<>();
    /** Whether this dam's pond is due a step at this game time, claiming the step if it is. */
    public static synchronized boolean due(BlockPos keystone,long gameTime) {
        long key=keystone.asLong();
        Long last=STEPPED.get(key);
        if(last!=null&&gameTime-last<STEP_EVERY&&gameTime>=last) return false;
        if(STEPPED.size()>256) STEPPED.values().removeIf(at->gameTime-at>STEP_EVERY*30L||at>gameTime);
        STEPPED.put(key,gameTime);
        return true;
    }

    // ---------------------------------------------------------------- the walk

    /** What a walk is for. FILL: the dam as it stands, and only loaded chunks -- water is about to be laid. RAISE: the
     *  course at every height taken as built, because the question is whether building it is worth doing; only loaded
     *  chunks. DRAIN: the basin as it lies, loading any chunk of it that has been unloaded, because the water in it has
     *  to go whether a player is near it or not; no hold asked. */
    enum Walk {FILL,RAISE,DRAIN}

    /** The packed {@link DamArc.DamShape} of a dam nobody has given a shape: the seeded default for its keystone. */
    public static int defaultShape(BlockPos keystone) {return DamArc.DamShape.of(keystone.getX(),keystone.getZ()).pack();}

    /** THE BASIN BEHIND A DAM, at one crest, for filling: the dam as built, and the hold asked. The dam has the seeded
     *  default shape of its keystone ({@link #defaultShape}); a dam with its own shape passes it. */
    public static Plan plan(LevelReader level,BlockPos keystone,Direction toward,int crest) {
        return plan(level,keystone,toward,defaultShape(keystone),crest,Walk.FILL);
    }
    public static Plan plan(LevelReader level,BlockPos keystone,Direction toward,int shape,int crest) {
        return plan(level,keystone,toward,shape,crest,Walk.FILL);
    }
    /** The basin at a crest the dam has not been built to yet, with the course at every height taken as built: whether
     *  raising the dam to it would make a pond that holds. */
    public static Plan planToRaise(LevelReader level,BlockPos keystone,Direction toward,int crest) {
        return plan(level,keystone,toward,defaultShape(keystone),crest,Walk.RAISE);
    }
    public static Plan planToRaise(LevelReader level,BlockPos keystone,Direction toward,int shape,int crest) {
        return plan(level,keystone,toward,shape,crest,Walk.RAISE);
    }
    /** The basin as it lies, for a drain or a meadow: no hold asked, and chunks unloaded since the pond filled loaded. */
    public static Plan basin(LevelReader level,BlockPos keystone,Direction toward,int crest) {
        return plan(level,keystone,toward,defaultShape(keystone),crest,Walk.DRAIN);
    }
    public static Plan basin(LevelReader level,BlockPos keystone,Direction toward,int shape,int crest) {
        return plan(level,keystone,toward,shape,crest,Walk.DRAIN);
    }

    /** THE BASIN BEHIND A DAM, at one crest. Breadth-first over columns from the dam's upstream face, four-connected,
     *  never crossing the dam's own line and never leaving the {@code toward} side of it, so a pond is always behind
     *  its dam and a gap in the dam cannot leak one down the valley. Then, unless it is a drain's walk, the HOLD: every
     *  block the pond would stand, asked whether the game would run it ({@link #leak}).
     *
     *  @param keystone the dam's middle block, at the channel's own bed
     *  @param toward   the way upstream: the side the pond lies on
     *  @param shape    the packed {@link DamArc.DamShape}: the pond is whatever lies on the pond side of THAT arch
     *  @param crest    the water level the dam is built to hold */
    static Plan plan(LevelReader level,BlockPos keystone,Direction toward,int crest,Walk walk) {
        return plan(level,keystone,toward,defaultShape(keystone),crest,walk);
    }
    static Plan plan(LevelReader level,BlockPos keystone,Direction toward,int shape,int crest,Walk walk) {
        var sh=DamArc.DamShape.unpack(shape);
        var seen=new java.util.HashSet<Long>();
        var queue=new ArrayDeque<long[]>();
        var out=new ArrayList<Long>();
        boolean spilled=false,blocked=false;String unloaded=null;
        int ox=keystone.getX(),oz=keystone.getZ();
        int nx=toward.getStepX(),nz=toward.getStepZ();
        // The seed is the column immediately upstream of the dam, which is the one the water is already standing in.
        queue.add(new long[]{ox+nx,oz+nz});
        var cursor=new BlockPos.MutableBlockPos();
        while(!queue.isEmpty()) {
            if(out.size()>=POND_MOST) {spilled=true;break;}
            long[] at=queue.poll();
            int x=(int)at[0],z=(int)at[1];
            long key=column(x,z);
            if(!seen.add(key)) continue;
            // Behind the dam and no further than a pond reaches. "Behind" is the pond side of the ARCH (DamArc.pondSide):
            // at or upstream of the face of its own column, so a wing swept downstream has its pond beside it and a
            // column downstream of the arch is never a pond's.
            int dx=x-ox,dz=z-oz;
            if(!DamArc.pondSide(sh,DamArc.sOf(dx,dz,nx,nz),DamArc.vOf(dx,dz,nx,nz))) continue;
            if(Math.abs(dx)>POND_REACH||Math.abs(dz)>POND_REACH) {spilled=true;continue;}
            // Nothing is read in a chunk that is not loaded -- reading it would load it, or generate it -- except by a
            // drain, whose water has to go wherever it stands.
            if(walk!=Walk.DRAIN&&!level.hasChunkAt(x,z)) {
                if(unloaded==null) unloaded="the pond reaches an unloaded chunk at "+x+", "+z;
                continue;
            }
            int floor=floorOf(level,cursor,x,z,crest);
            // The bank. A column whose ground stands at the crest or over it is the valley's side, and the pond ends
            // there without any of this having to know what a valley is.
            if(floor>=crest) continue;
            if(floor==Integer.MIN_VALUE) {spilled=true;continue;}
            if(!naturalFloor(level.getBlockState(cursor.set(x,floor,z)))) {blocked=true;continue;}
            if(!clearColumn(level,cursor,x,z,floor,crest)) {blocked=true;continue;}
            out.add(BlockPos.asLong(x,floor,z));
            queue.add(new long[]{x+1,z});queue.add(new long[]{x-1,z});
            queue.add(new long[]{x,z+1});queue.add(new long[]{x,z-1});
        }
        long[] columns=new long[out.size()];
        for(int i=0;i<columns.length;i++) columns[i]=out.get(i);
        java.util.Arrays.sort(columns,0,columns.length);
        if(walk==Walk.DRAIN) return new Plan(columns,crest,spilled,blocked,false,null);
        String leak=spilled?"the pond would spill out of the valley":unloaded;
        if(leak==null) leak=leak(level,columns,keystone,toward,sh,crest,walk==Walk.RAISE);
        // THE POND BOX (RIVER-LIFE 3.11). A pond that would hold is still refused where its basin, its dam or the ring
        // round them touches a build or a place players live: siting refuses the colony, a RAISE refuses a higher dam
        // and a FILL lays no more water (what stands stays). Judged once an in-game day per colony.
        if(leak==null&&columns.length>0&&guard.active(level)) {
            var verdict=boxToday(level,columns,keystone,toward,shape,crest,walk==Walk.FILL);
            if(!verdict.ok()) leak="the pond box is refused ("+verdict.refusal()+" at "+verdict.at()+")";
        }
        return new Plan(columns,crest,spilled,blocked,leak==null,leak);
    }

    // ---------------------------------------------------------------- the pond box and the griefing rule

    /** What the build asks of the world beyond its blocks: the {@code mob_griefing} rule, a chunk's inhabited time and
     *  the in-game day. {@link #LIVE} reads a {@code ServerLevel}; on any other level (a bare fake in a test, a worldgen
     *  region) the rule is on and the box is not asked, so the existing pond tests run as they were. A test replaces
     *  {@link #guard} to drive both, and puts it back. */
    interface Guard {
        /** Whether the pond box is judged on this level at all. */
        boolean active(LevelReader level);
        /** {@code minecraft:mob_griefing}: false stops every beaver block write. */
        boolean griefing(LevelReader level);
        /** The inhabited time of the chunk holding {@code at}, in ticks; Long.MAX_VALUE where it is not loaded. */
        long inhabited(LevelReader level,BlockPos at);
        /** The in-game day index (game time over 24,000). */
        long day(LevelReader level);
    }
    static final Guard LIVE=new Guard() {
        @Override public boolean active(LevelReader level) {return level instanceof net.minecraft.server.level.ServerLevel;}
        @Override public boolean griefing(LevelReader level) {
            return !(level instanceof net.minecraft.server.level.ServerLevel server)||BeaverForestry.griefing(server);
        }
        @Override public long inhabited(LevelReader level,BlockPos at) {
            return level.hasChunkAt(at)?level.getChunk(at).getInhabitedTime():Long.MAX_VALUE;
        }
        @Override public long day(LevelReader level) {
            return level instanceof net.minecraft.server.level.ServerLevel server?BeaverForestryLedger.dayIndex(server.getGameTime()):0L;
        }
    };
    static volatile Guard guard=LIVE;

    /** Whether a beaver may write a block on this level now: {@code mob_griefing}. */
    public static boolean mayBuild(LevelReader level) {return guard.griefing(level);}

    /** How far the box reaches past the basin's columns and the dam line, horizontally, and over the crest. */
    public static final int BOX_MARGIN=1,BOX_ABOVE=2;

    private record BoxKey(long keystone,int shape,int crest,boolean fill) {}
    private record BoxSeen(long day,BeaverForestry.Verdict verdict) {}
    private static final java.util.Map<BoxKey,BoxSeen> BOXES=new java.util.HashMap<>();

    /** {@link #box} once an in-game day per keystone, crest and kind of walk. Process-local and bounded, like STEPPED. */
    private static BeaverForestry.Verdict boxToday(LevelReader level,long[] columns,BlockPos keystone,Direction toward,int shape,int crest,boolean fill) {
        long day=guard.day(level);
        var key=new BoxKey(keystone.asLong(),shape,crest,fill);
        synchronized(BOXES) {
            var seen=BOXES.get(key);
            if(seen!=null&&seen.day()==day) return seen.verdict();
        }
        var verdict=box(level,columns,keystone,toward,shape,crest);
        synchronized(BOXES) {
            if(BOXES.size()>512) BOXES.values().removeIf(old->old.day()!=day);
            if(BOXES.size()>512) BOXES.clear();
            BOXES.put(key,new BoxSeen(day,verdict));
        }
        return verdict;
    }
    /** Forgets every remembered box verdict (a test between scenes). */
    static void forgetBoxes() {synchronized(BOXES) {BOXES.clear();}}

    /** THE POND BOX: the planned basin (every column of it from its floor to {@link #BOX_ABOVE} over the crest) and the
     *  dam line (the keystone's column and {@link #DAM_WIDE} either way along it), each with a ring of {@link #BOX_MARGIN}
     *  round it, tested like a felled tree's box: no chunk of it inhabited for {@link BeaverForestry#INHABITED_LIMIT} ticks
     *  and no block of {@link BeaverForestry#SHY_OF} in it. The first thing found is returned. */
    public static BeaverForestry.Verdict box(LevelReader level,long[] columns,BlockPos keystone,Direction toward,int crest) {
        return box(level,columns,keystone,toward,defaultShape(keystone),crest);
    }
    public static BeaverForestry.Verdict box(LevelReader level,long[] columns,BlockPos keystone,Direction toward,int shape,int crest) {
        var done=new java.util.HashSet<Long>();
        var chunks=new java.util.HashSet<Long>();
        var cursor=new BlockPos.MutableBlockPos();
        int top=crest+BOX_ABOVE;
        for(long packed:columns) {
            var v=boxColumn(level,done,chunks,cursor,BlockPos.getX(packed),BlockPos.getZ(packed),BlockPos.getY(packed)+1,top);
            if(v!=null) return v;
        }
        // The dam's own columns: every cell of the arch, wings and risers included, not a straight row.
        for(var cell:DamArc.course(DamArc.DamShape.unpack(shape),DAM_WIDE,(s,w)->DamArc.OPEN)) {
            var v=boxColumn(level,done,chunks,cursor,cellX(keystone,toward,cell),cellZ(keystone,toward,cell),keystone.getY()-1,top);
            if(v!=null) return v;
        }
        return BeaverForestry.Verdict.OK;
    }
    private static BeaverForestry.Verdict boxColumn(LevelReader level,java.util.Set<Long> done,java.util.Set<Long> chunks,
            BlockPos.MutableBlockPos cursor,int x,int z,int from,int to) {
        for(int dx=-BOX_MARGIN;dx<=BOX_MARGIN;dx++) for(int dz=-BOX_MARGIN;dz<=BOX_MARGIN;dz++) {
            int cx=x+dx,cz=z+dz;
            if(!done.add(column(cx,cz))) continue;
            if(chunks.add(((long)(cx>>4)<<32)^((cz>>4)&0xffffffffL))) {
                var at=new BlockPos(cx,from,cz);
                if(guard.inhabited(level,at)>=BeaverForestry.INHABITED_LIMIT)
                    return new BeaverForestry.Verdict(BeaverForestry.Refusal.INHABITED,at);
            }
            for(int y=from;y<=to;y++) {
                if(level.getBlockState(cursor.set(cx,y,cz)).is(BeaverForestry.SHY_OF))
                    return new BeaverForestry.Verdict(BeaverForestry.Refusal.SHY_OF,cursor.immutable());
            }
        }
        return null;
    }

    /** THE HOLD. Where, if anywhere, water standing in every column of the pond from its floor to the crest would run:
     *  the first open face, described, or null where there is none. The pond's own water at the same height closes a
     *  face; so does anything the fluid engine will not enter ({@link RunningWater#passes}) -- which on 26.3 is anything
     *  solid, and is NOT a bush, a flower, a torch or air. With {@code raising}, a block of the dam line that the course
     *  at that height will be built through counts as the dam it is about to be. */
    private static String leak(LevelReader level,long[] columns,BlockPos keystone,Direction toward,DamArc.DamShape sh,int crest,boolean raising) {
        var floors=new java.util.HashMap<Long,Integer>(columns.length*2);
        for(long packed:columns) floors.put(column(BlockPos.getX(packed),BlockPos.getZ(packed)),BlockPos.getY(packed));
        var water=Blocks.WATER.defaultBlockState();
        var from=new BlockPos.MutableBlockPos();var to=new BlockPos.MutableBlockPos();
        var courses=new java.util.HashMap<Integer,java.util.Set<Long>>();
        for(long packed:columns) {
            int x=BlockPos.getX(packed),z=BlockPos.getZ(packed),floor=BlockPos.getY(packed);
            for(int y=floor+1;y<=crest;y++) {
                if(raising&&courses.computeIfAbsent(y,h->courseColumns(level,keystone,toward,sh,h)).contains(column(x,z))) {
                    // A block of the dam the course at this height will be built through is dam, not pond.
                    continue;
                }
                from.set(x,y,z);
                for(var dir:RunningWater.OUT) {
                    int tx=x+dir.getStepX(),ty=y+dir.getStepY(),tz=z+dir.getStepZ();
                    if(dir==Direction.DOWN) {
                        // Under the pond's water is the pond's water, down to the floor.
                        if(ty>floor) continue;
                    } else {
                        // The pond's own water at this height: the same body, level with this block.
                        Integer theirs=floors.get(column(tx,tz));
                        if(theirs!=null&&theirs<y) continue;
                        if(raising&&courses.computeIfAbsent(ty,h->courseColumns(level,keystone,toward,sh,h)).contains(column(tx,tz))) continue;
                    }
                    if(!level.hasChunkAt(tx,tz)) return "the pond's edge at "+x+", "+y+", "+z+" stands against an unloaded chunk";
                    var there=level.getBlockState(to.set(tx,ty,tz));
                    if(RunningWater.passes(level,from,water,dir,to,there))
                        return "water at "+x+", "+y+", "+z+" would run "+dir.getName()+" into "
                                +net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(there.getBlock());
                }
            }
        }
        return null;
    }
    private static long column(int x,int z) {return (long)x<<32^(z&0xffffffffL);}
    // ---------------------------------------------------------------- the arch in the world

    /** World x/z of a {@link DamArc.Cell} of the dam whose keystone and upstream are given. */
    public static int cellX(BlockPos keystone,Direction toward,DamArc.Cell c) {
        return DamArc.x(keystone.getX(),toward.getStepX(),toward.getStepZ(),c.s(),c.v());
    }
    public static int cellZ(BlockPos keystone,Direction toward,DamArc.Cell c) {
        return DamArc.z(keystone.getZ(),toward.getStepX(),toward.getStepZ(),c.s(),c.v());
    }
    /** The block of a cell of the course at height {@code y}. */
    public static BlockPos cellAt(BlockPos keystone,Direction toward,int y,DamArc.Cell c) {
        return new BlockPos(cellX(keystone,toward,c),y,cellZ(keystone,toward,c));
    }
    /** The classifier of the course at height {@code y}: dam stands ({@link DamArc#DAM}), a block a colony may build in
     *  is {@link DamArc#OPEN}, anything else is the bank that stops the side. With {@code loaded} a chunk not loaded is
     *  bank too (the pond never reads one). */
    public static DamArc.Classify classify(LevelReader level,BlockPos keystone,Direction toward,int y,boolean loaded) {
        return (s,v)->{
            int x=DamArc.x(keystone.getX(),toward.getStepX(),toward.getStepZ(),s,v);
            int z=DamArc.z(keystone.getZ(),toward.getStepX(),toward.getStepZ(),s,v);
            if(loaded&&!level.hasChunkAt(x,z)) return DamArc.BANK;
            var state=level.getBlockState(new BlockPos(x,y,z));
            if(state.getBlock() instanceof BeaverDamBlock) return DamArc.DAM;
            // BV-4: the dam-lodge's one mouth is a cell of the course at its own height (a dam block with a door in it).
            if(state.getBlock() instanceof BeaverLodgeEntranceBlock) return DamArc.DAM;
            // A CAP stands on the crest and is no course: where the next course goes, it is a cell still to be filled (the dam
            // block lays over it), never a bank -- read as bank it would end the course at the first cap and call it finished.
            if(state.getBlock() instanceof BeaverDamCapBlock) return DamArc.OPEN;
            return open(state)?DamArc.OPEN:DamArc.BANK;
        };
    }
    /** The columns (packed x,z) the course at height {@code y} runs across when it is finished -- the arch's own walk, out
     *  from the keystone through open water, air and dam to the first bank on each side. Empty where the keystone's own
     *  cell is bank at that height, and no course is. */
    private static java.util.Set<Long> courseColumns(LevelReader level,BlockPos keystone,Direction toward,DamArc.DamShape sh,int y) {
        var cells=DamArc.course(sh,DAM_WIDE,classify(level,keystone,toward,y,true));
        var out=new java.util.HashSet<Long>();
        if(cells!=null) for(var c:cells) out.add(column(cellX(keystone,toward,c),cellZ(keystone,toward,c)));
        return out;
    }

    /** The ground under a column, at or below the crest: the highest block that is neither air, nor water, nor
     *  anything that grows. A TREE IS NOT GROUND -- the walk goes down through logs and leaves to the soil under them
     *  -- which is what puts a standing tree INSIDE the pond rather than under it and is why R301's drowned timber
     *  works at all. {@link Integer#MIN_VALUE} where there is no floor within reach, which is a cliff or a void. */
    private static int floorOf(LevelReader level,BlockPos.MutableBlockPos cursor,int x,int z,int crest) {
        int bottom=Math.max(level.getMinY(),crest-DAM_DEEP-RAISE_MOST-4);
        for(int y=crest;y>=bottom;y--) {
            var state=level.getBlockState(cursor.set(x,y,z));
            if(drownable(state)) continue;
            return y;
        }
        return Integer.MIN_VALUE;
    }

    /** Whether the pond may put water where this block is. Air, water, and the things that grow -- grass, flowers,
     *  saplings, snow, logs and leaves. NOTHING ELSE, EVER: this predicate is the whole of R301's promise that a pond
     *  does not flood a build, because it is the only thing that is ever overwritten. */
    public static boolean drownable(BlockState state) {
        if(open(state)) return true;
        // A tree the pond is standing in is IN the pond, not under it -- and so is one it has already killed, or the
        // next plan would find the grey trunk as a floor and cut the drowned stand out of its own pond. And the raft
        // floating on it and the chips in its shallows are the pond's too: read as a floor, a raft cut its own column out
        // of the pond, and when the dam was breached the drain passed it by and left it standing wet over drained ground.
        var block=state.getBlock();
        return state.is(BlockTags.LOGS)||state.is(BlockTags.LEAVES)||block instanceof DrownedWoodBlock
                ||block instanceof BranchRaftBlock||block instanceof WoodChipsBlock;
    }

    /** Whether a colony may put a block of its OWN here -- a course of dam, a wall of lodge. Narrower than
     *  {@link #drownable} on purpose: water may stand round a tree, but a dam is never built THROUGH one. The first
     *  version asked the pond's question for both and would have laid a course of dam straight through a trunk on
     *  the bank. */
    public static boolean open(BlockState state) {
        if(state.isAir()) return true;
        // WATER ITSELF, not anything with water in it: a waterlogged lodge wall, a raft, a litter of chips all carry a
        // water fluid state, and a test on the fluid alone would let the pond pour over the colony's own works.
        if(state.is(Blocks.WATER)) return true;
        if(state.is(BlockTags.REPLACEABLE)) return true;
        // The rest of what grows on a bank or floats on a stream: every plant a tree is allowed to grow through (a bush,
        // a firefly bush, leaf litter, a tall flower) but not the leaves, which are a tree's and not the bank's, and the
        // wild plants the water itself washes away. Left as bank, any of them is a hole in the pond's side -- the fluid
        // engine washes it away and runs the pond out through it -- and a lily pad on the stream read as a bank laid a
        // course of dam on nothing and walled the pond off from its own seed column, as the world smoke found.
        if(state.is(BlockTags.REPLACEABLE_BY_TREES)&&!state.is(BlockTags.LEAVES)) return true;
        if(WILD.contains(state.getBlock())) return true;
        return state.is(BlockTags.FLOWERS)||state.is(BlockTags.SAPLINGS)||state.is(Blocks.SNOW);
    }

    /** The wild plants water washes away that are neither in {@code #replaceable_by_trees} nor flowers: what floats on a
     *  stream or grows on its bed and banks. An allow-list, as everything the pond may overwrite is: a torch, a rail, a
     *  crop or a carpet is somebody's, and the pond does not rise to it. */
    private static final java.util.Set<net.minecraft.world.level.block.Block> WILD=java.util.Set.of(
            Blocks.LILY_PAD,Blocks.BROWN_MUSHROOM,Blocks.RED_MUSHROOM,Blocks.SWEET_BERRY_BUSH,Blocks.SEA_PICKLE,Blocks.FROGSPAWN,
            Blocks.MOSS_CARPET,Blocks.PALE_MOSS_CARPET,Blocks.PINK_PETALS,Blocks.WILDFLOWERS,Blocks.SMALL_DRIPLEAF,
            Blocks.BIG_DRIPLEAF,Blocks.BIG_DRIPLEAF_STEM,Blocks.CAVE_VINES,Blocks.CAVE_VINES_PLANT,Blocks.SPORE_BLOSSOM,
            Blocks.PALE_HANGING_MOSS,Blocks.OPEN_EYEBLOSSOM,Blocks.CLOSED_EYEBLOSSOM,Blocks.KELP,Blocks.KELP_PLANT,
            Blocks.TALL_SEAGRASS,Blocks.SEAGRASS);

    /** Whether the whole of a column between its floor and the crest is water the pond may stand in. A column with
     *  something solid standing in it that is not a tree is a wall -- a house, a bridge, a cave roof, an overhang --
     *  and the pond neither enters it nor crosses it. */
    private static boolean clearColumn(LevelReader level,BlockPos.MutableBlockPos cursor,int x,int z,int floor,int crest) {
        for(int y=floor+1;y<=crest;y++) if(!drownable(level.getBlockState(cursor.set(x,y,z)))) return false;
        return true;
    }

    /** Natural ground a pond may lie on. An allow-list rather than a deny-list, and deliberately: anything this does
     *  not name -- planks, stone brick, a slab, a farmland block somebody tilled -- is somebody's, and the pond stops
     *  at it rather than lapping over it. */
    public static boolean naturalFloor(BlockState state) {
        // SUBSTRATE, not DIRT. On 26.3 {@code #dirt} is dirt, coarse dirt and rooted dirt and nothing else: grass,
        // podzol, mud and moss are tags of their own, gathered under {@code #substrate_overworld}. A rule written
        // against #dirt refuses a GRASS valley floor -- which is to say nearly every valley a beaver lives in -- and
        // the in-memory test that binds vanilla's real members is what caught it.
        if(state.is(BlockTags.SUBSTRATE_OVERWORLD)||state.is(BlockTags.SAND)||state.is(BlockTags.BASE_STONE_OVERWORLD))
            return true;
        if(state.is(BlockTags.TERRACOTTA)||state.is(BlockTags.SNOW)||state.is(BlockTags.ICE)) return true;
        if(state.is(Blocks.GRAVEL)||state.is(Blocks.CLAY)||state.is(Blocks.MUD)||state.is(Blocks.MOSS_BLOCK)) return true;
        if(state.is(Blocks.MUDDY_MANGROVE_ROOTS)||state.is(Blocks.PODZOL)||state.is(Blocks.MYCELIUM)) return true;
        // This mod's own ground, which is as natural as vanilla's and a great deal more common in the places a beaver
        // actually lives: the churned earth a bear leaves, the rich earth a beaver meadow becomes, grey river mud -- and
        // every other solid block of the mod's, which is rock, sediment and soil the generator laid (a limestone gravel
        // stream bed refused as "somebody's floor" walled a generated colony off from its own pond), except the works
        // the animals build, which are somebody's.
        if(state.is(WorldgenContent.CHURNED_EARTH)||state.is(WorldgenContent.RICH_EARTH)||state.getBlock() instanceof GreyMudBlock) return true;
        var block=state.getBlock();
        if(block instanceof BeaverDamBlock||block instanceof BeaverDamCapBlock||block instanceof BeaverLodgeBlock||block instanceof BranchRaftBlock) return false;
        return state.isSolid()&&net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(RealisticWorldgen.ID);
    }

    // ---------------------------------------------------------------- the four operations

    /** Lays the NEXT LAYER of the pond, whole: the lowest height at which any column of the plan is not yet full, over
     *  every column of it in one go, drowning any tree it closes over. Returns how many blocks it laid; zero means the
     *  pond is full, or the plan does not hold and nothing may be laid. Never a column at a time: a column standing full
     *  beside an empty one is water beside air, and the game runs it. */
    public static int fill(LevelAccessor level,Plan plan) {
        if(!plan.holds()||!mayBuild(level)) return 0;
        // A pond is standing water (RL-14b, 3.3.4): its columns are not river from the first step of water, and again at
        // every later step, so a restart or an overlap that cleared one is healed.
        StandingWater.add(level,plan.columns());
        int lowest=plan.crest();
        for(long packed:plan.columns()) lowest=Math.min(lowest,BlockPos.getY(packed)+1);
        var water=Blocks.WATER.defaultBlockState();
        for(int y=lowest;y<=plan.crest();y++) {
            var todo=new ArrayList<BlockPos>();
            for(long packed:plan.columns()) {
                int x=BlockPos.getX(packed),z=BlockPos.getZ(packed),floor=BlockPos.getY(packed);
                if(y<=floor) continue;
                var at=new BlockPos(x,y,z);
                var state=level.getBlockState(at);
                // Standing water is left alone -- and so is whatever already stands in it, seagrass, kelp, a waterlogged
                // trunk, which is water at this height already and a pond's own life; FLOWING water is not, because a
                // pond is a level surface and a stream running down through it would read as a hole in it.
                if(state.getFluidState().isSourceOfType(net.minecraft.world.level.material.Fluids.WATER)
                        ||state.hasProperty(BlockStateProperties.WATERLOGGED)&&state.getValue(BlockStateProperties.WATERLOGGED)) continue;
                // Something that is not the pond's to drown has come into it since the plan was walked: lay nothing.
                if(!drownable(state)) return 0;
                todo.add(at);
            }
            if(todo.isEmpty()) continue;
            for(var at:todo) {
                var state=level.getBlockState(at);
                if(state.is(BlockTags.LOGS)) drown(level,at,y);
                // A drowned trunk, a raft, a litter of chips: the water comes up round it, and it keeps standing in it.
                else if(state.hasProperty(BlockStateProperties.WATERLOGGED))
                    level.setBlock(at,state.setValue(BlockStateProperties.WATERLOGGED,true),Block.UPDATE_ALL);
                else level.setBlock(at,water,Block.UPDATE_ALL);
            }
            return todo.size();
        }
        return 0;
    }

    private static final java.util.Set<Long> SEEDED=java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** A FILM OF DUCKWEED ON A NEW POND (RL-11). Called when the pond is full: once in three ponds, 3 to 6 blocks of duckweed
     *  at shelter class 3 sit on the quietest edge of the water, since a pond is standing water and a still, sheltered
     *  edge is where a film would take. Which ponds and how many is a function of the keystone, so a restart never rolls
     *  again, and a pond that already carries duckweed is left alone. Returns how many blocks it laid. */
    public static int seedDuckweed(LevelAccessor level,Plan plan,BlockPos keystone) {
        if(!plan.holds()||plan.size()==0||!mayBuild(level)||!SEEDED.add(keystone.asLong())) return 0;
        if(!DuckweedLife.pondSeeded(keystone.asLong())) return 0;
        int y=plan.crest()+1;
        var film=WorldgenContent.DUCKWEED.defaultBlockState().setValue(DuckweedBlock.SHELTER,3);
        var edge=DuckweedLife.quietestEdge(plan.columns(),keystone.asLong(),packed->{
            var v=RiverFlow.velocity(level,new BlockPos(BlockPos.getX(packed),plan.crest(),BlockPos.getZ(packed)));
            return v==null?0:Math.hypot(v.x,v.z);
        },plan.size());
        int want=DuckweedLife.pondSeedCount(keystone.asLong()),laid=0;
        var cursor=new BlockPos.MutableBlockPos();
        for(var column:edge) {
            if(laid>=want) break;
            var at=cursor.set(column.getX(),y,column.getZ()).immutable();
            if(level.getBlockState(at).getBlock() instanceof DuckweedBlock) return 0;
            if(!level.getBlockState(at).isAir()||!level.getFluidState(at.below()).isSourceOfType(net.minecraft.world.level.material.Fluids.WATER)) continue;
            if(!film.canSurvive(level,at)) continue;
            level.setBlock(at,film,Block.UPDATE_ALL);
            laid++;
        }
        return laid;
    }

    /** Takes the pond off, everything above {@code downTo}, all at once and highest first: what a broken dam does and
     *  what an abandoned one does; the only difference is what drives it. A waterlogged block above the gap -- the
     *  drowned timber, a raft, a litter of chips -- is left standing dry. Then {@link #settle}. Returns how many blocks
     *  it changed. */
    public static int drain(LevelAccessor level,Plan plan,int downTo) {
        int taken=0;
        var air=Blocks.AIR.defaultBlockState();
        var model=org.realisticworldgen.fabric.mob.MobSpawns.planet(level);
        for(int y=plan.crest();y>downTo;y--) {
            for(long packed:plan.columns()) {
                int x=BlockPos.getX(packed),z=BlockPos.getZ(packed),floor=BlockPos.getY(packed);
                if(y<=floor) continue;
                // The stream the pond was built on, and any lake it flooded, stay: only the pond's own water goes. The
                // world smoke found what draining it costs: MEDIUM's pond took the stream's own water from under its next
                // tread up, and the tread fell into the hole -- 419 blocks running forty ticks after the breach.
                if(y<=generated(model,x,z)) continue;
                var at=new BlockPos(x,y,z);
                var state=level.getBlockState(at);
                if(state.is(Blocks.WATER)) {level.setBlock(at,air,Block.UPDATE_ALL);taken++;continue;}
                // The drowned timber is left standing -- it is the mark -- but it is left standing DRY, and so is
                // anything else the pond had waterlogged.
                if(state.hasProperty(BlockStateProperties.WATERLOGGED)&&state.getValue(BlockStateProperties.WATERLOGGED)) {
                    level.setBlock(at,state.setValue(BlockStateProperties.WATERLOGGED,false),Block.UPDATE_ALL);
                    taken++;
                }
            }
        }
        // What a breach and a failed dam both end in: the columns this drain emptied are the river's again (RL-14b).
        StandingWater.remove(level,plan.columns(),downTo);
        return taken+settle(level,plan,downTo,model);
    }

    /** The top block of water the GENERATOR laid in a column -- the stream a pond was built on, a lake it flooded --
     *  which a drain leaves standing: the generator's own rule, floor({@code water}) over the bed, with a falling sheet
     *  over the river's surface left to the fall that feeds it. MIN_VALUE where it laid none, or with no planet. */
    static int generated(org.realisticworldgen.planet.PlanetModel model,int x,int z) {
        if(model==null) return Integer.MIN_VALUE;
        var s=model.column(x,z);
        if(!Double.isFinite(s.water())) return Integer.MIN_VALUE;
        double top=Double.isFinite(s.fallingWater())&&Double.isFinite(s.riverWater())?Math.min(s.water(),s.riverWater()):s.water();
        int y=(int)Math.floor(top);
        return y<=(int)Math.floor(s.height())?Integer.MIN_VALUE:y;
    }

    /** AFTER A DRAIN, NOTHING THAT RUNS. Over the pond's columns and the ring round them, above {@code downTo}: any
     *  water the game would run -- a block of it with a face open, or water that is not a source -- is taken off, and
     *  any waterlogged block that would run is left dry, until none would. That catches the water the basin's walk
     *  never stood in: the raft moored against the lodge, the chips on the bank, a pocket left in a column. A
     *  waterlogged FULL block (the lodge's walls, the drowned timber) never runs -- a full box closes every face -- and
     *  is left as it is. Returns how many blocks it changed. */
    static int settle(LevelAccessor level,Plan plan,int downTo,org.realisticworldgen.planet.PlanetModel model) {
        if(plan.size()==0) return 0;
        var near=new java.util.LinkedHashSet<Long>();var own=new java.util.HashSet<Long>();
        for(long packed:plan.columns()) {
            int x=BlockPos.getX(packed),z=BlockPos.getZ(packed);
            own.add(column(x,z));
            for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) near.add(column(x+dx,z+dz));
        }
        int changed=0;
        var at=new BlockPos.MutableBlockPos();
        for(int pass=0;pass<8;pass++) {
            int before=changed;
            for(long c:near) {
                int x=(int)(c>>32),z=(int)c;
                if(!level.hasChunkAt(x,z)) continue;
                for(int y=plan.crest();y>downTo;y--) {
                    var state=level.getBlockState(at.set(x,y,z));
                    var fluid=state.getFluidState();
                    if(!fluid.is(FluidTags.WATER)) continue;
                    boolean runs=!fluid.isSource();
                    for(var dir:RunningWater.OUT) if(!runs&&RunningWater.passes(level,at,state,dir)) runs=true;
                    if(!runs) continue;
                    // Plain water is the pond's only in the pond's own columns; beside them it is somebody else's (the
                    // stream running in over the bank), and only what the pond waterlogged is left dry there.
                    if(state.is(Blocks.WATER)) {
                        if(!own.contains(c)||y<=generated(model,x,z)) continue;
                        level.setBlock(at.immutable(),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
                    }
                    else if(state.hasProperty(BlockStateProperties.WATERLOGGED))
                        level.setBlock(at.immutable(),state.setValue(BlockStateProperties.WATERLOGGED,false),Block.UPDATE_ALL);
                    else continue;
                    changed++;
                }
            }
            if(changed==before) break;
        }
        return changed;
    }

    /** THE BEAVER MEADOW (R301's last clause). Once the water is off it, the bed of a beaver pond is years of silt and
     *  leaf litter, and it is the richest ground in the valley -- so the floor of every column the pond covered
     *  becomes {@link WorldgenContent#RICH_EARTH}, with the wettest of it left as grey river mud.
     *
     *  This is the mark R301 says a colony leaves behind, and it is worth having for its own sake (R302): a flat,
     *  open, rich-soiled clearing in a wood, made by an animal, that a player can farm. Returns how many blocks it
     *  laid, so the caller can step it. */
    public static int meadow(LevelAccessor level,Plan plan,int most,net.minecraft.util.RandomSource random) {
        if(!mayBuild(level)) return 0;
        int laid=0;
        var cursor=new BlockPos.MutableBlockPos();
        var rich=WorldgenContent.RICH_EARTH.defaultBlockState();
        for(long packed:plan.columns()) {
            int x=BlockPos.getX(packed),z=BlockPos.getZ(packed),floor=BlockPos.getY(packed);
            var pos=cursor.set(x,floor,z).immutable();
            var state=level.getBlockState(pos);
            if(state.is(WorldgenContent.RICH_EARTH)) continue;
            if(!naturalFloor(state)) continue;
            // The deepest part of the pond stays wet: the meadow is a WET meadow and its middle is mud.
            boolean deep=plan.crest()-floor>=RAISE_MOST&&random.nextInt(3)==0;
            level.setBlock(pos,deep?Blocks.MUD.defaultBlockState():rich,Block.UPDATE_ALL);
            if(++laid>=most) return laid;
        }
        return laid;
    }

    /** ONE TREE, DROWNED. Called the moment the water closes over a trunk: the log itself and every log above it, to
     *  the top of the tree, become {@link StreamLife#DROWNED_WOOD}, and the leaves that hung on them are stripped. It
     *  is wet to {@code wetTo} -- the layer the pond has reached -- and dry over it; {@link #fill} wets the rest of it
     *  as the layers come up.
     *
     *  The whole trunk goes, not just the drowned part, because that is what drowning a tree does -- the roots are
     *  under water and the crown dies -- and because the standing grey timber ABOVE the waterline is the half a
     *  player sees from across the valley. */
    public static void drown(LevelAccessor level,BlockPos log,int wetTo) {
        if(!mayBuild(level)) return;
        var cursor=new BlockPos.MutableBlockPos();
        for(int up=0;up<TRUNK_UP;up++) {
            var at=log.above(up);
            var state=level.getBlockState(at);
            if(!state.is(BlockTags.LOGS)) break;
            var axis=state.hasProperty(BlockStateProperties.AXIS)?state.getValue(BlockStateProperties.AXIS)
                    :Direction.Axis.Y;
            // Wet to the water and dry over it: the part of the trunk standing in the pond is IN the pond.
            boolean wet=at.getY()<=wetTo;
            level.setBlock(at,StreamLife.DROWNED_WOOD.defaultBlockState()
                    .setValue(RotatedPillarBlock.AXIS,axis)
                    .setValue(BlockStateProperties.WATERLOGGED,wet),Block.UPDATE_ALL);
            for(int dx=-STRIP;dx<=STRIP;dx++) for(int dz=-STRIP;dz<=STRIP;dz++) for(int dy=-1;dy<=STRIP;dy++) {
                var leaf=cursor.set(at.getX()+dx,at.getY()+dy,at.getZ()+dz);
                if(!level.getBlockState(leaf).is(BlockTags.LEAVES)) continue;
                // A leaf the pond stands against is not taken out from under it (RunningWater#clear).
                RunningWater.clear(level,leaf.immutable(),Block.UPDATE_ALL);
            }
        }
    }

    // ---------------------------------------------------------------- choosing a place to dam

    /** R301's "a channel NARROW AND SHALLOW ENOUGH TO HOLD", asked of the world rather than of the planet model,
     *  because a beaver stands on a bank and looks at a stream.
     *
     *  A site is a bed block with water over it, whose channel -- measured left and right along the line the dam would
     *  run -- is no wider than {@link #DAM_WIDE} and no deeper than {@link #DAM_DEEP}, with real bank at both ends.
     *  The dam runs ACROSS the flow, so the line is the axis with bank on it and {@code toward} is the axis without.
     *
     *  Returns the line's length in blocks, or 0 if this is not a place a dam holds. */
    public static int channel(LevelReader level,BlockPos bed,Direction along) {
        var cursor=new BlockPos.MutableBlockPos();
        int y=bed.getY();
        if(!level.getFluidState(bed.above()).is(FluidTags.WATER)) return 0;
        int span=1;
        for(var way:new Direction[]{along,along.getOpposite()}) {
            int reach=0;
            for(int step=1;step<=DAM_WIDE;step++) {
                int x=bed.getX()+way.getStepX()*step,z=bed.getZ()+way.getStepZ()*step;
                // Bank: ground standing at or above the water's own surface. The dam ends here.
                if(!open(level.getBlockState(cursor.set(x,y+1,z)))) break;
                if(!level.getFluidState(cursor.set(x,y+1,z)).is(FluidTags.WATER)
                        &&!level.getBlockState(cursor.set(x,y+1,z)).isAir()) break;
                if(!level.getBlockState(cursor.set(x,y,z)).isSolid()) {
                    // Deeper than the bed the beaver is standing on: only so much of that is dammable.
                    int down=0;
                    while(down<DAM_DEEP&&!level.getBlockState(cursor.set(x,y-down,z)).isSolid()) down++;
                    if(down>=DAM_DEEP) return 0;
                }
                reach++;
            }
            if(reach>=DAM_WIDE) return 0;   // no bank within reach: this is a river, not a channel
            span+=reach;
        }
        return span;
    }

    /** The two horizontal axes, so a caller can try a dam line both ways round without spelling them out. */
    public static final List<Direction> LINES=List.of(Direction.EAST,Direction.SOUTH);
}
