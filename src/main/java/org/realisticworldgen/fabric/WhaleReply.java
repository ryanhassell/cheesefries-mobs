package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Remember only the breach site, never a neighbour or a navigation target. */
record WhaleReply(Vec3 splash,long due) {
    static final int RANGE=48;

    static boolean candidate(boolean calf,float scale,boolean busy) {
        return !calf&&scale==1&&!busy;
    }

    boolean waiting(long now,boolean cruising) {
        return cruising&&now<=due;
    }

    // Positive local model X is the left paddle (see WhaleThrows.ventPosition).
    static boolean left(Vec3 offset,float yaw) {
        var f=Vec3.directionFromRotation(0,yaw);
        return offset.x*f.z-offset.z*f.x>0;
    }

    /** Look along the waterline, so a headland or a lid of ice splits two
     * leads even when the animals underneath are close. Only at a breach
     * and again at the reply, never while waiting or during a normal roll. */
    static boolean open(LevelReader sea,Vec3 splash,Vec3 feet,Vec3 drift,float yaw) {
        Vec3 offset=splash.subtract(feet);
        if(offset.lengthSqr()>=RANGE*RANGE||offset.horizontalDistanceSqr()<8*8)return false;
        int y=BlockPos.containing(feet.add(0,3.6,0)).getY();
        int depth=y-BlockPos.containing(splash).getY();
        if(depth<4||depth>6||!Whale.surfaceLane(sea,feet,drift,yaw,left(offset,yaw)))return false;
        return BlockGetter.traverseBlocks(new Vec3(feet.x,y+.5,feet.z),new Vec3(splash.x,y+.5,splash.z),
                sea,(level,pos)->{
                    if(!level.hasChunkAt(pos))return Boolean.FALSE;
                    var cap=level.getBlockState(pos);
                    return cap.is(Blocks.WATER)&&cap.getFluidState().isSource()
                            &&level.getBlockState(pos.above()).isAir()?null:Boolean.FALSE;
                },level->Boolean.TRUE);
    }
}
