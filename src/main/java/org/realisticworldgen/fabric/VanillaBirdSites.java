package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdEggs.Species;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.WildlifeGround;
import org.realisticworldgen.fabric.wood.Hollows;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import org.realisticworldgen.fabric.wood.TreeHollowBlock.Held;

/** Populate a few natural cavities and waterside nests once, after vanilla grows the trees.
 *  Only read and write the new chunk. Planet terrain already supplies its own sites. */
final class VanillaBirdSites {
    private VanillaBirdSites() {}

    static void install() {ServerChunkEvents.CHUNK_GENERATE.register(VanillaBirdSites::generate);}

    private static void generate(ServerLevel level,LevelChunk chunk) {
        if(level.dimension()!=Level.OVERWORLD||MobSpawns.planet(level)!=null) return;
        var pos=chunk.getPos();
        int x0=pos.getMinBlockX(),z0=pos.getMinBlockZ();
        var random=RandomSource.create(level.getSeed()^x0*0x9e3779b97f4a7c15L^z0*0xc2b2ae3d27d4eb4fL^0x427264L);
        boolean hollow=random.nextInt(4)==0,nest=random.nextInt(6)==0;
        if(!hollow&&!nest) return;
        BlockPos water=null;
        var cursor=new BlockPos.MutableBlockPos();
        if(nest) {
            for(int i=0;i<64;i++) {
                int x=1+(i%8)*2,z=1+(i/8)*2;
                int y=Heights.top(chunk,Heightmap.Types.MOTION_BLOCKING,x,z);
                if(chunk.getBlockState(cursor.set(x0+x,y,z0+z)).is(Blocks.WATER)) {
                    water=cursor.immutable();
                    break;
                }
            }
        }
        if(!hollow&&water==null) return;
        int start=random.nextInt(196);
        BlockPos crown=null,bank=null;
        for(int i=0;i<196;i++) {
            int slot=(start+53*i)%196,x=1+slot%14,z=1+slot/14;
            int y=Heights.top(chunk,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
            var top=cursor.set(x0+x,y,z0+z);
            var state=chunk.getBlockState(top);
            if(water!=null&&bank==null&&WildlifeGround.dirtOrGrass(state)&&Math.abs(y-water.getY())<=1
                    &&water.closerThan(top,6)&&chunk.getBlockState(top.above()).isAir()) bank=top.above();
            if(!state.is(BlockTags.LOGS)||!Hollows.trunk(state)) continue;
            int leaves=Heights.top(chunk,Heightmap.Types.MOTION_BLOCKING,x,z);
            if(leaves<=y||leaves>y+5) continue;
            var foliage=top.atY(leaves);
            if(!chunk.getBlockState(foliage).is(BlockTags.LEAVES)) continue;
            int height=1;
            while(height<24&&Hollows.trunk(chunk.getBlockState(top.below(height)))) height++;
            if(height<4||!chunk.getBlockState(top.below(height)).is(BlockTags.DIRT)) continue;
            if(water!=null&&crown==null&&water.closerThan(top,18)&&chunk.getBlockState(foliage.above()).isAir())
                crown=foliage.above();
            if(hollow&&carve(chunk,top.below(height-1),height,random)) hollow=false;
            if(!hollow&&(water==null||crown!=null)) break;
        }
        if(crown!=null||bank!=null) {
            boolean platform=crown!=null;
            var site=BirdContent.BIRD_NEST.defaultBlockState()
                    .setValue(BirdNestBlock.KIND,platform?BirdNestBlock.Kind.PLATFORM:BirdNestBlock.Kind.SCRAPE)
                    .setValue(BirdNestBlock.SPECIES,platform?Species.HERON:Species.DUCK)
                    .setValue(BirdNestBlock.EGGS,random.nextInt(3)==0?1+random.nextInt(2):0);
            chunk.setBlockState(platform?crown:bank,site,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private static boolean carve(LevelChunk chunk,BlockPos base,int height,RandomSource random) {
        for(int up=Math.min(height-2,2+random.nextInt(3));up>=1;up--) {
            var hole=base.above(up);
            var log=chunk.getBlockState(hole);
            if(!log.is(BlockTags.LOGS)) continue;
            int first=random.nextInt(4);
            for(int i=0;i<4;i++) {
                var face=Direction.from2DDataValue((first+i)%4);
                if(!chunk.getBlockState(hole.relative(face)).isAir()) continue;
                var held=switch(random.nextInt(10)) {
                    case 0,1,2 -> Held.EMPTY;
                    case 3,4 -> Held.CHIPS;
                    case 5 -> Held.EGGS_2;
                    case 6,7 -> Held.NEST;
                    case 8 -> Held.NEST_EGGS_1;
                    default -> Held.NEST_EGGS_2;
                };
                var hollow=TreeHollowBlock.of(log,face,held,held.woven()?Species.ROBIN:Species.WOODPECKER);
                if(hollow==null) return false;
                chunk.setBlockState(hole,hollow,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
                return true;
            }
        }
        return false;
    }
}
