package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import org.realisticworldgen.fabric.Heights;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Set;

/** One bounded survey of loaded surfaces per avenue. Keep only a visual colour. */
final class BowerStones {
    private static final int RADIUS=48,WIDTH=2*RADIUS+1,COLUMNS=WIDTH*WIDTH;
    private static final int[][] RING={{1,0},{1,1},{0,1},{-1,1},{-1,0},{-1,-1},{0,-1},{1,-1}};
    private static final Set<String> GILDED=Set.of("gilded_gravel","gilded_gravel_lean","gilded_sand",
            "gilded_red_sand","gilded_black_sand","gilded_mud","gilded_clay","gilded_cobblestone");
    private int cursor;
    private BlockPos choice;
    private int colour;
    private boolean done;

    interface Field {int surface(BlockPos home,int x,int z);}
    void reset() {
        cursor=0;
        choice=null;
        colour=0;
        done=false;
    }

    /** Sample the immediate ring first, then visit the remaining columns in a fixed permutation.
     * Re-read the chosen source at placement in case it was harvested or covered in the meantime. */
    int next(BlockPos home,boolean placing,Field field) {
        if(done)return 0;
        for(int n=0;n<8&&choice==null&&cursor<COLUMNS+RING.length;n++) {
            int sample=cursor++,dx,dz;
            if(sample<RING.length) {
                dx=RING[sample][0];
                dz=RING[sample][1];
            } else {
                int slot=(sample-RING.length)*487%COLUMNS;
                dx=slot%WIDTH-RADIUS;
                dz=slot/WIDTH-RADIUS;
                if(Math.abs(dx)<=1&&Math.abs(dz)<=1||dx*dx+dz*dz>RADIUS*RADIUS)continue;
            }
            var at=home.offset(dx,0,dz);
            colour=field.surface(home,at.getX(),at.getZ());
            if(colour!=0)choice=at;
        }
        if(placing&&choice!=null) {
            int confirm=field.surface(home,choice.getX(),choice.getZ());
            choice=null;
            if(confirm==colour) {
                done=true;
                return colour;
            }
        }
        if(cursor>=COLUMNS+RING.length&&choice==null)done=true;
        return 0;
    }

    static int colour(String namespace,String path) {
        if(namespace.equals("realistic_worldgen")) {
            // Hillside float can supply the same colours as exposed sources. No specimen changes hands.
            if(GILDED.contains(path)||path.equals("ore_float_gold"))return 4;
            if(path.equals("selenite")||path.equals("selenite_cluster")||path.equals("loose_pebbles"))return 5;
            if(path.endsWith("_garnet_ore")||path.equals("ore_float_garnet"))return 1;
            if(path.equals("malachite_speleothem")||path.equals("ore_float_copper"))return 2;
            if(path.equals("ore_float_lapis"))return 3;
        } else if(!namespace.equals("minecraft"))return 0;
        if(path.equals("copper_ore")||path.endsWith("_copper_ore"))return 2;
        if(path.equals("lapis_ore")||path.endsWith("_lapis_ore"))return 3;
        return 0;
    }

    static int surface(ServerLevel level,BlockPos home,int x,int z) {
        var chunk=level.getChunkSource().getChunkNow(x>>4,z>>4);
        if(chunk==null)return 0;
        int y=Heights.top(chunk,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x&15,z&15);
        var top=new BlockPos(x,y,z);
        if(chunk.getBlockState(top).is(Blocks.WATER))
            top=new BlockPos(x,Heights.top(chunk,Heightmap.Types.OCEAN_FLOOR,x&15,z&15),z);
        // Small pebbles and crystal clusters can sit above the motion-blocking ground.
        var cover=chunk.getBlockState(top.above());
        if(!cover.isAir()&&!cover.is(Blocks.WATER)) {
            top=top.above();
            cover=chunk.getBlockState(top.above());
        }
        if(home.distSqr(top)>RADIUS*RADIUS||(!cover.isAir()&&!cover.is(Blocks.WATER)))return 0;
        var key=BuiltInRegistries.BLOCK.getKey(chunk.getBlockState(top).getBlock());
        return colour(key.getNamespace(),key.getPath());
    }
}
