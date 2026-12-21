package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** MF-B11. An approach can finish a block above the floor. Settle first,
 * then slide the rolled flank along the same strip of gravel, sand or clay. */
final class BelugaRub {
    private static final int SETTLE_LIMIT=28;
    private static final double GAP=.035,MAX_STEP=.075;
    private final Vec3 centre,axis;
    private int settling,held;

    BelugaRub(BlockPos cell,Vec3 target,float yaw) {
        // Retain some of each animal's own approach offset while keeping
        // both ends of the stroke inside its claimed block.
        centre=Vec3.atBottomCenterOf(cell).lerp(target,.30).add(0,GAP,0);
        axis=Vec3.directionFromRotation(0,yaw);
    }

    int held() {return held;}

    /** Check the selected column itself, including the surface. A solid
     * ceiling is not a one-block-deep shallows. */
    static boolean shallow(LevelReader sea,BlockPos cell) {
        // Spots.scan and step both guard the column before calling.
        if(!MoultRubGoal.bedBlock(sea.getBlockState(cell.below())))return false;
        var cursor=cell.mutable();
        for(int depth=0;depth<=MoultRubGoal.DEPTH_MOST;depth++) {
            var state=sea.getBlockState(cursor);
            if(!state.is(Blocks.WATER))return depth>=MoultRubGoal.DEPTH_LEAST&&state.isAir();
            cursor.move(0,1,0);
        }
        return false;
    }

    /** Check room for the long nose and flukes, not just the short collision
     * box. The outer strip is rechecked during the roll and on its last tick. */
    private boolean room(LevelReader sea,BlockPos cell) {
        var p=new BlockPos.MutableBlockPos();
        for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++) {
            if(Math.abs(axis.x*z-axis.z*x)>1.6||Math.abs(axis.x*x+axis.z*z)>3.2)continue;
            p.set(cell.getX()+x,cell.getY(),cell.getZ()+z);
            if(!sea.getBlockState(p).is(Blocks.WATER))return false;
            var above=sea.getBlockState(p.move(0,1,0));
            if(!above.isAir()&&!above.is(Blocks.WATER))return false;
        }
        return true;
    }

    // Two strokes, with zero speed as the animal rolls onto its side
    // and again as it rights itself. Keep the centre over the claimed cell.
    static double stroke(int tick) {
        if(tick<=16||tick>=64)return 0;
        double t=(tick-16)/48.0;
        return .29*Math.sin(4*Math.PI*t)*Math.min(1,Math.min(t,1-t)*8);
    }

    /** Null abandons this attempt. Never pull a displaced animal back to its old spot. */
    Vec3 step(LevelReader sea,BlockPos cell,Vec3 feet,Vec3 velocity) {
        Vec3 delta=feet.subtract(centre);
        if(!Double.isFinite(delta.lengthSqr())||!(velocity.lengthSqr()<.25*.25)
                ||delta.horizontalDistanceSqr()>.92*.92||delta.y<-.05||delta.y>1
                ||!sea.hasChunksAt(cell.offset(-3,0,-3),cell.offset(3,1,3))||!shallow(sea,cell))return null;
        boolean contact=delta.horizontalDistanceSqr()<=.06*.06&&Math.abs(delta.y)<=.02;
        if((settling==0||held%8==0&&(held>0||contact)||held==MoultRubGoal.HOLD-1)&&!room(sea,cell))
            return null;
        if(held==0) {
            if(++settling>SETTLE_LIMIT)return null;
            if(!contact) {
                double len=delta.length();
                return delta.scale(-Math.min(MAX_STEP/len,MoultRubGoal.ROLL_DRAG));
            }
        } else if(!cell.equals(BlockPos.containing(feet))||Math.abs(delta.y)>.025
                ||delta.distanceToSqr(axis.scale(stroke(held)))>.12*.12)return null;
        Vec3 push=axis.scale(stroke(++held)).subtract(delta);
        return push.lengthSqr()>MAX_STEP*MAX_STEP?push.normalize().scale(MAX_STEP):push;
    }
}
