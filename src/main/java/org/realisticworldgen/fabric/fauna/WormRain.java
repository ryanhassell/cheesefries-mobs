package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** SMALL FAUNA 2.17 (SF-17). Rain puts worms down. This is the stock row's TIME rule: worms are put down while it rains above
 *  the player, and for {@link #AFTER_RAIN} ticks after the rain has stopped (the ground is still wet). Everything else, the
 *  stock's own look every 100 ticks per player, up to {@link Earthworm#AT_ONCE} per look, on top faces of
 *  {@code #realistic_worldgen:worm_soil} with sky above and no snow, 6 to 24 blocks away, never more than the WORMS pool of
 *  {@link SmallFaunaBudget}, and not where the column is too cold or too dry ({@code MobSpawns.wormGroundColumn}), is the
 *  generic stock's ({@link SmallFaunaStock}); there is no second timer and no scan here.
 *
 *  What this class keeps is one number per PLAYER: the game time at which it last rained where that player stood. The planet's
 *  rain is a local storm cell (the dimension-wide flag says nothing about a player's own sky), so a tick hook asks
 *  {@code isRainingAt} at each player every {@link #NOTE_EVERY} ticks and writes the clock; a stock that was full while it rained
 *  still knows when the rain stopped. The map holds at most the players online (a leaver is dropped, the server stopping clears it). */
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
    public static void forget(UUID player) {LAST_RAIN.remove(player);}
    public static void clear() {LAST_RAIN.clear();}
    public static int tracked() {return LAST_RAIN.size();}

    /** Registered from {@link SmallFaunaContent#earthworm()}. */
    static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(level->{
            if(level.getGameTime()%NOTE_EVERY!=0) return;
            for(var player:level.players())
                if(player.isAlive()&&level.isRainingAt(player.blockPosition())) note(player.getUUID(),level.getGameTime());
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->forget(handler.player.getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server->clear());
    }
}
