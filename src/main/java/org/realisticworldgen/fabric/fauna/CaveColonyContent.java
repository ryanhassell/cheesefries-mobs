package org.realisticworldgen.fabric.fauna;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.lang.ref.WeakReference;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

public final class CaveColonyContent {
    private CaveColonyContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    private static EntityType<CaveColony> type(String name) {
        return EntityType.Builder.<CaveColony>of(CaveColony::new,MobCategory.MISC)
                .sized(2F,1F).clientTrackingRange(10).updateInterval(2).noSave()
                .build(ResourceKey.create(Registries.ENTITY_TYPE,id(name)));
    }
    public static final EntityType<CaveColony> BATS=type("bat_colony");
    public static final EntityType<CaveColony> OILBIRDS=type("oilbird");
    public static final OilbirdNest NEST=new OilbirdNest(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK,id("oilbird_nest"))).noCollision().noOcclusion().strength(.2F).noLootTable());
    public static final net.minecraft.world.item.Item FAT=new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("oilbird_fat"))));
    static void register() {
        Registry.register(BuiltInRegistries.BLOCK,id("oilbird_nest"),NEST);
        Registry.register(BuiltInRegistries.ITEM,id("oilbird_fat"),FAT);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.INGREDIENTS)
                .register(tab->tab.accept(FAT));
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("bat_colony"),BATS);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("oilbird"),OILBIRDS);
        ServerTickEvents.END_LEVEL_TICK.register(CaveColonyContent::tick);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(BATS,CaveColony.createAttributes());
        FabricDefaultAttributeRegistry.register(OILBIRDS,CaveColony.createAttributes());
    }
    private static final Map<ServerLevel,Colonies> worlds=new WeakHashMap<>();
    private static void tick(ServerLevel level) {
        if(level.getGameTime()%5!=0||level.players().isEmpty())return;
        boolean spawn=org.realisticworldgen.fabric.SpawnRates.custom()&&level.getGameTime()%20==0
                &&level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS);
        Colonies current;
        synchronized(worlds){current=worlds.get(level);}
        if(current!=null) {
            current.refresh(level);
            if(spawn)current.visit(level);
            return;
        }
        if(!spawn)return;
        var model=MobSpawns.planet(level);
        if(model==null)return;
        Colonies colonies;
        synchronized(worlds) {colonies=worlds.computeIfAbsent(level,x->new Colonies(model));}
        colonies.visit(level);
    }
    private static final class Colonies {
        private final CompletableFuture<List<CaveFlight.Path>> flights;
        // A freshly added flock can be in a loaded chunk before the UUID lookup
        // exposes it. Track the actual entity through that interval. A weak value
        // also avoids retaining the ServerLevel through its own cache.
        private final Map<CaveFlight.Path,WeakReference<CaveColony>> active=new HashMap<>();
        private final int seed;
        Colonies(PlanetModel model) {
            seed=Long.hashCode(model.seed);
            flights=CompletableFuture.supplyAsync(()->ColonyRoutes.plan(model).stream().map(CaveFlight.Path::new).toList());
        }
        void refresh(ServerLevel level) {
            var it=active.values().iterator();
            while(it.hasNext()) {
                var flock=it.next().get();
                if(flock!=null&&flock.isAlive()) {
                    if(!level.isPositionEntityTicking(flock.blockPosition()))flock.updateDistant();
                    if(flock.isAlive())continue;
                }
                it.remove();
            }
        }
        void visit(ServerLevel level) {
            if(!flights.isDone()||flights.isCompletedExceptionally())return;
            for(var path:flights.getNow(List.of())) {
                if(active.containsKey(path))continue;
                var sample=path.at(level.getDefaultClockTime());
                if(sample.phase()==CaveFlight.Phase.AWAY)continue;
                var at=sample.at();
                var pos=BlockPos.containing(at);
                if(!level.hasChunkAt(pos)||level.getNearestPlayer(at.x,at.y,at.z,148,false)==null
                        ||CaveFlight.clear(level,at)==null)continue;
                var type=path.route().kind()==ColonyRoutes.Kind.BATS?BATS:OILBIRDS;
                var flock=type.create(level,EntitySpawnReason.NATURAL);
                if(flock==null)continue;
                flock.place(path,seed^Integer.rotateLeft(path.route().room().segment()*1640531527,9));
                if(level.addFreshEntity(flock))active.put(path,new WeakReference<>(flock));
            }
        }
    }
}
