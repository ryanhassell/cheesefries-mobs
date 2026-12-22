package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.realisticworldgen.fabric.mob.GnawTreeGoal;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.ToLongFunction;

/** RIVER-LIFE 3.11, THE RULES OF A BEAVER'S FORESTRY. Which trees a colony may take, how they come down, and how a
 *  stump grows back. Pure on a {@link LevelReader} (or {@link LevelAccessor} for the two functions that write), so the
 *  tests drive it on a fake world; the only game-state reads are in {@link #gate}, {@link #judgeAt} and the
 *  {@code regrow(ServerLevel, key)} wrapper.
 *
 *  <h2>Natural trees only</h2>
 *  A tree is taken only if it was not put there by a player: the top log has at least {@link #LEAF_MIN} leaf blocks with
 *  {@code LeavesBlock.PERSISTENT == false} within {@link #LEAF_REACH}; the tree's chunk has been inhabited for less than
 *  {@link #INHABITED_LIMIT} ticks (trees grown from a player's saplings also have non-persistent leaves, so tree farms
 *  and planted avenues fail this test, not the leaf one); and no block of {@link #SHY_OF} (beds, doors, chests, fences,
 *  torches, planks, saplings, farmland and the like) stands in a box centred on the STUMP -- {@link #SHY_RADIUS} to every
 *  side horizontally, from {@code stump.y - 2} to {@code stump.y + tall + 2} -- or in the three-wide strip along the
 *  planned lay path. The box is centred on the stump, not the crown, so a ground-level fence, a cabin wall and a
 *  treehouse at mid-trunk are all seen.
 *
 *  <h2>Gentle felling</h2>
 *  {@link #fell} clears only leaves with {@code PERSISTENT == false} (the old fall cleared every leaf within three
 *  blocks of the trunk, which destroyed a player's hedge) and the lying trunk stops short of any shy-of block.
 *
 *  <h2>Caps, rules, regrowth</h2>
 *  Two trees a colony a day and 60 in its life are the ledger's ({@link BeaverForestryLedger}). The rule
 *  {@code realistic_worldgen:beaver_forestry} false stops felling and stripping only; {@code minecraft:mob_griefing} false
 *  stops every beaver block write, regrowth included ({@link #gate}). A ledger stump older than {@link #REGROW_AFTER}
 *  ticks becomes its species' sapling on the colony's {@link #REGROW_EVERY}-tick count, only if the block there is still
 *  the gnawed stump and the cell above is air. */
public final class BeaverForestry {
    private BeaverForestry() {}

    /** The chunk's inhabited time, in ticks, at or over which a tree is a player's neighbour and is left alone. */
    public static final long INHABITED_LIMIT=DuckweedLife.INHABITED_LIMIT;
    /** A ledger stump older than this regrows; the check is run every {@link #REGROW_EVERY} ticks of the colony. */
    public static final long REGROW_AFTER=72_000L;
    public static final int REGROW_EVERY=2400;
    /** The shy-of box: horizontal radius round the stump, blocks below the stump and above the top log. */
    public static final int SHY_RADIUS=8,SHY_BELOW=2,SHY_ABOVE=2;
    /** The lay strip: half-width either side of the lay path (3 wide), and the rows of it above and below each trunk cell. */
    public static final int STRIP_HALF=1,STRIP_BELOW=1,STRIP_ABOVE=2;
    /** Natural-tree test: at least {@code LEAF_MIN} non-persistent leaves within {@code LEAF_REACH} of the top log. */
    public static final int LEAF_MIN=3,LEAF_REACH=2;
    /** How far the lay path is planned for the strip scan, the same 14 blocks a tallest trunk lies. */
    public static final int PATH_MAX=GnawTreeGoal.TALLEST;
    /** How far from the trunk the fall clears natural leaves. */
    public static final int CLEAR=3;

