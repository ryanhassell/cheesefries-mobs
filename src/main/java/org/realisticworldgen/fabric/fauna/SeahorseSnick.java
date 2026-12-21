package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** SF2-27. Point a cosmetic snick at a visible shrimp cloud near the snout. */
final class SeahorseSnick {
    private SeahorseSnick() {}
    // Six directional variants of the ordinary entity event. No extra
    // packets, synced fields or saved target. A plain click stays 99.
    private static final float STEP=.17F;

    static boolean available(int left,boolean greeting,int hurt,float fear,boolean danger) {
        return left>Seahorse.SNICK_LEN&&!greeting&&hurt==0&&fear<.3F&&!danger;
    }

    static boolean anchored(LevelReader sea,BlockPos plant,Vec3 feet) {
        return plant.closerToCenterThan(feet,1)&&sea.hasChunkAt(plant)
                &&SeahorseRules.holdable(sea.getBlockState(plant));
    }

    static boolean click(byte event) {return Math.abs(event-Seahorse.SNICK_EVENT)<=3;}
    static float turn(byte event) {return (event-Seahorse.SNICK_EVENT)*STEP;}

    // Zero rejects a candidate. Event 99 means a cloud directly ahead.
    static byte event(LevelReader sea,Vec3 eye,float yaw,Vec3 centre,float width,float height) {
        var line=centre.subtract(eye);
        double range=line.horizontalDistance();
        if(range<.35||range>Math.min(1.65,.65+width*.5)||Math.abs(line.y)>Math.min(.48,.2+height*.5))return 0;
        // The held model already turns half a radian around the blade.
        var forward=Vec3.directionFromRotation(0,yaw+.5F*Mth.RAD_TO_DEG);
        double ahead=line.dot(forward);
        if(ahead<range*.75)return 0;
        double angle=Math.atan2(line.x*forward.z-line.z*forward.x,ahead);
        boolean clear=BlockGetter.traverseBlocks(eye,centre,sea,(level,p)->{
            if(!level.hasChunkAt(p))return Boolean.FALSE;
            var state=level.getBlockState(p);
            return state.is(Blocks.WATER)||SeahorseRules.holdable(state)?null:Boolean.FALSE;
        },level->true);
        if(!clear)return 0;
        return (byte)(Seahorse.SNICK_EVENT+Math.clamp(Math.round(angle/STEP),-3,3));
    }
}
