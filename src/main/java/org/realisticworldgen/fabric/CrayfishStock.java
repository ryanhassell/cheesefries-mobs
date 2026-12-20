package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.MobSpawns;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/** CRAYFISH 2.3.3. Keeps the water round a player stocked with crayfish -- the {@link SalmonRun} pattern, not a biome list
 *  (a creature entry in every river-side biome would dilute the land animals' chunk spawns, D2).
 *
 *  Every {@link #LOOK_EVERY} ticks, for each player in a level that is one of ours (one planet gate first), it counts the
 *  crayfish in a box of {@link #COUNT_RADIUS} round the player. Fewer than {@link #MOST}: it makes up to
 *  {@link #TRIES} attempts to find a column {@link #NEAREST} to {@link #STOCK_RADIUS} blocks away in a LOADED chunk, asks the
 *  model first (one column read), then the block ({@link MobSpawns#inCrayfishWater}), and puts down one group of at most
 *  {@link #AT_ONCE} on neighbouring bed cells. A player standing {@link #UNDERGROUND} or more blocks under the surface is
 *  stocked from the cave instead: the same tries in a {@link #CAVE_RADIUS} sphere, accepted by
 *  {@link MobSpawns#inCrayfishCaveWater} (still, fresh, a bed under it); those are GHOST, because
 *  {@link Crayfish#finalizeSpawn} reads the habitat at the spot.
 *
 *  Cost: one box count per player per five seconds, and at most {@link #TRIES} column reads behind it. The animals are
 *  MISC (ABUNDANCE 2.5: out of vanilla's WATER_AMBIENT cap of 20) and NOT persistent, so they despawn like fish behind a
 *  player ({@link Crayfish#checkDespawn} keeps the 64-block removal distance) and the stock cannot accumulate.
 *
 *  <p><b>Live bound</b> (ABUNDANCE 2.5): {@link #MOST} bounds both the count in the box and the player's tracked live set
 *  (the {@link LandStock.LiveSet} pattern), so a crayfish left behind between 32 and 64 blocks still counts until it goes. */
public final class CrayfishStock {
    private CrayfishStock() {}

    /** Ticks between looks (5 s). */
    public static final int LOOK_EVERY=100;
    /** The box the cap is counted in, the nearest and the farthest a new one is put from the player, and the sphere used
     *  underground. */
    public static final int COUNT_RADIUS=32,NEAREST=10,STOCK_RADIUS=30,CAVE_RADIUS=24;
    /** The cap in the counted box, the most put down at one look, and the tries at finding a column. */
    public static final int MOST=12,AT_ONCE=3,TRIES=24;
    /** How far under the surface a player must be to be stocked from the cave. */
    public static final int UNDERGROUND=8;

