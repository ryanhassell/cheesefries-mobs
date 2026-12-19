package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import org.realisticworldgen.fabric.Heights;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.planet.Deposit;
import org.realisticworldgen.planet.Deposits;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.TermiteMounds;

import java.util.List;
import java.util.SplittableRandom;
import java.util.function.IntBinaryOperator;

/** A bare clearing. Choose the entire site before looking for pipe ground. */
public final class AntHills {
    private AntHills() {}

    static boolean active(long time,boolean rain) {
        return !rain&&!SmallFaunaStock.Rules.night(time);
    }

    static boolean room(int sprites,int trails) {
        return sprites<FlatSprite.NEAR_CAP&&trails<4;
    }

    public record Hill(int x,int z,int radius,int jitter) {}

    public static Hill candidate(long seed,int minX,int minZ) {
        var rand=new SplittableRandom(seed^0xA17F00D7L^((long)minX*341873128712L+minZ*132897987541L));
        if(rand.nextInt(6)!=0)return null;
        return new Hill(minX+rand.nextInt(3,13),minZ+rand.nextInt(3,13),rand.nextInt(8,17),rand.nextInt(5)-2);
    }

    static boolean hillColumn(String biome,boolean termites) {
        return !termites&&switch(biome) {
            case "minecraft:plains","minecraft:badlands","minecraft:savanna","realistic_worldgen:stony_desert" -> true;
            default -> false;
        };
    }

    static int studs(Hill h,List<Deposit> bodies,IntBinaryOperator ground) {
        var pipes=bodies.stream().filter(d->d.type==Deposits.Type.KIMBERLITE_PIPE).toList();
        if(pipes.isEmpty())return 0;
        int n=0,found=0;
        for(int dx=-h.radius;dx<=h.radius;dx++)for(int dz=-h.radius;dz<=h.radius;dz++) {
            if(dx*dx+dz*dz>h.radius*h.radius)continue;
            n++;
            int x=h.x+dx,z=h.z+dz;
            int top=ground.applyAsInt(x,z);
            if(shallow(pipes,x,top,z))found++;
        }
        if(found==0)return 0;
        int grade=1+Math.min(2,found*3/n);
        return Math.clamp(grade+h.jitter/2,0,3);
    }

    private static boolean shallow(List<Deposit> pipes,int x,int top,int z) {
        for(var pipe:pipes)for(int depth=1;depth<=6;depth++)
            if(pipe.part(x,top-depth,z)==Deposits.Part.CAP)return true;
        return false;
    }

    private static boolean soil(BlockState s) {
        return s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.COARSE_DIRT)
                ||s.is(Blocks.RED_SAND)||s.is(Blocks.SAND)||s.is(Blocks.TERRACOTTA)||s.is(Blocks.GRAVEL);
    }

    public static void lay(ChunkAccess chunk,PlanetModel model) {
        int minX=chunk.getPos().getMinBlockX(),minZ=chunk.getPos().getMinBlockZ();
        var h=candidate(model.seed,minX,minZ);
        if(h==null)return;
        int x=h.x,z=h.z;
        int y=Heights.top(chunk,Heightmap.Types.OCEAN_FLOOR_WG,x-minX,z-minZ);
        var biome=chunk.getNoiseBiome(QuartPos.fromBlock(x),QuartPos.fromBlock(y),QuartPos.fromBlock(z));
        String habitat=biome.unwrapKey().orElseThrow().identifier().toString();
        var colonies=TermiteMounds.of(model);
        if(!hillColumn(habitat,colonies.at(x+.5,z+.5)!=null))return;
        var pos=new BlockPos.MutableBlockPos();
        var mounds=colonies.near(x-2,z-2,x+2,z+2);
        for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++) {
            if(i*i+j*j>5)continue;
            for(var mound:mounds)if(TermiteMounds.rise(mound,x+i+.5,z+j+.5)>0)return;
            if(Heights.top(chunk,Heightmap.Types.WORLD_SURFACE_WG,x+i-minX,z+j-minZ)!=y
                    ||!soil(chunk.getBlockState(pos.set(x+i,y,z+j))))return;
        }

        var deposits=Deposits.of(model).near(x-h.radius,z-h.radius,x+h.radius,z+h.radius);
        // Terrain is sampled from the planet, including across chunk boundaries. No neighbour loads.
        int grains=studs(h,deposits,(bx,bz)->(int)Math.floor(model.column(bx,bz).height()));
        for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++)if(i*i+j*j<=5)
            chunk.setBlockState(pos.set(x+i,y,z+j),Blocks.COARSE_DIRT.defaultBlockState());
        chunk.setBlockState(pos.set(x,y+1,z),AntContent.MOUND.defaultBlockState().setValue(AntMoundBlock.GARNETS,grains));
    }
}
