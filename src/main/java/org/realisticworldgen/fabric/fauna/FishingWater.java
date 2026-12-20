package org.realisticworldgen.fabric.fauna;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.UniformContainerBase;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;


/** SMALL FAUNA 2.0.6 and SF-21. What a line catches in this mod's waters.
 *
 *  Vanilla's fishing table ({@code gameplay/fishing/fish}: cod, salmon, pufferfish, tropical fish) keeps all of its
 *  entries. This adds the mod's raw fish to the same pool, each under the loot condition
 *  {@code realistic_worldgen:fishing_water} with a water class, and the class is read from the hook's own column of the
 *  planet model (the 2.0.2 rules), so a brook trout comes out of a cold stream and never out of a mangrove, a herring out
 *  of a cold sea and a catfish out of a warm river. A world that is not ours (no planet model) has no class and the fish
 *  table is vanilla's.
 *
 *  <ul><li>{@link WaterClass#COLD_STREAM}: a river whose thermal is at most {@link MobSpawns#STREAM_WARMEST}.</li>
 *  <li>{@link WaterClass#WARM_RIVER}: a river warmer than that.</li>
 *  <li>{@link WaterClass#POND_LAKE}: standing fresh water above the sea.</li>
 *  <li>{@link WaterClass#COLD_SEA}: the ocean, at most the temperate band's edge.</li>
 *  <li>{@link WaterClass#MANGROVE}: the mangrove swamp (brackish).</li></ul>
 *
 *  Freezing water (thermal at or under {@link MobSpawns#FRESH_COLDEST}) and a warm sea have no class: only vanilla's fish. */
public final class FishingWater {
    private FishingWater() {}
    private static net.minecraft.resources.Identifier id(String path) {
        return net.minecraft.resources.Identifier.fromNamespaceAndPath(org.realisticworldgen.fabric.RealisticWorldgen.ID,path);
    }

    public enum WaterClass implements StringRepresentable {
        COLD_STREAM("cold_stream"),WARM_RIVER("warm_river"),POND_LAKE("pond_lake"),COLD_SEA("cold_sea"),MANGROVE("mangrove");
        public static final com.mojang.serialization.Codec<WaterClass> CODEC=StringRepresentable.fromEnum(WaterClass::values);
        private final String key;
        WaterClass(String key) {this.key=key;}
        @Override public String getSerializedName() {return key;}
    }

    /** One catch: the raw item and its weight inside vanilla's fish pool (cod 60, salmon 25, pufferfish 13, tropical fish 2). */
    public record Catch(Item item,int weight) {}

    /** The table. Disjoint where it matters: the sea fish are only in the sea, the stream fish only in streams. */
    public static Map<WaterClass,List<Catch>> table() {return table(MoreFaunaContent.live("sturgeon"));}
    /** The table, with the sturgeon's two catches (MF-B17: weight 2 in the cold stream and the warm river, never a pond, the sea or
     *  a mangrove) only when the sturgeon is on: a dark animal puts nothing in a fishing pool. */
    static Map<WaterClass,List<Catch>> table(boolean sturgeon) {
        var out=new EnumMap<WaterClass,List<Catch>>(WaterClass.class);
        var stream=new java.util.ArrayList<>(List.of(new Catch(BrookTroutContent.RAW_BROOK_TROUT,40),new Catch(SmallFaunaContent.RAW_MINNOW,15)));
        var river=new java.util.ArrayList<>(List.of(new Catch(CatfishContent.RAW_CATFISH,30),new Catch(EelContent.RAW_EEL,12),
                new Catch(SmallFaunaContent.RAW_MINNOW,12)));
        if(sturgeon) {
            stream.add(new Catch(SturgeonContent.RAW_STURGEON,2));
            river.add(new Catch(SturgeonContent.RAW_STURGEON,2));
        }
        out.put(WaterClass.COLD_STREAM,List.copyOf(stream));
        out.put(WaterClass.WARM_RIVER,List.copyOf(river));
        out.put(WaterClass.POND_LAKE,List.of(new Catch(SmallFaunaContent.RAW_YELLOW_PERCH,32),new Catch(SmallFaunaContent.RAW_BLUEGILL,32),
                new Catch(EelContent.RAW_EEL,6),new Catch(SmallFaunaContent.RAW_MINNOW,10),new Catch(PikeContent.RAW_PIKE,8)));
        out.put(WaterClass.COLD_SEA,List.of(new Catch(HerringContent.RAW_HERRING,36),new Catch(SmallFaunaContent.RAW_FLOUNDER,20)));
        out.put(WaterClass.MANGROVE,List.of(new Catch(SmallFaunaContent.RAW_ARCHERFISH,30)));
        return out;
    }
    /** The fish of one class, as a set. */
    public static Set<Item> fishOf(WaterClass water) {
        return table().get(water).stream().map(Catch::item).collect(Collectors.toSet());
    }

