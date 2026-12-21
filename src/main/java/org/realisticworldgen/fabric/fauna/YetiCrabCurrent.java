package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.phys.Vec3;

/** Client only. Follow the three strips of water across the face of the
 * chimney. Positive is upwelling, negative is downward drag. */
final class YetiCrabCurrent {
    private final float[] previous=new float[3],strength=new float[3];
    private final int[] target=new int[3];

    void tick(LevelReader sea,Vec3 feet,Direction face,int phase,boolean clinging) {
        if(!clinging) {
            for(int i=0;i<3;i++) {
                previous[i]=strength[i]=0;
                target[i]=0;
            }
            return;
        }
        if(phase%10==0) {
            var centre=BlockPos.containing(feet.x,feet.y+YetiCrabCluster.HEIGHT/2,feet.z);
            // Local +X points east when the wall is south.
            var across=face.getCounterClockWise();
            for(int i=0;i<3;i++)target[i]=column(sea,centre.relative(across,i-1));
        }
        for(int i=0;i<3;i++) {
            previous[i]=strength[i];
            strength[i]+=Math.clamp(target[i]-strength[i],-.0625F,.0625F);
        }
    }

    private static int column(LevelReader sea,BlockPos centre) {
        if(!sea.hasChunkAt(centre))return 0;
        int flow=direction(sea,centre);
        // Require a continuous current across the height of the ring.
        return flow!=0&&direction(sea,centre.below())==flow&&direction(sea,centre.above())==flow?flow:0;
    }

    private static int direction(LevelReader sea,BlockPos pos) {
        var state=sea.getBlockState(pos);
        if(!state.is(Blocks.BUBBLE_COLUMN))return 0;
        return state.getValue(BubbleColumnBlock.DRAG_DOWN)?-1:1;
    }

    float sample(int strip,float partial) {
        return Mth.lerp(partial,previous[strip],strength[strip]);
    }
}
