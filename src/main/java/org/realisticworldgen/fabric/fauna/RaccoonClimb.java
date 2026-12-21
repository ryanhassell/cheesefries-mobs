package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.phys.Vec3;

/** A low trunk visit. The raccoon pivots on the bark and comes down head first. */
public final class RaccoonClimb extends Goal {
    public static final int TURN=32,END=56;
    private final Raccoon animal;
    private Direction face;
    private BlockPos feet;
    private Vec3 origin,expected;
    private int next,align;
    private long start;

    RaccoonClimb(Raccoon animal) {
        this.animal=animal;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    static boolean clear(LevelReader level,BlockPos feet,Direction face) {
        if(!face.getAxis().isHorizontal()) return false;
        var log=feet.relative(face);
        if(!level.hasChunkAt(log)||!level.hasChunkAt(feet)) return false;
        var bark=level.getBlockState(log);
        if(!(bark.is(Blocks.OAK_LOG)||bark.is(Blocks.BIRCH_LOG)||bark.is(Blocks.SPRUCE_LOG)||bark.is(Blocks.DARK_OAK_LOG))
                ||bark.getValue(RotatedPillarBlock.AXIS)!=Direction.Axis.Y
                ||level.getBlockState(log.above())!=bark||level.getBlockState(log.above(2))!=bark
                ||!soil(level,log.below())||!soil(level,feet.below())) return false;
        // Leave room for the tail at take-off and the sideways sweep at the turn.
        for(var side:Direction.Plane.HORIZONTAL) {
            if(side==face) continue;
            var p=feet.relative(side);
            if(!level.hasChunkAt(p)||!open(level,p)) return false;
        }
        return open(level,feet);
    }
    private static boolean soil(LevelReader level,BlockPos p) {
        var s=level.getBlockState(p);
        return s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.PODZOL)||s.is(Blocks.COARSE_DIRT)||s.is(Blocks.MOSS_BLOCK);
    }
    private static boolean open(LevelReader level,BlockPos p) {
        return level.getBlockState(p).isAir()&&level.getBlockState(p.above()).isAir()&&level.getBlockState(p.above(2)).isAir();
    }

    public static double gap(double x,double z,Direction face) {
        return .5+(.5+Mth.floor(x)-x)*face.getStepX()+(.5+Mth.floor(z)-z)*face.getStepZ();
    }
    public static double height(double tick) {
        return 1.25*Math.clamp(Math.min(tick,END-tick)/18.,0,1);
    }
    @Override public boolean canUse() {
        if(animal.tickCount<next||animal.level().isClientSide()) return false;
        next=animal.tickCount+60;
        if(!animal.onGround()||animal.getDeltaMovement().horizontalDistanceSqr()>.0004||!animal.freeToClimb()) return false;
        feet=animal.blockPosition();
        if(Math.abs(animal.getY()-feet.getY())>.01) return false;
        for(var side:Direction.Plane.HORIZONTAL) {
            double gap=gap(animal.getX(),animal.getZ(),side);
            if(gap>=.48&&gap<=.78&&Math.abs(gap(animal.getX(),animal.getZ(),side.getClockWise())-.5)<=.21
                    &&clear(animal.level(),feet,side)) {
                face=side;
                return true;
            }
        }
        return false;
    }
    @Override public void start() {
        animal.getNavigation().stop();
        expected=animal.position();
        start=-1;
        align=0;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return face!=null&&animal.freeToClimb()&&animal.position().distanceToSqr(expected)<.01
                &&(start>=0||animal.onGround()&&align<14)&&clear(animal.level(),feet,face);
    }
    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        long now=animal.level().getGameTime();
        if(start<0) {
            align++;
            float facing=Mth.approachDegrees(animal.getYRot(),face.toYRot(),24);
            turn(facing);
            if(Math.abs(Mth.wrapDegrees(facing-face.toYRot()))>1||animal.getDeltaMovement().horizontalDistanceSqr()>.00001) return;
            origin=animal.position();
            if(gap(origin.x,origin.z,face)<.48||gap(origin.x,origin.z,face)>.78) {stop();return;}
            start=now;
            animal.treeVisit(start*4+face.get2DDataValue());
        }
        long age=now-start;
        if(age<0||age>=END) {stop();return;}
        turn((age<TURN?face:face.getOpposite()).toYRot());
        int t=(int)age+1;
        double gap=gap(origin.x,origin.z,face);
        double inward=gap-distance(gap,t);
        expected=origin.add(face.getStepX()*inward,height(t),face.getStepZ()*inward);
        var step=expected.subtract(animal.position());
        // A delayed goal tick must never turn several missed steps into one launch.
        if(step.lengthSqr()>.15*.15) {stop();return;}
        animal.setDeltaMovement(step);
    }
    /** Leave space for the tail as the animal walks off facing away from the tree. */
    public static double distance(double initial,double t) {
        return .30+(initial-.30)*Math.max(0,1-t/12)+(Math.max(.68,initial)-.30)*Math.max(0,1-(END-t)/12);
    }
    private void turn(float yaw) {
        animal.setYRot(yaw);
        animal.setYHeadRot(yaw);
        animal.setYBodyRot(yaw);
    }
    @Override public void stop() {
        if(face==null) return;
        next=animal.tickCount+(start<0?160:1600);
        animal.treeVisit(-1);
        face=null;
    }
}
