package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.realisticworldgen.fabric.wood.Hollows;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import org.realisticworldgen.fabric.wood.Wood;
import org.realisticworldgen.planet.BeaverColonies;
import org.realisticworldgen.planet.BeaverFelling;
import org.realisticworldgen.planet.Noise;
import org.realisticworldgen.planet.PlanetModel;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** BEAVER-DAMS-V2, BV-6. FALLEN TREES ROUND A COLONY, in vanilla's own shape.
 *
 *  From play: "they also spawn with these cut down logs, take those away and do fallen logs instead. like a bunch of
 *  trees in the area become fallen log vanilla structures." The colony no longer lays gnawed stumps or poles
 *  (BV-5). Instead, once the trees have grown, a share of the standing trees within {@link BeaverColonies#FELL_REACH}
 *  blocks of a colony's water come down -- the trunk and its own crown of leaves -- and vanilla's configured
 *  {@code minecraft:fallen_<species>_tree} is placed at the trunk's base, exactly as vanilla's own forests lay them: a
 *  stump where the tree stood and a log lying a couple of blocks off.
 *
 *  <h2>Deterministic, from the trunk's own column</h2>
 *  Whether a tree falls is one draw from the model's seed, the nearest colony and the trunk's column
 *  ({@link BeaverColonies#fells}), so no chunk's order can change it. The share by distance is
 *  {@link BeaverColonies#fellChance}.
 *
 *  <h2>Left standing</h2>
 *  A species with no vanilla fallen tree (dark oak, pale oak, acacia, cherry, mangrove); a 2x2 trunk; a tree with a bee nest
 *  in its crown; a trunk not on soil; a base under the colony's crest (the pond's own margin).
 *
 *  <h2>When it runs</h2>
 *  Immediately BEFORE {@link TreeHollowDecoration#place}, so no hollow or bee snag is ever cut into a tree that then falls.
 *  The canopy provenance capture ({@link SeasonalCanopyWriteCapture}) sees the removals by itself: its mixins record every
 *  chunk {@code setBlockState} that changes a block it owns, and this runs inside its scope. */
public final class BeaverFellingDecoration {
    private BeaverFellingDecoration() {}

    /** How far from the trunk a log of the tree may be (and still be the tree's), how high, and the most logs one tree has. */
    static final int TREE_SPREAD=6,TREE_HIGH=32,LOG_MOST=900;
    /** The ledger for the census line: trees seen in reach, felled, and left standing by reason; felled per colony. */
    static final AtomicLong SEEN=new AtomicLong(),FELLED=new AtomicLong(),NO_FEATURE=new AtomicLong(),THICK=new AtomicLong(),
            BEES=new AtomicLong(),NO_SOIL=new AtomicLong(),LOW=new AtomicLong(),LUCK=new AtomicLong();
    static final ConcurrentHashMap<Integer,AtomicInteger> PER_COLONY=new ConcurrentHashMap<>();

    static void place(WorldGenLevel level,ChunkAccess chunk,PlanetModel model,ChunkGenerator generator) {
        int minX=chunk.getPos().getMinBlockX(),minZ=chunk.getPos().getMinBlockZ();
        var rule=BeaverColonies.of(model);
        if(!rule.mayReach(minX,minZ)) return;
        int r=BeaverColonies.FELL_REACH;
        var colonies=rule.near(minX-r,minZ-r,minX+15+r,minZ+15+r);
        if(colonies.isEmpty()) return;
        for(var colony:colonies) PER_COLONY.computeIfAbsent(colony.id,k->new AtomicInteger());
        var cursor=new BlockPos.MutableBlockPos();
        var trunks=new ArrayList<BlockPos>();
        for(int dz=0;dz<16;dz++) for(int dx=0;dx<16;dx++) {
            var trunk=TreeHollowDecoration.trunkIn(chunk,cursor,minX+dx,minZ+dz,minX,minZ);
            if(trunk!=null) trunks.add(trunk);
        }
        for(var top:trunks) {
            var near=BeaverFelling.nearestColony(colonies,top.getX(),top.getZ());
            if(near==null) continue;
            SEEN.incrementAndGet();
            if(!BeaverColonies.fells(model.seed,near.colony().id,top.getX(),top.getZ(),near.distance())) {LUCK.incrementAndGet();continue;}
            if(fell(level,generator,top,near.colony(),model.seed,minX,minZ)) PER_COLONY.get(near.colony().id).incrementAndGet();
        }
    }

    /** Takes the tree whose trunk reaches {@code top} down and lays vanilla's fallen tree at its base. False where the tree
     *  is left standing. */
    static boolean fell(WorldGenLevel level,ChunkGenerator generator,BlockPos top,BeaverColonies.Colony colony,long seed,int chunkX,int chunkZ) {
        var base=Hollows.base(level,top);
        if(base==null) return false;
        var state=level.getBlockState(base);
        var wood=Wood.of(state);
        if(wood==null||Wood.bare(state)) return false;
        int tall=Hollows.height(level,base);
        String id=BeaverFelling.featureId(wood.getSerializedName(),tall);
        if(id==null) {NO_FEATURE.incrementAndGet();return false;}
        if(base.getY()<colony.crest) {LOW.incrementAndGet();return false;}
        var ground=level.getBlockState(base.below());
        if(!(ground.is(BlockTags.SUBSTRATE_OVERWORLD)||ground.is(BlockTags.DIRT))) {NO_SOIL.incrementAndGet();return false;}
        // A 2x2 trunk (a giant jungle tree, a mega spruce): vanilla has no fallen tree of that girth, and half of it would stand.
        if(BeaverFelling.isThick((dx,dz)->level.getBlockState(base.offset(dx,0,dz)).getBlock()==state.getBlock())) {THICK.incrementAndGet();return false;}
        var feature=level.registryAccess().lookupOrThrow(Registries.FEATURE).getValue(Identifier.withDefaultNamespace(id));
        if(feature==null) {NO_FEATURE.incrementAndGet();return false;}

        var logs=tree(level,base,wood);
        int x0=Integer.MAX_VALUE,y0=Integer.MAX_VALUE,z0=Integer.MAX_VALUE,x1=Integer.MIN_VALUE,y1=Integer.MIN_VALUE,z1=Integer.MIN_VALUE;
        for(var p:logs) {
            x0=Math.min(x0,p.getX());x1=Math.max(x1,p.getX());y0=Math.min(y0,p.getY());y1=Math.max(y1,p.getY());
            z0=Math.min(z0,p.getZ());z1=Math.max(z1,p.getZ());
        }
        // The feature write area: the chunk and its eight neighbours. Nothing is read or written beyond it.
        final int wx0=chunkX-16,wx1=chunkX+31,wz0=chunkZ-16,wz1=chunkZ+31;
        final int cx0=Math.max(wx0,x0-TREE_SPREAD),cx1=Math.min(wx1,x1+TREE_SPREAD),cz0=Math.max(wz0,z0-TREE_SPREAD),
                cz1=Math.min(wz1,z1+TREE_SPREAD),cy0=y0,cy1=y1+TREE_SPREAD;
        var own=new HashSet<BlockPos>(logs);
        var cursor=new BlockPos.MutableBlockPos();
        // A bee's nest in the crown is a colony of bees, and a hollow is somebody's home: that tree stays.
        for(int y=cy0;y<=cy1;y++) for(int z=cz0;z<=cz1;z++) for(int x=cx0;x<=cx1;x++) {
            var s=level.getBlockState(cursor.set(x,y,z));
            if(s.is(Blocks.BEE_NEST)||s.getBlock() instanceof TreeHollowBlock) {BEES.incrementAndGet();return false;}
        }
        var leaves=BeaverFelling.strandedLeaves(new BeaverFelling.Probe() {
            final BlockPos.MutableBlockPos at=new BlockPos.MutableBlockPos();
            private boolean in(int x,int z) {return x>=wx0&&x<=wx1&&z>=wz0&&z<=wz1;}
            @Override public boolean log(int x,int y,int z) {
                if(!in(x,z)) return false;
                at.set(x,y,z);
                return level.getBlockState(at).is(BlockTags.LOGS)&&!own.contains(at);
            }
            @Override public boolean leaf(int x,int y,int z) {return in(x,z)&&level.getBlockState(at.set(x,y,z)).is(BlockTags.LEAVES);}
            @Override public boolean removable(int x,int y,int z) {
                if(!in(x,z)) return false;
                var s=level.getBlockState(at.set(x,y,z));
                return leavesOf(wood,s.getBlock())&&s.hasProperty(LeavesBlock.PERSISTENT)&&!s.getValue(LeavesBlock.PERSISTENT);
            }
        },cx0,cy0,cz0,cx1,cy1,cz1);
        for(var p:logs) remove(level,p);
        for(var l:leaves) remove(level,cursor.set(l[0],l[1],l[2]));
        // What hung on the tree comes down with it: vines with nothing left to hang from, cocoa pods off a trunk that is gone.
        for(int y=cy1;y>=cy0;y--) for(int z=cz0;z<=cz1;z++) for(int x=cx0;x<=cx1;x++) {
            var s=level.getBlockState(cursor.set(x,y,z));
            if((s.is(Blocks.VINE)||s.is(Blocks.COCOA))&&!s.canSurvive(level,cursor)) remove(level,cursor);
        }
        long h=Noise.mix(seed^0xFA11E7L^(long)base.getX()*0x9E3779B97F4A7C15L^(long)base.getZ()*0xD6E8FEB86659FD93L);
        feature.place(level,generator,RandomSource.create(h),base);
        FELLED.incrementAndGet();
        return true;
    }

    /** The logs of the tree standing on {@code base}: the same wood, joined to it through the 26 neighbours, within
     *  {@link #TREE_SPREAD} of it sideways and {@link #TREE_HIGH} up, stopping at a log that is the foot of some other trunk. */
    static List<BlockPos> tree(WorldGenLevel level,BlockPos base,Wood wood) {
        var seen=new LinkedHashSet<BlockPos>();
        var queue=new ArrayDeque<BlockPos>();
        seen.add(base);queue.add(base);
        while(!queue.isEmpty()&&seen.size()<LOG_MOST) {
            var at=queue.poll();
            for(int dy=-1;dy<=1;dy++) for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
                var p=at.offset(dx,dy,dz);
                if(seen.contains(p)) continue;
                if(Math.abs(p.getX()-base.getX())>TREE_SPREAD||Math.abs(p.getZ()-base.getZ())>TREE_SPREAD) continue;
                if(p.getY()<base.getY()||p.getY()>base.getY()+TREE_HIGH) continue;
                if(Wood.of(level.getBlockState(p))!=wood) continue;
                if((p.getX()!=base.getX()||p.getZ()!=base.getZ())&&standsOnGround(level,p,wood)) continue;
                seen.add(p);queue.add(p);
            }
        }
        return new ArrayList<>(seen);
    }
    /** Whether a log belongs to a trunk (or a stump, or a lying log) that stands on the ground on its own: its run of
     *  same-wood logs, however short -- one block is enough -- ends on a sturdy block that is not itself a log. So the foot of a
     *  neighbouring trunk, a one-high stump and vanilla's own fallen log are all some other tree's, never this tree's. */
    static boolean standsOnGround(WorldGenLevel level,BlockPos log,Wood wood) {
        var c=log.mutable();
        for(int k=0;k<TREE_HIGH&&Wood.of(level.getBlockState(c.below()))==wood;k++) c.move(0,-1,0);
        var under=level.getBlockState(c.below());
        return !under.is(BlockTags.LOGS)&&under.isFaceSturdy(level,c.below(),Direction.UP);
    }
    /** The leaf blocks a wood's crown is made of. */
    static boolean leavesOf(Wood wood,Block block) {
        return switch(wood) {
            case OAK->block==Blocks.OAK_LEAVES;
            case SPRUCE->block==Blocks.SPRUCE_LEAVES;
            case BIRCH->block==Blocks.BIRCH_LEAVES;
            case JUNGLE->block==Blocks.JUNGLE_LEAVES;
            case POPLAR->block==Blocks.RED_POPLAR_LEAVES||block==Blocks.ORANGE_POPLAR_LEAVES||block==Blocks.YELLOW_POPLAR_LEAVES;
            default->false;
        };
    }
    private static void remove(WorldGenLevel level,BlockPos pos) {
        var fluid=level.getBlockState(pos).getFluidState();
        level.setBlock(pos,fluid.isEmpty()?Blocks.AIR.defaultBlockState():fluid.createLegacyBlock(),2);
    }

    /** The census line: trees seen in reach of a colony, felled, and left standing by reason; felled per colony (median,
     *  least, most) over the colonies whose reach was generated. */
    public static String tally() {
        var counts=new ArrayList<Integer>();
        for(var c:PER_COLONY.values()) counts.add(c.get());
        Collections.sort(counts);
        String per=counts.isEmpty()?"no colony generated":String.format(Locale.ROOT,"%d colonies, felled per colony median %d, least %d, most %d",
                counts.size(),counts.get(counts.size()/2),counts.get(0),counts.get(counts.size()-1));
        return String.format(Locale.ROOT,"%d trees in reach, %d felled (%s); standing: %d by chance, %d no fallen tree for the species, %d 2x2, %d bee nest or hollow, %d not on soil, %d under the crest",
                SEEN.get(),FELLED.get(),per,LUCK.get(),NO_FEATURE.get(),THICK.get(),BEES.get(),NO_SOIL.get(),LOW.get());
    }
}
