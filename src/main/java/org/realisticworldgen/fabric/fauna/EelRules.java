package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** SMALL FAUNA 2.12 (SF-12). The eel's rules as plain functions of numbers and a block reader, so a test reads each one
 *  without an entity: the hours it keeps, where it buries itself by day, which nights it crosses land, and the one search
 *  that finds another water body to cross to.
 *
 *  <h2>Where it hides (DAY)</h2>
 *  {@link #hideAt}: the water cell over a SOFT bed (sand, gravel, mud, clay, dirt), where it buries itself with only the head
 *  out, or under a ROOF (a sturdy block one or two cells over it, over a sturdy bed), a stone it lies beneath. {@link #findHide}
 *  looks for the nearest such cell within {@link #HIDE_RADIUS}; the eel asks it at most once every {@link #HIDE_SCAN_EVERY}
 *  ticks and only by day (about a thousand block reads).
 *
 *  <h2>Where it crosses (a rainy night)</h2>
 *  {@link #crossesTonight}: one night in three, per eel, a fixed hash of the eel and the day number, so a restart does not
 *  change who goes. {@link #plan} is the search the design calls an A* over the top surface; every step costs the same, so
 *  it is a breadth-first search with a step limit of {@link #CROSS_STEPS}: from the eel's water column over the top surface
 *  (grass, dirt, mud, moss, podzol), at most one block up or down a step, to a water column that is NOT part of the water it
 *  started in (the flood of joined water columns in the window). It answers the whole path or null (no path: the eel stays in the
 *  water). The search runs
 *  at most once every {@link #CROSS_RETRY} ticks per eel, on a rainy night, about 2 400 columns read at the very worst. */
public final class EelRules {
    private EelRules() {}

    /** How hard the river pushes it: a bed animal, .05 like the crayfish and the catfish (design 2.2). */
    public static final double COUPLING=.05D;
    /** Hitbox (design 2.1: .9 x .2, 22 texels, 1.7 cods long). Its girth for the food web's size gate is .45 (FoodWeb). */
    public static final float WIDTH=.9F,HEIGHT=.2F;

    // ---------------------------------------------------------------- hours

    /** Night is the clock's dusk to dawn, the stock's own rule (12300 to 23850 of a 24000 day). */
    public static boolean night(long clock) {return SmallFaunaStock.Rules.night(clock);}
    /** The number of the day a clock reading falls in (a night is inside one such day, never across a midnight of the clock). */
    public static long dayIndex(long clock) {return Math.floorDiv(clock,24000L);}

    // ---------------------------------------------------------------- burying

    /** Ticks from afloat to buried (counted up), and how fast it comes up (counts a tick). */
    public static final int BURY_TICKS=40,UNBURY_STEP=3;
    /** How far (blocks, a disc) it looks for a place to hide, how often (ticks), and how far over and under its own height it reads each column. */
    public static final int HIDE_RADIUS=6,HIDE_SCAN_EVERY=200,HIDE_UP=2,HIDE_DOWN=4;

    /** A bed it can bury itself in: sand, gravel, mud, clay, dirt. */
    public static boolean softBed(BlockState state) {
        return state.is(Blocks.SAND)||state.is(Blocks.RED_SAND)||state.is(Blocks.GRAVEL)||state.is(Blocks.MUD)||state.is(Blocks.CLAY)
                ||state.is(Blocks.DIRT)||state.is(Blocks.COARSE_DIRT)||state.is(Blocks.ROOTED_DIRT)||state.is(Blocks.PACKED_MUD)
                ||state.is(Blocks.MUDDY_MANGROVE_ROOTS);
    }
    private static boolean water(LevelReader level,BlockPos pos) {return level.getFluidState(pos).is(FluidTags.WATER);}
    /** A stone (any sturdy block) one or two cells over the water cell {@code cell}, with water between and a sturdy bed under. */
    public static boolean roofed(LevelReader level,BlockPos cell) {
        var below=cell.below();
        if(!level.getBlockState(below).isFaceSturdy(level,below,Direction.UP)) return false;
        for(int up=1;up<=2;up++) {
            var m=cell.above(up);
            var state=level.getBlockState(m);
            if(!state.getFluidState().isEmpty()) continue;
            return state.isFaceSturdy(level,m,Direction.DOWN);
        }
        return false;
    }
    /** Whether the water cell {@code cell} is a place to hide: water, over a soft bed or under a roof. */
    public static boolean hideAt(LevelReader level,BlockPos cell) {
        // A buried eel needs access to the bed, even in a waterlogged cell.
        var state=level.getBlockState(cell);
        if(!state.getFluidState().is(FluidTags.WATER)||!state.getCollisionShape(EmptyBlockGetter.INSTANCE,cell).isEmpty()) return false;
        return softBed(level.getBlockState(cell.below()))||roofed(level,cell);
    }
    /** A place to hide: the water cell and whether it is a roof (a refuge) rather than a bed to bury in. */
    public record Hide(BlockPos pos,boolean refuge) {}

    /** The nearest hiding place within {@link #HIDE_RADIUS} blocks (a disc) of {@code from}: for each column the first cell, from
     *  {@link #HIDE_UP} over {@code from}'s height down to {@link #HIDE_DOWN} under it, where {@link #hideAt} holds (a roof is
     *  found this way, from the side, which a read from above could not); ties go to the soft bed. Unloaded columns are skipped.
     *  Null when there is none. About 680 cells, each a few block reads, once in {@link #HIDE_SCAN_EVERY} ticks. */
    public static Hide findHide(LevelReader level,BlockPos from) {
        Hide best=null;
        double bestD=Double.MAX_VALUE;
        int r=HIDE_RADIUS;
        var m=new BlockPos.MutableBlockPos();
        for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
            double d=dx*dx+dz*dz;
            if(d>r*r||d>bestD) continue;
            int x=from.getX()+dx,z=from.getZ()+dz;
            if(!level.hasChunkAt(m.set(x,from.getY(),z))) continue;
            for(int y=from.getY()+HIDE_UP;y>=from.getY()-HIDE_DOWN;y--) {
                var cell=new BlockPos(x,y,z);
                if(!hideAt(level,cell)) continue;
                boolean refuge=!softBed(level.getBlockState(cell.below()));
                if(d<bestD||best!=null&&d==bestD&&best.refuge()&&!refuge) {bestD=d;best=new Hide(cell,refuge);}
                break;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- crossing

    /** The longest path (steps) a crossing may have, how often it is asked whether to cross, and how long a failed search rests
     *  (ticks) before the next one. */
    public static final int CROSS_STEPS=24,CROSS_RETRY=1200,CROSS_CHECK_EVERY=100;
    /** Blocks a tick on land; a slither's sound and wet trail every this many ticks; a trail is this many drops. */
    public static final double CROSS_SPEED=.12D;
    public static final int SLITHER_EVERY=30,TRAIL_DROPS=2;
    /** The air it keeps after the rain: it only drowns once the rain has stopped this long (ticks). */
    public static final int AIR_GRACE=1200;

    /** Return the top water cell for a crossing, or null if dry or sheltered. The motion-blocking heightmap
     *  includes fluids, so both vanilla and planet weather see rain only above the water. */
    static BlockPos rainySurface(LevelReader level,BlockPos at,Predicate<BlockPos> rain) {
        var top=at.mutable();
        for(int i=0;i<24&&water(level,top.above());i++) top.move(Direction.UP);
        return rain.test(top.above())?top.immutable():null;
    }

    /** Whether this eel crosses on this night: one in three, from a fixed hash of the eel and the day (a rainy night is
     *  still needed; this is only the roll). */
    public static boolean crossesTonight(long eelBits,long day) {
        long h=eelBits^(day*0x9E3779B97F4A7C15L);
        h^=h>>>33;h*=0xff51afd7ed558ccdL;h^=h>>>33;h*=0xc4ceb9fe1a85ec53L;h^=h>>>33;
        return Math.floorMod(h,3L)==0;
    }
    /** Whether an eel on land keeps its air: it is crossing and rain fell within {@link #AIR_GRACE} ticks. */
    public static boolean keepsAir(boolean crossing,long ticksSinceRain) {return crossing&&ticksSinceRain<=AIR_GRACE;}

    /** What a column is for walking and swimming over: water (its surface), ground it can slither over, or neither. */
    public enum Kind {WATER,LAND,BLOCKED}
    /** The top of the world as the search sees it: a column's kind and its standing level (a water column's surface, the top
     *  of the ground block of a land column), both whole numbers. */
    public interface Surface {
        Kind kind(int x,int z);
        int level(int x,int z);
    }
    /** One step of a crossing path: the column, its standing level and its kind. */
    public record Step(int x,int z,int level,Kind kind) {
        public BlockPos pos() {return new BlockPos(x,level,z);}
    }

    /** Ground an eel slithers over (design 2.12): grass, dirt, mud, moss, podzol (and the coarse and rooted kinds of dirt). */
    public static boolean walkable(BlockState ground) {
        return ground.is(Blocks.GRASS_BLOCK)||ground.is(Blocks.DIRT)||ground.is(Blocks.COARSE_DIRT)||ground.is(Blocks.ROOTED_DIRT)
                ||ground.is(Blocks.MUD)||ground.is(Blocks.MOSS_BLOCK)||ground.is(Blocks.PODZOL);
    }

    /** The surface of a real level round a centre height: each column read once (about eight cells), never an unloaded chunk. */
    public static final class LevelSurface implements Surface {
        private static final int ABOVE=3,BELOW=4;
        private final LevelReader level;
        private final int top;
        private final Map<Long,int[]> memo=new HashMap<>();
        /** Columns read so far (a test bounds it). */
        public int columns;
        public LevelSurface(LevelReader level,int centerY) {this.level=level;this.top=centerY+ABOVE;}
        private int[] read(int x,int z) {
            long key=((long)x<<32)^(z&0xFFFFFFFFL);
            var known=memo.get(key);
            if(known!=null) return known;
            columns++;
            int[] out={Kind.BLOCKED.ordinal(),0};
            var m=new BlockPos.MutableBlockPos(x,top,z);
            if(level.hasChunkAt(m)) {
                for(int y=top;y>=top-ABOVE-BELOW;y--) {
                    m.set(x,y,z);
                    var state=level.getBlockState(m);
                    var fluid=state.getFluidState();
                    if(fluid.is(FluidTags.WATER)) {
                        // Wet roots can seal a pond. A bottom slab can still leave room to swim above it.
                        var shape=state.getCollisionShape(EmptyBlockGetter.INSTANCE,m);
                        if(shape.isEmpty()||shape.max(Direction.Axis.Y)+HEIGHT<=fluid.getOwnHeight()) {
                            out[0]=Kind.WATER.ordinal();out[1]=y+1;
                        }
                        break;
                    }
                    if(!state.getCollisionShape(level,m).isEmpty()) {
                        var over=m.above();
                        boolean room=level.getBlockState(over).getCollisionShape(level,over).isEmpty()&&!water(level,over);
                        if(walkable(state)&&room) {out[0]=Kind.LAND.ordinal();out[1]=y+1;}
                        break;
                    }
                }
            }
            memo.put(key,out);
            return out;
        }
        @Override public Kind kind(int x,int z) {return Kind.values()[read(x,z)[0]];}
        @Override public int level(int x,int z) {return read(x,z)[1];}
    }

    private static final int[][] DIRS={{1,0},{-1,0},{0,1},{0,-1}};

    /** THE CROSSING SEARCH. From the column {@code (sx,sz)} (water, or land when {@code fromLand}: an eel already out of the
     *  water looks for the nearest water) to a water column that is NOT part of the water it started in, in at most
     *  {@link #CROSS_STEPS} steps, one block up or down a step at most, never over a blocked column. "The water it started in" is
     *  the flood of water columns joined to the start (a block up or down at most) inside the search window, so the eel's own pond
     *  is never the goal and the walk always has land in it. Breadth first, so the path found is the shortest; returns the steps
     *  after the start, or null. */
    public static List<Step> plan(Surface surface,int sx,int sz,boolean fromLand) {
        // A wet root above the swimmer can seal the start. Never use a blocked column's default height.
        if(!fromLand&&surface.kind(sx,sz)!=Kind.WATER) return null;
        int r=CROSS_STEPS,side=2*r+1;
        boolean[] own=new boolean[side*side];
        int start=at(0,0,r,side);
        if(!fromLand) flood(surface,sx,sz,own,r,side);
        int[] parent=new int[side*side];
        java.util.Arrays.fill(parent,-2);
        parent[start]=-1;
        var queue=new ArrayDeque<int[]>();
        queue.add(new int[]{0,0,0});
        while(!queue.isEmpty()) {
            var cur=queue.poll();
            if(cur[2]>=CROSS_STEPS) continue;
            int curLevel=surface.level(sx+cur[0],sz+cur[1]);
            for(var dir:DIRS) {
                int dx=cur[0]+dir[0],dz=cur[1]+dir[1];
                if(Math.abs(dx)>r||Math.abs(dz)>r) continue;
                int idx=at(dx,dz,r,side);
                if(parent[idx]!=-2) continue;
                int nx=sx+dx,nz=sz+dz;
                var kind=surface.kind(nx,nz);
                if(kind==Kind.BLOCKED||Math.abs(surface.level(nx,nz)-curLevel)>1) continue;
                parent[idx]=at(cur[0],cur[1],r,side);
                if(kind==Kind.WATER&&!own[idx]) return path(surface,parent,idx,sx,sz,r,side);
                queue.add(new int[]{dx,dz,cur[2]+1});
            }
        }
        return null;
    }
    /** Marks the water columns joined to the start's (inside the window, a block up or down at most between neighbours). */
    private static void flood(Surface surface,int sx,int sz,boolean[] own,int r,int side) {
        if(surface.kind(sx,sz)!=Kind.WATER) return;
        var queue=new ArrayDeque<int[]>();
        own[at(0,0,r,side)]=true;
        queue.add(new int[]{0,0});
        while(!queue.isEmpty()) {
            var cur=queue.poll();
            int curLevel=surface.level(sx+cur[0],sz+cur[1]);
            for(var dir:DIRS) {
                int dx=cur[0]+dir[0],dz=cur[1]+dir[1];
                if(Math.abs(dx)>r||Math.abs(dz)>r||own[at(dx,dz,r,side)]) continue;
                if(surface.kind(sx+dx,sz+dz)!=Kind.WATER||Math.abs(surface.level(sx+dx,sz+dz)-curLevel)>1) continue;
                own[at(dx,dz,r,side)]=true;
                queue.add(new int[]{dx,dz});
            }
        }
    }
    private static int at(int dx,int dz,int r,int side) {return (dx+r)*side+(dz+r);}
    private static List<Step> path(Surface surface,int[] parent,int goal,int sx,int sz,int r,int side) {
        var out=new ArrayList<Step>();
        for(int cell=goal;cell>=0&&parent[cell]!=-1;cell=parent[cell]) {
            int x=sx+cell/side-r,z=sz+cell%side-r;
            out.add(new Step(x,z,surface.level(x,z),surface.kind(x,z)));
        }
        Collections.reverse(out);
        return out;
    }
}
