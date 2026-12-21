package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** R319. Follow the edge of a local reef while keeping the migration bearing.
 * A shelf between the whale and the next ocean-road sample can be quite narrow. */
final class WhaleShelf {
    private WhaleShelf() {}

    @FunctionalInterface
    interface Chunks {
        BlockGetter loaded(int x,int z);
    }

    // The adult covers about twelve blocks between route decisions. Leave the
    // rest for the swim control's gradual turn and the animal's existing drift.
    static final int LOOK=16;

    static Vec3 choose(Chunks sea,AABB hull,double x,double z,int side,boolean pressed) {
        var p=new BlockPos.MutableBlockPos();
        // Small corrections before a tangent. Reverse only if both sides close.
        for(int i=pressed?3:0;i<8;i++) {
            int eighth=(i+1)/2*(i%2==1?side:-side);
            double angle=eighth*Math.PI/4;
            double c=Math.cos(angle),s=Math.sin(angle);
            double dx=x*c-z*s,dz=x*s+z*c;
            if(clear(sea,hull,dx,dz,p))return new Vec3(dx,0,dz);
        }
        return null;
    }

    static boolean water(BlockState state) {
        // Waterlogged stairs, fences and slabs must not pass the fluid test.
        return state.is(Blocks.WATER)||state.is(Blocks.KELP)||state.is(Blocks.KELP_PLANT)
                ||state.is(Blocks.SEAGRASS)||state.is(Blocks.TALL_SEAGRASS);
    }

    private static boolean clear(Chunks sea,AABB hull,double dx,double dz,BlockPos.MutableBlockPos p) {
        double radius=hull.getXsize()*.5;
        // Do not turn a custom scale into an unbounded terrain scan.
        if(radius>3||hull.getYsize()>6)return false;
        double cx=hull.minX+radius,cz=hull.minZ+radius;
        double ex=cx+dx*(LOOK-radius),ez=cz+dz*(LOOK-radius);
        int low=Mth.floor(hull.minY)-2,high=Mth.floor(hull.maxY-1e-5);
        int x0=Mth.floor(Math.min(cx,ex)-radius),x1=Mth.floor(Math.max(cx,ex)+radius-1e-5);
        int z0=Mth.floor(Math.min(cz,ez)-radius),z1=Mth.floor(Math.max(cz,ez)+radius-1e-5);
        // Project the two boxes (whale and block) on the normal to the
        // heading. This checks the swept strip, not the corners of a wide
        // diagonal rectangle. Ignore columns already behind the leading edge so
        // it can leave a ledge after a dive.
        double span=(radius+.5)*(Math.abs(dx)+Math.abs(dz));
        BlockGetter chunk=null;
        int loadedX=Integer.MIN_VALUE,loadedZ=Integer.MIN_VALUE;
        for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++) {
            double rx=x+.5-cx,rz=z+.5-cz;
            if(Math.abs(rx*dz-rz*dx)>=span)continue;
            if(Math.abs(rx)<radius+.5&&Math.abs(rz)<radius+.5
                    &&rx*dx+rz*dz<=(radius-.5)*(Math.abs(dx)+Math.abs(dz)))continue;
            int chunkX=x>>4,chunkZ=z>>4;
            if(chunkX!=loadedX||chunkZ!=loadedZ) {
                chunk=sea.loaded(chunkX,chunkZ);
                if(chunk==null)return false;
                loadedX=chunkX;
                loadedZ=chunkZ;
            }
            for(int y=low;y<=high;y++)if(!water(chunk.getBlockState(p.set(x,y,z))))return false;
        }
        return true;
    }
}
