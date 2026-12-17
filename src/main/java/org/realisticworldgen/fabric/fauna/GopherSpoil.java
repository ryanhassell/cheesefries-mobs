package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.StringRepresentable;
import org.realisticworldgen.planet.Deposits;
import org.realisticworldgen.planet.HostOreTable;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntFunction;

public final class GopherSpoil {
    private GopherSpoil() {}

    /** The seven tiles' families. EARTH: all soil, or a block in no family (air, water, player-built). */
    public enum Rock implements StringRepresentable {
        EARTH,GRANITE,STONE,DARK,LIME,SAND,GREEN;
        @Override public String getSerializedName() {return name().toLowerCase(Locale.ROOT);}
    }
    /** The four chip overlays and none. */
    public enum Chips implements StringRepresentable {
        NONE,RUST,GREEN,DARK,BRIGHT;
        @Override public String getSerializedName() {return name().toLowerCase(Locale.ROOT);}
    }

    /** The blocks below the surface block that are read: depth 1 is the block under the grass or dirt, depth 8 the eighth. */
    public static final int FIRST_DEPTH=1,LAST_DEPTH=8;

    /** What one read found. */
    public record Reading(Rock rock,Chips chips) {
        public static final Reading EARTH=new Reading(Rock.EARTH,Chips.NONE);
    }

    private static String mc(String path) {return "minecraft:"+path;}
    private static String rw(String path) {return "realistic_worldgen:"+path;}

    /** Soil: skipped by the read. Anything that is not soil and is in no family ends the read as EARTH (air, water, a player's planks). */
    public static final List<String> SOIL=List.of(mc("grass_block"),mc("dirt"),mc("coarse_dirt"),mc("podzol"),mc("rooted_dirt"),mc("mud"),mc("clay"),
            mc("gravel"),mc("sand"),mc("red_sand"),mc("moss_block"),mc("mycelium"),mc("dirt_path"),mc("farmland"),mc("snow_block"),mc("powder_snow"));

    /** The rock blocks of each family (the plan's list; names without a block in the registry are simply never met). */
    public static final Map<Rock,List<String>> ROCKS=Map.of(
            Rock.GRANITE,List.of(mc("granite"),rw("gneiss"),rw("greisen")),
            Rock.STONE,List.of(mc("stone"),mc("cobblestone"),mc("mossy_cobblestone"),mc("andesite"),mc("diorite"),rw("quartzite")),
            Rock.DARK,List.of(mc("basalt"),mc("smooth_basalt"),mc("blackstone"),mc("tuff"),mc("deepslate"),mc("cobbled_deepslate"),rw("dolerite"),
                    rw("breccia"),rw("slate"),rw("shale"),mc("cinnabar"),rw("jaspilite")),
            Rock.LIME,List.of(rw("limestone"),mc("calcite"),rw("karst"),rw("marble"),rw("skarn"),rw("gypsum"),rw("halite")),
            Rock.SAND,List.of(mc("sandstone"),mc("red_sandstone"),mc("terracotta"),rw("laterite")),
            Rock.GREEN,List.of(rw("serpentinite"),rw("peridotite")));

    private static Chips chipsOf(Deposits.Ore ore) {
        return switch(ore) {
            case IRON,REDSTONE -> Chips.RUST;
            case COPPER,EMERALD -> Chips.GREEN;
            case COAL -> Chips.DARK;
            case GOLD,DIAMOND,LAPIS -> Chips.BRIGHT;
            // main's NO-3 mod ores: the chip class follows the ore's own mark colour in its installed tile (GopherSpoilTests.everyModOreChipClassMatchesItsTile):
            // coal-like fuels, cassiterite (dark brown) and uraninite (black) dark; zinc's ochre, ruby and garnet's reds rust; jade green; the pale and blue marks bright
            case LIGNITE,ANTHRACITE,TIN,URANIUM -> Chips.DARK;
            case RUBY,GARNET,ZINC -> Chips.RUST;
            case JADE -> Chips.GREEN;
            case LEAD,SILVER,FLUORITE,SAPPHIRE,PLATINUM,OPAL -> Chips.BRIGHT;
        };
    }

