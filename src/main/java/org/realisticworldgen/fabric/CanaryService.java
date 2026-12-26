package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.realisticworldgen.fabric.fauna.CanaryContent;
import org.realisticworldgen.planet.LimnicLakes;
import org.realisticworldgen.planet.VolcanicGas;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** PROSPECTING FAUNA 16 (PF-CAN-B). The held cage's air read. One read (two probes: feet and eyes, plus one limnic surface lookup) per
 *  {@link CanaryAir#EVERY} ticks per player who holds a caged canary in the hotbar or an offhand, however many cages he holds; a player with
 *  none costs one comparison a tick and nothing more. Each bird recovers separately (only changes are sent), and the sprite follows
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

    private static CanaryAir.Reading sample(int cages,java.util.function.Supplier<CanaryAir.Reading> read) {
        return cages>0?read.get():null;
    }

    /** One carrier's reading applied to a single bird. */
    public static CanaryAir.State pass(int cages,java.util.function.Supplier<CanaryAir.Reading> read,CanaryAir.Tracker tracker) {
        var reading=sample(cages,read);
        return reading==null?null:tracker.step(reading);
    }

    /** Retain clocks only for a player's current hotbar and offhand. A new stack can carry
     *  a saved DOWN state, but cannot inherit another bird's clean-air countdown. */
    static final class HeldBirds {
        private final Map<ItemStack,CanaryAir.Tracker> birds=new IdentityHashMap<>(10);
        private boolean singing;
        private int under;

        boolean update(List<ItemStack> cages,java.util.function.Supplier<CanaryAir.Reading> read) {
            var reading=sample(cages.size(),read);
            // All cages share the carrier's limnic exposure, even when a stack is replaced.
            int previousUnder=under;
            under=0;
            birds.keySet().retainAll(cages);
            boolean changed=false;
            singing=false;
            for(var cage:cages) {
                var tracker=birds.computeIfAbsent(cage,s->new CanaryAir.Tracker(stateOf(s),previousUnder));
                var state=tracker.step(reading);
                under=tracker.under();
                changed|=setState(cage,state);
                singing|=state==CanaryAir.State.SINGING;
            }
            return changed;
        }
    }

    /** Read the completed sample only. DOWN persists while the bird recovers in clean air. */
    static Component report(CanaryAir.Tracker tracker) {
        String key="item.realistic_worldgen.caged_canary.";
        return switch(tracker.shown()) {
            case SINGING -> Component.translatableWithFallback(key+"singing","The canary is singing.").withStyle(ChatFormatting.GREEN);
            case SILENT -> Component.translatableWithFallback(key+"silent","The canary has gone quiet. Watch for gas.").withStyle(ChatFormatting.YELLOW);
            case DROOPED -> Component.translatableWithFallback(key+"drooped","The canary is drooping. Move to clean air.").withStyle(ChatFormatting.GOLD);
            case DOWN -> tracker.clean()==0
                    ?Component.translatableWithFallback(key+"down","The canary is down. Move to clean air.").withStyle(ChatFormatting.RED)
                    :Component.translatableWithFallback(key+"recovering","The canary is recovering. Stay in clean air for %s s.",
                            Math.ceilDiv(CanaryAir.RECOVER-tracker.clean(),20)).withStyle(ChatFormatting.AQUA);
        };
    }

    static void inspect(Player player,CanaryAir.Tracker tracker) {
        if(!player.isUsingItem()||!player.isSecondaryUseActive()||!player.isAlive()||player.isSpectator())return;
        var cage=player.getUseItem();
        if(!cage.isEmpty()&&cage.getItem() instanceof CanaryContent.CagedItem&&player.getItemInHand(player.getUsedItemHand())==cage)
            player.sendOverlayMessage(report(tracker));
    }

    public static void register() {
        // A replacement player can compare equal to the old entity. Never tie a live
        // recovery clock to the lifetime of that old instance.
        Map<UUID,HeldBirds> trackers=new HashMap<>();
        ServerLifecycleEvents.SERVER_STOPPED.register(server->trackers.clear());
        ServerTickEvents.END_SERVER_TICK.register(server->{
            long tick=server.getTickCount();
            var players=server.getPlayerList();
            if(!trackers.isEmpty()) trackers.keySet().removeIf(id->{
                var carrier=players.getPlayer(id);
                return carrier==null||!carrier.isAlive();
            });
            for(ServerPlayer player:players.getPlayers()) {
                if(!CanaryAir.due(tick,player.getId())||!player.isAlive()) continue;
                var cages=held(player);
                if(cages.isEmpty()) {trackers.remove(player.getUUID());continue;}
                var held=trackers.computeIfAbsent(player.getUUID(),id->new HeldBirds());
                boolean changed=held.update(cages,()->readOf(player));
                var inspected=held.birds.get(player.getUseItem());
                if(inspected!=null)inspect(player,inspected);
                if(held.singing&&player.getRandom().nextInt(4)==0) {
                    player.level().playSound(null,player.getX(),player.getEyeY(),player.getZ(),WildlifeSounds.CANARY_SONG,
                            SoundSource.NEUTRAL,.4F,1F+player.getRandom().nextFloat()*.065F);
                }
                if(changed) player.containerMenu.broadcastChanges();
            }
        });
    }
}
