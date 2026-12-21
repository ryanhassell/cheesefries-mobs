package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.SeaShellsBlock;

/** SF2-29. From its den an octopus can feel the near half of a scatter
 * of empty shells. It leaves the bed intact for otters, crabs and players. */
final class OctopusMidden {
    static final byte LEFT=103,RIGHT=104,STOP=105;
    static final int DURATION=46,REST=260;
    private int next,end;
    private byte arm;

    boolean active() {return arm!=0;}
    boolean due(int tick,int id) {return active()||tick>=next&&((tick+id)&31)==0;}

    static boolean settled(OctopusDens.Site site,Vec3 feet,Vec3 motion) {
        var f=site.face();
        var p=site.pos();
        return motion.lengthSqr()<.014*.014&&feet.distanceToSqr(p.getX()+.5-.12*f.getStepX(),
                p.getY()+.02,p.getZ()+.5-.12*f.getStepZ())<.035*.035;
    }

    static BlockState doorstep(LevelReader sea,OctopusDens.Site site) {
        BlockPos p=site.pos(),out=p.relative(site.face());
        if(!sea.hasChunkAt(p)||!sea.hasChunkAt(out))return null;
        var scatter=sea.getBlockState(out);
        if(!scatter.getFluidState().isSourceOfType(net.minecraft.world.level.material.Fluids.WATER)
                ||!sea.getBlockState(p).is(Blocks.WATER))return null;
        var roof=p.above();
        if(!sea.getBlockState(roof).isFaceSturdy(sea,roof,Direction.DOWN))return null;
        var sill=out.below();
        return sea.getBlockState(sill).isFaceSturdy(sea,sill,Direction.UP)?scatter:null;
    }

    static int reachable(LevelReader sea,OctopusDens.Site site) {
        var bed=doorstep(sea,site);
        if(bed==null||!(bed.getBlock() instanceof SeaShellsBlock))return 0;
        return arms(site.face(),bed.getValue(SeaShellsBlock.FACING),bed.getValue(SeaShellsBlock.SHELLS));
    }

    // Facing north, shell models fill NW, SW, SE, NE in order.
    // Rotate those four quarters with the scatter, then discard the far pair.
    static int arms(Direction door,Direction facing,int count) {
        int mask=0;
        for(int i=0;i<count;i++) {
            Direction a=i==0||i==3?facing:facing.getOpposite();
            Direction b=i<2?facing.getCounterClockWise():facing.getClockWise();
            if(a==door||b==door)continue;
            mask|=a==door.getCounterClockWise()||b==door.getCounterClockWise()?1:2;
        }
        return mask;
    }

    byte step(int tick,int id,int mask) {
        if(active()) {
            if(tick<end&&(mask&(arm==LEFT?1:2))!=0)return 0;
            arm=0;
            return tick<end?STOP:0;
        }
        if(mask==0||!due(tick,id))return 0;
        end=tick+DURATION;
        next=end+REST;
        arm=mask==1||mask==3&&((tick+id)&64)==0?LEFT:RIGHT;
        return arm;
    }
}
