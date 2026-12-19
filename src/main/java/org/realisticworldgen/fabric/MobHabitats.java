package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.planet.PlanetModel;

final class MobHabitats extends AnimalHabitats {
    @Override void fellTrees(WorldGenLevel level,ChunkAccess chunk,PlanetModel model,PlanetChunkGenerator generator) {
        BeaverFellingDecoration.place(level,chunk,model,generator);
        org.realisticworldgen.fabric.fauna.MaleoGround.lay(chunk,model);
    }

    @Override void placeBears(WorldGenRegion region,PlanetModel model) {
        BearDenFamilies.place(region,model.bearDens());
    }

    @Override public boolean nestingWoodpecker(Level level,BlockPos pos) {
        return !level.getEntitiesOfClass(Woodpecker.class,
                new net.minecraft.world.phys.AABB(pos).inflate(3),b->pos.equals(b.nest())).isEmpty();
    }

    /** PF-D1b. Lays the marmot colonies' spoil fans after the surface pass ({@link org.realisticworldgen.fabric.fauna.MarmotColonies#lay}): coarse dirt and
     *  gravel on the grass at each burrow mouth, and 1 to 3 lean gilded gravel blocks of a fan whose burrow line meets a gold body. GEN: it changes blocks. No biome
     *  gate (the colony plan's own column rule is montane grass); a chunk no colony reaches costs a few cached cell lookups. */
    @Override void buildMarmotColonies(ChunkAccess chunk,PlanetModel model) {
        org.realisticworldgen.fabric.fauna.AntHills.lay(chunk,model);
        var pos=new BlockPos.MutableBlockPos();
        int minX=chunk.getPos().getMinBlockX(),minZ=chunk.getPos().getMinBlockZ();
        org.realisticworldgen.fabric.fauna.MarmotColonies.of(model).lay(minX,minZ,new org.realisticworldgen.fabric.fauna.MarmotColonies.Store() {
            @Override public int top(int x,int z) {return Heights.top(chunk,Heightmap.Types.OCEAN_FLOOR_WG,x-minX,z-minZ);}
            @Override public BlockState get(int x,int y,int z) {return chunk.getBlockState(pos.set(x,y,z));}
            @Override public void set(int x,int y,int z,BlockState state) {chunk.setBlockState(pos.set(x,y,z),state);}
        });
    }
    /** R301. Builds the beaver colonies the world starts with ({@link BeaverColonyBlocks}): the dam across the channel,
     *  the pond behind it as one level body at the crest, its rim built up and sealed, the lodge and raft in it, the
     *  drowned timber and the gnawed stumps. After the surface pass, before the carvers (shielded from all of it) and
     *  before every feature, so vanilla's trees keep off the water. A chunk no colony reaches costs one bin lookup. */
    @Override void buildBeaverColonies(ChunkAccess chunk,PlanetModel model,PlanetChunkGenerator generator) {
        var rule=org.realisticworldgen.planet.BeaverColonies.of(model);
        int minX=chunk.getPos().getMinBlockX(),minZ=chunk.getPos().getMinBlockZ();
        if(!rule.touches(minX,minZ)) return;
        var colonies=rule.near(minX,minZ,minX+15,minZ+15);
        if(colonies.isEmpty()) return;
        var pos=new BlockPos.MutableBlockPos();
        var store=new BeaverColonyBlocks.Store() {
            @Override public BlockState get(int x,int y,int z) {return chunk.getBlockState(pos.set(x,y,z));}
            @Override public void set(int x,int y,int z,BlockState state) {chunk.setBlockState(pos.set(x,y,z),state);}
            // A chunk still being generated makes no block entity of its own for a block set into it, so the lodge's is
            // made here, with its family in it, and goes into the world with the chunk.
            @Override public void family(int x,int y,int z,int beavers,boolean kit) {
                var at=new BlockPos(x,y,z);
                var lodge=new BeaverLodgeBlockEntity(at,chunk.getBlockState(at));
                lodge.family(beavers,kit);
                chunk.setBlockEntity(lodge);
            }
        };
        for(var colony:colonies) for(int z=0;z<16;z++) for(int x=0;x<16;x++) {
            var cell=colony.at(minX+x,minZ+z);
            if(cell==null) continue;
            int was=Math.max(Heights.top(chunk,Heightmap.Types.OCEAN_FLOOR_WG,x,z),Heights.top(chunk,Heightmap.Types.WORLD_SURFACE_WG,x,z));
            BeaverColonyBlocks.build(colony,cell,minX+x,minZ+z,generator.getMinY()+6,generator.topY(),was,store);
        }
    }
    /** R365. The otter holts and slides the world starts with ({@link OtterHoltBlocks}): the slide worn into the top of a
     *  bank down to the water, the holt cut into the bank at the waterline. After the surface pass, which laid the turf
     *  the slide is worn into; before the features. A chunk no holt reaches costs one bin lookup. */
    @Override void buildOtterHolts(ChunkAccess chunk,PlanetModel model,PlanetChunkGenerator generator) {
        var rule=org.realisticworldgen.planet.OtterHolts.of(model);
        int minX=chunk.getPos().getMinBlockX(),minZ=chunk.getPos().getMinBlockZ();
        if(!rule.touches(minX,minZ)) return;
        var holts=rule.near(minX,minZ,minX+15,minZ+15);
        if(holts.isEmpty()) return;
        var pos=new BlockPos.MutableBlockPos();
        var store=new OtterHoltBlocks.Store() {
            @Override public BlockState get(int x,int y,int z) {return chunk.getBlockState(pos.set(x,y,z));}
            @Override public void set(int x,int y,int z,BlockState state) {chunk.setBlockState(pos.set(x,y,z),state);}
            @Override public boolean inside(int x,int z) {return x>=minX&&x<minX+16&&z>=minZ&&z<minZ+16;}
        };
        for(var holt:holts) for(int z=0;z<16;z++) for(int x=0;x<16;x++)
            OtterHoltBlocks.build(holt,minX+x,minZ+z,generator.getMinY()+6,generator.topY(),store);
    }
}