    /** Registered from {@link CrayfishContent#register()}. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server->{
            if(server.getTickCount()%LOOK_EVERY!=0) return;
            for(var player:server.getPlayerList().getPlayers()) {
                if(!player.isAlive()||player.isSpectator()) continue;
                if(player.level() instanceof ServerLevel level) stock(level,player);
            }
        });
        // Fires on every removal (death, discard, despawn, chunk unload), so the set holds only live bodies.
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,world)->forget(entity.getUUID()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->clearOwner(handler.player.getUUID()));
    }

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    /** How many to put down when {@code already} are in the box: none at or over {@link #MOST}, else the shortfall,
     *  never more than {@link #AT_ONCE}. */
    public static int wanted(int already) {return Math.clamp(MOST-already,0,AT_ONCE);}
    /** What counts against {@link #MOST}: the larger of the crayfish in the box and the player's tracked live set (a
     *  crayfish the player walked away from, 32 to 64 blocks off, is in the set and not in the box until it goes). */
    public static int already(int inBox,int live) {return Math.max(inBox,live);}
    /** How many to put down given both counts. */
    public static int wanted(int inBox,int live) {return wanted(already(inBox,live));}
    /** Whether a player at {@code playerY} under a surface at {@code surfaceY} is stocked from the cave. */
    public static boolean underground(int playerY,int surfaceY) {return playerY<=surfaceY-UNDERGROUND;}
    /** A column {@link #NEAREST} to {@link #STOCK_RADIUS} blocks from {@code at} on the surface, at the player's own Y
     *  (the caller finds the bed); the square ring is rejected by distance, not clamped, so the choice stays uniform. */
    public static BlockPos surfaceCandidate(BlockPos at,RandomSource random) {
        int dx=random.nextInt(STOCK_RADIUS*2+1)-STOCK_RADIUS,dz=random.nextInt(STOCK_RADIUS*2+1)-STOCK_RADIUS;
        return dx*dx+dz*dz<NEAREST*NEAREST||dx*dx+dz*dz>STOCK_RADIUS*STOCK_RADIUS?null:at.offset(dx,0,dz);
    }
    /** A block in the {@link #CAVE_RADIUS} sphere round {@code at}, at least {@link #NEAREST} away, or null. */
    public static BlockPos caveCandidate(BlockPos at,RandomSource random) {
        int dx=random.nextInt(CAVE_RADIUS*2+1)-CAVE_RADIUS,dy=random.nextInt(CAVE_RADIUS*2+1)-CAVE_RADIUS,dz=random.nextInt(CAVE_RADIUS*2+1)-CAVE_RADIUS;
        int d=dx*dx+dy*dy+dz*dz;
        return d<NEAREST*NEAREST||d>CAVE_RADIUS*CAVE_RADIUS?null:at.offset(dx,dy,dz);
    }
    /** The group put down at one place: {@code first} and up to {@code size-1} of its four horizontal neighbours that the
     *  rule accepts. Empty if {@code first} itself is refused. */
    public static List<BlockPos> group(BlockPos first,int size,Predicate<BlockPos> accepts) {
        var out=new ArrayList<BlockPos>();
        if(size<=0||!accepts.test(first)) return out;
        out.add(first);
        for(Direction d:Direction.Plane.HORIZONTAL) {
            if(out.size()>=size) break;
            var next=first.relative(d);
            if(accepts.test(next)) out.add(next);
        }
        return out;
    }
    /** Picks the places for one look: up to {@link #TRIES} candidates from {@code candidates}, the first that
     *  {@code accepts} gets a group of 1 to {@code toPut}. Null candidates (rejected by distance) count as tries. */
    public static List<BlockPos> choose(int toPut,RandomSource random,java.util.function.Supplier<BlockPos> candidates,
            Predicate<BlockPos> accepts) {
        if(toPut<=0) return List.of();
        for(int t=0;t<TRIES;t++) {
            var candidate=candidates.get();
            if(candidate==null) continue;
            var placed=group(candidate,1+random.nextInt(toPut),accepts);
            if(!placed.isEmpty()) return placed;
        }
        return List.of();
    }

    // ---------------------------------------------------------------- the game's half

    /** A player's tracked live set of the crayfish its looks put down, and the level it belongs to. */
    private static final class PlayerState {
        final LandStock.LiveSet<Crayfish> live=new LandStock.LiveSet<>();
        net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> level;
    }
    private static final Map<UUID,PlayerState> STATE=new HashMap<>();
    /** Crayfish id to the player that owns it, so an unload finds its set in one lookup. */
    private static final Map<UUID,UUID> OWNER=new HashMap<>();

    private static void forget(UUID body) {
        var owner=OWNER.remove(body);
        if(owner==null) return;
        var state=STATE.get(owner);
        if(state!=null) state.live.remove(body);
    }
    private static void clearOwner(UUID player) {
        var state=STATE.remove(player);
        if(state==null) return;
        for(var crayfish:state.live.values()) OWNER.remove(crayfish.getUUID());
        state.live.clear();
    }
    /** The live count a player's set holds right now (dropping the removed first); 0 for a player with none. */
    static int liveCount(UUID player) {
        var state=STATE.get(player);
        if(state==null) return 0;
        state.live.dropIf(Crayfish::isRemoved);
        return state.live.size();
    }

    /** What a surface or cave look asks of the world (ABUNDANCE 2.5, AB-7). The game answers it from a level
     *  ({@link LevelProbe}); the cost test answers it from a fake field and counts the questions. */
    public interface Probe {
        /** Whether the chunk of this block column is loaded. */
        boolean loaded(int blockX,int blockZ);
        /** The model's crayfish-water rule for the column: one column read. */
        boolean domain(int blockX,int blockZ);
        /** The cell over the bed of the column (the heightmap read). */
        BlockPos bed(int blockX,int blockZ);
        /** Whether a crayfish may be put down at the block ({@link MobSpawns#inCrayfishWater}). */
        boolean water(BlockPos pos);
        /** Whether a crayfish may be put down at the block in a cave ({@link MobSpawns#inCrayfishCaveWater}). */
        boolean caveWater(BlockPos pos);
        /** Whether a player at {@code at} is {@link #UNDERGROUND} or more blocks under the surface. */
        boolean underground(BlockPos at);
    }

