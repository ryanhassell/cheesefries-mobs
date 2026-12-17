package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.realisticworldgen.fabric.fauna.CanaryContent;
import org.realisticworldgen.planet.LimnicLakes;
import org.realisticworldgen.planet.VolcanicGas;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** PROSPECTING FAUNA 16 (PF-CAN-B). The held cage's air read. One read (two probes: feet and eyes, plus one limnic surface lookup) per
 *  {@link CanaryAir#EVERY} ticks per player who holds a caged canary in the hotbar or an offhand, however many cages he holds; a player with
 *  none costs one comparison a tick and nothing more. The state goes onto every cage held (only when it changes), and the sprite follows
 *  it ({@code items/caged_canary.json} selects on {@link CanaryContent#STATE}). Nothing here reads a deposit, a position list or a
 *  block: only {@code VolcanoUnrest.concentration} and the limnic surface, the two functions that harm. */
public final class CanaryService {
    private CanaryService() {}

    /** The caged canaries a player holds: the hotbar and the offhand, in that order. */
    public static List<ItemStack> held(Player player) {
        var out=new ArrayList<ItemStack>(2);
        var inv=player.getInventory();
        for(int i=0;i<9;i++) {
            var stack=inv.getItem(i);
            if(stack.is(CanaryContent.CAGED_CANARY)) out.add(stack);
        }
        var off=player.getOffhandItem();
        if(off.is(CanaryContent.CAGED_CANARY)) out.add(off);
        return out;
    }

    public static CanaryAir.State stateOf(ItemStack cage) {
        var s=cage.get(CanaryContent.STATE);
        return s==null?CanaryAir.State.SINGING:s;
    }
    /** Sets the state on a cage only when it differs (a component change is a stack update; nothing is sent while it holds). */
    public static boolean setState(ItemStack cage,CanaryAir.State state) {
        if(stateOf(cage)==state) return false;
        cage.set(CanaryContent.STATE,state);
        return true;
    }

    /** One player's read, from the world: the state for one tracker. Used by the tick below. */
    static CanaryAir.Reading readOf(ServerPlayer player) {
        var level=player.level();
        if(!(level.getChunkSource().getGenerator() instanceof PlanetChunkGenerator generator)) return CanaryAir.Reading.CLEAN;
        var model=generator.model();
        var gas=model.volcanicGas();
        int bx=player.getBlockX(),bz=player.getBlockZ();
        var chunk=gas.chunk(Math.floorDiv(bx,16),Math.floorDiv(bz,16));
        double surface=Double.NEGATIVE_INFINITY;
        if(level.getBiome(player.blockPosition()).is(LimnicGas.LIMNIC_GAS_BIOME)) surface=LimnicLakes.of(model).surface(bx,bz);
        return CanaryAir.read(player.getY(),player.getEyeY(),
                y->VolcanoUnrest.scaled(level,chunk,VolcanicGas.concentration(chunk,bx,y,bz)),surface);
    }

    /** One pass of one player: nothing at all when he holds no cage, else exactly ONE read (two probes) however many cages he holds, and the
     *  state it gives. Pure over the supplier, so a test counts the reads. */
    public static CanaryAir.State pass(int cages,java.util.function.Supplier<CanaryAir.Reading> read,CanaryAir.Tracker tracker) {
        if(cages<=0) return null;
        return tracker.step(read.get());
    }

    private static final Map<UUID,CanaryAir.Tracker> TRACKERS=new HashMap<>();

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server->{
            long tick=server.getTickCount();
            for(ServerPlayer player:server.getPlayerList().getPlayers()) {
                if(!CanaryAir.due(tick,player.getId())) continue;
                var cages=held(player);
                if(cages.isEmpty()) {TRACKERS.remove(player.getUUID());continue;}
                var tracker=TRACKERS.computeIfAbsent(player.getUUID(),id->new CanaryAir.Tracker());
                var state=pass(cages.size(),()->readOf(player),tracker);
                boolean changed=false;
                for(var cage:cages) changed|=setState(cage,state);
                if(state==CanaryAir.State.SINGING&&player.getRandom().nextInt(4)==0) {
                    player.level().playSound(null,player.getX(),player.getEyeY(),player.getZ(),SoundEvents.PARROT_IMITATE_PHANTOM,
                            SoundSource.NEUTRAL,.4F,1.9F+player.getRandom().nextFloat()*.1F);
                }
                if(changed) player.containerMenu.broadcastChanges();
            }
            if(TRACKERS.size()>server.getPlayerList().getPlayerCount()*2)
                TRACKERS.keySet().removeIf(id->server.getPlayerList().getPlayer(id)==null);
        });
    }
}
