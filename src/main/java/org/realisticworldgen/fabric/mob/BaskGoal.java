package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/** SMALL FAUNA 2.0.4, 2.18, 2.19 (SF-3). An animal lies out in the sun on a rock or a log: a lizard on a warm rock, a
 *  painted turtle on a log at the water's edge. It is the shared goal, so the lizard and the turtle differ only in their
 *  {@link Rules}.
 *
 *  <ul>
 *  <li>THE SITE is a block the animal's surface test passes, with a free block above it and open sky over that, and for a
 *      turtle water beside it ({@link #site}).</li>
 *  <li>THE SUN is day hours and no rain at the animal ({@link #sunUp}); it faces the sun, east in the morning and west
 *      in the afternoon ({@link #sunYaw}), so every animal in a row faces the same way.</li>
 *  <li>ROWS: several animals share one log. Each takes a SPOT on a lattice laid along the log's axis, {@link #SPACING}
 *      (.6) apart and centred on the run of site blocks, and a per-level {@link Claims} map keeps two animals off one
 *      spot. A claim not refreshed for {@link #CLAIM_TTL} ticks is free again, so an animal that is despawned, killed or
 *      unloaded never holds a spot, and the map is bounded ({@link #CLAIM_CAP}).</li>
 *  <li>COST: the site search runs at most once every {@link #SEARCH_EVERY} (20) ticks, inside a box of
 *      {@link #REACH_H} (8) out and {@link #REACH_V} (3) up and down ({@link Throttle}), and a search that finds nothing
 *      waits {@link #SEARCH_BACKOFF} ticks. Never a radius search over the level.</li>
 *  </ul>
 *  Everything that decides is pure over an {@link Env}, so the rules are tested on synthetic blocks; the goal only wires
 *  them to an animal. The animal says how it is drawn through {@link Basker}. */
public class BaskGoal extends Goal {
    public static final int SEARCH_EVERY=20,SEARCH_BACKOFF=100,REACH_H=8,REACH_V=3,ROW_MAX=16,CLAIM_TTL=100,CLAIM_CAP=512;
    /** The gap between two animals in a row, along the log. */
    public static final double SPACING=.6;
    /** How much a run that already has baskers on it is preferred, in blocks of walking: rows form instead of scattering. */
    static final double ROW_BONUS=2.5;

    /** What the animal does with the goal's state: it draws the flat, legs-out pose while {@link #bask} is on. */
    public interface Basker {
        void bask(boolean on);
        /** Something has frightened it off the rock (a lizard's predator or player, a turtle's alarm). */
        default boolean disturbed() {return false;}
    }

    /** The per-animal rules. {@code sunFrom}/{@code sunTo} are day ticks (0 = sunrise, 6000 noon, 12000 sunset). */
    public record Rules(Predicate<BlockState> surface,boolean waterBeside,int sunFrom,int sunTo,int minTicks,int maxTicks,double speed) {
        /** A lizard: 600-2400 ticks on a rock, in the sunny part of the day. */
        public static Rules lizard(Predicate<BlockState> surface) {return new Rules(surface,false,500,11500,600,2400,1.0);}
        /** A painted turtle: 1000-9000 day ticks on a log or a stone with water beside it. */
        public static Rules turtle(Predicate<BlockState> surface) {return new Rules(surface,true,1000,9000,1200,3600,1.0);}
    }

    /** What the pure rules read of the world. */
    public interface Env {
        BlockState state(BlockPos pos);
        /** Open sky straight up from this block. */
        boolean sky(BlockPos pos);
        boolean water(BlockPos pos);
        /** An animal can stand in this block: nothing solid, no fluid. */
        boolean passable(BlockPos pos);
        /** The height of the walkable top of the block at {@code pos}, in world y. */
        double topY(BlockPos pos);
    }

    /** One place to lie: a point on the log. */
    public record Spot(Key key,double x,double y,double z) {}
    /** A spot's identity: the first block of its run, the run's axis and the index along it. */
    public record Key(long runStart,int axis,int index) {}

    // ---------------------------------------------------------------- the pure rules

    /** Day hours and no rain. */
    public static boolean sunUp(long clock,boolean rainingHere,int from,int to) {
        if(rainingHere) return false;
        long t=Math.floorMod(clock,24000L);
        return t>=from&&t<to;
    }
    /** The yaw that faces the sun: yaw -90 looks east (+x) and 90 west (-x). The sun climbs in the east and sets in the
     *  west, so before noon (6000) it is east. */
    public static float sunYaw(long clock) {return Math.floorMod(clock,24000L)<6000?-90F:90F;}