    /** One look as a pure function (the real code, which the cost test also drives): drop the removed from the live set,
     *  count the box ({@code inBox} is the ONE box query), and choose the places for the shortfall. Empty when the box
     *  and the live set already hold {@link #MOST}. */
    public static <T> List<BlockPos> lookPlan(LandStock.LiveSet<T> live,Predicate<T> removed,java.util.function.IntSupplier inBox,
            BlockPos at,RandomSource random,Probe probe) {
        live.dropIf(removed);
        int toPut=wanted(inBox.getAsInt(),live.size());
        if(toPut<=0) return List.of();
        if(probe.underground(at))
            return choose(toPut,random,()->{
                var c=caveCandidate(at,random);
                return c!=null&&probe.loaded(c.getX(),c.getZ())?c:null;
            },pos->probe.loaded(pos.getX(),pos.getZ())&&probe.caveWater(pos));
        return choose(toPut,random,()->{
            var c=surfaceCandidate(at,random);
            if(c==null||!probe.loaded(c.getX(),c.getZ())) return null;
            // The model first (one column read), then the bed from the real heightmap: the cell over it is the water.
            if(!probe.domain(c.getX(),c.getZ())) return null;
            return probe.bed(c.getX(),c.getZ());
        },pos->probe.loaded(pos.getX(),pos.getZ())&&probe.water(pos));
    }

    /** The probe over a real level. */
    private record LevelProbe(ServerLevel level,org.realisticworldgen.planet.PlanetModel planet) implements Probe {
        @Override public boolean loaded(int x,int z) {return level.hasChunkAt(x,z);}
        @Override public boolean domain(int x,int z) {return MobSpawns.crayfishWaterColumn(planet,x,z);}
        @Override public BlockPos bed(int x,int z) {
            return new BlockPos(x,Heights.top(level,Heightmap.Types.OCEAN_FLOOR,x,z)+1,z);
        }
        @Override public boolean water(BlockPos pos) {return MobSpawns.inCrayfishWater(level,pos);}
        @Override public boolean caveWater(BlockPos pos) {return MobSpawns.inCrayfishCaveWater(level,pos);}
        @Override public boolean underground(BlockPos at) {
            return CrayfishStock.underground(at.getY(),Heights.top(level,Heightmap.Types.WORLD_SURFACE,at.getX(),at.getZ()));
        }
    }

    static void stock(ServerLevel level,ServerPlayer player) {
        if(!level.getGameRules().get(GameRules.SPAWN_MOBS))return;
        var planet=MobSpawns.planet(level);
        if(planet==null) return;
        var at=player.blockPosition();
        var state=STATE.computeIfAbsent(player.getUUID(),id->new PlayerState());
        if(state.level!=level.dimension()) {
            for(var crayfish:state.live.values()) OWNER.remove(crayfish.getUUID());
            state.live.clear();
            state.level=level.dimension();
        }
        var box=new AABB(at).inflate(COUNT_RADIUS);
        var random=level.getRandom();
        var places=lookPlan(state.live,Crayfish::isRemoved,()->level.getEntities(CrayfishContent.CRAYFISH,box,Crayfish::isAlive).size(),
                at,random,new LevelProbe(level,planet));
        for(var pos:places) {
            var crayfish=CrayfishContent.CRAYFISH.create(level,EntitySpawnReason.NATURAL);
            if(crayfish==null) return;
            crayfish.snapTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,random.nextFloat()*360,0);
            crayfish.finalizeSpawn(level,level.getCurrentDifficultyAt(pos),EntitySpawnReason.NATURAL,null);
            crayfish.markStocked();
            if(!level.addFreshEntity(crayfish)||crayfish.isRemoved())continue;
            state.live.add(crayfish.getUUID(),crayfish);
            OWNER.put(crayfish.getUUID(),player.getUUID());
        }
    }
}
