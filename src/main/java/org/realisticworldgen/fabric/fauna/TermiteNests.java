package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.PlanetGlobalWeather;
import org.realisticworldgen.fabric.SavannaLife;
import org.realisticworldgen.fabric.TermiteLife;
import org.realisticworldgen.fabric.TermiteNestBlockEntity;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.Lodging;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** TM-M1, TERMITE-OVERHAUL 3A.2. THE PASS: what lets termites out of the nests near a player. NO TICKER on the nest, NO INDEX, NO STATIC
 *  STATE: the pass finds nests by looking. {@code ServerChunkCache.getChunkNow} (javap: returns null, never loads) for the at most
 *  5 x 5 chunks that can hold a block within {@link #REACH} of the player, then the values of {@code LevelChunk.getBlockEntities()}
 *  filtered by class. So there is no load or unload hook to prove, nothing goes stale, and nothing here can hold a level alive.
 *
 *  Each player every {@link #EVERY} ticks on a stagger:
 *  <ol>
 *  <li>A spectator is skipped. Hour closed: stop, with no scan.</li>
 *  <li>Scan for nests within {@link #REACH} with {@code nextOut} passed and the weather open. None: stop.</li>
 *  <li>Count the bodies in the box round the player, once: the one entity query. At {@link #PLAYER_CAP}: stop.</li>
 *  <li>The first such nest with fewer bodies out than {@code workers} and an open face releases ONE, and sets
 *      {@code nextOut = now + 100}: a full nest empties in about 10 s, and a player sees them come out one at a time.</li>
 *  </ol>
 *  Bodies out are counted from the entities themselves, so there is no out-counter to fall out of step.
 *
 *  The pass is written over {@link Surroundings} so a test counts every ask (chunk lookups, entity queries) with no real level. */
public final class TermiteNests {
    private TermiteNests() {}

    /** How far a nest may be from the player to be let out, blocks. */
    public static final double REACH=32;
    /** The most bodies in the box round a player, shared by players standing together. */
    public static final int PLAYER_CAP=9;
    /** The box the bodies are counted in: this far each way from the player (every body lies within about 44, and goes home beyond 48). */
    public static final double BOX=64;
    /** A pass per player this often, on a stagger by the player's id. */
    public static final int EVERY=40;
    /** After a release, no other from that nest for this long. */
    public static final int RELEASE_GAP=100;

    /** A nest as the pass sees it. */
    public interface Nest {
        long key();
        double distSq(double x,double z);
        /** How many are alive, the refill included. Writes nothing. */
        int workers(long now);
        /** Whether no release is held back. */
        boolean ready(long now);
        /** Rain or snow over the nest: {@link PlanetGlobalWeather#precipitatingOver}, which answers for a column with no roof test. */
        boolean raining();
        /** Let one out at the nest's open face: at most 4 reads. False when it has no open face (nothing is changed). */
        boolean release(long now);
    }
    /** The world as the pass sees it. */
    public interface Surroundings {
        long now();
        /** The day's hour is one a body may be out in. */
        boolean hourOpen();
        /** The nests in one chunk, none when it is not loaded (never loads it). One call is one chunk lookup. */
        List<? extends Nest> nestsIn(int chunkX,int chunkZ);
        /** The nest key of every body out in the box round the player: the one entity query. */
        long[] bodiesOut();
    }

    public enum Outcome {SPECTATOR,CLOSED,NO_NEST,CAPPED,SEALED,RELEASED}

    /** One pass for one player at {@code (px,pz)}. */
    public static Outcome pass(Surroundings s,double px,double pz,boolean spectator) {
        if(spectator) return Outcome.SPECTATOR;
        if(!s.hourOpen()) return Outcome.CLOSED;
        long now=s.now();
        var ready=new ArrayList<Nest>();
        int x0=Math.floorDiv((int)Math.floor(px-REACH),16),x1=Math.floorDiv((int)Math.floor(px+REACH),16);
        int z0=Math.floorDiv((int)Math.floor(pz-REACH),16),z1=Math.floorDiv((int)Math.floor(pz+REACH),16);
        for(int cx=x0;cx<=x1;cx++) for(int cz=z0;cz<=z1;cz++)
            for(var nest:s.nestsIn(cx,cz))
                if(nest.distSq(px,pz)<=REACH*REACH&&nest.ready(now)&&nest.workers(now)>0&&!nest.raining()) ready.add(nest);
        if(ready.isEmpty()) return Outcome.NO_NEST;
        long[] out=s.bodiesOut();
        if(out.length>=PLAYER_CAP) return Outcome.CAPPED;
        ready.sort(Comparator.comparingDouble((Nest n)->n.distSq(px,pz)).thenComparingLong(Nest::key));
        for(var nest:ready) {
            int mine=0;
            for(long key:out) if(key==nest.key()) mine++;
            if(mine>=nest.workers(now)) continue;
            if(nest.release(now)) return Outcome.RELEASED;
        }
        return Outcome.SEALED;
    }

    /** Whether it is a player's turn: each player every {@link #EVERY} ticks, on a stagger by id, so they do not all pass in one tick. */
    public static boolean turn(long gameTime,int playerId) {return Math.floorMod(gameTime+playerId,(long)EVERY)==0;}

    // ---------------------------------------------------------------- over a real server level

    private static final class RealNest implements Nest {
        final ServerLevel level;final TermiteNestBlockEntity be;
        RealNest(ServerLevel level,TermiteNestBlockEntity be) {this.level=level;this.be=be;}
        @Override public long key() {return be.getBlockPos().asLong();}
        @Override public double distSq(double x,double z) {
            double dx=be.getBlockPos().getX()+.5-x,dz=be.getBlockPos().getZ()+.5-z;
            return dx*dx+dz*dz;
        }
        @Override public int workers(long now) {return be.count(now);}
        @Override public boolean ready(long now) {return be.nextOut()<=now;}
        @Override public boolean raining() {return PlanetGlobalWeather.precipitatingOver(level,be.getBlockPos());}
        @Override public boolean release(long now) {
            Direction door=TermiteNestBlockEntity.door(level,be.getBlockPos());
            if(door==null) return false;
            var body=SavannaLife.TERMITE.create(level,EntitySpawnReason.TRIGGERED);
            if(body==null) return false;
            var mouth=Termite.mouthOf(be.getBlockPos(),door);
            body.setNest(be.getBlockPos(),door);
            body.snapTo(mouth.x,mouth.y,mouth.z,level.getRandom().nextFloat()*360F,0F);
            if(!level.addFreshEntity(body)) return false;
            be.delayRelease(now);
            new Termite.LevelHome(level).burst(mouth);
            return true;
        }
    }

    private static final class RealWorld implements Surroundings {
        final ServerLevel level;final ServerPlayer player;
        RealWorld(ServerLevel level,ServerPlayer player) {this.level=level;this.player=player;}
        @Override public long now() {return level.getGameTime();}
        @Override public boolean hourOpen() {return TermiteWalk.hourOpen(level.getDefaultClockTime());}
        @Override public List<? extends Nest> nestsIn(int cx,int cz) {
            var chunk=level.getChunkSource().getChunkNow(cx,cz);
            if(chunk==null) return List.of();
            List<Nest> out=null;
            for(var be:chunk.getBlockEntities().values())
                if(be instanceof TermiteNestBlockEntity nest) {
                    if(out==null) out=new ArrayList<>(2);
                    out.add(new RealNest(level,nest));
                }
            return out==null?List.of():out;
        }
        @Override public long[] bodiesOut() {
            var box=new AABB(player.getX()-BOX,player.getY()-BOX,player.getZ()-BOX,player.getX()+BOX,player.getY()+BOX,player.getZ()+BOX);
            var bodies=level.getEntitiesOfClass(Termite.class,box,t->t.isAlive()&&t.nest()!=null);
            var keys=new long[bodies.size()];
            for(int i=0;i<keys.length;i++) keys[i]=bodies.get(i).nest().asLong();
            return keys;
        }
    }

    // ---------------------------------------------------------------- TM-M2: a breach, a tear, a feed (over a real server level)

    private static final class RealHive implements TermiteAlarm.Hive {
        final ServerLevel level;final TermiteNestBlockEntity be;final boolean gone;
        RealHive(ServerLevel level,TermiteNestBlockEntity be,boolean gone) {this.level=level;this.be=be;this.gone=gone;}
        @Override public long key() {return be.getBlockPos().asLong();}
        @Override public BlockPos pos() {return be.getBlockPos();}
        @Override public int workers(long now) {return be.count(now);}
        @Override public boolean calm(long now) {return be.calm(now,TermiteAlarm.REBREACH);}
        @Override public void breached(long now) {be.breached(now);}
        @Override public Direction door() {return gone?null:TermiteNestBlockEntity.door(level,be.getBlockPos());}
    }

    private static final class RealBody implements TermiteAlarm.Body {
        final Termite body;final Vec3 breach;final UUID who;
        RealBody(Termite body,Vec3 breach,UUID who) {this.body=body;this.breach=breach;this.who=who;}
        @Override public long nestKey() {return body.nest().asLong();}
        @Override public void turn() {body.soldier(breach,who);}
    }

    /** A breach over a server level. {@code who} is the player who broke the block, or null for an animal's tear. */
    private static final class RealScene implements TermiteAlarm.Scene {
        final ServerLevel level;final UUID who;final Vec3 breach;
        RealScene(ServerLevel level,UUID who,BlockPos at) {this.level=level;this.who=who;this.breach=Vec3.atCenterOf(at);}
        @Override public long now() {return level.getGameTime();}
        @Override public boolean playerNear(BlockPos at) {
            return level.getNearestPlayer(at.getX()+.5,at.getY()+.5,at.getZ()+.5,TermiteAlarm.PLAYER_NEAR,EntitySelector.NO_SPECTATORS)!=null;
        }
        @Override public List<? extends TermiteAlarm.Hive> hivesNear(BlockPos at) {
            var out=new ArrayList<TermiteAlarm.Hive>(2);
            int x0=Math.floorDiv(at.getX()-TermiteAlarm.BOX_X,16),x1=Math.floorDiv(at.getX()+TermiteAlarm.BOX_X,16);
            int z0=Math.floorDiv(at.getZ()-TermiteAlarm.BOX_Z,16),z1=Math.floorDiv(at.getZ()+TermiteAlarm.BOX_Z,16);
            for(int cx=x0;cx<=x1;cx++) for(int cz=z0;cz<=z1;cz++) {
                var chunk=level.getChunkSource().getChunkNow(cx,cz);
                if(chunk==null) continue;
                for(var be:chunk.getBlockEntities().values())
                    if(be instanceof TermiteNestBlockEntity nest) out.add(new RealHive(level,nest,false));
            }
            return out;
        }
        @Override public List<? extends TermiteAlarm.Body> bodiesOut(BlockPos at) {
            var box=new AABB(at.getX()-BOX,at.getY()-BOX,at.getZ()-BOX,at.getX()+BOX,at.getY()+BOX,at.getZ()+BOX);
            var bodies=level.getEntitiesOfClass(Termite.class,box,t->t.isAlive()&&t.nest()!=null);
            var out=new ArrayList<TermiteAlarm.Body>(bodies.size());
            for(var t:bodies) out.add(new RealBody(t,breach,who));
            return out;
        }
        @Override public boolean passable(BlockPos cell) {return TermiteNestBlockEntity.doorway(level.getBlockState(cell));}
        @Override public void send(TermiteAlarm.Hive hive,BlockPos cell,Direction door) {
            var body=SavannaLife.TERMITE.create(level,EntitySpawnReason.TRIGGERED);
            if(body==null) return;
            body.setNest(hive.pos(),door);
            body.snapTo(cell.getX()+.5,cell.getY(),cell.getZ()+.5,level.getRandom().nextFloat()*360F,0F);
            body.soldier(breach,who);
            if(level.addFreshEntity(body)) new Termite.LevelHome(level).burst(body.position());
        }
    }

    /** A player broke a block of a mound's family at {@code pos}. {@code brokenNest} is the nest block entity from the event when
     *  the block itself was a nest (its count stood as it was; the block is already gone from the level). */
    public static TermiteAlarm.Result brokeBlock(ServerLevel level,ServerPlayer player,BlockPos pos,TermiteNestBlockEntity brokenNest) {
        var scene=new RealScene(level,player.getUUID(),pos);
        return TermiteAlarm.breach(scene,pos,brokenNest==null?null:new RealHive(level,brokenNest,true),false);
    }

    /** An animal tore a wall at {@code at} (the {@code OpenMoundGoal} consumer). Nothing happens unless a player is near. */
    public static void tornBy(ServerLevel level,BlockPos at) {
        TermiteAlarm.breach(new RealScene(level,null,at),at,null,true);
    }

    /** A pangolin or a giant anteater fed: it takes up to ONE body within {@link TermiteAlarm#FED_RANGE} of {@code at}: gone, one
     *  worker fewer from that body's nest. No chase and no new goal. A soldier (the tear's own, which is how a bout's cap of 2 from a
     *  pangolin and 3 from an anteater comes about) is food; a young body is not; a body whose nest is gone or has no worker alive
     *  gives no meal. Returns whether it took one. */
    public static boolean takeOne(ServerLevel level,Vec3 at) {
        double r=TermiteAlarm.FED_RANGE;
        var box=new AABB(at.x-r,at.y-r,at.z-r,at.x+r,at.y+r,at.z+r);
        return takeOne(new Termite.LevelHome(level),level.getEntitiesOfClass(Termite.class,box,t->t.isAlive()&&!t.finished()),at);
    }
    /** Whether a body is a meal for a feed: a worker or a soldier (not a young one) of a nest that is there with a worker alive. */
    public static boolean meal(Termite.Home home,Termite t) {
        if(t.finished()||t.young()||t.nest()==null) return false;
        if(!home.loaded(t.nest())) return false;
        var be=home.nestAt(t.nest());
        return be!=null&&be.count(home.now())>0;
    }
    /** The same over a list of bodies and a {@link Termite.Home}: the nearest meal within range is eaten; at most one. */
    public static boolean takeOne(Termite.Home home,List<Termite> bodies,Vec3 at) {
        Termite best=null;double bestD=TermiteAlarm.FED_RANGE*TermiteAlarm.FED_RANGE;
        for(var t:bodies) {
            if(!meal(home,t)) continue;
            double d=t.position().distanceToSqr(at);
            if(d<=bestD) {best=t;bestD=d;}
        }
        if(best==null) return false;
        best.eatenBy(home);
        return true;
    }

    /** Registers the pass off the end of the server tick, and the alarm off a player's break. */
    public static void register() {
        PlayerBlockBreakEvents.AFTER.register((level,player,pos,state,be)->{
            if(!(level instanceof ServerLevel server)||!(player instanceof ServerPlayer sp)||sp.isSpectator()||!TermiteLife.family(state)) return;
            boolean nest=state.is(WorldgenContent.TERMITE_NEST);
            if(!TermiteAlarm.alarms(nest,Lodging.silkTouch(server,sp.getMainHandItem()),sp.isCreative())) return;
            brokeBlock(server,sp,pos,nest&&be instanceof TermiteNestBlockEntity n?n:null);
        });
        ServerTickEvents.END_SERVER_TICK.register(server->{
            if(!org.realisticworldgen.fabric.SpawnRates.custom())return;
            for(var level:server.getAllLevels()) {
                if(level.players().isEmpty()||!level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS))continue;
                long time=level.getGameTime();
                for(var player:level.players())
                    if(turn(time,player.getId())) pass(new RealWorld(level,player),player.getX(),player.getZ(),player.isSpectator());
            }
        });
    }
}