    /** Whether the block at {@code pos} is somewhere to bask. */
    public static boolean site(Env env,Rules rules,BlockPos pos) {
        return rules.surface().test(env.state(pos))&&clear(env,rules,pos);
    }
    /** The rest of {@link #site} once the surface is known to pass: air above, sky over it, water beside for a turtle. */
    private static boolean clear(Env env,Rules rules,BlockPos pos) {
        var above=pos.above();
        if(!env.passable(above)||!env.sky(above)) return false;
        return !rules.waterBeside()||waterBeside(env,pos);
    }
    private static boolean waterBeside(Env env,BlockPos pos) {
        for(var side:Direction.Plane.HORIZONTAL) {
            var next=pos.relative(side);
            if(env.water(next)||env.water(next.below())) return true;
        }
        return false;
    }

    /** Every site inside the search box: {@link #REACH_H} out each way, {@link #REACH_V} up and down of {@code origin}. */
    public static List<BlockPos> find(Env env,Rules rules,BlockPos origin) {
        var out=new ArrayList<BlockPos>();
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-REACH_H;dx<=REACH_H;dx++) for(int dz=-REACH_H;dz<=REACH_H;dz++) for(int dy=-REACH_V;dy<=REACH_V;dy++) {
            cursor.set(origin.getX()+dx,origin.getY()+dy,origin.getZ()+dz);
            if(rules.surface().test(env.state(cursor))&&clear(env,rules,cursor)) out.add(cursor.immutable());
        }
        return out;
    }

    /** The axis a row lies along at {@code pos}: a lying log's own axis; for a standing log or anything else, the longer
     *  run of site blocks (x on a tie). */
    static Direction.Axis axisOf(Env env,Rules rules,BlockPos pos) {
        var state=env.state(pos);
        if(state.hasProperty(BlockStateProperties.AXIS)) {
            var axis=state.getValue(BlockStateProperties.AXIS);
            if(axis!=Direction.Axis.Y) return axis;
            return Direction.Axis.X;
        }
        return runLength(env,rules,pos,Direction.Axis.Z)>runLength(env,rules,pos,Direction.Axis.X)?Direction.Axis.Z:Direction.Axis.X;
    }
    private static boolean sameTop(Env env,BlockPos a,BlockPos b) {return Math.abs(env.topY(a)-env.topY(b))<.01;}
    private static int along(BlockPos pos,Direction.Axis axis) {return pos.get(axis);}
    /** A run is cut at multiples of {@link #ROW_MAX} along its axis, so every block of a long log agrees on which segment
     *  it is in and two lattices never overlap. */
    private static BlockPos runStart(Env env,Rules rules,BlockPos pos,Direction.Axis axis) {
        var back=Direction.get(Direction.AxisDirection.NEGATIVE,axis);
        var at=pos;
        while(Math.floorMod(along(at,axis),ROW_MAX)!=0) {
            var next=at.relative(back);
            if(!site(env,rules,next)||!sameTop(env,pos,next)) break;
            at=next;
        }
        return at;
    }
    private static int runLength(Env env,Rules rules,BlockPos pos,Direction.Axis axis) {
        var start=runStart(env,rules,pos,axis);
        var forward=Direction.get(Direction.AxisDirection.POSITIVE,axis);
        int length=1;
        var at=start;
        while(true) {
            var next=at.relative(forward);
            if(Math.floorMod(along(next,axis),ROW_MAX)==0||!site(env,rules,next)||!sameTop(env,pos,next)) break;
            at=next;length++;
        }
        return length;
    }

    /** The spots along the run that contains {@code pos}, {@link #SPACING} apart and centred on the run. */
    public static List<Spot> spots(Env env,Rules rules,BlockPos pos) {
        var axis=axisOf(env,rules,pos);
        var start=runStart(env,rules,pos,axis);
        int length=runLength(env,rules,pos,axis);
        int n=Math.max(1,(int)Math.floor((length-.2)/SPACING+1e-9));
        double first=(length-(n-1)*SPACING)/2;
        double y=env.topY(start);
        var out=new ArrayList<Spot>(n);
        for(int i=0;i<n;i++) {
            double along=first+i*SPACING;
            double x=axis==Direction.Axis.X?start.getX()+along:start.getX()+.5;
            double z=axis==Direction.Axis.X?start.getZ()+.5:start.getZ()+along;
            out.add(new Spot(new Key(start.asLong(),axis.ordinal(),i),x,y,z));
        }
        return out;
    }

    // ---------------------------------------------------------------- the claims

    /** Who holds which spot on one level, bounded and self-cleaning. */
    public static final class Claims {
        private record Claim(UUID who,long seen) {}
        private final LinkedHashMap<Key,Claim> map=new LinkedHashMap<>();
        private static final Map<Level,Claims> LEVELS=Collections.synchronizedMap(new WeakHashMap<>());

        public static Claims of(Level level) {return LEVELS.computeIfAbsent(level,l->new Claims());}

        private void purge(long now) {
            for(Iterator<Claim> it=map.values().iterator();it.hasNext();) if(now-it.next().seen>CLAIM_TTL) it.remove();
        }
        private boolean heldByOther(Key key,UUID who,long now) {
            var claim=map.get(key);
            return claim!=null&&!claim.who.equals(who)&&now-claim.seen<=CLAIM_TTL;
        }
        public synchronized boolean free(Key key,UUID who,long now) {return !heldByOther(key,who,now);}
        /** Takes the spot, or false when someone else holds it. */
        public synchronized boolean claim(Key key,UUID who,long now) {
            if(heldByOther(key,who,now)) return false;
            map.remove(key);
            map.put(key,new Claim(who,now));
            if(map.size()>CLAIM_CAP) purge(now);
            while(map.size()>CLAIM_CAP) {var it=map.keySet().iterator();it.next();it.remove();}
            return true;
        }
        /** Keeps a held spot from expiring; false when it is no longer this animal's. */
        public synchronized boolean refresh(Key key,UUID who,long now) {
            var claim=map.get(key);
            if(claim==null||!claim.who.equals(who)) return false;
            map.put(key,new Claim(who,now));
            return true;
        }
        public synchronized void release(Key key,UUID who) {
            var claim=map.get(key);
            if(claim!=null&&claim.who.equals(who)) map.remove(key);
        }
        /** How many live claims sit on one run. */
        synchronized int onRun(long runStart,int axis,long now) {
            int n=0;
            for(var e:map.entrySet()) if(e.getKey().runStart==runStart&&e.getKey().axis==axis&&now-e.getValue().seen<=CLAIM_TTL) n++;
            return n;
        }
        public synchronized int size() {return map.size();}
    }

    /** The nearest free spot in the search box, with runs that already have baskers preferred, claimed for {@code who}; null
     *  for none. */
    public static Spot choose(Env env,Rules rules,Claims claims,UUID who,BlockPos origin,Vec3 from,long now) {
        var seen=new HashSet<Key>();
        Spot best=null;double bestScore=Double.MAX_VALUE;
        for(var site:find(env,rules,origin)) {
            for(var spot:spots(env,rules,site)) {
                if(!seen.add(spot.key())||!claims.free(spot.key(),who,now)) continue;
                double score=Math.sqrt(Math.pow(spot.x-from.x,2)+Math.pow(spot.z-from.z,2)+Math.pow(spot.y-from.y,2));
                if(claims.onRun(spot.key().runStart,spot.key().axis,now)>0) score-=ROW_BONUS;
                if(score<bestScore) {bestScore=score;best=spot;}
            }
        }
        if(best==null||!claims.claim(best.key(),who,now)) return null;
        return best;
    }

    // ---------------------------------------------------------------- the throttle

    /** At most one site search per {@link #SEARCH_EVERY} ticks, read from the game clock so it does not matter how often
     *  the goal selector asks. */
    public static final class Throttle {
        private long next=Long.MIN_VALUE;
        public boolean due(long now) {
            if(now<next) return false;
            next=now+SEARCH_EVERY;
            return true;
        }
        /** A search found nothing: do not ask again for a while. */
        public void backoff(long now) {next=Math.max(next,now+SEARCH_BACKOFF);}
    }

    /** The live level read through {@link Env}. */
    public record LiveEnv(Level level) implements Env {
        private BlockGetter ready(BlockPos pos) {
            if(level instanceof ServerLevel server)
                return server.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
            return level.hasChunkAt(pos)?level:null;
        }
        @Override public BlockState state(BlockPos pos) {
            var blocks=ready(pos);
            return blocks!=null?blocks.getBlockState(pos):net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }
        @Override public boolean sky(BlockPos pos) {return ready(pos)!=null&&level.canSeeSky(pos);}
        @Override public boolean water(BlockPos pos) {
            var blocks=ready(pos);
            return blocks!=null&&blocks.getFluidState(pos).is(FluidTags.WATER);
        }
        @Override public boolean passable(BlockPos pos) {
            var blocks=ready(pos);
            if(blocks==null)return false;
            var state=blocks.getBlockState(pos);
            return state.getCollisionShape(level,pos).isEmpty()&&state.getFluidState().isEmpty();
        }
        @Override public double topY(BlockPos pos) {
            var blocks=ready(pos);
            if(blocks==null)return Double.NaN;
            var shape=blocks.getBlockState(pos).getCollisionShape(level,pos);
            return pos.getY()+(shape.isEmpty()?1.0:shape.max(Direction.Axis.Y));
        }
    }

    // ---------------------------------------------------------------- the goal

    private final PathfinderMob mob;
    private final Basker basker;
    private final Rules rules;
    private final Throttle throttle=new Throttle();
    private Spot spot;
    private boolean lying;
    private int remaining,travel;
    private long cooldownUntil;

    public BaskGoal(PathfinderMob mob,Basker basker,Rules rules) {
        this.mob=mob;this.basker=basker;this.rules=rules;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    private boolean sun() {
        var level=mob.level();
        return sunUp(level.getDefaultClockTime(),level.isRainingAt(mob.blockPosition()),rules.sunFrom(),rules.sunTo());
    }

    @Override public boolean canUse() {
        if(!mob.isAlive()||mob.isPassenger()||mob.getTarget()!=null) return false;
        var level=mob.level();
        long now=level.getGameTime();
        if(now<cooldownUntil||!sun()) return false;
        if(!throttle.due(now)) return false;
        if(mob.getRandom().nextInt(3)!=0) return false;
        var pick=choose(new LiveEnv(level),rules,Claims.of(level),mob.getUUID(),mob.blockPosition(),mob.position(),now);
        if(pick==null) {throttle.backoff(now);return false;}
        spot=pick;
        return true;
    }

    @Override public boolean canContinueToUse() {
        if(spot==null||!mob.isAlive()||mob.isPassenger()||mob.getTarget()!=null||mob.hurtTime>0||basker.disturbed()||!sun()) return false;
        if(lying) return remaining>0;
        return travel<400;
    }

    @Override public void start() {
        lying=false;travel=0;
        remaining=rules.minTicks()+mob.getRandom().nextInt(Math.max(1,rules.maxTicks()-rules.minTicks()+1));
        mob.getNavigation().moveTo(spot.x(),spot.y(),spot.z(),rules.speed());
    }

    // A row can span several blocks. Check the animal's support, not just the first block of the row.
    static boolean stillFits(Env env,Rules rules,Spot spot) {
        var base=BlockPos.containing(spot.x(),BlockPos.getY(spot.key().runStart()),spot.z());
        return site(env,rules,base)&&Math.abs(env.topY(base)-spot.y())<.01;
    }

    private void abandon() {
        Claims.of(mob.level()).release(spot.key(),mob.getUUID());
        spot=null;
        lying=false;
        mob.getNavigation().stop();
        basker.bask(false);
    }

    @Override public void tick() {
        if(spot==null) return;
        var level=mob.level();
        long now=level.getGameTime();
        double dx=spot.x()-mob.getX(),dz=spot.z()-mob.getZ();
        double flat=Math.sqrt(dx*dx+dz*dz);
        double vertical=Math.abs(spot.y()-mob.getY());
        boolean correct=flat>.01||vertical>.01;
        boolean arrived=flat<=.35&&vertical<=1.2;
        // Never pull a displaced animal back. Recheck on arrival, before any snap and on claim renewal.
        boolean renew=now%20==0;
        boolean displaced=lying&&(flat>.35||vertical>.35);
        boolean checkSite=renew||(arrived&&(!lying||correct));
        if(mob.isPassenger()||displaced
                ||(checkSite&&!stillFits(new LiveEnv(level),rules,spot))
                ||(renew&&!Claims.of(level).refresh(spot.key(),mob.getUUID(),now))) {
            abandon();
            return;
        }
        if(!lying) {
            travel++;
            if(arrived) lying=true;
            else {
                if(travel%20==1||mob.getNavigation().isDone()) mob.getNavigation().moveTo(spot.x(),spot.y(),spot.z(),rules.speed());
                return;
            }
        }
        mob.getNavigation().stop();
        mob.setDeltaMovement(Vec3.ZERO);
        if(correct) mob.setPos(spot.x(),spot.y(),spot.z());
        float yaw=sunYaw(level.getDefaultClockTime());
        mob.setYRot(yaw);mob.setYBodyRot(yaw);mob.setYHeadRot(yaw);
        basker.bask(true);
        remaining--;
    }

    @Override public void stop() {
        var level=mob.level();
        if(spot!=null) Claims.of(level).release(spot.key(),mob.getUUID());
        basker.bask(false);
        spot=null;lying=false;
        cooldownUntil=level.getGameTime()+400+mob.getRandom().nextInt(800);
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
}
