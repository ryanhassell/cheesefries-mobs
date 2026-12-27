package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import org.realisticworldgen.fabric.HostOreContent;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.RockContent;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/** BIG FAUNA BF-G1 (2.8, 1.0 "block changes, all through NaturalSite"). THE GATE EVERY BLOCK CHANGE BY AN ANIMAL PASSES. The
 *  wallow, the seep, the pushed tree and the worn trail change blocks in a world a player builds in, so each asks here first,
 *  and is refused when:
 *  <ul>
 *  <li>{@code mobGriefing} is off ({@link Verdict#GRIEFING_OFF});</li>
 *  <li>any block within {@link #RADIUS} of the site is not natural ({@link Verdict#UNNATURAL}): a plank, a cobblestone wall,
 *      a brick path, a torch, a polished or cut stone, a farm, a persistent leaf. The whitelist is {@link #natural}: logs
 *      (unstripped), leaves with {@code persistent=false}, grass, dirt, sand, gravel, clay and mud, the GENERATED stone kinds
 *      only (stone, deepslate, granite, diorite, andesite, basalt, blackstone, tuff, calcite, sandstone, terracotta, the ores
 *      and the mod's own generated rocks; never cobblestone, mossy cobblestone, any brick, or polished, cut, chiseled or
 *      smooth stone), plants, snow, ice and water (never lava);</li>
 *  <li>the chunk is not loaded around the site ({@link Verdict#UNLOADED});</li>
 *  <li>the kind of change has reached its per-chunk or its per-day cap on this game day ({@link Verdict#CHUNK_CAP},
 *      {@link Verdict#DAY_CAP}), counted in the level's {@link SiteLedger}.</li>
 *  </ul>
 *  {@link #check} asks; {@link #claim} asks and, if the answer is {@link Verdict#OK}, counts the change against the caps. A
 *  change that vanilla does not undo is then booked with {@link SiteLedger#schedule}.
 *
 *  <p>The rule is pure on {@code (griefing, the blocks, the counts)} ({@link #verdict}). Generic: no animal is named; another
 *  program adds a natural block of its own with {@link #allow}. */
public final class NaturalSite {
    private NaturalSite() {}

    /** The radius, in blocks, of the cube that must be natural. */
    public static final int RADIUS=3;
    /** A game day, as {@link SiteLedger#DAY_TICKS}. */
    public static final long DAY_TICKS=SiteLedger.DAY_TICKS;

    public enum Verdict {
        OK,GRIEFING_OFF,UNNATURAL,UNLOADED,CHUNK_CAP,DAY_CAP;
        public boolean ok() {return this==OK;}
    }

    /** What one kind of change may do: how many per chunk and per level on one game day. */
    public record Quota(String kind,int perChunk,int perDay) {
        public Quota {
            if(kind==null||kind.isBlank()||perChunk<1||perDay<perChunk) throw new IllegalArgumentException("bad quota "+kind);
        }
    }

    // ---------------------------------------------------------------- what is natural

