package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Predicate;

/** R300, R366. A herd that moves along THE SAME ROUTE between THE SAME GROUNDS, so that a player who finds a route
 *  meets them again.
 *
 *  That last clause is the whole requirement and it is a requirement about MEMORY, not about movement. Any animal can
 *  be made to wander a long way; what R300 asks for is that the wandering be the same wandering next week, and the same
 *  for every animal of that country, so a player can learn a place and come back to it. So the route is not stored, not
 *  chosen and not remembered: it is COMPUTED, from the world's seed and the block the herd is standing on, and it comes
 *  out the same for every reindeer in that country, on every visit, for ever, at the cost of a hash.
 *
 *  <ul>
 *  <li>The country is cut into {@link #RANGE} squares. A square is one herd's range.</li>
 *  <li>Its two GROUNDS are hashed out of the seed and the square: a bearing and a length, giving two anchors either
 *      side of the square's middle, {@link #REACH_MIN} to {@link #REACH_MAX} blocks apart.</li>
 *  <li>Every animal in that square walks between those two anchors, in short hops along the line between them, feeding
 *      as it goes, and dwells a while at each end before turning round.</li>
 *  </ul>
 *
 *  THERE IS NO CALENDAR IN IT, and that is deliberate. R300 calls the two ends "wintering and summering grounds", and
 *  the obvious reading is a date that flips the herd from one to the other. That reading makes the animal EMPTY for
 *  most of a year -- a player on a route out of season finds nothing and has no way of knowing whether he is in the
 *  wrong place or the wrong month -- and the same reading was just taken out of the salmon for the same reason. So the
 *  herd is always somewhere on its route, always going one way or the other, and the grounds are the ends of it rather
 *  than two states of the world. A player who walks the corridor meets reindeer; a player who sits at a ground meets
 *  them when they come. Both of those are findable, and a date is not.
 *
 *  Cheap by construction: the route is arithmetic, the walk is vanilla pathing over {@link #HOP} blocks at a time, and
 *  nothing here reads a chunk except the one heightmap column a hop aims at. */
public class MigrateRouteGoal extends Goal {
    /** How big one herd's range is, in blocks. Large enough that two neighbouring ranges are a day's walk apart and a
     *  player can hold one in his head; small enough that a route fits inside terrain he can learn. */
    public static final int RANGE=768;
    /** How far apart the two grounds of a route are. */
    public static final int REACH_MIN=420,REACH_MAX=900;
    /** How far the herd walks in one hop. Short, because a path a thousand blocks long is a thousand blocks of
     *  pathfinding and this animal is supposed to cost nothing. */
    public static final int HOP=22;
    /** How near a ground counts as arrived, and how long the herd stays there before it turns round. Twenty to forty
     *  minutes of real time: long enough that a ground is a place a player finds animals standing about in, rather than
     *  a cone they touch and leave. */
    public static final int ARRIVED=26,DWELL_MIN=24000,DWELL_MAX=48000;
    /** How long the goal rests between hops, so the herd drifts and grazes rather than route-marching. */
    public static final int PAUSE_MIN=60,PAUSE_MAX=260;

    /** BIG FAUNA BF-B5. The size of a herd's route, so a smaller animal can walk a shorter one by the same law. {@link #TUNDRA} is the
     *  reindeer's (the constants above, unchanged); a goal built without a route is the reindeer's. */
    public record Route(int range,int reachMin,int reachMax,int hop,int arrived,int dwellMin,int dwellMax) {
        public static final Route TUNDRA=new Route(RANGE,REACH_MIN,REACH_MAX,HOP,ARRIVED,DWELL_MIN,DWELL_MAX);
        /** LF2-B3. The wildebeest's: squares of 512 blocks, the two grounds 160 to 320 apart, a hop of 24, arrived within 16, and 2.5 to 7.5 minutes at a
         *  ground (the herd is always somewhere on its route: no calendar, as the reindeer's and the saiga's). */
        public static final Route SAVANNA=new Route(512,160,320,24,16,3000,9000);
    }

    /** BIG FAUNA BF-B5. Spreading a herd over the hop's end: each look is centred a little off the aimed point (at most {@code SPREAD_JITTER}
     *  blocks each way), looks {@code SPREAD_NEAR} round that centre and up and down {@code SPREAD_DY}; at most {@code SPREAD_TRIES} looks. */
    public static final int SPREAD_JITTER=4,SPREAD_NEAR=3,SPREAD_DY=3,SPREAD_TRIES=3;

    private final PathfinderMob mob;
    private final double speed;
    private final Route shape;
    /** BF-B5: the claim kind a hop's end cell is held under (0 = not spread: the reindeer's own hop), how many animals one cell takes, the cell held. */
    private byte spreadKind;
    private int spreadCapacity=1;
    private BlockPos held;