    private static final Map<String,Rock> ROCK_OF=new HashMap<>();
    private static final Map<String,Chips> CHIPS_OF=new HashMap<>();
    static {
        for(var e:ROCKS.entrySet()) for(var id:e.getValue()) ROCK_OF.put(id,e.getKey());
        // the host ores: the host's family, the ore's chips
        for(var row:HostOreTable.ROWS) {
            var host=ROCK_OF.get(row.hostBlockId());
            if(host!=null) ROCK_OF.put(row.blockId(),host);
            CHIPS_OF.put(row.blockId(),chipsOf(row.ore()));
        }
        // the mod ores' pairs (HostOreTable.MOD_ROWS): the host's family, the ore's own chips
        for(var row:HostOreTable.MOD_ROWS) {
            var host=ROCK_OF.get(row.hostBlockId());
            if(host!=null) ROCK_OF.put(row.blockId(),host);
            CHIPS_OF.put(row.blockId(),chipsOf(Deposits.Ore.byId(row.ore())));
        }
        // the vanilla ores (the original eight only: a mod ore has no stone or deepslate block): stone-hosted in stone, the deepslate ones in deepslate;
        // cinnabar itself is rock the redstone-coloured chips mark
        for(var ore:Deposits.Ore.values()) {
            if(ore.ordinal()>Deposits.Ore.EMERALD.ordinal()) continue;
            var plain=mc(ore.id()+"_ore"); var deep=mc("deepslate_"+ore.id()+"_ore");
            ROCK_OF.put(plain,Rock.STONE);ROCK_OF.put(deep,Rock.DARK);
            CHIPS_OF.put(plain,chipsOf(ore));CHIPS_OF.put(deep,chipsOf(ore));
        }
        CHIPS_OF.put(mc("cinnabar"),Chips.RUST);
    }

    public static Rock rockOf(String blockId) {return ROCK_OF.getOrDefault(blockId,Rock.EARTH);}
    public static Chips chipsOf(String blockId) {return CHIPS_OF.getOrDefault(blockId,Chips.NONE);}
    public static boolean isSoil(String blockId) {return SOIL.contains(blockId);}
    /** Every block id that has a family, and every one that gives chips, for the tags and the tests. */
    public static Map<String,Rock> rockTable() {return Map.copyOf(ROCK_OF);}
    public static Map<String,Chips> chipsTable() {return Map.copyOf(CHIPS_OF);}

    /** The read, pure over the id of the block at each depth (1 to {@link #LAST_DEPTH}; null or "" is nothing there): the first block that is not
     *  soil decides the ROCK; the CHIPS are those of the first block within the depth that gives chips (an ore, from that block down), so ore a block or
     *  two under the first rock still shows. A first non-soil block in no family is EARTH with no chips, the same as all soil. */
    public static Reading read(IntFunction<String> idAtDepth) {return read(idAtDepth,LAST_DEPTH);}
    /** The same read to a given last depth: the one body of the read, so a census may ask how the answer moves with the depth while the game calls the form above
     *  with its own {@link #LAST_DEPTH}. */
    public static Reading read(IntFunction<String> idAtDepth,int lastDepth) {
        for(int d=FIRST_DEPTH;d<=lastDepth;d++) {
            var id=idAtDepth.apply(d);
            if(id==null||id.isEmpty()||isSoil(id)) continue;
            var rock=rockOf(id);
            if(rock==Rock.EARTH) return Reading.EARTH;
            for(int e=d;e<=lastDepth;e++) {
                var ore=idAtDepth.apply(e);
                if(ore==null||ore.isEmpty()) continue;
                var chips=chipsOf(ore);
                if(chips!=Chips.NONE) return new Reading(rock,chips);
            }
            return new Reading(rock,Chips.NONE);
        }
        return Reading.EARTH;
    }

    public static String idOf(BlockState state) {return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();}

    /** The read over a world: {@code surface} is the grass or dirt block under the mound's cell. */
    public static Reading read(net.minecraft.world.level.BlockGetter level,BlockPos surface) {
        return read(d->idOf(level.getBlockState(surface.below(d))));
    }
}