    /** Vanilla blocks (by path) that worldgen lays: soils, loose and generated rock, snow and ice, water plants. */
    private static final Set<String> VANILLA=Set.of(
            "stone","deepslate","granite","diorite","andesite","basalt","blackstone","tuff","calcite","sandstone","red_sandstone",
            "cinnabar","sulfur","potent_sulfur","terracotta","bedrock","dripstone_block","pointed_dripstone",
            "grass_block","dirt","coarse_dirt","podzol","rooted_dirt","mycelium","moss_block","mud","packed_mud","clay","gravel",
            "sand","red_sand","dirt_path","mangrove_roots","muddy_mangrove_roots",
            "snow","snow_block","powder_snow","ice","packed_ice","blue_ice",
            "water","bubble_column","vine","kelp","kelp_plant","seagrass","tall_seagrass","sugar_cane","cactus","bamboo",
            "bamboo_sapling","glow_lichen","hanging_roots","moss_carpet","leaf_litter","brown_mushroom","red_mushroom",
            "sweet_berry_bush","dead_bush","short_grass","tall_grass","fern","large_fern","lily_pad");
    /** The mod's own generated rocks and plants (by path, in the mod's namespace). Polished and cut kinds are different ids. */
    private static final Set<String> MOD=Set.of(
            "gypsum","dolerite","halite","karst","peridotite","serpentinite","limestone","marble","slate","shale","gneiss","breccia",
            "gabbro","anorthosite","phosphorite","skarn",
            "gabbro_nickel_ore","anorthosite_titanium_ore","phosphorite_apatite_ore","skarn_tungsten_ore",
            // The protection gate needs exact terrain IDs. Building blocks can share stone or ore tags.
            "mica_schist","dolostone","dunite","rhyolite","granitic_pegmatite",
            "mica_schist_cobaltite_ore","mica_schist_graphite_ore","mica_schist_kyanite_ore",
            "dolostone_barite_ore","dolostone_celestine_ore","dolostone_rhodochrosite_ore","dolostone_pyrolusite_ore",
            "dunite_magnesite_ore","sandstone_zircon_ore","sandstone_monazite_ore",
            "granite_molybdenite_ore","granite_bismuthinite_ore","rhyolite_topaz_ore",
            "granitic_pegmatite_spodumene_ore","granitic_pegmatite_columbite_ore","granitic_pegmatite_tourmaline_ore",
            "travertine","restio","erica","protea","duckweed","sphagnum_moss","cotton_grass","bulrush");
    /** The mod's gilded (brushable) sediments, {@code realistic_worldgen:gilded}. */
    private static final TagKey<Block> GILDED_TAG=TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"gilded"));
    private static final List<Predicate<BlockState>> EXTRA=new CopyOnWriteArrayList<>();

    /** Another program's natural block (a plant or rock of its own). Never a player-made block. */
    public static void allow(Predicate<BlockState> natural) {EXTRA.add(natural);}
    /** Removes what {@link #allow} added (tests). */
    public static void clearAllowed() {EXTRA.clear();}

    /** Whether a block state is something worldgen or nature put there. */
    public static boolean natural(BlockState state) {
        if(state.isAir()) return true;
        Block block=state.getBlock();
        if(block instanceof LiquidBlock) return state.getFluidState().is(Fluids.WATER);
        var key=BuiltInRegistries.BLOCK.getKey(block);
        String path=key.getPath();
        if(key.getNamespace().equals("minecraft")) {
            if(VANILLA.contains(path)) return true;
            if(path.endsWith("_ore")) return true;
            if(path.endsWith("_terracotta")) return !path.endsWith("glazed_terracotta");
            if(state.is(BlockTags.FLOWERS)||state.is(BlockTags.SAPLINGS)) return true;
        } else if(key.getNamespace().equals(RealisticWorldgen.ID)) {
            if(MOD.contains(path)) return true;
            // host ores (granite_copper_ore and the rest) wear their host rock, so they are worldgen too
            if(HostOreContent.oreOf(block)!=null) return true;
            // the mod's sands, gravels and gilded sediments (the cobblestone one is a built block, so it stays refused)
            if(state.is(RockContent.SANDS_TAG)||state.is(RockContent.GRAVELS_TAG)) return true;
            if(state.is(GILDED_TAG)&&!path.endsWith("cobblestone")) return true;
        }
        // trees of ANY namespace: the mod adds its own logs and fronds to the vanilla tags
        if(state.is(BlockTags.LOGS)) return !path.startsWith("stripped_")&&!path.endsWith("_wood")&&!path.endsWith("_hyphae");
        if(state.is(BlockTags.LEAVES)) {
            return !state.hasProperty(BlockStateProperties.PERSISTENT)||!state.getValue(BlockStateProperties.PERSISTENT);
        }
        if(plant(block)) return true;
        for(var extra:EXTRA) if(extra.test(state)) return true;
        return false;
    }
    /** A plant of any namespace that is not a crop. */
    private static boolean plant(Block block) {
        return block instanceof VegetationBlock&&!(block instanceof CropBlock)&&!(block instanceof StemBlock)
                &&!(block instanceof AttachedStemBlock)&&!(block instanceof NetherWartBlock);
    }

    // ---------------------------------------------------------------- the verdict

    /** The pure rule: the order is griefing, the blocks, the caps. {@code blocksNatural} says whether every block of the
     *  cube is natural, {@code loaded} whether the cube is loaded. */
    public static Verdict verdict(boolean griefing,boolean loaded,boolean blocksNatural,int usedInChunk,int usedOnDay,Quota quota) {
        if(!griefing) return Verdict.GRIEFING_OFF;
        if(!loaded) return Verdict.UNLOADED;
        if(!blocksNatural) return Verdict.UNNATURAL;
        if(usedInChunk>=quota.perChunk()) return Verdict.CHUNK_CAP;
        if(usedOnDay>=quota.perDay()) return Verdict.DAY_CAP;
        return Verdict.OK;
    }

    /** The first block within {@link #RADIUS} of {@code at} that is not natural, or null. Unloaded chunks answer
     *  {@code at} itself (check {@link #loaded} first). */
    public static BlockPos firstUnnatural(LevelReader level,BlockPos at) {
        for(var p:BlockPos.betweenClosed(at.offset(-RADIUS,-RADIUS,-RADIUS),at.offset(RADIUS,RADIUS,RADIUS))) {
            if(!natural(level.getBlockState(p))) return p.immutable();
        }
        return null;
    }
    /** Whether every chunk the cube touches is loaded. */
    public static boolean loaded(LevelReader level,BlockPos at) {
        return level.hasChunkAt(at.offset(-RADIUS,0,-RADIUS))&&level.hasChunkAt(at.offset(RADIUS,0,RADIUS))
                &&level.hasChunkAt(at.offset(-RADIUS,0,RADIUS))&&level.hasChunkAt(at.offset(RADIUS,0,-RADIUS));
    }

    /** Asks without counting. {@code griefing} is the level's {@code mobGriefing}. */
    public static Verdict check(boolean griefing,LevelReader level,BlockPos at,Quota quota,SiteLedger ledger,long gameTime) {
        if(!griefing) return Verdict.GRIEFING_OFF;
        boolean loaded=loaded(level,at);
        boolean natural=loaded&&firstUnnatural(level,at)==null;
        long day=SiteLedger.day(gameTime);
        return verdict(true,loaded,natural,ledger.used(quota.kind(),chunk(at),day),
                ledger.usedOnDay(quota.kind(),day),quota);
    }
    /** Asks, and on {@link Verdict#OK} counts the change against the caps. */
    public static Verdict claim(boolean griefing,LevelReader level,BlockPos at,Quota quota,SiteLedger ledger,long gameTime) {
        var verdict=check(griefing,level,at,quota,ledger,gameTime);
        if(verdict.ok()&&!ledger.count(quota.kind(),chunk(at),SiteLedger.day(gameTime))) return Verdict.DAY_CAP;
        return verdict;
    }

    /** The chunk key a change is counted under. */
    public static long chunk(BlockPos at) {return ChunkPos.pack(at.getX()>>4,at.getZ()>>4);}

    /** The game's {@code mobGriefing}. */
    public static boolean griefing(ServerLevel level) {return level.getGameRules().get(GameRules.MOB_GRIEFING);}
    /** {@link #check} for a server level: its griefing rule, its ledger and its clock. */
    public static Verdict check(ServerLevel level,BlockPos at,Quota quota) {
        return check(griefing(level),level,at,quota,SiteLedger.of(level),level.getGameTime());
    }
    /** {@link #claim} for a server level. */
    public static Verdict claim(ServerLevel level,BlockPos at,Quota quota) {
        return claim(griefing(level),level,at,quota,SiteLedger.of(level),level.getGameTime());
    }
}