    // ---------------------------------------------------------------- the class of a column

    /** The class on its parts, pure. {@code ocean}: the column is under the sea; {@code river}: a channel carrying water
     *  above the sea; {@code lake}: a standing fresh surface above the sea. Mangrove wins, then the sea, then a lake, then a river. */
    public static WaterClass classify(boolean mangrove,boolean ocean,boolean river,boolean lake,double thermal) {
        if(mangrove) return WaterClass.MANGROVE;
        if(ocean) return thermal<=MobSpawns.HERRING_WARMEST?WaterClass.COLD_SEA:null;
        if(thermal<=MobSpawns.FRESH_COLDEST) return null;
        if(lake) return WaterClass.POND_LAKE;
        if(river) return thermal<=MobSpawns.STREAM_WARMEST?WaterClass.COLD_STREAM:WaterClass.WARM_RIVER;
        return null;
    }
    /** The class at a column of a planet model. */
    public static WaterClass classify(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        int sea=planet.config.seaLevel();
        boolean river=column.channelDistance()<MobSpawns.CHANNEL_MARGIN&&Double.isFinite(column.riverWater())&&column.riverWater()>sea+1;
        boolean lake=Double.isFinite(column.water())&&column.water()>sea+.01;
        boolean ocean=!river&&!lake&&column.height()<sea;
        return classify(MobSpawns.inMangrove(planet,blockX,blockZ),ocean,river,lake,MobSpawns.thermal(planet,blockX,blockZ));
    }
    /** The class where a hook floats, or null (not our world, or no class). */
    public static WaterClass classify(ServerLevel level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        return planet==null?null:classify(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- the loot condition and the hook

    /** {@code realistic_worldgen:fishing_water}: true when the hook (the loot origin) floats in this class of water. */
    public record Condition(WaterClass water) implements LootItemCondition.ContextUser {
        public static final MapCodec<Condition> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
                WaterClass.CODEC.fieldOf("class").forGetter(Condition::water)).apply(i,Condition::new));
        @Override public MapCodec<Condition> codec() {return CODEC;}
        @Override public Set<net.minecraft.util.context.ContextKey<?>> requiredContextParams() {return Set.of(LootContextParams.ORIGIN);}
        @Override public void validate(net.minecraft.world.level.storage.loot.ValidationContext context) {
            validateConstantConditions(context);
        }
        @Override public boolean test(LootContext context) {
            Vec3 origin=context.getOptional(LootContextParams.ORIGIN);
            return origin!=null&&classify(context.getLevel(),BlockPos.containing(origin))==water;
        }
    }

    /** The entries to add to vanilla's fish pool: one per catch, each under its class. */
    public static void addTo(LootPool.Builder pool) {
        for(var e:table().entrySet()) for(var c:e.getValue()) {
            UniformContainerBase.Builder<?> entry=LootItem.lootTableItem(c.item());
            entry.setWeight(c.weight());
            var water=e.getKey();
            entry.when(()->new Condition(water));
            pool.add(entry);
        }
    }

    /** Called once from {@code WorldgenContent.register()}. */
    public static void register() {
        Registry.register(BuiltInRegistries.LOOT_CONDITION_TYPE,id("fishing_water"),Condition.CODEC);
        LootTableEvents.MODIFY.register((key,builder,source,registries)->{
            if(key.equals(BuiltInLootTables.FISHING_FISH)) builder.modifyPools(FishingWater::addTo);
        });
    }
}
