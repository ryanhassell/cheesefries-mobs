package org.realisticworldgen.fabric;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** RIVER-LIFE 3.11 (RL-21), WHAT A BEAVER'S TEETH TURN A LOG INTO. {@code x_log -> stripped_x_log},
 *  {@code x_wood -> stripped_x_wood}, and the same for stems and hyphae (the fungal woods) and the bamboo block, in any
 *  namespace: built once from {@link BuiltInRegistries#BLOCK} by NAME, so it needs no API a mod would have to provide and
 *  it covers every mod wood that names its stripped form the way the game does. A wood with no stripped form is simply
 *  not in the map, and {@link #stripped} treats it as already done so a beaver never waits for a strip that cannot come.
 *
 *  The bark is food and the stripped wood is building material: {@code WorksGoal} hauls only {@link #stripped} logs. */
public final class StripMap {
    private StripMap() {}

    /** The endings of a wood's name that have a stripped form, the bamboo block excepted (it has no ending to cut). */
    private static final String[] ENDINGS={"_log","_wood","_stem","_hyphae"};
    private static final String STRIPPED="stripped_";

    private static volatile Map<Block,Block> map;
    private static volatile Set<Block> results;

    /** The stripped form of a registry path, or null: {@code oak_log -> stripped_oak_log}. Already stripped names and
     *  names with no wood ending have none. */
    public static String strippedPath(String path) {
        if(path.startsWith(STRIPPED)) return null;
        if(path.equals("bamboo_block")) return STRIPPED+path;
        for(var ending:ENDINGS) if(path.endsWith(ending)&&path.length()>ending.length()) return STRIPPED+path;
        return null;
    }

    /** The map over the given block names, with {@code get} answering a block by name (null where there is none). Pure,
     *  so the tests drive it with a handful of invented mod woods. */
    public static Map<Block,Block> build(Collection<Identifier> names,Function<Identifier,Block> get) {
        var out=new HashMap<Block,Block>();
        for(var name:names) {
            var to=strippedPath(name.getPath());
            if(to==null) continue;
            var from=get.apply(name);
            var into=get.apply(Identifier.fromNamespaceAndPath(name.getNamespace(),to));
            if(from!=null&&into!=null&&from!=into) out.put(from,into);
        }
        return Map.copyOf(out);
    }

    /** The live map, built on first use from the block registry. */
    public static Map<Block,Block> map() {
        var m=map;
        if(m==null) {
            m=build(BuiltInRegistries.BLOCK.keySet(),name->BuiltInRegistries.BLOCK.getOptional(name).orElse(null));
            results=new HashSet<>(m.values());
            map=m;
        }
        return m;
    }

    /** Whether this log can be stripped: it has a stripped form. */
    public static boolean strippable(BlockState state) {return map().containsKey(state.getBlock());}

    /** The stripped form of a log, with its axis, or null when it has none. */
    public static BlockState strip(BlockState state) {
        var to=map().get(state.getBlock());
        return to==null?null:to.withPropertiesOf(state);
    }

    /** Whether this log is ready to be hauled: it IS a stripped form, or it has no stripped form to become. */
    public static boolean stripped(BlockState state) {
        map();
        return results.contains(state.getBlock())||!map.containsKey(state.getBlock());
    }
}