    /** Which end of the route this animal is walking toward: false the first ground, true the second. */
    private boolean outbound;
    private int dwell,pause;
    private long range=Long.MIN_VALUE;
    private int aX,aZ,bX,bZ;

    public MigrateRouteGoal(PathfinderMob mob,double speed) {this(mob,speed,Route.TUNDRA);}
    public MigrateRouteGoal(PathfinderMob mob,double speed,Route shape) {
        this.mob=mob;this.speed=speed;this.shape=shape;
        setFlags(EnumSet.of(Flag.MOVE));
    }
    /** BF-B5. Opt in to ending each hop on a CLAIMED cell near the aimed point ({@link #hopCell}) instead of on the aimed point itself,
     *  so a herd that hops together lands spread over the ground and no two animals stand on one block (the reindeer does not opt in). */
    public MigrateRouteGoal spreading(byte kind,int capacity) {spreadKind=kind;spreadCapacity=capacity;return this;}

    /** Where this animal is going, for anything that wants to draw or test a route. */
    public BlockPos ground(boolean second) {return new BlockPos(second?bX:aX,0,second?bZ:aZ);}
    /** Whether the herd is standing on a ground rather than walking between them. */
    public boolean atGround() {return dwell>0;}

    @Override public boolean canUse() {
        if(!(mob.level() instanceof ServerLevel level)) return false;
        if(dwell>0) {dwell--;return false;}
        if(pause>0) {pause--;return false;}
        if(!mob.getNavigation().isDone()) return false;
        route(level);
        return true;
    }
    @Override public boolean canContinueToUse() {return !mob.getNavigation().isDone();}
    @Override public boolean requiresUpdateEveryTick() {return false;}

    /** A species can handle a river before the ordinary dry hop picks its endpoint. */
    protected boolean interceptHop(ServerLevel level,int x,int z) {return false;}

