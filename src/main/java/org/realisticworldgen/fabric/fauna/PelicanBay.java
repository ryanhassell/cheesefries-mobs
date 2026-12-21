package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Wildlife-50 #24. Plan the horseshoe at the waterline even when a fish is swimming
 * one layer below it. A local cross-section works on vanilla rivers and planet margins alike. */
record PelicanBay(Vec3 origin,Direction facing) {
    static PelicanBay find(LevelReader level,Vec3 fish) {
        var p=BlockPos.containing(fish);
        if(!water(level,p))return null;
        if(water(level,p.above()))p=p.above();
        if(!surface(level,p))return null;
        PelicanBay best=null;
        int depth=3;
        for(var dir:Direction.Plane.HORIZONTAL) {
            var bay=new PelicanBay(new Vec3(fish.x,p.getY()+.28,fish.z),dir);
            int end=bay.depth(level);
            if(end<depth&&bay.room(level)) {
                best=bay;
                depth=end;
                if(end==1)break;
            }
        }
        return best;
    }

    private static boolean water(LevelReader sea,BlockPos p) {
        if(!sea.hasChunkAt(p))return false;
        var state=sea.getBlockState(p);
        return !state.is(Blocks.BUBBLE_COLUMN)&&state.getFluidState().is(Fluids.WATER)
                &&state.getCollisionShape(sea,p).isEmpty();
    }

    private static boolean surface(LevelReader sea,BlockPos p) {
        return water(sea,p)&&sea.getBlockState(p.above()).isAir();
    }

    private int depth(LevelReader sea) {
        var lip=BlockPos.containing(origin).relative(facing,3);
        if(!surface(sea,lip))return 3;
        int depth=water(sea,lip.below())?2:1;
        var bed=lip.below(depth);
        return sea.getBlockState(bed).isFaceSturdy(sea,bed,Direction.UP)?depth:3;
    }

    // The middle bird starts 2.38 back. Each wing closes from 1.86 to 1.14 off the centreline.
    private boolean room(LevelReader sea) {
        if(!surface(sea,BlockPos.containing(origin).relative(facing,2)))return false;
        Vec3 finish=centre(43);
        for(int i=-1;i<=1;i++) {
            var lane=new AABB(station(origin,i,0),station(finish,i,1)).inflate(.42,0,.42);
            for(var p:BlockPos.betweenClosed(lane))if(!surface(sea,p))return false;
        }
        return true;
    }

    boolean open(LevelReader sea) {return depth(sea)<=2&&room(sea);}
    Vec3 way() {return Vec3.atLowerCornerOf(facing.getUnitVec3i());}

    Vec3 centre(int drive) {return origin.add(way().scale(Math.min(1,drive/43.)*2.35));}

    Vec3 station(Vec3 centre,int i,double close) {
        double side=i*(1.86-.72*close),back=i==0?2.38-1.3*close:.68-.32*close;
        int x=facing.getStepX(),z=facing.getStepZ();
        return centre.add(-z*side-x*back,0,x*side-z*back);
    }

    static boolean inPlace(Vec3 delta) {
        return delta.horizontalDistanceSqr()<=.39&&Math.abs(delta.y)<=.70;
    }

    boolean lifted(Vec3 fish) {return fish.y>=origin.y-.24;}

    /** While the fish is below the surface layer the trio holds its arc. Let the fish
     * rise before nudging it over the shelf. A broken line or an escaped fish ends the drive. */
    Vec3 guide(LevelReader sea,AABB body,Vec3 velocity,int drive) {
        Vec3 fish=body.getBottomCenter(),centre=centre(drive);
        if(fish.subtract(centre).horizontalDistanceSqr()>1.35*1.35||velocity.lengthSqr()>.35*.35
                ||fish.y<origin.y-1.28||fish.y>=origin.y+.72||body.getYsize()>.65)return null;
        Vec3 target=lifted(fish)?centre.add(way().scale(.34)):centre;
        Vec3 step=PoolLife.cap(target.subtract(fish).scale(.39),.096);
        for(var cell:BlockPos.betweenClosed(body.expandTowards(step).deflate(1e-6)))
            if(!water(sea,cell))return null;
        return step;
    }
}
