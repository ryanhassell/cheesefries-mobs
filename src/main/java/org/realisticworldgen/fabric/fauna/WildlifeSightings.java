package org.realisticworldgen.fabric.fauna;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** Only first locations are new save data. Vanilla advancement criteria remain authoritative
 * for discovery, including partial progress in worlds explored before the Atlas existed. */
final class WildlifeSightings {
    private WildlifeSightings() {}

    record Place(Identifier dimension,int x,int z) {
        static final Codec<Place> CODEC=RecordCodecBuilder.create(i->i.group(
                Identifier.CODEC.fieldOf("dimension").forGetter(Place::dimension),
                Codec.INT.fieldOf("x").forGetter(Place::x),
                Codec.INT.fieldOf("z").forGetter(Place::z)
        ).apply(i,Place::new));
    }

    record Locations(Map<String,Place> positions) {
        static final Locations EMPTY=new Locations(Map.of());
        static final Codec<Locations> CODEC=Codec.unboundedMap(Codec.STRING,Place.CODEC)
                .xmap(Locations::new,Locations::positions);
        Locations {positions=Map.copyOf(positions);}

        Locations first(String key,Place place) {
            if(positions.containsKey(key)||positions.size()>=WildlifePages.LIMIT) return this;
            var next=new HashMap<>(positions);
            next.put(key,place);
            return new Locations(next);
        }

        WildlifePages.Row row(String key,boolean seen) {
            var place=seen?positions.get(WildlifeMigration.locationKey(key)):null;
            if(place==null||place.dimension().toString().length()>128)
                return new WildlifePages.Row(key,seen,"",0,0);
            return new WildlifePages.Row(key,true,place.dimension().toString(),place.x(),place.z());
        }
    }

    private static AttachmentType<Locations> locations;
    static void install(Identifier common,Identifier rare) {
        locations=AttachmentRegistry.create(Identifier.fromNamespaceAndPath("realistic_worldgen","wildlife_locations"),
                builder->builder.persistent(Locations.CODEC).copyOnDeath());
        PayloadTypeRegistry.clientboundPlay().register(WildlifePages.TYPE,WildlifePages.CODEC);
        ServerPlayConnectionEvents.JOIN.register((listener,sender,server)->sync(listener.player,common,rare));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server,resources,success)->{
            if(success) for(var player:server.getPlayerList().getPlayers()) sync(player,common,rare);
        });
    }

    private static void sync(ServerPlayer player,Identifier common,Identifier rare) {
        // Advancement conversion also runs for players who cannot receive book packets.
        var target=(AttachmentTarget)player;
        var previous=target.getAttachedOrElse(locations,Locations.EMPTY);
        var places=WildlifeMigration.transfer(player,common,rare,previous);
        if(places!=previous) target.setAttached(locations,places);
        if(!ServerPlayNetworking.canSend(player,WildlifePages.TYPE)) return;
        var rows=new ArrayList<WildlifePages.Row>();
        var registry=player.level().getServer().getAdvancements();
        for(var id:new Identifier[]{common,rare}) {
            var entry=registry.get(id);
            if(entry==null) continue;
            var progress=player.getAdvancements().getOrStartProgress(entry);
            for(String criterion:entry.value().criteria().keySet()) {
                String key=id.equals(rare)?criterion+".shiny":criterion;
                if(rows.size()>=WildlifePages.LIMIT) break;
                if(!WildlifePages.valid(key)) continue;
                var earned=progress.getCriterion(criterion);
                rows.add(places.row(key,earned!=null&&earned.isDone()));
            }
        }
        ServerPlayNetworking.send(player,new WildlifePages(true,rows));
    }

    static void observed(ServerPlayer player,Entity mob,String key,boolean justEarned) {
        var target=(AttachmentTarget)player;
        var old=target.getAttachedOrElse(locations,Locations.EMPTY);
        String locationKey=WildlifeMigration.locationKey(key);
        if(old.positions.containsKey(locationKey)&&!justEarned) return;
        var next=old.first(locationKey,new Place(mob.level().dimension().identifier(),mob.getBlockX(),mob.getBlockZ()));
        if(next!=old) target.setAttached(locations,next);
        // Repeated observation, including standing still pointing at a moving animal,
        // must never track it live, dirty the player's save, or send duplicate packets.
        if((next!=old||justEarned)&&player.connection!=null&&ServerPlayNetworking.canSend(player,WildlifePages.TYPE))
            ServerPlayNetworking.send(player,new WildlifePages(false,java.util.List.of(next.row(key,true))));
    }
}