    @Override public void start() {
        if(!(mob.level() instanceof ServerLevel level)) return;
        int toX=outbound?bX:aX,toZ=outbound?bZ:aZ;
        double dx=toX-mob.getX(),dz=toZ-mob.getZ();
        double away=Math.sqrt(dx*dx+dz*dz);
        if(away<shape.arrived()) {
            // Arrived. It stands on this ground for a long while -- feeding, drifting, being found -- and then walks
            // back the way it came.
            outbound=!outbound;
            dwell=shape.dwellMin()+mob.getRandom().nextInt(shape.dwellMax()-shape.dwellMin());
            return;
        }
        // One hop along the line, with a wobble across it so a herd walks a corridor rather than a surveyor's chord.
        double step=Math.min(shape.hop(),away);
        double acrossX=-dz/away,acrossZ=dx/away;
        double wander=(mob.getRandom().nextDouble()-.5)*shape.hop()*.7;
        int goX=Mth.floor(mob.getX()+dx/away*step+acrossX*wander);
        int goZ=Mth.floor(mob.getZ()+dz/away*step+acrossZ*wander);
        if(interceptHop(level,goX,goZ)) return;
        int goY=org.realisticworldgen.fabric.Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,goX,goZ);
        if(spreadKind!=0) {
            var cell=hopCell(new Spots.LevelEnv(level),Spots.Claims.of(level),spreadKind,spreadCapacity,mob.getUUID(),new BlockPos(goX,goY,goZ),
                    mob.getRandom(),c->standable(level,c),level.getGameTime());
            if(cell!=null) {releaseHeld();held=cell;goX=cell.getX();goY=cell.getY();goZ=cell.getZ();}
        }
        Spots.Mover.of(mob).pathTo(new BlockPos(goX,goY,goZ),speed);
        pause=PAUSE_MIN+mob.getRandom().nextInt(PAUSE_MAX-PAUSE_MIN);
    }
    @Override public void stop() {mob.getNavigation().stop();releaseHeld();}
    private void releaseHeld() {
        if(held!=null&&spreadKind!=0) Spots.Claims.of(mob.level()).release(held,spreadKind,mob.getUUID());
        held=null;
    }

    /** BF-B5, pure over the env and the claims: the cell a hop ends on. Not the nearest cell to the aimed point (a herd aimed at one point
     *  would all stand on it): up to {@link #SPREAD_TRIES} looks, each centred at a random offset from the aimed point, take one of the nearby
     *  cells that {@code valid} accepts by softmax over the distance and CLAIM it (a cell takes {@code capacity} animals). A herd aimed at
     *  one point is thereby spread over the ground round it. Null when no look finds a free cell. */
    public static BlockPos hopCell(Spots.Env env,Spots.Claims claims,byte kind,int capacity,UUID who,BlockPos aim,RandomSource random,
                                   Predicate<BlockPos> valid,long now) {
        for(int attempt=0;attempt<SPREAD_TRIES;attempt++) {
            var centre=aim.offset(random.nextInt(2*SPREAD_JITTER+1)-SPREAD_JITTER,0,random.nextInt(2*SPREAD_JITTER+1)-SPREAD_JITTER);
            var found=LooseSpots.nearby(env,claims,kind,capacity,who,centre,SPREAD_NEAR,SPREAD_DY,random,valid,now);
            if(found!=null) return found;
        }
        return null;
    }
    /** A cell to stand on: dry solid ground under it and room for the body above. */
    public static boolean standable(ServerLevel level,BlockPos cell) {
        var under=level.getBlockState(cell.below());
        if(!under.isSolid()||under.getFluidState().is(FluidTags.WATER)) return false;
        return level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()
                &&level.getBlockState(cell.above()).getCollisionShape(level,cell.above()).isEmpty()&&level.getFluidState(cell).isEmpty();
    }

    /** The route for the square this animal is standing in, recomputed only when it walks out of one square into the
     *  next -- which happens once a route, at a ground, and is why the whole country's routes join up. */
    private void route(ServerLevel level) {
        int size=shape.range();
        long cellX=Math.floorDiv(Mth.floor(mob.getX()),size),cellZ=Math.floorDiv(Mth.floor(mob.getZ()),size);
        long key=cellX*341873128712L+cellZ*132897987541L+level.getSeed();
        if(key==range) return;
        range=key;
        // One hash, three numbers: the bearing the route lies along, how long it is, and where its middle sits inside
        // the square. Nothing is stored and nothing is random -- the same square gives the same route for ever.
        long h=mix(key);
        double bearing=(h>>>40)/(double)(1L<<24)*Math.PI*2;
        double reach=shape.reachMin()+(h>>>16&0xFFFF)/(double)0x10000*(shape.reachMax()-shape.reachMin());
        double offX=((h&0xFF)/255.0-.5)*size*.5,offZ=((h>>>8&0xFF)/255.0-.5)*size*.5;
        double midX=cellX*size+size*.5+offX,midZ=cellZ*size+size*.5+offZ;
        aX=Mth.floor(midX-Math.cos(bearing)*reach*.5);aZ=Mth.floor(midZ-Math.sin(bearing)*reach*.5);
        bX=Mth.floor(midX+Math.cos(bearing)*reach*.5);bZ=Mth.floor(midZ+Math.sin(bearing)*reach*.5);
        // Which end it is walking to is decided by which it is already nearer to, so an animal that has just come into
        // a new square carries on in the direction it was already going instead of turning round on the boundary.
        double da=Math.hypot(aX-mob.getX(),aZ-mob.getZ()),db=Math.hypot(bX-mob.getX(),bZ-mob.getZ());
        outbound=db>da;
    }

    /** The same mixer {@link org.realisticworldgen.client.mob.ModelShapes} uses on its jitter, widened to 64 bits: a
     *  hash rather than a random, because a random has a state and a route must not. */
    public static long mix(long z) {
        z=(z^z>>>33)*0xFF51AFD7ED558CCDL;
        z=(z^z>>>33)*0xC4CEB9FE1A85EC53L;
        return z^z>>>33;
    }
    /** The route of the square a block is in, for a report, a test or a command that wants to draw one without an
     *  animal standing on it. Returns the two grounds as {ax,az,bx,bz}. */
    public static int[] routeAt(long seed,int blockX,int blockZ) {return routeAt(Route.TUNDRA,seed,blockX,blockZ);}
    /** {@link #routeAt(long,int,int)} for a route of another size (BF-B5: the saiga's). */
    public static int[] routeAt(Route shape,long seed,int blockX,int blockZ) {
        int size=shape.range();
        long cellX=Math.floorDiv(blockX,size),cellZ=Math.floorDiv(blockZ,size);
        long h=mix(cellX*341873128712L+cellZ*132897987541L+seed);
        double bearing=(h>>>40)/(double)(1L<<24)*Math.PI*2;
        double reach=shape.reachMin()+(h>>>16&0xFFFF)/(double)0x10000*(shape.reachMax()-shape.reachMin());
        double offX=((h&0xFF)/255.0-.5)*size*.5,offZ=((h>>>8&0xFF)/255.0-.5)*size*.5;
        double midX=cellX*size+size*.5+offX,midZ=cellZ*size+size*.5+offZ;
        return new int[]{
                Mth.floor(midX-Math.cos(bearing)*reach*.5),Mth.floor(midZ-Math.sin(bearing)*reach*.5),
                Mth.floor(midX+Math.cos(bearing)*reach*.5),Mth.floor(midZ+Math.sin(bearing)*reach*.5)};
    }
}
