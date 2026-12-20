package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.server.level.ServerLevel;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A recent local shower brings a few collectible worms up through the soil.
 * The planet stock already has its own rain pool, so it skips this near-player pass. */
public final class WormRain {
    private WormRain() {}

    /** Ticks after the rain stops during which worms are still put down (the ground is wet). */
    public static final int AFTER_RAIN=1200;
    /** The tick hook writes the clock this often. */
    public static final int NOTE_EVERY=20;

    /** The last game time it was raining at each player's place, by player id. */
    private static final Map<UUID,Long> LAST_RAIN=new HashMap<>();
    /** The stock's {@code at} is the player's own block; the player is found within this many blocks of it. */
    private static final double PLAYER_NEAR=4;

    /** The pure rule: it rains here now, or it last rained under {@link #AFTER_RAIN} ticks ago (a never-rained clock is
     *  {@code Long.MIN_VALUE}). */
    public static boolean wet(boolean rainingHere,long now,long lastRain) {
        return rainingHere||(lastRain!=Long.MIN_VALUE&&now-lastRain>=0&&now-lastRain<AFTER_RAIN);
    }

    /** The stock row's {@code when}: wet ground at the player's place. */
    public static boolean wet(ServerLevel level,BlockPos at) {
        boolean here=level.isRainingAt(at);
        if(here) return true;
        var player=level.getNearestPlayer(at.getX()+.5,at.getY(),at.getZ()+.5,PLAYER_NEAR,false);
        return wet(false,level.getGameTime(),player==null?Long.MIN_VALUE:LAST_RAIN.getOrDefault(player.getUUID(),Long.MIN_VALUE));
    }

    /** Records that it rains at this player now. Public so a test drives the clock. */
    public static void note(UUID player,long time) {LAST_RAIN.put(player,time);}
    public static void forget(UUID player) {LAST_RAIN.remove(player); SHOWERS.remove(player);}
    public static void clear() {LAST_RAIN.clear(); SHOWERS.clear();}
    public static int tracked() {return LAST_RAIN.size();}

    record Shower(BlockPos centre,long time) {
        boolean damp(BlockPos pos,long now) {
            long x=(long)pos.getX()-centre.getX(),z=(long)pos.getZ()-centre.getZ();
            return x*x+z*z<=48*48&&wet(false,now,time);
        }
    }
    private static final Map<UUID,Shower> SHOWERS=new HashMap<>();
    static final int LOCAL_LIMIT=4;

    static boolean exposedSoil(ServerLevel level,BlockPos pos) {
        return level.getBlockState(pos).isAir()&&level.getBlockState(pos.below()).is(SmallFaunaContent.WORM_SOIL)
                &&level.getHeight(Heightmap.Types.MOTION_BLOCKING,pos.getX(),pos.getZ())==pos.getY()
                &&level.canSeeSky(pos)&&level.getBiome(pos).value().warmEnoughToRain(pos,level.getSeaLevel());
    }

    static boolean natural(ServerLevel level,BlockPos pos) {
        if(!exposedSoil(level,pos)) return false;
        if(level.isRainingAt(pos)) return true;
        for(var shower:SHOWERS.values()) if(shower.damp(pos,level.getGameTime())) return true;
        return false;
    }

    // A player can wait indoors through a shower. Sample the sky over the roof,
    // then only bring worms up at exposed soil in the patch that actually got wet.
    static void observe(ServerLevel level,UUID id,BlockPos at) {
        long now=level.getGameTime();
        var sky=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,at);
        if(level.isRainingAt(sky)) {
            note(id,now);
            SHOWERS.put(id,new Shower(sky,now));
        }
    }

    static int surface(ServerLevel level,BlockPos at,Shower shower) {
        long now=level.getGameTime();
        if(shower==null||now<=shower.time()||!shower.damp(at,now)
                ||!level.getGameRules().get(GameRules.SPAWN_MOBS))return 0;
        var near=level.getEntitiesOfClass(Earthworm.class,new AABB(at).inflate(24,12,24));
        int count=0;
        for(int i=0;i<20&&near.size()<LOCAL_LIMIT&&count<2;i++) {
            var q=at.offset(level.getRandom().nextInt(25)-12,0,level.getRandom().nextInt(25)-12);
            if(!level.hasChunkAt(q)||!shower.damp(q,now))continue;
            var pos=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,q);
            double dist=pos.distSqr(at);
            if(dist<9||dist>196||Math.abs(pos.getY()-at.getY())>6||!exposedSoil(level,pos)
                    ||level.isRainingAt(pos)||!level.getWorldBorder().isWithinBounds(pos)) continue;
            if(near.stream().anyMatch(other->other.blockPosition().distSqr(pos)<4))continue;
            var worm=new Earthworm(SmallFaunaContent.EARTHWORM,level);
            worm.setPos(pos.getX()+.5,pos.getY()+.01,pos.getZ()+.5);
            if(level.addFreshEntity(worm)) {
                count++;
                near.add(worm);
            }
        }
        return count;
    }

    static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(level->{
            if(level.dimension()!=Level.OVERWORLD||level.getGameTime()%NOTE_EVERY!=0) return;
            for(var player:level.players()) {
                if(!player.isAlive()||player.isSpectator())continue;
                var id=player.getUUID();
                var at=player.blockPosition();
                observe(level,id,at);
                if(level.getGameTime()%100==0&&!VanillaWildlife.custom(level))surface(level,at,SHOWERS.get(id));
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->forget(handler.player.getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server->clear());
    }
}