    public static final TagKey<Block> SHY_OF=TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"beaver_shy_of"));

    /** Why a tree or a colony is refused. NONE is a yes. */
    public enum Refusal {NONE,PERSISTENT_LEAVES,INHABITED,SHY_OF,DAILY_CAP,LIFETIME_CAP,RULE_OFF}

    /** A refusal and the block or position that caused it (the top log, the stump, or the shy-of block). */
    public record Verdict(Refusal refusal,BlockPos at) {
        public static final Verdict OK=new Verdict(Refusal.NONE,null);
        public boolean ok() {return refusal==Refusal.NONE;}
    }

    // ---------------------------------------------------------------- is this a natural tree

    /** A leaf block that grew rather than being placed: {@code PERSISTENT} false. A leaf without the property is not
     *  counted (the safe side). */
    public static boolean natural(BlockState leaf) {
        return leaf.is(BlockTags.LEAVES)&&leaf.hasProperty(LeavesBlock.PERSISTENT)&&!leaf.getValue(LeavesBlock.PERSISTENT);
    }
    /** Non-persistent leaves within {@link #LEAF_REACH} of {@code top}, stopping once {@code LEAF_MIN} are found. */
    public static int naturalLeaves(LevelReader level,BlockPos top) {
        int found=0;
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-LEAF_REACH;dx<=LEAF_REACH;dx++) for(int dz=-LEAF_REACH;dz<=LEAF_REACH;dz++) for(int dy=-LEAF_REACH;dy<=LEAF_REACH;dy++) {
            if(natural(level.getBlockState(cursor.set(top.getX()+dx,top.getY()+dy,top.getZ()+dz)))&&++found>=LEAF_MIN) return found;
        }
        return found;
    }
    /** How many logs stand in a column above the stump, at most {@link #PATH_MAX}. */
    public static int height(LevelReader level,BlockPos stump) {
        int tall=0;
        for(int up=1;up<=PATH_MAX;up++) {
            if(!level.getBlockState(stump.above(up)).is(BlockTags.LOGS)) break;
            tall++;
        }
        return tall;
    }

    // ---------------------------------------------------------------- the lay path

    /** The block a lying log goes in at this column: on top of the ground, within a block of the last one, or null where
     *  the trunk would have to float or be buried. */
    public static Integer surface(LevelReader level,BlockPos.MutableBlockPos cursor,int x,int z,int was) {
        for(int dy=1;dy>=-1;dy--) {
            int y=was+dy;
            if(!level.getBlockState(cursor.set(x,y-1,z)).isSolid()) continue;
            var here=level.getBlockState(cursor.set(x,y,z));
            if(here.isAir()||here.canBeReplaced()) return y;
        }
        return null;
    }
    /** The cells a trunk dropped toward {@code way} lies in, following the ground, up to {@code length}. With
     *  {@code stopShort} the path ends before the first cell whose strip holds a shy-of block. */
    public static List<BlockPos> layPath(LevelReader level,BlockPos stump,int length,Direction way,boolean stopShort) {
        var out=new ArrayList<BlockPos>();
        var cursor=new BlockPos.MutableBlockPos();
        int y=stump.getY();
        for(int step=1;step<=length;step++) {
            int x=stump.getX()+way.getStepX()*step,z=stump.getZ()+way.getStepZ()*step;
            Integer on=surface(level,cursor,x,z,y);
            if(on==null) break;
            var at=new BlockPos(x,on,z);
            if(stopShort&&stripShy(level,at,way)!=null) break;
            y=on;
            out.add(at);
        }
        return out;
    }
    /** The first shy-of block in the three-wide strip across one cell of the lay path, or null. */
    public static BlockPos stripShy(LevelReader level,BlockPos at,Direction way) {
        var side=way.getClockWise();
        var cursor=new BlockPos.MutableBlockPos();
        for(int s=-STRIP_HALF;s<=STRIP_HALF;s++) for(int dy=-STRIP_BELOW;dy<=STRIP_ABOVE;dy++) {
            cursor.set(at.getX()+side.getStepX()*s,at.getY()+dy,at.getZ()+side.getStepZ()*s);
            if(level.getBlockState(cursor).is(SHY_OF)) return cursor.immutable();
        }
        return null;
    }

    // ---------------------------------------------------------------- the verdict

    /** The shy-of scan box round a stump, inclusive: {@link #SHY_RADIUS} either way horizontally, from
     *  {@code stump.y - SHY_BELOW} to {@code stump.y + tall + SHY_ABOVE}. */
    public static BoundingBox shyBox(BlockPos stump,int tall) {
        return new BoundingBox(stump.getX()-SHY_RADIUS,stump.getY()-SHY_BELOW,stump.getZ()-SHY_RADIUS,
                stump.getX()+SHY_RADIUS,stump.getY()+tall+SHY_ABOVE,stump.getZ()+SHY_RADIUS);
    }
    /** The first shy-of block in the stump-centred box, then in the lay strip, or null. */
    public static BlockPos shyBlock(LevelReader level,BlockPos stump,int tall,List<BlockPos> path,Direction way) {
        var box=shyBox(stump,tall);
        var cursor=new BlockPos.MutableBlockPos();
        for(int y=box.minY();y<=box.maxY();y++) for(int x=box.minX();x<=box.maxX();x++) for(int z=box.minZ();z<=box.maxZ();z++) {
            if(level.getBlockState(cursor.set(x,y,z)).is(SHY_OF)) return cursor.immutable();
        }
        for(var at:path) {
            var shy=stripShy(level,at,way);
            if(shy!=null) return shy;
        }
        return null;
    }
    /** Whether a colony may take THIS tree, cheapest test first: natural leaves, inhabited chunk, then the shy-of scan.
     *  {@code inhabited} gives the inhabited time of the chunk holding a position (Long.MAX_VALUE if it is not loaded). */
    public static Verdict judge(LevelReader level,ToLongFunction<BlockPos> inhabited,BlockPos stump,Direction way) {
        int tall=height(level,stump);
        var top=stump.above(Math.max(1,tall));
        if(tall<1||naturalLeaves(level,top)<LEAF_MIN) return new Verdict(Refusal.PERSISTENT_LEAVES,top);
        if(inhabited.applyAsLong(stump)>=INHABITED_LIMIT) return new Verdict(Refusal.INHABITED,stump);
        var shy=shyBlock(level,stump,tall,layPath(level,stump,PATH_MAX,way,false),way);
        if(shy!=null) return new Verdict(Refusal.SHY_OF,shy);
        return Verdict.OK;
    }
    /** {@link #judge} on a live level: the stump's chunk's inhabited time, or "inhabited" if the chunk is not loaded. */
    public static Verdict judgeAt(ServerLevel level,BlockPos stump,Direction way) {
        return judge(level,at->level.hasChunkAt(at)?level.getChunkAt(at).getInhabitedTime():Long.MAX_VALUE,stump,way);
    }

    // ---------------------------------------------------------------- rules and caps

    /** The two switches: {@code beaver_forestry} (cutting and stripping) and {@code mob_griefing} (every block write). */
    public static boolean allowed(boolean forestryRule,boolean mobGriefing) {return forestryRule&&mobGriefing;}
    public static boolean griefing(ServerLevel level) {return level.getGameRules().get(GameRules.MOB_GRIEFING);}
    public static boolean forestryRule(ServerLevel level) {return level.getGameRules().get(RiverLifeContent.BEAVER_FORESTRY);}
    public static BeaverForestryLedger ledger(ServerLevel level) {return level.getDataStorage().computeIfAbsent(BeaverForestryLedger.TYPE);}
    /** May this colony fell (or strip) another tree right now: rules on, and under the daily and lifetime caps. */
    public static Refusal gate(ServerLevel level,long colony) {
        if(!allowed(forestryRule(level),griefing(level))) return Refusal.RULE_OFF;
        return ledger(level).cap(colony,level.getGameTime());
    }
    public static boolean mayCut(ServerLevel level,long colony) {return gate(level,colony)==Refusal.NONE;}
    public static boolean exhausted(ServerLevel level,long colony) {return ledger(level).exhausted(colony);}

    /** The ledger key of a beaver with no dam yet: the 64-block region it stands in, at a y no keystone can have. */
    public static long wanderKey(BlockPos at) {
        return new BlockPos((at.getX()>>6)<<6,-2048,(at.getZ()>>6)<<6).asLong();
    }

    // ---------------------------------------------------------------- stripping (RL-21)

    /** May a colony strip a lying log right now: the forestry rule AND mob_griefing on. The daily felling cap is a cap on
     *  TREES and does not stop the stripping of a trunk already down; a spent lifetime cap does not either. */
    public static boolean mayStrip(ServerLevel level) {return allowed(forestryRule(level),griefing(level));}

    /** Which lying log of a felling this is, counted from the stump: bit {@code along - 1} of the stripped mask, or -1
     *  where the position is not on the trunk's own line. */
    public static int bitOf(BeaverForestryLedger.Felling felling,BlockPos at) {
        var stump=BlockPos.of(felling.stump());
        int along=(at.getX()-stump.getX())*felling.way().getStepX()+(at.getZ()-stump.getZ())*felling.way().getStepZ();
        if(along<1||along>felling.length()||along>24) return -1;
        return along-1;
    }

    /** THE BARK COMES OFF ONE LOG. Turns the lying log at {@code at} into its stripped form on the same axis, records the
     *  bit in the ledger of whichever of {@code colonies} listed it, and leaves nought or one layer of
     *  {@code wood_chips} on a side of it (about two in three). Does nothing, and says false, where the log is not a
     *  listed lying log, is already stripped or has no stripped form. */
    public static boolean stripAt(LevelAccessor level,BeaverForestryLedger ledger,long[] colonies,BlockPos at,
                                  net.minecraft.util.RandomSource random) {
        if(!BeaverWorks.mayBuild(level)) return false;
        var state=level.getBlockState(at);
        var stripped=StripMap.strip(state);
        if(stripped==null||!BeaverWorks.lyingLog(level,at)) return false;
        long owner=0;
        BeaverForestryLedger.Felling on=null;
        for(long key:colonies) {
            on=BeaverWorks.fellingAt(ledger.fellings(key),at);
            if(on!=null) {owner=key;break;}
        }
        if(on==null) return false;
        level.setBlock(at,stripped,Block.UPDATE_ALL);
        int bit=bitOf(on,at);
        if(bit>=0) ledger.markStripped(owner,on.stump(),bit);
        chipsBeside(level,at,stripped,random);
        return true;
    }
    /** Nought or one layer of chips on a free side of a stripped trunk, never on the trunk's own line. */
    private static void chipsBeside(LevelAccessor level,BlockPos at,BlockState log,net.minecraft.util.RandomSource random) {
        if(random.nextInt(3)==0) return;
        var axis=BeaverWorks.axisOf(log);
        var sides=new ArrayList<Direction>();
        for(var way:Direction.Plane.HORIZONTAL) if(way.getAxis()!=axis) sides.add(way);
        int first=random.nextInt(sides.size());
        for(int i=0;i<sides.size();i++) {
            var to=at.relative(sides.get((first+i)%sides.size()));
            var here=level.getBlockState(to);
            if(!here.isAir()&&!(here.getBlock() instanceof WoodChipsBlock)&&!here.is(Blocks.WATER)) continue;
            if(here.getBlock() instanceof WoodChipsBlock&&here.getValue(WoodChipsBlock.CHIPS)>=WoodChipsBlock.MOST) continue;
            if(!level.getBlockState(to.below()).isFaceSturdy(level,to.below(),Direction.UP)) continue;
            boolean wet=level.getFluidState(to).isSourceOfType(net.minecraft.world.level.material.Fluids.WATER);
            level.setBlock(to,WoodChipsBlock.more(here,wet),Block.UPDATE_ALL);
            return;
        }
    }

    // ---------------------------------------------------------------- felling

    /** The species of a tree, by the registry name of its log. */
    public static Identifier species(BlockState wood) {return BuiltInRegistries.BLOCK.getKey(wood.getBlock());}

    /** THE TREE COMES DOWN, GENTLY, TOWARD {@code way}, AND LIES THERE. Takes the standing trunk, clears only the
     *  NATURAL leaves within {@link #CLEAR} of it, leaves the pointed stump and lays the trunk along the ground as far as
     *  the way is clear (never into a shy-of strip). Returns the ledger entry. */
    public static BeaverForestryLedger.Felling fell(LevelAccessor level,BlockPos stump,Direction way,long gameTime) {
        int tall=height(level,stump);
        var wood=level.getBlockState(stump.above(1));
        if(!wood.is(BlockTags.LOGS)) wood=Blocks.OAK_LOG.defaultBlockState();
        // Each block goes without letting water run (RunningWater#clear): a trunk standing in a pond is closed over by
        // the pond, a leaf dipped in a stream keeps its place if taking it would open the stream's side.
        var cursor=new BlockPos.MutableBlockPos();
        for(int up=1;up<=tall;up++) {
            var at=stump.above(up);
            RunningWater.clear(level,at,Block.UPDATE_ALL);
            for(int dx=-CLEAR;dx<=CLEAR;dx++) for(int dz=-CLEAR;dz<=CLEAR;dz++) for(int dy=-1;dy<=CLEAR;dy++) {
                var leaf=cursor.set(at.getX()+dx,at.getY()+dy,at.getZ()+dz);
                if(natural(level.getBlockState(leaf))) RunningWater.clear(level,leaf.immutable(),Block.UPDATE_ALL);
            }
        }
        level.setBlock(stump,StreamLife.GNAWED_STUMP.defaultBlockState()
                .setValue(GnawedStumpBlock.GNAW,GnawedStumpBlock.FELLED),Block.UPDATE_ALL);
        var lying=wood.hasProperty(RotatedPillarBlock.AXIS)?wood.setValue(RotatedPillarBlock.AXIS,way.getAxis()):wood;
        var path=layPath(level,stump,tall,way,true);
        for(var at:path) level.setBlock(at,lying,Block.UPDATE_ALL);
        level.playSound(null,stump,SoundEvents.WOOD.breakSound().orElseThrow().value(),SoundSource.NEUTRAL,1.4F,.6F);
        return new BeaverForestryLedger.Felling(stump.asLong(),way,path.size(),species(wood),gameTime,0);
    }

    // ---------------------------------------------------------------- regrowth

    /** The sapling of a log species by name ({@code x_log} or {@code x_wood} to {@code x_sapling}, same namespace), or
     *  null where the game has none. Vanilla mangroves regrow from propagules. */
    public static Block sapling(Identifier species) {
        String path=species.getPath(),stem;
        if(path.endsWith("_log")) stem=path.substring(0,path.length()-4);
        else if(path.endsWith("_wood")) stem=path.substring(0,path.length()-5);
        else return null;
        if(stem.equals("mangrove")&&species.getNamespace().equals("minecraft")) return Blocks.MANGROVE_PROPAGULE;
        return BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath(species.getNamespace(),stem+"_sapling")).orElse(null);
    }

    /** Use the planted form, with the same age as a propagule placed by hand. */
    static BlockState regrowth(Identifier species) {
        var plant=sapling(species);
        if(plant==null) return null;
        var young=plant.defaultBlockState();
        return plant==Blocks.MANGROVE_PROPAGULE?young.setValue(MangrovePropaguleBlock.AGE,4):young;
    }

    /** Regrows every ledger stump of this colony that is old enough: only if the block is still the gnawed stump and the
     *  cell above is air, then it becomes the species' sapling. A stump a player has taken or changed is simply
     *  forgotten; a stump with something above it waits for the next count. Returns how many saplings were planted. */
    public static int regrow(LevelAccessor level,BeaverForestryLedger ledger,long colony,long gameTime) {
        int planted=0;
        // A second tree can fall at the same spot before the first entry expires.
        // Only the newest felling at each position owns the stump, including in older saves.
        var seen=new HashSet<Long>();
        for(var felling:ledger.fellings(colony).reversed()) {
            if(!seen.add(felling.stump())||gameTime-felling.felledAt()<REGROW_AFTER) continue;
            var at=BlockPos.of(felling.stump());
            // A felling can lie outside the dam's survey. Keep its entry until the stump can be checked.
            if(level instanceof ServerLevel server&&server.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4)==null)
                continue;
            var state=level.getBlockState(at);
            if(!GnawedStumpBlock.felled(state)) {ledger.forget(colony,felling.stump());continue;}
            if(!level.getBlockState(at.above()).isAir()) {
                // Waits, but never for ever: a stump with something standing on it for two regrow ages is let go.
                if(gameTime-felling.felledAt()>2*REGROW_AFTER) ledger.forget(colony,felling.stump());
                continue;
            }
            var young=regrowth(felling.species());
            if(young!=null&&young.canSurvive(level,at)) {
                if(level.setBlock(at,young,Block.UPDATE_ALL)) planted++;
                else if(gameTime-felling.felledAt()<=2*REGROW_AFTER) continue;
            }
            ledger.forget(colony,felling.stump());
        }
        return planted;
    }
    /** {@link #regrow} for a live colony, behind {@code mob_griefing}. */
    public static int regrow(ServerLevel level,long colony) {
        if(!griefing(level)) return 0;
        return regrow(level,ledger(level),colony,level.getGameTime());
    }
}
