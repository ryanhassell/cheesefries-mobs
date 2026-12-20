package org.realisticworldgen.fabric.mob;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Server-thread ownership of automatic placements. A player leaving does not unload other players' chunks.
 * Tracking stops when a chunk hides, but an unsaved animal can resume tracking as the very same object.
 * Remember its owner without keeping that hidden object alive or charging it against travel. */
public final class StockOwners<T extends Entity> {
    private record Owner(ResourceKey<Level> dimension,UUID player) {}
    private final Map<Owner,LandStock.LiveSet<T>> active=new HashMap<>();
    private final Map<Entity,Owner> owners=new WeakHashMap<>();
    private final Class<T> type;

    public StockOwners(Class<T> type) {this.type=type;}

    public void register() {
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,level)->untrack(entity));
        ServerEntityEvents.ENTITY_LOAD.register((entity,level)->resume(entity,level));
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{active.clear();owners.clear();});
    }

    public void add(ServerLevel level,UUID player,T entity) {
        var owner=new Owner(level.dimension(),player);
        owners.put(entity,owner);
        active.computeIfAbsent(owner,key->new LandStock.LiveSet<>()).add(entity.getUUID(),entity);
    }

    void untrack(Entity entity) {
        var owner=entity.isRemoved()?owners.remove(entity):owners.get(entity);
        if(owner==null)return;
        var live=active.get(owner);
        if(live==null)return;
        live.remove(entity.getUUID());
        if(live.size()==0)active.remove(owner);
    }

    void resume(Entity entity,ServerLevel level) {
        var owner=owners.get(entity);
        if(owner!=null&&owner.dimension()==level.dimension())add(level,owner.player(),type.cast(entity));
    }

    /** Empty lookups retain no player state. Register successful placements through add. */
    public LandStock.LiveSet<T> live(ServerLevel level,UUID player) {
        var set=active.get(new Owner(level.dimension(),player));
        return set==null?new LandStock.LiveSet<>():set;
    }

    public Collection<LandStock.LiveSet<T>> sets() {return active.values();}
}
